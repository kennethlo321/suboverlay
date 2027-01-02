package com.suboverlay;

import static org.junit.Assert.*;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.Test;

/**
 * Unit tests for wrong/bogus MediaSession and server duration handling,
 * placeholder artist/album tags, server-side confirmation rules, device-priority
 * session matching, and Other Players auto-recovery.
 */
public class DurationHandlingTest {

    private static Info infoWithTextSubtitle(String title, long mediaSourceDur, long itemDur) {
        Info info = new Info();
        info.title = title;
        info.itemId = "item-1";
        info.mediaSourceDuration = mediaSourceDur;
        info.itemDuration = itemDur;
        Emby.Subtitle srt = new Emby.Subtitle();
        srt.index = 2;
        srt.language = "chi";
        srt.codec = "subrip";
        srt.text = true;
        info.tracks.add(srt);
        return info;
    }

    private static Info infoWithoutTextSubtitle(String title, long mediaSourceDur, long itemDur, boolean withImageTrack) {
        Info info = new Info();
        info.title = title;
        info.itemId = "item-2";
        info.mediaSourceDuration = mediaSourceDur;
        info.itemDuration = itemDur;
        if (withImageTrack) {
            Emby.Subtitle pgs = new Emby.Subtitle();
            pgs.index = 3;
            pgs.language = "chi";
            pgs.codec = "pgssub";
            pgs.text = false;
            info.imageTracks.add(pgs);
        }
        return info;
    }

    @Test
    public void bogus40sMediaSessionDurationForRealMovieWithSubtitles() throws Exception {
        long realMovieMs = 8_976_900L; // 8976.9s
        long bogusSessionMs = 40_000L;

        // 1. Signed-in server platform must NOT skip before querying the server even when
        //    MediaSession reports 40s, artist="undefined", album="undefined", track=1.
        assertFalse(CaptionService.shouldSkipMedia(
                bogusSessionMs, 0L, 1L, "undefined", "undefined", true));

        // 2. Server session matching succeeds despite bogus 40s MediaSession duration,
        //    and prefers the session currently playing on THIS device over another device.
        JSONObject otherDevice = new JSONObject()
                .put("UserId", "u1")
                .put("Client", "Emby Web")
                .put("DeviceName", "Living Room Mac")
                .put("NowPlayingItem", new JSONObject()
                        .put("Id", "movie-other")
                        .put("Name", "Dune")
                        .put("Type", "Movie")
                        .put("MediaType", "Video")
                        .put("RunTimeTicks", bogusSessionMs * 10_000L))
                .put("PlayState", new JSONObject().put("MediaSourceId", "src-other"));

        JSONObject thisDevice = new JSONObject()
                .put("UserId", "u1")
                .put("Client", "Emby for Android")
                .put("DeviceName", "AFTKRT")
                .put("NowPlayingItem", new JSONObject()
                        .put("Id", "movie-firetv")
                        .put("Name", "Dune")
                        .put("Type", "Movie")
                        .put("MediaType", "Video")
                        .put("RunTimeTicks", realMovieMs * 10_000L))
                .put("PlayState", new JSONObject()
                        .put("MediaSourceId", "src-firetv")
                        .put("SubtitleStreamIndex", 2));

        JSONArray sessions = new JSONArray().put(otherDevice).put(thisDevice);
        Emby.Playing matched = MediaClient.parsePlayingSessions(
                sessions, "u1", "Dune", bogusSessionMs, false, "AFTKRT", "Fire TV");
        assertNotNull(matched);
        assertEquals("movie-firetv", matched.itemId);
        assertEquals("src-firetv", matched.sourceId);
        assertFalse(matched.music);

        // 3. Reliable duration prefers MediaSource RunTimeTicks over bogus MediaSession duration.
        long resolved = Info.resolveReliableDurationMs(
                realMovieMs, realMovieMs, bogusSessionMs, 139_000L, 8_950_000L);
        assertEquals(realMovieMs, resolved);

        // 4. Server item with text subtitle is displayed normally.
        Info movie = infoWithTextSubtitle("Dune", realMovieMs, realMovieMs);
        assertFalse(CaptionService.shouldSkipServerItem(false, movie, resolved));
    }

