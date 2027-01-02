package com.suboverlay;

import java.io.File;
import java.io.IOException;
import java.net.HttpURLConnection;
import java.net.SocketTimeoutException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.BitSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import org.json.JSONException;
import org.json.JSONObject;

/**
 * Translates one video's subtitle, a part at a time, starting at what is on screen. Every part is kept as it comes, so
 * nothing is paid for twice. Supports per-batch adaptive timeouts, automatic recovery after transient outages,
 * non-blocking fast-seek urgent batches (max 2 concurrent requests), and synchronized cache writes.
 */
class Translator extends Thread {
    enum StopReason { BAD_KEY, QUOTA_EXCEEDED, REGION_BLOCKED, BILLING_REQUIRED, RATE_LIMITED, MODEL_UNAVAILABLE, UNREACHABLE, FAILED }
    enum StatusEvent { TRANSLATING, WAITING_ORIGINAL, SPARE_MODEL, RETRYING }

    interface TimeSource {
        long nowMs();
        void waitOn(Object monitor, long ms) throws InterruptedException;
    }

    interface Logger {
        void info(String message);
        default void warn(String message) { info(message); }
    }

    interface NetworkCheck {
        boolean isOnline();
    }

    static final class ProviderTarget {
        final String providerId;
        final String key;
        final String model;
        final String endpoint;
        ProviderTarget(String providerId, String key, String model, String endpoint) {
            this.providerId = providerId == null || providerId.isEmpty() ? "gemini" : providerId;
            this.key = key == null ? "" : key;
            this.model = model == null ? "auto" : model;
            this.endpoint = endpoint == null ? "" : endpoint;
        }
        boolean isUsable() {
            return !key.isEmpty() || ("custom".equals(providerId) && !endpoint.isEmpty());
        }
    }

    interface Host {
        int current();                                  // the line on screen
        void translated(Map<Integer, String> all);      // a copy; on the translator's thread
        void stopped(String why);
        default void stopped(StopReason reason, String providerName, String detail, String fallback) {
            stopped(fallback);
        }
        default void status(StatusEvent event, String providerName) {}
        default void switched(String fromProviderName, String toProviderName) {}
    }

    static final int MAX_SUCCESS_REQUESTS = 60;
    static final int MAX_FAILED_REQUESTS = 80;
    static final int MAX_BATCH_FAILURES_BEFORE_SKIP = 3;
    static final int[] OUTAGE_BACKOFF_SEC = { 30, 60, 120 };
    static final long SLOW_PROBE_INTERVAL_MS = 5 * 60_000L;
    static final long SEEK_THRESHOLD_MS = 10_000L;
    static final long SEEK_SETTLE_MS = 1_000L;
    static final long END_GRACE_MS = 500L;
    static final int MAX_ORPHAN_REQUESTS = 2;
    static final long URGENT_WAIT_NOTICE_MS = 5_000L;
    static final long OVERLAP_REISSUE_MS = 5_000L;
    static final long URGENT_POLL_MS = 200L;
    static final int MAX_FINAL_SAVE_RETRIES = 3;
    static final long GEMINI_MAIN_UNSTABLE_MS = 10 * 60_000L;
    static final long PROVIDER_TRANSIENT_COOLDOWN_MS = 10 * 60_000L;
    static final long PROVIDER_FATAL_COOLDOWN_MS = 60 * 60_000L;
    static final int URGENT_503_MAX_RETRY_AFTER_SEC = 10;
    static final long AUTO_SWITCH_WAIT_THRESHOLD_MS = 5_000L;
    static final NetworkCheck ALWAYS_ONLINE = () -> true;

    static final TimeSource SYSTEM_TIME = new TimeSource() {
        @Override public long nowMs() { return System.currentTimeMillis(); }
        @Override public void waitOn(Object monitor, long ms) throws InterruptedException {
            if (ms > 0) monitor.wait(ms);
        }
    };

    static final Logger DEFAULT_LOGGER = new Logger() {
        @Override public void info(String msg) {
            try { android.util.Log.i("SubOverlay", msg); } catch (Throwable ignored) {}
        }
        @Override public void warn(String msg) {
            try { android.util.Log.w("SubOverlay", msg); } catch (Throwable ignored) {}
        }
    };

    private static final ThreadLocal<Integer> REQUEST_TIMEOUT_TL = new ThreadLocal<>();
    private static final ThreadLocal<ProviderTarget> REQUEST_TARGET_TL = new ThreadLocal<>();

    private static final class CacheSlot {
        final String key;
        final Object ioLock = new Object();         // held ONLY during disk read / merge-write
        final Object ownerLock = new Object();      // protects activeOwner, endingOwner, endingAtMs
        Translator activeOwner;
        Translator endingOwner;
        long endingAtMs;
        int refs;
        CacheSlot(String key) { this.key = key; }
    }
    private static final Map<String, CacheSlot> CACHE_SLOTS = new HashMap<>(); // by file path, ref-counted
    private static final Object ORPHAN_LOCK = new Object();
    private static final List<Thread> ORPHAN_REQUESTS = new ArrayList<>();

    private static CacheSlot retainCacheSlot(String key) {
        synchronized (CACHE_SLOTS) {
            CacheSlot slot = CACHE_SLOTS.get(key);
            if (slot == null) {
                slot = new CacheSlot(key);
                CACHE_SLOTS.put(key, slot);
            }
            slot.refs++;
            return slot;
        }
    }

    private static void releaseCacheSlot(CacheSlot slot) {
        if (slot == null) return;
        synchronized (CACHE_SLOTS) {
            if (--slot.refs <= 0) {
                CACHE_SLOTS.remove(slot.key);
            }
        }
    }

    private static final Object ACTIVE_CONN_LOCK = new Object();
    private static final Map<Thread, HttpURLConnection> ACTIVE_CONNECTIONS = new HashMap<>();
    private static final Set<Thread> ABORTED_THREADS = new HashSet<>();

    /** Registers the current thread's active HttpURLConnection so excess orphan requests can be disconnected. */
    static void registerActiveConnection(HttpURLConnection conn) {
        if (conn == null) return;
        Thread cur = Thread.currentThread();
        boolean alreadyAborted;
        synchronized (ACTIVE_CONN_LOCK) {
            alreadyAborted = ABORTED_THREADS.contains(cur);
            if (!alreadyAborted) {
                ACTIVE_CONNECTIONS.put(cur, conn);
            }
        }
        if (alreadyAborted) {
            disconnectAsync(conn);
        }
    }

    static void unregisterActiveConnection(HttpURLConnection conn) {
        Thread cur = Thread.currentThread();
        synchronized (ACTIVE_CONN_LOCK) {
            if (ACTIVE_CONNECTIONS.get(cur) == conn) {
                ACTIVE_CONNECTIONS.remove(cur);
            }
        }
    }

    static boolean isThreadAborted(Thread t) {
        if (t == null) return false;
        synchronized (ACTIVE_CONN_LOCK) {
            return ABORTED_THREADS.contains(t);
        }
    }

    private static void clearThreadAborted(Thread t) {
        if (t == null) return;
        synchronized (ACTIVE_CONN_LOCK) {
            ABORTED_THREADS.remove(t);
            ACTIVE_CONNECTIONS.remove(t);
        }
    }

    /** Disconnects an HttpURLConnection on a background daemon thread (never on the caller/UI thread). */
    private static void disconnectAsync(HttpURLConnection conn) {
        if (conn == null) return;
        Thread d = new Thread(() -> {
            try { conn.disconnect(); } catch (Throwable ignored) {}
        }, "translator-abort-disconnect");
        d.setDaemon(true);
        d.start();
    }

    private static void registerOrphanThread(Thread t) {
        if (t == null || !t.isAlive()) return;
        List<Thread> toAbort = null;
        synchronized (ORPHAN_LOCK) {
            ORPHAN_REQUESTS.removeIf(th -> !th.isAlive());
            if (!ORPHAN_REQUESTS.contains(t)) {
                ORPHAN_REQUESTS.add(t);
            }
            while (ORPHAN_REQUESTS.size() > MAX_ORPHAN_REQUESTS) {
                Thread oldest = ORPHAN_REQUESTS.remove(0);
                if (toAbort == null) toAbort = new ArrayList<>();
                toAbort.add(oldest);
            }
        }
        if (toAbort != null) {
            List<HttpURLConnection> connsToClose = new ArrayList<>();
            synchronized (ACTIVE_CONN_LOCK) {
                for (Thread old : toAbort) {
                    ABORTED_THREADS.add(old);
                    HttpURLConnection conn = ACTIVE_CONNECTIONS.remove(old);
                    if (conn != null) connsToClose.add(conn);
                }
            }
            for (Thread old : toAbort) {
                old.interrupt();
            }
            for (HttpURLConnection conn : connsToClose) {
                disconnectAsync(conn);
            }
        }
    }

    private static void unregisterOrphanThread(Thread t) {
        if (t == null) return;
        synchronized (ORPHAN_LOCK) {
            ORPHAN_REQUESTS.remove(t);
        }
        clearThreadAborted(t);
    }


    private static final Object GEMINI_HEALTH_LOCK = new Object();
    private static long geminiMainUnstableUntilMs;
    private static boolean geminiMainProbeInFlight;

    private static final class ProviderCooldown {
        final long untilMs;
        final boolean fatal;
        final StopReason fatalReason;
        final String fatalDetail;
        ProviderCooldown(long untilMs, boolean fatal, StopReason fatalReason, String fatalDetail) {
            this.untilMs = untilMs;
            this.fatal = fatal;
            this.fatalReason = fatalReason;
            this.fatalDetail = fatalDetail == null ? "" : fatalDetail;
        }
    }
    private static final Object PROVIDER_HEALTH_LOCK = new Object();
    private static final Map<String, ProviderCooldown> PROVIDER_COOLDOWNS = new HashMap<>();

    private enum SwitchOutcome { NOT_ENABLED, SWITCHED, ALL_TEMPORARILY_UNAVAILABLE, ALL_FATALLY_UNAVAILABLE }

    /** Clears in-memory Gemini main-model instability state (on Gemini model/key change or test setup). */
    static void resetGeminiHealth() {
        synchronized (GEMINI_HEALTH_LOCK) {
            geminiMainUnstableUntilMs = 0L;
            geminiMainProbeInFlight = false;
        }
    }

    /** Clears in-memory unavailability state for a single provider (on key/endpoint/model change). */
    static void resetProviderHealth(String providerId) {
        if (providerId == null || providerId.isEmpty()) return;
        synchronized (PROVIDER_HEALTH_LOCK) {
            PROVIDER_COOLDOWNS.remove(providerId);
        }
        if ("gemini".equals(providerId)) resetGeminiHealth();
    }

    /** Clears all in-memory provider and Gemini health state (used in tests). */
    static void resetAllProviderHealth() {
        synchronized (PROVIDER_HEALTH_LOCK) {
            PROVIDER_COOLDOWNS.clear();
        }
        resetGeminiHealth();
    }

    private static ProviderCooldown activeCooldown(String providerId, long nowMs) {
        synchronized (PROVIDER_HEALTH_LOCK) {
            ProviderCooldown cd = PROVIDER_COOLDOWNS.get(providerId);
            if (cd == null) return null;
            if (nowMs >= cd.untilMs) {
                PROVIDER_COOLDOWNS.remove(providerId);
                return null;
            }
            return cd;
        }
    }

    private static void markProviderTransientUnavailable(String providerId, long nowMs) {
        synchronized (PROVIDER_HEALTH_LOCK) {
            ProviderCooldown existing = PROVIDER_COOLDOWNS.get(providerId);
            long until = nowMs + PROVIDER_TRANSIENT_COOLDOWN_MS;
            if (existing != null && existing.fatal && existing.untilMs > until) return;
            PROVIDER_COOLDOWNS.put(providerId, new ProviderCooldown(until, false, null, ""));
        }
    }

    private static void markProviderWaitCooldown(String providerId, long untilMs) {
        synchronized (PROVIDER_HEALTH_LOCK) {
            ProviderCooldown existing = PROVIDER_COOLDOWNS.get(providerId);
            if (existing != null && existing.untilMs > untilMs) return;
            PROVIDER_COOLDOWNS.put(providerId, new ProviderCooldown(untilMs, false, null, ""));
        }
    }

    private static void clearProviderCooldown(String providerId) {
        synchronized (PROVIDER_HEALTH_LOCK) {
            PROVIDER_COOLDOWNS.remove(providerId);
        }
    }

    private static void markProviderFatalUnavailable(String providerId, StopReason reason, String detail, long nowMs) {
        synchronized (PROVIDER_HEALTH_LOCK) {
            PROVIDER_COOLDOWNS.put(providerId, new ProviderCooldown(nowMs + PROVIDER_FATAL_COOLDOWN_MS, true, reason, detail));
        }
    }

