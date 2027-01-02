package com.suboverlay;

import org.junit.Test;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;

import java.io.File;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

import javax.xml.parsers.DocumentBuilderFactory;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

public class PermissionsAndAdbSetupTest {

    private static final List<String> ALL_20_VALUES_DIRS = Arrays.asList(
            "values", "values-zh-rTW", "values-zh-rCN", "values-ja", "values-ko",
            "values-es", "values-fr", "values-de", "values-it", "values-nl",
            "values-pl", "values-pt-rBR", "values-cs", "values-tr", "values-ru",
            "values-uk", "values-vi", "values-in", "values-th", "values-hi"
    );

    @Test
    public void aboutPermissionsEntryStatusAndReturnTargets() {
        // Required permissions complete -> green "已設定" + chevron; missing -> "未設定" + chevron (muted)
        assertEquals("已設定", MainActivity.aboutPermissionsBadge(true, "已設定", "未設定"));
        assertEquals("未設定", MainActivity.aboutPermissionsBadge(false, "已設定", "未設定"));

        MainActivity.PermRowState aboutDone = MainActivity.aboutPermissionsRowState(true, "已設定", "未設定");
        assertEquals("已設定", aboutDone.label);
        assertTrue("About permissions row must use green when complete", aboutDone.green);
        assertTrue("About permissions row must keep chevron so users know it opens the page", aboutDone.showChevron);

        MainActivity.PermRowState aboutPending = MainActivity.aboutPermissionsRowState(false, "已設定", "未設定");
        assertEquals("未設定", aboutPending.label);
        assertFalse("About permissions row must stay default color when incomplete", aboutPending.green);
        assertTrue("About permissions row must keep chevron when incomplete", aboutPending.showChevron);

        // Permissions page rows (Direct Connect, Pairing Code, Battery): complete -> green "已設定" without chevron
        MainActivity.PermRowState directDone = MainActivity.permissionActionRowState(true, "已設定", "推薦");
        assertEquals("已設定", directDone.label);
        assertTrue(directDone.green);
        assertFalse("Completed permission action row must hide chevron", directDone.showChevron);

        MainActivity.PermRowState directPending = MainActivity.permissionActionRowState(false, "已設定", "推薦");
        assertEquals("推薦", directPending.label);
        assertFalse(directPending.green);
        assertTrue("Incomplete permission action row must keep chevron", directPending.showChevron);

        MainActivity.PermRowState pairDone = MainActivity.permissionActionRowState(true, "已設定", " ");
        assertEquals("已設定", pairDone.label);
        assertTrue(pairDone.green);
        assertFalse(pairDone.showChevron);

        MainActivity.PermRowState pairPending = MainActivity.permissionActionRowState(false, "已設定", " ");
        assertEquals(" ", pairPending.label);
        assertFalse(pairPending.green);
        assertTrue(pairPending.showChevron);

        MainActivity.PermRowState batteryDone = MainActivity.permissionActionRowState(true, "已設定", "允許");
        assertEquals("已設定", batteryDone.label);
        assertTrue(batteryDone.green);
        assertFalse(batteryDone.showChevron);

        MainActivity.PermRowState batteryPending = MainActivity.permissionActionRowState(false, "已設定", "允許");
        assertEquals("允許", batteryPending.label);
        assertFalse(batteryPending.green);
        assertTrue(batteryPending.showChevron);

    }

    @Test
    public void subtitleKeysSummaryOmitsCheckmarksForAllFourCombinations() {
        assertEquals("SubDL", MainActivity.formatSubtitleKeysSummary(true, false, "未設定"));
        assertEquals("SubSource", MainActivity.formatSubtitleKeysSummary(false, true, "未設定"));
        assertEquals("SubDL · SubSource", MainActivity.formatSubtitleKeysSummary(true, true, "未設定"));
        assertEquals("未設定", MainActivity.formatSubtitleKeysSummary(false, false, "未設定"));
    }