    @Test
    public void serverDurationAlsoBogus40sStillDisplaysAndClearsUntrustedDuration() {
        long bogus40s = 40_000L;
        Info movie = infoWithTextSubtitle("Dune", bogus40s, bogus40s);

        // Has text subtitle -> must NOT skip even when server also reports 40s.
        assertFalse(CaptionService.shouldSkipServerItem(false, movie, bogus40s));

        // Once playback position exceeds 40s, all 40s sources become untrusted -> 0 (unknown).
        assertEquals(0L, Info.resolveReliableDurationMs(bogus40s, bogus40s, bogus40s, 139_000L, 0L));

        // Even at pos=0, once text subtitle cues end at 8950s, all 40s sources become untrusted -> 0.
        List<Srt.Cue> movieCues = Arrays.asList(
                new Srt.Cue(12_000L, 15_000L, "Opening line"),
                new Srt.Cue(8_945_000L, 8_950_000L, "Ending line"));
        long lastEnd = Info.lastCueEndMs(movieCues);
        assertEquals(8_950_000L, lastEnd);
        long resolvedAfterCues = Info.resolveReliableDurationMs(bogus40s, bogus40s, bogus40s, 0L, lastEnd);
        assertEquals(0L, resolvedAfterCues);

        // Unknown duration (0) must not reject online subtitles or trigger cueSpanPlausible rejection.
        assertTrue(OnlineSubtitles.matchesDuration(resolvedAfterCues, 8_950_000L));
        assertTrue(CaptionService.cueSpanPlausible(resolvedAfterCues, movieCues));
    }

    @Test
    public void durationSourcePrecedenceAndFallback() {
        // Priority: active MediaSource > Item > MediaSession.
        assertEquals(7_200_000L, Info.resolveReliableDurationMs(7_200_000L, 7_100_000L, 7_000_000L, 60_000L, 0L));

        // MediaSource untrusted (< position) -> falls through to Item.
        assertEquals(7_100_000L, Info.resolveReliableDurationMs(40_000L, 7_100_000L, 40_000L, 139_000L, 0L));

        // MediaSource & Item untrusted (< last subtitle end) -> falls through to MediaSession.
        assertEquals(7_000_000L, Info.resolveReliableDurationMs(40_000L, 40_000L, 7_000_000L, 10_000L, 500_000L));

        // All untrusted -> 0 (unknown).
        assertEquals(0L, Info.resolveReliableDurationMs(40_000L, 40_000L, 40_000L, 10_000L, 500_000L));
    }

    @Test
    public void true40sShortClipWithoutSubtitlesIsSkippedNoOnlineOrAi() {
        Info clipNoSubs = infoWithoutTextSubtitle("Short Promo", 40_000L, 40_000L, false);
        assertTrue(CaptionService.shouldSkipServerItem(false, clipNoSubs, 40_000L));

        // Only image subtitles (no text subtitle) and <3 min -> still skipped.
        Info clipImageOnly = infoWithoutTextSubtitle("Short Promo PGS", 40_000L, 40_000L, true);
        assertTrue(CaptionService.shouldSkipServerItem(false, clipImageOnly, 40_000L));
    }

    @Test
    public void true40sShortClipWithTextSubtitlesIsDisplayed() {
        Info clipWithSrt = infoWithTextSubtitle("Short Film", 40_000L, 40_000L);
        assertFalse(CaptionService.shouldSkipServerItem(false, clipWithSrt, 40_000L));
    }

