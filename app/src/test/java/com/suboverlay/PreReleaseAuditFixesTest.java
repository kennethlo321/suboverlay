package com.suboverlay;

import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

/**
 * Unit tests for the 5 pre-release 1.1.4 audit fixes:
 * 1) Kodi.matchesMediaSession word-boundary/length limits + episode playback state guard.
 * 2) Stremio.LibraryEntry metadata, strict 10-min series recency, year/recency disambiguation, Cinemeta cache.
 * 3) Plex.matchStrictCatalog and matchSessions(strict=true) same-guid cross-library disambiguation.
 * 4) CaptionService.queryMultiPlatform built-in recent()/lastTry fallback restoration.
 * 5) Info.resolveReliableDurationMs subtitle cue threshold (>=60s & >=5 cues) and +2s position tolerance.
 */
public class PreReleaseAuditFixesTest {

    @Before
    public void setUp() {
        Stremio.clearCache();
    }

    @After
    public void tearDown() {
        Stremio.clearCache();
    }

    // ---- 1. Kodi.matchesMediaSession ----

    @Test
    public void kodiRejectsShortSubstringFalsePositivesLikeItAndUpAgainstSittingDucks() throws Exception {
        JSONObject kodiIt = new JSONObject().put("type", "movie").put("title", "It");
        JSONObject kodiUp = new JSONObject().put("type", "movie").put("title", "Up");
        MediaClient.SessionState props = new MediaClient.SessionState(true, false, 600_000L, 5_400_000L, 0L);

        assertFalse(Kodi.matchesMediaSession("Sitting Ducks", kodiIt, props, 10_000L, false, false));
        assertFalse(Kodi.matchesMediaSession("Sitting Ducks", kodiUp, props, 10_000L, false, false));
        // Short single-word prefix (< 6 letters, < 2 words) must also be rejected
        assertFalse(Kodi.matchesMediaSession("It Chapter Two", kodiIt, props, 10_000L, false, false));
        assertFalse(Kodi.matchesMediaSession("Up in the Air", kodiUp, props, 10_000L, false, false));
        // Exact normalized match still works even for short titles
        assertTrue(Kodi.matchesMediaSession("It", kodiIt, props, 0L, false, false));
        assertTrue(Kodi.matchesMediaSession("Up", kodiUp, props, 0L, false, false));
    }

    @Test
    public void kodiAcceptsWordBoundaryPrefixWithMinWordsLettersOrCjk() {
        assertTrue(Kodi.isSafeNormTitleMatch("breaking bad", "breaking bad special"));
        assertTrue(Kodi.isSafeNormTitleMatch("inception", "inception extended"));
        assertTrue(Kodi.isSafeNormTitleMatch("千與千尋", "千與千尋 國語"));
        assertFalse(Kodi.isSafeNormTitleMatch("進擊", "進擊 的巨人"));
        assertFalse(Kodi.isSafeNormTitleMatch("dune", "dune part two"));
        assertFalse(Kodi.isSafeNormTitleMatch("sit", "sitting ducks"));
    }

    @Test
    public void kodiEpisodeWithoutSeasonEpisodeOrEpTitleRequiresMatchingStateAnd8sPosition() throws Exception {
        JSONObject kodiEp = new JSONObject()
                .put("type", "episode")
                .put("showtitle", "Breaking Bad")
                .put("title", "Pilot")
                .put("season", 1)
                .put("episode", 1);
        MediaClient.SessionState playingAt120s = new MediaClient.SessionState(true, false, 120_000L, 3_000_000L, 0L);

        // Show title only, no session state -> rejected
        assertFalse(Kodi.matchesMediaSession("Breaking Bad", kodiEp, playingAt120s, 0L, false, false));
        // Show title only, paused mismatch -> rejected
        assertFalse(Kodi.matchesMediaSession("Breaking Bad", kodiEp, playingAt120s, 121_000L, true, true));
        // Show title only, position diff > 8s -> rejected
        assertFalse(Kodi.matchesMediaSession("Breaking Bad", kodiEp, playingAt120s, 100_000L, false, true));
        // Show title only, same play/pause state & within 8s -> accepted
        assertTrue(Kodi.matchesMediaSession("Breaking Bad", kodiEp, playingAt120s, 126_000L, false, true));
        // App provides matching episode title -> accepted even without session state
        assertTrue(Kodi.matchesMediaSession("Breaking Bad|Pilot", kodiEp, playingAt120s, 0L, false, false));
        // App provides matching S/E -> accepted even without session state
        assertTrue(Kodi.matchesMediaSession("Breaking Bad S01E01", kodiEp, playingAt120s, 0L, false, false));
    }