    @Test
    public void adbSetupScriptIncludesBatteryWhitelistWithPkgAndPreservesOrder() {
        String pkg = "com.suboverlay";
        String script = AdbSetup.buildSetupScript(pkg, 33);

        int idxOverlay = script.indexOf("appops set " + pkg + " SYSTEM_ALERT_WINDOW allow");
        int idxNotif = script.indexOf("cmd notification allow_listener " + pkg + "/" + CaptionService.class.getName());
        int idxUsage = script.indexOf("appops set " + pkg + " GET_USAGE_STATS allow");
        int idxInstall = script.indexOf("appops set " + pkg + " REQUEST_INSTALL_PACKAGES allow");
        int idxBattery = script.indexOf("cmd deviceidle whitelist +" + pkg);
        int idxOk = script.indexOf("echo CAPTIONS_SETUP_OK");

        assertTrue("SYSTEM_ALERT_WINDOW command missing: " + script, idxOverlay >= 0);
        assertTrue("allow_listener must follow SYSTEM_ALERT_WINDOW", idxNotif > idxOverlay);
        assertTrue("GET_USAGE_STATS must follow allow_listener", idxUsage > idxNotif);
        assertTrue("REQUEST_INSTALL_PACKAGES must follow GET_USAGE_STATS", idxInstall > idxUsage);
        assertTrue("cmd deviceidle whitelist must follow REQUEST_INSTALL_PACKAGES", idxBattery > idxInstall);
        assertTrue("echo CAPTIONS_SETUP_OK must be last", idxOk > idxBattery);

        // Battery whitelist must be wrapped with error-suppression and || true so failure never breaks setup
        assertTrue("Battery whitelist must ignore failure so setup still succeeds: " + script,
                script.contains("{ cmd deviceidle whitelist +" + pkg + " >/dev/null 2>&1 || true; }"));

        // Custom package name must use pkg variable everywhere
        String customPkg = "com.example.custompkg";
        String customScript = AdbSetup.buildSetupScript(customPkg, 34);
        assertTrue(customScript.contains("cmd deviceidle whitelist +" + customPkg));
        assertFalse(customScript.contains("whitelist +com.suboverlay"));
        assertFalse(customScript.contains("appops set com.suboverlay"));
    }

    @Test
    public void adbSetupScriptPreservesAndroid11InstallWorkaround() {
        String pkg = "com.suboverlay";
        String api30Script = AdbSetup.buildSetupScript(pkg, 30);

        assertFalse("Android 11 (API 30) must still omit REQUEST_INSTALL_PACKAGES inline toggle",
                api30Script.contains("REQUEST_INSTALL_PACKAGES"));
        assertTrue("Android 11 must keep SYSTEM_ALERT_WINDOW",
                api30Script.contains("appops set " + pkg + " SYSTEM_ALERT_WINDOW allow"));
        assertTrue("Android 11 must keep allow_listener",
                api30Script.contains("cmd notification allow_listener " + pkg + "/" + CaptionService.class.getName()));
        assertTrue("Android 11 must keep GET_USAGE_STATS",
                api30Script.contains("appops set " + pkg + " GET_USAGE_STATS allow"));
        assertTrue("Android 11 must include best-effort battery whitelist",
                api30Script.contains("{ cmd deviceidle whitelist +" + pkg + " >/dev/null 2>&1 || true; }"));
        assertTrue("Android 11 must end with echo CAPTIONS_SETUP_OK",
                api30Script.endsWith("&& echo CAPTIONS_SETUP_OK"));
    }

    @Test
    public void pcAdbCommandsIncludeBatteryWhitelistWithPkg() {
        String pkg = "com.suboverlay";
        String cmd = MainActivity.buildPcAdbCommands(pkg);
        String[] lines = cmd.split("\n");
        assertEquals(4, lines.length);
        assertEquals("adb shell appops set " + pkg + " SYSTEM_ALERT_WINDOW allow", lines[0]);
        assertEquals("adb shell cmd notification allow_listener " + pkg + "/" + CaptionService.class.getName(), lines[1]);
        assertEquals("adb shell appops set " + pkg + " GET_USAGE_STATS allow", lines[2]);
        assertEquals("adb shell cmd deviceidle whitelist +" + pkg, lines[3]);
    }