    @Test
    public void musicAndMusicVideoAreSkippedEvenWithSubtitles() throws Exception {
        JSONObject audioItem = new JSONObject().put("MediaType", "Audio").put("Type", "Audio");
        JSONObject musicVideoItem = new JSONObject().put("MediaType", "Video").put("Type", "MusicVideo");
        JSONObject movieItem = new JSONObject().put("MediaType", "Video").put("Type", "Movie");

        assertTrue(MediaClient.isMusicOrMusicVideo(audioItem));
        assertTrue(MediaClient.isMusicOrMusicVideo(musicVideoItem));
        assertFalse(MediaClient.isMusicOrMusicVideo(movieItem));

        // parsePlayingSessions marks MusicVideo as music=true.
        JSONArray sessions = new JSONArray().put(new JSONObject()
                .put("UserId", "u1")
                .put("Client", "Emby for Android")
                .put("DeviceName", "AFTKRT")
                .put("NowPlayingItem", new JSONObject()
                        .put("Id", "mv-1")
                        .put("Name", "Concert MV")
                        .put("Type", "MusicVideo")
                        .put("MediaType", "Video")
                        .put("RunTimeTicks", 240_000L * 10_000L)));
        Emby.Playing matched = MediaClient.parsePlayingSessions(
                sessions, "u1", "Concert MV", 240_000L, false, "AFTKRT", "Fire TV");
        assertNotNull(matched);
        assertTrue(matched.music);

        // Server says music/music video -> skip even if text subtitles exist and duration > 3 min.
        Info mvWithSrt = infoWithTextSubtitle("Concert MV", 240_000L, 240_000L);
        assertTrue(CaptionService.shouldSkipServerItem(true, mvWithSrt, 240_000L));
    }

    @Test
    public void otherPlayersAutoRecoversWhenPositionExceedsBogusDuration() {
        long bogus40s = 40_000L;

        // At 10s (< 40s < 3 min): Other Players skips and keeps 5s low-frequency recheck active.
        assertTrue(CaptionService.shouldSkipMedia(bogus40s, 10_000L, 1L, "undefined", "undefined", false));
        assertTrue(CaptionService.shouldScheduleDurationSkipRecheck(
                true, true, false, false, bogus40s, 10_000L));

        // Once playback reaches 139s (> 40s): duration is treated as unknown (0), skip clears,
        // and recheck stops so normal subtitle lookup starts automatically.
        assertEquals(0L, Info.resolveReliableDurationMs(0L, 0L, bogus40s, 139_000L, 0L));
        assertFalse(CaptionService.shouldSkipMedia(bogus40s, 139_000L, 1L, "undefined", "undefined", false));
        assertFalse(CaptionService.shouldScheduleDurationSkipRecheck(
                true, true, false, false, bogus40s, 139_000L));

        // When playback stops or screen turns off, duration-skip recheck is canceled.
        assertFalse(CaptionService.shouldScheduleDurationSkipRecheck(
                false, true, false, false, bogus40s, 10_000L));
        assertFalse(CaptionService.shouldScheduleDurationSkipRecheck(
                true, true, false, true, bogus40s, 10_000L));
    }

    @Test
    public void placeholderArtistAndAlbumTagsDoNotClassifyAsMusic() {
        assertFalse(CaptionService.isValidMediaTag(null));
        assertFalse(CaptionService.isValidMediaTag(""));
        assertFalse(CaptionService.isValidMediaTag("   "));
        assertFalse(CaptionService.isValidMediaTag("undefined"));
        assertFalse(CaptionService.isValidMediaTag("UNDEFINED"));
        assertFalse(CaptionService.isValidMediaTag("null"));
        assertFalse(CaptionService.isValidMediaTag("Null"));
        assertFalse(CaptionService.isValidMediaTag("unknown"));
        assertFalse(CaptionService.isValidMediaTag("Unknown"));
        assertTrue(CaptionService.isValidMediaTag("Hans Zimmer"));

        // 5-minute video (< 10 min music threshold) with trackNumber=1:
        // placeholder artist/album must NOT classify as music.
        long fiveMinMs = 300_000L;
        assertFalse(CaptionService.shouldSkipMedia(fiveMinMs, 5_000L, 1L, "undefined", "undefined", false));
        assertFalse(CaptionService.shouldSkipMedia(fiveMinMs, 5_000L, 1L, "NULL", "Unknown", false));
        assertFalse(CaptionService.shouldSkipMedia(fiveMinMs, 5_000L, 1L, "  ", "undefined", false));

        // Real artist + real album + trackNumber=1 under 10 min -> still classified as music.
        assertTrue(CaptionService.shouldSkipMedia(fiveMinMs, 5_000L, 1L, "Hans Zimmer", "Dune OST", false));
    }

    @Test
    public void emptyCuesReturnsZeroLastEnd() {
        assertEquals(0L, Info.lastCueEndMs(null));
        assertEquals(0L, Info.lastCueEndMs(Collections.emptyList()));
    }

