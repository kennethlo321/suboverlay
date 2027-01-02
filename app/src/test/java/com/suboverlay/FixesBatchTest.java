package com.suboverlay;

import android.content.SharedPreferences;
import java.lang.reflect.Proxy;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.Test;
import static org.junit.Assert.*;

/**
 * Unit tests for SubOverlay 1.1 batch fixes (pure JVM, zero Android framework MeasureSpec mocks required):
 * - FlowWrapLayout pure dimension resolution & color dot wrapping
 * - Platforms supported apps plain-text formatting (middle dot stays at line end)
 * - AI provider no default Gemini + legacy migration + auto-select
 * - Nuvio hybrid Emby/Jellyfin + Other Players support
 * - Jellyfin TV STATE_NONE server clock + metadata-less device matching + HTTP Date skew correction
 * - LocalVideo duration-optional single match + mpv numeric MediaStore _ID fallback
 */
public class FixesBatchTest {

    // -------------------------------------------------------------------------
    // A & 2. FlowWrapLayout pure Java fixed-size child measurement & wrapping
    // -------------------------------------------------------------------------

    @Test public void flowWrapLayout_fixedDotParamsProduceExactPositiveSpecs() {
        int[] dotW = FlowWrapLayout.resolveChildDimension(FlowWrapLayout.MODE_AT_MOST, 360, 24);
        int[] dotH = FlowWrapLayout.resolveChildDimension(FlowWrapLayout.MODE_UNSPECIFIED, 0, 24);

        assertEquals(FlowWrapLayout.MODE_EXACTLY, dotW[0]);
        assertEquals(24, dotW[1]);
        assertEquals(FlowWrapLayout.MODE_EXACTLY, dotH[0]);
        assertEquals(24, dotH[1]);
        assertTrue(dotW[1] > 0);
        assertTrue(dotH[1] > 0);

        // WRAP_CONTENT children inside AT_MOST parent stay AT_MOST (not collapsed to 0)
        int[] wrapW = FlowWrapLayout.resolveChildDimension(FlowWrapLayout.MODE_AT_MOST, 360, FlowWrapLayout.LP_WRAP_CONTENT);
        assertEquals(FlowWrapLayout.MODE_AT_MOST, wrapW[0]);
        assertEquals(360, wrapW[1]);
    }

    @Test public void flowWrapLayout_twelveDotsWrapToTwoRowsOnPhoneAndOneRowOnTv() {
        int[] phoneDots = new int[12];
        Arrays.fill(phoneDots, 24);
        int[] phoneMeasured = FlowWrapLayout.measureFlowSize(phoneDots, phoneDots, 260, 6, 6);
        assertEquals("12 dots (24dp + 6dp gap) should wrap onto 2 rows on narrow phone", 2, phoneMeasured[2]);
        assertTrue("Flow width must be positive", phoneMeasured[0] > 0);
        assertEquals("2 rows of 24px + 6px vGap = 54px", 54, phoneMeasured[1]);

        int[] tvDots = new int[12];
        Arrays.fill(tvDots, 26);
        int[] tvMeasured = FlowWrapLayout.measureFlowSize(tvDots, tvDots, 420, 7, 7);
        assertEquals("12 dots should stay on 1 row on TV", 1, tvMeasured[2]);
        assertEquals(26, tvMeasured[1]);

        // Narrow phone stacks title above dots; TV keeps title on left with positive width
        assertTrue(GlassUi.isNarrowScreen(411));
        assertFalse(GlassUi.isNarrowScreen(960));
        int tvTitleWidth = 760 - tvMeasured[0] - 12;
        assertTrue("TV title must retain positive width beside 12 dots", tvTitleWidth > 100);
    }

    // -------------------------------------------------------------------------
    // B & 3b. Platforms supported apps plain-text formatting (dot stays at line end)
    // -------------------------------------------------------------------------

    @Test public void supportedAppsText_keepsMiddleDotAtLineEndAndNeverSplitsNames() {
        String text = MainActivity.formatSupportedAppsText(new String[] {"Emby TV", "Zerk-Play", "Nuvio"});
        assertEquals("Emby\u00A0TV\u00A0· Zerk\u2011Play\u00A0· Nuvio", text);
        assertFalse("Must not break inside 'Emby TV'", text.contains("Emby TV"));
        assertFalse("Must not break inside 'Zerk-Play'", text.contains("Zerk-Play"));
        assertFalse("Must not have a breakable space before middle dot", text.contains(" ·"));
    }

    // -------------------------------------------------------------------------
    // C. AI API must NOT default to Gemini
    // -------------------------------------------------------------------------

    @Test public void aiConfig_freshPrefsHasNoActiveProviderAndPureAZOrder() {
        SharedPreferences prefs = fakePrefs();
        assertNull("Fresh install must have no active AI provider", AiConfig.active(prefs));
        assertNull(AiConfig.byId(null));
        assertNull(AiConfig.byId(""));
        assertNull(AiConfig.byId("nonexistent"));

        AiConfig.Provider[] ordered = AiConfig.orderedProviders(prefs);
        assertEquals(AiConfig.PROVIDERS.length, ordered.length);
        assertEquals("cerebras", ordered[0].id);
        assertEquals("zhipu", ordered[ordered.length - 1].id);
    }

