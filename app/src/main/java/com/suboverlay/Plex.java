package com.suboverlay;

import android.content.SharedPreferences;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/**
 * Plex Media Server connector (zero dependencies).
 * Reads active sessions (/status/sessions), metadata + IMDb GUID + subtitle streams (/library/metadata/{id}),
 * and downloads external/sidecar subtitle streams directly with X-Plex-Token.
 */
final class Plex implements MediaClient {
    private static final int MAX = 20 * 1024 * 1024;

    String base, token;
    private final String clientId;

    Plex(String clientId) { this.clientId = clientId; }

    static Plex fromPrefs(SharedPreferences prefs, String clientId) {
        Plex p = new Plex(clientId);
        p.base = normalizeHost(prefs.getString("platform_host_plex", ""));
        p.token = PlatformConfig.token(prefs, "plex");
        return p;
    }

    @Override public String platformId() { return "plex"; }

    static String normalizeHost(String typed) {
        String t = typed == null ? "" : typed.trim().replaceAll("/+$", "");
        if (t.isEmpty()) return "";
        if (!t.matches("(?i)https?://.*")) t = "http://" + t;
        return t;
    }

    /** Verifies host + X-Plex-Token and returns the server's friendly name. */
    String verify(String typedHost, String plexToken) throws IOException, JSONException {
        String t = typedHost == null ? "" : typedHost.trim().replaceAll("/+$", "");
        if (t.isEmpty()) throw new Emby.Failure(0, Emby.Failure.Reason.EMPTY_HOST, "Plex", "Enter Plex server address.");
        if (plexToken == null || plexToken.trim().isEmpty()) throw new Emby.Failure(401, Emby.Failure.Reason.MISSING_CREDENTIALS, "Plex", "Enter X-Plex-Token.");
        token = plexToken.trim();
        List<String> roots = new ArrayList<>();
        if (t.matches("(?i)https?://.*")) roots.add(t);
        else { roots.add("https://" + t); roots.add("http://" + t); }
        IOException last = null;
        for (String root : roots) {
            try {
                base = root;
                JSONObject mc = new JSONObject(get("/")).getJSONObject("MediaContainer");
                return mc.optString("friendlyName", "Plex");
            } catch (IOException e) {
                last = e;
            }
        }
        throw last != null ? last : new Emby.Failure(0, Emby.Failure.Reason.SERVER_NOT_FOUND, "Plex", "Plex server not found.");
    }

    static final class Pin {
        final long id;
        final String code;
        Pin(long id, String code) { this.id = id; this.code = code; }
    }

    /** Official Plex PIN auth: returns a 4-char code for https://plex.tv/link. */
    Pin requestPin() throws IOException, JSONException {
        HttpURLConnection c = (HttpURLConnection) new URL("https://plex.tv/api/v2/pins").openConnection();
        try {
            c.setInstanceFollowRedirects(false);
            c.setRequestMethod("POST");
            c.setConnectTimeout(10000);
            c.setReadTimeout(15000);
            c.setDoOutput(true);
            c.setRequestProperty("Accept", "application/json");
            c.setRequestProperty("X-Plex-Client-Identifier", clientId);
            c.setRequestProperty("X-Plex-Product", "SubOverlay");
            c.setFixedLengthStreamingMode(0);
            int code = c.getResponseCode();
            if (code < 200 || code >= 300) throw new Emby.Failure(code, Emby.Failure.Reason.HTTP_ERROR, "Plex", "Plex PIN HTTP " + code);
            JSONObject o = new JSONObject(read(c.getInputStream()));
            return new Pin(o.getLong("id"), o.getString("code"));
        } finally {
            c.disconnect();
        }
    }

