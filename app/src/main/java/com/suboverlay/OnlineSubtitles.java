package com.suboverlay;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URI;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.Charset;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.zip.GZIPInputStream;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/**
 * Keyless online subtitle search: Stremio OpenSubtitles v3 (primary, by IMDb ID) with Xunlei (fallback, by title).
 */
final class OnlineSubtitles {
    static final String OS = "os", XL = "xl";
    private static final int MAX_BYTES = 4 * 1024 * 1024;
    private static final String UA = "SubOverlay/1.0";

    static final class Result {
        final String provider;      // OS or XL
        final String id;            // stable short key for caching
        final String title;
        final String url;
        final String lang;          // normalized via Pick.lang(): zh, en, ja, ko, ...
        final boolean traditional;
        final long duration;        // ms, 0 if unknown

        Result(String provider, String id, String title, String url, String lang, boolean traditional, long duration) {
            this.provider = provider;
            this.id = id;
            this.title = title;
            this.url = url;
            this.lang = lang;
            this.traditional = traditional;
            this.duration = duration;
        }

        String label() {
            String source = OS.equals(provider) ? "OpenSubtitles" : "迅雷";
            String langName = "zh".equals(lang) ? (traditional ? "繁體中文" : "簡體中文") : Pick.name(lang);
            StringBuilder sb = new StringBuilder("[").append(source).append("] ").append(langName);
            if (duration > 0) sb.append(" · ").append(Srt.clock(duration));
            if (title != null && !title.isEmpty()) sb.append("　").append(title);
            return sb.toString();
        }
    }

    private OnlineSubtitles() {}

    /** Searches OpenSubtitles v3 first (when IMDb ID is known), then Xunlei as fallback or supplement. */
    static List<Result> search(Info info, String show, boolean includeFallback) {
        List<Result> all = new ArrayList<>();
        if (info == null) return all;
        String osUrl = openSubtitlesUrl(info.imdb, info.season, info.episode);
        if (osUrl != null) {
            try {
                all.addAll(parseOpenSubtitles(getBytes(osUrl, 6000, 10000)));
            } catch (Exception ignored) {
                // fall through to Xunlei
            }
        }
        if (includeFallback || all.isEmpty()) {
            String query = xunleiQuery(info);
            if (!query.isEmpty()) {
                try {
                    String url = "https://api-shoulei-ssl.xunlei.com/oracle/subtitle?name="
                            + URLEncoder.encode(query, "UTF-8");
                    all.addAll(parseXunlei(getBytes(url, 5000, 8000)));
                } catch (Exception ignored) {
                    // Xunlei may time out outside mainland China
                }
            }
        }
        rank(all, show, info.audio, info.duration);
        return all;
    }

    static String openSubtitlesUrl(String imdb, int season, int episode) {
        if (imdb == null) return null;
        String id = imdb.trim();
        if (!id.matches("tt\\d+")) return null;
        if (season > 0 && episode > 0) {
            return "https://opensubtitles-v3.strem.io/subtitles/series/" + id + ":" + season + ":" + episode + ".json";
        }
        return "https://opensubtitles-v3.strem.io/subtitles/movie/" + id + ".json";
    }

    static String xunleiQuery(Info info) {
        if (info == null) return "";
        if (info.season > 0 && info.episode > 0) {
            String series = !info.seriesName.isEmpty() ? info.seriesName : firstTitlePart(info.title);
            if (series.isEmpty()) return "";
            return String.format(Locale.ROOT, "%s.S%02dE%02d", series.trim(), info.season, info.episode);
        }
        if (!info.name.isEmpty()) return info.name.trim();
        if (!info.originalTitle.isEmpty()) return info.originalTitle.trim();
        return firstTitlePart(info.title);
    }

    private static String firstTitlePart(String title) {
        if (title == null || title.isEmpty()) return "";
        for (String s : title.split("\\|")) {
            String t = s.trim();
            if (!t.isEmpty()) return t;
        }
        return "";
    }

