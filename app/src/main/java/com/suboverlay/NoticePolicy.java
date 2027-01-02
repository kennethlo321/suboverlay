package com.suboverlay;

/**
 * Pure-logic rules and per-load state machine for playback status notices.
 * Keeps timing, priority, deduplication, offline selection, ready/upgrade gating,
 * and non-overlapping screen placement testable without Android runtime dependencies.
 */
final class NoticePolicy {
    static final long PROGRESS_DELAY_MS = 2_000L;
    static final long PROGRESS_CONTINUATION_WINDOW_MS = 1_000L;
    static final long DISPLAY_DURATION_MS = 5_000L;
    static final long DEDUP_WINDOW_MS = 60_000L;

    static final String KEY_LOADING_SUBS = "notice_loading_subs";
    static final String KEY_SEARCHING_ONLINE = "notice_searching_online";
    static final String KEY_DOWNLOADING_ONLINE = "notice_downloading_online";
    static final String KEY_SYNCING_SUBS = "notice_syncing_subs";
    static final String KEY_AI_TRANSLATING = "notice_ai_translating";
    static final String KEY_SUBS_READY = "notice_subs_ready";
    static final String KEY_SWITCHED_ONLINE = "notice_switched_online";
    static final String KEY_AI_SLOW = "notice_ai_slow";
    static final String KEY_AI_SPARE_MODEL = "notice_ai_spare_model";
    static final String KEY_AI_SWITCHED = "notice_ai_switched";
    static final String KEY_AI_RETRYING = "notice_ai_retrying";
    static final String KEY_NO_NETWORK = "notice_no_network";
    static final String KEY_NO_VIDEO = "notice_no_video";
    static final String KEY_NO_SERVER_PLAYBACK = "notice_no_server_playback";
    static final String KEY_AUTH_EXPIRED = "notice_auth_expired";
    static final String KEY_SUB_FAILED = "notice_sub_failed";
    static final String KEY_SUB_FAILED_CODE = "notice_sub_failed_code";
    static final String KEY_ONLINE_DOWNLOAD_FAILED = "notice_online_download_failed";
    static final String KEY_NO_TEXT_SUBS = "notice_no_text_subs";

    static final int NO_SERVER_PLAYBACK_MISS_THRESHOLD = 4;

    /**
     * Pure rule for showing the "no playback data reported to server" notice for a user-added
     * third-party server app. Shows at most once per video, only after consecutive misses when the
     * server actually responded OK (never on network or auth errors) and playback is active.
     */
    static boolean shouldShowNoServerPlaybackNotice(
            boolean isUserCustomServerApp,
            boolean serverRespondedOk,
            boolean hasNetworkOrAuthError,
            boolean playbackActive,
            int consecutiveMisses,
            boolean alreadyShownForVideo) {
        return isUserCustomServerApp
                && serverRespondedOk
                && !hasNetworkOrAuthError
                && playbackActive
                && consecutiveMisses >= NO_SERVER_PLAYBACK_MISS_THRESHOLD
                && !alreadyShownForVideo;
    }
    static final String KEY_AI_ERR_BAD_KEY = "ai_err_bad_key";
    static final String KEY_AI_ERR_QUOTA = "ai_err_quota";
    static final String KEY_AI_ERR_REGION = "ai_err_region";
    static final String KEY_AI_ERR_BILLING = "ai_err_billing";
    static final String KEY_AI_ERR_RATE_LIMIT = "ai_err_rate_limit";
    static final String KEY_AI_ERR_UNREACHABLE = "ai_err_unreachable";
    static final String KEY_AI_ERR_FAILED = "ai_err_failed";
    static final String KEY_AI_ERR_FAILED_DETAIL = "ai_err_failed_detail";

    enum Priority { PROGRESS, INFO, IMPORTANT }

    enum LogicalPos {
        MAIN("main"),
        TOP("top");

        private final String logValue;

        LogicalPos(String logValue) {
            this.logValue = logValue;
        }

        String logValue() {
            return logValue;
        }
    }

    enum PhysicalGravity { TOP, BOTTOM }

    enum SubtitlesArrivalEffect { NONE, CLEARED, MOVED_TO_TOP }

