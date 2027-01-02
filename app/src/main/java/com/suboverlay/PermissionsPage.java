package com.suboverlay;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Build;
import android.os.PowerManager;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.io.IOException;
import java.util.List;
import static com.suboverlay.MainActivity.*;

/** Permissions & No-Computer ADB setup page extracted from MainActivity. */
final class PermissionsPage {
    private final MainActivity a;

    PermissionsPage(MainActivity activity) {
        this.a = activity;
    }

    private boolean isFireTvDevice() {
        PackageManager pm = a.getPackageManager();
        if (pm != null && pm.hasSystemFeature("amazon.hardware.fire_tv")) return true;
        return "Amazon".equalsIgnoreCase(Build.MANUFACTURER);
    }

    private TextView currentPermAdbStatus(TextView fallback) {
        if (a.page != null) {
            View v = a.page.findViewWithTag("perm_adb_status");
            if (v instanceof TextView) return (TextView) v;
        }
        return fallback;
    }

    private String currentPermSnapshot() {
        boolean hasOverlay = Settings.canDrawOverlays(a);
        String listeners = Settings.Secure.getString(a.getContentResolver(), "enabled_notification_listeners");
        boolean hasNotif = hasNotificationAccess(listeners, a.getPackageName());
        boolean hasUsage = Front.allowed(a);
        PowerManager pm = a.getSystemService(PowerManager.class);
        boolean batteryExempt = pm == null || pm.isIgnoringBatteryOptimizations(a.getPackageName());
        return (hasOverlay ? "1" : "0") + ":" + (hasNotif ? "1" : "0") + ":" + (hasUsage ? "1" : "0") + ":" + (batteryExempt ? "1" : "0");
    }

    void stopPermissionsPoller() {
        if (a.permPollRunnable != null) {
            a.permPollHandler.removeCallbacks(a.permPollRunnable);
            a.permPollRunnable = null;
        }
    }

    void startPermissionsPoller() {
        stopPermissionsPoller();
        if (!a.onPermissionsPage || a.isFinishing() || a.isDestroyed()) return;
        a.permPollRunnable = new Runnable() {
            @Override public void run() {
                if (!a.onPermissionsPage || a.isFinishing() || a.isDestroyed()) {
                    stopPermissionsPoller();
                    return;
                }
                refreshPermissionsInPlaceIfChanged();
                if (a.onPermissionsPage && a.permPollRunnable == this) {
                    a.permPollHandler.postDelayed(this, PERM_POLL_INTERVAL_MS);
                }
            }
        };
        a.permPollHandler.postDelayed(a.permPollRunnable, PERM_POLL_INTERVAL_MS);
    }

    private static void applyPermRowState(LinearLayout row, PermRowState state, boolean enabled) {
        if (row == null) return;
        GlassUi.setRowStatus(row, state.label, state.green ? GlassUi.GREEN : GlassUi.MUTED, state.showChevron);
        GlassUi.setRowEnabled(row, enabled, !enabled);
    }