    static List<Result> parseOpenSubtitles(byte[] bytes) throws JSONException {
        JSONObject root = new JSONObject(new String(bytes, StandardCharsets.UTF_8));
        JSONArray subs = root.optJSONArray("subtitles");
        List<Result> out = new ArrayList<>();
        if (subs == null) return out;
        Set<String> seen = new HashSet<>();
        for (int i = 0; i < subs.length(); i++) {
            JSONObject s = subs.optJSONObject(i);
            if (s == null) continue;
            String url = s.optString("url", "").trim();
            if (!validOpenSubtitlesUrl(url) || !seen.add(url)) continue;
            String rawLang = s.optString("lang", "").toLowerCase(Locale.ROOT);
            String lang = Pick.lang(rawLang);
            boolean trad = rawLang.equals("zht") || rawLang.contains("tw") || rawLang.contains("hk") || rawLang.contains("hant");
            String id = s.optString("id", String.valueOf(i));
            out.add(new Result(OS, id, "", url, lang, trad, 0));
        }
        return out;
    }

    static List<Result> parseXunlei(byte[] bytes) throws JSONException {
        JSONObject root = new JSONObject(new String(bytes, StandardCharsets.UTF_8));
        if (root.optInt("code", -1) != 0) return Collections.emptyList();
        JSONArray data = root.optJSONArray("data");
        List<Result> out = new ArrayList<>();
        if (data == null) return out;
        Set<String> seen = new HashSet<>();
        for (int i = 0; i < data.length(); i++) {
            JSONObject row = data.optJSONObject(i);
            if (row == null) continue;
            String url = row.optString("url", "").trim();
            if (!validXunleiUrl(url) || !seen.add(url)) continue;
            String name = row.optString("name", "").trim();
            long duration = row.optLong("duration", 0);
            JSONArray langs = row.optJSONArray("languages");
            String lang = "und";
            boolean trad = false;
            if (langs != null) {
                for (int j = 0; j < langs.length(); j++) {
                    String l = langs.optString(j, "");
                    if (l.contains("繁")) { lang = "zh"; trad = true; break; }
                    if (l.contains("简") || l.contains("簡") || l.contains("中")) { lang = "zh"; }
                    else if ("und".equals(lang) && l.contains("英")) { lang = "en"; }
                    else if ("und".equals(lang) && l.contains("日")) { lang = "ja"; }
                    else if ("und".equals(lang) && (l.contains("韩") || l.contains("韓"))) { lang = "ko"; }
                }
            }
            if ("und".equals(lang)) {
                if (name.matches("(?i).*(cht|hant|big5|繁).*")) { lang = "zh"; trad = true; }
                else if (name.matches("(?i).*(chs|hans|gb|简|簡|中).*")) { lang = "zh"; }
                else if (name.matches("(?i).*(eng|english).*")) { lang = "en"; }
            }
            out.add(new Result(XL, String.valueOf(url.hashCode()), name, url, lang, trad, duration));
        }
        return out;
    }

    static boolean validOpenSubtitlesUrl(String raw) {
        try {
            URI u = URI.create(raw);
            String host = u.getHost();
            return "https".equalsIgnoreCase(u.getScheme()) && u.getUserInfo() == null && host != null
                    && (host.endsWith(".strem.io") || host.equals("strem.io") || host.endsWith(".opensubtitles.org"));
        } catch (IllegalArgumentException e) {
            return false;
        }
    }

    static boolean validXunleiUrl(String raw) {
        try {
            URI u = URI.create(raw);
            String path = u.getPath();
            return "https".equalsIgnoreCase(u.getScheme()) && u.getUserInfo() == null
                    && "subtitle.v.geilijiasu.com".equalsIgnoreCase(u.getHost())
                    && path != null && path.toLowerCase(Locale.ROOT).matches(".*\\.(srt|ass|ssa)$");
        } catch (IllegalArgumentException e) {
            return false;
        }
    }

    /** Downloads and normalizes the subtitle to UTF-8 text. */
    static String download(Result r) throws IOException {
        if (OS.equals(r.provider) && !validOpenSubtitlesUrl(r.url)) throw new IOException("無效的字幕網址");
        if (XL.equals(r.provider) && !validXunleiUrl(r.url)) throw new IOException("無效的字幕網址");
        byte[] bytes = getBytes(r.url, 8000, 15000);
        return decodeText(bytes, r.traditional);
    }

