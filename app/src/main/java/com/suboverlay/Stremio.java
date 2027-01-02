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

    interface LibraryFetcher {
        java.util.List<LibraryEntry> fetch(String authKey) throws IOException, JSONException;
    }

    interface CinemetaResolver {
        void resolve(SharedPreferences prefs, Info out);
    }

    interface Clock {
        long nowMs();
    }

    String authKey;
    SharedPreferences prefs;
    private final LibraryFetcher libraryFetcher;
    private final CinemetaResolver cinemetaResolver;
    private final Clock clock;
    private Info lastResolvedInfo;

    Stremio() {
        this(null, null, System::currentTimeMillis);
    }

    /** Package-private constructor for JVM unit tests without external network calls. */
    Stremio(LibraryFetcher libraryFetcher, CinemetaResolver cinemetaResolver) {
        this(libraryFetcher, cinemetaResolver, System::currentTimeMillis);
    }

    Stremio(LibraryFetcher libraryFetcher, CinemetaResolver cinemetaResolver, Clock clock) {
        this.libraryFetcher = libraryFetcher;
        this.cinemetaResolver = cinemetaResolver;
        this.clock = clock != null ? clock : System::currentTimeMillis;
    }

    private long nowMs() {
        return clock.nowMs();
    }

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
    static final long STRICT_SERIES_RECENT_MS = 10 * 60_000L;
    static final long CINEMETA_HIT_CACHE_TTL_MS = 30 * 60_000L;
    static final long CINEMETA_MISS_CACHE_TTL_MS = 10 * 60_000L;
    private static final int CINEMETA_CACHE_MAX_ENTRIES = 64;
    private static final java.util.regex.Pattern FOUR_DIGIT_YEAR = java.util.regex.Pattern.compile("(?:19|20)\\d{2}");

    private static String cachedAuthKey;
    private static long cachedAtMs;
    private static java.util.List<LibraryEntry> cachedItems;

    private static final class CinemetaCacheEntry {
        final boolean hit;
        final String imdb;
        final String name;
        final String originalTitle;
        final String seriesName;
        final int season;
        final int episode;
        final int year;
        final String itemId;
        final long cachedAtMs;

        CinemetaCacheEntry(boolean hit, Info info, long cachedAtMs) {
            this.hit = hit;
            this.imdb = info != null && info.imdb != null ? info.imdb : "";
            this.name = info != null && info.name != null ? info.name : "";
            this.originalTitle = info != null && info.originalTitle != null ? info.originalTitle : "";
            this.seriesName = info != null && info.seriesName != null ? info.seriesName : "";
            this.season = info != null ? info.season : 0;
            this.episode = info != null ? info.episode : 0;
            this.year = info != null ? info.year : 0;
            this.itemId = info != null && info.itemId != null ? info.itemId : "";
            this.cachedAtMs = cachedAtMs;
        }
    }

    private static final java.util.LinkedHashMap<String, CinemetaCacheEntry> CINEMETA_CACHE =
            new java.util.LinkedHashMap<String, CinemetaCacheEntry>(CINEMETA_CACHE_MAX_ENTRIES, 0.75f, true) {
                @Override protected boolean removeEldestEntry(java.util.Map.Entry<String, CinemetaCacheEntry> eldest) {
                    return size() > CINEMETA_CACHE_MAX_ENTRIES;
                }
            };

    static final class LibraryEntry {
        final String id;
        final String name;
        final String videoId;
        final String type;
        final int year;
        final long lastWatchedMs;
        final long timeOffsetMs;

        LibraryEntry(String id, String name, String videoId) {
            this(id, name, videoId, "", 0, 0L, 0L);
        }

        LibraryEntry(String id, String name, String videoId, String type, int year,
                     long lastWatchedMs, long timeOffsetMs) {
            this.id = id;
            this.name = name;
            this.videoId = videoId == null ? "" : videoId;
            this.type = type == null ? "" : type;
            this.year = Math.max(0, year);
            this.lastWatchedMs = Math.max(0L, lastWatchedMs);
            this.timeOffsetMs = Math.max(0L, timeOffsetMs);
        }
    }

    static void clearCache() {
        synchronized (Stremio.class) {
            cachedAuthKey = null;
            cachedAtMs = 0L;
            cachedItems = null;
            CINEMETA_CACHE.clear();
        }
    }

    private static int parseEntryYear(JSONObject it) {
        if (it == null) return 0;
        int y = it.optInt("year", 0);
        if (y >= 1900 && y <= 2099) return y;
        for (String field : new String[] {"year", "releaseInfo"}) {
            String raw = it.optString(field, "");
            if (raw.isEmpty()) continue;
            java.util.regex.Matcher m = FOUR_DIGIT_YEAR.matcher(raw);
            if (m.find()) {
                try {
                    return Integer.parseInt(m.group());
                } catch (NumberFormatException ignored) {}
            }
        }
        return 0;
    }

    static long parseIsoTimestampMs(Object raw) {
        if (raw == null || raw == JSONObject.NULL) return 0L;
        if (raw instanceof Number) {
            long v = ((Number) raw).longValue();
            if (v <= 0L) return 0L;
            return v < 10_000_000_000L ? v * 1000L : v;
        }
        String s = String.valueOf(raw).trim();
        if (s.isEmpty()) return 0L;
        try {
            long v = Long.parseLong(s);
            if (v <= 0L) return 0L;
            return v < 10_000_000_000L ? v * 1000L : v;
        } catch (NumberFormatException ignored) {}
        String[] patterns = {
                "yyyy-MM-dd'T'HH:mm:ss.SSS'Z'",
                "yyyy-MM-dd'T'HH:mm:ss'Z'",
                "yyyy-MM-dd'T'HH:mm:ss.SSSXXX",
                "yyyy-MM-dd'T'HH:mm:ssXXX"
        };
        for (String p : patterns) {
            try {
                java.text.SimpleDateFormat sdf = new java.text.SimpleDateFormat(p, java.util.Locale.US);
                sdf.setTimeZone(java.util.TimeZone.getTimeZone("UTC"));
                java.util.Date d = sdf.parse(s);
                if (d != null) return Math.max(0L, d.getTime());
            } catch (Exception ignored) {}
        }
        return 0L;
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
            String type = it.optString("type", "");
            int year = parseEntryYear(it);
            JSONObject st = it.optJSONObject("state");
            String vid = st == null ? "" : st.optString("video_id");
            long lastWatchedMs = st == null ? 0L : parseIsoTimestampMs(st.opt("lastWatched"));
            long timeOffsetMs = st == null ? 0L : Math.max(0L, st.optLong("timeOffset", 0L));
            out.add(new LibraryEntry(id, name, vid, type, year, lastWatchedMs, timeOffsetMs));
        }
        return out;
    }

    private LibraryEntry lastMatchedEntry;

    @Override public Emby.Playing playing(String shown, long duration, boolean lastTry) throws IOException, JSONException {
        return playingInternal(shown, duration, false);
    }

    @Override public Emby.Playing playingStrict(String shown, long duration,
                                                String buildModel, String globalDeviceName) throws IOException, JSONException {
        return playingInternal(shown, duration, true);
    }

    private static String normStremio(String s) {
        if (s == null) return "";
        return s.toLowerCase(java.util.Locale.ROOT).replaceAll("[^\\p{L}\\p{N}]+", " ").trim();
    }

    private static int[] parseVideoSeasonEpisode(String videoId) {
        int[] se = new int[] {0, 0};
        if (videoId == null || videoId.isEmpty()) return se;
        String[] parts = videoId.split(":");
        if (parts.length >= 3 && parts[0].startsWith("tt")) {
            try {
                se[0] = Integer.parseInt(parts[1]);
                se[1] = Integer.parseInt(parts[2]);
            } catch (NumberFormatException ignored) {}
        }
        return se;
    }

    static LibraryEntry matchLibraryEntry(java.util.List<LibraryEntry> items, String shown, long duration) {
        return matchLibraryEntry(items, shown, duration, false, System.currentTimeMillis());
    }

    private static boolean normContainsWord(String normText, String word) {
        if (normText == null || normText.isEmpty() || word == null || word.isEmpty()) return false;
        return (" " + normText + " ").contains(" " + word + " ");
    }

    static LibraryEntry matchLibraryEntry(java.util.List<LibraryEntry> items, String shown, long duration,
                                          boolean strict, long nowMs) {
        if (items == null || items.isEmpty() || shown == null || shown.replace("|", "").trim().isEmpty()) return null;
        GenericMediaClient.ParsedTitle sp = GenericMediaClient.parseTitle(shown);
        String normQ = normStremio(sp.query);
        String normFullQuery = normStremio(sp.fullQuery);
        String normShownFull = normStremio(shown.replace("|", " "));
        String yearStr = sp.year > 0 ? String.valueOf(sp.year) : "";
        java.util.List<String> shownParts = new java.util.ArrayList<>();
        for (String part : shown.split("\\|")) {
            String np = normStremio(part);
            if (!np.isEmpty()) shownParts.add(np);
        }
        LibraryEntry best = null;
        int bestYearRank = -1;
        int bestFit = 0;
        long bestLastWatched = -1L;
        for (LibraryEntry it : items) {
            if (it == null || it.name == null || it.name.trim().isEmpty()) continue;
            String normName = normStremio(it.name);
            boolean exactFullMatch = !normName.isEmpty()
                    && (normName.equals(normShownFull) || normName.equals(normFullQuery) || shownParts.contains(normName));
            boolean titleContainsYear = sp.year > 0 && (normContainsWord(normName, yearStr) || exactFullMatch);
            int fit = Timeline.fit(shown, 0L, it.name, it.name, 0L);
            if (exactFullMatch && fit < 4) {
                fit = 4;
            } else if (fit == 0 && !normQ.isEmpty() && normQ.equals(normName)) {
                fit = 3;
            }
            if (fit <= 0) continue;
            if (sp.year > 0 && !titleContainsYear && it.year > 0 && it.year != sp.year) continue;
            int[] se = parseVideoSeasonEpisode(it.videoId);
            boolean entryHasEpisode = se[0] > 0 && se[1] > 0;
            boolean entryIsSeries = entryHasEpisode || "series".equalsIgnoreCase(it.type);
            if (sp.season > 0 || sp.episode > 0) {
                if (se[0] != sp.season || se[1] != sp.episode) continue;
            } else if (strict && entryIsSeries) {
                long age = nowMs - it.lastWatchedMs;
                if (it.lastWatchedMs <= 0L || age < -60_000L || age > STRICT_SERIES_RECENT_MS) {
                    continue;
                }
            }
            int yearRank = titleContainsYear ? 2 : ((sp.year > 0 && it.year == sp.year) ? 1 : 0);
            boolean better = (yearRank > bestYearRank)
                    || (yearRank == bestYearRank && fit > bestFit)
                    || (yearRank == bestYearRank && fit == bestFit && it.lastWatchedMs > bestLastWatched);
            if (better) {
                bestYearRank = yearRank;
                bestFit = fit;
                bestLastWatched = it.lastWatchedMs;
                best = it;
            }
        }
        return best;
    }

    private Emby.Playing playingInternal(String shown, long duration, boolean strictCinemeta) throws IOException, JSONException {
        lastResolvedInfo = null;
        lastMatchedEntry = null;
        lastFallbackParsed = null;
        if (authKey == null || authKey.isEmpty() || "configured".equals(authKey)) {
            return fallbackFromTitle(shown, duration, strictCinemeta);
        }
        java.util.List<LibraryEntry> items;
        if (libraryFetcher != null) {
            items = libraryFetcher.fetch(authKey);
        } else {
            long now = nowMs();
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
                        cachedAtMs = nowMs();
                        cachedItems = items;
                    }
                }
            }
        }
        if (items == null) return fallbackFromTitle(shown, duration, strictCinemeta);

        // Match title (and season/episode for series); never guess with an unrelated recently watched video
        lastMatchedEntry = matchLibraryEntry(items, shown, duration, strictCinemeta, nowMs());
        if (lastMatchedEntry == null) return fallbackFromTitle(shown, duration, strictCinemeta);
        Emby.Playing p = new Emby.Playing();
        p.itemId = lastMatchedEntry.videoId.isEmpty() ? lastMatchedEntry.id : lastMatchedEntry.videoId;
        return p;
    }

    private GenericMediaClient.ParsedTitle lastFallbackParsed;
    private long lastFallbackDuration;

    private Emby.Playing fallbackFromTitle(String shown, long duration, boolean requireConfirmed) {
        if (shown == null || shown.replace("|", "").trim().isEmpty()) return null;
        lastMatchedEntry = null;
        lastFallbackParsed = GenericMediaClient.parseTitle(shown);
        lastFallbackDuration = Math.max(0L, duration);
        if (lastFallbackParsed.query.isEmpty()) return null;
        if (requireConfirmed) {
            Info resolved = resolveFallbackInfo();
            if (resolved == null || resolved.imdb == null || resolved.imdb.isEmpty()) {
                return null;
            }
            boolean seriesWithoutEpisode = resolved.seriesName != null && !resolved.seriesName.isEmpty()
                    && (resolved.season <= 0 || resolved.episode <= 0);
            if (seriesWithoutEpisode) {
                return null;
            }
            lastResolvedInfo = resolved;
            Emby.Playing p = new Emby.Playing();
            p.itemId = resolved.itemId;
            return p;
        }
        Emby.Playing p = new Emby.Playing();
        p.itemId = "stremio_" + Integer.toHexString(shown.hashCode());
        return p;
    }

    private Info resolveFallbackInfo() {
        SharedPreferences lookupPrefs = (lastFallbackParsed.looksLikeFilename || lastFallbackParsed.looksLikeCamera)
                ? null : prefs;
        String cacheKey = normStremio(lastFallbackParsed.fullQuery) + "|" + lastFallbackParsed.season
                + "|" + lastFallbackParsed.episode + "|" + lastFallbackParsed.year
                + "|" + (lookupPrefs != null ? "1" : "0");
        long now = nowMs();
        synchronized (Stremio.class) {
            CinemetaCacheEntry cached = CINEMETA_CACHE.get(cacheKey);
            if (cached != null) {
                long ttl = cached.hit ? CINEMETA_HIT_CACHE_TTL_MS : CINEMETA_MISS_CACHE_TTL_MS;
                if (now - cached.cachedAtMs < ttl) {
                    Info out = new Info();
                    out.title = lastFallbackParsed.fullQuery;
                    out.name = cached.hit && !cached.name.isEmpty() ? cached.name : lastFallbackParsed.fullQuery;
                    out.originalTitle = cached.originalTitle;
                    out.seriesName = cached.seriesName;
                    out.imdb = cached.imdb;
                    out.season = cached.season;
                    out.episode = cached.episode;
                    out.year = cached.year;
                    out.duration = lastFallbackDuration;
                    out.itemId = cached.itemId;
                    return out;
                }
                CINEMETA_CACHE.remove(cacheKey);
            }
        }
        Info out = new Info();
        out.title = lastFallbackParsed.fullQuery;
        out.name = lastFallbackParsed.fullQuery;
        out.season = lastFallbackParsed.season;
        out.episode = lastFallbackParsed.episode;
        out.duration = lastFallbackDuration;
        if (out.season > 0 || out.episode > 0) out.seriesName = out.name;
        if (cinemetaResolver != null) {
            cinemetaResolver.resolve(lookupPrefs, out);
        } else {
            GenericMediaClient.resolveCinemetaInto(lookupPrefs, out);
        }
        boolean isHit = out.imdb != null && !out.imdb.isEmpty();
        if (isHit) {
            out.itemId = out.imdb + (out.season > 0 ? ":" + out.season + ":" + out.episode : "");
        } else {
            out.itemId = "stremio_" + Integer.toHexString(out.title.hashCode());
        }
        synchronized (Stremio.class) {
            CINEMETA_CACHE.put(cacheKey, new CinemetaCacheEntry(isHit, out, nowMs()));
        }
        return out;
    }

    @Override public Emby.Playing recent(String shown, long duration) {
        return null;
    }

    @Override public Info info(Emby.Playing p) {
        if (lastResolvedInfo != null) {
            return lastResolvedInfo;
        }
        Info out = new Info();
        out.itemId = p.itemId;
        if (lastMatchedEntry != null) {
            out.name = lastMatchedEntry.name;
            out.imdb = lastMatchedEntry.id;
            if (!lastMatchedEntry.videoId.isEmpty()) {
                int[] se = parseVideoSeasonEpisode(lastMatchedEntry.videoId);
                String[] parts = lastMatchedEntry.videoId.split(":");
                if (parts.length >= 3 && parts[0].startsWith("tt")) {
                    out.imdb = parts[0];
                    out.seriesName = out.name;
                    out.season = se[0];
                    out.episode = se[1];
                }
            }
        } else if (lastFallbackParsed != null && !lastFallbackParsed.query.isEmpty()) {
            return resolveFallbackInfo();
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