    @Test
    public void batterySettingsMissingShowsNoticeWithoutCrashing() {
        AtomicBoolean prompted = new AtomicBoolean(false);
        AtomicInteger fallbackTries = new AtomicInteger(0);

        // Both primary and fallback settings activities unavailable -> shows notice, no crash
        boolean opened = MainActivity.tryOpenBatterySettings(
                () -> { throw new RuntimeException("ActivityNotFoundException primary"); },
                () -> { fallbackTries.incrementAndGet(); throw new RuntimeException("ActivityNotFoundException fallback"); },
                () -> prompted.set(true)
        );
        assertFalse("Should report unavailable when both settings intents fail", opened);
        assertEquals("Must attempt fallback settings page before prompting", 1, fallbackTries.get());
        assertTrue("Must invoke prompt callback when no settings page exists", prompted.get());

        // Primary fails, fallback succeeds -> no error prompt
        AtomicBoolean prompted2 = new AtomicBoolean(false);
        boolean openedFallback = MainActivity.tryOpenBatterySettings(
                () -> { throw new RuntimeException("no direct dialog"); },
                () -> {},
                () -> prompted2.set(true)
        );
        assertTrue(openedFallback);
        assertFalse(prompted2.get());
    }

    @Test
    public void batterySettingsDetectsStubMissingAndNormalActivities() {
        // 1. Activity class name usability check
        assertFalse("TV EmptyStubActivity must be treated as unavailable",
                MainActivity.isUsableSettingsActivityName("com.android.tv.settings.EmptyStubActivity"));
        assertFalse("Any Stub activity class must be treated as unavailable",
                MainActivity.isUsableSettingsActivityName("com.vendor.tv.BatteryStub"));
        assertFalse("Null activity name must be treated as unavailable",
                MainActivity.isUsableSettingsActivityName(null));
        assertFalse("Blank activity name must be treated as unavailable",
                MainActivity.isUsableSettingsActivityName("   "));
        assertTrue("Real settings activity must be treated as usable",
                MainActivity.isUsableSettingsActivityName("com.android.settings.Settings$HighPowerApplicationsActivity"));

        // 2. Both primary and fallback resolve to EmptyStubActivity -> never launch, show prompt directly
        AtomicInteger launchCount = new AtomicInteger(0);
        AtomicBoolean prompted = new AtomicBoolean(false);
        boolean openedStub = MainActivity.tryOpenBatterySettings(
                "com.android.tv.settings.EmptyStubActivity",
                launchCount::incrementAndGet,
                "com.android.tv.settings.EmptyStubActivity",
                launchCount::incrementAndGet,
                () -> prompted.set(true)
        );
        assertFalse("Stub activities must report unavailable", openedStub);
        assertEquals("Stub activities must not be launched", 0, launchCount.get());
        assertTrue("Must show perm_battery_no_settings prompt for Stub activities", prompted.get());

        // 3. Both primary and fallback missing (null) -> never launch, show prompt directly
        AtomicInteger missingLaunchCount = new AtomicInteger(0);
        AtomicBoolean missingPrompted = new AtomicBoolean(false);
        boolean openedMissing = MainActivity.tryOpenBatterySettings(
                null,
                missingLaunchCount::incrementAndGet,
                null,
                missingLaunchCount::incrementAndGet,
                () -> missingPrompted.set(true)
        );
        assertFalse("Missing activities must report unavailable", openedMissing);
        assertEquals("Missing activities must not be launched", 0, missingLaunchCount.get());
        assertTrue("Must show perm_battery_no_settings prompt when no Activity handles intent", missingPrompted.get());

        // 4. Primary is Stub, fallback is real settings page -> skip primary, launch fallback, no prompt
        AtomicInteger primaryCount = new AtomicInteger(0);
        AtomicInteger fallbackCount = new AtomicInteger(0);
        AtomicBoolean fallbackPrompted = new AtomicBoolean(false);
        boolean openedFallback = MainActivity.tryOpenBatterySettings(
                "com.android.tv.settings.EmptyStubActivity",
                primaryCount::incrementAndGet,
                "com.android.settings.Settings$IgnoreBatteryOptimizationSettingsActivity",
                fallbackCount::incrementAndGet,
                () -> fallbackPrompted.set(true)
        );
        assertTrue("Real fallback settings page should open", openedFallback);
        assertEquals("Stub primary must be skipped", 0, primaryCount.get());
        assertEquals("Real fallback must be launched", 1, fallbackCount.get());
        assertFalse("No error prompt when fallback opens", fallbackPrompted.get());

        // 5. Primary is real settings page -> launch primary only, no prompt
        AtomicInteger realPrimaryCount = new AtomicInteger(0);
        AtomicInteger realFallbackCount = new AtomicInteger(0);
        AtomicBoolean realPrompted = new AtomicBoolean(false);
        boolean openedPrimary = MainActivity.tryOpenBatterySettings(
                "com.android.settings.fuelgauge.RequestIgnoreBatteryOptimizations",
                realPrimaryCount::incrementAndGet,
                "com.android.settings.Settings$IgnoreBatteryOptimizationSettingsActivity",
                realFallbackCount::incrementAndGet,
                () -> realPrompted.set(true)
        );
        assertTrue("Real primary settings page should open", openedPrimary);
        assertEquals("Real primary must be launched", 1, realPrimaryCount.get());
        assertEquals("Fallback should not be launched when primary succeeds", 0, realFallbackCount.get());
        assertFalse("No error prompt when primary opens", realPrompted.get());

        // 6. Quick-return (< 1s) check: TV shows prompt when still not exempt; phone never shows prompt (e.g. user tapped Deny)
        assertTrue("TV returning within 1s while still not exempt must show prompt",
                MainActivity.shouldShowBatteryUnavailableOnReturn(true, 150L, false));
        assertTrue("TV returning at 999ms while still not exempt must show prompt",
                MainActivity.shouldShowBatteryUnavailableOnReturn(true, 999L, false));
        assertFalse("TV returning at >= 1000ms must not show prompt",
                MainActivity.shouldShowBatteryUnavailableOnReturn(true, 1000L, false));
        assertFalse("TV returning within 1s after becoming exempt must not show prompt",
                MainActivity.shouldShowBatteryUnavailableOnReturn(true, 150L, true));
        assertFalse("Phone returning within 1s (e.g. user tapped Deny) must NOT show prompt",
                MainActivity.shouldShowBatteryUnavailableOnReturn(false, 150L, false));
    }

