package com.suboverlay;

import static org.junit.Assert.*;

import org.junit.Test;

/**
 * Unit tests for NoticePolicy pure logic:
 * - 2-second progress delay & step switching (Rule B)
 * - NoticeGate ignoring cancelled/unshown notices & Silo sticky delay (Rule C)
 * - Cached/fast load showing zero notices & sentence 6 trigger conditions (Rules C, D)
 * - Sentence 7 silent online upgrade suppressing sentence 6
 * - Sentence 8 fallback to sentence 5 when original is not displayed
 * - Priority protection for important notices 9-24 (Rule E)
 * - Non-overlapping placement before/after subtitles & top-positioned subtitles (Rule A)
 * - Offline vs server-unreachable selection (Sentence 12)
 * - Screen-off & reset cancellation (Rule F)
 * - Privacy-safe log format (Rule H) & responsive portrait/landscape notice sizing (Rule G)
 */
public class NoticePolicyTest {

    @Test
    public void progressCancelledWithin2SecondsNeverDisplaysOrTriggersGateOrReady() {
        CaptionService.NoticeGate gate = new CaptionService.NoticeGate();
        NoticePolicy.Session s = new NoticePolicy.Session(gate);

        NoticePolicy.ProgressSchedule sched1 = s.requestProgress(
                NoticePolicy.KEY_LOADING_SUBS, "SubOverlay：正在取得字幕…", 1_000L);
        assertNotNull(sched1);
        assertFalse(sched1.clearedPreviousActive);
        assertNull(sched1.immediateDisplay);
        assertTrue(s.hasPending());

        // Step finishes at 1.5s (< 2s) -> cancelled before display
        assertFalse(s.cancelProgress(NoticePolicy.KEY_LOADING_SUBS, 2_500L));
        assertFalse(s.hasPending());
        assertNull(s.onProgressDelayElapsed(sched1.pendingToken, 3_000L));
        assertFalse(s.hasShownAnyProgress());

        // Because it was never displayed, NoticeGate must NOT block the same message immediately afterwards
        NoticePolicy.ProgressSchedule sched2 = s.requestProgress(
                NoticePolicy.KEY_LOADING_SUBS, "SubOverlay：正在取得字幕…", 3_500L);
        assertNotNull(sched2);
        NoticePolicy.DisplayEvent shown = s.onProgressDelayElapsed(sched2.pendingToken, 5_500L);
        assertNotNull("Cancelled notice must not be counted in NoticeGate", shown);
        assertEquals(NoticePolicy.KEY_LOADING_SUBS, shown.key);
        assertEquals(NoticePolicy.LogicalPos.MAIN, shown.logicalPos);
        assertTrue(s.hasShownAnyProgress());
    }

    @Test
    public void cachedOrFastLoadNeverShowsSentence6() {
        NoticePolicy.Session s = new NoticePolicy.Session();
        // Fast download (<2s)
        NoticePolicy.ProgressSchedule sched = s.requestProgress(
                NoticePolicy.KEY_LOADING_SUBS, "SubOverlay：正在取得字幕…", 0L);
        assertNotNull(sched);
        assertEquals(NoticePolicy.SubtitlesArrivalEffect.NONE, s.onSubtitlesAvailable(800L));
        assertNull(s.onProgressDelayElapsed(sched.pendingToken, 2_000L));
        assertNull(s.onMainSubtitleReady("SubOverlay：字幕已準備好", 800L));
    }

    @Test
    public void sentence6ShowsOnceAfterGenuineProgressNoticeAndMainReady() {
        NoticePolicy.Session s = new NoticePolicy.Session();
        NoticePolicy.ProgressSchedule sched = s.requestProgress(
                NoticePolicy.KEY_SEARCHING_ONLINE, "SubOverlay：正在搜尋線上字幕…", 0L);
        NoticePolicy.DisplayEvent progressEv = s.onProgressDelayElapsed(sched.pendingToken, 2_000L);
        assertNotNull(progressEv);
        assertEquals(NoticePolicy.LogicalPos.MAIN, progressEv.logicalPos);

        // Subtitles arrive -> clears active progress notice
        assertEquals(NoticePolicy.SubtitlesArrivalEffect.CLEARED, s.onSubtitlesAvailable(3_000L));
        assertNull(s.activeMessage(3_000L));

        // Main subtitle ready at current position -> sentence 6 shows once at TOP
        NoticePolicy.DisplayEvent readyEv = s.onMainSubtitleReady("SubOverlay：字幕已準備好", 3_000L);
        assertNotNull(readyEv);
        assertEquals(NoticePolicy.KEY_SUBS_READY, readyEv.key);
        assertEquals(NoticePolicy.LogicalPos.TOP, readyEv.logicalPos);

        // Calling again must not repeat sentence 6
        assertNull(s.onMainSubtitleReady("SubOverlay：字幕已準備好", 10_000L));
    }

    @Test
    public void mainAlreadyReadyBeforeSubProgressDoesNotFalselyTriggerSentence6() {
        NoticePolicy.Session s = new NoticePolicy.Session();
        s.onSubtitlesAvailable(100L);
        // Main subtitle is immediately ready without any progress shown -> consumes ready slot silently
        assertNull(s.onMainSubtitleReady("SubOverlay：字幕已準備好", 100L));

        // Later secondary subtitle AI triggers sentence 5
        NoticePolicy.ProgressSchedule subSched = s.requestTranslatingStart("SubOverlay：Gemini 正在翻譯字幕…", 200L);
        assertNotNull(subSched);
        assertNotNull(s.onProgressDelayElapsed(subSched.pendingToken, 2_200L));

        // Subsequent playback ticks must NOT pop up sentence 6 over the secondary translation notice
        assertNull(s.onMainSubtitleReady("SubOverlay：字幕已準備好", 2_500L));
        assertEquals(NoticePolicy.KEY_AI_TRANSLATING, s.activeKey());
    }