    // ---- 2. Stremio ----

    @Test
    public void stremioSlimLibraryParsesTypeYearLastWatchedAndTimeOffset() throws Exception {
        JSONArray raw = new JSONArray()
                .put(new JSONObject()
                        .put("_id", "tt1160419")
                        .put("name", "Dune")
                        .put("type", "movie")
                        .put("releaseInfo", "2021")
                        .put("state", new JSONObject()
                                .put("video_id", "tt1160419")
                                .put("lastWatched", "2027-01-01T22:20:00.000Z")
                                .put("timeOffset", 420_000L)));
        List<Stremio.LibraryEntry> entries = Stremio.slimLibrary(raw);
        assertEquals(1, entries.size());
        Stremio.LibraryEntry e = entries.get(0);
        assertEquals("movie", e.type);
        assertEquals(2021, e.year);
        assertTrue(e.lastWatchedMs > 0L);
        assertEquals(420_000L, e.timeOffsetMs);
    }

    @Test
    public void stremioStrictSeriesWithoutEpisodeRequires10MinRecencyAndNeverGuessesCinemetaSeries() throws Exception {
        long now = 1_700_000_000_000L;
        Stremio.LibraryEntry recentEp = new Stremio.LibraryEntry(
                "tt0903747", "Breaking Bad", "tt0903747:2:5", "series", 2008, now - 5 * 60_000L, 100_000L);
        Stremio.LibraryEntry staleEp = new Stremio.LibraryEntry(
                "tt0903747", "Breaking Bad", "tt0903747:2:5", "series", 2008, now - 20 * 60_000L, 100_000L);

        // Strict: within 10 minutes -> allowed
        assertEquals(recentEp, Stremio.matchLibraryEntry(
                Collections.singletonList(recentEp), "Breaking Bad", 0L, true, now));
        // Strict: older than 10 minutes -> rejected from library
        assertNull(Stremio.matchLibraryEntry(
                Collections.singletonList(staleEp), "Breaking Bad", 0L, true, now));
        // Official Stremio (non-strict): retains original behavior even when older than 10 minutes
        assertEquals(staleEp, Stremio.matchLibraryEntry(
                Collections.singletonList(staleEp), "Breaking Bad", 0L, false, now));

        // End-to-end playingStrict: stale series in library falls back to Cinemeta;
        // if Cinemeta resolves a series without episode numbers, playingStrict returns null.
        Stremio stremio = new Stremio(
                authKey -> Collections.singletonList(staleEp),
                (prefs, out) -> {
                    out.imdb = "tt0903747";
                    out.name = "Breaking Bad";
                    out.seriesName = "Breaking Bad";
                },
                () -> now);
        stremio.authKey = "test-key";
        assertNull(stremio.playingStrict("Breaking Bad", 0L, "Pixel", "TV"));
    }

    @Test
    public void stremioDisambiguatesSameTitleByYearOrMostRecentLastWatched() {
        long now = 1_700_000_000_000L;
        Stremio.LibraryEntry dune1984 = new Stremio.LibraryEntry(
                "tt0087182", "Dune", "tt0087182", "movie", 1984, now - 120_000L, 0L);
        Stremio.LibraryEntry dune2021 = new Stremio.LibraryEntry(
                "tt1160419", "Dune", "tt1160419", "movie", 2021, now - 10_000L, 0L);
        List<Stremio.LibraryEntry> items = Arrays.asList(dune1984, dune2021);

        assertEquals("tt0087182", Stremio.matchLibraryEntry(items, "Dune (1984)", 0L, true, now).id);
        assertEquals("tt1160419", Stremio.matchLibraryEntry(items, "Dune (2021)", 0L, true, now).id);
        // No year -> picks most recently watched (dune2021)
        assertEquals("tt1160419", Stremio.matchLibraryEntry(items, "Dune", 0L, true, now).id);
    }

