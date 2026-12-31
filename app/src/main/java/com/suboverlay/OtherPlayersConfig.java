package com.suboverlay;

import android.content.SharedPreferences;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Source-code-verified standalone / local / streaming movie & anime players that publish
 * Android MediaSession + MediaMetadata + live playback position (no server sign-in required).
 * Also supports user-selected custom installed apps so SubOverlay never locks users out.
 */
final class OtherPlayersConfig {
    static final String PREF_PREFIX = "other_player_";
    static final String PREF_CUSTOM = "other_players_custom";

    static final class Preset {
        final String id;
        final String name;
        final int noteRes;
        final String[] packages;

        Preset(String id, String name, int noteRes, String... packages) {
            this.id = id;
            this.name = name;
            this.noteRes = noteRes;
            this.packages = packages;
        }

        boolean matches(String pkg) {
            if (pkg == null) return false;
            String p = pkg.toLowerCase(Locale.ROOT);
            for (String candidate : packages) {
                if (candidate.endsWith(".*")) {
                    String prefix = candidate.substring(0, candidate.length() - 1);
                    if (p.startsWith(prefix)) return true;
                } else if (p.equals(candidate)) {
                    return true;
                }
            }
            return false;
        }
    }

    // Verified in upstream GitHub source code (MediaSession + MediaMetadata + live position)
    static final Preset[] PRESETS = {
            new Preset("nuvio", "Nuvio", R.string.other_note_tv_mobile,
                    "com.nuvio.tv", "com.nuvio.app", "com.nuviodebug.com", "com.nuvio.appdebug", "com.nuvio.*"),
            new Preset("nextplayer", "Next Player", R.string.other_note_local_net,
                    "dev.anilbeesetti.nextplayer", "dev.anilbeesetti.nextplayer.*"),
            new Preset("vlc", "VLC", R.string.other_note_local_net,
                    "org.videolan.vlc", "org.videolan.vlc.*"),
            new Preset("mpv", "mpv", R.string.other_note_local_net,
                    "is.xyz.mpv", "is.xyz.mpv.*"),
            new Preset("justplayer", "Just Player", R.string.other_note_local_net,
                    "com.brouken.player", "com.brouken.player.*"),
            new Preset("mpvkt", "mpvKt", R.string.other_note_local_net,
                    "live.mehiz.mpvkt", "live.mehiz.mpvkt.*"),
            new Preset("kazumi", "Kazumi", R.string.other_note_anime,
                    "com.predidit.kazumi", "com.predidit.kazumi.*"),
            new Preset("anymex", "AnymeX", R.string.other_note_anime_ms,
                    "com.ryan.anymex", "com.ryan.anymex.*"),
            new Preset("dartotsu", "Dartotsu", R.string.other_note_anime,
                    "ani.aayush262.dartotsu", "ani.aayush262.dartotsu.*"),
            new Preset("mpvex", "mpvEx", R.string.other_note_local_net,
                    "app.marlboroadvance.mpvex", "app.marlboroadvance.mpvex.*"),
            new Preset("mpvrx", "mpvRx", R.string.other_note_tv_local_net,
                    "app.gyrolet.mpvrx", "app.gyrolet.mpvrx.*", "com.gyrolet.mpvrx", "com.gyrolet.mpvrx.*"),
            new Preset("rexplayer", "REX-Player", R.string.other_note_local_smb,
                    "xyz.mpv.rex", "xyz.mpv.rex.*"),
            new Preset("shiru", "Shiru", R.string.other_note_tv_anime,
                    "watch.shiru", "watch.shiru.*"),
            new Preset("onlyplayer", "Only Player", R.string.other_note_local_smb,
                    "one.only.player", "one.only.player.*"),
            new Preset("localviewer", "LocalViewer", R.string.other_note_tv_smb,
                    "moe.tarsin.localviewer", "moe.tarsin.localviewer.*"),
            new Preset("mpvium", "mpvium", R.string.other_note_tv_local_net,
                    "app.aryan447.mpvium", "app.aryan447.mpvium.*"),
    };

    static {
        java.util.Arrays.sort(PRESETS, (a, b) -> a.name.compareToIgnoreCase(b.name));
    }

    private OtherPlayersConfig() {}

    static boolean isPresetEnabled(SharedPreferences prefs, String id) {
        return prefs != null && prefs.getBoolean(PREF_PREFIX + id, false);
    }

    static void setPresetEnabled(SharedPreferences prefs, String id, boolean enabled) {
        if (prefs == null) return;
        prefs.edit().putBoolean(PREF_PREFIX + id, enabled).apply();
    }

    static List<String> customPackages(SharedPreferences prefs) {
        List<String> out = new ArrayList<>();
        if (prefs == null) return out;
        String raw = prefs.getString(PREF_CUSTOM, "");
        if (raw == null || raw.trim().isEmpty()) return out;
        for (String line : raw.split("\n")) {
            String pkg = line.trim();
            if (!pkg.isEmpty() && !out.contains(pkg)) out.add(pkg);
        }
        return out;
    }

    static void addCustomPackage(SharedPreferences prefs, String pkg) {
        if (prefs == null || pkg == null || pkg.trim().isEmpty()) return;
        Set<String> set = new LinkedHashSet<>(customPackages(prefs));
        set.add(pkg.trim());
        prefs.edit().putString(PREF_CUSTOM, join(set)).apply();
    }

    static void removeCustomPackage(SharedPreferences prefs, String pkg) {
        if (prefs == null || pkg == null) return;
        Set<String> set = new LinkedHashSet<>(customPackages(prefs));
        if (set.remove(pkg.trim())) {
            prefs.edit().putString(PREF_CUSTOM, join(set)).apply();
        }
    }

    static boolean isPresetPackage(String pkg) {
        for (Preset p : PRESETS) if (p.matches(pkg)) return true;
        return false;
    }

    static boolean isEnabled(SharedPreferences prefs, String pkg) {
        if (prefs == null || pkg == null || pkg.isEmpty()) return false;
        for (Preset p : PRESETS) {
            if (p.matches(pkg)) return isPresetEnabled(prefs, p.id);
        }
        for (String custom : customPackages(prefs)) {
            if (custom.equalsIgnoreCase(pkg)) return true;
        }
        return false;
    }

    static int enabledCount(SharedPreferences prefs) {
        if (prefs == null) return 0;
        int count = 0;
        for (Preset p : PRESETS) if (isPresetEnabled(prefs, p.id)) count++;
        count += customPackages(prefs).size();
        return count;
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
