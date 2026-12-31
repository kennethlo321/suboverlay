package com.suboverlay;

import android.content.SharedPreferences;
import java.io.IOException;
import org.json.JSONException;

/**
 * Common contract for media platforms (Emby, Jellyfin, Plex, Kodi, Stremio) used by CaptionService.
 */
interface MediaClient {
    String platformId();
    Emby.Playing playing(String shown, long duration, boolean lastTry) throws IOException, JSONException;
    Emby.Playing recent(String shown, long duration) throws IOException, JSONException;
    Info info(Emby.Playing p) throws IOException, JSONException;
    String download(String itemId, Emby.Subtitle t) throws IOException;

    /** Live playback state polled from a server /Sessions endpoint (used when MediaSession reports STATE_NONE). */
    final class SessionState {
        final boolean active;
        final boolean paused;
        final long positionMs;
        final long serverNowMs;
        final long checkInMs;
        final Emby.Playing playing;
        final String title;
        final long durationMs;
        final boolean ambiguous;
        final int subtitleIndex;
        final float speed;

        SessionState(boolean active, boolean paused, long positionMs, long serverNowMs, long checkInMs) {
            this(active, paused, positionMs, serverNowMs, checkInMs, null, "", 0L, false, -1, 0f);
        }

        SessionState(boolean active, boolean paused, long positionMs, long serverNowMs, long checkInMs, int subtitleIndex) {
            this(active, paused, positionMs, serverNowMs, checkInMs, null, "", 0L, false, subtitleIndex, 0f);
        }

        SessionState(boolean active, boolean paused, long positionMs, long serverNowMs, long checkInMs,
                     Emby.Playing playing, String title, long durationMs, boolean ambiguous) {
            this(active, paused, positionMs, serverNowMs, checkInMs, playing, title, durationMs, ambiguous,
                    playing != null ? playing.subtitle : -1, 0f);
        }

        SessionState(boolean active, boolean paused, long positionMs, long serverNowMs, long checkInMs,
                     Emby.Playing playing, String title, long durationMs, boolean ambiguous, int subtitleIndex) {
            this(active, paused, positionMs, serverNowMs, checkInMs, playing, title, durationMs, ambiguous, subtitleIndex, 0f);
        }

        SessionState(boolean active, boolean paused, long positionMs, long serverNowMs, long checkInMs,
                     Emby.Playing playing, String title, long durationMs, boolean ambiguous, int subtitleIndex, float speed) {
            this.active = active;
            this.paused = paused;
            this.positionMs = positionMs;
            this.serverNowMs = serverNowMs;
            this.checkInMs = checkInMs;
            this.playing = playing;
            this.title = title == null ? "" : title;
            this.durationMs = Math.max(0L, durationMs);
            this.ambiguous = ambiguous;
            this.subtitleIndex = subtitleIndex;
            this.speed = speed > 0f ? speed : 0f;
        }
    }

    /** Optional server-clock poll for a known itemId when MediaSession reports STATE_NONE. */
    default SessionState sessionState(String itemId) throws IOException, JSONException { return null; }

    /**
     * Optional device-matched /Sessions poll for players whose MediaSession reports STATE_NONE AND metadata=null
     * (e.g. Jellyfin for Android TV 0.20.3). Requires both Client and DeviceName to match this exact device.
     */
    default SessionState deviceSession(String pkg, String buildModel, String globalDeviceName) throws IOException, JSONException {
        return null;
    }