    /** Polls Plex PIN once; returns authToken once approved, or null while pending. */
    String pollPin(long pinId) throws IOException, JSONException {
        HttpURLConnection c = (HttpURLConnection) new URL("https://plex.tv/api/v2/pins/" + pinId).openConnection();
        try {
            c.setInstanceFollowRedirects(false);
            c.setConnectTimeout(10000);
            c.setReadTimeout(15000);
            c.setRequestProperty("Accept", "application/json");
            c.setRequestProperty("X-Plex-Client-Identifier", clientId);
            c.setRequestProperty("X-Plex-Product", "SubOverlay");
            int code = c.getResponseCode();
            if (code < 200 || code >= 300) return null;
            JSONObject o = new JSONObject(read(c.getInputStream()));
            String tok = o.optString("authToken");
            return (tok == null || tok.isEmpty() || "null".equals(tok)) ? null : tok;
        } finally {
            c.disconnect();
        }
    }

    /** Discovers the user's primary reachable Plex Media Server URL after PIN sign-in (owned first, local -> remote -> relay). */
    String discoverServer(String authToken) throws IOException, JSONException {
        token = authToken;
        HttpURLConnection c = (HttpURLConnection) new URL("https://plex.tv/api/v2/resources?includeHttps=1&includeRelay=1").openConnection();
        try {
            c.setInstanceFollowRedirects(false);
            c.setConnectTimeout(10000);
            c.setReadTimeout(15000);
            c.setRequestProperty("Accept", "application/json");
            c.setRequestProperty("X-Plex-Token", authToken);
            c.setRequestProperty("X-Plex-Client-Identifier", clientId);
            c.setRequestProperty("X-Plex-Product", "SubOverlay");
            int code = c.getResponseCode();
            if (code != 200) {
                throw new Emby.Failure(code, Emby.Failure.Reason.HTTP_ERROR, "Plex", "Plex resources HTTP " + code);
            }
            JSONArray resources = new JSONArray(read(c.getInputStream()));
            return selectReachableServer(resources, authToken);
        } finally {
            c.disconnect();
        }
    }

    /** Selects the best reachable server from Plex /resources JSON; updates base & per-server accessToken. */
    String selectReachableServer(JSONArray resources, String fallbackToken) throws IOException {
        List<JSONObject> servers = new ArrayList<>();
        for (int i = 0; resources != null && i < resources.length(); i++) {
            JSONObject r = resources.optJSONObject(i);
            if (r != null && r.optString("provides").contains("server")) {
                servers.add(r);
            }
        }
        // Prefer owned servers before shared servers
        servers.sort((a, b) -> Boolean.compare(b.optBoolean("owned", false), a.optBoolean("owned", false)));

        for (JSONObject srv : servers) {
            String srvToken = srv.optString("accessToken", "").trim();
            if (srvToken.isEmpty()) srvToken = fallbackToken;
            JSONArray conns = srv.optJSONArray("connections");
            if (conns == null || conns.length() == 0) continue;
            List<JSONObject> ordered = new ArrayList<>();
            for (int k = 0; k < conns.length(); k++) {
                JSONObject conn = conns.optJSONObject(k);
                if (conn != null && !conn.optString("uri", "").isEmpty()) ordered.add(conn);
            }
            // Test order: local (0) -> remote (1) -> relay (2)
            ordered.sort((a, b) -> Integer.compare(connectionPriority(a), connectionPriority(b)));
            for (JSONObject conn : ordered) {
                String uri = conn.optString("uri", "").trim();
                if (uri.isEmpty()) continue;
                if (probeServerConnection(uri, srvToken)) {
                    this.base = uri;
                    this.token = srvToken;
                    return uri;
                }
            }
        }
        throw new Emby.Failure(0, Emby.Failure.Reason.SERVER_NOT_FOUND, "Plex", "No reachable Plex server found.");
    }

    private static int connectionPriority(JSONObject conn) {
        if (conn.optBoolean("relay", false)) return 2;
        return conn.optBoolean("local", false) ? 0 : 1;
    }

