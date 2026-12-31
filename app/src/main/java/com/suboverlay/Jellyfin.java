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
class Jellyfin implements MediaClient {
    static final int MAX = 20 * 1024 * 1024;

    String base, token, userId;
    final String deviceId;
    final String platformId;
    final String displayName;

    Jellyfin(String deviceId) { this(deviceId, "jellyfin", "Jellyfin"); }

    Jellyfin(String deviceId, String platformId, String displayName) {
        this.deviceId = deviceId;
        this.platformId = platformId;
        this.displayName = displayName;
    }

    static Jellyfin fromPrefs(SharedPreferences prefs, String deviceId) {
        Jellyfin j = new Jellyfin(deviceId);
        j.base = prefs.getString("platform_host_jellyfin", "");
        j.token = PlatformConfig.token(prefs, "jellyfin");
        j.userId = prefs.getString("platform_uid_jellyfin", "");
        return j;
    }

    @Override public String platformId() { return platformId; }

    protected String[] findPaths(String root) {
        return new String[] { "" };
    }

    String find(String typed) throws IOException {
        String t = typed.trim().replaceAll("/+$", "").replaceAll("(?i)/web(/.*)?$", "");
        if (t.isEmpty()) throw new Emby.Failure(0, Emby.Failure.Reason.EMPTY_HOST, displayName, "Enter " + displayName + " server address.");
        List<String> roots = new ArrayList<>();
        if (t.matches("(?i)https?://.*")) roots.add(t);
        else { roots.add("https://" + t); roots.add("http://" + t); }
        IOException last = null;
        for (String root : roots) {
            for (String path : findPaths(root)) {
                HttpURLConnection c = null;
                try {
                    c = open(root + path + "/System/Info/Public", 10000);
                    c.setInstanceFollowRedirects(true);
                    if (c.getResponseCode() != 200) { last = new Emby.Failure(c.getResponseCode(), Emby.Failure.Reason.SERVER_NOT_FOUND, displayName, displayName + " server not found."); continue; }
                    JSONObject info = new JSONObject(read(c.getInputStream()));
                    if (!info.has("ServerName") && !info.has("Id")) continue;
                    String at = c.getURL().toString();
                    int cut = at.toLowerCase(Locale.ROOT).indexOf("/system/info/public");
                    base = at.substring(0, cut);
                    return info.optString("ServerName", displayName);
                } catch (JSONException | IndexOutOfBoundsException e) {
                    last = new Emby.Failure(0, Emby.Failure.Reason.NOT_SERVER, displayName, "Not a " + displayName + " server.");
                } catch (IOException e) {
                    last = e;
                    break;
                } finally {
                    if (c != null) c.disconnect();
                }
            }
        }
        throw last != null ? last : new Emby.Failure(0, Emby.Failure.Reason.SERVER_NOT_FOUND, displayName, displayName + " server not found.");
    }

    void signIn(String user, String password) throws IOException, JSONException {
        JSONObject r = new JSONObject(call("POST", "/Users/AuthenticateByName",
                new JSONObject().put("Username", user).put("Pw", password).toString(), 20000));
        token = r.getString("AccessToken");
        userId = r.getJSONObject("User").getString("Id");
    }