    @Test
    public void stremioStrictCachesCinemetaHitsAndMissesFor10Minutes() throws Exception {
        AtomicLong clockMs = new AtomicLong(1_700_000_000_000L);
        AtomicInteger calls = new AtomicInteger(0);
        Stremio stremio = new Stremio(
                authKey -> Collections.emptyList(),
                (prefs, out) -> {
                    calls.incrementAndGet();
                    if ("Inception".equalsIgnoreCase(out.title)) {
                        out.imdb = "tt1375666";
                        out.name = "Inception";
                    }
                },
                clockMs::get);
        stremio.authKey = "test-key";

        // Hit is cached across repeated queries
        Emby.Playing hit1 = stremio.playingStrict("Inception", 8_880_000L, "Pixel", "TV");
        Emby.Playing hit2 = stremio.playingStrict("Inception", 8_880_000L, "Pixel", "TV");
        assertNotNull(hit1);
        assertNotNull(hit2);
        assertEquals("tt1375666", hit1.itemId);
        assertEquals("tt1375666", hit2.itemId);
        assertEquals(1, calls.get());

        // Miss is cached for ~10 minutes
        assertNull(stremio.playingStrict("Nonexistent Private Home Clip", 600_000L, "Pixel", "TV"));
        assertNull(stremio.playingStrict("Nonexistent Private Home Clip", 600_000L, "Pixel", "TV"));
        assertEquals(2, calls.get());

        // After 10 minutes + 1s, miss cache expires and Cinemeta is queried again
        clockMs.addAndGet(Stremio.CINEMETA_MISS_CACHE_TTL_MS + 1_000L);
        assertNull(stremio.playingStrict("Nonexistent Private Home Clip", 600_000L, "Pixel", "TV"));
        assertEquals(3, calls.get());
    }

    // ---- 3. Plex same-guid cross-library disambiguation ----

    @Test
    public void plexMatchStrictCatalogTreatsSameGuidAsSameMovieAndRejectsDifferentGuid() throws Exception {
        JSONArray twoVersions = new JSONArray()
                .put(new JSONObject().put("ratingKey", "101").put("type", "movie").put("title", "Dune")
                        .put("guid", "plex://movie/5d776b59ad5437001f79c6f8").put("duration", 9_300_000L))
                .put(new JSONObject().put("ratingKey", "202").put("type", "movie").put("title", "Dune")
                        .put("guid", "plex://movie/5d776b59ad5437001f79c6f8").put("duration", 9_312_000L));

        // Closest duration wins (202 is 2s away vs 101 is 10s away)
        Emby.Playing closest = Plex.matchStrictCatalog(twoVersions, "Dune", 9_310_000L);
        assertNotNull(closest);
        assertEquals("202", closest.itemId);

        // Untrusted/unknown duration -> picks first
        Emby.Playing first = Plex.matchStrictCatalog(twoVersions, "Dune", 0L);
        assertNotNull(first);
        assertEquals("101", first.itemId);

        // Different guids (e.g. 1984 vs 2021 remake) -> ambiguous -> null
        JSONArray diffGuid = new JSONArray()
                .put(new JSONObject().put("ratingKey", "101").put("type", "movie").put("title", "Dune")
                        .put("guid", "plex://movie/dune1984").put("duration", 8_220_000L))
                .put(new JSONObject().put("ratingKey", "202").put("type", "movie").put("title", "Dune")
                        .put("guid", "plex://movie/dune2021").put("duration", 9_300_000L));
        assertNull(Plex.matchStrictCatalog(diffGuid, "Dune", 0L));
    }

    @Test
    public void plexMatchSessionsStrictTreatsSameGuidAsSameMovieAndRejectsDifferentGuid() throws Exception {
        JSONArray sameGuidSessions = new JSONArray()
                .put(new JSONObject().put("ratingKey", "101").put("type", "movie").put("title", "Dune")
                        .put("guid", "plex://movie/5d776b59ad5437001f79c6f8").put("duration", 9_300_000L))
                .put(new JSONObject().put("ratingKey", "202").put("type", "movie").put("title", "Dune")
                        .put("guid", "plex://movie/5d776b59ad5437001f79c6f8").put("duration", 9_300_000L));

        Emby.Playing same = Plex.matchSessions(sameGuidSessions, "Dune", 9_300_000L, false, true, "Pixel", "TV");
        assertNotNull(same);
        assertEquals("101", same.itemId);

        JSONArray diffGuidSessions = new JSONArray()
                .put(new JSONObject().put("ratingKey", "101").put("type", "movie").put("title", "Dune")
                        .put("guid", "plex://movie/dune1984").put("duration", 9_300_000L))
                .put(new JSONObject().put("ratingKey", "202").put("type", "movie").put("title", "Dune")
                        .put("guid", "plex://movie/dune2021").put("duration", 9_300_000L));
        assertNull(Plex.matchSessions(diffGuidSessions, "Dune", 9_300_000L, false, true, "Pixel", "TV"));
    }

    // ---- 4. Multi-platform built-in fallback restoration ----

    private static final class StubClient implements MediaClient {
        final String id;
        final Emby.Playing recentResult;
        final Emby.Playing lastTryResult;
        int recentCalls;
        int lastTryCalls;

