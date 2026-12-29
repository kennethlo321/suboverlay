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

    /** Maps an Android TV player package name to its platform ID, or null if unsupported. */
    static String platformForPackage(String pkg) {
        if (pkg == null) return null;
        if ("com.mb.android".equals(pkg) || "tv.emby.embyatv".equals(pkg)) return "emby";
        if ("org.jellyfin.androidtv".equals(pkg) || "org.jellyfin.mobile".equals(pkg)
                || pkg.contains("jellyfin") || pkg.contains("litefin")) return "jellyfin";
        if ("com.plexapp.android".equals(pkg)) return "plex";
        if ("org.xbmc.kodi".equals(pkg)) return "kodi";
        if ("com.stremio.one".equals(pkg) || "com.stremio.tv".equals(pkg)
                || pkg.startsWith("com.stremio.")) return "stremio";
        return null;
    }

    /** Creates an authenticated MediaClient for the given package if that platform is signed in. */
    static MediaClient forPackage(SharedPreferences prefs, String pkg) {
        String id = platformForPackage(pkg);
        if (id == null || !PlatformConfig.isSignedIn(prefs, id)) return null;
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
            case "kodi":
                return Kodi.fromPrefs(prefs);
            case "stremio":
                return Stremio.fromPrefs(prefs);
            default:
                return null;
        }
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
    }
}
