package com.suboverlay;

import android.content.SharedPreferences;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.net.SocketTimeoutException;
import java.net.URL;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/**
 * Kodi JSON-RPC connector (zero dependencies).
 * Uses Kodi's default local TCP JSON-RPC on 127.0.0.1:9090 (no credentials required) when host is empty,
 * 127.0.0.1, or localhost, falling back to HTTP if TCP 9090 is unavailable. Remote hosts use HTTP only.
 */
final class Kodi implements MediaClient {
    static final int DEFAULT_TCP_PORT = 9090;
    static final int DEFAULT_CONNECT_TIMEOUT_MS = 2500;
    static final int DEFAULT_READ_TIMEOUT_MS = 5000;
    static final int MAX = 4 * 1024 * 1024;
    private static final int MAX_SKIPPED_FRAMES = 64;

    String base, user, password;
    int tcpPort = DEFAULT_TCP_PORT;
    int connectTimeoutMs = DEFAULT_CONNECT_TIMEOUT_MS;
    int readTimeoutMs = DEFAULT_READ_TIMEOUT_MS;
    int maxResponseBytes = MAX;

    final SharedPreferences prefs;
    private final GenericMediaClient.CinemetaCatalogFn catalogFn;
    private final GenericMediaClient.CinemetaMetaFn metaFn;
    private final GenericMediaClient.WikidataFn wikidataFn;
    private final GenericMediaClient.AiTitleFn aiTitleFn;
    private final GenericMediaClient.WikidataCooldown wikidataCooldown;
    private final long wikidataTimeoutMs;
    private final AtomicInteger nextId = new AtomicInteger(1);
    private volatile AtomicBoolean cancelFlag;
    private Info cachedHint;
    private Info lastResolvedInfo;
    private long lastDurationMs;
    private boolean lastPrivacyRejected;
    private SessionState lastSessionState;
    private String lastMissedItemId = "";
    private long lastMissedDurationMs;
    private String lastMissedAiConfig = "";
    private boolean hasMediaSessionHint;
    private long hintPositionMs;
    private boolean hintPaused;

    Kodi() {
        this((SharedPreferences) null);
    }

    private Kodi(SharedPreferences prefs) {
        this.prefs = prefs;
        this.catalogFn = (type, query) -> GenericMediaClient.fetchCinemetaCatalog(type, query, this.cancelFlag);
        this.metaFn = (type, imdbId) -> GenericMediaClient.fetchCinemetaMeta(type, imdbId, this.cancelFlag);
        this.wikidataFn = ids -> GenericMediaClient.fetchWikidataLabels(ids, this.cancelFlag);
        this.aiTitleFn = (rawTitle, parsed, dur) ->
                GenericMediaClient.fetchAiTitleFromPrefs(this.prefs, rawTitle, parsed, dur, this.cancelFlag);
        this.wikidataCooldown = null;
        this.wikidataTimeoutMs = GenericMediaClient.WIKIDATA_TIMEOUT_MS;
    }

    /** Package-private constructor for JVM unit tests without external network calls. */
    Kodi(GenericMediaClient.CinemetaCatalogFn catalogFn, GenericMediaClient.CinemetaMetaFn metaFn) {
        this(null, catalogFn, metaFn, null, null, null, GenericMediaClient.WIKIDATA_TIMEOUT_MS);
    }

    /** Package-private constructor for JVM unit tests injecting Cinemeta + Wikidata + AI without network calls. */
    Kodi(SharedPreferences prefs,
            GenericMediaClient.CinemetaCatalogFn catalogFn,
            GenericMediaClient.CinemetaMetaFn metaFn,
            GenericMediaClient.WikidataFn wikidataFn,
            GenericMediaClient.AiTitleFn aiTitleFn) {
        this(prefs, catalogFn, metaFn, wikidataFn, aiTitleFn, null, GenericMediaClient.WIKIDATA_TIMEOUT_MS);
    }

    /** Package-private constructor for JVM unit tests with injectable Wikidata cooldown clock and timeout. */
    Kodi(SharedPreferences prefs,
            GenericMediaClient.CinemetaCatalogFn catalogFn,
            GenericMediaClient.CinemetaMetaFn metaFn,
            GenericMediaClient.WikidataFn wikidataFn,
            GenericMediaClient.AiTitleFn aiTitleFn,
            GenericMediaClient.WikidataCooldown wikidataCooldown,
            long wikidataTimeoutMs) {
        this.prefs = prefs;
        this.catalogFn = catalogFn != null
                ? catalogFn
                : (type, query) -> GenericMediaClient.fetchCinemetaCatalog(type, query, this.cancelFlag);
        this.metaFn = metaFn != null
                ? metaFn
                : (type, imdbId) -> GenericMediaClient.fetchCinemetaMeta(type, imdbId, this.cancelFlag);
        this.wikidataFn = wikidataFn;
        this.aiTitleFn = aiTitleFn;
        this.wikidataCooldown = wikidataCooldown;
        this.wikidataTimeoutMs = wikidataTimeoutMs > 0 ? wikidataTimeoutMs : GenericMediaClient.WIKIDATA_TIMEOUT_MS;
    }

    static Kodi fromPrefs(SharedPreferences prefs) {
        Kodi k = new Kodi(prefs);
        if (prefs != null) {
            String saved = prefs.getString("platform_host_kodi", "");
            k.base = saved == null ? "" : saved.trim();
            k.user = prefs.getString("platform_user_kodi", "");
            String tok = PlatformConfig.token(prefs, "kodi");
            k.password = "configured".equals(tok) ? "" : tok;
        }
        return k;
    }

    void setCancelFlag(AtomicBoolean cancelFlag) {
        this.cancelFlag = cancelFlag;
    }

    void setCachedHint(Info cachedHint) {
        this.cachedHint = cachedHint;
    }

    /** Passes the active app's MediaSession position & pause state for strict Kodi fork verification. */
    void setMediaSessionHint(long positionMs, boolean paused, boolean hasState) {
        this.hintPositionMs = Math.max(0L, positionMs);
        this.hintPaused = paused;
        this.hasMediaSessionHint = hasState;
    }

    long lastDurationMs() {
        return lastDurationMs;
    }

    boolean wasPrivacyRejected() {
        return lastPrivacyRejected;
    }

    SessionState lastSessionState() {
        return lastSessionState;
    }

    @Override public String platformId() { return "kodi"; }