        StubClient(String id, Emby.Playing recentResult, Emby.Playing lastTryResult) {
            this.id = id;
            this.recentResult = recentResult;
            this.lastTryResult = lastTryResult;
        }

        @Override public String platformId() { return id; }
        @Override public Emby.Playing playing(String shown, long duration, boolean lastTry) {
            if (lastTry) {
                lastTryCalls++;
                return lastTryResult;
            }
            return null;
        }
        @Override public Emby.Playing recent(String shown, long duration) {
            recentCalls++;
            return recentResult;
        }
        @Override public Info info(Emby.Playing p) { return new Info(); }
        @Override public String download(String itemId, Emby.Subtitle t) { return ""; }
    }

    @Test
    public void multiPlatformRestoresRecentAndLastTryForBuiltInAppsOnly() {
        Emby.Playing fromRecent = new Emby.Playing();
        fromRecent.itemId = "recent-hit";
        Emby.Playing fromLastTry = new Emby.Playing();
        fromLastTry.itemId = "lasttry-hit";

        StubClient c1 = new StubClient("emby", null, null);
        StubClient c2 = new StubClient("jellyfin", fromRecent, null);
        List<MediaClient> cands = Arrays.asList(c1, c2);

        // Built-in attempt 1 -> no recent()
        CaptionService.MultiPlatformResult r1 = CaptionService.queryMultiPlatform(
                null, "tv.emby.embyatv", cands, "Dune", "", 7_200_000L,
                "AFTKRT", "Fire TV", new AtomicBoolean(false), null, 0L, false, false,
                true, 1, false);
        assertNull(r1.playing);
        assertEquals(0, c1.recentCalls);
        assertEquals(0, c2.recentCalls);

        // Built-in attempt 2 with duration >= 3 min -> calls recent() across candidates
        CaptionService.MultiPlatformResult r2 = CaptionService.queryMultiPlatform(
                null, "tv.emby.embyatv", cands, "Dune", "", 7_200_000L,
                "AFTKRT", "Fire TV", new AtomicBoolean(false), null, 0L, false, false,
                true, 2, false);
        assertNotNull(r2.playing);
        assertEquals("recent-hit", r2.playing.itemId);
        assertEquals(c2, r2.matchedClient);
        assertEquals(1, c1.recentCalls);
        assertEquals(1, c2.recentCalls);

        // Built-in final attempt -> falls back to lastTry when recent() returns null
        StubClient c3 = new StubClient("emby", null, null);
        StubClient c4 = new StubClient("jellyfin", null, fromLastTry);
        CaptionService.MultiPlatformResult rLast = CaptionService.queryMultiPlatform(
                null, "tv.emby.embyatv", Arrays.asList(c3, c4), "Dune", "", 7_200_000L,
                "AFTKRT", "Fire TV", new AtomicBoolean(false), null, 0L, false, false,
                true, 5, true);
        assertNotNull(rLast.playing);
        assertEquals("lasttry-hit", rLast.playing.itemId);
        assertEquals(c4, rLast.matchedClient);
        assertEquals(1, c3.lastTryCalls);
        assertEquals(1, c4.lastTryCalls);

        // Hybrid / user-custom (allowBuiltInFallback = false) -> NEVER calls recent() or lastTry
        StubClient h1 = new StubClient("emby", fromRecent, fromLastTry);
        CaptionService.MultiPlatformResult rHybrid = CaptionService.queryMultiPlatform(
                null, "com.user.custom", Collections.singletonList(h1), "Dune", "", 7_200_000L,
                "AFTKRT", "Fire TV", new AtomicBoolean(false), null, 0L, false, false,
                false, 5, true);
        assertNull(rHybrid.playing);
        assertEquals(0, h1.recentCalls);
        assertEquals(0, h1.lastTryCalls);
    }

    // ---- 5. Duration invalidation by subtitle cues & +2s position tolerance ----

