package com.suboverlay;

import android.content.SharedPreferences;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/**
 * Stremio platform connector (zero dependencies).
 * Authenticates via Stremio API (email + password -> authKey) and reads recent library items
 * (IMDb ID, season, episode) to feed OpenSubtitles v3 + AI translation.
 */
final class Stremio implements MediaClient {
    private static final String API = "https://api.strem.io/api";
    private static final int MAX = 8 * 1024 * 1024;

    String authKey;
    SharedPreferences prefs;
    private JSONObject lastMatched;

    Stremio() {}

    static Stremio fromPrefs(SharedPreferences prefs) {
        Stremio s = new Stremio();
        s.prefs = prefs;
        s.authKey = PlatformConfig.token(prefs, "stremio");
        return s;
    }

    @Override public String platformId() { return "stremio"; }

    /** Signs in with Stremio email & password and returns authKey. */
    String login(String email, String password) throws IOException, JSONException {
        if (email == null || email.trim().isEmpty() || password == null || password.isEmpty()) {
            throw new Emby.Failure(401, Emby.Failure.Reason.MISSING_CREDENTIALS, "Stremio", "Enter Stremio email and password.");
        }
        JSONObject req = new JSONObject()
                .put("type", "Login")
                .put("email", email.trim())
                .put("password", password)
                .put("facebook", false);
        JSONObject resp = post("/login", req);
        JSONObject err = resp.optJSONObject("error");
        if (err != null) throw new Emby.Failure(401, Emby.Failure.Reason.BAD_CREDENTIALS, "Stremio", err.optString("message", "Stremio login failed."));
        JSONObject res = resp.getJSONObject("result");
        authKey = res.getString("authKey");
        return authKey;
    }

    private static final long LIBRARY_CACHE_TTL_MS = 60_000L;
    private static String cachedAuthKey;
    private static long cachedAtMs;
    private static java.util.List<LibraryEntry> cachedItems;

    static final class LibraryEntry {
        final String id;
        final String name;
        final String videoId;
        LibraryEntry(String id, String name, String videoId) {
            this.id = id;
            this.name = name;
            this.videoId = videoId;
        }
    }

    static void clearCache() {
        synchronized (Stremio.class) {
            cachedAuthKey = null;
            cachedAtMs = 0L;
            cachedItems = null;
        }
    }

    static java.util.List<LibraryEntry> slimLibrary(JSONArray rawItems) {
        java.util.List<LibraryEntry> out = new java.util.ArrayList<>();
        if (rawItems == null) return out;
        for (int i = 0; i < rawItems.length(); i++) {
            JSONObject it = rawItems.optJSONObject(i);
            if (it == null || it.optBoolean("removed")) continue;
            String id = it.optString("_id");
            if (!id.startsWith("tt")) continue;
            String name = it.optString("name");
            JSONObject st = it.optJSONObject("state");
            String vid = st == null ? "" : st.optString("video_id");
            out.add(new LibraryEntry(id, name, vid));
        }
        return out;
    }

    private LibraryEntry lastMatchedEntry;

    @Override public Emby.Playing playing(String shown, long duration, boolean lastTry) throws IOException, JSONException {
        if (authKey == null || authKey.isEmpty() || "configured".equals(authKey)) {
            return fallbackFromTitle(shown, duration);
        }
        java.util.List<LibraryEntry> items;
        long now = System.currentTimeMillis();
        synchronized (Stremio.class) {
            if (authKey.equals(cachedAuthKey) && cachedItems != null && now - cachedAtMs < LIBRARY_CACHE_TTL_MS) {
                items = cachedItems;
            } else {
                items = null;
            }
        }
        if (items == null) {
            JSONObject req = new JSONObject()
                    .put("authKey", authKey)
                    .put("collection", "libraryItem")
                    .put("ids", new JSONArray())
                    .put("all", true);
            JSONObject resp = post("/datastoreGet", req);
            JSONArray raw = resp.optJSONArray("result");
            if (raw != null) {
                items = slimLibrary(raw);
                synchronized (Stremio.class) {
                    cachedAuthKey = authKey;
                    cachedAtMs = System.currentTimeMillis();
                    cachedItems = items;
                }
            }
        }
        if (items == null) return fallbackFromTitle(shown, duration);

        LibraryEntry best = null;
        int bestFit = 0;
        for (LibraryEntry it : items) {
            int fit = Timeline.fit(shown, duration, it.name, it.name, 0);
            if (fit > bestFit) { bestFit = fit; best = it; }
        }
        // B16: Never guess with recently watched video; fall back to GenericMediaClient title identification
        lastMatchedEntry = best;
        if (lastMatchedEntry == null) return fallbackFromTitle(shown, duration);
        Emby.Playing p = new Emby.Playing();
        p.itemId = lastMatchedEntry.videoId.isEmpty() ? lastMatchedEntry.id : lastMatchedEntry.videoId;
        return p;
    }

