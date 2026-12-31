package com.suboverlay;

import java.util.Arrays;

/**
 * Smoothed server-driven playback clock for players whose MediaSession reports STATE_NONE
 * (e.g. Jellyfin for Android TV 0.20.3).
 *
 * <ul>
 *   <li>Single drift > 1.5s: snaps immediately, clears history, and enters a 10s fast-poll window (2s cadence).</li>
 *   <li>Small/medium drift: tracks the last 5 poll errors; when |median| > 300ms, applies a smooth rate slew
 *       (never moving backwards while playing, preventing subtitle flicker or repetition).</li>
 *   <li>Speed estimation: estimates real playback speed from consecutive server polls (clamped to [0.25, 2.0])
 *       with a deadband around 1.0x so normal playback stays locked at 1.0x despite HTTP Date 1s jitter.</li>
 * </ul>
 */
final class ServerClock {
    static final long SNAP_THRESHOLD_MS = 1500L;
    static final long MEDIAN_THRESHOLD_MS = 300L;
    static final long FAST_POLL_MS = 2_000L;
    static final long NORMAL_POLL_MS = 5_000L;
    static final long FAST_WINDOW_MS = 10_000L;
    static final int DRIFT_WINDOW = 5;
    static final int SPEED_WINDOW = 5;
    static final float MIN_SPEED = 0.25f;
    static final float MAX_SPEED = 2.0f;
    static final float NORMAL_SPEED_DEADBAND = 0.12f;

    private boolean initialized;
    private boolean paused;
    private long anchorPosMs = -1L;
    private long anchorRtMs;
    private long lastReportedPosMs = -1L;
    private long fastPollUntilRt;
    private float speed = 1.0f;
    private float slewRateDelta = 0.0f;

    private final long[] driftBuf = new long[DRIFT_WINDOW];
    private int driftCount;
    private int driftHead;

    private final long[] samplePos = new long[SPEED_WINDOW];
    private final long[] sampleRt = new long[SPEED_WINDOW];
    private int sampleCount;
    private int sampleHead;

    void reset() {
        initialized = false;
        paused = false;
        anchorPosMs = -1L;
        anchorRtMs = 0L;
        lastReportedPosMs = -1L;
        fastPollUntilRt = 0L;
        speed = 1.0f;
        slewRateDelta = 0.0f;
        clearHistory();
    }

    private void clearHistory() {
        driftCount = 0;
        driftHead = 0;
        sampleCount = 0;
        sampleHead = 0;
        slewRateDelta = 0.0f;
    }

    boolean isInitialized() { return initialized; }

    boolean isPaused() { return paused; }

    float speed() { return speed; }

    /** Current effective extrapolation rate (estimated speed + smooth drift slew, strictly > 0 when playing). */
    float effectiveSpeed() {
        if (paused) return 0f;
        float eff = speed + slewRateDelta;
        return Math.max(MIN_SPEED * 0.5f, Math.min(MAX_SPEED * 1.25f, eff));
    }

    /** Returns 2s during the first 10s after start or seek/snap, and 5s thereafter. */
    long nextPollDelayMs(long nowRt) {
        return nowRt < fastPollUntilRt ? FAST_POLL_MS : NORMAL_POLL_MS;
    }

    /**
     * Returns the current extrapolated playback position in ms at {@code nowRt}.
     * Guaranteed monotonic (non-decreasing) during continuous non-snap playback.
     */
    long positionMs(long nowRt) {
        if (!initialized || anchorPosMs < 0L) return -1L;
        if (paused) return anchorPosMs;
        long dt = Math.max(0L, nowRt - anchorRtMs);
        long pos = anchorPosMs + Math.round(dt * (double) effectiveSpeed());
        if (lastReportedPosMs >= 0L && pos < lastReportedPosMs) {
            pos = lastReportedPosMs;
        }
        lastReportedPosMs = pos;
        return pos;
    }

