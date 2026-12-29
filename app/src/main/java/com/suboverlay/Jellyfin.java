package com.suboverlay;

import android.content.SharedPreferences;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/**
 * Jellyfin media platform connector (zero dependencies).
 * Uses standard MediaBrowser authorization header, /Sessions, /Users/{id}/Items, and /Videos/.../Stream.srt.
 */
final class Jellyfin implements MediaClient {
    private static final int MAX = 20 * 1024 * 1024;

    String base, token, userId;
    private final String deviceId;

    Jellyfin(String deviceId) { this.deviceId = deviceId; }

    static Jellyfin fromPrefs(SharedPreferences prefs, String deviceId) {
        Jellyfin j = new Jellyfin(deviceId);
        j.base = prefs.getString("platform_host_jellyfin", "");
        j.token = PlatformConfig.token(prefs, "jellyfin");
        j.userId = prefs.getString("platform_uid_jellyfin", "");
        return j;
    }

    @Override public String platformId() { return "jellyfin"; }

    String find(String typed) throws IOException {
        String t = typed.trim().replaceAll("/+$", "").replaceAll("(?i)/web(/.*)?$", "");
        if (t.isEmpty()) throw new Emby.Failure(0, "Enter Jellyfin server address.");
        List<String> roots = new ArrayList<>();
        if (t.matches("(?i)https?://.*")) roots.add(t);
        else { roots.add("https://" + t); roots.add("http://" + t); }
        IOException last = null;
        for (String root : roots) {
            HttpURLConnection c = null;
            try {
                c = open(root + "/System/Info/Public", 10000);
                c.setInstanceFollowRedirects(true);
                if (c.getResponseCode() != 200) { last = new Emby.Failure(c.getResponseCode(), "Jellyfin server not found."); continue; }
                JSONObject info = new JSONObject(read(c.getInputStream()));
                if (!info.has("ServerName") && !info.has("Id")) continue;
                String at = c.getURL().toString();
                int cut = at.toLowerCase(Locale.ROOT).indexOf("/system/info/public");
                base = at.substring(0, cut);
                return info.optString("ServerName", "Jellyfin");
            } catch (JSONException | IndexOutOfBoundsException e) {
                last = new Emby.Failure(0, "Not a Jellyfin server.");
            } catch (IOException e) {
                last = e;
            } finally {
                if (c != null) c.disconnect();
            }
        }
        throw last != null ? last : new Emby.Failure(0, "Jellyfin server not found.");
    }

    void signIn(String user, String password) throws IOException, JSONException {
        JSONObject r = new JSONObject(call("POST", "/Users/AuthenticateByName",
                new JSONObject().put("Username", user).put("Pw", password).toString(), 20000));
        token = r.getString("AccessToken");
        userId = r.getJSONObject("User").getString("Id");
    }

    @Override public Emby.Playing playing(String shown, long duration, boolean lastTry) throws IOException, JSONException {
        JSONArray a = new JSONArray(call("GET", "/Sessions", null, 20000));
        Emby.Playing best = null, sameLength = null;
        int fits = 0;
        for (int i = 0; i < a.length(); i++) {
            JSONObject s = a.getJSONObject(i);
            JSONObject item = s.optJSONObject("NowPlayingItem");
            JSONObject state = s.optJSONObject("PlayState");
            if (item == null) continue;
            if (!userId.isEmpty() && !userId.equals(s.optString("UserId"))) continue;
            Emby.Playing p = new Emby.Playing();
            p.itemId = item.getString("Id");
            p.music = "Audio".equals(item.optString("MediaType"));
            if (state != null) {
                p.sourceId = state.optString("MediaSourceId", null);
                p.subtitle = state.optInt("SubtitleStreamIndex", -1);
                p.audio = state.optInt("AudioStreamIndex", -1);
            }
            long length = item.optLong("RunTimeTicks") / 10000;
            int f = Timeline.fit(shown, duration, item.optString("Name"), item.optString("SeriesName"), length);
            if (f > fits) { best = p; fits = f; }
            if (!p.music && duration > 0 && Math.abs(length - duration) < 2000) sameLength = p;
        }
        return best != null ? best : lastTry ? sameLength : null;
    }

    @Override public Emby.Playing recent(String shown, long duration) throws IOException, JSONException {
        if (userId.isEmpty()) return null;
        JSONArray a = new JSONObject(call("GET", "/Users/" + userId + "/Items/Resume?MediaTypes=Video&Limit=8", null, 20000))
                .optJSONArray("Items");
        if (a == null) return null;
        Emby.Playing best = null;
        int fits = 0;
        for (int i = 0; i < a.length(); i++) {
            JSONObject o = a.getJSONObject(i);
            long length = o.optLong("RunTimeTicks") / 10000;
            int f = Timeline.fit(shown, duration, o.optString("Name"), o.optString("SeriesName"), length);
            if (f <= fits) continue;
            fits = f;
            best = new Emby.Playing();
            best.itemId = o.getString("Id");
        }
        return best;
    }

