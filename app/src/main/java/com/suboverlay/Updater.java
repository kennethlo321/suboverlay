package com.suboverlay;

import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageInstaller;
import android.os.Build;
import android.util.Log;
import java.io.ByteArrayOutputStream;
import java.io.FileNotFoundException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.function.IntConsumer;
import org.json.JSONArray;
import org.json.JSONObject;

/**
 * Complete GitHub Releases update checker, APK installer, and post-update What's New tracker.
 * Modes: "auto_check" (default), "auto_update", "off".
 */
final class Updater {
    private static final String TAG = "Updater";
    static final String REPO = "kennethlo321/suboverlay";
    static final String GITHUB_URL = "https://github.com/" + REPO;
    private static final String API_BASE = "https://api.github.com/repos/" + REPO + "/releases";
    private static final String LATEST = API_BASE + "/latest";
    private static final long CHECK_EVERY = 24 * 3600_000L;
    private static final long RETRY_AFTER = 3600_000L;

    static final String MODE_AUTO_CHECK = "auto_check";
    static final String MODE_AUTO_UPDATE = "auto_update";
    static final String MODE_OFF = "off";

    private static final String KEY_LAST_SEEN_VER = "last_seen_version";
    private static final String KEY_PENDING_VER = "pending_changelog_ver";
    private static final String KEY_PENDING_BODY = "pending_changelog_body";
    static final String KEY_PROMPTED_VER = "update_prompted_version";

    static final class Release {
        final String version, notes, body, apkUrl;
        Release(String version, String notes, String body, String apkUrl) {
            this.version = version;
            this.notes = notes;
            this.body = body == null ? "" : body;
            this.apkUrl = apkUrl;
        }
    }

    enum Check { NEWER, UP_TO_DATE, FAILED }

    private Updater() {}