    @Test public void aiConfig_savingFirstApiKeyAutoSelectsProvider() {
        SharedPreferences prefs = fakePrefs();
        assertNull(AiConfig.active(prefs));

        AiConfig.setApiKey(prefs, "openai", "sk-test-1234567890");
        AiConfig.Provider active = AiConfig.active(prefs);
        assertNotNull(active);
        assertEquals("openai", active.id);
        assertEquals("openai", AiConfig.orderedProviders(prefs)[0].id);
    }

    @Test public void aiConfig_legacyUpgradeKeepsGeminiWhenKeyExists() {
        SharedPreferences prefs = fakePrefs();
        prefs.edit().putString("key", "AIzaLegacyGeminiKey123").apply();

        AiConfig.Provider active = AiConfig.active(prefs);
        assertNotNull("Legacy Gemini key should keep Gemini active on upgrade", active);
        assertEquals("gemini", active.id);
        assertEquals("AIzaLegacyGeminiKey123", AiConfig.apiKey(prefs, "gemini"));
    }

    @Test public void aiConfig_keepsExplicitSavedSelection() {
        SharedPreferences prefs = fakePrefs();
        AiConfig.setApiKey(prefs, "claude", "sk-first-key");
        AiConfig.setActive(prefs, "claude");
        AiConfig.setApiKey(prefs, "openai", "sk-second-key");

        AiConfig.Provider active = AiConfig.active(prefs);
        assertNotNull(active);
        assertEquals("Saving a second key must not override existing active provider", "claude", active.id);
    }

    // -------------------------------------------------------------------------
    // D. Nuvio in Emby & Jellyfin + hybrid addon support + Other Players toggle
    // -------------------------------------------------------------------------

    @Test public void nuvio_presentInEmbyJellyfinAndHybridMapping() {
        assertTrue(Arrays.asList(PlatformConfig.byId("emby").supportedApps).contains("Nuvio"));
        assertTrue(Arrays.asList(PlatformConfig.byId("jellyfin").supportedApps).contains("Nuvio"));

        assertArrayEquals(new String[] {"jellyfin", "emby"}, MediaClient.platformsForPackage("com.nuvio.app"));
        assertArrayEquals(new String[] {"jellyfin", "emby"}, MediaClient.platformsForPackage("com.nuvio"));
        assertArrayEquals(new String[] {"jellyfin", "emby"}, MediaClient.platformsForPackage("com.nuvio.tv"));

        assertTrue(MediaClient.isHybridAddonPlayer("com.nuvio.app"));
        assertTrue(MediaClient.isHybridAddonPlayer("com.nuvio"));
        assertFalse(MediaClient.isHybridAddonPlayer("org.jellyfin.androidtv"));

        boolean hasNuvioPreset = false;
        for (OtherPlayersConfig.Preset p : OtherPlayersConfig.PRESETS) {
            if ("nuvio".equals(p.id)) { hasNuvioPreset = true; break; }
        }
        assertTrue("Nuvio toggle must remain in Other Players", hasNuvioPreset);
    }

    // -------------------------------------------------------------------------
    // E & 1. Jellyfin TV STATE_NONE + metadata=null device session & server clock
    // -------------------------------------------------------------------------

    @Test public void deviceSession_matchesExactDeviceAndRejectsOtherDevicesOrAmbiguous() throws Exception {
        long checkInMs = MediaClient.parseIsoUtcMs("2026-12-29T12:00:00.000Z");
        long httpDateMs = checkInMs + 2000L;

        // Session 1: another device on the same account (must NOT match!)
        JSONObject otherDev = new JSONObject()
                .put("UserId", "u1")
                .put("Client", "Jellyfin for Android TV")
                .put("DeviceName", "LivingRoomShield")
                .put("LastPlaybackCheckIn", "2026-12-29T12:00:00.000Z")
                .put("NowPlayingItem", new JSONObject().put("Id", "item-other").put("Name", "Other Movie").put("MediaType", "Video").put("RunTimeTicks", 50_000_000_000L))
                .put("PlayState", new JSONObject().put("PositionTicks", 100_000_000L).put("IsPaused", false));

        // Session 2: this exact device (Build.MODEL = sdk_gphone64_x86_64)
        JSONObject thisDev = new JSONObject()
                .put("UserId", "u1")
                .put("Client", "Jellyfin for Android TV")
                .put("DeviceName", "sdk_gphone64_x86_64")
                .put("LastPlaybackCheckIn", "2026-12-29T12:00:00.000Z")
                .put("NowPlayingItem", new JSONObject().put("Id", "item-earthfall").put("Name", "Earthfall").put("MediaType", "Video").put("RunTimeTicks", 54_000_000_000L))
                .put("PlayState", new JSONObject().put("PositionTicks", 300_000_000L).put("IsPaused", false));

        JSONArray arr = new JSONArray().put(otherDev).put(thisDev);
        MediaClient.SessionState st = MediaClient.parseDeviceSession(arr, "u1", "org.jellyfin.androidtv", "sdk_gphone64_x86_64", "My TV", httpDateMs);
        assertTrue(st.active);
        assertFalse(st.ambiguous);
        assertFalse(st.paused);
        assertEquals("item-earthfall", st.playing.itemId);
        assertEquals("Earthfall", st.title);
        assertEquals(32_500L, st.positionMs); // 30s + 2s elapsed + 500ms HTTP Date midpoint

        // Only another device playing -> must NOT match!
        MediaClient.SessionState otherOnly = MediaClient.parseDeviceSession(
                new JSONArray().put(otherDev), "u1", "org.jellyfin.androidtv", "sdk_gphone64_x86_64", "My TV", httpDateMs);
        assertFalse(otherOnly.active);
        assertFalse(otherOnly.ambiguous);

        // Two matching sessions on the same device -> ambiguous, must NOT display subtitles!
        JSONArray dup = new JSONArray().put(thisDev).put(thisDev);
        MediaClient.SessionState ambig = MediaClient.parseDeviceSession(dup, "u1", "org.jellyfin.androidtv", "sdk_gphone64_x86_64", "My TV", httpDateMs);
        assertFalse(ambig.active);
        assertTrue(ambig.ambiguous);

        // Wrong client name (e.g. Jellyfin Web on same DeviceName) -> must NOT match Jellyfin Android TV
        assertFalse(MediaClient.matchesDeviceSession("org.jellyfin.androidtv", "Jellyfin Web", "sdk_gphone64_x86_64", "sdk_gphone64_x86_64", ""));
        // Matching global device_name also works
        assertTrue(MediaClient.matchesDeviceSession("org.jellyfin.androidtv", "Jellyfin for Android TV", "Bedroom TV", "SHIELD Android TV", "Bedroom TV"));
    }

