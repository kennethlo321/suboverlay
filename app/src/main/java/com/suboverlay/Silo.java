package com.suboverlay;

import android.content.SharedPreferences;
import java.io.IOException;
import java.net.HttpURLConnection;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.text.ParseException;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.TimeZone;
import java.util.concurrent.atomic.AtomicBoolean;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/**
 * Silo media platform connector (reuses Jellyfin.java for sign-in, item info, and HTTP plumbing).
 * Never calls /Sessions; identifies playback via MediaMetadata.METADATA_KEY_MEDIA_ID -> item UUID,
 * with Resume and /Items search fallbacks, and handles 503/429 Retry-After subtitle extraction waits.
 */
final class Silo extends Jellyfin {
    static final long DEFAULT_RETRY_AFTER_MS = 5_000L;
    static final long MAX_DOWNLOAD_RETRY_MS = 180_000L;
    static final long EXACT_DURATION_TOLERANCE_MS = 2_000L;
    static final double DIRECT_DURATION_TOLERANCE_RATIO = 0.10;

    interface Clock { long nowMs(); }
    interface Sleeper { void sleep(long ms, AtomicBoolean cancel, Object lock) throws MkvSubtitles.CancelledException; }

    private volatile AtomicBoolean cancelFlag;
    private volatile HttpURLConnection activeConn;
    private final Object cancelLock = new Object();
    Clock clock = System::currentTimeMillis;
    Sleeper sleeper = Silo::defaultSleep;

    Silo(String deviceId) {
        super(deviceId, "silo", "Silo");
    }

    static Silo fromPrefs(SharedPreferences prefs, String deviceId) {
        Silo s = new Silo(deviceId);
        s.base = prefs.getString("platform_host_silo", "");
        s.token = PlatformConfig.token(prefs, "silo");
        s.userId = prefs.getString("platform_uid_silo", "");
        return s;
    }

    void setCancelFlag(AtomicBoolean flag) {
        this.cancelFlag = flag;
    }

    void cancel() {
        AtomicBoolean f = cancelFlag;
        if (f != null) f.set(true);
        synchronized (cancelLock) {
            cancelLock.notifyAll();
        }
        HttpURLConnection c = activeConn;
        if (c != null) {
            try { c.disconnect(); } catch (Exception ignored) {}
        }
    }

    private boolean isCancelled() {
        AtomicBoolean f = cancelFlag;
        return (f != null && f.get()) || Thread.currentThread().isInterrupted();
    }

    private static void defaultSleep(long ms, AtomicBoolean cancel, Object lock) throws MkvSubtitles.CancelledException {
        if (ms <= 0) return;
        long deadline = System.currentTimeMillis() + ms;
        synchronized (lock) {
            while (true) {
                if ((cancel != null && cancel.get()) || Thread.currentThread().isInterrupted()) {
                    throw new MkvSubtitles.CancelledException();
                }
                long rem = deadline - System.currentTimeMillis();
                if (rem <= 0) return;
                try {
                    lock.wait(rem);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    throw new MkvSubtitles.CancelledException();
                }
            }
        }
    }

    /**
     * Tries the user-typed address first; on failure, retries port 8096 on the same host ONLY when
     * no port was specified (and not explicit HTTPS or a reverse-proxy path) or port 8090 was given.
     */
    @Override String find(String typed) throws IOException {
        try {
            return super.find(typed);
        } catch (IOException firstError) {
            String alt = fallbackPort8096Address(typed);
            if (alt == null) throw firstError;
            return super.find(alt);
        }
    }