    @Test
    public void sentence7ClearsOldNoticeShowsAtTopAndSuppressesSentence6() {
        NoticePolicy.Session s = new NoticePolicy.Session();
        NoticePolicy.ProgressSchedule sched = s.requestProgress(
                NoticePolicy.KEY_LOADING_SUBS, "SubOverlay：正在取得字幕…", 0L);
        assertNotNull(s.onProgressDelayElapsed(sched.pendingToken, 2_000L));
        s.onSubtitlesAvailable(3_000L);

        // Background silent online upgrade swaps in online subtitles
        NoticePolicy.DisplayEvent upgradeEv = s.onSilentOnlineUpgrade("SubOverlay：已改用線上字幕", 4_000L);
        assertNotNull(upgradeEv);
        assertEquals(NoticePolicy.KEY_SWITCHED_ONLINE, upgradeEv.key);
        assertEquals(NoticePolicy.LogicalPos.TOP, upgradeEv.logicalPos);
        assertTrue(s.hasSwitchedToOnline());

        // Sentence 6 must NOT appear after sentence 7
        assertNull(s.onMainSubtitleReady("SubOverlay：字幕已準備好", 4_100L));
    }

    @Test
    public void sentence7SilentOnReplayWhenNoSubtitleOrNoticeDisplayedAndSuppressesSentence6() {
        CaptionService.NoticeGate gate = new CaptionService.NoticeGate();
        NoticePolicy.Session s = new NoticePolicy.Session(gate);
        // Embedded subtitle loads quickly, blank lines do not count as displayed, pending progress <2s never showed
        NoticePolicy.ProgressSchedule sched = s.requestProgress(
                NoticePolicy.KEY_LOADING_SUBS, "SubOverlay：正在取得字幕…", 0L);
        assertNotNull(sched);
        s.onSubtitlesAvailable(200L);
        s.onSubtitleDisplayed("", "");
        s.onSubtitleDisplayed("   \t\n ", null);
        assertFalse(s.hasShownAnySubtitle());
        assertFalse(s.hasShownAnyNotice());
        assertFalse(s.shouldShowSwitchedOnline());

        // Cached online subtitle swaps in ~0.5s later -> silent swap, no sentence 7
        assertNull(s.onSilentOnlineUpgrade("SubOverlay：已改用線上字幕", 700L));
        assertTrue(s.hasSwitchedToOnline());
        assertNull(s.activeMessage(700L));

        // Sentence 6 must still be suppressed
        assertNull(s.onMainSubtitleReady("SubOverlay：字幕已準備好", 800L));
        // Pending progress timer firing late must also be ignored
        assertNull(s.onProgressDelayElapsed(sched.pendingToken, 2_500L));
        // Suppressed sentence 7 must not have been recorded in NoticeGate
        assertTrue(gate.shouldShow("SubOverlay：已改用線上字幕", 900L));
    }

    @Test
    public void sentence7ShowsWhenReplacedSubtitleDisplayedAtLeastOneLine() {
        // Main subtitle line displayed
        NoticePolicy.Session sMain = new NoticePolicy.Session();
        sMain.onSubtitlesAvailable(100L);
        sMain.onSubtitleDisplayed("Hello world", "");
        assertTrue(sMain.hasShownAnySubtitle());
        assertFalse(sMain.hasShownAnyNotice());

        NoticePolicy.DisplayEvent evMain = sMain.onSilentOnlineUpgrade("SubOverlay：已改用線上字幕", 600L);
        assertNotNull(evMain);
        assertEquals(NoticePolicy.KEY_SWITCHED_ONLINE, evMain.key);
        assertEquals(NoticePolicy.LogicalPos.TOP, evMain.logicalPos);
        assertNull(sMain.onMainSubtitleReady("SubOverlay：字幕已準備好", 700L));

        // Secondary subtitle line displayed (e.g. main suppressed or bilingual sub line)
        NoticePolicy.Session sSub = new NoticePolicy.Session();
        sSub.onSubtitlesAvailable(100L);
        sSub.onSubtitleDisplayed("", "你好世界");
        assertTrue(sSub.hasShownAnySubtitle());

        NoticePolicy.DisplayEvent evSub = sSub.onSilentOnlineUpgrade("SubOverlay：已改用線上字幕", 600L);
        assertNotNull(evSub);
        assertEquals(NoticePolicy.KEY_SWITCHED_ONLINE, evSub.key);
        assertEquals(NoticePolicy.LogicalPos.TOP, evSub.logicalPos);
        assertNull(sSub.onMainSubtitleReady("SubOverlay：字幕已準備好", 700L));
    }

    @Test
    public void sentence7ShowsWhenAnotherImmediateNoticeWasShownEvenWithoutSubtitleLine() {
        NoticePolicy.Session s = new NoticePolicy.Session();
        s.onSubtitlesAvailable(100L);
        assertNotNull(s.requestImmediate(
                NoticePolicy.KEY_AI_SPARE_MODEL, "SubOverlay：Gemini 主模型忙碌，改用備用模型", 300L));
        assertFalse(s.hasShownAnySubtitle());
        assertTrue(s.hasShownAnyNotice());

        NoticePolicy.DisplayEvent upgradeEv = s.onSilentOnlineUpgrade("SubOverlay：已改用線上字幕", 800L);
        assertNotNull(upgradeEv);
        assertEquals(NoticePolicy.KEY_SWITCHED_ONLINE, upgradeEv.key);
        assertEquals(NoticePolicy.LogicalPos.TOP, upgradeEv.logicalPos);
        assertNull(s.onMainSubtitleReady("SubOverlay：字幕已準備好", 900L));
    }