    private static void markGeminiMainUnstable(long nowMs) {
        synchronized (GEMINI_HEALTH_LOCK) {
            geminiMainUnstableUntilMs = nowMs + GEMINI_MAIN_UNSTABLE_MS;
            geminiMainProbeInFlight = false;
        }
    }

    private static void markGeminiMainHealthy() {
        synchronized (GEMINI_HEALTH_LOCK) {
            geminiMainUnstableUntilMs = 0L;
            geminiMainProbeInFlight = false;
        }
    }

    private static void clearGeminiProbeInFlight() {
        synchronized (GEMINI_HEALTH_LOCK) {
            geminiMainProbeInFlight = false;
        }
    }

    private static final class InFlight {
        final int from, to;
        final long startedAtMs;
        final boolean backgroundLarge;
        final BitSet bits = new BitSet();
        volatile boolean overlapReissued;
        Thread thread;
        InFlight(int from, int to, long startedAtMs, boolean backgroundLarge) {
            this.from = from;
            this.to = to;
            this.startedAtMs = startedAtMs;
            this.backgroundLarge = backgroundLarge;
            this.bits.set(from, to);
        }
        boolean contains(int idx) { return idx >= from && idx < to; }
    }

    private static final class TransientBatchFailure extends Exception {
        final String reason;
        final int retryAfterSec;
        final ProviderTarget target;
        TransientBatchFailure(String reason, int retryAfterSec, ProviderTarget target) {
            super(reason);
            this.reason = reason;
            this.retryAfterSec = retryAfterSec;
            this.target = target;
        }
    }

    private static final class FatalStop extends Exception {
        final StopReason reason;
        final String detail;
        final ProviderTarget target;
        FatalStop(StopReason reason, String detail, ProviderTarget target) {
            super(detail);
            this.reason = reason;
            this.detail = detail == null ? "" : detail;
            this.target = target;
        }
    }

    private static final class SeekAbortedRetry extends Exception {}

    private static final class WaitSwitchRequested extends Exception {
        final ProviderTarget target;
        final long waitUntilMs;
        final String reason;
        WaitSwitchRequested(ProviderTarget target, long waitUntilMs, String reason) {
            super(reason);
            this.target = target;
            this.waitUntilMs = waitUntilMs;
            this.reason = reason;
        }
    }

    private static final class RetryAfterEntry {
        final long untilMs;       // full server-specified deadline (429 & background 503)
        final long urgentUntilMs; // capped at 10s for HTTP 503 on current-position 30-cue batch; full for 429
        RetryAfterEntry(long untilMs, long urgentUntilMs) {
            this.untilMs = untilMs;
            this.urgentUntilMs = urgentUntilMs;
        }
    }

    private final File file;
    private final String providerId, key, model, endpoint, to, show; // to: "zh" or "en"
    private final List<Srt.Cue> cues;
    private final Host host;
    private final Object stateLock = new Object();
    private final Object fileLock = new Object();
    private final Object hostLock = new Object();
    private final Object pause = new Object();
    private final Object urgentMonitor = new Object();

    private final Map<Integer, String> chinese = new HashMap<>();
    private final BitSet done = new BitSet();           // translated, or settled
    private final BitSet skipped = new BitSet();        // temporarily skipped after 3 failures
    private final BitSet missingRetried = new BitSet(); // lines still missing after initial retry
    private final BitSet spareRetried = new BitSet();   // lines already given a spare-model playback retry

    private volatile TimeSource timeSource = SYSTEM_TIME;
    private volatile Logger logger = DEFAULT_LOGGER;
    private volatile NetworkCheck networkCheck = ALWAYS_ONLINE;
    private final List<ProviderTarget> targets = new ArrayList<>();
    private volatile boolean autoFallbackEnabled;
    private int activeTargetIdx;
    private volatile boolean stop;
    private volatile boolean paused;                    // paused when screen is off, long-paused, or player image sub active
    private volatile long warmupUntilMs;                // hold full-speed pre-translation during initial preview window
    private volatile boolean resumeWakeRequested;       // set ONLY on user resume from pause
    private volatile boolean pendingSeekWake;           // set ONLY on genuine user seek (>10s deviation)
    private volatile long seekSettleUntilMs;            // ~1s debounce window for rapid consecutive seeks
    private volatile long seekGeneration;               // incremented on every genuine user seek

    private boolean hasLastPos;
    private long lastPosWallMs;
    private long lastPosMs;
    private float lastPosSpeed = 1f;
    private boolean lastPosPlaying;

    private int successRequests;
    private int failedRequests;
    private int outageStep;
    private boolean slowProbeMode;                      // after 80 consecutive failures: probe 30 cues every 5 min
    private final Map<String, RetryAfterEntry> retryAfterByModel = new HashMap<>();
    private boolean spent;                              // the chosen Gemini model hit daily quota
    private InFlight bgFlight;
    private InFlight urgentFlight;
    private InFlight extraUrgentFlight;
    private volatile CacheSlot cacheSlot;
    private static final long URGENT_FAIL_BACKOFF_MS = 5_000L;
    private int waitingCue = -1;
    private long waitingSinceMs = -1L;
    private boolean waitingNotified;
    private boolean translatingStartNotified;
    private long urgentRetryAfterMs;
    private long stateVersion;
    private long savedVersion;
    private boolean dirty;
    private long lastDeliveredVersion;
    private volatile String lastSaveErrorType;
    private volatile String audioLang = "";

    Translator(File file, String key, String model, String to, String show, List<Srt.Cue> cues, Host host) {
        this(file, "gemini", key, model, "", to, show, cues, host);
    }

    Translator(File file, String providerId, String key, String model, String endpoint, String to, String show, List<Srt.Cue> cues, Host host) {
        super("translator");
        this.file = file;
        this.providerId = providerId == null || providerId.isEmpty() ? "gemini" : providerId;
        this.key = key == null ? "" : key;
        this.model = model == null ? "auto" : model;
        this.endpoint = endpoint == null ? "" : endpoint;
        this.to = to;
        this.show = show;
        this.cues = cues;
        this.host = host;
        this.targets.add(new ProviderTarget(this.providerId, this.key, this.model, this.endpoint));
    }

    private boolean audioLangConfident = true;

    void setAudioLanguage(String lang) {
        setAudioLanguage(lang, true);
    }

    void setAudioLanguage(String lang, boolean confident) {
        this.audioLang = lang == null ? "" : lang.trim();
        this.audioLangConfident = confident;
    }

    void setAudioLanguage(AiClient.AudioLangInference inf) {
        if (inf == null) {
            setAudioLanguage("", false);
        } else {
            setAudioLanguage(inf.language, inf.confident);
        }
    }

    AiClient.RestoreMode restoreMode() {
        return AiClient.resolveRestoreMode(audioLang, audioLangConfident, to);
    }

    boolean isRestoreOriginalMode() {
        return restoreMode() != AiClient.RestoreMode.NONE;
    }

    static boolean isCacheCompatible(JSONObject o, AiClient.RestoreMode currentMode) {
        if (currentMode == null || currentMode == AiClient.RestoreMode.NONE) return true;
        String cachedMode = o.optString("restoreMode", "");
        if (cachedMode.isEmpty() && o.optBoolean("restore", false)) {
            cachedMode = "confirmed";
        }
        if (currentMode == AiClient.RestoreMode.CONFIRMED) return "confirmed".equals(cachedMode);
        return "conditional".equals(cachedMode);
    }

    void setTimeSource(TimeSource ts) {
        this.timeSource = ts == null ? SYSTEM_TIME : ts;
    }

    void setLogger(Logger log) {
        this.logger = log == null ? DEFAULT_LOGGER : log;
    }

    void setNetworkCheck(NetworkCheck check) {
        this.networkCheck = check == null ? ALWAYS_ONLINE : check;
    }

    /** Configures ordered fallback providers (active AI first). Auto-fallback activates only with >=2 usable providers. */
    void setFallbackTargets(List<ProviderTarget> list) {
        synchronized (stateLock) {
            targets.clear();
            if (list != null) {
                java.util.Set<String> seen = new java.util.HashSet<>();
                for (ProviderTarget t : list) {
                    if (t != null && t.isUsable() && seen.add(t.providerId)) targets.add(t);
                }
            }
            if (targets.isEmpty()) {
                targets.add(new ProviderTarget(this.providerId, this.key, this.model, this.endpoint));
            }
            activeTargetIdx = 0;
            autoFallbackEnabled = targets.size() >= 2;
        }
    }

    private ProviderTarget currentTarget() {
        synchronized (stateLock) {
            return targets.get(Math.max(0, Math.min(activeTargetIdx, targets.size() - 1)));
        }
    }

    private static String providerDisplayName(String pid) {
        AiConfig.Provider prov = AiConfig.byId(pid);
        return prov != null ? prov.displayName : (pid != null ? pid : "AI");
    }

    private static boolean isSwitchableFatal(StopReason r) {
        return r == StopReason.BAD_KEY || r == StopReason.QUOTA_EXCEEDED
                || r == StopReason.BILLING_REQUIRED || r == StopReason.REGION_BLOCKED
                || r == StopReason.MODEL_UNAVAILABLE;
    }

    /** Per-batch read timeout in ms: local/custom 120s, urgent 30-line 15/30/60s, other 120-line 45/90s. */
    static int readTimeoutMs(String providerId, boolean urgentSmall, int attempt) {
        if (AiClient.isLocalProvider(providerId)) return 120_000;
        if (urgentSmall) {
            if (attempt <= 0) return 15_000;
            if (attempt == 1) return 30_000;
            return 60_000;
        }
        return attempt <= 0 ? 45_000 : 90_000;
    }

    static int outageBackoffSec(int step) {
        int idx = Math.max(0, Math.min(step, OUTAGE_BACKOFF_SEC.length - 1));
        return OUTAGE_BACKOFF_SEC[idx];
    }

    private String providerDisplayName() {
        return providerDisplayName(currentTarget().providerId);
    }

    private boolean hasInFlightRequest() {
        synchronized (stateLock) {
            return bgFlight != null || urgentFlight != null || extraUrgentFlight != null;
        }
    }

    /**
     * Stops this translator without blocking on in-flight HTTP requests:
     * flushes already-translated cues to cache immediately, releases file ownership
     * (allowing a replayed video to start within <1s), and registers any in-flight
     * requests under the global orphan cap (max 2; oldest interrupted when exceeded).
     */
    void end() {
        stop = true;
        flushCache();
        List<Thread> orphans = new ArrayList<>();
        synchronized (stateLock) {
            if (bgFlight != null && bgFlight.thread != null) orphans.add(bgFlight.thread);
            if (urgentFlight != null && urgentFlight.thread != null) orphans.add(urgentFlight.thread);
            if (extraUrgentFlight != null && extraUrgentFlight.thread != null) orphans.add(extraUrgentFlight.thread);
        }
        CacheSlot slot = cacheSlot;
        if (slot != null) {
            synchronized (slot.ownerLock) {
                if (slot.activeOwner == this) {
                    slot.activeOwner = null;
                    if (!orphans.isEmpty()) {
                        slot.endingOwner = this;
                        slot.endingAtMs = System.currentTimeMillis();
                    }
                }
                slot.ownerLock.notifyAll();
            }
        }
        for (Thread t : orphans) {
            registerOrphanThread(t);
        }
        synchronized (pause) { pause.notifyAll(); }
        synchronized (urgentMonitor) { urgentMonitor.notifyAll(); }
    }

    /** Pauses or resumes between translation batches without aborting an in-flight paid request. */
    void setPaused(boolean p) {
        setPaused(p, p ? "paused" : "resumed");
    }

    void setPaused(boolean p, String reason) {
        if (paused == p) return;
        paused = p;
        long now = timeSource.nowMs();
        if (p) {
            synchronized (stateLock) {
                if (hasLastPos) {
                    lastPosPlaying = false;
                    lastPosWallMs = now;
                }
            }
            logger.info("ai pause reason=" + (reason == null ? "paused" : reason));
        } else {
            synchronized (stateLock) {
                if (hasLastPos) {
                    lastPosPlaying = true;
                    lastPosWallMs = now;
                }
            }
            resumeWakeRequested = true;
            logger.info("ai recover reason=" + (reason == null ? "resumed" : reason));
        }
        synchronized (pause) { pause.notifyAll(); }
        synchronized (urgentMonitor) { urgentMonitor.notifyAll(); }
    }

    /** Called when user resumes playback from any pause (including short pauses <30s). */
    void onUserResume() {
        long now = timeSource.nowMs();
        synchronized (stateLock) {
            if (hasLastPos) {
                lastPosPlaying = true;
                lastPosWallMs = now;
            }
        }
        resumeWakeRequested = true;
        synchronized (pause) { pause.notifyAll(); }
        synchronized (urgentMonitor) { urgentMonitor.notifyAll(); }
    }

