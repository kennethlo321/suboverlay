package com.suboverlay;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.PixelFormat;
import android.media.MediaMetadata;
import android.media.session.MediaController;
import android.media.session.MediaSessionManager;
import android.media.session.PlaybackState;
import android.os.Handler;
import android.os.Looper;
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
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Draws the subtitle over the Emby app, in time with it. Android only lets a notification listener read what another
 * app is playing, which is the one reason this is one: it never looks at a notification.
 */
public class CaptionService extends NotificationListenerService implements SharedPreferences.OnSharedPreferenceChangeListener {

    private static final String TAG = "SubOverlay";
    private static final int TRIES = 6;                 // the server hears about a new video a few seconds late

    private final Handler main = new Handler(Looper.getMainLooper());
    private ExecutorService worker;
    private SharedPreferences prefs;
    private MediaSessionManager sessions;
    private MediaController player;
    private String activePkg;                           // package name of the active signed-in media player
    private CaptionView view;
    private CaptionView subView;                        // independent secondary overlay when sub_pos is top/bottom
    private String video;                               // what is playing, as the player describes it
    private List<Srt.Cue> cues;                         // the original, which the translations follow
    private final Layer[] layers = new Layer[2];        // what is shown: a main line, and maybe a second language
    private final List<Translator> translators = new ArrayList<>();
    private volatile int current;                       // the line on screen, for the translator
    private String notice;                              // a short message in place of the subtitle
    private boolean kept;
    private Front front;
    private final Clock clock = new Clock();
    private int load;                                   // goes up with every new video: older answers are dropped

    private static final class Layer {
        volatile List<Srt.Cue> cues;
        final boolean translated;                       // lines that are not there yet are empty
        Layer(List<Srt.Cue> cues, boolean translated) { this.cues = cues; this.translated = translated; }
    }

    private final MediaSessionManager.OnActiveSessionsChangedListener changed = this::pick;
    private final Runnable tick = this::show;
    private final Runnable watch = this::check;
    private final Runnable noticeOver = () -> { notice = null; show(); };
    private final MediaController.Callback callback = new MediaController.Callback() {
        @Override public void onPlaybackStateChanged(PlaybackState s) { check(); }
        @Override public void onMetadataChanged(MediaMetadata m) { check(); }
        @Override public void onSessionDestroyed() { resyncSessions(); }
    };

    private static volatile CaptionService running;

    @Override public void onListenerConnected() {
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
            prefs.registerOnSharedPreferenceChangeListener(this);
            worker = Executors.newSingleThreadExecutor();
            front = new Front(this);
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
        if (prefs != null) {
            try { prefs.unregisterOnSharedPreferenceChangeListener(this); } catch (RuntimeException ignored) {}
        }
        if (player != null) {
            try { player.unregisterCallback(callback); } catch (RuntimeException ignored) {}
            player = null;
        }
        activePkg = null;
        forget();
        keep(false);
        if (worker != null) {
            worker.shutdownNow();
            worker = null;
        }
    }

    @Override public void onSharedPreferenceChanged(SharedPreferences p, String key) {
        if ("on".equals(key) && !p.getBoolean("on", true)) {
            hardStop();
            return;
        }
        if (!p.getBoolean("on", true)) return;
        if (key != null && (key.matches("on|token|show|key|model|pick|online|online_pick|autosync|src_mode|ai_provider|main_lang|sub_lang")
                || key.startsWith("platform_token_") || key.startsWith("ai_key_") || key.startsWith("ai_model_") || key.startsWith("ai_endpoint_"))) {
            forget();
            if (sessions != null) resyncSessions();
            else check();
        }
        if (key != null && key.matches("size|place|main_size|sub_size|main_pos|sub_pos")) hide(); // drawn anew when next needed
    }

    private static int sessionPriority(MediaController c) {
        PlaybackState s = c.getPlaybackState();
        if (s == null) return 0;
        int st = s.getState();
        if (st == PlaybackState.STATE_PLAYING) return 3;
        if (st == PlaybackState.STATE_BUFFERING || st == PlaybackState.STATE_FAST_FORWARDING || st == PlaybackState.STATE_REWINDING) return 2;
        if (st == PlaybackState.STATE_PAUSED) return 1;
        return 0;
    }