    @Test
    public void clamped40sPolledStateUsesRawCallbackPosition147sAndAdvances() {
        Clock clock = new Clock(0L);
        long bogus40s = 40_000L;
        long t0 = 50_000L;
        long nowRt = 53_000L; // 3 seconds later

        // Android MediaController.getPlaybackState() clamped position at 40s
        CaptionService.StateSample polledClamped = new CaptionService.StateSample(
                android.media.session.PlaybackState.STATE_PLAYING, bogus40s, nowRt, 1.0f);
        // Callback.onPlaybackStateChanged(state) received real unclamped 147s at t0
        CaptionService.StateSample rawCallback = new CaptionService.StateSample(
                android.media.session.PlaybackState.STATE_PLAYING, 147_000L, t0, 1.0f);

        CaptionService.PlaybackReading r = CaptionService.resolvePlaybackPosition(
                clock, false, null, polledClamped, rawCallback, bogus40s, 8_976_900L, nowRt);
        assertTrue(r.valid);
        assertTrue(r.moving);
        assertTrue(r.usedRawState);
        assertFalse(r.usedServerClock);
        assertEquals(150_000L, r.positionMs); // 147s + 3s * 1.0x
    }

    @Test
    public void rawCallbackHandlesPauseSeekAndPlaybackSpeed() {
        Clock clock = new Clock(0L);
        long bogus40s = 40_000L;
        CaptionService.StateSample polledClamped = new CaptionService.StateSample(
                android.media.session.PlaybackState.STATE_PLAYING, bogus40s, 10_000L, 1.0f);

        // 1.5x speed from 147s over 4s -> 153s
        CaptionService.StateSample fastRaw = new CaptionService.StateSample(
                android.media.session.PlaybackState.STATE_PLAYING, 147_000L, 10_000L, 1.5f);
        CaptionService.PlaybackReading fastReading = CaptionService.resolvePlaybackPosition(
                clock, false, null, polledClamped, fastRaw, bogus40s, 8_976_900L, 14_000L);
        assertTrue(fastReading.valid);
        assertTrue(fastReading.moving);
        assertEquals(1.5f, fastReading.speed, 0.001f);
        assertEquals(153_000L, fastReading.positionMs);

        // Pause at 153s -> freezes at 153s even 10s later
        CaptionService.StateSample pausedRaw = new CaptionService.StateSample(
                android.media.session.PlaybackState.STATE_PAUSED, 153_000L, 14_000L, 0f);
        CaptionService.PlaybackReading paused1 = CaptionService.resolvePlaybackPosition(
                clock, false, null, polledClamped, pausedRaw, bogus40s, 8_976_900L, 14_500L);
        CaptionService.PlaybackReading paused2 = CaptionService.resolvePlaybackPosition(
                clock, false, null, polledClamped, pausedRaw, bogus40s, 8_976_900L, 24_000L);
        assertTrue(paused1.valid);
        assertFalse(paused1.moving);
        assertEquals(153_000L, paused1.positionMs);
        assertEquals(153_000L, paused2.positionMs);

        // Seek to 600s while paused -> jumps immediately to 600s
        CaptionService.StateSample seekPausedRaw = new CaptionService.StateSample(
                android.media.session.PlaybackState.STATE_PAUSED, 600_000L, 25_000L, 0f);
        CaptionService.PlaybackReading seekPaused = CaptionService.resolvePlaybackPosition(
                clock, false, null, polledClamped, seekPausedRaw, bogus40s, 8_976_900L, 26_000L);
        assertTrue(seekPaused.valid);
        assertFalse(seekPaused.moving);
        assertEquals(600_000L, seekPaused.positionMs);

        // Resume at 2.0x speed from 600s over 5s -> 610s
        CaptionService.StateSample resume2x = new CaptionService.StateSample(
                android.media.session.PlaybackState.STATE_PLAYING, 600_000L, 27_000L, 2.0f);
        CaptionService.PlaybackReading resumed = CaptionService.resolvePlaybackPosition(
                clock, false, null, polledClamped, resume2x, bogus40s, 8_976_900L, 32_000L);
        assertTrue(resumed.valid);
        assertTrue(resumed.moving);
        assertEquals(2.0f, resumed.speed, 0.001f);
        assertEquals(610_000L, resumed.positionMs);
    }

