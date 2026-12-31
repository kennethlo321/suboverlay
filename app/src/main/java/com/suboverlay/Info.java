package com.suboverlay;

import android.content.SharedPreferences;
import java.util.ArrayList;
import java.util.List;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/** What the server said about a video. The last one is kept, for the settings page and for a restart. */
final class Info {
    String title = "", itemId, series = "", audio = "";
    String name = "", originalTitle = "", seriesName = "", imdb = "";
    int season, episode, year;
    long duration;
    String sourceId = "";                               // the version being played, "" if the server didn't say
    String localSig = "";                               // local video + sidecar + toggle fingerprint for Other Players
    String mediaId = "";                                // MediaMetadata.METADATA_KEY_MEDIA_ID (used by Silo)
    int picked = -1;                                    // chosen in the Emby app
    final List<Emby.Subtitle> tracks = new ArrayList<>();
    final List<Emby.Subtitle> imageTracks = new ArrayList<>();

    static Info read(SharedPreferences prefs) {
        try {
            JSONObject o = new JSONObject(prefs.getString("info", ""));
            Info i = new Info();
            i.title = o.getString("title");
            i.itemId = o.getString("item");
            i.series = o.getString("series");
            i.audio = o.getString("audio");
            i.picked = o.getInt("picked");
            i.sourceId = o.optString("version");
            i.localSig = o.optString("localSig");
            i.mediaId = o.optString("mediaId");
            i.name = o.optString("name");
            i.originalTitle = o.optString("originalTitle");
            i.seriesName = o.optString("seriesName");
            i.imdb = o.optString("imdb");
            i.season = o.optInt("season", 0);
            i.episode = o.optInt("episode", 0);
            i.year = o.optInt("year", 0);
            i.duration = o.optLong("duration", 0);
            JSONArray a = o.getJSONArray("tracks");
            for (int k = 0; k < a.length(); k++) {
                JSONObject j = a.getJSONObject(k);
                Emby.Subtitle t = new Emby.Subtitle();
                t.sourceId = j.getString("source");
                t.index = j.getInt("index");
                t.language = j.getString("language");
                t.title = j.getString("title");
                t.codec = j.optString("codec");
                t.forced = j.getBoolean("forced");
                t.cacheTag = j.optString("cacheTag");
                t.text = true;
                i.tracks.add(t);
            }
            JSONArray imgs = o.optJSONArray("imageTracks");
            for (int k = 0; imgs != null && k < imgs.length(); k++) {
                JSONObject j = imgs.getJSONObject(k);
                Emby.Subtitle t = new Emby.Subtitle();
                t.sourceId = j.optString("source");
                t.index = j.getInt("index");
                t.language = j.optString("language");
                t.title = j.optString("title");
                t.codec = j.optString("codec");
                t.forced = j.optBoolean("forced");
                t.cacheTag = j.optString("cacheTag");
                t.text = false;
                i.imageTracks.add(t);
            }
            return i;
        } catch (JSONException e) {
            return null;
        }
    }

    void save(SharedPreferences prefs) throws JSONException {
        JSONArray a = new JSONArray();
        JSONArray imgs = new JSONArray();
        java.util.HashSet<Integer> seenImg = new java.util.HashSet<>();
        for (Emby.Subtitle t : tracks) {
            JSONObject obj = new JSONObject().put("source", t.sourceId == null ? "" : t.sourceId).put("index", t.index)
                    .put("language", t.language == null ? "" : t.language).put("title", t.title == null ? "" : t.title)
                    .put("codec", t.codec == null ? "" : t.codec).put("forced", t.forced)
                    .put("cacheTag", t.cacheTag == null ? "" : t.cacheTag);
            if (t.text) a.put(obj);
            else if (seenImg.add(t.index)) imgs.put(obj);
        }
        for (Emby.Subtitle t : imageTracks) {
            if (!seenImg.add(t.index)) continue;
            imgs.put(new JSONObject().put("source", t.sourceId == null ? "" : t.sourceId).put("index", t.index)
                    .put("language", t.language == null ? "" : t.language).put("title", t.title == null ? "" : t.title)
                    .put("codec", t.codec == null ? "" : t.codec).put("forced", t.forced)
                    .put("cacheTag", t.cacheTag == null ? "" : t.cacheTag));
        }
        prefs.edit().putString("info", new JSONObject().put("title", title).put("item", itemId).put("series", series).put("audio", audio)
                .put("picked", picked).put("version", sourceId).put("localSig", localSig == null ? "" : localSig)
                .put("mediaId", mediaId == null ? "" : mediaId)
                .put("name", name).put("originalTitle", originalTitle)
                .put("seriesName", seriesName).put("imdb", imdb).put("season", season).put("episode", episode)
                .put("year", year).put("duration", duration).put("tracks", a).put("imageTracks", imgs).toString()).apply();
    }