    @Override public Info info(Emby.Playing p) throws IOException, JSONException {
        JSONObject item = new JSONObject(call("GET", "/Users/" + userId + "/Items/" + p.itemId + "?Fields=MediaSources,ProviderIds,OriginalTitle", null, 30000));
        JSONArray sources = item.optJSONArray("MediaSources");
        Info out = null;
        for (int s = 0; sources != null && s < sources.length(); s++) {
            JSONObject source = sources.getJSONObject(s);
            boolean known = p.sourceId != null && !p.sourceId.isEmpty();
            if (known && !p.sourceId.equals(source.getString("Id"))) continue;
            Info i = new Info();
            i.itemId = p.itemId;
            i.series = item.optString("SeriesId");
            i.picked = p.subtitle;
            boolean usable = false;
            JSONArray streams = source.optJSONArray("MediaStreams");
            for (int k = 0; streams != null && k < streams.length(); k++) {
                JSONObject m = streams.getJSONObject(k);
                String type = m.optString("Type");
                if ("Audio".equals(type) && (m.optInt("Index") == p.audio || (p.audio < 0 && m.optBoolean("IsDefault")) || i.audio.isEmpty()))
                    i.audio = m.optString("Language");
                if (!"Subtitle".equals(type)) continue;
                Emby.Subtitle t = new Emby.Subtitle();
                t.sourceId = source.getString("Id");
                t.index = m.getInt("Index");
                t.codec = m.optString("Codec", "?");
                t.language = m.optString("Language");
                t.title = m.optString("DisplayTitle", t.language);
                t.forced = m.optBoolean("IsForced") || t.title.matches("(?i).*(forced|signs|強制|强制).*");
                t.text = m.has("IsTextSubtitleStream") ? m.optBoolean("IsTextSubtitleStream")
                        : !t.codec.toLowerCase(Locale.ROOT).matches(".*(pgs|dvd|dvb|vobsub|xsub).*");
                i.tracks.add(t);
                usable |= t.text;
            }
            if (out == null || usable) out = i;
            if (usable) break;
        }
        if (out == null) { out = new Info(); out.itemId = p.itemId; }
        out.sourceId = p.sourceId == null ? "" : p.sourceId;
        out.series = item.optString("SeriesId");
        out.name = item.optString("Name");
        out.originalTitle = item.optString("OriginalTitle");
        out.seriesName = item.optString("SeriesName");
        out.season = item.optInt("ParentIndexNumber", 0);
        out.episode = item.optInt("IndexNumber", 0);
        out.duration = item.optLong("RunTimeTicks") / 10000;
        out.imdb = imdbId(item);
        if (!out.series.isEmpty() && out.imdb.isEmpty()) {
            try {
                JSONObject series = new JSONObject(call("GET", "/Users/" + userId + "/Items/" + out.series + "?Fields=ProviderIds,OriginalTitle", null, 15000));
                out.imdb = imdbId(series);
                if (out.seriesName.isEmpty()) out.seriesName = series.optString("Name");
            } catch (Exception ignored) {}
        }
        return out;
    }

    @Override public String download(String itemId, Emby.Subtitle t) throws IOException {
        return call("GET", "/Videos/" + itemId + "/" + t.sourceId + "/Subtitles/" + t.index + "/Stream.srt", null, 180000);
    }

    private static String imdbId(JSONObject item) {
        JSONObject ids = item.optJSONObject("ProviderIds");
        if (ids == null) return "";
        String id = ids.optString("Imdb");
        if (id.isEmpty()) id = ids.optString("imdb");
        return id.trim();
    }

    private String call(String method, String path, String body, int timeout) throws IOException {
        HttpURLConnection c = open(base + path, timeout);
        try {
            c.setInstanceFollowRedirects(false);
            c.setRequestMethod(method);
            if (body != null) {
                byte[] b = body.getBytes(StandardCharsets.UTF_8);
                c.setDoOutput(true);
                c.setRequestProperty("Content-Type", "application/json");
                c.setFixedLengthStreamingMode(b.length);
                c.getOutputStream().write(b);
            }
            int code = c.getResponseCode();
            if (code >= 300 && code < 400 && "GET".equals(method)) return elsewhere(c, timeout);
            if (code < 200 || code >= 300) throw new Emby.Failure(code, "Jellyfin HTTP " + code);
            return read(c.getInputStream());
        } finally {
            c.disconnect();
        }
    }

    private String elsewhere(HttpURLConnection from, int timeout) throws IOException {
        String to = from.getHeaderField("Location");
        if (to == null) throw new Emby.Failure(from.getResponseCode(), "Jellyfin redirect failed");
        URL url = new URL(from.getURL(), to);
        if (!url.getProtocol().matches("https?")) throw new Emby.Failure(0, "Jellyfin redirect failed");
        HttpURLConnection c = (HttpURLConnection) url.openConnection();
        try {
            c.setConnectTimeout(10000);
            c.setReadTimeout(timeout);
            if (c.getResponseCode() != 200) throw new Emby.Failure(c.getResponseCode(), "Jellyfin HTTP " + c.getResponseCode());
            return read(c.getInputStream());
        } finally {
            c.disconnect();
        }
    }

    private HttpURLConnection open(String url, int timeout) throws IOException {
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        c.setConnectTimeout(10000);
        c.setReadTimeout(timeout);
        c.setRequestProperty("Accept", "*/*");
        c.setRequestProperty("Connection", "close");
        String auth = "MediaBrowser Client=\"SubOverlay\", Device=\"TV\", DeviceId=\"" + deviceId + "\", Version=\"" + BuildConfig.VERSION_NAME + "\"";
        if (token != null && !token.isEmpty()) auth += ", Token=\"" + token + "\"";
        c.setRequestProperty("Authorization", auth);
        return c;
    }

    private static String read(InputStream in) throws IOException {
        try (InputStream i = in) {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] b = new byte[16384];
            for (int n; (n = i.read(b)) > 0; ) {
                out.write(b, 0, n);
                if (out.size() > MAX) throw new Emby.Failure(0, "File too large");
            }
            return out.toString(StandardCharsets.UTF_8.name());
        }
    }
}