    /**
     * Computes a fallback host:8096 address when the user omitted the port (without HTTPS or path)
     * or entered Silo's web UI port 8090. Returns null for custom ports or reverse-proxy addresses.
     */
    static String fallbackPort8096Address(String typed) {
        if (typed == null) return null;
        String t = typed.trim().replaceAll("/+$", "").replaceAll("(?i)/web(/.*)?$", "");
        if (t.isEmpty()) return null;

        String scheme = "";
        String rest = t;
        if (t.regionMatches(true, 0, "https" + "://", 0, 8)) {
            scheme = t.substring(0, 8);
            rest = t.substring(8);
        } else if (t.regionMatches(true, 0, "http" + "://", 0, 7)) {
            scheme = t.substring(0, 7);
            rest = t.substring(7);
        }
        if (rest.isEmpty()) return null;
        // Reverse proxy with path: never rewrite
        if (rest.indexOf('/') >= 0) return null;

        String host;
        String port = null;
        if (rest.startsWith("[")) {
            int close = rest.indexOf(']');
            if (close < 0) return null;
            host = rest.substring(0, close + 1);
            if (close + 1 < rest.length()) {
                if (rest.charAt(close + 1) != ':') return null;
                port = rest.substring(close + 2);
            }
        } else {
            int colon = rest.lastIndexOf(':');
            if (colon >= 0) {
                host = rest.substring(0, colon);
                port = rest.substring(colon + 1);
            } else {
                host = rest;
            }
        }
        if (host.isEmpty()) return null;

        if (port != null) {
            if ("8090".equals(port)) return scheme + host + ":8096";
            return null; // 8096 or any other explicit port: never rewrite
        }
        // Explicit HTTPS without port is a reverse-proxy address: never rewrite
        if (("https" + "://").equalsIgnoreCase(scheme)) return null;
        return scheme + host + ":8096";
    }

    /** Never call /Sessions for Silo (returns only same-token playback). */
    @Override public Emby.Playing playing(String shown, long duration, boolean lastTry) {
        return null;
    }

    /** For user-added third-party Silo apps: strictly delegates to findVideo() without /Sessions. */
    @Override public Emby.Playing playingStrict(String shown, long duration, String buildModel, String globalDeviceName)
            throws IOException, JSONException {
        return findVideo(shown, "", duration);
    }

    /** Never call /Sessions for Silo. */
    @Override public MediaClient.SessionState sessionState(String itemId) {
        return null;
    }

    /** Never call /Sessions for Silo. */
    @Override public MediaClient.SessionState deviceSession(String pkg, String buildModel, String globalDeviceName) {
        return null;
    }

    /** Never use Jellyfin's Timeline.fit-based recent() for Silo. */
    @Override public Emby.Playing recent(String shown, long duration) {
        return null;
    }

