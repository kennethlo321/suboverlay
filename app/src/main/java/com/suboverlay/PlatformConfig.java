package com.suboverlay;

import android.content.SharedPreferences;

/**
 * Supported media platforms (Emby, Jellyfin, Kodi, Plex, Stremio) and their sign-in state.
 */
final class PlatformConfig {
    static final class Platform {
        final String id;
        final String name;
        final int brandColor;
        final String defaultHostHint;
        final String[] supportedApps;

        Platform(String id, String name, int brandColor, String defaultHostHint, String... supportedApps) {
            this.id = id;
            this.name = name;
            this.brandColor = brandColor;
            this.defaultHostHint = defaultHostHint;
            String[] sorted = supportedApps == null ? new String[0] : java.util.Arrays.copyOf(supportedApps, supportedApps.length);
            java.util.Arrays.sort(sorted, String::compareToIgnoreCase);
            this.supportedApps = sorted;
        }
    }

    // Strict A-Z alphabetical order
    static final Platform[] PLATFORMS = {
            new Platform("emby", "Emby", 0xFF52B54B, "server:8920",
                    "Emby TV", "Emby", "Plezy", "Moonfin", "OpalPlayer", "JellyCine", "Zerk-Play", "Serenity", "Nuvio"),
            new Platform("jellyfin", "Jellyfin", 0xFFAA5CC3, "192.168.1.10:8096",
                    "Jellyfin TV", "Streamyfin", "Plezy", "Findroid", "Wholphin", "Fladder", "Moonfin",
                    "DUNE", "Litefin", "AFinity", "Navigator", "OpalPlayer", "VoidTV", "JellyCine",
                    "Swiftly", "Jellybeam", "JellyPlay", "Zerk-Play", "Nuvio"),
            new Platform("kodi", "Kodi", 0xFF17B2E7, "127.0.0.1:8080",
                    "Kodi", "Maven's Kodi"),
            new Platform("plex", "Plex", 0xFFE5A00D, "192.168.1.10:32400",
                    "Plex", "Plezy", "OpalPlayer"),
            new Platform("silo", "Silo", 0xFF3B82F6, "192.168.1.10:8096",
                    "Silo"),
            new Platform("stremio", "Stremio", 0xFF7B5BF5, "Stremio",
                    "Stremio TV", "Stremio", "Navigator"),
    };

    private PlatformConfig() {}

    static Platform byId(String id) {
        for (Platform p : PLATFORMS) if (p.id.equals(id)) return p;
        return PLATFORMS[0];
    }

    /** Returns signed-in platforms first (most recently signed in at #1), then remaining platforms in A-Z order. */
    static Platform[] orderedPlatforms(SharedPreferences prefs) {
        java.util.List<Platform> signed = new java.util.ArrayList<>();
        java.util.List<Platform> unsigned = new java.util.ArrayList<>();
        for (Platform p : PLATFORMS) {
            if (isSignedIn(prefs, p.id)) signed.add(p);
            else unsigned.add(p);
        }
        java.util.Collections.sort(signed, (a, b) -> {
            long ta = prefs.getLong("platform_login_ts_" + a.id, 0L);
            long tb = prefs.getLong("platform_login_ts_" + b.id, 0L);
            int cmp = Long.compare(tb, ta);
            return cmp != 0 ? cmp : a.name.compareToIgnoreCase(b.name);
        });
        signed.addAll(unsigned);
        return signed.toArray(new Platform[0]);
    }

    static boolean isSignedIn(SharedPreferences prefs, String id) {
        if ("emby".equals(id)) return SecretStore.hasValue(prefs, "token");
        return SecretStore.hasValue(prefs, "platform_token_" + id);
    }

    static String token(SharedPreferences prefs, String id) {
        if ("emby".equals(id)) return SecretStore.get(prefs, "token");
        return SecretStore.get(prefs, "platform_token_" + id);
    }

    static int signedInCount(SharedPreferences prefs) {
        int n = 0;
        for (Platform p : PLATFORMS) if (isSignedIn(prefs, p.id)) n++;
        return n;
    }

    static String host(SharedPreferences prefs, String id) {
        if ("emby".equals(id)) return prefs.getString("base", "").replaceAll("/emby$", "");
        return prefs.getString("platform_host_" + id, "");
    }

    static String accountLabel(SharedPreferences prefs, String id) {
        if ("emby".equals(id)) return prefs.getString("emby_user_name", "");
        return prefs.getString("platform_user_" + id, "");
    }

    static void saveEmbyConnection(SharedPreferences prefs, String base, String userId, String userName, String token) {
        SharedPreferences.Editor e = prefs.edit()
                .putString("base", base)
                .putString("user", userId)
                .putString("emby_user_name", userName == null ? "" : userName.trim())
                .putLong("platform_login_ts_emby", System.currentTimeMillis());
        SecretStore.put(e, "token", token);
        e.apply();
    }

    static void saveConnection(SharedPreferences prefs, String id, String host, String user, String token) {
        SharedPreferences.Editor e = prefs.edit()
                .putString("platform_host_" + id, host == null ? "" : host.trim())
                .putString("platform_user_" + id, user == null ? "" : user.trim())
                .putLong("platform_login_ts_" + id, System.currentTimeMillis());
        SecretStore.put(e, "platform_token_" + id, token);
        e.apply();
    }

    static void signOut(SharedPreferences prefs, String id) {
        if ("emby".equals(id)) {
            prefs.edit()
                    .remove("token").remove("user").remove("emby_user_name")
                    .remove("last").remove("info").remove("pick").remove("online_pick")
                    .remove("platform_login_ts_emby")
                    .apply();
            return;
        }
        prefs.edit()
                .remove("platform_host_" + id)
                .remove("platform_user_" + id)
                .remove("platform_token_" + id)
                .remove("platform_uid_" + id)
                .remove("platform_login_ts_" + id)
                .remove("last").remove("info").remove("pick").remove("online_pick")
                .apply();
    }
}