    static final class Placement {
        final LogicalPos logicalPos;
        final PhysicalGravity gravity;
        final int marginPx;

        Placement(LogicalPos logicalPos, PhysicalGravity gravity, int marginPx) {
            this.logicalPos = logicalPos;
            this.gravity = gravity;
            this.marginPx = marginPx;
        }
    }

    static final class DisplayEvent {
        final String key;
        final String message;
        final LogicalPos logicalPos;
        final boolean sticky;
        final int activeToken;

        DisplayEvent(String key, String message, LogicalPos logicalPos, boolean sticky, int activeToken) {
            this.key = key;
            this.message = message;
            this.logicalPos = logicalPos;
            this.sticky = sticky;
            this.activeToken = activeToken;
        }
    }

    static final class ProgressSchedule {
        final int pendingToken;
        final boolean clearedPreviousActive;
        final DisplayEvent immediateDisplay;

        ProgressSchedule(int pendingToken, boolean clearedPreviousActive) {
            this(pendingToken, clearedPreviousActive, null);
        }

        ProgressSchedule(int pendingToken, boolean clearedPreviousActive, DisplayEvent immediateDisplay) {
            this.pendingToken = pendingToken;
            this.clearedPreviousActive = clearedPreviousActive;
            this.immediateDisplay = immediateDisplay;
        }
    }

    static final class TimeoutResult {
        static final TimeoutResult IGNORED = new TimeoutResult(false, null);
        static final TimeoutResult HIDDEN = new TimeoutResult(true, null);

        final boolean expired;
        final DisplayEvent restored;

        TimeoutResult(boolean expired, DisplayEvent restored) {
            this.expired = expired;
            this.restored = restored;
        }
    }

    private NoticePolicy() {}

    static Priority priorityForKey(String key) {
        if (key == null) return Priority.IMPORTANT;
        switch (key) {
            case KEY_LOADING_SUBS:
            case KEY_SEARCHING_ONLINE:
            case KEY_DOWNLOADING_ONLINE:
            case KEY_SYNCING_SUBS:
            case KEY_AI_TRANSLATING:
                return Priority.PROGRESS;
            case KEY_SUBS_READY:
            case KEY_SWITCHED_ONLINE:
            case KEY_AI_SLOW:
                return Priority.INFO;
            default:
                return Priority.IMPORTANT;
        }
    }

    static boolean isProgressKey(String key) {
        return priorityForKey(key) == Priority.PROGRESS;
    }

    static boolean isSubtitleFetchProgressKey(String key) {
        return KEY_LOADING_SUBS.equals(key)
                || KEY_SEARCHING_ONLINE.equals(key)
                || KEY_DOWNLOADING_ONLINE.equals(key)
                || KEY_SYNCING_SUBS.equals(key);
    }

    /**
     * Sentences 1-4 (subtitle loading/searching/downloading/syncing) persist until the step ends
     * while no subtitles are available yet for this load; once subtitles exist (top banner),
     * or for sentence 5 and all other notices, they auto-hide after 5 seconds.
     */
    static boolean shouldPersistProgressUntilEnd(String key, boolean hasSubtitles) {
        return !hasSubtitles && isSubtitleFetchProgressKey(key);
    }

    /**
     * Rule E: IMPORTANT notices (sentences 9-24) must not be immediately overwritten by
     * PROGRESS (1-5) or INFO (6, 8) notices while still actively displayed.
     */
    static boolean canReplaceActive(Priority activePriority, boolean activeVisible, Priority incomingPriority) {
        if (!activeVisible || activePriority == null) return true;
        if (activePriority == Priority.IMPORTANT && incomingPriority != Priority.IMPORTANT) return false;
        return true;
    }

    /** Rule 12: Use no-network notice instead of AI retrying notice only when the device actually has no network. */
    static String resolveRetryNoticeKey(boolean networkAvailable) {
        return networkAvailable ? KEY_AI_RETRYING : KEY_NO_NETWORK;
    }

    /** Rule 12: Show no-network notice on find/download IO retries only when the device actually has no network. */
    static boolean shouldShowNoNetworkOnFindRetry(boolean isIoRetry, boolean networkAvailable) {
        return isIoRetry && !networkAvailable;
    }

