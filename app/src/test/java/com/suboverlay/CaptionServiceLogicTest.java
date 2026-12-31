package com.suboverlay;

import static org.junit.Assert.*;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import org.junit.Test;

/** Unit tests for CaptionService session resync, AI-first online fallback, and online candidate gating. */
public class CaptionServiceLogicTest {

    @Test public void resyncBackoffIsBounded() {
        assertEquals(1500L, CaptionService.nextResyncDelay(0));
        assertEquals(3000L, CaptionService.nextResyncDelay(1));
        assertEquals(5000L, CaptionService.nextResyncDelay(2));
        assertEquals(-1L, CaptionService.nextResyncDelay(3));
        assertEquals(-1L, CaptionService.nextResyncDelay(-1));
    }

    @Test public void aiFirstStillAllowsOnlineFallbackEvenWithLegacyPrefFalse() {
        assertTrue(CaptionService.shouldUseOnline("ai_first", false));
        assertTrue(CaptionService.shouldUseOnline("ai_first", true));
        assertTrue(CaptionService.shouldUseOnline("auto", true));
        assertFalse(CaptionService.shouldUseOnline("auto", false));
        assertTrue(CaptionService.shouldUseOnline("online_first", true));
    }

    @Test public void unsyncedOnlineRejectedInSingleLanguageModeWhenReferenceExists() {
        // Single-language mode (requireSync=false) with embedded ref subtitle (hasRefCues=true):
        // if FFsubsync failed (synced=false), auto-picked online candidate must be rejected.
        assertFalse(CaptionService.acceptOnlineCandidate(false, false, true, false));
        assertTrue(CaptionService.acceptOnlineCandidate(false, false, true, true));

        // No embedded reference subtitle: auto-picked online candidate is allowed.
        assertTrue(CaptionService.acceptOnlineCandidate(false, false, false, false));

        // Manual user pick is always allowed even if sync did not converge.
        assertTrue(CaptionService.acceptOnlineCandidate(true, false, true, false));
    }

    @Test public void cueSpanRejectsShortMismatchedSubtitlesForLongMovie() {
        long movie61Min = 61L * 60_000L;
        List<Srt.Cue> short15Min = Arrays.asList(
                new Srt.Cue(1000L, 4000L, "Line 1"),
                new Srt.Cue(890_000L, 900_000L, "End at 15 min"));
        assertFalse(CaptionService.cueSpanPlausible(movie61Min, short15Min));

        List<Srt.Cue> matching58Min = Arrays.asList(
                new Srt.Cue(1000L, 4000L, "Line 1"),
                new Srt.Cue(3_470_000L, 3_480_000L, "End at 58 min"));
        assertTrue(CaptionService.cueSpanPlausible(movie61Min, matching58Min));

        // Unknown duration does not reject
        assertTrue(CaptionService.cueSpanPlausible(0L, short15Min));
        assertTrue(CaptionService.cueSpanPlausible(movie61Min, Collections.emptyList()));
    }

    @Test public void cueSpanEnforces106PercentPlus60SecondsUpperBoundAnd40PercentLowerBound() {
        // The Lion King 1994 = 89 min -> maxEnd = round(89m * 1.06) + 60s = 5_720_400 ms (95.34 min)
        long lionKing1994 = 89L * 60_000L;
        long maxAllowed = Math.round(lionKing1994 * 1.06) + 60_000L;
        long minAllowed = Math.round(lionKing1994 * 0.40);

        assertTrue(CaptionService.cueSpanPlausible(lionKing1994,
                Collections.singletonList(new Srt.Cue(1000L, maxAllowed, "At upper bound"))));
        assertFalse(CaptionService.cueSpanPlausible(lionKing1994,
                Collections.singletonList(new Srt.Cue(1000L, maxAllowed + 1L, "Over upper bound"))));

        // 2019 Lion King subtitle ending at ~112 min must be rejected for 89-min 1994 movie
        assertFalse(CaptionService.cueSpanPlausible(lionKing1994,
                Collections.singletonList(new Srt.Cue(1000L, 112L * 60_000L, "2019 remake sub"))));

        // Lower bound 0.40 unchanged
        assertTrue(CaptionService.cueSpanPlausible(lionKing1994,
                Collections.singletonList(new Srt.Cue(1000L, minAllowed, "At lower bound"))));
        assertFalse(CaptionService.cueSpanPlausible(lionKing1994,
                Collections.singletonList(new Srt.Cue(1000L, minAllowed - 1L, "Under lower bound"))));

        // Dune 1984 (136 min) rejects Dune 2021 subtitle ending at 150 min
        long dune1984 = 136L * 60_000L;
        assertFalse(CaptionService.cueSpanPlausible(dune1984,
                Collections.singletonList(new Srt.Cue(1000L, 150L * 60_000L, "2021 Dune sub"))));
    }