    boolean probeServerConnection(String uri, String serverToken) {
        HttpURLConnection c = null;
        try {
            c = (HttpURLConnection) new URL(uri + "/").openConnection();
            c.setInstanceFollowRedirects(false);
            c.setConnectTimeout(4000);
            c.setReadTimeout(4000);
            c.setRequestProperty("Accept", "application/json");
            if (serverToken != null && !serverToken.isEmpty()) c.setRequestProperty("X-Plex-Token", serverToken);
            c.setRequestProperty("X-Plex-Client-Identifier", clientId);
            c.setRequestProperty("X-Plex-Product", "SubOverlay");
            c.setRequestProperty("Connection", "close");
            int code = c.getResponseCode();
            return code >= 200 && code < 300;
        } catch (IOException ignored) {
            return false;
        } finally {
            if (c != null) c.disconnect();
        }
    }

    String resolvedToken() {
        return token;
    }

    @Override public Emby.Playing playing(String shown, long duration, boolean lastTry) throws IOException, JSONException {
        return playing(shown, duration, lastTry, "", "");
    }

    @Override public Emby.Playing playing(String shown, long duration, boolean lastTry,
                                          String buildModel, String globalDeviceName) throws IOException, JSONException {
        return playingInternal(shown, duration, lastTry, false, buildModel, globalDeviceName);
    }

    @Override public Emby.Playing playingStrict(String shown, long duration,
                                                String buildModel, String globalDeviceName) throws IOException, JSONException {
        return playingInternal(shown, duration, false, true, buildModel, globalDeviceName);
    }

    private Emby.Playing playingInternal(String shown, long duration, boolean lastTry, boolean strict,
                                         String buildModel, String globalDeviceName) throws IOException, JSONException {
        try {
            JSONObject mc = new JSONObject(get("/status/sessions")).optJSONObject("MediaContainer");
            return matchSessions(mc == null ? null : mc.optJSONArray("Metadata"),
                    shown, duration, lastTry, strict, buildModel, globalDeviceName);
        } catch (Emby.Failure f) {
            // Shared Plex accounts lack permission to read /status/sessions (HTTP 401 or 403).
            // This does NOT mean sign-in expired: fall back to /library/onDeck and /search.
            if (f.code == 401 || f.code == 403) {
                return matchFallbackOnDeckAndSearch(shown, duration);
            }
            throw f;
        }
    }

    @Override public MediaClient.SessionState sessionState(String itemId) throws IOException, JSONException {
        try {
            JSONObject mc = new JSONObject(get("/status/sessions")).optJSONObject("MediaContainer");
            JSONArray list = mc == null ? null : mc.optJSONArray("Metadata");
            if (list != null) {
                for (int i = 0; i < list.length(); i++) {
                    JSONObject m = list.optJSONObject(i);
                    if (m == null) continue;
                    if (itemId != null && !itemId.isEmpty() && !itemId.equals(m.optString("ratingKey"))) continue;
                    long viewOffset = Math.max(0L, m.optLong("viewOffset", 0L));
                    JSONObject playerObj = m.optJSONObject("Player");
                    String pState = playerObj == null ? "" : playerObj.optString("state", "");
                    boolean paused = "paused".equalsIgnoreCase(pState);
                    return new MediaClient.SessionState(true, paused, viewOffset, 0L, 0L);
                }
            }
            return new MediaClient.SessionState(false, false, 0L, 0L, 0L);
        } catch (Emby.Failure f) {
            if (f.code == 401 || f.code == 403) {
                return new MediaClient.SessionState(false, false, 0L, 0L, 0L);
            }
            throw f;
        }
    }

    @Override public Emby.Playing recent(String shown, long duration) throws IOException, JSONException {
        if (duration <= 0L || duration < CaptionService.MIN_VIDEO_DURATION_MS) return null;
        JSONObject mc = new JSONObject(get("/library/onDeck")).optJSONObject("MediaContainer");
        return matchList(mc == null ? null : mc.optJSONArray("Metadata"), shown, duration, false);
    }