    /**
     * Resolves the currently playing video on Silo without calling /Sessions:
     * 1) Direct item lookup from MediaMetadata.METADATA_KEY_MEDIA_ID -> UUID
     * 2) /Users/{userId}/Items/Resume exact name + <2s duration
     * 3) /Items?SearchTerm=... exact name + <2s duration (unique match only)
     */
    Emby.Playing findVideo(String shown, String mediaId, long duration) throws IOException, JSONException {
        if (isCancelled()) throw new MkvSubtitles.CancelledException();
        if (isNonVideoMediaId(mediaId)) {
            Emby.Playing skip = new Emby.Playing();
            skip.music = true;
            return skip;
        }

        // Step 1: Direct lookup by converted mediaId
        String directId = mediaIdToItemId(mediaId);
        if (directId != null && userId != null && !userId.isEmpty()) {
            try {
                JSONObject item = new JSONObject(call("GET",
                        "/Users/" + userId + "/Items/" + directId + "?Fields=MediaSources,ProviderIds,OriginalTitle",
                        null, 20000));
                if (isCancelled()) throw new MkvSubtitles.CancelledException();
                String type = item.optString("Type", "");
                if (!type.isEmpty() && !isAllowedVideoType(type)) {
                    Emby.Playing skip = new Emby.Playing();
                    skip.music = true;
                    return skip;
                }
                boolean untrustedDur = duration <= 0L || duration < CaptionService.MIN_VIDEO_DURATION_MS;
                if (matchesDurationTolerance(item, duration, DIRECT_DURATION_TOLERANCE_RATIO)
                        || (untrustedDur && matchesDisplayedName(shown, item.optString("Name", "")))) {
                    Emby.Playing p = new Emby.Playing();
                    p.itemId = item.optString("Id", directId);
                    p.sourceId = pickBestMediaSourceId(item, duration);
                    return p;
                }
            } catch (Emby.Failure f) {
                if (f.code == 401) throw f;
                // Not found or server error: fall through to Resume & Search
            }
        }

        if (isCancelled()) throw new MkvSubtitles.CancelledException();

        // Step 2: /Users/{userId}/Items/Resume (exact Name + <2s duration)
        if (userId != null && !userId.isEmpty()) {
            try {
                JSONArray resume = new JSONObject(call("GET",
                        "/Users/" + userId + "/Items/Resume?MediaTypes=Video&Limit=8", null, 20000))
                        .optJSONArray("Items");
                Emby.Playing match = matchByNameAndDuration(resume, shown, duration, false);
                if (match != null) return match;
            } catch (Emby.Failure f) {
                if (f.code == 401) throw f;
            }
        }

        if (isCancelled()) throw new MkvSubtitles.CancelledException();

        // Step 3: GET /Items?SearchTerm=<title>&IncludeItemTypes=Movie,Episode&Recursive=true&Limit=20 (unique match only)
        String term = primaryTitle(shown);
        if (!term.isEmpty()) {
            String encoded = URLEncoder.encode(term, StandardCharsets.UTF_8.name());
            try {
                JSONArray items = new JSONObject(call("GET",
                        "/Items?SearchTerm=" + encoded + "&IncludeItemTypes=Movie,Episode&Recursive=true&Limit=20",
                        null, 20000)).optJSONArray("Items");
                Emby.Playing match = matchByNameAndDuration(items, shown, duration, true);
                if (match != null) return match;
            } catch (Emby.Failure f) {
                if (f.code == 401) throw f;
            }
        }
        return null;
    }

    /**
     * Downloads a subtitle stream, retrying on HTTP 503 or 429 according to Retry-After
     * (default 5s) up to ~3 minutes total, and cancelling immediately on video change or stop.
     */
    @Override public String download(String itemId, Emby.Subtitle t) throws IOException {
        String path = "/Videos/" + itemId + "/" + t.sourceId + "/Subtitles/" + t.index + "/Stream.srt";
        long startMs = clock.nowMs();
        while (true) {
            if (isCancelled()) throw new MkvSubtitles.CancelledException();
            HttpURLConnection c = open(base + path, 180000, true);
            activeConn = c;
            try {
                c.setInstanceFollowRedirects(false);
                c.setRequestMethod("GET");
                int code = c.getResponseCode();
                if (isCancelled()) throw new MkvSubtitles.CancelledException();
                if (code >= 300 && code < 400) return elsewhere(c, 180000);
                if (code == 401) throw new Emby.Failure(code, Emby.Failure.Reason.BAD_CREDENTIALS, displayName, "Invalid username or password.");
                if (code == 503 || code == 429) {
                    long now = clock.nowMs();
                    long waitMs = parseRetryAfterMs(c.getHeaderField("Retry-After"), now);
                    long elapsed = Math.max(0L, now - startMs);
                    if (elapsed + waitMs > MAX_DOWNLOAD_RETRY_MS) {
                        throw new Emby.Failure(code, Emby.Failure.Reason.HTTP_ERROR, displayName, displayName + " HTTP " + code);
                    }
                    c.disconnect();
                    activeConn = null;
                    sleeper.sleep(waitMs, cancelFlag, cancelLock);
                    continue;
                }
                if (code < 200 || code >= 300) {
                    throw new Emby.Failure(code, Emby.Failure.Reason.HTTP_ERROR, displayName, displayName + " HTTP " + code);
                }
                String body = read(c.getInputStream());
                if (isCancelled()) throw new MkvSubtitles.CancelledException();
                return body;
            } catch (IOException e) {
                if (isCancelled()) throw new MkvSubtitles.CancelledException();
                throw e;
            } finally {
                if (activeConn == c) activeConn = null;
                c.disconnect();
            }
        }
    }