    @Test public void foregroundPersistenceStaysOnForTvWhileEnabledAndConnectedAndPlaybackOnlyForPhone() {
        // TV idle (no video yet): stay in foreground
        assertTrue(CaptionService.shouldKeepForeground(true, true, true, false));
        // TV playback stopped (videoActive=false): stay in foreground
        assertTrue(CaptionService.shouldKeepForeground(true, true, true, false));
        // TV screen off (still enabled & connected): stay in foreground
        assertTrue(CaptionService.shouldKeepForeground(true, true, true, false));
        assertTrue(CaptionService.shouldKeepForeground(true, true, true, true));
        // TV Floating Subtitles turned OFF or listener disconnected: leave foreground
        assertFalse(CaptionService.shouldKeepForeground(true, false, true, false));
        assertFalse(CaptionService.shouldKeepForeground(true, false, true, true));
        assertFalse(CaptionService.shouldKeepForeground(true, true, false, false));
        assertFalse(CaptionService.shouldKeepForeground(true, true, false, true));

        // Phone / tablet idle: do not stay in foreground
        assertFalse(CaptionService.shouldKeepForeground(false, true, true, false));
        // Phone / tablet playing video: stay in foreground
        assertTrue(CaptionService.shouldKeepForeground(false, true, true, true));
        // Phone / tablet playback stopped: leave foreground
        assertFalse(CaptionService.shouldKeepForeground(false, true, true, false));
        // Phone / tablet OFF or disconnected: leave foreground
        assertFalse(CaptionService.shouldKeepForeground(false, false, true, true));
        assertFalse(CaptionService.shouldKeepForeground(false, true, false, true));
    }

    @Test public void deferAiDecisionMatchesOnlineCacheAndNetworkRules() {
        assertEquals(20_000L, CaptionService.AUTO_ONLINE_BUDGET_MS);
        // Online eligible + main needs AI + no local AI cache + online -> defer AI
        assertTrue(CaptionService.shouldDeferAiForOnlineSearch(true, true, false, true));
        // Local AI cache exists -> display cache immediately without waiting
        assertFalse(CaptionService.shouldDeferAiForOnlineSearch(true, true, true, true));
        // Offline -> start AI immediately without waiting
        assertFalse(CaptionService.shouldDeferAiForOnlineSearch(true, true, false, false));
        // Cannot search online (ai_first, manual pick, unresolvable local title, or main track exists) -> no wait
        assertFalse(CaptionService.shouldDeferAiForOnlineSearch(false, true, false, true));
        // Main does not need AI (already has main language or no AI key) -> no wait
        assertFalse(CaptionService.shouldDeferAiForOnlineSearch(true, false, false, true));
    }

    @Test public void onlineWaitGateOnlineSuccessStartsZeroAiCalls() {
        int currentLoad = 7;
        int[] aiCalls = { 0 };
        CaptionService.OnlineWaitGate gate = new CaptionService.OnlineWaitGate(currentLoad);

        assertTrue(gate.isWaiting(currentLoad));
        assertTrue(gate.tryAdoptOnline(currentLoad));
        assertEquals(CaptionService.OnlineWaitGate.State.ADOPTED_ONLINE, gate.state());
        assertFalse(gate.isWaiting(currentLoad));

        // Subsequent timeout or failure callback must never start AI
        if (gate.onTimeout(currentLoad)) aiCalls[0]++;
        if (gate.onOnlineFailed(currentLoad)) aiCalls[0]++;
        assertEquals(0, aiCalls[0]);
    }

    @Test public void onlineWaitGateOnlineFailureStartsAiImmediately() {
        int currentLoad = 12;
        int[] aiCalls = { 0 };
        CaptionService.OnlineWaitGate gate = new CaptionService.OnlineWaitGate(currentLoad);

        if (gate.onOnlineFailed(currentLoad)) aiCalls[0]++;
        assertEquals(1, aiCalls[0]);
        assertEquals(CaptionService.OnlineWaitGate.State.STARTED_AI, gate.state());

        // Later timeout or late online arrival cannot trigger AI again or adopt online
        if (gate.onTimeout(currentLoad)) aiCalls[0]++;
        assertFalse(gate.tryAdoptOnline(currentLoad));
        assertEquals(1, aiCalls[0]);
    }