    static String normalizeHost(String typed) {
        String t = typed == null ? "" : typed.trim().replaceAll("/+$", "");
        if (t.isEmpty()) t = "127.0.0.1:8080";
        if (!t.matches("(?i)https?://.*")) t = "http://" + t;
        if (t.endsWith("/jsonrpc")) t = t.substring(0, t.length() - "/jsonrpc".length());
        return t;
    }

    private static String extractHostName(String raw) {
        if (raw == null) return "";
        String t = raw.trim();
        if (t.isEmpty()) return "";
        if (t.matches("(?i)https?://.*")) {
            t = t.substring(t.indexOf("://") + 3);
        }
        int slash = t.indexOf('/');
        if (slash >= 0) t = t.substring(0, slash);
        int at = t.lastIndexOf('@');
        if (at >= 0) t = t.substring(at + 1);
        if (t.startsWith("[")) {
            int close = t.indexOf(']');
            return close > 1 ? t.substring(1, close).trim() : "";
        }
        int colon = t.indexOf(':');
        if (colon >= 0) {
            // Bare IPv6 like "::1" has multiple colons
            if (t.indexOf(':', colon + 1) >= 0) return t.trim();
            return t.substring(0, colon).trim();
        }
        return t.trim();
    }

    private static int extractExplicitPort(String raw) {
        if (raw == null) return -1;
        String t = raw.trim();
        if (t.isEmpty()) return -1;
        if (t.matches("(?i)https?://.*")) {
            t = t.substring(t.indexOf("://") + 3);
        }
        int slash = t.indexOf('/');
        if (slash >= 0) t = t.substring(0, slash);
        int at = t.lastIndexOf('@');
        if (at >= 0) t = t.substring(at + 1);
        String portStr = "";
        if (t.startsWith("[")) {
            int close = t.indexOf(']');
            if (close >= 0 && close + 1 < t.length() && t.charAt(close + 1) == ':') {
                portStr = t.substring(close + 2);
            }
        } else {
            int colon = t.indexOf(':');
            if (colon >= 0 && t.indexOf(':', colon + 1) < 0) {
                portStr = t.substring(colon + 1);
            }
        }
        if (portStr.isEmpty()) return -1;
        try {
            int p = Integer.parseInt(portStr);
            return (p > 0 && p <= 65535) ? p : -1;
        } catch (NumberFormatException ignored) {
            return -1;
        }
    }

    /** True when host is blank, 127.0.0.1, localhost, or ::1 (local device Kodi). */
    static boolean isLocalHost(String raw) {
        if (raw == null || raw.trim().isEmpty()) return true;
        String host = extractHostName(raw);
        return host.isEmpty()
                || "127.0.0.1".equalsIgnoreCase(host)
                || "localhost".equalsIgnoreCase(host)
                || "::1".equals(host);
    }

    boolean hasExplicitHttpPort(String typed) {
        int port = extractExplicitPort(typed);
        return port > 0 && port != tcpPort;
    }

    String httpFallbackBase(String typed) {
        String raw = typed == null ? "" : typed.trim().replaceAll("/+$", "");
        if (raw.isEmpty()) return "http://127.0.0.1:8080";
        if (!isLocalHost(raw)) return normalizeHost(raw);
        int port = extractExplicitPort(raw);
        if (port > 0 && port != tcpPort) {
            return normalizeHost(raw);
        }
        String scheme = raw.toLowerCase(Locale.ROOT).startsWith("https://") ? "https://" : "http://";
        String host = extractHostName(raw);
        if (host.isEmpty()) host = "127.0.0.1";
        if (host.contains(":")) host = "[" + host + "]";
        return scheme + host + ":8080";
    }

    /** Verifies Kodi JSON-RPC is reachable (JSONRPC.Ping -> "pong"). */
    String verify(String typedHost, String username, String pass) throws IOException, JSONException {
        String rawHost = typedHost == null ? "" : typedHost.trim();
        user = username == null ? "" : username.trim();
        password = pass == null ? "" : pass.trim();

        if (isLocalHost(rawHost)) {
            String httpTarget = httpFallbackBase(rawHost);
            try {
                JSONObject r = rpcTcp("JSONRPC.Ping", new JSONObject());
                if ("pong".equals(r.optString("result"))) {
                    base = hasExplicitHttpPort(rawHost) ? normalizeHost(rawHost) : ("127.0.0.1:" + tcpPort);
                    return "Kodi";
                }
            } catch (IOException | JSONException ignored) {
                // Fall back to user-configured / default local HTTP below
            }
            try {
                JSONObject r = rpcHttp(httpTarget, "JSONRPC.Ping", new JSONObject());
                if (!"pong".equals(r.optString("result"))) {
                    throw new Emby.Failure(0, Emby.Failure.Reason.NOT_SERVER, "Kodi", "Kodi JSON-RPC did not respond.");
                }
                base = httpTarget;
                return "Kodi";
            } catch (Emby.Failure f) {
                if (f.reason == Emby.Failure.Reason.BAD_CREDENTIALS || f.code == 401
                        || f.reason == Emby.Failure.Reason.NOT_SERVER
                        || f.reason == Emby.Failure.Reason.FILE_TOO_LARGE) {
                    throw f;
                }
                throw new Emby.Failure(0, Emby.Failure.Reason.KODI_UNREACHABLE, "Kodi", "Cannot connect to local Kodi.");
            } catch (IOException e) {
                throw new Emby.Failure(0, Emby.Failure.Reason.KODI_UNREACHABLE, "Kodi", "Cannot connect to local Kodi.");
            }
        }

        base = normalizeHost(rawHost);
        JSONObject r = rpcHttp(base, "JSONRPC.Ping", new JSONObject());
        if (!"pong".equals(r.optString("result"))) {
            throw new Emby.Failure(0, Emby.Failure.Reason.NOT_SERVER, "Kodi", "Kodi JSON-RPC did not respond.");
        }
        return "Kodi";
    }

    /** Converts Kodi Player.GetProperties time/totaltime JSON object to milliseconds (clamped >= 0). */
    static long kodiTimeToMs(JSONObject t) {
        if (t == null) return 0L;
        long h = t.optLong("hours", 0L);
        long m = t.optLong("minutes", 0L);
        long s = t.optLong("seconds", 0L);
        long ms = t.optLong("milliseconds", 0L);
        long total = ((h * 60L + m) * 60L + s) * 1000L + ms;
        return Math.max(0L, total);
    }

    static String cleanStr(JSONObject obj, String key) {
        if (obj == null || obj.isNull(key)) return "";
        String s = obj.optString(key, "");
        return s == null ? "" : s.trim();
    }