    @Test
    public void allTwentyLanguagesHaveBatteryAdbStringsAndValidZhTw() throws Exception {
        File resRoot = locateResDir();
        for (String dir : ALL_20_VALUES_DIRS) {
            File xml = new File(new File(resRoot, dir), "strings.xml");
            assertTrue("Missing " + xml.getPath(), xml.exists());
            Map<String, String> map = parseStrings(xml);

            String title = map.get("perm_page_title");
            String desc = map.get("adb_nocomp_desc");
            String batTitle = map.get("perm_battery_title");
            String configured = map.get("ai_configured");
            String notSet = map.get("ai_not_set");
            assertNotNull("Missing perm_page_title in " + dir, title);
            assertNotNull("Missing adb_nocomp_desc in " + dir, desc);
            assertNotNull("Missing perm_battery_title in " + dir, batTitle);
            assertNotNull("Missing ai_configured in " + dir, configured);
            assertNotNull("Missing ai_not_set in " + dir, notSet);
            assertFalse("Empty perm_page_title in " + dir, title.trim().isEmpty());
            assertFalse("Empty adb_nocomp_desc in " + dir, desc.trim().isEmpty());
            assertFalse("Empty perm_battery_title in " + dir, batTitle.trim().isEmpty());
            assertFalse("Empty ai_configured in " + dir, configured.trim().isEmpty());
            assertFalse("Empty ai_not_set in " + dir, notSet.trim().isEmpty());
            assertNull("perm_refresh must be removed in " + dir, map.get("perm_refresh"));
            assertNull("perm_battery_no_settings must be removed in " + dir, map.get("perm_battery_no_settings"));

            if ("values".equals(dir)) {
                assertEquals("Run in Background (Ignore Battery Optimization)", batTitle);
            } else if ("values-zh-rTW".equals(dir)) {
                assertEquals("已設定", configured);
                assertEquals("未設定", notSet);
                assertEquals("背景執行（略過電池最佳化）", batTitle);
                assertTrue("zh-TW adb_nocomp_desc must mention 略過電池最佳化", desc.contains("略過電池最佳化"));
                assertFalse("zh-TW adb_nocomp_desc must not mention 忽略電池優化", desc.contains("忽略電池優化"));
                assertFalse("zh-TW adb_nocomp_desc must not use 您", desc.contains("您"));
                assertFalse("zh-TW adb_nocomp_desc must not use App", desc.contains("App"));
            } else if ("values-zh-rCN".equals(dir)) {
                assertEquals("后台运行（忽略电池优化）", batTitle);
            }
        }
    }

