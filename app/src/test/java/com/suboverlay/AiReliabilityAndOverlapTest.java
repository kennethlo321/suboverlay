package com.suboverlay;

import static org.junit.Assert.*;

import java.io.File;
import java.io.IOException;
import java.net.SocketTimeoutException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.BitSet;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;
import org.json.JSONObject;
import org.junit.After;
import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

/**
 * Deterministic tests (controllable fake clock + mock AI, no real waiting) covering:
 * - Adaptive per-batch timeouts and 8s connect timeout
 * - Immediate Gemini.SPARE fallback & non-Gemini 0-wait 1st retry
 * - Automatic recovery with 30/60/120s backoff without stopping whole-video translation
 * - Skip-after-3-failures + later backfill
 * - Fatal stop reasons (BAD_KEY, QUOTA_EXCEEDED, REGION_BLOCKED, BILLING_REQUIRED)
 * - Fast-seek dual-slot concurrency (max 2, no interrupt, >5s overlap re-issue, synchronized cache)
 * - Translation order (current 30 -> next 120 -> nearest before 120 -> rest)
 * - Separate success/failure caps completing a 2,000-cue movie
 * - Missing-line playback retry with Gemini.SPARE
 * - Top notice 60s deduplication & privacy-safe timing logs
 * - Emby/Jellyfin image subtitle overlap detection & Info.imageTracks persistence
 */
public class AiReliabilityAndOverlapTest {

    @Rule public TemporaryFolder tmp = new TemporaryFolder();

    @Before public void resetSharedGeminiHealthBefore() { Translator.resetAllProviderHealth(); }
    @After public void resetSharedGeminiHealthAfter() { Translator.resetAllProviderHealth(); }

    /** Controllable fake clock that advances immediately on waitOn without real sleeping. */
    private static final class FakeClock implements Translator.TimeSource {
        final AtomicLong now = new AtomicLong(1_000_000L);
        final List<Long> waitsMs = new CopyOnWriteArrayList<>();

        @Override public long nowMs() { return now.get(); }

        @Override public void waitOn(Object monitor, long ms) {
            if (ms > 0) {
                waitsMs.add(ms);
                now.addAndGet(ms);
            }
        }
    }

