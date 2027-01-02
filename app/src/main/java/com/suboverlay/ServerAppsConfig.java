package com.suboverlay;

import android.content.SharedPreferences;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Per-platform user-selected third-party server client packages (all 6 platforms:
 * Emby, Jellyfin, Kodi, Plex, Silo, Stremio).
 * Persisted in SharedPreferences independently of auth tokens so lists are preserved across
 * sign-out, inactive while signed out, and automatically restored upon signing back in.
 */
final class ServerAppsConfig {
    static final String PREF_PREFIX = "server_apps_";
    static final String[] CUSTOM_APP_PLATFORMS = {"emby", "jellyfin", "kodi", "plex", "silo", "stremio"};

    private ServerAppsConfig() {}

    /** All six server platforms support user-added third-party apps. */
    static boolean supportsCustomApps(String platformId) {
        if (platformId == null) return false;
        for (String id : CUSTOM_APP_PLATFORMS) {
            if (id.equals(platformId)) return true;
        }
        return false;
    }

    static String prefKey(String platformId) {
        return PREF_PREFIX + platformId;
    }

    static List<String> packages(SharedPreferences prefs, String platformId) {
        List<String> out = new ArrayList<>();
        if (prefs == null || !supportsCustomApps(platformId)) return out;
        String raw = prefs.getString(prefKey(platformId), "");
        if (raw == null || raw.trim().isEmpty()) return out;
        for (String line : raw.split("\n")) {
            String pkg = line.trim();
            if (!pkg.isEmpty() && !containsIgnoreCase(out, pkg)) {
                out.add(pkg);
            }
        }
        return out;
    }

    static void addPackage(SharedPreferences prefs, String platformId, String pkg) {
        if (prefs == null || !supportsCustomApps(platformId) || pkg == null || pkg.trim().isEmpty()) return;
        String trimmed = pkg.trim();
        List<String> existing = packages(prefs, platformId);
        if (containsIgnoreCase(existing, trimmed)) return;
        Set<String> set = new LinkedHashSet<>(existing);
        set.add(trimmed);
        prefs.edit().putString(prefKey(platformId), join(set)).apply();
    }

    static void removePackage(SharedPreferences prefs, String platformId, String pkg) {
        if (prefs == null || !supportsCustomApps(platformId) || pkg == null || pkg.trim().isEmpty()) return;
        String target = pkg.trim();
        Set<String> next = new LinkedHashSet<>();
        boolean removed = false;
        for (String existing : packages(prefs, platformId)) {
            if (existing.equalsIgnoreCase(target)) {
                removed = true;
            } else {
                next.add(existing);
            }
        }
        if (removed) {
            prefs.edit().putString(prefKey(platformId), join(next)).apply();
        }
    }

    static boolean contains(SharedPreferences prefs, String platformId, String pkg) {
        if (prefs == null || !supportsCustomApps(platformId) || pkg == null || pkg.trim().isEmpty()) return false;
        return containsIgnoreCase(packages(prefs, platformId), pkg.trim());
    }

    /** Returns user-configured platform IDs containing this package (Emby/Jellyfin first for legacy stability). */
    static List<String> platformsForUserPackage(SharedPreferences prefs, String pkg) {
        List<String> out = new ArrayList<>();
        if (prefs == null || pkg == null || pkg.trim().isEmpty()) return out;
        for (String id : CUSTOM_APP_PLATFORMS) {
            if (contains(prefs, id, pkg)) out.add(id);
        }
        return out;
    }

    static boolean isUserAddedForAnyPlatform(SharedPreferences prefs, String pkg) {
        return !platformsForUserPackage(prefs, pkg).isEmpty();
    }

    private static boolean containsIgnoreCase(List<String> list, String value) {
        for (String item : list) {
            if (item.equalsIgnoreCase(value)) return true;
        }
        return false;
    }

    private static String join(Set<String> items) {
        StringBuilder sb = new StringBuilder();
        for (String s : items) {
            if (sb.length() > 0) sb.append('\n');
            sb.append(s);
        }
        return sb.toString();
    }
}