    static long parseRetryAfterMs(String header, long nowMs) {
        if (header == null) return DEFAULT_RETRY_AFTER_MS;
        String h = header.trim();
        if (h.isEmpty()) return DEFAULT_RETRY_AFTER_MS;
        try {
            long sec = Long.parseLong(h);
            return sec > 0 ? sec * 1000L : DEFAULT_RETRY_AFTER_MS;
        } catch (NumberFormatException ignored) {}
        try {
            SimpleDateFormat fmt = new SimpleDateFormat("EEE, dd MMM yyyy HH:mm:ss zzz", Locale.US);
            fmt.setTimeZone(TimeZone.getTimeZone("GMT"));
            Date d = fmt.parse(h);
            if (d != null) {
                long diff = d.getTime() - nowMs;
                if (diff > 0) return diff;
            }
        } catch (ParseException ignored) {}
        return DEFAULT_RETRY_AFTER_MS;
    }

    static boolean isAllowedVideoType(String type) {
        return "Movie".equalsIgnoreCase(type)
                || "Episode".equalsIgnoreCase(type)
                || "Video".equalsIgnoreCase(type);
    }

    static boolean isNonVideoMediaId(String mediaId) {
        if (mediaId == null) return false;
        String s = mediaId.trim().toLowerCase(Locale.ROOT);
        return s.startsWith("audiobook-") || s.startsWith("book-")
                || s.startsWith("track-") || s.startsWith("music-")
                || s.startsWith("album-") || s.startsWith("podcast-");
    }

    /**
     * Checks whether the item (or any of its MediaSources) has a duration within `ratio` (e.g. 0.10 = 10%)
     * of the MediaSession duration. Passes when MediaSession duration is unknown (<= 0).
     */
    static boolean matchesDurationTolerance(JSONObject item, long sessionDurationMs, double ratio) {
        if (sessionDurationMs <= 0) return true;
        boolean sawAny = false;
        JSONArray sources = item.optJSONArray("MediaSources");
        if (sources != null && sources.length() > 0) {
            for (int i = 0; i < sources.length(); i++) {
                JSONObject src = sources.optJSONObject(i);
                if (src == null) continue;
                long durMs = src.optLong("RunTimeTicks", 0L) / 10000L;
                if (durMs <= 0) continue;
                sawAny = true;
                if (Math.abs(durMs - sessionDurationMs) <= sessionDurationMs * ratio) return true;
            }
        }
        long itemDurMs = item.optLong("RunTimeTicks", 0L) / 10000L;
        if (itemDurMs > 0) {
            sawAny = true;
            if (Math.abs(itemDurMs - sessionDurationMs) <= sessionDurationMs * ratio) return true;
        }
        return !sawAny;
    }

    /** Picks the MediaSource whose RunTimeTicks is closest to sessionDurationMs (tie -> first). */
    static String pickBestMediaSourceId(JSONObject item, long sessionDurationMs) {
        JSONArray sources = item.optJSONArray("MediaSources");
        if (sources == null || sources.length() == 0) return null;
        String bestId = null;
        long bestDiff = Long.MAX_VALUE;
        for (int i = 0; i < sources.length(); i++) {
            JSONObject src = sources.optJSONObject(i);
            if (src == null) continue;
            String id = src.optString("Id", "");
            if (id.isEmpty()) continue;
            if (bestId == null) bestId = id;
            if (sessionDurationMs > 0) {
                long durMs = src.optLong("RunTimeTicks", 0L) / 10000L;
                if (durMs > 0) {
                    long diff = Math.abs(durMs - sessionDurationMs);
                    if (diff < bestDiff) {
                        bestDiff = diff;
                        bestId = id;
                    }
                }
            }
        }
        return bestId;
    }

    static String primaryTitle(String shown) {
        if (shown == null) return "";
        for (String part : shown.split("\\|")) {
            String t = part.trim();
            if (!t.isEmpty()) return t;
        }
        return "";
    }