    private static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences("emby", Context.MODE_PRIVATE);
    }

    static String mode(Context c) {
        String m = prefs(c).getString("update_mode", MODE_AUTO_CHECK);
        if (MODE_AUTO_UPDATE.equals(m) || MODE_OFF.equals(m)) return m;
        return MODE_AUTO_CHECK;
    }

    static void setMode(Context c, String m) {
        SharedPreferences.Editor e = prefs(c).edit().putString("update_mode", m);
        if (MODE_OFF.equals(m)) {
            e.remove("update_version").remove("update_notes").remove("update_body").remove("update_url");
        }
        e.apply();
    }

    static String currentVersion(Context c) {
        try {
            String v = c.getPackageManager().getPackageInfo(c.getPackageName(), 0).versionName;
            return v != null ? v : BuildConfig.VERSION_NAME;
        } catch (Exception e) {
            return BuildConfig.VERSION_NAME;
        }
    }

    static Release available(Context c) {
        SharedPreferences p = prefs(c);
        String v = p.getString("update_version", null);
        String u = p.getString("update_url", null);
        if (v == null || u == null || compare(v, currentVersion(c)) <= 0) return null;
        return new Release(v, p.getString("update_notes", ""), p.getString("update_body", ""), u);
    }

    /**
     * Pure decision for whether to auto-prompt the update modal on app launch.
     * Only auto-prompts in MODE_AUTO_CHECK when neither onboarding nor What's New was shown,
     * a newer version is available, and that version has not already been prompted.
     */
    static boolean shouldAutoPromptUpdate(
            String mode,
            String availableVersion,
            String promptedVersion,
            boolean showedOnboardingOrWhatsNew) {
        if (!MODE_AUTO_CHECK.equals(mode)) return false;
        if (showedOnboardingOrWhatsNew) return false;
        if (availableVersion == null || availableVersion.trim().isEmpty()) return false;
        if (promptedVersion != null && !promptedVersion.trim().isEmpty()
                && compare(availableVersion, promptedVersion) <= 0) {
            return false;
        }
        return true;
    }

    static String promptedVersion(Context c) {
        return prefs(c).getString(KEY_PROMPTED_VER, null);
    }

    static void markVersionPrompted(Context c, String version) {
        if (version == null || version.trim().isEmpty()) return;
        prefs(c).edit().putString(KEY_PROMPTED_VER, version).commit();
    }

    static boolean due(Context c) {
        if (MODE_OFF.equals(mode(c))) return false;
        SharedPreferences p = prefs(c);
        long now = System.currentTimeMillis();
        return now - p.getLong("update_checked_at", 0) > CHECK_EVERY
                && now - p.getLong("update_tried_at", 0) > RETRY_AFTER;
    }

    /** True on the first launch after upgrading from an earlier installed version (never on fresh install). */
    static boolean shouldShowWhatsNew(Context c) {
        SharedPreferences p = prefs(c);
        String cur = currentVersion(c);
        String last = p.getString(KEY_LAST_SEEN_VER, null);
        if (last == null) {
            // Baseline existing installs so their next real version upgrade triggers the What's New overlay
            p.edit().putString(KEY_LAST_SEEN_VER, cur).apply();
            return false;
        }
        return compare(cur, last) > 0;
    }

    static void markCurrentVersionSeen(Context c) {
        String cur = currentVersion(c);
        SharedPreferences.Editor e = prefs(c).edit().putString(KEY_LAST_SEEN_VER, cur);
        String pendingVer = prefs(c).getString(KEY_PENDING_VER, null);
        if (pendingVer != null && compare(cur, pendingVer) >= 0) {
            e.remove(KEY_PENDING_VER).remove(KEY_PENDING_BODY);
        }
        e.commit();
    }

    /** Returns cached GitHub release Markdown saved before install if it matches the running version, else null. */
    static String savedChangelogForCurrent(Context c) {
        SharedPreferences p = prefs(c);
        String cur = currentVersion(c);
        String pv = p.getString(KEY_PENDING_VER, null);
        if (pv != null && compare(pv, cur) == 0) {
            String body = p.getString(KEY_PENDING_BODY, "");
            if (!body.trim().isEmpty()) return body;
        }
        String uv = p.getString("update_version", null);
        if (uv != null && compare(uv, cur) == 0) {
            String body = p.getString("update_body", "");
            if (!body.trim().isEmpty()) return body;
        }
        return null;
    }

    /** Fetches full Markdown release notes for a specific version tag from GitHub (blocking, off main thread). */
    static String fetchNotesForVersion(Context c, String version) {
        String[] tags = {"v" + version, version};
        for (String tag : tags) {
            try {
                JSONObject rel = new JSONObject(get(API_BASE + "/tags/" + tag, currentVersion(c)));
                String body = rel.optString("body", "").trim();
                if (!body.isEmpty()) return body;
            } catch (FileNotFoundException ignored) {
            } catch (Exception e) {
                Log.w(TAG, "fetchNotesForVersion(" + tag + ") failed: " + e.getClass().getSimpleName());
                return null;
            }
        }
        return null;
    }

    static Check check(Context c) {
        prefs(c).edit().putLong("update_tried_at", System.currentTimeMillis()).apply();
        try {
            JSONObject release = new JSONObject(get(LATEST, currentVersion(c)));
            String version = release.getString("tag_name").replaceFirst("^[vV]", "");
            String apkUrl = null;
            JSONArray assets = release.optJSONArray("assets");
            for (int i = 0; assets != null && i < assets.length(); i++) {
                JSONObject asset = assets.getJSONObject(i);
                String name = asset.optString("name", "");
                if (name.toLowerCase(Locale.US).endsWith(".apk")) {
                    apkUrl = asset.getString("browser_download_url");
                    break;
                }
            }
            SharedPreferences.Editor e = prefs(c).edit().putLong("update_checked_at", System.currentTimeMillis());
            if (isTrustedReleaseUrl(apkUrl) && compare(version, currentVersion(c)) > 0) {
                String fullBody = release.optString("body", "").trim();
                e.putString("update_version", version)
                        .putString("update_notes", firstNote(fullBody))
                        .putString("update_body", fullBody)
                        .putString("update_url", apkUrl).apply();
                return Check.NEWER;
            }
            e.remove("update_version").remove("update_notes").remove("update_body").remove("update_url").apply();
            return Check.UP_TO_DATE;
        } catch (FileNotFoundException e) {
            // 404: repo has no published release yet
            prefs(c).edit().putLong("update_checked_at", System.currentTimeMillis()).apply();
            return Check.UP_TO_DATE;
        } catch (Exception e) {
            Log.w(TAG, "update check failed: " + e.getClass().getSimpleName());
            return Check.FAILED;
        }
    }

    private static final long MAX_APK_BYTES = 100L * 1024 * 1024;

    private static boolean isTrustedReleaseUrl(String raw) {
        if (raw == null) return false;
        try {
            URL u = new URL(raw);
            if (!"https".equalsIgnoreCase(u.getProtocol()) || u.getUserInfo() != null) return false;
            String host = u.getHost() == null ? "" : u.getHost().toLowerCase(Locale.US);
            return host.equals("github.com") || host.endsWith(".github.com")
                    || host.endsWith(".githubusercontent.com") || host.endsWith(".githubassets.com");
        } catch (Exception e) {
            return false;
        }
    }

    static void install(Context context, Release release, IntConsumer percent) throws Exception {
        if (release == null || !isTrustedReleaseUrl(release.apkUrl)) {
            throw new IllegalArgumentException("Invalid release APK URL");
        }
        // Persist changelog before installing so the post-update What's New overlay works immediately on relaunch
        prefs(context).edit()
                .putString(KEY_PENDING_VER, release.version)
                .putString(KEY_PENDING_BODY, release.body)
                .commit();

        PackageInstaller installer = context.getPackageManager().getPackageInstaller();
        PackageInstaller.SessionParams params =
                new PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL);
        params.setAppPackageName(context.getPackageName());
        int id = installer.createSession(params);
        try (PackageInstaller.Session session = installer.openSession(id)) {
            String currentUrl = release.apkUrl;
            HttpURLConnection c = null;
            try {
                for (int hop = 0; hop < 4; hop++) {
                    if (!isTrustedReleaseUrl(currentUrl)) throw new SecurityException("Untrusted redirect host");
                    c = (HttpURLConnection) new URL(currentUrl).openConnection();
                    c.setConnectTimeout(12_000);
                    c.setReadTimeout(35_000);
                    c.setInstanceFollowRedirects(false);
                    c.setRequestProperty("User-Agent", "SubOverlay/" + currentVersion(context));
                    int code = c.getResponseCode();
                    if (code == 301 || code == 302 || code == 303 || code == 307 || code == 308) {
                        String loc = c.getHeaderField("Location");
                        c.disconnect();
                        c = null;
                        if (loc == null || loc.isEmpty()) throw new Exception("Empty redirect");
                        currentUrl = new URL(new URL(currentUrl), loc).toString();
                        continue;
                    }
                    if (code != 200) throw new Exception("HTTP " + code);
                    break;
                }
                if (c == null) throw new Exception("Too many redirects");
                long size = c.getContentLengthLong();
                if (size > MAX_APK_BYTES) throw new Exception("APK too large");
                try (InputStream in = c.getInputStream(); OutputStream out = session.openWrite("update.apk", 0, size)) {
                    byte[] buf = new byte[64 * 1024];
                    long done = 0;
                    int shown = -1;
                    for (int n; (n = in.read(buf)) > 0; ) {
                        done += n;
                        if (done > MAX_APK_BYTES) throw new Exception("APK too large");
                        out.write(buf, 0, n);
                        int now = size > 0 ? (int) (done * 100 / size) / 10 * 10 : -1;
                        if (now != shown) percent.accept(shown = now);
                    }
                    session.fsync(out);
                }
            } finally {
                if (c != null) c.disconnect();
            }
            Intent intent = new Intent(context, InstallResult.class)
                    .putExtra("version", release.version)
                    .putExtra("session", id);
            int flags = PendingIntent.FLAG_UPDATE_CURRENT
                    | (Build.VERSION.SDK_INT >= 31 ? PendingIntent.FLAG_MUTABLE : 0);
            PendingIntent pi = PendingIntent.getBroadcast(context, id, intent, flags);
            session.commit(pi.getIntentSender());
        } catch (Exception e) {
            try { installer.abandonSession(id); } catch (RuntimeException ignored) {}
            throw e;
        }
    }

    public static final class InstallResult extends BroadcastReceiver {
        @Override public void onReceive(Context context, Intent intent) {
            int status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE);
            if (status == PackageInstaller.STATUS_PENDING_USER_ACTION) {
                Intent confirm = intent.getParcelableExtra(Intent.EXTRA_INTENT);
                if (confirm != null) {
                    boolean launched = false;
                    MainActivity fg = MainActivity.foregroundActivity();
                    if (fg != null) {
                        try {
                            fg.startActivity(confirm);
                            launched = true;
                        } catch (RuntimeException e) {
                            Log.w(TAG, "foreground confirm start failed: " + e.getClass().getSimpleName());
                        }
                    }
                    if (!launched) {
                        try {
                            confirm.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                            context.startActivity(confirm);
                            launched = true;
                        } catch (RuntimeException e) {
                            Log.w(TAG, "fallback confirm start failed: " + e.getClass().getSimpleName());
                        }
                    }
                    if (launched) {
                        MainActivity.notifyUpdateInstallerOpened();
                    }
                }
                return;
            }
            if (status == PackageInstaller.STATUS_SUCCESS) {
                prefs(context).edit()
                        .remove("update_version").remove("update_notes")
                        .remove("update_body").remove("update_url")
                        .apply();
                MainActivity.notifyUpdateInstallerOpened();
                return;
            }
            int msgRes;
            if (status == PackageInstaller.STATUS_FAILURE_ABORTED) {
                msgRes = R.string.update_failed_cancelled;
            } else if (status == PackageInstaller.STATUS_FAILURE_CONFLICT
                    || status == PackageInstaller.STATUS_FAILURE_INCOMPATIBLE) {
                msgRes = R.string.update_failed_key;
            } else if (status == PackageInstaller.STATUS_FAILURE_STORAGE) {
                msgRes = R.string.update_failed_space;
            } else {
                msgRes = R.string.update_failed_install;
            }
            Log.w(TAG, "install failed: " + status + " " + intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE));
            prefs(context).edit()
                    .putLong("update_checked_at", 0L)
                    .putLong("update_tried_at", System.currentTimeMillis())
                    .apply();
            MainActivity.notifyUpdateError(msgRes);
        }
    }

    private static String get(String url, String curVer) throws Exception {
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        try {
            c.setConnectTimeout(8_000);
            c.setReadTimeout(12_000);
            c.setInstanceFollowRedirects(true);
            c.setRequestProperty("User-Agent", "SubOverlay/" + curVer);
            c.setRequestProperty("Accept", "application/vnd.github+json");
            int code = c.getResponseCode();
            if (code == 404) throw new FileNotFoundException(url);
            if (code != 200) throw new Exception("HTTP " + code);
            try (InputStream in = c.getInputStream()) {
                ByteArrayOutputStream out = new ByteArrayOutputStream();
                byte[] buf = new byte[8192];
                for (int n; (n = in.read(buf)) > 0; ) {
                    out.write(buf, 0, n);
                    if (out.size() > (4 << 20)) throw new Exception("Response too large");
                }
                return out.toString(StandardCharsets.UTF_8.name());
            }
        } finally {
            c.disconnect();
        }
    }

    static int compare(String a, String b) {
        if (a == null) a = "0";
        if (b == null) b = "0";
        String[] pa = a.split("\\.");
        String[] pb = b.split("\\.");
        int n = Math.max(pa.length, pb.length);
        for (int i = 0; i < n; i++) {
            int va = i < pa.length ? parseIntSafe(pa[i]) : 0;
            int vb = i < pb.length ? parseIntSafe(pb[i]) : 0;
            if (va != vb) return Integer.compare(va, vb);
        }
        return 0;
    }

    private static int parseIntSafe(String s) {
        try { return Integer.parseInt(s.replaceAll("[^0-9].*", "")); }
        catch (Exception e) { return 0; }
    }

    private static String firstNote(String body) {
        if (body == null) return "";
        for (String line : body.split("\\r?\\n")) {
            if (line.trim().startsWith("#")) continue;
            String t = line.replaceFirst("^\\s*([-*#]+\\s*)+", "").replace("**", "").trim();
            if (!t.isEmpty()) return t;
        }
        return "";
    }
}