    static String extractImdb(JSONObject obj) {
        if (obj == null) return "";
        JSONObject uids = obj.optJSONObject("uniqueid");
        if (uids != null) {
            String u = cleanStr(uids, "imdb");
            if (u.matches("tt\\d+")) return u;
        }
        String num = cleanStr(obj, "imdbnumber");
        if (num.matches("tt\\d+")) return num;
        return "";
    }

    static int extractYear(JSONObject obj) {
        if (obj == null) return 0;
        int maxYear = GenericMediaClient.maxValidReleaseYear();
        int y = obj.optInt("year", 0);
        if (y >= 1900 && y <= maxYear) return y;
        String prem = cleanStr(obj, "premiered");
        if (prem.length() >= 4) {
            try {
                int py = Integer.parseInt(prem.substring(0, 4));
                if (py >= 1900 && py <= maxYear) return py;
            } catch (NumberFormatException ignored) {}
        }
        return 0;
    }

    /**
     * Extracts only the filename from a local path or URL so full paths and URLs are never
     * sent to title parsing or external lookup services.
     */
    static String extractFilename(String raw) {
        if (raw == null) return "";
        String s = raw.trim();
        if (s.isEmpty()) return "";
        String lower = s.toLowerCase(Locale.ROOT);
        if (lower.startsWith("plugin://") || lower.startsWith("pvr://")
                || lower.startsWith("videodb://") || lower.startsWith("musicdb://")
                || lower.startsWith("addons://") || lower.startsWith("special://")) {
            return "";
        }
        boolean isUrl = s.contains("://");
        if (isUrl) {
            int q = s.indexOf('?');
            if (q >= 0) s = s.substring(0, q);
            int h = s.indexOf('#');
            if (h >= 0) s = s.substring(0, h);
            int schemeEnd = s.indexOf("://");
            int pathStart = s.indexOf('/', schemeEnd + 3);
            if (pathStart < 0) return "";
            s = s.substring(pathStart + 1);
            while (s.endsWith("/")) s = s.substring(0, s.length() - 1);
            if (s.isEmpty()) return "";
        }
        int slash = Math.max(s.lastIndexOf('/'), s.lastIndexOf('\\'));
        if (slash >= 0) {
            s = s.substring(slash + 1);
        }
        if (isUrl && s.contains("%")) {
            try {
                s = URLDecoder.decode(s, "UTF-8");
            } catch (Exception ignored) {}
        }
        return s.trim();
    }

    private static boolean looksLikePathOrUrl(String t) {
        if (t.contains("://") || t.startsWith("/") || t.contains("\\")) return true;
        if (t.length() >= 3 && Character.isLetter(t.charAt(0)) && t.charAt(1) == ':' && t.charAt(2) == '/') return true;
        return t.contains("/") && t.matches("(?i).*\\.(mkv|mp4|avi|mov|m4v|webm|ts|m2ts|wmv|flv|mpg|mpeg|iso|strm)$");
    }

    private static String cleanIfPathOrUrl(String s) {
        if (s == null) return "";
        String t = s.trim();
        if (t.isEmpty()) return "";
        if (looksLikePathOrUrl(t)) {
            return extractFilename(t);
        }
        return t;
    }

    private static String cleanLabelOrFilename(String label, String file) {
        String fromLabel = cleanIfPathOrUrl(label);
        if (!fromLabel.isEmpty()) return fromLabel;
        return extractFilename(file);
    }

    static String buildItemId(JSONObject item) {
        String type = cleanStr(item, "type");
        if (type.isEmpty()) type = "unknown";
        String key = "";
        if (item != null && item.has("id") && !item.isNull("id")) {
            int numId = item.optInt("id", -1);
            if (numId > 0) key = String.valueOf(numId);
        }
        if (key.isEmpty()) key = cleanStr(item, "file");
        if (key.isEmpty()) key = cleanStr(item, "label");
        if (key.isEmpty()) key = "kodi";
        return "kodi_" + type + "_" + Integer.toHexString((type + ":" + key).hashCode());
    }

    private int findActiveVideoPlayer() throws IOException, JSONException {
        JSONArray players = rpc("Player.GetActivePlayers", new JSONObject()).optJSONArray("result");
        if (players == null) return -1;
        for (int i = 0; i < players.length(); i++) {
            JSONObject pl = players.optJSONObject(i);
            if (pl != null && "video".equals(pl.optString("type"))) {
                return pl.optInt("playerid", -1);
            }
        }
        return -1;
    }

    private SessionState queryPlayerProperties(int videoPlayer) throws IOException, JSONException {
        JSONObject params = new JSONObject()
                .put("playerid", videoPlayer)
                .put("properties", new JSONArray().put("time").put("totaltime").put("speed"));
        JSONObject res = rpc("Player.GetProperties", params).optJSONObject("result");
        if (res == null) {
            return new SessionState(true, false, 0L, 0L, 0L, null, "", 0L, false, -1, 1.0f);
        }
        long posMs = kodiTimeToMs(res.optJSONObject("time"));
        long totalMs = kodiTimeToMs(res.optJSONObject("totaltime"));
        double rawSpeed = res.optDouble("speed", 1.0);
        boolean paused = rawSpeed <= 0.0;
        float speed = rawSpeed > 0.0 ? (float) rawSpeed : 0f;
        return new SessionState(true, paused, posMs, 0L, 0L, null, "", totalMs, false, -1, speed);
    }

    @Override public SessionState sessionState(String itemId) throws IOException, JSONException {
        int videoPlayer = findActiveVideoPlayer();
        if (videoPlayer < 0) {
            return new SessionState(false, false, 0L, 0L, 0L);
        }
        return queryPlayerProperties(videoPlayer);
    }

    /** Polls live playback time/speed AND current itemId/duration to detect same-title version switches. */
    SessionState sessionStateWithItem() throws IOException, JSONException {
        int videoPlayer = findActiveVideoPlayer();
        if (videoPlayer < 0) {
            return new SessionState(false, false, 0L, 0L, 0L);
        }
        SessionState props = queryPlayerProperties(videoPlayer);
        JSONObject params = new JSONObject()
                .put("playerid", videoPlayer)
                .put("properties", new JSONArray().put("runtime").put("file"));
        JSONObject res = rpc("Player.GetItem", params).optJSONObject("result");
        JSONObject item = res == null ? null : res.optJSONObject("item");
        if (item == null) return props;
        Emby.Playing p = new Emby.Playing();
        p.itemId = buildItemId(item);
        long runtimeSec = item.optLong("runtime", 0L);
        long runtimeMs = runtimeSec > 0L ? runtimeSec * 1000L : 0L;
        long durMs = props.durationMs > 0L ? props.durationMs : runtimeMs;
        return new SessionState(true, props.paused, props.positionMs, 0L, 0L, p, "", durMs, false, -1, props.speed);
    }