    @Test
    public void sentence7EligibilityResetsOnForgetOrVideoSwitch() {
        NoticePolicy.Session s = new NoticePolicy.Session();
        s.onSubtitlesAvailable(100L);
        s.onSubtitleDisplayed("Line from previous video", "");
        assertNotNull(s.requestImmediate(
                NoticePolicy.KEY_AI_SLOW, "SubOverlay：AI 翻譯較慢，先顯示原文", 200L));
        assertTrue(s.hasShownAnySubtitle());
        assertTrue(s.hasShownAnyNotice());

        // Video switch / forget() calls reset()
        s.reset();
        assertFalse(s.hasShownAnySubtitle());
        assertFalse(s.hasShownAnyNotice());
        assertFalse(s.shouldShowSwitchedOnline());

        // Next video swaps cached online subtitles before any line or notice is displayed -> silent
        s.onSubtitlesAvailable(1_000L);
        assertNull(s.onSilentOnlineUpgrade("SubOverlay：已改用線上字幕", 1_500L));
        assertTrue(s.hasSwitchedToOnline());
        assertNull(s.onMainSubtitleReady("SubOverlay：字幕已準備好", 1_600L));
    }

    @Test
    public void movingToNextProgressStepClearsPreviousStepNoticeImmediately() {
        NoticePolicy.Session s = new NoticePolicy.Session();
        NoticePolicy.ProgressSchedule step2 = s.requestProgress(
                NoticePolicy.KEY_SEARCHING_ONLINE, "SubOverlay：正在搜尋線上字幕…", 0L);
        assertNotNull(s.onProgressDelayElapsed(step2.pendingToken, 2_000L));
        assertEquals(NoticePolicy.KEY_SEARCHING_ONLINE, s.activeKey());

        // Without subtitles, moving directly from displayed step 2 to step 3 replaces step 2 immediately (no 2s blank)
        NoticePolicy.ProgressSchedule step3 = s.requestProgress(
                NoticePolicy.KEY_DOWNLOADING_ONLINE, "SubOverlay：正在下載線上字幕…", 3_000L);
        assertNotNull(step3);
        assertTrue(step3.clearedPreviousActive);
        assertNotNull(step3.immediateDisplay);
        assertEquals(NoticePolicy.KEY_DOWNLOADING_ONLINE, step3.immediateDisplay.key);
        assertTrue(step3.immediateDisplay.sticky);
        assertFalse(s.hasPending());
        assertEquals(NoticePolicy.KEY_DOWNLOADING_ONLINE, s.activeKey());

        // Moving to sentence 5 (not 1-4) clears step 3 immediately and still obeys 2s delay
        NoticePolicy.ProgressSchedule step5 = s.requestProgress(
                NoticePolicy.KEY_AI_TRANSLATING, "SubOverlay：Gemini 正在翻譯字幕…", 4_000L);
        assertNotNull(step5);
        assertTrue(step5.clearedPreviousActive);
        assertNull(step5.immediateDisplay);
        assertNull(s.activeMessage(4_000L));
        NoticePolicy.DisplayEvent ev5 = s.onProgressDelayElapsed(step5.pendingToken, 6_000L);
        assertNotNull(ev5);
        assertEquals(NoticePolicy.KEY_AI_TRANSLATING, ev5.key);
    }

    @Test
    public void stickyLoadingNoticeObeys2SecondDelayAndStaysUntilCleared() {
        NoticePolicy.Session s = new NoticePolicy.Session();
        NoticePolicy.ProgressSchedule sched = s.requestProgress(
                NoticePolicy.KEY_LOADING_SUBS, "SubOverlay：正在取得字幕…", 0L);
        assertNotNull(sched);
        NoticePolicy.DisplayEvent ev = s.onProgressDelayElapsed(sched.pendingToken, 2_000L);
        assertNotNull(ev);
        assertTrue(ev.sticky);

        // Normal 5s timeout does NOT hide persistent loading notice while no subtitles exist
        NoticePolicy.TimeoutResult timeout = s.onDisplayTimeout(ev.activeToken, 7_000L);
        assertFalse(timeout.expired);
        assertNull(timeout.restored);
        assertEquals("SubOverlay：正在取得字幕…", s.activeMessage(30_000L));

        // Explicit cancel when download finishes hides it
        assertTrue(s.cancelProgress(NoticePolicy.KEY_LOADING_SUBS, 30_100L));
        assertNull(s.activeMessage(30_100L));
    }

    @Test
    public void importantNoticesCannotBeOverwrittenByProgressOrSentence6() {
        NoticePolicy.Session s = new NoticePolicy.Session();
        // Progress was shown earlier so sentence 6 would otherwise be eligible
        NoticePolicy.ProgressSchedule p = s.requestProgress(
                NoticePolicy.KEY_LOADING_SUBS, "SubOverlay：正在取得字幕…", 0L);
        assertNotNull(s.onProgressDelayElapsed(p.pendingToken, 2_000L));
        s.onSubtitlesAvailable(2_500L);

        // Important notice #10 (AI switched) shows at t=3000 (active until t=8000)
        NoticePolicy.DisplayEvent switched = s.requestImmediate(
                NoticePolicy.KEY_AI_SWITCHED, "SubOverlay：Gemini 暫時無法使用，已改用 ChatGPT", 3_000L);
        assertNotNull(switched);
        assertEquals(NoticePolicy.KEY_AI_SWITCHED, s.activeKey());

        // Sentence 5 pending & firing during the 5s window must NOT overwrite #10
        NoticePolicy.ProgressSchedule trSched = s.requestTranslatingStart("SubOverlay：ChatGPT 正在翻譯字幕…", 3_500L);
        assertNotNull(trSched);
        assertNull(s.onProgressDelayElapsed(trSched.pendingToken, 5_500L));
        assertEquals(NoticePolicy.KEY_AI_SWITCHED, s.activeKey());

        // Sentence 6 firing while #10 is active must NOT overwrite #10
        assertNull(s.onMainSubtitleReady("SubOverlay：字幕已準備好", 6_000L));
        assertEquals(NoticePolicy.KEY_AI_SWITCHED, s.activeKey());

        // Another IMPORTANT notice (#18 bad key) CAN replace #10
        NoticePolicy.DisplayEvent fatal = s.requestImmediate(
                NoticePolicy.KEY_AI_ERR_BAD_KEY, "SubOverlay：ChatGPT API KEY 無效", 6_500L);
        assertNotNull(fatal);
        assertEquals(NoticePolicy.KEY_AI_ERR_BAD_KEY, s.activeKey());
    }