    private static boolean matchesPlexThisDevice(JSONObject m, String buildModel, String globalDeviceName) {
        JSONObject player = m == null ? null : m.optJSONObject("Player");
        if (player == null) return false;
        return MediaClient.matchesThisDeviceName(player.optString("title"), buildModel, globalDeviceName)
                || MediaClient.matchesThisDeviceName(player.optString("device"), buildModel, globalDeviceName);
    }

    /**
     * Resolves tied strict matches when all entries represent the same movie/episode
     * (identical non-empty ratingKey OR identical non-empty guid).
     * Prefers the version whose duration is closest to the target duration, breaking ties by first item.
     * Returns null when entries have different or missing guids (cannot disambiguate).
     */
    private static JSONObject pickSameItemOrNull(List<JSONObject> items, long duration) {
        if (items == null || items.isEmpty()) return null;
        if (items.size() == 1) return items.get(0);
        String firstKey = items.get(0).optString("ratingKey", "").trim();
        boolean allSameKey = !firstKey.isEmpty();
        String firstGuid = items.get(0).optString("guid", "").trim();
        boolean allSameGuid = !firstGuid.isEmpty();
        for (int i = 1; i < items.size(); i++) {
            JSONObject m = items.get(i);
            if (allSameKey && !firstKey.equals(m.optString("ratingKey", "").trim())) {
                allSameKey = false;
            }
            if (allSameGuid && !firstGuid.equals(m.optString("guid", "").trim())) {
                allSameGuid = false;
            }
        }
        if (!allSameKey && !allSameGuid) return null;
        JSONObject best = items.get(0);
        if (duration > 0L) {
            long bestDiff = Long.MAX_VALUE;
            for (JSONObject m : items) {
                long len = m.optLong("duration", 0L);
                if (len > 0L) {
                    long diff = Math.abs(len - duration);
                    if (diff < bestDiff) {
                        bestDiff = diff;
                        best = m;
                    }
                }
            }
        }
        return best;
    }

    /**
     * Matches Plex /status/sessions by title, preferring THIS device on same-title ties.
     * When strict is true (user-added third-party apps), never falls back to duration-only sameLength
     * and returns null if multiple distinct items (different ratingKey and different/missing guid)
     * still tie after device disambiguation.
     */
    static Emby.Playing matchSessions(JSONArray list, String shown, long duration, boolean lastTry, boolean strict,
                                      String buildModel, String globalDeviceName) {
        if (list == null) return null;
        boolean untrustedDuration = duration <= 0L || duration < CaptionService.MIN_VIDEO_DURATION_MS;
        Emby.Playing sameLength = null;
        int bestTitleFit = 0;
        int bestDeviceRank = -1;
        int bestFit = 0;
        List<Emby.Playing> bestMatches = new ArrayList<>();
        List<JSONObject> bestRaw = new ArrayList<>();
        for (int i = 0; i < list.length(); i++) {
            JSONObject m = list.optJSONObject(i);
            if (m == null) continue;
            Emby.Playing p = new Emby.Playing();
            p.itemId = m.optString("ratingKey");
            if (p.itemId.isEmpty()) continue;
            p.music = "track".equalsIgnoreCase(m.optString("type"))
                    || "musicVideo".equalsIgnoreCase(m.optString("subtype"));
            long length = m.optLong("duration", 0);
            String title = m.optString("title");
            String show = m.optString("grandparentTitle");
            int titleFit = Timeline.fit(shown, title, show);
            int f = Timeline.fit(shown, untrustedDuration ? 0L : duration, title, show, length);
            if (f > 0) {
                int devRank = matchesPlexThisDevice(m, buildModel, globalDeviceName) ? 1 : 0;
                boolean better;
                boolean tied;
                if (untrustedDuration) {
                    better = (titleFit > bestTitleFit)
                            || (titleFit == bestTitleFit && devRank > bestDeviceRank)
                            || (titleFit == bestTitleFit && devRank == bestDeviceRank && f > bestFit);
                    tied = (titleFit == bestTitleFit && devRank == bestDeviceRank && f == bestFit);
                } else {
                    better = (f > bestFit) || (f == bestFit && devRank > bestDeviceRank);
                    tied = (f == bestFit && devRank == bestDeviceRank);
                }
                if (better) {
                    bestTitleFit = titleFit;
                    bestDeviceRank = devRank;
                    bestFit = f;
                    bestMatches.clear();
                    bestRaw.clear();
                    bestMatches.add(p);
                    bestRaw.add(m);
                } else if (tied) {
                    bestMatches.add(p);
                    bestRaw.add(m);
                }
            }
            if (!strict && !untrustedDuration && !p.music && duration > 0 && Math.abs(length - duration) < 2000) {
                sameLength = p;
            }
        }
        if (!bestMatches.isEmpty()) {
            if (bestMatches.size() == 1) return bestMatches.get(0);
            if (!strict) return bestMatches.get(0);
            JSONObject chosen = pickSameItemOrNull(bestRaw, untrustedDuration ? 0L : duration);
            if (chosen == null) return null;
            int idx = bestRaw.indexOf(chosen);
            return idx >= 0 ? bestMatches.get(idx) : bestMatches.get(0);
        }
        return (!strict && lastTry) ? sameLength : null;
    }