    /** Notifies the translator that playback position moved (infers position from cue start at 1x playing). */
    void poke(int cueIndex) {
        long inferredPos = cues.isEmpty() ? 0L : cues.get(clampCue(cueIndex)).start;
        poke(cueIndex, inferredPos, 1f, true);
    }

    /**
     * Notifies the translator of playback position, speed, and playing state.
     * Natural playback (including variable speed, buffering, or large cue gaps) NEVER interrupts outage backoff;
     * only a genuine user seek (>10s deviation from expected playback position) schedules a 1s-debounced wake.
     */
    void poke(int cueIndex, long positionMs, float speed, boolean playing) {
        long nowMs = timeSource.nowMs();
        boolean isUserSeek;
        boolean notifyUrgent;
        synchronized (stateLock) {
            isUserSeek = detectUserSeekLocked(positionMs, speed, playing, nowMs);
            if (!isUserSeek && pendingSeekWake && nowMs < seekSettleUntilMs && hasLastPos && positionMs >= 0L) {
                long dt = Math.max(0L, nowMs - lastPosWallMs);
                long expectedHi = lastPosPlaying
                        ? lastPosMs + Math.round(dt * Math.max(clampSpeed(lastPosSpeed), clampSpeed(speed)))
                        : lastPosMs;
                if (positionMs > expectedHi + 2_000L || positionMs < lastPosMs - 2_000L) {
                    isUserSeek = true;
                }
            }
            if (positionMs >= 0L) {
                hasLastPos = true;
                lastPosWallMs = nowMs;
                lastPosMs = positionMs;
                lastPosSpeed = clampSpeed(speed);
                lastPosPlaying = playing;
            }
            int cur = clampCue(cueIndex);
            if (isUserSeek && !cues.isEmpty()) {
                skipped.clear(cur, Math.min(cues.size(), cur + Plan.FIRST));
            }
            boolean needsAttention = !cues.isEmpty() && (!done.get(cur)
                    || (!chinese.containsKey(cur) && missingRetried.get(cur) && !spareRetried.get(cur)));
            notifyUrgent = isUserSeek || ((bgFlight != null || urgentFlight != null || extraUrgentFlight != null) && needsAttention);
        }
        if (isUserSeek) {
            seekGeneration++;
            pendingSeekWake = true;
            seekSettleUntilMs = nowMs + SEEK_SETTLE_MS;
            synchronized (pause) { pause.notifyAll(); }
        }
        if (notifyUrgent) {
            synchronized (urgentMonitor) { urgentMonitor.notifyAll(); }
        }
    }

    private static float clampSpeed(float speed) {
        if (speed <= 0f || Float.isNaN(speed) || Float.isInfinite(speed)) return 1f;
        return Math.max(0.25f, Math.min(4.0f, speed));
    }

    /** Returns true only when positionMs deviates >10s from expected playback (accounting for speed & buffering). */
    private boolean detectUserSeekLocked(long positionMs, float speed, boolean playing, long nowMs) {
        if (!hasLastPos || positionMs < 0L) return false;
        long dt = Math.max(0L, nowMs - lastPosWallMs);
        float curSpd = clampSpeed(speed);
        if (lastPosPlaying) {
            float maxSpd = Math.max(clampSpeed(lastPosSpeed), curSpd);
            long expectedHi = lastPosMs + Math.round(dt * maxSpd);
            // Buffering can stall positionMs at lastPosMs, never move it backwards >10s or ahead of expectedHi + 10s
            return positionMs > expectedHi + SEEK_THRESHOLD_MS || positionMs < lastPosMs - SEEK_THRESHOLD_MS;
        }
        return Math.abs(positionMs - lastPosMs) > SEEK_THRESHOLD_MS;
    }

    /** Delays bulk pre-translation (after the first immediate batch) so brief video previews don't burn tokens. */
    void setWarmupMs(long ms) {
        warmupUntilMs = ms > 0 ? timeSource.nowMs() + ms : 0L;
    }

    private int clampCue(int idx) {
        if (cues.isEmpty()) return 0;
        return Math.max(0, Math.min(idx, cues.size() - 1));
    }

    private void waitWhilePaused() throws InterruptedException {
        synchronized (pause) {
            while (paused && !stop) timeSource.waitOn(pause, 2000);
        }
    }

    private void waitWarmupIfNeeded() throws InterruptedException {
        if (warmupUntilMs <= 0) return;
        while (!stop) {
            long left = warmupUntilMs - timeSource.nowMs();
            if (left <= 0) return;
            // If user seeked to an untranslated cue, translate immediately instead of waiting
            int cur = clampCue(host.current());
            boolean untranslated;
            synchronized (stateLock) {
                untranslated = !cues.isEmpty() && !done.get(cur);
            }
            if (untranslated) return;
            synchronized (pause) {
                if (!stop) timeSource.waitOn(pause, Math.min(left, 500));
            }
        }
    }

    @Override public void run() {
        final String lockKey = file.getPath();
        final CacheSlot slot = retainCacheSlot(lockKey);
        this.cacheSlot = slot;
        Thread watcher = null;
        try {
            load();
            deliverToHost();
            if (key.isEmpty() && (!"custom".equals(providerId) || endpoint.isEmpty())) return;

            synchronized (slot.ownerLock) {
                while (!stop) {
                    if (slot.activeOwner != null && !slot.activeOwner.stop) {
                        slot.ownerLock.wait(100);
                        continue;
                    }
                    if (slot.endingOwner != null && slot.endingOwner.hasInFlightRequest()) {
                        long left = END_GRACE_MS - (System.currentTimeMillis() - slot.endingAtMs);
                        if (left > 0) {
                            slot.ownerLock.wait(Math.min(left, 100));
                            continue;
                        }
                        slot.endingOwner = null;
                    }
                    slot.activeOwner = this;
                    break;
                }
            }
            if (stop) return;

            load();                                     // what the one before this has added meanwhile
            deliverToHost();

            selectInitialTarget();
            watcher = new Thread(this::watchUrgentLoop, "translator-urgent");
            watcher.setDaemon(true);
            watcher.start();

            boolean firstBatch = true;
            while (!stop) {
                waitWhilePaused();
                if (stop) break;
                if (!firstBatch) waitWarmupIfNeeded();
                if (stop) break;
                if (pendingSeekWake) waitSeekSettleIfNeeded();
                if (stop) break;
                // If both urgent slots are currently active (temporary 3rd slot), wait until one finishes
                waitUntilSlotAvailableForBackground();
                if (stop) break;

                // Respect server-specified Retry-After before any new batch
                waitRetryAfterIfNeeded();
                if (stop) break;
                if (autoFallbackEnabled && !ensureUsableTarget()) {
                    firstBatch = false;
                    continue;
                }

                // After 80 consecutive failures: probe 30 cues at current position once every 5 minutes
                // (or immediately on user seek+1s settle / resume from pause); never stop permanently.
                boolean inSlowProbe;
                synchronized (stateLock) { inSlowProbe = slowProbeMode; }
                if (inSlowProbe) {
                    waitOutageBackoff(SLOW_PROBE_INTERVAL_MS, -1, -1);
                    if (stop) break;
                    waitWhilePaused();
                    if (stop) break;
                    int cur = clampCue(host.current());
                    int[] probe = pickSlowProbeBatch(cur);
                    if (probe == null) break;
                    runBackgroundBatch(probe[0], probe[1], true, false, 1);
                    firstBatch = false;
                    continue;
                }

                // Check if current position needs a one-time spare retry for a previously missing cue
                int cur = clampCue(host.current());
                int[] spareRun = claimMissingSpareRun(cur);
                if (spareRun != null) {
                    runBackgroundBatch(spareRun[0], spareRun[1], true, true, MAX_BATCH_FAILURES_BEFORE_SKIP);
                    firstBatch = false;
                    continue;
                }

                int[] r = pickNextBackgroundBatch(cur);
                if (r == null) {
                    // If urgent / extra urgent is still running, wait for it before checking if all cues are done
                    Thread uf;
                    synchronized (stateLock) {
                        uf = urgentFlight != null ? urgentFlight.thread
                                : (extraUrgentFlight != null ? extraUrgentFlight.thread : null);
                    }
                    if (uf != null) {
                        uf.join();
                        continue;
                    }
                    // If skipped batches exist, clear skipped and retry them after outage backoff
                    boolean hadSkipped;
                    synchronized (stateLock) {
                        hadSkipped = !skipped.isEmpty();
                        if (hadSkipped) skipped.clear();
                    }
                    if (hadSkipped) {
                        continue;
                    }
                    // All cues settled; exit cleanly
                    break;
                }

                boolean urgentSmall = (r[1] - r[0]) <= Plan.FIRST && r[0] >= cur && r[0] <= cur + 5;
                if (firstBatch && urgentSmall && !translatingStartNotified && isNearCurrentUntranslated(cur)) {
                    translatingStartNotified = true;
                    if (!stop) host.status(StatusEvent.TRANSLATING, providerDisplayName());
                }
                runBackgroundBatch(r[0], r[1], urgentSmall, false, MAX_BATCH_FAILURES_BEFORE_SKIP);
                firstBatch = false;
            }
        } catch (InterruptedException ended) {
            // the video changed or stopped
        } catch (FatalStop fatal) {
            if (!stop) {
                stop = true;
                String pid = fatal.target != null ? fatal.target.providerId : currentTarget().providerId;
                String name = providerDisplayName(pid);
                logger.info("ai stop provider=" + pid + " reason=" + fatal.reason);
                host.stopped(fatal.reason, name, fatal.detail, fallbackStopText(fatal.reason, name, fatal.detail));
            }
        } finally {
            boolean wasStopped = stop;
            stop = true;
            synchronized (pause) { pause.notifyAll(); }
            synchronized (urgentMonitor) { urgentMonitor.notifyAll(); }
            // Stop urgent watcher first so no new urgent request can start
            if (watcher != null) {
                watcher.interrupt();
                try { watcher.join(1000); } catch (InterruptedException ignored) {}
            }
            // On normal completion (not external end()), wait for any in-flight urgent request before exiting.
            // On external end(), do NOT block on unfinished requests; they continue as capped orphan threads.
            if (!wasStopped) {
                Thread uf, ef;
                synchronized (stateLock) {
                    uf = urgentFlight != null ? urgentFlight.thread : null;
                    ef = extraUrgentFlight != null ? extraUrgentFlight.thread : null;
                }
                if (uf != null) {
                    try { uf.join(); } catch (InterruptedException ignored) {}
                }
                if (ef != null) {
                    try { ef.join(); } catch (InterruptedException ignored) {}
                }
            }
            flushPendingOnExit();
            synchronized (slot.ownerLock) {
                if (slot.activeOwner == this) slot.activeOwner = null;
                if (slot.endingOwner == this && !hasInFlightRequest()) slot.endingOwner = null;
                slot.ownerLock.notifyAll();
            }
            releaseCacheSlot(slot);
        }
    }

    private void waitUntilSlotAvailableForBackground() throws InterruptedException {
        while (!stop) {
            boolean twoUrgentActive;
            synchronized (stateLock) {
                twoUrgentActive = (urgentFlight != null && extraUrgentFlight != null);
            }
            if (!twoUrgentActive) return;
            synchronized (pause) {
                if (!stop) pause.wait(200);
            }
        }
    }

    private int[] pickNextBackgroundBatch(int cur) {
        synchronized (stateLock) {
            BitSet exclude = (BitSet) skipped.clone();
            if (urgentFlight != null) exclude.or(urgentFlight.bits);
            if (extraUrgentFlight != null) exclude.or(extraUrgentFlight.bits);
            int maxBatch = AiClient.isLocalProvider(currentTarget().providerId) ? Plan.FIRST : Plan.REST;
            return Plan.nextOrdered(done, exclude, cues.size(), cur, maxBatch);
        }
    }

    /** Picks up to 30 untranslated cues starting at current position for a 5-minute slow probe. */
    private int[] pickSlowProbeBatch(int cur) {
        synchronized (stateLock) {
            if (cues.isEmpty()) return null;
            skipped.clear(cur, Math.min(cues.size(), cur + Plan.FIRST));
            int[] r = Plan.urgentRange(done, null, cues.size(), cur);
            if (r != null) return r;
            int maxBatch = AiClient.isLocalProvider(currentTarget().providerId) ? Plan.FIRST : Plan.REST;
            int[] next = Plan.nextOrdered(done, null, cues.size(), cur, maxBatch);
            if (next == null) return null;
            return new int[] {next[0], Math.min(next[1], next[0] + Plan.FIRST)};
        }
    }

    private int[] claimMissingSpareRun(int cur) {
        synchronized (stateLock) {
            if (cues.isEmpty() || !done.get(cur) || chinese.containsKey(cur)
                    || !missingRetried.get(cur) || spareRetried.get(cur)) {
                return null;
            }
            int from = cur;
            while (from > 0 && from > cur - 5 && !chinese.containsKey(from - 1)
                    && missingRetried.get(from - 1) && !spareRetried.get(from - 1)) {
                from--;
            }
            int to = cur + 1;
            int limit = Math.min(cues.size(), from + Plan.FIRST);
            while (to < limit && !chinese.containsKey(to)
                    && missingRetried.get(to) && !spareRetried.get(to)) {
                to++;
            }
            spareRetried.set(from, to);
            return new int[] {from, to};
        }
    }

