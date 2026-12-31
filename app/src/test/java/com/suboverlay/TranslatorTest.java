package com.suboverlay;

import static org.junit.Assert.*;

import java.io.File;
import java.io.IOException;
import java.net.SocketTimeoutException;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import org.json.JSONObject;
import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

public class TranslatorTest {
    interface Answer { Map<Integer, String> to(String model, int from, int to) throws IOException; }

    @Rule public final TemporaryFolder dir = new TemporaryFolder();
    private File file;
    private final List<String> asked = Collections.synchronizedList(new ArrayList<>());
    private final List<String> stopped = Collections.synchronizedList(new ArrayList<>());

    @Before public void where() {
        Translator.resetAllProviderHealth();
        file = new File(dir.getRoot(), "zh/a.json");
    }

    /** Lines in English going to English, so that no Android conversion is needed. */
    private Translator translator(int lines, Answer answer) {
        List<Srt.Cue> cues = new ArrayList<>();
        for (int i = 0; i < lines; i++) cues.add(new Srt.Cue(i * 1000L, i * 1000L + 900, "line " + i));
        return new Translator(file, "key", Gemini.MODELS[0], "en", "show", cues, new Translator.Host() {
            @Override public int current() { return 0; }
            @Override public void translated(Map<Integer, String> all) { }
            @Override public void stopped(String why) { stopped.add(why); }
        }) {
            @Override Map<Integer, String> request(String use, List<String[]> before, int from, List<String> l, List<String> after) throws IOException {
                asked.add((use.equals(Gemini.SPARE) ? "spare " : "") + from + "-" + (from + l.size()));
                return answer.to(use, from, from + l.size());
            }
            @Override void rest(long ms) { }
        };
    }

    private static Map<Integer, String> all(int from, int to) {
        Map<Integer, String> m = new HashMap<>();
        for (int i = from; i < to; i++) m.put(i, "t" + i);
        return m;
    }

    private JSONObject saved() throws Exception { return new JSONObject(new String(Files.readAllBytes(file.toPath()), "UTF-8")).getJSONObject("lines"); }

    @Test public void allLinesOnceAndNothingTheSecondTime() throws Exception {
        translator(200, (m, a, b) -> all(a, b)).run();
        assertEquals(List.of("0-30", "30-150", "150-200"), asked);
        assertEquals(200, saved().length());
        translator(200, (m, a, b) -> all(a, b)).run();
        assertEquals(3, asked.size());
    }

    @Test public void onlyTheMissingLinesAreAskedForAgain() throws Exception {
        translator(30, (m, a, b) -> { Map<Integer, String> r = all(a, b); if (b - a == 30) { r.remove(0); r.remove(3); r.remove(29); } return r; }).run();
        assertEquals(List.of("0-30", "0-4", "29-30"), asked);
        assertEquals(30, saved().length());
    }

    @Test public void aRefusedLineIsNarrowedDownAndLeftOut() throws Exception {
        translator(8, (m, a, b) -> { if (a <= 5 && b > 5) throw new Gemini.Failure(400, "safety", "", 0); return all(a, b); }).run();
        assertEquals(7, saved().length());
        assertFalse(saved().has("5"));
        assertTrue(stopped.isEmpty());
    }

    @Test public void theSpareTakesOverWhenTheDayIsUsedUp() throws Exception {
        translator(100, (m, a, b) -> { if (!m.equals(Gemini.SPARE)) throw new Gemini.Failure(429, "quota_exceeded", "", 0); return all(a, b); }).run();
        assertEquals(List.of("0-30", "spare 0-30", "spare 30-100"), asked);
        assertEquals(100, saved().length());
    }

    @Test public void emptyResponseStopsEarly() {
        translator(500, (m, a, b) -> new HashMap<>()).run();
        assertTrue("Expected early stop on repeated empty responses, got " + asked.size(), asked.size() <= 4);
        assertEquals(1, stopped.size());
    }