    @Override public Emby.Playing playing(String shown, long duration, boolean lastTry) throws IOException, JSONException {
        return playingInternal(shown, duration, false);
    }

    @Override public Emby.Playing playingStrict(String shown, long duration, String buildModel, String globalDeviceName)
            throws IOException, JSONException {
        return playingInternal(shown, duration, true);
    }

    private static String normTitle(String s) {
        if (s == null) return "";
        return s.toLowerCase(Locale.ROOT).replaceAll("[^\\p{L}\\p{N}]+", " ").trim();
    }

    private static boolean isCjkCodePoint(int cp) {
        Character.UnicodeScript s = Character.UnicodeScript.of(cp);
        return s == Character.UnicodeScript.HAN
                || s == Character.UnicodeScript.HIRAGANA
                || s == Character.UnicodeScript.KATAKANA
                || s == Character.UnicodeScript.HANGUL;
    }

    /**
     * Safe normalized title match:
     * - exact equality after normalization, OR
     * - one is a complete word-boundary prefix of the other (delimited by space), AND
     *   the shorter side has at least 2 words, or >= 6 letters, or >= 3 CJK characters.
     */
    static boolean isSafeNormTitleMatch(String a, String b) {
        if (a == null || b == null || a.isEmpty() || b.isEmpty()) return false;
        if (a.equals(b)) return true;
        String shorter = a.length() <= b.length() ? a : b;
        String longer = a.length() <= b.length() ? b : a;
        if (!longer.startsWith(shorter + " ")) return false;
        if (shorter.indexOf(' ') >= 0) return true; // >= 2 words
        int letters = 0;
        int cjk = 0;
        for (int i = 0; i < shorter.length(); ) {
            int cp = shorter.codePointAt(i);
            i += Character.charCount(cp);
            if (isCjkCodePoint(cp)) {
                cjk++;
            } else if (Character.isLetter(cp)) {
                letters++;
            }
        }
        return letters >= 6 || cjk >= 3;
    }

    private static boolean matchesCandidateTitle(String shown, String normQ, String[] shownNormParts,
                                                 String cand, String show) {
        if (cand == null || cand.isEmpty()) return false;
        if (Timeline.fit(shown, cand, show) >= 2) return true;
        String nc = normTitle(cand);
        if (nc.isEmpty()) return false;
        if (isSafeNormTitleMatch(normQ, nc)) return true;
        for (String part : shownNormParts) {
            if (isSafeNormTitleMatch(part, nc)) return true;
        }
        return false;
    }

    /**
     * For user-added third-party Kodi forks/apps: verifies the connected Kodi instance is playing
     * the same video as this app's MediaSession (matching title, or consistent playback position
     * and play/pause state) so subtitles are never taken from another Kodi on another device.
     */
    static boolean matchesMediaSession(String shown, JSONObject item, SessionState props,
                                       long sessionPosMs, boolean sessionPaused, boolean hasSessionState) {
        if (item == null) return false;
        String cleanShown = shown == null ? "" : shown.replace("|", " ").trim();
        String title = cleanStr(item, "title");
        String orig = cleanStr(item, "originaltitle");
        String show = cleanStr(item, "showtitle");
        String label = cleanLabelOrFilename(cleanStr(item, "label"), cleanStr(item, "file"));
        int itemSeason = Math.max(0, item.optInt("season", 0));
        int itemEpisode = Math.max(0, item.optInt("episode", 0));
        boolean isKodiEpisode = "episode".equalsIgnoreCase(item.optString("type", ""))
                || (itemSeason > 0 && itemEpisode > 0);

        if (!cleanShown.isEmpty()) {
            GenericMediaClient.ParsedTitle sp = GenericMediaClient.parseTitle(shown);
            String normQ = normTitle(sp.query);
            String[] rawParts = shown.split("\\|");
            String[] shownNormParts = new String[rawParts.length];
            for (int i = 0; i < rawParts.length; i++) {
                shownNormParts[i] = normTitle(rawParts[i]);
            }
            boolean titleHit = false;
            for (String cand : new String[] {title, orig, show, label}) {
                if (matchesCandidateTitle(shown, normQ, shownNormParts, cand, show)) {
                    titleHit = true;
                    break;
                }
            }
            if (titleHit) {
                if (sp.season > 0 && sp.episode > 0 && itemSeason > 0 && itemEpisode > 0) {
                    return sp.season == itemSeason && sp.episode == itemEpisode;
                }
                if (isKodiEpisode && !(sp.season > 0 && sp.episode > 0)) {
                    String normShow = normTitle(show);
                    boolean episodeTitleHit = false;
                    for (String epCand : new String[] {title, orig}) {
                        String normEp = normTitle(epCand);
                        if (!normEp.isEmpty() && !normEp.equals(normShow)
                                && matchesCandidateTitle(shown, normQ, shownNormParts, epCand, "")) {
                            episodeTitleHit = true;
                            break;
                        }
                    }
                    if (!episodeTitleHit) {
                        return hasSessionState && props != null
                                && sessionPaused == props.paused
                                && sessionPosMs >= 0L && props.positionMs >= 0L
                                && Math.abs(props.positionMs - sessionPosMs) <= 8_000L;
                    }
                }
                return true;
            }
        }

        if (hasSessionState && props != null && sessionPaused == props.paused) {
            if (cleanShown.isEmpty()) {
                return sessionPosMs > 0L && props.positionMs > 0L
                        && Math.abs(props.positionMs - sessionPosMs) <= 8_000L;
            }
            return sessionPosMs >= 15_000L && props.positionMs >= 15_000L
                    && Math.abs(props.positionMs - sessionPosMs) <= 5_000L;
        }
        return false;
    }

