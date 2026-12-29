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
    int season, episode;
    long duration;
    String sourceId = "";                               // the version being played, "" if the server didn't say
    int picked = -1;                                    // chosen in the Emby app
    final List<Emby.Subtitle> tracks = new ArrayList<>();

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
            i.name = o.optString("name");
            i.originalTitle = o.optString("originalTitle");
            i.seriesName = o.optString("seriesName");
            i.imdb = o.optString("imdb");
            i.season = o.optInt("season", 0);
            i.episode = o.optInt("episode", 0);
            i.duration = o.optLong("duration", 0);
            JSONArray a = o.getJSONArray("tracks");
            for (int k = 0; k < a.length(); k++) {
                JSONObject j = a.getJSONObject(k);
                Emby.Subtitle t = new Emby.Subtitle();
                t.sourceId = j.getString("source");
                t.index = j.getInt("index");
                t.language = j.getString("language");
                t.title = j.getString("title");
                t.forced = j.getBoolean("forced");
                t.text = true;
                i.tracks.add(t);
            }
            return i;
        } catch (JSONException e) {
            return null;
        }
    }

    void save(SharedPreferences prefs) throws JSONException {
        JSONArray a = new JSONArray();
        for (Emby.Subtitle t : tracks) if (t.text) a.put(new JSONObject().put("source", t.sourceId).put("index", t.index)
                .put("language", t.language).put("title", t.title).put("forced", t.forced));
        prefs.edit().putString("info", new JSONObject().put("title", title).put("item", itemId).put("series", series).put("audio", audio)
                .put("picked", picked).put("version", sourceId).put("name", name).put("originalTitle", originalTitle)
                .put("seriesName", seriesName).put("imdb", imdb).put("season", season).put("episode", episode)
                .put("duration", duration).put("tracks", a).toString()).apply();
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