    @Test public void neverMoreThanSixtyRequests() {
        translator(500, (m, a, b) -> { throw new Gemini.Failure(400, "safety", "", 0); }).run();
        assertEquals(60, asked.size());
        assertEquals(1, stopped.size());
    }

    @Test(timeout = 20000) public void anAnswerUnderWayIsKeptAndNotPaidForTwice() throws Exception {
        CountDownLatch sent = new CountDownLatch(1), answer = new CountDownLatch(1);
        Translator first = translator(150, (m, a, b) -> {
            sent.countDown();
            try { answer.await(); } catch (InterruptedException e) { throw new IOException("broken off", e); }
            return all(a, b);
        });
        first.start();
        assertTrue(sent.await(5, TimeUnit.SECONDS));
        first.end();                                                // a setting changed
        Translator second = translator(150, (m, a, b) -> all(a, b));
        second.start();
        Thread.sleep(300);
        assertEquals(List.of("0-30"), asked);                       // waits for the first one's answer
        answer.countDown();
        first.join();
        second.join();
        assertEquals(List.of("0-30", "30-150"), asked);
        assertEquals(150, saved().length());
        assertTrue(stopped.isEmpty());
    }

    @Test(timeout = 20000) public void oneThatIsWaitingCanBeEnded() throws Exception {
        CountDownLatch sent = new CountDownLatch(1), answer = new CountDownLatch(1);
        Translator first = translator(10, (m, a, b) -> {
            sent.countDown();
            try { answer.await(); } catch (InterruptedException e) { throw new IOException(e); }
            return all(a, b);
        });
        first.start();
        sent.await();
        Translator second = translator(10, (m, a, b) -> all(a, b));
        second.start();
        second.end();
        second.join();
        answer.countDown();
        first.join();
        assertEquals(1, asked.size());
    }

    @Test(timeout = 10000) public void pauseHoldsNextBatchUntilResumed() throws Exception {
        CountDownLatch firstDone = new CountDownLatch(1);
        Translator t = translator(60, (m, a, b) -> {
            Map<Integer, String> res = all(a, b);
            firstDone.countDown();
            return res;
        });
        t.setPaused(true);
        t.start();
        Thread.sleep(150);
        assertTrue(asked.isEmpty());
        t.setPaused(false);
        assertTrue(firstDone.await(3, java.util.concurrent.TimeUnit.SECONDS));
        t.join();
        assertEquals(List.of("0-30", "30-60"), asked);
    }

    @Test(timeout = 10000) public void warmupHoldsSecondBatchUntilEnded() throws Exception {
        CountDownLatch firstDone = new CountDownLatch(1);
        Translator t = translator(60, (m, a, b) -> {
            Map<Integer, String> res = all(a, b);
            firstDone.countDown();
            return res;
        });
        t.setWarmupMs(5000);
        t.start();
        assertTrue(firstDone.await(3, java.util.concurrent.TimeUnit.SECONDS));
        Thread.sleep(200);
        assertEquals(List.of("0-30"), asked);
        t.end();
        t.join();
        assertEquals(List.of("0-30"), asked);
    }

    @Test public void translatingStartNotifiesOncePerLoadWhenNearCurrentUntranslated() {
        List<String> events = Collections.synchronizedList(new ArrayList<>());
        List<Srt.Cue> cues = new ArrayList<>();
        for (int i = 0; i < 200; i++) cues.add(new Srt.Cue(i * 1000L, i * 1000L + 900, "line " + i));
        Translator t = new Translator(file, "key", Gemini.MODELS[0], "en", "show", cues, new Translator.Host() {
            @Override public int current() { return 0; }
            @Override public void translated(Map<Integer, String> all) {}
            @Override public void stopped(String why) { stopped.add(why); }
            @Override public void status(Translator.StatusEvent event, String providerName) {
                events.add(event.name() + ":" + providerName);
            }
        }) {
            @Override Map<Integer, String> request(String use, List<String[]> before, int from, List<String> l, List<String> after) {
                return all(from, from + l.size());
            }
            @Override void rest(long ms) {}
        };
        t.run();
        assertEquals(List.of("TRANSLATING:Gemini"), events);
    }