    /** Returns all known subtitle tracks (both text and image) for player subtitle state matching. */
    List<Emby.Subtitle> allSubtitleTracks() {
        List<Emby.Subtitle> out = new ArrayList<>(tracks.size() + imageTracks.size());
        out.addAll(tracks);
        out.addAll(imageTracks);
        return out;
    }

    /** Picked in this app, else in the Emby app, else null. */
    Emby.Subtitle wanted(SharedPreferences prefs) {
        Emby.Subtitle t = own(prefs);
        if (t == null) for (Emby.Subtitle s : tracks) if (s.text && s.index == picked) return s;
        return t;
    }

    Emby.Subtitle own(SharedPreferences prefs) {
        try {
            JSONObject o = new JSONObject(prefs.getString("pick", ""));
            boolean same = o.getString("item").equals(itemId);
            if (!same && (series.isEmpty() || !series.equals(o.getString("series")))) return null;
            return Pick.again(tracks, same, o.getString("source"), o.getInt("index"), o.getString("language"), o.getString("title"));
        } catch (JSONException e) {
            return null;
        }
    }

    void own(SharedPreferences prefs, Emby.Subtitle t) {
        SharedPreferences.Editor e = prefs.edit().remove("online_pick");
        if (t == null) { e.remove("pick").apply(); return; }
        try {
            e.putString("pick", new JSONObject().put("item", itemId).put("series", series).put("source", t.sourceId)
                    .put("index", t.index).put("language", t.language).put("title", t.title).toString()).apply();
        } catch (JSONException impossible) { throw new IllegalStateException(impossible); }
    }

    /** Online subtitle manually chosen for this video, or null. */
    OnlineSubtitles.Result onlinePick(SharedPreferences prefs) {
        try {
            JSONObject o = new JSONObject(prefs.getString("online_pick", ""));
            if (!o.getString("item").equals(itemId)) return null;
            return new OnlineSubtitles.Result(o.getString("provider"), o.getString("id"), o.optString("title"),
                    o.getString("url"), o.getString("lang"), o.optBoolean("traditional"), o.optLong("duration"));
        } catch (JSONException e) {
            return null;
        }
    }

    void onlinePick(SharedPreferences prefs, OnlineSubtitles.Result r) {
        SharedPreferences.Editor e = prefs.edit().remove("pick");
        if (r == null) { e.remove("online_pick").apply(); return; }
        try {
            e.putString("online_pick", new JSONObject().put("item", itemId).put("provider", r.provider).put("id", r.id)
                    .put("title", r.title).put("url", r.url).put("lang", r.lang).put("traditional", r.traditional)
                    .put("duration", r.duration).toString()).apply();
        } catch (JSONException impossible) { throw new IllegalStateException(impossible); }
    }

    /** The player says the same thing in several fields. */
    static String plain(String title) {
        List<String> parts = new ArrayList<>();
        for (String s : title.split("\\|")) if (!s.trim().isEmpty() && !parts.contains(s.trim())) parts.add(s.trim());
        return String.join("　", parts);
    }
}
