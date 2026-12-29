package com.suboverlay;

import static org.junit.Assert.*;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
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

    @Before public void where() { file = new File(dir.getRoot(), "zh/a.json"); }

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

    @Test public void neverMoreThanSixtyRequests() {
        translator(500, (m, a, b) -> new HashMap<>()).run();       // always cut off: halves and halves again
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
}