    @Test public void onlineWaitGateTimeoutStartsAiAndDiscardsLateOnlineResult() {
        int currentLoad = 21;
        int[] aiCalls = { 0 };
        int[] onlineAdopted = { 0 };
        CaptionService.OnlineWaitGate gate = new CaptionService.OnlineWaitGate(currentLoad, 20_000L);
        assertEquals(20_000L, gate.budgetMs);

        // 20s timeout fires -> AI starts immediately
        if (gate.onTimeout(currentLoad)) aiCalls[0]++;
        assertEquals(1, aiCalls[0]);
        assertEquals(CaptionService.OnlineWaitGate.State.STARTED_AI, gate.state());

        // Late online result arrives after timeout -> must be discarded
        assertFalse(gate.isWaiting(currentLoad));
        if (gate.tryAdoptOnline(currentLoad)) onlineAdopted[0]++;
        assertEquals(0, onlineAdopted[0]);
        // Duplicate failure callback after timeout must not start AI twice
        if (gate.onOnlineFailed(currentLoad)) aiCalls[0]++;
        assertEquals(1, aiCalls[0]);
    }

    @Test public void onlineWaitGateVideoSwitchCancelsAndBlocksOldResults() {
        int oldLoad = 30;
        int newLoad = 31;
        int[] aiCalls = { 0 };
        int[] onlineAdopted = { 0 };
        CaptionService.OnlineWaitGate gate = new CaptionService.OnlineWaitGate(oldLoad);

        // Video switches: forget() cancels gate and increments load
        gate.cancel();
        assertEquals(CaptionService.OnlineWaitGate.State.CANCELLED, gate.state());
        assertFalse(gate.isWaiting(oldLoad));
        assertFalse(gate.isWaiting(newLoad));

        if (gate.tryAdoptOnline(oldLoad)) onlineAdopted[0]++;
        if (gate.tryAdoptOnline(newLoad)) onlineAdopted[0]++;
        if (gate.onOnlineFailed(oldLoad)) aiCalls[0]++;
        if (gate.onTimeout(oldLoad)) aiCalls[0]++;
        assertEquals(0, onlineAdopted[0]);
        assertEquals(0, aiCalls[0]);

        // Even without explicit cancel(), a load generation mismatch blocks adoption/AI
        CaptionService.OnlineWaitGate staleGate = new CaptionService.OnlineWaitGate(oldLoad);
        assertFalse(staleGate.isWaiting(newLoad));
        assertFalse(staleGate.tryAdoptOnline(newLoad));
        assertFalse(staleGate.onOnlineFailed(newLoad));
        assertFalse(staleGate.onTimeout(newLoad));
    }

    @Test public void hasValidAiCacheDetectsPopulatedMatchingCacheOnly() throws Exception {
        java.io.File dir = java.nio.file.Files.createTempDirectory("suboverlay_ai_cache_test").toFile();
        try {
            java.io.File missing = new java.io.File(dir, "missing.json");
            assertFalse(CaptionService.hasValidAiCache(missing, 10));

            java.io.File emptyLines = new java.io.File(dir, "empty.json");
            java.nio.file.Files.write(emptyLines.toPath(),
                    "{\"count\":10,\"lines\":{}}".getBytes(java.nio.charset.StandardCharsets.UTF_8));
            assertFalse(CaptionService.hasValidAiCache(emptyLines, 10));

            java.io.File wrongCount = new java.io.File(dir, "wrong_count.json");
            java.nio.file.Files.write(wrongCount.toPath(),
                    "{\"count\":9,\"lines\":{\"0\":\"你好\"}}".getBytes(java.nio.charset.StandardCharsets.UTF_8));
            assertFalse(CaptionService.hasValidAiCache(wrongCount, 10));

            java.io.File valid = new java.io.File(dir, "valid.json");
            java.nio.file.Files.write(valid.toPath(),
                    "{\"count\":10,\"lines\":{\"0\":\"你好\"}}".getBytes(java.nio.charset.StandardCharsets.UTF_8));
            assertTrue(CaptionService.hasValidAiCache(valid, 10));
        } finally {
            java.io.File[] files = dir.listFiles();
            if (files != null) for (java.io.File f : files) f.delete();
            dir.delete();
        }
    }
}