    /** Updates permission rows in place without losing focus, closing an open pair card, or clearing typed text. */
    void refreshPermissionsInPlaceIfChanged() {
        if (!a.onPermissionsPage || a.page == null) return;
        String snap = currentPermSnapshot();
        if (snap.equals(a.lastPermSnapshot)) return;
        a.lastPermSnapshot = snap;
        boolean isTv = CaptionService.isTelevision(a);
        boolean hasOverlay = Settings.canDrawOverlays(a);
        String listeners = Settings.Secure.getString(a.getContentResolver(), "enabled_notification_listeners");
        boolean hasNotif = hasNotificationAccess(listeners, a.getPackageName());
        boolean hasUsage = Front.allowed(a);
        PowerManager pm = a.getSystemService(PowerManager.class);
        boolean batteryExempt = pm == null || pm.isIgnoringBatteryOptimizations(a.getPackageName());
        PermPageStates st = computePermissionPageStates(
                isTv, hasOverlay, hasNotif, hasUsage, batteryExempt,
                a.getString(R.string.ai_configured), a.getString(R.string.perm_battery_allow), a.getString(R.string.adb_direct_badge));

        if (a.permStatusBanner != null) {
            List<String> miss = a.missingPermissions();
            if (miss.isEmpty()) {
                a.permStatusBanner.setText(a.getString(R.string.perm_all_granted));
                a.permStatusBanner.setTextColor(GlassUi.GREEN);
            } else {
                a.permStatusBanner.setText(a.getString(R.string.perm_missing_prefix) + String.join(a.getString(R.string.perm_list_sep), miss));
                a.permStatusBanner.setTextColor(GlassUi.RED_TEXT);
            }
        }
        applyPermRowState(a.permOverlayRow, st.overlay, st.overlayEnabled);
        applyPermRowState(a.permNotifRow, st.notif, st.notifEnabled);
        applyPermRowState(a.permUsageRow, st.usage, st.usageEnabled);
        applyPermRowState(a.permDirectRow, st.direct, st.directEnabled);
        applyPermRowState(a.permPairRow, st.pair, st.pairEnabled);
        applyPermRowState(a.permBatteryRow, st.battery, st.batteryEnabled);

        if (st.allRequiredGranted && a.prefs.getBoolean("on", true)) CaptionService.wake(a);
        a.permAllDoneLockTop = st.allDone;

        boolean shouldClosePairCard = st.allDone
                || (a.permPairCardLocation == PairCardLocation.UNDER_PAIR_ROW && st.allRequiredGranted)
                || (a.permPairCardLocation == PairCardLocation.UNDER_BATTERY_ROW && st.batteryExempt);
        boolean closedPairCard = false;
        if (shouldClosePairCard && (a.permPairCardView != null || a.permPairCardLocation != PairCardLocation.NONE)) {
            if (a.permPairCardView != null) {
                a.page.removeView(a.permPairCardView);
                a.permPairCardView = null;
            }
            a.permPairCardLocation = PairCardLocation.NONE;
            a.permissionsPairCardOpen = false;
            a.closeKeyPage();
            closedPairCard = true;
        }

        // Preserve current focus unless the focused row just became disabled or all permissions finished
        View focused = a.getCurrentFocus();
        if (st.allDone) {
            if (a.permBackRow != null) a.permBackRow.requestFocus();
        } else if (closedPairCard || focused == null || !focused.isFocusable()) {
            View next = a.page.findViewWithTag(st.defaultFocusTag);
            if (next != null && next.isFocusable()) next.requestFocus();
            else if (a.permBackRow != null) a.permBackRow.requestFocus();
        }
        if (st.allDone && a.scroll != null) {
            a.scroll.post(() -> { if (a.scroll != null && a.onPermissionsPage) a.scroll.scrollTo(0, 0); });
        }
    }

