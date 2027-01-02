package com.suboverlay;

import java.io.IOException;
import java.net.HttpURLConnection;
import java.util.Locale;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/**
 * Emby server connector. Shares session, item, subtitle, and HTTP logic with Jellyfin;
 * only server path probing ("", "/emby") and X-Emby-* auth headers differ.
 */
final class Emby extends Jellyfin {
    static final class Failure extends IOException {
        enum Reason {
            EMPTY_HOST, SERVER_NOT_FOUND, NOT_SERVER, BAD_CREDENTIALS,
            MISSING_CREDENTIALS, REDIRECT_FAILED, FILE_TOO_LARGE, HTTP_ERROR, UNSUPPORTED,
            KODI_UNREACHABLE, OTHER
        }
        final int code;
        final Reason reason;
        final String target;
        Failure(int code, String message) { this(code, Reason.OTHER, "", message); }
        Failure(int code, Reason reason, String target, String message) {
            super(message);
            this.code = code;
            this.reason = reason == null ? Reason.OTHER : reason;
            this.target = target == null ? "" : target;
        }
    }
    static final class Item { String id, title, name, series; long length; }
    static final class Playing { String itemId, sourceId; int subtitle = -1, audio = -1; boolean music; }
    static final class Subtitle { String sourceId, title, codec, language, cacheTag = ""; int index; boolean text, forced; }

    Emby(String deviceId) {
        super(deviceId, "emby", "Emby");
    }

    @Override protected String[] findPaths(String root) {
        if (root != null && root.toLowerCase(Locale.ROOT).endsWith("/emby")) {
            return new String[] { "" };
        }
        return new String[] { "/emby", "" };
    }

    @Override protected void applyAuthHeaders(HttpURLConnection c, boolean includeToken) {
        c.setRequestProperty("User-Agent", "SubOverlay/" + BuildConfig.VERSION_NAME);
        c.setRequestProperty("X-Emby-Authorization", "Emby Client=\"SubOverlay\", Device=\"TV\", DeviceId=\""
                + deviceId + "\", Version=\"" + BuildConfig.VERSION_NAME + "\"");
        if (includeToken && token != null) c.setRequestProperty("X-Emby-Token", token);
    }

    static Info parseMediaSources(JSONObject item, JSONArray sources, Playing p, boolean matchSourceId) throws JSONException {
        Info out = null;
        for (int s = 0; sources != null && s < sources.length(); s++) {
            JSONObject source = sources.getJSONObject(s);
            String srcId = source.optString("Id", "");
            if (matchSourceId && !p.sourceId.equals(srcId)) continue;
            Info i = new Info();
            i.itemId = p.itemId;
            i.sourceId = (p.sourceId != null && !p.sourceId.isEmpty()) ? srcId : "";
            i.series = item.optString("SeriesId");
            i.picked = p.subtitle;
            i.mediaSourceDuration = Math.max(0L, source.optLong("RunTimeTicks", 0L) / 10000L);
            boolean usable = false;
            JSONArray streams = source.optJSONArray("MediaStreams");
            for (int k = 0; streams != null && k < streams.length(); k++) {
                JSONObject m = streams.getJSONObject(k);
                String type = m.optString("Type");
                if ("Audio".equals(type) && (m.optInt("Index") == p.audio || (p.audio < 0 && m.optBoolean("IsDefault")) || i.audio.isEmpty()))
                    i.audio = m.optString("Language");
                if (!"Subtitle".equals(type)) continue;
                Subtitle t = new Subtitle();
                t.sourceId = srcId;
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
        return out;
    }
}