    @Test
    public void mobilePermissionsIntentPlansAcrossAndroid9_11_13_15() {
        String pkg = "com.suboverlay";

        // Mobile shows 3 top permission rows; TV does not
        assertTrue(MainActivity.shouldShowMobilePermissionRows(false));
        assertFalse(MainActivity.shouldShowMobilePermissionRows(true));

        // Restricted settings hint: ONLY Android 13+ (API 33+) on phone/tablet
        assertFalse(MainActivity.shouldShowRestrictedSettingsHint(false, 28)); // Android 9
        assertFalse(MainActivity.shouldShowRestrictedSettingsHint(false, 30)); // Android 11
        assertFalse(MainActivity.shouldShowRestrictedSettingsHint(false, 32)); // Android 12L
        assertTrue(MainActivity.shouldShowRestrictedSettingsHint(false, 33));  // Android 13
        assertTrue(MainActivity.shouldShowRestrictedSettingsHint(false, 35));  // Android 15
        assertFalse(MainActivity.shouldShowRestrictedSettingsHint(true, 33));  // TV API 33
        assertFalse(MainActivity.shouldShowRestrictedSettingsHint(true, 35));  // TV API 35

        // Notification access detection on return
        assertTrue(MainActivity.hasNotificationAccess("com.other/Svc:" + pkg + "/com.suboverlay.CaptionService", pkg));
        assertFalse(MainActivity.hasNotificationAccess("com.other/Svc", pkg));
        assertFalse(MainActivity.hasNotificationAccess(null, pkg));
    }

    @Test
    public void welcomeBodyOrdersSectionsCorrectly() {
        String full = MainActivity.buildWelcomeText("INTRO", "STEPS", "LAST_STEP", "FOOTER");
        assertTrue(full.indexOf("INTRO") < full.indexOf("STEPS"));
        assertTrue(full.indexOf("STEPS") < full.indexOf("LAST_STEP"));
        assertTrue(full.indexOf("LAST_STEP") < full.indexOf("FOOTER"));
    }

    @Test
    public void allTwentyLanguagesHaveNewMobileWelcomeAndUpdatedStringsAndZhTwRules() throws Exception {
        File resRoot = locateResDir();
        String[] requiredKeys = {
                "welcome_intro", "welcome_last_step", "perm_restricted_hint",
                "perm_no_settings", "adb_nocomp_desc_mobile", "about_user_guide",
                "perm_battery_title", "src_no_video_hint", "plat_other_short_desc",
                "plat_other_choose", "src_pip_subs"
        };
        File textDir = new File(resRoot.getParentFile(), "assets/text");
        assertTrue("Expected assets/text dir", textDir.isDirectory());
        for (String dir : ALL_20_VALUES_DIRS) {
            File xml = new File(new File(resRoot, dir), "strings.xml");
            Map<String, String> map = parseStrings(xml);
            String lang = "values".equals(dir) ? "en"
                    : "values-in".equals(dir) ? "id"
                    : "values-pt-rBR".equals(dir) ? "pt-BR"
                    : "values-zh-rCN".equals(dir) ? "zh-CN"
                    : "values-zh-rTW".equals(dir) ? "zh-TW"
                    : dir.substring("values-".length());
            File jsonFile = new File(textDir, lang + ".json");
            assertTrue("Missing " + jsonFile.getPath(), jsonFile.isFile());
            Map<String, String> longMap = LongText.parseJson(new String(
                    java.nio.file.Files.readAllBytes(jsonFile.toPath()), java.nio.charset.StandardCharsets.UTF_8));
            assertNotNull("Invalid JSON: " + jsonFile.getPath(), longMap);
            map.putAll(longMap);
            for (String k : requiredKeys) {
                String v = map.get(k);
                assertNotNull("Missing " + k + " in " + dir, v);
                assertFalse("Empty " + k + " in " + dir, v.trim().isEmpty());
            }

            // Cross-language consistency: menu / option names referenced in descriptions must match actual labels
            String menuPlatforms = map.get("menu_platforms");
            String otherPlayers = map.get("plat_other_title");
            String onlineFirst = map.get("src_online_first");
            String platOtherDesc = map.get("plat_other_desc");
            assertNotNull("Missing menu_platforms in " + dir, menuPlatforms);
            assertNotNull("Missing plat_other_title in " + dir, otherPlayers);
            assertNotNull("Missing src_online_first in " + dir, onlineFirst);
            assertNotNull("Missing plat_other_desc in " + dir, platOtherDesc);
            assertTrue(dir + " welcome_last_step must mention menu_platforms (" + menuPlatforms + ")",
                    map.get("welcome_last_step").contains(menuPlatforms));
            assertTrue(dir + " welcome_last_step must mention plat_other_title (" + otherPlayers + ")",
                    map.get("welcome_last_step").contains(otherPlayers));
            assertTrue(dir + " welcome_intro must mention menu_platforms (" + menuPlatforms + ")",
                    map.get("welcome_intro").contains(menuPlatforms));
            assertTrue(dir + " welcome_intro must mention plat_other_title (" + otherPlayers + ")",
                    map.get("welcome_intro").contains(otherPlayers));
            assertTrue(dir + " src_no_video_hint must mention plat_other_title (" + otherPlayers + ")",
                    map.get("src_no_video_hint").contains(otherPlayers));
            assertTrue(dir + " plat_other_desc must mention src_online_first (" + onlineFirst + ")",
                    platOtherDesc.contains(onlineFirst));

            if ("values-zh-rTW".equals(dir)) {
                assertEquals("+ 選擇其他已安裝應用程式", map.get("plat_other_choose"));
                assertTrue("zh-TW src_pip_subs must use 子母畫面", map.get("src_pip_subs").contains("子母畫面"));
                assertFalse("zh-TW src_pip_subs must not use 畫中畫", map.get("src_pip_subs").contains("畫中畫"));
                assertTrue("zh-TW adb_nocomp_desc_mobile must say 此裝置",
                        map.get("adb_nocomp_desc_mobile").contains("此裝置"));
                assertTrue("zh-TW adb_nocomp_desc_mobile must say 略過電池最佳化",
                        map.get("adb_nocomp_desc_mobile").contains("略過電池最佳化"));
                assertFalse("zh-TW adb_nocomp_desc_mobile must not say 電視",
                        map.get("adb_nocomp_desc_mobile").contains("電視"));
                assertTrue("zh-TW welcome_intro must mention 其他播放器",
                        map.get("welcome_intro").contains("其他播放器"));
                assertTrue("zh-TW welcome_intro must mention 大小、位置、顏色和時間",
                        map.get("welcome_intro").contains("大小、位置、顏色和時間"));
                assertTrue("zh-TW welcome_last_step must mention 其他播放器",
                        map.get("welcome_last_step").contains("其他播放器"));
                for (String k : requiredKeys) {
                    String v = map.get(k);
                    assertFalse("zh-TW " + k + " must not use 您", v.contains("您"));
                    assertFalse("zh-TW " + k + " must not use App", v.contains("App"));
                }
            }
        }
    }

