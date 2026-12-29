package com.suboverlay;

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
 * The few Emby calls this app needs, all read-only apart from signing in and out. It signs in under its own name
 * ("SubOverlay"), so the server's owner can see what it is. The token goes in a header, never in an address.
 */
final class Emby {
    static final class Failure extends IOException {
        final int code;
        Failure(int code, String message) { super(message); this.code = code; }
    }
    static final class Item { String id, title, name, series; long length; }
    static final class Playing { String itemId, sourceId; int subtitle = -1, audio = -1; boolean music; }
    static final class Subtitle { String sourceId, title, codec, language; int index; boolean text, forced; }

    private static final int MAX = 20 * 1024 * 1024;

    String base, token, userId;
    private final String deviceId;

    Emby(String deviceId) { this.deviceId = deviceId; }

    /** Finds the server from what was typed. Nothing private is sent here. Returns its name. */
    String find(String typed) throws IOException {
        String t = typed.trim().replaceAll("/+$", "").replaceAll("(?i)/web(/.*)?$", "");
        if (t.isEmpty()) throw new Failure(0, "請輸入伺服器網址。");
        List<String> roots = new ArrayList<>();
        if (t.matches("(?i)https?://.*")) roots.add(t);
        else { roots.add("https://" + t); roots.add("http://" + t); }
        IOException last = null;
        for (String root : roots) {
            for (String path : root.endsWith("/emby") ? new String[] {""} : new String[] {"/emby", ""}) {
                HttpURLConnection c = null;
                try {
                    c = open(root + path + "/System/Info/Public", 10000);
                    c.setInstanceFollowRedirects(true);
                    if (c.getResponseCode() != 200) { last = new Failure(c.getResponseCode(), "找不到 Emby 伺服器，請確認網址正確。"); continue; }
                    JSONObject info = new JSONObject(read(c.getInputStream()));
                    if (!info.has("ServerName") && !info.has("Id")) continue;
                    String at = c.getURL().toString();          // where a redirect ended up
                    int cut = at.toLowerCase(Locale.ROOT).indexOf("/system/info/public");
                    base = at.substring(0, cut);
                    return info.optString("ServerName", "Emby");
                } catch (JSONException | IndexOutOfBoundsException e) {
                    last = new Failure(0, "此網址並非 Emby 伺服器，請檢查輸入。");
                } catch (IOException e) {
                    last = e;
                    break;                                       // no answer at all: the other path won't help
                } finally {
                    if (c != null) c.disconnect();
                }
            }
        }
        throw last != null ? last : new Failure(0, "此網址並非 Emby 伺服器，請檢查輸入。");
    }

    void signIn(String user, String password) throws IOException, JSONException {
        JSONObject r = new JSONObject(call("POST", "/Users/AuthenticateByName",
                new JSONObject().put("Username", user).put("Pw", password).toString(), 20000));
        token = r.getString("AccessToken");
        userId = r.getJSONObject("User").getString("Id");
    }

    void signOut() throws IOException { call("POST", "/Sessions/Logout", "", 10000); }

    /** What was watched last, newest first. */
    List<Item> recent() throws IOException, JSONException {
        List<Item> out = new ArrayList<>();
        JSONArray a = new JSONObject(call("GET", "/Users/" + userId + "/Items/Resume?MediaTypes=Video&Limit=8", null, 20000))
                .getJSONArray("Items");
        if (a.length() == 0) a = new JSONObject(call("GET", "/Users/" + userId
                + "/Items?Recursive=true&IncludeItemTypes=Movie,Episode&Filters=IsPlayed&SortBy=DatePlayed&SortOrder=Descending&Limit=8",
                null, 20000)).getJSONArray("Items");
        for (int i = 0; i < a.length(); i++) {
            JSONObject o = a.getJSONObject(i);
            Item it = new Item();
            it.id = o.getString("Id");
            String series = o.optString("SeriesName");
            it.name = o.optString("Name");
            it.series = series;
            it.length = o.optLong("RunTimeTicks") / 10000;
            it.title = series.isEmpty() ? o.optString("Name")
                    : series + "  S" + o.optInt("ParentIndexNumber") + ":E" + o.optInt("IndexNumber");
            out.add(it);
        }
        return out;
    }