    /**
     * Shared-account fallback when /status/sessions returns 401/403:
     * 1) /library/onDeck (strict exact title + S/E match)
     * 2) /search?query=... (strict exact title + S/E match)
     * Never guesses when >1 distinct item matches and cannot be disambiguated.
     */
    private Emby.Playing matchFallbackOnDeckAndSearch(String shown, long duration) throws IOException, JSONException {
        if (shown == null || shown.replace("|", "").trim().isEmpty()) return null;
        JSONObject onDeckMc = new JSONObject(get("/library/onDeck")).optJSONObject("MediaContainer");
        Emby.Playing hit = matchStrictCatalog(onDeckMc == null ? null : onDeckMc.optJSONArray("Metadata"), shown, duration);
        if (hit != null) return hit;

        GenericMediaClient.ParsedTitle sp = GenericMediaClient.parseTitle(shown);
        String query = !sp.query.isEmpty() ? sp.query : Silo.primaryTitle(shown);
        if (query.isEmpty()) return null;
        String encoded = URLEncoder.encode(query, StandardCharsets.UTF_8.name());
        JSONObject searchMc = new JSONObject(get("/search?query=" + encoded)).optJSONObject("MediaContainer");
        return matchStrictCatalog(searchMc == null ? null : searchMc.optJSONArray("Metadata"), shown, duration);
    }

    private static String normPlex(String s) {
        if (s == null) return "";
        return s.toLowerCase(Locale.ROOT).replaceAll("[^\\p{L}\\p{N}]+", " ").trim();
    }