    @Test public void serverClock_parsesIsoUtcTimestamps() {
        long t1 = MediaClient.parseIsoUtcMs("2026-12-29T12:00:00Z");
        long t2 = MediaClient.parseIsoUtcMs("2026-12-29T12:00:02.5000000Z");
        assertTrue(t1 > 0);
        assertEquals(2500L, t2 - t1);
        assertEquals(0L, MediaClient.parseIsoUtcMs(""));
        assertEquals(0L, MediaClient.parseIsoUtcMs(null));
    }

    @Test public void serverClock_computesPositionUsingHttpDateSkewCorrection() {
        long checkInMs = MediaClient.parseIsoUtcMs("2026-12-29T12:00:00.000Z");
        long httpDateMs = checkInMs + 3200L;
        long posTicks = 600_000_000L; // 60,000 ms

        // Includes +500ms HTTP Date midpoint compensation (3200 + 500 = 3700ms)
        long playingPos = MediaClient.computeServerPositionMs(posTicks, false, "2026-12-29T12:00:00.000Z", httpDateMs);
        assertEquals(63_700L, playingPos);

        long pausedPos = MediaClient.computeServerPositionMs(posTicks, true, "2026-12-29T12:00:00.000Z", httpDateMs);
        assertEquals(60_000L, pausedPos);

        long noDatePos = MediaClient.computeServerPositionMs(posTicks, false, "2026-12-29T12:00:00.000Z", 0L);
        assertEquals(60_000L, noDatePos);
    }


    @Test public void serverClock_constantBiasConvergesWithin300msSmoothly() {
        for (long initialBias : new long[] {900L, -900L}) {
            ServerClock clk = new ServerClock();
            long rt = 10_000L;
            assertTrue(clk.onPoll(10_000L, false, rt));
            long prevPos = clk.positionMs(rt);
            long truePos = 10_000L + initialBias;

            for (int step = 0; step < 12; step++) {
                long dt = clk.nextPollDelayMs(rt);
                for (long sub = 200L; sub <= dt; sub += 200L) {
                    long p = clk.positionMs(rt + sub);
                    assertTrue("Position must never jump backwards (bias=" + initialBias + ")", p >= prevPos);
                    prevPos = p;
                }
                rt += dt;
                truePos += dt;
                boolean snapped = clk.onPoll(truePos, false, rt);
                assertFalse("Sub-1.5s constant bias must converge smoothly without snapping", snapped);
            }
            long finalErr = Math.abs(truePos - clk.positionMs(rt));
            assertTrue("Constant bias " + initialBias + "ms should converge within 300ms, got " + finalErr + "ms",
                    finalErr <= 300L);
        }
    }

    @Test public void serverClock_randomOneSecondJitterNeverJumpsBackwardsOrDriftsSpeed() {
        ServerClock clk = new ServerClock();
        java.util.Random rng = new java.util.Random(42L);
        long rt = 1_000L;
        long truePos = 60_000L;
        assertTrue(clk.onPoll(truePos, false, rt));
        long prevPos = clk.positionMs(rt);

        for (int i = 0; i < 20; i++) {
            long dt = clk.nextPollDelayMs(rt);
            for (long sub = 250L; sub <= dt; sub += 250L) {
                long p = clk.positionMs(rt + sub);
                assertTrue("Random 1s jitter must never move subtitles backwards", p >= prevPos);
                prevPos = p;
            }
            rt += dt;
            truePos += dt;
            long jitter = rng.nextInt(1000) - 500;
            boolean snapped = clk.onPoll(truePos + jitter, false, rt);
            assertFalse("1s jitter must not trigger a snap", snapped);
            assertEquals("Normal 1x playback with 1s jitter must stay locked at 1.0x", 1.0f, clk.speed(), 0.001f);
        }
        assertTrue("Position should stay close to true position despite jitter",
                Math.abs(truePos - clk.positionMs(rt)) <= 600L);
    }