    /**
     * Rule 8: Use "taking longer, showing original" only when the screen will actually fall back
     * to showing the original subtitle (main translator active, not suppressed by player image sub,
     * and main layer is translated). Otherwise fall back to sentence 5 (notice_ai_translating).
     */
    static String resolveSlowTranslationNoticeKey(boolean isMainTranslator, boolean suppressMainForImageSub,
            boolean mainLayerTranslated) {
        if (isMainTranslator && !suppressMainForImageSub && mainLayerTranslated) {
            return KEY_AI_SLOW;
        }
        return KEY_AI_TRANSLATING;
    }

    static String stopReasonKey(Translator.StopReason reason, boolean hasDetail) {
        if (reason == Translator.StopReason.BAD_KEY) return KEY_AI_ERR_BAD_KEY;
        if (reason == Translator.StopReason.QUOTA_EXCEEDED) return KEY_AI_ERR_QUOTA;
        if (reason == Translator.StopReason.REGION_BLOCKED) return KEY_AI_ERR_REGION;
        if (reason == Translator.StopReason.BILLING_REQUIRED) return KEY_AI_ERR_BILLING;
        if (reason == Translator.StopReason.RATE_LIMITED) return KEY_AI_ERR_RATE_LIMIT;
        if (reason == Translator.StopReason.UNREACHABLE) return KEY_AI_ERR_UNREACHABLE;
        return hasDetail ? KEY_AI_ERR_FAILED_DETAIL : KEY_AI_ERR_FAILED;
    }

    /** Rule A: Before any subtitles are available for this load, use main subtitle position; after, use top. */
    static LogicalPos resolveLogicalPos(boolean hasSubtitles) {
        return hasSubtitles ? LogicalPos.TOP : LogicalPos.MAIN;
    }

    /**
     * Computes non-overlapping screen placement for the notice overlay:
     * - Before subtitles exist: matches the user's main subtitle position and margin.
     * - After subtitles exist: top edge when top is free; bottom edge when top is occupied by a subtitle
     *   and bottom is free; or offset safely below the top subtitle when both top and bottom are occupied.
     */
    static Placement resolvePlacement(boolean hasSubtitles, boolean mainTop, int mainMarginPx,
            boolean topOccupied, boolean bottomOccupied, int topEdgeMarginPx, int bottomEdgeMarginPx,
            int topSubtitleBottomPx, int screenHeightPx, boolean portrait, int portraitTopSafePx) {
        if (!hasSubtitles) {
            return new Placement(LogicalPos.MAIN,
                    mainTop ? PhysicalGravity.TOP : PhysicalGravity.BOTTOM,
                    Math.max(0, mainMarginPx));
        }
        int safeTopEdge = portrait ? Math.max(topEdgeMarginPx, portraitTopSafePx) : topEdgeMarginPx;
        if (!topOccupied) {
            return new Placement(LogicalPos.TOP, PhysicalGravity.TOP, Math.max(0, safeTopEdge));
        }
        if (!bottomOccupied) {
            return new Placement(LogicalPos.TOP, PhysicalGravity.BOTTOM, Math.max(0, bottomEdgeMarginPx));
        }
        int gap = Math.max(8, Math.round(screenHeightPx * 0.012f));
        int belowTop = Math.max(safeTopEdge, topSubtitleBottomPx + gap);
        int maxTopY = Math.max(safeTopEdge, Math.round(screenHeightPx * 0.38f));
        return new Placement(LogicalPos.TOP, PhysicalGravity.TOP, Math.min(belowTop, maxTopY));
    }

    /** Rule H: Privacy-safe log line containing only resource key name and logical position (main or top). */
    static String formatLogLine(String key, LogicalPos pos) {
        String safeKey = key == null ? "" : key;
        String safePos = pos == null ? LogicalPos.TOP.logValue() : pos.logValue();
        return "notice key=" + safeKey + " pos=" + safePos;
    }

    /** Per-video-load notice state machine. Must be called from a single thread (main thread in service). */
    static final class Session {
        private final CaptionService.NoticeGate gate;