    private Emby.Playing playingInternal(String shown, long duration, boolean verifyMediaSession)
            throws IOException, JSONException {
        lastResolvedInfo = null;
        lastDurationMs = 0L;
        lastPrivacyRejected = false;
        lastSessionState = null;

        if (cancelFlag != null && cancelFlag.get()) return null;
        int videoPlayer = findActiveVideoPlayer();
        if (videoPlayer < 0) return null;

        SessionState props = queryPlayerProperties(videoPlayer);
        lastSessionState = props;
        long totalTimeMs = props.durationMs;

        JSONObject params = new JSONObject()
                .put("playerid", videoPlayer)
                .put("properties", new JSONArray()
                        .put("title").put("showtitle").put("season").put("episode")
                        .put("year").put("tvshowid").put("imdbnumber").put("uniqueid")
                        .put("originaltitle").put("runtime").put("file").put("premiered"));
        JSONObject res = rpc("Player.GetItem", params).optJSONObject("result");
        JSONObject item = res == null ? null : res.optJSONObject("item");
        if (item == null) return null;

        if (verifyMediaSession && !matchesMediaSession(shown, item, props,
                hintPositionMs, hintPaused, hasMediaSessionHint)) {
            return null;
        }

        String itemType = item.optString("type", "");
        if ("musicvideo".equalsIgnoreCase(itemType) || "song".equalsIgnoreCase(itemType)) {
            Emby.Playing music = new Emby.Playing();
            music.itemId = buildItemId(item);
            music.music = true;
            return music;
        }

        String itemId = buildItemId(item);
        long runtimeSec = item.optLong("runtime", 0L);
        long runtimeMs = runtimeSec > 0L ? runtimeSec * 1000L : 0L;
        long durationMs = Info.resolveReliableDurationMs(totalTimeMs, runtimeMs, duration, props.positionMs, 0L);
        lastDurationMs = durationMs;

        if (cachedHint != null
                && CaptionService.isKodiCachedInfoMatch(cachedHint, itemId, durationMs)
                && cachedHint.imdb != null && !cachedHint.imdb.isEmpty()) {
            clearMissedItem();
            lastResolvedInfo = cachedHint;
            Emby.Playing cachedPlaying = new Emby.Playing();
            cachedPlaying.itemId = itemId;
            return cachedPlaying;
        }

        if (matchesMissedItem(itemId, durationMs, GenericMediaClient.aiConfigFingerprint(this.prefs))) {
            lastPrivacyRejected = true;
            return null;
        }

        Info resolved = resolveItem(item, itemId, durationMs);
        if (resolved == null) {
            return null;
        }
        lastResolvedInfo = resolved;
        Emby.Playing p = new Emby.Playing();
        p.itemId = itemId;
        return p;
    }

    private boolean matchesMissedItem(String itemId, long durationMs, String aiConfig) {
        if (lastMissedItemId == null || lastMissedItemId.isEmpty() || !lastMissedItemId.equals(itemId)) {
            return false;
        }
        if (!String.valueOf(lastMissedAiConfig).equals(String.valueOf(aiConfig))) {
            return false;
        }
        if (durationMs <= 0L && lastMissedDurationMs <= 0L) return true;
        if (durationMs <= 0L || lastMissedDurationMs <= 0L) return false;
        return Math.abs(durationMs - lastMissedDurationMs) <= 2_000L;
    }

    private void recordDefinitiveMiss(String itemId, long durationMs) {
        lastPrivacyRejected = true;
        lastMissedItemId = itemId == null ? "" : itemId;
        lastMissedDurationMs = durationMs;
        lastMissedAiConfig = GenericMediaClient.aiConfigFingerprint(this.prefs);
    }

    private void clearMissedItem() {
        lastMissedItemId = "";
        lastMissedDurationMs = 0L;
        lastMissedAiConfig = "";
    }

    private GenericMediaClient.TitleResolveResult resolveTitle(
            GenericMediaClient.ParsedTitle parsed,
            GenericMediaClient.ParsedTitle altParsed,
            long durationMs) throws IOException, JSONException {
        return GenericMediaClient.resolveTitleDetailed(
                prefs, "kodi", catalogFn, metaFn, wikidataFn, aiTitleFn,
                parsed, altParsed, durationMs, false,
                wikidataCooldown, wikidataTimeoutMs, null, cancelFlag);
    }

    private static boolean anyHasVideoFileExtension(String... values) {
        if (values == null) return false;
        for (String v : values) {
            if (v == null || v.isEmpty()) continue;
            if (GenericMediaClient.hasVideoFileExtension(v)) return true;
            String fn = extractFilename(v);
            if (!fn.isEmpty() && GenericMediaClient.hasVideoFileExtension(fn)) return true;
        }
        return false;
    }

    private static boolean anyLooksLikeCameraName(String... values) {
        if (values == null) return false;
        for (String v : values) {
            if (v == null || v.isEmpty()) continue;
            if (GenericMediaClient.looksLikeCameraName(v)) return true;
            String fn = extractFilename(v);
            if (!fn.isEmpty() && GenericMediaClient.looksLikeCameraName(fn)) return true;
        }
        return false;
    }