    /**
     * Strict catalog matcher for Plex /library/onDeck and /search:
     * - Title must match EXACTLY (normalized).
     * - Episodes MUST match season and episode.
     * - If >1 entry matches, tries trustworthy duration (<5s) or year; if multiple versions share the
     *   same non-empty guid (e.g. 1080p + 4K libraries), picks the closest duration (or first on tie);
     *   if guids differ or are missing -> null.
     */
    static Emby.Playing matchStrictCatalog(JSONArray list, String shown, long duration) {
        if (list == null || shown == null || shown.replace("|", "").trim().isEmpty()) return null;
        GenericMediaClient.ParsedTitle sp = GenericMediaClient.parseTitle(shown);
        String normQuery = normPlex(sp.query);
        List<String> shownParts = new ArrayList<>();
        for (String part : shown.split("\\|")) {
            String np = normPlex(part);
            if (!np.isEmpty()) shownParts.add(np);
        }
        if (normQuery.isEmpty() && shownParts.isEmpty()) return null;

        List<JSONObject> exactItems = new ArrayList<>();
        for (int i = 0; i < list.length(); i++) {
            JSONObject m = list.optJSONObject(i);
            if (m == null) continue;
            String ratingKey = m.optString("ratingKey", "");
            if (ratingKey.isEmpty()) continue;
            String type = m.optString("type", "");
            if (!"movie".equalsIgnoreCase(type) && !"episode".equalsIgnoreCase(type)
                    && !"track".equalsIgnoreCase(type) && !"musicVideo".equalsIgnoreCase(m.optString("subtype", ""))) {
                continue;
            }
            String normTitle = normPlex(m.optString("title"));
            String normOrig = normPlex(m.optString("originalTitle"));
            String normShow = normPlex(m.optString("grandparentTitle"));
            boolean isEpisode = "episode".equalsIgnoreCase(type);

            if (isEpisode) {
                int s = m.optInt("parentIndex", 0);
                int e = m.optInt("index", 0);
                if (sp.season > 0 && sp.episode > 0) {
                    if (s != sp.season || e != sp.episode) continue;
                    boolean showExact = !normShow.isEmpty() && (normShow.equals(normQuery) || shownParts.contains(normShow));
                    boolean epExact = !normTitle.isEmpty() && (normTitle.equals(normQuery) || shownParts.contains(normTitle));
                    if (!showExact && !epExact) continue;
                } else {
                    // Shown has no S/E: require exact episode title AND exact show title if show present
                    boolean epExact = !normTitle.isEmpty() && (normTitle.equals(normQuery) || shownParts.contains(normTitle));
                    boolean showExact = normShow.isEmpty() || shownParts.contains(normShow);
                    if (!epExact || !showExact) continue;
                }
            } else {
                if (sp.season > 0 && sp.episode > 0) continue;
                boolean titleExact = (!normTitle.isEmpty() && (normTitle.equals(normQuery) || shownParts.contains(normTitle)))
                        || (!normOrig.isEmpty() && (normOrig.equals(normQuery) || shownParts.contains(normOrig)));
                if (!titleExact) continue;
            }
            exactItems.add(m);
        }
        if (exactItems.isEmpty()) return null;

        JSONObject chosen = null;
        if (exactItems.size() == 1) {
            chosen = exactItems.get(0);
        } else {
            // Prefer items whose full title matches a shown part (e.g. "Wonder Woman 1984" over "Wonder Woman")
            List<JSONObject> pool = exactItems;
            List<JSONObject> fullExact = new ArrayList<>();
            for (JSONObject m : exactItems) {
                String nt = normPlex(m.optString("title"));
                String no = normPlex(m.optString("originalTitle"));
                if ((!nt.isEmpty() && shownParts.contains(nt))
                        || (!no.isEmpty() && shownParts.contains(no))) {
                    fullExact.add(m);
                }
            }
            if (fullExact.size() == 1) {
                chosen = fullExact.get(0);
            } else if (fullExact.size() > 1) {
                pool = fullExact;
            }
            // Try disambiguating by trustworthy duration (<5s) first, then year
            boolean trustworthyDur = duration >= CaptionService.MIN_VIDEO_DURATION_MS;
            long targetDur = trustworthyDur ? duration : 0L;
            if (chosen == null && trustworthyDur) {
                List<JSONObject> byDur = new ArrayList<>();
                for (JSONObject m : pool) {
                    long len = m.optLong("duration", 0L);
                    if (len > 0L && Math.abs(len - duration) < 5_000L) byDur.add(m);
                }
                if (byDur.size() == 1) chosen = byDur.get(0);
                else if (byDur.size() > 1) chosen = pickSameItemOrNull(byDur, targetDur);
            }
            if (chosen == null && sp.year > 0) {
                List<JSONObject> byYear = new ArrayList<>();
                for (JSONObject m : pool) {
                    if (m.optInt("year", 0) == sp.year) byYear.add(m);
                }
                if (byYear.size() == 1) chosen = byYear.get(0);
                else if (byYear.size() > 1) chosen = pickSameItemOrNull(byYear, targetDur);
            }
            if (chosen == null) {
                chosen = pickSameItemOrNull(pool, targetDur);
                if (chosen == null) return null;
            }
        }
        Emby.Playing p = new Emby.Playing();
        p.itemId = chosen.optString("ratingKey");
        p.music = "track".equalsIgnoreCase(chosen.optString("type"))
                || "musicVideo".equalsIgnoreCase(chosen.optString("subtype"));
        return p;
    }