    @Test
    public void priorityTiersMatchSpecification() {
        // 1-5: PROGRESS
        assertEquals(NoticePolicy.Priority.PROGRESS, NoticePolicy.priorityForKey(NoticePolicy.KEY_LOADING_SUBS));
        assertEquals(NoticePolicy.Priority.PROGRESS, NoticePolicy.priorityForKey(NoticePolicy.KEY_SEARCHING_ONLINE));
        assertEquals(NoticePolicy.Priority.PROGRESS, NoticePolicy.priorityForKey(NoticePolicy.KEY_DOWNLOADING_ONLINE));
        assertEquals(NoticePolicy.Priority.PROGRESS, NoticePolicy.priorityForKey(NoticePolicy.KEY_SYNCING_SUBS));
        assertEquals(NoticePolicy.Priority.PROGRESS, NoticePolicy.priorityForKey(NoticePolicy.KEY_AI_TRANSLATING));

        // 6-8: INFO
        assertEquals(NoticePolicy.Priority.INFO, NoticePolicy.priorityForKey(NoticePolicy.KEY_SUBS_READY));
        assertEquals(NoticePolicy.Priority.INFO, NoticePolicy.priorityForKey(NoticePolicy.KEY_SWITCHED_ONLINE));
        assertEquals(NoticePolicy.Priority.INFO, NoticePolicy.priorityForKey(NoticePolicy.KEY_AI_SLOW));

        // 9-24: IMPORTANT
        String[] importantKeys = {
                NoticePolicy.KEY_AI_SPARE_MODEL, NoticePolicy.KEY_AI_SWITCHED,
                NoticePolicy.KEY_AI_RETRYING, NoticePolicy.KEY_NO_NETWORK,
                NoticePolicy.KEY_NO_VIDEO, NoticePolicy.KEY_AUTH_EXPIRED,
                NoticePolicy.KEY_SUB_FAILED, NoticePolicy.KEY_SUB_FAILED_CODE,
                NoticePolicy.KEY_ONLINE_DOWNLOAD_FAILED, NoticePolicy.KEY_NO_TEXT_SUBS,
                NoticePolicy.KEY_AI_ERR_BAD_KEY, NoticePolicy.KEY_AI_ERR_QUOTA,
                NoticePolicy.KEY_AI_ERR_REGION, NoticePolicy.KEY_AI_ERR_BILLING,
                NoticePolicy.KEY_AI_ERR_RATE_LIMIT, NoticePolicy.KEY_AI_ERR_UNREACHABLE,
                NoticePolicy.KEY_AI_ERR_FAILED, NoticePolicy.KEY_AI_ERR_FAILED_DETAIL
        };
        for (String key : importantKeys) {
            assertEquals("Expected IMPORTANT for " + key,
                    NoticePolicy.Priority.IMPORTANT, NoticePolicy.priorityForKey(key));
        }

        assertFalse(NoticePolicy.canReplaceActive(NoticePolicy.Priority.IMPORTANT, true, NoticePolicy.Priority.PROGRESS));
        assertFalse(NoticePolicy.canReplaceActive(NoticePolicy.Priority.IMPORTANT, true, NoticePolicy.Priority.INFO));
        assertTrue(NoticePolicy.canReplaceActive(NoticePolicy.Priority.IMPORTANT, true, NoticePolicy.Priority.IMPORTANT));
        assertTrue(NoticePolicy.canReplaceActive(NoticePolicy.Priority.INFO, true, NoticePolicy.Priority.INFO));
        assertTrue(NoticePolicy.canReplaceActive(NoticePolicy.Priority.PROGRESS, true, NoticePolicy.Priority.INFO));
    }

    @Test
    public void placementFollowsMainBeforeSubtitlesAndAvoidsOverlapAfterSubtitles() {
        // Before subtitles: follows user's main subtitle gravity and margin (bottom)
        NoticePolicy.Placement beforeBottom = NoticePolicy.resolvePlacement(
                false, false, 49, false, false, 9, 9, 0, 1080, false, 0);
        assertEquals(NoticePolicy.LogicalPos.MAIN, beforeBottom.logicalPos);
        assertEquals(NoticePolicy.PhysicalGravity.BOTTOM, beforeBottom.gravity);
        assertEquals(49, beforeBottom.marginPx);

        // Before subtitles: follows user's main subtitle gravity and margin (top)
        NoticePolicy.Placement beforeTop = NoticePolicy.resolvePlacement(
                false, true, 124, false, false, 9, 9, 0, 1080, false, 0);
        assertEquals(NoticePolicy.LogicalPos.MAIN, beforeTop.logicalPos);
        assertEquals(NoticePolicy.PhysicalGravity.TOP, beforeTop.gravity);
        assertEquals(124, beforeTop.marginPx);

        // After subtitles, main at bottom (top free): top edge
        NoticePolicy.Placement afterNormal = NoticePolicy.resolvePlacement(
                true, false, 49, false, true, 9, 9, 0, 1080, false, 0);
        assertEquals(NoticePolicy.LogicalPos.TOP, afterNormal.logicalPos);
        assertEquals(NoticePolicy.PhysicalGravity.TOP, afterNormal.gravity);
        assertEquals(9, afterNormal.marginPx);

        // After subtitles, portrait phone top free: respects portrait safe inset
        NoticePolicy.Placement afterPortrait = NoticePolicy.resolvePlacement(
                true, false, 108, false, true, 19, 19, 0, 2400, true, 108);
        assertEquals(NoticePolicy.LogicalPos.TOP, afterPortrait.logicalPos);
        assertEquals(NoticePolicy.PhysicalGravity.TOP, afterPortrait.gravity);
        assertEquals(108, afterPortrait.marginPx);

        // After subtitles, user set main at top & bottom is free: moves notice to bottom edge (no overlap)
        NoticePolicy.Placement topOccupiedBottomFree = NoticePolicy.resolvePlacement(
                true, true, 49, true, false, 9, 9, 180, 1080, false, 0);
        assertEquals(NoticePolicy.LogicalPos.TOP, topOccupiedBottomFree.logicalPos);
        assertEquals(NoticePolicy.PhysicalGravity.BOTTOM, topOccupiedBottomFree.gravity);
        assertEquals(9, topOccupiedBottomFree.marginPx);

        // After subtitles, both top and bottom occupied (split or tempSubTop): offset below top subtitle
        NoticePolicy.Placement bothOccupied = NoticePolicy.resolvePlacement(
                true, false, 49, true, true, 9, 9, 140, 1080, false, 0);
        assertEquals(NoticePolicy.LogicalPos.TOP, bothOccupied.logicalPos);
        assertEquals(NoticePolicy.PhysicalGravity.TOP, bothOccupied.gravity);
        assertTrue("Expected margin below top subtitle (140), got " + bothOccupied.marginPx,
                bothOccupied.marginPx > 140);
    }