    @Test
    public void midPlaybackStartWithoutCallbackUsesServerClockOrHidesForOtherPlayers() {
        Clock clock = new Clock(0L);
        long bogus40s = 40_000L;
        CaptionService.StateSample polledClamped = new CaptionService.StateSample(
                android.media.session.PlaybackState.STATE_PLAYING, bogus40s, 50_000L, 1.0f);

        // Signed-in server platform, no callback yet, polled clamped at 40s -> enables serverClock
        assertTrue(CaptionService.shouldUseServerClockWhenActive("com.mb.android", bogus40s, false, bogus40s));

        ServerClock srvClock = new ServerClock();
        // Before serverClock receives first poll -> valid=false (never show wrong 40s caption)
        CaptionService.PlaybackReading beforePoll = CaptionService.resolvePlaybackPosition(
                clock, true, srvClock, polledClamped, null, bogus40s, 8_976_900L, 50_000L);
        assertFalse(beforePoll.valid);

        // Server poll reports real 147s -> shows 149s after 2s
        srvClock.onPoll(147_000L, false, 1.0f, 50_000L);
        CaptionService.PlaybackReading fromServer = CaptionService.resolvePlaybackPosition(
                clock, true, srvClock, polledClamped, null, bogus40s, 8_976_900L, 52_000L);
        assertTrue(fromServer.valid);
        assertTrue(fromServer.usedServerClock);
        assertEquals(149_000L, fromServer.positionMs);

        // As soon as a real callback arrives -> immediately switches off serverClock back to raw state
        assertFalse(CaptionService.shouldUseServerClockWhenActive("com.mb.android", bogus40s, true, bogus40s));

        // Other Players (serverClockMode=false), no callback yet, polled clamped -> valid=false (no wrong subtitle)
        CaptionService.PlaybackReading otherWaiting = CaptionService.resolvePlaybackPosition(
                clock, false, null, polledClamped, null, bogus40s, 0L, 50_000L);
        assertFalse(otherWaiting.valid);
    }

    @Test
    public void normalVideoWithAccurateDurationBehavesIdenticallyToBefore() {
        Clock clock = new Clock(Clock.LATE);
        long movie2h = 7_200_000L;
        long nowRt = 60_000L;
        CaptionService.StateSample polled = new CaptionService.StateSample(
                android.media.session.PlaybackState.STATE_PLAYING, 147_000L, nowRt, 1.0f);
        CaptionService.StateSample olderRaw = new CaptionService.StateSample(
                android.media.session.PlaybackState.STATE_PLAYING, 145_000L, 58_000L, 1.0f);

        assertFalse(CaptionService.shouldUseRawCallbackState(movie2h, polled, olderRaw, movie2h, nowRt));
        assertFalse(CaptionService.shouldUseServerClockWhenActive("com.mb.android", movie2h, false, 147_000L));

        CaptionService.PlaybackReading r = CaptionService.resolvePlaybackPosition(
                clock, false, null, polled, olderRaw, movie2h, movie2h, nowRt);
        assertTrue(r.valid);
        assertTrue(r.moving);
        assertFalse(r.usedRawState);
        assertFalse(r.usedServerClock);
        assertEquals(147_000L + Clock.LATE, r.positionMs);
    }

    @Test
    public void trustworthyDurationMismatchNeverPicksAnotherEpisode() throws Exception {
        JSONArray sessions = new JSONArray().put(new JSONObject()
                .put("UserId", "me")
                .put("Client", "Emby for Android")
                .put("DeviceName", "AFTKRT")
                .put("NowPlayingItem", new JSONObject()
                        .put("Id", "ep1")
                        .put("Name", "Episode 1")
                        .put("SeriesName", "Show")
                        .put("Type", "Episode")
                        .put("MediaType", "Video")
                        .put("RunTimeTicks", 3000L * 10_000_000L)));

        // Trustworthy 3600s duration for Episode 10 must NOT match Episode 1 (3000s),
        // even on the same device.
        assertNull(MediaClient.parsePlayingSessions(
                sessions, "me", "S1:E10 - Episode 10|Show", 3_600_000L, true, "AFTKRT", "Fire TV"));
        assertNull(MediaClient.parseStrictTitlePlaying(
                sessions, "me", "S1:E10 - Episode 10|Show", 3_600_000L, "AFTKRT", "Fire TV"));
    }
}