    private Info resolveItem(JSONObject item, String itemId, long durationMs) throws IOException, JSONException {
        if (cancelFlag != null && cancelFlag.get()) return null;
        String type = cleanStr(item, "type");
        int itemNumericId = item.optInt("id", -1);
        String rawTitle = cleanStr(item, "title");
        String rawOrigTitle = cleanStr(item, "originaltitle");
        String rawShow = cleanStr(item, "showtitle");
        String rawLabel = cleanStr(item, "label");
        String rawFile = cleanStr(item, "file");
        int season = Math.max(0, item.optInt("season", 0));
        int episode = Math.max(0, item.optInt("episode", 0));
        int itemYear = extractYear(item);
        int tvShowId = item.optInt("tvshowid", -1);

        // 1. Library / add-on movie
        if ("movie".equals(type) && season == 0 && episode == 0) {
            boolean inLibrary = itemNumericId > 0;
            String name = !rawTitle.isEmpty() ? cleanIfPathOrUrl(rawTitle) : cleanLabelOrFilename(rawLabel, rawFile);
            String imdb = extractImdb(item);
            int year = itemYear;
            if (imdb.isEmpty()) {
                if (name.isEmpty()) {
                    recordDefinitiveMiss(itemId, durationMs);
                    return null;
                }
                boolean titleLooksLikeFilename = inLibrary && !rawTitle.isEmpty()
                        ? anyHasVideoFileExtension(rawTitle, name)
                        : anyHasVideoFileExtension(rawFile, rawLabel, rawTitle, name);
                boolean titleLooksLikeCamera = inLibrary && !rawTitle.isEmpty()
                        ? anyLooksLikeCameraName(rawTitle, name)
                        : anyLooksLikeCameraName(rawFile, rawLabel, rawTitle, name);
                GenericMediaClient.ParsedTitle parsed = buildMovieParsedTitle(
                        name, year, titleLooksLikeFilename, titleLooksLikeCamera);
                GenericMediaClient.ParsedTitle origParsed = null;
                if (!rawOrigTitle.isEmpty()) {
                    String origName = cleanIfPathOrUrl(rawOrigTitle);
                    if (!origName.isEmpty()) {
                        boolean origLooksLikeFilename = titleLooksLikeFilename
                                || anyHasVideoFileExtension(rawOrigTitle, origName);
                        boolean origLooksLikeCamera = titleLooksLikeCamera
                                || anyLooksLikeCameraName(rawOrigTitle, origName);
                        GenericMediaClient.ParsedTitle candOrig = buildMovieParsedTitle(
                                origName, year, origLooksLikeFilename, origLooksLikeCamera);
                        if (!candOrig.query.isEmpty() && !candOrig.query.equalsIgnoreCase(parsed.query)) {
                            origParsed = candOrig;
                        }
                    }
                }
                GenericMediaClient.TitleResolveResult resolved = resolveTitle(parsed, origParsed, durationMs);
                if (cancelFlag != null && cancelFlag.get()) return null;
                GenericMediaClient.CinemetaHit hit = resolved.hit;
                if (hit == null || hit.imdb.isEmpty()) {
                    if (!resolved.wikidataTransientFailure) {
                        recordDefinitiveMiss(itemId, durationMs);
                    }
                    return null;
                }
                imdb = hit.imdb;
                if (year <= 0 && hit.year > 0) year = hit.year;
                if (!hit.name.isEmpty()) name = hit.name;
            }
            clearMissedItem();
            Info out = new Info();
            out.itemId = itemId;
            out.name = name;
            out.originalTitle = !rawOrigTitle.isEmpty() ? rawOrigTitle : name;
            out.year = year;
            out.imdb = imdb;
            out.duration = durationMs;
            return out;
        }

        // 2. Library episode or structured episode stream (NEVER use item-level imdbnumber/uniqueid!)
        if ("episode".equals(type) || (!rawShow.isEmpty() && season > 0 && episode > 0)) {
            boolean inLibrary = "episode".equals(type) && itemNumericId > 0;
            String showName = rawShow;
            String showOrigTitle = "";
            int showYear = 0;
            String showImdb = "";
            if (tvShowId > 0) {
                try {
                    JSONObject tvParams = new JSONObject()
                            .put("tvshowid", tvShowId)
                            .put("properties", new JSONArray()
                                    .put("title").put("year").put("imdbnumber").put("uniqueid").put("premiered"));
                    JSONObject tvRes = rpc("VideoLibrary.GetTVShowDetails", tvParams).optJSONObject("result");
                    JSONObject details = tvRes == null ? null : tvRes.optJSONObject("tvshowdetails");
                    if (details != null) {
                        showImdb = extractImdb(details);
                        showYear = extractYear(details);
                        if (showName.isEmpty()) showName = cleanStr(details, "title");
                        showOrigTitle = cleanStr(details, "originaltitle");
                    }
                } catch (Exception ignored) {
                    // Fall back to Cinemeta below
                }
            }
            if (showYear <= 0) showYear = itemYear;
            String epTitle = (!rawTitle.isEmpty() && !rawTitle.equalsIgnoreCase(showName)) ? rawTitle : "";

            if (!showName.isEmpty() && season > 0 && episode > 0) {
                if (showImdb.isEmpty()) {
                    boolean showLooksLikeFilename = inLibrary
                            ? anyHasVideoFileExtension(rawShow, showName)
                            : anyHasVideoFileExtension(rawFile, rawLabel, rawTitle, rawShow, showName);
                    boolean showLooksLikeCamera = inLibrary
                            ? anyLooksLikeCameraName(rawShow, showName)
                            : anyLooksLikeCameraName(rawFile, rawLabel, rawTitle, rawShow, showName);
                    GenericMediaClient.ParsedTitle parsed = buildShowParsedTitle(
                            showName, showYear, season, episode, epTitle, showLooksLikeFilename, showLooksLikeCamera);
                    GenericMediaClient.ParsedTitle origParsed = null;
                    if (!showOrigTitle.isEmpty()) {
                        String cleanOrigShow = cleanIfPathOrUrl(showOrigTitle);
                        if (!cleanOrigShow.isEmpty()) {
                            GenericMediaClient.ParsedTitle candOrig = buildShowParsedTitle(
                                    cleanOrigShow, showYear, season, episode, epTitle,
                                    showLooksLikeFilename || anyHasVideoFileExtension(showOrigTitle, cleanOrigShow),
                                    showLooksLikeCamera || anyLooksLikeCameraName(showOrigTitle, cleanOrigShow));
                            if (!candOrig.query.isEmpty() && !candOrig.query.equalsIgnoreCase(parsed.query)) {
                                origParsed = candOrig;
                            }
                        }
                    }
                    GenericMediaClient.TitleResolveResult resolved = resolveTitle(parsed, origParsed, durationMs);
                    if (cancelFlag != null && cancelFlag.get()) return null;
                    GenericMediaClient.CinemetaHit hit = resolved.hit;
                    if (hit == null || hit.imdb.isEmpty()) {
                        if (!resolved.wikidataTransientFailure) {
                            recordDefinitiveMiss(itemId, durationMs);
                        }
                        return null;
                    }
                    showImdb = hit.imdb;
                    if (showYear <= 0 && hit.year > 0) showYear = hit.year;
                    if (!hit.name.isEmpty()) showName = hit.name;
                }
                clearMissedItem();
                Info out = new Info();
                out.itemId = itemId;
                out.seriesName = showName;
                out.name = !epTitle.isEmpty() ? epTitle : showName;
                out.originalTitle = showName;
                out.season = season;
                out.episode = episode;
                out.year = showYear;
                out.imdb = showImdb;
                out.duration = durationMs;
                return out;
            }
        }

        // 3. Non-library files & add-on streams (structured fields when present, else filename/label via parseTitle)
        boolean rawLooksLikeFilename = anyHasVideoFileExtension(rawFile, rawLabel, rawTitle, rawShow);
        boolean rawLooksLikeCamera = anyLooksLikeCameraName(rawFile, rawLabel, rawTitle, rawShow);
        GenericMediaClient.ParsedTitle parsed;
        if (!rawShow.isEmpty()) {
            String epSource = !rawTitle.isEmpty() ? cleanIfPathOrUrl(rawTitle) : cleanLabelOrFilename(rawLabel, rawFile);
            parsed = GenericMediaClient.parseTitle(rawShow + "|" + rawShow + "||" + epSource + "|");
        } else if (!rawTitle.isEmpty()) {
            String candidate = cleanIfPathOrUrl(rawTitle);
            if (candidate.isEmpty()) candidate = cleanLabelOrFilename(rawLabel, rawFile);
            parsed = GenericMediaClient.parseTitle(candidate);
        } else {
            String candidate = cleanLabelOrFilename(rawLabel, rawFile);
            if (candidate.isEmpty()) {
                recordDefinitiveMiss(itemId, durationMs);
                return null;
            }
            parsed = GenericMediaClient.parseTitle(candidate);
        }

        int useSeason = season > 0 ? season : parsed.season;
        int useEpisode = episode > 0 ? episode : parsed.episode;
        int useYear = itemYear > 0 ? itemYear : parsed.year;
        String query = parsed.query;
        String fullQuery = parsed.fullQuery;
        boolean bareTrailing = itemYear <= 0 && parsed.bareTrailingYear;
        if (itemYear > 0 && parsed.bareTrailingYear && parsed.year != itemYear) {
            query = fullQuery;
            bareTrailing = false;
        }
        if (query.isEmpty()) {
            recordDefinitiveMiss(itemId, durationMs);
            return null;
        }

        boolean isEp = useSeason > 0 && useEpisode > 0;
        // Never use item-level imdbnumber/uniqueid for episodes (single-episode ID cannot pair with S/E)
        String imdb = isEp ? "" : extractImdb(item);
        String resolvedName = query;
        int resolvedYear = useYear;
        if (imdb.isEmpty()) {
            GenericMediaClient.ParsedTitle effective = new GenericMediaClient.ParsedTitle(
                    query, fullQuery, bareTrailing, useSeason, useEpisode, useYear, parsed.episodeTitle,
                    rawLooksLikeFilename || parsed.looksLikeFilename,
                    rawLooksLikeCamera || parsed.looksLikeCamera);
            GenericMediaClient.TitleResolveResult resolved = resolveTitle(effective, null, durationMs);
            if (cancelFlag != null && cancelFlag.get()) return null;
            GenericMediaClient.CinemetaHit hit = resolved.hit;
            if (hit == null || hit.imdb.isEmpty()) {
                if (!resolved.wikidataTransientFailure) {
                    recordDefinitiveMiss(itemId, durationMs);
                }
                return null;
            }
            imdb = hit.imdb;
            if (!hit.name.isEmpty()) resolvedName = hit.name;
            if (resolvedYear <= 0 && hit.year > 0) resolvedYear = hit.year;
        }

        clearMissedItem();
        Info out = new Info();
        out.itemId = itemId;
        out.imdb = imdb;
        out.year = resolvedYear;
        out.duration = durationMs;
        out.originalTitle = query;
        if (isEp) {
            out.seriesName = resolvedName;
            out.name = !parsed.episodeTitle.isEmpty() ? parsed.episodeTitle : resolvedName;
            out.season = useSeason;
            out.episode = useEpisode;
        } else {
            out.name = resolvedName;
        }
        return out;
    }