    /**
     * Strict device + client matcher for metadata-less /Sessions lookup.
     * Prevents ever picking another device's playback on the same account.
     */
    static boolean matchesDeviceSession(String pkg, String clientName, String deviceName,
                                        String buildModel, String globalDeviceName) {
        if (pkg == null || pkg.isEmpty() || clientName == null || clientName.isEmpty()) return false;
        if (deviceName == null || deviceName.trim().isEmpty()) return false;
        String dev = deviceName.trim();
        boolean deviceMatch = (buildModel != null && !buildModel.trim().isEmpty() && dev.equalsIgnoreCase(buildModel.trim()))
                || (globalDeviceName != null && !globalDeviceName.trim().isEmpty() && dev.equalsIgnoreCase(globalDeviceName.trim()));
        if (!deviceMatch) return false;

        String p = pkg.toLowerCase(java.util.Locale.ROOT);
        String c = clientName.toLowerCase(java.util.Locale.ROOT);
        if ("org.jellyfin.androidtv".equals(p)) return c.contains("jellyfin") && (c.contains("android tv") || c.contains("androidtv") || c.contains("tv"));
        if ("org.jellyfin.mobile".equals(p)) return c.contains("jellyfin") && (c.contains("android") || c.contains("mobile")) && !c.contains("tv");
        if ("tv.emby.embyatv".equals(p)) return c.contains("emby") && (c.contains("android tv") || c.contains("androidtv") || c.contains("tv"));
        if ("com.mb.android".equals(p)) return c.contains("emby") && (c.contains("android") || c.contains("mobile")) && !c.contains("tv");
        if (p.contains("streamyfin")) return c.contains("streamyfin");
        if (p.contains("wholphin")) return c.contains("wholphin");
        if (p.equals("dev.jdtech.jellyfin") || p.startsWith("dev.jdtech.jellyfin.")) return c.contains("findroid");
        if (p.contains("fladder")) return c.contains("fladder");
        if (p.contains("moonfin")) return c.contains("moonfin");
        if (p.contains("plezy")) return c.contains("plezy");
        if (p.contains("opal")) return c.contains("opal");
        if (p.contains("jellycine")) return c.contains("jellycine");
        if (p.contains("zerk")) return c.contains("zerk");
        if (p.equals("com.nuvio") || p.startsWith("com.nuvio.")) return c.contains("nuvio");
        if (p.contains("afinity")) return c.contains("afinity");
        if (p.contains("avoid")) return c.contains("void");
        if (p.contains("swiftly")) return c.contains("swiftly");
        if (p.contains("jellybeam")) return c.contains("jellybeam");
        if (p.contains("jellyplay")) return c.contains("jellyplay");
        if (p.endsWith(".dune") || p.contains(".dune.")) return c.contains("dune");
        if (p.contains("litefin")) return c.contains("litefin");
        if (p.contains("navigator")) return c.contains("navigator");
        if (p.contains("serenity")) return c.contains("serenity");
        if (p.contains("jellyfin")) return c.contains("jellyfin");
        return false;
    }

    /**
     * Parses an Emby/Jellyfin /Sessions JSON array and returns the unique active video session
     * matching this exact user + client + device. Returns ambiguous=true if >1 session matches.
     */
    static SessionState parseDeviceSession(org.json.JSONArray sessions, String userId, String pkg,
                                           String buildModel, String globalDeviceName, long httpDateMs) {
        if (sessions == null) return new SessionState(false, false, 0L, httpDateMs, 0L);
        SessionState matched = null;
        int matchCount = 0;
        for (int i = 0; i < sessions.length(); i++) {
            org.json.JSONObject s = sessions.optJSONObject(i);
            if (s == null) continue;
            org.json.JSONObject item = s.optJSONObject("NowPlayingItem");
            if (item == null) continue;
            if (userId != null && !userId.isEmpty() && !userId.equals(s.optString("UserId"))) continue;
            if (!matchesDeviceSession(pkg, s.optString("Client"), s.optString("DeviceName"), buildModel, globalDeviceName)) continue;
            if ("Audio".equals(item.optString("MediaType"))) continue;

            matchCount++;
            if (matchCount > 1) {
                return new SessionState(false, false, 0L, httpDateMs, 0L, null, "", 0L, true);
            }
            Emby.Playing p = new Emby.Playing();
            p.itemId = item.optString("Id", "");
            p.music = false;
            org.json.JSONObject ps = s.optJSONObject("PlayState");
            long ticks = 0L;
            boolean paused = false;
            if (ps != null) {
                p.sourceId = ps.optString("MediaSourceId", null);
                p.subtitle = ps.optInt("SubtitleStreamIndex", -1);
                p.audio = ps.optInt("AudioStreamIndex", -1);
                ticks = ps.optLong("PositionTicks", 0L);
                paused = ps.optBoolean("IsPaused", false);
            }
            String checkIn = s.optString("LastPlaybackCheckIn", "");
            long posMs = computeServerPositionMs(ticks, paused, checkIn, httpDateMs);
            long durMs = item.optLong("RunTimeTicks", 0L) / 10000L;
            String series = item.optString("SeriesName", "");
            String name = item.optString("Name", "");
            String title = series.isEmpty() ? name
                    : (series + " S" + item.optInt("ParentIndexNumber", 0) + "E" + item.optInt("IndexNumber", 0)
                    + (name.isEmpty() ? "" : " " + name));
            matched = new SessionState(true, paused, posMs, httpDateMs, parseIsoUtcMs(checkIn), p, title, durMs, false);
        }
        return matched != null ? matched : new SessionState(false, false, 0L, httpDateMs, 0L);
    }

