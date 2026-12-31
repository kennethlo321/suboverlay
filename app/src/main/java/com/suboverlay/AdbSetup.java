package com.suboverlay;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.net.VpnService;
import android.os.Build;
import android.util.Log;
import java.lang.ref.WeakReference;

import com.suboverlay.adb.AdbClient;
import com.suboverlay.adb.AdbMdns;
import com.suboverlay.adb.AdbPairClient;
import com.suboverlay.adb.AdbTlsClient;
import com.suboverlay.adb.AdbTlsIdentity;
import com.suboverlay.adb.AdbVpnService;

import java.util.Collections;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Streamlined "No Computer" ADB permission setup for SubOverlay.
 * Supports:
 * 1) Direct connection (port 5555 via short-lived local-only loopback VPN, or already-paired TLS on Android 11+).
 * 2) Android 11+ Wireless Debugging pairing code (SPAKE2 + mDNS + TLS).
 *
 * Grants only SubOverlay's required permissions and disconnects immediately when done.
 */
final class AdbSetup {
    private static final String TAG = "CaptionsAdbSetup";
    static final int VPN_REQUEST = 4301;
    private static final String SETUP_OK = "CAPTIONS_SETUP_OK";

    interface Listener {
        void onProgress(String message);
        void onDone(boolean ok, String message, boolean promptStuck);
    }

    private final WeakReference<Activity> activityRef;
    private final Context appContext;
    private final AtomicBoolean busy = new AtomicBoolean(false);
    private Runnable afterVpn;
    private Runnable afterVpnDenied;

    AdbSetup(Activity activity) {
        this.activityRef = new WeakReference<>(activity);
        this.appContext = activity.getApplicationContext();
    }

    private Activity activeActivity() {
        Activity a = activityRef.get();
        return (a != null && !a.isFinishing() && !a.isDestroyed()) ? a : null;
    }

    private String str(int id, Object... args) {
        Context c = Lang.wrap(appContext);
        return args.length == 0 ? c.getString(id) : c.getString(id, args);
    }

    /** Exact minimal permission script for SubOverlay. */
    private String buildSetupScript() {
        return buildSetupScript(appContext.getPackageName(), Build.VERSION.SDK_INT);
    }

    static String buildSetupScript(String pkg, int sdkInt) {
        String listener = pkg + "/" + CaptionService.class.getName();
        String allowInstalls = "appops set " + pkg + " REQUEST_INSTALL_PACKAGES allow";
        // Android 11 (API 30) kills the app process when REQUEST_INSTALL_PACKAGES is toggled inline;
        // skip inline toggle on API 30 so setup finishes cleanly and reports success.
        String installPart = sdkInt == 30
                ? ""
                : " && { " + allowInstalls + " || true; }";
        // Optional best-effort battery optimization exemption; failure or unsupported TV must never fail setup.
        String batteryPart = " && { cmd deviceidle whitelist +" + pkg + " >/dev/null 2>&1 || true; }";
        return "appops set " + pkg + " SYSTEM_ALERT_WINDOW allow"
                + " && cmd notification allow_listener " + listener
                + " && appops set " + pkg + " GET_USAGE_STATS allow"
                + installPart
                + batteryPart
                + " && echo " + SETUP_OK;
    }

    /** Step 2: Explicit user-initiated script to grant MANAGE_EXTERNAL_STORAGE on TVs lacking the Settings page. */
    private String buildManageStorageScript() {
        String pkg = appContext.getPackageName();
        return "{ appops set --uid " + pkg + " MANAGE_EXTERNAL_STORAGE allow || appops set " + pkg + " MANAGE_EXTERNAL_STORAGE allow; } && echo " + SETUP_OK;
    }

    /** Step 2: Runs ONLY MANAGE_EXTERNAL_STORAGE appops via local ADB when user explicitly opts in on TV. */
    void grantManageStorage(Listener listener) {
        runScript(buildManageStorageScript(), listener);
    }

    /**
     * Direct no-computer setup:
     * If Android 11+ and already paired via Wireless Debugging, tries TLS first;
     * otherwise connects to local adbd on port 5555 via short-lived loopback VPN.
     */
    void runDirect(Listener listener) {
        runScript(buildSetupScript(), listener);
    }