    private LinearLayout buildAdbPairCard(String adbDescText, AdbSetup.Listener setupListener) {
        LinearLayout pairCard = new LinearLayout(a);
        pairCard.setOrientation(LinearLayout.VERTICAL);
        pairCard.setBackground(GlassUi.rounded(a, GlassUi.CARD, GlassUi.CARD_BORDER, 16, 1));
        pairCard.setPadding(a.dp(20), a.dp(16), a.dp(20), a.dp(16));

        TextView steps = new TextView(a);
        steps.setText(LongText.get(a, "adb_pair_steps"));
        steps.setTextColor(0xFFE0E5EE);
        steps.setTextSize(14);
        steps.setLineSpacing(a.dp(4), 1f);
        pairCard.addView(steps, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        try {
            KeyPage.PageTexts pairTexts = new KeyPage.PageTexts(
                    Lang.get(a),
                    a.getString(R.string.phone_sent_pair),
                    a.getString(R.string.phone_bad_key),
                    a.getString(R.string.phone_project_id),
                    a.getString(R.string.phone_not_found),
                    a.getString(R.string.phone_too_large));
            a.keyPage = KeyPage.forAdbPair(
                    a.getString(R.string.adb_pair_title),
                    a.getString(R.string.adb_pair_code_hint),
                    a.getString(R.string.adb_pair_port_hint),
                    a.getString(R.string.adb_pair_submit),
                    adbDescText,
                    a.getString(R.string.adb_help_btn),
                    a.getString(R.string.adb_help_title),
                    a.getString(R.string.adb_help_sub),
                    LongText.get(a, "adb_help_steps"),
                    a.getString(R.string.adb_help_note),
                    a.getString(R.string.adb_help_close),
                    pairTexts,
                    fields -> {
                        String code = fields.getOrDefault("code", "").trim();
                        String portStr = fields.getOrDefault("port", "").trim();
                        int manualPort = 0;
                        try { if (!portStr.isEmpty()) manualPort = Integer.parseInt(portStr); }
                        catch (NumberFormatException ignored) {}
                        final int p = manualPort;
                        a.ui(() -> a.adbSetup.pairAndSetUp(code, p, setupListener));
                    });
            a.keepKeyPageInBackground = true;
            a.keyPage.start();

            LinearLayout qrRow = new LinearLayout(a);
            qrRow.setOrientation(LinearLayout.HORIZONTAL);
            qrRow.setGravity(Gravity.CENTER_VERTICAL);
            LinearLayout.LayoutParams qrRowLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            qrRowLp.topMargin = a.dp(12);
            qrRowLp.bottomMargin = a.dp(12);

            ImageView qrImg = new ImageView(a);
            qrImg.setImageBitmap(a.picture(QrCode.encode(a.keyPage.address(), QrCode.ECC_M)));
            qrRow.addView(qrImg, new LinearLayout.LayoutParams(a.dp(150), a.dp(150)));

            TextView urlTv = new TextView(a);
            urlTv.setText(a.keyPage.address());
            urlTv.setTextColor(GlassUi.WELCOME_SCROLL_HINT);
            urlTv.setTextSize(14);
            urlTv.setTypeface(Typeface.MONOSPACE);
            LinearLayout.LayoutParams urlLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            urlLp.leftMargin = a.dp(16);
            qrRow.addView(urlTv, urlLp);
            pairCard.addView(qrRow, qrRowLp);
        } catch (IOException e) {
            TextView err = new TextView(a);
            err.setText(a.getString(R.string.err_no_network));
            err.setTextColor(GlassUi.RED_TEXT);
            err.setTextSize(14);
            pairCard.addView(err, a.row(8));
        }

        LinearLayout devBtn = GlassUi.settingRow(a, a.getString(R.string.adb_open_dev_options), "↗", v -> {
            try {
                a.startActivity(new Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS));
            } catch (Exception e) {
                try { a.startActivity(new Intent(Settings.ACTION_SETTINGS)); }
                catch (Exception ignored) {}
            }
        });
        devBtn.setTag("perm_dev_opt");
        pairCard.addView(devBtn, a.row(4));
        return pairCard;
    }

    void showPermissions() {
        showPermissions(PairCardLocation.NONE, null, null, false);
    }