    long SERVER_DRIFT_SNAP_MS = 1500L;

    /**
     * Parses an ISO-8601 UTC timestamp (e.g. "2026-12-29T12:34:56.7891234Z") into UTC epoch millis,
     * or returns 0 if null/unparseable. Thread-safe, zero dependencies.
     */
    static long parseIsoUtcMs(String iso) {
        if (iso == null) return 0L;
        String s = iso.trim();
        if (s.length() < 19) return 0L;
        try {
            int year = Integer.parseInt(s.substring(0, 4));
            int month = Integer.parseInt(s.substring(5, 7));
            int day = Integer.parseInt(s.substring(8, 10));
            int hour = Integer.parseInt(s.substring(11, 13));
            int min = Integer.parseInt(s.substring(14, 16));
            int sec = Integer.parseInt(s.substring(17, 19));
            int millis = 0;
            int idx = 19;
            if (idx < s.length() && s.charAt(idx) == '.') {
                idx++;
                int start = idx;
                while (idx < s.length() && Character.isDigit(s.charAt(idx))) idx++;
                String frac = s.substring(start, idx);
                if (frac.length() >= 3) millis = Integer.parseInt(frac.substring(0, 3));
                else if (frac.length() == 2) millis = Integer.parseInt(frac) * 10;
                else if (frac.length() == 1) millis = Integer.parseInt(frac) * 100;
            }
            long tzOffsetMs = 0L;
            if (idx < s.length()) {
                char tz = s.charAt(idx);
                if (tz == '+' || tz == '-') {
                    String off = s.substring(idx + 1).replace(":", "");
                    if (off.length() >= 4) {
                        int oh = Integer.parseInt(off.substring(0, 2));
                        int om = Integer.parseInt(off.substring(2, 4));
                        tzOffsetMs = ((oh * 60L) + om) * 60_000L * (tz == '+' ? 1L : -1L);
                    }
                }
            }
            java.util.Calendar cal = java.util.Calendar.getInstance(java.util.TimeZone.getTimeZone("UTC"));
            cal.clear();
            cal.set(year, month - 1, day, hour, min, sec);
            cal.set(java.util.Calendar.MILLISECOND, millis);
            return cal.getTimeInMillis() - tzOffsetMs;
        } catch (Exception e) {
            return 0L;
        }
    }

    static final long HTTP_DATE_MIDPOINT_MS = 500L;

    /**
     * Computes playback position in ms from server PositionTicks, IsPaused, LastPlaybackCheckIn, and
     * the HTTP response Date header. Clock skew is eliminated by taking (httpDateMs - checkInMs) purely
     * in server time; never compares LastPlaybackCheckIn against local device wall clock.
     * Adds +500ms midpoint to httpDateMs because HTTP Date has 1-second resolution (truncates sub-second ms).
     */
    static long computeServerPositionMs(long positionTicks, boolean isPaused, String lastCheckInIso, long httpDateMs) {
        long baseMs = Math.max(0L, positionTicks / 10000L);
        if (isPaused) return baseMs;
        if (httpDateMs <= 0L) return baseMs;
        long checkInMs = parseIsoUtcMs(lastCheckInIso);
        if (checkInMs <= 0L) return baseMs;
        long elapsed = (httpDateMs + HTTP_DATE_MIDPOINT_MS) - checkInMs;
        if (elapsed < 0L) elapsed = 0L;
        else if (elapsed > 60_000L) elapsed = 0L;
        return baseMs + elapsed;
    }