    private void runScript(String script, Listener listener) {
        if (!busy.compareAndSet(false, true)) {
            postDone(listener, false, str(R.string.adb_status_busy));
            return;
        }
        if (Build.VERSION.SDK_INT >= 30 && AdbTlsIdentity.exists(appContext)) {
            postProgress(listener, str(R.string.adb_status_connecting));
            new Thread(() -> {
                if (tryRunOverTls(script)) {
                    busy.set(false);
                    postDone(listener, true, str(R.string.adb_status_done));
                    return;
                }
                Activity a = activeActivity();
                if (a == null) { busy.set(false); return; }
                a.runOnUiThread(() -> {
                    if (activeActivity() == null) {
                        busy.set(false);
                        return;
                    }
                    startVpnDirect(script, listener);
                });
            }, "captions-adb-tls-try").start();
            return;
        }
        startVpnDirect(script, listener);
    }

    private boolean tryRunOverTls(String script) {
        try {
            int connectPort = AdbMdns.findLocalPort(appContext, AdbMdns.CONNECT, 3500);
            if (connectPort <= 0) return false;
            AdbTlsIdentity id = AdbTlsIdentity.loadOrCreate(appContext);
            String[] hosts = new String[]{"127.0.0.1", "::1", KeyPage.localIp()};
            for (String h : hosts) {
                if (h == null || h.isEmpty()) continue;
                AdbTlsClient client = null;
                try {
                    client = new AdbTlsClient();
                    client.tls = true;
                    client.setClientCert(id.privateKey, id.certPem);
                    if (client.connect(h, connectPort, id.privateKey)) {
                        String out = client.shell(script);
                        if (out != null && out.contains(SETUP_OK)) return true;
                    }
                } catch (Throwable e) {
                    Log.w(TAG, "TLS direct attempt failed on " + h + ": " + e.getMessage());
                } finally {
                    if (client != null) client.close();
                }
            }
        } catch (Throwable e) {
            Log.w(TAG, "TLS direct probe failed", e);
        }
        return false;
    }

    private void startVpnDirect(String script, Listener listener) {
        Activity a = activeActivity();
        if (a == null) { busy.set(false); return; }
        Intent consent = VpnService.prepare(a);
        if (consent == null) {
            launchVpnJob(script, listener);
            return;
        }
        afterVpn = () -> launchVpnJob(script, listener);
        afterVpnDenied = () -> {
            busy.set(false);
            postDone(listener, false, str(R.string.adb_status_vpn_denied));
        };
        try {
            a.startActivityForResult(consent, VPN_REQUEST);
        } catch (Exception e) {
            afterVpn = null;
            afterVpnDenied = null;
            busy.set(false);
            postDone(listener, false, str(R.string.adb_status_vpn_denied));
        }
    }

    private void launchVpnJob(String script, Listener listener) {
        postProgress(listener, str(R.string.adb_status_connecting));
        boolean started = AdbVpnService.run(appContext, Collections.singletonList(script), (outputs, error) -> {
            busy.set(false);
            if (AdbClient.NO_ANSWER.equals(error)) {
                postDone(listener, false, str(R.string.adb_status_no_answer), true);
                return;
            }
            boolean ok = error == null && !outputs.isEmpty() && outputs.get(0).contains(SETUP_OK);
            if (ok) {
                postDone(listener, true, str(R.string.adb_status_done));
            } else if (AdbVpnService.portClosed(error)) {
                int msgRes = Build.VERSION.SDK_INT < 30
                        ? R.string.adb_status_port_closed_old
                        : R.string.adb_status_port_closed;
                postDone(listener, false, str(msgRes));
            } else {
                postDone(listener, false, str(R.string.adb_status_failed));
            }
        });
        if (!started) {
            busy.set(false);
            postDone(listener, false, str(R.string.adb_status_busy));
        }
    }

    /** Forwarded from MainActivity.onActivityResult when requestCode == VPN_REQUEST. */
    void onVpnResult(boolean accepted) {
        Runnable r = afterVpn;
        Runnable denied = afterVpnDenied;
        afterVpn = null;
        afterVpnDenied = null;
        if (accepted) {
            if (r != null) r.run();
        } else {
            if (denied != null) denied.run();
        }
    }