        private boolean hasSubtitles;
        private boolean shownAnyProgress;
        private boolean shownAnySubtitle;
        private boolean shownAnyNotice;
        private boolean readyNoticeConsumed;
        private boolean switchedToOnline;
        private boolean translatingStartConsumed;

        private String pendingKey;
        private String pendingMessage;
        private int pendingToken;

        private String ongoingStepKey;
        private String ongoingStepMessage;
        private long ongoingStepStartMs;
        private boolean ongoingStepDisplayed;
        private boolean hasLastDisplayedFetchEnd;
        private long lastDisplayedFetchEndMs;

        private String activeKey;
        private String activeMessage;
        private Priority activePriority;
        private boolean activeSticky;
        private long activeExpiresAtMs;
        private LogicalPos activePos = LogicalPos.MAIN;
        private int activeToken;

        Session() {
            this(new CaptionService.NoticeGate());
        }

        Session(CaptionService.NoticeGate gate) {
            this.gate = gate == null ? new CaptionService.NoticeGate() : gate;
        }

        void reset() {
            hasSubtitles = false;
            shownAnyProgress = false;
            shownAnySubtitle = false;
            shownAnyNotice = false;
            readyNoticeConsumed = false;
            switchedToOnline = false;
            translatingStartConsumed = false;
            clearPending();
            clearOngoingStep();
            clearLastDisplayedFetchEnd();
            clearActive();
            gate.reset();
        }

        /** Cancels all pending, ongoing, and displayed notices on screen off without wiping per-load subtitle state. */
        void onScreenOff() {
            clearPending();
            clearOngoingStep();
            clearLastDisplayedFetchEnd();
            clearActive();
        }

        boolean hasSubtitles() {
            return hasSubtitles;
        }

        boolean hasShownAnyProgress() {
            return shownAnyProgress;
        }

        boolean hasShownAnySubtitle() {
            return shownAnySubtitle;
        }

        boolean hasShownAnyNotice() {
            return shownAnyNotice;
        }

        boolean shouldShowSwitchedOnline() {
            return shownAnySubtitle || shownAnyNotice;
        }

        /** Records that at least one non-blank subtitle/translation line was actually placed on screen. */
        void onSubtitleDisplayed(String mainText, String subText) {
            if (isNonBlank(mainText) || isNonBlank(subText)) {
                shownAnySubtitle = true;
            }
        }

        private static boolean isNonBlank(String text) {
            return text != null && !text.trim().isEmpty();
        }

        boolean hasSwitchedToOnline() {
            return switchedToOnline;
        }

        String activeKey() {
            return activeKey;
        }

        String activeMessage(long nowMs) {
            expireIfDue(nowMs);
            return activeMessage;
        }

        LogicalPos activePos() {
            return activePos;
        }

        boolean hasPending() {
            return pendingKey != null;
        }

        String pendingKey() {
            return pendingKey;
        }

        String ongoingStepKey() {
            return ongoingStepKey;
        }

        /**
         * Requests sentence 5 at translation start (at most once per video load).
         * Returns null if already consumed in this load.
         */
        ProgressSchedule requestTranslatingStart(String displayMessage, long nowMs) {
            if (translatingStartConsumed) return null;
            translatingStartConsumed = true;
            return requestProgress(KEY_AI_TRANSLATING, displayMessage, nowMs);
        }