    @Test
    public void permissionPageRowStatesAcrossMissingOnlyBatteryAndAllDone() {
        // 1. Missing required permissions (TV)
        MainActivity.PermPageStates tvMissing = MainActivity.computePermissionPageStates(
                true, true, false, true, false, "已設定", "允許", "推薦");
        assertFalse(tvMissing.allRequiredGranted);
        assertFalse(tvMissing.allDone);
        assertTrue(tvMissing.directEnabled);
        assertTrue(tvMissing.pairEnabled);
        assertTrue(tvMissing.batteryEnabled);
        assertEquals("推薦", tvMissing.direct.label);
        assertTrue(tvMissing.direct.showChevron);
        assertEquals("perm_direct", tvMissing.defaultFocusTag);

        // 2. Only missing battery (TV): Direct & Pair are greyed out & unfocusable, Battery stays active
        MainActivity.PermPageStates tvOnlyBat = MainActivity.computePermissionPageStates(
                true, true, true, true, false, "已設定", "允許", "推薦");
        assertTrue(tvOnlyBat.allRequiredGranted);
        assertFalse(tvOnlyBat.allDone);
        assertFalse("Direct row must be disabled once 3 required permissions are granted", tvOnlyBat.directEnabled);
        assertFalse("Pair row must be disabled once 3 required permissions are granted", tvOnlyBat.pairEnabled);
        assertEquals("", tvOnlyBat.direct.label);
        assertFalse(tvOnlyBat.direct.green);
        assertFalse(tvOnlyBat.direct.showChevron);
        assertEquals("", tvOnlyBat.pair.label);
        assertFalse(tvOnlyBat.pair.green);
        assertFalse(tvOnlyBat.pair.showChevron);
        assertTrue("Battery row must remain enabled when not exempt", tvOnlyBat.batteryEnabled);
        assertEquals("允許", tvOnlyBat.battery.label);
        assertEquals("perm_battery", tvOnlyBat.defaultFocusTag);

        // 3. All done (TV): Direct, Pair, Battery all disabled & green "已設定"; focus on Back
        MainActivity.PermPageStates tvAllDone = MainActivity.computePermissionPageStates(
                true, true, true, true, true, "已設定", "允許", "推薦");
        assertTrue(tvAllDone.allDone);
        assertFalse(tvAllDone.directEnabled);
        assertFalse(tvAllDone.pairEnabled);
        assertFalse(tvAllDone.batteryEnabled);
        assertEquals("已設定", tvAllDone.battery.label);
        assertTrue(tvAllDone.battery.green);
        assertFalse(tvAllDone.battery.showChevron);
        assertEquals("perm_back", tvAllDone.defaultFocusTag);

        // 4. Mobile: partial permissions -> granted rows disabled, missing row gets focus
        MainActivity.PermPageStates mobPartial = MainActivity.computePermissionPageStates(
                false, true, false, false, false, "已設定", "允許", "推薦");
        assertFalse("Granted overlay row must be disabled", mobPartial.overlayEnabled);
        assertTrue(mobPartial.overlay.green);
        assertFalse(mobPartial.overlay.showChevron);
        assertTrue(mobPartial.notifEnabled);
        assertTrue(mobPartial.usageEnabled);
        assertTrue(mobPartial.directEnabled);
        assertTrue(mobPartial.pairEnabled);
        assertTrue(mobPartial.batteryEnabled);
        assertEquals("perm_notif", mobPartial.defaultFocusTag);

        // 5. Mobile: only missing battery -> 3 top rows + Direct + Pair all disabled, focus on Battery
        MainActivity.PermPageStates mobOnlyBat = MainActivity.computePermissionPageStates(
                false, true, true, true, false, "已設定", "允許", "推薦");
        assertFalse(mobOnlyBat.overlayEnabled);
        assertFalse(mobOnlyBat.notifEnabled);
        assertFalse(mobOnlyBat.usageEnabled);
        assertFalse(mobOnlyBat.directEnabled);
        assertFalse(mobOnlyBat.pairEnabled);
        assertTrue(mobOnlyBat.batteryEnabled);
        assertEquals("perm_battery", mobOnlyBat.defaultFocusTag);

        // 6. Mobile: all done -> all 6 rows disabled, focus on Back
        MainActivity.PermPageStates mobAllDone = MainActivity.computePermissionPageStates(
                false, true, true, true, true, "已設定", "允許", "推薦");
        assertFalse(mobAllDone.overlayEnabled);
        assertFalse(mobAllDone.notifEnabled);
        assertFalse(mobAllDone.usageEnabled);
        assertFalse(mobAllDone.directEnabled);
        assertFalse(mobAllDone.pairEnabled);
        assertFalse(mobAllDone.batteryEnabled);
        assertEquals("perm_back", mobAllDone.defaultFocusTag);
    }