    @Test
    public void trailingAdCueOrMinorOverhangDoesNotInvalidateValidDuration() {
        long movieDur = 7_200_000L; // 2 hours

        // Single ad/copyright cue at 99:59:59 must NOT zero out valid 2h duration
        List<Srt.Cue> withTrailingAd = Arrays.asList(
                new Srt.Cue(10_000L, 14_000L, "Hello"),
                new Srt.Cue(7_190_000L, 7_195_000L, "The End"),
                new Srt.Cue(359_990_000L, 359_999_000L, "Subtitles by Example.com"));
        assertFalse(Info.subtitlesInvalidateDuration(movieDur, withTrailingAd));
        assertEquals(movieDur, Info.resolveReliableDurationMs(movieDur, movieDur, 0L, 60_000L, withTrailingAd));

        // 4 cues past end (< 5) -> still trusted
        List<Srt.Cue> fourPast = Arrays.asList(
                new Srt.Cue(7_210_000L, 7_215_000L, "1"),
                new Srt.Cue(7_220_000L, 7_225_000L, "2"),
                new Srt.Cue(7_230_000L, 7_235_000L, "3"),
                new Srt.Cue(7_300_000L, 7_310_000L, "4"));
        assertFalse(Info.subtitlesInvalidateDuration(movieDur, fourPast));

        // 6 cues overhanging by only 15s (<= 60s) -> still trusted
        List<Srt.Cue> smallOverhang = new ArrayList<>();
        for (int i = 0; i < 6; i++) {
            smallOverhang.add(new Srt.Cue(movieDur + 1_000L + i * 2_000L, movieDur + 2_500L + i * 2_000L, "Credit " + i));
        }
        assertFalse(Info.subtitlesInvalidateDuration(movieDur, smallOverhang));
        assertEquals(movieDur, Info.resolveReliableDurationMs(movieDur, movieDur, 0L, 60_000L, smallOverhang));
    }

    @Test
    public void bogus40sDurationIsInvalidatedByRealMovieCuesAndPositionHas2sTolerance() {
        long bogus40s = 40_000L;
        List<Srt.Cue> realMovieCues = Arrays.asList(
                new Srt.Cue(12_000L, 15_000L, "Line 1"),
                new Srt.Cue(50_000L, 54_000L, "Line 2"),
                new Srt.Cue(90_000L, 94_000L, "Line 3"),
                new Srt.Cue(150_000L, 154_000L, "Line 4"),
                new Srt.Cue(300_000L, 304_000L, "Line 5"),
                new Srt.Cue(8_945_000L, 8_950_000L, "Ending line"));
        assertTrue(Info.subtitlesInvalidateDuration(bogus40s, realMovieCues));
        assertEquals(0L, Info.resolveReliableDurationMs(bogus40s, bogus40s, bogus40s, 0L, realMovieCues));

        // Playback position tolerance: <= duration + 2s is still trusted, > duration + 2s invalidates
        long exactDur = 7_200_000L;
        assertEquals(exactDur, Info.resolveReliableDurationMs(exactDur, 0L, 0L, exactDur + 2_000L, (List<Srt.Cue>) null));
        assertEquals(0L, Info.resolveReliableDurationMs(exactDur, 0L, 0L, exactDur + 2_001L, (List<Srt.Cue>) null));
        // Emby 2.5h movie reported as 40s at 139s playback position -> 0
        assertEquals(0L, Info.resolveReliableDurationMs(bogus40s, bogus40s, bogus40s, 139_000L, 0L));
    }

    // ---- Batch 2: MainActivity launchMode="singleTask" & onNewIntent ----

    @Test
    public void mainActivityManifestUsesSingleTaskAndImplementsOnNewIntent() throws Exception {
        java.io.File cwd = new java.io.File(System.getProperty("user.dir", "."));
        java.io.File appDir = new java.io.File(cwd, "src/main/AndroidManifest.xml").isFile()
                ? cwd : new java.io.File(cwd, "app");
        String manifest = new String(
                java.nio.file.Files.readAllBytes(new java.io.File(appDir, "src/main/AndroidManifest.xml").toPath()),
                java.nio.charset.StandardCharsets.UTF_8);
        int actIdx = manifest.indexOf("android:name=\".MainActivity\"");
        assertTrue("MainActivity entry must exist in AndroidManifest.xml", actIdx >= 0);
        int actEnd = manifest.indexOf("</activity>", actIdx);
        assertTrue("MainActivity closing tag must exist", actEnd > actIdx);
        String actBlock = manifest.substring(actIdx, actEnd);
        assertTrue("MainActivity must declare android:launchMode=\"singleTask\"",
                actBlock.contains("android:launchMode=\"singleTask\""));

        String mainSrc = new String(
                java.nio.file.Files.readAllBytes(
                        new java.io.File(appDir, "src/main/java/com/suboverlay/MainActivity.java").toPath()),
                java.nio.charset.StandardCharsets.UTF_8);
        assertTrue("MainActivity must override onNewIntent", mainSrc.contains("protected void onNewIntent(Intent intent)"));
        assertTrue("MainActivity.onNewIntent must call setIntent(intent)", mainSrc.contains("setIntent(intent);"));
    }
}