    @Test public void serverClock_seekSnapsImmediatelyClearsHistoryAndFastPolls10s() {
        ServerClock clk = new ServerClock();
        long rt = 0L;
        assertTrue(clk.onPoll(10_000L, false, rt));
        assertEquals(ServerClock.FAST_POLL_MS, clk.nextPollDelayMs(rt));
        assertEquals(ServerClock.FAST_POLL_MS, clk.nextPollDelayMs(rt + 8_000L));
        assertEquals(ServerClock.NORMAL_POLL_MS, clk.nextPollDelayMs(rt + 10_000L));

        rt = 15_000L;
        clk.onPoll(25_600L, false, rt);
        assertEquals(ServerClock.NORMAL_POLL_MS, clk.nextPollDelayMs(rt));

        rt = 20_000L;
        assertTrue(clk.onPoll(90_000L, false, rt));
        assertEquals(90_000L, clk.positionMs(rt));
        assertEquals(0L, clk.medianDrift());
        assertEquals(ServerClock.FAST_POLL_MS, clk.nextPollDelayMs(rt));
        assertEquals(ServerClock.NORMAL_POLL_MS, clk.nextPollDelayMs(rt + ServerClock.FAST_WINDOW_MS));

        rt = 22_000L;
        assertTrue(clk.onPoll(60_000L, false, rt));
        assertEquals(60_000L, clk.positionMs(rt));
    }

    @Test public void serverClock_halfSpeedPlaybackEstimatesSpeedAndDoesNotRunAhead() {
        ServerClock clk = new ServerClock();
        long rt = 0L;
        long truePos = 10_000L;
        assertTrue(clk.onPoll(truePos, false, rt));

        int snapsAfterLock = 0;
        for (int i = 0; i < 16; i++) {
            long dt = clk.nextPollDelayMs(rt);
            rt += dt;
            truePos += dt / 2L;
            boolean snapped = clk.onPoll(truePos, false, rt);
            if (i >= 3 && snapped) snapsAfterLock++;
        }
        assertEquals("Half-speed playback should not keep snapping after speed locks in", 0, snapsAfterLock);
        assertEquals("Estimated speed should converge to ~0.5x", 0.5f, clk.speed(), 0.08f);
        long err = Math.abs(truePos - clk.positionMs(rt));
        assertTrue("Half-speed extrapolation error should stay within 300ms, got " + err + "ms", err <= 300L);
    }

    @Test public void serverClock_pauseResumeClearsHistoryAndStacksManualShift() {
        ServerClock clk = new ServerClock();
        long rt = 1_000L;
        clk.onPoll(30_000L, false, rt);
        rt += 2_000L;
        clk.onPoll(32_500L, false, rt);

        rt += 2_000L;
        assertTrue(clk.onPoll(34_200L, true, rt));
        assertTrue(clk.isPaused());
        assertEquals(0L, clk.medianDrift());
        assertEquals(34_200L, clk.positionMs(rt + 10_000L));

        rt += 10_000L;
        assertTrue(clk.onPoll(34_200L, false, rt));
        assertFalse(clk.isPaused());
        assertEquals(ServerClock.FAST_POLL_MS, clk.nextPollDelayMs(rt));

        int manualShiftMs = -500;
        long effectiveCueTime = clk.positionMs(rt + 1_000L) - manualShiftMs;
        assertEquals(35_700L, effectiveCueTime);
    }

    // -------------------------------------------------------------------------
    // 4. LocalVideo: missing duration (Next Player / Just Player) + mpv MediaStore _ID
    // -------------------------------------------------------------------------

    @Test public void localVideo_noDurationAcceptsUniqueNameAndRejectsDuplicates() {
        LocalVideo.VideoCandidate c1 = new LocalVideo.VideoCandidate(101L, "Movie.mkv", "Movie", 5400_000L, 1000L, 1L, "/a/Movie.mkv", null, LocalVideo.Source.MEDIASTORE);
        LocalVideo.VideoCandidate c2 = new LocalVideo.VideoCandidate(102L, "Movie.mkv", "Movie", 5400_000L, 2000L, 1L, "/b/Movie.mkv", null, LocalVideo.Source.MEDIASTORE);

        // Next Player / Just Player report duration = 0 -> unique name match succeeds
        LocalVideo.CandidateMatch single = LocalVideo.selectCandidate(Arrays.asList(c1), "Movie.mkv", 0L);
        assertNotNull(single.match);
        assertEquals(LocalVideo.MissReason.NONE, single.missReason);

        // Multiple files with same name and no duration -> AMBIGUOUS (must NOT pick randomly)
        LocalVideo.CandidateMatch dup = LocalVideo.selectCandidate(Arrays.asList(c1, c2), "Movie.mkv", 0L);
        assertNull(dup.match);
        assertEquals(LocalVideo.MissReason.AMBIGUOUS, dup.missReason);
    }

