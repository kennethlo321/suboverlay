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
     * Device-aware /Sessions query: when title matches a server item but duration disagrees
     * (e.g. bogus MediaSession duration), prefers the item currently playing on this device.
     */
    default Emby.Playing playing(String shown, long duration, boolean lastTry,
                                 String buildModel, String globalDeviceName)
            throws IOException, JSONException {
        return playing(shown, duration, lastTry);
    }

    /**
     * Strict title-matched /Sessions query for user-added third-party server apps.
     * Never falls back to duration-only lastTry or recent(). When multiple sessions match the title,
     * accepts ONLY a unique session whose DeviceName matches this device; otherwise returns null.
     */
    default Emby.Playing playingStrict(String shown, long duration, String buildModel, String globalDeviceName)
            throws IOException, JSONException {
        return playing(shown, duration, false);
    }

    /** True when a server NowPlayingItem is Audio or MusicVideo. */
    static boolean isMusicOrMusicVideo(org.json.JSONObject item) {
        if (item == null) return false;
        if ("Audio".equalsIgnoreCase(item.optString("MediaType", ""))) return true;
        String type = item.optString("Type", "");
        return "Audio".equalsIgnoreCase(type) || "MusicVideo".equalsIgnoreCase(type);
    }

    /**
     * Matches /Sessions for built-in Emby/Jellyfin clients.
     * - When MediaSession duration is trustworthy (>= 3 min), keeps exact Timeline.fit duration rules
     *   (never picking a different episode whose duration disagrees).
     * - When MediaSession duration is untrusted (<= 0 or < 3 min), ignores duration mismatch and
     *   prefers the item currently playing on THIS device (matching Build.MODEL / globalDeviceName).
     */
    static Emby.Playing parsePlayingSessions(org.json.JSONArray sessions, String userId,
                                             String shown, long duration, boolean lastTry,
                                             String buildModel, String globalDeviceName) {
        if (sessions == null) return null;
        boolean untrustedDuration = duration <= 0L || duration < CaptionService.MIN_VIDEO_DURATION_MS;
        Emby.Playing best = null, sameLength = null;
        int bestTitleFit = 0;
        int bestDeviceRank = -1;
        int bestFit = 0;
        for (int i = 0; i < sessions.length(); i++) {
            org.json.JSONObject s = sessions.optJSONObject(i);
            if (s == null) continue;
            org.json.JSONObject item = s.optJSONObject("NowPlayingItem");
            org.json.JSONObject state = s.optJSONObject("PlayState");
            if (item == null) continue;
            if (userId != null && !userId.isEmpty() && !userId.equals(s.optString("UserId"))) continue;
            if (isSubOverlayClient(s.optString("Client"))) continue;
            String itemId = item.optString("Id", "");
            if (itemId.isEmpty()) continue;
            Emby.Playing p = new Emby.Playing();
            p.itemId = itemId;
            p.music = isMusicOrMusicVideo(item);
            if (state != null) {
                p.sourceId = state.optString("MediaSourceId", null);
                p.subtitle = state.optInt("SubtitleStreamIndex", -1);
                p.audio = state.optInt("AudioStreamIndex", -1);
            }
            long length = item.optLong("RunTimeTicks", 0L) / 10000L;
            int titleFit = Timeline.fit(shown, item.optString("Name"), item.optString("SeriesName"));
            int f = Timeline.fit(shown, untrustedDuration ? 0L : duration,
                    item.optString("Name"), item.optString("SeriesName"), length);
            if (f > 0) {
                int devRank = matchesThisDeviceName(s.optString("DeviceName"), buildModel, globalDeviceName) ? 1 : 0;
                boolean better;
                if (untrustedDuration) {
                    better = (titleFit > bestTitleFit)
                            || (titleFit == bestTitleFit && devRank > bestDeviceRank)
                            || (titleFit == bestTitleFit && devRank == bestDeviceRank && f > bestFit);
                } else {
                    better = (f > bestFit) || (f == bestFit && devRank > bestDeviceRank);
                }
                if (better) {
                    best = p;
                    bestTitleFit = titleFit;
                    bestDeviceRank = devRank;
                    bestFit = f;
                }
            }
            if (!untrustedDuration && !p.music && duration > 0 && Math.abs(length - duration) < 2000) sameLength = p;
        }
        return best != null ? best : lastTry ? sameLength : null;
    }

    /**
     * Optional device-matched /Sessions poll for players whose MediaSession reports STATE_NONE AND metadata=null
     * (e.g. Jellyfin for Android TV 0.20.3) or user-added third-party server apps without a MediaSession title.
     */
    default SessionState deviceSession(String pkg, String buildModel, String globalDeviceName) throws IOException, JSONException {
        return null;
    }

    /** True when DeviceName matches either Build.MODEL or Settings.Global.DEVICE_NAME (case-insensitive). */
    static boolean matchesThisDeviceName(String deviceName, String buildModel, String globalDeviceName) {
        if (deviceName == null || deviceName.trim().isEmpty()) return false;
        String dev = deviceName.trim();
        return (buildModel != null && !buildModel.trim().isEmpty() && dev.equalsIgnoreCase(buildModel.trim()))
                || (globalDeviceName != null && !globalDeviceName.trim().isEmpty() && dev.equalsIgnoreCase(globalDeviceName.trim()));
    }

    /** True when a /Sessions Client string belongs to SubOverlay itself. */
    static boolean isSubOverlayClient(String clientName) {
        if (clientName == null || clientName.trim().isEmpty()) return false;
        return clientName.toLowerCase(java.util.Locale.ROOT).contains("suboverlay");
    }

    /**
     * True when a /Sessions Client string clearly belongs to SubOverlay or another known built-in app,
     * used to prevent a user-added third-party app without a title from picking another app's session.
     */
    static boolean isKnownOtherClient(String clientName) {
        if (clientName == null || clientName.trim().isEmpty()) return false;
        String c = clientName.toLowerCase(java.util.Locale.ROOT).trim();
        if (c.contains("suboverlay")) return true;
        if (c.contains("jellyfin android") || c.contains("jellyfin androidtv")
                || c.contains("jellyfin mobile") || c.contains("jellyfin web")) return true;
        if (c.contains("emby for android") || c.contains("emby android")
                || c.contains("emby web") || c.contains("emby theater")) return true;
        return c.contains("streamyfin") || c.contains("wholphin") || c.contains("findroid")
                || c.contains("fladder") || c.contains("moonfin") || c.contains("plezy")
                || c.contains("opal") || c.contains("jellycine") || c.contains("zerk")
                || c.contains("nuvio") || c.contains("afinity") || c.contains("voidtv")
                || c.contains("swiftly") || c.contains("jellybeam") || c.contains("jellyplay")
                || c.contains("litefin") || c.contains("navigator") || c.contains("serenity")
                || c.contains("kodi") || c.contains("plex");
    }

    /**
     * Strict title matcher on /Sessions for user-added third-party server apps:
     * - Requires a real title match (Timeline.fit > 0); NEVER uses duration-only lastTry or recent().
     * - Excludes SubOverlay sessions.
     * - If >1 session matches the best title fit, accepts ONLY the unique match whose DeviceName
     *   matches this exact device (Build.MODEL or globalDeviceName); otherwise returns null.
     */
    static Emby.Playing parseStrictTitlePlaying(org.json.JSONArray sessions, String userId,
                                                String shown, long duration,
                                                String buildModel, String globalDeviceName) {
        if (sessions == null || shown == null || shown.trim().isEmpty()) return null;
        boolean untrustedDuration = duration <= 0L || duration < CaptionService.MIN_VIDEO_DURATION_MS;
        int bestTitleFit = 0;
        int bestDeviceRank = -1;
        int bestFit = 0;
        java.util.List<Emby.Playing> bestMatches = new java.util.ArrayList<>();
        java.util.List<String> bestDeviceNames = new java.util.ArrayList<>();
        for (int i = 0; i < sessions.length(); i++) {
            org.json.JSONObject s = sessions.optJSONObject(i);
            if (s == null) continue;
            org.json.JSONObject item = s.optJSONObject("NowPlayingItem");
            if (item == null) continue;
            if (userId != null && !userId.isEmpty() && !userId.equals(s.optString("UserId"))) continue;
            if (isSubOverlayClient(s.optString("Client"))) continue;

            long length = item.optLong("RunTimeTicks") / 10000L;
            int titleFit = Timeline.fit(shown, item.optString("Name"), item.optString("SeriesName"));
            int f = Timeline.fit(shown, untrustedDuration ? 0L : duration,
                    item.optString("Name"), item.optString("SeriesName"), length);
            if (f <= 0) continue;

            Emby.Playing p = new Emby.Playing();
            p.itemId = item.optString("Id", "");
            if (p.itemId.isEmpty()) continue;
            p.music = isMusicOrMusicVideo(item);
            org.json.JSONObject state = s.optJSONObject("PlayState");
            if (state != null) {
                p.sourceId = state.optString("MediaSourceId", null);
                p.subtitle = state.optInt("SubtitleStreamIndex", -1);
                p.audio = state.optInt("AudioStreamIndex", -1);
            }
            String devName = s.optString("DeviceName", "");
            int devRank = matchesThisDeviceName(devName, buildModel, globalDeviceName) ? 1 : 0;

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
                bestDeviceNames.clear();
                bestMatches.add(p);
                bestDeviceNames.add(devName);
            } else if (tied) {
                bestMatches.add(p);
                bestDeviceNames.add(devName);
            }
        }
        if (bestMatches.isEmpty()) return null;
        if (bestMatches.size() == 1) return bestMatches.get(0);

        java.util.List<Emby.Playing> deviceMatches = new java.util.ArrayList<>();
        for (int i = 0; i < bestMatches.size(); i++) {
            if (matchesThisDeviceName(bestDeviceNames.get(i), buildModel, globalDeviceName)) {
                deviceMatches.add(bestMatches.get(i));
            }
        }
        if (deviceMatches.size() == 1) return deviceMatches.get(0);
        if (deviceMatches.size() > 1) {
            return samePlayingItemAndSource(deviceMatches) ? deviceMatches.get(0) : null;
        }
        return samePlayingItemAndSource(bestMatches) ? bestMatches.get(0) : null;
    }

    /** True when all matched sessions refer to the exact same itemId and MediaSourceId. */
    private static boolean samePlayingItemAndSource(java.util.List<Emby.Playing> list) {
        if (list == null || list.isEmpty()) return false;
        Emby.Playing first = list.get(0);
        String item0 = first.itemId == null ? "" : first.itemId;
        String src0 = first.sourceId == null ? "" : first.sourceId;
        for (int i = 1; i < list.size(); i++) {
            Emby.Playing cur = list.get(i);
            String itemI = cur.itemId == null ? "" : cur.itemId;
            String srcI = cur.sourceId == null ? "" : cur.sourceId;
            if (!item0.equals(itemI) || !src0.equals(srcI)) return false;
        }
        return true;
    }

    /**
     * Strict device-only video session matcher on /Sessions for user-added third-party server apps
     * when MediaSession has no title. Accepts ONLY a unique video session whose DeviceName matches
     * this exact device, excluding SubOverlay and other known built-in clients.
     */
    static SessionState parseUserAppDeviceSession(org.json.JSONArray sessions, String userId,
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
            String mediaType = item.optString("MediaType", "");
            if (isMusicOrMusicVideo(item) || "Photo".equals(mediaType) || "Book".equals(mediaType)) continue;
            if (!matchesThisDeviceName(s.optString("DeviceName"), buildModel, globalDeviceName)) continue;
            if (isKnownOtherClient(s.optString("Client"))) continue;

            matchCount++;
            if (matchCount > 1) {
                return new SessionState(false, false, 0L, httpDateMs, 0L, null, "", 0L, true);
            }
            matched = buildSessionStateFromJson(s, item, httpDateMs);
        }
        return matched != null ? matched : new SessionState(false, false, 0L, httpDateMs, 0L);
    }

    static SessionState buildSessionStateFromJson(org.json.JSONObject s, org.json.JSONObject item, long httpDateMs) {
        Emby.Playing p = new Emby.Playing();
        p.itemId = item.optString("Id", "");
        p.music = isMusicOrMusicVideo(item);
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
        return new SessionState(true, paused, posMs, httpDateMs, parseIsoUtcMs(checkIn), p, title, durMs, false);
    }

    /**
     * Strict device + client matcher for metadata-less /Sessions lookup of built-in apps.
     * Prevents ever picking another device's playback on the same account.
     */
    static boolean matchesDeviceSession(String pkg, String clientName, String deviceName,
                                        String buildModel, String globalDeviceName) {
        if (pkg == null || pkg.isEmpty() || clientName == null || clientName.isEmpty()) return false;
        if (!matchesThisDeviceName(deviceName, buildModel, globalDeviceName)) return false;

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
     * Built-in apps use strict client+device matching; user-added apps use unique device matching
     * excluding SubOverlay and other known built-in clients.
     */
    static SessionState parseDeviceSession(org.json.JSONArray sessions, String userId, String pkg,
                                           String buildModel, String globalDeviceName, long httpDateMs) {
        if (platformsForPackage(pkg).length == 0) {
            return parseUserAppDeviceSession(sessions, userId, buildModel, globalDeviceName, httpDateMs);
        }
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
            matched = buildSessionStateFromJson(s, item, httpDateMs);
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

    /**
     * Maps a package name to its candidate server platform IDs, combining the built-in list first
     * with user-selected Emby/Jellyfin third-party apps from ServerAppsConfig (deduplicated).
     */
    static String[] platformsForPackage(SharedPreferences prefs, String pkg) {
        String[] builtIn = platformsForPackage(pkg);
        if (prefs == null || pkg == null || pkg.isEmpty()) return builtIn;
        java.util.List<String> userAdded = ServerAppsConfig.platformsForUserPackage(prefs, pkg);
        if (userAdded.isEmpty()) return builtIn;
        java.util.LinkedHashSet<String> merged = new java.util.LinkedHashSet<>();
        for (String id : builtIn) merged.add(id);
        merged.addAll(userAdded);
        return merged.toArray(new String[0]);
    }

    /** True when the package is NOT a built-in server client and was added by the user to Emby or Jellyfin. */
    static boolean isUserCustomServerApp(SharedPreferences prefs, String pkg) {
        return prefs != null && pkg != null && !pkg.isEmpty()
                && platformsForPackage(pkg).length == 0
                && ServerAppsConfig.isUserAddedForAnyPlatform(prefs, pkg);
    }

    /** True when the package's mapping to a specific platform comes from user selection rather than built-in list. */
    static boolean isUserCustomServerPlatform(SharedPreferences prefs, String pkg, String platformId) {
        if (prefs == null || pkg == null || pkg.isEmpty() || platformId == null) return false;
        for (String id : platformsForPackage(pkg)) {
            if (platformId.equals(id)) return false;
        }
        return ServerAppsConfig.contains(prefs, platformId, pkg);
    }

    /** True for hybrid apps (e.g. Nuvio) that can play from both Emby/Jellyfin servers and third-party addons. */
    static boolean isHybridAddonPlayer(String pkg) {
        if (pkg == null) return false;
        String p = pkg.toLowerCase(java.util.Locale.ROOT);
        return "com.nuvio".equals(p) || p.startsWith("com.nuvio.");
    }

    /**
     * True when a package should try signed-in servers first and fall back to Other Players if not found:
     * covers built-in hybrid apps (e.g. Nuvio) and any app enabled in both a signed-in server platform
     * (including user-added server apps) and Other Players.
     */
    static boolean isHybridAddonPlayer(SharedPreferences prefs, String pkg) {
        if (isHybridAddonPlayer(pkg)) return true;
        return prefs != null && hasSignedInServer(prefs, pkg) && OtherPlayersConfig.isEnabled(prefs, pkg);
    }

    /** True if the package maps to at least one currently signed-in server platform. */
    static boolean hasSignedInServer(SharedPreferences prefs, String pkg) {
        for (String id : platformsForPackage(prefs, pkg)) {
            if (PlatformConfig.isSignedIn(prefs, id)) return true;
        }
        return false;
    }

    /** True if the package has a signed-in server platform that supports /Sessions polling (excludes Silo and Stremio). */
    static boolean supportsServerSessions(SharedPreferences prefs, String pkg) {
        for (String id : platformsForPackage(prefs, pkg)) {
            if (!"silo".equals(id) && !"stremio".equals(id) && PlatformConfig.isSignedIn(prefs, id)) return true;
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
        String[] candidates = platformsForPackage(prefs, pkg);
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
        @Override public Emby.Playing playing(String s, long d, boolean l, String m, String g) throws IOException, JSONException { return emby.playing(s, d, l, m, g); }
        @Override public Emby.Playing playingStrict(String s, long d, String m, String g) throws IOException, JSONException { return emby.playingStrict(s, d, m, g); }
        @Override public Emby.Playing recent(String s, long d) throws IOException, JSONException { return emby.recent(s, d); }
        @Override public Info info(Emby.Playing p) throws IOException, JSONException { return emby.info(p); }
        @Override public String download(String itemId, Emby.Subtitle t) throws IOException { return emby.download(itemId, t); }
        @Override public SessionState sessionState(String itemId) throws IOException, JSONException { return emby.sessionState(itemId); }
        @Override public SessionState deviceSession(String pkg, String buildModel, String globalDeviceName) throws IOException, JSONException {
            return emby.deviceSession(pkg, buildModel, globalDeviceName);
        }
    }
}