    @Test public void translatingStartSilentWhenNearCurrentAlreadyCached() throws Exception {
        // Pre-populate cache with cues 0..29 of a 100-cue subtitle
        file.getParentFile().mkdirs();
        JSONObject lines = new JSONObject();
        for (int i = 0; i < 30; i++) lines.put(String.valueOf(i), "cached " + i);
        Files.write(file.toPath(), new JSONObject().put("count", 100).put("lines", lines).toString().getBytes("UTF-8"));

        List<String> events = Collections.synchronizedList(new ArrayList<>());
        List<Srt.Cue> cues = new ArrayList<>();
        for (int i = 0; i < 100; i++) cues.add(new Srt.Cue(i * 1000L, i * 1000L + 900, "line " + i));
        Translator t = new Translator(file, "key", Gemini.MODELS[0], "en", "show", cues, new Translator.Host() {
            @Override public int current() { return 0; }
            @Override public void translated(Map<Integer, String> all) {}
            @Override public void stopped(String why) { stopped.add(why); }
            @Override public void status(Translator.StatusEvent event, String providerName) {
                events.add(event.name() + ":" + providerName);
            }
        }) {
            @Override Map<Integer, String> request(String use, List<String[]> before, int from, List<String> l, List<String> after) {
                return all(from, from + l.size());
            }
            @Override void rest(long ms) {}
        };
        t.run();
        assertTrue("Expected no TRANSLATING event when current position is cached, got " + events, events.isEmpty());
    }

    @Test public void spareModelFallbackNotifiesWhenUserWaitingOnBusyOrTimeout() {
        // 1. HTTP 503 busy while user waits at cue 0 -> SPARE_MODEL emitted
        List<String> busyEvents = Collections.synchronizedList(new ArrayList<>());
        List<Srt.Cue> cues = new ArrayList<>();
        for (int i = 0; i < 40; i++) cues.add(new Srt.Cue(i * 1000L, i * 1000L + 900, "line " + i));
        Translator tBusy = new Translator(file, "key", Gemini.MODELS[0], "en", "show", cues, new Translator.Host() {
            @Override public int current() { return 0; }
            @Override public void translated(Map<Integer, String> all) {}
            @Override public void stopped(String why) { stopped.add(why); }
            @Override public void status(Translator.StatusEvent event, String providerName) {
                busyEvents.add(event.name() + ":" + providerName);
            }
        }) {
            @Override Map<Integer, String> request(String use, List<String[]> before, int from, List<String> l, List<String> after) throws IOException {
                if (!Gemini.SPARE.equals(use)) throw new Gemini.Failure(503, "UNAVAILABLE", "overloaded", 0);
                return all(from, from + l.size());
            }
            @Override void rest(long ms) {}
        };
        tBusy.run();
        assertTrue("Expected SPARE_MODEL on 503 while waiting, got " + busyEvents,
                busyEvents.contains("SPARE_MODEL:Gemini"));

        // 2. SocketTimeoutException while user waits at cue 0 -> SPARE_MODEL emitted
        Translator.resetAllProviderHealth();
        File file2 = new File(dir.getRoot(), "zh/b.json");
        List<String> timeoutEvents = Collections.synchronizedList(new ArrayList<>());
        Translator tTimeout = new Translator(file2, "key", Gemini.MODELS[0], "en", "show", cues, new Translator.Host() {
            @Override public int current() { return 0; }
            @Override public void translated(Map<Integer, String> all) {}
            @Override public void stopped(String why) { stopped.add(why); }
            @Override public void status(Translator.StatusEvent event, String providerName) {
                timeoutEvents.add(event.name() + ":" + providerName);
            }
        }) {
            @Override Map<Integer, String> request(String use, List<String[]> before, int from, List<String> l, List<String> after) throws IOException {
                if (!Gemini.SPARE.equals(use)) throw new SocketTimeoutException("read timed out");
                return all(from, from + l.size());
            }
            @Override void rest(long ms) {}
        };
        tTimeout.run();
        assertTrue("Expected SPARE_MODEL on timeout while waiting, got " + timeoutEvents,
                timeoutEvents.contains("SPARE_MODEL:Gemini"));
    }