    private static List<Srt.Cue> makeCues(int count) {
        List<Srt.Cue> out = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            out.add(new Srt.Cue(i * 4000L, i * 4000L + 3500L, "Original line " + i));
        }
        return out;
    }

    private static Map<Integer, String> translateAll(int from, List<String> lines, String prefix) {
        Map<Integer, String> out = new HashMap<>();
        for (int i = 0; i < lines.size(); i++) {
            out.put(from + i, prefix + (from + i));
        }
        return out;
    }

    private static Map<Integer, String> readSavedLines(File cache) throws Exception {
        JSONObject root = new JSONObject(new String(Files.readAllBytes(cache.toPath()), StandardCharsets.UTF_8));
        JSONObject lines = root.getJSONObject("lines");
        Map<Integer, String> out = new HashMap<>();
        java.util.Iterator<String> it = lines.keys();
        while (it.hasNext()) {
            String k = it.next();
            out.put(Integer.parseInt(k), lines.getString(k));
        }
        return out;
    }

    // --- 1. Per-batch timeouts and 8s connect timeout ---

    @Test
    public void adaptiveTimeoutsAndConnectTimeoutMatchSpec() {
        assertEquals(8_000, Gemini.CONNECT_TIMEOUT_MS);
        assertEquals(8_000, AiClient.CONNECT_TIMEOUT_MS);

        // Urgent small batch (30 lines): 15s -> 30s -> 60s
        assertEquals(15_000, Translator.readTimeoutMs("gemini", true, 0));
        assertEquals(30_000, Translator.readTimeoutMs("gemini", true, 1));
        assertEquals(60_000, Translator.readTimeoutMs("gemini", true, 2));
        assertEquals(60_000, Translator.readTimeoutMs("openai", true, 5));

        // Background batch (120 lines): 45s -> 90s
        assertEquals(45_000, Translator.readTimeoutMs("gemini", false, 0));
        assertEquals(90_000, Translator.readTimeoutMs("gemini", false, 1));
        assertEquals(90_000, Translator.readTimeoutMs("claude", false, 3));

        // Local / custom / Ollama stays 120s
        assertEquals(120_000, Translator.readTimeoutMs("custom", true, 0));
        assertEquals(120_000, Translator.readTimeoutMs("custom", false, 0));
        assertTrue(AiClient.isLocalProvider("custom"));
        assertFalse(AiClient.isLocalProvider("gemini"));
    }

    // --- 2. Gemini immediate SPARE fallback & reset to chosen model on next batch ---

    @Test
    public void geminiTimeoutFallsBackImmediatelyToSpareAndResetsNextBatch() throws Exception {
        FakeClock clock = new FakeClock();
        File cache = new File(tmp.getRoot(), "gemini_spare.json");
        List<Srt.Cue> cues = makeCues(60);
        List<String> modelsUsed = new CopyOnWriteArrayList<>();
        List<Integer> timeoutsUsed = new CopyOnWriteArrayList<>();
        AtomicInteger call = new AtomicInteger();

        Translator.Host host = new Translator.Host() {
            @Override public int current() { return 0; }
            @Override public void translated(Map<Integer, String> all) {}
            @Override public void stopped(String why) { fail("Should not stop: " + why); }
        };

        Translator tr = new Translator(cache, "gemini", "k", Gemini.MODELS[0], "", "en", "Show", cues, host) {
            @Override Map<Integer, String> request(String use, List<String[]> before, int from, List<String> lines, List<String> after, int readTimeoutMs) throws IOException {
                modelsUsed.add(use);
                timeoutsUsed.add(readTimeoutMs);
                int n = call.incrementAndGet();
                if (n == 1) throw new SocketTimeoutException("read timed out");
                return translateAll(from, lines, "T");
            }
        };
        tr.setTimeSource(clock);
        tr.setLogger(msg -> {});
        tr.start();
        tr.join(5000);
        assertFalse(tr.isAlive());

        // Call 1: chosen model (urgent 15s) times out -> Call 2: Gemini.SPARE immediately (0 wait, 30s)
        // -> Call 3 (within 10m unstable window): uses Gemini.SPARE directly (45s)
        assertTrue(modelsUsed.size() >= 3);
        assertEquals(Gemini.MODELS[0], modelsUsed.get(0));
        assertEquals(Gemini.SPARE, modelsUsed.get(1));
        assertEquals(Gemini.SPARE, modelsUsed.get(2));
        assertEquals(Integer.valueOf(15_000), timeoutsUsed.get(0));
        assertEquals(Integer.valueOf(30_000), timeoutsUsed.get(1));
        assertEquals(Integer.valueOf(45_000), timeoutsUsed.get(2));
        assertEquals(60, readSavedLines(cache).size());
    }

    // --- 3. Transient outage backs off 30->60->120s without stopping and auto-recovers ---

    @Test
    public void transientOutageBacksOffAndAutoRecoversWithoutStopping() throws Exception {
        FakeClock clock = new FakeClock();
        File cache = new File(tmp.getRoot(), "outage_recover.json");
        List<Srt.Cue> cues = makeCues(25);
        List<Translator.StatusEvent> events = new CopyOnWriteArrayList<>();
        AtomicInteger calls = new AtomicInteger();

        Translator.Host host = new Translator.Host() {
            @Override public int current() { return 0; }
            @Override public void translated(Map<Integer, String> all) {}
            @Override public void stopped(String why) { fail("Transient outage must not stop translator: " + why); }
            @Override public void status(Translator.StatusEvent event, String providerName) { events.add(event); }
        };

        Translator tr = new Translator(cache, "openai", "k", "gpt-4o-mini", "", "en", "Show", cues, host) {
            @Override Map<Integer, String> request(String use, List<String[]> before, int from, List<String> lines, List<String> after, int readTimeoutMs) throws IOException {
                int n = calls.incrementAndGet();
                // Fail 6 times (covers 2 outage waves of 3 retries each), then succeed
                if (n <= 6) throw new Gemini.Failure(503, "UNAVAILABLE", "Service Unavailable", 0);
                return translateAll(from, lines, "T");
            }
        };
        tr.setTimeSource(clock);
        tr.setLogger(msg -> {});
        tr.start();
        tr.join(5000);
        assertFalse(tr.isAlive());

        assertEquals(25, readSavedLines(cache).size());
        assertTrue("Should emit RETRYING status during outage", events.contains(Translator.StatusEvent.RETRYING));
        assertTrue("Should include 30s outage backoff wait", clock.waitsMs.contains(30_000L));
        assertTrue("Should escalate to 60s outage backoff wait", clock.waitsMs.contains(60_000L));
        assertEquals(30, Translator.outageBackoffSec(0));
        assertEquals(60, Translator.outageBackoffSec(1));
        assertEquals(120, Translator.outageBackoffSec(2));
        assertEquals(120, Translator.outageBackoffSec(5));
    }

    // --- 4. Batch failing 3 times is temporarily skipped, other batches succeed, then backfilled ---

    @Test
    public void failingBatchSkippedAfterThreeAttemptsAndBackfilledLater() throws Exception {
        FakeClock clock = new FakeClock();
        File cache = new File(tmp.getRoot(), "skip_backfill.json");
        List<Srt.Cue> cues = makeCues(150); // batch 1: 0..30, batch 2: 30..150
        AtomicInteger firstBatchFails = new AtomicInteger();
        List<Integer> completedStarts = new CopyOnWriteArrayList<>();

        Translator.Host host = new Translator.Host() {
            @Override public int current() { return 0; }
            @Override public void translated(Map<Integer, String> all) {}
            @Override public void stopped(String why) { fail("Should not stop: " + why); }
        };

        Translator tr = new Translator(cache, "gemini", "k", Gemini.MODELS[0], "", "en", "Show", cues, host) {
            @Override Map<Integer, String> request(String use, List<String[]> before, int from, List<String> lines, List<String> after, int readTimeoutMs) throws IOException {
                if (from == 0 && firstBatchFails.get() < 3) {
                    firstBatchFails.incrementAndGet();
                    throw new SocketTimeoutException("batch 0 timeout");
                }
                completedStarts.add(from);
                return translateAll(from, lines, "T");
            }
        };
        tr.setTimeSource(clock);
        tr.setLogger(msg -> {});
        tr.start();
        tr.join(5000);
        assertFalse(tr.isAlive());

        // Batch 30..150 must complete BEFORE batch 0..30 is backfilled
        assertTrue("Expected at least 2 completed batches, got " + completedStarts, completedStarts.size() >= 2);
        assertEquals(Integer.valueOf(30), completedStarts.get(0));
        assertEquals(Integer.valueOf(0), completedStarts.get(1));
        assertEquals(150, readSavedLines(cache).size());
    }

    // --- 5. Fatal errors stop immediately with accurate StopReason ---

    @Test
    public void fatalErrorsStopImmediatelyWithExactReason() throws Exception {
        int[] httpCodes = { 401, 429, 403, 402 };
        String[] apiCodes = { "API_KEY_INVALID", "RESOURCE_EXHAUSTED", "PERMISSION_DENIED", "PAYMENT_REQUIRED" };
        String[] messages = {
                "API key not valid",
                "GenerateRequestsPerDayPerProjectPerModel exceeded per day",
                "User location is not supported for the API use",
                "billing account required"
        };
        Translator.StopReason[] expected = {
                Translator.StopReason.BAD_KEY,
                Translator.StopReason.QUOTA_EXCEEDED,
                Translator.StopReason.REGION_BLOCKED,
                Translator.StopReason.BILLING_REQUIRED
        };

        for (int i = 0; i < httpCodes.length; i++) {
            FakeClock clock = new FakeClock();
            File cache = new File(tmp.getRoot(), "fatal_" + i + ".json");
            AtomicReference<Translator.StopReason> gotReason = new AtomicReference<>();
            AtomicInteger calls = new AtomicInteger();
            final int http = httpCodes[i];
            final String apiCode = apiCodes[i];
            final String message = messages[i];

            Translator.Host host = new Translator.Host() {
                @Override public int current() { return 0; }
                @Override public void translated(Map<Integer, String> all) {}
                @Override public void stopped(String why) {}
                @Override public void stopped(Translator.StopReason reason, String providerName, String detail, String fallback) {
                    gotReason.set(reason);
                }
            };

            Translator tr = new Translator(cache, "gemini", "k", Gemini.MODELS[0], "", "en", "Show", makeCues(20), host) {
                @Override Map<Integer, String> request(String use, List<String[]> before, int from, List<String> lines, List<String> after, int readTimeoutMs) throws IOException {
                    calls.incrementAndGet();
                    throw new Gemini.Failure(http, apiCode, message, 0);
                }
            };
            tr.setTimeSource(clock);
            tr.setLogger(msg -> {});
            tr.start();
            tr.join(5000);
            assertFalse(tr.isAlive());
            assertEquals("Failed for message: " + message, expected[i], gotReason.get());
            assertTrue("Fatal error should stop promptly, calls=" + calls.get(), calls.get() <= 2);
        }
    }

    // --- 6. Fast-seek urgent batch runs concurrently without interrupting bg & preserves cache ---

    @Test
    public void fastSeekRunsUrgentConcurrentlyWithoutInterruptingBgAndMergesCache() throws Exception {
        File cache = new File(tmp.getRoot(), "dual_slot.json");
        List<Srt.Cue> cues = makeCues(300);
        AtomicInteger currentCue = new AtomicInteger(0);
        CountDownLatch bgStarted = new CountDownLatch(1);
        CountDownLatch urgentDone = new CountDownLatch(1);
        CountDownLatch releaseBg = new CountDownLatch(1);
        AtomicInteger activeConcurrent = new AtomicInteger();
        AtomicInteger maxConcurrent = new AtomicInteger();
        AtomicInteger bgInterrupted = new AtomicInteger();

        Translator.Host host = new Translator.Host() {
            @Override public int current() { return currentCue.get(); }
            @Override public void translated(Map<Integer, String> all) {}
            @Override public void stopped(String why) { fail("Should not stop: " + why); }
        };

        Translator tr = new Translator(cache, "gemini", "k", Gemini.MODELS[0], "", "en", "Show", cues, host) {
            @Override Map<Integer, String> request(String use, List<String[]> before, int from, List<String> lines, List<String> after, int readTimeoutMs) throws IOException {
                int nowActive = activeConcurrent.incrementAndGet();
                maxConcurrent.accumulateAndGet(nowActive, Math::max);
                try {
                    if (from == 30) {
                        // Background batch 30..150 pauses while user seeks to 200
                        bgStarted.countDown();
                        try {
                            releaseBg.await(5, TimeUnit.SECONDS);
                        } catch (InterruptedException ie) {
                            bgInterrupted.incrementAndGet();
                            throw new IOException("interrupted", ie);
                        }
                    }
                    Map<Integer, String> res = translateAll(from, lines, "T");
                    if (from == 200) urgentDone.countDown();
                    return res;
                } finally {
                    activeConcurrent.decrementAndGet();
                }
            }
        };
        tr.setLogger(msg -> {});
        tr.start();

        assertTrue("Background batch 30..150 should start", bgStarted.await(5, TimeUnit.SECONDS));
        // User seeks to cue 200 while background batch 30..150 is still in flight
        currentCue.set(200);
        tr.poke(200);

        assertTrue("Urgent batch at 200 should finish while bg is still running", urgentDone.await(3, TimeUnit.SECONDS));
        releaseBg.countDown();
        tr.join(5000);
        assertFalse(tr.isAlive());

        assertEquals("Background request must NOT be interrupted", 0, bgInterrupted.get());
        assertEquals("Must allow 2 concurrent requests (1 bg + 1 urgent) and never > 2", 2, maxConcurrent.get());
        Map<Integer, String> saved = readSavedLines(cache);
        assertEquals("Synchronized cache must preserve all 300 cues from both slots", 300, saved.size());
        assertEquals("T30", saved.get(30));
        assertEquals("T200", saved.get(200));
    }

    // --- 7. Translation order: current 30 -> next 120 -> nearest before 120 -> remaining ---

    @Test
    public void translationOrderPrioritizesCurrentAfterThenNearestBeforeThenRest() {
        BitSet done = new BitSet();
        int total = 500;
        int cur = 200;

        // 1. Current 30 (200..230)
        int[] r1 = Plan.nextOrdered(done, null, total, cur);
        assertArrayEquals(new int[] {200, 230}, r1);
        done.set(200, 230);

        // 2. Next 120 after current (230..350)
        int[] r2 = Plan.nextOrdered(done, null, total, cur);
        assertArrayEquals(new int[] {230, 350}, r2);
        done.set(230, 350);

        // 3. Nearest 120 before current (80..200)
        int[] r3 = Plan.nextOrdered(done, null, total, cur);
        assertArrayEquals(new int[] {80, 200}, r3);
        done.set(80, 200);

        // 4. Remaining forward (350..470), then (470..500), then (0..80)
        int[] r4 = Plan.nextOrdered(done, null, total, cur);
        assertArrayEquals(new int[] {350, 470}, r4);
        done.set(350, 470);

        int[] r5 = Plan.nextOrdered(done, null, total, cur);
        assertArrayEquals(new int[] {470, 500}, r5);
        done.set(470, 500);

        int[] r6 = Plan.nextOrdered(done, null, total, cur);
        assertArrayEquals(new int[] {0, 80}, r6);
        done.set(0, 80);

        assertNull(Plan.nextOrdered(done, null, total, cur));
    }

    // --- 8. 2,000-cue movie completes cleanly within separate 60-success / 80-failure caps ---

    @Test
    public void twoThousandCueMovieCompletesDespiteTransientFailures() throws Exception {
        FakeClock clock = new FakeClock();
        File cache = new File(tmp.getRoot(), "movie_2000.json");
        List<Srt.Cue> cues = makeCues(2000);
        AtomicInteger calls = new AtomicInteger();

        Translator.Host host = new Translator.Host() {
            @Override public int current() { return 0; }
            @Override public void translated(Map<Integer, String> all) {}
            @Override public void stopped(String why) { fail("2000-cue movie must complete, not stop: " + why); }
        };

        Translator tr = new Translator(cache, "gemini", "k", Gemini.MODELS[0], "", "en", "Movie", cues, host) {
            @Override Map<Integer, String> request(String use, List<String[]> before, int from, List<String> lines, List<String> after, int readTimeoutMs) throws IOException {
                int n = calls.incrementAndGet();
                // Fail every 3rd request transiently (~10 failures total, well within 80 failure cap)
                if (n % 3 == 1) throw new SocketTimeoutException("transient");
                return translateAll(from, lines, "T");
            }
        };
        tr.setTimeSource(clock);
        tr.setLogger(msg -> {});
        tr.start();
        tr.join(10_000);
        assertFalse(tr.isAlive());

        assertEquals(60, Translator.MAX_SUCCESS_REQUESTS);
        assertEquals(80, Translator.MAX_FAILED_REQUESTS);
        assertEquals(2000, readSavedLines(cache).size());
    }

    // --- 9. Missing line after initial retry is retried once with Gemini.SPARE on playback ---

    @Test
    public void missingLineRetriedOnceWithSpareOnPlayback() throws Exception {
        FakeClock clock = new FakeClock();
        File cache = new File(tmp.getRoot(), "missing_spare.json");
        List<Srt.Cue> cues = makeCues(20);
        AtomicInteger currentCue = new AtomicInteger(5);
        AtomicInteger line5Attempts = new AtomicInteger();
        List<String> line5Models = new CopyOnWriteArrayList<>();

        Translator.Host host = new Translator.Host() {
            @Override public int current() { return currentCue.get(); }
            @Override public void translated(Map<Integer, String> all) {}
            @Override public void stopped(String why) { fail("Should not stop: " + why); }
        };

        Translator tr = new Translator(cache, "gemini", "k", Gemini.MODELS[0], "", "en", "Show", cues, host) {
            @Override Map<Integer, String> request(String use, List<String[]> before, int from, List<String> lines, List<String> after, int readTimeoutMs) {
                Map<Integer, String> out = translateAll(from, lines, "T");
                if (from <= 5 && from + lines.size() > 5) {
                    int attempt = line5Attempts.incrementAndGet();
                    line5Models.add(use);
                    // Omit cue 5 on initial batch AND initial missing-line retry; return it on spare playback retry
                    if (attempt <= 2) {
                        out.remove(5);
                    } else if (Gemini.SPARE.equals(use)) {
                        out.put(5, "SPARE5");
                    }
                }
                return out;
            }
        };
        tr.setTimeSource(clock);
        tr.setLogger(msg -> {});
        tr.start();
        tr.join(5000);
        assertFalse(tr.isAlive());

        Map<Integer, String> saved = readSavedLines(cache);
        assertEquals("SPARE5", saved.get(5));
        assertTrue("Expected Gemini.SPARE retry for missing cue 5, models=" + line5Models, line5Models.contains(Gemini.SPARE));
    }

    // --- 10. Top notice 60s deduplication & privacy-safe logs ---

    @Test
    public void noticeGateDeduplicatesWithin60Seconds() {
        CaptionService.NoticeGate gate = new CaptionService.NoticeGate();
        assertTrue(gate.shouldShow("AI 正在翻譯中…", 10_000L));
        assertFalse(gate.shouldShow("AI 正在翻譯中…", 40_000L));
        assertFalse(gate.shouldShow("AI 正在翻譯中…", 69_999L));
        assertTrue(gate.shouldShow("AI 正在翻譯中…", 70_000L));
        // Different notice text is not blocked
        assertTrue(gate.shouldShow("AI 暫時沒有回應，稍後自動重試", 45_000L));
    }

    @Test
    public void timingLogsNeverLeakTitleTextUrlAccountTokenOrKey() throws Exception {
        FakeClock clock = new FakeClock();
        File cache = new File(tmp.getRoot(), "privacy_log.json");
        String secretTitle = "TopSecretMovieTitle999";
        String secretKey = "AIzaSySuperSecretKey123456";
        String secretUrl = "https" + "://secret-host.local/v1/chat";
        String secretSubText = "ConfidentialSubtitleDialogueXYZ";
        List<Srt.Cue> cues = Collections.singletonList(new Srt.Cue(0, 3000, secretSubText));
        List<String> logs = new CopyOnWriteArrayList<>();

        Translator.Host host = new Translator.Host() {
            @Override public int current() { return 0; }
            @Override public void translated(Map<Integer, String> all) {}
            @Override public void stopped(String why) {}
        };

        Translator tr = new Translator(cache, "custom", secretKey, "my-model", secretUrl, "en", secretTitle, cues, host) {
            @Override Map<Integer, String> request(String use, List<String[]> before, int from, List<String> lines, List<String> after, int readTimeoutMs) {
                return Collections.singletonMap(0, "TranslatedSecretText999");
            }
        };
        tr.setTimeSource(clock);
        tr.setLogger(logs::add);
        tr.start();
        tr.join(5000);

        assertFalse("Expected at least one timing log line", logs.isEmpty());
        for (String line : logs) {
            assertFalse("Log leaked title: " + line, line.contains(secretTitle));
            assertFalse("Log leaked API key: " + line, line.contains(secretKey));
            assertFalse("Log leaked endpoint URL: " + line, line.contains("secret-host"));
            assertFalse("Log leaked original subtitle: " + line, line.contains(secretSubText));
            assertFalse("Log leaked translated subtitle: " + line, line.contains("TranslatedSecretText999"));
        }
    }

    // --- 11. Emby / Jellyfin image subtitle overlap detection & Info.imageTracks persistence ---

    private static Emby.Subtitle makeSub(String src, int index, String lang, String title, String codec, boolean text) {
        Emby.Subtitle s = new Emby.Subtitle();
        s.sourceId = src;
        s.index = index;
        s.language = lang;
        s.title = title;
        s.codec = codec;
        s.text = text;
        return s;
    }

    @Test
    public void imageSubtitleOverlapDetectionAndPersistenceWorkCorrectly() throws Exception {
        assertTrue(CaptionService.supportsPlayerImageSubDetection("emby"));
        assertTrue(CaptionService.supportsPlayerImageSubDetection("jellyfin"));
        assertFalse(CaptionService.supportsPlayerImageSubDetection("plex"));
        assertFalse(CaptionService.supportsPlayerImageSubDetection("kodi"));
        assertFalse(CaptionService.supportsPlayerImageSubDetection("stremio"));

        Info info = new Info();
        info.itemId = "item1";
        info.title = "Movie";
        info.duration = 7_200_000L;
        info.picked = 4;
        info.tracks.add(makeSub("src1", 2, "eng", "English SRT", "subrip", true));
        info.tracks.add(makeSub("src1", 3, "chi", "Chinese SRT", "subrip", true));
        info.imageTracks.add(makeSub("src1", 4, "zho", "Traditional Chinese PGS", "pgssub", false));
        info.imageTracks.add(makeSub("src1", 5, "chi", "Simplified Chinese VobSub", "dvdsub", false));
        info.imageTracks.add(makeSub("src1", 6, "jpn", "Japanese PGS", "pgssub", false));

        // Traditional Chinese PGS matches both zh-TW and zh-CN
        assertTrue(CaptionService.shouldSuppressMainForPlayerImageSub(info, 4, "zh-TW"));
        assertTrue(CaptionService.shouldSuppressMainForPlayerImageSub(info, 4, "zh-CN"));
        // Simplified Chinese VobSub also matches zh-TW
        assertTrue(CaptionService.shouldSuppressMainForPlayerImageSub(info, 5, "zh-TW"));
        // Different language image subtitle (Japanese PGS) does NOT suppress Chinese main subtitle
        assertFalse(CaptionService.shouldSuppressMainForPlayerImageSub(info, 6, "zh-TW"));
        assertTrue(CaptionService.shouldSuppressMainForPlayerImageSub(info, 6, "ja"));
        // Text subtitle track does NOT trigger image-subtitle suppression
        assertFalse(CaptionService.shouldSuppressMainForPlayerImageSub(info, 3, "zh-TW"));
        // Subtitle turned off (-1) restores main subtitle
        assertFalse(CaptionService.shouldSuppressMainForPlayerImageSub(info, -1, "zh-TW"));

        // Verify Info.save / Info.read persists imageTracks while keeping tracks text-only
        Map<String, Object> store = new HashMap<>();
        android.content.SharedPreferences.Editor editor = (android.content.SharedPreferences.Editor)
                java.lang.reflect.Proxy.newProxyInstance(
                        android.content.SharedPreferences.Editor.class.getClassLoader(),
                        new Class<?>[] { android.content.SharedPreferences.Editor.class },
                        (proxy, method, args) -> {
                            if ("putString".equals(method.getName()) && args != null && args.length == 2) {
                                store.put((String) args[0], args[1]);
                                return proxy;
                            }
                            if ("commit".equals(method.getName())) return true;
                            return proxy;
                        });
        android.content.SharedPreferences prefs = (android.content.SharedPreferences)
                java.lang.reflect.Proxy.newProxyInstance(
                        android.content.SharedPreferences.class.getClassLoader(),
                        new Class<?>[] { android.content.SharedPreferences.class },
                        (proxy, method, args) -> {
                            if ("edit".equals(method.getName())) return editor;
                            if ("getString".equals(method.getName()) && args != null && args.length == 2) {
                                Object v = store.get((String) args[0]);
                                return v instanceof String ? v : args[1];
                            }
                            return null;
                        });

        info.save(prefs);
        Info loaded = Info.read(prefs);
        assertNotNull(loaded);
        assertEquals(2, loaded.tracks.size());
        assertEquals(3, loaded.imageTracks.size());
        assertEquals(5, loaded.allSubtitleTracks().size());
        assertTrue(CaptionService.shouldSuppressMainForPlayerImageSub(loaded, 4, "zh-TW"));
    }

    // --- 12. Clean shutdown on end() (stop playback / switch video / overlay off) ---

    @Test
    public void translatorAndWatcherExitCleanlyOnEnd() throws Exception {
        File cache = new File(tmp.getRoot(), "clean_shutdown.json");
        List<Srt.Cue> cues = makeCues(60);
        CountDownLatch enteredFirst = new CountDownLatch(1);

        Translator.Host host = new Translator.Host() {
            @Override public int current() { return 0; }
            @Override public void translated(Map<Integer, String> all) {}
            @Override public void stopped(String why) {}
        };

        Translator tr = new Translator(cache, "gemini", "k", Gemini.MODELS[0], "", "en", "Show", cues, host) {
            @Override Map<Integer, String> request(String use, List<String[]> before, int from, List<String> lines, List<String> after, int readTimeoutMs) {
                enteredFirst.countDown();
                return translateAll(from, lines, "T");
            }
        };
        tr.setLogger(msg -> {});
        tr.setPaused(true, "paused");
        tr.start();
        // Give translator time to enter paused wait, then stop it cleanly
        Thread.sleep(50);
        tr.end();
        tr.join(3000);
        assertFalse("Translator thread must exit promptly on end()", tr.isAlive());

        // Verify no live translator-urgent thread remains
        for (Thread t : Thread.getAllStackTraces().keySet()) {
            if ("translator-urgent".equals(t.getName()) && t.isAlive()) {
                fail("translator-urgent watcher thread leaked after end()");
            }
        }
    }

    // --- 13. Continuous playback during outage (no false user_action, 30/60/120s backoff, 5m slow probe, seek settle) ---

    private static final class ScheduledSeek {
        final long triggerAtMs;
        final int targetCue;
        final long targetPosMs;
        boolean fired;
        ScheduledSeek(long triggerAtMs, int targetCue, long targetPosMs) {
            this.triggerAtMs = triggerAtMs;
            this.targetCue = targetCue;
            this.targetPosMs = targetPosMs;
        }
    }

    /**
     * Deterministic clock that simulates continuous video playback: every 4s of fake time (scaled by speed),
     * host.current() advances along the cue list and invokes Translator.poke(...) just like CaptionService.
     */
    private static final class PlaybackClock implements Translator.TimeSource {
        final AtomicLong now = new AtomicLong(0L);
        final List<Long> waitsMs = new CopyOnWriteArrayList<>();
        final List<Srt.Cue> cues;
        final float speed;
        final List<ScheduledSeek> seeks = new ArrayList<>();
        volatile Translator translator;
        long mediaPosMs = 0L;
        int currentCue = 0;

        PlaybackClock(List<Srt.Cue> cues, float speed) {
            this.cues = cues;
            this.speed = speed;
        }

        synchronized int current() { return currentCue; }

        synchronized void scheduleSeek(long atWallMs, int targetCue) {
            long pos = cues.get(Math.max(0, Math.min(targetCue, cues.size() - 1))).start;
            seeks.add(new ScheduledSeek(atWallMs, targetCue, pos));
        }

        @Override public long nowMs() { return now.get(); }

        @Override public synchronized void waitOn(Object monitor, long ms) {
            if (ms <= 0) return;
            waitsMs.add(ms);
            long target = now.get() + ms;
            while (now.get() < target) {
                long curWall = now.get();
                long nextTick = Math.min(target, curWall + 4_000L);
                ScheduledSeek nextSeek = null;
                for (ScheduledSeek s : seeks) {
                    if (!s.fired && s.triggerAtMs > curWall && s.triggerAtMs <= nextTick) {
                        if (nextSeek == null || s.triggerAtMs < nextSeek.triggerAtMs) nextSeek = s;
                    }
                }
                if (nextSeek != null) {
                    long dt = nextSeek.triggerAtMs - curWall;
                    now.set(nextSeek.triggerAtMs);
                    mediaPosMs = nextSeek.targetPosMs;
                    currentCue = nextSeek.targetCue;
                    nextSeek.fired = true;
                    if (translator != null) translator.poke(currentCue, mediaPosMs, speed, true);
                    // Return early from waitOn just like monitor.notifyAll() on a real seek
                    return;
                }
                long dt = nextTick - curWall;
                now.set(nextTick);
                mediaPosMs += Math.round(dt * speed);
                int newCue = Plan.current(cues, mediaPosMs);
                if (newCue >= cues.size()) newCue = cues.size() - 1;
                if (newCue != currentCue) {
                    currentCue = newCue;
                    if (translator != null) translator.poke(currentCue, mediaPosMs, speed, true);
                }
            }
        }
    }

    @Test
    public void tenMinuteOutageDuringContinuousPlaybackFollowsBackoffAndAutoRecoversFromCurrentCue() throws Exception {
        List<Srt.Cue> cues = makeCues(400); // 1600s (~26 min), 4s per cue
        PlaybackClock clock = new PlaybackClock(cues, 1.0f);
        File cache = new File(tmp.getRoot(), "outage_10m_playing.json");
        List<String> logs = new CopyOnWriteArrayList<>();
        AtomicInteger firstRecoveredFrom = new AtomicInteger(-1);
        final long recoverAtMs = 10 * 60_000L; // 10 minutes

        Translator.Host host = new Translator.Host() {
            @Override public int current() { return clock.current(); }
            @Override public void translated(Map<Integer, String> all) {}
            @Override public void stopped(String why) { fail("10-minute outage must not stop translator: " + why); }
        };

        Translator tr = new Translator(cache, "openai", "k", "gpt-4o-mini", "", "en", "Movie", cues, host) {
            @Override Map<Integer, String> request(String use, List<String[]> before, int from, List<String> lines, List<String> after, int readTimeoutMs) throws IOException {
                if (clock.nowMs() < recoverAtMs) {
                    throw new Gemini.Failure(500, "INTERNAL", "HTTP 500", 0);
                }
                firstRecoveredFrom.compareAndSet(-1, from);
                return translateAll(from, lines, "T");
            }
        };
        clock.translator = tr;
        tr.setTimeSource(clock);
        tr.setLogger(logs::add);
        // Prime initial playback baseline at t=0, cue=0 (like CaptionService on playback start)
        tr.poke(0, 0L, 1.0f, true);
        tr.start();
        tr.join(10_000);
        assertFalse(tr.isAlive());

        // Extract outage backoff waits (>= 30s)
        List<Long> outageWaits = new ArrayList<>();
        for (long w : clock.waitsMs) {
            if (w >= 30_000L) outageWaits.add(w);
        }
        assertTrue("Expected at least 4 outage waits in 10 minutes, got " + outageWaits, outageWaits.size() >= 4);
        assertEquals(Long.valueOf(30_000L), outageWaits.get(0));
        assertEquals(Long.valueOf(60_000L), outageWaits.get(1));
        assertEquals(Long.valueOf(120_000L), outageWaits.get(2));
        assertEquals(Long.valueOf(120_000L), outageWaits.get(3));

        for (String line : logs) {
            assertFalse("Natural playback must never log user_action: " + line, line.contains("user_action"));
        }
        // When service recovers at >= 10 minutes (cue >= 150), must translate from current position (not cue 0)
        assertTrue("Expected recovery to start near current playback cue (>=140), got " + firstRecoveredFrom.get(),
                firstRecoveredFrom.get() >= 140);
        assertEquals(400, readSavedLines(cache).size());
    }

    @Test
    public void sixtyMinuteOutageStillRecoversAutomaticallyWithoutStopping() throws Exception {
        List<Srt.Cue> cues = makeCues(1200); // 80 minutes, 4s per cue
        PlaybackClock clock = new PlaybackClock(cues, 1.0f);
        File cache = new File(tmp.getRoot(), "outage_60m_playing.json");
        final long recoverAtMs = 60 * 60_000L; // 60 minutes

        Translator.Host host = new Translator.Host() {
            @Override public int current() { return clock.current(); }
            @Override public void translated(Map<Integer, String> all) {}
            @Override public void stopped(String why) { fail("60-minute outage must not permanently stop translator: " + why); }
        };

        Translator tr = new Translator(cache, "openai", "k", "gpt-4o-mini", "", "en", "Movie", cues, host) {
            @Override Map<Integer, String> request(String use, List<String[]> before, int from, List<String> lines, List<String> after, int readTimeoutMs) throws IOException {
                if (clock.nowMs() < recoverAtMs) {
                    throw new Gemini.Failure(500, "INTERNAL", "HTTP 500", 0);
                }
                return translateAll(from, lines, "T");
            }
        };
        clock.translator = tr;
        tr.setTimeSource(clock);
        tr.setLogger(msg -> {});
        tr.poke(0, 0L, 1.0f, true);
        tr.start();
        tr.join(10_000);
        assertFalse(tr.isAlive());

        assertEquals(1200, readSavedLines(cache).size());
    }

    @Test
    public void seekForwardAndRewindDuringOutageWaitSettleOneSecondThenRetryImmediately() throws Exception {
        // Test both forward seek and rewind during a 30s outage wait, including rapid consecutive seeks
        for (boolean rewind : new boolean[] { false, true }) {
            List<Srt.Cue> cues = makeCues(300);
            PlaybackClock clock = new PlaybackClock(cues, 1.0f);
            if (rewind) {
                clock.currentCue = 200;
                clock.mediaPosMs = cues.get(200).start;
                // Rapid consecutive rewinds at t=10s and t=10.5s -> should settle at t=11.5s
                clock.scheduleSeek(10_000L, 120);
                clock.scheduleSeek(10_500L, 50);
            } else {
                // Rapid consecutive forward seeks at t=10s and t=10.5s -> should settle at t=11.5s
                clock.scheduleSeek(10_000L, 100);
                clock.scheduleSeek(10_500L, 180);
            }
            int expectedCue = rewind ? 50 : 180;
            File cache = new File(tmp.getRoot(), "seek_settle_" + rewind + ".json");
            List<String> logs = new CopyOnWriteArrayList<>();
            AtomicLong firstRetryAfterSeekMs = new AtomicLong(-1L);
            AtomicInteger firstRetryCue = new AtomicInteger(-1);
            AtomicInteger calls = new AtomicInteger();

            Translator.Host host = new Translator.Host() {
                @Override public int current() { return clock.current(); }
                @Override public void translated(Map<Integer, String> all) {}
                @Override public void stopped(String why) { fail("Should not stop: " + why); }
            };

            Translator tr = new Translator(cache, "openai", "k", "gpt-4o-mini", "", "en", "Movie", cues, host) {
                @Override Map<Integer, String> request(String use, List<String[]> before, int from, List<String> lines, List<String> after, int readTimeoutMs) throws IOException {
                    int n = calls.incrementAndGet();
                    if (n <= 3) throw new Gemini.Failure(500, "INTERNAL", "HTTP 500", 0);
                    firstRetryAfterSeekMs.compareAndSet(-1L, clock.nowMs());
                    firstRetryCue.compareAndSet(-1, from);
                    return translateAll(from, lines, "T");
                }
            };
            clock.translator = tr;
            tr.setTimeSource(clock);
            tr.setLogger(logs::add);
            tr.poke(clock.currentCue, clock.mediaPosMs, 1.0f, true);
            tr.start();
            tr.join(10_000);
            assertFalse(tr.isAlive());

            // Must fire right after the 1s settle debounce (10_500 + 1_000 = 11_500ms), NOT wait the full 30s
            assertEquals("Expected request right after 1s settle debounce (rewind=" + rewind + ")",
                    11_500L, firstRetryAfterSeekMs.get());
            assertEquals("Expected request for settled target cue (rewind=" + rewind + ")",
                    expectedCue, firstRetryCue.get());
            assertTrue("Expected user_action log", logs.stream().anyMatch(l -> l.contains("user_action")));
            assertEquals(300, readSavedLines(cache).size());
        }
    }

    @Test
    public void after80ConsecutiveFailuresRecoversWithinFiveMinutesOrImmediatelyOnSeek() throws Exception {
        // Case A: No seek -> recovers automatically via 5-minute slow probe
        {
            List<Srt.Cue> cues = makeCues(200);
            PlaybackClock clock = new PlaybackClock(cues, 1.0f);
            File cache = new File(tmp.getRoot(), "slow_probe_auto.json");
            AtomicInteger failCount = new AtomicInteger();
            AtomicLong probeRecoveryWallMs = new AtomicLong(-1L);
            List<String> logs = new CopyOnWriteArrayList<>();

            Translator.Host host = new Translator.Host() {
                @Override public int current() { return clock.current(); }
                @Override public void translated(Map<Integer, String> all) {}
                @Override public void stopped(String why) { fail("80 failures must enter 5m slow probe, not stop: " + why); }
            };

            Translator tr = new Translator(cache, "openai", "k", "gpt-4o-mini", "", "en", "Movie", cues, host) {
                @Override Map<Integer, String> request(String use, List<String[]> before, int from, List<String> lines, List<String> after, int readTimeoutMs) throws IOException {
                    // Fail 81 times (hits 80 cap -> enters 5-minute slow probe -> fails 1st 5m probe -> recovers on 2nd 5m probe)
                    if (failCount.incrementAndGet() <= 81) {
                        throw new Gemini.Failure(500, "INTERNAL", "HTTP 500", 0);
                    }
                    probeRecoveryWallMs.compareAndSet(-1L, clock.nowMs());
                    return translateAll(from, lines, "T");
                }
            };
            clock.translator = tr;
            tr.setTimeSource(clock);
            tr.setLogger(logs::add);
            tr.poke(0, 0L, 1.0f, true);
            tr.start();
            tr.join(10_000);
            assertFalse(tr.isAlive());

            assertTrue("Should enter 5-minute slow probe mode", clock.waitsMs.contains(Translator.SLOW_PROBE_INTERVAL_MS));
            assertTrue("Should log slow_probe_5m", logs.stream().anyMatch(l -> l.contains("slow_probe_5m")));
            assertTrue("Should recover automatically via slow probe", probeRecoveryWallMs.get() > 0L);
            assertEquals(200, readSavedLines(cache).size());
        }

        // Case B: User seeks after 80 consecutive failures -> recovers immediately (~1s settle) without waiting 5 minutes
        {
            List<Srt.Cue> cues = makeCues(200);
            PlaybackClock clock = new PlaybackClock(cues, 1.0f);
            File cache = new File(tmp.getRoot(), "slow_probe_seek.json");
            AtomicInteger failCount = new AtomicInteger();
            AtomicLong enteredSlowProbeAtMs = new AtomicLong(-1L);
            AtomicLong recoveredAtMs = new AtomicLong(-1L);

            Translator.Host host = new Translator.Host() {
                @Override public int current() { return clock.current(); }
                @Override public void translated(Map<Integer, String> all) {}
                @Override public void stopped(String why) { fail("Must not stop on 80 failures: " + why); }
            };

            Translator tr = new Translator(cache, "openai", "k", "gpt-4o-mini", "", "en", "Movie", cues, host) {
                @Override Map<Integer, String> request(String use, List<String[]> before, int from, List<String> lines, List<String> after, int readTimeoutMs) throws IOException {
                    if (enteredSlowProbeAtMs.get() < 0L) {
                        failCount.incrementAndGet();
                        throw new Gemini.Failure(500, "INTERNAL", "HTTP 500", 0);
                    }
                    recoveredAtMs.compareAndSet(-1L, clock.nowMs());
                    return translateAll(from, lines, "T");
                }
            };
            clock.translator = tr;
            tr.setTimeSource(clock);
            tr.setLogger(msg -> {
                if (msg.contains("slow_probe_5m")) {
                    long at = clock.nowMs();
                    if (enteredSlowProbeAtMs.compareAndSet(-1L, at)) {
                        // User seeks 20s into the 5-minute slow probe wait
                        clock.scheduleSeek(at + 20_000L, 120);
                    }
                }
            });
            tr.poke(0, 0L, 1.0f, true);
            tr.start();
            tr.join(10_000);
            assertFalse(tr.isAlive());

            assertTrue("Should recover ~21s after entering 5m slow probe (not 300s)",
                    recoveredAtMs.get() - enteredSlowProbeAtMs.get() < 30_000L);
            assertEquals(200, readSavedLines(cache).size());
        }
    }

    @Test
    public void threeMinuteCueGapAndTwoXSpeedAreNotMisclassifiedAsSeek() throws Exception {
        // Build cues with a 3-minute (180s) silent gap between cue 5 and cue 6, played at 2.0x speed
        List<Srt.Cue> cues = new ArrayList<>();
        for (int i = 0; i < 6; i++) {
            cues.add(new Srt.Cue(i * 4_000L, i * 4_000L + 3_500L, "Line " + i));
        }
        long afterGap = 5 * 4_000L + 180_000L; // 3 minutes later
        for (int i = 6; i < 40; i++) {
            long start = afterGap + (i - 6) * 4_000L;
            cues.add(new Srt.Cue(start, start + 3_500L, "Line " + i));
        }

        PlaybackClock clock = new PlaybackClock(cues, 2.0f); // 2x playback speed
        File cache = new File(tmp.getRoot(), "gap_and_2x.json");
        List<String> logs = new CopyOnWriteArrayList<>();
        final long recoverAtMs = 4 * 60_000L; // 4 minutes of wall time (8 minutes of media time at 2x -> crosses 3m gap!)

        Translator.Host host = new Translator.Host() {
            @Override public int current() { return clock.current(); }
            @Override public void translated(Map<Integer, String> all) {}
            @Override public void stopped(String why) { fail("Should not stop: " + why); }
        };

        Translator tr = new Translator(cache, "openai", "k", "gpt-4o-mini", "", "en", "Movie", cues, host) {
            @Override Map<Integer, String> request(String use, List<String[]> before, int from, List<String> lines, List<String> after, int readTimeoutMs) throws IOException {
                if (clock.nowMs() < recoverAtMs) {
                    throw new Gemini.Failure(500, "INTERNAL", "HTTP 500", 0);
                }
                return translateAll(from, lines, "T");
            }
        };
        clock.translator = tr;
        tr.setTimeSource(clock);
        tr.setLogger(logs::add);
        tr.poke(0, 0L, 2.0f, true);
        tr.start();
        tr.join(10_000);
        assertFalse(tr.isAlive());

        for (String line : logs) {
            assertFalse("3-minute cue gap or 2x playback must NEVER trigger user_action: " + line,
                    line.contains("user_action"));
        }
        assertTrue("Full 30s backoff must be respected at 2x speed", clock.waitsMs.contains(30_000L));
        assertTrue("Full 60s backoff must be respected across 3m gap", clock.waitsMs.contains(60_000L));
        assertTrue("Full 120s backoff must be respected", clock.waitsMs.contains(120_000L));
        assertEquals(40, readSavedLines(cache).size());
    }

    @Test
    public void concurrentBatchesOlderFinishesWriteLastNeverOverwritesCacheOrUi() throws Exception {
        List<Srt.Cue> cues = makeCues(60);
        File cache = new File(tmp.getRoot(), "concurrent_order.json");
        AtomicInteger cur = new AtomicInteger(0);
        CountDownLatch bgStarted = new CountDownLatch(1);
        CountDownLatch urgentStarted = new CountDownLatch(1);
        CountDownLatch urgentDeliveredAll = new CountDownLatch(1);
        List<Integer> uiSizes = new CopyOnWriteArrayList<>();
        AtomicReference<Map<Integer, String>> lastUi = new AtomicReference<>();

        Translator.Host host = new Translator.Host() {
            @Override public int current() { return cur.get(); }
            @Override public void translated(Map<Integer, String> all) {
                uiSizes.add(all.size());
                lastUi.set(new HashMap<>(all));
                if (all.size() == 60) urgentDeliveredAll.countDown();
            }
            @Override public void stopped(String why) { fail("Should not stop: " + why); }
        };

        Translator tr = new Translator(cache, "openai", "k", "gpt-4o-mini", "", "en", "Movie", cues, host) {
            @Override Map<Integer, String> request(String use, List<String[]> before, int from, List<String> lines, List<String> after, int readTimeoutMs) throws IOException {
                if (from == 0) {
                    bgStarted.countDown();
                    try { assertTrue("Urgent batch should start while bg is in flight", urgentStarted.await(5, TimeUnit.SECONDS)); }
                    catch (InterruptedException e) { Thread.currentThread().interrupt(); }
                    return translateAll(from, lines, "BG");
                }
                urgentStarted.countDown();
                // Let BG finish request() and enter afterKeepStateUpdate() first so BG holds the older state
                try { Thread.sleep(30); } catch (InterruptedException e) { Thread.currentThread().interrupt(); }
                return translateAll(from, lines, "URG");
            }

            @Override void afterKeepStateUpdate() {
                // Force the background thread (older batch) to pause BEFORE flushCache/deliverToHost
                // until the urgent thread has already written and delivered all 60 lines.
                if ("translator".equals(Thread.currentThread().getName())) {
                    try { urgentDeliveredAll.await(5, TimeUnit.SECONDS); }
                    catch (InterruptedException e) { Thread.currentThread().interrupt(); }
                }
            }
        };
        tr.setTimeSource(new FakeClock());
        tr.setLogger(msg -> {});
        tr.start();
        assertTrue(bgStarted.await(5, TimeUnit.SECONDS));
        // Seek to cue 30 so urgent slot runs [30..60) concurrently with background [0..30)
        cur.set(30);
        tr.poke(30, cues.get(30).start, 1f, true);
        tr.join(10_000);
        assertFalse(tr.isAlive());

        Map<Integer, String> saved = readSavedLines(cache);
        assertEquals("Cache file must contain all 60 cues and never be overwritten by older batch", 60, saved.size());
        assertNotNull(lastUi.get());
        assertEquals("UI must end with all 60 cues", 60, lastUi.get().size());
        int prev = 0;
        for (int sz : uiSizes) {
            assertTrue("UI cue count must be monotonically non-decreasing: " + uiSizes, sz >= prev);
            prev = sz;
        }
    }

    @Test
    public void firstCacheWriteFailsThenNextBatchPersistsAllTranslations() throws Exception {
        List<Srt.Cue> cues = makeCues(60);
        File cache = new File(tmp.getRoot(), "first_write_fail.json");
        AtomicInteger writeAttempts = new AtomicInteger();

        Translator.Host host = new Translator.Host() {
            @Override public int current() { return 0; }
            @Override public void translated(Map<Integer, String> all) {}
            @Override public void stopped(String why) { fail("Should not stop: " + why); }
        };

        Translator tr = new Translator(cache, "openai", "k", "gpt-4o-mini", "", "en", "Movie", cues, host) {
            @Override Map<Integer, String> request(String use, List<String[]> before, int from, List<String> lines, List<String> after, int readTimeoutMs) {
                return translateAll(from, lines, "T");
            }

            @Override void writeCache(Map<Integer, String> snapshot) throws IOException, org.json.JSONException {
                if (writeAttempts.incrementAndGet() == 1) {
                    throw new IOException("simulated transient disk failure");
                }
                super.writeCache(snapshot);
            }
        };
        tr.setTimeSource(new FakeClock());
        tr.setLogger(msg -> {});
        tr.start();
        tr.join(10_000);
        assertFalse(tr.isAlive());

        assertTrue("Should attempt write at least twice", writeAttempts.get() >= 2);
        Map<Integer, String> saved = readSavedLines(cache);
        assertEquals("Second batch write must persist all 60 cues including first batch", 60, saved.size());
    }

    @Test
    public void lastBatchWriteFailureRetriedBeforeExitAndSucceeds() throws Exception {
        List<Srt.Cue> cues = makeCues(30);
        File cache = new File(tmp.getRoot(), "last_batch_retry.json");
        AtomicInteger writeAttempts = new AtomicInteger();
        List<String> warnings = new CopyOnWriteArrayList<>();

        Translator.Host host = new Translator.Host() {
            @Override public int current() { return 0; }
            @Override public void translated(Map<Integer, String> all) {}
            @Override public void stopped(String why) { fail("Should not stop: " + why); }
        };

        Translator tr = new Translator(cache, "openai", "k", "gpt-4o-mini", "", "en", "Movie", cues, host) {
            @Override Map<Integer, String> request(String use, List<String[]> before, int from, List<String> lines, List<String> after, int readTimeoutMs) {
                return translateAll(from, lines, "T");
            }

            @Override void writeCache(Map<Integer, String> snapshot) throws IOException, org.json.JSONException {
                int n = writeAttempts.incrementAndGet();
                // Fail in keep() (#1) and on first exit retry (#2); succeed on second exit retry (#3)
                if (n <= 2) throw new IOException("simulated write error #" + n);
                super.writeCache(snapshot);
            }
        };
        tr.setTimeSource(new FakeClock());
        tr.setLogger(new Translator.Logger() {
            @Override public void info(String message) {}
            @Override public void warn(String message) { warnings.add(message); }
        });
        tr.start();
        tr.join(10_000);
        assertFalse(tr.isAlive());

        assertEquals(3, writeAttempts.get());
        assertEquals(30, readSavedLines(cache).size());
        assertTrue("No warning should be logged when exit retry succeeds", warnings.isEmpty());
    }

    @Test
    public void persistentWriteFailureLogsPrivacySafeWarningAfterThreeExitRetries() throws Exception {
        List<Srt.Cue> cues = new ArrayList<>();
        for (int i = 0; i < 30; i++) {
            cues.add(new Srt.Cue(i * 4_000L, i * 4_000L + 3_500L, "SecretDialogueABC " + i));
        }
        File cache = new File(tmp.getRoot(), "secret_cache_path_xyz.json");
        AtomicInteger writeAttempts = new AtomicInteger();
        List<String> warnings = new CopyOnWriteArrayList<>();

        Translator.Host host = new Translator.Host() {
            @Override public int current() { return 0; }
            @Override public void translated(Map<Integer, String> all) {}
            @Override public void stopped(String why) { fail("Should not stop: " + why); }
        };

        Translator tr = new Translator(cache, "openai", "k", "gpt-4o-mini", "", "en", "SecretMovieTitleXYZ", cues, host) {
            @Override Map<Integer, String> request(String use, List<String[]> before, int from, List<String> lines, List<String> after, int readTimeoutMs) {
                return translateAll(from, lines, "SecretTrans");
            }

            @Override void writeCache(Map<Integer, String> snapshot) throws IOException {
                writeAttempts.incrementAndGet();
                throw new IOException("cannot write " + cache.getAbsolutePath());
            }
        };
        tr.setTimeSource(new FakeClock());
        tr.setLogger(new Translator.Logger() {
            @Override public void info(String message) {}
            @Override public void warn(String message) { warnings.add(message); }
        });
        tr.start();
        tr.join(10_000);
        assertFalse(tr.isAlive());

        assertEquals("1 initial attempt in keep() + 3 exit retries = 4", 4, writeAttempts.get());
        assertEquals("Should log one warning when all retries fail", 1, warnings.size());
        String w = warnings.get(0);
        assertFalse("Warning must not contain movie title: " + w, w.contains("SecretMovieTitleXYZ"));
        assertFalse("Warning must not contain subtitle text: " + w, w.contains("SecretDialogueABC"));
        assertFalse("Warning must not contain translated text: " + w, w.contains("SecretTrans"));
        assertFalse("Warning must not contain file path: " + w, w.contains("secret_cache_path_xyz"));
    }

    @Test
    public void stoppingMidTranslationStillSavesReceivedTranslations() throws Exception {
        List<Srt.Cue> cues = makeCues(60);
        File cache = new File(tmp.getRoot(), "stop_mid_save.json");
        CountDownLatch inFlight = new CountDownLatch(1);
        CountDownLatch endCalled = new CountDownLatch(1);
        AtomicInteger writeAttempts = new AtomicInteger();

        Translator.Host host = new Translator.Host() {
            @Override public int current() { return 0; }
            @Override public void translated(Map<Integer, String> all) {}
            @Override public void stopped(String why) { fail("Should not stop: " + why); }
        };

        Translator tr = new Translator(cache, "openai", "k", "gpt-4o-mini", "", "en", "Movie", cues, host) {
            @Override Map<Integer, String> request(String use, List<String[]> before, int from, List<String> lines, List<String> after, int readTimeoutMs) {
                inFlight.countDown();
                try { endCalled.await(5, TimeUnit.SECONDS); } catch (InterruptedException e) { Thread.currentThread().interrupt(); }
                return translateAll(from, lines, "T");
            }

            @Override void writeCache(Map<Integer, String> snapshot) throws IOException, org.json.JSONException {
                // Fail initial write in keep(); exit flush must still save the 30 received lines
                if (writeAttempts.incrementAndGet() == 1) {
                    throw new IOException("transient failure during stop");
                }
                super.writeCache(snapshot);
            }
        };
        tr.setTimeSource(new FakeClock());
        tr.setLogger(msg -> {});
        tr.start();
        assertTrue(inFlight.await(5, TimeUnit.SECONDS));
        tr.end(); // User stops playback or switches video while request is in flight
        endCalled.countDown();
        tr.join(10_000);
        assertFalse(tr.isAlive());

        assertEquals("Received translations must be saved even when stopped mid-flight", 30, readSavedLines(cache).size());
    }

    // --- Gemini main-model 10-minute unstable cooldown & background-only recovery probe ---

    private static android.content.SharedPreferences inMemoryPrefs(Map<String, Object> store) {
        android.content.SharedPreferences.Editor editor = (android.content.SharedPreferences.Editor) java.lang.reflect.Proxy.newProxyInstance(
                android.content.SharedPreferences.Editor.class.getClassLoader(),
                new Class<?>[] { android.content.SharedPreferences.Editor.class },
                (proxy, method, args) -> {
                    String name = method.getName();
                    if ("putString".equals(name) && args != null && args.length == 2) {
                        if (args[1] == null) store.remove((String) args[0]);
                        else store.put((String) args[0], args[1]);
                        return proxy;
                    }
                    if ("putBoolean".equals(name) && args != null && args.length == 2) {
                        store.put((String) args[0], args[1]);
                        return proxy;
                    }
                    if ("remove".equals(name) && args != null && args.length == 1) {
                        store.remove((String) args[0]);
                        return proxy;
                    }
                    if ("clear".equals(name)) { store.clear(); return proxy; }
                    if ("commit".equals(name)) return true;
                    return null;
                });
        return (android.content.SharedPreferences) java.lang.reflect.Proxy.newProxyInstance(
                android.content.SharedPreferences.class.getClassLoader(),
                new Class<?>[] { android.content.SharedPreferences.class },
                (proxy, method, args) -> {
                    String name = method.getName();
                    if ("edit".equals(name)) return editor;
                    if ("getString".equals(name) && args != null && args.length == 2) {
                        Object v = store.get((String) args[0]);
                        return v instanceof String ? v : args[1];
                    }
                    if ("getBoolean".equals(name) && args != null && args.length == 2) {
                        Object v = store.get((String) args[0]);
                        return v instanceof Boolean ? v : args[1];
                    }
                    if ("contains".equals(name) && args != null && args.length == 1) return store.containsKey((String) args[0]);
                    if ("getAll".equals(name)) return new HashMap<>(store);
                    return null;
                });
    }

    @Test
    public void geminiMainTimeoutUsesSpareForNextBatchAndSeekWithinTenMinutes() throws Exception {
        FakeClock clock = new FakeClock();
        File cache = new File(tmp.getRoot(), "gemini_10m_spare.json");
        List<Srt.Cue> cues = makeCues(360);
        AtomicInteger cur = new AtomicInteger(0);
        CountDownLatch bgBatch2Started = new CountDownLatch(1);
        CountDownLatch seekUrgentDone = new CountDownLatch(1);
        List<String> calls = new CopyOnWriteArrayList<>();
        List<String> logs = new CopyOnWriteArrayList<>();
        AtomicInteger mainAttempts = new AtomicInteger();

        Translator.Host host = new Translator.Host() {
            @Override public int current() { return cur.get(); }
            @Override public void translated(Map<Integer, String> all) {}
            @Override public void stopped(String why) { fail("Should not stop: " + why); }
        };

        Translator tr = new Translator(cache, "gemini", "k", Gemini.MODELS[0], "", "en", "Movie", cues, host) {
            @Override Map<Integer, String> request(String use, List<String[]> before, int from, List<String> lines, List<String> after, int readTimeoutMs) throws IOException {
                calls.add((Gemini.SPARE.equals(use) ? "spare:" : "main:") + from + "-" + (from + lines.size()));
                if (!Gemini.SPARE.equals(use)) {
                    mainAttempts.incrementAndGet();
                    throw new SocketTimeoutException("read timed out");
                }
                if (from == 30) {
                    bgBatch2Started.countDown();
                    try { assertTrue(seekUrgentDone.await(5, TimeUnit.SECONDS)); } catch (InterruptedException e) { Thread.currentThread().interrupt(); }
                }
                Map<Integer, String> res = translateAll(from, lines, "T");
                if (from == 300) seekUrgentDone.countDown();
                return res;
            }
        };
        tr.setTimeSource(clock);
        tr.setLogger(logs::add);
        tr.start();
        assertTrue(bgBatch2Started.await(5, TimeUnit.SECONDS));
        cur.set(300);
        tr.poke(300, cues.get(300).start, 1f, true);
        tr.join(10_000);
        assertFalse(tr.isAlive());

        // Main model tried only ONCE (call 1 timeout); retry, next background batch, and post-seek urgent batch all use spare directly
        assertEquals("Main model must only be tried once before 10m cooldown", 1, mainAttempts.get());
        assertEquals("main:0-30", calls.get(0));
        assertEquals("spare:0-30", calls.get(1));
        assertTrue("Background batch 30-150 must use spare directly: " + calls, calls.contains("spare:30-150"));
        assertTrue("Seek urgent batch 300-330 must use spare directly: " + calls, calls.contains("spare:300-330"));
        assertTrue("Logs must include model=main", logs.stream().anyMatch(l -> l.contains("model=main")));
        assertTrue("Logs must include model=spare", logs.stream().anyMatch(l -> l.contains("model=spare")));
        assertEquals(360, readSavedLines(cache).size());
    }

    @Test
    public void geminiMainProbedBySingleBackgroundBatchAfterTenMinutesSuccessAndFailure() throws Exception {
        // Case A: After 10 minutes, one background batch probes main -> succeeds -> main is restored for subsequent batches
        {
            Translator.resetGeminiHealth();
            FakeClock clock = new FakeClock();
            File cache = new File(tmp.getRoot(), "gemini_probe_ok.json");
            List<Srt.Cue> cues = makeCues(390); // 0-30, 30-150, 150-270, 270-390
            List<String> calls = new CopyOnWriteArrayList<>();
            AtomicInteger batchNum = new AtomicInteger();

            Translator.Host host = new Translator.Host() {
                @Override public int current() { return 0; }
                @Override public void translated(Map<Integer, String> all) {}
                @Override public void stopped(String why) { fail("Should not stop: " + why); }
            };

            Translator tr = new Translator(cache, "gemini", "k", Gemini.MODELS[0], "", "en", "Movie", cues, host) {
                @Override Map<Integer, String> request(String use, List<String[]> before, int from, List<String> lines, List<String> after, int readTimeoutMs) throws IOException {
                    calls.add((Gemini.SPARE.equals(use) ? "spare:" : "main:") + from);
                    int n = batchNum.incrementAndGet();
                    if (n == 1) {
                        throw new Gemini.Failure(503, "UNAVAILABLE", "HTTP 503", 0);
                    }
                    if (from == 30) {
                        // After batch 2 finishes on spare, advance clock by 10 minutes before batch 3
                        clock.now.addAndGet(Translator.GEMINI_MAIN_UNSTABLE_MS);
                    }
                    return translateAll(from, lines, "T");
                }
            };
            tr.setTimeSource(clock);
            tr.setLogger(msg -> {});
            tr.start();
            tr.join(10_000);
            assertFalse(tr.isAlive());

            assertEquals(java.util.Arrays.asList("main:0", "spare:0", "spare:30", "main:150", "main:270"), calls);
            assertEquals(390, readSavedLines(cache).size());
        }

        // Case B: After 10 minutes, one background batch probes main -> fails -> stays on spare for another 10 minutes
        {
            Translator.resetGeminiHealth();
            FakeClock clock = new FakeClock();
            File cache = new File(tmp.getRoot(), "gemini_probe_fail.json");
            List<Srt.Cue> cues = makeCues(390); // 0-30, 30-150, 150-270, 270-390
            List<String> calls = new CopyOnWriteArrayList<>();

            Translator.Host host = new Translator.Host() {
                @Override public int current() { return 0; }
                @Override public void translated(Map<Integer, String> all) {}
                @Override public void stopped(String why) { fail("Should not stop: " + why); }
            };

            Translator tr = new Translator(cache, "gemini", "k", Gemini.MODELS[0], "", "en", "Movie", cues, host) {
                @Override Map<Integer, String> request(String use, List<String[]> before, int from, List<String> lines, List<String> after, int readTimeoutMs) throws IOException {
                    calls.add((Gemini.SPARE.equals(use) ? "spare:" : "main:") + from);
                    if (!Gemini.SPARE.equals(use)) {
                        throw new SocketTimeoutException("main still timing out");
                    }
                    if (from == 30) {
                        // Advance 10 minutes so batch 150 probes main (and fails)
                        clock.now.addAndGet(Translator.GEMINI_MAIN_UNSTABLE_MS);
                    }
                    return translateAll(from, lines, "T");
                }
            };
            tr.setTimeSource(clock);
            tr.setLogger(msg -> {});
            tr.start();
            tr.join(10_000);
            assertFalse(tr.isAlive());

            // main:0 fails -> spare:0 -> spare:30 -> (+10m) main:150 fails -> spare:150 -> spare:270 (new 10m window)
            assertEquals(java.util.Arrays.asList("main:0", "spare:0", "spare:30", "main:150", "spare:150", "spare:270"), calls);
            assertEquals(390, readSavedLines(cache).size());
        }
    }

    @Test
    public void geminiUrgentSeekAfterTenMinutesNeverProbesMainOnlyBackgroundProbes() throws Exception {
        FakeClock clock = new FakeClock();
        File cache = new File(tmp.getRoot(), "gemini_urgent_no_probe.json");
        List<Srt.Cue> cues = makeCues(360);
        AtomicInteger cur = new AtomicInteger(0);
        List<String> calls = new CopyOnWriteArrayList<>();

        Translator.Host host = new Translator.Host() {
            @Override public int current() { return cur.get(); }
            @Override public void translated(Map<Integer, String> all) {}
            @Override public void stopped(String why) { fail("Should not stop: " + why); }
        };

        Translator tr = new Translator(cache, "gemini", "k", Gemini.MODELS[0], "", "en", "Movie", cues, host) {
            @Override Map<Integer, String> request(String use, List<String[]> before, int from, List<String> lines, List<String> after, int readTimeoutMs) throws IOException {
                calls.add((Gemini.SPARE.equals(use) ? "spare:" : "main:") + from + "-" + (from + lines.size()));
                if (from == 0 && !Gemini.SPARE.equals(use)) {
                    throw new SocketTimeoutException("initial main timeout");
                }
                if (from == 0 && Gemini.SPARE.equals(use)) {
                    // 10 minutes pass, then user seeks to cue 200 -> urgent 30-cue batch [200..230) must NOT probe main!
                    clock.now.addAndGet(Translator.GEMINI_MAIN_UNSTABLE_MS);
                    cur.set(200);
                }
                return translateAll(from, lines, "T");
            }
        };
        tr.setTimeSource(clock);
        tr.setLogger(msg -> {});
        tr.start();
        tr.join(10_000);
        assertFalse(tr.isAlive());

        assertEquals("main:0-30", calls.get(0));
        assertEquals("spare:0-30", calls.get(1));
        assertTrue("Current-position 30-cue batch after seek must use spare: " + calls, calls.contains("spare:200-230"));
        assertFalse("Current-position 30-cue batch after seek must never probe main: " + calls, calls.contains("main:200-230"));
        assertTrue("A background batch must probe main after 10m cooldown: " + calls,
                calls.stream().anyMatch(c -> c.startsWith("main:") && !c.equals("main:0-30") && !c.equals("main:200-230")));
        assertEquals(360, readSavedLines(cache).size());
    }

    @Test
    public void geminiSpareFailureAlternatesToMainAndFollowsExistingBackoff() throws Exception {
        FakeClock clock = new FakeClock();
        File cache = new File(tmp.getRoot(), "gemini_alternate.json");
        List<Srt.Cue> cues = makeCues(60); // batch 0-30, batch 30-60
        List<String> calls = new CopyOnWriteArrayList<>();
        AtomicInteger batch2Failures = new AtomicInteger();

        Translator.Host host = new Translator.Host() {
            @Override public int current() { return 0; }
            @Override public void translated(Map<Integer, String> all) {}
            @Override public void stopped(String why) { fail("Should not stop: " + why); }
        };

        Translator tr = new Translator(cache, "gemini", "k", Gemini.MODELS[0], "", "en", "Movie", cues, host) {
            @Override Map<Integer, String> request(String use, List<String[]> before, int from, List<String> lines, List<String> after, int readTimeoutMs) throws IOException {
                calls.add((Gemini.SPARE.equals(use) ? "spare:" : "main:") + from);
                if (from == 0 && !Gemini.SPARE.equals(use)) {
                    throw new SocketTimeoutException("main timeout puts main into 10m cooldown");
                }
                if (from == 30 && batch2Failures.getAndIncrement() < 3) {
                    // Fail all 3 attempts on batch 30-60 to verify spare -> main -> spare alternation + 30s backoff
                    throw new Gemini.Failure(503, "UNAVAILABLE", "HTTP 503", 0);
                }
                return translateAll(from, lines, "T");
            }
        };
        tr.setTimeSource(clock);
        tr.setLogger(msg -> {});
        tr.start();
        tr.join(10_000);
        assertFalse(tr.isAlive());

        // Batch 0: main:0 (fail) -> spare:0 (ok)
        // Batch 30 (starts on spare due to 10m cooldown): spare:30 (fail) -> main:30 (fail) -> spare:30 (fail) -> 30s backoff -> spare:30 (ok)
        assertEquals(java.util.Arrays.asList("main:0", "spare:0", "spare:30", "main:30", "spare:30", "spare:30"), calls);
        assertTrue("Existing 30s outage backoff must still apply after 3 failures", clock.waitsMs.contains(30_000L));
        assertEquals(60, readSavedLines(cache).size());
    }

    @Test
    public void geminiHealthPersistsAcrossVideoSwitchAndResetsOnModelOrKeyChange() throws Exception {
        FakeClock clock = new FakeClock();
        Map<String, Object> store = new HashMap<>();
        android.content.SharedPreferences prefs = inMemoryPrefs(store);
        List<Srt.Cue> cues = makeCues(20);
        Translator.Host host = new Translator.Host() {
            @Override public int current() { return 0; }
            @Override public void translated(Map<Integer, String> all) {}
            @Override public void stopped(String why) { fail("Should not stop: " + why); }
        };

        // Video 1: main times out -> marks main unstable in memory
        List<String> v1Models = new CopyOnWriteArrayList<>();
        Translator tr1 = new Translator(new File(tmp.getRoot(), "v1.json"), "gemini", "k1", Gemini.MODELS[0], "", "en", "Video1", cues, host) {
            @Override Map<Integer, String> request(String use, List<String[]> before, int from, List<String> lines, List<String> after, int readTimeoutMs) throws IOException {
                v1Models.add(use);
                if (!Gemini.SPARE.equals(use)) throw new SocketTimeoutException("timeout");
                return translateAll(from, lines, "T");
            }
        };
        tr1.setTimeSource(clock);
        tr1.setLogger(msg -> {});
        tr1.start(); tr1.join(5000);
        assertEquals(java.util.Arrays.asList(Gemini.MODELS[0], Gemini.SPARE), v1Models);

        // Video 2 (video switch, same process): must start directly with Gemini.SPARE
        List<String> v2Models = new CopyOnWriteArrayList<>();
        Translator tr2 = new Translator(new File(tmp.getRoot(), "v2.json"), "gemini", "k1", Gemini.MODELS[0], "", "en", "Video2", cues, host) {
            @Override Map<Integer, String> request(String use, List<String[]> before, int from, List<String> lines, List<String> after, int readTimeoutMs) {
                v2Models.add(use);
                return translateAll(from, lines, "T");
            }
        };
        tr2.setTimeSource(clock);
        tr2.setLogger(msg -> {});
        tr2.start(); tr2.join(5000);
        assertEquals(java.util.Collections.singletonList(Gemini.SPARE), v2Models);

        // User changes Gemini model -> unstable state cleared -> Video 3 uses main model
        AiConfig.setModel(prefs, "gemini", Gemini.MODELS[0]);
        List<String> v3Models = new CopyOnWriteArrayList<>();
        Translator tr3 = new Translator(new File(tmp.getRoot(), "v3.json"), "gemini", "k1", Gemini.MODELS[0], "", "en", "Video3", cues, host) {
            @Override Map<Integer, String> request(String use, List<String[]> before, int from, List<String> lines, List<String> after, int readTimeoutMs) throws IOException {
                v3Models.add(use);
                if (!Gemini.SPARE.equals(use)) throw new Gemini.Failure(503, "UNAVAILABLE", "503", 0);
                return translateAll(from, lines, "T");
            }
        };
        tr3.setTimeSource(clock);
        tr3.setLogger(msg -> {});
        tr3.start(); tr3.join(5000);
        assertEquals(java.util.Arrays.asList(Gemini.MODELS[0], Gemini.SPARE), v3Models);

        // User changes Gemini API key -> unstable state cleared -> Video 4 uses main model
        AiConfig.setApiKey(prefs, "gemini", "new-key-123");
        List<String> v4Models = new CopyOnWriteArrayList<>();
        Translator tr4 = new Translator(new File(tmp.getRoot(), "v4.json"), "gemini", "new-key-123", Gemini.MODELS[0], "", "en", "Video4", cues, host) {
            @Override Map<Integer, String> request(String use, List<String[]> before, int from, List<String> lines, List<String> after, int readTimeoutMs) {
                v4Models.add(use);
                return translateAll(from, lines, "T");
            }
        };
        tr4.setTimeSource(clock);
        tr4.setLogger(msg -> {});
        tr4.start(); tr4.join(5000);
        assertEquals(java.util.Collections.singletonList(Gemini.MODELS[0]), v4Models);
    }

    @Test
    public void geminiUserSelectedSpareModelDoesNotApplyMainUnstableRule() throws Exception {
        FakeClock clock = new FakeClock();
        File cache = new File(tmp.getRoot(), "gemini_user_spare.json");
        List<Srt.Cue> cues = makeCues(20);
        List<String> modelsUsed = new CopyOnWriteArrayList<>();
        AtomicInteger call = new AtomicInteger();
        Translator.Host host = new Translator.Host() {
            @Override public int current() { return 0; }
            @Override public void translated(Map<Integer, String> all) {}
            @Override public void stopped(String why) { fail("Should not stop: " + why); }
        };

        Translator tr = new Translator(cache, "gemini", "k", Gemini.SPARE, "", "en", "Movie", cues, host) {
            @Override Map<Integer, String> request(String use, List<String[]> before, int from, List<String> lines, List<String> after, int readTimeoutMs) throws IOException {
                modelsUsed.add(use);
                if (call.incrementAndGet() == 1) throw new SocketTimeoutException("spare timeout");
                return translateAll(from, lines, "T");
            }
        };
        tr.setTimeSource(clock);
        tr.setLogger(msg -> {});
        tr.start(); tr.join(5000);
        assertFalse(tr.isAlive());

        // Must stay on Gemini.SPARE without switching to main model
        assertEquals(java.util.Arrays.asList(Gemini.SPARE, Gemini.SPARE), modelsUsed);
        assertEquals(20, readSavedLines(cache).size());
    }

    // --- Auto-fallback to another configured AI ---

    @Test
    public void autoFallbackOffOrSingleAiNeverSwitches() throws Exception {
        FakeClock clock = new FakeClock();
        Map<String, Object> store = new HashMap<>();
        android.content.SharedPreferences prefs = inMemoryPrefs(store);
        AiConfig.setApiKey(prefs, "openai", "sk-oa-secret");
        AiConfig.setApiKey(prefs, "deepseek", "sk-ds-secret");
        // Toggle defaults to OFF -> fallbackTargets only contains active AI
        assertFalse(AiConfig.autoFallback(prefs));
        List<Translator.ProviderTarget> targetsOff = AiConfig.fallbackTargets(prefs);
        assertEquals(1, targetsOff.size());

        List<String> usedProviders = new CopyOnWriteArrayList<>();
        List<String> switchedEvents = new CopyOnWriteArrayList<>();
        AtomicReference<Translator.StopReason> stopReason = new AtomicReference<>();

        Translator.Host host = new Translator.Host() {
            @Override public int current() { return 0; }
            @Override public void translated(Map<Integer, String> all) {}
            @Override public void stopped(String why) {}
            @Override public void stopped(Translator.StopReason reason, String providerName, String detail, String fallback) {
                stopReason.set(reason);
            }
            @Override public void switched(String fromProviderName, String toProviderName) {
                switchedEvents.add(fromProviderName + "->" + toProviderName);
            }
        };

        Translator tr = new Translator(new File(tmp.getRoot(), "fb_off.json"), "openai", "sk-oa-secret", "gpt-4o-mini", "", "en", "Movie", makeCues(20), host) {
            @Override Map<Integer, String> request(ProviderTarget target, String use, List<String[]> before, int from, List<String> lines, List<String> after, int readTimeoutMs) throws IOException {
                usedProviders.add(target.providerId);
                throw new Gemini.Failure(401, "UNAUTHENTICATED", "Invalid API key", 0);
            }
        };
        tr.setFallbackTargets(targetsOff);
        tr.setTimeSource(clock);
        tr.setLogger(msg -> {});
        tr.start();
        tr.join(5000);
        assertFalse(tr.isAlive());

        assertEquals(java.util.Collections.singletonList("openai"), usedProviders);
        assertTrue("Must not switch when toggle is OFF", switchedEvents.isEmpty());
        assertEquals(Translator.StopReason.BAD_KEY, stopReason.get());
    }

    @Test
    public void autoFallbackImmediateSwitchOnQuotaAndBadKeyWithNoticeAndSafeLog() throws Exception {
        // Case A: Gemini daily quota -> tries Gemini.SPARE first, then switches immediately to DeepSeek
        {
            Translator.resetAllProviderHealth();
            FakeClock clock = new FakeClock();
            File cache = new File(tmp.getRoot(), "fb_quota.json");
            List<String> calls = new CopyOnWriteArrayList<>();
            List<String> switches = new CopyOnWriteArrayList<>();
            List<String> logs = new CopyOnWriteArrayList<>();

            Translator.Host host = new Translator.Host() {
                @Override public int current() { return 0; }
                @Override public void translated(Map<Integer, String> all) {}
                @Override public void stopped(String why) { fail("Should not stop when backup succeeds: " + why); }
                @Override public void switched(String from, String to) { switches.add(from + "->" + to); }
            };

            List<Translator.ProviderTarget> targets = java.util.Arrays.asList(
                    new Translator.ProviderTarget("gemini", "AIza-SUPER-SECRET-KEY", Gemini.MODELS[0], ""),
                    new Translator.ProviderTarget("deepseek", "sk-DS-SECRET-KEY", "deepseek-chat", "")
            );
            Translator tr = new Translator(cache, "gemini", "AIza-SUPER-SECRET-KEY", Gemini.MODELS[0], "", "en", "SecretMovieTitle", makeCues(20), host) {
                @Override Map<Integer, String> request(ProviderTarget target, String use, List<String[]> before, int from, List<String> lines, List<String> after, int readTimeoutMs) throws IOException {
                    calls.add(target.providerId + ":" + use);
                    if ("gemini".equals(target.providerId)) {
                        throw new Gemini.Failure(429, "RESOURCE_EXHAUSTED", "GenerateRequestsPerDayPerProjectPerModel exceeded per day", 0);
                    }
                    return translateAll(from, lines, "DS");
                }
            };
            tr.setFallbackTargets(targets);
            tr.setTimeSource(clock);
            tr.setLogger(logs::add);
            tr.start();
            tr.join(5000);
            assertFalse(tr.isAlive());

            // Gemini must try main then SPARE before immediately switching to DeepSeek
            assertEquals(java.util.Arrays.asList("gemini:" + Gemini.MODELS[0], "gemini:" + Gemini.SPARE, "deepseek:deepseek-chat"), calls);
            assertEquals(java.util.Collections.singletonList("Gemini->DeepSeek"), switches);
            assertEquals(20, readSavedLines(cache).size());
            // Privacy check: logs contain switch info, never keys, endpoints, movie title, or subtitle text
            assertTrue("Expected ai switch log: " + logs, logs.stream().anyMatch(l -> l.contains("ai switch") && l.contains("from=gemini") && l.contains("to=deepseek")));
            for (String l : logs) {
                assertFalse("Log must never contain API key: " + l, l.contains("SECRET-KEY"));
                assertFalse("Log must never contain video title: " + l, l.contains("SecretMovieTitle"));
                assertFalse("Log must never contain subtitle text: " + l, l.contains("Original line"));
            }
        }

        // Case B: BAD_KEY on OpenAI -> switches immediately to Claude without retrying OpenAI
        {
            Translator.resetAllProviderHealth();
            FakeClock clock = new FakeClock();
            File cache = new File(tmp.getRoot(), "fb_badkey.json");
            List<String> calls = new CopyOnWriteArrayList<>();
            List<String> switches = new CopyOnWriteArrayList<>();

            Translator.Host host = new Translator.Host() {
                @Override public int current() { return 0; }
                @Override public void translated(Map<Integer, String> all) {}
                @Override public void stopped(String why) { fail("Should not stop: " + why); }
                @Override public void switched(String from, String to) { switches.add(from + "->" + to); }
            };

            List<Translator.ProviderTarget> targets = java.util.Arrays.asList(
                    new Translator.ProviderTarget("openai", "sk-bad", "gpt-4o-mini", ""),
                    new Translator.ProviderTarget("claude", "sk-good", "claude-3-5-haiku-latest", "")
            );
            Translator tr = new Translator(cache, "openai", "sk-bad", "gpt-4o-mini", "", "en", "Movie", makeCues(20), host) {
                @Override Map<Integer, String> request(ProviderTarget target, String use, List<String[]> before, int from, List<String> lines, List<String> after, int readTimeoutMs) throws IOException {
                    calls.add(target.providerId);
                    if ("openai".equals(target.providerId)) {
                        throw new Gemini.Failure(401, "UNAUTHENTICATED", "Invalid API key", 0);
                    }
                    return translateAll(from, lines, "CL");
                }
            };
            tr.setFallbackTargets(targets);
            tr.setTimeSource(clock);
            tr.setLogger(msg -> {});
            tr.start();
            tr.join(5000);
            assertFalse(tr.isAlive());

            assertEquals(java.util.Arrays.asList("openai", "claude"), calls);
            assertEquals(java.util.Collections.singletonList("ChatGPT->Claude"), switches);
            assertEquals(20, readSavedLines(cache).size());
        }
    }

    @Test
    public void autoFallbackSwitchesAfterThreeConsecutiveTimeoutsOr503AndGeminiTriesMainAndSpare() throws Exception {
        // Case A: Gemini timeouts -> tries main & spare across 3 consecutive failures, then switches to OpenAI
        {
            Translator.resetAllProviderHealth();
            FakeClock clock = new FakeClock();
            File cache = new File(tmp.getRoot(), "fb_timeout.json");
            List<String> calls = new CopyOnWriteArrayList<>();
            List<String> switches = new CopyOnWriteArrayList<>();

            Translator.Host host = new Translator.Host() {
                @Override public int current() { return 0; }
                @Override public void translated(Map<Integer, String> all) {}
                @Override public void stopped(String why) { fail("Should not stop: " + why); }
                @Override public void switched(String from, String to) { switches.add(from + "->" + to); }
            };

            List<Translator.ProviderTarget> targets = java.util.Arrays.asList(
                    new Translator.ProviderTarget("gemini", "k1", Gemini.MODELS[0], ""),
                    new Translator.ProviderTarget("openai", "k2", "gpt-4o-mini", "")
            );
            Translator tr = new Translator(cache, "gemini", "k1", Gemini.MODELS[0], "", "en", "Movie", makeCues(20), host) {
                @Override Map<Integer, String> request(ProviderTarget target, String use, List<String[]> before, int from, List<String> lines, List<String> after, int readTimeoutMs) throws IOException {
                    calls.add(target.providerId + ":" + (Gemini.SPARE.equals(use) ? "spare" : use));
                    if ("gemini".equals(target.providerId)) {
                        throw new SocketTimeoutException("read timed out");
                    }
                    return translateAll(from, lines, "OA");
                }
            };
            tr.setFallbackTargets(targets);
            tr.setTimeSource(clock);
            tr.setLogger(msg -> {});
            tr.start();
            tr.join(5000);
            assertFalse(tr.isAlive());

            // 3 consecutive failures on Gemini (main -> spare -> main) then switch to OpenAI
            assertEquals(java.util.Arrays.asList(
                    "gemini:" + Gemini.MODELS[0],
                    "gemini:spare",
                    "gemini:" + Gemini.MODELS[0],
                    "openai:gpt-4o-mini"
            ), calls);
            assertEquals(java.util.Collections.singletonList("Gemini->ChatGPT"), switches);
            assertEquals(20, readSavedLines(cache).size());
        }

        // Case B: Non-Gemini HTTP 503 -> switches after 3 consecutive failures
        {
            Translator.resetAllProviderHealth();
            FakeClock clock = new FakeClock();
            File cache = new File(tmp.getRoot(), "fb_503.json");
            List<String> calls = new CopyOnWriteArrayList<>();

            Translator.Host host = new Translator.Host() {
                @Override public int current() { return 0; }
                @Override public void translated(Map<Integer, String> all) {}
                @Override public void stopped(String why) { fail("Should not stop: " + why); }
            };

            List<Translator.ProviderTarget> targets = java.util.Arrays.asList(
                    new Translator.ProviderTarget("deepseek", "k1", "deepseek-chat", ""),
                    new Translator.ProviderTarget("claude", "k2", "claude-3-5-haiku-latest", "")
            );
            Translator tr = new Translator(cache, "deepseek", "k1", "deepseek-chat", "", "en", "Movie", makeCues(20), host) {
                @Override Map<Integer, String> request(ProviderTarget target, String use, List<String[]> before, int from, List<String> lines, List<String> after, int readTimeoutMs) throws IOException {
                    calls.add(target.providerId);
                    if ("deepseek".equals(target.providerId)) {
                        throw new Gemini.Failure(503, "UNAVAILABLE", "Service unavailable", 0);
                    }
                    return translateAll(from, lines, "CL");
                }
            };
            tr.setFallbackTargets(targets);
            tr.setTimeSource(clock);
            tr.setLogger(msg -> {});
            tr.start();
            tr.join(5000);
            assertFalse(tr.isAlive());

            assertEquals(java.util.Arrays.asList("deepseek", "deepseek", "deepseek", "claude"), calls);
            assertEquals(20, readSavedLines(cache).size());
        }
    }

    @Test
    public void autoFallbackDoesNotSwitchWhenOffline() throws Exception {
        FakeClock clock = new FakeClock();
        File cache = new File(tmp.getRoot(), "fb_offline.json");
        AtomicInteger attempts = new AtomicInteger();
        java.util.concurrent.atomic.AtomicBoolean online = new java.util.concurrent.atomic.AtomicBoolean(false);
        List<String> calls = new CopyOnWriteArrayList<>();
        List<String> switches = new CopyOnWriteArrayList<>();

        Translator.Host host = new Translator.Host() {
            @Override public int current() { return 0; }
            @Override public void translated(Map<Integer, String> all) {}
            @Override public void stopped(String why) { fail("Should not stop: " + why); }
            @Override public void switched(String from, String to) { switches.add(from + "->" + to); }
        };

        List<Translator.ProviderTarget> targets = java.util.Arrays.asList(
                new Translator.ProviderTarget("openai", "k1", "gpt-4o-mini", ""),
                new Translator.ProviderTarget("deepseek", "k2", "deepseek-chat", "")
        );
        Translator tr = new Translator(cache, "openai", "k1", "gpt-4o-mini", "", "en", "Movie", makeCues(20), host) {
            @Override Map<Integer, String> request(ProviderTarget target, String use, List<String[]> before, int from, List<String> lines, List<String> after, int readTimeoutMs) throws IOException {
                calls.add(target.providerId);
                int n = attempts.incrementAndGet();
                if (n <= 3) {
                    throw new java.net.UnknownHostException("offline");
                }
                online.set(true);
                return translateAll(from, lines, "OA");
            }
        };
        tr.setFallbackTargets(targets);
        tr.setNetworkCheck(online::get);
        tr.setTimeSource(clock);
        tr.setLogger(msg -> {});
        tr.start();
        tr.join(5000);
        assertFalse(tr.isAlive());

        // Must never switch to deepseek while offline; must wait 30s outage backoff and recover on openai
        assertTrue("Must not switch when device has no internet: " + switches, switches.isEmpty());
        assertEquals(java.util.Arrays.asList("openai", "openai", "openai", "openai"), calls);
        assertTrue("Must use existing 30s backoff when offline", clock.waitsMs.contains(30_000L));
        assertEquals(20, readSavedLines(cache).size());
    }

    @Test
    public void autoFallbackPreservesTranslatedCuesTranslatesOnlyUnfinishedAndKeepsActiveUnchanged() throws Exception {
        FakeClock clock = new FakeClock();
        Map<String, Object> store = new HashMap<>();
        android.content.SharedPreferences prefs = inMemoryPrefs(store);
        AiConfig.setApiKey(prefs, "openai", "sk-oa");
        AiConfig.setApiKey(prefs, "deepseek", "sk-ds");
        AiConfig.setAutoFallback(prefs, true);
        assertEquals("openai", AiConfig.active(prefs).id);

        File cache = new File(tmp.getRoot(), "fb_preserve.json");
        List<Srt.Cue> cues = makeCues(60); // batch 0-30, batch 30-60
        List<String> dsRanges = new CopyOnWriteArrayList<>();

        Translator.Host host = new Translator.Host() {
            @Override public int current() { return 0; }
            @Override public void translated(Map<Integer, String> all) {}
            @Override public void stopped(String why) { fail("Should not stop: " + why); }
        };

        Translator tr = new Translator(cache, "openai", "sk-oa", "gpt-4o-mini", "", "en", "Movie", cues, host) {
            @Override Map<Integer, String> request(ProviderTarget target, String use, List<String[]> before, int from, List<String> lines, List<String> after, int readTimeoutMs) throws IOException {
                if ("openai".equals(target.providerId)) {
                    if (from == 0) return translateAll(from, lines, "OA_");
                    throw new Gemini.Failure(401, "UNAUTHENTICATED", "revoked", 0);
                }
                dsRanges.add(from + "-" + (from + lines.size()));
                return translateAll(from, lines, "DS_");
            }
        };
        tr.setFallbackTargets(AiConfig.fallbackTargets(prefs));
        tr.setTimeSource(clock);
        tr.setLogger(msg -> {});
        tr.start();
        tr.join(5000);
        assertFalse(tr.isAlive());

        // DeepSeek must only translate unfinished cues 30-60
        assertEquals(java.util.Collections.singletonList("30-60"), dsRanges);
        Map<Integer, String> saved = readSavedLines(cache);
        assertEquals(60, saved.size());
        assertEquals("OA_0", saved.get(0));
        assertEquals("OA_29", saved.get(29));
        assertEquals("DS_30", saved.get(30));
        assertEquals("DS_59", saved.get(59));
        // User's "Active" AI preference must remain unchanged
        assertEquals("openai", AiConfig.active(prefs).id);
    }

    @Test
    public void autoFallbackFollowsConfiguredOrderNeverUsesUnconfiguredAndNoPingPong() throws Exception {
        FakeClock clock = new FakeClock();
        Map<String, Object> store = new HashMap<>();
        android.content.SharedPreferences prefs = inMemoryPrefs(store);
        // Configure 3 AIs in order: zhipu -> deepseek -> claude (gemini, openai, etc. are unconfigured)
        AiConfig.setApiKey(prefs, "zhipu", "k-zp");
        AiConfig.setApiKey(prefs, "deepseek", "k-ds");
        AiConfig.setApiKey(prefs, "claude", "k-cl");
        AiConfig.setAutoFallback(prefs, true);

        File cache = new File(tmp.getRoot(), "fb_order_nopingpong.json");
        List<String> providerSequence = new CopyOnWriteArrayList<>();

        Translator.Host host = new Translator.Host() {
            @Override public int current() { return 0; }
            @Override public void translated(Map<Integer, String> all) {}
            @Override public void stopped(String why) { fail("Should not stop: " + why); }
        };

        Translator tr = new Translator(cache, "zhipu", "k-zp", "glm-4-flash", "", "en", "Movie", makeCues(20), host) {
            @Override Map<Integer, String> request(ProviderTarget target, String use, List<String[]> before, int from, List<String> lines, List<String> after, int readTimeoutMs) throws IOException {
                providerSequence.add(target.providerId);
                if ("zhipu".equals(target.providerId) || "deepseek".equals(target.providerId)) {
                    throw new Gemini.Failure(503, "UNAVAILABLE", "503", 0);
                }
                return translateAll(from, lines, "CL_");
            }
        };
        tr.setFallbackTargets(AiConfig.fallbackTargets(prefs));
        tr.setTimeSource(clock);
        tr.setLogger(msg -> {});
        tr.start();
        tr.join(5000);
        assertFalse(tr.isAlive());

        // Exact order: zhipu x3 -> deepseek x3 -> claude x1 (no ping-pong back to zhipu, never uses unconfigured gemini/openai)
        assertEquals(java.util.Arrays.asList(
                "zhipu", "zhipu", "zhipu",
                "deepseek", "deepseek", "deepseek",
                "claude"
        ), providerSequence);
        assertEquals(20, readSavedLines(cache).size());
    }

    @Test
    public void autoFallbackCooldownsTenMinAndOneHourAndKeyChangeClearsImmediatelyAndSharedAcrossTranslators() throws Exception {
        FakeClock clock = new FakeClock();
        Map<String, Object> store = new HashMap<>();
        android.content.SharedPreferences prefs = inMemoryPrefs(store);
        AiConfig.setApiKey(prefs, "openai", "k-oa-1");
        AiConfig.setApiKey(prefs, "deepseek", "k-ds-1");
        AiConfig.setAutoFallback(prefs, true);

        Translator.Host host = new Translator.Host() {
            @Override public int current() { return 0; }
            @Override public void translated(Map<Integer, String> all) {}
            @Override public void stopped(String why) { fail("Should not stop: " + why); }
        };

        // 1. Transient failure (503 x3) puts OpenAI into 10-minute cooldown
        Translator tr1 = new Translator(new File(tmp.getRoot(), "cd1.json"), "openai", "k-oa-1", "gpt-4o-mini", "", "en", "V1", makeCues(10), host) {
            @Override Map<Integer, String> request(ProviderTarget target, String use, List<String[]> before, int from, List<String> lines, List<String> after, int readTimeoutMs) throws IOException {
                if ("openai".equals(target.providerId)) throw new Gemini.Failure(503, "UNAVAILABLE", "503", 0);
                return translateAll(from, lines, "DS");
            }
        };
        tr1.setFallbackTargets(AiConfig.fallbackTargets(prefs));
        tr1.setTimeSource(clock);
        tr1.setLogger(msg -> {});
        tr1.start(); tr1.join(5000);

        // 2. Secondary translator (or next video) within 10 minutes skips OpenAI directly and uses DeepSeek
        clock.now.addAndGet(5 * 60_000L);
        List<String> subCalls = new CopyOnWriteArrayList<>();
        Translator subTr = new Translator(new File(tmp.getRoot(), "cd_sub.json"), "openai", "k-oa-1", "gpt-4o-mini", "", "en", "V1_sub", makeCues(10), host) {
            @Override Map<Integer, String> request(ProviderTarget target, String use, List<String[]> before, int from, List<String> lines, List<String> after, int readTimeoutMs) {
                subCalls.add(target.providerId);
                return translateAll(from, lines, "DS");
            }
        };
        subTr.setFallbackTargets(AiConfig.fallbackTargets(prefs));
        subTr.setTimeSource(clock);
        subTr.setLogger(msg -> {});
        subTr.start(); subTr.join(5000);
        assertEquals("Shared cooldown must skip OpenAI directly within 10m", java.util.Collections.singletonList("deepseek"), subCalls);

        // 3. After 10 minutes total, next video tries user's active AI (OpenAI) first
        clock.now.addAndGet(6 * 60_000L); // +11m total > 10m
        List<String> after10mCalls = new CopyOnWriteArrayList<>();
        Translator tr2 = new Translator(new File(tmp.getRoot(), "cd2.json"), "openai", "k-oa-1", "gpt-4o-mini", "", "en", "V2", makeCues(10), host) {
            @Override Map<Integer, String> request(ProviderTarget target, String use, List<String[]> before, int from, List<String> lines, List<String> after, int readTimeoutMs) throws IOException {
                after10mCalls.add(target.providerId);
                // Now hit BAD_KEY -> puts OpenAI into 1-hour fatal cooldown
                if ("openai".equals(target.providerId)) throw new Gemini.Failure(401, "UNAUTHENTICATED", "bad key", 0);
                return translateAll(from, lines, "DS");
            }
        };
        tr2.setFallbackTargets(AiConfig.fallbackTargets(prefs));
        tr2.setTimeSource(clock);
        tr2.setLogger(msg -> {});
        tr2.start(); tr2.join(5000);
        assertEquals(java.util.Arrays.asList("openai", "deepseek"), after10mCalls);

        // 4. 30 minutes later (< 1 hour), OpenAI is STILL in fatal cooldown -> next video skips directly to DeepSeek
        clock.now.addAndGet(30 * 60_000L);
        List<String> at30mCalls = new CopyOnWriteArrayList<>();
        Translator tr3 = new Translator(new File(tmp.getRoot(), "cd3.json"), "openai", "k-oa-1", "gpt-4o-mini", "", "en", "V3", makeCues(10), host) {
            @Override Map<Integer, String> request(ProviderTarget target, String use, List<String[]> before, int from, List<String> lines, List<String> after, int readTimeoutMs) {
                at30mCalls.add(target.providerId);
                return translateAll(from, lines, "DS");
            }
        };
        tr3.setFallbackTargets(AiConfig.fallbackTargets(prefs));
        tr3.setTimeSource(clock);
        tr3.setLogger(msg -> {});
        tr3.start(); tr3.join(5000);
        assertEquals("Fatal cooldown must last 1 hour", java.util.Collections.singletonList("deepseek"), at30mCalls);

        // 5. Changing OpenAI's key immediately clears its 1-hour cooldown -> next video tries OpenAI immediately
        AiConfig.setApiKey(prefs, "openai", "k-oa-new");
        List<String> afterKeyChangeCalls = new CopyOnWriteArrayList<>();
        Translator tr4 = new Translator(new File(tmp.getRoot(), "cd4.json"), "openai", "k-oa-new", "gpt-4o-mini", "", "en", "V4", makeCues(10), host) {
            @Override Map<Integer, String> request(ProviderTarget target, String use, List<String[]> before, int from, List<String> lines, List<String> after, int readTimeoutMs) {
                afterKeyChangeCalls.add(target.providerId);
                return translateAll(from, lines, "OA");
            }
        };
        tr4.setFallbackTargets(AiConfig.fallbackTargets(prefs));
        tr4.setTimeSource(clock);
        tr4.setLogger(msg -> {});
        tr4.start(); tr4.join(5000);
        assertEquals("Changing API key must clear cooldown immediately", java.util.Collections.singletonList("openai"), afterKeyChangeCalls);
    }

    @Test
    public void autoFallbackAllTemporarilyUnavailableRecoversAndAllFatallyUnavailableStops() throws Exception {
        // Case A: All AIs temporarily unavailable -> waits 30/60/120s backoff and recovers automatically
        {
            Translator.resetAllProviderHealth();
            FakeClock clock = new FakeClock();
            File cache = new File(tmp.getRoot(), "fb_all_temp.json");
            AtomicInteger totalCalls = new AtomicInteger();

            Translator.Host host = new Translator.Host() {
                @Override public int current() { return 0; }
                @Override public void translated(Map<Integer, String> all) {}
                @Override public void stopped(String why) { fail("Must not stop on temporary outage: " + why); }
            };

            List<Translator.ProviderTarget> targets = java.util.Arrays.asList(
                    new Translator.ProviderTarget("openai", "k1", "gpt-4o-mini", ""),
                    new Translator.ProviderTarget("deepseek", "k2", "deepseek-chat", "")
            );
            Translator tr = new Translator(cache, "openai", "k1", "gpt-4o-mini", "", "en", "Movie", makeCues(20), host) {
                @Override Map<Integer, String> request(ProviderTarget target, String use, List<String[]> before, int from, List<String> lines, List<String> after, int readTimeoutMs) throws IOException {
                    // Fail first 6 calls (openai x3 + deepseek x3), then succeed after backoff
                    if (totalCalls.incrementAndGet() <= 6) {
                        throw new Gemini.Failure(503, "UNAVAILABLE", "503", 0);
                    }
                    return translateAll(from, lines, "OK");
                }
            };
            tr.setFallbackTargets(targets);
            tr.setTimeSource(clock);
            tr.setLogger(msg -> {});
            tr.start();
            tr.join(5000);
            assertFalse(tr.isAlive());

            assertTrue("Must wait 30s outage backoff when all AIs are temporarily unavailable: " + clock.waitsMs,
                    clock.waitsMs.contains(30_000L));
            assertEquals(20, readSavedLines(cache).size());
        }

        // Case B: All AIs fatally unavailable (BAD_KEY + BILLING_REQUIRED) -> stops and reports reason
        {
            Translator.resetAllProviderHealth();
            FakeClock clock = new FakeClock();
            File cache = new File(tmp.getRoot(), "fb_all_fatal.json");
            AtomicReference<Translator.StopReason> stopReason = new AtomicReference<>();

            Translator.Host host = new Translator.Host() {
                @Override public int current() { return 0; }
                @Override public void translated(Map<Integer, String> all) {}
                @Override public void stopped(String why) {}
                @Override public void stopped(Translator.StopReason reason, String providerName, String detail, String fallback) {
                    stopReason.set(reason);
                }
            };

            List<Translator.ProviderTarget> targets = java.util.Arrays.asList(
                    new Translator.ProviderTarget("openai", "k1", "gpt-4o-mini", ""),
                    new Translator.ProviderTarget("deepseek", "k2", "deepseek-chat", "")
            );
            Translator tr = new Translator(cache, "openai", "k1", "gpt-4o-mini", "", "en", "Movie", makeCues(20), host) {
                @Override Map<Integer, String> request(ProviderTarget target, String use, List<String[]> before, int from, List<String> lines, List<String> after, int readTimeoutMs) throws IOException {
                    if ("openai".equals(target.providerId)) {
                        throw new Gemini.Failure(401, "UNAUTHENTICATED", "invalid key", 0);
                    }
                    throw new Gemini.Failure(402, "PAYMENT_REQUIRED", "insufficient balance", 0);
                }
            };
            tr.setFallbackTargets(targets);
            tr.setTimeSource(clock);
            tr.setLogger(msg -> {});
            tr.start();
            tr.join(5000);
            assertFalse(tr.isAlive());

            assertEquals(Translator.StopReason.BILLING_REQUIRED, stopReason.get());
        }
    }

    @Test
    public void autoFallbackStopsSendingRequestsOnVideoSwitchStopOrOverlayOff() throws Exception {
        FakeClock clock = new FakeClock();
        File cache = new File(tmp.getRoot(), "fb_stop.json");
        CountDownLatch inFlight = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        AtomicInteger callCount = new AtomicInteger();

        Translator.Host host = new Translator.Host() {
            @Override public int current() { return 0; }
            @Override public void translated(Map<Integer, String> all) {}
            @Override public void stopped(String why) {}
        };

        List<Translator.ProviderTarget> targets = java.util.Arrays.asList(
                new Translator.ProviderTarget("openai", "k1", "gpt-4o-mini", ""),
                new Translator.ProviderTarget("deepseek", "k2", "deepseek-chat", "")
        );
        Translator tr = new Translator(cache, "openai", "k1", "gpt-4o-mini", "", "en", "Movie", makeCues(60), host) {
            @Override Map<Integer, String> request(ProviderTarget target, String use, List<String[]> before, int from, List<String> lines, List<String> after, int readTimeoutMs) throws IOException {
                callCount.incrementAndGet();
                inFlight.countDown();
                try { release.await(5, TimeUnit.SECONDS); } catch (InterruptedException e) { Thread.currentThread().interrupt(); }
                throw new Gemini.Failure(401, "UNAUTHENTICATED", "bad key", 0);
            }
        };
        tr.setFallbackTargets(targets);
        tr.setTimeSource(clock);
        tr.setLogger(msg -> {});
        tr.start();
        assertTrue(inFlight.await(5, TimeUnit.SECONDS));
        // User switches video, stops playback, or disables floating subtitles -> end()
        tr.end();
        release.countDown();
        tr.join(5000);
        assertFalse(tr.isAlive());

        // Must NOT switch to deepseek or send any additional request after end()
        assertEquals("No further requests may be sent after end()", 1, callCount.get());
    }

    // --- Seek-during-retry, per-model Retry-After, 503 urgent 10s cap, and clear-on-success ---

    @Test
    public void retryAfterClearedOnSuccessSoNewPositionStartsWithinOneSecond() throws Exception {
        // Reproduces real Google TV log:
        // attempt 1 & 2 return HTTP 503 with 30s Retry-After; during in-flight attempt 3 user seeks to 841;
        // attempt 3 succeeds -> its results are saved AND Retry-After is cleared -> 841-871 starts within 1s (not 30s).
        FakeClock clock = new FakeClock();
        File cache = new File(tmp.getRoot(), "ra_clear_on_ok.json");
        List<Srt.Cue> cues = makeCues(900);
        AtomicInteger cur = new AtomicInteger(629);
        CountDownLatch attempt3InFlight = new CountDownLatch(1);
        CountDownLatch userSeeked = new CountDownLatch(1);
        AtomicInteger range629Attempts = new AtomicInteger();
        AtomicLong attempt3OkAtMs = new AtomicLong(-1L);
        AtomicLong range841StartAtMs = new AtomicLong(-1L);

        Translator.Host host = new Translator.Host() {
            @Override public int current() { return cur.get(); }
            @Override public void translated(Map<Integer, String> all) {}
            @Override public void stopped(String why) { fail("Should not stop: " + why); }
        };

        // Use Gemini.SPARE directly to mirror the log where model=spare handled 629-659 and 841-871
        Translator tr = new Translator(cache, "gemini", "k", Gemini.SPARE, "", "en", "Movie", cues, host) {
            @Override Map<Integer, String> request(String use, List<String[]> before, int from, List<String> lines, List<String> after, int readTimeoutMs) throws IOException {
                if (from == 629) {
                    int n = range629Attempts.incrementAndGet();
                    if (n == 1 || n == 2) {
                        throw new Gemini.Failure(503, "UNAVAILABLE", "HTTP 503", 30);
                    }
                    // Attempt 3 is in-flight when user seeks to 841; must NOT be interrupted and must save results
                    attempt3InFlight.countDown();
                    try { assertTrue(userSeeked.await(5, TimeUnit.SECONDS)); } catch (InterruptedException e) { Thread.currentThread().interrupt(); }
                    attempt3OkAtMs.set(clock.nowMs());
                    return translateAll(from, lines, "OLD_");
                }
                if (from == 841) {
                    range841StartAtMs.compareAndSet(-1L, clock.nowMs());
                }
                return translateAll(from, lines, "NEW_");
            }
        };
        tr.setTimeSource(clock);
        tr.setLogger(msg -> {});
        // Seed initial playback position at 629
        tr.poke(629, cues.get(629).start, 1f, true);
        tr.start();

        assertTrue("Attempt 3 for 629-659 should start", attempt3InFlight.await(5, TimeUnit.SECONDS));
        cur.set(841);
        tr.poke(841, cues.get(841).start, 1f, true);
        userSeeked.countDown();

        tr.join(10_000);
        assertFalse(tr.isAlive());

        assertTrue("Attempt 3 must have completed", attempt3OkAtMs.get() > 0);
        assertTrue("New position 841-871 must have been requested", range841StartAtMs.get() > 0);
        long delayAfterOk = range841StartAtMs.get() - attempt3OkAtMs.get();
        assertTrue("New position must start within 1s after attempt 3 succeeds (no leftover 30s Retry-After), was " + delayAfterOk + "ms",
                delayAfterOk <= 1_000L);
        Map<Integer, String> saved = readSavedLines(cache);
        assertEquals("In-flight attempt 3 results must be saved", "OLD_629", saved.get(629));
        assertEquals("New position results must be saved", "NEW_841", saved.get(841));
        assertEquals(900, saved.size());
    }

    @Test
    public void seekDuringRetryWaitAbandonsOldBatchWithoutSkippingAndBackfillsLater() throws Exception {
        // Real-time small wait so we can deterministically fire poke() while batch 0-30 is waiting to retry.
        File cache = new File(tmp.getRoot(), "seek_abort_retry.json");
        List<Srt.Cue> cues = makeCues(250);
        AtomicInteger cur = new AtomicInteger(0);
        CountDownLatch enteredRetryWait = new CountDownLatch(1);
        List<String> callOrder = new CopyOnWriteArrayList<>();
        AtomicInteger batch0AttemptsBeforeSeek = new AtomicInteger();
        java.util.concurrent.atomic.AtomicBoolean seekDone = new java.util.concurrent.atomic.AtomicBoolean(false);
        AtomicInteger batch0AttemptsAfterSeek = new AtomicInteger();
        List<String> logs = new CopyOnWriteArrayList<>();

        Translator.Host host = new Translator.Host() {
            @Override public int current() { return cur.get(); }
            @Override public void translated(Map<Integer, String> all) {}
            @Override public void stopped(String why) { fail("Should not stop: " + why); }
        };

        // Use a hybrid clock: blocks on pause.wait(ms) so poke()'s pause.notifyAll() wakes it immediately
        final AtomicLong fakeNow = new AtomicLong(1_000_000L);
        Translator.TimeSource wakingClock = new Translator.TimeSource() {
            @Override public long nowMs() { return fakeNow.get(); }
            @Override public void waitOn(Object monitor, long ms) throws InterruptedException {
                if (ms >= 5_000L && !seekDone.get()) {
                    enteredRetryWait.countDown();
                    monitor.wait(5_000L); // woken immediately by poke()'s pause.notifyAll()
                    return;
                }
                fakeNow.addAndGet(ms);
            }
        };

        Translator tr = new Translator(cache, "openai", "k", "gpt-4o-mini", "", "en", "Movie", cues, host) {
            @Override Map<Integer, String> request(String use, List<String[]> before, int from, List<String> lines, List<String> after, int readTimeoutMs) throws IOException {
                callOrder.add(from + "-" + (from + lines.size()));
                if (from == 0 && !seekDone.get()) {
                    batch0AttemptsBeforeSeek.incrementAndGet();
                    // Attempt 1 (wait 0) -> Attempt 2 (enters 5s wait) -> user seeks during wait!
                    throw new Gemini.Failure(503, "UNAVAILABLE", "HTTP 503", 0);
                }
                if (from == 0 && seekDone.get()) {
                    batch0AttemptsAfterSeek.incrementAndGet();
                }
                return translateAll(from, lines, "T");
            }
        };
        tr.setTimeSource(wakingClock);
        tr.setLogger(logs::add);
        tr.poke(0, cues.get(0).start, 1f, true);
        tr.start();

        assertTrue("Batch 0-30 should enter retry wait after attempt 2", enteredRetryWait.await(5, TimeUnit.SECONDS));
        // User seeks to cue 200 while 0-30 is waiting to retry
        cur.set(200);
        seekDone.set(true);
        tr.poke(200, cues.get(200).start, 1f, true);

        tr.join(10_000);
        assertFalse(tr.isAlive());

        // 0-30 must NOT perform a 3rd retry before switching to 200-230, and must NOT be skipped
        assertEquals("Old batch must abandon remaining retry immediately on seek", 2, batch0AttemptsBeforeSeek.get());
        int idx200 = callOrder.indexOf("200-230");
        int idxBackfill0 = -1;
        for (int i = callOrder.size() - 1; i >= 0; i--) {
            if (callOrder.get(i).startsWith("0-")) { idxBackfill0 = i; break; }
        }
        assertTrue("New position 200-230 must be requested immediately after seek: " + callOrder,
                idx200 == 2 || idx200 == 3);
        assertTrue("Old batch 0-30 must only be backfilled after new position 200-230: " + callOrder,
                idxBackfill0 > idx200);
        assertTrue("Old batch must NOT be counted as 3-failure skip: " + logs,
                logs.stream().noneMatch(l -> l.contains("ai skip")));
        assertTrue("Old batch 0-30 must be backfilled later", batch0AttemptsAfterSeek.get() >= 1);
        assertEquals(250, readSavedLines(cache).size());
    }

    @Test
    public void geminiMain429ThirtySecondRetryAfterDoesNotBlockSpareAndViceVersa() throws Exception {
        // Case A: Gemini main receives HTTP 429 with 30s Retry-After -> Gemini.SPARE runs immediately (0ms wait)
        {
            Translator.resetAllProviderHealth();
            FakeClock clock = new FakeClock();
            File cache = new File(tmp.getRoot(), "ra_main_to_spare.json");
            List<String> calls = new CopyOnWriteArrayList<>();
            AtomicLong mainFailAt = new AtomicLong(-1L);
            AtomicLong spareCallAt = new AtomicLong(-1L);

            Translator.Host host = new Translator.Host() {
                @Override public int current() { return 0; }
                @Override public void translated(Map<Integer, String> all) {}
                @Override public void stopped(String why) { fail("Should not stop: " + why); }
            };

            Translator tr = new Translator(cache, "gemini", "k", Gemini.MODELS[0], "", "en", "Movie", makeCues(20), host) {
                @Override Map<Integer, String> request(String use, List<String[]> before, int from, List<String> lines, List<String> after, int readTimeoutMs) throws IOException {
                    calls.add(use);
                    if (!Gemini.SPARE.equals(use)) {
                        mainFailAt.set(clock.nowMs());
                        throw new Gemini.Failure(429, "RESOURCE_EXHAUSTED", "rate limit", 30);
                    }
                    spareCallAt.set(clock.nowMs());
                    return translateAll(from, lines, "SP_");
                }
            };
            tr.setTimeSource(clock);
            tr.setLogger(msg -> {});
            tr.start();
            tr.join(5000);
            assertFalse(tr.isAlive());

            assertEquals(java.util.Arrays.asList(Gemini.MODELS[0], Gemini.SPARE), calls);
            assertEquals("Spare model must be used immediately without waiting main's 30s Retry-After",
                    mainFailAt.get(), spareCallAt.get());
            assertTrue("Must not wait 30s when spare is free: " + clock.waitsMs, clock.waitsMs.isEmpty());
            assertEquals(20, readSavedLines(cache).size());
        }

        // Case B: Switching to another AI is unaffected by original AI's 30s Retry-After
        {
            Translator.resetAllProviderHealth();
            FakeClock clock = new FakeClock();
            File cache = new File(tmp.getRoot(), "ra_switch_ai.json");
            AtomicLong openaiLastFailAt = new AtomicLong(-1L);
            AtomicLong deepseekFirstAt = new AtomicLong(-1L);

            Translator.Host host = new Translator.Host() {
                @Override public int current() { return 0; }
                @Override public void translated(Map<Integer, String> all) {}
                @Override public void stopped(String why) { fail("Should not stop: " + why); }
            };

            List<Translator.ProviderTarget> targets = java.util.Arrays.asList(
                    new Translator.ProviderTarget("openai", "k1", "gpt-4o-mini", ""),
                    new Translator.ProviderTarget("deepseek", "k2", "deepseek-chat", "")
            );
            Translator tr = new Translator(cache, "openai", "k1", "gpt-4o-mini", "", "en", "Movie", makeCues(20), host) {
                @Override Map<Integer, String> request(ProviderTarget target, String use, List<String[]> before, int from, List<String> lines, List<String> after, int readTimeoutMs) throws IOException {
                    if ("openai".equals(target.providerId)) {
                        openaiLastFailAt.set(clock.nowMs());
                        throw new Gemini.Failure(429, "RATE_LIMIT", "429", 30);
                    }
                    deepseekFirstAt.compareAndSet(-1L, clock.nowMs());
                    return translateAll(from, lines, "DS_");
                }
            };
            tr.setFallbackTargets(targets);
            tr.setTimeSource(clock);
            tr.setLogger(msg -> {});
            tr.start();
            tr.join(5000);
            assertFalse(tr.isAlive());

            assertEquals("Switched AI must start immediately without waiting original AI's 30s Retry-After",
                    openaiLastFailAt.get(), deepseekFirstAt.get());
            assertEquals(20, readSavedLines(cache).size());
        }
    }

    @Test
    public void http503UrgentCapsRetryAfterAtTenSecondsWhile429WaitsFullThirtyAndIgnoresUnrelatedWakes() throws Exception {
        // Case A: HTTP 503 with 30s Retry-After -> urgent 30-cue batch waits at most 10s; background 120-cue batch waits full 30s
        {
            Translator.resetAllProviderHealth();
            FakeClock clock = new FakeClock();
            File cache = new File(tmp.getRoot(), "ra_503_cap.json");
            List<Srt.Cue> cues = makeCues(150); // batch 0-30 (urgent), batch 30-150 (background)
            AtomicInteger urgentFail = new AtomicInteger();
            AtomicInteger bgFail = new AtomicInteger();
            AtomicLong urgentFailAt = new AtomicLong();
            AtomicLong urgentRetryAt = new AtomicLong();
            AtomicLong bgFailAt = new AtomicLong();
            AtomicLong bgRetryAt = new AtomicLong();

            Translator.Host host = new Translator.Host() {
                @Override public int current() { return 0; }
                @Override public void translated(Map<Integer, String> all) {}
                @Override public void stopped(String why) { fail("Should not stop: " + why); }
            };

            Translator tr = new Translator(cache, "openai", "k", "gpt-4o-mini", "", "en", "Movie", cues, host) {
                @Override Map<Integer, String> request(String use, List<String[]> before, int from, List<String> lines, List<String> after, int readTimeoutMs) throws IOException {
                    if (from == 0) {
                        if (urgentFail.incrementAndGet() == 1) {
                            urgentFailAt.set(clock.nowMs());
                            throw new Gemini.Failure(503, "UNAVAILABLE", "503", 30);
                        }
                        urgentRetryAt.set(clock.nowMs());
                        return translateAll(from, lines, "U_");
                    }
                    if (from == 30) {
                        if (bgFail.incrementAndGet() == 1) {
                            bgFailAt.set(clock.nowMs());
                            throw new Gemini.Failure(503, "UNAVAILABLE", "503", 30);
                        }
                        bgRetryAt.set(clock.nowMs());
                    }
                    return translateAll(from, lines, "B_");
                }
            };
            tr.setTimeSource(clock);
            tr.setLogger(msg -> {});
            tr.start();
            tr.join(5000);
            assertFalse(tr.isAlive());

            assertEquals("Urgent 30-cue batch on 503 (30s) must cap wait at 10s",
                    10_000L, urgentRetryAt.get() - urgentFailAt.get());
            assertEquals("Background 120-cue batch on 503 (30s) must keep full 30s wait",
                    30_000L, bgRetryAt.get() - bgFailAt.get());
            assertEquals(150, readSavedLines(cache).size());
        }

        // Case B: HTTP 429 with 30s Retry-After -> MUST wait full 30s even on urgent batch & even if unrelated wakes occur
        {
            Translator.resetAllProviderHealth();
            File cache = new File(tmp.getRoot(), "ra_429_full.json");
            List<Srt.Cue> cues = makeCues(20);
            AtomicLong now = new AtomicLong(1_000_000L);
            AtomicInteger wakeCount = new AtomicInteger();
            AtomicInteger attempts = new AtomicInteger();
            AtomicLong failAt = new AtomicLong();
            AtomicLong retryAt = new AtomicLong();

            // Simulate spurious / unrelated wakeups after 2s while waiting on 429 Retry-After
            Translator.TimeSource spuriousWakeClock = new Translator.TimeSource() {
                @Override public long nowMs() { return now.get(); }
                @Override public void waitOn(Object monitor, long ms) {
                    if (ms > 2_000L && wakeCount.incrementAndGet() <= 2) {
                        // Unrelated wakeup after only 2s -> waitRetryInAsk MUST NOT return early!
                        now.addAndGet(2_000L);
                    } else if (ms > 0) {
                        now.addAndGet(ms);
                    }
                }
            };

            Translator.Host host = new Translator.Host() {
                @Override public int current() { return 0; }
                @Override public void translated(Map<Integer, String> all) {}
                @Override public void stopped(String why) { fail("Should not stop: " + why); }
            };

            Translator tr = new Translator(cache, "openai", "k", "gpt-4o-mini", "", "en", "Movie", cues, host) {
                @Override Map<Integer, String> request(String use, List<String[]> before, int from, List<String> lines, List<String> after, int readTimeoutMs) throws IOException {
                    if (attempts.incrementAndGet() == 1) {
                        failAt.set(now.get());
                        throw new Gemini.Failure(429, "RATE_LIMIT", "429", 30);
                    }
                    retryAt.set(now.get());
                    return translateAll(from, lines, "T_");
                }
            };
            tr.setTimeSource(spuriousWakeClock);
            tr.setLogger(msg -> {});
            tr.start();
            tr.join(5000);
            assertFalse(tr.isAlive());

            assertEquals("HTTP 429 (30s) must wait the FULL 30s despite unrelated wakes",
                    30_000L, retryAt.get() - failAt.get());
            assertTrue("Unrelated wakes should have occurred during wait", wakeCount.get() >= 2);
            assertEquals(20, readSavedLines(cache).size());
        }
    }

    // --- Part II: Immediate switch on >5s wait, wait-duration cooldown, and all-temp recovery probe ---

    @Test
    public void autoSwitchImmediatelyWhenWaitExceedsFiveSecondsAndReusesAfterWaitNotTenMinutes() throws Exception {
        // Case A: Auto-fallback ON, Gemini main + spare both return HTTP 503 (30s) -> tries main & spare,
        // then switches immediately (< 2s, 0ms wait) to DeepSeek; after wait time expires (< 10m), Gemini is usable again.
        {
            Translator.resetAllProviderHealth();
            FakeClock clock = new FakeClock();
            File cache = new File(tmp.getRoot(), "wait_switch_gemini.json");
            List<Srt.Cue> cues = makeCues(60); // batch 0-30, batch 30-60
            List<String> calls = new CopyOnWriteArrayList<>();
            List<String> switches = new CopyOnWriteArrayList<>();
            AtomicLong startAt = new AtomicLong(clock.nowMs());
            AtomicLong deepseekFirstAt = new AtomicLong(-1L);

            Translator.Host host = new Translator.Host() {
                @Override public int current() { return 0; }
                @Override public void translated(Map<Integer, String> all) {}
                @Override public void stopped(String why) { fail("Should not stop: " + why); }
                @Override public void switched(String from, String to) { switches.add(from + "->" + to); }
            };

            List<Translator.ProviderTarget> targets = java.util.Arrays.asList(
                    new Translator.ProviderTarget("gemini", "k1", Gemini.MODELS[0], ""),
                    new Translator.ProviderTarget("deepseek", "k2", "deepseek-chat", "")
            );
            Translator tr = new Translator(cache, "gemini", "k1", Gemini.MODELS[0], "", "en", "Movie", cues, host) {
                @Override Map<Integer, String> request(ProviderTarget target, String use, List<String[]> before, int from, List<String> lines, List<String> after, int readTimeoutMs) throws IOException {
                    calls.add(target.providerId + ":" + (Gemini.SPARE.equals(use) ? "spare" : use) + ":" + from);
                    if ("gemini".equals(target.providerId) && from == 0) {
                        // Both main and spare return HTTP 503 with 30s Retry-After
                        throw new Gemini.Failure(503, "UNAVAILABLE", "503", 30);
                    }
                    if ("deepseek".equals(target.providerId)) {
                        deepseekFirstAt.compareAndSet(-1L, clock.nowMs());
                        if (from == 0) {
                            // Batch 0-30 succeeds on DeepSeek; advance 35s (> 30s wait, << 10m!)
                            clock.now.addAndGet(35_000L);
                            return translateAll(from, lines, "DS_");
                        }
                        // On batch 30-60, DeepSeek hits 429 (30s) -> Gemini's 10s/30s wait has ALREADY expired (< 10m!)
                        throw new Gemini.Failure(429, "RATE_LIMIT", "429", 30);
                    }
                    return translateAll(from, lines, "GM_");
                }
            };
            tr.setFallbackTargets(targets);
            tr.setTimeSource(clock);
            tr.setLogger(msg -> {});
            tr.start();
            tr.join(5000);
            assertFalse(tr.isAlive());

            assertEquals("Must switch to DeepSeek immediately (< 2s) once both Gemini models need >5s wait",
                    0L, deepseekFirstAt.get() - startAt.get());
            assertTrue("Must try Gemini main then spare before switching: " + calls,
                    calls.get(0).startsWith("gemini:" + Gemini.MODELS[0])
                            && calls.get(1).startsWith("gemini:spare")
                            && calls.get(2).startsWith("deepseek:"));
            assertTrue("Gemini must be reusable after wait time (< 10m) when DeepSeek later waits: " + calls,
                    calls.stream().anyMatch(c -> c.startsWith("gemini:") && c.endsWith(":30")));
            assertEquals(60, readSavedLines(cache).size());
        }

        // Case B: Auto-fallback OFF -> Part II does NOT apply; stays on Gemini and applies Part I (10s urgent 503 cap)
        {
            Translator.resetAllProviderHealth();
            FakeClock clock = new FakeClock();
            File cache = new File(tmp.getRoot(), "wait_switch_off.json");
            List<String> calls = new CopyOnWriteArrayList<>();
            AtomicInteger attempts = new AtomicInteger();

            Translator.Host host = new Translator.Host() {
                @Override public int current() { return 0; }
                @Override public void translated(Map<Integer, String> all) {}
                @Override public void stopped(String why) { fail("Should not stop: " + why); }
            };

            // Only 1 target (toggle OFF)
            Translator tr = new Translator(cache, "gemini", "k1", Gemini.MODELS[0], "", "en", "Movie", makeCues(20), host) {
                @Override Map<Integer, String> request(ProviderTarget target, String use, List<String[]> before, int from, List<String> lines, List<String> after, int readTimeoutMs) throws IOException {
                    calls.add(target.providerId + ":" + (Gemini.SPARE.equals(use) ? "spare" : "main"));
                    if (attempts.incrementAndGet() <= 2) {
                        throw new Gemini.Failure(503, "UNAVAILABLE", "503", 30);
                    }
                    return translateAll(from, lines, "GM_");
                }
            };
            tr.setFallbackTargets(java.util.Collections.singletonList(
                    new Translator.ProviderTarget("gemini", "k1", Gemini.MODELS[0], "")));
            tr.setTimeSource(clock);
            tr.setLogger(msg -> {});
            tr.start();
            tr.join(5000);
            assertFalse(tr.isAlive());

            assertEquals(java.util.Arrays.asList("gemini:main", "gemini:spare", "gemini:main"), calls);
            assertTrue("Part I urgent 503 10s cap must apply when toggle is OFF: " + clock.waitsMs,
                    clock.waitsMs.contains(10_000L));
            assertEquals(20, readSavedLines(cache).size());
        }
    }

    @Test
    public void allTemporarilyRestrictedProbesFromSelectedAiFirstAndSkipsFatalAis() throws Exception {
        // Case A: Ollama (selected, idx 0) fails x3 -> Gemini (idx 1) fails x3 -> 30s wait ->
        // Ollama recovers first -> probe tries Ollama FIRST (ignoring 10m cooldown) and continues with Ollama!
        {
            Translator.resetAllProviderHealth();
            FakeClock clock = new FakeClock();
            File cache = new File(tmp.getRoot(), "probe_ollama_first.json");
            List<Srt.Cue> cues = makeCues(60); // 0-30, 30-60
            List<String> calls = new CopyOnWriteArrayList<>();
            AtomicInteger ollamaCalls = new AtomicInteger();

            Translator.Host host = new Translator.Host() {
                @Override public int current() { return 0; }
                @Override public void translated(Map<Integer, String> all) {}
                @Override public void stopped(String why) { fail("Should not stop: " + why); }
            };

            List<Translator.ProviderTarget> targets = java.util.Arrays.asList(
                    new Translator.ProviderTarget("custom", "", "qwen2.5", "192.168.1.5:11434/v1"),
                    new Translator.ProviderTarget("gemini", "k2", Gemini.MODELS[0], "")
            );
            Translator tr = new Translator(cache, "custom", "", "qwen2.5", "192.168.1.5:11434/v1", "en", "Movie", cues, host) {
                @Override Map<Integer, String> request(ProviderTarget target, String use, List<String[]> before, int from, List<String> lines, List<String> after, int readTimeoutMs) throws IOException {
                    calls.add(target.providerId + ":" + from);
                    if ("custom".equals(target.providerId)) {
                        // Fail first 3 attempts, then recover before 30s backoff finishes
                        if (ollamaCalls.incrementAndGet() <= 3) {
                            throw new SocketTimeoutException("ollama down");
                        }
                        return translateAll(from, lines, "OL_");
                    }
                    // Gemini stays down
                    throw new Gemini.Failure(503, "UNAVAILABLE", "503", 0);
                }
            };
            tr.setFallbackTargets(targets);
            tr.setTimeSource(clock);
            tr.setLogger(msg -> {});
            tr.start();
            tr.join(5000);
            assertFalse(tr.isAlive());

            // Expected: custom x3 -> gemini x3 -> 30s wait -> probe custom:0 (OK!) -> custom:30 (OK!)
            assertEquals("custom:0", calls.get(6));
            assertEquals("custom:30", calls.get(7));
            assertTrue("Must have waited 30s outage backoff before probe", clock.waitsMs.contains(30_000L));
            assertEquals(60, readSavedLines(cache).size());
        }

        // Case B: Ollama stays down, Gemini (backup, idx 1) recovers first -> probe tries Ollama (fail) then Gemini (OK!)
        {
            Translator.resetAllProviderHealth();
            FakeClock clock = new FakeClock();
            File cache = new File(tmp.getRoot(), "probe_gemini_recovers.json");
            List<Srt.Cue> cues = makeCues(60);
            List<String> calls = new CopyOnWriteArrayList<>();
            AtomicInteger geminiCalls = new AtomicInteger();

            Translator.Host host = new Translator.Host() {
                @Override public int current() { return 0; }
                @Override public void translated(Map<Integer, String> all) {}
                @Override public void stopped(String why) { fail("Should not stop: " + why); }
            };

            List<Translator.ProviderTarget> targets = java.util.Arrays.asList(
                    new Translator.ProviderTarget("custom", "", "qwen2.5", "192.168.1.5:11434/v1"),
                    new Translator.ProviderTarget("gemini", "k2", Gemini.MODELS[0], "")
            );
            Translator tr = new Translator(cache, "custom", "", "qwen2.5", "192.168.1.5:11434/v1", "en", "Movie", cues, host) {
                @Override Map<Integer, String> request(ProviderTarget target, String use, List<String[]> before, int from, List<String> lines, List<String> after, int readTimeoutMs) throws IOException {
                    calls.add(target.providerId + ":" + from);
                    if ("custom".equals(target.providerId)) {
                        throw new SocketTimeoutException("ollama still down");
                    }
                    if (geminiCalls.incrementAndGet() <= 3) {
                        throw new Gemini.Failure(503, "UNAVAILABLE", "503", 0);
                    }
                    return translateAll(from, lines, "GM_");
                }
            };
            tr.setFallbackTargets(targets);
            tr.setTimeSource(clock);
            tr.setLogger(msg -> {});
            tr.start();
            tr.join(5000);
            assertFalse(tr.isAlive());

            // Expected: custom x3 -> gemini x3 -> 30s wait -> probe custom:0 (fail) -> probe gemini:0 (OK!) -> gemini:30 (OK!)
            assertEquals("custom:0", calls.get(6));
            assertEquals("gemini:0", calls.get(7));
            assertEquals("gemini:30", calls.get(8));
            assertEquals(60, readSavedLines(cache).size());
        }

        // Case C: Fatal AI (BAD_KEY) must NEVER participate in recovery probe rounds
        {
            Translator.resetAllProviderHealth();
            FakeClock clock = new FakeClock();
            File cache = new File(tmp.getRoot(), "probe_skip_fatal.json");
            List<String> calls = new CopyOnWriteArrayList<>();
            AtomicInteger openaiCalls = new AtomicInteger();
            AtomicInteger deepseekCalls = new AtomicInteger();

            Translator.Host host = new Translator.Host() {
                @Override public int current() { return 0; }
                @Override public void translated(Map<Integer, String> all) {}
                @Override public void stopped(String why) { fail("Should not stop: " + why); }
            };

            List<Translator.ProviderTarget> targets = java.util.Arrays.asList(
                    new Translator.ProviderTarget("openai", "bad-key", "gpt-4o-mini", ""),
                    new Translator.ProviderTarget("custom", "", "qwen2.5", "192.168.1.5:11434/v1"),
                    new Translator.ProviderTarget("deepseek", "k3", "deepseek-chat", "")
            );
            Translator tr = new Translator(cache, "openai", "bad-key", "gpt-4o-mini", "", "en", "Movie", makeCues(20), host) {
                @Override Map<Integer, String> request(ProviderTarget target, String use, List<String[]> before, int from, List<String> lines, List<String> after, int readTimeoutMs) throws IOException {
                    calls.add(target.providerId);
                    if ("openai".equals(target.providerId)) {
                        openaiCalls.incrementAndGet();
                        throw new Gemini.Failure(401, "UNAUTHENTICATED", "invalid key", 0);
                    }
                    if ("custom".equals(target.providerId)) {
                        throw new SocketTimeoutException("ollama down");
                    }
                    if (deepseekCalls.incrementAndGet() <= 3) {
                        throw new Gemini.Failure(503, "UNAVAILABLE", "503", 0);
                    }
                    return translateAll(from, lines, "DS_");
                }
            };
            tr.setFallbackTargets(targets);
            tr.setTimeSource(clock);
            tr.setLogger(msg -> {});
            tr.start();
            tr.join(5000);
            assertFalse(tr.isAlive());

            assertEquals("Fatal AI (BAD_KEY) must only be called once and excluded from all recovery probes",
                    1, openaiCalls.get());
            assertEquals(20, readSavedLines(cache).size());
        }
    }

    @Test
    public void noRapidPingPongOrRequestStormWhenTwoAisBothNeedLongWait() throws Exception {
        Translator.resetAllProviderHealth();
        FakeClock clock = new FakeClock();
        File cache = new File(tmp.getRoot(), "no_pingpong_wait.json");
        List<String> calls = new CopyOnWriteArrayList<>();
        AtomicInteger totalCalls = new AtomicInteger();

        Translator.Host host = new Translator.Host() {
            @Override public int current() { return 0; }
            @Override public void translated(Map<Integer, String> all) {}
            @Override public void stopped(String why) { fail("Should not stop: " + why); }
        };

        List<Translator.ProviderTarget> targets = java.util.Arrays.asList(
                new Translator.ProviderTarget("openai", "k1", "gpt-4o-mini", ""),
                new Translator.ProviderTarget("deepseek", "k2", "deepseek-chat", "")
        );
        Translator tr = new Translator(cache, "openai", "k1", "gpt-4o-mini", "", "en", "Movie", makeCues(20), host) {
            @Override Map<Integer, String> request(ProviderTarget target, String use, List<String[]> before, int from, List<String> lines, List<String> after, int readTimeoutMs) throws IOException {
                calls.add(target.providerId);
                // Fail first 4 calls with 503 + 30s Retry-After, then succeed
                if (totalCalls.incrementAndGet() <= 4) {
                    throw new Gemini.Failure(503, "UNAVAILABLE", "503", 30);
                }
                return translateAll(from, lines, "OK_");
            }
        };
        tr.setFallbackTargets(targets);
        tr.setTimeSource(clock);
        tr.setLogger(msg -> {});
        tr.start();
        tr.join(5000);
        assertFalse(tr.isAlive());

        // openai fails attempt 1 -> immediately switches to deepseek (no ping-pong back to openai while openai is in wait cooldown!)
        assertEquals("openai", calls.get(0));
        assertEquals("deepseek", calls.get(1));
        assertEquals("Must not ping-pong immediately back to openai while in cooldown: " + calls, "deepseek", calls.get(2));
        assertTrue("Must have waited rather than bursting requests: " + clock.waitsMs, !clock.waitsMs.isEmpty());
        assertEquals(20, readSavedLines(cache).size());
    }

    // --- Exit/replay non-blocking lock, late merge & live handoff, orphan cap, seek-settle & temp 3rd slot ---

    @Test(timeout = 20000)
    public void exitWhileRequestHungAndReplaySameVideoStartsWithinOneSecond() throws Exception {
        File cache = new File(tmp.getRoot(), "replay_nonblock.json");
        List<Srt.Cue> cues = makeCues(150);
        CountDownLatch oldHungStarted = new CountDownLatch(1);
        CountDownLatch releaseOld = new CountDownLatch(1);
        CountDownLatch newReqStarted = new CountDownLatch(1);
        AtomicInteger oldUiAfterEnd = new AtomicInteger();
        AtomicInteger oldStatusAfterEnd = new AtomicInteger();
        AtomicInteger oldStoppedAfterEnd = new AtomicInteger();
        AtomicInteger oldRequestsAfterEnd = new AtomicInteger();
        java.util.concurrent.atomic.AtomicBoolean oldEnded = new java.util.concurrent.atomic.AtomicBoolean(false);

        Translator.Host oldHost = new Translator.Host() {
            @Override public int current() { return 0; }
            @Override public void translated(Map<Integer, String> all) {
                if (oldEnded.get()) oldUiAfterEnd.incrementAndGet();
            }
            @Override public void stopped(String why) {
                if (oldEnded.get()) oldStoppedAfterEnd.incrementAndGet();
            }
            @Override public void status(Translator.StatusEvent event, String providerName) {
                if (oldEnded.get()) oldStatusAfterEnd.incrementAndGet();
            }
        };

        Translator first = new Translator(cache, "openai", "k", "gpt-4o-mini", "", "en", "Movie", cues, oldHost) {
            @Override Map<Integer, String> request(String use, List<String[]> before, int from, List<String> lines, List<String> after, int readTimeoutMs) throws IOException {
                if (oldEnded.get()) oldRequestsAfterEnd.incrementAndGet();
                if (from == 30) {
                    oldHungStarted.countDown();
                    try { releaseOld.await(10, TimeUnit.SECONDS); }
                    catch (InterruptedException ie) { throw new IOException("interrupted", ie); }
                }
                return translateAll(from, lines, "OLD_");
            }
        };
        first.setLogger(msg -> {});

        Translator.Host newHost = new Translator.Host() {
            @Override public int current() { return 90; }
            @Override public void translated(Map<Integer, String> all) {}
            @Override public void stopped(String why) { fail("New translator should not stop: " + why); }
        };

        Translator second = new Translator(cache, "openai", "k", "gpt-4o-mini", "", "en", "Movie", cues, newHost) {
            @Override Map<Integer, String> request(String use, List<String[]> before, int from, List<String> lines, List<String> after, int readTimeoutMs) {
                if (from == 90) newReqStarted.countDown();
                return translateAll(from, lines, "NEW_");
            }
        };
        second.setLogger(msg -> {});

        try {
            first.start();
            assertTrue("Old translator background batch 30..150 should start", oldHungStarted.await(5, TimeUnit.SECONDS));

            // Exit video while 30..150 is still hung
            oldEnded.set(true);
            first.end();

            // Already-translated 0..30 must be flushed to cache immediately on end()
            Map<Integer, String> savedOnExit = readSavedLines(cache);
            assertEquals("Already-translated cues must be flushed immediately on end()", "OLD_0", savedOnExit.get(0));

            // Replay same video immediately at cue 90: must start translating within 1s without waiting for old request
            long t0 = System.currentTimeMillis();
            second.start();
            assertTrue("Replayed video must start translating within 1s while old request is still hung",
                    newReqStarted.await(1200, TimeUnit.MILLISECONDS));
            long elapsed = System.currentTimeMillis() - t0;
            assertTrue("Replayed video should start within ~1s, was " + elapsed + "ms", elapsed <= 1100L);
            assertEquals("Old request must still be blocked when new translator starts", 1L, releaseOld.getCount());
        } finally {
            releaseOld.countDown();
            first.end();
            second.end();
            first.join(5000);
            second.join(5000);
        }

        assertEquals("Ended translator must never update UI", 0, oldUiAfterEnd.get());
        assertEquals("Ended translator must never emit status notices", 0, oldStatusAfterEnd.get());
        assertEquals("Ended translator must never emit stopped notices", 0, oldStoppedAfterEnd.get());
        assertEquals("Ended translator must never send new requests", 0, oldRequestsAfterEnd.get());
    }

    @Test(timeout = 20000)
    public void oldLateResultMergesIntoCacheWithoutOverwritingAndDeliversToNewHost() throws Exception {
        File cache = new File(tmp.getRoot(), "replay_late_merge.json");
        List<Srt.Cue> cues = makeCues(200);
        CountDownLatch oldInFlight = new CountDownLatch(1);
        CountDownLatch releaseOld = new CountDownLatch(1);
        CountDownLatch newBatchDone = new CountDownLatch(1);
        CountDownLatch holdNew = new CountDownLatch(1);
        CountDownLatch newHostReceivedOldCue = new CountDownLatch(1);
        java.util.concurrent.atomic.AtomicReference<Map<Integer, String>> latestNewUi = new java.util.concurrent.atomic.AtomicReference<>(new HashMap<>());

        Translator.Host oldHost = new Translator.Host() {
            @Override public int current() { return 0; }
            @Override public void translated(Map<Integer, String> all) {}
            @Override public void stopped(String why) {}
        };

        Translator first = new Translator(cache, "openai", "k", "gpt-4o-mini", "", "en", "Movie", cues, oldHost) {
            @Override Map<Integer, String> request(String use, List<String[]> before, int from, List<String> lines, List<String> after, int readTimeoutMs) throws IOException {
                if (from == 0) {
                    oldInFlight.countDown();
                    try { releaseOld.await(10, TimeUnit.SECONDS); }
                    catch (InterruptedException ie) { throw new IOException("interrupted", ie); }
                }
                return translateAll(from, lines, "OLD_");
            }
        };
        first.setLogger(msg -> {});

        Translator.Host newHost = new Translator.Host() {
            @Override public int current() { return 20; }
            @Override public void translated(Map<Integer, String> all) {
                latestNewUi.set(new HashMap<>(all));
                if ("OLD_0".equals(all.get(0))) {
                    newHostReceivedOldCue.countDown();
                }
            }
            @Override public void stopped(String why) { fail("New translator should not stop: " + why); }
        };

        Translator second = new Translator(cache, "openai", "k", "gpt-4o-mini", "", "en", "Movie", cues, newHost) {
            @Override Map<Integer, String> request(String use, List<String[]> before, int from, List<String> lines, List<String> after, int readTimeoutMs) throws IOException {
                Map<Integer, String> res = translateAll(from, lines, "NEW_");
                if (from == 20) {
                    return res;
                }
                // Hold the 2nd batch so second stays alive & active while first's late result arrives
                newBatchDone.countDown();
                try { holdNew.await(10, TimeUnit.SECONDS); }
                catch (InterruptedException ie) { throw new IOException("interrupted", ie); }
                return res;
            }
        };
        second.setLogger(msg -> {});

        try {
            first.start();
            assertTrue("Old batch 0..30 should enter flight", oldInFlight.await(5, TimeUnit.SECONDS));
            first.end();

            second.start();
            assertTrue("New translator should finish 20..50 and enter next batch", newBatchDone.await(5, TimeUnit.SECONDS));

            // Now old request 0..30 finally returns (overlaps 20..29 with NEW_20..NEW_29, adds 0..19 OLD_0..OLD_19)
            releaseOld.countDown();
            first.join(5000);

            assertTrue("Active new host UI must directly receive late cues from old request",
                    newHostReceivedOldCue.await(3, TimeUnit.SECONDS));
            Map<Integer, String> uiSnap = latestNewUi.get();
            assertEquals("New UI must receive old cue 0", "OLD_0", uiSnap.get(0));
            assertEquals("Old late result must NOT overwrite new translator's cue 20 in UI", "NEW_20", uiSnap.get(20));

            holdNew.countDown();
            second.join(5000);
        } finally {
            releaseOld.countDown();
            holdNew.countDown();
            first.end();
            second.end();
            first.join(5000);
            second.join(5000);
        }

        Map<Integer, String> saved = readSavedLines(cache);
        assertEquals("Cache must contain old late cue 0", "OLD_0", saved.get(0));
        assertEquals("Cache must keep new translator's cue 20 (never overwritten by old)", "NEW_20", saved.get(20));
        assertEquals(200, saved.size());
    }

    @Test(timeout = 20000)
    public void rapidExitAndReplayFiveTimesCapsOrphansAtTwoAndInterruptsOldest() throws Exception {
        File cache = new File(tmp.getRoot(), "rapid_replay_5x.json");
        List<Srt.Cue> cues = makeCues(100);
        int runs = 5;
        Translator[] translators = new Translator[runs];
        CountDownLatch[] started = new CountDownLatch[runs];
        CountDownLatch[] release = new CountDownLatch[runs];
        boolean[] interrupted = new boolean[runs];

        for (int i = 0; i < runs; i++) {
            final int idx = i;
            started[i] = new CountDownLatch(1);
            release[i] = new CountDownLatch(1);
            Translator.Host h = new Translator.Host() {
                @Override public int current() { return 0; }
                @Override public void translated(Map<Integer, String> all) {}
                @Override public void stopped(String why) {}
            };
            translators[i] = new Translator(cache, "openai", "k", "gpt-4o-mini", "", "en", "Movie", cues, h) {
                @Override Map<Integer, String> request(String use, List<String[]> before, int from, List<String> lines, List<String> after, int readTimeoutMs) throws IOException {
                    started[idx].countDown();
                    try {
                        release[idx].await(15, TimeUnit.SECONDS);
                    } catch (InterruptedException ie) {
                        interrupted[idx] = true;
                        throw new IOException("interrupted", ie);
                    }
                    return translateAll(from, lines, "R" + idx + "_");
                }
            };
            translators[i].setLogger(msg -> {});
        }

        try {
            for (int i = 0; i < runs; i++) {
                translators[i].start();
                assertTrue("Replay #" + i + " should start request within 2s", started[i].await(2, TimeUnit.SECONDS));
                if (i < runs - 1) {
                    translators[i].end();
                }
            }
            // After 4 exits (translators 0..3 ended) and translator 4 active:
            // oldest 2 orphans (0 and 1) must have been interrupted and exited, leaving <= 2 orphans (2 and 3).
            translators[0].join(3000);
            translators[1].join(3000);
            assertTrue("Oldest orphan #0 must be interrupted", interrupted[0]);
            assertTrue("Second oldest orphan #1 must be interrupted", interrupted[1]);
            assertFalse("Orphan #0 thread must have exited", translators[0].isAlive());
            assertFalse("Orphan #1 thread must have exited", translators[1].isAlive());
        } finally {
            for (int i = 0; i < runs; i++) {
                release[i].countDown();
                translators[i].end();
            }
            for (int i = 0; i < runs; i++) {
                translators[i].join(5000);
            }
        }
    }

    @Test(timeout = 20000)
    public void switchToDifferentVideoKeepsOldLateResultIsolatedToOldCache() throws Exception {
        File cacheA = new File(tmp.getRoot(), "video_a.json");
        File cacheB = new File(tmp.getRoot(), "video_b.json");
        List<Srt.Cue> cuesA = makeCues(60);
        List<Srt.Cue> cuesB = makeCues(60);
        CountDownLatch aInFlight = new CountDownLatch(1);
        CountDownLatch releaseA = new CountDownLatch(1);
        CountDownLatch bInFlight = new CountDownLatch(1);
        CountDownLatch holdB = new CountDownLatch(1);
        List<Map<Integer, String>> bUiSnapshots = new CopyOnWriteArrayList<>();

        Translator.Host hostA = new Translator.Host() {
            @Override public int current() { return 0; }
            @Override public void translated(Map<Integer, String> all) {}
            @Override public void stopped(String why) {}
        };
        Translator tA = new Translator(cacheA, "openai", "k", "gpt-4o-mini", "", "en", "VideoA", cuesA, hostA) {
            @Override Map<Integer, String> request(String use, List<String[]> before, int from, List<String> lines, List<String> after, int readTimeoutMs) throws IOException {
                if (from == 0) {
                    aInFlight.countDown();
                    try { releaseA.await(10, TimeUnit.SECONDS); }
                    catch (InterruptedException ie) { throw new IOException("interrupted", ie); }
                }
                return translateAll(from, lines, "VID_A_");
            }
        };
        tA.setLogger(msg -> {});

        Translator.Host hostB = new Translator.Host() {
            @Override public int current() { return 0; }
            @Override public void translated(Map<Integer, String> all) { bUiSnapshots.add(new HashMap<>(all)); }
            @Override public void stopped(String why) { fail("Video B should not stop: " + why); }
        };
        Translator tB = new Translator(cacheB, "openai", "k", "gpt-4o-mini", "", "en", "VideoB", cuesB, hostB) {
            @Override Map<Integer, String> request(String use, List<String[]> before, int from, List<String> lines, List<String> after, int readTimeoutMs) throws IOException {
                if (from == 30) {
                    bInFlight.countDown();
                    try { holdB.await(10, TimeUnit.SECONDS); }
                    catch (InterruptedException ie) { throw new IOException("interrupted", ie); }
                }
                return translateAll(from, lines, "VID_B_");
            }
        };
        tB.setLogger(msg -> {});

        try {
            tA.start();
            assertTrue("Video A request should start", aInFlight.await(5, TimeUnit.SECONDS));
            tA.end();

            tB.start();
            assertTrue("Video B should start without waiting for Video A", bInFlight.await(5, TimeUnit.SECONDS));

            // Video A's late response returns while Video B is active
            releaseA.countDown();
            tA.join(5000);

            holdB.countDown();
            tB.join(5000);
        } finally {
            releaseA.countDown();
            holdB.countDown();
            tA.end();
            tB.end();
            tA.join(5000);
            tB.join(5000);
        }

        Map<Integer, String> savedA = readSavedLines(cacheA);
        Map<Integer, String> savedB = readSavedLines(cacheB);
        assertEquals("Video A late result must be written to Video A cache", "VID_A_0", savedA.get(0));
        assertEquals("Video B cache must only have Video B translations", "VID_B_0", savedB.get(0));
        for (String v : savedB.values()) {
            assertFalse("Video B cache must never be contaminated by Video A: " + v, v.startsWith("VID_A_"));
        }
        for (Map<Integer, String> snap : bUiSnapshots) {
            for (String v : snap.values()) {
                assertFalse("Video B UI must never receive Video A lines: " + v, v.startsWith("VID_A_"));
            }
        }
    }

    @Test(timeout = 20000)
    public void continuousFastForwardForFiveSecondsSendsZeroMidwayAndRequestsAfterSettle() throws Exception {
        FakeClock clock = new FakeClock();
        File cache = new File(tmp.getRoot(), "ff_5s_settle.json");
        List<Srt.Cue> cues = makeCues(1200);
        AtomicInteger cur = new AtomicInteger(0);
        CountDownLatch bgStarted = new CountDownLatch(1);
        CountDownLatch releaseBg = new CountDownLatch(1);
        CountDownLatch settledReqStarted = new CountDownLatch(1);
        List<String> requestedRanges = new CopyOnWriteArrayList<>();

        Translator.Host host = new Translator.Host() {
            @Override public int current() { return cur.get(); }
            @Override public void translated(Map<Integer, String> all) {}
            @Override public void stopped(String why) { fail("Should not stop: " + why); }
        };

        Translator tr = new Translator(cache, "openai", "k", "gpt-4o-mini", "", "en", "Movie", cues, host) {
            @Override Map<Integer, String> request(String use, List<String[]> before, int from, List<String> lines, List<String> after, int readTimeoutMs) throws IOException {
                requestedRanges.add(from + "-" + (from + lines.size()));
                if (from == 30) {
                    bgStarted.countDown();
                    try { releaseBg.await(10, TimeUnit.SECONDS); }
                    catch (InterruptedException ie) { throw new IOException("interrupted", ie); }
                }
                if (from == 1000) {
                    settledReqStarted.countDown();
                }
                return translateAll(from, lines, "T");
            }
        };
        tr.setTimeSource(clock);
        tr.setLogger(msg -> {});

        try {
            tr.poke(0, cues.get(0).start, 1f, true);
            tr.start();
            assertTrue("Background batch 30..150 should start", bgStarted.await(5, TimeUnit.SECONDS));

            // Simulate continuous fast-forward for 5 seconds (10 steps x 500ms, jumping 100 cues each step)
            for (int step = 1; step <= 10; step++) {
                clock.now.addAndGet(500L);
                int targetCue = step * 100; // 100, 200, ..., 1000
                cur.set(targetCue);
                tr.poke(targetCue, cues.get(targetCue).start, 1f, true);
                Thread.sleep(40);
            }

            // During the entire 5 seconds of continuous fast-forward, zero midway requests should have been sent
            for (String range : requestedRanges) {
                assertTrue("Must not send midway requests during continuous fast-forward: " + requestedRanges,
                        range.equals("0-30") || range.equals("30-150"));
            }

            // Stop fast-forwarding at cue 1000 and wait 1s for playback position to settle
            clock.now.addAndGet(Translator.SEEK_SETTLE_MS);
            assertTrue("Current position 1000..1030 must be requested ~1s after settling",
                    settledReqStarted.await(3, TimeUnit.SECONDS));
            assertTrue("Settled range 1000-1030 must be in requested ranges: " + requestedRanges,
                    requestedRanges.contains("1000-1030"));
            for (int mid = 100; mid < 1000; mid += 100) {
                assertFalse("Midway position " + mid + " must never be requested: " + requestedRanges,
                        requestedRanges.contains(mid + "-" + (mid + 30)));
            }
        } finally {
            releaseBg.countDown();
            tr.end();
            tr.join(5000);
        }
    }

    @Test(timeout = 20000)
    public void fastForwardWhileTwoRequestsHungUsesTemporaryThirdSlotAfterSettle() throws Exception {
        FakeClock clock = new FakeClock();
        File cache = new File(tmp.getRoot(), "ff_temp_third_slot.json");
        List<Srt.Cue> cues = makeCues(1200);
        AtomicInteger cur = new AtomicInteger(0);
        CountDownLatch bgStarted = new CountDownLatch(1);
        CountDownLatch releaseBg = new CountDownLatch(1);
        CountDownLatch urgent1Started = new CountDownLatch(1);
        CountDownLatch releaseUrgent1 = new CountDownLatch(1);
        CountDownLatch extraThirdStarted = new CountDownLatch(1);
        CountDownLatch releaseExtra = new CountDownLatch(1);
        AtomicInteger activeConcurrent = new AtomicInteger();
        AtomicInteger maxConcurrent = new AtomicInteger();
        CountDownLatch allThreeKept = new CountDownLatch(1);

        Translator.Host host = new Translator.Host() {
            @Override public int current() { return cur.get(); }
            @Override public void translated(Map<Integer, String> all) {
                if ("T30".equals(all.get(30)) && "T400".equals(all.get(400)) && "T900".equals(all.get(900))) {
                    allThreeKept.countDown();
                }
            }
            @Override public void stopped(String why) { fail("Should not stop: " + why); }
        };

        Translator tr = new Translator(cache, "openai", "k", "gpt-4o-mini", "", "en", "Movie", cues, host) {
            @Override Map<Integer, String> request(String use, List<String[]> before, int from, List<String> lines, List<String> after, int readTimeoutMs) throws IOException {
                int nowActive = activeConcurrent.incrementAndGet();
                maxConcurrent.accumulateAndGet(nowActive, Math::max);
                try {
                    if (from == 30) {
                        bgStarted.countDown();
                        try { releaseBg.await(10, TimeUnit.SECONDS); }
                        catch (InterruptedException ie) { throw new IOException("interrupted", ie); }
                    } else if (from == 400) {
                        urgent1Started.countDown();
                        try { releaseUrgent1.await(10, TimeUnit.SECONDS); }
                        catch (InterruptedException ie) { throw new IOException("interrupted", ie); }
                    } else if (from == 900) {
                        extraThirdStarted.countDown();
                        try { releaseExtra.await(10, TimeUnit.SECONDS); }
                        catch (InterruptedException ie) { throw new IOException("interrupted", ie); }
                    }
                    return translateAll(from, lines, "T");
                } finally {
                    activeConcurrent.decrementAndGet();
                }
            }
        };
        tr.setTimeSource(clock);
        tr.setLogger(msg -> {});

        try {
            tr.poke(0, cues.get(0).start, 1f, true);
            tr.start();
            assertTrue("Background batch 30..150 should start", bgStarted.await(5, TimeUnit.SECONDS));

            // First seek to 400 and settle -> occupies 2nd slot (urgentFlight)
            cur.set(400);
            tr.poke(400, cues.get(400).start, 1f, true);
            clock.now.addAndGet(Translator.SEEK_SETTLE_MS);
            assertTrue("First urgent batch 400..430 should start", urgent1Started.await(3, TimeUnit.SECONDS));
            assertEquals("Two requests should now be active", 2, activeConcurrent.get());

            // Second seek to 900 while both 30..150 and 400..430 are still hung
            cur.set(900);
            tr.poke(900, cues.get(900).start, 1f, true);
            // Before 1s settle: must NOT launch yet
            clock.now.addAndGet(500L);
            Thread.sleep(250);
            assertEquals("Must wait for 1s settle before launching 3rd slot", 1L, extraThirdStarted.getCount());

            // After 1s settle: temporary 3rd slot must launch for 900..930!
            clock.now.addAndGet(500L);
            assertTrue("Temporary 3rd slot for settled current position 900..930 must start",
                    extraThirdStarted.await(3, TimeUnit.SECONDS));
            assertEquals("Peak concurrency should temporarily reach 3", 3, maxConcurrent.get());

            // Release all 3 and wait for all 3 released batches to finish saving before stopping
            releaseExtra.countDown();
            releaseUrgent1.countDown();
            releaseBg.countDown();
            assertTrue("All 3 released batches must complete and be kept before end()",
                    allThreeKept.await(5, TimeUnit.SECONDS));
            tr.end();
            tr.join(5000);
        } finally {
            releaseExtra.countDown();
            releaseUrgent1.countDown();
            releaseBg.countDown();
            tr.end();
            tr.join(5000);
        }

        Map<Integer, String> saved = readSavedLines(cache);
        assertEquals("T30", saved.get(30));
        assertEquals("T400", saved.get(400));
        assertEquals("T900", saved.get(900));
    }

    @Test
    public void orphanCapDisconnectsRealHungHttpConnectionsWithinOneSecond() throws Exception {
        List<java.net.Socket> acceptedSockets = new CopyOnWriteArrayList<>();
        AtomicInteger totalAccepted = new AtomicInteger(0);
        AtomicInteger activeConnections = new AtomicInteger(0);
        List<String> logs = new CopyOnWriteArrayList<>();
        List<String> disallowedNotices = new CopyOnWriteArrayList<>();
        List<String> stoppedReasons = new CopyOnWriteArrayList<>();
        AtomicInteger[] translatingCounts = new AtomicInteger[4];
        for (int i = 0; i < translatingCounts.length; i++) {
            translatingCounts[i] = new AtomicInteger(0);
        }
        List<Translator> translators = new ArrayList<>();

        try (java.net.ServerSocket server = new java.net.ServerSocket(0, 16, java.net.InetAddress.getByName("127.0.0.1"))) {
            int port = server.getLocalPort();
            Thread acceptor = new Thread(() -> {
                while (!server.isClosed()) {
                    try {
                        java.net.Socket sock = server.accept();
                        acceptedSockets.add(sock);
                        totalAccepted.incrementAndGet();
                        activeConnections.incrementAndGet();
                        Thread reader = new Thread(() -> {
                            try {
                                java.io.InputStream in = sock.getInputStream();
                                byte[] buf = new byte[512];
                                // Drain request bytes and hang without ever sending a response until peer disconnects
                                while (in.read(buf) != -1) {
                                    // wait for EOF / disconnect
                                }
                            } catch (IOException ignored) {
                            } finally {
                                activeConnections.decrementAndGet();
                                try { sock.close(); } catch (IOException ignored) {}
                            }
                        }, "test-hung-http-reader");
                        reader.setDaemon(true);
                        reader.start();
                    } catch (IOException ignored) {
                        break;
                    }
                }
            }, "test-hung-http-acceptor");
            acceptor.setDaemon(true);
            acceptor.start();

            // AiClient.resolveCustomEndpointUrl prepends the scheme automatically when omitted
            String customEndpoint = "127.0.0.1:" + port + "/v1/chat/completions|test-model";
            List<Translator.ProviderTarget> configured = java.util.Arrays.asList(
                    new Translator.ProviderTarget("custom", "", "", customEndpoint),
                    new Translator.ProviderTarget("openai", "k-backup", "gpt-4o-mini", "")
            );

            for (int i = 0; i < 4; i++) {
                final int idx = i;
                int expectedAccepted = i + 1;
                File cache = new File(tmp.getRoot(), "real_hung_orphan_" + i + ".json");
                List<Srt.Cue> cues = makeCues(30);
                java.util.concurrent.atomic.AtomicBoolean ended = new java.util.concurrent.atomic.AtomicBoolean(false);
                Translator.Host host = new Translator.Host() {
                    @Override public int current() { return 0; }
                    @Override public void translated(Map<Integer, String> all) {}
                    @Override public void stopped(String why) { stoppedReasons.add(why); }
                    @Override public void status(Translator.StatusEvent event, String providerName) {
                        if (event == Translator.StatusEvent.TRANSLATING && !ended.get()) {
                            translatingCounts[idx].incrementAndGet();
                        } else {
                            disallowedNotices.add(event + ":" + providerName);
                        }
                    }
                    @Override public void switched(String fromProviderName, String toProviderName) {
                        disallowedNotices.add("switch:" + fromProviderName + "->" + toProviderName);
                    }
                };
                Translator tr = new Translator(cache, "custom", "", "", customEndpoint, "en", "Movie", cues, host);
                tr.setFallbackTargets(configured);
                tr.setLogger(logs::add);
                translators.add(tr);
                tr.start();

                long waitDeadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
                while (totalAccepted.get() < expectedAccepted && System.nanoTime() < waitDeadline) {
                    Thread.sleep(20);
                }
                assertTrue("Request #" + expectedAccepted + " must connect to local hung server",
                        totalAccepted.get() >= expectedAccepted);
                // Wait briefly to ensure HTTP request is actively blocked in getResponseCode()
                Thread.sleep(60);
                ended.set(true);
                tr.end();
            }

            // Within 1 second after 4 orphans are left behind, oldest 2 real HTTP connections must be disconnected
            long checkDeadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(1);
            while (activeConnections.get() > Translator.MAX_ORPHAN_REQUESTS && System.nanoTime() < checkDeadline) {
                Thread.sleep(25);
            }
            assertTrue("At most " + Translator.MAX_ORPHAN_REQUESTS + " hung HTTP connections may remain within 1s, but had " + activeConnections.get(),
                    activeConnections.get() <= Translator.MAX_ORPHAN_REQUESTS);
            assertFalse("1st aborted translator thread must exit", waitThreadAlive(translators.get(0), 800));
            assertFalse("2nd aborted translator thread must exit", waitThreadAlive(translators.get(1), 800));

            // Allow at most one initial TRANSLATING event per Translator; aborted requests must NOT emit
            // WAITING_ORIGINAL, SPARE_MODEL, RETRYING, post-end TRANSLATING, switch, or stopped failures
            for (int i = 0; i < translatingCounts.length; i++) {
                assertTrue("Translator #" + i + " may emit at most one initial TRANSLATING notice, got " + translatingCounts[i].get(),
                        translatingCounts[i].get() <= 1);
            }
            assertTrue("Aborted orphan requests must not emit unexpected notices or switch: " + disallowedNotices,
                    disallowedNotices.isEmpty());
            assertTrue("Aborted orphan requests must not report stopped failures: " + stoppedReasons, stoppedReasons.isEmpty());
            for (String line : logs) {
                assertFalse("Aborted orphan request must not log failure/retry: " + line, line.contains("ai err"));
                assertFalse("Aborted orphan request must not trigger AI switch: " + line, line.contains("ai switch"));
            }
        } finally {
            for (java.net.Socket s : acceptedSockets) {
                try { s.close(); } catch (IOException ignored) {}
            }
            for (Translator tr : translators) {
                tr.end();
            }
            for (Translator tr : translators) {
                try { tr.join(1000); } catch (InterruptedException ignored) {}
            }
        }
    }

    private static boolean waitThreadAlive(Thread t, long timeoutMs) throws InterruptedException {
        t.join(timeoutMs);
        return t.isAlive();
    }

    private static boolean waitThreadExit(Thread t, long timeoutMs) throws InterruptedException {
        t.join(timeoutMs);
        return t.isAlive();
    }
}
