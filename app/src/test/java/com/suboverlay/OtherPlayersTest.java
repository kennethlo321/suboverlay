package com.suboverlay;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/**
 * Unit tests for verified third-party server client mapping, Other Players presets,
 * and GenericMediaClient MediaSession title/episode/year parsing.
 */
public class OtherPlayersTest {

    @Test public void serverThirdPartyClientsMapToExactPlatforms() {
        // Multi-server clients
        assertArrayEquals(new String[] {"plex", "jellyfin", "emby"},
                MediaClient.platformsForPackage("com.edde746.plezy"));
        assertArrayEquals(new String[] {"plex", "jellyfin", "emby"},
                MediaClient.platformsForPackage("com.debpalash.opal"));
        assertArrayEquals(new String[] {"jellyfin", "emby"},
                MediaClient.platformsForPackage("org.moonfin.androidtv"));
        assertArrayEquals(new String[] {"jellyfin", "emby"},
                MediaClient.platformsForPackage("org.moonfin.androidtv.beta"));
        assertArrayEquals(new String[] {"jellyfin", "emby"},
                MediaClient.platformsForPackage("com.jellycine.app"));
        assertArrayEquals(new String[] {"jellyfin", "emby"},
                MediaClient.platformsForPackage("cloud.zerk.play"));
        assertArrayEquals(new String[] {"jellyfin", "emby"},
                MediaClient.platformsForPackage("com.zerkplay"));
        assertArrayEquals(new String[] {"jellyfin", "stremio"},
                MediaClient.platformsForPackage("app.navigator.android"));

        // Jellyfin verified 3rd-party clients
        assertEquals("jellyfin", MediaClient.platformForPackage("com.fredrikburmester.streamyfin"));
        assertEquals("jellyfin", MediaClient.platformForPackage("dev.jdtech.jellyfin"));
        assertEquals("jellyfin", MediaClient.platformForPackage("dev.jdtech.jellyfin.debug"));
        assertEquals("jellyfin", MediaClient.platformForPackage("com.github.damontecres.wholphin"));
        assertEquals("jellyfin", MediaClient.platformForPackage("nl.jknaapen.fladder"));
        assertEquals("jellyfin", MediaClient.platformForPackage("com.litefin.app"));
        assertEquals("jellyfin", MediaClient.platformForPackage("com.hritwik.avoid"));
        assertEquals("jellyfin", MediaClient.platformForPackage("com.makd.afinity"));
        assertEquals("jellyfin", MediaClient.platformForPackage("com.makd.afinity.nightly"));
        assertEquals("jellyfin", MediaClient.platformForPackage("de.paulherter.swiftly"));
        assertEquals("jellyfin", MediaClient.platformForPackage("tv.jellybeam"));
        assertEquals("jellyfin", MediaClient.platformForPackage("com.raulshma.jellyplay"));
        assertEquals("jellyfin", MediaClient.platformForPackage("com.raulshma.jellyplay.tv"));

        // Emby & Kodi verified 3rd-party clients
        assertEquals("emby", MediaClient.platformForPackage("us.nineworlds.serenity"));
        assertEquals("kodi", MediaClient.platformForPackage("net.kodinerds.maven.kodi21.arm64-v8a"));
    }

    @Test public void otherPlayersPresetsMatchVerifiedPackagesOnly() {
        assertTrue(OtherPlayersConfig.isPresetPackage("com.nuvio.tv"));
        assertTrue(OtherPlayersConfig.isPresetPackage("com.nuvio.app"));
        assertTrue(OtherPlayersConfig.isPresetPackage("dev.anilbeesetti.nextplayer"));
        assertTrue(OtherPlayersConfig.isPresetPackage("org.videolan.vlc"));
        assertTrue(OtherPlayersConfig.isPresetPackage("is.xyz.mpv"));
        assertTrue(OtherPlayersConfig.isPresetPackage("com.brouken.player"));
        assertTrue(OtherPlayersConfig.isPresetPackage("live.mehiz.mpvkt"));
        assertTrue(OtherPlayersConfig.isPresetPackage("com.predidit.kazumi"));
        assertTrue(OtherPlayersConfig.isPresetPackage("com.ryan.anymex"));
        assertTrue(OtherPlayersConfig.isPresetPackage("ani.aayush262.dartotsu"));
        assertTrue(OtherPlayersConfig.isPresetPackage("app.marlboroadvance.mpvex"));
        assertTrue(OtherPlayersConfig.isPresetPackage("app.gyrolet.mpvrx"));
        assertTrue(OtherPlayersConfig.isPresetPackage("xyz.mpv.rex"));
        assertTrue(OtherPlayersConfig.isPresetPackage("watch.shiru"));
        assertTrue(OtherPlayersConfig.isPresetPackage("one.only.player"));
        assertTrue(OtherPlayersConfig.isPresetPackage("moe.tarsin.localviewer"));
        assertTrue(OtherPlayersConfig.isPresetPackage("app.aryan447.mpvium"));

        // Excluded YouTube & non-metadata apps are NOT presets
        assertFalse(OtherPlayersConfig.isPresetPackage("org.smarttube.stable"));
        assertFalse(OtherPlayersConfig.isPresetPackage("com.lagradost.cloudstream3"));
        assertFalse(OtherPlayersConfig.isPresetPackage("org.courville.nova"));
        assertFalse(OtherPlayersConfig.isPresetPackage("com.aimessoft.nipaplay"));
        assertFalse(OtherPlayersConfig.isPresetPackage("app.anikku"));
        assertFalse(OtherPlayersConfig.isPresetPackage("com.vega"));
    }

