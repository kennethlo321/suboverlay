package com.suboverlay;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.UiModeManager;
import android.content.BroadcastReceiver;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.res.Configuration;
import android.graphics.PixelFormat;
import android.media.AudioAttributes;
import android.media.AudioManager;
import android.media.AudioPlaybackConfiguration;
import android.media.MediaMetadata;
import android.media.session.MediaController;
import android.media.session.MediaSession;
import android.media.session.MediaSessionManager;
import android.media.session.PlaybackState;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.PowerManager;
import android.os.SystemClock;
import android.provider.Settings;
import android.service.notification.NotificationListenerService;
import android.util.Log;
import android.view.Gravity;
import android.view.WindowManager;
import java.io.File;
import java.io.IOException;
import java.net.SocketException;
import java.net.UnknownHostException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.BooleanSupplier;
import org.json.JSONException;
import org.json.JSONObject;

/**
 * Draws the subtitle over the Emby app, in time with it. Android only lets a notification listener read what another
 * app is playing, which is the one reason this is one: it never looks at a notification.
 */
public class CaptionService extends NotificationListenerService implements SharedPreferences.OnSharedPreferenceChangeListener {

    private static final String TAG = "SubOverlay";
    private static final int TRIES = 6;                 // the server hears about a new video a few seconds late
    static final long MIN_VIDEO_DURATION_MS = 180_000L;     // skip <3 min music/shorts/trailers
    static final long MUSIC_MAX_DURATION_MS = 600_000L;     // skip 3-10 min tracks with artist+album+track#
    static final long DURATION_SKIP_RECHECK_MS = 5_000L;    // low-freq recheck when Other Players skips <3 min
    private static final long LONG_PAUSE_MS = 30_000L;              // slow poll + pause AI after 30s pause
    private static final long FIND_DEBOUNCE_MS = 2_500L;            // avoid burning API/quota on quick video flips
    private static final long TRANSLATE_WARMUP_MS = 15_000L;        // translate first batch immediately, wait 15s for bulk
    static final long AUTO_ONLINE_BUDGET_MS = 20_000L;              // max wait for online search+download+sync before starting AI
    static final long IMAGE_SUB_POLL_MS = 4_000L;                   // poll Emby/Jellyfin active subtitle track within 5s
    static final long NOTICE_DURATION_MS = 5_000L;
    static final String PREF_PIP_SUBS = "pip_subs";

    /**
     * Small LRU in-memory cache for parsed local subtitle files, keyed by absolute path and validated
     * against file size and lastModified timestamp. Deduplicates concurrent parses of the same file
     * version while letting cancelled callers abort immediately.
     */
    static final class SubtitleFileCache {
        static final int DEFAULT_MAX_ENTRIES = 3;
        private static final long TOUCH_INTERVAL_MS = 60_000L;

        interface FileParser {
            List<Srt.Cue> parse(File file) throws IOException;
        }

        static final FileParser DEFAULT_PARSER = file ->
                Srt.parse(new String(Files.readAllBytes(file.toPath()), StandardCharsets.UTF_8));

        static final class LoadResult {
            final List<Srt.Cue> cues;
            final boolean fromMemory;

            LoadResult(List<Srt.Cue> cues, boolean fromMemory) {
                this.cues = cues;
                this.fromMemory = fromMemory;
            }
        }

        private static final class CachedCues {
            final long size;
            long lastModified;
            final List<Srt.Cue> cues;

            CachedCues(long size, long lastModified, List<Srt.Cue> cues) {
                this.size = size;
                this.lastModified = lastModified;
                this.cues = cues;
            }
        }

        private static final class FileVersion {
            final String path;
            final long size;
            final long lastModified;

            FileVersion(String path, long size, long lastModified) {
                this.path = path;
                this.size = size;
                this.lastModified = lastModified;
            }

            @Override public boolean equals(Object o) {
                if (this == o) return true;
                if (!(o instanceof FileVersion)) return false;
                FileVersion other = (FileVersion) o;
                return size == other.size && lastModified == other.lastModified && path.equals(other.path);
            }

            @Override public int hashCode() {
                int h = path.hashCode();
                h = 31 * h + Long.hashCode(size);
                h = 31 * h + Long.hashCode(lastModified);
                return h;
            }
        }

        private static final class InFlight {
            final long size;
            final long lastModified;
            long updatedLastModified;
            boolean done;
            boolean empty;
            List<Srt.Cue> cues;

            InFlight(long size, long lastModified) {
                this.size = size;
                this.lastModified = lastModified;
                this.updatedLastModified = lastModified;
            }
        }

        private final int maxEntries;
        private final FileParser parser;
        private final Object lock = new Object();
        private final LinkedHashMap<String, CachedCues> entries;
        private final Map<FileVersion, InFlight> inFlight = new HashMap<>();
        private long generation;

        SubtitleFileCache(int maxEntries) {
            this(maxEntries, DEFAULT_PARSER);
        }

        SubtitleFileCache(int maxEntries, FileParser parser) {
            this.maxEntries = Math.max(1, maxEntries);
            this.parser = parser == null ? DEFAULT_PARSER : parser;
            this.entries = new LinkedHashMap<String, CachedCues>(this.maxEntries + 1, 0.75f, true) {
                @Override protected boolean removeEldestEntry(Map.Entry<String, CachedCues> eldest) {
                    return size() > SubtitleFileCache.this.maxEntries;
                }
            };
        }

        LoadResult load(File file, BooleanSupplier isCancelled) throws IOException, InterruptedException {
            if (file == null) return null;
            String key = file.getAbsolutePath();
            while (true) {
                if ((isCancelled != null && isCancelled.getAsBoolean()) || Thread.currentThread().isInterrupted()) {
                    throw new InterruptedException("cancelled");
                }
                long size;
                long mtime;
                long startGen;
                FileVersion versionKey = null;
                InFlight waitFor = null;
                InFlight mine = null;
                synchronized (lock) {
                    if (!file.exists()) {
                        entries.remove(key);
                        return null;
                    }
                    size = file.length();
                    mtime = file.lastModified();
                    if (size <= 0L) {
                        entries.remove(key);
                        return null;
                    }
                    CachedCues hit = entries.get(key);
                    if (hit != null) {
                        if (hit.size == size && hit.lastModified == mtime) {
                            long now = System.currentTimeMillis();
                            if (now - mtime >= TOUCH_INTERVAL_MS || mtime > now) {
                                file.setLastModified(now);
                                hit.lastModified = file.lastModified();
                            }
                            return new LoadResult(new ArrayList<>(hit.cues), true);
                        }
                        entries.remove(key);
                    }
                    versionKey = new FileVersion(key, size, mtime);
                    InFlight existing = inFlight.get(versionKey);
                    if (existing != null && !existing.done) {
                        waitFor = existing;
                        startGen = generation;
                    } else {
                        mine = new InFlight(size, mtime);
                        inFlight.put(versionKey, mine);
                        startGen = generation;
                    }
                }

                if (waitFor != null) {
                    synchronized (lock) {
                        while (!waitFor.done) {
                            if ((isCancelled != null && isCancelled.getAsBoolean())
                                    || Thread.currentThread().isInterrupted()) {
                                throw new InterruptedException("cancelled");
                            }
                            lock.wait(250L);
                        }
                        if ((isCancelled != null && isCancelled.getAsBoolean())
                                || Thread.currentThread().isInterrupted()) {
                            throw new InterruptedException("cancelled");
                        }
                        if (waitFor.cues != null) {
                            if (file.exists() && file.length() == waitFor.size
                                    && file.lastModified() == waitFor.updatedLastModified) {
                                entries.get(key);
                                return new LoadResult(new ArrayList<>(waitFor.cues), true);
                            }
                        } else if (waitFor.empty) {
                            if (file.exists() && file.length() == waitFor.size
                                    && file.lastModified() == waitFor.lastModified) {
                                return null;
                            }
                        }
                    }
                    continue;
                }

                List<Srt.Cue> parsed = null;
                boolean parsedOk = false;
                try {
                    parsed = parser.parse(file);
                    parsedOk = true;
                } finally {
                    synchronized (lock) {
                        try {
                            if (inFlight.get(versionKey) == mine) {
                                inFlight.remove(versionKey);
                            }
                            if (parsedOk && parsed != null && !parsed.isEmpty()) {
                                List<Srt.Cue> snapshot = Collections.unmodifiableList(new ArrayList<>(parsed));
                                boolean sameFile = file.exists()
                                        && file.length() == size
                                        && file.lastModified() == mtime;
                                if (sameFile) {
                                    file.setLastModified(System.currentTimeMillis());
                                    long touchedMtime = file.lastModified();
                                    mine.updatedLastModified = touchedMtime;
                                    if (generation == startGen) {
                                        entries.put(key, new CachedCues(size, touchedMtime, snapshot));
                                    }
                                } else {
                                    mine.updatedLastModified = mtime;
                                }
                                mine.cues = snapshot;
                            } else if (parsedOk) {
                                mine.empty = true;
                            }
                        } finally {
                            mine.done = true;
                            lock.notifyAll();
                        }
                    }
                }
                if (parsed == null || parsed.isEmpty()) return null;
                if ((isCancelled != null && isCancelled.getAsBoolean()) || Thread.currentThread().isInterrupted()) {
                    throw new InterruptedException("cancelled");
                }
                return new LoadResult(new ArrayList<>(mine.cues), false);
            }
        }

        void put(File file, List<Srt.Cue> cues) {
            if (file == null) return;
            String key = file.getAbsolutePath();
            if (cues == null || cues.isEmpty()) {
                synchronized (lock) {
                    entries.remove(key);
                }
                return;
            }
            List<Srt.Cue> snapshot = Collections.unmodifiableList(new ArrayList<>(cues));
            synchronized (lock) {
                if (!file.exists()) {
                    entries.remove(key);
                    return;
                }
                long size = file.length();
                long mtime = file.lastModified();
                if (size <= 0L) {
                    entries.remove(key);
                    return;
                }
                entries.put(key, new CachedCues(size, mtime, snapshot));
            }
        }

        /** Updates disk lastModified while keeping a matching memory entry in sync. */
        void touch(File file, long nowMs) {
            if (file == null) return;
            String key = file.getAbsolutePath();
            synchronized (lock) {
                if (!file.exists()) {
                    entries.remove(key);
                    return;
                }
                CachedCues hit = entries.get(key);
                if (hit != null) {
                    long curSize = file.length();
                    long curMtime = file.lastModified();
                    if (curSize == hit.size && curMtime == hit.lastModified) {
                        file.setLastModified(nowMs);
                        hit.lastModified = file.lastModified();
                        return;
                    }
                    entries.remove(key);
                }
                file.setLastModified(nowMs);
            }
        }

        void invalidate(File file) {
            if (file == null) return;
            String key = file.getAbsolutePath();
            synchronized (lock) {
                entries.remove(key);
            }
        }

        void clear() {
            synchronized (lock) {
                entries.clear();
                generation++;
                lock.notifyAll();
            }
        }

        void wakeWaiters() {
            synchronized (lock) {
                lock.notifyAll();
            }
        }

        int size() {
            synchronized (lock) {
                return entries.size();
            }
        }
    }

    static final SubtitleFileCache SUBTITLE_CACHE = new SubtitleFileCache(SubtitleFileCache.DEFAULT_MAX_ENTRIES);

    /** Deduplicates identical top status notices within a 60-second window. */
    static final class NoticeGate {
        static final long DEDUP_WINDOW_MS = 60_000L;
        private final Map<String, Long> lastShownMs = new HashMap<>();

        synchronized boolean shouldShow(String message, long nowMs) {
            if (message == null || message.trim().isEmpty()) return false;
            Long prev = lastShownMs.get(message);
            if (prev != null && nowMs - prev < DEDUP_WINDOW_MS) return false;
            lastShownMs.put(message, nowMs);
            return true;
        }

        synchronized void reset() {
            lastShownMs.clear();
        }
    }

    private final Handler main = new Handler(Looper.getMainLooper());
    private ExecutorService worker;
    private SharedPreferences prefs;
    private MediaSessionManager sessions;
    private MediaController player;
    private String activePkg;                           // package name of the active signed-in media player
    private CaptionView view;
    private int viewFixedHeightPx;
    private CaptionView subView;                        // independent secondary overlay when sub_pos is top/bottom or temp top
    private int subViewFixedHeightPx;
    private CaptionView noticeView;                     // dedicated top status banner (never replaces subtitles)
    private int noticeViewFixedHeightPx;
    private PhoneOverlayView phoneOverlay;              // single MATCH_PARENT overlay for phones/tablets (!useFixedOverlayHeight)
    private String video;                               // what is playing, as the player describes it
    private Info activeInfo;                            // current playing video's metadata & subtitle tracks
    private List<Srt.Cue> cues;                         // the original, which the translations follow
    private final Layer[] layers = new Layer[2];        // what is shown: a main line, and maybe a second language
    private String sourceLangCode;                      // detected/tagged language of cues (original track)
    private final List<Translator> translators = new ArrayList<>();
    private Translator mainTranslator;
    private Translator subTranslator;
    private boolean systemPaused;
    private boolean suppressMainForImageSub;
    private boolean subViewTempTop;
    private int lastPlayerSubtitleIndex = -1;
    private int lastPokedCurrent = -1;
    private long lastPokedPosMs = Long.MIN_VALUE;
    private boolean wasPlayerPaused;
    private volatile int current;                       // the line on screen, for the translator
    private final NoticeGate noticeGate = new NoticeGate();
    private final NoticePolicy.Session noticeSession = new NoticePolicy.Session(noticeGate);
    private String noticeViewText;
    private int noticeViewGravity = -1;
    private int noticeViewMarginY = -1;
    private Runnable pendingProgressNotice;
    private Runnable pendingNoticeHide;
    private OnlineWaitGate activeOnlineWaitGate;
    private Runnable pendingOnlineWaitTimeout;
    private volatile Thread activeOnlineUpgradeThread;
    private boolean kept;
    private Front front;
    private final Clock clock = new Clock();
    private volatile int load;                          // goes up with every new video: older answers are dropped
    private volatile Future<?> activeWorkerTask;
    private final java.util.concurrent.ConcurrentHashMap<String, Object> onlineDownloadLocks = new java.util.concurrent.ConcurrentHashMap<>();
    private volatile boolean screenOff;
    private boolean screenRegistered;
    private long pausedSince;
    private boolean serverClockMode;
    private boolean serverMetaNullMode;
    private boolean serverClockStopped;
    private String serverClockStoppedItemId;
    private boolean serverDiscoveryInFlight;
    private int serverDiscoveryMisses;
    private long serverDiscoveryNextMs;
    private boolean noServerPlaybackNotifiedForVideo;
    private final ServerClock serverClock = new ServerClock();
    private String serverItemId;
    private MediaClient serverClient;
    private boolean serverPollInFlight;
    private boolean serverPollPendingImmediate;
    private boolean serverPollPendingCheckItem;
    private AudioManager audioManager;
    private volatile boolean mediaAudioActive;
    private final AudioManager.AudioPlaybackCallback audioCallback = new AudioManager.AudioPlaybackCallback() {
        @Override public void onPlaybackConfigChanged(List<AudioPlaybackConfiguration> configs) {
            boolean active = hasMediaAudioConfig(configs) || isMusicActiveSafe();
            boolean prev = mediaAudioActive;
            mediaAudioActive = active;
            if (active && !prev) {
                serverClockStopped = false;
                serverClockStoppedItemId = null;
                check();
            } else if (!active && prev) {
                if (serverClockMode && serverItemId != null && !screenOff) {
                    main.removeCallbacks(serverPoll);
                    main.postDelayed(serverPoll, 600L);
                }
            }
        }
    };
    private final BroadcastReceiver screenReceiver = new BroadcastReceiver() {
        @Override public void onReceive(Context c, Intent i) {
            if (i == null) return;
            String action = i.getAction();
            if (Intent.ACTION_SCREEN_OFF.equals(action)) {
                screenOff = true;
                main.post(() -> {
                    main.removeCallbacks(watch);
                    main.removeCallbacks(tick);
                    main.removeCallbacks(serverPoll);
                    main.removeCallbacks(imageSubPoll);
                    cancelNoticeRunnables();
                    noticeSession.onScreenOff();
                    hide();
                    pauseTranslators(true);
                });
            } else if (Intent.ACTION_SCREEN_ON.equals(action)) {
                screenOff = false;
                main.post(() -> {
                    check();
                    if (serverClockMode && !serverClockStopped && !screenOff
                            && serverClient != null && serverItemId != null) {
                        triggerImmediateServerPoll(false);
                    }
                    scheduleImageSubPollIfNeeded();
                });
            }
        }
    };

    private static final class Layer {
        volatile List<Srt.Cue> cues;
        final boolean translated;                       // lines that are not there yet are empty
        final String langCode;                          // actual language code displayed by this layer
        Layer(List<Srt.Cue> cues, boolean translated, String langCode) {
            this.cues = cues;
            this.translated = translated;
            this.langCode = langCode;
        }
    }

    private static final long[] RESYNC_DELAYS_MS = { 1500L, 3000L, 5000L };
    private final MediaSessionManager.OnActiveSessionsChangedListener changed = this::pick;
    private final Runnable tick = this::show;
    private final Runnable watch = this::check;
    private final Runnable serverPoll = this::pollServerClock;
    private final Runnable imageSubPoll = this::pollPlayerImageSub;
    private final Runnable resync = this::resyncSessions;
    private Runnable pendingFind;
    private Runnable pendingAgain;
    private int resyncRetries;
    private final Map<MediaSession.Token, MediaController> watched = new LinkedHashMap<>();
    private final Map<MediaSession.Token, MediaController.Callback> watchedCallbacks = new HashMap<>();
    private final java.util.concurrent.ConcurrentHashMap<MediaSession.Token, PlaybackState> watchedRawStates = new java.util.concurrent.ConcurrentHashMap<>();
    // --- Step 2: Local video prototype ---
    private boolean mediaReceiverRegistered;
    private volatile AtomicBoolean localProbeCancel;
    private volatile Silo activeSiloClient;
    private final BroadcastReceiver mediaReceiver = new BroadcastReceiver() {
        @Override public void onReceive(Context context, Intent intent) {
            LocalVideo.invalidateScanCache();
        }
    };
    // --- End Step 2 ---

    private static volatile CaptionService running;

    @Override public void onListenerConnected() {
        if (sessions != null || worker != null || screenRegistered) stop();
        prefs = getSharedPreferences("emby", MODE_PRIVATE);
        if (!prefs.getBoolean("on", true)) {
            try { requestUnbind(); } catch (RuntimeException ignored) {}
            stopSelf();
            return;
        }
        sessions = getSystemService(MediaSessionManager.class);
        ComponentName me = new ComponentName(this, CaptionService.class);
        try {
            sessions.addOnActiveSessionsChangedListener(changed, me, main);
            List<MediaController> active = sessions.getActiveSessions(me);
            running = this;
            keep(false);
            prefs.registerOnSharedPreferenceChangeListener(this);
            PowerManager pm = getSystemService(PowerManager.class);
            screenOff = pm != null && !pm.isInteractive();
            IntentFilter sf = new IntentFilter();
            sf.addAction(Intent.ACTION_SCREEN_OFF);
            sf.addAction(Intent.ACTION_SCREEN_ON);
            if (android.os.Build.VERSION.SDK_INT >= 33) {
                registerReceiver(screenReceiver, sf, Context.RECEIVER_NOT_EXPORTED);
            } else {
                registerReceiver(screenReceiver, sf);
            }
            screenRegistered = true;
            // --- Step 2: Local video prototype (invalidate USB/storage scan cache on mount/unmount) ---
            IntentFilter mf = new IntentFilter();
            mf.addAction(Intent.ACTION_MEDIA_MOUNTED);
            mf.addAction(Intent.ACTION_MEDIA_UNMOUNTED);
            mf.addAction(Intent.ACTION_MEDIA_EJECT);
            mf.addDataScheme("file");
            if (android.os.Build.VERSION.SDK_INT >= 33) {
                registerReceiver(mediaReceiver, mf, Context.RECEIVER_EXPORTED);
            } else {
                registerReceiver(mediaReceiver, mf);
            }
            mediaReceiverRegistered = true;
            // --- End Step 2 ---
            worker = Executors.newSingleThreadExecutor();
            front = new Front(this);
            audioManager = getSystemService(AudioManager.class);
            if (audioManager != null) {
                try {
                    mediaAudioActive = isMediaAudioActive();
                    audioManager.registerAudioPlaybackCallback(audioCallback, main);
                } catch (RuntimeException ignored) {}
            }
            worker.execute(() -> clear(this));
            pick(active);
        } catch (SecurityException e) {
            Log.w(TAG, "Missing permission to control media on bind; stopping listener cleanly", e);
            sessions = null;
            stop();
            try { requestUnbind(); } catch (RuntimeException ignored) {}
            stopSelf();
        }
    }

    @Override public void onListenerDisconnected() { stop(); }

    @Override public void onDestroy() {
        boolean hadSessions = sessions != null;
        stop();
        super.onDestroy();
        if (hadSessions && getSharedPreferences("emby", MODE_PRIVATE).getBoolean("on", true)) wake(this);
    }

    /** Ensures the listener is bound and synced when Floating Subtitles is ON. */
    static void wake(Context c) {
        if (!c.getSharedPreferences("emby", MODE_PRIVATE).getBoolean("on", true)) return;
        CaptionService svc = running;
        if (svc != null) {
            svc.main.post(svc::resyncSessions);
            return;
        }
        try { requestRebind(new ComponentName(c, CaptionService.class)); }
        catch (RuntimeException e) { Log.w(TAG, "Not allowed to start: " + e.getClass().getSimpleName()); }
    }

    /** Hard-stops all background work, threads, overlays, and unbinds the service when turned OFF. */
    static void shutdown(Context c) {
        CaptionService svc = running;
        if (svc != null) {
            svc.main.post(svc::hardStop);
        }
    }