    private static GenericMediaClient.ParsedTitle buildMovieParsedTitle(
            String name, int itemYear, boolean looksLikeFilename, boolean looksLikeCamera) {
        GenericMediaClient.ParsedTitle parsed = GenericMediaClient.parseTitle(name);
        String query = !parsed.query.isEmpty() ? parsed.query : name;
        String fullQuery = !parsed.fullQuery.isEmpty() ? parsed.fullQuery : query;
        int useYear = itemYear > 0 ? itemYear : parsed.year;
        boolean bareTrailing = itemYear <= 0 && parsed.bareTrailingYear;
        if (itemYear > 0 && parsed.bareTrailingYear && parsed.year != itemYear) {
            query = fullQuery;
            bareTrailing = false;
        }
        return new GenericMediaClient.ParsedTitle(query, fullQuery, bareTrailing, 0, 0, useYear, "",
                looksLikeFilename || parsed.looksLikeFilename,
                looksLikeCamera || parsed.looksLikeCamera);
    }

    private static GenericMediaClient.ParsedTitle buildShowParsedTitle(
            String showName, int showYear, int season, int episode, String epTitle,
            boolean looksLikeFilename, boolean looksLikeCamera) {
        GenericMediaClient.ParsedTitle showParsed = GenericMediaClient.parseTitle(showName);
        String query = !showParsed.query.isEmpty() ? showParsed.query : showName;
        String fullQuery = !showParsed.fullQuery.isEmpty() ? showParsed.fullQuery : query;
        int effectiveYear = showYear > 0 ? showYear : showParsed.year;
        boolean bareTrailing = showYear <= 0 && showParsed.bareTrailingYear;
        if (showYear > 0 && showParsed.bareTrailingYear && showParsed.year != showYear) {
            query = fullQuery;
            bareTrailing = false;
        }
        return new GenericMediaClient.ParsedTitle(
                query, fullQuery, bareTrailing, season, episode, effectiveYear, epTitle,
                looksLikeFilename || showParsed.looksLikeFilename,
                looksLikeCamera || showParsed.looksLikeCamera);
    }

    @Override public Emby.Playing recent(String shown, long duration) {
        return null;
    }

    @Override public Info info(Emby.Playing p) {
        if (lastResolvedInfo != null && p != null && p.itemId != null && p.itemId.equals(lastResolvedInfo.itemId)) {
            return lastResolvedInfo;
        }
        Info out = new Info();
        out.itemId = p != null ? p.itemId : "";
        return out;
    }

    @Override public String download(String itemId, Emby.Subtitle t) throws IOException {
        throw new Emby.Failure(404, Emby.Failure.Reason.UNSUPPORTED, "Kodi", "Kodi embedded stream download not supported.");
    }

    private JSONObject rpc(String method, JSONObject params) throws IOException, JSONException {
        if (isLocalHost(base)) {
            try {
                return rpcTcp(method, params);
            } catch (IOException | JSONException tcpErr) {
                try {
                    return rpcHttp(httpFallbackBase(base), method, params);
                } catch (Emby.Failure httpFail) {
                    throw httpFail;
                } catch (IOException httpErr) {
                    if (tcpErr instanceof IOException) throw (IOException) tcpErr;
                    throw httpErr;
                }
            }
        }
        return rpcHttp(normalizeHost(base), method, params);
    }