    /**
     * Ingests a freshly polled server position and play/pause state at {@code nowRt}.
     * Returns {@code true} if the clock snapped (initial sync, seek > 1.5s, or play/pause transition).
     */
    boolean onPoll(long polledServerMs, boolean nowPaused, long nowRt) {
        return onPoll(polledServerMs, nowPaused, 0f, nowRt);
    }

    /**
     * Ingests a freshly polled server position, play/pause state, and optional server-reported playback speed
     * (pass {@code <= 0f} when the server does not report speed so speed is estimated from polls).
     */
    boolean onPoll(long polledServerMs, boolean nowPaused, float reportedSpeed, long nowRt) {
        long clampedServerMs = Math.max(0L, polledServerMs);
        boolean hasExplicitSpeed = !nowPaused && reportedSpeed > 0f;
        float explicitSpeed = hasExplicitSpeed ? Math.max(MIN_SPEED, Math.min(MAX_SPEED, reportedSpeed)) : 0f;

        // First poll or pause/resume state change -> snap immediately and reset history
        if (!initialized || paused != nowPaused) {
            boolean wasInit = initialized;
            initialized = true;
            paused = nowPaused;
            anchorPosMs = clampedServerMs;
            anchorRtMs = nowRt;
            lastReportedPosMs = clampedServerMs;
            clearHistory();
            if (hasExplicitSpeed) {
                speed = explicitSpeed;
            } else if (!wasInit) {
                speed = 1.0f;
            }
            if (!nowPaused) {
                fastPollUntilRt = nowRt + FAST_WINDOW_MS;
                if (!hasExplicitSpeed) recordSpeedSample(clampedServerMs, nowRt);
            } else {
                fastPollUntilRt = 0L;
            }
            return true;
        }

        // Still paused: stay anchored to server position, no drift/speed accumulation
        if (nowPaused) {
            anchorPosMs = clampedServerMs;
            anchorRtMs = nowRt;
            lastReportedPosMs = clampedServerMs;
            return false;
        }

        // Server explicitly reported a playback speed change (e.g. Kodi 1.0x -> 1.5x)
        if (hasExplicitSpeed && Math.abs(explicitSpeed - speed) > 0.01f) {
            speed = explicitSpeed;
            anchorPosMs = clampedServerMs;
            anchorRtMs = nowRt;
            lastReportedPosMs = clampedServerMs;
            clearHistory();
            fastPollUntilRt = nowRt + FAST_WINDOW_MS;
            return true;
        }

        // Continuous playing poll: compute how much slew we applied since the previous poll
        long dtSinceAnchor = Math.max(0L, nowRt - anchorRtMs);
        long appliedSlewMs = Math.round(dtSinceAnchor * (double) slewRateDelta);
        long localEstMs = positionMs(nowRt);
        long errMs = clampedServerMs - localEstMs;

        // Large single error (> 1.5s, e.g. user seeked, or initial run-ahead on non-1x speed)
        if (Math.abs(errMs) > SNAP_THRESHOLD_MS) {
            boolean consistentRate = !hasExplicitSpeed && isConsistentPlaybackStep(clampedServerMs, nowRt);
            anchorPosMs = clampedServerMs;
            anchorRtMs = nowRt;
            lastReportedPosMs = clampedServerMs;
            driftCount = 0;
            driftHead = 0;
            slewRateDelta = 0.0f;
            fastPollUntilRt = nowRt + FAST_WINDOW_MS;
            if (hasExplicitSpeed) {
                speed = explicitSpeed;
                sampleCount = 0;
                sampleHead = 0;
            } else if (consistentRate) {
                recordSpeedSample(clampedServerMs, nowRt);
                updateSpeedEstimate();
            } else {
                sampleCount = 0;
                sampleHead = 0;
                recordSpeedSample(clampedServerMs, nowRt);
            }
            return true;
        }

        // Advance anchor smoothly to current extrapolated position before updating speed & slew
        anchorPosMs = localEstMs;
        anchorRtMs = nowRt;

        // Adjust prior drift samples by the slew already applied so we don't overshoot
        if (appliedSlewMs != 0L && driftCount > 0) {
            for (int i = 0; i < driftCount; i++) {
                driftBuf[i] -= appliedSlewMs;
            }
        }
        recordDrift(errMs);
        if (hasExplicitSpeed) {
            speed = explicitSpeed;
        } else {
            recordSpeedSample(clampedServerMs, nowRt);
            updateSpeedEstimate();
        }

        // Smoothly correct persistent bias when median of recent errors exceeds 300ms
        slewRateDelta = 0.0f;
        if (driftCount >= 3) {
            long med = medianDrift();
            if (Math.abs(med) > MEDIAN_THRESHOLD_MS) {
                long nextDt = nextPollDelayMs(nowRt);
                double corrMs = med * 0.55;
                double delta = corrMs / (double) nextDt;
                double maxNeg = -0.35 * speed;
                double maxPos = 0.45 * speed;
                if (delta < maxNeg) delta = maxNeg;
                if (delta > maxPos) delta = maxPos;
                slewRateDelta = (float) delta;
            }
        }
        return false;
    }