    @Test
    public void activeMainNoticeMovesToTopWhenSubtitlesArrive() {
        NoticePolicy.Session s = new NoticePolicy.Session();
        // #12 displayed at MAIN before subtitles exist
        NoticePolicy.DisplayEvent offlineEv = s.requestImmediate(
                NoticePolicy.KEY_NO_NETWORK, "SubOverlay：沒有網路連線，恢復後會自動重試", 1_000L);
        assertNotNull(offlineEv);
        assertEquals(NoticePolicy.LogicalPos.MAIN, offlineEv.logicalPos);

        // Subtitles load 2 seconds later while #12 still active -> must move to TOP immediately
        assertEquals(NoticePolicy.SubtitlesArrivalEffect.MOVED_TO_TOP, s.onSubtitlesAvailable(3_000L));
        assertEquals(NoticePolicy.LogicalPos.TOP, s.activePos());
        assertEquals(NoticePolicy.KEY_NO_NETWORK, s.activeKey());
    }

    @Test
    public void offlineSelectionOnlyTriggersWhenDeviceHasNoNetwork() {
        assertEquals(NoticePolicy.KEY_NO_NETWORK, NoticePolicy.resolveRetryNoticeKey(false));
        assertEquals(NoticePolicy.KEY_AI_RETRYING, NoticePolicy.resolveRetryNoticeKey(true));

        assertTrue(NoticePolicy.shouldShowNoNetworkOnFindRetry(true, false));
        assertFalse(NoticePolicy.shouldShowNoNetworkOnFindRetry(true, true));
        assertFalse(NoticePolicy.shouldShowNoNetworkOnFindRetry(false, false));
        assertFalse(NoticePolicy.shouldShowNoNetworkOnFindRetry(false, true));
    }

    @Test
    public void slowTranslationNoticeFallsBackToSentence5WhenOriginalNotShown() {
        // Main translator active & main layer translated -> screen shows original -> sentence 8
        assertEquals(NoticePolicy.KEY_AI_SLOW, NoticePolicy.resolveSlowTranslationNoticeKey(true, false, true));
        // Secondary translator -> screen does NOT show original -> sentence 5
        assertEquals(NoticePolicy.KEY_AI_TRANSLATING, NoticePolicy.resolveSlowTranslationNoticeKey(false, false, false));
        assertEquals(NoticePolicy.KEY_AI_TRANSLATING, NoticePolicy.resolveSlowTranslationNoticeKey(false, false, true));
        // Main suppressed for player image sub -> sentence 5
        assertEquals(NoticePolicy.KEY_AI_TRANSLATING, NoticePolicy.resolveSlowTranslationNoticeKey(true, true, true));
    }

    @Test
    public void screenOffAndResetCancelPendingAndActiveNotices() {
        NoticePolicy.Session s = new NoticePolicy.Session();
        s.onSubtitlesAvailable(100L);
        NoticePolicy.ProgressSchedule sched = s.requestTranslatingStart("SubOverlay：Gemini 正在翻譯字幕…", 200L);
        assertNotNull(sched);
        assertTrue(s.hasPending());

        // Screen off cancels pending timer but keeps hasSubtitles
        s.onScreenOff();
        assertFalse(s.hasPending());
        assertTrue(s.hasSubtitles());
        assertNull(s.onProgressDelayElapsed(sched.pendingToken, 3_000L));

        // Full reset wipes everything including hasSubtitles and NoticeGate
        NoticePolicy.DisplayEvent ev = s.requestImmediate(
                NoticePolicy.KEY_NO_NETWORK, "SubOverlay：沒有網路連線，恢復後會自動重試", 4_000L);
        assertNotNull(ev);
        s.reset();
        assertFalse(s.hasSubtitles());
        assertNull(s.activeMessage(4_100L));
        // Same notice can show again immediately after reset (new video load)
        assertNotNull(s.requestImmediate(
                NoticePolicy.KEY_NO_NETWORK, "SubOverlay：沒有網路連線，恢復後會自動重試", 4_200L));
    }