        /**
         * Schedules a progress step (sentences 1-5) with the 2-second delay rule (Rule B).
         * Moving to a new progress step immediately clears any previous progress step's active notice
         * and cancels any previous pending progress timer without recording it in NoticeGate.
         * Sentences 1-4 persist until step end while no subtitles are available for this load.
         */
        ProgressSchedule requestProgress(String key, String displayMessage, long nowMs) {
            if (key == null || displayMessage == null || displayMessage.trim().isEmpty()) {
                return null;
            }
            boolean clearedPrev = expireActiveIfNeeded(nowMs);
            // If this exact same progress step is already showing, keep it undisturbed
            // (no duplicate log, no duplicate timer, no flicker).
            if (key.equals(activeKey) && displayMessage.equals(activeMessage)) {
                clearPending();
                if (shouldPersistProgressUntilEnd(key, hasSubtitles) && !key.equals(ongoingStepKey)) {
                    ongoingStepKey = key;
                    ongoingStepMessage = displayMessage;
                    ongoingStepStartMs = nowMs;
                    ongoingStepDisplayed = true;
                }
                return null;
            }
            // If this exact same progress step is already pending its 2-second delay, keep it undisturbed.
            if (key.equals(pendingKey) && displayMessage.equals(pendingMessage)) {
                return null;
            }
            // If this exact same persistent step is already ongoing behind an IMPORTANT notice, keep it undisturbed.
            if (key.equals(ongoingStepKey) && displayMessage.equals(ongoingStepMessage)
                    && activeKey != null && activePriority == Priority.IMPORTANT) {
                return null;
            }
            boolean persist = shouldPersistProgressUntilEnd(key, hasSubtitles);
            boolean replacingDisplayedFetch = !hasSubtitles
                    && activeKey != null && isSubtitleFetchProgressKey(activeKey);
            boolean withinContinuationWindow = replacingDisplayedFetch
                    || (hasLastDisplayedFetchEnd
                            && nowMs >= lastDisplayedFetchEndMs
                            && nowMs - lastDisplayedFetchEndMs <= PROGRESS_CONTINUATION_WINDOW_MS);
            clearLastDisplayedFetchEnd();
            if (activeKey != null && activePriority == Priority.PROGRESS) {
                clearActive();
                clearedPrev = true;
            }
            clearPending();
            if (persist && withinContinuationWindow
                    && canReplaceActive(activePriority, activeKey != null, Priority.PROGRESS)) {
                ongoingStepKey = key;
                ongoingStepMessage = displayMessage;
                ongoingStepStartMs = nowMs;
                ongoingStepDisplayed = true;
                shownAnyProgress = true;
                DisplayEvent immediate = activate(key, displayMessage, Priority.PROGRESS, true, nowMs);
                return new ProgressSchedule(pendingToken, clearedPrev, immediate);
            }
            if (persist) {
                ongoingStepKey = key;
                ongoingStepMessage = displayMessage;
                ongoingStepStartMs = nowMs;
                ongoingStepDisplayed = false;
            } else {
                clearOngoingStep();
            }
            pendingKey = key;
            pendingMessage = displayMessage;
            return new ProgressSchedule(pendingToken, clearedPrev);
        }

        /**
         * Called when the 2-second progress delay timer fires.
         * Records in NoticeGate and sets shownAnyProgress ONLY if actually displayed.
         */
        DisplayEvent onProgressDelayElapsed(int token, long nowMs) {
            if (token != pendingToken || pendingKey == null) return null;
            String key = pendingKey;
            String msg = pendingMessage;
            clearPending();

            expireActiveIfNeeded(nowMs);
            if (!canReplaceActive(activePriority, activeKey != null, Priority.PROGRESS)) {
                return null;
            }
            boolean sticky = shouldPersistProgressUntilEnd(key, hasSubtitles);
            if (!sticky && !gate.shouldShow(msg, nowMs)) {
                return null;
            }
            shownAnyProgress = true;
            if (key.equals(ongoingStepKey)) {
                ongoingStepDisplayed = true;
            }
            return activate(key, msg, Priority.PROGRESS, sticky, nowMs);
        }

        /**
         * Cancels a pending, ongoing, or active progress notice when its step completes.
         * Never touches NoticeGate, never sets shownAnyProgress, and never cancels IMPORTANT notices.
         * Returns true if an active notice was cleared from screen.
         */
        boolean cancelProgress(String expectedKey) {
            return cancelProgress(expectedKey, Long.MIN_VALUE);
        }