    static boolean matchesDisplayedName(String shown, String itemName) {
        if (shown == null || itemName == null) return false;
        String target = itemName.trim();
        if (target.isEmpty()) return false;
        for (String part : shown.split("\\|")) {
            if (part.trim().equalsIgnoreCase(target)) return true;
        }
        return false;
    }

    static boolean hasDurationWithin(JSONObject item, long sessionDurationMs, long maxDiffMs) {
        if (sessionDurationMs <= 0) return false;
        JSONArray sources = item.optJSONArray("MediaSources");
        if (sources != null) {
            for (int i = 0; i < sources.length(); i++) {
                JSONObject src = sources.optJSONObject(i);
                if (src == null) continue;
                long durMs = src.optLong("RunTimeTicks", 0L) / 10000L;
                if (durMs > 0 && Math.abs(durMs - sessionDurationMs) < maxDiffMs) return true;
            }
        }
        long itemDurMs = item.optLong("RunTimeTicks", 0L) / 10000L;
        return itemDurMs > 0 && Math.abs(itemDurMs - sessionDurationMs) < maxDiffMs;
    }

    /**
     * Matches items by exact Name + <2s duration difference + allowed Video Type.
     * When duration is untrusted (<= 0 or < 3 min), requires an exact name match (plus S/E match if present)
     * AND strictly requires a unique match (returns null if >1 item matches).
     * When requireUnique is true (Search fallback), returns null unless exactly one item matches.
     */
    static Emby.Playing matchByNameAndDuration(JSONArray items, String shown, long durationMs, boolean requireUnique) {
        if (items == null || items.length() == 0) return null;
        boolean untrustedDur = durationMs <= 0L || durationMs < CaptionService.MIN_VIDEO_DURATION_MS;
        boolean mustBeUnique = requireUnique || untrustedDur;
        GenericMediaClient.ParsedTitle sp = untrustedDur && shown != null ? GenericMediaClient.parseTitle(shown) : null;
        Emby.Playing matched = null;
        int matchCount = 0;
        for (int i = 0; i < items.length(); i++) {
            JSONObject item = items.optJSONObject(i);
            if (item == null) continue;
            String type = item.optString("Type", "");
            if (!type.isEmpty() && !isAllowedVideoType(type)) continue;
            if (!matchesDisplayedName(shown, item.optString("Name", ""))) continue;
            if (untrustedDur) {
                if (sp != null && sp.season > 0 && sp.episode > 0) {
                    int is = item.optInt("ParentIndexNumber", 0);
                    int ie = item.optInt("IndexNumber", 0);
                    if (is > 0 && ie > 0 && (is != sp.season || ie != sp.episode)) continue;
                }
            } else if (!hasDurationWithin(item, durationMs, EXACT_DURATION_TOLERANCE_MS)) {
                continue;
            }

            Emby.Playing p = new Emby.Playing();
            p.itemId = item.optString("Id", "");
            if (p.itemId.isEmpty()) continue;
            p.sourceId = pickBestMediaSourceId(item, untrustedDur ? 0L : durationMs);
            matchCount++;
            if (mustBeUnique && matchCount > 1) return null;
            if (matched == null) matched = p;
        }
        return matched;
    }