    @Test
    public void logFormatAndResponsiveNoticeSizing() {
        assertEquals("notice key=notice_loading_subs pos=main",
                NoticePolicy.formatLogLine(NoticePolicy.KEY_LOADING_SUBS, NoticePolicy.LogicalPos.MAIN));
        assertEquals("notice key=notice_subs_ready pos=top",
                NoticePolicy.formatLogLine(NoticePolicy.KEY_SUBS_READY, NoticePolicy.LogicalPos.TOP));

        // Portrait phone uses slightly smaller font and narrower side padding than landscape TV
        float tvFont = CaptionView.noticeTextSizePx(1920, 1080);
        float portraitFont = CaptionView.noticeTextSizePx(1080, 2400);
        assertTrue(portraitFont > 0f && portraitFont < tvFont);
        assertEquals(192, CaptionView.noticeHorizontalPaddingPx(1920, 1080));
        assertEquals(67, CaptionView.noticeHorizontalPaddingPx(1080, 2400));
        assertEquals(0, CaptionView.portraitTopSafeMarginPx(1920, 1080));
        assertTrue(CaptionView.portraitTopSafeMarginPx(1080, 2400) > 0);
    }

    @Test
    public void sentences1To4PersistPast5SecondsWithoutSubtitlesAndClearOnStepEnd() {
        String[] fetchKeys = {
                NoticePolicy.KEY_LOADING_SUBS,
                NoticePolicy.KEY_SEARCHING_ONLINE,
                NoticePolicy.KEY_DOWNLOADING_ONLINE,
                NoticePolicy.KEY_SYNCING_SUBS
        };
        for (String key : fetchKeys) {
            assertTrue(NoticePolicy.shouldPersistProgressUntilEnd(key, false));
            assertFalse(NoticePolicy.shouldPersistProgressUntilEnd(key, true));

            NoticePolicy.Session s = new NoticePolicy.Session();
            String msg = "SubOverlay：" + key;
            NoticePolicy.ProgressSchedule sched = s.requestProgress(key, msg, 0L);
            assertNotNull(sched);
            assertNull(sched.immediateDisplay);
            NoticePolicy.DisplayEvent ev = s.onProgressDelayElapsed(sched.pendingToken, 2_000L);
            assertNotNull(ev);
            assertTrue(ev.sticky);
            assertEquals(NoticePolicy.LogicalPos.MAIN, ev.logicalPos);

            // Still displayed well past 5 seconds
            NoticePolicy.TimeoutResult timeout = s.onDisplayTimeout(ev.activeToken, 7_000L);
            assertFalse(timeout.expired);
            assertNull(timeout.restored);
            assertEquals(msg, s.activeMessage(20_000L));

            // Cleared immediately when step ends
            assertTrue(s.cancelProgress(key, 20_500L));
            assertNull(s.activeMessage(20_500L));
        }
    }

    @Test
    public void sentences1To4ExpireAfter5SecondsWhenSubtitlesAlreadyExist() {
        NoticePolicy.Session s = new NoticePolicy.Session();
        s.onSubtitlesAvailable(0L);

        NoticePolicy.ProgressSchedule sched = s.requestProgress(
                NoticePolicy.KEY_SYNCING_SUBS, "SubOverlay：正在同步字幕…", 1_000L);
        assertNotNull(sched);
        assertNull(sched.immediateDisplay);
        NoticePolicy.DisplayEvent ev = s.onProgressDelayElapsed(sched.pendingToken, 3_000L);
        assertNotNull(ev);
        assertFalse(ev.sticky);
        assertEquals(NoticePolicy.LogicalPos.TOP, ev.logicalPos);

        NoticePolicy.TimeoutResult timeout = s.onDisplayTimeout(ev.activeToken, 8_000L);
        assertTrue(timeout.expired);
        assertNull(timeout.restored);
        assertNull(s.activeMessage(8_000L));
    }

    @Test
    public void importantNoticeRestoresOngoingStepOnlyIfStillRunning() {
        // Case 1: step still running after IMPORTANT expires -> restored immediately
        NoticePolicy.Session s1 = new NoticePolicy.Session();
        NoticePolicy.ProgressSchedule sched1 = s1.requestProgress(
                NoticePolicy.KEY_LOADING_SUBS, "SubOverlay：正在取得字幕…", 0L);
        assertNotNull(s1.onProgressDelayElapsed(sched1.pendingToken, 2_000L));

        NoticePolicy.DisplayEvent imp1 = s1.requestImmediate(
                NoticePolicy.KEY_NO_NETWORK, "SubOverlay：沒有網路連線，恢復後會自動重試", 3_000L);
        assertNotNull(imp1);
        assertEquals(NoticePolicy.KEY_NO_NETWORK, s1.activeKey());

        NoticePolicy.TimeoutResult res1 = s1.onDisplayTimeout(imp1.activeToken, 8_000L);
        assertTrue(res1.expired);
        assertNotNull(res1.restored);
        assertEquals(NoticePolicy.KEY_LOADING_SUBS, res1.restored.key);
        assertEquals("SubOverlay：正在取得字幕…", res1.restored.message);
        assertTrue(res1.restored.sticky);
        assertEquals(NoticePolicy.KEY_LOADING_SUBS, s1.activeKey());

        // Case 2: step ends while IMPORTANT is showing -> NOT restored after IMPORTANT expires
        NoticePolicy.Session s2 = new NoticePolicy.Session();
        NoticePolicy.ProgressSchedule sched2 = s2.requestProgress(
                NoticePolicy.KEY_LOADING_SUBS, "SubOverlay：正在取得字幕…", 0L);
        assertNotNull(s2.onProgressDelayElapsed(sched2.pendingToken, 2_000L));

        NoticePolicy.DisplayEvent imp2 = s2.requestImmediate(
                NoticePolicy.KEY_NO_NETWORK, "SubOverlay：沒有網路連線，恢復後會自動重試", 3_000L);
        assertNotNull(imp2);
        // Step finishes during IMPORTANT display: IMPORTANT stays on screen
        assertFalse(s2.cancelProgress(NoticePolicy.KEY_LOADING_SUBS, 4_000L));
        assertEquals(NoticePolicy.KEY_NO_NETWORK, s2.activeKey());

        NoticePolicy.TimeoutResult res2 = s2.onDisplayTimeout(imp2.activeToken, 8_000L);
        assertTrue(res2.expired);
        assertNull(res2.restored);
        assertNull(s2.activeMessage(8_000L));
    }