        boolean cancelProgress(String expectedKey, long nowMs) {
            boolean endingDisplayedFetch = !hasSubtitles && nowMs != Long.MIN_VALUE && (
                    (activeKey != null && isSubtitleFetchProgressKey(activeKey)
                            && (expectedKey == null || expectedKey.equals(activeKey)))
                    || (ongoingStepKey != null && isSubtitleFetchProgressKey(ongoingStepKey)
                            && ongoingStepDisplayed
                            && (expectedKey == null || expectedKey.equals(ongoingStepKey)))
            );
            if (pendingKey != null && (expectedKey == null || expectedKey.equals(pendingKey))) {
                clearPending();
            }
            if (ongoingStepKey != null && (expectedKey == null || expectedKey.equals(ongoingStepKey))) {
                clearOngoingStep();
            }
            boolean clearedActive = false;
            if (activeKey != null && activePriority == Priority.PROGRESS
                    && (expectedKey == null || expectedKey.equals(activeKey))) {
                clearActive();
                clearedActive = true;
            }
            if (endingDisplayedFetch) {
                hasLastDisplayedFetchEnd = true;
                lastDisplayedFetchEndMs = nowMs;
            }
            return clearedActive;
        }

        /** Immediately shows a non-progress notice (sentences 8-24), subject to Rule E and NoticeGate. */
        DisplayEvent requestImmediate(String key, String displayMessage, long nowMs) {
            return requestImmediate(key, displayMessage, priorityForKey(key), nowMs);
        }

        DisplayEvent requestImmediate(String key, String displayMessage, Priority priority, long nowMs) {
            if (key == null || displayMessage == null || displayMessage.trim().isEmpty()) return null;
            expireActiveIfNeeded(nowMs);
            if (!canReplaceActive(activePriority, activeKey != null, priority)) {
                return null;
            }
            if (!gate.shouldShow(displayMessage, nowMs)) {
                return null;
            }
            if (priority == Priority.IMPORTANT) {
                clearPending();
            } else if (KEY_AI_SLOW.equals(key) && KEY_AI_TRANSLATING.equals(pendingKey)) {
                clearPending();
            }
            return activate(key, displayMessage, priority, false, nowMs);
        }

        /**
         * Called when subtitles become available for this load.
         * Cancels pending subtitle-fetch progress (1-4), clears active subtitle-fetch progress (1-4),
         * and moves any remaining active notice from main position to top position so it never overlaps subtitles.
         */
        SubtitlesArrivalEffect onSubtitlesAvailable(long nowMs) {
            boolean wasFirst = !hasSubtitles;
            hasSubtitles = true;
            clearOngoingStep();
            clearLastDisplayedFetchEnd();
            boolean expiredPrev = expireActiveIfNeeded(nowMs);
            if (pendingKey != null && isSubtitleFetchProgressKey(pendingKey)) {
                clearPending();
            }
            if (activeKey != null && isSubtitleFetchProgressKey(activeKey)) {
                clearActive();
                return SubtitlesArrivalEffect.CLEARED;
            }
            if (activeKey != null && (wasFirst || activePos == LogicalPos.MAIN)) {
                activePos = LogicalPos.TOP;
                return SubtitlesArrivalEffect.MOVED_TO_TOP;
            }
            return expiredPrev ? SubtitlesArrivalEffect.CLEARED : SubtitlesArrivalEffect.NONE;
        }

        /**
         * Sentence 6: Shown once after main subtitle can display at current playback position,
         * ONLY if at least one progress notice (1-5) was genuinely displayed in this load
         * and sentence 7 (silent online upgrade) has not occurred.
         */
        DisplayEvent onMainSubtitleReady(String readyDisplayMessage, long nowMs) {
            if (pendingKey != null && isProgressKey(pendingKey)) {
                clearPending();
            }
            if (!hasSubtitles || switchedToOnline || readyNoticeConsumed) {
                return null;
            }
            readyNoticeConsumed = true;
            if (!shownAnyProgress) {
                return null;
            }
            expireActiveIfNeeded(nowMs);
            if (!canReplaceActive(activePriority, activeKey != null, Priority.INFO)) {
                return null;
            }
            if (!gate.shouldShow(readyDisplayMessage, nowMs)) {
                return null;
            }
            return activate(KEY_SUBS_READY, readyDisplayMessage, Priority.INFO, false, nowMs);
        }