    /**
     * Maps an Android / Android TV player package name to its candidate server platform IDs
     * (in priority order), or an empty array if it is not a known server client.
     * Covers official apps plus 20 source-code-verified open-source third-party clients:
     * Streamyfin, Plezy, Findroid, Wholphin, Fladder, Moonfin, DUNE, Litefin, Serenity, VoidTV,
     * Maven's Kodi, AFinity, Navigator, OpalPlayer, JellyCine, Swiftly Player, Jellybeam, JellyPlay, Zerk-Play, Nuvio.
     */
    static String[] platformsForPackage(String pkg) {
        if (pkg == null) return new String[0];
        String p = pkg.toLowerCase(java.util.Locale.ROOT);
        // Multi-server clients (resolved to whichever matching server the user is signed into)
        if ("com.edde746.plezy".equals(p) || p.startsWith("com.edde746.plezy.")
                || "com.debpalash.opal".equals(p) || p.startsWith("com.debpalash.opal.")) {
            return new String[] {"plex", "jellyfin", "emby"};
        }
        if ("org.moonfin.androidtv".equals(p) || p.startsWith("org.moonfin.androidtv.")
                || "com.jellycine.app".equals(p) || p.startsWith("com.jellycine.app.")
                || "cloud.zerk.play".equals(p) || p.startsWith("cloud.zerk.play.")
                || "com.zerkplay".equals(p) || p.startsWith("com.zerkplay.")
                || "com.nuvio".equals(p) || p.startsWith("com.nuvio.")) {
            return new String[] {"jellyfin", "emby"};
        }
        if ("app.navigator.android".equals(p) || p.startsWith("app.navigator.android.")) {
            return new String[] {"jellyfin", "stremio"};
        }
        // Emby official + Serenity
        if ("com.mb.android".equals(p) || "tv.emby.embyatv".equals(p)
                || "us.nineworlds.serenity".equals(p) || p.startsWith("us.nineworlds.serenity.")) {
            return new String[] {"emby"};
        }
        // Jellyfin official + Streamyfin, Findroid, Wholphin, Fladder, DUNE, Litefin, VoidTV,
        // AFinity, Swiftly Player, Jellybeam, JellyPlay
        if ("org.jellyfin.androidtv".equals(p) || "org.jellyfin.mobile".equals(p)
                || p.contains("jellyfin") || p.contains("litefin")
                || "com.fredrikburmester.streamyfin".equals(p) || p.startsWith("com.fredrikburmester.streamyfin.")
                || "dev.jdtech.jellyfin".equals(p) || p.startsWith("dev.jdtech.jellyfin.")
                || "com.github.damontecres.wholphin".equals(p) || p.startsWith("com.github.damontecres.wholphin.")
                || "nl.jknaapen.fladder".equals(p) || p.startsWith("nl.jknaapen.fladder.")
                || "com.hritwik.avoid".equals(p) || p.startsWith("com.hritwik.avoid.")
                || "com.makd.afinity".equals(p) || p.startsWith("com.makd.afinity.")
                || "de.paulherter.swiftly".equals(p) || p.startsWith("de.paulherter.swiftly.")
                || "tv.jellybeam".equals(p) || p.startsWith("tv.jellybeam.")
                || "com.raulshma.jellyplay".equals(p) || p.startsWith("com.raulshma.jellyplay.")
                || p.endsWith(".dune") || p.contains(".dune.")) {
            return new String[] {"jellyfin"};
        }
        // Plex
        if ("com.plexapp.android".equals(p)) return new String[] {"plex"};
        // Silo
        if ("org.siloserver.silo".equals(p)) return new String[] {"silo"};
        // Kodi official + Maven's Kodi-Builds (Kodinerds)
        if ("org.xbmc.kodi".equals(p) || p.startsWith("net.kodinerds.maven.kodi")) return new String[] {"kodi"};
        // Stremio
        if ("com.stremio.one".equals(p) || "com.stremio.tv".equals(p) || p.startsWith("com.stremio.")) {
            return new String[] {"stremio"};
        }
        return new String[0];
    }

    /** True for hybrid apps (e.g. Nuvio) that can play from both Emby/Jellyfin servers and third-party addons. */
    static boolean isHybridAddonPlayer(String pkg) {
        if (pkg == null) return false;
        String p = pkg.toLowerCase(java.util.Locale.ROOT);
        return "com.nuvio".equals(p) || p.startsWith("com.nuvio.");
    }

    /** True if the package maps to at least one currently signed-in server platform. */
    static boolean hasSignedInServer(SharedPreferences prefs, String pkg) {
        for (String id : platformsForPackage(pkg)) {
            if (PlatformConfig.isSignedIn(prefs, id)) return true;
        }
        return false;
    }

    /** True if the package has a signed-in server platform that supports /Sessions polling (excludes Silo). */
    static boolean supportsServerSessions(SharedPreferences prefs, String pkg) {
        for (String id : platformsForPackage(pkg)) {
            if (!"silo".equals(id) && PlatformConfig.isSignedIn(prefs, id)) return true;
        }
        return false;
    }