    private Emby.Playing matchList(JSONArray list, String shown, long duration, boolean lastTry) {
        if (list == null) return null;
        boolean untrustedDuration = duration <= 0L || duration < CaptionService.MIN_VIDEO_DURATION_MS;
        Emby.Playing best = null, sameLength = null;
        int fits = 0;
        for (int i = 0; i < list.length(); i++) {
            JSONObject m = list.optJSONObject(i);
            if (m == null) continue;
            Emby.Playing p = new Emby.Playing();
            p.itemId = m.optString("ratingKey");
            p.music = "track".equalsIgnoreCase(m.optString("type"))
                    || "musicVideo".equalsIgnoreCase(m.optString("subtype"));
            long length = m.optLong("duration", 0);
            int f = Timeline.fit(shown, untrustedDuration ? 0L : duration,
                    m.optString("title"), m.optString("grandparentTitle"), length);
            if (f > fits) { best = p; fits = f; }
            if (!untrustedDuration && !p.music && duration > 0 && Math.abs(length - duration) < 2000) sameLength = p;
        }
        return best != null ? best : lastTry ? sameLength : null;
    }

    @Override public Info info(Emby.Playing p) throws IOException, JSONException {
        JSONObject mc = new JSONObject(get("/library/metadata/" + p.itemId + "?includeGuids=1")).getJSONObject("MediaContainer");
        JSONArray meta = mc.optJSONArray("Metadata");
        Info out = new Info();
        out.itemId = p.itemId;
        if (meta == null || meta.length() == 0) return out;
        JSONObject item = meta.getJSONObject(0);
        out.series = item.optString("grandparentRatingKey");
        out.name = item.optString("title");
        out.originalTitle = item.optString("originalTitle");
        out.seriesName = item.optString("grandparentTitle");
        out.season = item.optInt("parentIndex", 0);
        out.episode = item.optInt("index", 0);
        out.itemDuration = Math.max(0L, item.optLong("duration", 0));
        out.duration = out.itemDuration;
        out.imdb = extractImdb(item);

        // If episode has no IMDb GUID, check parent show metadata
        if (!out.series.isEmpty() && out.imdb.isEmpty()) {
            try {
                JSONArray showMeta = new JSONObject(get("/library/metadata/" + out.series + "?includeGuids=1"))
                        .getJSONObject("MediaContainer").optJSONArray("Metadata");
                if (showMeta != null && showMeta.length() > 0) out.imdb = extractImdb(showMeta.getJSONObject(0));
            } catch (Exception ignored) {}
        }

        JSONArray media = item.optJSONArray("Media");
        if (media != null && media.length() > 0) {
            JSONObject m0 = media.getJSONObject(0);
            out.mediaSourceDuration = Math.max(0L, m0.optLong("duration", 0L));
            out.duration = Info.resolveReliableDurationMs(out.mediaSourceDuration, out.itemDuration, 0L, 0L, 0L);
            JSONArray parts = m0.optJSONArray("Part");
            if (parts != null && parts.length() > 0) {
                JSONArray streams = parts.getJSONObject(0).optJSONArray("Stream");
                for (int i = 0; streams != null && i < streams.length(); i++) {
                    JSONObject s = streams.getJSONObject(i);
                    int st = s.optInt("streamType", 0);
                    if (st == 2 && (s.optBoolean("selected") || out.audio.isEmpty())) {
                        out.audio = s.optString("languageCode", s.optString("language"));
                    }
                    if (st != 3) continue; // 3 = Subtitle
                    String streamKey = s.optString("key");
                    String codec = s.optString("codec", "srt");
                    boolean text = !codec.toLowerCase(Locale.ROOT).matches(".*(pgs|dvd|dvb|vobsub|xsub).*");
                    if (streamKey.isEmpty()) continue; // only sidecar/HTTP-downloadable text streams have key
                    Emby.Subtitle t = new Emby.Subtitle();
                    t.sourceId = streamKey; // Plex download path e.g. /library/streams/12345
                    t.index = s.optInt("id", i);
                    t.codec = codec;
                    t.language = s.optString("languageCode", s.optString("language"));
                    t.title = s.optString("extendedDisplayTitle", s.optString("displayTitle", t.language));
                    t.forced = s.optBoolean("forced") || t.title.matches("(?i).*(forced|signs|強制|强制).*");
                    t.text = text;
                    out.tracks.add(t);
                    if (s.optBoolean("selected")) out.picked = t.index;
                }
            }
        }
        return out;
    }

