package com.suboverlay;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.BitSet;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.locks.ReentrantLock;
import org.json.JSONException;
import org.json.JSONObject;

/**
 * Translates one video's subtitle, a part at a time, starting at what is on screen. Every part is kept as it comes, so
 * nothing is paid for twice. Runs on its own thread until done, until told to stop, or until Gemini says no.
 * Told to stop with a request under way, it still waits for that answer and keeps it: it is paid for either way. The
 * next one for the same file starts only then, and so doesn't ask for the same lines again.
 */
class Translator extends Thread {
    interface Host {
        int current();                                  // the line on screen
        void translated(Map<Integer, String> all);      // a copy; on the translator's thread
        void stopped(String why);
    }

    private static final int MOST_REQUESTS = 60;        // an hour of drama takes about 9: never an endless bill

    private static final class LockEntry {
        final ReentrantLock lock = new ReentrantLock();
        int refs;
    }
    private static final Map<String, LockEntry> BUSY = new HashMap<>();      // by file, ref-counted

    private final File file;
    private final String providerId, key, model, endpoint, to, show; // to: "zh" or "en"
    private final List<Srt.Cue> cues;
    private final Host host;
    private final Map<Integer, String> chinese = new HashMap<>();
    private final BitSet done = new BitSet();           // translated, or given up on
    private final Object pause = new Object();
    private volatile boolean stop;
    private int requests;
    private boolean spent;                              // the chosen model has nothing left for today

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
    }

    /** Not interrupt(): that would break off a request that is already being paid for. */
    void end() {
        stop = true;
        synchronized (pause) { pause.notifyAll(); }
    }

    @Override public void run() {
        load();
        if (!chinese.isEmpty()) host.translated(new HashMap<>(chinese));
        if (key.isEmpty()) return;
        final String lockKey = file.getPath();
        final LockEntry entry;
        synchronized (BUSY) {
            LockEntry existing = BUSY.get(lockKey);
            if (existing == null) {
                existing = new LockEntry();
                BUSY.put(lockKey, existing);
            }
            existing.refs++;
            entry = existing;
        }
        boolean locked = false;
        try {
            while (!entry.lock.tryLock(500, TimeUnit.MILLISECONDS)) if (stop) return;
            locked = true;
            int had = chinese.size();
            load();                                     // what the one before this has added meanwhile
            if (chinese.size() > had) host.translated(new HashMap<>(chinese));
            for (int[] r; !stop && (r = Plan.next(done, cues.size(), host.current())) != null; ) part(r[0], r[1]);
        } catch (InterruptedException ended) {
            // the video changed or stopped
        } catch (Gemini.Failure e) {
            String name = AiConfig.byId(providerId).displayName;
            if (!stop) host.stopped(e.badKey() ? name + " API Key invalid"
                    : "quota_exceeded".equals(e.code) ? name + " daily quota reached"
                    : e.place() ? name + " is not available in this region"
                    : e.http == 402 ? name + " billing required"
                    : e.http == 429 ? name + " rate limit reached"
                    : name + " translation failed (" + (e.http + " " + e.code).trim() + ")");
        } catch (IOException e) {
            String name = AiConfig.byId(providerId).displayName;
            if (!stop) host.stopped("Cannot reach " + name);
        } catch (JSONException e) {
            String name = AiConfig.byId(providerId).displayName;
            if (!stop) host.stopped(name + " translation failed");
        } finally {
            if (locked) entry.lock.unlock();
            synchronized (BUSY) {
                if (--entry.refs <= 0) BUSY.remove(lockKey);
            }
        }
    }

    private void part(int from, int to) throws IOException, JSONException, InterruptedException {
        Map<Integer, String> got = null;
        try { got = ask(from, to); }
        catch (Gemini.Failure e) { if (!e.blocked()) throw e; }
        if (got == null || got.isEmpty()) {             // refused or cut short: halves, down to the one line it is about
            if (to - from == 1) { done.set(from); return; }
            int half = (from + to) / 2;
            part(from, half);
            part(half, to);
            return;
        }
        List<Integer> missing = new ArrayList<>();
        for (int i = from; i < to; i++) if (!got.containsKey(i)) missing.add(i);
        keep(got);
        if (missing.isEmpty()) return;
        for (int[] r : Plan.runs(missing)) {            // once more, then the original stays
            try { got = ask(r[0], r[1]); got.keySet().retainAll(missing); keep(got); }
            catch (Gemini.Failure e) { if (!e.blocked()) throw e; }
        }
        for (int i : missing) done.set(i);
    }

    private Map<Integer, String> ask(int from, int to) throws IOException, JSONException, InterruptedException {
        List<String[]> before = new ArrayList<>();
        for (int i = Math.max(0, from - 12); i < from; i++)
            if (chinese.containsKey(i)) before.add(new String[] {cues.get(i).text, chinese.get(i)});
        boolean isGemini = "gemini".equals(providerId);
        String use = (isGemini && spent) ? Gemini.SPARE : model;
        for (int attempt = 0; ; attempt++) {
            if (stop) throw new InterruptedException();
            if (++requests > MOST_REQUESTS) throw new Gemini.Failure(0, "too many", "", 0);
            int wait;
            try {
                return request(use, before, from, texts(from, to), texts(to, Math.min(cues.size(), to + 5)));
            } catch (Gemini.Failure e) {
                if (isGemini && e.busy() && !use.equals(Gemini.SPARE)) {
                    spent = "quota_exceeded".equals(e.code);
                    use = Gemini.SPARE;                 // at once; the next part tries the chosen one again
                    continue;
                }
                if (!e.busy() || "quota_exceeded".equals(e.code) || attempt >= 4) throw e;
                wait = e.wait > 0 ? Math.min(e.wait, 120) : e.http == 429 ? 30 : 5 << attempt;
            } catch (IOException e) {
                if (attempt >= 4) throw e;
                wait = 5 << attempt;
            }
            rest(wait * 1000L);
        }
    }

    /** Apart, so that a test can answer in the AI's place. */
    Map<Integer, String> request(String use, List<String[]> before, int from, List<String> lines, List<String> after)
            throws IOException, JSONException {
        return AiClient.translate(providerId, key, use, endpoint, to, show, before, from, lines, after);
    }

    void rest(long ms) throws InterruptedException {
        synchronized (pause) { if (!stop) pause.wait(ms); }
    }

    private List<String> texts(int from, int to) {
        List<String> t = new ArrayList<>();
        for (int i = from; i < to; i++) t.add(cues.get(i).text);
        return t;
    }

    private void keep(Map<Integer, String> got) throws IOException, JSONException {
        for (Map.Entry<Integer, String> e : got.entrySet()) chinese.put(e.getKey(), clean(e.getValue()));
        for (int i : got.keySet()) done.set(i);
        JSONObject lines = new JSONObject();
        for (Map.Entry<Integer, String> e : chinese.entrySet()) lines.put(e.getKey().toString(), e.getValue());
        File half = new File(file.getPath() + ".new");
        file.getParentFile().mkdirs();
        Files.write(half.toPath(), new JSONObject().put("count", cues.size()).put("lines", lines).toString().getBytes(StandardCharsets.UTF_8));
        Files.move(half.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING);
        if (!stop) host.translated(new HashMap<>(chinese));
    }

    private String clean(String s) { return ("zh".equals(to) || "zh-TW".equals(to)) ? Traditional.of(s) : s; }

    private void load() {
        if (!file.exists()) return;
        try {
            JSONObject o = new JSONObject(new String(Files.readAllBytes(file.toPath()), StandardCharsets.UTF_8));
            if (o.getInt("count") != cues.size()) return;               // another version of the subtitle
            JSONObject lines = o.getJSONObject("lines");
            for (Iterator<String> k = lines.keys(); k.hasNext(); ) {
                String i = k.next();
                chinese.put(Integer.parseInt(i), clean(lines.getString(i)));
                done.set(Integer.parseInt(i));
            }
        } catch (IOException | JSONException | NumberFormatException e) {
            chinese.clear();
            done.clear();
        }
    }
}