    private void hardStop() {
        stop();
        try { requestUnbind(); } catch (RuntimeException ignored) {}
        stopSelf();
    }

    private void resyncSessions() {
        if (sessions == null || prefs == null || !prefs.getBoolean("on", true)) {
            hardStop();
            return;
        }
        keep(false);
        try {
            pick(sessions.getActiveSessions(new ComponentName(this, CaptionService.class)));
        } catch (SecurityException e) {
            Log.w(TAG, "Session query denied: " + e.getClass().getSimpleName());
        }
    }

    private void stop() {
        if (running == this) running = null;
        if (sessions != null) {
            try { sessions.removeOnActiveSessionsChangedListener(changed); } catch (RuntimeException ignored) {}
            sessions = null;
        }
        if (screenRegistered) {
            try { unregisterReceiver(screenReceiver); } catch (RuntimeException ignored) {}
            screenRegistered = false;
        }
        // --- Step 2: Local video prototype ---
        if (mediaReceiverRegistered) {
            try { unregisterReceiver(mediaReceiver); } catch (RuntimeException ignored) {}
            mediaReceiverRegistered = false;
        }
        // --- End Step 2 ---
        if (audioManager != null) {
            try { audioManager.unregisterAudioPlaybackCallback(audioCallback); } catch (RuntimeException ignored) {}
            audioManager = null;
        }
        mediaAudioActive = false;
        if (prefs != null) {
            try { prefs.unregisterOnSharedPreferenceChangeListener(this); } catch (RuntimeException ignored) {}
        }
        unwatchAll();
        player = null;
        activePkg = null;
        main.removeCallbacks(resync);
        resyncRetries = 0;
        forget();
        keep(false);
        if (worker != null) {
            worker.shutdownNow();
            worker = null;
        }
        SUBTITLE_CACHE.clear();
    }

    @Override public void onSharedPreferenceChanged(SharedPreferences p, String key) {
        if ("on".equals(key) && !p.getBoolean("on", true)) {
            hardStop();
            return;
        }
        if (!p.getBoolean("on", true)) return;
        if (key != null && (key.matches("on|token|show|key|model|pick|online|online_pick|autosync|src_mode|ai_provider|main_lang|sub_lang|other_players_custom|pip_subs")
                || LocalVideo.PREF_EMBEDDED.equals(key) || LocalVideo.PREF_SIDECAR.equals(key)
                || key.startsWith("platform_token_") || key.startsWith("other_player_")
                || key.startsWith(ServerAppsConfig.PREF_PREFIX)
                || key.startsWith("ai_key_") || key.startsWith("ai_model_") || key.startsWith("ai_endpoint_"))) {
            forget();
            if (sessions != null) resyncSessions();
            else check();
        }
        if ("app_language".equals(key)) {
            Locale uiLoc = Lang.uiLocale(this);
            if (noticeView != null) noticeView.setNoticeLocale(uiLoc);
            if (phoneOverlay != null) phoneOverlay.setNoticeLocale(uiLoc);
        }
        if (key != null && key.matches("size|place|main_size|sub_size|main_scale|sub_scale|main_color|sub_color|main_pos|sub_pos")) {
            if (phoneOverlay != null && !CaptionView.useFixedOverlayHeight(this)) {
                phoneOverlay.refreshPrefs(prefs);
                show();
            } else {
                hide(); // drawn anew when next needed
            }
        }
    }

    @Override public void onConfigurationChanged(Configuration newConfig) {
        super.onConfigurationChanged(newConfig);
        if (phoneOverlay != null) {
            phoneOverlay.markLayoutDirty();
        }
        if (view != null || subView != null || noticeView != null) {
            hide();
            show();
        }
    }

    static boolean shouldClearCacheOnTrimMemory(int level) {
        return level != TRIM_MEMORY_UI_HIDDEN && level >= TRIM_MEMORY_RUNNING_MODERATE;
    }

    @Override public void onTrimMemory(int level) {
        super.onTrimMemory(level);
        if (shouldClearCacheOnTrimMemory(level)) {
            SUBTITLE_CACHE.clear();
        }
    }

    @Override public void onLowMemory() {
        super.onLowMemory();
        SUBTITLE_CACHE.clear();
    }

    static final class SessionCandidate {
        final String pkg;
        final int state;
        final boolean foreground;
        SessionCandidate(String pkg, int state, boolean foreground) {
            this.pkg = pkg == null ? "" : pkg;
            this.state = state;
            this.foreground = foreground;
        }
    }

    static int statePriority(int st) {
        if (st == PlaybackState.STATE_PLAYING) return 3;
        if (st == PlaybackState.STATE_BUFFERING || st == PlaybackState.STATE_FAST_FORWARDING || st == PlaybackState.STATE_REWINDING) return 2;
        if (st == PlaybackState.STATE_PAUSED) return 1;
        return 0;
    }

    /**
     * Selects the best MediaSession index:
     * Priority: PLAYING > BUFFERING/FF/RW > PAUSED > NONE/other.
     * Tie-breaker: prefers the app currently in the foreground.
     */
    static int selectBestSessionIndex(List<SessionCandidate> candidates) {
        if (candidates == null || candidates.isEmpty()) return -1;
        int bestIdx = -1;
        int bestPri = -1;
        boolean bestFg = false;
        for (int i = 0; i < candidates.size(); i++) {
            SessionCandidate c = candidates.get(i);
            int pri = statePriority(c.state);
            if (bestIdx < 0 || pri > bestPri || (pri == bestPri && c.foreground && !bestFg)) {
                bestIdx = i;
                bestPri = pri;
                bestFg = c.foreground;
            }
        }
        return bestIdx;
    }

    /** True when another supported player (other than selectedIndex) is actively playing or buffering. */
    static boolean hasOtherActivePlayer(List<SessionCandidate> candidates, int selectedIndex) {
        if (candidates == null) return false;
        for (int i = 0; i < candidates.size(); i++) {
            if (i == selectedIndex) continue;
            if (statePriority(candidates.get(i).state) >= 2) return true;
        }
        return false;
    }

    static long nextResyncDelay(int attempt) {
        return attempt >= 0 && attempt < RESYNC_DELAYS_MS.length ? RESYNC_DELAYS_MS[attempt] : -1L;
    }

    private void unwatchAll() {
        for (Map.Entry<MediaSession.Token, MediaController> e : watched.entrySet()) {
            MediaController.Callback cb = watchedCallbacks.get(e.getKey());
            if (cb != null) {
                try { e.getValue().unregisterCallback(cb); } catch (RuntimeException ignored) {}
            }
        }
        watched.clear();
        watchedCallbacks.clear();
        watchedRawStates.clear();
    }