    @Test public void localVideo_mpvNumericMediaStoreIdRequiresDurationMatch() {
        LocalVideo.VideoCandidate c1 = new LocalVideo.VideoCandidate(1000000020L, "Sample.mkv", "Sample", 3600_000L, 1000L, 1L, "/a/Sample.mkv", null, LocalVideo.Source.MEDIASTORE);
        List<LocalVideo.VideoCandidate> list = Arrays.asList(c1);

        // Exact _ID + matching duration (within 3s) -> found
        LocalVideo.CandidateMatch ok = LocalVideo.selectByMediaStoreId(list, "1000000020", 3601_500L);
        assertNotNull(ok.match);
        assertEquals("Sample.mkv", ok.match.displayName);

        // Exact _ID but duration missing (0) -> rejected
        LocalVideo.CandidateMatch noDur = LocalVideo.selectByMediaStoreId(list, "1000000020", 0L);
        assertNull(noDur.match);

        // Exact _ID but duration mismatch (>3s) -> rejected
        LocalVideo.CandidateMatch badDur = LocalVideo.selectByMediaStoreId(list, "1000000020", 3500_000L);
        assertNull(badDur.match);
        assertEquals(LocalVideo.MissReason.DURATION_MISMATCH, badDur.missReason);

        // Non-numeric title -> ignored
        assertEquals(-1L, LocalVideo.parseNumericMediaStoreId("Sample.mkv"));
        assertEquals(1000000020L, LocalVideo.parseNumericMediaStoreId("1000000020"));
    }

    // -------------------------------------------------------------------------
    // 5. Fire TV direct ADB sidecar detection + 20-language string verification
    // -------------------------------------------------------------------------

    @Test public void fireTvSidecar_usesDirectAdbForFireTvFeatureOrAmazonSettings() {
        assertTrue(MainActivity.shouldUseDirectAdbForSidecar(true, "com.android.settings", "com.android.settings"));
        assertTrue(MainActivity.shouldUseDirectAdbForSidecar(false, "com.amazon.tv.settings.v2", null));
        assertTrue(MainActivity.shouldUseDirectAdbForSidecar(false, null, "com.amazon.tv.settings.v2"));
        assertTrue(MainActivity.shouldUseDirectAdbForSidecar(false, "COM.AMAZON.SETTINGS", null));
        assertFalse(MainActivity.shouldUseDirectAdbForSidecar(false, "com.android.settings", "com.android.settings"));
        assertFalse(MainActivity.shouldUseDirectAdbForSidecar(false, "com.android.tv.settings", "com.android.tv.settings"));
        assertFalse(MainActivity.shouldUseDirectAdbForSidecar(false, null, null));
    }

    @Test public void fireTvBatchStrings_presentInAll20LanguagesAndFollowZhTerminology() throws Exception {
        java.io.File resDir = new java.io.File("src/main/res");
        if (!resDir.isDirectory()) resDir = new java.io.File("app/src/main/res");
        assertTrue("Expected res directory at " + resDir.getAbsolutePath(), resDir.isDirectory());
        java.io.File[] dirs = resDir.listFiles(f -> f.isDirectory() && f.getName().startsWith("values") && new java.io.File(f, "strings.xml").isFile());
        assertNotNull(dirs);
        assertEquals("Expected 20 language resource folders", 20, dirs.length);

        String[] requiredKeys = {
                "src_online_keys",
                "src_online_keys_desc",
                "src_subdl_hint",
                "src_subsource_hint",
                "src_clear_key",
                "src_cache_cleared"
        };
        java.io.File textDir = new java.io.File(resDir.getParentFile(), "assets/text");
        assertTrue("Expected assets/text dir", textDir.isDirectory());
        for (java.io.File dir : dirs) {
            String xml = new String(java.nio.file.Files.readAllBytes(new java.io.File(dir, "strings.xml").toPath()), java.nio.charset.StandardCharsets.UTF_8);
            for (String k : requiredKeys) {
                assertTrue(dir.getName() + " missing " + k, xml.contains("name=\"" + k + "\""));
            }
            org.json.JSONObject longJson = new org.json.JSONObject(new String(
                    java.nio.file.Files.readAllBytes(new java.io.File(textDir, valuesDirToLang(dir.getName()) + ".json").toPath()),
                    java.nio.charset.StandardCharsets.UTF_8));
            String adbPrivacy = longJson.optString("local_sub_sidecar_privacy_adb", "");
            assertFalse(dir.getName() + " missing local_sub_sidecar_privacy_adb in JSON", adbPrivacy.trim().isEmpty());
            if ("values-zh-rTW".equals(dir.getName())) {
                assertTrue(xml.contains("<string name=\"src_online_keys_desc\">不用填也可以搜尋字幕。填入免費的 API KEY，可多搜尋 SubDL 和 SubSource。</string>"));
                assertFalse("zh-TW must not mix '金鑰' in src_online_keys_desc", xml.contains("免金鑰"));
                assertFalse("zh-TW must not use '您'", xml.contains("您") || adbPrivacy.contains("您"));
                assertFalse("zh-TW must not use 'App' in local_sub_sidecar_privacy_adb", adbPrivacy.contains("App"));
            }
            if ("values-zh-rCN".equals(dir.getName())) {
                assertFalse("zh-CN must not use 'App' in local_sub_sidecar_privacy_adb", adbPrivacy.contains("App"));
            }
            // ai_api_key: zh-TW and zh-CN must be exact "API KEY"; other languages accept case-insensitively (e.g. English "API Key")
            String aiKeyOpen = "<string name=\"ai_api_key\">";
            int aiKeyStart = xml.indexOf(aiKeyOpen);
            assertTrue(dir.getName() + " missing ai_api_key", aiKeyStart >= 0);
            int aiKeyEnd = xml.indexOf("</string>", aiKeyStart);
            assertTrue(dir.getName() + " malformed ai_api_key", aiKeyEnd > aiKeyStart);
            String aiApiKey = xml.substring(aiKeyStart + aiKeyOpen.length(), aiKeyEnd);
            if ("values-zh-rTW".equals(dir.getName()) || "values-zh-rCN".equals(dir.getName())) {
                assertEquals(dir.getName() + " ai_api_key must be 'API KEY'", "API KEY", aiApiKey);
            } else {
                assertTrue(dir.getName() + " ai_api_key must be 'API KEY' (case-insensitive), got: " + aiApiKey,
                        "API KEY".equalsIgnoreCase(aiApiKey));
            }
            assertFalse(dir.getName() + " must remove unused src_clear_api_key",
                    xml.contains("name=\"src_clear_api_key\""));
            assertTrue(dir.getName() + " missing about_open_browser",
                    xml.contains("name=\"about_open_browser\""));
        }
    }