    void showPermissions(PairCardLocation pairLoc, String focusTag, String initialStatusMsg, boolean initialStatusOk) {
        Runnable backAction = a.permissionsOrigin == PermissionsOrigin.ABOUT
                ? () -> a.showAbout(ABOUT_PERM_FOCUS_TAG)
                : a::showMain;
        a.start(a.getString(R.string.perm_page_title), backAction);
        a.onPermissionsPage = true;
        a.permPairCardLocation = pairLoc == null ? PairCardLocation.NONE : pairLoc;
        a.permissionsPairCardOpen = a.permPairCardLocation != PairCardLocation.NONE;
        boolean isTv = CaptionService.isTelevision(a);
        List<String> miss = a.missingPermissions();
        if (miss.isEmpty()) {
            a.permStatusBanner = a.text(a.getString(R.string.perm_all_granted), 18, GlassUi.GREEN);
        } else {
            a.permStatusBanner = a.text(a.getString(R.string.perm_missing_prefix) + String.join(a.getString(R.string.perm_list_sep), miss), 17, GlassUi.RED_TEXT);
        }

        final TextView adbStatus = new TextView(a);
        adbStatus.setTag("perm_adb_status");
        adbStatus.setTextSize(15);
        adbStatus.setTextColor(Color.WHITE);
        adbStatus.setBackground(GlassUi.rounded(a, GlassUi.CARD, GlassUi.CARD_BORDER, 12, 1));
        adbStatus.setPadding(a.dp(16), a.dp(12), a.dp(16), a.dp(12));
        if (initialStatusMsg != null && !initialStatusMsg.isEmpty()) {
            adbStatus.setVisibility(View.VISIBLE);
            adbStatus.setTextColor(initialStatusOk ? GlassUi.GREEN : GlassUi.RED_TEXT);
            adbStatus.setText(initialStatusMsg);
        } else {
            adbStatus.setVisibility(View.GONE);
        }

        AdbSetup.Listener setupListener = new AdbSetup.Listener() {
            @Override public void onProgress(String msg) {
                TextView st = currentPermAdbStatus(adbStatus);
                st.setVisibility(View.VISIBLE);
                st.setTextColor(Color.WHITE);
                st.setText(msg);
            }
            @Override public void onDone(boolean ok, String msg, boolean promptStuck) {
                TextView st = currentPermAdbStatus(adbStatus);
                st.setVisibility(View.VISIBLE);
                st.setTextColor(ok ? GlassUi.GREEN : GlassUi.RED_TEXT);
                st.setText(msg);
                if (ok) {
                    a.closeKeyPage();
                    if (a.prefs.getBoolean("on", true)) CaptionService.wake(a);
                    a.page.postDelayed(() -> {
                        if (a.onPermissionsPage && !a.isDestroyed()) {
                            showPermissions(PairCardLocation.NONE, null, msg, true);
                        }
                    }, 900);
                } else if (promptStuck && !a.isFinishing() && !a.isDestroyed()) {
                    Lang.showDialog(a, new AlertDialog.Builder(a)
                            .setTitle(R.string.adb_direct_title)
                            .setMessage(msg)
                            .setPositiveButton(R.string.adb_open_dev_options, (d, w) -> {
                                try { a.startActivity(new Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS)); }
                                catch (Exception e) {
                                    try { a.startActivity(new Intent(Settings.ACTION_SETTINGS)); } catch (Exception ignored) {}
                                }
                            })
                            .setNegativeButton(R.string.btn_back, null));
                }
            }
        };

        boolean hasOverlay = Settings.canDrawOverlays(a);
        String listeners = Settings.Secure.getString(a.getContentResolver(), "enabled_notification_listeners");
        boolean hasNotif = hasNotificationAccess(listeners, a.getPackageName());
        boolean hasUsage = Front.allowed(a);
        PowerManager pm = a.getSystemService(PowerManager.class);
        boolean batteryExempt = pm == null || pm.isIgnoringBatteryOptimizations(a.getPackageName());
        a.lastPermSnapshot = currentPermSnapshot();

        String configuredLabel = a.getString(R.string.ai_configured);
        String allowLabel = a.getString(R.string.perm_battery_allow);
        String directBadge = a.getString(R.string.adb_direct_badge);
        PermPageStates st = computePermissionPageStates(
                isTv, hasOverlay, hasNotif, hasUsage, batteryExempt,
                configuredLabel, allowLabel, directBadge);
        a.permAllDoneLockTop = st.allDone;