    private void selectInitialTarget() throws FatalStop {
        if (!autoFallbackEnabled) return;
        long nowMs = timeSource.nowMs();
        ProviderTarget primary;
        ProviderTarget chosen = null;
        synchronized (stateLock) {
            primary = targets.get(0);
            if (activeCooldown(primary.providerId, nowMs) == null) {
                activeTargetIdx = 0;
                return;
            }
            for (int i = 1; i < targets.size(); i++) {
                ProviderTarget cand = targets.get(i);
                if (activeCooldown(cand.providerId, nowMs) == null) {
                    activeTargetIdx = i;
                    chosen = cand;
                    break;
                }
            }
            if (chosen == null) {
                boolean allFatal = true;
                ProviderTarget firstNonFatal = null;
                int firstNonFatalIdx = 0;
                ProviderCooldown firstFatalCd = null;
                ProviderTarget firstFatalTarget = primary;
                for (int i = 0; i < targets.size(); i++) {
                    ProviderTarget t = targets.get(i);
                    ProviderCooldown cd = activeCooldown(t.providerId, nowMs);
                    if (cd == null || !cd.fatal) {
                        allFatal = false;
                        if (firstNonFatal == null) { firstNonFatal = t; firstNonFatalIdx = i; }
                    } else if (firstFatalCd == null) {
                        firstFatalCd = cd;
                        firstFatalTarget = t;
                    }
                }
                if (allFatal && firstFatalCd != null) {
                    throw new FatalStop(firstFatalCd.fatalReason != null ? firstFatalCd.fatalReason : StopReason.FAILED,
                            firstFatalCd.fatalDetail, firstFatalTarget);
                }
                activeTargetIdx = firstNonFatalIdx;
                return;
            }
        }
        logger.info("ai switch from=" + primary.providerId + " to=" + chosen.providerId + " reason=cooldown");
        if (!stop) host.switched(providerDisplayName(primary.providerId), providerDisplayName(chosen.providerId));
    }

    /**
     * Ensures the active target is usable before dispatching the next batch.
     * If the current target is in cooldown and another target has recovered, switches immediately.
     * If all targets are in fatal cooldown, throws FatalStop.
     * If all non-fatal targets are in temporary cooldown, probes each non-fatal AI once in order
     * starting from the user's selected AI (index 0) on the current 30 cues.
     */
    private boolean ensureUsableTarget() throws InterruptedException, FatalStop {
        long nowMs = timeSource.nowMs();
        ProviderTarget curTarget = currentTarget();
        ProviderCooldown curCd = activeCooldown(curTarget.providerId, nowMs);
        if (curCd == null) return true;
        ProviderTarget switchedTo = null;
        boolean allFatal = true;
        synchronized (stateLock) {
            int n = targets.size();
            for (int step = 1; step < n; step++) {
                int idx = (activeTargetIdx + step) % n;
                ProviderTarget cand = targets.get(idx);
                ProviderCooldown cd = activeCooldown(cand.providerId, nowMs);
                if (cd == null) {
                    activeTargetIdx = idx;
                    outageStep = 0;
                    failedRequests = 0;
                    slowProbeMode = false;
                    skipped.clear();
                    switchedTo = cand;
                    allFatal = false;
                    break;
                }
                if (!cd.fatal) allFatal = false;
            }
            if (switchedTo == null && !curCd.fatal) allFatal = false;
        }
        if (switchedTo != null) {
            logger.info("ai switch from=" + curTarget.providerId + " to=" + switchedTo.providerId + " reason=recovered");
            if (!stop) host.switched(providerDisplayName(curTarget.providerId), providerDisplayName(switchedTo.providerId));
            return true;
        }
        if (allFatal) {
            throw new FatalStop(curCd.fatalReason != null ? curCd.fatalReason : StopReason.FAILED,
                    curCd.fatalDetail, curTarget);
        }
        // All non-fatal AIs are currently in temporary restriction: probe each once from user's selected AI (index 0)
        return probeTemporarilyUnavailableTargets();
    }

    /**
     * When all non-fatal AIs are in temporary cooldown, tries each non-fatal AI once in order starting from
     * the user's selected AI (index 0) on the current position's 30 cues, ignoring 10-minute cooldowns.
     * Fatally restricted AIs (key/quota/billing/region) are excluded.
     * The first AI that succeeds clears its restriction and continues translating.
     */
    private boolean probeTemporarilyUnavailableTargets() throws InterruptedException, FatalStop {
        int prevActiveIdx;
        ProviderTarget prevTarget;
        int n;
        synchronized (stateLock) {
            prevActiveIdx = activeTargetIdx;
            prevTarget = targets.get(prevActiveIdx);
            n = targets.size();
        }
        for (int idx = 0; idx < n && !stop; idx++) {
            ProviderTarget cand;
            synchronized (stateLock) { cand = targets.get(idx); }
            long nowMs = timeSource.nowMs();
            ProviderCooldown cd = activeCooldown(cand.providerId, nowMs);
            if (cd != null && cd.fatal) continue; // Fatal AIs (key/quota/billing/region) never participate

            int cur = clampCue(host.current());
            int[] probe;
            synchronized (stateLock) {
                probe = Plan.urgentRange(done, null, cues.size(), cur);
            }
            if (probe == null) return false;

            // Respect server Retry-After for this candidate before probing
            long raUntil = nextUsableRetryAfterUntilMsForTarget(cand, true, false);
            if (raUntil > nowMs) continue;

            synchronized (stateLock) { activeTargetIdx = idx; }
            InFlight flight = new InFlight(probe[0], probe[1], nowMs, false);
            flight.thread = Thread.currentThread();
            synchronized (stateLock) { bgFlight = flight; }
            synchronized (urgentMonitor) { urgentMonitor.notifyAll(); }
            boolean succeeded = false;
            boolean seekAborted = false;
            FatalStop fatalFailure = null;
            try {
                part(probe[0], probe[1], 0, true, false, 1);
                succeeded = true;
            } catch (SeekAbortedRetry sar) {
                seekAborted = true;
            } catch (WaitSwitchRequested | TransientBatchFailure ignored) {
                // Candidate still unavailable; proceed to next non-fatal AI in order
            } catch (FatalStop fs) {
                fatalFailure = fs;
            } finally {
                synchronized (stateLock) {
                    if (bgFlight == flight) bgFlight = null;
                }
                unregisterOrphanThread(Thread.currentThread());
                synchronized (urgentMonitor) { urgentMonitor.notifyAll(); }
            }
            if (succeeded) {
                clearProviderCooldown(cand.providerId);
                onBatchSuccess();
                if (idx != prevActiveIdx) {
                    logger.info("ai switch from=" + prevTarget.providerId + " to=" + cand.providerId + " reason=recovered");
                    if (!stop) host.switched(providerDisplayName(prevTarget.providerId), providerDisplayName(cand.providerId));
                }
                return false; // Current 30 cues done; loop back in run() to continue with this AI
            }
            if (seekAborted) {
                waitSeekSettleIfNeeded();
                return false;
            }
            if (fatalFailure != null) {
                if (isSwitchableFatal(fatalFailure.reason)) {
                    markProviderFatalUnavailable(cand.providerId, fatalFailure.reason, fatalFailure.detail, timeSource.nowMs());
                } else {
                    throw fatalFailure;
                }
            }
        }
        if (stop) return false;

        // Re-check if all AIs are now fatally unavailable
        long nowMs = timeSource.nowMs();
        boolean allFatal = true;
        ProviderCooldown firstFatalCd = null;
        ProviderTarget firstFatalTarget = prevTarget;
        synchronized (stateLock) {
            for (int i = 0; i < targets.size(); i++) {
                ProviderTarget t = targets.get(i);
                ProviderCooldown cd = activeCooldown(t.providerId, nowMs);
                if (cd == null || !cd.fatal) {
                    allFatal = false;
                } else if (firstFatalCd == null) {
                    firstFatalCd = cd;
                    firstFatalTarget = t;
                }
            }
            activeTargetIdx = prevActiveIdx;
        }
        if (allFatal && firstFatalCd != null) {
            throw new FatalStop(firstFatalCd.fatalReason != null ? firstFatalCd.fatalReason : StopReason.FAILED,
                    firstFatalCd.fatalDetail, firstFatalTarget);
        }

        // All non-fatal AIs failed this probe round -> wait next outage backoff (30/60/120s), then probe again
        int waitSec;
        synchronized (stateLock) {
            waitSec = outageBackoffSec(outageStep);
            outageStep++;
        }
        if (!stop) host.status(StatusEvent.RETRYING, providerDisplayName());
        waitOutageBackoff(waitSec * 1000L, -1, -1);
        return false;
    }

    private boolean hasAnotherAvailableTarget(ProviderTarget curTarget, boolean urgentSmall, long nowMs) {
        if (!autoFallbackEnabled || curTarget == null || !networkCheck.isOnline()) return false;
        synchronized (stateLock) {
            int n = targets.size();
            if (n < 2) return false;
            for (int step = 1; step < n; step++) {
                ProviderTarget cand = targets.get((activeTargetIdx + step) % n);
                if (cand.providerId.equals(curTarget.providerId)) continue;
                if (activeCooldown(cand.providerId, nowMs) == null
                        && nextUsableRetryAfterUntilMsForTargetLocked(cand, urgentSmall, false) <= nowMs + AUTO_SWITCH_WAIT_THRESHOLD_MS) {
                    return true;
                }
            }
        }
        return false;
    }

    private SwitchOutcome handleProviderWaitSwitch(ProviderTarget failedTarget, long waitUntilMs,
            boolean urgentSmall, String reasonTag) {
        if (!autoFallbackEnabled || failedTarget == null || !networkCheck.isOnline()) return SwitchOutcome.NOT_ENABLED;
        long nowMs = timeSource.nowMs();
        markProviderWaitCooldown(failedTarget.providerId, waitUntilMs);
        ProviderTarget switchedTo = null;
        boolean alreadySwitched = false;
        synchronized (stateLock) {
            ProviderTarget cur = targets.get(activeTargetIdx);
            if (!cur.providerId.equals(failedTarget.providerId)) {
                alreadySwitched = true;
            } else {
                int n = targets.size();
                for (int step = 1; step < n; step++) {
                    int idx = (activeTargetIdx + step) % n;
                    ProviderTarget cand = targets.get(idx);
                    if (activeCooldown(cand.providerId, nowMs) == null
                            && nextUsableRetryAfterUntilMsForTargetLocked(cand, urgentSmall, false) <= nowMs + AUTO_SWITCH_WAIT_THRESHOLD_MS) {
                        activeTargetIdx = idx;
                        outageStep = 0;
                        failedRequests = 0;
                        slowProbeMode = false;
                        skipped.clear();
                        switchedTo = cand;
                        break;
                    }
                }
            }
        }
        if (alreadySwitched) return SwitchOutcome.SWITCHED;
        if (switchedTo != null) {
            logger.info("ai switch from=" + failedTarget.providerId + " to=" + switchedTo.providerId + " reason=wait_" + reasonTag);
            if (!stop) host.switched(providerDisplayName(failedTarget.providerId), providerDisplayName(switchedTo.providerId));
            return SwitchOutcome.SWITCHED;
        }
        return SwitchOutcome.ALL_TEMPORARILY_UNAVAILABLE;
    }

    private SwitchOutcome handleProviderFailure(ProviderTarget failedTarget, boolean fatal,
            StopReason fatalReason, String fatalDetail, String reasonTag) {
        if (!autoFallbackEnabled || failedTarget == null) return SwitchOutcome.NOT_ENABLED;
        if (!fatal && !networkCheck.isOnline()) return SwitchOutcome.NOT_ENABLED;
        long nowMs = timeSource.nowMs();
        if (fatal) {
            markProviderFatalUnavailable(failedTarget.providerId, fatalReason, fatalDetail, nowMs);
        } else {
            markProviderTransientUnavailable(failedTarget.providerId, nowMs);
        }
        ProviderTarget switchedTo = null;
        boolean alreadySwitched = false;
        boolean allFatal = true;
        synchronized (stateLock) {
            ProviderTarget cur = targets.get(activeTargetIdx);
            if (!cur.providerId.equals(failedTarget.providerId)) {
                alreadySwitched = true;
            } else {
                int n = targets.size();
                for (int step = 1; step < n; step++) {
                    int idx = (activeTargetIdx + step) % n;
                    ProviderTarget cand = targets.get(idx);
                    ProviderCooldown cd = activeCooldown(cand.providerId, nowMs);
                    if (cd == null) {
                        activeTargetIdx = idx;
                        outageStep = 0;
                        failedRequests = 0;
                        slowProbeMode = false;
                        skipped.clear();
                        switchedTo = cand;
                        allFatal = false;
                        break;
                    }
                    if (!cd.fatal) allFatal = false;
                }
                if (switchedTo == null && !fatal) allFatal = false;
            }
        }
        if (alreadySwitched) return SwitchOutcome.SWITCHED;
        if (switchedTo != null) {
            logger.info("ai switch from=" + failedTarget.providerId + " to=" + switchedTo.providerId + " reason=" + reasonTag);
            if (!stop) host.switched(providerDisplayName(failedTarget.providerId), providerDisplayName(switchedTo.providerId));
            return SwitchOutcome.SWITCHED;
        }
        return allFatal ? SwitchOutcome.ALL_FATALLY_UNAVAILABLE : SwitchOutcome.ALL_TEMPORARILY_UNAVAILABLE;
    }