    // -------------------------------------------------------------------------
    // 6. Outer ScrollView page navigation & D-pad top-snap calculation tests
    // -------------------------------------------------------------------------

    @Test public void pageScroll_resetsToZeroOnNewPageAndPreservesOnSamePageReload() {
        assertEquals(0, MainActivity.initialPageScrollY("SubOverlay", "AI API", 420));
        assertEquals(0, MainActivity.initialPageScrollY("SubOverlay", "About", 380));
        assertEquals(0, MainActivity.initialPageScrollY(null, "SubOverlay", 200));

        assertEquals(180, MainActivity.initialPageScrollY("AI API", "AI API", 180));
        assertEquals(0, MainActivity.initialPageScrollY("AI API", "AI API", -10));
    }

    @Test public void pageScroll_dpadFocusReturnsToTopWhenItemFitsInViewportAtZero() {
        int viewportH = 540;
        int deltaUp = MainActivity.computeFocusScrollDelta(240, viewportH, 120, 190, false);
        assertEquals(-240, deltaUp);
        assertEquals(0, 240 + deltaUp);

        int deltaDown = MainActivity.computeFocusScrollDelta(0, viewportH, 600, 670, false);
        assertEquals(130, deltaDown);

        assertEquals(0, MainActivity.computeFocusScrollDelta(240, viewportH, 580, 650, false));
    }

    @Test public void pageScroll_touchModeDoesNotForceScrollToTop() {
        int viewportH = 540;
        assertEquals(0, MainActivity.computeFocusScrollDelta(240, viewportH, 280, 350, true));
    }

    // -------------------------------------------------------------------------
    // 7. Phone single-column layout vs TV/tablet 2-column & Google TV sidecar prompt
    // -------------------------------------------------------------------------

    @Test public void phoneLayout_singleColumnOnlyOnNarrowNonTvAndUses16dpPadding() {
        // Portrait phones (<600dp, not TV) -> single-column + 16dp horizontal padding
        for (int w : new int[] {320, 360, 411, 599}) {
            assertTrue("Phone " + w + "dp must use single-column", MainActivity.useSingleColumnPhone(false, w));
            assertEquals("Phone " + w + "dp padding must be 16dp", 16, MainActivity.pageHorizontalPaddingDp(false, w));
        }
        // Landscape phone & tablets (>=600dp, not TV) -> keep 2-column + 56dp padding
        for (int w : new int[] {600, 720, 840, 960}) {
            assertFalse("Wide non-TV " + w + "dp must stay 2-column", MainActivity.useSingleColumnPhone(false, w));
            assertEquals(56, MainActivity.pageHorizontalPaddingDp(false, w));
        }
        // TV (even if a test device reports <600dp) -> NEVER switch to phone single-column
        for (int w : new int[] {411, 540, 960}) {
            assertFalse("TV " + w + "dp must never use phone single-column", MainActivity.useSingleColumnPhone(true, w));
            assertEquals(56, MainActivity.pageHorizontalPaddingDp(true, w));
        }
    }

    @Test public void phoneLayout_usableWidthAt320To411dpSupportsFullWidthRowsAt1_3xFont() {
        for (int screenW : new int[] {320, 360, 411}) {
            int pad = MainActivity.pageHorizontalPaddingDp(false, screenW);
            int contentW = screenW - pad * 2; // 288dp, 328dp, 379dp
            // Other Players row: 14dp*2 padding + 44dp switch + 10dp margin = 82dp overhead -> >= 206dp for text
            int otherTextW = contentW - (14 * 2 + 44 + 10);
            assertTrue("Other Players text width at " + screenW + "dp must exceed 200dp", otherTextW >= 200);
            // About top row: 18dp*2 card padding + 88dp icon + 14dp margin = 138dp -> >= 150dp for "SubOverlay 1.1"
            int aboutTitleW = contentW - (18 * 2 + 88 + 14);
            assertTrue("About title width at " + screenW + "dp must exceed 145dp", aboutTitleW >= 145);
            // About buttons: full-width inside card (contentW - 36dp >= 252dp), never clipped even at 1.3x font scale
            int aboutBtnW = contentW - 36;
            assertTrue("About full-width button at " + screenW + "dp must exceed 250dp", aboutBtnW >= 250);
            // Platform/AI list row: 14dp*2 padding + 34dp badge + 12dp margin + 16dp chevron = 90dp -> >= 198dp for name
            int listNameW = contentW - 90;
            assertTrue("List name width at " + screenW + "dp must exceed 195dp", listNameW >= 195);
        }
    }