    @Test
    public void stepInterruptedBefore2SecondsByImportantNotice() {
        // Still running when IMPORTANT expires after >= 2s elapsed -> restores step
        NoticePolicy.Session s1 = new NoticePolicy.Session();
        NoticePolicy.ProgressSchedule sched1 = s1.requestProgress(
                NoticePolicy.KEY_SEARCHING_ONLINE, "SubOverlay：正在搜尋線上字幕…", 0L);
        assertNotNull(sched1);
        assertTrue(s1.hasPending());

        NoticePolicy.DisplayEvent imp1 = s1.requestImmediate(
                NoticePolicy.KEY_NO_NETWORK, "SubOverlay：沒有網路連線，恢復後會自動重試", 1_000L);
        assertNotNull(imp1);
        assertFalse(s1.hasPending());
        // Old pending timer firing must be ignored
        assertNull(s1.onProgressDelayElapsed(sched1.pendingToken, 2_000L));

        NoticePolicy.TimeoutResult res1 = s1.onDisplayTimeout(imp1.activeToken, 6_000L);
        assertTrue(res1.expired);
        assertNotNull(res1.restored);
        assertEquals(NoticePolicy.KEY_SEARCHING_ONLINE, res1.restored.key);
        assertTrue(res1.restored.sticky);

        // Ended before IMPORTANT expires -> does NOT restore
        NoticePolicy.Session s2 = new NoticePolicy.Session();
        s2.requestProgress(NoticePolicy.KEY_SEARCHING_ONLINE, "SubOverlay：正在搜尋線上字幕…", 0L);
        NoticePolicy.DisplayEvent imp2 = s2.requestImmediate(
                NoticePolicy.KEY_NO_NETWORK, "SubOverlay：沒有網路連線，恢復後會自動重試", 1_000L);
        assertNotNull(imp2);
        assertFalse(s2.cancelProgress(NoticePolicy.KEY_SEARCHING_ONLINE, 1_500L));

        NoticePolicy.TimeoutResult res2 = s2.onDisplayTimeout(imp2.activeToken, 6_000L);
        assertTrue(res2.expired);
        assertNull(res2.restored);
        assertNull(s2.activeMessage(6_000L));
    }

    @Test
    public void persistentStepDoesNotLingerAfterResetOrScreenOff() {
        // Reset (video switch) clears active and ongoing step behind IMPORTANT
        NoticePolicy.Session s1 = new NoticePolicy.Session();
        NoticePolicy.ProgressSchedule sched1 = s1.requestProgress(
                NoticePolicy.KEY_LOADING_SUBS, "SubOverlay：正在取得字幕…", 0L);
        assertNotNull(s1.onProgressDelayElapsed(sched1.pendingToken, 2_000L));
        NoticePolicy.DisplayEvent imp1 = s1.requestImmediate(
                NoticePolicy.KEY_NO_NETWORK, "SubOverlay：沒有網路連線，恢復後會自動重試", 3_000L);
        assertNotNull(imp1);

        s1.reset();
        assertNull(s1.activeMessage(3_100L));
        assertNull(s1.ongoingStepKey());
        assertFalse(s1.hasPending());
        NoticePolicy.TimeoutResult res1 = s1.onDisplayTimeout(imp1.activeToken, 8_000L);
        assertFalse(res1.expired);
        assertNull(res1.restored);
        assertNull(s1.activeMessage(8_000L));

        // Screen off clears active and ongoing step behind IMPORTANT
        NoticePolicy.Session s2 = new NoticePolicy.Session();
        NoticePolicy.ProgressSchedule sched2 = s2.requestProgress(
                NoticePolicy.KEY_DOWNLOADING_ONLINE, "SubOverlay：正在下載線上字幕…", 0L);
        assertNotNull(s2.onProgressDelayElapsed(sched2.pendingToken, 2_000L));
        NoticePolicy.DisplayEvent imp2 = s2.requestImmediate(
                NoticePolicy.KEY_NO_NETWORK, "SubOverlay：沒有網路連線，恢復後會自動重試", 3_000L);
        assertNotNull(imp2);

        s2.onScreenOff();
        assertNull(s2.activeMessage(3_100L));
        assertNull(s2.ongoingStepKey());
        assertFalse(s2.hasPending());
        NoticePolicy.TimeoutResult res2 = s2.onDisplayTimeout(imp2.activeToken, 8_000L);
        assertFalse(res2.expired);
        assertNull(res2.restored);
        assertNull(s2.activeMessage(8_000L));
    }

    @Test
    public void duplicateProgressRequestDoesNotResetTimerOrRedisplay() {
        NoticePolicy.Session s = new NoticePolicy.Session();
        NoticePolicy.ProgressSchedule sched = s.requestProgress(
                NoticePolicy.KEY_LOADING_SUBS, "SubOverlay：正在取得字幕…", 0L);
        assertNotNull(sched);

        // Duplicate while pending: ignored, original timer token stays valid
        assertNull(s.requestProgress(NoticePolicy.KEY_LOADING_SUBS, "SubOverlay：正在取得字幕…", 1_000L));
        NoticePolicy.DisplayEvent ev = s.onProgressDelayElapsed(sched.pendingToken, 2_000L);
        assertNotNull(ev);
        assertEquals(NoticePolicy.KEY_LOADING_SUBS, ev.key);

        // Duplicate while already active: ignored, no re-display
        assertNull(s.requestProgress(NoticePolicy.KEY_LOADING_SUBS, "SubOverlay：正在取得字幕…", 3_000L));
        assertEquals(NoticePolicy.KEY_LOADING_SUBS, s.activeKey());

        // Duplicate while ongoing behind IMPORTANT notice: ignored, IMPORTANT stays active
        NoticePolicy.DisplayEvent imp = s.requestImmediate(
                NoticePolicy.KEY_NO_NETWORK, "SubOverlay：沒有網路連線，恢復後會自動重試", 4_000L);
        assertNotNull(imp);
        assertNull(s.requestProgress(NoticePolicy.KEY_LOADING_SUBS, "SubOverlay：正在取得字幕…", 4_500L));
        assertEquals(NoticePolicy.KEY_NO_NETWORK, s.activeKey());
        NoticePolicy.TimeoutResult res = s.onDisplayTimeout(imp.activeToken, 9_000L);
        assertTrue(res.expired);
        assertNotNull(res.restored);
        assertEquals(NoticePolicy.KEY_LOADING_SUBS, res.restored.key);
    }