    JSONObject rpcTcp(String method, JSONObject params) throws IOException, JSONException {
        int reqId = nextId.getAndIncrement();
        JSONObject req = new JSONObject()
                .put("jsonrpc", "2.0")
                .put("id", reqId)
                .put("method", method)
                .put("params", params);
        byte[] payload = req.toString().getBytes(StandardCharsets.UTF_8);
        try (Socket s = new Socket()) {
            s.connect(new InetSocketAddress("127.0.0.1", tcpPort), connectTimeoutMs);
            s.setTcpNoDelay(true);
            long deadlineNs = System.nanoTime() + Math.max(1L, (long) readTimeoutMs) * 1_000_000L;
            s.setSoTimeout(readTimeoutMs);
            OutputStream out = s.getOutputStream();
            out.write(payload);
            out.flush();

            JsonObjectReader reader = new JsonObjectReader(s.getInputStream(), maxResponseBytes);
            for (int frames = 0; frames < MAX_SKIPPED_FRAMES; frames++) {
                String raw = reader.nextObject(s, deadlineNs);
                if (raw == null) throw new IOException("Kodi TCP closed before response");
                JSONObject obj = new JSONObject(raw);
                if (matchesRpcId(obj, reqId)) {
                    return obj;
                }
            }
            throw new IOException("Too many notifications before Kodi response");
        }
    }

    static boolean matchesRpcId(JSONObject obj, int expectedId) {
        if (obj == null || !obj.has("id") || obj.isNull("id")) return false;
        Object idVal = obj.opt("id");
        if (idVal instanceof Number) {
            return ((Number) idVal).intValue() == expectedId;
        }
        if (idVal instanceof String) {
            try {
                return Integer.parseInt(((String) idVal).trim()) == expectedId;
            } catch (NumberFormatException ignored) {
                return false;
            }
        }
        return false;
    }

    /**
     * Streaming byte-level JSON object framer for Kodi TCP JSON-RPC (port 9090).
     * Splits concatenated or chunked JSON objects by top-level brace matching while handling
     * string literals, escape sequences, and multi-byte UTF-8 characters split across TCP packets.
     */
    static final class JsonObjectReader {
        private final InputStream in;
        private final int maxBytes;
        private final byte[] buf = new byte[4096];
        private int pos;
        private int len;

        JsonObjectReader(InputStream in, int maxBytes) {
            this.in = in;
            this.maxBytes = Math.max(16, maxBytes);
        }

        String nextObject() throws IOException {
            return nextObject(null, 0L);
        }

        String nextObject(Socket socket, long deadlineNs) throws IOException {
            ByteArrayOutputStream out = new ByteArrayOutputStream(256);
            int depth = 0;
            boolean inString = false;
            boolean escaped = false;
            int leadingWs = 0;

            while (true) {
                if (pos >= len) {
                    if (socket != null && deadlineNs > 0L) {
                        long remMs = (deadlineNs - System.nanoTime()) / 1_000_000L;
                        if (remMs <= 0L) throw new SocketTimeoutException("Kodi TCP read timed out");
                        socket.setSoTimeout((int) Math.min(Integer.MAX_VALUE, remMs));
                    }
                    int n = in.read(buf);
                    if (n < 0) {
                        if (depth == 0 && out.size() == 0) return null;
                        throw new IOException("Truncated JSON object from Kodi");
                    }
                    pos = 0;
                    len = n;
                }
                while (pos < len) {
                    int b = buf[pos++] & 0xFF;
                    if (depth == 0) {
                        if (b == ' ' || b == '\t' || b == '\r' || b == '\n') {
                            leadingWs++;
                            if (leadingWs > maxBytes) {
                                throw new Emby.Failure(0, Emby.Failure.Reason.FILE_TOO_LARGE, "Kodi", "Kodi response too large");
                            }
                            continue;
                        }
                        if (b != '{') {
                            throw new IOException("Unexpected byte in Kodi TCP stream");
                        }
                        depth = 1;
                        out.write(b);
                        if (out.size() > maxBytes) {
                            throw new Emby.Failure(0, Emby.Failure.Reason.FILE_TOO_LARGE, "Kodi", "Kodi response too large");
                        }
                        continue;
                    }
                    out.write(b);
                    if (out.size() > maxBytes) {
                        throw new Emby.Failure(0, Emby.Failure.Reason.FILE_TOO_LARGE, "Kodi", "Kodi response too large");
                    }
                    if (inString) {
                        if (escaped) {
                            escaped = false;
                        } else if (b == '\\') {
                            escaped = true;
                        } else if (b == '"') {
                            inString = false;
                        }
                    } else {
                        if (b == '"') {
                            inString = true;
                        } else if (b == '{') {
                            depth++;
                        } else if (b == '}') {
                            depth--;
                            if (depth == 0) {
                                return new String(out.toByteArray(), StandardCharsets.UTF_8);
                            }
                        }
                    }
                }
            }
        }
    }

    private JSONObject rpcHttp(String httpBase, String method, JSONObject params) throws IOException, JSONException {
        JSONObject req = new JSONObject()
                .put("jsonrpc", "2.0")
                .put("id", nextId.getAndIncrement())
                .put("method", method)
                .put("params", params);
        HttpURLConnection c = (HttpURLConnection) new URL(httpBase + "/jsonrpc").openConnection();
        try {
            byte[] body = req.toString().getBytes(StandardCharsets.UTF_8);
            c.setInstanceFollowRedirects(false);
            c.setConnectTimeout(6000);
            c.setReadTimeout(12000);
            c.setDoOutput(true);
            c.setRequestProperty("Content-Type", "application/json");
            c.setRequestProperty("Connection", "close");
            if (user != null && !user.isEmpty()) {
                String auth = base64Encode((user + ":" + (password == null ? "" : password)).getBytes(StandardCharsets.UTF_8));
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
                    if (out.size() > maxResponseBytes) {
                        throw new Emby.Failure(0, Emby.Failure.Reason.FILE_TOO_LARGE, "Kodi", "Kodi response too large");
                    }
                }
                return new JSONObject(out.toString(StandardCharsets.UTF_8.name()));
            }
        } finally {
            c.disconnect();
        }
    }

    private static final char[] B64 = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789+/".toCharArray();

    /** Pure-Java Base64 encoder (works identically on all Android API levels and JVM unit tests). */
    private static String base64Encode(byte[] data) {
        StringBuilder sb = new StringBuilder(((data.length + 2) / 3) * 4);
        int i = 0;
        while (i < data.length) {
            int b0 = data[i++] & 0xFF;
            int b1 = i < data.length ? (data[i++] & 0xFF) : -1;
            int b2 = i < data.length ? (data[i++] & 0xFF) : -1;
            sb.append(B64[b0 >>> 2]);
            sb.append(B64[((b0 & 0x03) << 4) | (b1 >= 0 ? (b1 >>> 4) : 0)]);
            sb.append(b1 >= 0 ? B64[((b1 & 0x0F) << 2) | (b2 >= 0 ? (b2 >>> 6) : 0)] : '=');
            sb.append(b2 >= 0 ? B64[b2 & 0x3F] : '=');
        }
        return sb.toString();
    }
}