    private void runBackgroundBatch(int from, int to, boolean urgentSmall, boolean forceSpare, int maxAttempts)
            throws InterruptedException, FatalStop {
        InFlight flight = new InFlight(from, to, timeSource.nowMs(), !urgentSmall);
        flight.thread = Thread.currentThread();
        synchronized (stateLock) {
            bgFlight = flight;
        }
        synchronized (urgentMonitor) { urgentMonitor.notifyAll(); }
        TransientBatchFailure failure = null;
        WaitSwitchRequested waitSwitch = null;
        FatalStop fatalFailure = null;
        boolean seekAborted = false;
        try {
            part(from, to, 0, urgentSmall, forceSpare, maxAttempts);
            onBatchSuccess();
        } catch (SeekAbortedRetry sar) {
            seekAborted = true;
        } catch (WaitSwitchRequested wsr) {
            waitSwitch = wsr;
        } catch (TransientBatchFailure tbf) {
            failure = tbf;
        } catch (FatalStop fs) {
            fatalFailure = fs;
        } finally {
            synchronized (stateLock) {
                if (bgFlight == flight) bgFlight = null;
            }
            unregisterOrphanThread(flight.thread);
            notifyOwnerIfEndingDone();
            synchronized (urgentMonitor) { urgentMonitor.notifyAll(); }
        }
        if (stop) return;
        if (seekAborted) {
            waitSeekSettleIfNeeded();
            return;
        }
        if (waitSwitch != null) {
            SwitchOutcome out = handleProviderWaitSwitch(waitSwitch.target, waitSwitch.waitUntilMs, urgentSmall, waitSwitch.reason);
            if (out == SwitchOutcome.SWITCHED) return;
            onBatchTransientFailure(from, to, new TransientBatchFailure(waitSwitch.reason, 0, waitSwitch.target));
            return;
        }
        if (fatalFailure != null) {
            if (autoFallbackEnabled && isSwitchableFatal(fatalFailure.reason)) {
                SwitchOutcome out = handleProviderFailure(fatalFailure.target, true,
                        fatalFailure.reason, fatalFailure.detail, fatalFailure.reason.name());
                if (out == SwitchOutcome.SWITCHED) return;
                if (out == SwitchOutcome.ALL_TEMPORARILY_UNAVAILABLE) {
                    onBatchTransientFailure(from, to, new TransientBatchFailure(fatalFailure.reason.name(), 0, fatalFailure.target));
                    return;
                }
            }
            throw fatalFailure;
        }
        if (failure != null) {
            if (autoFallbackEnabled) {
                SwitchOutcome out = handleProviderFailure(failure.target, false, null, "", failure.reason);
                if (out == SwitchOutcome.SWITCHED) return;
                if (out == SwitchOutcome.ALL_FATALLY_UNAVAILABLE) {
                    throw new FatalStop(StopReason.FAILED, failure.reason, failure.target);
                }
            }
            onBatchTransientFailure(from, to, failure);
        }
    }

    private void notifyOwnerIfEndingDone() {
        CacheSlot slot = cacheSlot;
        if (slot == null || !stop) return;
        if (!hasInFlightRequest()) {
            synchronized (slot.ownerLock) {
                if (slot.endingOwner == this) {
                    slot.endingOwner = null;
                    slot.ownerLock.notifyAll();
                }
            }
        }
    }

    private void onBatchSuccess() {
        boolean recovered = false;
        synchronized (stateLock) {
            if (outageStep > 0 || !skipped.isEmpty() || slowProbeMode) {
                recovered = true;
            }
            outageStep = 0;
            failedRequests = 0;
            slowProbeMode = false;
            skipped.clear();
        }
        if (recovered) {
            logger.info("ai recover reason=success");
        }
    }

    private void onBatchTransientFailure(int from, int to, TransientBatchFailure tbf) throws InterruptedException {
        if (stop) return;
        int waitSec = 0;
        boolean enteredSlowProbe = false;
        boolean staySlowProbe;
        synchronized (stateLock) {
            skipped.set(from, to);
            if (slowProbeMode) {
                staySlowProbe = true;
            } else if (failedRequests >= MAX_FAILED_REQUESTS) {
                slowProbeMode = true;
                staySlowProbe = true;
                enteredSlowProbe = true;
            } else {
                staySlowProbe = false;
                waitSec = outageBackoffSec(outageStep);
                outageStep++;
            }
        }
        if (enteredSlowProbe) {
            logger.info("ai pause reason=slow_probe_5m");
        } else {
            logger.info("ai skip range=" + from + "-" + to + " reason=" + tbf.reason);
        }
        if (!stop) host.status(StatusEvent.RETRYING, providerDisplayName());
        if (!staySlowProbe) {
            waitOutageBackoff(waitSec * 1000L, from, to);
        }
    }

    private static String retryAfterKey(String providerId, String model) {
        return (providerId == null ? "" : providerId) + "\0" + (model == null ? "" : model);
    }

    private void recordRetryAfter(String providerId, String model, int waitSec, boolean is503) {
        if (waitSec <= 0) return;
        long now = timeSource.nowMs();
        long fullUntil = now + waitSec * 1000L;
        long urgentUntil = is503
                ? now + Math.min(waitSec, URGENT_503_MAX_RETRY_AFTER_SEC) * 1000L
                : fullUntil;
        String k = retryAfterKey(providerId, model);
        synchronized (stateLock) {
            RetryAfterEntry prev = retryAfterByModel.get(k);
            if (prev != null) {
                fullUntil = Math.max(prev.untilMs, fullUntil);
                urgentUntil = Math.max(prev.urgentUntilMs, urgentUntil);
            }
            retryAfterByModel.put(k, new RetryAfterEntry(fullUntil, urgentUntil));
        }
    }

    private void clearRetryAfter(String providerId, String model) {
        boolean removed;
        synchronized (stateLock) {
            removed = retryAfterByModel.remove(retryAfterKey(providerId, model)) != null;
        }
        if (removed) {
            synchronized (pause) { pause.notifyAll(); }
            synchronized (urgentMonitor) { urgentMonitor.notifyAll(); }
        }
    }

    private long retryAfterUntilLocked(String providerId, String model, boolean urgentSmall) {
        RetryAfterEntry e = retryAfterByModel.get(retryAfterKey(providerId, model));
        if (e == null) return 0L;
        return urgentSmall ? e.urgentUntilMs : e.untilMs;
    }

    private long retryAfterUntil(String providerId, String model, boolean urgentSmall) {
        synchronized (stateLock) {
            return retryAfterUntilLocked(providerId, model, urgentSmall);
        }
    }

    private long nextUsableRetryAfterUntilMsForTargetLocked(ProviderTarget t, boolean urgentSmall, boolean forceSpare) {
        if (t == null) return 0L;
        boolean isGemini = "gemini".equals(t.providerId);
        boolean hasDistinctSpare = isGemini && !Gemini.SPARE.equals(t.model);
        if (isGemini && (spent || forceSpare)) {
            return retryAfterUntilLocked(t.providerId, Gemini.SPARE, urgentSmall);
        }
        if (hasDistinctSpare) {
            long raMain = retryAfterUntilLocked(t.providerId, t.model, urgentSmall);
            long raSpare = retryAfterUntilLocked(t.providerId, Gemini.SPARE, urgentSmall);
            return Math.min(raMain, raSpare);
        }
        return retryAfterUntilLocked(t.providerId, t.model, urgentSmall);
    }

    private long nextUsableRetryAfterUntilMsForTarget(ProviderTarget t, boolean urgentSmall, boolean forceSpare) {
        synchronized (stateLock) {
            return nextUsableRetryAfterUntilMsForTargetLocked(t, urgentSmall, forceSpare);
        }
    }

    private long nextUsableRetryAfterUntilMs(boolean urgentSmall, boolean forceSpare) {
        synchronized (stateLock) {
            ProviderTarget t = targets.isEmpty()
                    ? new ProviderTarget(providerId, key, model, endpoint)
                    : targets.get(activeTargetIdx);
            return nextUsableRetryAfterUntilMsForTargetLocked(t, urgentSmall, forceSpare);
        }
    }

    private boolean isCurrentCueNeedingUrgent() {
        if (cues.isEmpty()) return false;
        int cur = clampCue(host.current());
        synchronized (stateLock) {
            return !done.get(cur) || (!chinese.containsKey(cur) && missingRetried.get(cur) && !spareRetried.get(cur));
        }
    }

    private boolean isNearCurrentUntranslated(int cur) {
        if (cues.isEmpty()) return false;
        synchronized (stateLock) {
            int nextMissing = done.nextClearBit(cur);
            return nextMissing < cues.size() && nextMissing <= cur + 5;
        }
    }

    private boolean isUserWaitingForTranslation() {
        if (cues.isEmpty()) return false;
        int cur = clampCue(host.current());
        synchronized (stateLock) {
            return !done.get(cur) && !chinese.containsKey(cur);
        }
    }

    private void notifySpareModelIfWaiting(String providerId) {
        if (!stop && networkCheck.isOnline() && isUserWaitingForTranslation()) {
            host.status(StatusEvent.SPARE_MODEL, providerDisplayName(providerId));
        }
    }

    private boolean hasUserSeekedAway(int from, int to, long startSeekGen) {
        if (seekGeneration == startSeekGen) return false;
        int cur = clampCue(host.current());
        return cur < from || cur >= to;
    }

    private void waitSeekSettleIfNeeded() throws InterruptedException {
        while (!stop) {
            long left = seekSettleUntilMs - timeSource.nowMs();
            if (left <= 0) {
                pendingSeekWake = false;
                return;
            }
            long step = (timeSource == SYSTEM_TIME) ? Math.min(left, 200L) : left;
            long before = timeSource.nowMs();
            rest(step);
            long after = timeSource.nowMs();
            if (after == before && timeSource == SYSTEM_TIME) {
                pendingSeekWake = false;
                return;
            }
        }
    }

    private void waitRetryInAsk(long waitMs, int from, int to, long startSeekGen)
            throws InterruptedException, SeekAbortedRetry {
        if (waitMs <= 0) return;
        long deadline = timeSource.nowMs() + waitMs;
        while (!stop) {
            if (hasUserSeekedAway(from, to, startSeekGen)) {
                throw new SeekAbortedRetry();
            }
            long left = deadline - timeSource.nowMs();
            if (left <= 0) return;
            long before = timeSource.nowMs();
            rest(left);
            long after = timeSource.nowMs();
            if (after == before && timeSource == SYSTEM_TIME) return;
        }
    }

    private void waitRetryAfterIfNeeded() throws InterruptedException {
        while (!stop) {
            long until = nextUsableRetryAfterUntilMs(isCurrentCueNeedingUrgent(), false);
            long left = until - timeSource.nowMs();
            if (left <= 0) return;
            long before = timeSource.nowMs();
            rest(left);
            long after = timeSource.nowMs();
            if (after == before && timeSource == SYSTEM_TIME) return;
        }
    }

