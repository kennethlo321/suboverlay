package com.suboverlay;

import android.content.Context;
import android.content.SharedPreferences;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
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
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.regex.Pattern;
import java.util.zip.GZIPInputStream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import javax.xml.parsers.DocumentBuilderFactory;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;

/**
 * Multi-provider online subtitle search and download:
 * <ul>
 *   <li>Keyless: OpenSubtitles v3 (Stremio), Subvault/Gestdown (TV series), Podnapisi, Xunlei</li>
 *   <li>Optional free API key: SubDL, SubSource</li>
 * </ul>
 */
final class OnlineSubtitles {
    static final String OS = "os";
    static final String XL = "xl";
    static final String PN = "pn";
    static final String GD = "gd";
    static final String SD = "sd";
    static final String SS = "ss";

    static final String KEY_SUBDL = "sub_key_subdl";
    static final String KEY_SUBSOURCE = "sub_key_subsource";

    private static final String SCHEME_HTTPS = "https" + "://";
    private static final String SCHEME_HTTP = "http" + "://";
    private static final String HOST_OS_API = "opensubtitles-v3.strem.io";
    private static final String HOST_XL_API = "api-shoulei-ssl.xunlei.com";
    private static final String HOST_XL_SUB = "subtitle.v.geilijiasu.com";
    private static final String HOST_PN = "www.podnapisi.net";
    private static final String HOST_GD = "api.gestdown.info";
    private static final String HOST_GD_ALT = "api.subvault.tv";
    private static final String HOST_SD_API = "api.subdl.com";
    private static final String HOST_SD_DL = "dl.subdl.com";
    private static final String HOST_SS_API = "api.subsource.net";

    private static final int MAX_BYTES = 4 * 1024 * 1024;
    private static final int MAX_ZIP_TOTAL_BYTES = 16 * 1024 * 1024;
    private static final int MAX_ZIP_ENTRIES = 64;
    private static final String UA = "SubOverlay/1.0";

    private static String httpsUrl(String host, String path) {
        return SCHEME_HTTPS + host + path;
    }

    /** Optional API keys for SubDL and SubSource. */
    static final class Keys {
        static final Keys EMPTY = new Keys("", "");
        final String subdl;
        final String subsource;

        Keys(String subdl, String subsource) {
            this.subdl = subdl == null ? "" : subdl.trim();
            this.subsource = subsource == null ? "" : subsource.trim();
        }

        static Keys from(SharedPreferences prefs) {
            if (prefs == null) return EMPTY;
            return new Keys(SecretStore.get(prefs, KEY_SUBDL), SecretStore.get(prefs, KEY_SUBSOURCE));
        }

        boolean hasSubdl() { return !subdl.isEmpty(); }
        boolean hasSubsource() { return !subsource.isEmpty(); }
    }

    static void saveKey(SharedPreferences prefs, String prefKey, String value) {
        if (prefs == null) return;
        SharedPreferences.Editor e = prefs.edit();
        String trimmed = value == null ? "" : value.trim();
        if (trimmed.isEmpty()) e.remove(prefKey);
        else SecretStore.put(e, prefKey, trimmed);
        e.apply();
    }

    static final class Result {
        final String provider;      // OS, XL, PN, GD, SD, SS
        final String id;            // stable short key for caching
        final String title;
        final String url;
        final String lang;          // normalized: zh, en, ja, ko, fr, de, es, ...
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
            return label(null);
        }