    private void pick(List<MediaController> active) {
        if (prefs == null || !prefs.getBoolean("on", true)) { hardStop(); return; }
        MediaController found = null;
        int bestPri = -1;
        if (active != null) {
            for (MediaController c : active) {
                if (MediaClient.forPackage(prefs, c.getPackageName()) != null) {
                    int pri = sessionPriority(c);
                    if (found == null || pri > bestPri) {
                        found = c;
                        bestPri = pri;
                    }
                }
            }
        }
        if (player != null && found != null && player.getSessionToken().equals(found.getSessionToken())) {
            check();
            return;
        }
        if (player != null) player.unregisterCallback(callback);
        player = found;
        activePkg = found == null ? null : found.getPackageName();
        if (player != null) player.registerCallback(callback, main);
        check();
    }

    /** A new video, a stop, or just a new position. */
    private void check() {
        if (prefs == null || !prefs.getBoolean("on", true)) { hardStop(); return; }
        PlaybackState s = player == null ? null : player.getPlaybackState();
        MediaMetadata m = player == null ? null : player.getMetadata();
        boolean activeState = s != null && s.getState() != PlaybackState.STATE_STOPPED
                && s.getState() != PlaybackState.STATE_NONE && s.getState() != PlaybackState.STATE_ERROR;
        boolean supported = activePkg != null && MediaClient.forPackage(prefs, activePkg) != null;

        // Player just started playing/buffering before metadata is populated: wait briefly instead of giving up
        if (activeState && supported && m == null) {
            keep(true);
            main.removeCallbacks(watch);
            main.postDelayed(watch, 1500);
            return;
        }

        boolean up = activeState && m != null && supported;
        keep(up);
        if (!up) { forget(); return; }
        String title = describe(m);
        boolean seen = front.is(activePkg);
        if (seen && !title.equals(video)) {
            forget();
            video = title;
            if (!title.replace("|", "").isEmpty()) find(activePkg, title, m.getLong(MediaMetadata.METADATA_KEY_DURATION), load, 1, 0);
        }
        main.removeCallbacks(watch);
        main.postDelayed(watch, 1000);          // Android has no event for "another app came up": look once a second while playing
        if (seen) show();
        else { main.removeCallbacks(tick); hide(); }
    }