    /** Android 11+ Wireless Debugging pairing code flow (no PC, no port 5555). */
    void pairAndSetUp(String code, int manualPort, Listener listener) {
        if (Build.VERSION.SDK_INT < 30) {
            postDone(listener, false, str(R.string.adb_pair_need_11));
            return;
        }
        String c = code == null ? "" : code.trim();
        if (!c.matches("\\d{6}")) {
            postDone(listener, false, str(R.string.adb_pair_bad_code));
            return;
        }
        if (!busy.compareAndSet(false, true)) {
            postDone(listener, false, str(R.string.adb_status_busy));
            return;
        }
        postProgress(listener, str(R.string.adb_pair_finding));
        new Thread(() -> {
            try {
                int pairPort = manualPort > 0
                        ? manualPort
                        : AdbMdns.findLocalPort(appContext, AdbMdns.PAIRING, 12000);
                if (pairPort <= 0) {
                    postDone(listener, false, str(R.string.adb_pair_no_port));
                    return;
                }
                String[] pairHosts = new String[]{KeyPage.localIp(), "127.0.0.1", "::1"};
                AdbPairClient.Result pr = null;
                for (String ph : pairHosts) {
                    if (ph == null || ph.isEmpty()) continue;
                    Log.i(TAG, "Trying pair on " + ph + ":" + pairPort);
                    pr = AdbPairClient.pair(appContext, ph, pairPort, c);
                    if (pr != null && (pr.ok || pr.wrongCode)) break;
                }
                if (pr == null || !pr.ok) {
                    if (pr != null && pr.wrongCode) {
                        postDone(listener, false, str(R.string.adb_pair_wrong_code));
                    } else {
                        String detail = pr != null && pr.message != null ? pr.message : "";
                        postDone(listener, false, str(R.string.adb_pair_failed, detail));
                    }
                    return;
                }

                postProgress(listener, str(R.string.adb_pair_connecting));
                Thread.sleep(1500);
                int connectPort = AdbMdns.findLocalPort(appContext, AdbMdns.CONNECT, 12000);
                if (connectPort <= 0) {
                    postDone(listener, false, str(R.string.adb_pair_no_connect));
                    return;
                }

                AdbTlsIdentity id = AdbTlsIdentity.loadOrCreate(appContext);
                String[] hosts = new String[]{"127.0.0.1", "::1", KeyPage.localIp()};
                AdbTlsClient client = null;
                for (String h : hosts) {
                    if (h == null || h.isEmpty()) continue;
                    try {
                        AdbTlsClient c2 = new AdbTlsClient();
                        c2.tls = true;
                        c2.setClientCert(id.privateKey, id.certPem);
                        if (c2.connect(h, connectPort, id.privateKey)) {
                            client = c2;
                            break;
                        }
                        c2.close();
                    } catch (Throwable ex) {
                        Log.w(TAG, "TLS connect failed on " + h + ": " + ex.getMessage());
                    }
                }
                if (client == null) {
                    postDone(listener, false, str(R.string.adb_pair_auth_failed));
                    return;
                }
                try {
                    String out = client.shell(buildSetupScript());
                    boolean ok = out != null && out.contains(SETUP_OK);
                    postDone(listener, ok, str(ok ? R.string.adb_status_done : R.string.adb_status_failed));
                } finally {
                    client.close();
                }
            } catch (Throwable t) {
                String msg = t.getMessage() != null ? t.getMessage() : t.getClass().getSimpleName();
                postDone(listener, false, str(R.string.adb_pair_failed, msg));
            } finally {
                busy.set(false);
            }
        }, "captions-adb-pair").start();
    }

    private void postProgress(Listener l, String msg) {
        Activity a = activeActivity();
        if (l == null || a == null) return;
        a.runOnUiThread(() -> { if (activeActivity() != null) l.onProgress(msg); });
    }

    private void postDone(Listener l, boolean ok, String msg) {
        postDone(l, ok, msg, false);
    }

    private void postDone(Listener l, boolean ok, String msg, boolean promptStuck) {
        Activity a = activeActivity();
        if (l == null || a == null) return;
        a.runOnUiThread(() -> { if (activeActivity() != null) l.onDone(ok, msg, promptStuck); });
    }
}