    /** Maps an Android TV player package name to its primary server platform ID, or null if not a server client. */
    static String platformForPackage(String pkg) {
        String[] all = platformsForPackage(pkg);
        return all.length > 0 ? all[0] : null;
    }

    /** Fast UI-thread-safe check whether a package is handled by any signed-in platform or Other Players. */
    static boolean isSupported(SharedPreferences prefs, String pkg) {
        if (hasSignedInServer(prefs, pkg)) return true;
        return OtherPlayersConfig.isEnabled(prefs, pkg);
    }

    /** Builds a server MediaClient for a specific platform ID. */
    static MediaClient forPlatformId(SharedPreferences prefs, String id) {
        String device = prefs.getString("device", "suboverlay-tv");
        switch (id) {
            case "emby": {
                Emby e = new Emby(device);
                e.base = prefs.getString("base", null);
                e.token = PlatformConfig.token(prefs, "emby");
                e.userId = prefs.getString("user", null);
                return new EmbyAdapter(e);
            }
            case "jellyfin":
                return Jellyfin.fromPrefs(prefs, device);
            case "plex":
                return Plex.fromPrefs(prefs, device);
            case "silo":
                return Silo.fromPrefs(prefs, device);
            case "kodi":
                return Kodi.fromPrefs(prefs);
            case "stremio":
                return Stremio.fromPrefs(prefs);
            default:
                return null;
        }
    }

    /** Returns all signed-in candidate server clients for a package, ordered by most recently signed in first. */
    static java.util.List<MediaClient> signedInServersForPackage(SharedPreferences prefs, String pkg) {
        String[] candidates = platformsForPackage(pkg);
        java.util.List<String> signed = new java.util.ArrayList<>();
        for (String id : candidates) {
            if (PlatformConfig.isSignedIn(prefs, id)) signed.add(id);
        }
        java.util.Collections.sort(signed, (a, b) -> Long.compare(
                prefs.getLong("platform_login_ts_" + b, 0L),
                prefs.getLong("platform_login_ts_" + a, 0L)));
        java.util.List<MediaClient> out = new java.util.ArrayList<>();
        for (String id : signed) {
            MediaClient mc = forPlatformId(prefs, id);
            if (mc != null) out.add(mc);
        }
        return out;
    }

    /**
     * Creates an authenticated MediaClient for the given package if a matching server platform is signed in.
     * Server platforms ALWAYS take precedence (full embedded subtitles + FFsubsync + AI) and never downgrade
     * to no-sign-in mode. Falls back to GenericMediaClient only when the user enabled the player in
     * Other Players (No Sign-in).
     */
    static MediaClient forPackage(SharedPreferences prefs, String pkg) {
        return forPackage(null, prefs, pkg);
    }

    static MediaClient forPackage(android.content.Context context, SharedPreferences prefs, String pkg) {
        java.util.List<MediaClient> servers = signedInServersForPackage(prefs, pkg);
        if (!servers.isEmpty()) return servers.get(0);
        if (OtherPlayersConfig.isEnabled(prefs, pkg)) {
            return new GenericMediaClient(pkg, context, prefs);
        }
        return null;
    }

    /** Thin wrapper so existing Emby.java stays untouched and 100% backwards-compatible. */
    final class EmbyAdapter implements MediaClient {
        private final Emby emby;
        EmbyAdapter(Emby emby) { this.emby = emby; }
        @Override public String platformId() { return "emby"; }
        @Override public Emby.Playing playing(String s, long d, boolean l) throws IOException, JSONException { return emby.playing(s, d, l); }
        @Override public Emby.Playing recent(String s, long d) throws IOException, JSONException { return emby.recent(s, d); }
        @Override public Info info(Emby.Playing p) throws IOException, JSONException { return emby.info(p); }
        @Override public String download(String itemId, Emby.Subtitle t) throws IOException { return emby.download(itemId, t); }
        @Override public SessionState sessionState(String itemId) throws IOException, JSONException { return emby.sessionState(itemId); }
        @Override public SessionState deviceSession(String pkg, String buildModel, String globalDeviceName) throws IOException, JSONException {
            return emby.deviceSession(pkg, buildModel, globalDeviceName);
        }
    }
}