    /**
     * A TV short of memory stops a plain listener after a few seconds (seen on a Fire TV with 1.8 GB), and brings it
     * back 16 s later. In the foreground it is left alone, so it is there for as long as a video is up.
     */
    private void keep(boolean up) {
        if (up == kept) return;
        kept = up;
        if (!up) { stopForeground(true); return; }
        NotificationManager n = getSystemService(NotificationManager.class);
        if (n == null) return;
        n.createNotificationChannel(new NotificationChannel("on", "Captions", NotificationManager.IMPORTANCE_MIN));
        try {
            startForeground(1, new Notification.Builder(this, "on").setSmallIcon(R.drawable.icon)
                    .setContentTitle("SubOverlay").setContentText("Subtitles active").build());
        } catch (RuntimeException e) {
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

    private void forget() {
        load++;
        clock.reset();
        video = null;
        cues = null;
        layers[0] = layers[1] = null;
        current = 0;
        for (Translator t : translators) t.end();
        translators.clear();
        notice = null;
        main.removeCallbacksAndMessages(null);
        hide();
    }

    private void find(String pkg, String title, long duration, int mine, int attempt, int offline) {
        if (worker == null || worker.isShutdown()) return;
        MediaClient client = MediaClient.forPackage(prefs, pkg);
        if (client == null) return;
        worker.execute(() -> {
            try {
                // The same video as last time (this service was restarted, or it was paused for long): all known already
                Info info = Info.read(prefs);
                boolean known = info != null && info.title.equals(title);
                if (!known) {
                    Emby.Playing p = client.playing(title, duration, attempt == TRIES);
                    if (p == null && attempt > 1) p = client.recent(title, duration);
                    if (p == null) {
                        if (attempt < TRIES) again(pkg, title, duration, mine, attempt + 1, 0);
                        else post(mine, () -> say("找不到影片資料"));
                        return;
                    }
                    if (p.music) return;
                    info = client.info(p);
                    info.title = title;
                    info.save(prefs);
                }
                prepare(client, info, mine);
                if (known) choiceInPlayer(client, info, duration, mine);
            } catch (Exception e) {
                // No way to the server at all: right after the TV starts, the network may still be coming up
                // or it broke off half way
                boolean away = e instanceof SocketException || e instanceof UnknownHostException;
                if (e instanceof IOException && !(e instanceof Emby.Failure) && offline < (away ? 20 : 3)) {
                    again(pkg, title, duration, mine, attempt, offline + 1);
                    return;
                }
                int code = e instanceof Emby.Failure ? ((Emby.Failure) e).code : 0;
                Log.w(TAG, "No subtitle: " + e.getClass().getSimpleName() + " " + code);   // never the address
                post(mine, () -> say(code == 401 ? "登入已失效，請重新登入" : "取得字幕失敗" + (code > 0 ? "（" + code + "）" : "")));
            }
        });
    }

    /** Another subtitle or version may have been picked in the player app since. No answer changes nothing. */
    private void choiceInPlayer(MediaClient client, Info info, long duration, int mine) {
        try {
            Emby.Playing p = client.playing(info.title, duration, false);
            if (p == null || p.music) return;
            boolean another = !p.itemId.equals(info.itemId)
                    || (p.sourceId != null && !p.sourceId.isEmpty() && !p.sourceId.equals(info.sourceId));
            if (!another && p.subtitle == info.picked) return;
            Info now = another ? client.info(p) : info;
            now.title = info.title;
            now.picked = p.subtitle;
            now.save(prefs);
            post(mine, () -> { forget(); check(); });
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
    private static String langFamily(String code) {
        if (code == null || code.isEmpty() || "off".equals(code) || "src".equals(code)) return code == null ? "" : code;
        if (code.startsWith("zh")) return "zh";
        if (code.startsWith("pt")) return "pt";
        return Pick.lang(code);
    }

    private static boolean isTradZh(String code) {
        return "zh-TW".equals(code) || "zh".equals(code);
    }

    private static Emby.Subtitle trackForLang(List<Emby.Subtitle> tracks, String langCode, Pick pick) {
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
        return fallback;
    }

    private void prepare(MediaClient client, Info info, int mine) throws Exception {
        String mainLang = prefs.getString("main_lang", "zh-TW");
        String subLang = prefs.getString("sub_lang", "off");
        String mainFam = langFamily(mainLang);
        boolean autoSync = prefs.getBoolean("autosync", true);
        List<Emby.Subtitle> tracks = new ArrayList<>(info.tracks);
        OnlineSubtitles.Result manual = info.onlinePick(prefs);
        if (manual != null) {
            Pick basePick = Pick.choose(tracks, info.audio, null);
            Emby.Subtitle refTrack = autoSync ? referenceTrack(info, basePick, subLang) : null;
            if (arrangeOnline(client, info, refTrack, java.util.Collections.singletonList(manual), false, mine)) return;
            post(mine, () -> say("Online subtitle download failed"));
            return;
        }
        String srcMode = prefs.getString("src_mode", "auto");
        boolean online = prefs.getBoolean("online", true);
        boolean onlineBeforeAi = !"ai_first".equals(srcMode);
        boolean forceOnlineFirst = "online_first".equals(srcMode);
        Emby.Failure last = null;
        while (true) {
            Emby.Subtitle wanted = info.wanted(prefs);
            Pick pick = Pick.choose(tracks, info.audio, tracks.contains(wanted) ? wanted : null);
            if (pick.other == null) pick.other = pick.chinese;
            boolean bilingual = !"off".equals(subLang);
            boolean hasKey = AiConfig.hasKey(prefs, AiConfig.active(prefs).id);
            Emby.Subtitle refTrack = autoSync ? referenceTrack(info, pick, subLang) : null;
            Emby.Subtitle mainTrack = trackForLang(tracks, mainLang, pick);
            boolean tryOnline = !"src".equals(mainLang) && (!bilingual || !hasKey || refTrack != null);
            boolean requireSync = bilingual && hasKey;
            if (online && onlineBeforeAi && (forceOnlineFirst || mainTrack == null) && tryOnline && info.own(prefs) == null) {
                post(mine, () -> say("Searching online subtitles…"));
                List<OnlineSubtitles.Result> found = OnlineSubtitles.search(info, mainLang, false);
                List<OnlineSubtitles.Result> matched = new ArrayList<>();
                for (OnlineSubtitles.Result r : found) if (mainFam.equals(r.lang)) matched.add(r);
                if (!matched.isEmpty() && arrangeOnline(client, info, refTrack, matched, requireSync, mine)) return;
            }
            if (pick.other == null) {
                if (online) {
                    post(mine, () -> say("Searching online subtitles…"));
                    List<OnlineSubtitles.Result> found = OnlineSubtitles.search(info, mainLang, false);
                    if (!found.isEmpty() && arrangeOnline(client, info, null, found, false, mine)) return;
                }
                if (last != null) throw last;
                post(mine, () -> say("No text subtitles found"));
                return;
            }
            try { arrange(client, info, tracks, pick, mine); return; }
            catch (Refused r) { tracks.remove(r.track); last = r.why; }
        }
    }

    /** Picks a non-forced platform text track to serve as the FFsubsync timing reference. */
    private static Emby.Subtitle referenceTrack(Info info, Pick pick, String subLang) {
        if ("en".equals(subLang) && pick.english != null && !pick.english.forced) return pick.english;
        if (pick.other != null && !pick.other.forced) return pick.other;
        for (Emby.Subtitle t : info.tracks) if (t.text && !t.forced) return t;
        return null;
    }

    /** Tries up to three online candidates until one downloads, parses, and (when available) syncs cleanly. */
    private boolean arrangeOnline(MediaClient client, Info info, Emby.Subtitle refTrack,
            List<OnlineSubtitles.Result> candidates, boolean requireSync, int mine) throws Exception {
        List<Srt.Cue> refCues = null;
        if (refTrack != null) {
            try { refCues = get(client, info, refTrack, mine); }
            catch (Exception ignored) { refCues = null; }
        }
        if (requireSync && (refCues == null || refCues.size() < 8)) return false;
        int tried = 0;
        for (OnlineSubtitles.Result r : candidates) {
            if (tried++ >= 3) break;
            List<Srt.Cue> loaded = getOnline(info, r, mine);
            if (loaded == null || loaded.isEmpty()) continue;
            boolean synced = false;
            if (refCues != null && refCues.size() >= 8) {
                post(mine, () -> say("正在對齊字幕時間軸…"));
                SubtitleSync.Result sync = SubtitleSync.align(refCues, loaded);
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
            if (requireSync && !synced) continue;
            final List<Srt.Cue> ready = loaded;
            String mainLang = prefs.getString("main_lang", "zh-TW");
            String subLang = prefs.getString("sub_lang", "off");
            String mainFam = langFamily(mainLang);
            String subFam = langFamily(subLang);
            String onlineFam = "zh".equals(r.lang) || Plan.chinese(ready) ? "zh" : r.lang;
            String refFam = synced && refCues != null && refTrack != null ? Pick.lang(refTrack.language) : "";

            List<Srt.Cue> blank = new ArrayList<>();
            for (Srt.Cue c : ready) blank.add(new Srt.Cue(c.start, c.end, ""));

            List<Srt.Cue> mainReady = null;
            if ("src".equals(mainLang)) mainReady = ready;
            else if (mainFam.equals(onlineFam)) mainReady = isTradZh(mainLang) ? Traditional.all(ready) : ready;
            else if (!refFam.isEmpty() && mainFam.equals(refFam)) mainReady = isTradZh(mainLang) ? Traditional.all(refCues) : refCues;
            boolean needMainAi = mainReady == null;
            Layer a = new Layer(needMainAi ? blank : mainReady, needMainAi);

            Layer b = null;
            boolean needSubAi = false;
            if (!"off".equals(subLang)) {
                List<Srt.Cue> subReady = null;
                if ("src".equals(subLang)) {
                    if (synced && refCues != null && mainFam.equals(onlineFam)) subReady = refCues;
                    else if (!mainFam.equals(onlineFam)) subReady = ready;
                } else if (subFam.equals(onlineFam)) {
                    subReady = isTradZh(subLang) ? Traditional.all(ready) : ready;
                } else if (!refFam.isEmpty() && subFam.equals(refFam)) {
                    subReady = isTradZh(subLang) ? Traditional.all(refCues) : refCues;
                }
                if (subReady != null) {
                    b = new Layer(subReady, false);
                } else if (!"src".equals(subLang)) {
                    needSubAi = true;
                    b = new Layer(blank, true);
                }
            }
            final Layer topLayer = a, subLayer = b;
            final boolean translateMain = needMainAi, translateSub = needSubAi;
            File cached = onlineFile(info, r);
            String name = cached.getName();
            if (cached.exists()) cached.setLastModified(System.currentTimeMillis());
            post(mine, () -> {
                cues = ready;
                layers[0] = topLayer;
                layers[1] = subLayer;
                notice = null;
                show();
                if (translateMain) translate(mainLang, name, info, ready, topLayer, mine);
                if (translateSub && subLayer != null) translate(subLang, name, info, ready, subLayer, mine);
            });
            return true;
        }
        return false;
    }

    private File onlineFile(Info info, OnlineSubtitles.Result r) {
        String key = ("online_" + info.itemId + "_" + r.provider + "_" + r.id).replaceAll("[^A-Za-z0-9_-]", "");
        return new File(getCacheDir(), key + ".srt");
    }

    private List<Srt.Cue> getOnline(Info info, OnlineSubtitles.Result r, int mine) {
        File kept = onlineFile(info, r);
        try {
            if (kept.exists()) {
                List<Srt.Cue> before = Srt.parse(new String(Files.readAllBytes(kept.toPath()), StandardCharsets.UTF_8));
                if (!before.isEmpty()) return before;
            }
            post(mine, () -> say("正在下載線上字幕…"));
            String text = OnlineSubtitles.download(r);
            List<Srt.Cue> read = Srt.parse(text);
            if (read.isEmpty()) return null;
            File half = new File(kept.getPath() + ".new");
            Files.write(half.toPath(), text.getBytes(StandardCharsets.UTF_8));
            Files.move(half.toPath(), kept.toPath(), StandardCopyOption.REPLACE_EXISTING);
            return read;
        } catch (Exception e) {
            Log.w(TAG, "Online subtitle failed: " + e.getClass().getSimpleName());
            return null;
        }
    }

    /** Gets the subtitles this way of showing needs, and has the rest translated. */
    private void arrange(MediaClient client, Info info, List<Emby.Subtitle> tracks, Pick pick, int mine) throws Exception {
        String mainLang = prefs.getString("main_lang", "zh-TW");
        String subLang = prefs.getString("sub_lang", "off");
        Emby.Subtitle mainTrack = trackForLang(tracks, mainLang, pick);
        Emby.Subtitle subTrack = trackForLang(tracks, subLang, pick);

        List<Srt.Cue> mainReady = null;
        if (mainTrack != null) {
            List<Srt.Cue> got = get(client, info, mainTrack, mine);
            mainReady = isTradZh(mainLang) ? Traditional.all(got) : got;
        }
        List<Srt.Cue> subReady = null;
        if (subTrack != null) {
            List<Srt.Cue> got = (subTrack == mainTrack && mainReady != null) ? mainReady : get(client, info, subTrack, mine);
            subReady = isTradZh(subLang) ? Traditional.all(got) : got;
        }

        boolean needOriginal = "src".equals(mainLang) || "src".equals(subLang)
                || mainReady == null || (!"off".equals(subLang) && subReady == null);
        List<Srt.Cue> original = needOriginal || (mainReady == null && subReady == null)
                ? get(client, info, pick.other, mine)
                : (mainReady != null ? mainReady : subReady);

        if ("src".equals(mainLang)) mainReady = original;
        else if (mainReady == null && "zh".equals(langFamily(mainLang)) && Plan.chinese(original)) {
            mainReady = isTradZh(mainLang) ? Traditional.all(original) : original;
        }
        if ("src".equals(subLang) && pick.other != mainTrack && !("zh".equals(langFamily(mainLang)) && Plan.chinese(original))) {
            subReady = original;
        } else if (subReady == null && "zh".equals(langFamily(subLang)) && Plan.chinese(original)) {
            subReady = isTradZh(subLang) ? Traditional.all(original) : original;
        }

        boolean needMainAi = mainReady == null;
        boolean needSubAi = !"off".equals(subLang) && !"src".equals(subLang) && subReady == null;

        List<Srt.Cue> blank = new ArrayList<>();
        for (Srt.Cue c : original) blank.add(new Srt.Cue(c.start, c.end, ""));
        Layer top = new Layer(needMainAi ? blank : mainReady, needMainAi);
        Layer under = null;
        if (subReady != null) under = new Layer(subReady, false);
        else if (needSubAi) under = new Layer(blank, true);
        if (under != null && !under.translated && !top.translated) {
            under.cues = Timeline.snap(under.cues, top.cues, 400);
        }

        final Layer a = top, b = under;
        String name = file(info, pick.other).getName();
        long nowMs = System.currentTimeMillis();
        for (File f : new File[] {file(info, pick.other),
                mainTrack == null ? null : file(info, mainTrack),
                subTrack == null ? null : file(info, subTrack),
                new File(getFilesDir(), mainLang + "/" + name + ".json"),
                "off".equals(subLang) ? null : new File(getFilesDir(), subLang + "/" + name + ".json")}) {
            if (f != null && f.exists()) f.setLastModified(nowMs);
        }
        post(mine, () -> {
            cues = original;
            layers[0] = a;
            layers[1] = b;
            notice = null;
            show();
            if (needMainAi) translate(mainLang, name, info, original, a, mine);
            if (needSubAi && b != null) translate(subLang, name, info, original, b, mine);
        });
    }

    /** Subtitles and translations of videos not played for a week go. */
    static void clear(Context c) {
        long week = System.currentTimeMillis() - 7 * 24 * 3600_000L;
        List<File> dirs = new ArrayList<>();
        dirs.add(c.getCacheDir());
        dirs.add(new File(c.getFilesDir(), "zh"));
        for (String[] lang : Lang.LANGUAGES) dirs.add(new File(c.getFilesDir(), lang[0]));
        for (File dir : dirs) {
            File[] files = dir.listFiles((d, name) -> name.endsWith(".srt") || name.endsWith(".json") || name.endsWith(".new"));
            if (files != null) for (File f : files) if (f.lastModified() < week) f.delete();
        }
    }

    private File file(Info info, Emby.Subtitle t) {
        return new File(getCacheDir(), (info.itemId + "_" + t.sourceId + "_" + t.index).replaceAll("[^A-Za-z0-9_-]", "") + ".srt");
    }

    private List<Srt.Cue> get(MediaClient client, Info info, Emby.Subtitle t, int mine) throws Exception {
        File kept = file(info, t);
        if (kept.exists()) {
            List<Srt.Cue> before = Srt.parse(new String(Files.readAllBytes(kept.toPath()), StandardCharsets.UTF_8));
            if (!before.isEmpty()) return before;       // else the TV went off while it was being written: get it again
        }
        post(mine, () -> say("正在取得字幕…"));
        String srt;
        try { srt = client.download(info.itemId, t); }
        catch (Emby.Failure e) { if (e.code == 401) throw e; throw new Refused(t, e); }
        List<Srt.Cue> read = Srt.parse(srt);
        if (read.isEmpty()) throw new Refused(t, new Emby.Failure(0, ""));
        File half = new File(kept.getPath() + ".new");
        Files.write(half.toPath(), srt.getBytes(StandardCharsets.UTF_8));
        Files.move(half.toPath(), kept.toPath(), StandardCopyOption.REPLACE_EXISTING);
        return read;
    }

    private void translate(String targetLang, String name, Info info, List<Srt.Cue> original, Layer layer, int mine) {
        AiConfig.Provider ai = AiConfig.active(prefs);
        String apiKey = AiConfig.apiKey(prefs, ai.id);
        String aiModel = AiConfig.model(prefs, ai.id);
        String endpoint = AiConfig.endpoint(prefs, ai.id);
        Translator t = new Translator(new File(getFilesDir(), targetLang + "/" + name + ".json"),
                ai.id, apiKey, aiModel, endpoint, targetLang, Info.plain(info.title), original, new Translator.Host() {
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
                post(mine, () -> { layer.cues = now; show(); });
            }
            @Override public void stopped(String why) { post(mine, () -> say(why)); }
        });
        translators.add(t);
        t.start();
    }

    private void again(String pkg, String title, long duration, int mine, int attempt, int offline) {
        post(mine, () -> main.postDelayed(() -> { if (mine == load) find(pkg, title, duration, mine, attempt, offline); }, 4000));
    }

    private void post(int mine, Runnable r) { main.post(() -> { if (mine == load) r.run(); }); }

    private void say(String s) {
        notice = s;
        main.removeCallbacks(noticeOver);
        main.postDelayed(noticeOver, 5000);
        show();
    }

    /** Shows what belongs to this moment, and comes back exactly when that changes: nothing runs in between. */
    private void show() {
        main.removeCallbacks(tick);
        if (activePkg == null || !front.is(activePkg)) { hide(); return; }
        if (notice != null) { put(notice, "", false); return; }
        PlaybackState s = player == null ? null : player.getPlaybackState();
        if (cues == null || s == null) { hide(); return; }
        boolean moving = s.getState() == PlaybackState.STATE_PLAYING && s.getPlaybackSpeed() > 0;
        long now = clock.now(moving, s.getPosition(), s.getLastPositionUpdateTime(), s.getPlaybackSpeed(), SystemClock.elapsedRealtime())
                - prefs.getInt("shift", 0);
        current = Plan.current(cues, now);
        boolean two = layers[1] != null;
        String text = Timeline.at(layers[0].cues, now), under = two ? Timeline.at(layers[1].cues, now) : "";
        String original = Timeline.at(cues, now);
        if (text.isEmpty() && layers[0].translated && !original.isEmpty()) { text = original; under = ""; }     // not translated yet
        put(text, under, two);
        long next = Long.MAX_VALUE;
        if (moving) for (List<Srt.Cue> c : Arrays.asList(cues, layers[0].cues, two ? layers[1].cues : cues)) {
            long n = Timeline.next(c, now);
            if (n >= 0) next = Math.min(next, n);
        }
        if (next == Long.MAX_VALUE) next = -1;
        if (next >= 0) main.postDelayed(tick, (long) Math.ceil((next - now) / s.getPlaybackSpeed()));
    }

    private WindowManager.LayoutParams overlayParams(boolean top, int marginPx) {
        WindowManager.LayoutParams p = new WindowManager.LayoutParams(WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.WRAP_CONTENT, WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
                        | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN, PixelFormat.TRANSLUCENT);
        p.gravity = top ? Gravity.TOP : Gravity.BOTTOM;
        p.y = marginPx;
        p.setTitle("SubOverlay");
        return p;
    }

    private void put(String text, String under, boolean two) {
        boolean split = two && CaptionView.isSubSplit(prefs);
        if (text.isEmpty() && under.isEmpty()) {
            if (view != null) view.setVisibility(android.view.View.INVISIBLE);
            if (subView != null) subView.setVisibility(android.view.View.INVISIBLE);
            return;
        }
        if (!Settings.canDrawOverlays(this)) return;
        if (view == null) {
            view = new CaptionView(this, prefs, split ? CaptionView.MODE_MAIN_ONLY : CaptionView.MODE_BOTH);
            try { getSystemService(WindowManager.class).addView(view, overlayParams(CaptionView.isTop(prefs), CaptionView.mainMargin(this, prefs))); }
            catch (RuntimeException e) { view = null; Log.w(TAG, "No overlay: " + e.getClass().getSimpleName()); return; }
        }
        view.set(text, split ? "" : under, !split && two);
        view.setVisibility(text.isEmpty() && split ? android.view.View.INVISIBLE : android.view.View.VISIBLE);

        if (split) {
            if (subView == null) {
                subView = new CaptionView(this, prefs, CaptionView.MODE_SUB_ONLY);
                try { getSystemService(WindowManager.class).addView(subView, overlayParams(CaptionView.isSubTop(prefs), CaptionView.subMargin(this, prefs))); }
                catch (RuntimeException e) { subView = null; return; }
            }
            subView.set("", under, true);
            subView.setVisibility(under.isEmpty() ? android.view.View.INVISIBLE : android.view.View.VISIBLE);
        } else if (subView != null) {
            subView.setVisibility(android.view.View.INVISIBLE);
        }
    }

    private void hide() {
        WindowManager wm = getSystemService(WindowManager.class);
        if (view != null) {
            try { if (wm != null) wm.removeView(view); } catch (IllegalArgumentException ignored) {}
            view = null;
        }
        if (subView != null) {
            try { if (wm != null) wm.removeView(subView); } catch (IllegalArgumentException ignored) {}
            subView = null;
        }
    }
}