    @Test public void parseNuvioTvSeriesAndMovieMetadata() {
        GenericMediaClient.ParsedTitle series = GenericMediaClient.parseTitle(
                "Breaking Bad|Breaking Bad||S1:E2 – Cat's in the Bag...|");
        assertEquals("Breaking Bad", series.query);
        assertEquals(1, series.season);
        assertEquals(2, series.episode);

        GenericMediaClient.ParsedTitle movie = GenericMediaClient.parseTitle(
                "Dune: Part Two|Dune: Part Two||2024|");
        assertEquals("Dune: Part Two", movie.query);
        assertEquals(0, movie.season);
        assertEquals(0, movie.episode);
        assertEquals(2024, movie.year);
    }

    @Test public void parseLocalPlayerFilenamesAndAnimeMetadata() {
        GenericMediaClient.ParsedTitle mkvMovie = GenericMediaClient.parseTitle(
                "|The.Matrix.1999.2160p.UHD.BluRay.x265.mkv|||");
        assertEquals("The Matrix", mkvMovie.query);
        assertEquals(1999, mkvMovie.year);
        assertEquals(0, mkvMovie.season);

        GenericMediaClient.ParsedTitle mkvSeries = GenericMediaClient.parseTitle(
                "|Severance.S02E05.1080p.WEB-DL.DDP5.1.H.265.mkv|||");
        assertEquals("Severance", mkvSeries.query);
        assertEquals(2, mkvSeries.season);
        assertEquals(5, mkvSeries.episode);

        GenericMediaClient.ParsedTitle anymex = GenericMediaClient.parseTitle(
                "|Ep 12: A Real Hero|Frieren|Frieren|");
        assertEquals("Frieren", anymex.query);
        assertEquals(1, anymex.season);
        assertEquals(12, anymex.episode);
    }

    @Test public void parseFilenamesWhereTitleContainsOrIsYear() {
        GenericMediaClient.ParsedTitle y1917 = GenericMediaClient.parseTitle(
                "|1917.2019.1080p.mkv|||");
        assertEquals("1917", y1917.query);
        assertEquals(2019, y1917.year);

        GenericMediaClient.ParsedTitle y2012 = GenericMediaClient.parseTitle(
                "|2012.2009.1080p.mkv|||");
        assertEquals("2012", y2012.query);
        assertEquals(2009, y2012.year);

        GenericMediaClient.ParsedTitle bladeRunner = GenericMediaClient.parseTitle(
                "|Blade.Runner.2049.2017.2160p.mkv|||");
        assertEquals("Blade Runner 2049", bladeRunner.query);
        assertEquals(2017, bladeRunner.year);

        GenericMediaClient.ParsedTitle onlyYear = GenericMediaClient.parseTitle(
                "|1917.mkv|||");
        assertEquals("1917", onlyYear.query);
        assertEquals(0, onlyYear.year);
    }

    @Test public void cinemetaRejectsUnrelatedHomeVideosAndMatchesRealTitles() throws Exception {
        org.json.JSONArray unrelated = new org.json.JSONArray("["
                + "{\"imdb_id\":\"tt0133093\",\"name\":\"The Matrix\",\"releaseInfo\":\"1999\"},"
                + "{\"imdb_id\":\"tt0903747\",\"name\":\"Breaking Bad\",\"releaseInfo\":\"2008-2013\"}"
                + "]");
        org.junit.Assert.assertNull(GenericMediaClient.selectBestCinemetaHit(unrelated, "IMG 20250410 Birthday", 0));
        org.junit.Assert.assertNull(GenericMediaClient.selectBestCinemetaHit(unrelated, "Family Trip Kyoto", 0));
        org.junit.Assert.assertNull(GenericMediaClient.selectBestCinemetaHit(unrelated, "Zqx Alpha Film", 0));

        GenericMediaClient.CinemetaHit matrix = GenericMediaClient.selectBestCinemetaHit(unrelated, "The Matrix", 1999);
        org.junit.Assert.assertNotNull(matrix);
        assertEquals("tt0133093", matrix.imdb);

        GenericMediaClient.CinemetaHit bb = GenericMediaClient.selectBestCinemetaHit(unrelated, "Breaking Bad", 0);
        org.junit.Assert.assertNotNull(bb);
        assertEquals("tt0903747", bb.imdb);
    }
}