    /**
     * Waits for outage backoff (30/60/120s) or 5-minute slow-probe interval.
     * Natural playback advancing to the next cue NEVER interrupts this wait.
     * Wakes early ONLY on explicit user resume from pause or genuine user seek (>10s deviation, after ~1s settle),
     * while always respecting server-specified Retry-After. On normal timer expiry, resumes from current cue.
     */
    private void waitOutageBackoff(long waitMs, int failedFrom, int failedTo) throws InterruptedException {
        long deadline = timeSource.nowMs() + waitMs;
        resumeWakeRequested = false;
        pendingSeekWake = false;
        int startCur = clampCue(host.current());
        while (!stop) {
            long now = timeSource.nowMs();
            int cur = clampCue(host.current());

            // 1. User resumed from pause: wake immediately once Retry-After allows
            if (resumeWakeRequested) {
                long raUntil = nextUsableRetryAfterUntilMs(true, false);
                if (now >= raUntil) {
                    resumeWakeRequested = false;
                    pendingSeekWake = false;
                    synchronized (stateLock) { skipped.clear(cur, Math.min(cues.size(), cur + Plan.FIRST)); }
                    logger.info("ai recover reason=user_action");
                    return;
                }
                long step = (timeSource == SYSTEM_TIME) ? Math.min(raUntil - now, 500L) : (raUntil - now);
                rest(step);
                continue;
            }

            // 2. Genuine user seek (>10s): wait ~1s settle debounce (and Retry-After) so rapid seeks don't burn quota
            if (pendingSeekWake) {
                long raUntil = nextUsableRetryAfterUntilMs(true, false);
                long seekReady = Math.max(seekSettleUntilMs, raUntil);
                if (now >= seekReady) {
                    pendingSeekWake = false;
                    synchronized (stateLock) { skipped.clear(cur, Math.min(cues.size(), cur + Plan.FIRST)); }
                    logger.info("ai recover reason=user_action");
                    return;
                }
                long seekLeft = seekReady - now;
                long step = (timeSource == SYSTEM_TIME) ? Math.min(seekLeft, 200L) : seekLeft;
                rest(step);
                continue;
            }

            // 3. Normal backoff / slow-probe timer
            long raUntil = nextUsableRetryAfterUntilMs(isCurrentCueNeedingUrgent(), false);
            long effectiveDeadline = Math.max(deadline, raUntil);
            long left = effectiveDeadline - now;
            if (left <= 0) {
                // If video played forward while waiting, resume from current position instead of old failed batch
                if (cur != startCur || failedFrom < 0) {
                    synchronized (stateLock) { skipped.clear(cur, Math.min(cues.size(), cur + Plan.FIRST)); }
                }
                return;
            }
            long step = (timeSource == SYSTEM_TIME) ? Math.min(left, 500L) : left;
            long before = timeSource.nowMs();
            rest(step);
            long after = timeSource.nowMs();
            if (after == before && timeSource == SYSTEM_TIME && left > 500L) {
                // rest() was overridden to no-op in a legacy test: finish immediately
                return;
            }
        }
    }

    /**
     * Monitors host.current() while background work is in flight so seeks/rewinds dispatch a 30-line urgent batch
     * within <1 second without interrupting the already-billed background request (max 2 concurrent requests).
     * Uses real monitor waits (never advancing a fake TimeSource) and sleeps indefinitely when idle.
     */
    private void watchUrgentLoop() {
        try {
            while (!stop) {
                boolean anyActive;
                synchronized (stateLock) {
                    anyActive = (bgFlight != null || urgentFlight != null || extraUrgentFlight != null);
                }
                if (!anyActive) {
                    synchronized (urgentMonitor) {
                        if (!stop) urgentMonitor.wait();
                    }
                    continue;
                }
                checkUrgentAndWaitingNotice();
                synchronized (urgentMonitor) {
                    if (!stop) urgentMonitor.wait(URGENT_POLL_MS);
                }
            }
        } catch (InterruptedException ignored) {
            // translator finished
        }
    }

    private void checkUrgentAndWaitingNotice() {
        if (stop || paused || cues.isEmpty()) return;
        long now = timeSource.nowMs();
        int cur = clampCue(host.current());

        boolean settlingSeek = pendingSeekWake && now < seekSettleUntilMs;
        if (pendingSeekWake && now >= seekSettleUntilMs) {
            pendingSeekWake = false;
        }

        int[] urgentRange = null;
        boolean useExtraSlot = false;
        boolean forceSpare = false;
        boolean sendWaitingOriginalNotice = false;

        long urgentRa = nextUsableRetryAfterUntilMs(true, false);
        long spareRa = nextUsableRetryAfterUntilMs(true, true);

        synchronized (stateLock) {
            if (done.get(cur)) {
                waitingCue = -1;
                waitingSinceMs = -1L;
                waitingNotified = false;
                // Check if current cue was previously missing and deserves a one-time spare retry
                if (!settlingSeek && urgentFlight == null && now >= spareRa
                        && !chinese.containsKey(cur) && missingRetried.get(cur) && !spareRetried.get(cur)) {
                    urgentRange = claimMissingSpareRun(cur);
                    forceSpare = true;
                }
            } else {
                // Track waiting time on current untranslated cue for >5s status banner
                if (waitingCue != cur) {
                    waitingCue = cur;
                    waitingSinceMs = now;
                    waitingNotified = false;
                    urgentRetryAfterMs = 0L;
                } else if (!waitingNotified && waitingSinceMs > 0 && now - waitingSinceMs >= URGENT_WAIT_NOTICE_MS) {
                    waitingNotified = true;
                    sendWaitingOriginalNotice = true;
                }

                // Launch urgent 30-line request once playback position has settled (~1s after user seek).
                // First playback and natural playback do not set pendingSeekWake, so they are unaffected.
                if (!settlingSeek && bgFlight != null && now >= urgentRa && now >= urgentRetryAfterMs && !skipped.get(cur)) {
                    if (urgentFlight == null) {
                        if (!bgFlight.contains(cur)
                                && (extraUrgentFlight == null || !extraUrgentFlight.contains(cur))) {
                            BitSet exclude = (BitSet) skipped.clone();
                            exclude.or(bgFlight.bits);
                            if (extraUrgentFlight != null) exclude.or(extraUrgentFlight.bits);
                            urgentRange = Plan.urgentRange(done, exclude, cues.size(), cur);
                        } else if (bgFlight.contains(cur) && bgFlight.backgroundLarge && !bgFlight.overlapReissued
                                && now - bgFlight.startedAtMs >= OVERLAP_REISSUE_MS
                                && (extraUrgentFlight == null || !extraUrgentFlight.contains(cur))) {
                            bgFlight.overlapReissued = true;
                            urgentRange = Plan.urgentRange(done, null, cues.size(), cur);
                        }
                    } else if (extraUrgentFlight == null
                            && !bgFlight.contains(cur) && !urgentFlight.contains(cur)) {
                        // Both normal slots are occupied and neither covers current settled position:
                        // allow 1 temporary 3rd request for current position; returns to max 2 once one finishes.
                        BitSet exclude = (BitSet) skipped.clone();
                        exclude.or(bgFlight.bits);
                        exclude.or(urgentFlight.bits);
                        urgentRange = Plan.urgentRange(done, exclude, cues.size(), cur);
                        useExtraSlot = true;
                    }
                }
            }

            if (urgentRange != null && !stop) {
                final int uFrom = urgentRange[0];
                final int uTo = urgentRange[1];
                final boolean uSpare = forceSpare;
                final CacheSlot slot = retainCacheSlot(file.getPath());
                final InFlight uf = new InFlight(uFrom, uTo, now, false);
                Thread t = new Thread(() -> runUrgentBatch(uf, uSpare, slot), "translator-urgent-req");
                t.setDaemon(true);
                uf.thread = t;
                if (useExtraSlot) {
                    extraUrgentFlight = uf;
                } else {
                    urgentFlight = uf;
                }
                t.start();
            }
        }

        if (sendWaitingOriginalNotice && !stop) {
            host.status(StatusEvent.WAITING_ORIGINAL, providerDisplayName());
        }
    }

    private void runUrgentBatch(InFlight uf, boolean forceSpare, CacheSlot slot) {
        try {
            part(uf.from, uf.to, 0, true, forceSpare);
            onBatchSuccess();
        } catch (SeekAbortedRetry ignored) {
            // User seeked away during retry wait: leave unfinished for later backfill, do not skip
        } catch (WaitSwitchRequested wsr) {
            if (stop) return;
            SwitchOutcome out = handleProviderWaitSwitch(wsr.target, wsr.waitUntilMs, true, wsr.reason);
            if (out == SwitchOutcome.SWITCHED) return;
            long backoffUntil = Math.max(timeSource.nowMs() + URGENT_FAIL_BACKOFF_MS, wsr.waitUntilMs);
            synchronized (stateLock) { urgentRetryAfterMs = Math.max(urgentRetryAfterMs, backoffUntil); }
            logger.info("ai skip range=" + uf.from + "-" + uf.to + " reason=urgent_" + wsr.reason);
            if (!stop) host.status(StatusEvent.RETRYING, providerDisplayName());
        } catch (TransientBatchFailure tbf) {
            if (stop) return;
            if (autoFallbackEnabled) {
                SwitchOutcome out = handleProviderFailure(tbf.target, false, null, "", tbf.reason);
                if (out == SwitchOutcome.SWITCHED) return;
            }
            long backoffUntil = timeSource.nowMs() + URGENT_FAIL_BACKOFF_MS;
            synchronized (stateLock) { urgentRetryAfterMs = Math.max(urgentRetryAfterMs, backoffUntil); }
            logger.info("ai skip range=" + uf.from + "-" + uf.to + " reason=urgent_" + tbf.reason);
            if (!stop) host.status(StatusEvent.RETRYING, providerDisplayName());
        } catch (FatalStop fatal) {
            if (stop) return;
            if (autoFallbackEnabled && isSwitchableFatal(fatal.reason)) {
                SwitchOutcome out = handleProviderFailure(fatal.target, true,
                        fatal.reason, fatal.detail, fatal.reason.name());
                if (out == SwitchOutcome.SWITCHED || out == SwitchOutcome.ALL_TEMPORARILY_UNAVAILABLE) {
                    return;
                }
            }
            if (!stop) {
                stop = true;
                String pid = fatal.target != null ? fatal.target.providerId : currentTarget().providerId;
                String name = providerDisplayName(pid);
                logger.info("ai stop provider=" + pid + " reason=" + fatal.reason);
                host.stopped(fatal.reason, name, fatal.detail, fallbackStopText(fatal.reason, name, fatal.detail));
                synchronized (pause) { pause.notifyAll(); }
                synchronized (urgentMonitor) { urgentMonitor.notifyAll(); }
            }
        } catch (InterruptedException ignored) {
            // stopped
        } finally {
            synchronized (stateLock) {
                if (urgentFlight == uf) urgentFlight = null;
                if (extraUrgentFlight == uf) extraUrgentFlight = null;
            }
            unregisterOrphanThread(uf.thread);
            notifyOwnerIfEndingDone();
            synchronized (urgentMonitor) { urgentMonitor.notifyAll(); }
            synchronized (pause) { pause.notifyAll(); }
            releaseCacheSlot(slot);
        }
    }

    private void part(int from, int to, int emptyDepth, boolean urgentSmall, boolean forceSpare)
            throws InterruptedException, FatalStop, TransientBatchFailure, SeekAbortedRetry, WaitSwitchRequested {
        part(from, to, emptyDepth, urgentSmall, forceSpare, MAX_BATCH_FAILURES_BEFORE_SKIP);
    }

    private void part(int from, int to, int emptyDepth, boolean urgentSmall, boolean forceSpare, int maxAttempts)
            throws InterruptedException, FatalStop, TransientBatchFailure, SeekAbortedRetry, WaitSwitchRequested {
        Map<Integer, String> got = null;
        boolean blocked = false;
        try {
            got = ask(from, to, urgentSmall, forceSpare, maxAttempts);
        } catch (Gemini.Failure e) {
            if (!e.blocked() && !e.tooLarge()) throw mapFatal(e, currentTarget());
            blocked = true;
        }
        if (got == null || got.isEmpty()) {
            if (stop) throw new InterruptedException();
            if (!blocked) {
                int succ;
                synchronized (stateLock) { succ = successRequests; }
                if (emptyDepth >= 1) {
                    // Never succeeded at all (model cannot output JSON) -> stop early;
                    // Mid-movie empty/truncated response -> treat as transient & recover.
                    if (succ == 0) {
                        throw new FatalStop(StopReason.FAILED, "empty response", currentTarget());
                    }
                    throw new TransientBatchFailure("incomplete_response", 0, currentTarget());
                }
            }
            if (to - from <= 1) {
                synchronized (stateLock) { done.set(from); }
                return;
            }
            int half = (from + to) / 2;
            int nextDepth = blocked ? emptyDepth : emptyDepth + 1;
            part(from, half, nextDepth, urgentSmall, forceSpare, maxAttempts);
            part(half, to, nextDepth, urgentSmall, forceSpare, maxAttempts);
            return;
        }
        List<Integer> missing = new ArrayList<>();
        for (int i = from; i < to; i++) if (!got.containsKey(i)) missing.add(i);
        keep(got);
        if (missing.isEmpty()) return;
        for (int[] r : Plan.runs(missing)) {            // once more, then the original stays (with spare retry on replay)
            if (stop) throw new InterruptedException();
            try {
                Map<Integer, String> retryGot = ask(r[0], r[1], true, forceSpare, maxAttempts);
                retryGot.keySet().retainAll(missing);
                if (!retryGot.isEmpty()) keep(retryGot);
            } catch (SeekAbortedRetry sar) {
                // Leave remaining missing lines unmarked so they are backfilled later
                throw sar;
            } catch (WaitSwitchRequested wsr) {
                throw wsr;
            } catch (Gemini.Failure e) {
                if (!e.blocked() && !e.tooLarge()) throw mapFatal(e, currentTarget());
            } catch (TransientBatchFailure ignored) {
                // Keep what we already got; record remaining missing lines for spare retry when replayed
            }
        }
        synchronized (stateLock) {
            for (int i : missing) {
                done.set(i);
                if (!chinese.containsKey(i)) {
                    missingRetried.set(i);
                }
            }
        }
    }