    private void syncWatchedSessions(List<MediaController> active) {
        Set<MediaSession.Token> keepTokens = new HashSet<>();
        if (active != null) {
            for (MediaController c : active) {
                if (c == null || !MediaClient.isSupported(prefs, c.getPackageName())) continue;
                MediaSession.Token tok = c.getSessionToken();
                keepTokens.add(tok);
                if (!watched.containsKey(tok)) {
                    final MediaSession.Token tokenRef = tok;
                    MediaController.Callback cb = new MediaController.Callback() {
                        @Override public void onPlaybackStateChanged(PlaybackState s) {
                            if (s != null) watchedRawStates.put(tokenRef, s);
                            else watchedRawStates.remove(tokenRef);
                            reselectFromWatched(true, false);
                        }
                        @Override public void onMetadataChanged(MediaMetadata m) { reselectFromWatched(true, true); }
                        @Override public void onSessionDestroyed() {
                            MediaController dead = watched.remove(tokenRef);
                            MediaController.Callback deadCb = watchedCallbacks.remove(tokenRef);
                            watchedRawStates.remove(tokenRef);
                            if (dead != null && deadCb != null) {
                                try { dead.unregisterCallback(deadCb); } catch (RuntimeException ignored) {}
                            }
                            resyncRetries = 0;
                            resyncSessions();
                        }
                    };
                    try {
                        c.registerCallback(cb, main);
                        watched.put(tok, c);
                        watchedCallbacks.put(tok, cb);
                    } catch (RuntimeException ignored) {}
                }
            }
        }
        Iterator<Map.Entry<MediaSession.Token, MediaController>> it = watched.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<MediaSession.Token, MediaController> e = it.next();
            if (!keepTokens.contains(e.getKey())) {
                MediaController.Callback cb = watchedCallbacks.remove(e.getKey());
                watchedRawStates.remove(e.getKey());
                if (cb != null) {
                    try { e.getValue().unregisterCallback(cb); } catch (RuntimeException ignored) {}
                }
                it.remove();
            }
        }
    }

    private void pick(List<MediaController> active) {
        if (prefs == null || !prefs.getBoolean("on", true)) { hardStop(); return; }
        syncWatchedSessions(active);
        reselectFromWatched();
    }

    private void reselectFromWatched() {
        reselectFromWatched(false, false);
    }

    private void reselectFromWatched(boolean fromCallback, boolean metadataChanged) {
        if (prefs == null || !prefs.getBoolean("on", true)) { hardStop(); return; }
        List<MediaController> list = new ArrayList<>(watched.values());
        String fgApp = front != null ? front.current() : null;
        List<SessionCandidate> cands = new ArrayList<>(list.size());
        for (MediaController c : list) {
            PlaybackState ps = c.getPlaybackState();
            int st = ps == null ? PlaybackState.STATE_NONE : ps.getState();
            boolean fg = fgApp != null && fgApp.equals(c.getPackageName());
            cands.add(new SessionCandidate(c.getPackageName(), st, fg));
        }
        int bestIdx = selectBestSessionIndex(cands);
        MediaController found = bestIdx >= 0 ? list.get(bestIdx) : null;
        if (found != null) {
            resyncRetries = 0;
            main.removeCallbacks(resync);
        } else {
            main.removeCallbacks(resync);
            long delay = nextResyncDelay(resyncRetries);
            if (delay > 0) {
                resyncRetries++;
                main.postDelayed(resync, delay);
            }
        }
        if (player != null && found != null && player.getSessionToken().equals(found.getSessionToken())) {
            check(fromCallback, metadataChanged);
            return;
        }
        if (player != null || found == null) {
            forget();
        }
        player = found;
        activePkg = found == null ? null : found.getPackageName();
        clock.setLateMs(Clock.lateMsForPackage(activePkg));
        check(false, false);
    }

    private boolean hasOtherActiveWatchedPlayer(MediaController exclude) {
        MediaSession.Token exTok = exclude == null ? null : exclude.getSessionToken();
        for (Map.Entry<MediaSession.Token, MediaController> e : watched.entrySet()) {
            if (exTok != null && exTok.equals(e.getKey())) continue;
            PlaybackState ps = e.getValue().getPlaybackState();
            if (ps != null && statePriority(ps.getState()) >= 2) return true;
        }
        return false;
    }

    /** A new video, a stop, or just a new position. */
    private void check() {
        check(false, false);
    }

    private void check(boolean fromCallback, boolean metadataChanged) {
        if (prefs == null || !prefs.getBoolean("on", true)) { hardStop(); return; }
        PlaybackState s = player == null ? null : player.getPlaybackState();
        MediaMetadata m = player == null ? null : player.getMetadata();
        boolean normalActive = s != null && s.getState() != PlaybackState.STATE_STOPPED
                && s.getState() != PlaybackState.STATE_NONE && s.getState() != PlaybackState.STATE_ERROR;
        boolean supportsSessions = activePkg != null && MediaClient.supportsServerSessions(prefs, activePkg);
        boolean stateNone = s == null || s.getState() == PlaybackState.STATE_NONE;
        boolean supported = activePkg != null && MediaClient.isSupported(prefs, activePkg);

        if (normalActive) {
            serverClockStopped = false;
            serverClockStoppedItemId = null;
        }

        // Metadata-less STATE_NONE server players (e.g. Jellyfin for Android TV 0.20.3):
        // Never poll on the home screen or while another supported player is actively playing.
        if (!normalActive && stateNone && supportsSessions && m == null && !hasOtherActiveWatchedPlayer(player)) {
            boolean audioOn = isMediaAudioActive();
            mediaAudioActive = audioOn;
            boolean haveActiveSession = serverClockMode && serverItemId != null;
            if ((!audioOn && !haveActiveSession) || (serverClockStopped && !audioOn)) {
                pausedSince = 0;
                keep(false);
                if (serverClockMode || video != null || cues != null) forget();
                return;
            }
            keep(true);
            if (screenOff) {
                main.removeCallbacks(watch);
                main.removeCallbacks(tick);
                main.removeCallbacks(serverPoll);
                hide();
                pauseTranslators(true);
                return;
            }
            serverClockMode = true;
            serverMetaNullMode = true;
            boolean isPaused = serverClock.isPaused();
            long now = SystemClock.elapsedRealtime();
            if (isPaused) {
                if (pausedSince == 0) pausedSince = now;
            } else {
                if (wasPlayerPaused) {
                    for (Translator t : translators) t.onUserResume();
                }
                pausedSince = 0;
            }
            wasPlayerPaused = isPaused;
            boolean longPaused = isPaused && (now - pausedSince >= LONG_PAUSE_MS);
            pauseTranslators(longPaused);

            boolean seen = isVisible(s);
            if (seen && serverItemId == null && !serverDiscoveryInFlight && audioOn && now >= serverDiscoveryNextMs) {
                discoverDeviceSession(activePkg, load);
            }
            main.removeCallbacks(watch);
            main.postDelayed(watch, longPaused ? 5000 : 2000);
            if (seen) show(true);
            else { main.removeCallbacks(tick); hide(); }
            return;
        }

        String metaTitle = m != null ? describe(m) : null;
        boolean serverFallback = !normalActive && stateNone && supportsSessions && m != null && !serverClockStopped;
        boolean activeState = normalActive || serverFallback;

        // User-added server app playing without a MediaSession title: discover this device's unique server session.
        boolean userCustomNoTitle = supportsSessions
                && MediaClient.isUserCustomServerApp(prefs, activePkg)
                && (m == null || (metaTitle.replace("|", "").isEmpty() && extractMediaId(m).isEmpty()));
        if (normalActive && userCustomNoTitle && !hasOtherActiveWatchedPlayer(player)) {
            keep(true);
            if (screenOff) {
                main.removeCallbacks(watch);
                main.removeCallbacks(tick);
                main.removeCallbacks(serverPoll);
                hide();
                pauseTranslators(true);
                return;
            }
            serverClockMode = true;
            serverMetaNullMode = true;
            boolean isPaused = serverItemId != null
                    ? serverClock.isPaused()
                    : (s != null && s.getState() == PlaybackState.STATE_PAUSED);
            long now = SystemClock.elapsedRealtime();
            if (isPaused) {
                if (pausedSince == 0) pausedSince = now;
            } else {
                if (wasPlayerPaused) {
                    for (Translator t : translators) t.onUserResume();
                }
                pausedSince = 0;
            }
            wasPlayerPaused = isPaused;
            boolean longPaused = isPaused && (now - pausedSince >= LONG_PAUSE_MS);
            pauseTranslators(longPaused);

            boolean seen = isVisible(s);
            if (seen && serverItemId == null && !serverDiscoveryInFlight && now >= serverDiscoveryNextMs) {
                discoverDeviceSession(activePkg, load);
            }
            main.removeCallbacks(watch);
            main.postDelayed(watch, longPaused ? 5000 : 2000);
            if (seen) show(true);
            else { main.removeCallbacks(tick); hide(); }
            return;
        }

        // Player just started playing/buffering before metadata is populated: wait briefly instead of giving up
        if (normalActive && supported && m == null) {
            keep(true);
            main.removeCallbacks(watch);
            main.postDelayed(watch, 1500);
            return;
        }

        boolean signedInServer = activePkg != null && MediaClient.hasSignedInServer(prefs, activePkg);
        long nowCheck = SystemClock.elapsedRealtime();
        long metaDur = m != null ? m.getLong(MediaMetadata.METADATA_KEY_DURATION) : 0L;
        PlaybackState rawState = rawPlaybackStateFor(player);
        StateSample polledSample = sampleOf(s);
        StateSample rawSample = sampleOf(rawState);
        long knownRealDur = activeInfo != null ? activeInfo.duration : 0L;
        PlaybackReading checkReading = resolvePlaybackPosition(
                clock, serverClockMode, serverClock, polledSample, rawSample, metaDur, knownRealDur, nowCheck);
        long polledPosMs = polledSample != null ? Math.max(0L, polledSample.positionMs) : 0L;
        long sessionPosMs = checkReading.valid ? checkReading.positionMs : polledPosMs;
        if (m != null && !signedInServer && shouldSkipMedia(m, sessionPosMs, false)) {
            keep(false);
            forget();
            if (shouldScheduleDurationSkipRecheck(normalActive, supported, false, screenOff, metaDur, sessionPosMs)) {
                main.postDelayed(watch, DURATION_SKIP_RECHECK_MS);
            }
            return;
        }
        boolean up = activeState && m != null && supported;
        keep(up);
        if (!up) {
            pausedSince = 0;
            forget();
            return;
        }
        if (screenOff) {
            main.removeCallbacks(watch);
            main.removeCallbacks(tick);
            main.removeCallbacks(serverPoll);
            hide();
            pauseTranslators(true);
            return;
        }
        long reliableMetaDur = Info.resolveReliableDurationMs(0L, 0L, metaDur, sessionPosMs, 0L);
        boolean forceServerClock = normalActive && supportsSessions
                && shouldUseServerClockWhenActive(activePkg, metaDur, rawSample != null, polledPosMs);
        boolean enteredServerClock = !serverClockMode && (serverFallback || forceServerClock);
        if (normalActive && !forceServerClock && serverClockMode) {
            serverClockMode = false;
            serverMetaNullMode = false;
            serverClock.reset();
            main.removeCallbacks(serverPoll);
        } else if (serverFallback || forceServerClock) {
            serverClockMode = true;
            serverMetaNullMode = false;
        }
        PlaybackState effectiveState = (rawState != null
                && shouldUseRawCallbackState(metaDur, polledSample, rawSample, knownRealDur, nowCheck))
                ? rawState : s;
        boolean isPaused = serverClockMode ? serverClock.isPaused()
                : (effectiveState != null && effectiveState.getState() == PlaybackState.STATE_PAUSED);
        long now = SystemClock.elapsedRealtime();
        if (isPaused) {
            if (pausedSince == 0) pausedSince = now;
        } else {
            if (wasPlayerPaused) {
                for (Translator t : translators) t.onUserResume();
            }
            pausedSince = 0;
        }
        wasPlayerPaused = isPaused;
        boolean longPaused = isPaused && (now - pausedSince >= LONG_PAUSE_MS);
        pauseTranslators(longPaused);

        String title = metaTitle;
        String mediaId = extractMediaId(m);
        String videoKey = videoCacheKey(activePkg, title, mediaId);
        boolean seen = isVisible(effectiveState);
        if (seen && !videoKey.equals(video)) {
            boolean keepServerMode = serverFallback || forceServerClock;
            forget();
            serverClockMode = keepServerMode;
            video = videoKey;
            if (!title.replace("|", "").isEmpty() || !mediaId.isEmpty()
                    || "kodi".equals(MediaClient.platformForPackage(activePkg))) {
                final String pkgSnap = activePkg;
                final String mediaIdSnap = mediaId;
                final long durSnap = reliableMetaDur;
                final int mineSnap = load;
                Info cached = Info.read(prefs);
                boolean known = isCachedInfoMatch(cached, pkgSnap, title, mediaIdSnap);
                if (known) {
                    find(pkgSnap, title, mediaIdSnap, durSnap, mineSnap, 1, 0);
                } else {
                    if (pendingFind != null) main.removeCallbacks(pendingFind);
                    pendingFind = () -> {
                        pendingFind = null;
                        if (mineSnap != load) return;
                        if (screenOff) { video = null; return; }
                        find(pkgSnap, title, mediaIdSnap, durSnap, mineSnap, 1, 0);
                    };
                    main.postDelayed(pendingFind, FIND_DEBOUNCE_MS);
                }
            }
        } else if (seen && (fromCallback || enteredServerClock) && serverClockMode && !serverClockStopped && !screenOff
                && serverClient != null && serverItemId != null) {
            boolean checkItem = metadataChanged && "kodi".equals(MediaClient.platformForPackage(activePkg));
            triggerImmediateServerPoll(checkItem);
        }
        main.removeCallbacks(watch);
        main.postDelayed(watch, longPaused ? 5000 : 1000);
        if (seen) show(true);
        else { main.removeCallbacks(tick); hide(); }
    }

    /** True when a MediaMetadata artist/album tag is a real non-placeholder value. */
    static boolean isValidMediaTag(CharSequence s) {
        if (s == null) return false;
        String t = s.toString().trim();
        if (t.isEmpty()) return false;
        return !"undefined".equalsIgnoreCase(t)
                && !"null".equalsIgnoreCase(t)
                && !"unknown".equalsIgnoreCase(t);
    }

    /** Pure-Java snapshot of an Android PlaybackState for unified position resolution and unit tests. */
    static final class StateSample {
        final int state;
        final long positionMs;
        final long updateTimeMs;
        final float speed;

        StateSample(int state, long positionMs, long updateTimeMs, float speed) {
            this.state = state;
            this.positionMs = positionMs;
            this.updateTimeMs = updateTimeMs;
            this.speed = speed;
        }

        boolean isMoving() {
            return state == PlaybackState.STATE_PLAYING && speed > 0f;
        }
    }

    /** Unified result of reading current playback position (Clock, show, tick, Translator, seek, pause). */
    static final class PlaybackReading {
        final boolean valid;
        final boolean moving;
        final long positionMs;
        final float speed;
        final boolean usedRawState;
        final boolean usedServerClock;

        PlaybackReading(boolean valid, boolean moving, long positionMs, float speed,
                        boolean usedRawState, boolean usedServerClock) {
            this.valid = valid;
            this.moving = moving;
            this.positionMs = positionMs;
            this.speed = speed;
            this.usedRawState = usedRawState;
            this.usedServerClock = usedServerClock;
        }
    }

    static StateSample sampleOf(PlaybackState s) {
        if (s == null) return null;
        return new StateSample(s.getState(), s.getPosition(), s.getLastPositionUpdateTime(), s.getPlaybackSpeed());
    }

    static long estimateSamplePositionMs(StateSample s, long elapsedRealtimeMs) {
        if (s == null) return 0L;
        long pos = Math.max(0L, s.positionMs);
        if (s.isMoving() && s.updateTimeMs > 0L) {
            long dt = Math.max(0L, elapsedRealtimeMs - s.updateTimeMs);
            pos += Math.round(dt * s.speed);
        }
        return pos;
    }

    /** Estimates current MediaSession playback position (ms) without mutating Clock state. */
    static long estimateSessionPositionMs(PlaybackState s, long elapsedRealtimeMs) {
        return estimateSamplePositionMs(sampleOf(s), elapsedRealtimeMs);
    }

    /** True when MediaSession's METADATA_KEY_DURATION is untrusted (< 3 min or smaller than real pos/duration). */
    static boolean isMediaSessionDurationUntrusted(long metaDurationMs, long referencePosMs, long knownRealDurationMs) {
        if (metaDurationMs <= 0L) return true;
        if (metaDurationMs < MIN_VIDEO_DURATION_MS) return true;
        if (referencePosMs > 0L && metaDurationMs < referencePosMs) return true;
        if (knownRealDurationMs > 0L && knownRealDurationMs > metaDurationMs + 2_000L) return true;
        return false;
    }

    /** True when MediaController.getPlaybackState() appears clamped at METADATA_KEY_DURATION. */
    static boolean isPolledPositionClamped(long metaDurationMs, StateSample polled) {
        return metaDurationMs > 0L && polled != null && polled.positionMs >= metaDurationMs;
    }

    /**
     * True when we should bypass Android's clamped MediaController.getPlaybackState() and compute
     * playback position from the raw Callback.onPlaybackStateChanged(state) snapshot.
     * Normal videos with accurate duration and unclamped position keep using getPlaybackState() identically.
     */
    static boolean shouldUseRawCallbackState(long metaDurationMs, StateSample polled, StateSample raw,
                                             long knownRealDurationMs, long nowRt) {
        if (isPolledPositionClamped(metaDurationMs, polled)) return true;
        long rawEst = raw != null ? estimateSamplePositionMs(raw, nowRt) : 0L;
        return metaDurationMs > 0L && isMediaSessionDurationUntrusted(metaDurationMs, rawEst, knownRealDurationMs);
    }

    /**
     * Single unified playback-position resolver used by Clock, show, tick, Translator, seek, pause, and check:
     * 1) In serverClockMode: uses serverClock (or valid=false until initialized).
     * 2) When MediaSession duration is untrusted or getPlaybackState() is clamped at duration:
     *    - If a raw callback state has been received, computes position from raw state via Clock.now().
     *    - If no callback has been received yet AND polled position is clamped, returns valid=false
     *      so we never display subtitles at the wrong clamped position.
     * 3) Otherwise (normal video with accurate duration): uses polled state via Clock.now() identically to before.
     */
    static PlaybackReading resolvePlaybackPosition(Clock clk, boolean useServerClock, ServerClock srvClock,
                                                   StateSample polled, StateSample raw,
                                                   long metaDurationMs, long knownRealDurationMs, long nowRt) {
        if (useServerClock) {
            if (srvClock == null || !srvClock.isInitialized()) {
                return new PlaybackReading(false, false, -1L, 0f, false, true);
            }
            boolean moving = !srvClock.isPaused();
            float speed = moving ? srvClock.effectiveSpeed() : 1f;
            long base = srvClock.positionMs(nowRt);
            if (base < 0L) {
                return new PlaybackReading(false, false, -1L, 0f, false, true);
            }
            return new PlaybackReading(true, moving, base, speed, false, true);
        }
        boolean clamped = isPolledPositionClamped(metaDurationMs, polled);
        boolean useRaw = shouldUseRawCallbackState(metaDurationMs, polled, raw, knownRealDurationMs, nowRt);
        if (useRaw) {
            if (raw != null) {
                boolean moving = raw.isMoving();
                long at = raw.updateTimeMs > 0L ? raw.updateTimeMs : nowRt;
                long pos = clk.now(moving, raw.positionMs, at, raw.speed, nowRt);
                return new PlaybackReading(true, moving, Math.max(0L, pos), raw.speed, true, false);
            }
            if (clamped) {
                return new PlaybackReading(false, false, -1L, 0f, false, false);
            }
        }
        StateSample src = polled != null ? polled : raw;
        if (src == null) {
            return new PlaybackReading(false, false, -1L, 0f, false, false);
        }
        boolean moving = src.isMoving();
        long at = src.updateTimeMs > 0L ? src.updateTimeMs : nowRt;
        long pos = clk.now(moving, src.positionMs, at, src.speed, nowRt);
        return new PlaybackReading(true, moving, Math.max(0L, pos), src.speed, src == raw, false);
    }

    private PlaybackState rawPlaybackStateFor(MediaController ctrl) {
        if (ctrl == null) return null;
        try {
            MediaSession.Token tok = ctrl.getSessionToken();
            return tok == null ? null : watchedRawStates.get(tok);
        } catch (RuntimeException ignored) {
            return null;
        }
    }

    private PlaybackReading readPlaybackPosition(long nowRt) {
        MediaController p = player;
        PlaybackState polled = p == null ? null : p.getPlaybackState();
        PlaybackState raw = rawPlaybackStateFor(p);
        MediaMetadata m = p == null ? null : p.getMetadata();
        long metaDur = m != null ? m.getLong(MediaMetadata.METADATA_KEY_DURATION) : 0L;
        long knownRealDur = activeInfo != null ? activeInfo.duration : 0L;
        return resolvePlaybackPosition(
                clock, serverClockMode, serverClock,
                sampleOf(polled), sampleOf(raw), metaDur, knownRealDur, nowRt);
    }

    /** Skips short clips (<3 min) and obvious music tracks (artist+album+track# under 10 min). */
    static boolean shouldSkipMedia(MediaMetadata m) {
        return shouldSkipMedia(m, 0L, false);
    }

    static boolean shouldSkipMedia(MediaMetadata m, long positionMs, boolean signedInServer) {
        if (m == null) return false;
        return shouldSkipMedia(
                m.getLong(MediaMetadata.METADATA_KEY_DURATION),
                positionMs,
                m.getLong(MediaMetadata.METADATA_KEY_TRACK_NUMBER),
                m.getText(MediaMetadata.METADATA_KEY_ARTIST),
                m.getText(MediaMetadata.METADATA_KEY_ALBUM),
                signedInServer);
    }

    /**
     * Pure-Java pre-query skip decision:
     * - Signed-in server platforms NEVER skip before querying the server.
     * - Other Players skip <3 min clips and obvious music tracks (<10 min + track# + valid artist & album),
     *   UNLESS playback position has already exceeded the reported duration (treating duration as unknown).
     */
    static boolean shouldSkipMedia(long durationMs, long positionMs, long trackNumber,
                                   CharSequence artist, CharSequence album, boolean signedInServer) {
        if (signedInServer) return false;
        long effectiveDur = Info.resolveReliableDurationMs(0L, 0L, durationMs, positionMs, 0L);
        if (effectiveDur > 0L && effectiveDur < MIN_VIDEO_DURATION_MS) return true;
        if (effectiveDur > 0L && effectiveDur < MUSIC_MAX_DURATION_MS && trackNumber > 0L
                && isValidMediaTag(artist) && isValidMediaTag(album)) {
            return true;
        }
        return false;
    }

    /** True when Other Players skipped due to <3 min duration and should keep a 5s recheck running. */
    static boolean shouldScheduleDurationSkipRecheck(boolean normalActive, boolean supported,
                                                     boolean signedInServer, boolean screenOff,
                                                     long durationMs, long positionMs) {
        if (!normalActive || !supported || signedInServer || screenOff) return false;
        long effectiveDur = Info.resolveReliableDurationMs(0L, 0L, durationMs, positionMs, 0L);
        return effectiveDur > 0L && effectiveDur < MIN_VIDEO_DURATION_MS;
    }

    static boolean hasTextSubtitleTrack(Info info) {
        if (info == null || info.tracks == null) return false;
        for (Emby.Subtitle t : info.tracks) {
            if (t != null && t.text) return true;
        }
        return false;
    }

    /**
     * Post-server-confirmation skip rule for signed-in server platforms:
     * 1) Server says music or music video -> skip.
     * 2) Has any text subtitle track -> display regardless of duration.
     * 3) Otherwise (no text subtitle): skip if reliable duration is known (>0) and < 3 min
     *    (no online search, no AI).
     */
    static boolean shouldSkipServerItem(boolean serverSaysMusic, Info info, long effectiveDurationMs) {
        if (serverSaysMusic) return true;
        if (hasTextSubtitleTrack(info)) return false;
        return effectiveDurationMs > 0L && effectiveDurationMs < MIN_VIDEO_DURATION_MS;
    }

    static boolean isTelevision(Context c) {
        if (c == null) return false;
        UiModeManager ui = c.getSystemService(UiModeManager.class);
        if (ui != null && ui.getCurrentModeType() == Configuration.UI_MODE_TYPE_TELEVISION) return true;
        PackageManager pm = c.getPackageManager();
        return pm != null && pm.hasSystemFeature("amazon.hardware.fire_tv");
    }

    /**
     * Pure decision for foreground persistence:
     * - TV (Android TV, Google TV, Fire TV): stay in foreground whenever Floating Subtitles is ON
     *   and the listener is connected (including idle, stopped, switching video/player, and screen off).
     * - Phone / tablet: stay in foreground only while a supported video is active.
     */
    static boolean shouldKeepForeground(boolean isTv, boolean enabled, boolean connected, boolean videoActive) {
        if (!enabled || !connected) return false;
        return isTv || videoActive;
    }

    static boolean isPipSubsEnabled(Context c, SharedPreferences p) {
        boolean def = !isTelevision(c);
        return p != null ? p.getBoolean(PREF_PIP_SUBS, def) : def;
    }

    private void pauseTranslators(boolean paused) {
        systemPaused = paused;
        applyTranslatorPauseStates(paused ? "playback_or_screen" : "resumed");
    }

    private void applyTranslatorPauseStates(String reason) {
        for (Translator t : translators) {
            boolean shouldPause = systemPaused || (t == mainTranslator && suppressMainForImageSub);
            String r = (t == mainTranslator && suppressMainForImageSub && !systemPaused) ? "player_image_sub" : reason;
            t.setPaused(shouldPause, r);
        }
    }

    /**
     * A TV short of memory kills a non-foreground listener within seconds (seen on a 1.8 GB Fire TV)
     * with exponentially increasing restart delays (16 s -> 64 s). Keeping TV in foreground while
     * enabled & connected avoids LMK kills between episodes; phone/tablet only enters foreground during playback.
     */
    private void keep(boolean videoActive) {
        boolean enabled = prefs != null && prefs.getBoolean("on", true);
        boolean connected = sessions != null;
        boolean up = shouldKeepForeground(isTelevision(this), enabled, connected, videoActive);
        if (up == kept) return;
        if (!up) {
            kept = false;
            try { stopForeground(true); } catch (RuntimeException ignored) {}
            return;
        }
        NotificationManager n = getSystemService(NotificationManager.class);
        if (n == null) return;
        try {
            n.createNotificationChannel(new NotificationChannel("on", "Captions", NotificationManager.IMPORTANCE_MIN));
            startForeground(1, new Notification.Builder(this, "on").setSmallIcon(R.drawable.icon)
                    .setContentTitle("SubOverlay").setContentText("Subtitles active").build());
            kept = true;
        } catch (RuntimeException e) {
            kept = false;
            Log.w(TAG, "Not in the foreground: " + e.getClass().getSimpleName());       // still works, just less safely
        }
    }

    private static String describe(MediaMetadata m) {
        StringBuilder s = new StringBuilder();
        for (String k : new String[] {MediaMetadata.METADATA_KEY_DISPLAY_TITLE, MediaMetadata.METADATA_KEY_TITLE,
                MediaMetadata.METADATA_KEY_ALBUM, MediaMetadata.METADATA_KEY_ARTIST, MediaMetadata.METADATA_KEY_DISPLAY_SUBTITLE}) {
            CharSequence v = m.getText(k);
            if (v != null) s.append(v);
            s.append('|');
        }
        return s.toString();
    }

    private static String extractMediaId(MediaMetadata m) {
        if (m == null) return "";
        String id = m.getString(MediaMetadata.METADATA_KEY_MEDIA_ID);
        return id == null ? "" : id.trim();
    }

    /** For Silo, includes mediaId so two shows with the same episode title never collide. */
    static String videoCacheKey(String pkg, String title, String mediaId) {
        String t = title == null ? "" : title;
        if ("silo".equals(MediaClient.platformForPackage(pkg))) {
            String mid = mediaId == null ? "" : mediaId.trim();
            if (!mid.isEmpty()) return t + "##mediaId:" + mid;
        }
        return t;
    }

    /**
     * Kodi sets MediaMetadata.METADATA_KEY_DURATION = 0 and never updates it, so Android clamps
     * PlaybackState.getPosition() to 0. Keep serverClockMode active for Kodi when duration <= 0;
     * all other players continue using MediaSession timing when normalActive.
     */
    static boolean shouldUseServerClockWhenActive(String pkg, long metadataDurationMs) {
        return "kodi".equals(MediaClient.platformForPackage(pkg)) && metadataDurationMs <= 0L;
    }

    /**
     * Also enables serverClock temporarily when SubOverlay starts mid-playback without having received
     * any Callback.onPlaybackStateChanged yet and Android has clamped getPlaybackState() at metadataDurationMs.
     * As soon as a real callback arrives (hasRawCallbackState=true), switches back to raw callback state.
     */
    static boolean shouldUseServerClockWhenActive(String pkg, long metadataDurationMs,
                                                  boolean hasRawCallbackState, long polledPositionMs) {
        if (shouldUseServerClockWhenActive(pkg, metadataDurationMs)) return true;
        return !hasRawCallbackState && metadataDurationMs > 0L && polledPositionMs >= metadataDurationMs;
    }

    /** For Kodi, cached Info is reusable only when live itemId and duration both match. */
    static boolean isKodiCachedInfoMatch(Info cached, String liveItemId, long liveDurationMs) {
        if (cached == null || liveItemId == null || liveItemId.isEmpty()) return false;
        if (!liveItemId.equals(cached.itemId)) return false;
        if (liveDurationMs <= 0L && cached.duration <= 0L) return true;
        if (liveDurationMs <= 0L || cached.duration <= 0L) return false;
        return Math.abs(liveDurationMs - cached.duration) <= 2_000L;
    }

    /** For Silo, Info cache matches only when both title and mediaId match; Kodi verifies live itemId + duration in find(). */
    static boolean isCachedInfoMatch(Info cached, String pkg, String title, String mediaId) {
        if (cached == null || title == null || !title.equals(cached.title)) return false;
        String plat = MediaClient.platformForPackage(pkg);
        if ("silo".equals(plat)) {
            String cur = mediaId == null ? "" : mediaId.trim();
            String old = cached.mediaId == null ? "" : cached.mediaId.trim();
            return cur.equals(old);
        }
        if ("kodi".equals(plat)) {
            return false;
        }
        return true;
    }

    private boolean isMusicActiveSafe() {
        AudioManager am = audioManager != null ? audioManager : getSystemService(AudioManager.class);
        if (am == null) return false;
        try { return am.isMusicActive(); } catch (RuntimeException e) { return false; }
    }

    private static boolean hasMediaAudioConfig(List<AudioPlaybackConfiguration> configs) {
        if (configs == null) return false;
        for (AudioPlaybackConfiguration cfg : configs) {
            if (cfg == null) continue;
            AudioAttributes attr = cfg.getAudioAttributes();
            if (attr == null) continue;
            int u = attr.getUsage();
            if (u == AudioAttributes.USAGE_MEDIA || u == AudioAttributes.USAGE_GAME) return true;
        }
        return false;
    }

    private boolean isMediaAudioActive() {
        AudioManager am = audioManager != null ? audioManager : getSystemService(AudioManager.class);
        if (am == null) return false;
        try {
            if (am.isMusicActive()) return true;
            return hasMediaAudioConfig(am.getActivePlaybackConfigurations());
        } catch (RuntimeException e) {
            return false;
        }
    }

    private String globalDeviceName() {
        try {
            String n = Settings.Global.getString(getContentResolver(), Settings.Global.DEVICE_NAME);
            if (n != null && !n.trim().isEmpty()) return n.trim();
        } catch (RuntimeException ignored) {}
        try {
            String n = Settings.Global.getString(getContentResolver(), "device_name");
            if (n != null && !n.trim().isEmpty()) return n.trim();
        } catch (RuntimeException ignored) {}
        return "";
    }

    private void forget() {
        load++;
        SUBTITLE_CACHE.wakeWaiters();
        // --- Step 2: Local video prototype ---
        AtomicBoolean prevCancel = localProbeCancel;
        if (prevCancel != null) prevCancel.set(true);
        localProbeCancel = null;
        Silo prevSilo = activeSiloClient;
        if (prevSilo != null) prevSilo.cancel();
        activeSiloClient = null;
        // --- End Step 2 ---
        clock.reset();
        serverClockMode = false;
        serverMetaNullMode = false;
        serverDiscoveryInFlight = false;
        serverDiscoveryMisses = 0;
        serverDiscoveryNextMs = 0L;
        noServerPlaybackNotifiedForVideo = false;
        serverClock.reset();
        serverItemId = null;
        serverClient = null;
        serverPollInFlight = false;
        serverPollPendingImmediate = false;
        serverPollPendingCheckItem = false;
        video = null;
        activeInfo = null;
        cues = null;
        sourceLangCode = null;
        layers[0] = layers[1] = null;
        current = 0;
        lastPokedCurrent = -1;
        lastPokedPosMs = Long.MIN_VALUE;
        wasPlayerPaused = false;
        pausedSince = 0;
        for (Translator t : translators) t.end();
        translators.clear();
        mainTranslator = null;
        subTranslator = null;
        Future<?> prevTask = activeWorkerTask;
        activeWorkerTask = null;
        if (prevTask != null) prevTask.cancel(true);
        systemPaused = false;
        suppressMainForImageSub = false;
        subViewTempTop = false;
        lastPlayerSubtitleIndex = -1;
        cancelPendingOnlineWait();
        cancelNoticeRunnables();
        noticeSession.reset();
        // Only cancel our own runnables — NEVER removeCallbacksAndMessages(null),
        // which also wipes queued MediaSessionManager.OnActiveSessionsChangedListener callbacks on main!
        main.removeCallbacks(tick);
        main.removeCallbacks(watch);
        main.removeCallbacks(serverPoll);
        main.removeCallbacks(imageSubPoll);
        if (pendingFind != null) { main.removeCallbacks(pendingFind); pendingFind = null; }
        if (pendingAgain != null) { main.removeCallbacks(pendingAgain); pendingAgain = null; }
        hide();
    }

    private void cancelPendingOnlineWait() {
        OnlineWaitGate gate = activeOnlineWaitGate;
        activeOnlineWaitGate = null;
        if (gate != null) gate.cancel();
        if (pendingOnlineWaitTimeout != null) {
            main.removeCallbacks(pendingOnlineWaitTimeout);
            pendingOnlineWaitTimeout = null;
        }
        Thread t = activeOnlineUpgradeThread;
        activeOnlineUpgradeThread = null;
        if (t != null) t.interrupt();
    }

    private void clearOnlineWait(OnlineWaitGate gate) {
        if (gate != null && activeOnlineWaitGate == gate) {
            activeOnlineWaitGate = null;
            if (pendingOnlineWaitTimeout != null) {
                main.removeCallbacks(pendingOnlineWaitTimeout);
                pendingOnlineWaitTimeout = null;
            }
            activeOnlineUpgradeThread = null;
        }
    }

    /**
     * Discovers the active video from server /Sessions when MediaSession reports STATE_NONE and metadata == null
     * (e.g. Jellyfin for Android TV 0.20.3). Requires strict Client + DeviceName match on this exact device.
     */
    static long serverDiscoveryBackoffMs(int misses) {
        if (misses <= 1) return 2_000L;
        if (misses == 2) return 4_000L;
        if (misses == 3) return 8_000L;
        return 10_000L;
    }

    private void recordServerDiscoveryMiss() {
        serverDiscoveryInFlight = false;
        serverDiscoveryMisses++;
        serverDiscoveryNextMs = SystemClock.elapsedRealtime() + serverDiscoveryBackoffMs(serverDiscoveryMisses);
    }

    private void discoverDeviceSession(String pkg, int mine) {
        if (worker == null || worker.isShutdown() || pkg == null) return;
        serverDiscoveryInFlight = true;
        final String buildModel = Build.MODEL == null ? "" : Build.MODEL;
        final String devName = globalDeviceName();
        activeWorkerTask = worker.submit(() -> {
            try {
                if (mine != load) return;
                MediaClient matchedClient = null;
                MediaClient.SessionState matchedState = null;
                boolean sawIoError = false;
                boolean anyServerOk = false;
                int authErrorCode = 0;
                for (MediaClient cand : MediaClient.signedInServersForPackage(prefs, pkg)) {
                    if (mine != load) return;
                    try {
                        MediaClient.SessionState st = cand.deviceSession(pkg, buildModel, devName);
                        anyServerOk = true;
                        if (st != null && st.ambiguous) {
                            post(mine, this::recordServerDiscoveryMiss);
                            return;
                        }
                        if (st != null && st.active && st.playing != null && !st.playing.music) {
                            matchedClient = cand;
                            matchedState = st;
                            break;
                        }
                    } catch (Emby.Failure f) {
                        if (f.code == 401) authErrorCode = 401;
                    } catch (IOException ioe) {
                        sawIoError = true;
                    } catch (Exception ignored) {}
                }
                if (mine != load) return;
                if (matchedClient == null || matchedState == null) {
                    final boolean isUserCustom = MediaClient.isUserCustomServerApp(prefs, pkg);
                    final boolean respondedOk = anyServerOk;
                    final boolean netOrAuthErr = authErrorCode == 401 || sawIoError;
                    if (authErrorCode == 401 && !respondedOk) {
                        post(mine, () -> {
                            showImmediateNotice(NoticePolicy.KEY_AUTH_EXPIRED, tr(R.string.notice_auth_expired));
                            recordServerDiscoveryMiss();
                        });
                        return;
                    }
                    if (NoticePolicy.shouldShowNoNetworkOnFindRetry(sawIoError, isNetworkAvailable())) {
                        post(mine, () -> showImmediateNotice(NoticePolicy.KEY_NO_NETWORK, tr(R.string.notice_no_network)));
                    }
                    post(mine, () -> {
                        recordServerDiscoveryMiss();
                        boolean playingNow = isPlayerCurrentlyActive() || isMediaAudioActive();
                        if (NoticePolicy.shouldShowNoServerPlaybackNotice(
                                isUserCustom, respondedOk, netOrAuthErr, playingNow,
                                serverDiscoveryMisses, noServerPlaybackNotifiedForVideo)) {
                            noServerPlaybackNotifiedForVideo = true;
                            showImmediateNotice(NoticePolicy.KEY_NO_SERVER_PLAYBACK,
                                    tr(R.string.notice_no_server_playback));
                        }
                    });
                    return;
                }
                final MediaClient client = matchedClient;
                final MediaClient.SessionState st = matchedState;
                final String itemId = st.playing.itemId;
                if (itemId == null || itemId.isEmpty()) {
                    post(mine, this::recordServerDiscoveryMiss);
                    return;
                }
                // Reuse cached Info if same itemId; otherwise fetch from server
                Info info = Info.read(prefs);
                boolean known = info != null && itemId.equals(info.itemId);
                if (!known) {
                    info = client.info(st.playing);
                    if (mine != load) return;
                    info.title = st.title;
                    info.save(prefs);
                }
                final Info resolvedInfo = info;
                post(mine, () -> {
                    serverDiscoveryInFlight = false;
                    serverDiscoveryMisses = 0;
                    serverDiscoveryNextMs = 0L;
                    serverClockMode = true;
                    serverMetaNullMode = true;
                    serverClockStopped = false;
                    serverClockStoppedItemId = null;
                    serverClient = client;
                    serverItemId = itemId;
                    video = "server:" + itemId;
                    long nowRt = SystemClock.elapsedRealtime();
                    serverClock.reset();
                    serverClock.onPoll(st.positionMs, st.paused, st.speed, nowRt);
                    main.removeCallbacks(serverPoll);
                    if (!screenOff) main.postDelayed(serverPoll, serverClock.nextPollDelayMs(nowRt));
                });
                if (mine != load) return;
                prepare(client, resolvedInfo, mine, known);
                if (known && mine == load) {
                    refreshCachedInfoInBackground(client, resolvedInfo, st.playing, mine);
                }
            } catch (Exception e) {
                boolean ioRetry = e instanceof IOException && !(e instanceof Emby.Failure);
                if (NoticePolicy.shouldShowNoNetworkOnFindRetry(ioRetry, isNetworkAvailable())) {
                    post(mine, () -> showImmediateNotice(NoticePolicy.KEY_NO_NETWORK, tr(R.string.notice_no_network)));
                }
                post(mine, () -> {
                    recordServerDiscoveryMiss();
                    serverItemId = null;
                    serverClient = null;
                    video = null;
                    if (!screenOff) {
                        main.removeCallbacks(watch);
                        main.postDelayed(watch, 4000L);
                    }
                });
            }
        });
    }

    private void triggerImmediateServerPoll(boolean checkItemChange) {
        if (!serverClockMode || serverClockStopped || screenOff || serverClient == null || serverItemId == null) return;
        if (serverPollInFlight) {
            serverPollPendingImmediate = true;
            if (checkItemChange) serverPollPendingCheckItem = true;
            return;
        }
        main.removeCallbacks(serverPoll);
        pollServerClock(checkItemChange);
    }

    private void pollServerClock() {
        pollServerClock(false);
    }

    private void pollServerClock(boolean checkItemChange) {
        if (!serverClockMode || serverClockStopped || screenOff || serverClient == null || serverItemId == null) return;
        if (worker == null || worker.isShutdown()) return;
        if (serverPollInFlight) return;
        serverPollInFlight = true;
        final int mine = load;
        final MediaClient c = serverClient;
        final String id = serverItemId;
        final boolean metaNull = serverMetaNullMode;
        final String pkgSnap = activePkg;
        final String buildModel = Build.MODEL == null ? "" : Build.MODEL;
        final String devName = globalDeviceName();
        final boolean verifyKodiItem = checkItemChange && (c instanceof Kodi);
        worker.execute(() -> {
            try {
                MediaClient.SessionState st = metaNull
                        ? c.deviceSession(pkgSnap, buildModel, devName)
                        : (verifyKodiItem ? ((Kodi) c).sessionStateWithItem() : c.sessionState(id));
                post(mine, () -> {
                    serverPollInFlight = false;
                    if (!serverClockMode || screenOff) return;
                    if (st == null || !st.active || st.ambiguous) {
                        serverClockStopped = true;
                        serverClockStoppedItemId = id;
                        keep(false);
                        forget();
                        return;
                    }
                    // Next episode / switched video while metadata remains null
                    if (metaNull && st.playing != null && st.playing.itemId != null
                            && !st.playing.itemId.isEmpty() && !st.playing.itemId.equals(id)) {
                        forget();
                        serverClockMode = true;
                        serverMetaNullMode = true;
                        discoverDeviceSession(pkgSnap, load);
                        return;
                    }
                    // Kodi switched to another version/item with the same MediaMetadata title
                    if (verifyKodiItem && st.playing != null && st.playing.itemId != null
                            && !st.playing.itemId.isEmpty()
                            && !isKodiCachedInfoMatch(activeInfo, st.playing.itemId, st.durationMs)) {
                        forget();
                        check(false, false);
                        return;
                    }
                    long nowRt = SystemClock.elapsedRealtime();
                    serverClock.onPoll(st.positionMs, st.paused, st.speed, nowRt);
                    updatePlayerImageSubState(st.subtitleIndex);
                    show(isVisible(player == null ? null : player.getPlaybackState()));
                    main.removeCallbacks(serverPoll);
                    if (serverPollPendingImmediate) {
                        boolean nextCheck = serverPollPendingCheckItem;
                        serverPollPendingImmediate = false;
                        serverPollPendingCheckItem = false;
                        pollServerClock(nextCheck);
                    } else if (!screenOff) {
                        main.postDelayed(serverPoll, serverClock.nextPollDelayMs(nowRt));
                    }
                });
            } catch (Exception e) {
                post(mine, () -> {
                    serverPollInFlight = false;
                    if (serverClockMode && !serverClockStopped && !screenOff) {
                        main.removeCallbacks(serverPoll);
                        if (serverPollPendingImmediate) {
                            boolean nextCheck = serverPollPendingCheckItem;
                            serverPollPendingImmediate = false;
                            serverPollPendingCheckItem = false;
                            pollServerClock(nextCheck);
                        } else {
                            main.postDelayed(serverPoll, serverClock.nextPollDelayMs(SystemClock.elapsedRealtime()));
                        }
                    }
                });
            }
        });
    }

    private boolean isPlayerCurrentlyActive() {
        PlaybackState s = player == null ? null : player.getPlaybackState();
        return s != null && s.getState() == PlaybackState.STATE_PLAYING;
    }

    /**
     * Single entry point in CaptionService for querying a MediaClient's currently playing item.
     * User-added third-party server apps (on any of the 6 platforms) ALWAYS use playingStrict;
     * built-in apps keep normal playing() on their built-in platform.
     */
    static Emby.Playing queryPlaying(SharedPreferences prefs, String pkg, MediaClient client,
                                     String title, long duration, boolean lastTry,
                                     String buildModel, String globalDeviceName)
            throws IOException, JSONException {
        if (client == null) return null;
        if ((MediaClient.isUserCustomServerApp(prefs, pkg)
                || MediaClient.isUserCustomServerPlatform(prefs, pkg, client.platformId()))
                && !"other".equals(client.platformId())) {
            return client.playingStrict(title, duration, buildModel, globalDeviceName);
        }
        return client.playing(title, duration, lastTry, buildModel, globalDeviceName);
    }

    static final class MultiPlatformResult {
        final MediaClient matchedClient;
        final Emby.Playing playing;
        final boolean anyRespondedOk;
        final Exception firstError;

        MultiPlatformResult(MediaClient matchedClient, Emby.Playing playing,
                            boolean anyRespondedOk, Exception firstError) {
            this.matchedClient = matchedClient;
            this.playing = playing;
            this.anyRespondedOk = anyRespondedOk;
            this.firstError = firstError;
        }
    }

    /**
     * Queries all signed-in candidate platforms sequentially; first confirmed match wins.
     * A connection/HTTP failure on one platform never stops remaining platforms from being queried.
     */
    static MultiPlatformResult queryMultiPlatform(SharedPreferences prefs, String pkg, List<MediaClient> candidates,
                                                  String title, String mediaId, long duration,
                                                  String buildModel, String globalDeviceName,
                                                  AtomicBoolean cancel, Info cachedHint,
                                                  long sessionPosMs, boolean sessionPaused, boolean hasSessionState) {
        return queryMultiPlatform(prefs, pkg, candidates, title, mediaId, duration, buildModel,
                globalDeviceName, cancel, cachedHint, sessionPosMs, sessionPaused, hasSessionState,
                false, 1, false);
    }

    /**
     * Queries all signed-in candidate platforms sequentially; first confirmed match wins.
     * When allowBuiltInFallback is true (built-in, non-hybrid, non-user-custom apps only) and the
     * primary pass finds no match, restores recent() on attempt > 1 (duration >= MIN_VIDEO_DURATION_MS)
     * and lastTry on the final attempt across each signed-in candidate.
     */
    static MultiPlatformResult queryMultiPlatform(SharedPreferences prefs, String pkg, List<MediaClient> candidates,
                                                  String title, String mediaId, long duration,
                                                  String buildModel, String globalDeviceName,
                                                  AtomicBoolean cancel, Info cachedHint,
                                                  long sessionPosMs, boolean sessionPaused, boolean hasSessionState,
                                                  boolean allowBuiltInFallback, int attempt, boolean lastTry) {
        boolean anyOk = false;
        Exception firstErr = null;
        if (candidates != null) {
            for (MediaClient cand : candidates) {
                if (cand == null) continue;
                if (cancel != null && cancel.get()) break;
                try {
                    if (cand instanceof Silo) {
                        if (cancel != null) ((Silo) cand).setCancelFlag(cancel);
                        Emby.Playing match = ((Silo) cand).findVideo(title, mediaId, duration);
                        anyOk = true;
                        if (match != null) return new MultiPlatformResult(cand, match, true, firstErr);
                        continue;
                    }
                    if (cand instanceof Kodi) {
                        Kodi k = (Kodi) cand;
                        if (cancel != null) k.setCancelFlag(cancel);
                        if (cachedHint != null) k.setCachedHint(cachedHint);
                        k.setMediaSessionHint(sessionPosMs, sessionPaused, hasSessionState);
                    }
                    Emby.Playing match = queryPlaying(prefs, pkg, cand, title, duration, false, buildModel, globalDeviceName);
                    anyOk = true;
                    if (match != null) return new MultiPlatformResult(cand, match, true, firstErr);
                } catch (Exception e) {
                    if (firstErr == null) firstErr = e;
                }
            }
            if (allowBuiltInFallback && (cancel == null || !cancel.get())) {
                if (attempt > 1 && duration >= MIN_VIDEO_DURATION_MS) {
                    for (MediaClient cand : candidates) {
                        if (cand == null) continue;
                        if (cancel != null && cancel.get()) break;
                        try {
                            Emby.Playing match = cand.recent(title, duration);
                            anyOk = true;
                            if (match != null) return new MultiPlatformResult(cand, match, true, firstErr);
                        } catch (Exception e) {
                            if (firstErr == null) firstErr = e;
                        }
                    }
                }
                if (lastTry && (cancel == null || !cancel.get())) {
                    for (MediaClient cand : candidates) {
                        if (cand == null || cand instanceof Silo) continue;
                        if (cancel != null && cancel.get()) break;
                        try {
                            Emby.Playing match = queryPlaying(prefs, pkg, cand, title, duration, true, buildModel, globalDeviceName);
                            anyOk = true;
                            if (match != null) return new MultiPlatformResult(cand, match, true, firstErr);
                        } catch (Exception e) {
                            if (firstErr == null) firstErr = e;
                        }
                    }
                }
            }
        }
        return new MultiPlatformResult(null, null, anyOk, firstErr);
    }

    private Emby.Playing queryPlaying(String pkg, MediaClient client,
                                      String title, long duration, boolean lastTry)
            throws IOException, JSONException {
        String buildModel = Build.MODEL == null ? "" : Build.MODEL;
        return queryPlaying(prefs, pkg, client, title, duration, lastTry, buildModel, globalDeviceName());
    }

    private void find(String pkg, String title, String mediaId, long duration, int mine, int attempt, int offline) {
        if (worker == null || worker.isShutdown()) return;
        MediaClient initialClient = MediaClient.forPackage(this, prefs, pkg);
        if (initialClient == null) return;
        final boolean hybrid = MediaClient.isHybridAddonPlayer(prefs, pkg);
        final boolean userCustomServer = MediaClient.isUserCustomServerApp(prefs, pkg);
        final AtomicBoolean cancel = new AtomicBoolean(false);
        localProbeCancel = cancel;
        if (initialClient instanceof Silo) {
            Silo siloClient = (Silo) initialClient;
            siloClient.setCancelFlag(cancel);
            activeSiloClient = siloClient;
        }
        activeWorkerTask = worker.submit(() -> {
            try {
                if (mine != load || cancel.get()) return;
                MediaClient client = initialClient;
                if (client instanceof GenericMediaClient) {
                    ((GenericMediaClient) client).setCancelFlag(cancel);
                } else if (client instanceof Kodi) {
                    ((Kodi) client).setCancelFlag(cancel);
                }
                // The same video as last time (this service was restarted, or it was paused for long): all known already
                Info info = Info.read(prefs);
                boolean known = isCachedInfoMatch(info, pkg, title, mediaId);
                if (client instanceof Kodi) {
                    ((Kodi) client).setCachedHint(info);
                }
                if (known && info.itemId != null && info.itemId.startsWith("local_")
                        && !(client instanceof GenericMediaClient) && OtherPlayersConfig.isEnabled(prefs, pkg)) {
                    GenericMediaClient gc = new GenericMediaClient(pkg, this, prefs);
                    gc.setCancelFlag(cancel);
                    client = gc;
                }
                if (known && client instanceof GenericMediaClient) {
                    // Always re-check local files & toggles for Other Players so edited/added sidecars or toggle flips take effect
                    String curSig = ((GenericMediaClient) client).checkLocalSignature(title, duration);
                    if (mine != load || cancel.get()) return;
                    if (curSig == null || !curSig.equals(info.localSig)) {
                        known = false;
                    } else if (((GenericMediaClient) client).refreshSavedLocalTracks(info)) {
                        try { info.save(prefs); } catch (Exception ignored) {}
                    }
                }
                if (!known) {
                    long qStart = SystemClock.elapsedRealtime();
                    Emby.Playing p = null;
                    boolean userCustomServerOk = false;
                    Exception userCustomLastErr = null;
                    List<MediaClient> signedInCandidates = MediaClient.signedInServersForPackage(prefs, pkg);
                    boolean useMultiPlatform = (hybrid || userCustomServer || signedInCandidates.size() > 1)
                            && !"other".equals(client.platformId());
                    if (useMultiPlatform) {
                        PlaybackReading hintReading = readPlaybackPosition(SystemClock.elapsedRealtime());
                        String buildModel = Build.MODEL == null ? "" : Build.MODEL;
                        boolean allowBuiltInFallback = !hybrid && !userCustomServer;
                        MultiPlatformResult mr = queryMultiPlatform(
                                prefs, pkg, signedInCandidates, title, mediaId, duration,
                                buildModel, globalDeviceName(), cancel, info,
                                hintReading.valid ? hintReading.positionMs : 0L,
                                hintReading.valid && !hintReading.moving,
                                hintReading.valid,
                                allowBuiltInFallback, attempt, attempt == TRIES);
                        userCustomServerOk = mr.anyRespondedOk;
                        userCustomLastErr = mr.firstError;
                        if (mr.playing != null && mr.matchedClient != null) {
                            client = mr.matchedClient;
                            p = mr.playing;
                            if (client instanceof Silo) activeSiloClient = (Silo) client;
                        }
                        if (p == null && OtherPlayersConfig.isEnabled(prefs, pkg)) {
                            GenericMediaClient gc = new GenericMediaClient(pkg, this, prefs);
                            localProbeCancel = cancel;
                            gc.setCancelFlag(cancel);
                            client = gc;
                            p = queryPlaying(pkg, client, title, duration, false);
                        }
                        if (p == null && userCustomServer && !userCustomServerOk && userCustomLastErr != null) {
                            throw userCustomLastErr;
                        }
                    } else if (client instanceof Silo) {
                        p = ((Silo) client).findVideo(title, mediaId, duration);
                    } else {
                        p = queryPlaying(pkg, client, title, duration, attempt == TRIES);
                        if (p == null && attempt > 1 && duration >= MIN_VIDEO_DURATION_MS) p = client.recent(title, duration);
                    }
                    if (mine != load || cancel.get()) return;
                    if (p == null) {
                        Log.i(TAG, "platform query platform=" + client.platformId()
                                + " ms=" + (SystemClock.elapsedRealtime() - qStart) + " result=not_found");
                        // For Other Players (and Kodi privacy-gated misses), stop silently.
                        if ("other".equals(client.platformId())) return;
                        if (client instanceof Kodi && ((Kodi) client).wasPrivacyRejected()) return;
                        if (userCustomServer && userCustomServerOk) {
                            final boolean respondedOk = userCustomServerOk;
                            final boolean netOrAuthErr = userCustomLastErr != null;
                            post(mine, () -> {
                                boolean playingNow = isPlayerCurrentlyActive() || isMediaAudioActive();
                                if (NoticePolicy.shouldShowNoServerPlaybackNotice(
                                        true, respondedOk, netOrAuthErr, playingNow,
                                        attempt, noServerPlaybackNotifiedForVideo)) {
                                    noServerPlaybackNotifiedForVideo = true;
                                    showImmediateNotice(NoticePolicy.KEY_NO_SERVER_PLAYBACK,
                                            tr(R.string.notice_no_server_playback));
                                }
                            });
                        }
                        if (attempt < TRIES) {
                            again(pkg, title, mediaId, duration, mine, attempt + 1, 0);
                        } else if (!userCustomServer) {
                            post(mine, () -> showImmediateNotice(NoticePolicy.KEY_NO_VIDEO, tr(R.string.notice_no_video)));
                        }
                        return;
                    }
                    if (p.music) return;
                    if (client instanceof Kodi
                            && isKodiCachedInfoMatch(info, p.itemId, ((Kodi) client).lastDurationMs())
                            && info.imdb != null && !info.imdb.isEmpty()) {
                        known = true;
                        Log.i(TAG, "platform query platform=kodi ms=" + (SystemClock.elapsedRealtime() - qStart)
                                + " result=cache_hit");
                    } else {
                        info = client.info(p);
                        info.title = title;
                        info.mediaId = mediaId == null ? "" : mediaId;
                        long resolvedDur = Info.resolveReliableDurationMs(
                                info.mediaSourceDuration,
                                info.itemDuration > 0L ? info.itemDuration : info.duration,
                                duration, currentPlaybackPositionMs(), 0L);
                        info.duration = resolvedDur;
                        if (!"other".equals(client.platformId()) && shouldSkipServerItem(false, info, resolvedDur)) {
                            Log.i(TAG, "platform query platform=" + client.platformId()
                                    + " ms=" + (SystemClock.elapsedRealtime() - qStart)
                                    + " result=skip_short_no_sub dur=" + resolvedDur);
                            return;
                        }
                        info.save(prefs);
                        Log.i(TAG, "platform query platform=" + client.platformId()
                                + " ms=" + (SystemClock.elapsedRealtime() - qStart)
                                + " result=ok tracks=" + info.tracks.size() + " img=" + info.imageTracks.size());
                    }
                }
                if (mine != load || cancel.get()) return;
                long effectiveDur = Info.resolveReliableDurationMs(
                        info.mediaSourceDuration,
                        info.itemDuration > 0L ? info.itemDuration : info.duration,
                        duration, currentPlaybackPositionMs(), 0L);
                info.duration = effectiveDur;
                if (!"other".equals(client.platformId()) && shouldSkipServerItem(false, info, effectiveDur)) {
                    return;
                }
                boolean skipServerSessions = "other".equals(client.platformId())
                        || "silo".equals(client.platformId())
                        || "stremio".equals(client.platformId());
                if (!skipServerSessions && info.itemId != null && !info.itemId.isEmpty()) {
                    final MediaClient sc = client;
                    final String sid = info.itemId;
                    final MediaClient.SessionState initState = (client instanceof Kodi) ? ((Kodi) client).lastSessionState() : null;
                    post(mine, () -> {
                        serverClient = sc;
                        serverItemId = sid;
                        if (serverClockMode && !serverClockStopped && !screenOff) {
                            if (initState != null && initState.active && !serverClock.isInitialized()) {
                                long nowRt = SystemClock.elapsedRealtime();
                                serverClock.onPoll(initState.positionMs, initState.paused, initState.speed, nowRt);
                                show(isVisible(player == null ? null : player.getPlaybackState()));
                            }
                            triggerImmediateServerPoll(false);
                        }
                    });
                }
                prepare(client, info, mine, known);
                if (known && !skipServerSessions && !(client instanceof Kodi) && mine == load) choiceInPlayer(pkg, client, info, duration, mine);
            } catch (MkvSubtitles.CancelledException ignored) {
                // Playback stopped or switched while scanning local subtitles or waiting on Silo: abort silently.
            } catch (Exception e) {
                if (mine != load) return;
                // No way to the server at all: right after the TV starts, the network may still be coming up
                // or it broke off half way
                boolean away = e instanceof SocketException || e instanceof UnknownHostException;
                if (e instanceof IOException && !(e instanceof Emby.Failure) && offline < (away ? 20 : 3)) {
                    if (NoticePolicy.shouldShowNoNetworkOnFindRetry(true, isNetworkAvailable())) {
                        post(mine, () -> showImmediateNotice(NoticePolicy.KEY_NO_NETWORK, tr(R.string.notice_no_network)));
                    }
                    again(pkg, title, mediaId, duration, mine, attempt, offline + 1);
                    return;
                }
                int code = e instanceof Emby.Failure ? ((Emby.Failure) e).code : 0;
                Log.w(TAG, "No subtitle: " + e.getClass().getSimpleName() + " " + code);   // never the address
                post(mine, () -> {
                    if (code == 401) {
                        showImmediateNotice(NoticePolicy.KEY_AUTH_EXPIRED, tr(R.string.notice_auth_expired));
                    } else if (code > 0) {
                        showImmediateNotice(NoticePolicy.KEY_SUB_FAILED_CODE, tr(R.string.notice_sub_failed_code, code));
                    } else {
                        showImmediateNotice(NoticePolicy.KEY_SUB_FAILED, tr(R.string.notice_sub_failed));
                    }
                });
            }
        });
    }

    /** Returns true when refreshed server Info differs in item, source, picked track, or available tracks. */
    static boolean infoTracksChanged(Info oldInfo, Info newInfo) {
        if (oldInfo == null || newInfo == null) return true;
        if (!String.valueOf(oldInfo.itemId).equals(String.valueOf(newInfo.itemId))) return true;
        if (!String.valueOf(oldInfo.sourceId).equals(String.valueOf(newInfo.sourceId))) return true;
        if (oldInfo.picked != newInfo.picked) return true;
        if (oldInfo.tracks.size() != newInfo.tracks.size()) return true;
        for (int i = 0; i < oldInfo.tracks.size(); i++) {
            Emby.Subtitle a = oldInfo.tracks.get(i);
            Emby.Subtitle b = newInfo.tracks.get(i);
            if (a.index != b.index || !String.valueOf(a.sourceId).equals(String.valueOf(b.sourceId))
                    || !String.valueOf(a.language).equals(String.valueOf(b.language))
                    || !String.valueOf(a.codec).equals(String.valueOf(b.codec))) {
                return true;
            }
        }
        return false;
    }

    /** Refreshes cached Info in background without clearing or flickering currently displayed subtitles. */
    private void refreshCachedInfoInBackground(MediaClient client, Info info, Emby.Playing p, int mine) {
        try {
            if (mine != load || p == null || p.music) return;
            Info fresh = client.info(p);
            if (mine != load) return;
            fresh.title = info.title;
            fresh.mediaId = info.mediaId;
            if (p.subtitle >= 0) fresh.picked = p.subtitle;
            if (!infoTracksChanged(info, fresh)) return;
            fresh.save(prefs);
            prepare(client, fresh, mine, false);
        } catch (Exception ignored) {
            // Already showing cached subtitles; keep them undisturbed
        }
    }

    /** Another subtitle or version may have been picked in the player app since. Updates seamlessly only if changed. */
    private void choiceInPlayer(String pkg, MediaClient client, Info info, long duration, int mine) {
        try {
            if (mine != load) return;
            Emby.Playing p = queryPlaying(pkg, client, info.title, duration, false);
            if (mine != load || p == null || p.music) return;
            Info fresh = client.info(p);
            if (mine != load) return;
            fresh.title = info.title;
            fresh.mediaId = info.mediaId;
            fresh.picked = p.subtitle;
            if (!infoTracksChanged(info, fresh)) return;
            fresh.save(prefs);
            prepare(client, fresh, mine, false);
        } catch (Exception ignored) {
            // what is shown already is fine
        }
    }

    /** One subtitle the server won't give, or that has nothing in it. */
    private static final class Refused extends Exception {
        final Emby.Subtitle track;
        final Emby.Failure why;
        Refused(Emby.Subtitle track, Emby.Failure why) { this.track = track; this.why = why; }
    }

    /** On the worker thread. A subtitle that can't be had is left out, and the choice made again without it. */
    static String langFamily(String code) {
        if (code == null || code.isEmpty() || "off".equals(code) || "src".equals(code)) return code == null ? "" : code;
        return Pick.lang(code);
    }

    /** True when candidateFam satisfies wantedFam (includes Bosnian -> Croatian fallback only). */
    static boolean langMatches(String wantedFam, String candidateFam) {
        if (wantedFam == null || wantedFam.isEmpty() || candidateFam == null || candidateFam.isEmpty()) return false;
        return wantedFam.equals(candidateFam) || ("bs".equals(wantedFam) && "hr".equals(candidateFam));
    }

    private static boolean isTradZh(String code) {
        return "zh-TW".equals(code) || "zh".equals(code);
    }

    static List<Srt.Cue> convertZhScript(String langCode, List<Srt.Cue> cues) {
        if (cues == null) return null;
        if (isTradZh(langCode)) return Traditional.all(cues);
        if ("zh-CN".equals(langCode)) return Traditional.allSimplified(cues);
        return cues;
    }

    static Emby.Subtitle trackForLang(List<Emby.Subtitle> tracks, String langCode, Pick pick) {
        String fam = langFamily(langCode);
        if ("zh".equals(fam)) return pick.chinese;
        if ("en".equals(fam)) return pick.english;
        if (fam.isEmpty() || "src".equals(fam) || "off".equals(fam)) return null;
        Emby.Subtitle fallback = null;
        for (Emby.Subtitle t : tracks) {
            if (!t.text) continue;
            if (fam.equals(Pick.lang(t.language))) {
                if (!t.forced) return t;
                if (fallback == null) fallback = t;
            }
        }
        if (fallback != null) return fallback;
        if ("bs".equals(fam)) {
            Emby.Subtitle hrForced = null;
            for (Emby.Subtitle t : tracks) {
                if (!t.text) continue;
                if ("hr".equals(Pick.lang(t.language))) {
                    if (!t.forced) return t;
                    if (hrForced == null) hrForced = t;
                }
            }
            return hrForced;
        }
        return null;
    }

    private void prepare(MediaClient client, Info info, int mine) throws Exception {
        prepare(client, info, mine, false);
    }

    private void prepare(MediaClient client, Info info, int mine, boolean fromCache) throws Exception {
        boolean allowStaleRefresh = fromCache;
        String mainLang = Lang.mainSubtitleLang(prefs);
        String subLang = prefs.getString("sub_lang", "off");
        String mainFam = langFamily(mainLang);
        boolean autoSync = prefs.getBoolean("autosync", true);
        List<Emby.Subtitle> tracks = new ArrayList<>(info.tracks);
        OnlineSubtitles.Result manual = info.onlinePick(prefs);
        if (manual != null) {
            Pick basePick = Pick.choose(tracks, info.audio, null);
            Emby.Subtitle refTrack = autoSync ? referenceTrack(info, basePick, subLang) : null;
            if (arrangeOnline(client, info, refTrack, java.util.Collections.singletonList(manual), false, true, mine)) return;
            post(mine, () -> showImmediateNotice(NoticePolicy.KEY_ONLINE_DOWNLOAD_FAILED, tr(R.string.notice_online_download_failed)));
            return;
        }
        String srcMode = prefs.getString("src_mode", "auto");
        boolean isLocal = info.itemId != null && info.itemId.startsWith("local_");
        boolean prefOnline = prefs.getBoolean("online", true);
        Emby.Failure last = null;
        while (true) {
            Emby.Subtitle wanted = info.wanted(prefs);
            Pick pick = Pick.choose(tracks, info.audio, tracks.contains(wanted) ? wanted : null);
            if (pick.other == null) pick.other = pick.chinese;
            boolean bilingual = !"off".equals(subLang);
            AiConfig.Provider activeAi = AiConfig.active(prefs);
            boolean hasKey = activeAi != null && AiConfig.hasKey(prefs, activeAi.id);
            Emby.Subtitle refTrack = autoSync ? referenceTrack(info, pick, subLang) : null;
            Emby.Subtitle mainTrack = trackForLang(tracks, mainLang, pick);
            boolean wantOnline = shouldTryOnlineBeforeLocal(srcMode, prefOnline, mainTrack != null, !tracks.isEmpty(),
                    hasKey, "src".equals(mainLang), info.own(prefs) != null);
            boolean tryOnline = wantOnline && (!bilingual || !hasKey || refTrack != null || isLocal);
            boolean requireSync = bilingual && hasKey;
            boolean canSearchOnline = tryOnline;
            if (tryOnline) {
                if (isLocal) {
                    boolean resolved = (client instanceof GenericMediaClient)
                            ? ((GenericMediaClient) client).ensureOnlineMetadata(info)
                            : GenericMediaClient.resolveCinemetaInto(prefs, info);
                    if (resolved) {
                        try { info.save(prefs); } catch (Exception ignored) {}
                    } else {
                        canSearchOnline = false;
                    }
                }
                if (canSearchOnline && pick.other == null) {
                    // No embedded/local track at all: search online directly
                    long sStart = SystemClock.elapsedRealtime();
                    post(mine, () -> startProgressNotice(NoticePolicy.KEY_SEARCHING_ONLINE, tr(R.string.notice_searching_online)));
                    List<OnlineSubtitles.Result> found;
                    try {
                        found = OnlineSubtitles.search(info, mainLang, subLang, false, OnlineSubtitles.Keys.from(prefs), hasKey);
                    } catch (Exception ignored) {
                        Log.i(TAG, "online search results=0 ms=" + (SystemClock.elapsedRealtime() - sStart) + " status=error");
                        throw ignored;
                    } finally {
                        post(mine, () -> endProgressNotice(NoticePolicy.KEY_SEARCHING_ONLINE));
                    }
                    if (mine != load) return;
                    List<OnlineSubtitles.Result> matched = new ArrayList<>();
                    for (OnlineSubtitles.Result r : found) if (langMatches(mainFam, r.lang)) matched.add(r);
                    Log.i(TAG, "online search results=" + matched.size() + " ms=" + (SystemClock.elapsedRealtime() - sStart) + " status=ok");
                    if (!matched.isEmpty() && arrangeOnline(client, info, refTrack, matched, requireSync, false, mine)) return;
                }
            }
            if (pick.other == null) {
                boolean onlineFallback = shouldUseOnline(srcMode, prefOnline);
                if (onlineFallback) {
                    boolean canSearch = true;
                    if (isLocal) {
                        canSearch = (client instanceof GenericMediaClient)
                                ? ((GenericMediaClient) client).ensureOnlineMetadata(info)
                                : GenericMediaClient.resolveCinemetaInto(prefs, info);
                    }
                    if (canSearch && mine == load) {
                        post(mine, () -> startProgressNotice(NoticePolicy.KEY_SEARCHING_ONLINE, tr(R.string.notice_searching_online)));
                        List<OnlineSubtitles.Result> found;
                        try {
                            found = OnlineSubtitles.search(info, mainLang, subLang, false, OnlineSubtitles.Keys.from(prefs), hasKey);
                        } finally {
                            post(mine, () -> endProgressNotice(NoticePolicy.KEY_SEARCHING_ONLINE));
                        }
                        if (mine != load) return;
                        if (!found.isEmpty() && arrangeOnline(client, info, null, found, false, false, mine)) return;
                    }
                }
                if (last != null) throw last;
                post(mine, () -> showImmediateNotice(NoticePolicy.KEY_NO_TEXT_SUBS, tr(R.string.notice_no_text_subs)));
                return;
            }
            try {
                // Show original/embedded subtitles immediately; wait for online search before starting AI when eligible
                arrange(client, info, tracks, pick, refTrack, canSearchOnline, requireSync, mine);
                return;
            } catch (Refused r) {
                if (allowStaleRefresh && (r.why == null || r.why.code == 404 || r.why.code == 0)
                        && !"other".equals(client.platformId())) {
                    // A7: Stale cached Info returned 404 or empty subtitle: re-query server tracks immediately
                    allowStaleRefresh = false;
                    try {
                        Emby.Playing curP = queryPlaying(activePkg, client, info.title, info.duration, false);
                        if (curP != null && !curP.music && mine == load) {
                            Info fresh = client.info(curP);
                            fresh.title = info.title;
                            fresh.mediaId = info.mediaId;
                            fresh.save(prefs);
                            info = fresh;
                            tracks = new ArrayList<>(fresh.tracks);
                            last = null;
                            continue;
                        }
                    } catch (Exception ignored) {}
                }
                tracks.remove(r.track);
                last = r.why;
            }
        }
    }

    /** Searches and syncs online subtitles in background while original subtitles are visible; swaps seamlessly or falls back to deferred AI. */
    private void upgradeToOnlineInBackground(MediaClient client, Info info, Emby.Subtitle refTrack,
            List<Srt.Cue> preloadedRef, String mainLang, String subLang, String mainFam, boolean hasKey,
            boolean requireSync, int mine, OnlineWaitGate gate, Runnable startDeferredAi) {
        Thread t = new Thread(() -> {
            boolean adopted = false;
            try {
                if (isOnlineAborted(mine, gate)) return;
                if (info.itemId != null && info.itemId.startsWith("local_")) {
                    boolean resolved = (client instanceof GenericMediaClient)
                            ? ((GenericMediaClient) client).ensureOnlineMetadata(info)
                            : GenericMediaClient.resolveCinemetaInto(prefs, info);
                    if (!resolved || isOnlineAborted(mine, gate)) return;
                    try { info.save(prefs); } catch (Exception ignored) {}
                }
                List<OnlineSubtitles.Result> found = OnlineSubtitles.search(info, mainLang, subLang, false, OnlineSubtitles.Keys.from(prefs), hasKey);
                if (isOnlineAborted(mine, gate)) return;
                List<OnlineSubtitles.Result> matched = new ArrayList<>();
                for (OnlineSubtitles.Result r : found) if (langMatches(mainFam, r.lang)) matched.add(r);
                if (matched.isEmpty() || isOnlineAborted(mine, gate)) return;
                adopted = arrangeOnline(client, info, refTrack, preloadedRef, matched, requireSync, false, mine, gate, true);
            } catch (Exception ignored) {
                // Original subtitles are already displayed; fall back to deferred AI if waiting
            } finally {
                if (activeOnlineUpgradeThread == Thread.currentThread()) {
                    activeOnlineUpgradeThread = null;
                }
                if (!adopted && gate != null) {
                    post(mine, () -> {
                        if (gate.onOnlineFailed(load)) {
                            clearOnlineWait(gate);
                            endProgressNotice(NoticePolicy.KEY_SEARCHING_ONLINE);
                            if (startDeferredAi != null) startDeferredAi.run();
                        }
                    });
                }
            }
        }, "online-upgrade");
        if (gate != null) activeOnlineUpgradeThread = t;
        t.setDaemon(true);
        t.start();
    }

    /**
     * Decides whether online subtitle search should be attempted before using local/embedded tracks.
     * - "online_first": always try online first (unless mainLang is "src" or user manually picked a track).
     * - "auto": skip online when a track already matches mainLang; otherwise try online if enabled.
     * - "ai_first": when tracks exist and an AI key is configured, translate directly without online search;
     *   without an AI key, behave like "auto".
     */
    static boolean shouldTryOnlineBeforeLocal(String srcMode, boolean prefOnline, boolean hasMainTrack,
            boolean hasAnyTrack, boolean hasAiKey, boolean isSrcMain, boolean hasManualTrackPick) {
        if (isSrcMain || hasManualTrackPick) return false;
        if ("online_first".equals(srcMode)) return true;
        if ("ai_first".equals(srcMode)) {
            if (hasAnyTrack && hasAiKey) return false;
            return !hasMainTrack && (prefOnline || !hasAnyTrack);
        }
        return !hasMainTrack && prefOnline;
    }

    /**
     * "ai_first" prefers AI translation when an embedded text track exists, but still falls back
     * to online search when no embedded text track is available (including legacy prefs where online=false).
     */
    static boolean shouldUseOnline(String srcMode, boolean prefOnline) {
        return "ai_first".equals(srcMode) || prefOnline;
    }

    /** Rejects auto-picked online subtitles whose cue span wildly disagrees with the video duration. */
    static boolean cueSpanPlausible(long videoDurationMs, List<Srt.Cue> cues) {
        if (videoDurationMs < 600_000L || cues == null || cues.isEmpty()) return true;
        long lastEnd = 0;
        for (Srt.Cue c : cues) if (c.end > lastEnd) lastEnd = c.end;
        if (lastEnd <= 0) return false;
        long minEnd = Math.round(videoDurationMs * 0.40);
        long maxEnd = Math.round(videoDurationMs * 1.06) + 60_000L;
        return lastEnd >= minEnd && lastEnd <= maxEnd;
    }

    /** Whether an online candidate should be accepted given optional FFsubsync reference alignment. */
    static boolean acceptOnlineCandidate(boolean manualPick, boolean requireSync, boolean hasRefCues, boolean synced) {
        if (manualPick) return true;
        if (requireSync && !synced) return false;
        if (hasRefCues && !synced) return false;
        return true;
    }

    /** Picks a non-forced platform text track to serve as the FFsubsync timing reference. */
    private static Emby.Subtitle referenceTrack(Info info, Pick pick, String subLang) {
        if ("en".equals(subLang) && pick.english != null && !pick.english.forced) return pick.english;
        if (pick.other != null && !pick.other.forced) return pick.other;
        for (Emby.Subtitle t : info.tracks) if (t.text && !t.forced) return t;
        return null;
    }

    /**
     * Pure-Java decision: whether AI translation should wait for an online subtitle search
     * before starting, so online hits incur 0 AI calls while cached AI translations still show immediately.
     */
    static boolean shouldDeferAiForOnlineSearch(boolean canSearchOnline, boolean needMainAi,
            boolean hasMainAiCache, boolean networkAvailable) {
        return canSearchOnline && needMainAi && !hasMainAiCache && networkAvailable;
    }

    /** Returns true if a local AI translation cache file exists and contains at least one line for this cue count. */
    static boolean hasValidAiCache(File cacheFile, int cueCount) {
        if (cacheFile == null || cueCount <= 0 || !cacheFile.isFile() || cacheFile.length() <= 2L) return false;
        try {
            JSONObject o = new JSONObject(new String(Files.readAllBytes(cacheFile.toPath()), StandardCharsets.UTF_8));
            if (o.optInt("count", -1) != cueCount) return false;
            JSONObject lines = o.optJSONObject("lines");
            return lines != null && lines.length() > 0;
        } catch (Exception ignored) {
            return false;
        }
    }

    /**
     * Pure-Java state machine coordinating a single load's wait-for-online-before-AI window.
     * Ensures mutual exclusion between adopting an online subtitle and starting deferred AI:
     * online hit -> 0 AI calls; online failure or 20s timeout -> immediate AI; late online result
     * after timeout or cancel (video switch, stop, manual pick, settings change) -> discarded.
     */
    static final class OnlineWaitGate {
        enum State { WAITING, ADOPTED_ONLINE, STARTED_AI, CANCELLED }

        final int loadGeneration;
        final long budgetMs;
        private State state = State.WAITING;

        OnlineWaitGate(int loadGeneration) {
            this(loadGeneration, AUTO_ONLINE_BUDGET_MS);
        }

        OnlineWaitGate(int loadGeneration, long budgetMs) {
            this.loadGeneration = loadGeneration;
            this.budgetMs = budgetMs;
        }

        synchronized State state() {
            return state;
        }

        synchronized boolean isWaiting(int currentLoad) {
            return state == State.WAITING && currentLoad == loadGeneration;
        }

        synchronized boolean tryAdoptOnline(int currentLoad) {
            if (state != State.WAITING || currentLoad != loadGeneration) return false;
            state = State.ADOPTED_ONLINE;
            return true;
        }

        synchronized boolean onOnlineFailed(int currentLoad) {
            if (state != State.WAITING || currentLoad != loadGeneration) return false;
            state = State.STARTED_AI;
            return true;
        }

        synchronized boolean onTimeout(int currentLoad) {
            if (state != State.WAITING || currentLoad != loadGeneration) return false;
            state = State.STARTED_AI;
            return true;
        }

        synchronized void cancel() {
            if (state == State.WAITING) {
                state = State.CANCELLED;
            }
        }
    }

    private boolean isOnlineAborted(int mine, OnlineWaitGate gate) {
        return mine != load || (gate != null && !gate.isWaiting(load));
    }

    /** Tries up to three online candidates until one downloads, parses, and (when available) syncs cleanly. */
    private boolean arrangeOnline(MediaClient client, Info info, Emby.Subtitle refTrack,
            List<OnlineSubtitles.Result> candidates, boolean requireSync, boolean manualPick, int mine) throws Exception {
        return arrangeOnline(client, info, refTrack, null, candidates, requireSync, manualPick, mine, null, false);
    }

    private boolean arrangeOnline(MediaClient client, Info info, Emby.Subtitle refTrack, List<Srt.Cue> preloadedRef,
            List<OnlineSubtitles.Result> candidates, boolean requireSync, boolean manualPick, int mine, OnlineWaitGate gate, boolean silentUpgrade) throws Exception {
        if (isOnlineAborted(mine, gate)) return false;
        List<Srt.Cue> refCues = preloadedRef;
        if (refCues == null && refTrack != null) {
            try { refCues = get(client, info, refTrack, mine); }
            catch (Exception ignored) { refCues = null; }
        }
        if (isOnlineAborted(mine, gate)) return false;
        boolean hasRef = refCues != null && refCues.size() >= 8;
        if (requireSync && !hasRef) return false;
        int tried = 0;
        for (OnlineSubtitles.Result r : candidates) {
            if (isOnlineAborted(mine, gate)) return false;
            if (tried++ >= 3) break;
            List<Srt.Cue> loaded = getOnline(info, r, mine, gate, silentUpgrade);
            if (isOnlineAborted(mine, gate)) return false;
            if (loaded == null || loaded.isEmpty()) continue;
            if (!manualPick && !cueSpanPlausible(info.duration, loaded)) continue;
            boolean synced = false;
            if (hasRef) {
                if (!silentUpgrade) {
                    post(mine, () -> startProgressNotice(NoticePolicy.KEY_SYNCING_SUBS, tr(R.string.notice_syncing_subs)));
                }
                SubtitleSync.Result sync;
                try {
                    sync = SubtitleSync.align(refCues, loaded);
                } finally {
                    if (!silentUpgrade) post(mine, () -> endProgressNotice(NoticePolicy.KEY_SYNCING_SUBS));
                }
                if (isOnlineAborted(mine, gate)) return false;
                double minConf = requireSync ? 0.65 : 0.55;
                if (sync != null && sync.confidence >= minConf) {
                    List<Srt.Cue> aligned = sync.apply(loaded);
                    if (!aligned.isEmpty()) {
                        loaded = aligned;
                        synced = true;
                        Log.i(TAG, String.format("FFsubsync aligned: offset=%dms scale=%.5f seg=%d conf=%.2f",
                                sync.offsetMs, sync.scale, sync.segmentCount(), sync.confidence));
                    }
                }
            }
            if (!acceptOnlineCandidate(manualPick, requireSync, hasRef, synced)) continue;
            final List<Srt.Cue> ready = loaded;
            String mainLang = Lang.mainSubtitleLang(prefs);
            String subLang = prefs.getString("sub_lang", "off");
            String mainFam = langFamily(mainLang);
            String subFam = langFamily(subLang);
            String onlineLang = SubtitleLang.needsDetection(r.lang) ? SubtitleLang.detectFromCues(ready) : r.lang;
            String onlineFam = "zh".equals(r.lang) || Plan.chinese(ready) ? "zh" : r.lang;
            String refLang = synced && refCues != null && refTrack != null ? refTrack.language : "";
            String refFam = !refLang.isEmpty() ? Pick.lang(refLang) : "";

            List<Srt.Cue> blank = new ArrayList<>();
            for (Srt.Cue c : ready) blank.add(new Srt.Cue(c.start, c.end, ""));

            List<Srt.Cue> mainReady = null;
            if ("src".equals(mainLang)) mainReady = ready;
            else if (langMatches(mainFam, onlineFam)) mainReady = convertZhScript(mainLang, ready);
            else if (!refFam.isEmpty() && langMatches(mainFam, refFam)) mainReady = convertZhScript(mainLang, refCues);
            boolean needMainAi = mainReady == null;
            String mainLayerLang = "src".equals(mainLang) ? onlineLang : mainLang;
            Layer a = new Layer(needMainAi ? blank : mainReady, needMainAi, mainLayerLang);

            Layer b = null;
            boolean needSubAi = false;
            if (!"off".equals(subLang)) {
                List<Srt.Cue> subReady = null;
                String subLayerLang = subLang;
                if ("src".equals(subLang)) {
                    if (synced && refCues != null && langMatches(mainFam, onlineFam)) {
                        subReady = refCues;
                        subLayerLang = refLang;
                    } else if (!langMatches(mainFam, onlineFam)) {
                        subReady = ready;
                        subLayerLang = onlineLang;
                    }
                } else if (langMatches(subFam, onlineFam)) {
                    subReady = convertZhScript(subLang, ready);
                } else if (!refFam.isEmpty() && langMatches(subFam, refFam)) {
                    subReady = convertZhScript(subLang, refCues);
                }
                if (subReady != null) {
                    b = new Layer(subReady, false, subLayerLang);
                } else if (!"src".equals(subLang)) {
                    needSubAi = true;
                    b = new Layer(blank, true, subLang);
                }
            }
            final Layer topLayer = a, subLayer = b;
            final String onlineSourceLang = onlineLang;
            final boolean translateMain = needMainAi, translateSub = needSubAi;
            File cached = onlineFile(info, r);
            String name = cached.getName();
            if (cached.exists()) cached.setLastModified(System.currentTimeMillis());
            if (isOnlineAborted(mine, gate)) return false;
            post(mine, () -> {
                if (gate != null) {
                    if (!gate.tryAdoptOnline(load)) return;
                    clearOnlineWait(gate);
                    endProgressNotice(NoticePolicy.KEY_SEARCHING_ONLINE);
                }
                // End any running translators before swapping in upgraded online layers
                for (Translator tr : translators) tr.end();
                translators.clear();
                mainTranslator = null;
                subTranslator = null;
                activeInfo = info;
                lastPlayerSubtitleIndex = info.picked;
                suppressMainForImageSub = shouldSuppressMainForPlayerImageSub(info, info.picked, mainLang);
                cues = ready;
                sourceLangCode = onlineSourceLang;
                layers[0] = topLayer;
                layers[1] = subLayer;
                if (silentUpgrade) {
                    cancelNoticeRunnables();
                    putNoticeOverlay(null);
                    NoticePolicy.DisplayEvent ev = screenOff ? null : noticeSession.onSilentOnlineUpgrade(
                            formatNoticeText(tr(R.string.notice_switched_online)), SystemClock.elapsedRealtime());
                    if (ev != null) applyDisplayEvent(ev);
                    else show();
                } else {
                    handleSubtitlesLoaded();
                    show();
                }
                if (translateMain) translate(mainLang, name, info, ready, topLayer, mine, true);
                if (translateSub && subLayer != null) translate(subLang, name, info, ready, subLayer, mine, false);
                scheduleImageSubPollIfNeeded();
            });
            return true;
        }
        return false;
    }

    private File onlineFile(Info info, OnlineSubtitles.Result r) {
        String key = ("online_" + info.itemId + "_" + r.provider + "_" + r.id).replaceAll("[^A-Za-z0-9_-]", "");
        return new File(getCacheDir(), key + ".srt");
    }

    private List<Srt.Cue> getOnline(Info info, OnlineSubtitles.Result r, int mine, OnlineWaitGate gate, boolean silent) {
        if (isOnlineAborted(mine, gate)) return null;
        File kept = onlineFile(info, r);
        Object lock = onlineDownloadLocks.computeIfAbsent(kept.getPath(), k -> new Object());
        synchronized (lock) {
            File half = null;
            try {
                if (isOnlineAborted(mine, gate)) return null;
                if (kept.exists()) {
                    List<Srt.Cue> before = Srt.parse(new String(Files.readAllBytes(kept.toPath()), StandardCharsets.UTF_8));
                    if (!before.isEmpty()) {
                        kept.setLastModified(System.currentTimeMillis());
                        String onlineLang = SubtitleLang.needsDetection(r.lang) ? SubtitleLang.detectFromCues(before) : r.lang;
                        return SubtitleLang.repairCorruptedAlbanian(onlineLang, before);
                    }
                }
                if (!silent) {
                    post(mine, () -> startProgressNotice(NoticePolicy.KEY_DOWNLOADING_ONLINE, tr(R.string.notice_downloading_online)));
                }
                String text;
                try {
                    text = OnlineSubtitles.download(r, OnlineSubtitles.Keys.from(prefs), info.season, info.episode, getCacheDir());
                } finally {
                    if (!silent) post(mine, () -> endProgressNotice(NoticePolicy.KEY_DOWNLOADING_ONLINE));
                }
                if (isOnlineAborted(mine, gate)) return null;
                List<Srt.Cue> read = Srt.parse(text);
                if (read.isEmpty()) return null;
                half = new File(kept.getPath() + "." + Thread.currentThread().getId() + "." + System.nanoTime() + ".tmp");
                Files.write(half.toPath(), text.getBytes(StandardCharsets.UTF_8));
                Files.move(half.toPath(), kept.toPath(), StandardCopyOption.REPLACE_EXISTING);
                half = null;
                clear(this);
                String onlineLang = SubtitleLang.needsDetection(r.lang) ? SubtitleLang.detectFromCues(read) : r.lang;
                return SubtitleLang.repairCorruptedAlbanian(onlineLang, read);
            } catch (Exception e) {
                Log.w(TAG, "Online subtitle failed: " + e.getClass().getSimpleName());
                return null;
            } finally {
                if (half != null) half.delete();
            }
        }
    }

    /** Gets the subtitles this way of showing needs, and has the rest translated. */
    private void arrange(MediaClient client, Info info, List<Emby.Subtitle> tracks, Pick pick,
            Emby.Subtitle refTrack, boolean canSearchOnline, boolean requireSync, int mine) throws Exception {
        String mainLang = Lang.mainSubtitleLang(prefs);
        String subLang = prefs.getString("sub_lang", "off");
        Emby.Subtitle mainTrack = trackForLang(tracks, mainLang, pick);
        Emby.Subtitle subTrack = trackForLang(tracks, subLang, pick);

        List<Srt.Cue> mainReady = null;
        if (mainTrack != null) {
            List<Srt.Cue> got = get(client, info, mainTrack, mine);
            mainReady = convertZhScript(mainLang, got);
        }
        List<Srt.Cue> subReady = null;
        if (subTrack != null) {
            List<Srt.Cue> got = (subTrack == mainTrack && mainReady != null) ? mainReady : get(client, info, subTrack, mine);
            subReady = convertZhScript(subLang, got);
        }

        boolean needOriginal = "src".equals(mainLang) || "src".equals(subLang)
                || mainReady == null || (!"off".equals(subLang) && subReady == null);
        List<Srt.Cue> rawOriginal = needOriginal || (mainReady == null && subReady == null)
                ? get(client, info, pick.other, mine)
                : (mainReady != null ? mainReady : subReady);

        // Post-load language detection (e.g. MKV without Cues): avoid wasting AI translating same language
        if (SubtitleLang.needsDetection(pick.other.language)) {
            String detected = SubtitleLang.detectFromCues(rawOriginal);
            if (!detected.isEmpty()) {
                pick.other.language = detected;
                try { info.save(prefs); } catch (Exception ignored) {}
            }
        }
        final List<Srt.Cue> original = SubtitleLang.repairCorruptedAlbanian(pick.other.language, rawOriginal);
        long refinedDur = Info.resolveReliableDurationMs(
                info.mediaSourceDuration,
                info.itemDuration > 0L ? info.itemDuration : info.duration,
                0L, currentPlaybackPositionMs(), original);
        if (refinedDur != info.duration) {
            info.duration = refinedDur;
            try { info.save(prefs); } catch (Exception ignored) {}
        }
        String mainFam = langFamily(mainLang);
        String subFam = langFamily(subLang);
        String origFam = Pick.lang(pick.other.language);

        if ("src".equals(mainLang)) mainReady = original;
        else if (mainReady == null && langMatches(mainFam, origFam)) {
            mainReady = convertZhScript(mainLang, original);
        } else if (mainReady == null && "zh".equals(mainFam) && Plan.chinese(original)) {
            mainReady = convertZhScript(mainLang, original);
        }
        if ("src".equals(subLang) && pick.other != mainTrack && !("zh".equals(mainFam) && Plan.chinese(original))) {
            subReady = original;
        } else if (subReady == null && langMatches(subFam, origFam)) {
            subReady = convertZhScript(subLang, original);
        } else if (subReady == null && "zh".equals(subFam) && Plan.chinese(original)) {
            subReady = convertZhScript(subLang, original);
        }

        AiConfig.Provider activeAi = AiConfig.active(prefs);
        boolean hasKey = activeAi != null && AiConfig.hasKey(prefs, activeAi.id);
        final String origLang = pick.other.language;
        boolean mainShowsOriginal = "src".equals(mainLang) || (mainReady == null && !hasKey);
        // Without an AI key, show the local/original subtitle directly instead of leaving the screen blank
        if (mainReady == null && !hasKey) mainReady = original;

        boolean needMainAi = mainReady == null;
        boolean needSubAi = !"off".equals(subLang) && !"src".equals(subLang) && subReady == null && hasKey;

        List<Srt.Cue> blank = new ArrayList<>();
        for (Srt.Cue c : original) blank.add(new Srt.Cue(c.start, c.end, ""));
        Layer top = new Layer(needMainAi ? blank : mainReady, needMainAi, mainShowsOriginal ? origLang : mainLang);
        Layer under = null;
        if (subReady != null) under = new Layer(subReady, false, "src".equals(subLang) ? origLang : subLang);
        else if (needSubAi) under = new Layer(blank, true, subLang);
        if (under != null && !under.translated && !top.translated) {
            under.cues = Timeline.snap(under.cues, top.cues, 400);
        }

        final Layer a = top, b = under;
        String name = file(info, pick.other).getName();
        File mainCacheFile = new File(getFilesDir(), mainLang + "/" + name + ".json");
        long nowMs = System.currentTimeMillis();
        for (File f : new File[] {file(info, pick.other),
                mainTrack == null ? null : file(info, mainTrack),
                subTrack == null ? null : file(info, subTrack),
                mainCacheFile,
                "off".equals(subLang) ? null : new File(getFilesDir(), subLang + "/" + name + ".json")}) {
            if (f != null && f.exists()) {
                if (f.getName().endsWith(".srt")) SUBTITLE_CACHE.touch(f, nowMs);
                else f.setLastModified(nowMs);
            }
        }
        boolean hasMainAiCache = needMainAi && hasValidAiCache(mainCacheFile, original.size());
        boolean netAvailable = !canSearchOnline || isNetworkAvailable();
        boolean deferAi = shouldDeferAiForOnlineSearch(canSearchOnline, needMainAi, hasMainAiCache, netAvailable);
        List<Srt.Cue> preloadedRef = (refTrack != null && refTrack == pick.other) ? original : null;
        post(mine, () -> {
            activeInfo = info;
            lastPlayerSubtitleIndex = info.picked;
            suppressMainForImageSub = shouldSuppressMainForPlayerImageSub(info, info.picked, mainLang);
            cues = original;
            sourceLangCode = origLang;
            layers[0] = a;
            layers[1] = b;
            handleSubtitlesLoaded();
            show();
            Runnable startAi = () -> {
                if (needMainAi) translate(mainLang, name, info, original, a, mine, true);
                if (needSubAi && b != null) translate(subLang, name, info, original, b, mine, false);
            };
            if (deferAi) {
                cancelPendingOnlineWait();
                OnlineWaitGate gate = new OnlineWaitGate(mine, AUTO_ONLINE_BUDGET_MS);
                activeOnlineWaitGate = gate;
                startProgressNotice(NoticePolicy.KEY_SEARCHING_ONLINE, tr(R.string.notice_searching_online));
                pendingOnlineWaitTimeout = () -> {
                    if (gate.onTimeout(load)) {
                        clearOnlineWait(gate);
                        endProgressNotice(NoticePolicy.KEY_SEARCHING_ONLINE);
                        Log.i(TAG, "online wait timed out after " + AUTO_ONLINE_BUDGET_MS + "ms; starting AI");
                        startAi.run();
                    }
                };
                main.postDelayed(pendingOnlineWaitTimeout, AUTO_ONLINE_BUDGET_MS);
                upgradeToOnlineInBackground(client, info, refTrack, preloadedRef, mainLang, subLang, mainFam, hasKey, requireSync, mine, gate, startAi);
            } else {
                startAi.run();
                if (canSearchOnline && netAvailable) {
                    upgradeToOnlineInBackground(client, info, refTrack, preloadedRef, mainLang, subLang, mainFam, hasKey, requireSync, mine, null, null);
                }
            }
            scheduleImageSubPollIfNeeded();
        });
    }

    static final String PREF_CACHE_DAYS = "cache_days";
    static final String PREF_CACHE_MAX_MB = "cache_max_mb";

    private static List<File> cacheFiles(Context c) {
        List<File> dirs = new ArrayList<>();
        dirs.add(c.getCacheDir());
        dirs.add(new File(c.getFilesDir(), "zh"));
        for (String[] lang : Lang.SUBTITLE_LANGUAGES) dirs.add(new File(c.getFilesDir(), lang[0]));
        List<File> all = new ArrayList<>();
        for (File dir : dirs) {
            File[] files = dir.listFiles((d, name) ->
                    name.endsWith(".srt") || name.endsWith(".json") || name.endsWith(".zip")
                            || name.endsWith(".new") || name.endsWith(".tmp"));
            if (files != null) all.addAll(Arrays.asList(files));
        }
        return all;
    }

    /** Total bytes used by cached subtitles, translations, and season-pack ZIPs. */
    static long cacheSizeBytes(Context c) {
        long total = 0;
        for (File f : cacheFiles(c)) total += f.length();
        return total;
    }

    /** Deletes all cached subtitles, translations, season-pack ZIPs, and interrupted .tmp files. */
    static void clearAllCache(Context c) {
        SUBTITLE_CACHE.clear();
        for (File f : cacheFiles(c)) f.delete();
        SUBTITLE_CACHE.clear();
    }

    private static int parsePrefInt(SharedPreferences p, String key, int def) {
        try { return Integer.parseInt(p.getString(key, String.valueOf(def))); }
        catch (Exception e) { return def; }
    }

    /**
     * Enforces user-configured cache retention days (default 7d) and max cache size (default 100 MB).
     * Also cleans stale .tmp files left behind by interrupted downloads.
     */
    static void clear(Context c) {
        SharedPreferences p = c.getSharedPreferences("emby", MODE_PRIVATE);
        int days = parsePrefInt(p, PREF_CACHE_DAYS, 7);
        int maxMb = parsePrefInt(p, PREF_CACHE_MAX_MB, 100);
        List<File> files = cacheFiles(c);
        long now = System.currentTimeMillis();
        long cutoff = days > 0 ? now - days * 24L * 3600_000L : 0L;
        long staleTmpCutoff = now - 60_000L;
        long totalBytes = 0;
        List<File> kept = new ArrayList<>(files.size());
        for (File f : files) {
            boolean staleTmp = f.getName().endsWith(".tmp") && f.lastModified() < staleTmpCutoff;
            if (staleTmp || (cutoff > 0 && f.lastModified() < cutoff)) {
                if (f.delete()) SUBTITLE_CACHE.invalidate(f);
            } else {
                totalBytes += f.length();
                kept.add(f);
            }
        }
        long maxBytes = maxMb > 0 ? maxMb * 1024L * 1024L : 0L;
        if (maxBytes > 0 && totalBytes > maxBytes) {
            kept.sort((a, b) -> Long.compare(a.lastModified(), b.lastModified()));
            long targetBytes = (maxBytes * 4L) / 5L;
            long recentGuard = System.currentTimeMillis() - 60_000L;
            for (File f : kept) {
                if (totalBytes <= targetBytes) break;
                if (f.lastModified() >= recentGuard) continue;
                long len = f.length();
                if (f.delete()) {
                    SUBTITLE_CACHE.invalidate(f);
                    totalBytes -= len;
                }
            }
        }
    }

    static String trackCacheName(Info info, Emby.Subtitle t) {
        String suffix = (t.cacheTag != null && !t.cacheTag.isEmpty()) ? t.cacheTag : String.valueOf(t.index);
        return (info.itemId + "_" + t.sourceId + "_" + suffix).replaceAll("[^A-Za-z0-9_-]", "") + ".srt";
    }

    /** Privacy gate for AI translation: omit title/filename for Cinemeta-unmatched local/home videos. */
    static String aiShowTitle(Info info) {
        if (info == null) return "";
        if (info.itemId != null && info.itemId.startsWith("local_")) {
            if (info.imdb == null || info.imdb.isEmpty()) return "";
            return joinShowTitle(info.seriesName, info.name);
        }
        if (info.itemId != null && info.itemId.startsWith("kodi_")) {
            if (info.imdb == null || info.imdb.isEmpty()) return "";
            return joinShowTitle(info.seriesName, info.name);
        }
        return joinShowTitle(info.seriesName, Info.plain(info.title));
    }

    private static String joinShowTitle(String seriesName, String episodeTitle) {
        String s = seriesName == null ? "" : seriesName.trim();
        String t = episodeTitle == null ? "" : episodeTitle.trim();
        if (s.isEmpty()) return t;
        if (t.isEmpty()) return s;
        if (t.equalsIgnoreCase(s) || t.toLowerCase(java.util.Locale.ROOT).startsWith(s.toLowerCase(java.util.Locale.ROOT))) {
            return t;
        }
        return s + " - " + t;
    }

    private File file(Info info, Emby.Subtitle t) {
        return new File(getCacheDir(), trackCacheName(info, t));
    }

    private long currentPlaybackPositionMs() {
        try {
            PlaybackReading r = readPlaybackPosition(SystemClock.elapsedRealtime());
            if (r.valid) return r.positionMs;
        } catch (Throwable ignored) {}
        return 0L;
    }

    private List<Srt.Cue> get(MediaClient client, Info info, Emby.Subtitle t, int mine) throws Exception {
        long startMs = SystemClock.elapsedRealtime();
        File kept = file(info, t);
        try {
            SubtitleFileCache.LoadResult cached = SUBTITLE_CACHE.load(kept, () -> mine != load);
            if (cached != null) {
                Log.i(TAG, "load original source=" + (t != null ? t.sourceId : "") + " cues=" + cached.cues.size()
                        + " ms=" + (SystemClock.elapsedRealtime() - startMs)
                        + " cached=" + (cached.fromMemory ? "memory" : "true"));
                return t != null ? SubtitleLang.repairCorruptedAlbanian(t.language, cached.cues) : cached.cues;       // else the TV went off while it was being written: get it again
            }
        } catch (InterruptedException ie) {
            if (mine != load) throw new MkvSubtitles.CancelledException();
            Thread.currentThread().interrupt();
            throw new MkvSubtitles.CancelledException();
        } catch (IOException ioe) {
            if (mine != load) throw new MkvSubtitles.CancelledException();
            throw ioe;
        }
        post(mine, () -> startProgressNotice(NoticePolicy.KEY_LOADING_SUBS, tr(R.string.notice_loading_subs)));
        String srt;
        GenericMediaClient gc = (client instanceof GenericMediaClient && t != null && "local_mkv".equals(t.sourceId))
                ? (GenericMediaClient) client : null;
        if (gc != null) {
            final String mainLang = Lang.mainSubtitleLang(prefs);
            gc.setPlaybackHintPositionMs(currentPlaybackPositionMs());
            gc.setMkvProgressListener(partialSrt -> {
                if (mine != load) return;
                List<Srt.Cue> partial = Srt.parse(partialSrt);
                if (partial.isEmpty()) return;
                final List<Srt.Cue> fixedPartial = SubtitleLang.repairCorruptedAlbanian(t.language, partial);
                List<Srt.Cue> display = convertZhScript(mainLang, fixedPartial);
                final String partialLang = "src".equals(mainLang) ? t.language : mainLang;
                post(mine, () -> {
                    cues = fixedPartial;
                    sourceLangCode = t.language;
                    layers[0] = new Layer(display, false, partialLang);
                    layers[1] = null;
                    handleSubtitlesLoaded();
                    show();
                });
            });
        }
        try {
            srt = client.download(info.itemId, t);
        } catch (MkvSubtitles.CancelledException ce) {
            throw ce;
        } catch (Emby.Failure e) {
            if (e.code == 401) throw e;
            throw new Refused(t, e);
        } finally {
            if (gc != null) gc.setMkvProgressListener(null);
            post(mine, () -> endProgressNotice(NoticePolicy.KEY_LOADING_SUBS));
        }
        if (mine != load) throw new MkvSubtitles.CancelledException();
        List<Srt.Cue> read = Srt.parse(srt);
        if (read.isEmpty()) throw new Refused(t, new Emby.Failure(0, ""));
        if (t != null) read = SubtitleLang.repairCorruptedAlbanian(t.language, read);
        if (mine != load) throw new MkvSubtitles.CancelledException();
        File half = new File(kept.getPath() + "." + Thread.currentThread().getId() + "." + System.nanoTime() + ".tmp");
        try {
            Files.write(half.toPath(), srt.getBytes(StandardCharsets.UTF_8));
            Files.move(half.toPath(), kept.toPath(), StandardCopyOption.REPLACE_EXISTING);
        } finally {
            if (half.exists()) half.delete();
        }
        clear(this);
        SUBTITLE_CACHE.put(kept, read);
        Log.i(TAG, "load original source=" + (t != null ? t.sourceId : "") + " cues=" + read.size()
                + " ms=" + (SystemClock.elapsedRealtime() - startMs) + " cached=false");
        return read;
    }

    private void translate(String targetLang, String name, Info info, List<Srt.Cue> original, Layer layer, int mine, boolean isMain) {
        AiConfig.Provider ai = AiConfig.active(prefs);
        if (ai == null) return;
        String apiKey = AiConfig.apiKey(prefs, ai.id);
        String aiModel = AiConfig.model(prefs, ai.id);
        String endpoint = AiConfig.endpoint(prefs, ai.id);
        Translator t = new Translator(new File(getFilesDir(), targetLang + "/" + name + ".json"),
                ai.id, apiKey, aiModel, endpoint, targetLang, aiShowTitle(info), original, new Translator.Host() {
            @Override public int current() { return current; }
            @Override public void translated(Map<Integer, String> all) {
                List<Srt.Cue> now = new ArrayList<>(layer.cues);
                for (Map.Entry<Integer, String> e : all.entrySet()) {
                    int idx = e.getKey();
                    if (idx >= 0 && idx < original.size() && idx < now.size()) {
                        Srt.Cue c = original.get(idx);
                        now.set(idx, new Srt.Cue(c.start, c.end, e.getValue()));
                    }
                }
                post(mine, () -> {
                    layer.cues = now;
                    if (!isMain && current >= 0 && current < now.size() && !now.get(current).text.isEmpty()) {
                        endProgressNotice(NoticePolicy.KEY_AI_TRANSLATING);
                    }
                    show();
                });
            }
            @Override public void stopped(String why) {
                post(mine, () -> showImmediateNotice(NoticePolicy.KEY_AI_ERR_FAILED, why));
            }
            @Override public void stopped(Translator.StopReason reason, String providerName, String detail, String fallback) {
                String key = NoticePolicy.stopReasonKey(reason, detail != null && !detail.isEmpty());
                post(mine, () -> showImmediateNotice(key, formatTranslatorStop(reason, providerName, detail)));
            }
            @Override public void status(Translator.StatusEvent event, String providerName) {
                if (event == Translator.StatusEvent.TRANSLATING) {
                    post(mine, () -> startTranslatingNotice(providerName));
                } else if (event == Translator.StatusEvent.WAITING_ORIGINAL) {
                    post(mine, () -> {
                        boolean mainTranslated = layers[0] != null && layers[0].translated;
                        String key = NoticePolicy.resolveSlowTranslationNoticeKey(isMain, suppressMainForImageSub, mainTranslated);
                        if (NoticePolicy.KEY_AI_SLOW.equals(key)) {
                            showImmediateNotice(NoticePolicy.KEY_AI_SLOW, tr(R.string.notice_ai_slow));
                        } else {
                            showImmediateNotice(NoticePolicy.KEY_AI_TRANSLATING,
                                    tr(R.string.notice_ai_translating, providerName), NoticePolicy.Priority.INFO);
                        }
                    });
                } else if (event == Translator.StatusEvent.SPARE_MODEL) {
                    post(mine, () -> showImmediateNotice(
                            NoticePolicy.KEY_AI_SPARE_MODEL, tr(R.string.notice_ai_spare_model, providerName)));
                } else if (event == Translator.StatusEvent.RETRYING) {
                    final boolean netOk = isNetworkAvailable();
                    post(mine, () -> {
                        String key = NoticePolicy.resolveRetryNoticeKey(netOk);
                        if (NoticePolicy.KEY_NO_NETWORK.equals(key)) {
                            showImmediateNotice(NoticePolicy.KEY_NO_NETWORK, tr(R.string.notice_no_network));
                        } else {
                            showImmediateNotice(NoticePolicy.KEY_AI_RETRYING, tr(R.string.notice_ai_retrying, providerName));
                        }
                    });
                }
            }
            @Override public void switched(String fromProviderName, String toProviderName) {
                post(mine, () -> showImmediateNotice(
                        NoticePolicy.KEY_AI_SWITCHED, tr(R.string.notice_ai_switched, fromProviderName, toProviderName)));
            }
        });
        t.setAudioLanguage(AiClient.inferAudioLanguageWithConfidence(info));
        t.setFallbackTargets(AiConfig.fallbackTargets(prefs));
        t.setNetworkCheck(this::isNetworkAvailable);
        t.setWarmupMs(TRANSLATE_WARMUP_MS);
        if (isMain) mainTranslator = t;
        else subTranslator = t;
        if (systemPaused || (isMain && suppressMainForImageSub)) {
            t.setPaused(true, isMain && suppressMainForImageSub ? "player_image_sub" : "playback_or_screen");
        }
        translators.add(t);
        t.start();
    }

    private boolean isNetworkAvailable() {
        try {
            android.net.ConnectivityManager cm = (android.net.ConnectivityManager) getSystemService(Context.CONNECTIVITY_SERVICE);
            if (cm == null) return true;
            if (android.os.Build.VERSION.SDK_INT >= 23) {
                android.net.Network net = cm.getActiveNetwork();
                if (net == null) return false;
                android.net.NetworkCapabilities caps = cm.getNetworkCapabilities(net);
                return caps != null && caps.hasCapability(android.net.NetworkCapabilities.NET_CAPABILITY_INTERNET);
            }
            android.net.NetworkInfo info = cm.getActiveNetworkInfo();
            return info != null && info.isConnected();
        } catch (Throwable ignored) {
            return true;
        }
    }

    private String formatTranslatorStop(Translator.StopReason reason, String name, String detail) {
        if (reason == Translator.StopReason.BAD_KEY) return tr(R.string.ai_err_bad_key, name);
        if (reason == Translator.StopReason.QUOTA_EXCEEDED) return tr(R.string.ai_err_quota, name);
        if (reason == Translator.StopReason.REGION_BLOCKED) return tr(R.string.ai_err_region, name);
        if (reason == Translator.StopReason.BILLING_REQUIRED) return tr(R.string.ai_err_billing, name);
        if (reason == Translator.StopReason.RATE_LIMITED) return tr(R.string.ai_err_rate_limit, name);
        if (reason == Translator.StopReason.UNREACHABLE) return tr(R.string.ai_err_unreachable, name);
        if (detail != null && !detail.isEmpty()) return tr(R.string.ai_err_failed_detail, name, detail);
        return tr(R.string.ai_err_failed, name);
    }

    private void again(String pkg, String title, String mediaId, long duration, int mine, int attempt, int offline) {
        post(mine, () -> {
            if (pendingAgain != null) main.removeCallbacks(pendingAgain);
            pendingAgain = () -> {
                pendingAgain = null;
                if (mine == load) find(pkg, title, mediaId, duration, mine, attempt, offline);
            };
            main.postDelayed(pendingAgain, 4000);
        });
    }

    private void post(int mine, Runnable r) { main.post(() -> { if (mine == load) r.run(); }); }

    private String tr(int resId) {
        return Lang.wrap(this).getString(resId);
    }

    private String tr(int resId, Object... args) {
        return Lang.wrap(this).getString(resId, args);
    }

    static boolean isImageSubtitleCodec(String codec) {
        if (codec == null) return false;
        String c = codec.toLowerCase(Locale.ROOT);
        return c.contains("pgs") || c.contains("vobsub") || c.contains("dvd") || c.contains("dvb") || c.contains("xsub");
    }

    static boolean isImageSubtitleTrack(Emby.Subtitle t) {
        if (t == null) return false;
        return !t.text || isImageSubtitleCodec(t.codec);
    }

    static boolean hasImageSubtitleTrack(Info info) {
        if (info == null) return false;
        for (Emby.Subtitle t : info.allSubtitleTracks()) {
            if (isImageSubtitleTrack(t)) return true;
        }
        return false;
    }

    /**
     * Returns true when the player (Emby/Jellyfin) has an active image subtitle (PGS/VobSub/DVB)
     * whose language matches SubOverlay's main subtitle language (Traditional & Simplified Chinese both match "zh").
     */
    static boolean shouldSuppressMainForPlayerImageSub(Info info, int activeSubIndex, String mainLang) {
        if (info == null || activeSubIndex < 0) return false;
        String mainFam = langFamily(mainLang);
        if (mainFam.isEmpty() || "off".equals(mainFam) || "src".equals(mainFam)) return false;
        for (Emby.Subtitle t : info.allSubtitleTracks()) {
            if (t.index != activeSubIndex) continue;
            if (!isImageSubtitleTrack(t)) return false;
            String trackFam = langFamily(Pick.lang(t.language));
            if (trackFam.isEmpty() && t.title != null) {
                String lower = t.title.toLowerCase(Locale.ROOT);
                if (lower.contains("chinese") || lower.contains("中文") || lower.contains("繁") || lower.contains("简")
                        || lower.contains("簡") || lower.contains("chi") || lower.contains("zho")) {
                    trackFam = "zh";
                }
            }
            return mainFam.equals(trackFam);
        }
        return false;
    }

    static boolean supportsPlayerImageSubDetection(String platformId) {
        return "emby".equals(platformId) || "jellyfin".equals(platformId);
    }

    private void scheduleImageSubPollIfNeeded() {
        main.removeCallbacks(imageSubPoll);
        if (serverClockMode || screenOff || serverClient == null || serverItemId == null || activeInfo == null) return;
        if (!supportsPlayerImageSubDetection(serverClient.platformId())) return;
        if (!hasImageSubtitleTrack(activeInfo)) return;
        main.postDelayed(imageSubPoll, IMAGE_SUB_POLL_MS);
    }

    private void pollPlayerImageSub() {
        if (serverClockMode || screenOff || serverClient == null || serverItemId == null || activeInfo == null) return;
        if (!supportsPlayerImageSubDetection(serverClient.platformId()) || !hasImageSubtitleTrack(activeInfo)) return;
        if (systemPaused || worker == null || worker.isShutdown()) {
            main.postDelayed(imageSubPoll, IMAGE_SUB_POLL_MS);
            return;
        }
        final int mine = load;
        final MediaClient c = serverClient;
        final String id = serverItemId;
        worker.execute(() -> {
            try {
                MediaClient.SessionState st = c.sessionState(id);
                post(mine, () -> {
                    if (st != null && st.active) {
                        updatePlayerImageSubState(st.subtitleIndex);
                    }
                    scheduleImageSubPollIfNeeded();
                });
            } catch (Exception ignored) {
                post(mine, this::scheduleImageSubPollIfNeeded);
            }
        });
    }

    private void updatePlayerImageSubState(int subIdx) {
        if (activeInfo == null || prefs == null) return;
        if (subIdx == lastPlayerSubtitleIndex) return;
        lastPlayerSubtitleIndex = subIdx;
        String mainLang = Lang.mainSubtitleLang(prefs);
        boolean suppress = shouldSuppressMainForPlayerImageSub(activeInfo, subIdx, mainLang);
        if (suppress == suppressMainForImageSub) return;
        suppressMainForImageSub = suppress;
        Log.i(TAG, "image sub suppress=" + suppress + " reason=" + (suppress ? "player_image_sub" : "player_sub_changed"));
        applyTranslatorPauseStates(suppress ? "player_image_sub" : "player_sub_changed");
        removeSubtitleViewsOnly();
        show();
    }

    private String formatNoticeText(String body) {
        if (body == null || body.trim().isEmpty()) return "";
        return tr(R.string.notice_prefix, body);
    }

    private void cancelNoticeRunnables() {
        if (pendingProgressNotice != null) {
            main.removeCallbacks(pendingProgressNotice);
            pendingProgressNotice = null;
        }
        if (pendingNoticeHide != null) {
            main.removeCallbacks(pendingNoticeHide);
            pendingNoticeHide = null;
        }
    }

    private void scheduleProgressSchedule(NoticePolicy.ProgressSchedule sched) {
        if (sched == null) return;
        if (pendingProgressNotice != null) {
            main.removeCallbacks(pendingProgressNotice);
            pendingProgressNotice = null;
        }
        if (sched.immediateDisplay != null) {
            applyDisplayEvent(sched.immediateDisplay);
            return;
        }
        if (sched.clearedPreviousActive) {
            if (pendingNoticeHide != null) {
                main.removeCallbacks(pendingNoticeHide);
                pendingNoticeHide = null;
            }
            putNoticeOverlay(null);
        }
        final int token = sched.pendingToken;
        pendingProgressNotice = () -> {
            pendingProgressNotice = null;
            if (screenOff) return;
            NoticePolicy.DisplayEvent ev = noticeSession.onProgressDelayElapsed(token, SystemClock.elapsedRealtime());
            applyDisplayEvent(ev);
        };
        main.postDelayed(pendingProgressNotice, NoticePolicy.PROGRESS_DELAY_MS);
    }

    private void startProgressNotice(String key, String body) {
        if (screenOff) return;
        String formatted = formatNoticeText(body);
        if (formatted.isEmpty()) return;
        scheduleProgressSchedule(noticeSession.requestProgress(key, formatted, SystemClock.elapsedRealtime()));
    }

    private void startTranslatingNotice(String providerName) {
        if (screenOff) return;
        String formatted = formatNoticeText(tr(R.string.notice_ai_translating, providerName));
        if (formatted.isEmpty()) return;
        scheduleProgressSchedule(noticeSession.requestTranslatingStart(formatted, SystemClock.elapsedRealtime()));
    }

    private void endProgressNotice(String expectedKey) {
        String prevPending = noticeSession.pendingKey();
        boolean clearedActive = noticeSession.cancelProgress(expectedKey, SystemClock.elapsedRealtime());
        if (prevPending != null && !noticeSession.hasPending() && pendingProgressNotice != null) {
            main.removeCallbacks(pendingProgressNotice);
            pendingProgressNotice = null;
        }
        if (clearedActive) {
            if (pendingNoticeHide != null) {
                main.removeCallbacks(pendingNoticeHide);
                pendingNoticeHide = null;
            }
            putNoticeOverlay(null);
        }
    }

    private void showImmediateNotice(String key, String body) {
        showImmediateNotice(key, body, NoticePolicy.priorityForKey(key));
    }

    private void showImmediateNotice(String key, String body, NoticePolicy.Priority priority) {
        if (screenOff) return;
        String formatted = formatNoticeText(body);
        if (formatted.isEmpty()) return;
        String prevPending = noticeSession.pendingKey();
        NoticePolicy.DisplayEvent ev = noticeSession.requestImmediate(key, formatted, priority, SystemClock.elapsedRealtime());
        if (prevPending != null && !noticeSession.hasPending() && pendingProgressNotice != null) {
            main.removeCallbacks(pendingProgressNotice);
            pendingProgressNotice = null;
        }
        applyDisplayEvent(ev);
    }

    private void handleSubtitlesLoaded() {
        String prevPending = noticeSession.pendingKey();
        NoticePolicy.SubtitlesArrivalEffect effect = noticeSession.onSubtitlesAvailable(SystemClock.elapsedRealtime());
        if (prevPending != null && !noticeSession.hasPending() && pendingProgressNotice != null) {
            main.removeCallbacks(pendingProgressNotice);
            pendingProgressNotice = null;
        }
        if (effect == NoticePolicy.SubtitlesArrivalEffect.CLEARED) {
            if (pendingNoticeHide != null) {
                main.removeCallbacks(pendingNoticeHide);
                pendingNoticeHide = null;
            }
            putNoticeOverlay(null);
        } else if (effect == NoticePolicy.SubtitlesArrivalEffect.MOVED_TO_TOP) {
            putNoticeOverlay(noticeSession.activeMessage(SystemClock.elapsedRealtime()));
        }
    }

    private void recordAndScheduleDisplay(NoticePolicy.DisplayEvent ev) {
        if (ev == null) return;
        if (pendingNoticeHide != null) {
            main.removeCallbacks(pendingNoticeHide);
            pendingNoticeHide = null;
        }
        Log.i(TAG, NoticePolicy.formatLogLine(ev.key, ev.logicalPos));
        if (!ev.sticky) {
            final int token = ev.activeToken;
            pendingNoticeHide = () -> {
                pendingNoticeHide = null;
                if (screenOff) return;
                handleTimeoutResult(noticeSession.onDisplayTimeout(token, SystemClock.elapsedRealtime()));
            };
            main.postDelayed(pendingNoticeHide, NoticePolicy.DISPLAY_DURATION_MS);
        }
    }

    private void handleTimeoutResult(NoticePolicy.TimeoutResult res) {
        if (res == null || !res.expired) return;
        if (res.restored != null) {
            applyDisplayEvent(res.restored);
        } else {
            putNoticeOverlay(null);
        }
    }

    private void syncNoticeOverlay(long nowRt) {
        if (!screenOff) {
            NoticePolicy.TimeoutResult expired = noticeSession.expireIfDue(nowRt);
            if (expired.expired) {
                if (expired.restored != null) {
                    recordAndScheduleDisplay(expired.restored);
                } else if (pendingNoticeHide != null) {
                    main.removeCallbacks(pendingNoticeHide);
                    pendingNoticeHide = null;
                }
            }
        }
        putNoticeOverlay(noticeSession.activeMessage(nowRt));
    }

    private void applyDisplayEvent(NoticePolicy.DisplayEvent ev) {
        if (ev == null) return;
        recordAndScheduleDisplay(ev);
        show();
    }

    private boolean isMainSubtitleReadyAt(int cur) {
        if (cues == null || cues.isEmpty() || layers[0] == null || suppressMainForImageSub) return false;
        List<Srt.Cue> mainCues = layers[0].cues;
        if (mainCues == null || mainCues.isEmpty()) return false;
        if (!layers[0].translated) return true;
        int idx = Math.max(0, Math.min(cur, mainCues.size() - 1));
        String t = mainCues.get(idx).text;
        return t != null && !t.isEmpty();
    }

    private boolean isVisible(PlaybackState s) {
        if (activePkg == null) return false;
        if (front.is(activePkg)) return true;
        return isPipSubsEnabled(this, prefs) && s != null && s.getState() == PlaybackState.STATE_PLAYING;
    }

    /** Shows what belongs to this moment, and comes back exactly when that changes: nothing runs in between. */
    private void show() {
        PlaybackState s = player == null ? null : player.getPlaybackState();
        PlaybackState raw = rawPlaybackStateFor(player);
        MediaMetadata m = player == null ? null : player.getMetadata();
        long metaDur = m != null ? m.getLong(MediaMetadata.METADATA_KEY_DURATION) : 0L;
        long knownRealDur = activeInfo != null ? activeInfo.duration : 0L;
        PlaybackState effective = (raw != null && shouldUseRawCallbackState(
                metaDur, sampleOf(s), sampleOf(raw), knownRealDur, SystemClock.elapsedRealtime())) ? raw : s;
        show(isVisible(effective));
    }

    private void show(boolean seen) {
        main.removeCallbacks(tick);
        if (!seen) { hide(); return; }
        long nowRt = SystemClock.elapsedRealtime();
        if (cues == null) {
            removeSubtitleViewsOnly();
            syncNoticeOverlay(nowRt);
            return;
        }
        PlaybackReading r = readPlaybackPosition(nowRt);
        if (!r.valid) {
            removeSubtitleViewsOnly();
            syncNoticeOverlay(nowRt);
            return;
        }
        boolean moving = r.moving;
        float speed = r.speed;
        long now = r.positionMs - prefs.getInt("shift", 0);
        int cur = Plan.current(cues, now);
        current = cur;
        if (cur != lastPokedCurrent || lastPokedPosMs == Long.MIN_VALUE || Math.abs(now - lastPokedPosMs) > 5_000L) {
            lastPokedCurrent = cur;
            lastPokedPosMs = now;
            for (Translator t : translators) t.poke(cur, now, speed, moving);
        }
        boolean two = layers[1] != null;
        String text = suppressMainForImageSub ? "" : Timeline.at(layers[0].cues, now);
        String under = two ? Timeline.at(layers[1].cues, now) : "";
        boolean showingOriginalFallback = false;
        if (!suppressMainForImageSub) {
            String original = Timeline.at(cues, now);
            if (text.isEmpty() && layers[0].translated && !original.isEmpty()) { text = original; under = ""; showingOriginalFallback = true; }     // not translated yet
        }
        Locale uiLoc = Lang.uiLocale(this);
        Locale mainLoc = Lang.localeFor(showingOriginalFallback ? sourceLangCode : layers[0].langCode, uiLoc);
        Locale subLoc = two ? Lang.localeFor(layers[1].langCode, uiLoc) : uiLoc;
        put(text, under, two, suppressMainForImageSub, mainLoc, subLoc);
        if (!screenOff && isMainSubtitleReadyAt(cur)) {
            String prevPending = noticeSession.pendingKey();
            NoticePolicy.DisplayEvent readyEv = noticeSession.onMainSubtitleReady(
                    formatNoticeText(tr(R.string.notice_subs_ready)), nowRt);
            if (prevPending != null && !noticeSession.hasPending() && pendingProgressNotice != null) {
                main.removeCallbacks(pendingProgressNotice);
                pendingProgressNotice = null;
            }
            recordAndScheduleDisplay(readyEv);
        }
        syncNoticeOverlay(nowRt);
        long next = Long.MAX_VALUE;
        if (moving) for (List<Srt.Cue> c : Arrays.asList(cues, layers[0].cues, two ? layers[1].cues : cues)) {
            long n = Timeline.next(c, now);
            if (n >= 0) next = Math.min(next, n);
        }
        if (next == Long.MAX_VALUE) next = -1;
        if (next >= 0) main.postDelayed(tick, Math.max(16L, (long) Math.ceil((next - now) / speed)));
    }

    static int overlayWindowAnimationsFor(int mode) {
        switch (mode) {
            case CaptionView.MODE_BOTH:
            case CaptionView.MODE_MAIN_ONLY:
            case CaptionView.MODE_SUB_ONLY:
            case CaptionView.MODE_NOTICE:
            default:
                return R.style.SubOverlay_NoWindowAnimation;
        }
    }

    static final float PHONE_OVERLAY_ALPHA = 0.8f;

    static WindowManager.LayoutParams createOverlayParams(int mode, boolean top, int marginPx, int heightPx) {
        WindowManager.LayoutParams p = new WindowManager.LayoutParams(WindowManager.LayoutParams.MATCH_PARENT,
                heightPx, WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
                        | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN, PixelFormat.TRANSLUCENT);
        p.gravity = top ? Gravity.TOP : Gravity.BOTTOM;
        p.y = marginPx;
        p.windowAnimations = overlayWindowAnimationsFor(mode);
        p.setTitle("SubOverlay");
        return p;
    }

    /** Single MATCH_PARENT x MATCH_PARENT overlay window params for phones/tablets (never moved or resized). */
    static WindowManager.LayoutParams createSingleWindowOverlayParams() {
        WindowManager.LayoutParams p = new WindowManager.LayoutParams(
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                        | WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
                        | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.TRANSLUCENT);
        p.gravity = Gravity.TOP | Gravity.START;
        p.x = 0;
        p.y = 0;
        p.alpha = PHONE_OVERLAY_ALPHA;
        p.windowAnimations = R.style.SubOverlay_NoWindowAnimation;
        p.setTitle("SubOverlay");
        return p;
    }

    private boolean ensurePhoneOverlay(WindowManager wm) {
        if (phoneOverlay != null) return true;
        PhoneOverlayView host = new PhoneOverlayView(this, prefs);
        try {
            wm.addView(host, createSingleWindowOverlayParams());
            phoneOverlay = host;
            return true;
        } catch (RuntimeException e) {
            phoneOverlay = null;
            Log.w(TAG, "No phone overlay: " + e.getClass().getSimpleName());
            return false;
        }
    }

    private NoticePolicy.Placement computeNoticePlacement() {
        int[] screen = CaptionView.realScreenSize(this);
        int width = screen[0];
        int height = screen[1];
        boolean portrait = width < height;
        boolean hasSubs = noticeSession.hasSubtitles() || (cues != null && !cues.isEmpty());
        boolean mainTop = CaptionView.isTop(prefs);
        int mainMarginPx = CaptionView.mainMargin(this, prefs);
        boolean fixed = CaptionView.useFixedOverlayHeight(this);

        boolean two = layers[1] != null;
        boolean oppositeSplit = two && (CaptionView.isOppositeSideSplit(prefs) || suppressMainForImageSub);
        boolean sameSideTwo = two && !oppositeSplit;
        boolean mainOccupiesTop = hasSubs && !suppressMainForImageSub && mainTop;
        boolean mainOccupiesBottom = hasSubs && (suppressMainForImageSub || !mainTop);
        boolean subOccupiesTop = hasSubs && oppositeSplit && (suppressMainForImageSub || CaptionView.isSubTop(prefs));
        boolean subOccupiesBottom = hasSubs && oppositeSplit && !suppressMainForImageSub && !CaptionView.isSubTop(prefs);

        boolean topOccupied = mainOccupiesTop || subOccupiesTop;
        boolean bottomOccupied = mainOccupiesBottom || subOccupiesBottom;

        int topSubtitleBottomPx = 0;
        if (mainOccupiesTop) {
            int topMarginPx = sameSideTwo
                    ? SubtitleLayout.sameSideOuterMarginPx(height, CaptionView.mainPos(prefs), CaptionView.subPos(prefs))
                    : mainMarginPx;
            int estH = Math.round(CaptionView.textSizePx(width, height, CaptionView.mainScale(prefs), false) * (sameSideTwo ? 3.8f : 2.5f));
            int measuredH = view != null ? (fixed ? view.measureRequiredHeightPx(width) : view.getHeight()) : 0;
            topSubtitleBottomPx = Math.max(topSubtitleBottomPx, topMarginPx + Math.max(measuredH, estH));
        }
        if (subOccupiesTop) {
            int subMarginPx = suppressMainForImageSub
                    ? CaptionView.marginFor(this, "top")
                    : CaptionView.subMargin(this, prefs);
            int estH = Math.round(CaptionView.textSizePx(width, height, CaptionView.subScale(prefs), true) * 1.8f);
            int measuredH = subView != null ? (fixed ? subView.measureRequiredHeightPx(width) : subView.getHeight()) : 0;
            topSubtitleBottomPx = Math.max(topSubtitleBottomPx, subMarginPx + Math.max(measuredH, estH));
        }

        return NoticePolicy.resolvePlacement(
                hasSubs,
                mainTop,
                mainMarginPx,
                topOccupied,
                bottomOccupied,
                CaptionView.marginFor(this, "top_edge"),
                CaptionView.marginFor(this, "bottom_edge"),
                topSubtitleBottomPx,
                height,
                portrait,
                CaptionView.portraitTopSafeMarginPx(width, height));
    }

    /** Status banner positioned at main subtitle area before subtitles exist, or non-overlapping top/safe area after. */
    private void putNoticeOverlay(String text) {
        boolean fixed = CaptionView.useFixedOverlayHeight(this);
        if (!fixed) {
            boolean hasSubs = noticeSession.hasSubtitles() || (cues != null && !cues.isEmpty());
            if (text == null || text.isEmpty()) {
                noticeViewText = null;
                if (phoneOverlay != null) {
                    phoneOverlay.setNotice("", hasSubs, suppressMainForImageSub, Lang.uiLocale(this));
                }
                return;
            }
            if (!Settings.canDrawOverlays(this)) return;
            if (phoneOverlay != null && phoneOverlay.hasVisibleNotice() && text.equals(noticeViewText)) {
                return;
            }
            WindowManager wm = getSystemService(WindowManager.class);
            if (wm == null || !ensurePhoneOverlay(wm)) return;
            phoneOverlay.setNotice(text, hasSubs, suppressMainForImageSub, Lang.uiLocale(this));
            noticeViewText = text;
            return;
        }

        if (text == null || text.isEmpty()) {
            noticeViewText = null;
            if (noticeView != null) {
                noticeView.setOverlayVisible(false, true);
            }
            return;
        }
        if (!Settings.canDrawOverlays(this)) return;
        NoticePolicy.Placement pl = computeNoticePlacement();
        boolean top = pl.gravity == NoticePolicy.PhysicalGravity.TOP;
        int gravity = top ? Gravity.TOP : Gravity.BOTTOM;
        int marginY = pl.marginPx;
        if (noticeView != null
                && noticeViewGravity == gravity
                && noticeViewMarginY == marginY
                && noticeView.hasVisibleContent()
                && text.equals(noticeViewText)) {
            return;
        }
        WindowManager wm = getSystemService(WindowManager.class);
        if (wm == null) return;
        int[] screen = CaptionView.realScreenSize(this);
        if (noticeView == null) {
            noticeView = new CaptionView(this, prefs, CaptionView.MODE_NOTICE);
            noticeView.setVerticalEdge(top);
            int h = Math.max(1, screen[1] - marginY);
            try {
                wm.addView(noticeView, createOverlayParams(CaptionView.MODE_NOTICE, top, marginY, h));
                noticeViewGravity = gravity;
                noticeViewMarginY = marginY;
                noticeViewFixedHeightPx = h;
            } catch (RuntimeException e) {
                noticeView = null;
                noticeViewText = null;
                noticeViewGravity = -1;
                noticeViewMarginY = -1;
                noticeViewFixedHeightPx = 0;
                Log.w(TAG, "No notice overlay: " + e.getClass().getSimpleName());
                return;
            }
        } else if (noticeViewGravity != gravity || noticeViewMarginY != marginY) {
            try {
                wm.removeView(noticeView);
            } catch (IllegalArgumentException ignored) {}
            noticeView.setVerticalEdge(top);
            int h = Math.max(1, screen[1] - marginY);
            try {
                wm.addView(noticeView, createOverlayParams(CaptionView.MODE_NOTICE, top, marginY, h));
                noticeViewGravity = gravity;
                noticeViewMarginY = marginY;
                noticeViewFixedHeightPx = h;
            } catch (RuntimeException e) {
                noticeView = null;
                noticeViewText = null;
                noticeViewGravity = -1;
                noticeViewMarginY = -1;
                noticeViewFixedHeightPx = 0;
                Log.w(TAG, "Notice re-add failed: " + e.getClass().getSimpleName());
                return;
            }
        }
        noticeView.setNoticeLocale(Lang.uiLocale(this));
        noticeView.setNotice(text);
        int gap = SubtitleLayout.gapForHeight(screen[1]);
        int availNoticeH = Math.max(1, screen[1] - marginY);
        if (top && view != null && view.hasVisibleContent() && !CaptionView.isTop(prefs)) {
            int subTopPx = screen[1] - CaptionView.mainMargin(this, prefs) - view.measureRequiredHeightPx(screen[0]);
            if (subTopPx > marginY + gap) {
                availNoticeH = Math.min(availNoticeH, subTopPx - gap - marginY);
            }
        }
        final int noticeLimitH = availNoticeH;
        SubtitleLayout.findMaxFittingScale(scale -> {
            noticeView.setTextScaleFactor(scale);
            return noticeView.measureRequiredHeightPx(screen[0]) <= noticeLimitH;
        });
        noticeViewText = text;
        noticeView.setOverlayVisible(true, true);
    }

    private void put(String text, String under, boolean two, boolean tempSubTop, Locale mainLocale, Locale subLocale) {
        boolean fixed = CaptionView.useFixedOverlayHeight(this);
        if (!fixed) {
            if (text.isEmpty() && under.isEmpty()) {
                if (phoneOverlay != null) phoneOverlay.clearSubtitles();
                return;
            }
            if (!Settings.canDrawOverlays(this)) return;
            WindowManager wm = getSystemService(WindowManager.class);
            if (wm == null || !ensurePhoneOverlay(wm)) return;
            boolean hasSubs = noticeSession.hasSubtitles() || (cues != null && !cues.isEmpty());
            phoneOverlay.setSubtitles(text, under, two, tempSubTop, mainLocale, subLocale, hasSubs, suppressMainForImageSub);
            boolean oppositeSplit = two && (tempSubTop || CaptionView.isOppositeSideSplit(prefs));
            boolean sameSideTwo = two && !oppositeSplit;
            String displayedMain = (!tempSubTop && !text.isEmpty()) ? text : "";
            String displayedSub = ((oppositeSplit || sameSideTwo) && !under.isEmpty()) ? under : "";
            if (!screenOff) noticeSession.onSubtitleDisplayed(displayedMain, displayedSub);
            return;
        }

        String mainPos = CaptionView.mainPos(prefs);
        String subPos = tempSubTop ? "top" : CaptionView.subPos(prefs);
        boolean oppositeSplit = two && (tempSubTop || CaptionView.isOppositeSideSplit(prefs));
        boolean sameSideTwo = two && !oppositeSplit;
        boolean isFollow = "follow".equals(subPos);
        boolean secondAboveMain = sameSideTwo && SubtitleLayout.isSecondAboveMain(mainPos, subPos);

        if (subView != null && (subViewTempTop != tempSubTop || !oppositeSplit)) {
            WindowManager wm = getSystemService(WindowManager.class);
            try { if (wm != null) wm.removeView(subView); } catch (IllegalArgumentException ignored) {}
            subView = null;
            subViewFixedHeightPx = 0;
            subViewTempTop = false;
        }
        if (text.isEmpty() && under.isEmpty()) {
            if (view != null) view.setOverlayVisible(false, true);
            if (subView != null) subView.setOverlayVisible(false, true);
            return;
        }
        if (!Settings.canDrawOverlays(this)) return;
        WindowManager wm = getSystemService(WindowManager.class);
        if (wm == null) return;
        int[] screen = CaptionView.realScreenSize(this);
        int mainScale = CaptionView.mainScale(prefs);
        int subScale = CaptionView.subScale(prefs);
        String displayedMain = "";
        String displayedSub = "";

        if (!oppositeSplit) {
            boolean mainTop = CaptionView.isTop(prefs);
            int outerMargin = sameSideTwo
                    ? SubtitleLayout.sameSideOuterMarginPx(screen[1], mainPos, subPos)
                    : CaptionView.mainMargin(this, prefs);
            if (view == null) {
                view = new CaptionView(this, prefs, CaptionView.MODE_BOTH);
                view.setVerticalEdge(mainTop);
                int h = Math.max(1, screen[1] - outerMargin);
                try {
                    wm.addView(view, createOverlayParams(CaptionView.MODE_BOTH, mainTop, outerMargin, h));
                    viewFixedHeightPx = h;
                } catch (RuntimeException e) {
                    view = null;
                    viewFixedHeightPx = 0;
                    Log.w(TAG, "No overlay: " + e.getClass().getSimpleName());
                    return;
                }
            }
            view.setSecondAboveMain(secondAboveMain);
            view.setTextLocales(mainLocale, two ? subLocale : null);
            view.resetChildMargins();
            if (sameSideTwo) {
                view.setSameSide(text, under, isFollow);
            } else {
                view.set(text, "", false);
            }
            String effectiveSubPos = sameSideTwo ? subPos : "follow";
            final SubtitleLayout.Result[] layoutHolder = new SubtitleLayout.Result[1];
            SubtitleLayout.findMaxFittingScale(scale -> {
                view.setTextScaleFactor(scale);
                int mainH = text.isEmpty() ? 0 : view.measureMainHeightPx(screen[0]);
                int subH = (!sameSideTwo || under.isEmpty()) ? 0 : view.measureSubHeightPx(screen[0]);
                SubtitleLayout.Result r = SubtitleLayout.compute(
                        screen[0], screen[1], mainPos, effectiveSubPos, mainScale, subScale, mainH, subH);
                layoutHolder[0] = r;
                return r.scale >= 0.999f;
            });
            SubtitleLayout.Result layout = layoutHolder[0];
            view.applySameSideLayout(layout, outerMargin, screen[1], mainTop, secondAboveMain);
            boolean anyVisible = !text.isEmpty() || (sameSideTwo && !under.isEmpty());
            view.setOverlayVisible(anyVisible, true);
            if (!text.isEmpty()) displayedMain = text;
            if (sameSideTwo && !under.isEmpty()) displayedSub = under;
            if (!screenOff) noticeSession.onSubtitleDisplayed(displayedMain, displayedSub);
            return;
        }

        // Opposite-side split (top vs bottom) or tempSubTop
        if (!tempSubTop) {
            boolean mainTop = CaptionView.isTop(prefs);
            int mainMargin = CaptionView.mainMargin(this, prefs);
            if (view == null) {
                view = new CaptionView(this, prefs, CaptionView.MODE_MAIN_ONLY);
                view.setVerticalEdge(mainTop);
                int h = Math.max(1, screen[1] - mainMargin);
                try {
                    wm.addView(view, createOverlayParams(CaptionView.MODE_MAIN_ONLY, mainTop, mainMargin, h));
                    viewFixedHeightPx = h;
                } catch (RuntimeException e) {
                    view = null;
                    viewFixedHeightPx = 0;
                    Log.w(TAG, "No overlay: " + e.getClass().getSimpleName());
                    return;
                }
            }
            view.setTextLocales(mainLocale, null);
            view.setTextScaleFactor(1.0f);
            view.resetChildMargins();
            view.set(text, "", false);
        } else if (view != null) {
            view.setOverlayVisible(false, true);
        }

        boolean subTop = tempSubTop || CaptionView.isSubTop(prefs);
        int subMargin = tempSubTop ? CaptionView.marginFor(this, "top") : CaptionView.subMargin(this, prefs);
        if (subView == null) {
            subView = new CaptionView(this, prefs, CaptionView.MODE_SUB_ONLY);
            subView.setVerticalEdge(subTop);
            int h = Math.max(1, screen[1] - subMargin);
            try {
                wm.addView(subView, createOverlayParams(CaptionView.MODE_SUB_ONLY, subTop, subMargin, h));
                subViewFixedHeightPx = h;
                subViewTempTop = tempSubTop;
            } catch (RuntimeException e) {
                subView = null;
                subViewFixedHeightPx = 0;
                subViewTempTop = false;
                if (!screenOff) noticeSession.onSubtitleDisplayed(displayedMain, displayedSub);
                return;
            }
        }
        subView.setTextLocales(null, subLocale);
        subView.setTextScaleFactor(1.0f);
        subView.resetChildMargins();
        subView.set("", under, true);

        SubtitleLayout.findMaxFittingScale(scale -> {
            if (!tempSubTop && view != null) view.setTextScaleFactor(scale);
            subView.setTextScaleFactor(scale);
            int mainH = (!tempSubTop && view != null && !text.isEmpty()) ? view.measureMainHeightPx(screen[0]) : 0;
            int subH = !under.isEmpty() ? subView.measureSubHeightPx(screen[0]) : 0;
            SubtitleLayout.Result r = SubtitleLayout.compute(
                    screen[0], screen[1], mainPos, subPos, mainScale, subScale, mainH, subH);
            return r.scale >= 0.999f;
        });

        if (!tempSubTop && view != null) {
            boolean mainVisible = !text.isEmpty();
            view.setOverlayVisible(mainVisible, true);
            if (mainVisible) displayedMain = text;
        }
        boolean subVisible = !under.isEmpty();
        subView.setOverlayVisible(subVisible, true);
        if (subVisible) displayedSub = under;
        if (!screenOff) noticeSession.onSubtitleDisplayed(displayedMain, displayedSub);
    }

    private void removeSubtitleViewsOnly() {
        if (phoneOverlay != null) {
            phoneOverlay.clearSubtitles();
        }
        WindowManager wm = getSystemService(WindowManager.class);
        if (view != null) {
            try { if (wm != null) wm.removeView(view); } catch (IllegalArgumentException ignored) {}
            view = null;
            viewFixedHeightPx = 0;
        }
        if (subView != null) {
            try { if (wm != null) wm.removeView(subView); } catch (IllegalArgumentException ignored) {}
            subView = null;
            subViewFixedHeightPx = 0;
            subViewTempTop = false;
        }
    }

    private void hide() {
        removeSubtitleViewsOnly();
        WindowManager wm = getSystemService(WindowManager.class);
        if (phoneOverlay != null) {
            try { if (wm != null) wm.removeView(phoneOverlay); } catch (IllegalArgumentException ignored) {}
            phoneOverlay = null;
            noticeViewText = null;
        }
        if (noticeView != null) {
            try { if (wm != null) wm.removeView(noticeView); } catch (IllegalArgumentException ignored) {}
            noticeView = null;
            noticeViewFixedHeightPx = 0;
            noticeViewText = null;
            noticeViewGravity = -1;
            noticeViewMarginY = -1;
        }
    }
}