    @Test public void pageScroll_restoresListScrollWhenReturningFromDetailPage() {
        // Fresh entry from Main -> platforms_list starts at 0
        assertEquals(0, MainActivity.initialPageScrollY("SubOverlay", "platforms_list", 320, 0));
        // Entering detail page from list -> starts at 0
        assertEquals(0, MainActivity.initialPageScrollY("platforms_list", "platform_detail_emby", 240, 0));
        // Returning from detail page to list -> restores saved list scrollY (240)
        assertEquals(240, MainActivity.initialPageScrollY("platform_detail_emby", "platforms_list", 110, 240));
        // Returning from AI detail page to AI list -> restores saved list scrollY (185)
        assertEquals(185, MainActivity.initialPageScrollY("ai_detail_gemini", "ai_api_list", 90, 185));
        // Reloading same detail page -> preserves current scrollY (150), ignoring savedTargetScrollY
        assertEquals(150, MainActivity.initialPageScrollY("ai_detail_gemini", "ai_detail_gemini", 150, 0));
    }

    @Test public void sidecarPrompt_googleTvRetriesFindAppAndOnlyFireTvOrMissingActivityUsesAdb() {
        // Granted -> ENABLE regardless of device
        assertEquals(MainActivity.SidecarReturnAction.ENABLE,
                MainActivity.resolveSidecarReturnAction(true, false, false));
        assertEquals(MainActivity.SidecarReturnAction.ENABLE,
                MainActivity.resolveSidecarReturnAction(true, true, false));

        // Google TV / standard Android returned without granting -> guide user to find SubOverlay & retry
        assertEquals(MainActivity.SidecarReturnAction.SHOW_FIND_APP_RETRY,
                MainActivity.resolveSidecarReturnAction(false, false, false));

        // Fire TV -> built-in ADB fallback
        assertEquals(MainActivity.SidecarReturnAction.SHOW_ADB_FALLBACK,
                MainActivity.resolveSidecarReturnAction(false, true, false));

        // Settings intent actually failed (ActivityNotFoundException) -> built-in ADB fallback
        assertEquals(MainActivity.SidecarReturnAction.SHOW_ADB_FALLBACK,
                MainActivity.resolveSidecarReturnAction(false, false, true));
    }

    @Test public void sidecarPrivacyKind_usesLegacyStorageDialogBelowApi30EvenOnFireTv() {
        assertEquals(PlatformsPage.SidecarPrivacyKind.LEGACY_STORAGE,
                PlatformsPage.resolveSidecarPrivacyKind(28, false));
        assertEquals(PlatformsPage.SidecarPrivacyKind.LEGACY_STORAGE,
                PlatformsPage.resolveSidecarPrivacyKind(29, false));
        assertEquals(PlatformsPage.SidecarPrivacyKind.LEGACY_STORAGE,
                PlatformsPage.resolveSidecarPrivacyKind(28, true));
        assertEquals(PlatformsPage.SidecarPrivacyKind.LEGACY_STORAGE,
                PlatformsPage.resolveSidecarPrivacyKind(29, true));

        assertEquals(PlatformsPage.SidecarPrivacyKind.ALL_FILES_ACCESS,
                PlatformsPage.resolveSidecarPrivacyKind(30, false));
        assertEquals(PlatformsPage.SidecarPrivacyKind.ALL_FILES_ACCESS,
                PlatformsPage.resolveSidecarPrivacyKind(34, false));
        assertEquals(PlatformsPage.SidecarPrivacyKind.ADB,
                PlatformsPage.resolveSidecarPrivacyKind(30, true));
        assertEquals(PlatformsPage.SidecarPrivacyKind.ADB,
                PlatformsPage.resolveSidecarPrivacyKind(34, true));
    }