    private Map<Integer, String> ask(int from, int to, boolean urgentSmall, boolean forceSpare, int maxAttempts)
            throws Gemini.Failure, InterruptedException, FatalStop, TransientBatchFailure, SeekAbortedRetry, WaitSwitchRequested {
        final long startSeekGen = seekGeneration;
        List<String[]> before = new ArrayList<>();
        synchronized (stateLock) {
            for (int i = Math.max(0, from - 12); i < from; i++)
                if (chinese.containsKey(i)) before.add(new String[] {cues.get(i).text, chinese.get(i)});
        }
        ProviderTarget curTarget = currentTarget();
        String curProviderId = curTarget.providerId;
        String curModel = curTarget.model;
        boolean isGemini = "gemini".equals(curProviderId);
        boolean hasDistinctSpare = isGemini && !Gemini.SPARE.equals(curModel);
        boolean isSpent;
        synchronized (stateLock) { isSpent = spent; }

        String use;
        boolean probingMain = false;
        if (isGemini && (isSpent || forceSpare)) {
            use = Gemini.SPARE;
        } else if (hasDistinctSpare) {
            long nowMs = timeSource.nowMs();
            synchronized (GEMINI_HEALTH_LOCK) {
                if (geminiMainUnstableUntilMs == 0L) {
                    use = curModel;
                } else if (nowMs < geminiMainUnstableUntilMs) {
                    use = Gemini.SPARE;
                } else if (!urgentSmall && !geminiMainProbeInFlight) {
                    geminiMainProbeInFlight = true;
                    probingMain = true;
                    use = curModel;
                } else {
                    use = Gemini.SPARE;
                }
            }
            // Retry-After is per-model: if the chosen model is in Retry-After and the other Gemini model is ready earlier, use it
            long raUse = retryAfterUntil(curProviderId, use, urgentSmall);
            if (raUse > nowMs) {
                String alt = Gemini.SPARE.equals(use) ? curModel : Gemini.SPARE;
                long raAlt = retryAfterUntil(curProviderId, alt, urgentSmall);
                if (raAlt < raUse) {
                    if (probingMain) { clearGeminiProbeInFlight(); probingMain = false; }
                    use = alt;
                }
            }
        } else {
            use = curModel;
        }

        int limit = Math.max(1, maxAttempts);
        String lastReason = "io_error";
        try {
            for (int attempt = 0; attempt < limit; attempt++) {
                if (stop) throw new InterruptedException();
                if (attempt > 0 && hasUserSeekedAway(from, to, startSeekGen)) {
                    throw new SeekAbortedRetry();
                }
                long nowBefore = timeSource.nowMs();
                long preRaLeft = retryAfterUntil(curProviderId, use, urgentSmall) - nowBefore;
                if (preRaLeft > AUTO_SWITCH_WAIT_THRESHOLD_MS
                        && hasAnotherAvailableTarget(curTarget, urgentSmall, nowBefore)) {
                    throw new WaitSwitchRequested(curTarget, nowBefore + preRaLeft, "retry_after");
                }
                if (preRaLeft > 0) {
                    waitRetryInAsk(preRaLeft, from, to, startSeekGen);
                }
                if (stop) throw new InterruptedException();
                checkRequestCaps();

                String modelTag = (isGemini && Gemini.SPARE.equals(use)) ? "spare" : "main";
                int timeoutMs = readTimeoutMs(curProviderId, urgentSmall, attempt);
                long t0 = timeSource.nowMs();
                long waitMs = 0L;
                try {
                    Map<Integer, String> res = request(curTarget, use, before, from, texts(from, to),
                            texts(to, Math.min(cues.size(), to + 5)), timeoutMs);
                    long elapsed = Math.max(0L, timeSource.nowMs() - t0);
                    if (res == null || res.isEmpty()) {
                        recordFailure();
                        logger.info("ai req provider=" + curProviderId + " model=" + modelTag + " range=" + from + "-" + to
                                + " attempt=" + (attempt + 1) + " ms=" + elapsed + " result=empty");
                        return res == null ? new HashMap<>() : res;
                    }
                    recordSuccess();
                    clearRetryAfter(curProviderId, use);
                    if (hasDistinctSpare && !Gemini.SPARE.equals(use)) {
                        markGeminiMainHealthy();
                        probingMain = false;
                    }
                    logger.info("ai req provider=" + curProviderId + " model=" + modelTag + " range=" + from + "-" + to
                            + " attempt=" + (attempt + 1) + " ms=" + elapsed + " result=ok");
                    return res;
                } catch (Gemini.Failure e) {
                    if (isThreadAborted(Thread.currentThread())) {
                        throw new InterruptedException();
                    }
                    long elapsed = Math.max(0L, timeSource.nowMs() - t0);
                    if (e.blocked() || e.tooLarge()) {
                        // Content safety or context-too-large response: handled by halving batch in part()
                        if (e.blocked()) recordSuccess();
                        clearRetryAfter(curProviderId, use);
                        if (hasDistinctSpare && !Gemini.SPARE.equals(use)) {
                            markGeminiMainHealthy();
                            probingMain = false;
                        }
                        logger.info("ai req provider=" + curProviderId + " model=" + modelTag + " range=" + from + "-" + to
                                + " attempt=" + (attempt + 1) + " ms=" + elapsed + " result=" + (e.tooLarge() ? "too_large" : "blocked"));
                        throw e;
                    }
                    int fails = recordFailure();
                    String resTag = "http_" + e.http + (e.code != null && !e.code.isEmpty() ? "_" + e.code : "");
                    logger.info("ai req provider=" + curProviderId + " model=" + modelTag + " range=" + from + "-" + to
                            + " attempt=" + (attempt + 1) + " ms=" + elapsed + " result=" + resTag);

                    if (e.place() || e.badKey() || e.http == 402 || e.modelNotFound()) {
                        throw mapFatal(e, curTarget);
                    }
                    if (e.dailyQuota()) {
                        if (isGemini && !use.equals(Gemini.SPARE)) {
                            synchronized (stateLock) { spent = true; }
                            isSpent = true;
                            if (probingMain) { clearGeminiProbeInFlight(); probingMain = false; }
                            use = Gemini.SPARE;
                            if (attempt + 1 < limit) {
                                notifySpareModelIfWaiting(curProviderId);
                            }
                            continue; // immediate fallback to spare model
                        }
                        throw mapFatal(e, curTarget);
                    }
                    if (!e.busy()) {
                        throw mapFatal(e, curTarget);
                    }
                    if (e.http >= 500 && hasDistinctSpare && !Gemini.SPARE.equals(use)) {
                        markGeminiMainUnstable(timeSource.nowMs());
                        probingMain = false;
                    }
                    lastReason = resTag;
                    if (e.wait > 0) {
                        recordRetryAfter(curProviderId, use, e.wait, e.http == 503);
                    }
                    if (hasUserSeekedAway(from, to, startSeekGen)) {
                        throw new SeekAbortedRetry();
                    }
                    if (attempt + 1 >= limit || (limit > 1 && fails >= MAX_FAILED_REQUESTS)) {
                        throw new TransientBatchFailure(lastReason, 0, curTarget);
                    }
                    if (isGemini && !use.equals(Gemini.SPARE)) {
                        if (probingMain) { clearGeminiProbeInFlight(); probingMain = false; }
                        use = Gemini.SPARE; // immediate retry with spare model (main's Retry-After does not block spare)
                        long nowFail = timeSource.nowMs();
                        long spareRaLeft = retryAfterUntil(curProviderId, use, urgentSmall) - nowFail;
                        if (spareRaLeft > AUTO_SWITCH_WAIT_THRESHOLD_MS
                                && hasAnotherAvailableTarget(curTarget, urgentSmall, nowFail)) {
                            throw new WaitSwitchRequested(curTarget, nowFail + spareRaLeft, lastReason);
                        }
                        notifySpareModelIfWaiting(curProviderId);
                        if (spareRaLeft > 0) waitRetryInAsk(spareRaLeft, from, to, startSeekGen);
                        continue;
                    }
                    if (hasDistinctSpare && !forceSpare && !isSpent && Gemini.SPARE.equals(use)) {
                        use = curModel; // spare failed: alternate back to main model (spare's Retry-After does not block main)
                        long mainRaLeft = retryAfterUntil(curProviderId, use, urgentSmall) - timeSource.nowMs();
                        if (mainRaLeft > 0) {
                            waitMs = mainRaLeft;
                        } else if (attempt == 0) {
                            waitMs = 0L;
                        } else {
                            waitMs = (e.http == 429 ? 30 : (5 << Math.max(0, attempt - 1))) * 1000L;
                        }
                    } else {
                        long raLeft = retryAfterUntil(curProviderId, use, urgentSmall) - timeSource.nowMs();
                        if (raLeft > 0) {
                            waitMs = raLeft;
                        } else if (!isGemini && attempt == 0) {
                            waitMs = 0L; // non-Gemini 1st retry: no wait
                        } else {
                            waitMs = (e.http == 429 ? 30 : (5 << Math.max(0, attempt - 1))) * 1000L;
                        }
                    }
                } catch (IOException e) {
                    if (isThreadAborted(Thread.currentThread()) || (stop && Thread.currentThread().isInterrupted())) {
                        throw new InterruptedException();
                    }
                    long elapsed = Math.max(0L, timeSource.nowMs() - t0);
                    int fails = recordFailure();
                    boolean isTimeout = e instanceof SocketTimeoutException
                            || (e.getMessage() != null && e.getMessage().toLowerCase(java.util.Locale.ROOT).contains("timed out"));
                    lastReason = isTimeout ? "timeout" : "io_error";
                    logger.info("ai req provider=" + curProviderId + " model=" + modelTag + " range=" + from + "-" + to
                            + " attempt=" + (attempt + 1) + " ms=" + elapsed + " result=" + lastReason);

                    if (hasDistinctSpare && !Gemini.SPARE.equals(use)) {
                        markGeminiMainUnstable(timeSource.nowMs());
                        probingMain = false;
                    }
                    if (hasUserSeekedAway(from, to, startSeekGen)) {
                        throw new SeekAbortedRetry();
                    }
                    if (attempt + 1 >= limit || (limit > 1 && fails >= MAX_FAILED_REQUESTS)) {
                        throw new TransientBatchFailure(lastReason, 0, curTarget);
                    }
                    if (isGemini && !use.equals(Gemini.SPARE)) {
                        use = Gemini.SPARE; // immediate retry with spare model on timeout/disconnect
                        notifySpareModelIfWaiting(curProviderId);
                        continue;
                    }
                    if (hasDistinctSpare && !forceSpare && !isSpent && Gemini.SPARE.equals(use)) {
                        use = curModel; // spare failed: alternate back to main model
                        waitMs = ((attempt == 0) ? 0 : (5 << Math.max(0, attempt - 1))) * 1000L;
                    } else if (!isGemini && attempt == 0) {
                        waitMs = 0L; // non-Gemini 1st retry: no wait
                    } else {
                        waitMs = (5L << Math.max(0, attempt - 1)) * 1000L;
                    }
                } catch (JSONException e) {
                    long elapsed = Math.max(0L, timeSource.nowMs() - t0);
                    int fails = recordFailure();
                    lastReason = "incomplete_json";
                    logger.info("ai req provider=" + curProviderId + " model=" + modelTag + " range=" + from + "-" + to
                            + " attempt=" + (attempt + 1) + " ms=" + elapsed + " result=incomplete_json");
                    if (hasUserSeekedAway(from, to, startSeekGen)) {
                        throw new SeekAbortedRetry();
                    }
                    if (attempt + 1 >= limit || (limit > 1 && fails >= MAX_FAILED_REQUESTS)) {
                        throw new TransientBatchFailure(lastReason, 0, curTarget);
                    }
                    waitMs = ((!isGemini && attempt == 0) ? 0 : (5 << Math.max(0, attempt - 1))) * 1000L;
                }
                if (waitMs > AUTO_SWITCH_WAIT_THRESHOLD_MS) {
                    long nowWait = timeSource.nowMs();
                    if (hasAnotherAvailableTarget(curTarget, urgentSmall, nowWait)) {
                        throw new WaitSwitchRequested(curTarget, nowWait + waitMs, lastReason);
                    }
                }
                if (waitMs > 0) waitRetryInAsk(waitMs, from, to, startSeekGen);
            }
            throw new TransientBatchFailure(lastReason, 0, curTarget);
        } finally {
            if (probingMain) clearGeminiProbeInFlight();
        }
    }