    @Test public void spareModelFallbackDoesNotNotifyWhenTranslationAheadOfPlayback() {
        List<String> events = Collections.synchronizedList(new ArrayList<>());
        List<Srt.Cue> cues = new ArrayList<>();
        for (int i = 0; i < 100; i++) cues.add(new Srt.Cue(i * 1000L, i * 1000L + 900, "line " + i));
        AtomicInteger calls = new AtomicInteger();
        Translator t = new Translator(file, "key", Gemini.MODELS[0], "en", "show", cues, new Translator.Host() {
            @Override public int current() { return 0; }
            @Override public void translated(Map<Integer, String> all) {}
            @Override public void stopped(String why) { stopped.add(why); }
            @Override public void status(Translator.StatusEvent event, String providerName) {
                events.add(event.name() + ":" + providerName);
            }
        }) {
            @Override Map<Integer, String> request(String use, List<String[]> before, int from, List<String> l, List<String> after) throws IOException {
                // First batch (0..30) succeeds on main model so cue 0 is already translated;
                // second batch (30..100) fails on main model and falls back to spare while translation is ahead.
                if (calls.incrementAndGet() == 2 && !Gemini.SPARE.equals(use)) {
                    throw new Gemini.Failure(503, "UNAVAILABLE", "overloaded", 0);
                }
                return all(from, from + l.size());
            }
            @Override void rest(long ms) {}
        };
        t.run();
        assertFalse("SPARE_MODEL must not notify when translation is ahead of playback: " + events,
                events.contains("SPARE_MODEL:Gemini"));
    }

    @Test public void spareModelFallbackNotifiesOnceOnDailyQuotaWhenUserWaiting() throws Exception {
        List<String> events = Collections.synchronizedList(new ArrayList<>());
        List<Srt.Cue> cues = new ArrayList<>();
        for (int i = 0; i < 100; i++) cues.add(new Srt.Cue(i * 1000L, i * 1000L + 900, "line " + i));
        Translator t = new Translator(file, "key", Gemini.MODELS[0], "en", "show", cues, new Translator.Host() {
            @Override public int current() { return 0; }
            @Override public void translated(Map<Integer, String> all) {}
            @Override public void stopped(String why) { stopped.add(why); }
            @Override public void status(Translator.StatusEvent event, String providerName) {
                events.add(event.name() + ":" + providerName);
            }
        }) {
            @Override Map<Integer, String> request(String use, List<String[]> before, int from, List<String> l, List<String> after) throws IOException {
                asked.add((use.equals(Gemini.SPARE) ? "spare " : "") + from + "-" + (from + l.size()));
                if (!Gemini.SPARE.equals(use)) {
                    throw new Gemini.Failure(429, "too_many_requests", "GenerateRequestsPerDayPerProjectPerModel exceeded per day", 0);
                }
                return all(from, from + l.size());
            }
            @Override void rest(long ms) {}
        };
        t.run();
        assertEquals(List.of("0-30", "spare 0-30", "spare 30-100"), asked);
        assertEquals(100, saved().length());
        assertTrue(stopped.isEmpty());
        assertEquals("Expected exactly one SPARE_MODEL event on daily quota while waiting, got " + events,
                1, events.stream().filter(e -> e.equals("SPARE_MODEL:Gemini")).count());
    }