    @Test public void stringsAudit_phoneAndGoogleTvStringsPresentInAll20Languages() throws Exception {
        java.io.File resDir = new java.io.File("src/main/res");
        if (!resDir.isDirectory()) resDir = new java.io.File("app/src/main/res");
        java.io.File[] dirs = resDir.listFiles(f -> f.isDirectory() && f.getName().startsWith("values")
                && new java.io.File(f, "strings.xml").isFile());
        assertNotNull(dirs);
        assertEquals("Expected all 20 language resource directories", 20, dirs.length);

        String[] xmlKeys = {
                "local_sub_find_app_msg",
                "local_sub_open_settings_again",
                "adb_status_port_closed_dialog",
                "adb_go_pair"
        };
        String[] jsonKeys = {
                "local_sub_sidecar_privacy",
                "local_sub_sidecar_privacy_storage"
        };
        java.io.File textDir = new java.io.File(resDir.getParentFile(), "assets/text");
        assertTrue("Expected assets/text dir", textDir.isDirectory());
        for (java.io.File dir : dirs) {
            String xml = new String(java.nio.file.Files.readAllBytes(new java.io.File(dir, "strings.xml").toPath()),
                    java.nio.charset.StandardCharsets.UTF_8);
            org.json.JSONObject longJson = new org.json.JSONObject(new String(
                    java.nio.file.Files.readAllBytes(new java.io.File(textDir, valuesDirToLang(dir.getName()) + ".json").toPath()),
                    java.nio.charset.StandardCharsets.UTF_8));
            for (String k : xmlKeys) {
                int idx = xml.indexOf("name=\"" + k + "\"");
                assertTrue(dir.getName() + " missing " + k, idx >= 0);
                String val = xml.substring(idx, xml.indexOf("</string>", idx));
                if ("local_sub_find_app_msg".equals(k)) {
                    assertTrue(dir.getName() + " " + k + " must mention SubOverlay", val.contains("SubOverlay"));
                }
                if ("adb_status_port_closed_dialog".equals(k)) {
                    assertFalse(dir.getName() + " dialog message must not say 'below'", val.toLowerCase().contains("below"));
                    assertFalse(dir.getName() + " dialog message must not say '下方'", val.contains("下方"));
                }
                if ("values-zh-rTW".equals(dir.getName())) {
                    assertFalse("zh-TW " + k + " must not use 'App'", val.contains("App"));
                }
            }
            for (String k : jsonKeys) {
                String val = longJson.optString(k, "");
                assertFalse(dir.getName() + " missing " + k + " in JSON", val.trim().isEmpty());
                assertTrue(dir.getName() + " " + k + " must mention SubOverlay", val.contains("SubOverlay"));
                if ("local_sub_sidecar_privacy_storage".equals(k)) {
                    assertFalse(dir.getName() + " API<30 storage prompt must not mention All files access",
                            val.toLowerCase().contains("all files access"));
                    assertFalse(dir.getName() + " API<30 storage prompt must not mention 所有檔案存取權",
                            val.contains("所有檔案存取權"));
                }
                if ("values-zh-rTW".equals(dir.getName())) {
                    assertFalse("zh-TW " + k + " must not use '您'", val.contains("您"));
                    assertFalse("zh-TW " + k + " must not use 'App'", val.contains("App"));
                }
            }
            if ("values-zh-rTW".equals(dir.getName())) {
                assertFalse("zh-TW must not use '您'", xml.contains("您"));
            }
        }
    }

    private static String valuesDirToLang(String dirName) {
        if ("values".equals(dirName)) return "en";
        if ("values-in".equals(dirName)) return "id";
        if ("values-pt-rBR".equals(dirName)) return "pt-BR";
        if ("values-zh-rCN".equals(dirName)) return "zh-CN";
        if ("values-zh-rTW".equals(dirName)) return "zh-TW";
        return dirName.startsWith("values-") ? dirName.substring("values-".length()) : dirName;
    }

    // -------------------------------------------------------------------------
    // Minimal in-memory SharedPreferences helper for JVM unit tests
    // -------------------------------------------------------------------------

    @SuppressWarnings("unchecked")
    private static SharedPreferences fakePrefs() {
        final Map<String, Object> store = new HashMap<>();
        final SharedPreferences.Editor editor = (SharedPreferences.Editor) Proxy.newProxyInstance(
                SharedPreferences.Editor.class.getClassLoader(),
                new Class<?>[] {SharedPreferences.Editor.class},
                (proxy, method, args) -> {
                    String n = method.getName();
                    if ("putString".equals(n) || "putInt".equals(n) || "putLong".equals(n)
                            || "putBoolean".equals(n) || "putFloat".equals(n)) {
                        if (args[1] == null) store.remove((String) args[0]);
                        else store.put((String) args[0], args[1]);
                        return proxy;
                    }
                    if ("putStringSet".equals(n)) {
                        if (args[1] == null) store.remove((String) args[0]);
                        else store.put((String) args[0], new HashSet<>((Set<String>) args[1]));
                        return proxy;
                    }
                    if ("remove".equals(n)) { store.remove((String) args[0]); return proxy; }
                    if ("clear".equals(n)) { store.clear(); return proxy; }
                    if ("commit".equals(n)) return true;
                    return null;
                });
        return (SharedPreferences) Proxy.newProxyInstance(
                SharedPreferences.class.getClassLoader(),
                new Class<?>[] {SharedPreferences.class},
                (proxy, method, args) -> {
                    String n = method.getName();
                    if ("edit".equals(n)) return editor;
                    if ("getString".equals(n)) {
                        Object v = store.get((String) args[0]);
                        return v instanceof String ? v : args[1];
                    }
                    if ("getInt".equals(n)) {
                        Object v = store.get((String) args[0]);
                        return v instanceof Integer ? v : args[1];
                    }
                    if ("getLong".equals(n)) {
                        Object v = store.get((String) args[0]);
                        return v instanceof Long ? v : args[1];
                    }
                    if ("getBoolean".equals(n)) {
                        Object v = store.get((String) args[0]);
                        return v instanceof Boolean ? v : args[1];
                    }
                    if ("contains".equals(n)) return store.containsKey((String) args[0]);
                    if ("getAll".equals(n)) return new HashMap<>(store);
                    return null;
                });
    }
}