        String label(Context c) {
            String source = providerName(c, provider);
            String langName = Pick.displayName(c, lang, title, "zh".equals(lang) ? traditional : null);
            StringBuilder sb = new StringBuilder("[").append(source).append("] ").append(langName);
            if (duration > 0) sb.append(" · ").append(Srt.clock(duration));
            if (title != null && !title.isEmpty()) sb.append("  ").append(title);
            return sb.toString();
        }
    }

    static String providerName(String provider) {
        return providerName(null, provider);
    }

    static String providerName(Context c, String provider) {
        if (OS.equals(provider)) return "OpenSubtitles";
        if (XL.equals(provider)) return c != null ? c.getString(R.string.provider_xunlei) : "Xunlei";
        if (PN.equals(provider)) return "Podnapisi";
        if (GD.equals(provider)) return "Subvault";
        if (SD.equals(provider)) return "SubDL";
        if (SS.equals(provider)) return "SubSource";
        return provider == null ? "" : provider;
    }

    private OnlineSubtitles() {}

    /** Backwards-compatible keyless search. */
    static List<Result> search(Info info, String show, boolean includeFallback) {
        return search(info, show, includeFallback, Keys.EMPTY);
    }

    /**
     * Searches configured subtitle databases in parallel.
     * Primary pass: OpenSubtitles v3, Subvault/Gestdown (TV), SubDL (if key), SubSource (if key).
     * Fallback/manual pass: Podnapisi, Xunlei.
     */
    static List<Result> search(Info info, String show, boolean includeFallback, Keys keys) {
        List<Result> all = new ArrayList<>();
        if (info == null) return all;
        Keys k = keys == null ? Keys.EMPTY : keys;
        String wanted = wantedLang(show, info.audio);

        List<Callable<List<Result>>> primary = new ArrayList<>();
        String osUrl = openSubtitlesUrl(info.imdb, info.season, info.episode);
        if (osUrl != null) {
            primary.add(() -> parseOpenSubtitles(getBytes(osUrl, 5000, 8000, null, null)));
        }
        if (info.season > 0 && info.episode > 0 && !seriesQuery(info).isEmpty()) {
            primary.add(() -> searchGestdown(info, wanted));
        }
        if (k.hasSubdl()) {
            String sdUrl = subdlUrl(info, k.subdl);
            if (sdUrl != null) {
                primary.add(() -> parseSubdl(getBytes(sdUrl, 5000, 8000, null, null)));
            }
        }
        if (k.hasSubsource()) {
            primary.add(() -> searchSubsource(info, k.subsource));
        }

        List<Callable<List<Result>>> fallback = new ArrayList<>();
        String pnUrl = podnapisiUrl(info);
        if (pnUrl != null) {
            fallback.add(() -> parsePodnapisi(getBytes(pnUrl, 5000, 8000, null, null)));
        }
        String xlQuery = xunleiQuery(info);
        if (!xlQuery.isEmpty()) {
            fallback.add(() -> {
                String url = httpsUrl(HOST_XL_API, "/oracle/subtitle?name=" + URLEncoder.encode(xlQuery, "UTF-8"));
                return parseXunlei(getBytes(url, 4500, 7000, null, null));
            });
        }

        if (includeFallback) {
            List<Callable<List<Result>>> combined = new ArrayList<>(primary);
            combined.addAll(fallback);
            runParallel(combined, all, 8500);
        } else {
            runParallel(primary, all, 7500);
            if (!hasLang(all, wanted)) {
                runParallel(fallback, all, 7000);
            }
        }

        filterCandidates(info, all);
        dedupe(all);
        rank(all, show, info.audio, info.duration);
        return all;
    }

    /**
     * Filters out online candidates whose duration wildly disagrees with the video, whose explicit
     * episode tag contradicts the video's episode, or (for title-based search providers) whose title
     * does not match the video.
     */
    static void filterCandidates(Info info, List<Result> list) {
        if (info == null || list == null || list.isEmpty()) return;
        list.removeIf(r -> !matchesCandidate(info, r));
    }

    static boolean matchesCandidate(Info info, Result r) {
        if (info == null || r == null) return false;
        if (!matchesDuration(info.duration, r.duration)) return false;
        if (!matchesEpisodeTag(info, r.title)) return false;
        boolean titleSearched = XL.equals(r.provider) || PN.equals(r.provider)
                || ((SD.equals(r.provider) || SS.equals(r.provider)) && (info.imdb == null || info.imdb.trim().isEmpty()));
        if (titleSearched && !matchesTitle(info, r.title)) return false;
        return true;
    }

    /** Rejects candidates whose known duration differs by more than max(2 min, 25% of video duration). */
    static boolean matchesDuration(long videoDurMs, long subDurMs) {
        if (videoDurMs <= 0 || subDurMs <= 0) return true;
        long maxDiff = Math.max(120_000L, Math.round(videoDurMs * 0.25));
        return Math.abs(videoDurMs - subDurMs) <= maxDiff;
    }

    /** If both the video and the subtitle filename specify season/episode, they must agree. */
    static boolean matchesEpisodeTag(Info info, String candidateTitle) {
        if (info == null || info.season <= 0 || info.episode <= 0 || candidateTitle == null || candidateTitle.isEmpty()) {
            return true;
        }
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("(?i)(?:\\bS(\\d{1,2})\\s*[._-]?\\s*E(\\d{1,3})\\b|\\b(\\d{1,2})x(\\d{1,3})\\b)").matcher(candidateTitle);
        if (!m.find()) return true;
        int s = Integer.parseInt(m.group(1) != null ? m.group(1) : m.group(3));
        int e = Integer.parseInt(m.group(2) != null ? m.group(2) : m.group(4));
        return s == info.season && e == info.episode;
    }

    /** Verifies a title-searched subtitle filename actually matches one of the video's known titles. */
    static boolean matchesTitle(Info info, String candidateTitle) {
        if (info == null || candidateTitle == null || candidateTitle.trim().isEmpty()) return false;
        String candClean = candidateTitle.replaceAll("(?i)\\.(?:srt|ass|ssa|vtt|sub|zip)$", "");
        String candNorm = normTitle(candClean);
        if (candNorm.isEmpty()) return false;
        java.util.Set<String> candTokens = splitTitleTokens(candClean);

        String[] expected = {
                info.seriesName,
                info.name,
                info.originalTitle,
                Info.plain(info.title)
        };
        boolean hasAnyExpected = false;
        for (String exp : expected) {
            if (exp == null || exp.trim().isEmpty()) continue;
            hasAnyExpected = true;
            String expNorm = normTitle(exp);
            if (expNorm.isEmpty()) continue;
            if (candNorm.equals(expNorm)) return true;
            // Substring match (e.g. "thematrix19991080p" contains "thematrix", or CJK title inside release name)
            int minLen = containsCjk(expNorm) ? 2 : 4;
            if (expNorm.length() >= minLen && candNorm.contains(expNorm)) return true;
            if (candNorm.length() >= minLen && expNorm.contains(candNorm)
                    && candNorm.length() * 10 >= expNorm.length() * 6) return true;

            java.util.Set<String> expTokens = splitTitleTokens(exp);
            if (!expTokens.isEmpty() && !candTokens.isEmpty()) {
                int overlap = 0;
                for (String t : expTokens) if (candTokens.contains(t)) overlap++;
                if (expTokens.size() == 1) {
                    if (overlap == 1) return true;
                } else if (overlap * 5 >= expTokens.size() * 3) {
                    return true;
                }
            }
        }
        return !hasAnyExpected;
    }

    private static String normTitle(String s) {
        return s == null ? "" : s.toLowerCase(Locale.ROOT).replaceAll("[^\\p{L}\\p{N}]+", "");
    }

    private static boolean containsCjk(String s) {
        for (int i = 0; i < s.length(); i++) {
            Character.UnicodeScript sc = Character.UnicodeScript.of(s.charAt(i));
            if (sc == Character.UnicodeScript.HAN || sc == Character.UnicodeScript.HIRAGANA
                    || sc == Character.UnicodeScript.KATAKANA || sc == Character.UnicodeScript.HANGUL) {
                return true;
            }
        }
        return false;
    }

    private static java.util.Set<String> splitTitleTokens(String s) {
        java.util.Set<String> out = new java.util.LinkedHashSet<>();
        if (s == null) return out;
        for (String p : s.toLowerCase(Locale.ROOT).split("[^\\p{L}\\p{N}]+")) {
            if (!p.isEmpty()) out.add(p);
        }
        return out;
    }

    private static void runParallel(List<Callable<List<Result>>> tasks, List<Result> out, long timeoutMs) {
        if (tasks.isEmpty()) return;
        if (tasks.size() == 1) {
            try {
                List<Result> r = tasks.get(0).call();
                if (r != null) out.addAll(r);
            } catch (Exception ignored) {
                // individual provider failure is non-fatal
            }
            return;
        }
        ExecutorService exec = Executors.newFixedThreadPool(Math.min(6, tasks.size()), r -> {
            Thread t = new Thread(r, "sub-search");
            t.setDaemon(true);
            return t;
        });
        try {
            List<Future<List<Result>>> futures = new ArrayList<>(tasks.size());
            for (Callable<List<Result>> task : tasks) futures.add(exec.submit(task));
            long deadline = System.currentTimeMillis() + timeoutMs;
            for (Future<List<Result>> f : futures) {
                long left = Math.max(50, deadline - System.currentTimeMillis());
                try {
                    List<Result> r = f.get(left, TimeUnit.MILLISECONDS);
                    if (r != null) out.addAll(r);
                } catch (Exception ignored) {
                    f.cancel(true);
                }
            }
        } finally {
            exec.shutdownNow();
        }
    }

    private static boolean hasLang(List<Result> list, String wanted) {
        if (wanted == null || wanted.isEmpty()) return !list.isEmpty();
        for (Result r : list) if (wanted.equals(r.lang)) return true;
        return false;
    }

    private static void dedupe(List<Result> list) {
        Set<String> seen = new HashSet<>();
        list.removeIf(r -> r == null || r.url == null || !seen.add(r.url));
    }

    // =========================================================================
    // URL builders
    // =========================================================================

    static String openSubtitlesUrl(String imdb, int season, int episode) {
        if (imdb == null) return null;
        String id = imdb.trim();
        if (!id.matches("tt\\d+")) return null;
        if (season > 0 && episode > 0) {
            return httpsUrl(HOST_OS_API, "/subtitles/series/" + id + ":" + season + ":" + episode + ".json");
        }
        return httpsUrl(HOST_OS_API, "/subtitles/movie/" + id + ".json");
    }

    static String xunleiQuery(Info info) {
        if (info == null) return "";
        if (info.season > 0 && info.episode > 0) {
            String series = seriesQuery(info);
            if (series.isEmpty()) return "";
            return String.format(Locale.ROOT, "%s.S%02dE%02d", series, info.season, info.episode);
        }
        return movieQuery(info);
    }

    static String podnapisiUrl(Info info) {
        if (info == null) return null;
        boolean isSeries = info.season > 0 && info.episode > 0;
        String q = isSeries ? seriesQuery(info) : movieQuery(info);
        if (q.isEmpty()) return null;
        try {
            StringBuilder sb = new StringBuilder(httpsUrl(HOST_PN, "/subtitles/search/old?sXML=1&sK="))
                    .append(URLEncoder.encode(q, "UTF-8"));
            if (isSeries) {
                sb.append("&sTS=").append(info.season).append("&sTE=").append(info.episode);
            }
            return sb.toString();
        } catch (Exception e) {
            return null;
        }
    }

    static String subdlUrl(Info info, String apiKey) {
        if (info == null || apiKey == null || apiKey.trim().isEmpty()) return null;
        boolean isSeries = info.season > 0 && info.episode > 0;
        String imdb = info.imdb == null ? "" : info.imdb.trim();
        try {
            StringBuilder sb = new StringBuilder(httpsUrl(HOST_SD_API, "/api/v1/subtitles?api_key="))
                    .append(URLEncoder.encode(apiKey.trim(), "UTF-8"))
                    .append("&type=").append(isSeries ? "tv" : "movie");
            if (imdb.matches("tt\\d+")) {
                sb.append("&imdb_id=").append(imdb);
            } else {
                String q = isSeries ? seriesQuery(info) : movieQuery(info);
                if (q.isEmpty()) return null;
                sb.append("&film_name=").append(URLEncoder.encode(q, "UTF-8"));
            }
            if (isSeries) {
                sb.append("&season_number=").append(info.season)
                  .append("&episode_number=").append(info.episode);
            }
            sb.append("&subs_per_page=15&unpack=1");
            return sb.toString();
        } catch (Exception e) {
            return null;
        }
    }

    private static String seriesQuery(Info info) {
        if (info == null) return "";
        if (info.seriesName != null && !info.seriesName.trim().isEmpty()) return info.seriesName.trim();
        return firstTitlePart(info.title);
    }

    private static String movieQuery(Info info) {
        if (info == null) return "";
        if (info.name != null && !info.name.trim().isEmpty()) return info.name.trim();
        if (info.originalTitle != null && !info.originalTitle.trim().isEmpty()) return info.originalTitle.trim();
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

    // =========================================================================
    // Multi-step providers: Gestdown/Subvault & SubSource
    // =========================================================================

    private static List<Result> searchGestdown(Info info, String wantedLang) throws Exception {
        String series = seriesQuery(info);
        if (series.isEmpty()) return Collections.emptyList();
        String searchUrl = httpsUrl(HOST_GD, "/shows/search/"
                + URLEncoder.encode(series, "UTF-8").replace("+", "%20"));
        String showId = parseGestdownShowId(getBytes(searchUrl, 4500, 7000, null, null), series);
        if (showId == null || showId.isEmpty()) return Collections.emptyList();

        List<Result> out = new ArrayList<>();
        String targetName = gestdownLangParam(wantedLang);
        if (!targetName.isEmpty()) {
            try {
                String epUrl = httpsUrl(HOST_GD, "/subtitles/get/" + showId + "/"
                        + info.season + "/" + info.episode + "/" + targetName);
                out.addAll(parseGestdownSubtitles(getBytes(epUrl, 4500, 7000, null, null)));
            } catch (Exception ignored) {
                // fall back to English below
            }
        }
        if (!"english".equals(targetName) && out.isEmpty()) {
            try {
                String enUrl = httpsUrl(HOST_GD, "/subtitles/get/" + showId + "/"
                        + info.season + "/" + info.episode + "/english");
                out.addAll(parseGestdownSubtitles(getBytes(enUrl, 4500, 7000, null, null)));
            } catch (Exception ignored) {
                // no English subtitles found either
            }
        }
        return out;
    }

    private static List<Result> searchSubsource(Info info, String apiKey) throws Exception {
        boolean isSeries = info.season > 0 && info.episode > 0;
        String imdb = info.imdb == null ? "" : info.imdb.trim();
        StringBuilder searchUrl = new StringBuilder(httpsUrl(HOST_SS_API, "/api/v1/movies/search?"));
        if (imdb.matches("tt\\d+")) {
            searchUrl.append("searchType=imdb&imdb=").append(imdb);
        } else {
            String q = isSeries ? seriesQuery(info) : movieQuery(info);
            if (q.isEmpty()) return Collections.emptyList();
            searchUrl.append("searchType=text&q=").append(URLEncoder.encode(q, "UTF-8"));
        }
        if (isSeries) searchUrl.append("&season=").append(info.season);

        String movieId = parseSubsourceMovieId(
                getBytes(searchUrl.toString(), 5000, 8000, "X-API-Key", apiKey), info.season);
        if (movieId == null || movieId.isEmpty()) return Collections.emptyList();

        String listUrl = httpsUrl(HOST_SS_API, "/api/v1/subtitles?movieId="
                + URLEncoder.encode(movieId, "UTF-8") + "&sort=rating&limit=25");
        return parseSubsourceSubtitles(getBytes(listUrl, 5000, 8000, "X-API-Key", apiKey));
    }

    // =========================================================================
    // Parsers
    // =========================================================================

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
            String lang = normalizeLang(rawLang);
            boolean trad = isTraditionalChinese(rawLang, "");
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

    static List<Result> parsePodnapisi(byte[] bytes) throws Exception {
        List<Result> out = new ArrayList<>();
        if (bytes == null || bytes.length == 0) return out;
        DocumentBuilderFactory dbf = DocumentBuilderFactory.newInstance();
        try { dbf.setFeature(SCHEME_HTTP + "apache.org/xml/features/disallow-doctype-decl", true); } catch (Exception ignored) {}
        try { dbf.setFeature(SCHEME_HTTP + "xml.org/sax/features/external-general-entities", false); } catch (Exception ignored) {}
        try { dbf.setFeature(SCHEME_HTTP + "xml.org/sax/features/external-parameter-entities", false); } catch (Exception ignored) {}
        dbf.setExpandEntityReferences(false);
        Document doc = dbf.newDocumentBuilder().parse(new ByteArrayInputStream(bytes));
        NodeList nodes = doc.getElementsByTagName("subtitle");
        Set<String> seen = new HashSet<>();
        for (int i = 0; i < nodes.getLength() && out.size() < 25; i++) {
            Node n = nodes.item(i);
            if (!(n instanceof Element)) continue;
            Element el = (Element) n;
            String pid = childText(el, "pid").trim();
            if (pid.isEmpty() || !pid.matches("[A-Za-z0-9_-]+")) continue;
            String url = httpsUrl(HOST_PN, "/subtitles/" + pid + "/download");
            if (!validPodnapisiUrl(url) || !seen.add(url)) continue;
            String rawLang = childText(el, "languageName");
            if (rawLang.isEmpty()) rawLang = childText(el, "language");
            String release = childText(el, "release");
            if (release.isEmpty()) release = childText(el, "title");
            String lang = normalizeLang(rawLang);
            boolean trad = isTraditionalChinese(rawLang, release);
            out.add(new Result(PN, pid, release, url, lang, trad, 0));
        }
        return out;
    }

    private static String childText(Element parent, String tag) {
        NodeList nl = parent.getElementsByTagName(tag);
        if (nl == null || nl.getLength() == 0) return "";
        String t = nl.item(0).getTextContent();
        return t == null ? "" : t.trim();
    }

    static String parseGestdownShowId(byte[] bytes, String wantedName) throws JSONException {
        JSONObject root = new JSONObject(new String(bytes, StandardCharsets.UTF_8));
        JSONArray shows = root.optJSONArray("shows");
        if (shows == null || shows.length() == 0) return null;
        String target = normalizeShowName(wantedName);
        if (target.isEmpty()) return null;
        for (int i = 0; i < shows.length(); i++) {
            JSONObject s = shows.optJSONObject(i);
            if (s == null) continue;
            String id = s.optString("id", "").trim();
            if (id.isEmpty() || !id.matches("[A-Za-z0-9-]+")) continue;
            String name = normalizeShowName(s.optString("name", ""));
            if (name.equals(target)) return id;
        }
        return null;
    }

    private static String normalizeShowName(String s) {
        if (s == null) return "";
        return s.toLowerCase(Locale.ROOT).replaceAll("[^\\p{L}\\p{N}]+", " ").trim();
    }

    static List<Result> parseGestdownSubtitles(byte[] bytes) throws JSONException {
        JSONObject root = new JSONObject(new String(bytes, StandardCharsets.UTF_8));
        JSONArray subs = root.optJSONArray("matchingSubtitles");
        List<Result> out = new ArrayList<>();
        if (subs == null) return out;
        Set<String> seen = new HashSet<>();
        for (int i = 0; i < subs.length(); i++) {
            JSONObject s = subs.optJSONObject(i);
            if (s == null) continue;
            if (s.has("completed") && !s.optBoolean("completed", true)) continue;
            String id = s.optString("subtitleId", "").trim();
            String uri = s.optString("downloadUri", "").trim();
            String url;
            if (uri.startsWith(SCHEME_HTTPS)) url = uri;
            else if (uri.startsWith("/")) url = httpsUrl(HOST_GD, uri);
            else if (!id.isEmpty() && id.matches("[A-Za-z0-9-]+")) url = httpsUrl(HOST_GD, "/subtitles/download/" + id);
            else continue;
            if (!validGestdownUrl(url) || !seen.add(url)) continue;
            String rawLang = s.optString("language", "english");
            String version = s.optString("version", "").trim();
            String lang = normalizeLang(rawLang);
            boolean trad = isTraditionalChinese(rawLang, version);
            out.add(new Result(GD, id.isEmpty() ? String.valueOf(url.hashCode()) : id, version, url, lang, trad, 0));
        }
        return out;
    }

    static List<Result> parseSubdl(byte[] bytes) throws JSONException {
        JSONObject root = new JSONObject(new String(bytes, StandardCharsets.UTF_8));
        if (!root.optBoolean("status", false)) return Collections.emptyList();
        JSONArray subs = root.optJSONArray("subtitles");
        List<Result> out = new ArrayList<>();
        if (subs == null) return out;
        Set<String> seen = new HashSet<>();
        for (int i = 0; i < subs.length() && out.size() < 25; i++) {
            JSONObject s = subs.optJSONObject(i);
            if (s == null) continue;
            String rawUrl = s.optString("url", "").trim();
            if (rawUrl.isEmpty()) continue;
            String url = rawUrl.startsWith(SCHEME_HTTPS) ? rawUrl
                    : rawUrl.startsWith("/") ? httpsUrl(HOST_SD_DL, rawUrl)
                    : httpsUrl(HOST_SD_DL, "/" + rawUrl);
            if (!validSubdlUrl(url) || !seen.add(url)) continue;
            String rawLang = s.optString("lang", "");
            if (rawLang.isEmpty()) rawLang = s.optString("language", "");
            String title = s.optString("release_name", "").trim();
            if (title.isEmpty()) title = s.optString("name", "").trim();
            String lang = normalizeLang(rawLang);
            boolean trad = isTraditionalChinese(rawLang, title);
            String id = String.valueOf(url.hashCode());
            out.add(new Result(SD, id, title, url, lang, trad, 0));
        }
        return out;
    }

    static String parseSubsourceMovieId(byte[] bytes, int season) throws JSONException {
        JSONObject root = new JSONObject(new String(bytes, StandardCharsets.UTF_8));
        if (!root.optBoolean("success", false)) return null;
        JSONArray data = root.optJSONArray("data");
        if (data == null || data.length() == 0) return null;
        String fallback = null;
        for (int i = 0; i < data.length(); i++) {
            JSONObject item = data.optJSONObject(i);
            if (item == null) continue;
            String id = item.optString("movieId", "").trim();
            if (id.isEmpty()) continue;
            if (fallback == null) fallback = id;
            if (season > 0 && item.optInt("season", -1) == season) return id;
        }
        return fallback;
    }

    static List<Result> parseSubsourceSubtitles(byte[] bytes) throws JSONException {
        JSONObject root = new JSONObject(new String(bytes, StandardCharsets.UTF_8));
        if (!root.optBoolean("success", false)) return Collections.emptyList();
        JSONArray data = root.optJSONArray("data");
        List<Result> out = new ArrayList<>();
        if (data == null) return out;
        Set<String> seen = new HashSet<>();
        for (int i = 0; i < data.length() && out.size() < 25; i++) {
            JSONObject s = data.optJSONObject(i);
            if (s == null) continue;
            String subId = s.optString("subtitleId", "").trim();
            if (subId.isEmpty() || !subId.matches("[A-Za-z0-9_-]+")) continue;
            String url = httpsUrl(HOST_SS_API, "/api/v1/subtitles/" + subId + "/download");
            if (!validSubsourceUrl(url) || !seen.add(url)) continue;
            String rawLang = s.optString("language", "");
            String title = extractSubsourceRelease(s);
            String lang = normalizeLang(rawLang);
            boolean trad = isTraditionalChinese(rawLang, title);
            out.add(new Result(SS, subId, title, url, lang, trad, 0));
        }
        return out;
    }

    private static String extractSubsourceRelease(JSONObject s) {
        Object rel = s.opt("releaseInfo");
        if (rel instanceof JSONArray) {
            JSONArray arr = (JSONArray) rel;
            if (arr.length() > 0) return arr.optString(0, "").trim();
        } else if (rel instanceof String) {
            return ((String) rel).trim();
        }
        return s.optString("releaseName", "").trim();
    }

    // =========================================================================
    // URL whitelists (HTTPS-only, strict host/path checks)
    // =========================================================================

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
                    && HOST_XL_SUB.equalsIgnoreCase(u.getHost())
                    && path != null && path.toLowerCase(Locale.ROOT).matches(".*\\.(srt|ass|ssa)$");
        } catch (IllegalArgumentException e) {
            return false;
        }
    }

    static boolean validPodnapisiUrl(String raw) {
        try {
            URI u = URI.create(raw);
            String host = u.getHost();
            String path = u.getPath();
            return "https".equalsIgnoreCase(u.getScheme()) && u.getUserInfo() == null && host != null
                    && (HOST_PN.equalsIgnoreCase(host) || "podnapisi.net".equalsIgnoreCase(host))
                    && path != null && path.startsWith("/subtitles/") && path.endsWith("/download");
        } catch (IllegalArgumentException e) {
            return false;
        }
    }

    static boolean validGestdownUrl(String raw) {
        try {
            URI u = URI.create(raw);
            String host = u.getHost();
            String path = u.getPath();
            return "https".equalsIgnoreCase(u.getScheme()) && u.getUserInfo() == null && host != null
                    && (HOST_GD.equalsIgnoreCase(host) || HOST_GD_ALT.equalsIgnoreCase(host))
                    && path != null && path.startsWith("/subtitles/download/");
        } catch (IllegalArgumentException e) {
            return false;
        }
    }

    static boolean validSubdlUrl(String raw) {
        try {
            URI u = URI.create(raw);
            String host = u.getHost();
            return "https".equalsIgnoreCase(u.getScheme()) && u.getUserInfo() == null && host != null
                    && (HOST_SD_DL.equalsIgnoreCase(host) || host.toLowerCase(Locale.ROOT).endsWith(".subdl.com"));
        } catch (IllegalArgumentException e) {
            return false;
        }
    }

    static boolean validSubsourceUrl(String raw) {
        try {
            URI u = URI.create(raw);
            String host = u.getHost();
            String path = u.getPath();
            return "https".equalsIgnoreCase(u.getScheme()) && u.getUserInfo() == null && host != null
                    && HOST_SS_API.equalsIgnoreCase(host)
                    && path != null && path.startsWith("/api/v1/subtitles/") && path.endsWith("/download");
        } catch (IllegalArgumentException e) {
            return false;
        }
    }

    static boolean validUrlForProvider(String provider, String url) {
        if (OS.equals(provider)) return validOpenSubtitlesUrl(url);
        if (XL.equals(provider)) return validXunleiUrl(url);
        if (PN.equals(provider)) return validPodnapisiUrl(url);
        if (GD.equals(provider)) return validGestdownUrl(url);
        if (SD.equals(provider)) return validSubdlUrl(url);
        if (SS.equals(provider)) return validSubsourceUrl(url);
        return false;
    }

    // =========================================================================
    // Download & ZIP extraction
    // =========================================================================

    /** Backwards-compatible keyless download (no ZIP cache). */
    static String download(Result r) throws IOException {
        return download(r, Keys.EMPTY, 0, 0, null);
    }

    /** Downloads without local ZIP cache. */
    static String download(Result r, Keys keys, int season, int episode) throws IOException {
        return download(r, keys, season, episode, null);
    }

    /** Stable local cache filename for a downloaded season-pack / subtitle ZIP URL. */
    static File zipCacheFile(File cacheDir, String url) {
        if (cacheDir == null || url == null || url.isEmpty()) return null;
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(url.getBytes(StandardCharsets.UTF_8));
            StringBuilder hex = new StringBuilder(16);
            for (int i = 0; i < 8; i++) hex.append(String.format(Locale.ROOT, "%02x", digest[i] & 0xFF));
            return new File(cacheDir, "zip_" + hex + ".zip");
        } catch (Exception e) {
            return new File(cacheDir, "zip_" + Integer.toHexString(url.hashCode()) + ".zip");
        }
    }

    /**
     * Downloads, caches season-pack ZIPs locally in {@code cacheDir} (reusing cached ZIPs across episodes
     * without re-downloading or spending SubDL daily download quota), unzips, and normalizes to UTF-8.
     */
    static String download(Result r, Keys keys, int season, int episode, File cacheDir) throws IOException {
        if (r == null || !validUrlForProvider(r.provider, r.url)) {
            throw new IOException("無效的字幕網址");
        }
        File cachedZip = zipCacheFile(cacheDir, r.url);
        if (cachedZip != null && cachedZip.isFile() && cachedZip.length() >= 4) {
            try {
                byte[] cachedBytes = Files.readAllBytes(cachedZip.toPath());
                if (isZip(cachedBytes)) {
                    cachedZip.setLastModified(System.currentTimeMillis());
                    byte[] extracted = extractSubtitleFromZip(cachedBytes, season, episode);
                    if (extracted == null) throw new IOException("No matching episode subtitle in ZIP archive");
                    return decodeText(extracted, langHintForResult(r));
                }
            } catch (IOException ignored) {
                // Corrupted or incomplete cached ZIP: re-download cleanly
                cachedZip.delete();
            }
        }
        Keys k = keys == null ? Keys.EMPTY : keys;
        String authName = null;
        String authVal = null;
        if (SS.equals(r.provider) && k.hasSubsource()) {
            authName = "X-API-Key";
            authVal = k.subsource;
        } else if (SD.equals(r.provider) && k.hasSubdl()) {
            authName = "x-api-key";
            authVal = k.subdl;
        }
        byte[] bytes = getBytes(r.url, 8000, 15000, authName, authVal);
        if (isZip(bytes)) {
            if (cachedZip != null) {
                File tmp = new File(cachedZip.getPath() + "." + Thread.currentThread().getId() + "." + System.nanoTime() + ".tmp");
                try {
                    Files.write(tmp.toPath(), bytes);
                    Files.move(tmp.toPath(), cachedZip.toPath(), StandardCopyOption.REPLACE_EXISTING);
                } catch (IOException ignored) {
                    // Best-effort cache write
                } finally {
                    if (tmp.exists()) tmp.delete();
                }
            }
            bytes = extractSubtitleFromZip(bytes, season, episode);
            if (bytes == null) throw new IOException("No matching episode subtitle in ZIP archive");
        }
        return decodeText(bytes, langHintForResult(r));
    }

    private static String langHintForResult(Result r) {
        if (r == null) return null;
        if ("zh".equals(r.lang)) return r.traditional ? "zh-TW" : "zh-CN";
        return r.lang;
    }

    static boolean isZip(byte[] bytes) {
        return bytes != null && bytes.length >= 4
                && bytes[0] == 'P' && bytes[1] == 'K' && bytes[2] == 3 && bytes[3] == 4;
    }

    /**
     * Extracts the best subtitle entry (.srt/.vtt/.ass/.ssa) from a ZIP archive.
     * Matches SxxExx / SxE / NxNN when season & episode are known, with strict size caps.
     */
    static byte[] extractSubtitleFromZip(byte[] zipBytes, int season, int episode) throws IOException {
        Pattern epPat = (season > 0 && episode > 0)
                ? Pattern.compile("(?i)(?:s0*" + season + "[\\s._-]*e0*" + episode + "(?!\\d)|\\b" + season + "x0*" + episode + "\\b)")
                : null;
        byte[] best = null;
        int bestScore = Integer.MIN_VALUE;
        int entries = 0;
        int subFiles = 0;
        boolean epMatched = false;
        int totalRead = 0;

        try (ZipInputStream zis = new ZipInputStream(new ByteArrayInputStream(zipBytes), StandardCharsets.ISO_8859_1)) {
            ZipEntry entry;
            while ((entry = zis.getNextEntry()) != null && entries++ < MAX_ZIP_ENTRIES) {
                if (entry.isDirectory()) continue;
                String name = entry.getName();
                if (name == null) continue;
                String lower = name.toLowerCase(Locale.ROOT);
                if (lower.contains("__macosx/") || lower.substring(lower.lastIndexOf('/') + 1).startsWith("._")) continue;
                int extRank = lower.endsWith(".srt") ? 30
                        : lower.endsWith(".vtt") ? 20
                        : (lower.endsWith(".ass") || lower.endsWith(".ssa")) ? 10 : -1;
                if (extRank < 0) continue;

                ByteArrayOutputStream bos = new ByteArrayOutputStream();
                byte[] buf = new byte[8192];
                for (int n; (n = zis.read(buf)) > 0; ) {
                    totalRead += n;
                    if (bos.size() + n > MAX_BYTES || totalRead > MAX_ZIP_TOTAL_BYTES) {
                        throw new IOException("Subtitle archive too large");
                    }
                    bos.write(buf, 0, n);
                }
                byte[] data = bos.toByteArray();
                if (data.length == 0) continue;
                subFiles++;

                int s = extRank;
                if (epPat != null && epPat.matcher(name).find()) {
                    s += 1000;
                    epMatched = true;
                }
                // Prefer non-tiny files (avoid 100-byte readme/forced stubs)
                s += Math.min(20, data.length / 2048);
                if (s > bestScore) {
                    bestScore = s;
                    best = data;
                }
            }
        }
        // B11: When episode is known and ZIP has multiple subtitle files with no episode match, never pick a wrong episode
        if (epPat != null && subFiles > 1 && !epMatched) return null;
        if (best == null) throw new IOException("No subtitle file found in ZIP archive");
        return best;
    }

    /** Shared encoding decoder: BOM -> strict UTF-8 -> language charset -> Big5/GB18030 heuristic -> windows-1252. */
    static String decodeText(byte[] bytes, boolean traditional) throws IOException {
        return decodeText(bytes, traditional ? "zh-TW" : "zh-CN");
    }

    static String decodeText(byte[] bytes, String langHint) {
        return SubtitleEncoding.decode(bytes, langHint);
    }

    // =========================================================================
    // Language normalization & ranking
    // =========================================================================

    static String normalizeLang(String raw) {
        if (raw == null) return "und";
        String c = raw.trim().toLowerCase(Locale.ROOT);
        if (c.isEmpty()) return "und";
        if (c.contains("chinese") || c.contains("cantonese") || c.contains("mandarin")
                || c.startsWith("zh") || c.startsWith("chi") || c.startsWith("zho")
                || c.startsWith("cmn") || c.startsWith("yue") || c.startsWith("cht") || c.startsWith("chs")) return "zh";
        if (c.startsWith("en") || c.contains("english")) return "en";
        if (c.startsWith("ja") || c.startsWith("jp") || c.contains("japanese")) return "ja";
        if (c.startsWith("ko") || c.contains("korean")) return "ko";
        if (c.startsWith("fr") || c.contains("french")) return "fr";
        if (c.startsWith("de") || c.startsWith("ger") || c.contains("german")) return "de";
        if (c.startsWith("es") || c.startsWith("spa") || c.contains("spanish")) return "es";
        if (c.startsWith("pt") || c.startsWith("por") || c.startsWith("pob") || c.contains("portuguese") || c.contains("brazil")) return "pt";
        if (c.startsWith("it") || c.contains("italian")) return "it";
        if (c.startsWith("ru") || c.contains("russian")) return "ru";
        if (c.startsWith("ar") || c.contains("arabic")) return "ar";
        if (c.startsWith("th") || c.contains("thai")) return "th";
        if (c.startsWith("vi") || c.contains("vietnamese")) return "vi";
        if (c.startsWith("id") || c.startsWith("ind") || c.contains("indonesian")) return "id";
        if (c.startsWith("tr") || c.startsWith("tur") || c.contains("turkish")) return "tr";
        if (c.startsWith("pl") || c.startsWith("pol") || c.contains("polish")) return "pl";
        if (c.startsWith("nl") || c.startsWith("nld") || c.startsWith("dut") || c.contains("dutch")) return "nl";
        if (c.startsWith("hi") || c.contains("hindi")) return "hi";
        if (c.startsWith("cs") || c.startsWith("ces") || c.startsWith("cze") || c.contains("czech")) return "cs";
        if (c.startsWith("uk") || c.startsWith("ukr") || c.contains("ukrainian")) return "uk";
        return Pick.lang(c);
    }

    private static boolean isTraditionalChinese(String rawLang, String title) {
        String l = rawLang == null ? "" : rawLang.toLowerCase(Locale.ROOT);
        if (l.equals("zht") || l.contains("tw") || l.contains("hk") || l.contains("hant")
                || l.contains("cht") || l.contains("traditional") || l.contains("big5") || l.contains("繁")) {
            return true;
        }
        String t = title == null ? "" : title;
        return t.matches("(?i).*(cht|hant|big5|zh-tw|zh-hk|繁).*");
    }

    private static String gestdownLangParam(String lang) {
        if (lang == null) return "english";
        switch (lang) {
            case "en": return "english";
            case "zh": return "chinese";
            case "ja": return "japanese";
            case "ko": return "korean";
            case "fr": return "french";
            case "de": return "german";
            case "es": return "spanish";
            case "pt": return "portuguese";
            case "it": return "italian";
            case "ru": return "russian";
            case "ar": return "arabic";
            case "th": return "thai";
            case "vi": return "vietnamese";
            case "id": return "indonesian";
            case "tr": return "turkish";
            case "pl": return "polish";
            case "nl": return "dutch";
            case "hi": return "hindi";
            case "cs": return "czech";
            case "uk": return "ukrainian";
            default: return "english";
        }
    }


    private static String wantedLang(String show, String audio) {
        if (show == null || show.isEmpty() || show.startsWith("zh") || "both".equals(show)) return "zh";
        if ("src".equals(show)) return normalizeLang(audio);
        if (show.startsWith("pt")) return "pt";
        return normalizeLang(show);
    }

    /** Orders candidates by target language fit, provider reliability, and duration match. */
    static void rank(List<Result> list, String show, String audio, long videoDuration) {
        final String target = wantedLang(show, audio);
        final boolean preferSimp = "zh-CN".equals(show);
        Collections.sort(list, Comparator.comparingInt(r -> score(r, target, preferSimp, videoDuration)));
    }

    private static int score(Result r, String wanted, boolean preferSimp, long videoDuration) {
        int s = 0;
        if (wanted.equals(r.lang)) {
            if ("zh".equals(wanted)) s += (preferSimp ? !r.traditional : r.traditional) ? 0 : 10;
        } else if ("zh".equals(r.lang)) {
            s += (preferSimp ? !r.traditional : r.traditional) ? 30 : 40;
        } else if ("en".equals(r.lang)) {
            s += 60;
        } else {
            s += 100;
        }
        // Prefer exact IMDb-matched sources (OS/SubDL/SubSource) > series-matched (Subvault) > Podnapisi > fuzzy Xunlei
        if (GD.equals(r.provider)) s += 2;
        else if (PN.equals(r.provider)) s += 3;
        else if (XL.equals(r.provider)) s += 5;
        if (videoDuration > 0 && r.duration > 0) {
            long diffSec = Math.abs(r.duration - videoDuration) / 1000;
            s += (int) Math.min(25, diffSec / 10);
        }
        return s;
    }

    // =========================================================================
    // HTTP transport (HTTPS-only, strips auth headers across cross-host redirects)
    // =========================================================================

    private static String safeHost(String url) throws IOException {
        try {
            return URI.create(url).getHost();
        } catch (IllegalArgumentException e) {
            throw new IOException("Invalid URL", e);
        }
    }

    private static byte[] getBytes(String url, int connectMs, int readMs, String authHeader, String authValue) throws IOException {
        String current = url;
        String originHost = safeHost(url);
        for (int hop = 0; hop < 4; hop++) {
            if (current == null || !current.startsWith(SCHEME_HTTPS)) throw new IOException("HTTPS required");
            HttpURLConnection c = (HttpURLConnection) new URL(current).openConnection();
            try {
                c.setConnectTimeout(connectMs);
                c.setReadTimeout(readMs);
                c.setInstanceFollowRedirects(false);
                c.setRequestProperty("User-Agent", UA);
                c.setRequestProperty("Accept", "*/*");
                c.setRequestProperty("Accept-Encoding", "gzip");
                c.setRequestProperty("Connection", "close");
                String curHost = safeHost(current);
                if (authHeader != null && authValue != null && !authValue.isEmpty()
                        && originHost != null && originHost.equalsIgnoreCase(curHost)) {
                    c.setRequestProperty(authHeader, authValue);
                }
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
