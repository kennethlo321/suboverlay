package com.suboverlay;

import android.content.SharedPreferences;
import android.util.Base64;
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
 * Kodi JSON-RPC connector (zero dependencies).
 * Queries Player.GetActivePlayers & Player.GetItem (including IMDb uniqueid, showtitle, season, episode)
 * so OpenSubtitles v3 + FFsubsync + AI translation work seamlessly on Kodi TV.
 */
final class Kodi implements MediaClient {
    private static final int MAX = 4 * 1024 * 1024;

    String base, user, password;
    private JSONObject lastItem;

    Kodi() {}

    static Kodi fromPrefs(SharedPreferences prefs) {
        Kodi k = new Kodi();
        k.base = normalizeHost(prefs.getString("platform_host_kodi", "127.0.0.1:8080"));
        k.user = prefs.getString("platform_user_kodi", "");
        String tok = PlatformConfig.token(prefs, "kodi");
        k.password = "configured".equals(tok) ? "" : tok;
        return k;
    }

    @Override public String platformId() { return "kodi"; }

    static String normalizeHost(String typed) {
        String t = typed == null ? "" : typed.trim().replaceAll("/+$", "");
        if (t.isEmpty()) t = "127.0.0.1:8080";
        if (!t.matches("(?i)https?://.*")) t = "http://" + t;
        if (t.endsWith("/jsonrpc")) t = t.substring(0, t.length() - "/jsonrpc".length());
        return t;
    }

    /** Verifies Kodi JSON-RPC is reachable (JSONRPC.Ping -> "pong"). */
    String verify(String typedHost, String username, String pass) throws IOException, JSONException {
        base = normalizeHost(typedHost);
        user = username == null ? "" : username.trim();
        password = pass == null ? "" : pass.trim();
        JSONObject r = rpc("JSONRPC.Ping", new JSONObject());
        if (!"pong".equals(r.optString("result"))) throw new Emby.Failure(0, Emby.Failure.Reason.NOT_SERVER, "Kodi", "Kodi JSON-RPC did not respond.");
        return "Kodi";
    }

    @Override public Emby.Playing playing(String shown, long duration, boolean lastTry) throws IOException, JSONException {
        JSONArray players = rpc("Player.GetActivePlayers", new JSONObject()).optJSONArray("result");
        if (players == null) return null;
        int videoPlayer = -1;
        for (int i = 0; i < players.length(); i++) {
            JSONObject pl = players.getJSONObject(i);
            if ("video".equals(pl.optString("type"))) { videoPlayer = pl.getInt("playerid"); break; }
        }
        if (videoPlayer < 0) return null;

        JSONObject params = new JSONObject()
                .put("playerid", videoPlayer)
                .put("properties", new JSONArray()
                        .put("title").put("showtitle").put("season").put("episode")
                        .put("imdbnumber").put("uniqueid").put("originaltitle").put("runtime").put("file"));
        JSONObject res = rpc("Player.GetItem", params).optJSONObject("result");
        JSONObject item = res == null ? null : res.optJSONObject("item");
        if (item == null) return null;

        lastItem = item;
        Emby.Playing p = new Emby.Playing();
        String type = item.optString("type", "unknown");
        String id = item.optString("id");
        if (id.isEmpty()) id = item.optString("file", item.optString("label", "kodi"));
        p.itemId = "kodi_" + type + "_" + Integer.toHexString((type + ":" + id).hashCode());
        return p;
    }

    @Override public Emby.Playing recent(String shown, long duration) {
        return null;
    }

    @Override public Info info(Emby.Playing p) {
        Info out = new Info();
        out.itemId = p.itemId;
        if (lastItem == null) return out;
        out.name = lastItem.optString("title", lastItem.optString("label"));
        out.originalTitle = lastItem.optString("originaltitle");
        out.seriesName = lastItem.optString("showtitle");
        out.season = Math.max(0, lastItem.optInt("season", 0));
        out.episode = Math.max(0, lastItem.optInt("episode", 0));
        out.duration = lastItem.optLong("runtime", 0) * 1000L;
        String imdb = lastItem.optString("imdbnumber");
        JSONObject uids = lastItem.optJSONObject("uniqueid");
        if ((imdb == null || !imdb.startsWith("tt")) && uids != null) {
            imdb = uids.optString("imdb", "");
        }
        out.imdb = imdb == null ? "" : imdb.trim();
        return out;
    }

    @Override public String download(String itemId, Emby.Subtitle t) throws IOException {
        throw new Emby.Failure(404, Emby.Failure.Reason.UNSUPPORTED, "Kodi", "Kodi embedded stream download not supported.");
    }

    private JSONObject rpc(String method, JSONObject params) throws IOException, JSONException {
        JSONObject req = new JSONObject()
                .put("jsonrpc", "2.0")
                .put("id", 1)
                .put("method", method)
                .put("params", params);
        HttpURLConnection c = (HttpURLConnection) new URL(base + "/jsonrpc").openConnection();
        try {
            byte[] body = req.toString().getBytes(StandardCharsets.UTF_8);
            c.setInstanceFollowRedirects(false);
            c.setConnectTimeout(6000);
            c.setReadTimeout(12000);
            c.setDoOutput(true);
            c.setRequestProperty("Content-Type", "application/json");
            c.setRequestProperty("Connection", "close");
            if (user != null && !user.isEmpty()) {
                String auth = Base64.encodeToString((user + ":" + password).getBytes(StandardCharsets.UTF_8), Base64.NO_WRAP);
                c.setRequestProperty("Authorization", "Basic " + auth);
            }
            c.setFixedLengthStreamingMode(body.length);
            c.getOutputStream().write(body);
            int code = c.getResponseCode();
            if (code == 401) throw new Emby.Failure(code, Emby.Failure.Reason.BAD_CREDENTIALS, "Kodi", "Invalid credentials.");
            if (code < 200 || code >= 300) throw new Emby.Failure(code, Emby.Failure.Reason.HTTP_ERROR, "Kodi", "Kodi HTTP " + code);
            try (InputStream in = c.getInputStream()) {
                ByteArrayOutputStream out = new ByteArrayOutputStream();
                byte[] b = new byte[8192];
                for (int n; (n = in.read(b)) > 0; ) {
                    out.write(b, 0, n);
                    if (out.size() > MAX) throw new Emby.Failure(0, Emby.Failure.Reason.FILE_TOO_LARGE, "Kodi", "Kodi response too large");
                }
                return new JSONObject(out.toString(StandardCharsets.UTF_8.name()));
            }
        } finally {
            c.disconnect();
        }
    }
}