    /**
     * Converts Silo's MediaMetadata.METADATA_KEY_MEDIA_ID into a 16-byte lowercase hyphenated item UUID.
     * Returns null when the mediaId is blank, non-video (e.g. audiobook), malformed, or exceeds 16 bytes.
     */
    static String mediaIdToItemId(String mediaId) {
        if (mediaId == null) return null;
        String s = mediaId.trim();
        if (s.isEmpty()) return null;

        byte[] out = new byte[16];
        out[0] = 0x02;

        if (s.startsWith("local-")) {
            String hex = s.substring(6);
            if (hex.length() != 28) return null;
            out[1] = (byte) 0xC4;
            for (int i = 0; i < 14; i++) {
                int hi = hexDigit(hex.charAt(i * 2));
                int lo = hexDigit(hex.charAt(i * 2 + 1));
                if (hi < 0 || lo < 0) return null;
                out[2 + i] = (byte) ((hi << 4) | lo);
            }
            return formatUuid(out);
        }

        if (s.startsWith("movie-")) {
            String[] parts = s.substring(6).split("-", -1);
            if (parts.length != 2) return null;
            int src = sourceCode(parts[0]);
            if (src < 0) return null;
            String digits = normalizeSourceDigits(parts[0], parts[1]);
            if (digits == null) return null;
            Long num = parseUnsignedDigits(digits);
            if (num == null) return null;
            out[1] = (byte) 0xC0;
            out[2] = (byte) src;
            int pos = writeVarint(out, 3, digits.length());
            if (pos < 0) return null;
            pos = writeVarint(out, pos, num);
            if (pos < 0) return null;
            return formatUuid(out);
        }

        if (s.startsWith("episode-")) {
            String[] parts = s.substring(8).split("-", -1);
            if (parts.length != 4) return null;
            int src = sourceCode(parts[0]);
            if (src < 0) return null;
            String digits = normalizeSourceDigits(parts[0], parts[1]);
            if (digits == null) return null;
            Long seriesNum = parseUnsignedDigits(digits);
            Long season = parseUnsignedDigits(parts[2]);
            Long episode = parseUnsignedDigits(parts[3]);
            if (seriesNum == null || season == null || episode == null) return null;
            out[1] = (byte) 0xC3;
            out[2] = (byte) src;
            int pos = writeVarint(out, 3, digits.length());
            if (pos < 0) return null;
            pos = writeVarint(out, pos, seriesNum);
            if (pos < 0) return null;
            pos = writeVarint(out, pos, season);
            if (pos < 0) return null;
            pos = writeVarint(out, pos, episode);
            if (pos < 0) return null;
            return formatUuid(out);
        }

        if (isAllAsciiDigits(s)) {
            long val;
            try {
                val = Long.parseUnsignedLong(s);
            } catch (NumberFormatException e) {
                return null;
            }
            for (int i = 0; i < 8; i++) {
                out[8 + i] = (byte) ((val >>> (56 - i * 8)) & 0xFF);
            }
            return formatUuid(out);
        }

        return null;
    }

    private static int sourceCode(String src) {
        if ("tmdb".equals(src)) return 1;
        if ("imdb".equals(src)) return 2;
        if ("tvdb".equals(src)) return 3;
        return -1;
    }

    private static String normalizeSourceDigits(String src, String raw) {
        if (raw == null || raw.isEmpty()) return null;
        String d = raw;
        if ("imdb".equals(src) && (d.startsWith("tt") || d.startsWith("TT"))) {
            d = d.substring(2);
        }
        return isAllAsciiDigits(d) ? d : null;
    }

    private static boolean isAllAsciiDigits(String s) {
        if (s == null || s.isEmpty()) return false;
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c < '0' || c > '9') return false;
        }
        return true;
    }

    private static Long parseUnsignedDigits(String digits) {
        if (!isAllAsciiDigits(digits)) return null;
        try {
            return Long.parseUnsignedLong(digits);
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private static int writeVarint(byte[] buf, int pos, long unsignedVal) {
        long v = unsignedVal;
        do {
            if (pos >= buf.length) return -1;
            int b = (int) (v & 0x7FL);
            v >>>= 7;
            if (v != 0) b |= 0x80;
            buf[pos++] = (byte) b;
        } while (v != 0);
        return pos;
    }

    private static int hexDigit(char c) {
        if (c >= '0' && c <= '9') return c - '0';
        if (c >= 'a' && c <= 'f') return c - 'a' + 10;
        if (c >= 'A' && c <= 'F') return c - 'A' + 10;
        return -1;
    }

    private static String formatUuid(byte[] b) {
        char[] hex = "0123456789abcdef".toCharArray();
        StringBuilder sb = new StringBuilder(36);
        for (int i = 0; i < 16; i++) {
            if (i == 4 || i == 6 || i == 8 || i == 10) sb.append('-');
            int v = b[i] & 0xFF;
            sb.append(hex[v >>> 4]).append(hex[v & 0x0F]);
        }
        return sb.toString();
    }
}
