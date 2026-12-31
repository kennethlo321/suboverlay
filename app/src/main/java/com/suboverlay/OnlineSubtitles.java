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
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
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
        return search(info, show, null, includeFallback, Keys.EMPTY, true);
    }

    /** Backwards-compatible search (unrestricted language fallback, e.g. manual search). */
    static List<Result> search(Info info, String show, boolean includeFallback, Keys keys) {
        return search(info, show, null, includeFallback, keys, true);
    }

    /**
     * Searches configured subtitle databases in parallel.
     * Primary pass: OpenSubtitles v3, Subvault/Gestdown (TV), SubDL (if key), SubSource (if key).
     * Fallback/manual pass: Podnapisi, Xunlei.
     */
    static List<Result> search(Info info, String show, String subLang, boolean includeFallback, Keys keys, boolean hasAi) {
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
        if (!includeFallback) {
            filterAutoLanguages(all, show, subLang, info.audio, hasAi);
        }
        rank(all, show, subLang, info.audio, info.duration);
        return all;
    }

    /**
     * Filters out online candidates whose duration wildly disagrees with the video, whose explicit
     * episode tag contradicts the video's episode, or (for title-based search providers) whose title
     * or release year does not match the video.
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
        if (titleSearched && !matchesReleaseYear(info, r.title)) return false;
        return true;
    }

    private static final Pattern RELEASE_YEAR_TOKEN = Pattern.compile(
            "(?:^|[^\\p{L}\\p{N}])((?:19|20)\\d{2})(?=$|[^\\p{L}\\p{N}])");
    private static final Pattern PAREN_YEAR_TOKEN = Pattern.compile(
            "[(\\[]((?:19|20)\\d{2})[)\\]]");

    /** Backwards-compatible alias for {@link #matchesReleaseYear(Info, String)}. */
    static boolean matchesMovieYear(Info info, String candidateTitle) {
        return matchesReleaseYear(info, candidateTitle);
    }

    /**
     * Validates explicit release years in title-searched candidates while ignoring year-like numbers
     * that belong to the title itself (e.g. 1917, 2012, Blade Runner 2049, Wonder Woman 1984, 1923).
     * <ul>
     *   <li>Movies: candidate year must be within +-1 year of {@code Info.year}.</li>
     *   <li>Series: candidate year must not be more than 1 year earlier than {@code Info.year}
     *       (later years are kept since they may indicate a later season's air year).</li>
     *   <li>Candidates with no explicit year are kept.</li>
     * </ul>
     */
    static boolean matchesReleaseYear(Info info, String candidateTitle) {
        if (info == null || info.year <= 0) return true;
        if (candidateTitle == null || candidateTitle.trim().isEmpty()) return true;
        boolean isSeries = info.season > 0 || info.episode > 0;

        String clean = candidateTitle.replaceAll("(?i)\\.(?:srt|ass|ssa|vtt|sub|zip)$", "");
        List<String> knownTitles = new ArrayList<>();
        Set<String> seenNorm = new HashSet<>();
        for (String rawTitle : new String[] { info.seriesName, info.name, info.originalTitle }) {
            if (rawTitle == null || rawTitle.trim().isEmpty()) continue;
            String n = normTitle(rawTitle);
            if (!n.isEmpty() && seenNorm.add(n)) knownTitles.add(rawTitle.trim());
        }
        knownTitles.sort((a, b) -> Integer.compare(b.length(), a.length()));

        Set<Integer> titleYears = new HashSet<>();
        boolean strippedTitle = false;
        String masked = clean;
        for (String t : knownTitles) {
            List<String> tokens = splitTitleTokenList(t);
            if (tokens.isEmpty()) continue;
            for (String tok : tokens) {
                if (tok.matches("(?:19|20)\\d{2}")) {
                    try { titleYears.add(Integer.parseInt(tok)); } catch (NumberFormatException ignored) {}
                }
            }
            StringBuilder rx = new StringBuilder("(?iu)(?:^|[^\\p{L}\\p{N}])");
            for (int i = 0; i < tokens.size(); i++) {
                if (i > 0) rx.append("[^\\p{L}\\p{N}]+");
                rx.append(Pattern.quote(tokens.get(i)));
            }
            rx.append("(?=$|[^\\p{L}\\p{N}])");
            Pattern titlePat = Pattern.compile(rx.toString());
            Matcher tm = titlePat.matcher(masked);
            if (tm.find()) {
                strippedTitle = true;
                boolean singleYearTitle = tokens.size() == 1 && tokens.get(0).matches("(?:19|20)\\d{2}");
                masked = singleYearTitle ? tm.replaceFirst(" ") : tm.replaceAll(" ");
            }
        }

        int maxYear = GenericMediaClient.maxValidReleaseYear();
        Set<Integer> parenYears = new HashSet<>();
        Matcher pm = PAREN_YEAR_TOKEN.matcher(masked);
        while (pm.find()) {
            int y = Integer.parseInt(pm.group(1));
            if (y >= 1900 && y <= maxYear) parenYears.add(y);
        }

        List<Integer> explicitYears = new ArrayList<>();
        Matcher ym = RELEASE_YEAR_TOKEN.matcher(masked);
        while (ym.find()) {
            int y = Integer.parseInt(ym.group(1));
            if (y < 1900 || y > maxYear) continue;
            if (!strippedTitle && titleYears.contains(y) && !parenYears.contains(y)) continue;
            explicitYears.add(y);
        }

        if (explicitYears.isEmpty()) return true;
        for (int y : explicitYears) {
            if (isSeries) {
                if (y >= info.year - 1) return true;
            } else {
                if (Math.abs(y - info.year) <= 1) return true;
            }
        }
        return false;
    }

    private static List<String> splitTitleTokenList(String s) {
        List<String> out = new ArrayList<>();
        if (s == null) return out;
        for (String p : s.toLowerCase(Locale.ROOT).split("[^\\p{L}\\p{N}]+")) {
            if (!p.isEmpty()) out.add(p);
        }
        return out;
    }

    /** Rejects candidates whose known duration differs by more than max(2 min, 25% of video duration). */
    static boolean matchesDuration(long videoDurMs, long subDurMs) {
        if (videoDurMs <= 0 || subDurMs <= 0) return true;
        long maxDiff = Math.max(120_000L, Math.round(videoDurMs * 0.25));
        return Math.abs(videoDurMs - subDurMs) <= maxDiff;
    }

    private static final Pattern EPISODE_TAG_CHECK = Pattern.compile(
            "(?i)(?:(?<![A-Za-z0-9])S(\\d{1,2})\\s*[._-]?\\s*E(\\d{1,3})(?![A-Za-z0-9])"
            + "|(?<![A-Za-z0-9])(\\d{1,2})x(\\d{1,3})(?![A-Za-z0-9])"
            + "|[\\[\\(]\\s*(\\d{1,2})\\.(\\d{1,3})\\s*[\\]\\)])");

    /** If both the video and the subtitle filename specify season/episode, they must agree. */
    static boolean matchesEpisodeTag(Info info, String candidateTitle) {
        if (info == null || info.season <= 0 || info.episode <= 0 || candidateTitle == null || candidateTitle.isEmpty()) {
            return true;
        }
        Matcher m = EPISODE_TAG_CHECK.matcher(candidateTitle);
        if (!m.find()) return true;
        int s = Integer.parseInt(m.group(1) != null ? m.group(1) : (m.group(3) != null ? m.group(3) : m.group(5)));
        int e = Integer.parseInt(m.group(2) != null ? m.group(2) : (m.group(4) != null ? m.group(4) : m.group(6)));
        return s == info.season && e == info.episode;
    }

    private static final Pattern SUB_FILE_EXT = Pattern.compile(
            "(?i)\\.(?:srt|ass|ssa|vtt|sub|idx|sup|zip|rar)$");
    private static final Pattern VIDEO_FILE_EXT = Pattern.compile(
            "(?i)\\.(?:mkv|mp4|avi|mov|m4v|webm|ts|m2ts|wmv|flv)(?:_\\d{6,})?$");
    private static final Pattern TRAILING_TIMESTAMP = Pattern.compile("_\\d{8,}$");
    private static final Pattern LEADING_BRACKET_GROUP = Pattern.compile(
            "^\\s*(?:\\[[^\\]]*\\]|【[^】]*】)\\s*");
    private static final Pattern LEADING_INDEX_PREFIX = Pattern.compile(
            "^\\s*\\d{1,3}\\s*[.\\-_、）)]\\s*(.+)$");

    private static final Pattern EPISODE_CUT = Pattern.compile(
            "(?i)(?:"
            + "(?<![A-Za-z0-9])[\\[\\(]?S\\d{1,2}[\\s._-]*E\\d{1,3}(?![A-Za-z0-9])"
            + "|(?<![A-Za-z0-9])[\\[\\(]?\\d{1,2}x\\d{1,3}(?![A-Za-z0-9])"
            + "|[\\[\\(]\\s*\\d{1,2}\\.\\d{1,3}\\s*[\\]\\)]"
            + "|(?<![A-Za-z0-9])[\\[\\(]?(?:E\\d{1,3}|Ep\\.?\\s*\\d{1,3}|Episode[\\s._-]*\\d{1,3})(?![A-Za-z0-9])"
            + "|(?<![A-Za-z0-9])[\\[\\(]?(?:Season[\\s._-]*\\d{1,2}|S\\d{2})(?![A-Za-z0-9])"
            + "|(?<![A-Za-z0-9])\\d{1,2}of\\d{1,2}(?![A-Za-z0-9])"
            + "|第\\s*(?:\\d{1,3}|[一二三四五六七八九十零〇兩两百]{1,4})\\s*[季期集話话回]"
            + "|시즌\\s*\\d{1,2}"
            + "|(?<![0-9])(?:제\\s*)?\\d{1,3}\\s*화(?![\\p{L}\\p{N}])"
            + ")");

    private static final Pattern RELEASE_OR_LANG_CUT = Pattern.compile(
            "(?i)(?:"
            + "(?<![A-Za-z0-9])[\\[\\(]?(?:"
            + "2160p|1080[pi]|720[pi]|576[pi]|480[pi]|360p|4k|uhd|fhd"
            + "|blu-?ray|bdrip|brrip|bdremux|remux|web-?dl|web-?rip|webhd"
            + "|hdtv|pdtv|sdtv|dvdrip|dvdscr|dvd|hdrip|tvrip|camrip|hdcam|telesync"
            + "|amzn|dsnp|hmax|atvp"
            + "|x264|x265|h\\.?264|h\\.?265|hevc|avc|xvid|divx|av1|vc-?1|10bit|8bit"
            + "|hdr10\\+?|hdr|dovi|dolby[\\s._-]?vision"
            + "|aac\\d?(?:\\.\\d)?|ac3|eac3|ddp?\\d?(?:\\.\\d)?|dts(?:-?hd)?|truehd|atmos|flac|mp3|opus|lpcm"
            + "|repack|rerip|3d|hsbs|imax|remastered|directors?[\\s._-]?cut"
            + "|chs(?:[&._+\\-]?eng)?|cht(?:[&._+\\-]?eng)?|eng[&._+\\-]?(?:chs|cht)"
            + "|hans|hant|big5|gbk?|zht|zhs|zho|zh-?tw|zh-?cn|zh-?hk|eng|jpn|kor|sdh|bilingual"
            + ")(?![A-Za-z0-9])"
            + "|(?:双语|雙語|简英|繁英|中英|简中|繁中|简体|繁體|中字|特效字幕|国英|國英|三声轨|三聲軌)"
            + ")");

    private static final Pattern TRAILING_AMBIGUOUS_LANG = Pattern.compile(
            "(?i)^(.*?\\S)[\\s._\\-\\[\\(]+(?:english|chinese|japanese|korean|french|german|spanish|portuguese|italian|russian|arabic|thai|vietnamese|indonesian|turkish|polish|dutch|hindi|czech|ukrainian|forced|cc)[\\]\\)]*$");

    private static final Pattern TRAILING_COUNTRY_CODE = Pattern.compile(
            "(?i)^(.*?\\S)(?:[\\s._\\-]+(?:[\\(\\[]\\s*(?:US|UK|AU)\\s*[\\)\\]]|(?:US|UK|AU))|\\s*[\\(\\[]\\s*(?:US|UK|AU)\\s*[\\)\\]])$");

    private static final Pattern TRAILING_BARE_EP = Pattern.compile(
            "^(.*?\\S)[\\s._\\-]+(\\d{2,3})$");

    private static final Pattern TRAILING_PAREN_YEAR = Pattern.compile(
            "^(.*?\\S)\\s*\\(\\s*((?:19|20)\\d{2})\\s*\\)$");

    private static final Pattern COMBINING_LATIN_DIACRITICS = Pattern.compile("[\\u0300-\\u036F]+");

    private static final Pattern SEQ_DECIMAL = Pattern.compile("(?<![0-9A-Za-z])([12]\\.\\d)(?![0-9A-Za-z])");
    private static final Pattern SEQ_SMALL_INT = Pattern.compile("(?<![0-9A-Za-z])([2-9])(?![0-9A-Za-z])");
    private static final Pattern SEQ_ROMAN = Pattern.compile(
            "(?i)(?<![\\p{L}\\p{N}])(ii|iii|iv|vi|vii|viii|ix)(?![\\p{L}\\p{N}])");
    private static final Pattern SEQ_PART = Pattern.compile(
            "(?i)(?<![\\p{L}\\p{N}])(?:part|pt\\.?)\\s*[._-]?\\s*(two|three|four|five|six|seven|eight|nine|ii|iii|iv|v|vi|vii|viii|ix|[2-9])(?![\\p{L}\\p{N}])");
    private static final Pattern SEQ_CJK_BU = Pattern.compile("第\\s*([二三四五六七八九])\\s*[部集]");

    private static final Map<String, String> ROMAN_TO_ARABIC = new HashMap<>();
    private static final Map<String, String> WORD_TO_ARABIC = new HashMap<>();
    static {
        ROMAN_TO_ARABIC.put("i", "1");
        ROMAN_TO_ARABIC.put("ii", "2");
        ROMAN_TO_ARABIC.put("iii", "3");
        ROMAN_TO_ARABIC.put("iv", "4");
        ROMAN_TO_ARABIC.put("v", "5");
        ROMAN_TO_ARABIC.put("vi", "6");
        ROMAN_TO_ARABIC.put("vii", "7");
        ROMAN_TO_ARABIC.put("viii", "8");
        ROMAN_TO_ARABIC.put("ix", "9");
        ROMAN_TO_ARABIC.put("x", "10");
        ROMAN_TO_ARABIC.put("xi", "11");
        ROMAN_TO_ARABIC.put("xii", "12");
        ROMAN_TO_ARABIC.put("xiii", "13");
        ROMAN_TO_ARABIC.put("xiv", "14");
        ROMAN_TO_ARABIC.put("xv", "15");

        WORD_TO_ARABIC.put("two", "2");
        WORD_TO_ARABIC.put("three", "3");
        WORD_TO_ARABIC.put("four", "4");
        WORD_TO_ARABIC.put("five", "5");
        WORD_TO_ARABIC.put("six", "6");
        WORD_TO_ARABIC.put("seven", "7");
        WORD_TO_ARABIC.put("eight", "8");
        WORD_TO_ARABIC.put("nine", "9");
        WORD_TO_ARABIC.put("二", "2");
        WORD_TO_ARABIC.put("三", "3");
        WORD_TO_ARABIC.put("四", "4");
        WORD_TO_ARABIC.put("五", "5");
        WORD_TO_ARABIC.put("六", "6");
        WORD_TO_ARABIC.put("七", "7");
        WORD_TO_ARABIC.put("八", "8");
        WORD_TO_ARABIC.put("九", "9");
    }

    /**
     * Strictly verifies that a title-searched subtitle filename belongs to the playing video.
     * Extracts the title portion (stripping extensions, leading group/index tags, episode markers,
     * release/language info, and years), normalizes titles, and supports bilingual script segments
     * and {@code @@} / {@code /} alternative names while rejecting sequel mismatches and missing
     * expected titles.
     */
    static boolean matchesTitle(Info info, String candidateTitle) {
        if (info == null || candidateTitle == null || candidateTitle.trim().isEmpty()) return false;

        List<String> expectedRaw = new ArrayList<>();
        addExpectedTitle(expectedRaw, info.seriesName);
        addExpectedTitle(expectedRaw, info.name);
        addExpectedTitle(expectedRaw, info.originalTitle);
        if (info.title != null && !info.title.trim().isEmpty()) {
            addExpectedTitle(expectedRaw, Info.plain(info.title));
            if (info.title.indexOf('|') >= 0) {
                addExpectedTitle(expectedRaw, firstTitlePart(info.title));
            }
        }
        if (expectedRaw.isEmpty()) return false;

        Set<String> expectedNorms = new HashSet<>();
        Set<String> expectedSequels = new HashSet<>();
        for (String raw : expectedRaw) {
            String n = normalizeTitle(raw);
            if (!n.isEmpty()) expectedNorms.add(n);
            expectedSequels.addAll(extractSequelMarkers(raw));
        }
        if (expectedNorms.isEmpty()) return false;

        boolean isSeries = info.season > 0 && info.episode > 0;
        String[] atParts = candidateTitle.split("@@");
        for (String atPart : atParts) {
            if (atPart == null || atPart.trim().isEmpty()) continue;
            if (matchesSingleCandidatePart(atPart, expectedNorms, expectedSequels, isSeries, info.season, info.episode)) {
                return true;
            }
        }
        return false;
    }

    private static void addExpectedTitle(List<String> out, String raw) {
        if (raw == null) return;
        String t = raw.trim();
        if (t.isEmpty()) return;
        out.add(t);
        Matcher py = TRAILING_PAREN_YEAR.matcher(t);
        if (py.matches()) {
            String withoutYear = py.group(1).trim();
            if (!withoutYear.isEmpty()) out.add(withoutYear);
        }
    }

    private static boolean matchesSingleCandidatePart(String raw, Set<String> expectedNorms,
            Set<String> expectedSequels, boolean isSeries, int season, int episode) {
        String cleaned = stripExtensions(raw);
        if (cleaned.isEmpty()) return false;
        cleaned = stripLeadingBrackets(cleaned);
        if (cleaned.isEmpty()) return false;

        List<String> baseVariants = new ArrayList<>(2);
        baseVariants.add(cleaned);
        Matcher idx = LEADING_INDEX_PREFIX.matcher(cleaned);
        if (idx.matches()) {
            String withoutIdx = stripLeadingBrackets(idx.group(1));
            if (!withoutIdx.isEmpty()) baseVariants.add(withoutIdx);
        }

        for (String variant : baseVariants) {
            String titleCore = cutEpisodeAndRelease(variant);
            if (titleCore.isEmpty()) continue;
            List<String> titleForms = buildTitleForms(titleCore, isSeries, season, episode);
            for (String form : titleForms) {
                if (matchesTitleForm(form, expectedNorms, expectedSequels)) return true;
            }
        }
        return false;
    }

    private static String stripExtensions(String s) {
        String cur = s.trim();
        for (int i = 0; i < 3; i++) {
            String next = SUB_FILE_EXT.matcher(cur).replaceFirst("");
            next = TRAILING_TIMESTAMP.matcher(next).replaceFirst("");
            next = VIDEO_FILE_EXT.matcher(next).replaceFirst("");
            next = next.trim();
            if (next.equals(cur)) break;
            cur = next;
        }
        return cur;
    }

    private static String stripLeadingBrackets(String s) {
        String cur = s.trim();
        while (true) {
            Matcher m = LEADING_BRACKET_GROUP.matcher(cur);
            if (!m.find()) break;
            String rest = cur.substring(m.end()).trim();
            if (rest.isEmpty()) break;
            cur = rest;
        }
        return trimSeparators(cur);
    }

    private static String cutEpisodeAndRelease(String s) {
        String cur = s;
        Matcher ep = EPISODE_CUT.matcher(cur);
        if (ep.find() && ep.start() > 0) {
            String before = trimSeparators(cur.substring(0, ep.start()));
            if (!before.isEmpty()) cur = before;
        }
        Matcher rel = RELEASE_OR_LANG_CUT.matcher(cur);
        if (rel.find() && rel.start() > 0) {
            String before = trimSeparators(cur.substring(0, rel.start()));
            if (!before.isEmpty()) cur = before;
        }
        return trimSeparators(cur);
    }

    private static List<String> buildTitleForms(String titleCore, boolean isSeries, int season, int episode) {
        LinkedHashSet<String> forms = new LinkedHashSet<>();
        forms.add(titleCore);

        // Strip trailing ambiguous language words (e.g. ".English", ".Forced") without breaking titles like "Johnny English"
        String langTrimmed = titleCore;
        for (int i = 0; i < 2; i++) {
            Matcher lm = TRAILING_AMBIGUOUS_LANG.matcher(langTrimmed);
            if (!lm.matches()) break;
            String before = trimSeparators(lm.group(1));
            if (before.isEmpty() || before.equals(langTrimmed)) break;
            langTrimmed = before;
            forms.add(langTrimmed);
        }

        // Strip release year (and anything after it) while keeping titles like "1917", "2012", "Wonder Woman 1984"
        List<String> snapshot = new ArrayList<>(forms);
        for (String f : snapshot) {
            String cut1 = cutAtReleaseYear(f);
            if (cut1 != null && !cut1.isEmpty()) {
                forms.add(cut1);
                String cut2 = cutAtReleaseYear(cut1);
                if (cut2 != null && !cut2.isEmpty()) forms.add(cut2);
            }
        }

        // Allow trailing country code (US, UK, AU) after the title
        snapshot = new ArrayList<>(forms);
        for (String f : snapshot) {
            Matcher cm = TRAILING_COUNTRY_CODE.matcher(f);
            if (cm.matches()) {
                String before = trimSeparators(cm.group(1));
                if (!before.isEmpty()) forms.add(before);
            }
        }

        // For series, allow a trailing bare episode number (e.g. "House of Cards.01.srt" for S01E01)
        if (isSeries) {
            snapshot = new ArrayList<>(forms);
            int combinedSe = season * 100 + episode;
            for (String f : snapshot) {
                Matcher bm = TRAILING_BARE_EP.matcher(f);
                if (bm.matches()) {
                    String numTok = bm.group(2);
                    try {
                        int val = Integer.parseInt(numTok);
                        if (val == episode || (season > 0 && val == combinedSe)) {
                            String before = trimSeparators(bm.group(1));
                            if (!before.isEmpty()) forms.add(before);
                        }
                    } catch (NumberFormatException ignored) {}
                }
            }
        }

        return new ArrayList<>(forms);
    }

    private static String cutAtReleaseYear(String s) {
        int maxYear = GenericMediaClient.maxValidReleaseYear();
        Matcher m = RELEASE_YEAR_TOKEN.matcher(s);
        int lastCut = -1;
        while (m.find()) {
            int y = Integer.parseInt(m.group(1));
            if (y < 1900 || y > maxYear) continue;
            int cutPos = m.start(1);
            if (cutPos > 0 && (s.charAt(cutPos - 1) == '(' || s.charAt(cutPos - 1) == '[')) {
                cutPos--;
            }
            String before = trimSeparators(s.substring(0, cutPos));
            if (!before.isEmpty()) lastCut = cutPos;
        }
        if (lastCut <= 0) return null;
        return trimSeparators(s.substring(0, lastCut));
    }

    private static boolean matchesTitleForm(String form, Set<String> expectedNorms, Set<String> expectedSequels) {
        String wholeNorm = normalizeTitle(form);
        if (!wholeNorm.isEmpty() && expectedNorms.contains(wholeNorm)) return true;

        // Handle "/" or "／" separated alternative names within the title portion
        if (form.indexOf('/') >= 0 || form.indexOf('／') >= 0) {
            String[] slashParts = form.split("[/／]+");
            List<String> nonEmpty = new ArrayList<>();
            for (String p : slashParts) {
                String t = trimSeparators(p);
                if (!t.isEmpty()) nonEmpty.add(t);
            }
            if (nonEmpty.size() >= 2) {
                for (int i = 0; i < nonEmpty.size(); i++) {
                    if (matchesSegmentOrWhole(nonEmpty.get(i), expectedNorms, expectedSequels)
                            && !hasConflictingSequelInSiblings(nonEmpty, i, expectedSequels)) {
                        return true;
                    }
                }
            }
        }

        return matchesScriptSegments(form, expectedNorms, expectedSequels);
    }

    private static boolean matchesSegmentOrWhole(String part, Set<String> expectedNorms, Set<String> expectedSequels) {
        String n = normalizeTitle(part);
        if (!n.isEmpty() && expectedNorms.contains(n)) return true;
        Matcher cm = TRAILING_COUNTRY_CODE.matcher(part);
        if (cm.matches()) {
            String withoutCountry = normalizeTitle(cm.group(1));
            if (!withoutCountry.isEmpty() && expectedNorms.contains(withoutCountry)) return true;
        }
        return matchesScriptSegments(part, expectedNorms, expectedSequels);
    }

    private static boolean matchesScriptSegments(String text, Set<String> expectedNorms, Set<String> expectedSequels) {
        List<String> segs = splitByScript(text);
        if (segs.size() < 2) return false;
        for (int i = 0; i < segs.size(); i++) {
            String seg = segs.get(i);
            String segNorm = normalizeTitle(seg);
            boolean matched = !segNorm.isEmpty() && expectedNorms.contains(segNorm);
            if (!matched) {
                Matcher cm = TRAILING_COUNTRY_CODE.matcher(seg);
                if (cm.matches()) {
                    String withoutCountry = normalizeTitle(cm.group(1));
                    matched = !withoutCountry.isEmpty() && expectedNorms.contains(withoutCountry);
                }
            }
            if (matched && !hasConflictingSequelInSiblings(segs, i, expectedSequels)) {
                return true;
            }
        }
        return false;
    }

    private static boolean hasConflictingSequelInSiblings(List<String> parts, int matchedIdx, Set<String> expectedSequels) {
        for (int j = 0; j < parts.size(); j++) {
            if (j == matchedIdx) continue;
            Set<String> siblingSequels = extractSequelMarkers(parts.get(j));
            for (String seq : siblingSequels) {
                if (!expectedSequels.contains(seq)) return true;
            }
        }
        return false;
    }

    private static Set<String> extractSequelMarkers(String s) {
        Set<String> out = new HashSet<>();
        if (s == null || s.isEmpty()) return out;

        String masked = s;
        Matcher dm = SEQ_DECIMAL.matcher(masked);
        StringBuffer sb = new StringBuffer();
        while (dm.find()) {
            out.add(dm.group(1));
            dm.appendReplacement(sb, " ");
        }
        dm.appendTail(sb);
        masked = sb.toString();

        Matcher im = SEQ_SMALL_INT.matcher(masked);
        while (im.find()) out.add(im.group(1));

        Matcher rm = SEQ_ROMAN.matcher(masked);
        while (rm.find()) {
            String mapped = ROMAN_TO_ARABIC.get(rm.group(1).toLowerCase(Locale.ROOT));
            if (mapped != null) out.add(mapped);
        }

        Matcher pm = SEQ_PART.matcher(masked);
        while (pm.find()) {
            String raw = pm.group(1).toLowerCase(Locale.ROOT);
            String mapped = WORD_TO_ARABIC.get(raw);
            if (mapped == null) mapped = ROMAN_TO_ARABIC.get(raw);
            out.add(mapped != null ? mapped : raw);
        }

        Matcher cm = SEQ_CJK_BU.matcher(masked);
        while (cm.find()) {
            String mapped = WORD_TO_ARABIC.get(cm.group(1));
            if (mapped != null) out.add(mapped);
        }
        return out;
    }

    private static final int SCRIPT_NONE = 0;
    private static final int SCRIPT_CJK = 1;
    private static final int SCRIPT_LATIN = 2;
    private static final int SCRIPT_OTHER = 3;

    private static int scriptGroup(char ch) {
        if (!Character.isLetter(ch)) return SCRIPT_NONE;
        Character.UnicodeScript sc = Character.UnicodeScript.of(ch);
        if (sc == Character.UnicodeScript.HAN || sc == Character.UnicodeScript.HIRAGANA
                || sc == Character.UnicodeScript.KATAKANA || sc == Character.UnicodeScript.HANGUL) {
            return SCRIPT_CJK;
        }
        if (sc == Character.UnicodeScript.LATIN) return SCRIPT_LATIN;
        return SCRIPT_OTHER;
    }

    /**
     * Splits a bilingual title part into contiguous segments by script group (CJK vs Latin vs other),
     * attaching neutral digits to whichever adjacent title segment they belong to.
     */
    static List<String> splitByScript(String s) {
        List<String> out = new ArrayList<>();
        if (s == null || s.isEmpty()) return out;

        int curScript = SCRIPT_NONE;
        StringBuilder cur = new StringBuilder();
        StringBuilder pending = new StringBuilder();

        for (int i = 0; i < s.length(); i++) {
            char ch = s.charAt(i);
            int sg = scriptGroup(ch);
            if (sg == SCRIPT_NONE) {
                pending.append(ch);
                continue;
            }
            if (curScript == SCRIPT_NONE) {
                String pend = pending.toString();
                if (hasDigit(pend) && endsWithSeparator(pend)) {
                    String digitSeg = trimSeparators(pend);
                    if (!digitSeg.isEmpty()) out.add(digitSeg);
                } else {
                    cur.append(pend);
                }
                pending.setLength(0);
                cur.append(ch);
                curScript = sg;
            } else if (sg == curScript) {
                cur.append(pending).append(ch);
                pending.setLength(0);
            } else {
                String pend = pending.toString();
                pending.setLength(0);
                if (hasDigit(pend)) {
                    if (endsWithSeparator(pend)) {
                        int lastDig = lastDigitIndex(pend);
                        cur.append(pend, 0, lastDig + 1);
                        String finished = trimSeparators(cur.toString());
                        if (!finished.isEmpty()) out.add(finished);
                        cur.setLength(0);
                        cur.append(ch);
                    } else {
                        int firstDig = firstDigitIndex(pend);
                        String finished = trimSeparators(cur.toString());
                        if (!finished.isEmpty()) out.add(finished);
                        cur.setLength(0);
                        cur.append(pend, firstDig, pend.length()).append(ch);
                    }
                } else {
                    String finished = trimSeparators(cur.toString());
                    if (!finished.isEmpty()) out.add(finished);
                    cur.setLength(0);
                    cur.append(ch);
                }
                curScript = sg;
            }
        }
        if (pending.length() > 0 && hasDigit(pending.toString())) {
            cur.append(pending);
        }
        String last = trimSeparators(cur.toString());
        if (!last.isEmpty()) out.add(last);
        return out;
    }

    private static boolean hasDigit(String s) {
        for (int i = 0; i < s.length(); i++) {
            if (Character.isDigit(s.charAt(i))) return true;
        }
        return false;
    }

    private static int firstDigitIndex(String s) {
        for (int i = 0; i < s.length(); i++) {
            if (Character.isDigit(s.charAt(i))) return i;
        }
        return -1;
    }

    private static int lastDigitIndex(String s) {
        for (int i = s.length() - 1; i >= 0; i--) {
            if (Character.isDigit(s.charAt(i))) return i;
        }
        return -1;
    }

    private static boolean endsWithSeparator(String s) {
        if (s.isEmpty()) return false;
        char last = s.charAt(s.length() - 1);
        return !Character.isLetterOrDigit(last);
    }

    private static String trimSeparators(String s) {
        if (s == null || s.isEmpty()) return "";
        int start = 0;
        int end = s.length();
        while (start < end && isEdgeTrimChar(s.charAt(start))) start++;
        while (end > start && isEdgeTrimChar(s.charAt(end - 1))) end--;
        return s.substring(start, end);
    }

    private static boolean isEdgeTrimChar(char c) {
        return Character.isWhitespace(c) || c == '.' || c == '_' || c == '-' || c == '–' || c == '—'
                || c == ':' || c == ';' || c == ',' || c == '|' || c == '[' || c == ']' || c == '(' || c == ')'
                || c == '【' || c == '】' || c == '·' || c == '・';
    }

    /**
     * Normalizes a title for strict comparison: case-insensitive, Traditional->Simplified Chinese,
     * Latin diacritics folded (é -> e) while preserving Japanese dakuten and Korean Hangul,
     * "&" unified with "and", punctuation stripped, optional leading The/A/An removed,
     * and trailing Roman numeral converted to Arabic (last token only).
     */
    static String normalizeTitle(String s) {
        if (s == null) return "";
        String t = s.trim();
        if (t.isEmpty()) return "";
        if (containsHan(t)) {
            t = Traditional.toSimplified(t);
        }
        t = Normalizer.normalize(t, Normalizer.Form.NFKD);
        t = COMBINING_LATIN_DIACRITICS.matcher(t).replaceAll("");
        t = Normalizer.normalize(t, Normalizer.Form.NFC);
        t = t.toLowerCase(Locale.ROOT);
        t = t.replace("ø", "o").replace("ł", "l").replace("đ", "d")
                .replace("æ", "ae").replace("œ", "oe").replace("ß", "ss");
        t = t.replace("&", " and ");
        t = t.replace("'", "").replace("\u2019", "").replace("\u2018", "");

        String[] rawParts = t.split("[^\\p{L}\\p{N}]+");
        List<String> tokens = new ArrayList<>();
        for (String p : rawParts) {
            if (!p.isEmpty()) tokens.add(p);
        }
        if (tokens.isEmpty()) return "";

        if (tokens.size() > 1) {
            String first = tokens.get(0);
            if ("the".equals(first) || "a".equals(first) || "an".equals(first)) {
                tokens.remove(0);
            }
        }
        if (tokens.size() > 1) {
            int lastIdx = tokens.size() - 1;
            String arabic = ROMAN_TO_ARABIC.get(tokens.get(lastIdx));
            if (arabic != null) {
                tokens.set(lastIdx, arabic);
            }
        }

        StringBuilder sb = new StringBuilder();
        for (String tok : tokens) sb.append(tok);
        return sb.toString();
    }

    private static String normTitle(String s) {
        return s == null ? "" : s.toLowerCase(Locale.ROOT).replaceAll("[^\\p{L}\\p{N}]+", "");
    }

    private static boolean containsHan(String s) {
        for (int i = 0; i < s.length(); i++) {
            if (Character.UnicodeScript.of(s.charAt(i)) == Character.UnicodeScript.HAN) return true;
        }
        return false;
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
        if (!"english".equals(targetName) && out.isEmpty() && "bs".equals(wantedLang)) {
            try {
                String hrUrl = httpsUrl(HOST_GD, "/subtitles/get/" + showId + "/"
                        + info.season + "/" + info.episode + "/croatian");
                out.addAll(parseGestdownSubtitles(getBytes(hrUrl, 4500, 7000, null, null)));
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
        String norm = Pick.lang(c);
        return norm.isEmpty() ? "und" : norm;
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
            case "bg": return "bulgarian";
            case "bn": return "bengali";
            case "bs": return "bosnian";
            case "ca": return "catalan";
            case "da": return "danish";
            case "el": return "greek";
            case "et": return "estonian";
            case "fa": return "persian";
            case "fi": return "finnish";
            case "he": return "hebrew";
            case "hr": return "croatian";
            case "hu": return "hungarian";
            case "kk": return "kazakh";
            case "lt": return "lithuanian";
            case "lv": return "latvian";
            case "mk": return "macedonian";
            case "ms": return "malay";
            case "nb": return "norwegian";
            case "ro": return "romanian";
            case "sk": return "slovak";
            case "sl": return "slovenian";
            case "sq": return "albanian";
            case "sr": return "serbian";
            case "sv": return "swedish";
            case "ta": return "tamil";
            default: return "english";
        }
    }


    private static boolean isChineseMain(String show) {
        return show == null || show.isEmpty() || show.startsWith("zh") || "both".equals(show);
    }

    private static String normalizeKnownLang(String raw) {
        if (raw == null || raw.trim().isEmpty()) return "";
        String norm = normalizeLang(raw);
        return "und".equals(norm) ? "" : norm;
    }

    private static String wantedLang(String show, String audio) {
        if (isChineseMain(show)) return "zh";
        if ("src".equals(show)) return normalizeLang(audio);
        if (show.startsWith("pt")) return "pt";
        return normalizeLang(show);
    }

    private static String secondaryLang(String subLang, String audio) {
        if (subLang == null || subLang.trim().isEmpty() || "off".equals(subLang)) return "";
        if ("src".equals(subLang)) return normalizeKnownLang(audio);
        if (subLang.startsWith("zh")) return "zh";
        if (subLang.startsWith("pt")) return "pt";
        return normalizeKnownLang(subLang);
    }

    /**
     * In automatic mode without AI configured, restricts candidates to the user's main subtitle
     * language, configured secondary subtitle language, or English so non-Chinese users never
     * auto-display Chinese or other unrelated languages. Unchanged when main is "src" or AI is set.
     */
    static void filterAutoLanguages(List<Result> list, String show, String subLang, String audio, boolean hasAi) {
        if (list == null || list.isEmpty() || hasAi || "src".equals(show)) return;
        String mainWanted = wantedLang(show, audio);
        String subWanted = secondaryLang(subLang, audio);
        list.removeIf(r -> r == null || !isAllowedAutoLang(r.lang, mainWanted, subWanted));
    }

    private static boolean langMatchesOrBsFallback(String wanted, String candidate) {
        if (wanted == null || wanted.isEmpty() || "und".equals(wanted) || candidate == null || candidate.isEmpty()) {
            return false;
        }
        return wanted.equals(candidate) || ("bs".equals(wanted) && "hr".equals(candidate));
    }

    private static boolean isAllowedAutoLang(String candidateLang, String mainWanted, String subWanted) {
        if (candidateLang == null || candidateLang.isEmpty() || "und".equals(candidateLang)) return false;
        if (langMatchesOrBsFallback(mainWanted, candidateLang)) return true;
        if (langMatchesOrBsFallback(subWanted, candidateLang)) return true;
        return "en".equals(candidateLang);
    }

    /** Backwards-compatible ranking without a secondary subtitle language. */
    static void rank(List<Result> list, String show, String audio, long videoDuration) {
        rank(list, show, null, audio, videoDuration);
    }

    /** Orders candidates by target language fit, provider reliability, and duration match. */
    static void rank(List<Result> list, String show, String subLang, String audio, long videoDuration) {
        final String target = wantedLang(show, audio);
        final boolean chineseMain = isChineseMain(show);
        final boolean preferSimp = "zh-CN".equals(show);
        final String subTarget = secondaryLang(subLang, audio);
        final boolean preferSubSimp = "zh-CN".equals(subLang);
        final String audioLang = normalizeKnownLang(audio);
        Collections.sort(list, Comparator.comparingInt(
                r -> score(r, target, chineseMain, preferSimp, subTarget, preferSubSimp, audioLang, videoDuration)));
    }

    private static int score(Result r, String wanted, boolean chineseMain, boolean preferSimp,
            String subTarget, boolean preferSubSimp, String audioLang, long videoDuration) {
        int s = 0;
        if (chineseMain) {
            if ("zh".equals(r.lang)) {
                s += (preferSimp ? !r.traditional : r.traditional) ? 0 : 10;
            } else if ("en".equals(r.lang)) {
                s += 60;
            } else {
                s += 100;
            }
        } else {
            if (!wanted.isEmpty() && !"und".equals(wanted) && wanted.equals(r.lang)) {
                s += 0;
            } else if ("bs".equals(wanted) && "hr".equals(r.lang)) {
                s += 40;
            } else if (!subTarget.isEmpty() && subTarget.equals(r.lang)) {
                s += 80;
                if ("zh".equals(subTarget)) {
                    s += (preferSubSimp ? !r.traditional : r.traditional) ? 0 : 10;
                }
            } else if ("bs".equals(subTarget) && "hr".equals(r.lang)) {
                s += 120;
            } else if (!audioLang.isEmpty() && audioLang.equals(r.lang)) {
                s += 160;
            } else if ("en".equals(r.lang)) {
                s += 200;
            } else {
                s += 250;
            }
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