    private GenericMediaClient.ParsedTitle lastFallbackParsed;
    private long lastFallbackDuration;

    private Emby.Playing fallbackFromTitle(String shown, long duration) {
        if (shown == null || shown.replace("|", "").trim().isEmpty()) return null;
        lastMatchedEntry = null;
        lastFallbackParsed = GenericMediaClient.parseTitle(shown);
        lastFallbackDuration = Math.max(0L, duration);
        if (lastFallbackParsed.query.isEmpty()) return null;
        Emby.Playing p = new Emby.Playing();
        p.itemId = "stremio_" + Integer.toHexString(shown.hashCode());
        return p;
    }

    @Override public Emby.Playing recent(String shown, long duration) {
        return null;
    }

    @Override public Info info(Emby.Playing p) {
        Info out = new Info();
        out.itemId = p.itemId;
        if (lastMatchedEntry != null) {
            out.name = lastMatchedEntry.name;
            out.imdb = lastMatchedEntry.id;
            if (!lastMatchedEntry.videoId.isEmpty()) {
                String[] parts = lastMatchedEntry.videoId.split(":");
                if (parts.length >= 3 && parts[0].startsWith("tt")) {
                    out.imdb = parts[0];
                    out.seriesName = out.name;
                    try {
                        out.season = Integer.parseInt(parts[1]);
                        out.episode = Integer.parseInt(parts[2]);
                    } catch (NumberFormatException ignored) {}
                }
            }
        } else if (lastFallbackParsed != null && !lastFallbackParsed.query.isEmpty()) {
            out.title = lastFallbackParsed.fullQuery;
            out.name = lastFallbackParsed.fullQuery;
            out.season = lastFallbackParsed.season;
            out.episode = lastFallbackParsed.episode;
            out.duration = lastFallbackDuration;
            if (out.season > 0 || out.episode > 0) out.seriesName = out.name;
            SharedPreferences lookupPrefs = (lastFallbackParsed.looksLikeFilename || lastFallbackParsed.looksLikeCamera)
                    ? null : prefs;
            GenericMediaClient.resolveCinemetaInto(lookupPrefs, out);
            if (out.imdb != null && !out.imdb.isEmpty()) {
                out.itemId = out.imdb + (out.season > 0 ? ":" + out.season + ":" + out.episode : "");
            }
        }
        return out;
    }

    @Override public String download(String itemId, Emby.Subtitle t) throws IOException {
        throw new Emby.Failure(404, Emby.Failure.Reason.UNSUPPORTED, "Stremio", "Stremio uses OpenSubtitles directly.");
    }

    private static JSONObject post(String path, JSONObject body) throws IOException, JSONException {
        HttpURLConnection c = (HttpURLConnection) new URL(API + path).openConnection();
        try {
            byte[] b = body.toString().getBytes(StandardCharsets.UTF_8);
            c.setInstanceFollowRedirects(false);
            c.setConnectTimeout(10000);
            c.setReadTimeout(20000);
            c.setDoOutput(true);
            c.setRequestProperty("Content-Type", "application/json");
            c.setRequestProperty("Connection", "close");
            c.setFixedLengthStreamingMode(b.length);
            c.getOutputStream().write(b);
            int code = c.getResponseCode();
            if (code == 401) throw new Emby.Failure(code, Emby.Failure.Reason.BAD_CREDENTIALS, "Stremio", "Invalid credentials.");
            if (code < 200 || code >= 300) throw new Emby.Failure(code, Emby.Failure.Reason.HTTP_ERROR, "Stremio", "Stremio HTTP " + code);
            try (InputStream in = c.getInputStream()) {
                ByteArrayOutputStream out = new ByteArrayOutputStream();
                byte[] buf = new byte[8192];
                for (int n; (n = in.read(buf)) > 0; ) {
                    out.write(buf, 0, n);
                    if (out.size() > MAX) throw new Emby.Failure(0, Emby.Failure.Reason.FILE_TOO_LARGE, "Stremio", "Stremio response too large");
                }
                return new JSONObject(out.toString(StandardCharsets.UTF_8.name()));
            }
        } finally {
            c.disconnect();
        }
    }
}