    @Test
    public void consecutiveSubtitleFetchWithin1SecondShowsImmediatelyAndRespectsBoundaries() {
        // 1. Within 1 second after displayed step ended -> immediate display, no 2s blank, clears cleanly on end
        NoticePolicy.Session s1 = new NoticePolicy.Session();
        NoticePolicy.ProgressSchedule first = s1.requestProgress(
                NoticePolicy.KEY_LOADING_SUBS, "SubOverlay：正在取得字幕…", 0L);
        assertNotNull(first);
        assertNull(first.immediateDisplay);
        assertNotNull(s1.onProgressDelayElapsed(first.pendingToken, 2_000L));
        assertTrue(s1.cancelProgress(NoticePolicy.KEY_LOADING_SUBS, 5_000L));
        assertNull(s1.activeMessage(5_000L));

        NoticePolicy.ProgressSchedule second = s1.requestProgress(
                NoticePolicy.KEY_LOADING_SUBS, "SubOverlay：正在取得字幕…", 5_800L);
        assertNotNull(second);
        assertNotNull(second.immediateDisplay);
        assertEquals(NoticePolicy.KEY_LOADING_SUBS, second.immediateDisplay.key);
        assertEquals(NoticePolicy.LogicalPos.MAIN, second.immediateDisplay.logicalPos);
        assertTrue(second.immediateDisplay.sticky);
        assertFalse(s1.hasPending());
        assertEquals("SubOverlay：正在取得字幕…", s1.activeMessage(15_000L));
        assertTrue(s1.cancelProgress(NoticePolicy.KEY_LOADING_SUBS, 15_500L));
        assertNull(s1.activeMessage(15_500L));

        // 2. More than 1 second after previous displayed step ended -> must wait 2 seconds
        NoticePolicy.Session s2 = new NoticePolicy.Session();
        NoticePolicy.ProgressSchedule p2a = s2.requestProgress(
                NoticePolicy.KEY_LOADING_SUBS, "SubOverlay：正在取得字幕…", 0L);
        assertNotNull(s2.onProgressDelayElapsed(p2a.pendingToken, 2_000L));
        assertTrue(s2.cancelProgress(NoticePolicy.KEY_LOADING_SUBS, 5_000L));

        NoticePolicy.ProgressSchedule p2b = s2.requestProgress(
                NoticePolicy.KEY_LOADING_SUBS, "SubOverlay：正在取得字幕…", 6_001L);
        assertNotNull(p2b);
        assertNull(p2b.immediateDisplay);
        assertTrue(s2.hasPending());
        assertNull(s2.activeMessage(6_001L));
        assertNotNull(s2.onProgressDelayElapsed(p2b.pendingToken, 8_001L));

        // 3. Previous step never displayed (< 2s) -> next step within 1 second must still wait 2 seconds
        NoticePolicy.Session s3 = new NoticePolicy.Session();
        NoticePolicy.ProgressSchedule p3a = s3.requestProgress(
                NoticePolicy.KEY_LOADING_SUBS, "SubOverlay：正在取得字幕…", 0L);
        assertNotNull(p3a);
        assertFalse(s3.cancelProgress(NoticePolicy.KEY_LOADING_SUBS, 1_000L));

        NoticePolicy.ProgressSchedule p3b = s3.requestProgress(
                NoticePolicy.KEY_LOADING_SUBS, "SubOverlay：正在取得字幕…", 1_200L);
        assertNotNull(p3b);
        assertNull(p3b.immediateDisplay);
        assertTrue(s3.hasPending());
        assertNull(s3.activeMessage(1_200L));

        // 4. Video switch (reset) invalidates continuation window
        NoticePolicy.Session s4 = new NoticePolicy.Session();
        NoticePolicy.ProgressSchedule p4a = s4.requestProgress(
                NoticePolicy.KEY_LOADING_SUBS, "SubOverlay：正在取得字幕…", 0L);
        assertNotNull(s4.onProgressDelayElapsed(p4a.pendingToken, 2_000L));
        assertTrue(s4.cancelProgress(NoticePolicy.KEY_LOADING_SUBS, 5_000L));
        s4.reset();

        NoticePolicy.ProgressSchedule p4b = s4.requestProgress(
                NoticePolicy.KEY_LOADING_SUBS, "SubOverlay：正在取得字幕…", 5_200L);
        assertNotNull(p4b);
        assertNull(p4b.immediateDisplay);
        assertTrue(s4.hasPending());

        // 5. Screen off invalidates continuation window
        NoticePolicy.Session s5 = new NoticePolicy.Session();
        NoticePolicy.ProgressSchedule p5a = s5.requestProgress(
                NoticePolicy.KEY_LOADING_SUBS, "SubOverlay：正在取得字幕…", 0L);
        assertNotNull(s5.onProgressDelayElapsed(p5a.pendingToken, 2_000L));
        assertTrue(s5.cancelProgress(NoticePolicy.KEY_LOADING_SUBS, 5_000L));
        s5.onScreenOff();

        NoticePolicy.ProgressSchedule p5b = s5.requestProgress(
                NoticePolicy.KEY_LOADING_SUBS, "SubOverlay：正在取得字幕…", 5_200L);
        assertNotNull(p5b);
        assertNull(p5b.immediateDisplay);
        assertTrue(s5.hasPending());
    }
}