    static int maxSuccessRequestsFor(String providerId, int cueCount) {
        if (AiClient.isLocalProvider(providerId)) return Integer.MAX_VALUE;
        int estimated = (Math.max(1, cueCount) + Plan.REST - 1) / Plan.REST;
        return Math.max(MAX_SUCCESS_REQUESTS, estimated * 3 + 20);
    }

    private void checkRequestCaps() throws FatalStop {
        synchronized (stateLock) {
            int cap = maxSuccessRequestsFor(currentTarget().providerId, cues.size());
            if (successRequests >= cap) {
                throw new FatalStop(StopReason.FAILED, "too many", currentTarget());
            }
        }
    }

    private void recordSuccess() {
        synchronized (stateLock) {
            successRequests++;
            failedRequests = 0;
        }
    }

    private int recordFailure() {
        synchronized (stateLock) { return ++failedRequests; }
    }

    private static FatalStop mapFatal(Gemini.Failure e, ProviderTarget target) {
        StopReason r = e.place() ? StopReason.REGION_BLOCKED
                : e.badKey() ? StopReason.BAD_KEY
                : e.dailyQuota() ? StopReason.QUOTA_EXCEEDED
                : e.http == 402 ? StopReason.BILLING_REQUIRED
                : e.modelNotFound() ? StopReason.MODEL_UNAVAILABLE
                : e.http == 429 ? StopReason.RATE_LIMITED
                : StopReason.FAILED;
        String detail = (e.http + " " + (e.code == null ? "" : e.code)).trim();
        return new FatalStop(r, detail, target);
    }

    private static String fallbackStopText(StopReason r, String name, String detail) {
        if (r == StopReason.BAD_KEY) return name + " API Key invalid";
        if (r == StopReason.QUOTA_EXCEEDED) return name + " daily quota reached";
        if (r == StopReason.REGION_BLOCKED) return name + " is not available in this region";
        if (r == StopReason.BILLING_REQUIRED) return name + " billing required";
        if (r == StopReason.RATE_LIMITED) return name + " rate limit reached";
        if (r == StopReason.UNREACHABLE) return "Cannot reach " + name;
        return detail == null || detail.isEmpty() ? name + " translation failed"
                : name + " translation failed (" + detail + ")";
    }

    /** Apart, so that a test can answer in the AI's place (legacy 5-arg hook). */
    Map<Integer, String> request(String use, List<String[]> before, int from, List<String> lines, List<String> after)
            throws IOException, JSONException {
        Integer tl = REQUEST_TIMEOUT_TL.get();
        int timeoutMs = tl != null ? tl : AiClient.DEFAULT_READ_TIMEOUT_MS;
        ProviderTarget t = REQUEST_TARGET_TL.get();
        String pid = t != null ? t.providerId : providerId;
        String pkey = t != null ? t.key : key;
        String pep = t != null ? t.endpoint : endpoint;
        return AiClient.translate(pid, pkey, use, pep, to, show, before, from, lines, after, timeoutMs, audioLang, audioLangConfident);
    }

    /** Timeout-aware hook so tests can inspect per-batch readTimeoutMs while legacy tests still override 5-arg request(). */
    Map<Integer, String> request(String use, List<String[]> before, int from, List<String> lines, List<String> after, int readTimeoutMs)
            throws IOException, JSONException {
        REQUEST_TIMEOUT_TL.set(readTimeoutMs);
        try {
            return request(use, before, from, lines, after);
        } finally {
            REQUEST_TIMEOUT_TL.remove();
        }
    }

    /** Provider-aware hook for multi-AI auto-fallback tests while preserving compatibility with legacy request() overrides. */
    Map<Integer, String> request(ProviderTarget target, String use, List<String[]> before, int from, List<String> lines, List<String> after, int readTimeoutMs)
            throws IOException, JSONException {
        REQUEST_TARGET_TL.set(target);
        try {
            return request(use, before, from, lines, after, readTimeoutMs);
        } finally {
            REQUEST_TARGET_TL.remove();
        }
    }

    void rest(long ms) throws InterruptedException {
        synchronized (pause) {
            if (!stop && ms > 0) timeSource.waitOn(pause, ms);
        }
    }

    private List<String> texts(int from, int to) {
        List<String> t = new ArrayList<>();
        for (int i = from; i < to; i++) t.add(cues.get(i).text);
        return t;
    }

    /** Package-private hook so tests can deterministically synchronize concurrent keep() calls. */
    void afterKeepStateUpdate() {}

    /** Package-private hook so tests can deterministically simulate disk write failures. */
    void writeCache(Map<Integer, String> snapshot) throws IOException, JSONException {
        JSONObject lines = new JSONObject();
        for (Map.Entry<Integer, String> e : snapshot.entrySet()) lines.put(e.getKey().toString(), e.getValue());
        File half = new File(file.getPath() + ".new");
        File parent = file.getParentFile();
        if (parent != null) parent.mkdirs();
        JSONObject root = new JSONObject().put("count", cues.size()).put("lines", lines);
        AiClient.RestoreMode rm = restoreMode();
        if (rm == AiClient.RestoreMode.CONFIRMED) {
            root.put("restore", true).put("restoreMode", "confirmed");
        } else if (rm == AiClient.RestoreMode.CONDITIONAL) {
            root.put("restore", true).put("restoreMode", "conditional");
        }
        Files.write(half.toPath(), root.toString().getBytes(StandardCharsets.UTF_8));
        Files.move(half.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING);
    }

    private void keep(Map<Integer, String> got) {
        if (got == null || got.isEmpty()) return;
        Map<Integer, String> cleaned = cleanBatch(got);
        synchronized (stateLock) {
            for (Map.Entry<Integer, String> e : cleaned.entrySet()) {
                int idx = e.getKey();
                if (!chinese.containsKey(idx)) {
                    chinese.put(idx, e.getValue());
                    stateVersion++;
                    dirty = true;
                }
                done.set(idx);
                skipped.clear(idx);
                missingRetried.clear(idx);
            }
        }
        afterKeepStateUpdate();
        flushCache();
        if (stop) {
            // Old ended Translator must NEVER update its own UI; instead, hand off directly
            // to any active Translator currently using the same cache file.
            Translator liveOwner = null;
            CacheSlot slot = cacheSlot;
            if (slot != null) {
                synchronized (slot.ownerLock) {
                    if (slot.activeOwner != null && slot.activeOwner != this && !slot.activeOwner.stop) {
                        liveOwner = slot.activeOwner;
                    }
                }
            }
            if (liveOwner != null) {
                liveOwner.receiveLateTranslations(got, cues.size());
            }
            return;
        }
        deliverToHost();
    }

    /** Receives late translations from an ended Translator on the same cache file without overwriting newer lines. */
    private void receiveLateTranslations(Map<Integer, String> incoming, int sourceCueCount) {
        if (stop || incoming == null || incoming.isEmpty() || sourceCueCount != cues.size()) return;
        Map<Integer, String> cleaned = cleanBatch(incoming);
        boolean added = false;
        synchronized (stateLock) {
            for (Map.Entry<Integer, String> e : cleaned.entrySet()) {
                int idx = e.getKey();
                if (idx < 0 || idx >= cues.size()) continue;
                if (!chinese.containsKey(idx)) {
                    chinese.put(idx, e.getValue());
                    stateVersion++;
                    dirty = true;
                    added = true;
                }
                done.set(idx);
                skipped.clear(idx);
                missingRetried.clear(idx);
            }
        }
        if (added) {
            flushCache();
            deliverToHost();
        }
    }

    private Object ioLock() {
        CacheSlot slot = cacheSlot;
        return slot != null ? slot.ioLock : fileLock;
    }

    private Map<Integer, String> readDiskLinesLocked() {
        Map<Integer, String> disk = new HashMap<>();
        if (!file.exists()) return disk;
        try {
            JSONObject o = new JSONObject(new String(Files.readAllBytes(file.toPath()), StandardCharsets.UTF_8));
            if (o.getInt("count") != cues.size()) return disk;
            if (!isCacheCompatible(o, restoreMode())) return disk;
            JSONObject lines = o.getJSONObject("lines");
            for (Iterator<String> k = lines.keys(); k.hasNext(); ) {
                String i = k.next();
                disk.put(Integer.parseInt(i), lines.getString(i));
            }
        } catch (IOException | JSONException | NumberFormatException ignored) {
        }
        return disk;
    }

    /** Writes the latest merged snapshot under shared per-file ioLock; never overwrites newer translations. */
    private boolean flushCache() {
        synchronized (ioLock()) {
            long ver;
            Map<Integer, String> snapshot;
            boolean ended;
            synchronized (stateLock) {
                if (!dirty && savedVersion >= stateVersion) return true;
                if (chinese.isEmpty()) {
                    dirty = false;
                    savedVersion = stateVersion;
                    return true;
                }
                ver = stateVersion;
                snapshot = new HashMap<>(chinese);
                ended = stop;
            }
            try {
                Map<Integer, String> merged = readDiskLinesLocked();
                if (ended) {
                    // Stopped Translator merges strictly via putIfAbsent so it never overwrites a newer Translator.
                    for (Map.Entry<Integer, String> e : snapshot.entrySet()) {
                        merged.putIfAbsent(e.getKey(), e.getValue());
                    }
                } else {
                    merged.putAll(snapshot);
                }
                writeCache(merged);
                synchronized (stateLock) {
                    if (ver > savedVersion) savedVersion = ver;
                    if (savedVersion >= stateVersion) dirty = false;
                }
                return true;
            } catch (IOException | JSONException e) {
                synchronized (stateLock) {
                    dirty = true;
                }
                lastSaveErrorType = e.getClass().getSimpleName();
                return false;
            }
        }
    }

    /** Delivers the latest snapshot to host monotonically under hostLock without holding stateLock. */
    private void deliverToHost() {
        synchronized (hostLock) {
            if (stop) return;
            long ver;
            Map<Integer, String> snapshot;
            synchronized (stateLock) {
                if (chinese.isEmpty() || stateVersion <= lastDeliveredVersion) return;
                ver = stateVersion;
                snapshot = new HashMap<>(chinese);
            }
            lastDeliveredVersion = ver;
            if (!stop) host.translated(snapshot);
        }
    }

    /** Retries unsaved cache writes up to 3 times before thread exit; logs a privacy-safe warning if still failing. */
    private void flushPendingOnExit() {
        boolean needsSave;
        synchronized (stateLock) { needsSave = dirty || savedVersion < stateVersion; }
        if (!needsSave) return;
        for (int attempt = 0; attempt < MAX_FINAL_SAVE_RETRIES; attempt++) {
            if (flushCache()) return;
            if (attempt + 1 < MAX_FINAL_SAVE_RETRIES && timeSource == SYSTEM_TIME) {
                try { Thread.sleep(50L * (attempt + 1)); } catch (InterruptedException ignored) { break; }
            }
        }
        boolean stillDirty;
        int count;
        synchronized (stateLock) {
            stillDirty = dirty || savedVersion < stateVersion;
            count = chinese.size();
        }
        if (stillDirty) {
            String err = lastSaveErrorType != null ? lastSaveErrorType : "unknown";
            logger.warn("ai cache save failed retries=" + MAX_FINAL_SAVE_RETRIES + " count=" + count + " error=" + err);
        }
    }

    private Map<Integer, String> cleanBatch(Map<Integer, String> batch) {
        if (batch == null || batch.isEmpty()) return java.util.Collections.emptyMap();
        return ("zh".equals(to) || "zh-TW".equals(to)) ? Traditional.cleanBatch(batch) : batch;
    }

    private void load() {
        if (!file.exists()) return;
        synchronized (ioLock()) {
            try {
                JSONObject o = new JSONObject(new String(Files.readAllBytes(file.toPath()), StandardCharsets.UTF_8));
                if (o.getInt("count") != cues.size()) return;               // another version of the subtitle
                if (!isCacheCompatible(o, restoreMode())) return;           // re-translate old cache when restore mode differs
                JSONObject lines = o.getJSONObject("lines");
                Map<Integer, String> raw = new HashMap<>();
                for (Iterator<String> k = lines.keys(); k.hasNext(); ) {
                    String i = k.next();
                    raw.put(Integer.parseInt(i), lines.getString(i));
                }
                Map<Integer, String> cleaned = cleanBatch(raw);
                synchronized (stateLock) {
                    boolean added = false;
                    for (Map.Entry<Integer, String> e : cleaned.entrySet()) {
                        int idx = e.getKey();
                        if (!chinese.containsKey(idx)) added = true;
                        chinese.put(idx, e.getValue());
                        done.set(idx);
                    }
                    if (added) {
                        stateVersion++;
                        if (!dirty) savedVersion = stateVersion;
                    }
                }
            } catch (IOException | JSONException | NumberFormatException e) {
                synchronized (stateLock) {
                    chinese.clear();
                    done.clear();
                }
            }
        }
    }
}