    /**
     * What this account is watching now, if it fits what the player on this TV shows (someone else may be watching on
     * the same account). Null when the server doesn't know yet. The last try also takes a video of the same length.
     */
    Playing playing(String shown, long duration, boolean lastTry) throws IOException, JSONException {
        JSONArray a = new JSONArray(call("GET", "/Sessions", null, 20000));
        Playing best = null, sameLength = null;
        int fits = 0;
        for (int i = 0; i < a.length(); i++) {
            JSONObject s = a.getJSONObject(i), item = s.optJSONObject("NowPlayingItem"), state = s.optJSONObject("PlayState");
            if (item == null || (userId != null && !userId.isEmpty() && !userId.equals(s.optString("UserId")))) continue;
            Playing p = new Playing();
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

    /** The same from "Continue watching": the server's list of what is playing now can leave a video out. */
    Playing recent(String shown, long duration) throws IOException, JSONException {
        Playing best = null;
        int fits = 0;
        for (Item it : recent()) {
            int f = Timeline.fit(shown, duration, it.name, it.series, it.length);
            if (f <= fits) continue;
            fits = f;
            best = new Playing();
            best.itemId = it.id;
        }
        return best;
    }

    /** The version being played if the server said which, else the first one that has a subtitle to read. */
    Info info(Playing p) throws IOException, JSONException {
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
                if (type.equals("Audio") && (m.optInt("Index") == p.audio || (p.audio < 0 && m.optBoolean("IsDefault")) || i.audio.isEmpty()))
                    i.audio = m.optString("Language");
                if (!type.equals("Subtitle")) continue;
                Subtitle t = new Subtitle();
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
        // Episodes usually store the show's IMDb ID on the parent series item
        if (!out.series.isEmpty() && out.imdb.isEmpty()) {
            try {
                JSONObject series = new JSONObject(call("GET", "/Users/" + userId + "/Items/" + out.series + "?Fields=ProviderIds,OriginalTitle", null, 15000));
                out.imdb = imdbId(series);
                if (out.seriesName.isEmpty()) out.seriesName = series.optString("Name");
            } catch (Exception ignored) {
                // optional for online search
            }
        }
        return out;
    }

    private static String imdbId(JSONObject item) {
        JSONObject ids = item.optJSONObject("ProviderIds");
        if (ids == null) return "";
        String id = ids.optString("Imdb");
        if (id.isEmpty()) id = ids.optString("imdb");
        return id.trim();
    }

    /** The server may have to pull the subtitle out of the video file first, so this one can take minutes. */
    String download(String itemId, Subtitle t) throws IOException {
        return call("GET", "/Videos/" + itemId + "/" + t.sourceId + "/Subtitles/" + t.index + "/Stream.srt", null, 180000);
    }

    private String call(String method, String path, String body, int timeout) throws IOException {
        HttpURLConnection c = open(base + path, timeout);
        try {
            c.setInstanceFollowRedirects(false);                 // never carry the token or password to another address
            c.setRequestMethod(method);
            if (token != null) c.setRequestProperty("X-Emby-Token", token);
            if (body != null) {
                byte[] b = body.getBytes(StandardCharsets.UTF_8);
                c.setDoOutput(true);
                c.setRequestProperty("Content-Type", "application/json");
                c.setFixedLengthStreamingMode(b.length);
                c.getOutputStream().write(b);
            }
            int code = c.getResponseCode();
            if (code >= 300 && code < 400 && method.equals("GET")) return elsewhere(c, timeout);
            if (code < 200 || code >= 300) throw new Failure(code, "伺服器發生錯誤（" + code + "），請稍後重試。");
            return read(c.getInputStream());
        } finally {
            c.disconnect();
        }
    }

    /** Some servers hand files out from another address: fetch it from there, without the token. */
    private String elsewhere(HttpURLConnection from, int timeout) throws IOException {
        String to = from.getHeaderField("Location");
        if (to == null) throw new Failure(from.getResponseCode(), "伺服器重新導向失敗，請檢查網址。");
        URL url = new URL(from.getURL(), to);
        if (!url.getProtocol().matches("https?")) throw new Failure(0, "伺服器重新導向失敗，請檢查網址。");
        HttpURLConnection c = (HttpURLConnection) url.openConnection();
        try {
            c.setConnectTimeout(10000);
            c.setReadTimeout(timeout);
            if (c.getResponseCode() != 200) throw new Failure(c.getResponseCode(), "伺服器發生錯誤（" + c.getResponseCode() + "），請稍後重試。");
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
        c.setRequestProperty("Connection", "close");     // a kept connection hangs after the TV slept or the server restarted
        c.setRequestProperty("User-Agent", "SubOverlay/" + BuildConfig.VERSION_NAME);
        c.setRequestProperty("X-Emby-Authorization", "Emby Client=\"SubOverlay\", Device=\"TV\", DeviceId=\""
                + deviceId + "\", Version=\"" + BuildConfig.VERSION_NAME + "\"");
        return c;
    }

    private static String read(InputStream in) throws IOException {
        try (InputStream i = in) {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] b = new byte[16384];
            for (int n; (n = i.read(b)) > 0; ) {
                out.write(b, 0, n);
                if (out.size() > MAX) throw new Failure(0, "檔案過大，無法處理。");
            }
            return out.toString("UTF-8");
        }
    }
}