    @Test
    public void batteryRowClickRoutesByDeviceTypeSdkAndPairingState() {
        // Phone & tablet -> system battery optimization dialog
        assertEquals(MainActivity.BatteryClickAction.OPEN_SYSTEM_SETTINGS,
                MainActivity.resolveBatteryClickAction(false, false, 34, false));
        assertEquals(MainActivity.BatteryClickAction.OPEN_SYSTEM_SETTINGS,
                MainActivity.resolveBatteryClickAction(false, false, 28, true));

        // Fire TV (any SDK) -> direct ADB flow
        assertEquals(MainActivity.BatteryClickAction.RUN_DIRECT_ADB,
                MainActivity.resolveBatteryClickAction(true, true, 30, false));
        assertEquals(MainActivity.BatteryClickAction.RUN_DIRECT_ADB,
                MainActivity.resolveBatteryClickAction(true, true, 33, true));

        // Android 10 or below TV -> direct ADB flow
        assertEquals(MainActivity.BatteryClickAction.RUN_DIRECT_ADB,
                MainActivity.resolveBatteryClickAction(true, false, 29, false));
        assertEquals(MainActivity.BatteryClickAction.RUN_DIRECT_ADB,
                MainActivity.resolveBatteryClickAction(true, false, 28, false));

        // Android 11+ non-Fire TV, already paired -> run paired ADB (expand pair card on failure)
        assertEquals(MainActivity.BatteryClickAction.RUN_PAIRED_ADB_OR_EXPAND_PAIR_CARD,
                MainActivity.resolveBatteryClickAction(true, false, 30, true));
        assertEquals(MainActivity.BatteryClickAction.RUN_PAIRED_ADB_OR_EXPAND_PAIR_CARD,
                MainActivity.resolveBatteryClickAction(true, false, 34, true));

        // Android 11+ non-Fire TV, not paired -> expand pair card below battery row
        assertEquals(MainActivity.BatteryClickAction.EXPAND_PAIR_CARD_BELOW_BATTERY,
                MainActivity.resolveBatteryClickAction(true, false, 30, false));
        assertEquals(MainActivity.BatteryClickAction.EXPAND_PAIR_CARD_BELOW_BATTERY,
                MainActivity.resolveBatteryClickAction(true, false, 34, false));
    }