    /**
     * Returns true when the latest server poll continues a steady non-seek playback rate
     * matching the previous step (e.g. 0.5x playback before speed estimation has locked in).
     */
    private boolean isConsistentPlaybackStep(long serverPosMs, long nowRt) {
        if (sampleCount < 2) return false;
        int lastIdx = (sampleHead + SPEED_WINDOW - 1) % SPEED_WINDOW;
        int prevIdx = (sampleHead + SPEED_WINDOW - 2) % SPEED_WINDOW;
        long dt1 = sampleRt[lastIdx] - sampleRt[prevIdx];
        long dt2 = nowRt - sampleRt[lastIdx];
        if (dt1 < 1_000L || dt2 < 1_000L) return false;
        double r1 = (double) (samplePos[lastIdx] - samplePos[prevIdx]) / (double) dt1;
        double r2 = (double) (serverPosMs - samplePos[lastIdx]) / (double) dt2;
        if (r1 < MIN_SPEED || r1 > MAX_SPEED || r2 < MIN_SPEED || r2 > MAX_SPEED) return false;
        return Math.abs(r2 - r1) <= 0.35;
    }

    private void recordDrift(long errMs) {
        driftBuf[driftHead] = errMs;
        driftHead = (driftHead + 1) % DRIFT_WINDOW;
        if (driftCount < DRIFT_WINDOW) driftCount++;
    }

    long medianDrift() {
        if (driftCount == 0) return 0L;
        long[] copy = Arrays.copyOf(driftBuf, driftCount);
        Arrays.sort(copy);
        int mid = driftCount / 2;
        if ((driftCount & 1) == 1) return copy[mid];
        return (copy[mid - 1] + copy[mid]) / 2L;
    }

    private void recordSpeedSample(long serverPosMs, long nowRt) {
        samplePos[sampleHead] = serverPosMs;
        sampleRt[sampleHead] = nowRt;
        sampleHead = (sampleHead + 1) % SPEED_WINDOW;
        if (sampleCount < SPEED_WINDOW) sampleCount++;
    }

    private void updateSpeedEstimate() {
        if (sampleCount < 3) return;
        int oldestIdx = (sampleCount < SPEED_WINDOW) ? 0 : sampleHead;
        int newestIdx = (sampleHead + SPEED_WINDOW - 1) % SPEED_WINDOW;
        long dtRt = sampleRt[newestIdx] - sampleRt[oldestIdx];
        if (dtRt < 3_500L) return;
        long dPos = samplePos[newestIdx] - samplePos[oldestIdx];
        double raw = (double) dPos / (double) dtRt;
        if (raw < MIN_SPEED) raw = MIN_SPEED;
        if (raw > MAX_SPEED) raw = MAX_SPEED;

        // Deadband around 1.0x scales with 1s HTTP Date quantization uncertainty (1100ms / dtRt)
        double deadband = Math.max(NORMAL_SPEED_DEADBAND, 1100.0 / (double) dtRt);
        if (Math.abs(raw - 1.0) <= deadband) {
            speed = 1.0f;
        } else {
            speed = (float) raw;
        }
    }
}