        LinearLayout[] batteryRowRef = new LinearLayout[1];
        LinearLayout batteryRow = GlassUi.settingRow(a, a.getString(R.string.perm_battery_title),
                st.battery.label, v -> {
                    boolean paired = com.suboverlay.adb.AdbTlsIdentity.exists(a);
                    BatteryClickAction act = resolveBatteryClickAction(isTv, isFireTvDevice(), Build.VERSION.SDK_INT, paired);
                    if (act == BatteryClickAction.OPEN_SYSTEM_SETTINGS) {
                        Intent primary = new Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                                Uri.parse("package:" + a.getPackageName()));
                        Intent fallback = new Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS);
                        String primaryCls = a.resolveActivityClassName(primary);
                        String fallbackCls = a.resolveActivityClassName(fallback);
                        boolean opened = tryOpenBatterySettings(
                                primaryCls, () -> a.startActivity(primary),
                                fallbackCls, () -> a.startActivity(fallback),
                                () -> a.showPermissionNoSettingsPrompt(R.string.perm_battery_title, adbStatus, batteryRowRef[0]));
                        if (opened) a.batterySettingsLaunchedAtMs = android.os.SystemClock.elapsedRealtime();
                    } else if (act == BatteryClickAction.RUN_DIRECT_ADB) {
                        a.adbSetup.runDirect(setupListener);
                    } else if (act == BatteryClickAction.RUN_PAIRED_ADB_OR_EXPAND_PAIR_CARD) {
                        a.adbSetup.runDirect(new AdbSetup.Listener() {
                            @Override public void onProgress(String msg) {
                                setupListener.onProgress(msg);
                            }
                            @Override public void onDone(boolean ok, String msg, boolean promptStuck) {
                                if (ok) {
                                    setupListener.onDone(true, msg, promptStuck);
                                } else if (a.onPermissionsPage && !a.isDestroyed()) {
                                    showPermissions(PairCardLocation.UNDER_BATTERY_ROW, "perm_dev_opt", msg, false);
                                }
                            }
                        });
                    } else {
                        PairCardLocation nextLoc = a.permPairCardLocation == PairCardLocation.UNDER_BATTERY_ROW
                                ? PairCardLocation.NONE : PairCardLocation.UNDER_BATTERY_ROW;
                        showPermissions(nextLoc, nextLoc == PairCardLocation.UNDER_BATTERY_ROW ? "perm_dev_opt" : "perm_battery", null, false);
                    }
                });
        applyPermRowState(batteryRow, st.battery, st.batteryEnabled);
        batteryRowRef[0] = batteryRow;
        batteryRow.setTag("perm_battery");
        a.permBatteryRow = batteryRow;

        if (shouldShowMobilePermissionRows(isTv)) {
            LinearLayout[] overlayRef = new LinearLayout[1];
            LinearLayout overlayRow = GlassUi.settingRow(a, a.getString(R.string.perm_overlay),
                    st.overlay.label, v -> a.openMobilePermissionSettings("overlay", R.string.perm_overlay, adbStatus, overlayRef[0]));
            applyPermRowState(overlayRow, st.overlay, st.overlayEnabled);
            overlayRow.setTag("perm_overlay");
            overlayRef[0] = overlayRow;
            a.permOverlayRow = overlayRow;
            a.page.addView(overlayRow, a.row(8));

            LinearLayout[] notifRef = new LinearLayout[1];
            LinearLayout notifRow = GlassUi.settingRow(a, a.getString(R.string.perm_notif),
                    st.notif.label, v -> a.openMobilePermissionSettings("notif", R.string.perm_notif, adbStatus, notifRef[0]));
            applyPermRowState(notifRow, st.notif, st.notifEnabled);
            notifRow.setTag("perm_notif");
            notifRef[0] = notifRow;
            a.permNotifRow = notifRow;
            a.page.addView(notifRow, a.row(8));

            LinearLayout[] usageRef = new LinearLayout[1];
            LinearLayout usageRow = GlassUi.settingRow(a, a.getString(R.string.perm_usage),
                    st.usage.label, v -> a.openMobilePermissionSettings("usage", R.string.perm_usage, adbStatus, usageRef[0]));
            applyPermRowState(usageRow, st.usage, st.usageEnabled);
            usageRow.setTag("perm_usage");
            usageRef[0] = usageRow;
            a.permUsageRow = usageRow;
            a.page.addView(usageRow, a.row(8));

            if (shouldShowRestrictedSettingsHint(isTv, Build.VERSION.SDK_INT)) {
                TextView restrictedHint = a.text(a.getString(R.string.perm_restricted_hint), 14, GlassUi.MUTED);
                ((LinearLayout.LayoutParams) restrictedHint.getLayoutParams()).topMargin = a.dp(4);
            }

            a.page.addView(batteryRow, a.row(8));
        }

        // No-Computer ADB Auto-Setup section
        TextView adbHeader = a.text(a.getString(R.string.adb_nocomp_title), 17, Color.WHITE);
        adbHeader.setTypeface(Typeface.DEFAULT_BOLD);
        ((LinearLayout.LayoutParams) adbHeader.getLayoutParams()).topMargin = a.dp(isTv ? 10 : 16);
        String adbDescText = a.getString(isTv ? R.string.adb_nocomp_desc : R.string.adb_nocomp_desc_mobile);
        a.text(adbDescText, 14, GlassUi.MUTED);

        boolean statusUnderBattery = isTv && (a.permPairCardLocation == PairCardLocation.UNDER_BATTERY_ROW
                || (st.allRequiredGranted && !st.batteryExempt));

        LinearLayout directRow = GlassUi.settingRow(a, a.getString(R.string.adb_direct_title),
                st.direct.label, v -> a.adbSetup.runDirect(setupListener));
        applyPermRowState(directRow, st.direct, st.directEnabled);
        directRow.setTag("perm_direct");
        a.permDirectRow = directRow;
        a.page.addView(directRow, a.row(8));
        if (!statusUnderBattery) a.page.addView(adbStatus, a.row(8));

        if (android.os.Build.VERSION.SDK_INT >= 30) {
            LinearLayout pairRow = GlassUi.settingRow(a, a.getString(R.string.adb_pair_title),
                    st.pair.label, v -> {
                        PairCardLocation nextLoc = a.permPairCardLocation == PairCardLocation.UNDER_PAIR_ROW
                                ? PairCardLocation.NONE : PairCardLocation.UNDER_PAIR_ROW;
                        showPermissions(nextLoc, "perm_pair", null, false);
                    });
            applyPermRowState(pairRow, st.pair, st.pairEnabled);
            pairRow.setTag("perm_pair");
            a.permPairRow = pairRow;
            a.page.addView(pairRow, a.row(8));

            if (!st.allRequiredGranted && a.permPairCardLocation == PairCardLocation.UNDER_PAIR_ROW) {
                a.permPairCardView = buildAdbPairCard(adbDescText, setupListener);
                a.page.addView(a.permPairCardView, a.row(8));
            }
        }

        if (isTv) {
            a.page.addView(batteryRow, a.row(8));
            if (statusUnderBattery) a.page.addView(adbStatus, a.row(8));
            if (android.os.Build.VERSION.SDK_INT >= 30 && !st.batteryExempt
                    && a.permPairCardLocation == PairCardLocation.UNDER_BATTERY_ROW) {
                a.permPairCardView = buildAdbPairCard(adbDescText, setupListener);
                a.page.addView(a.permPairCardView, a.row(8));
            }
        }

        // Back button placed where Recheck used to be (above the PC ADB command box)
        LinearLayout backRow = GlassUi.settingRow(a, a.getString(R.string.btn_back), null, v -> backAction.run());
        backRow.setTag("perm_back");
        a.permBackRow = backRow;
        a.page.addView(backRow, a.row(8));

        // PC ADB fallback commands for advanced users
        TextView pcGuide = a.text(a.getString(R.string.perm_adb_guide), 14, GlassUi.MUTED);
        ((LinearLayout.LayoutParams) pcGuide.getLayoutParams()).topMargin = a.dp(12);
        String cmd = buildPcAdbCommands(a.getPackageName());
        TextView code = new TextView(a);
        code.setText(cmd);
        code.setTextSize(13);
        code.setTypeface(Typeface.MONOSPACE);
        code.setTextColor(GlassUi.MUTED_FOCUSED);
        code.setBackground(GlassUi.rounded(a, GlassUi.CARD, GlassUi.CARD_BORDER, 12, 1));
        code.setPadding(a.dp(16), a.dp(12), a.dp(16), a.dp(12));
        a.page.addView(code, a.row(8));

        View target = focusTag != null ? a.page.findViewWithTag(focusTag) : null;
        if (target == null || !target.isFocusable()) target = a.page.findViewWithTag(st.defaultFocusTag);
        if (target == null || !target.isFocusable()) target = backRow;
        target.requestFocus();
        if (st.allDone && a.scroll != null) {
            a.scroll.scrollTo(0, 0);
            a.scroll.post(() -> { if (a.scroll != null && a.onPermissionsPage) a.scroll.scrollTo(0, 0); });
        }
        startPermissionsPoller();
    }

}