    @Override public String download(String itemId, Emby.Subtitle t) throws IOException {
        if (t.sourceId == null || !t.sourceId.startsWith("/")) throw new Emby.Failure(404, Emby.Failure.Reason.UNSUPPORTED, "Plex", "Subtitle stream not downloadable.");
        byte[] raw = getBytes(t.sourceId);
        return SubtitleEncoding.decode(raw, raw.length, t.language);
    }

    private static String extractImdb(JSONObject item) {
        JSONArray guids = item.optJSONArray("Guid");
        for (int i = 0; guids != null && i < guids.length(); i++) {
            JSONObject g = guids.optJSONObject(i);
            if (g == null) continue;
            String id = g.optString("id");
            if (id.startsWith("imdb://")) return id.substring("imdb://".length()).trim();
        }
        String legacy = item.optString("guid");
        int idx = legacy.indexOf("tt");
        if (idx >= 0) {
            String rest = legacy.substring(idx).replaceAll("[^0-9t].*", "");
            if (rest.matches("tt[0-9]{5,}")) return rest;
        }
        return "";
    }

    private String get(String path) throws IOException {
        return new String(getBytes(path), StandardCharsets.UTF_8);
    }

    private byte[] getBytes(String path) throws IOException {
        HttpURLConnection c = (HttpURLConnection) new URL(base + path).openConnection();
        try {
            c.setInstanceFollowRedirects(false);
            c.setConnectTimeout(10000);
            c.setReadTimeout(30000);
            c.setRequestProperty("Accept", "application/json");
            c.setRequestProperty("X-Plex-Token", token);
            c.setRequestProperty("X-Plex-Client-Identifier", clientId);
            c.setRequestProperty("X-Plex-Product", "SubOverlay");
            c.setRequestProperty("Connection", "close");
            int code = c.getResponseCode();
            if (code == 401) throw new Emby.Failure(code, Emby.Failure.Reason.BAD_CREDENTIALS, "Plex", "Invalid credentials.");
            if (code < 200 || code >= 300) throw new Emby.Failure(code, Emby.Failure.Reason.HTTP_ERROR, "Plex", "Plex HTTP " + code);
            return readBytes(c.getInputStream());
        } finally {
            c.disconnect();
        }
    }

    private static String read(InputStream in) throws IOException {
        return new String(readBytes(in), StandardCharsets.UTF_8);
    }

    private static byte[] readBytes(InputStream in) throws IOException {
        try (InputStream i = in) {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] b = new byte[16384];
            for (int n; (n = i.read(b)) > 0; ) {
                out.write(b, 0, n);
                if (out.size() > MAX) throw new Emby.Failure(0, Emby.Failure.Reason.FILE_TOO_LARGE, "Plex", "File too large");
            }
            return out.toByteArray();
        }
    }
}
