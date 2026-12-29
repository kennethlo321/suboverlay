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
    private JSONObject lastMatched;

    Stremio() {}

    static Stremio fromPrefs(SharedPreferences prefs) {
        Stremio s = new Stremio();
        s.authKey = PlatformConfig.token(prefs, "stremio");
        return s;
    }

    @Override public String platformId() { return "stremio"; }

    /** Signs in with Stremio email & password and returns authKey. */
    String login(String email, String password) throws IOException, JSONException {
        if (email == null || email.trim().isEmpty() || password == null || password.isEmpty()) {
            throw new Emby.Failure(401, "Enter Stremio email and password.");
        }
        JSONObject req = new JSONObject()
                .put("type", "Login")
                .put("email", email.trim())
                .put("password", password)
                .put("facebook", false);
        JSONObject resp = post("/login", req);
        JSONObject err = resp.optJSONObject("error");
        if (err != null) throw new Emby.Failure(401, err.optString("message", "Stremio login failed."));
        JSONObject res = resp.getJSONObject("result");
        authKey = res.getString("authKey");
        return authKey;
    }

    @Override public Emby.Playing playing(String shown, long duration, boolean lastTry) throws IOException, JSONException {
        if (authKey == null || authKey.isEmpty() || "configured".equals(authKey)) {
            return fallbackFromTitle(shown);
        }
        JSONObject req = new JSONObject()
                .put("authKey", authKey)
                .put("collection", "libraryItem")
                .put("ids", new JSONArray())
                .put("all", true);
        JSONObject resp = post("/datastoreGet", req);
        JSONArray items = resp.optJSONArray("result");
        if (items == null) return fallbackFromTitle(shown);

        JSONObject best = null;
        int bestFit = 0;
        String latestMtime = "";
        JSONObject latestItem = null;
        for (int i = 0; i < items.length(); i++) {
            JSONObject it = items.optJSONObject(i);
            if (it == null || it.optBoolean("removed")) continue;
            String id = it.optString("_id");
            if (!id.startsWith("tt")) continue;
            String name = it.optString("name");
            int fit = Timeline.fit(shown, duration, name, name, 0);
            if (fit > bestFit) { bestFit = fit; best = it; }
            String mtime = it.optString("_mtime");
            if (mtime.compareTo(latestMtime) > 0) { latestMtime = mtime; latestItem = it; }
        }
        lastMatched = best != null ? best : (lastTry ? latestItem : null);
        if (lastMatched == null) return fallbackFromTitle(shown);
        Emby.Playing p = new Emby.Playing();
        JSONObject st = lastMatched.optJSONObject("state");
        String vid = st == null ? "" : st.optString("video_id");
        p.itemId = vid.isEmpty() ? lastMatched.optString("_id") : vid;
        return p;
    }

    private Emby.Playing fallbackFromTitle(String shown) {
        if (shown == null || shown.replace("|", "").trim().isEmpty()) return null;
        lastMatched = null;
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
        if (lastMatched != null) {
            out.name = lastMatched.optString("name");
            out.imdb = lastMatched.optString("_id");
            JSONObject state = lastMatched.optJSONObject("state");
            if (state != null) {
                String videoId = state.optString("video_id"); // e.g. "tt1234567:1:2"
                String[] parts = videoId.split(":");
                if (parts.length >= 3 && parts[0].startsWith("tt")) {
                    out.imdb = parts[0];
                    out.seriesName = out.name;
                    try {
                        out.season = Integer.parseInt(parts[1]);
                        out.episode = Integer.parseInt(parts[2]);
                    } catch (NumberFormatException ignored) {}
                }
            }
        }
        return out;
    }

    @Override public String download(String itemId, Emby.Subtitle t) throws IOException {
        throw new Emby.Failure(404, "Stremio uses OpenSubtitles directly.");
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
            if (code < 200 || code >= 300) throw new Emby.Failure(code, "Stremio HTTP " + code);
            try (InputStream in = c.getInputStream()) {
                ByteArrayOutputStream out = new ByteArrayOutputStream();
                byte[] buf = new byte[8192];
                for (int n; (n = in.read(buf)) > 0; ) {
                    out.write(buf, 0, n);
                    if (out.size() > MAX) throw new Emby.Failure(0, "Stremio response too large");
                }
                return new JSONObject(out.toString(StandardCharsets.UTF_8.name()));
            }
        } finally {
            c.disconnect();
        }
    }
}