    @Test
    public void tvBackUpFocusTargetTracksSelectedPlatformAndAiAndHandlesRemovedItem() {
        java.util.List<String> platforms = java.util.Arrays.asList("emby", "jellyfin", "kodi", "plex", "silo", "stremio", "other");
        assertEquals("silo", MainActivity.resolveTvBackUpTargetId("silo", platforms));
        assertEquals("other", MainActivity.resolveTvBackUpTargetId("other", platforms));
        // If a previously selected item is no longer present, falls back to first live item
        assertEquals("emby", MainActivity.resolveTvBackUpTargetId("removed_plat", platforms));

        java.util.List<String> ais = java.util.Arrays.asList("gemini", "claude", "deepseek", "openai");
        assertEquals("deepseek", MainActivity.resolveTvBackUpTargetId("deepseek", ais));
        assertEquals("gemini", MainActivity.resolveTvBackUpTargetId("github", ais));
        assertNull(MainActivity.resolveTvBackUpTargetId("gemini", java.util.Collections.emptyList()));
    }

    private static File locateResDir() {
        File direct = new File("src/main/res");
        if (direct.isDirectory()) return direct;
        File fromRoot = new File("app/src/main/res");
        if (fromRoot.isDirectory()) return fromRoot;
        throw new IllegalStateException("Cannot locate app/src/main/res from " + new File(".").getAbsolutePath());
    }

    private static Map<String, String> parseStrings(File xml) throws Exception {
        Document doc = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(xml);
        NodeList nodes = doc.getElementsByTagName("string");
        Map<String, String> out = new HashMap<>();
        for (int i = 0; i < nodes.getLength(); i++) {
            Element el = (Element) nodes.item(i);
            out.put(el.getAttribute("name"), unescapeAndroidString(el.getTextContent()));
        }
        return out;
    }

    /**
     * Unescapes Android string resource backslash escapes (newline, tab, quotes,
     * backslash, at-sign, question mark, and 4-hex-digit Unicode escapes).
     * XML entities such as &amp; and &lt; are already decoded by the DOM parser.
     */
    private static String unescapeAndroidString(String raw) {
        if (raw == null || raw.indexOf('\\') < 0) return raw;
        StringBuilder sb = new StringBuilder(raw.length());
        for (int i = 0; i < raw.length(); i++) {
            char c = raw.charAt(i);
            if (c == '\\' && i + 1 < raw.length()) {
                char next = raw.charAt(i + 1);
                if (next == 'n') { sb.append('\n'); i++; }
                else if (next == 't') { sb.append('\t'); i++; }
                else if (next == 'r') { sb.append('\r'); i++; }
                else if (next == '\'') { sb.append('\''); i++; }
                else if (next == '"') { sb.append('"'); i++; }
                else if (next == '\\') { sb.append('\\'); i++; }
                else if (next == '@') { sb.append('@'); i++; }
                else if (next == '?') { sb.append('?'); i++; }
                else if (next == 'u' && i + 5 < raw.length()) {
                    String hex = raw.substring(i + 2, i + 6);
                    boolean validHex = true;
                    for (int h = 0; h < 4; h++) {
                        if (Character.digit(hex.charAt(h), 16) < 0) {
                            validHex = false;
                            break;
                        }
                    }
                    if (validHex) {
                        sb.append((char) Integer.parseInt(hex, 16));
                        i += 5;
                    } else {
                        sb.append(c);
                    }
                } else {
                    sb.append(c);
                }
            } else {
                sb.append(c);
            }
        }
        return sb.toString();
    }
}