    void signOut() throws IOException {
        call("POST", "/Sessions/Logout", "", 10000);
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
            if (userId != null && !userId.isEmpty() && !userId.equals(s.optString("UserId"))) continue;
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

    /** Polls live playback state for itemId from /Sessions using the HTTP Date header for server-clock skew correction. */
    @Override public MediaClient.SessionState sessionState(String itemId) throws IOException, JSONException {
        HttpResp r = callWithDate("GET", "/Sessions", null, 15000);
        JSONArray a = new JSONArray(r.body);
        for (int i = 0; i < a.length(); i++) {
            JSONObject s = a.getJSONObject(i);
            JSONObject item = s.optJSONObject("NowPlayingItem");
            if (item == null) continue;
            if (userId != null && !userId.isEmpty() && !userId.equals(s.optString("UserId"))) continue;
            if (itemId != null && !itemId.isEmpty() && !itemId.equals(item.optString("Id"))) continue;
            JSONObject ps = s.optJSONObject("PlayState");
            long ticks = ps != null ? ps.optLong("PositionTicks", 0L) : 0L;
            boolean paused = ps != null && ps.optBoolean("IsPaused", false);
            int subIdx = ps != null ? ps.optInt("SubtitleStreamIndex", -1) : -1;
            String checkIn = s.optString("LastPlaybackCheckIn", "");
            long posMs = MediaClient.computeServerPositionMs(ticks, paused, checkIn, r.dateMs);
            return new MediaClient.SessionState(true, paused, posMs, r.dateMs, MediaClient.parseIsoUtcMs(checkIn), subIdx);
        }
        return new MediaClient.SessionState(false, false, 0L, r.dateMs, 0L);
    }

    /** Polls /Sessions matching this exact device + client when MediaSession metadata is null. */
    @Override public MediaClient.SessionState deviceSession(String pkg, String buildModel, String globalDeviceName) throws IOException, JSONException {
        HttpResp r = callWithDate("GET", "/Sessions", null, 15000);
        return MediaClient.parseDeviceSession(new JSONArray(r.body), userId, pkg, buildModel, globalDeviceName, r.dateMs);
    }

    @Override public Emby.Playing recent(String shown, long duration) throws IOException, JSONException {
        if (userId == null || userId.isEmpty()) return null;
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
        boolean known = p.sourceId != null && !p.sourceId.isEmpty();
        Info out = Emby.parseMediaSources(item, sources, p, known);
        if (out == null && known) {
            out = Emby.parseMediaSources(item, sources, p, false);
        }
        if (out == null) {
            out = new Info();
            out.itemId = p.itemId;
            out.sourceId = p.sourceId == null ? "" : p.sourceId;
        }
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

    static String imdbId(JSONObject item) {
        JSONObject ids = item.optJSONObject("ProviderIds");
        if (ids == null) return "";
        String id = ids.optString("Imdb");
        if (id.isEmpty()) id = ids.optString("imdb");
        return id.trim();
    }

    static final class HttpResp {
        final String body;
        final long dateMs;
        HttpResp(String body, long dateMs) { this.body = body; this.dateMs = dateMs; }
    }

    String call(String method, String path, String body, int timeout) throws IOException {
        return callWithDate(method, path, body, timeout).body;
    }

    HttpResp callWithDate(String method, String path, String body, int timeout) throws IOException {
        HttpURLConnection c = open(base + path, timeout, true);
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
            if (code >= 300 && code < 400 && "GET".equals(method)) return new HttpResp(elsewhere(c, timeout), 0L);
            if (code == 401) throw new Emby.Failure(code, Emby.Failure.Reason.BAD_CREDENTIALS, displayName, "Invalid username or password.");
            if (code < 200 || code >= 300) throw new Emby.Failure(code, Emby.Failure.Reason.HTTP_ERROR, displayName, displayName + " HTTP " + code);
            long dateMs = c.getHeaderFieldDate("Date", 0L);
            return new HttpResp(read(c.getInputStream()), dateMs);
        } finally {
            c.disconnect();
        }
    }

    String elsewhere(HttpURLConnection from, int timeout) throws IOException {
        String to = from.getHeaderField("Location");
        if (to == null) throw new Emby.Failure(from.getResponseCode(), Emby.Failure.Reason.REDIRECT_FAILED, displayName, displayName + " redirect failed");
        URL url = new URL(from.getURL(), to);
        if (!url.getProtocol().matches("https?")) throw new Emby.Failure(0, Emby.Failure.Reason.REDIRECT_FAILED, displayName, displayName + " redirect failed");
        HttpURLConnection c = (HttpURLConnection) url.openConnection();
        try {
            c.setConnectTimeout(10000);
            c.setReadTimeout(timeout);
            if (c.getResponseCode() != 200) throw new Emby.Failure(c.getResponseCode(), Emby.Failure.Reason.HTTP_ERROR, displayName, displayName + " HTTP " + c.getResponseCode());
            return read(c.getInputStream());
        } finally {
            c.disconnect();
        }
    }

    protected void applyAuthHeaders(HttpURLConnection c, boolean includeToken) {
        String auth = "MediaBrowser Client=\"SubOverlay\", Device=\"TV\", DeviceId=\"" + deviceId + "\", Version=\"" + BuildConfig.VERSION_NAME + "\"";
        if (includeToken && token != null && !token.isEmpty()) auth += ", Token=\"" + token + "\"";
        c.setRequestProperty("Authorization", auth);
    }

    HttpURLConnection open(String url, int timeout) throws IOException {
        return open(url, timeout, false);
    }

    HttpURLConnection open(String url, int timeout, boolean includeToken) throws IOException {
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        c.setConnectTimeout(10000);
        c.setReadTimeout(timeout);
        c.setRequestProperty("Accept", "*/*");
        c.setRequestProperty("Connection", "close");
        applyAuthHeaders(c, includeToken);
        return c;
    }

    String read(InputStream in) throws IOException {
        try (InputStream i = in) {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] b = new byte[16384];
            for (int n; (n = i.read(b)) > 0; ) {
                out.write(b, 0, n);
                if (out.size() > MAX) throw new Emby.Failure(0, Emby.Failure.Reason.FILE_TOO_LARGE, displayName, "File too large");
            }
            return out.toString(StandardCharsets.UTF_8.name());
        }
    }
}