        /**
         * Sentence 7: Shown when background silent online upgrade swaps in online subtitles,
         * ONLY if at least one non-blank subtitle/translation line was already shown on screen
         * in this load, or another notice was already shown in this load.
         * Otherwise swaps in silently while still suppressing sentence 6 for this load.
         */
        DisplayEvent onSilentOnlineUpgrade(String switchedDisplayMessage, long nowMs) {
            boolean shouldAnnounce = shouldShowSwitchedOnline();
            hasSubtitles = true;
            switchedToOnline = true;
            readyNoticeConsumed = true;
            clearPending();
            clearOngoingStep();
            clearLastDisplayedFetchEnd();
            clearActive();
            if (!shouldAnnounce) {
                return null;
            }
            if (switchedDisplayMessage == null || switchedDisplayMessage.trim().isEmpty()) return null;
            if (!gate.shouldShow(switchedDisplayMessage, nowMs)) {
                return null;
            }
            return activate(KEY_SWITCHED_ONLINE, switchedDisplayMessage, Priority.INFO, false, nowMs);
        }

        /**
         * Called when the 5-second display duration timer fires.
         * If a persistent subtitle-fetch step (1-4) is still ongoing with no subtitles yet,
         * restores it immediately without being blocked by the 60-second dedup window.
         */
        TimeoutResult onDisplayTimeout(int token, long nowMs) {
            if (token != activeToken || activeKey == null || activeSticky) {
                return TimeoutResult.IGNORED;
            }
            clearActive();
            if (canRestoreOngoingStep(nowMs)) {
                return new TimeoutResult(true, activateOngoingStep(nowMs));
            }
            return TimeoutResult.HIDDEN;
        }

        /**
         * Checks whether a non-sticky active notice has reached its 5-second expiration at nowMs.
         * If it expired and a persistent subtitle-fetch step is still ongoing without subtitles,
         * restores that step immediately and returns its DisplayEvent.
         */
        TimeoutResult expireIfDue(long nowMs) {
            if (activeKey == null || activeSticky || nowMs < activeExpiresAtMs) {
                return TimeoutResult.IGNORED;
            }
            clearActive();
            if (canRestoreOngoingStep(nowMs)) {
                return new TimeoutResult(true, activateOngoingStep(nowMs));
            }
            return TimeoutResult.HIDDEN;
        }

        private boolean canRestoreOngoingStep(long nowMs) {
            return ongoingStepKey != null
                    && ongoingStepMessage != null
                    && shouldPersistProgressUntilEnd(ongoingStepKey, hasSubtitles)
                    && !hasPending()
                    && (ongoingStepDisplayed || nowMs - ongoingStepStartMs >= PROGRESS_DELAY_MS);
        }

        private DisplayEvent activateOngoingStep(long nowMs) {
            String key = ongoingStepKey;
            String msg = ongoingStepMessage;
            ongoingStepDisplayed = true;
            shownAnyProgress = true;
            return activate(key, msg, Priority.PROGRESS, true, nowMs);
        }

        private DisplayEvent activate(String key, String message, Priority priority, boolean sticky, long nowMs) {
            shownAnyNotice = true;
            activeKey = key;
            activeMessage = message;
            activePriority = priority;
            activeSticky = sticky;
            activeExpiresAtMs = sticky ? Long.MAX_VALUE : nowMs + DISPLAY_DURATION_MS;
            activePos = resolveLogicalPos(hasSubtitles);
            activeToken++;
            return new DisplayEvent(key, message, activePos, sticky, activeToken);
        }

        private boolean expireActiveIfNeeded(long nowMs) {
            if (activeKey != null && !activeSticky && nowMs >= activeExpiresAtMs) {
                clearActive();
                return true;
            }
            return false;
        }

        private void clearPending() {
            pendingKey = null;
            pendingMessage = null;
            pendingToken++;
        }

        private void clearOngoingStep() {
            ongoingStepKey = null;
            ongoingStepMessage = null;
            ongoingStepStartMs = 0L;
            ongoingStepDisplayed = false;
        }

        private void clearLastDisplayedFetchEnd() {
            hasLastDisplayedFetchEnd = false;
            lastDisplayedFetchEndMs = 0L;
        }

        private void clearActive() {
            activeKey = null;
            activeMessage = null;
            activePriority = null;
            activeSticky = false;
            activeExpiresAtMs = 0L;
            activeToken++;
        }
    }
}