    /** UTF-8 first; falls back to Big5 (traditional) or GBK (simplified) for legacy CJK subtitles. */
    static String decodeText(byte[] bytes, boolean traditional) throws IOException {
        try {
            return StandardCharsets.UTF_8.newDecoder()
                    .onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT)
                    .decode(ByteBuffer.wrap(bytes)).toString();
        } catch (CharacterCodingException ignored) {
            String[] fallbacks = traditional ? new String[] {"Big5", "GBK"} : new String[] {"GBK", "Big5"};
            for (String cs : fallbacks) {
                try {
                    return Charset.forName(cs).newDecoder()
                            .onMalformedInput(CodingErrorAction.REPORT)
                            .onUnmappableCharacter(CodingErrorAction.REPORT)
                            .decode(ByteBuffer.wrap(bytes)).toString();
                } catch (Exception ignoredToo) {
                    // try next charset
                }
            }
            return new String(bytes, StandardCharsets.UTF_8);
        }
    }

    /** Orders candidates by target language fit, provider reliability, and duration match. */
    static void rank(List<Result> list, String show, String audio, long videoDuration) {
        String wanted;
        if (show == null || show.isEmpty() || show.startsWith("zh") || "both".equals(show)) wanted = "zh";
        else if ("src".equals(show)) wanted = Pick.lang(audio);
        else if (show.startsWith("pt")) wanted = "pt";
        else wanted = Pick.lang(show);
        final String target = wanted;
        Collections.sort(list, Comparator.comparingInt(r -> score(r, target, videoDuration)));
    }

    private static int score(Result r, String wanted, long videoDuration) {
        int s = 0;
        if (wanted.equals(r.lang)) {
            if ("zh".equals(wanted)) s += r.traditional ? 0 : 10;
        } else if ("zh".equals(r.lang)) {
            s += r.traditional ? 30 : 40;
        } else if ("en".equals(r.lang)) {
            s += 60;
        } else {
            s += 100;
        }
        // Prefer OpenSubtitles v3 (exact IMDb match + UTF-8 SRT) over Xunlei fuzzy title match
        if (XL.equals(r.provider)) s += 5;
        if (videoDuration > 0 && r.duration > 0) {
            long diffSec = Math.abs(r.duration - videoDuration) / 1000;
            s += (int) Math.min(25, diffSec / 10);
        }
        return s;
    }

    private static byte[] getBytes(String url, int connectMs, int readMs) throws IOException {
        String current = url;
        for (int hop = 0; hop < 4; hop++) {
            if (current == null || !current.startsWith("https://")) throw new IOException("HTTPS required");
            HttpURLConnection c = (HttpURLConnection) new URL(current).openConnection();
            try {
                c.setConnectTimeout(connectMs);
                c.setReadTimeout(readMs);
                c.setInstanceFollowRedirects(false);
                c.setRequestProperty("User-Agent", UA);
                c.setRequestProperty("Accept", "*/*");
                c.setRequestProperty("Accept-Encoding", "gzip");
                c.setRequestProperty("Connection", "close");
                int code = c.getResponseCode();
                if (code == 301 || code == 302 || code == 303 || code == 307 || code == 308) {
                    String loc = c.getHeaderField("Location");
                    if (loc == null || loc.isEmpty()) throw new IOException("Empty redirect");
                    current = new URL(new URL(current), loc).toString();
                    continue;
                }
                if (code != 200) throw new IOException("HTTP " + code);
                InputStream raw = c.getInputStream();
                InputStream in = "gzip".equalsIgnoreCase(c.getContentEncoding()) ? new GZIPInputStream(raw) : raw;
                try (InputStream stream = in) {
                    ByteArrayOutputStream out = new ByteArrayOutputStream();
                    byte[] buf = new byte[16384];
                    for (int n; (n = stream.read(buf)) > 0; ) {
                        out.write(buf, 0, n);
                        if (out.size() > MAX_BYTES) throw new IOException("Subtitle file too large");
                    }
                    return out.toByteArray();
                }
            } finally {
                c.disconnect();
            }
        }
        throw new IOException("Too many redirects");
    }
}
