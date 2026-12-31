package com.suboverlay;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.util.List;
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

    @Test public void parseLocalizedNuvioEpisodeFormatsAndPreservesEpisodeTitle() {
        // Default S/E
        GenericMediaClient.ParsedTitle en = GenericMediaClient.parseTitle(
                "Cold Case Files|Cold Case Files||S1 E2 - Little Girl Lost|S1 E2 - Little Girl Lost");
        assertEquals("Cold Case Files", en.query);
        assertEquals(1, en.season);
        assertEquals(2, en.episode);
        assertEquals("Little Girl Lost", en.episodeTitle);

        // Spanish / Brazilian Portuguese: T1 E2, keeping internal dash in episode title
        GenericMediaClient.ParsedTitle es = GenericMediaClient.parseTitle(
                "Cold Case Files|Cold Case Files||T1 E1 - Hour 1 - Cold Case Files|T1 E1 - Hour 1 - Cold Case Files");
        assertEquals("Cold Case Files", es.query);
        assertEquals(1, es.season);
        assertEquals(1, es.episode);
        assertEquals("Hour 1 - Cold Case Files", es.episodeTitle);

        // Turkish: S1 B2
        GenericMediaClient.ParsedTitle tr = GenericMediaClient.parseTitle(
                "Cold Case Files|Cold Case Files||S1 B2 - Little Girl Lost|S1 B2 - Little Girl Lost");
        assertEquals(1, tr.season);
        assertEquals(2, tr.episode);
        assertEquals("Little Girl Lost", tr.episodeTitle);

        // Vietnamese: M1 T2
        GenericMediaClient.ParsedTitle vi = GenericMediaClient.parseTitle(
                "Cold Case Files|Cold Case Files||M1 T2 - Little Girl Lost|M1 T2 - Little Girl Lost");
        assertEquals(1, vi.season);
        assertEquals(2, vi.episode);
        assertEquals("Little Girl Lost", vi.episodeTitle);

        // Bulgarian: Сезон 1 еп. 2
        GenericMediaClient.ParsedTitle bg = GenericMediaClient.parseTitle(
                "Cold Case Files|Cold Case Files||Сезон 1 еп. 2 - Little Girl Lost|Сезон 1 еп. 2 - Little Girl Lost");
        assertEquals(1, bg.season);
        assertEquals(2, bg.episode);
        assertEquals("Little Girl Lost", bg.episodeTitle);

        // Arabic: ASCII digits and Arabic-Indic digits (٠-٩)
        GenericMediaClient.ParsedTitle arAscii = GenericMediaClient.parseTitle(
                "Cold Case Files|Cold Case Files||م1 ح2 - Little Girl Lost|م1 ح2 - Little Girl Lost");
        assertEquals(1, arAscii.season);
        assertEquals(2, arAscii.episode);
        assertEquals("Little Girl Lost", arAscii.episodeTitle);

        GenericMediaClient.ParsedTitle arIndic = GenericMediaClient.parseTitle(
                "Cold Case Files|Cold Case Files||م١ ح٢ - Little Girl Lost|م١ ح٢ - Little Girl Lost");
        assertEquals(1, arIndic.season);
        assertEquals(2, arIndic.episode);
        assertEquals("Little Girl Lost", arIndic.episodeTitle);

        GenericMediaClient.ParsedTitle arMulti = GenericMediaClient.parseTitle(
                "Cold Case Files|Cold Case Files||م١٢ ح٢٥ - Hour 1 - Cold Case Files|");
        assertEquals(12, arMulti.season);
        assertEquals(25, arMulti.episode);
        assertEquals("Hour 1 - Cold Case Files", arMulti.episodeTitle);

        // Chinese: spaced, compact, and Chinese numerals 1..99
        GenericMediaClient.ParsedTitle zhSpaced = GenericMediaClient.parseTitle(
                "Cold Case Files|Cold Case Files||第 2 季 第 5 集 - Little Girl Lost|");
        assertEquals(2, zhSpaced.season);
        assertEquals(5, zhSpaced.episode);
        assertEquals("Little Girl Lost", zhSpaced.episodeTitle);

        GenericMediaClient.ParsedTitle zhCompact = GenericMediaClient.parseTitle(
                "Cold Case Files|Cold Case Files||第2季第5集|");
        assertEquals(2, zhCompact.season);
        assertEquals(5, zhCompact.episode);
        assertEquals("", zhCompact.episodeTitle);

        GenericMediaClient.ParsedTitle zhNum = GenericMediaClient.parseTitle(
                "Cold Case Files|Cold Case Files||第二季 第五集 - Hour 1 - Cold Case Files|");
        assertEquals(2, zhNum.season);
        assertEquals(5, zhNum.episode);
        assertEquals("Hour 1 - Cold Case Files", zhNum.episodeTitle);

        GenericMediaClient.ParsedTitle zh99 = GenericMediaClient.parseTitle(
                "Show|Show||第十季 第二十三集|");
        assertEquals(10, zh99.season);
        assertEquals(23, zh99.episode);

        GenericMediaClient.ParsedTitle zhMax = GenericMediaClient.parseTitle(
                "Show|Show||第九十九季 第九十九集|");
        assertEquals(99, zhMax.season);
        assertEquals(99, zhMax.episode);

        // Full-word English & Spanish
        GenericMediaClient.ParsedTitle fullEn = GenericMediaClient.parseTitle(
                "Severance|Severance||Season 2 Episode 5 - Trojan's Horse|");
        assertEquals(2, fullEn.season);
        assertEquals(5, fullEn.episode);
        assertEquals("Trojan's Horse", fullEn.episodeTitle);

        GenericMediaClient.ParsedTitle fullEs = GenericMediaClient.parseTitle(
                "Severance|Severance||Temporada 2 Episodio 5 - Trojan's Horse|");
        assertEquals(2, fullEs.season);
        assertEquals(5, fullEs.episode);
        assertEquals("Trojan's Horse", fullEs.episodeTitle);

        // Existing Nuvio TV colon format & AnymeX format preserve episodeTitle
        GenericMediaClient.ParsedTitle nuvioColon = GenericMediaClient.parseTitle(
                "Breaking Bad|Breaking Bad||S1:E2 – Cat's in the Bag...|");
        assertEquals("Cat's in the Bag...", nuvioColon.episodeTitle);

        GenericMediaClient.ParsedTitle anymex = GenericMediaClient.parseTitle(
                "|Ep 12: A Real Hero|Frieren|Frieren|");
        assertEquals("A Real Hero", anymex.episodeTitle);
    }

    @Test public void parseNormalMovieTitlesNeverMisclassifiedAsEpisodes() {
        String[] movies = {
                "Apollo 13",
                "T2 Trainspotting",
                "Terminator 2",
                "M3GAN",
                "Se7en",
                "U-571",
                "S1m0ne",
                "District 9"
        };
        for (String name : movies) {
            GenericMediaClient.ParsedTitle bare = GenericMediaClient.parseTitle(name);
            assertEquals("Bare title mismatch for " + name, name, bare.query);
            assertEquals("False season for " + name, 0, bare.season);
            assertEquals("False episode for " + name, 0, bare.episode);
            assertEquals("False episodeTitle for " + name, "", bare.episodeTitle);

            GenericMediaClient.ParsedTitle session = GenericMediaClient.parseTitle(
                    name + "|" + name + "|||");
            assertEquals("Session title mismatch for " + name, name, session.query);
            assertEquals("False session season for " + name, 0, session.season);
            assertEquals("False session episode for " + name, 0, session.episode);
        }
    }

    @Test public void disambiguateColdCaseFilesByEpisodeTitleYearRuntimeAndMissingEpisode() throws Exception {
        org.json.JSONArray catalog = new org.json.JSONArray("["
                + "{\"imdb_id\":\"tt6459472\",\"name\":\"Cold Case Files\",\"releaseInfo\":\"2017–\"},"
                + "{\"imdb_id\":\"tt0426666\",\"name\":\"Cold Case Files\",\"releaseInfo\":\"1999–2006\"}"
                + "]");
        List<GenericMediaClient.CinemetaCandidate> cands =
                GenericMediaClient.extractExactMatches(catalog, "series", "Cold Case Files");
        assertEquals(2, cands.size());

        org.json.JSONObject meta2017Json = new org.json.JSONObject("{\"meta\":{"
                + "\"id\":\"tt6459472\",\"type\":\"series\",\"name\":\"Cold Case Files\","
                + "\"releaseInfo\":\"2017–\",\"runtime\":\"43 min\","
                + "\"videos\":[{\"season\":1,\"episode\":1,\"name\":\"Little Girl Lost\",\"released\":\"2017-02-27T00:00:00.000Z\"}]"
                + "}}");
        org.json.JSONObject meta1999Json = new org.json.JSONObject("{\"meta\":{"
                + "\"id\":\"tt0426666\",\"type\":\"series\",\"name\":\"Cold Case Files\","
                + "\"releaseInfo\":\"1999–2006\",\"runtime\":\"45 min\","
                + "\"videos\":["
                + "{\"season\":1,\"number\":1,\"title\":\"Hour 1 - Cold Case Files\",\"released\":\"1999-04-12T00:00:00.000Z\"},"
                + "{\"season\":2,\"number\":1,\"title\":\"Killer in the House\",\"released\":\"2000-01-10T00:00:00.000Z\"}"
                + "]}}");
        java.util.Map<String, GenericMediaClient.CinemetaMeta> metas = new java.util.HashMap<>();
        metas.put("tt6459472", GenericMediaClient.parseMeta(meta2017Json, "series", cands.get(0)));
        metas.put("tt0426666", GenericMediaClient.parseMeta(meta1999Json, "series", cands.get(1)));

        // 1. Episode title match picks 1999 even though 2017 is first in catalog
        GenericMediaClient.ParsedTitle p1999 = GenericMediaClient.parseTitle(
                "Cold Case Files|Cold Case Files||T1 E1 - Hour 1 - Cold Case Files|");
        GenericMediaClient.DisambiguationResult r1 =
                GenericMediaClient.chooseCandidate(cands, metas, p1999, 45L * 60_000L);
        assertEquals("tt0426666", r1.hit.imdb);
        assertEquals(1999, r1.hit.year);
        assertEquals("episode", r1.reason);

        // 2. Episode title match picks 2017
        GenericMediaClient.ParsedTitle p2017 = GenericMediaClient.parseTitle(
                "Cold Case Files|Cold Case Files||S1 E1 - Little Girl Lost|");
        GenericMediaClient.DisambiguationResult r2 =
                GenericMediaClient.chooseCandidate(cands, metas, p2017, 43L * 60_000L);
        assertEquals("tt6459472", r2.hit.imdb);
        assertEquals(2017, r2.hit.year);
        assertEquals("episode", r2.reason);

        // 3. Short episode title (< 4 chars) must not match by containment
        assertEquals(0, GenericMediaClient.episodeTitleMatchScore("The", "The Lost Girl"));
        assertTrue(GenericMediaClient.episodeTitleMatchScore("Hour 1", "Hour 1 - Cold Case Files") > 0);

        // 4. Missing requested episode (S2E1 only exists in 1999) penalizes 2017
        GenericMediaClient.ParsedTitle pS2E1 = new GenericMediaClient.ParsedTitle("Cold Case Files", 2, 1, 0);
        GenericMediaClient.DisambiguationResult r3 =
                GenericMediaClient.chooseCandidate(cands, metas, pS2E1, 0L);
        assertEquals("tt0426666", r3.hit.imdb);
        assertEquals("episode", r3.reason);

        // 5. Year inside air span (2003 in 1999–2006) picks 1999
        GenericMediaClient.ParsedTitle pYear = new GenericMediaClient.ParsedTitle("Cold Case Files", 1, 1, 2003);
        GenericMediaClient.DisambiguationResult r4 =
                GenericMediaClient.chooseCandidate(cands, metas, pYear, 0L);
        assertEquals("tt0426666", r4.hit.imdb);
        assertEquals("year", r4.reason);

        // 6. Runtime breaks tie when episode title and year are absent
        GenericMediaClient.ParsedTitle pNoMeta = new GenericMediaClient.ParsedTitle("Cold Case Files", 1, 1, 0);
        GenericMediaClient.DisambiguationResult r5 =
                GenericMediaClient.chooseCandidate(cands, metas, pNoMeta, 45L * 60_000L);
        assertEquals("tt0426666", r5.hit.imdb);
        assertEquals("runtime", r5.reason);

        // 7. No distinguishing signals keeps catalog order
        GenericMediaClient.DisambiguationResult r6 =
                GenericMediaClient.chooseCandidate(cands, metas, pNoMeta, 0L);
        assertEquals("tt6459472", r6.hit.imdb);
        assertEquals("order", r6.reason);
    }

    @Test public void disambiguateLionKingDuneAndInvalidOrMissingMeta() throws Exception {
        // The Lion King: 1994 (89 min) vs 2019 (118 min)
        org.json.JSONArray lkCatalog = new org.json.JSONArray("["
                + "{\"imdb_id\":\"tt6105098\",\"name\":\"The Lion King\",\"releaseInfo\":\"2019\"},"
                + "{\"imdb_id\":\"tt0110357\",\"name\":\"The Lion King\",\"releaseInfo\":\"1994\"}"
                + "]");
        java.util.Map<String, org.json.JSONObject> lkMetas = new java.util.HashMap<>();
        lkMetas.put("tt6105098", new org.json.JSONObject("{\"meta\":{\"id\":\"tt6105098\",\"type\":\"movie\",\"name\":\"The Lion King\",\"year\":\"2019\",\"runtime\":\"118 min\"}}"));
        lkMetas.put("tt0110357", new org.json.JSONObject("{\"meta\":{\"id\":\"tt0110357\",\"type\":\"movie\",\"name\":\"The Lion King\",\"year\":\"1994\",\"runtime\":\"89 min\"}}"));

        GenericMediaClient.CinemetaCatalogFn lkCatFn = (type, q) -> "movie".equals(type) ? lkCatalog : new org.json.JSONArray();
        GenericMediaClient.CinemetaMetaFn lkMetaFn = (type, id) -> lkMetas.get(id);

        // Nuvio TV puts year in ARTIST
        GenericMediaClient tvClient = new GenericMediaClient("com.nuvio.tv", null, lkCatFn, lkMetaFn);
        Emby.Playing tvPlay = tvClient.playing("The Lion King|The Lion King||1994|", 0L, false);
        org.junit.Assert.assertNotNull(tvPlay);
        Info tvInfo = tvClient.info(tvPlay);
        assertEquals("tt0110357", tvInfo.imdb);
        assertEquals(1994, tvInfo.year);

        // Nuvio Mobile has no year -> uses 89 min runtime
        GenericMediaClient mobClient = new GenericMediaClient("com.nuvio.app", null, lkCatFn, lkMetaFn);
        Emby.Playing mobPlay = mobClient.playing("The Lion King|The Lion King|||", 89L * 60_000L, false);
        org.junit.Assert.assertNotNull(mobPlay);
        Info mobInfo = mobClient.info(mobPlay);
        assertEquals("tt0110357", mobInfo.imdb);
        assertEquals(1994, mobInfo.year);

        // Dune: 2021 (155 min) vs 1984 (136 min)
        org.json.JSONArray duneCatalog = new org.json.JSONArray("["
                + "{\"imdb_id\":\"tt1160419\",\"name\":\"Dune\",\"releaseInfo\":\"2021\"},"
                + "{\"imdb_id\":\"tt0087182\",\"name\":\"Dune\",\"releaseInfo\":\"1984\"}"
                + "]");
        List<GenericMediaClient.CinemetaCandidate> duneCands =
                GenericMediaClient.extractExactMatches(duneCatalog, "movie", "Dune");
        java.util.Map<String, GenericMediaClient.CinemetaMeta> duneMetas = new java.util.HashMap<>();
        duneMetas.put("tt1160419", GenericMediaClient.parseMeta(new org.json.JSONObject(
                "{\"meta\":{\"id\":\"tt1160419\",\"type\":\"movie\",\"name\":\"Dune\",\"releaseInfo\":\"2021\",\"runtime\":\"155 min\"}}"), "movie", duneCands.get(0)));
        duneMetas.put("tt0087182", GenericMediaClient.parseMeta(new org.json.JSONObject(
                "{\"meta\":{\"id\":\"tt0087182\",\"type\":\"movie\",\"name\":\"Dune\",\"releaseInfo\":\"1984\",\"runtime\":\"136 min\"}}"), "movie", duneCands.get(1)));

        GenericMediaClient.ParsedTitle duneNoYear = new GenericMediaClient.ParsedTitle("Dune", 0, 0, 0);
        GenericMediaClient.DisambiguationResult d1984 =
                GenericMediaClient.chooseCandidate(duneCands, duneMetas, duneNoYear, 136L * 60_000L);
        assertEquals("tt0087182", d1984.hit.imdb);
        assertEquals("runtime", d1984.reason);

        GenericMediaClient.DisambiguationResult d2021 =
                GenericMediaClient.chooseCandidate(duneCands, duneMetas, duneNoYear, 155L * 60_000L);
        assertEquals("tt1160419", d2021.hit.imdb);
        assertEquals("runtime", d2021.reason);

        // Missing year, missing runtime, and unreasonable "2 min" runtime are ignored (not penalized)
        assertEquals(0, GenericMediaClient.parseRuntimeMinutes("2 min"));
        assertEquals(0, GenericMediaClient.parseRuntimeMinutes(""));
        assertEquals(89, GenericMediaClient.parseRuntimeMinutes("89 min"));

        org.json.JSONArray edgeCatalog = new org.json.JSONArray("["
                + "{\"imdb_id\":\"tt0000001\",\"name\":\"Sample\",\"releaseInfo\":\"\"},"
                + "{\"imdb_id\":\"tt0000002\",\"name\":\"Sample\",\"releaseInfo\":\"\"}"
                + "]");
        List<GenericMediaClient.CinemetaCandidate> edgeCands =
                GenericMediaClient.extractExactMatches(edgeCatalog, "movie", "Sample");
        java.util.Map<String, GenericMediaClient.CinemetaMeta> edgeMetas = new java.util.HashMap<>();
        edgeMetas.put("tt0000001", GenericMediaClient.parseMeta(new org.json.JSONObject(
                "{\"meta\":{\"id\":\"tt0000001\",\"type\":\"movie\",\"name\":\"Sample\",\"runtime\":\"2 min\"}}"), "movie", edgeCands.get(0)));
        edgeMetas.put("tt0000002", GenericMediaClient.parseMeta(new org.json.JSONObject(
                "{\"meta\":{\"id\":\"tt0000002\",\"type\":\"movie\",\"name\":\"Sample\"}}"), "movie", edgeCands.get(1)));
        GenericMediaClient.DisambiguationResult edgeRes = GenericMediaClient.chooseCandidate(
                edgeCands, edgeMetas, new GenericMediaClient.ParsedTitle("Sample", 0, 0, 2020), 95L * 60_000L);
        assertEquals("tt0000001", edgeRes.hit.imdb);
        assertEquals("order", edgeRes.reason);
    }

    @Test public void disambiguateMixedMovieAndSeriesAndRespectsCandidateCapAndSingleFastPath() throws Exception {
        // Mixed movie (90 min) + series (43 min, 45 min) with no season/episode
        org.json.JSONArray movieCat = new org.json.JSONArray(
                "[{\"imdb_id\":\"tt9999999\",\"name\":\"Cold Case Files\",\"releaseInfo\":\"2025\"}]");
        org.json.JSONArray seriesCat = new org.json.JSONArray("["
                + "{\"imdb_id\":\"tt6459472\",\"name\":\"Cold Case Files\",\"releaseInfo\":\"2017–\"},"
                + "{\"imdb_id\":\"tt0426666\",\"name\":\"Cold Case Files\",\"releaseInfo\":\"1999–2006\"}"
                + "]");
        java.util.Map<String, org.json.JSONObject> metas = new java.util.HashMap<>();
        metas.put("tt9999999", new org.json.JSONObject("{\"meta\":{\"id\":\"tt9999999\",\"type\":\"movie\",\"name\":\"Cold Case Files\",\"year\":\"2025\",\"runtime\":\"90 min\"}}"));
        metas.put("tt6459472", new org.json.JSONObject("{\"meta\":{\"id\":\"tt6459472\",\"type\":\"series\",\"name\":\"Cold Case Files\",\"releaseInfo\":\"2017–\",\"runtime\":\"43 min\"}}"));
        metas.put("tt0426666", new org.json.JSONObject("{\"meta\":{\"id\":\"tt0426666\",\"type\":\"series\",\"name\":\"Cold Case Files\",\"releaseInfo\":\"1999–2006\",\"runtime\":\"45 min\"}}"));

        GenericMediaClient.CinemetaCatalogFn catFn = (type, q) -> "movie".equals(type) ? movieCat : seriesCat;
        GenericMediaClient.CinemetaMetaFn metaFn = (type, id) -> metas.get(id);
        GenericMediaClient.ParsedTitle noSe = new GenericMediaClient.ParsedTitle("Cold Case Files", 0, 0, 0);

        // 43 min playback matches series -> season/episode unknown -> must return null (never pick a random episode)
        org.junit.Assert.assertNull(GenericMediaClient.resolveCinemeta(catFn, metaFn, noSe, 43L * 60_000L, null));

        // 90 min playback matches the 2025 movie
        GenericMediaClient.CinemetaHit movieHit = GenericMediaClient.resolveCinemeta(catFn, metaFn, noSe, 90L * 60_000L, null);
        org.junit.Assert.assertNotNull(movieHit);
        assertEquals("tt9999999", movieHit.imdb);
        assertEquals(2025, movieHit.year);

        // Unknown duration & year -> falls back to movie priority
        GenericMediaClient.CinemetaHit tieHit = GenericMediaClient.resolveCinemeta(catFn, metaFn, noSe, 0L, null);
        org.junit.Assert.assertNotNull(tieHit);
        assertEquals("tt9999999", tieHit.imdb);

        // Single exact candidate -> 0 meta requests
        java.util.concurrent.atomic.AtomicInteger singleMetaCalls = new java.util.concurrent.atomic.AtomicInteger();
        GenericMediaClient.CinemetaHit sole = GenericMediaClient.resolveCinemeta(
                (type, q) -> "movie".equals(type)
                        ? new org.json.JSONArray("[{\"imdb_id\":\"tt1375666\",\"name\":\"Inception\",\"releaseInfo\":\"2010\"}]")
                        : new org.json.JSONArray(),
                (type, id) -> { singleMetaCalls.incrementAndGet(); return null; },
                new GenericMediaClient.ParsedTitle("Inception", 0, 0, 0), 148L * 60_000L, null);
        org.junit.Assert.assertNotNull(sole);
        assertEquals("tt1375666", sole.imdb);
        assertEquals(2010, sole.year);
        assertEquals(0, singleMetaCalls.get());

        // 14 exact movies (Beauty and the Beast) -> caps meta downloads at 6
        org.json.JSONArray manyMovies = new org.json.JSONArray();
        for (int i = 1; i <= 14; i++) {
            manyMovies.put(new org.json.JSONObject()
                    .put("imdb_id", String.format(java.util.Locale.ROOT, "tt000%04d", i))
                    .put("name", "Beauty and the Beast")
                    .put("releaseInfo", String.valueOf(1990 + i)));
        }
        java.util.concurrent.atomic.AtomicInteger manyMetaCalls = new java.util.concurrent.atomic.AtomicInteger();
        GenericMediaClient.resolveCinemeta(
                (type, q) -> "movie".equals(type) ? manyMovies : new org.json.JSONArray(),
                (type, id) -> {
                    manyMetaCalls.incrementAndGet();
                    return new org.json.JSONObject("{\"meta\":{\"id\":\"" + id + "\",\"type\":\"movie\",\"name\":\"Beauty and the Beast\",\"runtime\":\"84 min\"}}");
                },
                new GenericMediaClient.ParsedTitle("Beauty and the Beast", 0, 0, 0), 84L * 60_000L, null);
        assertEquals(GenericMediaClient.MAX_META_CANDIDATES, manyMetaCalls.get());

        // Cancelled flag aborts immediately with 0 calls
        java.util.concurrent.atomic.AtomicBoolean cancelled = new java.util.concurrent.atomic.AtomicBoolean(true);
        java.util.concurrent.atomic.AtomicInteger cancelCalls = new java.util.concurrent.atomic.AtomicInteger();
        org.junit.Assert.assertNull(GenericMediaClient.resolveCinemeta(
                (type, q) -> { cancelCalls.incrementAndGet(); return manyMovies; },
                (type, id) -> { cancelCalls.incrementAndGet(); return null; },
                new GenericMediaClient.ParsedTitle("Beauty and the Beast", 0, 0, 0), 84L * 60_000L, cancelled));
        assertEquals(0, cancelCalls.get());
    }

    @Test public void parseTwentyLanguagesSeasonAndEpisodeFormats() {
        String[] cases = {
                // English
                "Season 2 Episode 5",
                "S2 Ep5",
                "S2E5",
                "S2:E5",
                "2nd Season Episode 5",
                // Spanish & Portuguese (Brazil)
                "Temporada 2 Episodio 5",
                "T2 E5",
                "T2:E5",
                "Temporada 2 Episódio 5",
                // French
                "Saison 2 Épisode 5",
                "S2 Ép5",
                // German
                "Staffel 2 Folge 5",
                "2. Staffel 5. Folge",
                "S2 F5",
                // Italian
                "Stagione 2 Episodio 5",
                // Dutch
                "Seizoen 2 Aflevering 5",
                "Seizoen 2 Afl. 5",
                // Polish
                "Sezon 2 Odcinek 5",
                "Sezon 2 Odc. 5",
                // Czech
                "Série 2 Epizoda 5",
                "2. série 5. díl",
                "Řada 2 Díl 5",
                "Sezóna 2 Epizoda 5",
                // Russian & Ukrainian
                "Сезон 2 Серия 5",
                "Сезон 2 Серія 5",
                // Turkish
                "2. Sezon 5. Bölüm",
                "Sezon 2 Bölüm 5",
                "S2 B5",
                // Vietnamese
                "Mùa 2 Tập 5",
                "M2 T5",
                // Indonesian
                "Musim 2 Episode 5",
                // Thai
                "ซีซั่น 2 ตอนที่ 5",
                "ซีซัน 2 ตอน 5",
                // Hindi
                "सीज़न 2 एपिसोड 5",
                "सीजन 2 एपिसोड 5",
                // Arabic
                "الموسم 2 الحلقة 5",
                "م2 ح5",
                // Chinese (Traditional & Simplified)
                "第2季第5集",
                "第二季第五集",
                "第2期第5話",
                // Japanese
                "シーズン2 第5話",
                "シーズン2 5話",
                "シーズン2 エピソード5",
                // Korean
                "시즌 2 5화",
                "시즌2 에피소드5",
                "시즌 2 제5화"
        };
        for (String marker : cases) {
            GenericMediaClient.ParsedTitle inArtist = GenericMediaClient.parseTitle(
                    "Severance|Severance||" + marker + " - Trojan's Horse|");
            assertEquals("Show mismatch (artist) for " + marker, "Severance", inArtist.query);
            assertEquals("Season mismatch (artist) for " + marker, 2, inArtist.season);
            assertEquals("Episode mismatch (artist) for " + marker, 5, inArtist.episode);
            assertEquals("Episode title mismatch (artist) for " + marker, "Trojan's Horse", inArtist.episodeTitle);

            GenericMediaClient.ParsedTitle inTitle = GenericMediaClient.parseTitle(
                    "|Severance " + marker + "|||");
            assertEquals("Show mismatch (title) for " + marker, "Severance", inTitle.query);
            assertEquals("Season mismatch (title) for " + marker, 2, inTitle.season);
            assertEquals("Episode mismatch (title) for " + marker, 5, inTitle.episode);
        }
    }

    @Test public void parseShiruAnymeXDartotsuAndKazumiFormats() {
        // Shiru: with episode title, without episode title, movie, and show name containing " - "
        GenericMediaClient.ParsedTitle shiruFull = GenericMediaClient.parseTitle(
                "|Frieren - 5 - Phantoms of the Dead - Shiru|||");
        assertEquals("Frieren", shiruFull.query);
        assertEquals(1, shiruFull.season);
        assertEquals(5, shiruFull.episode);
        assertEquals("Phantoms of the Dead", shiruFull.episodeTitle);

        GenericMediaClient.ParsedTitle shiruNoEpTitle = GenericMediaClient.parseTitle(
                "|Frieren - 5 - Shiru|||");
        assertEquals("Frieren", shiruNoEpTitle.query);
        assertEquals(1, shiruNoEpTitle.season);
        assertEquals(5, shiruNoEpTitle.episode);
        assertEquals("", shiruNoEpTitle.episodeTitle);

        GenericMediaClient.ParsedTitle shiruMovie = GenericMediaClient.parseTitle(
                "|Spirited Away - Shiru|||");
        assertEquals("Spirited Away", shiruMovie.query);
        assertEquals(0, shiruMovie.season);
        assertEquals(0, shiruMovie.episode);

        GenericMediaClient.ParsedTitle shiruDashInShow = GenericMediaClient.parseTitle(
                "|Re:ZERO - Starting Life in Another World - 5 - Promise - Shiru|||", "watch.shiru");
        assertEquals("Re:ZERO - Starting Life in Another World", shiruDashInShow.query);
        assertEquals(1, shiruDashInShow.season);
        assertEquals(5, shiruDashInShow.episode);
        assertEquals("Promise", shiruDashInShow.episodeTitle);

        GenericMediaClient.ParsedTitle shiruPkgNoSuffix = GenericMediaClient.parseTitle(
                "|Frieren - 5 - Phantoms of the Dead|||", "watch.shiru");
        assertEquals("Frieren", shiruPkgNoSuffix.query);
        assertEquals(1, shiruPkgNoSuffix.season);
        assertEquals(5, shiruPkgNoSuffix.episode);
        assertEquals("Phantoms of the Dead", shiruPkgNoSuffix.episodeTitle);

        // Non-Shiru without "- Shiru" suffix and without file extension must NOT treat bare "- 5 -" as episode
        GenericMediaClient.ParsedTitle nonShiru = GenericMediaClient.parseTitle(
                "|Frieren - 5 - Phantoms of the Dead|||", "org.videolan.vlc");
        assertEquals(0, nonShiru.season);
        assertEquals(0, nonShiru.episode);

        // AnymeX: localized episode label in TITLE, show name in ARTIST & ALBUM
        GenericMediaClient.ParsedTitle anymexEp = GenericMediaClient.parseTitle(
                "|Episode 5|Frieren|Frieren|", "com.ryan.anymex");
        assertEquals("Frieren", anymexEp.query);
        assertEquals(1, anymexEp.season);
        assertEquals(5, anymexEp.episode);

        GenericMediaClient.ParsedTitle anymexEs = GenericMediaClient.parseTitle(
                "|Episodio 5: El Héroe|Frieren|Frieren|", "com.ryan.anymex");
        assertEquals("Frieren", anymexEs.query);
        assertEquals(1, anymexEs.season);
        assertEquals(5, anymexEs.episode);
        assertEquals("El Héroe", anymexEs.episodeTitle);

        GenericMediaClient.ParsedTitle anymexSeasonInShow = GenericMediaClient.parseTitle(
                "|Ep 5: Historia|Attack on Titan Season 2|Attack on Titan Season 2|", "com.ryan.anymex");
        assertEquals("Attack on Titan", anymexSeasonInShow.query);
        assertEquals(2, anymexSeasonInShow.season);
        assertEquals(5, anymexSeasonInShow.episode);
        assertEquals("Historia", anymexSeasonInShow.episodeTitle);

        // Dartotsu: TITLE = episode title, ARTIST & ALBUM = show name; never guess when episode number is absent
        GenericMediaClient.ParsedTitle dartotsuNoNum = GenericMediaClient.parseTitle(
                "|Phantoms of the Dead|Frieren|Frieren|", "ani.aayush262.dartotsu");
        assertEquals("Frieren", dartotsuNoNum.query);
        assertEquals(0, dartotsuNoNum.season);
        assertEquals(0, dartotsuNoNum.episode);

        GenericMediaClient.ParsedTitle dartotsuYearInEpTitle = GenericMediaClient.parseTitle(
                "|To You, in 2000 Years|Attack on Titan|Attack on Titan|", "ani.aayush262.dartotsu");
        assertEquals("Attack on Titan", dartotsuYearInEpTitle.query);
        assertEquals(0, dartotsuYearInEpTitle.season);
        assertEquals(0, dartotsuYearInEpTitle.episode);
        assertEquals(0, dartotsuYearInEpTitle.year);

        GenericMediaClient.ParsedTitle dartotsuBareNum = GenericMediaClient.parseTitle(
                "|5|Frieren|Frieren|", "ani.aayush262.dartotsu");
        assertEquals("Frieren", dartotsuBareNum.query);
        assertEquals(0, dartotsuBareNum.season);
        assertEquals(0, dartotsuBareNum.episode);

        GenericMediaClient.ParsedTitle dartotsuWithEp = GenericMediaClient.parseTitle(
                "|Episode 5: Phantoms|Frieren|Frieren|", "ani.aayush262.dartotsu");
        assertEquals("Frieren", dartotsuWithEp.query);
        assertEquals(1, dartotsuWithEp.season);
        assertEquals(5, dartotsuWithEp.episode);
        assertEquals("Phantoms", dartotsuWithEp.episodeTitle);

        // Kazumi: TITLE = Chinese show name, ARTIST = episode label (including bare "05"), ALBUM = source (must be ignored)
        GenericMediaClient.ParsedTitle kazumiCn = GenericMediaClient.parseTitle(
                "|葬送的芙莉莲|S2E9线路|第05集|", "com.predidit.kazumi");
        assertEquals("葬送的芙莉莲", kazumiCn.query);
        assertEquals(1, kazumiCn.season);
        assertEquals(5, kazumiCn.episode);

        GenericMediaClient.ParsedTitle kazumiHua = GenericMediaClient.parseTitle(
                "|葬送的芙莉莲|蜜柑源|第5話|", "com.predidit.kazumi");
        assertEquals("葬送的芙莉莲", kazumiHua.query);
        assertEquals(1, kazumiHua.season);
        assertEquals(5, kazumiHua.episode);

        GenericMediaClient.ParsedTitle kazumiEp05 = GenericMediaClient.parseTitle(
                "|葬送的芙莉莲|蜜柑源|EP05|", "com.predidit.kazumi");
        assertEquals("葬送的芙莉莲", kazumiEp05.query);
        assertEquals(1, kazumiEp05.season);
        assertEquals(5, kazumiEp05.episode);

        GenericMediaClient.ParsedTitle kazumiBare05 = GenericMediaClient.parseTitle(
                "|庆余年 第二季|量子资源|05|", "com.predidit.kazumi");
        assertEquals("庆余年", kazumiBare05.query);
        assertEquals(2, kazumiBare05.season);
        assertEquals(5, kazumiBare05.episode);

        // Bare "05" in ARTIST must NOT be treated as episode outside com.predidit.kazumi
        GenericMediaClient.ParsedTitle nonKazumiBare05 = GenericMediaClient.parseTitle(
                "|庆余年 第二季|量子资源|05|");
        assertEquals(0, nonKazumiBare05.season);
        assertEquals(0, nonKazumiBare05.episode);

        // Kazumi must never fall back to ALBUM as the search title
        GenericMediaClient.ParsedTitle kazumiEmptyTitle = GenericMediaClient.parseTitle(
                "||量子资源|05|", "com.predidit.kazumi");
        assertEquals("", kazumiEmptyTitle.query);
    }

    @Test public void extractTrailingSeasonOnlyWhenEpisodeOnlyAndNeverForSequelNumbersOrMovies() {
        String[][] trailingCases = {
                {"Attack on Titan Season 2", "Ep 5", "Attack on Titan"},
                {"Attack on Titan 2nd Season", "Ep 5", "Attack on Titan"},
                {"Attack on Titan S2", "Ep 5", "Attack on Titan"},
                {"Attack on Titan (Season 2)", "Episode 5", "Attack on Titan"},
                {"庆余年 第二季", "第05集", "庆余年"},
                {"進撃の巨人 第2期", "第5話", "進撃の巨人"},
                {"La Casa de Papel Temporada 2", "Episodio 5", "La Casa de Papel"},
                {"Lupin Saison 2", "Épisode 5", "Lupin"},
                {"Dark Staffel 2", "Folge 5", "Dark"},
                {"Suburra Stagione 2", "Episodio 5", "Suburra"},
                {"Undercover Seizoen 2", "Aflevering 5", "Undercover"},
                {"Wiedźmin Sezon 2", "Odcinek 5", "Wiedźmin"},
                {"Most 2. série", "5. díl", "Most"},
                {"Мажор Сезон 2", "Серия 5", "Мажор"},
                {"Кріпосна Сезон 2", "Серія 5", "Кріпосна"},
                {"Atiye 2. Sezon", "5. Bölüm", "Atiye"},
                {"Phim Mùa 2", "Tập 5", "Phim"},
                {"Serial Musim 2", "Episode 5", "Serial"},
                {"ซีรีส์ ซีซั่น 2", "ตอนที่ 5", "ซีรีส์"},
                {"शो सीज़न 2", "एपिसोड 5", "शो"},
                {"مسلسل الموسم 2", "الحلقة 5", "مسلسل"},
                {"進撃の巨人 シーズン2", "第5話", "進撃の巨人"},
                {"오징어 게임 시즌 2", "5화", "오징어 게임"}
        };
        for (String[] tc : trailingCases) {
            GenericMediaClient.ParsedTitle p = GenericMediaClient.parseTitle(
                    tc[0] + "|" + tc[0] + "||" + tc[1] + "|");
            assertEquals("Query mismatch for " + tc[0], tc[2], p.query);
            assertEquals("Season mismatch for " + tc[0], 2, p.season);
            assertEquals("Episode mismatch for " + tc[0], 5, p.episode);
        }

        // Sequel numbers must NEVER be mistaken for seasons, even with an episode-only marker
        String[] sequels = {"Rocky 2", "Toy Story 3", "District 9"};
        for (String seq : sequels) {
            GenericMediaClient.ParsedTitle withEp = GenericMediaClient.parseTitle(
                    seq + "|" + seq + "||Ep 5|");
            assertEquals(seq, withEp.query);
            assertEquals(1, withEp.season);
            assertEquals(5, withEp.episode);
        }

        // Movies with no episode must NOT strip trailing season words
        GenericMediaClient.ParsedTitle noEpSeason = GenericMediaClient.parseTitle(
                "Attack on Titan Season 2|Attack on Titan Season 2|||");
        assertEquals("Attack on Titan Season 2", noEpSeason.query);
        assertEquals(0, noEpSeason.season);
        assertEquals(0, noEpSeason.episode);
    }

    @Test public void falsePositiveTitlesAndFilenamesIncludingAnimePattern() {
        String[] nonEpisodes = {
                "Apollo 13",
                "T2 Trainspotting",
                "Terminator 2",
                "M3GAN",
                "Se7en",
                "U-571",
                "S1m0ne",
                "District 9",
                "Ocean's Eleven",
                "Episode",
                "The Final Season",
                "Season of the Witch",
                "Four Seasons",
                "Folge mir",
                "2 Fast 2 Furious",
                "28 Days Later",
                "Movie 43",
                "1917",
                "300",
                "Tập làm người lớn",
                "Bölüm",
                "第九區",
                "第三人",
                "第五元素"
        };
        for (String name : nonEpisodes) {
            GenericMediaClient.ParsedTitle bare = GenericMediaClient.parseTitle(name);
            assertEquals("Bare title mismatch for " + name, name, bare.query);
            assertEquals("False season for " + name, 0, bare.season);
            assertEquals("False episode for " + name, 0, bare.episode);

            GenericMediaClient.ParsedTitle session = GenericMediaClient.parseTitle(
                    name + "|" + name + "|||");
            assertEquals("Session title mismatch for " + name, name, session.query);
            assertEquals("False session season for " + name, 0, session.season);
            assertEquals("False session episode for " + name, 0, session.episode);
        }

        // Standard and anime filenames
        GenericMediaClient.ParsedTitle dotSe = GenericMediaClient.parseTitle(
                "|Cold.Case.Files.S01E01.1080p.mkv|||");
        assertEquals("Cold Case Files", dotSe.query);
        assertEquals(1, dotSe.season);
        assertEquals(1, dotSe.episode);

        GenericMediaClient.ParsedTitle xSe = GenericMediaClient.parseTitle(
                "|cold case files 1x01.avi|||");
        assertEquals("cold case files", xSe.query);
        assertEquals(1, xSe.season);
        assertEquals(1, xSe.episode);

        GenericMediaClient.ParsedTitle animeBracket = GenericMediaClient.parseTitle(
                "|[Group] Show Name - 05 [1080p].mkv|||");
        assertEquals("Show Name", animeBracket.query);
        assertEquals(1, animeBracket.season);
        assertEquals(5, animeBracket.episode);

        GenericMediaClient.ParsedTitle animeParen = GenericMediaClient.parseTitle(
                "|[Group] Show Name - 05 (1080p).mkv|||");
        assertEquals("Show Name", animeParen.query);
        assertEquals(1, animeParen.season);
        assertEquals(5, animeParen.episode);

        GenericMediaClient.ParsedTitle animeExt = GenericMediaClient.parseTitle(
                "|Show Name - 05.mkv|||");
        assertEquals("Show Name", animeExt.query);
        assertEquals(1, animeExt.season);
        assertEquals(5, animeExt.episode);

        GenericMediaClient.ParsedTitle animeSeasonInTitle = GenericMediaClient.parseTitle(
                "|[Group] Attack on Titan Season 2 - 05 [1080p].mkv|||");
        assertEquals("Attack on Titan", animeSeasonInTitle.query);
        assertEquals(2, animeSeasonInTitle.season);
        assertEquals(5, animeSeasonInTitle.episode);

        // Must NOT match anime filename rule without extension, when followed by non-bracket text, or for a 4-digit year
        GenericMediaClient.ParsedTitle noExt = GenericMediaClient.parseTitle(
                "|[Group] Show Name - 05 [1080p]|||");
        assertEquals(0, noExt.season);
        assertEquals(0, noExt.episode);

        GenericMediaClient.ParsedTitle extraText = GenericMediaClient.parseTitle(
                "|Show Name - 05 - Extra.mkv|||");
        assertEquals(0, extraText.season);
        assertEquals(0, extraText.episode);

        GenericMediaClient.ParsedTitle yearBracket = GenericMediaClient.parseTitle(
                "|Show Name - 2024 [1080p].mkv|||");
        assertEquals("Show Name", yearBracket.query);
        assertEquals(0, yearBracket.season);
        assertEquals(0, yearBracket.episode);
        assertEquals(2024, yearBracket.year);
    }

    @Test public void yearMatchingCandidatesPrioritizedBeforeCapAndTiesFollowCatalogOrder() throws Exception {
        // 14 Beauty and the Beast movies; 1991 sits at index 10 (beyond MAX_META_CANDIDATES=6)
        org.json.JSONArray fourteenMovies = new org.json.JSONArray();
        int[] years = {2017, 2014, 2009, 2005, 2003, 1998, 1987, 1983, 1978, 1962, 1991, 1952, 1946, 1938};
        for (int i = 0; i < years.length; i++) {
            fourteenMovies.put(new org.json.JSONObject()
                    .put("imdb_id", String.format(java.util.Locale.ROOT, "tt010%04d", i))
                    .put("name", "Beauty and the Beast")
                    .put("releaseInfo", String.valueOf(years[i])));
        }

        // Exact year 1991 -> prioritized into top 6, still capped at 6 meta calls, selects tt0100010
        java.util.concurrent.atomic.AtomicInteger exactCalls = new java.util.concurrent.atomic.AtomicInteger();
        GenericMediaClient.CinemetaHit hit1991 = GenericMediaClient.resolveCinemeta(
                (type, q) -> "movie".equals(type) ? fourteenMovies : new org.json.JSONArray(),
                (type, id) -> {
                    exactCalls.incrementAndGet();
                    int idx = Integer.parseInt(id.substring(5));
                    return new org.json.JSONObject("{\"meta\":{\"id\":\"" + id + "\",\"type\":\"movie\","
                            + "\"name\":\"Beauty and the Beast\",\"year\":\"" + years[idx] + "\",\"runtime\":\"84 min\"}}");
                },
                new GenericMediaClient.ParsedTitle("Beauty and the Beast", 0, 0, 1991), 0L, null);
        org.junit.Assert.assertNotNull(hit1991);
        assertEquals("tt0100010", hit1991.imdb);
        assertEquals(1991, hit1991.year);
        assertEquals(GenericMediaClient.MAX_META_CANDIDATES, exactCalls.get());

        // Tolerance +-1 year (1992 matches 1991 at index 10)
        java.util.concurrent.atomic.AtomicInteger tolCalls = new java.util.concurrent.atomic.AtomicInteger();
        GenericMediaClient.CinemetaHit hit1992 = GenericMediaClient.resolveCinemeta(
                (type, q) -> "movie".equals(type) ? fourteenMovies : new org.json.JSONArray(),
                (type, id) -> {
                    tolCalls.incrementAndGet();
                    int idx = Integer.parseInt(id.substring(5));
                    return new org.json.JSONObject("{\"meta\":{\"id\":\"" + id + "\",\"type\":\"movie\","
                            + "\"name\":\"Beauty and the Beast\",\"year\":\"" + years[idx] + "\"}}");
                },
                new GenericMediaClient.ParsedTitle("Beauty and the Beast", 0, 0, 1992), 0L, null);
        org.junit.Assert.assertNotNull(hit1992);
        assertEquals("tt0100010", hit1992.imdb);
        assertEquals(GenericMediaClient.MAX_META_CANDIDATES, tolCalls.get());

        // Tie-break: if meta returns identical scores for index 0 and prioritized index 10, original catalog order (index 0) wins
        GenericMediaClient.CinemetaHit tieWin = GenericMediaClient.resolveCinemeta(
                (type, q) -> "movie".equals(type) ? fourteenMovies : new org.json.JSONArray(),
                (type, id) -> new org.json.JSONObject("{\"meta\":{\"id\":\"" + id + "\",\"type\":\"movie\","
                        + "\"name\":\"Beauty and the Beast\",\"year\":\"1991\"}}"),
                new GenericMediaClient.ParsedTitle("Beauty and the Beast", 0, 0, 1991), 0L, null);
        org.junit.Assert.assertNotNull(tieWin);
        assertEquals("tt0100000", tieWin.imdb);

        // Series air-year span prioritized before cap (index 8 has "1999–2006", queried with year 2003)
        org.json.JSONArray tenSeries = new org.json.JSONArray();
        for (int i = 0; i < 10; i++) {
            String rel = (i == 8) ? "1999–2006" : String.valueOf(2015 + i);
            tenSeries.put(new org.json.JSONObject()
                    .put("imdb_id", String.format(java.util.Locale.ROOT, "tt020%04d", i))
                    .put("name", "Cold Case Files")
                    .put("releaseInfo", rel));
        }
        GenericMediaClient.CinemetaHit seriesHit = GenericMediaClient.resolveCinemeta(
                (type, q) -> "series".equals(type) ? tenSeries : new org.json.JSONArray(),
                (type, id) -> {
                    String rel = "tt0200008".equals(id) ? "1999–2006" : "2020";
                    return new org.json.JSONObject("{\"meta\":{\"id\":\"" + id + "\",\"type\":\"series\","
                            + "\"name\":\"Cold Case Files\",\"releaseInfo\":\"" + rel + "\"}}");
                },
                new GenericMediaClient.ParsedTitle("Cold Case Files", 1, 1, 2003), 0L, null);
        org.junit.Assert.assertNotNull(seriesHit);
        assertEquals("tt0200008", seriesHit.imdb);
    }

    @Test public void parallelMovieSearchThrowsOnNetworkFailureOrTimeoutAndSeriesFailureFallsBack() throws Exception {
        org.json.JSONArray movieCat = new org.json.JSONArray(
                "[{\"imdb_id\":\"tt0133093\",\"name\":\"The Matrix\",\"releaseInfo\":\"1999\"}]");

        // 1. Movie IOException while series succeeds -> throws IOException so ensureOnlineMetadata retries later
        java.util.concurrent.atomic.AtomicInteger movieAttempts = new java.util.concurrent.atomic.AtomicInteger();
        GenericMediaClient.CinemetaCatalogFn flakyMovieCat = (type, q) -> {
            if ("movie".equals(type)) {
                if (movieAttempts.incrementAndGet() == 1) throw new java.io.IOException("network down");
                return movieCat;
            }
            return new org.json.JSONArray();
        };
        GenericMediaClient client = new GenericMediaClient("com.nuvio.tv", null, flakyMovieCat, (t, id) -> null);
        Info info = new Info();
        info.title = "The Matrix|The Matrix||1999|";
        info.duration = 136L * 60_000L;

        assertFalse(client.ensureOnlineMetadata(info));
        assertEquals("", info.imdb);
        assertTrue(client.ensureOnlineMetadata(info));
        assertEquals("tt0133093", info.imdb);
        assertEquals(2, movieAttempts.get());

        // 2. Movie timeout while series succeeds -> throws IOException
        GenericMediaClient.CinemetaCatalogFn slowMovieCat = (type, q) -> {
            if ("movie".equals(type)) {
                try { Thread.sleep(2_000L); } catch (InterruptedException ie) { Thread.currentThread().interrupt(); }
                return movieCat;
            }
            return new org.json.JSONArray();
        };
        boolean threwTimeout = false;
        try {
            GenericMediaClient.searchMovieAndSeriesParallel(slowMovieCat, "The Matrix", null, 120L);
        } catch (java.io.IOException expected) {
            threwTimeout = true;
        }
        assertTrue("Expected IOException when movie catalog times out", threwTimeout);

        // 3. Series IOException while movie succeeds -> keeps movie result without failing
        GenericMediaClient.CinemetaCatalogFn failingSeriesCat = (type, q) -> {
            if ("series".equals(type)) throw new java.io.IOException("series error");
            return movieCat;
        };
        GenericMediaClient.CinemetaHit movieOnly = GenericMediaClient.resolveCinemeta(
                failingSeriesCat, (t, id) -> null,
                new GenericMediaClient.ParsedTitle("The Matrix", 0, 0, 1999), 136L * 60_000L, null);
        org.junit.Assert.assertNotNull(movieOnly);
        assertEquals("tt0133093", movieOnly.imdb);
    }
}