    @Test public void spareModelFallbackDoesNotNotifyOnDailyQuotaWhenTranslationAhead() throws Exception {
        List<String> events = Collections.synchronizedList(new ArrayList<>());
        List<Srt.Cue> cues = new ArrayList<>();
        for (int i = 0; i < 100; i++) cues.add(new Srt.Cue(i * 1000L, i * 1000L + 900, "line " + i));
        AtomicInteger calls = new AtomicInteger();
        Translator t = new Translator(file, "key", Gemini.MODELS[0], "en", "show", cues, new Translator.Host() {
            @Override public int current() { return 0; }
            @Override public void translated(Map<Integer, String> all) {}
            @Override public void stopped(String why) { stopped.add(why); }
            @Override public void status(Translator.StatusEvent event, String providerName) {
                events.add(event.name() + ":" + providerName);
            }
        }) {
            @Override Map<Integer, String> request(String use, List<String[]> before, int from, List<String> l, List<String> after) throws IOException {
                if (calls.incrementAndGet() == 2 && !Gemini.SPARE.equals(use)) {
                    throw new Gemini.Failure(429, "too_many_requests", "GenerateRequestsPerDayPerProjectPerModel exceeded per day", 0);
                }
                return all(from, from + l.size());
            }
            @Override void rest(long ms) {}
        };
        t.run();
        assertEquals(100, saved().length());
        assertTrue(stopped.isEmpty());
        assertFalse("SPARE_MODEL must not notify on daily quota when translation is ahead of playback: " + events,
                events.contains("SPARE_MODEL:Gemini"));
    }

    @Test(timeout = 10000) public void waitingOver5SecondsEmitsWaitingOriginalEvent() throws Exception {
        AtomicLong fakeNow = new AtomicLong(1_000L);
        CountDownLatch reqStarted = new CountDownLatch(1);
        CountDownLatch releaseReq = new CountDownLatch(1);
        CountDownLatch gotWaitingOriginal = new CountDownLatch(1);
        List<String> events = Collections.synchronizedList(new ArrayList<>());

        List<Srt.Cue> cues = new ArrayList<>();
        for (int i = 0; i < 30; i++) cues.add(new Srt.Cue(i * 1000L, i * 1000L + 900, "line " + i));
        Translator t = new Translator(file, "key", Gemini.MODELS[0], "en", "show", cues, new Translator.Host() {
            @Override public int current() { return 0; }
            @Override public void translated(Map<Integer, String> all) {}
            @Override public void stopped(String why) { stopped.add(why); }
            @Override public void status(Translator.StatusEvent event, String providerName) {
                events.add(event.name() + ":" + providerName);
                if (event == Translator.StatusEvent.WAITING_ORIGINAL) {
                    gotWaitingOriginal.countDown();
                }
            }
        }) {
            @Override Map<Integer, String> request(String use, List<String[]> before, int from, List<String> l, List<String> after) throws IOException {
                reqStarted.countDown();
                try { releaseReq.await(5, TimeUnit.SECONDS); } catch (InterruptedException e) { throw new IOException(e); }
                return all(from, from + l.size());
            }
            @Override void rest(long ms) {}
        };
        t.setTimeSource(new Translator.TimeSource() {
            @Override public long nowMs() { return fakeNow.get(); }
            @Override public void waitOn(Object monitor, long ms) throws InterruptedException {
                monitor.wait(Math.min(ms, 20));
            }
        });
        t.start();
        assertTrue(reqStarted.await(5, TimeUnit.SECONDS));
        // Give urgent watcher a moment to record waitingSinceMs at fakeNow=1000
        Thread.sleep(300);
        fakeNow.addAndGet(Translator.URGENT_WAIT_NOTICE_MS + 500L);
        t.poke(0);
        assertTrue("Expected WAITING_ORIGINAL after >5s wait, events=" + events,
                gotWaitingOriginal.await(5, TimeUnit.SECONDS));
        releaseReq.countDown();
        t.join(5000);
        assertEquals(1, events.stream().filter(e -> e.startsWith("TRANSLATING:")).count());
        assertEquals(1, events.stream().filter(e -> e.startsWith("WAITING_ORIGINAL:")).count());
    }
}
