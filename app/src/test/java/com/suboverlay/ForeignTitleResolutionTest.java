package com.suboverlay;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;
import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.Test;

/**
 * Offline unit tests for Task 4:
 * - Multilingual title verification via Wikidata SPARQL (no hardcoded language list)
 * - Wikidata timeout & HTTP 429 cooldown fallback rules
 * - AI title resolution fallback, privacy gate, strict Cinemeta verification, and caching
 * - Task 1 fixes: British "Series N", Korean "시즌N E03", catalog vs meta year, parseMeta released,
 *   and ARTIST==ALBUM restriction to Dartotsu & AnymeX.
 */
public class ForeignTitleResolutionTest {

    // =========================================================================
    // Requirement B: Task 1's four fixes
    // =========================================================================

    @Test public void task1FixBritishSeriesSeasonParsing() {
        GenericMediaClient.ParsedTitle inTitle = GenericMediaClient.parseTitle(
                "|Sherlock Series 2 Episode 3|||");
        assertEquals("Sherlock", inTitle.query);
        assertEquals(2, inTitle.season);
        assertEquals(3, inTitle.episode);

        GenericMediaClient.ParsedTitle inArtist = GenericMediaClient.parseTitle(
                "Sherlock|Sherlock||Series 2 Episode 3 - The Reichenbach Fall|");
        assertEquals("Sherlock", inArtist.query);
        assertEquals(2, inArtist.season);
        assertEquals(3, inArtist.episode);
        assertEquals("The Reichenbach Fall", inArtist.episodeTitle);

        GenericMediaClient.ParsedTitle trailingSeries = GenericMediaClient.parseTitle(
                "Sherlock Series 2|Sherlock Series 2||Ep 3|");
        assertEquals("Sherlock", trailingSeries.query);
        assertEquals(2, trailingSeries.season);
        assertEquals(3, trailingSeries.episode);

        // "Series" without an immediately following digit must NOT match
        GenericMediaClient.ParsedTitle notSeason = GenericMediaClient.parseTitle(
                "A Series of Unfortunate Events|A Series of Unfortunate Events|||");
        assertEquals("A Series of Unfortunate Events", notSeason.query);
        assertEquals(0, notSeason.season);
        assertEquals(0, notSeason.episode);

        // Ordinal BEFORE "Series" must NOT match as season 2 (only "Series <digits>")
        GenericMediaClient.ParsedTitle ordinalBefore = GenericMediaClient.parseTitle(
                "Show|Show||2nd Series Episode 3|");
        assertEquals(1, ordinalBefore.season);
        assertEquals(3, ordinalBefore.episode);
    }

    @Test public void task1FixKoreanSeasonFollowedByECode() {
        GenericMediaClient.ParsedTitle p1 = GenericMediaClient.parseTitle(
                "|오징어 게임 시즌2 E03|||");
        assertEquals("오징어 게임", p1.query);
        assertEquals(2, p1.season);
        assertEquals(3, p1.episode);

        GenericMediaClient.ParsedTitle p2 = GenericMediaClient.parseTitle(
                "오징어 게임|오징어 게임||시즌 2 E3 - Title|");
        assertEquals("오징어 게임", p2.query);
        assertEquals(2, p2.season);
        assertEquals(3, p2.episode);
        assertEquals("Title", p2.episodeTitle);

        GenericMediaClient.ParsedTitle p3 = GenericMediaClient.parseTitle(
                "|오징어 게임 시즌2 e03|||");
        assertEquals("오징어 게임", p3.query);
        assertEquals(2, p3.season);
        assertEquals(3, p3.episode);
    }

    @Test public void task1FixCatalogVsMetaYearAndParseMetaReleased() throws Exception {
        // tt2316801: catalog says 2014, detail page says 2016 -> either year must match
        JSONArray catalog = new JSONArray("["
                + "{\"imdb_id\":\"tt0000001\",\"name\":\"Same Title\",\"releaseInfo\":\"2010\"},"
                + "{\"imdb_id\":\"tt2316801\",\"name\":\"Same Title\",\"releaseInfo\":\"2014\"}"
                + "]");
        List<GenericMediaClient.CinemetaCandidate> cands =
                GenericMediaClient.extractExactMatches(catalog, "movie", "Same Title");
        Map<String, GenericMediaClient.CinemetaMeta> metas = new HashMap<>();
        metas.put("tt0000001", GenericMediaClient.parseMeta(new JSONObject(
                "{\"meta\":{\"id\":\"tt0000001\",\"type\":\"movie\",\"name\":\"Same Title\",\"year\":\"2010\"}}"),
                "movie", cands.get(0)));
        metas.put("tt2316801", GenericMediaClient.parseMeta(new JSONObject(
                "{\"meta\":{\"id\":\"tt2316801\",\"type\":\"movie\",\"name\":\"Same Title\",\"year\":\"2016\"}}"),
                "movie", cands.get(1)));

        GenericMediaClient.DisambiguationResult matchCatalogYear = GenericMediaClient.chooseCandidate(
                cands, metas, new GenericMediaClient.ParsedTitle("Same Title", 0, 0, 2014), 0L);
        assertEquals("tt2316801", matchCatalogYear.hit.imdb);
        assertEquals(2014, matchCatalogYear.hit.year);
        assertEquals("year", matchCatalogYear.reason);

        GenericMediaClient.DisambiguationResult matchMetaYear = GenericMediaClient.chooseCandidate(
                cands, metas, new GenericMediaClient.ParsedTitle("Same Title", 0, 0, 2016), 0L);
        assertEquals("tt2316801", matchMetaYear.hit.imdb);
        assertEquals(2016, matchMetaYear.hit.year);
        assertEquals("year", matchMetaYear.reason);

        // The Office tt0386676: releaseInfo 2005–2013 must NOT be pulled earlier to 2001 by a bad episode released date
        JSONObject officeJson = new JSONObject("{\"meta\":{"
                + "\"id\":\"tt0386676\",\"type\":\"series\",\"name\":\"The Office\","
                + "\"releaseInfo\":\"2005–2013\","
                + "\"videos\":["
                + "{\"season\":1,\"episode\":1,\"name\":\"Pilot\",\"released\":\"2001-07-09T00:00:00.000Z\"},"
                + "{\"season\":1,\"episode\":2,\"name\":\"Diversity Day\",\"released\":\"2005-03-29T00:00:00.000Z\"}"
                + "]}}");
        GenericMediaClient.CinemetaMeta officeMeta = GenericMediaClient.parseMeta(officeJson, "series", null);
        assertNotNull(officeMeta);
        assertEquals(2005, officeMeta.startYear);
        assertEquals(2013, officeMeta.endYear);

        // When releaseInfo and year are BOTH absent, parseMeta still derives startYear/endYear from episode released
        JSONObject noRelJson = new JSONObject("{\"meta\":{"
                + "\"id\":\"tt9990001\",\"type\":\"series\",\"name\":\"No ReleaseInfo\","
                + "\"videos\":["
                + "{\"season\":1,\"episode\":1,\"name\":\"Ep1\",\"released\":\"2018-05-01T00:00:00.000Z\"},"
                + "{\"season\":2,\"episode\":1,\"name\":\"Ep2\",\"released\":\"2020-06-01T00:00:00.000Z\"}"
                + "]}}");
        GenericMediaClient.CinemetaMeta derivedMeta = GenericMediaClient.parseMeta(noRelJson, "series", null);
        assertNotNull(derivedMeta);
        assertEquals(2018, derivedMeta.startYear);
        assertEquals(2020, derivedMeta.endYear);
    }

    @Test public void task1FixArtistEqualsAlbumRestrictedToDartotsuAndAnymex() {
        // VLC / Next Player / unknown player: ARTIST == ALBUM must NOT override normal TITLE
        GenericMediaClient.ParsedTitle vlc = GenericMediaClient.parseTitle(
                "|Inception|Sci-Fi Collection|Sci-Fi Collection|", "org.videolan.vlc");
        assertEquals("Inception", vlc.query);

        GenericMediaClient.ParsedTitle nextPlayer = GenericMediaClient.parseTitle(
                "|The Matrix|Movies|Movies|", "dev.anilbeesetti.nextplayer");
        assertEquals("The Matrix", nextPlayer.query);

        GenericMediaClient.ParsedTitle unknownPkg = GenericMediaClient.parseTitle(
                "|Inception|Sci-Fi Collection|Sci-Fi Collection|", null);
        assertEquals("Inception", unknownPkg.query);

        // Other players STILL swap when TITLE is an episode label (e.g. "Ep 5: Hero")
        GenericMediaClient.ParsedTitle vlcEpLabel = GenericMediaClient.parseTitle(
                "|Ep 5: Hero|Frieren|Frieren|", "org.videolan.vlc");
        assertEquals("Frieren", vlcEpLabel.query);
        assertEquals(1, vlcEpLabel.season);
        assertEquals(5, vlcEpLabel.episode);
        assertEquals("Hero", vlcEpLabel.episodeTitle);

        // Dartotsu and AnymeX still use ARTIST == ALBUM as show name even when TITLE is not an episode label
        GenericMediaClient.ParsedTitle dartotsu = GenericMediaClient.parseTitle(
                "|Phantoms of the Dead|Frieren|Frieren|", "ani.aayush262.dartotsu");
        assertEquals("Frieren", dartotsu.query);

        GenericMediaClient.ParsedTitle anymex = GenericMediaClient.parseTitle(
                "|Phantoms of the Dead|Frieren|Frieren|", "com.ryan.anymex");
        assertEquals("Frieren", anymex.query);
    }

    // =========================================================================
    // Requirement A.1: English / exact first result never calls Wikidata or AI
    // =========================================================================

    @Test public void englishTitleExactFirstResultNeverCallsWikidataOrAi() throws Exception {
        AtomicInteger wdCalls = new AtomicInteger();
        AtomicInteger aiCalls = new AtomicInteger();
        GenericMediaClient.CinemetaCatalogFn catFn = (type, q) -> {
            if ("movie".equals(type) && "The Shawshank Redemption".equals(q)) {
                return new JSONArray("[{\"imdb_id\":\"tt0111161\",\"name\":\"The Shawshank Redemption\",\"releaseInfo\":\"1994\"}]");
            }
            if ("series".equals(type) && "Breaking Bad".equals(q)) {
                return new JSONArray("[{\"imdb_id\":\"tt0903747\",\"name\":\"Breaking Bad\",\"releaseInfo\":\"2008-2013\"}]");
            }
            return new JSONArray();
        };
        GenericMediaClient.WikidataFn wdFn = ids -> {
            wdCalls.incrementAndGet();
            return Collections.emptyMap();
        };
        GenericMediaClient.AiTitleFn aiFn = (raw, p, dur) -> {
            aiCalls.incrementAndGet();
            return new GenericMediaClient.AiTitleResult("ShouldNotRun", 1994);
        };

        GenericMediaClient client = new GenericMediaClient("com.nuvio.tv", null, catFn, (t, id) -> null, wdFn, aiFn);
        Emby.Playing moviePlay = client.playing("The Shawshank Redemption|The Shawshank Redemption|||", 142L * 60_000L, false);
        assertNotNull(moviePlay);
        assertEquals("tt0111161", client.info(moviePlay).imdb);

        Emby.Playing seriesPlay = client.playing("Breaking Bad|Breaking Bad||S01E01|", 47L * 60_000L, false);
        assertNotNull(seriesPlay);
        assertEquals("tt0903747", client.info(seriesPlay).imdb);

        assertEquals(0, wdCalls.get());
        assertEquals(0, aiCalls.get());
    }

    // =========================================================================
    // Requirement A.2: Multilingual Wikidata verification across scripts
    // =========================================================================

    @Test public void wikidataVerifiesMultilingualMoviesAndSeriesAcrossScripts() throws Exception {
        // Verify SPARQL builder sends ONLY validated IMDb IDs and never titles
        String sparql = GenericMediaClient.buildWikidataSparql(Arrays.asList("tt0111161", "bad\"id", "tt0110357"));
        assertTrue(sparql.contains("\"tt0111161\" \"tt0110357\""));
        assertFalse(sparql.contains("bad"));

        // Verify SPARQL JSON parser
        String wdJson = "{\"results\":{\"bindings\":["
                + "{\"i\":{\"value\":\"tt0111161\"},\"l\":{\"value\":\"Les Évadés\"}},"
                + "{\"i\":{\"value\":\"tt0111161\"},\"l\":{\"value\":\"Побег из Шоушенка\"}}"
                + "]}}";
        Map<String, Set<String>> parsedBindings = GenericMediaClient.parseWikidataBindings(wdJson);
        assertTrue(parsedBindings.get("tt0111161").contains("Les Évadés"));
        assertTrue(parsedBindings.get("tt0111161").contains("Побег из Шоушенка"));

        // Test movie verification across French, Spanish, German, Russian, Chinese (Trad/Simp + trailing parens),
        // Japanese, Korean, Hindi, Arabic, Hebrew, Thai, Greek, Swedish, Turkish
        String[][] movieCases = {
                // { query, imdbId, cinemetaName, wikidataLabel }
                { "Les Évadés", "tt0111161", "The Shawshank Redemption", "Les Évadés (film)" },
                { "Cadena perpetua", "tt0111161", "The Shawshank Redemption", "Cadena perpetua" },
                { "Die Verurteilten", "tt0111161", "The Shawshank Redemption", "Die Verurteilten" },
                { "Побег из Шоушенка", "tt0111161", "The Shawshank Redemption", "Побег из Шоушенка" },
                { "獅子王", "tt0110357", "The Lion King", "狮子王（電影）" },
                { "ショーシャンクの空に", "tt0111161", "The Shawshank Redemption", "ショーシャンクの空に" },
                { "쇼생크 탈출", "tt0111161", "The Shawshank Redemption", "쇼생크 탈출" },
                { "द लायन किंग", "tt0110357", "The Lion King", "द लायन किंग" },
                { "الأسد الملك", "tt0110357", "The Lion King", "الأسد الملك" },
                { "חומות של תקווה", "tt0111161", "The Shawshank Redemption", "חומות של תקווה" },
                { "เดอะ ไลอ้อน คิง", "tt0110357", "The Lion King", "เดอะ ไลอ้อน คิง" },
                { "Ο Βασιλιάς των Λιονταριών", "tt0110357", "The Lion King", "Ο Βασιλιάς των Λιονταριών" },
                { "Nyckeln till frihet", "tt0111161", "The Shawshank Redemption", "Nyckeln till frihet" },
                { "Esaretin Bedeli", "tt0111161", "The Shawshank Redemption", "Esaretin Bedeli" }
        };

        for (String[] tc : movieCases) {
            final String q = tc[0], imdb = tc[1], cmName = tc[2], wdLabel = tc[3];
            AtomicInteger wdCalls = new AtomicInteger();
            AtomicInteger aiCalls = new AtomicInteger();
            GenericMediaClient.CinemetaCatalogFn catFn = (type, query) -> "movie".equals(type)
                    ? new JSONArray("[{\"imdb_id\":\"" + imdb + "\",\"name\":\"" + cmName + "\",\"releaseInfo\":\"1994\"}]")
                    : new JSONArray();
            GenericMediaClient.WikidataFn wdFn = ids -> {
                wdCalls.incrementAndGet();
                assertTrue("At most 3 IDs per catalog", ids.size() <= 3);
                Map<String, Set<String>> map = new HashMap<>();
                map.put(imdb, new HashSet<>(Collections.singletonList(wdLabel)));
                return map;
            };
            GenericMediaClient.AiTitleFn aiFn = (raw, p, d) -> { aiCalls.incrementAndGet(); return null; };

            GenericMediaClient client = new GenericMediaClient("com.nuvio.tv", null, catFn, (t, id) -> null, wdFn, aiFn);
            Emby.Playing play = client.playing(q + "|" + q + "|||", 100L * 60_000L, false);
            assertNotNull("Expected match for " + q, play);
            assertEquals("IMDb mismatch for " + q, imdb, client.info(play).imdb);
            assertEquals("Official name mismatch for " + q, cmName, client.info(play).name);
            assertEquals("Single Wikidata call for " + q, 1, wdCalls.get());
            assertEquals("No AI call needed for " + q, 0, aiCalls.get());
        }

        // Series verification: French "Le Trône de fer" S01E01 and Chinese "絕命毒師" S01E01 (verified against Simplified label)
        GenericMediaClient.CinemetaCatalogFn seriesCat = (type, q) -> {
            if (!"series".equals(type)) return new JSONArray();
            if (q.contains("Trône")) {
                return new JSONArray("[{\"imdb_id\":\"tt0944947\",\"name\":\"Game of Thrones\",\"releaseInfo\":\"2011-2019\"}]");
            }
            return new JSONArray("[{\"imdb_id\":\"tt0903747\",\"name\":\"Breaking Bad\",\"releaseInfo\":\"2008-2013\"}]");
        };
        GenericMediaClient.CinemetaMetaFn seriesMeta = (type, id) -> new JSONObject("{\"meta\":{"
                + "\"id\":\"" + id + "\",\"type\":\"series\",\"name\":\""
                + ("tt0944947".equals(id) ? "Game of Thrones" : "Breaking Bad") + "\","
                + "\"videos\":[{\"season\":1,\"episode\":1,\"name\":\"Pilot\"}]}}");
        GenericMediaClient.WikidataFn seriesWd = ids -> {
            Map<String, Set<String>> map = new HashMap<>();
            map.put("tt0944947", new HashSet<>(Collections.singletonList("Le Trône de fer")));
            map.put("tt0903747", new HashSet<>(Collections.singletonList("绝命毒师")));
            return map;
        };

        GenericMediaClient sClient = new GenericMediaClient("com.nuvio.tv", null, seriesCat, seriesMeta, seriesWd, null);
        Emby.Playing got = sClient.playing("Le Trône de fer|Le Trône de fer||Saison 1 Épisode 1|", 55L * 60_000L, false);
        assertNotNull(got);
        assertEquals("tt0944947", sClient.info(got).imdb);

        Emby.Playing bb = sClient.playing("絕命毒師|絕命毒師||第1季第1集|", 47L * 60_000L, false);
        assertNotNull(bb);
        assertEquals("tt0903747", sClient.info(bb).imdb);
    }

    @Test public void wikidataOnlyChecksTopThreeNonMatchingCandidates() throws Exception {
        JSONArray fiveMovies = new JSONArray("["
                + "{\"imdb_id\":\"tt0000001\",\"name\":\"Wrong One\",\"releaseInfo\":\"2001\"},"
                + "{\"imdb_id\":\"tt0000002\",\"name\":\"Wrong Two\",\"releaseInfo\":\"2002\"},"
                + "{\"imdb_id\":\"tt0000003\",\"name\":\"Wrong Three\",\"releaseInfo\":\"2003\"},"
                + "{\"imdb_id\":\"tt0000004\",\"name\":\"Fourth Movie\",\"releaseInfo\":\"2004\"},"
                + "{\"imdb_id\":\"tt0000005\",\"name\":\"Fifth Movie\",\"releaseInfo\":\"2005\"}"
                + "]");
        AtomicReference<List<String>> queriedIds = new AtomicReference<>();
        GenericMediaClient.WikidataFn wdFn = ids -> {
            queriedIds.set(ids);
            Map<String, Set<String>> map = new HashMap<>();
            // 4th candidate has matching label, but must NOT have been queried
            map.put("tt0000004", new HashSet<>(Collections.singletonList("Titre Inconnu")));
            return map;
        };
        GenericMediaClient.CinemetaHit hit = GenericMediaClient.resolveCinemeta(
                (type, q) -> "movie".equals(type) ? fiveMovies : new JSONArray(),
                (t, id) -> null, wdFn, null,
                new GenericMediaClient.ParsedTitle("Titre Inconnu", 0, 0, 0),
                0L, false, new GenericMediaClient.WikidataCooldown(), 5000L, null, null);
        assertNull(hit);
        assertNotNull(queriedIds.get());
        assertEquals(Arrays.asList("tt0000001", "tt0000002", "tt0000003"), queriedIds.get());
    }

    @Test public void wikidataDisambiguatesBothLionKingMoviesByRuntimeAndYear() throws Exception {
        JSONArray lkCatalog = new JSONArray("["
                + "{\"imdb_id\":\"tt6105098\",\"name\":\"The Lion King\",\"releaseInfo\":\"2019\"},"
                + "{\"imdb_id\":\"tt0110357\",\"name\":\"The Lion King\",\"releaseInfo\":\"1994\"}"
                + "]");
        Map<String, JSONObject> metas = new HashMap<>();
        metas.put("tt6105098", new JSONObject("{\"meta\":{\"id\":\"tt6105098\",\"type\":\"movie\",\"name\":\"The Lion King\",\"year\":\"2019\",\"runtime\":\"118 min\"}}"));
        metas.put("tt0110357", new JSONObject("{\"meta\":{\"id\":\"tt0110357\",\"type\":\"movie\",\"name\":\"The Lion King\",\"year\":\"1994\",\"runtime\":\"89 min\"}}"));

        AtomicInteger wdCalls = new AtomicInteger();
        GenericMediaClient.WikidataFn wdFn = ids -> {
            wdCalls.incrementAndGet();
            Map<String, Set<String>> m = new HashMap<>();
            m.put("tt6105098", new HashSet<>(Collections.singletonList("Le Roi lion")));
            m.put("tt0110357", new HashSet<>(Collections.singletonList("Le Roi Lion")));
            return m;
        };

        GenericMediaClient client = new GenericMediaClient("com.nuvio.app", null,
                (t, q) -> "movie".equals(t) ? lkCatalog : new JSONArray(),
                (t, id) -> metas.get(id), wdFn, null);

        // 89 min -> picks 1994
        Emby.Playing p1994 = client.playing("Le Roi Lion|Le Roi Lion|||", 89L * 60_000L, false);
        assertNotNull(p1994);
        assertEquals("tt0110357", client.info(p1994).imdb);
        assertEquals(1994, client.info(p1994).year);
        assertEquals(1, wdCalls.get());

        // 118 min -> picks 2019
        Emby.Playing p2019 = client.playing("Le Roi Lion|Le Roi Lion|||", 118L * 60_000L, false);
        assertNotNull(p2019);
        assertEquals("tt6105098", client.info(p2019).imdb);
        assertEquals(2019, client.info(p2019).year);

        // Year 1994 without duration -> picks 1994
        Emby.Playing pYear = client.playing("Le Roi Lion|Le Roi Lion||1994|", 0L, false);
        assertNotNull(pYear);
        assertEquals("tt0110357", client.info(pYear).imdb);
    }

    @Test public void urgencesExactAndVerifiedCompeteAndExactWinsTie() throws Exception {
        // Cinemeta returns [0] ER (tt0108757), [1] Urgences (tt10405600, 2019)
        JSONArray catalog = new JSONArray("["
                + "{\"imdb_id\":\"tt0108757\",\"name\":\"ER\",\"releaseInfo\":\"1994-2009\"},"
                + "{\"imdb_id\":\"tt10405600\",\"name\":\"Urgences\",\"releaseInfo\":\"2019\"}"
                + "]");
        Map<String, JSONObject> metas = new HashMap<>();
        metas.put("tt0108757", new JSONObject("{\"meta\":{\"id\":\"tt0108757\",\"type\":\"series\",\"name\":\"ER\","
                + "\"releaseInfo\":\"1994-2009\",\"runtime\":\"44 min\","
                + "\"videos\":["
                + "{\"season\":1,\"episode\":1,\"name\":\"24 Hours\"},"
                + "{\"season\":5,\"episode\":1,\"name\":\"Day for Knight\"}"
                + "]}}"));
        metas.put("tt10405600", new JSONObject("{\"meta\":{\"id\":\"tt10405600\",\"type\":\"series\",\"name\":\"Urgences\","
                + "\"releaseInfo\":\"2019\",\"runtime\":\"44 min\","
                + "\"videos\":[{\"season\":1,\"episode\":1,\"name\":\"Episode 1\"}]}}"));

        GenericMediaClient.WikidataFn wdFn = ids -> {
            Map<String, Set<String>> m = new HashMap<>();
            m.put("tt0108757", new HashSet<>(Collections.singletonList("Urgences")));
            return m;
        };
        GenericMediaClient client = new GenericMediaClient("com.nuvio.tv", null,
                (t, q) -> "series".equals(t) ? catalog : new JSONArray(),
                (t, id) -> metas.get(id), wdFn, null);

        // 1. Tie (S01E01, no year, no episode title, same runtime) -> exact "Urgences" (2019) wins
        Emby.Playing tie = client.playing("Urgences|Urgences||S01E01|", 44L * 60_000L, false);
        assertNotNull(tie);
        assertEquals("tt10405600", client.info(tie).imdb);

        // 2. Episode title "24 Hours" -> ER wins
        Emby.Playing epWin = client.playing("Urgences|Urgences||S1 E1 - 24 Hours|", 44L * 60_000L, false);
        assertNotNull(epWin);
        assertEquals("tt0108757", client.info(epWin).imdb);

        // 3. Year 1994 -> ER wins
        Emby.Playing yrWin = client.playing("Urgences (1994)|Urgences (1994)||S01E01|", 44L * 60_000L, false);
        assertNotNull(yrWin);
        assertEquals("tt0108757", client.info(yrWin).imdb);

        // 4. S05E01 (only exists in ER, missing in 2019 Urgences) -> ER wins
        Emby.Playing s5Win = client.playing("Urgences|Urgences||S05E01|", 44L * 60_000L, false);
        assertNotNull(s5Win);
        assertEquals("tt0108757", client.info(s5Win).imdb);
    }

    @Test public void verifiedSeriesMissingEpisodeOrWithoutSeasonEpRejected() throws Exception {
        AtomicInteger aiCalls = new AtomicInteger();
        GenericMediaClient.CinemetaCatalogFn catFn = (t, q) -> "series".equals(t)
                ? new JSONArray("[{\"imdb_id\":\"tt0944947\",\"name\":\"Game of Thrones\",\"releaseInfo\":\"2011-2019\"}]")
                : new JSONArray();
        GenericMediaClient.CinemetaMetaFn metaFn = (t, id) -> new JSONObject("{\"meta\":{"
                + "\"id\":\"tt0944947\",\"type\":\"series\",\"name\":\"Game of Thrones\","
                + "\"releaseInfo\":\"2011-2019\","
                + "\"videos\":[{\"season\":1,\"episode\":1,\"name\":\"Winter Is Coming\"}]}}");
        GenericMediaClient.WikidataFn wdFn = ids -> {
            Map<String, Set<String>> m = new HashMap<>();
            m.put("tt0944947", new HashSet<>(Arrays.asList("Le Trône de fer", "權力遊戲")));
            return m;
        };
        GenericMediaClient.AiTitleFn aiFn = (raw, p, d) -> {
            aiCalls.incrementAndGet();
            return new GenericMediaClient.AiTitleResult("Game of Thrones", 2011);
        };

        GenericMediaClient client = new GenericMediaClient("com.nuvio.tv", null, catFn, metaFn, wdFn, aiFn);

        // Verified series, but S99E01 does not exist -> must return null
        assertNull(client.playing("Le Trône de fer|Le Trône de fer||S99E01|", 55L * 60_000L, false));

        // Verified series, but NO season/episode -> treated as not found (same as Task 1)
        assertNull(client.playing("權力遊戲|權力遊戲|||", 55L * 60_000L, false));

        assertEquals(0, aiCalls.get());
    }

    @Test public void homeVideosRejectedByWikidata() throws Exception {
        // 1. "vacances 2025 plage" -> Cinemeta returns unrelated beach documentary
        // 2. "生日派對" -> Cinemeta returns "Totem"
        GenericMediaClient.CinemetaCatalogFn catFn = (t, q) -> {
            if (!"movie".equals(t)) return new JSONArray();
            if (q.contains("vacances")) {
                return new JSONArray("[{\"imdb_id\":\"tt7770001\",\"name\":\"The Beach Documentary\",\"releaseInfo\":\"2020\"}]");
            }
            return new JSONArray("[{\"imdb_id\":\"tt7770002\",\"name\":\"Totem\",\"releaseInfo\":\"2023\"}]");
        };
        GenericMediaClient.WikidataFn wdFn = ids -> {
            Map<String, Set<String>> m = new HashMap<>();
            m.put("tt7770001", new HashSet<>(Collections.singletonList("La Plage")));
            m.put("tt7770002", new HashSet<>(Arrays.asList("Totem", "圖騰")));
            return m;
        };

        GenericMediaClient client = new GenericMediaClient("org.videolan.vlc", null, catFn, (t, id) -> null, wdFn, null);
        assertNull(client.playing("vacances 2025 plage|vacances 2025 plage|||", 15L * 60_000L, false));
        assertNull(client.playing("生日派對|生日派對|||", 12L * 60_000L, false));
    }

    // =========================================================================
    // Requirement A.3: Wikidata timeout & HTTP 429 cooldown fallback
    // =========================================================================

    @Test public void wikidataTimeoutFallsBackOnlyOnYearOrTightDuration() throws Exception {
        JSONArray catalog = new JSONArray(
                "[{\"imdb_id\":\"tt0111161\",\"name\":\"The Shawshank Redemption\",\"releaseInfo\":\"1994\"}]");
        JSONObject meta142 = new JSONObject(
                "{\"meta\":{\"id\":\"tt0111161\",\"type\":\"movie\",\"name\":\"The Shawshank Redemption\",\"year\":\"1994\",\"runtime\":\"142 min\"}}");
        JSONObject meta60 = new JSONObject(
                "{\"meta\":{\"id\":\"tt0111161\",\"type\":\"movie\",\"name\":\"The Shawshank Redemption\",\"year\":\"1994\",\"runtime\":\"60 min\"}}");
        JSONObject meta35 = new JSONObject(
                "{\"meta\":{\"id\":\"tt0111161\",\"type\":\"movie\",\"name\":\"The Shawshank Redemption\",\"year\":\"1994\",\"runtime\":\"35 min\"}}");

        AtomicInteger wdCalls = new AtomicInteger();
        GenericMediaClient.WikidataFn slowWd = ids -> {
            wdCalls.incrementAndGet();
            try { Thread.sleep(1_000L); } catch (InterruptedException ie) { Thread.currentThread().interrupt(); }
            return Collections.emptyMap();
        };

        // 1. Timeout + no year + wrong duration -> rejected, no retry (1 call)
        GenericMediaClient.CinemetaHit miss = GenericMediaClient.resolveCinemeta(
                (t, q) -> "movie".equals(t) ? catalog : new JSONArray(),
                (t, id) -> meta142, slowWd, null,
                new GenericMediaClient.ParsedTitle("Les Évadés", 0, 0, 0),
                100L * 60_000L, false, new GenericMediaClient.WikidataCooldown(), 80L, null, null);
        assertNull(miss);
        assertEquals(1, wdCalls.get());

        // 2. Timeout + matching year (1994) -> adopted
        GenericMediaClient.CinemetaHit yearOk = GenericMediaClient.resolveCinemeta(
                (t, q) -> "movie".equals(t) ? catalog : new JSONArray(),
                (t, id) -> meta142, slowWd, null,
                new GenericMediaClient.ParsedTitle("Les Évadés", 0, 0, 1994),
                0L, false, new GenericMediaClient.WikidataCooldown(), 80L, null, null);
        assertNotNull(yearOk);
        assertEquals("tt0111161", yearOk.imdb);

        // 3. Timeout + tight duration (140 min vs 142 min: diff=2m <= 2m and 1.4% <= 2%, >= 40m) -> adopted
        GenericMediaClient.CinemetaHit durOk = GenericMediaClient.resolveCinemeta(
                (t, q) -> "movie".equals(t) ? catalog : new JSONArray(),
                (t, id) -> meta142, slowWd, null,
                new GenericMediaClient.ParsedTitle("Les Évadés", 0, 0, 0),
                140L * 60_000L, false, new GenericMediaClient.WikidataCooldown(), 80L, null, null);
        assertNotNull(durOk);
        assertEquals("tt0111161", durOk.imdb);

        // 4. Timeout + within 2 min (58 vs 60) BUT > 2% (3.4%) -> rejected
        GenericMediaClient.CinemetaHit pctTooBig = GenericMediaClient.resolveCinemeta(
                (t, q) -> "movie".equals(t) ? catalog : new JSONArray(),
                (t, id) -> meta60, slowWd, null,
                new GenericMediaClient.ParsedTitle("Les Évadés", 0, 0, 0),
                58L * 60_000L, false, new GenericMediaClient.WikidataCooldown(), 80L, null, null);
        assertNull(pctTooBig);

        // 5. Timeout + exact duration 35 min (< 40 min) -> rejected
        GenericMediaClient.CinemetaHit tooShort = GenericMediaClient.resolveCinemeta(
                (t, q) -> "movie".equals(t) ? catalog : new JSONArray(),
                (t, id) -> meta35, slowWd, null,
                new GenericMediaClient.ParsedTitle("Les Évadés", 0, 0, 0),
                35L * 60_000L, false, new GenericMediaClient.WikidataCooldown(), 80L, null, null);
        assertNull(tooShort);
    }

    @Test public void wikidata429TriggersTenMinuteCooldown() throws Exception {
        JSONArray catalog = new JSONArray(
                "[{\"imdb_id\":\"tt0111161\",\"name\":\"The Shawshank Redemption\",\"releaseInfo\":\"1994\"}]");
        AtomicLong fakeClock = new AtomicLong(1_000_000L);
        GenericMediaClient.WikidataCooldown cooldown = new GenericMediaClient.WikidataCooldown(fakeClock::get);

        AtomicInteger wdCalls = new AtomicInteger();
        GenericMediaClient.WikidataFn rateLimitedThenOk = ids -> {
            int n = wdCalls.incrementAndGet();
            if (n == 1) throw new GenericMediaClient.WikidataRateLimitException();
            Map<String, Set<String>> m = new HashMap<>();
            m.put("tt0111161", new HashSet<>(Collections.singletonList("Les Évadés")));
            return m;
        };

        GenericMediaClient client = new GenericMediaClient("com.nuvio.tv", null,
                (t, q) -> "movie".equals(t) ? catalog : new JSONArray(),
                (t, id) -> null, rateLimitedThenOk, null, cooldown, 5000L);

        // Call 1 at t=0: gets 429, no year/runtime -> null, cooldown starts
        assertNull(client.playing("Les Évadés|Les Évadés|||", 0L, false));
        assertEquals(1, wdCalls.get());

        // Call 2 at t + 5 min: still cooling down -> Wikidata MUST NOT be called
        fakeClock.addAndGet(5L * 60_000L);
        assertNull(client.playing("Les Évadés|Les Évadés|||", 0L, false));
        assertEquals(1, wdCalls.get());

        // Call 3 at t + 10 min: cooldown expired -> Wikidata called again and succeeds
        fakeClock.addAndGet(5L * 60_000L);
        Emby.Playing ok = client.playing("Les Évadés|Les Évadés|||", 0L, false);
        assertNotNull(ok);
        assertEquals("tt0111161", client.info(ok).imdb);
        assertEquals(2, wdCalls.get());
    }

    // =========================================================================
    // Requirement A.4: AI title fallback, normalization, validation & privacy gate
    // =========================================================================

    @Test public void nonLatinNormalizationPreservesCombiningMarksAndRejectsEmpty() throws Exception {
        // Thai: vowel/tone marks preserved; distinct words stay distinct and non-empty
        String th1 = GenericMediaClient.normalize("เดอะ ไลอ้อน คิง");
        String th2 = GenericMediaClient.normalize("เดอะ ไลออน คิง");
        assertFalse(th1.isEmpty());
        assertNotEquals(th1, th2);

        // Hindi (Devanagari): matras preserved; distinct words stay distinct and non-empty
        String hi1 = GenericMediaClient.normalize("लायन किंग");
        String hi2 = GenericMediaClient.normalize("लियन किंग");
        assertFalse(hi1.isEmpty());
        assertNotEquals(hi1, hi2);

        // Arabic & Hebrew stay non-empty
        assertFalse(GenericMediaClient.normalize("الأسد الملك").isEmpty());
        assertFalse(GenericMediaClient.normalize("חומות של תקווה").isEmpty());

        // Punctuation-only normalizes to empty string
        assertEquals("", GenericMediaClient.normalize("...!!!---"));
        // Two punctuation-only strings must never match in Cinemeta or Wikidata
        JSONArray weird = new JSONArray("[{\"imdb_id\":\"tt0000001\",\"name\":\"!!!\"}]");
        assertTrue(GenericMediaClient.extractExactMatches(weird, "movie", "...").isEmpty());
    }

    @Test public void aiFallbackResolvesDutchVietnameseThaiArabicHebrewWithOriginalScript() throws Exception {
        Map<String, String> aiAnswers = new HashMap<>();
        aiAnswers.put("De leeuwenkoning", "The Lion King");
        aiAnswers.put("Nhà tù Shawshank", "The Shawshank Redemption");
        aiAnswers.put("เดอะ ไลอ้อน คิง", "The Lion King");
        aiAnswers.put("الأسد الملك", "The Lion King");
        aiAnswers.put("חומות של תקווה", "The Shawshank Redemption");

        GenericMediaClient.CinemetaCatalogFn catFn = (type, q) -> {
            if (!"movie".equals(type)) return new JSONArray();
            // Dutch & Vietnamese: Cinemeta first result is right, but Wikidata lacks spelling
            if ("De leeuwenkoning".equals(q) || "The Lion King".equals(q)) {
                return new JSONArray("["
                        + "{\"imdb_id\":\"tt6105098\",\"name\":\"The Lion King\",\"releaseInfo\":\"2019\"},"
                        + "{\"imdb_id\":\"tt0110357\",\"name\":\"The Lion King\",\"releaseInfo\":\"1994\"}"
                        + "]");
            }
            if ("Nhà tù Shawshank".equals(q) || "The Shawshank Redemption".equals(q)) {
                return new JSONArray("[{\"imdb_id\":\"tt0111161\",\"name\":\"The Shawshank Redemption\",\"releaseInfo\":\"1994\"}]");
            }
            // Thai, Arabic, Hebrew: Cinemeta returns no results for original title
            return new JSONArray();
        };
        GenericMediaClient.CinemetaMetaFn metaFn = (type, id) -> {
            if ("tt0110357".equals(id)) {
                return new JSONObject("{\"meta\":{\"id\":\"tt0110357\",\"type\":\"movie\",\"name\":\"The Lion King\",\"year\":\"1994\",\"runtime\":\"89 min\"}}");
            }
            if ("tt6105098".equals(id)) {
                return new JSONObject("{\"meta\":{\"id\":\"tt6105098\",\"type\":\"movie\",\"name\":\"The Lion King\",\"year\":\"2019\",\"runtime\":\"118 min\"}}");
            }
            return new JSONObject("{\"meta\":{\"id\":\"tt0111161\",\"type\":\"movie\",\"name\":\"The Shawshank Redemption\",\"year\":\"1994\",\"runtime\":\"142 min\"}}");
        };
        // Wikidata has no matching label for these 5
        GenericMediaClient.WikidataFn emptyWd = ids -> Collections.emptyMap();

        Object[][] cases = {
                { "De leeuwenkoning", 89L * 60_000L, "tt0110357" },
                { "Nhà tù Shawshank", 142L * 60_000L, "tt0111161" },
                { "เดอะ ไลอ้อน คิง", 89L * 60_000L, "tt0110357" },
                { "الأسد الملك", 89L * 60_000L, "tt0110357" },
                { "חומות של תקווה", 142L * 60_000L, "tt0111161" }
        };

        for (Object[] tc : cases) {
            String title = (String) tc[0];
            long dur = (Long) tc[1];
            String expectedImdb = (String) tc[2];
            AtomicReference<String> receivedByAi = new AtomicReference<>();
            GenericMediaClient.AiTitleFn aiFn = (raw, parsed, d) -> {
                receivedByAi.set(raw);
                String payload = GenericMediaClient.buildAiTitleUserJson(raw, parsed, d);
                assertTrue("Original script must be preserved in AI JSON for " + title, payload.contains(title));
                return new GenericMediaClient.AiTitleResult(aiAnswers.get(raw), 1994);
            };

            GenericMediaClient client = new GenericMediaClient("com.nuvio.tv", null, catFn, metaFn, emptyWd, aiFn);
            Emby.Playing play = client.playing(title + "|" + title + "|||", dur, false);
            assertNotNull("Expected AI fallback match for " + title, play);
            assertEquals(expectedImdb, client.info(play).imdb);
            assertEquals("AI must receive verbatim original title", title, receivedByAi.get());
        }
    }

    @Test public void aiBlankGarbageWrongRuntimeAndPlaybackMissCaching() throws Exception {
        // Response parser checks
        assertNull(GenericMediaClient.parseAiTitleResponse("{\"title\":\"\"}"));
        assertNull(GenericMediaClient.parseAiTitleResponse("Sure! Here is the movie you asked for..."));
        assertNull(GenericMediaClient.parseAiTitleResponse("{\"title\":12345}"));
        assertNull(GenericMediaClient.parseAiTitleResponse("{\"title\":\"!!!\"}"));
        StringBuilder huge = new StringBuilder("{\"title\":\"");
        for (int i = 0; i < 600; i++) huge.append('a');
        huge.append("\"}");
        assertNull(GenericMediaClient.parseAiTitleResponse(huge.toString()));

        GenericMediaClient.AiTitleResult valid = GenericMediaClient.parseAiTitleResponse(
                "<think>reasoning</think>\n```json\n{\"title\":\"The Lion King\",\"year\":1994}\n```");
        assertNotNull(valid);
        assertEquals("The Lion King", valid.title);
        assertEquals(1994, valid.year);

        GenericMediaClient.CinemetaCatalogFn catFn = (t, q) -> "movie".equals(t) && "The Lion King".equals(q)
                ? new JSONArray("[{\"imdb_id\":\"tt0110357\",\"name\":\"The Lion King\",\"releaseInfo\":\"1994\"}]")
                : new JSONArray();
        GenericMediaClient.CinemetaMetaFn metaFn = (t, id) -> new JSONObject(
                "{\"meta\":{\"id\":\"tt0110357\",\"type\":\"movie\",\"name\":\"The Lion King\",\"year\":\"1994\",\"runtime\":\"89 min\"}}");

        // 1. AI returns blank {"title":""} -> null
        GenericMediaClient blankClient = new GenericMediaClient("com.nuvio.tv", null, catFn, metaFn,
                ids -> Collections.emptyMap(), (raw, p, d) -> GenericMediaClient.parseAiTitleResponse("{\"title\":\"\"}"));
        assertNull(blankClient.playing("เดอะ ไลอ้อน คิง|เดอะ ไลอ้อน คิง|||", 89L * 60_000L, false));

        // 2. AI returns garbage -> null
        GenericMediaClient garbageClient = new GenericMediaClient("com.nuvio.tv", null, catFn, metaFn,
                ids -> Collections.emptyMap(), (raw, p, d) -> GenericMediaClient.parseAiTitleResponse("not json at all"));
        assertNull(garbageClient.playing("เดอะ ไลอ้อน คิง|เดอะ ไลอ้อน คิง|||", 89L * 60_000L, false));

        // 3. AI returns RIGHT title ("The Lion King", 1994) BUT video duration is 30 min (wrong runtime, no player year) -> REJECTED!
        AtomicInteger aiCalls = new AtomicInteger();
        GenericMediaClient wrongRuntimeClient = new GenericMediaClient("com.nuvio.tv", null, catFn, metaFn,
                ids -> Collections.emptyMap(), (raw, p, d) -> {
                    aiCalls.incrementAndGet();
                    return new GenericMediaClient.AiTitleResult("The Lion King", 1994);
                });
        assertNull(wrongRuntimeClient.playing("เดอะ ไลอ้อน คิง|เดอะ ไลอ้อน คิง|||", 30L * 60_000L, false));
        assertEquals(1, aiCalls.get());

        // 4. Calling playing() again for the SAME video remembers the miss and does NOT call AI a second time
        assertNull(wrongRuntimeClient.playing("เดอะ ไลอ้อน คิง|เดอะ ไลอ้อน คิง|||", 30L * 60_000L, false));
        assertEquals(1, aiCalls.get());

        // 5. AI returns non-exact (fuzzy only) title -> REJECTED!
        GenericMediaClient fuzzyAiClient = new GenericMediaClient("com.nuvio.tv", null,
                (t, q) -> "movie".equals(t)
                        ? new JSONArray("[{\"imdb_id\":\"tt0110357\",\"name\":\"The Lion King II\",\"releaseInfo\":\"1998\"}]")
                        : new JSONArray(),
                metaFn, ids -> Collections.emptyMap(),
                (raw, p, d) -> new GenericMediaClient.AiTitleResult("The Lion King", 1994));
        assertNull(fuzzyAiClient.playing("เดอะ ไลอ้อน คิง|เดอะ ไลอ้อน คิง|||", 89L * 60_000L, false));
    }

    @Test public void aiNeverCalledWhenPrivacyGateFailsOrDeepLOrCancelled() throws Exception {
        AtomicInteger aiCalls = new AtomicInteger();
        GenericMediaClient.CinemetaCatalogFn emptyCat = (t, q) -> new JSONArray();
        GenericMediaClient.WikidataFn emptyWd = ids -> Collections.emptyMap();
        GenericMediaClient.AiTitleFn countingAi = (raw, p, d) -> {
            aiCalls.incrementAndGet();
            return new GenericMediaClient.AiTitleResult("The Lion King", 1994);
        };

        GenericMediaClient client = new GenericMediaClient("com.nuvio.tv", null, emptyCat, (t, id) -> null, emptyWd, countingAi);

        // 1. Duration < 20 min (19 min) and unknown duration (0)
        assertNull(client.playing("เดอะ ไลอ้อน คิง|เดอะ ไลอ้อน คิง|||", 19L * 60_000L, false));
        assertNull(client.playing("เดอะ ไลอ้อน คิง|เดอะ ไลอ้อน คิง|||", 0L, false));

        // 2. Video filename with extension
        assertNull(client.playing("|De leeuwenkoning.mkv|||", 89L * 60_000L, false));
        assertNull(client.playing("|MyHoliday.mp4|||", 45L * 60_000L, false));

        // 3. Camera filenames and date-stamped home videos (even when >= 20 min)
        String[] cameraTitles = {
                "IMG_20250410",
                "VID_20250410_123456",
                "PXL_20250410_123456",
                "DSC00123",
                "DSC_0042",
                "2025-04-10 Beach Trip",
                "20250410 Family",
                "10-04-2025 Birthday"
        };
        for (String cam : cameraTitles) {
            assertNull("Should not call AI for camera title: " + cam,
                    client.playing(cam + "|" + cam + "|||", 45L * 60_000L, false));
        }

        // 4. Matched local file (even when no local subtitles exist so it falls through to Cinemeta)
        LocalVideo.VideoCandidate matchedLocal = new LocalVideo.VideoCandidate(
                "LocalCopy.mkv", "De leeuwenkoning", 89L * 60_000L, 1_000_000L, 100L,
                "/storage/emulated/0/Movies/LocalCopy.mkv", null, LocalVideo.Source.MEDIASTORE);
        GenericMediaClient localClient = new GenericMediaClient(
                "org.videolan.vlc",
                (shown, dur, cancel) -> new LocalVideo.ProbeResult(
                        matchedLocal, LocalVideo.MissReason.NONE, 0L, Collections.emptyList(), Collections.emptyList()),
                emptyCat, (t, id) -> null, emptyWd, countingAi);
        assertNull(localClient.playing("De leeuwenkoning|De leeuwenkoning|||", 89L * 60_000L, false));

        // 5. Cancelled flag
        AtomicBoolean cancelled = new AtomicBoolean(true);
        client.setCancelFlag(cancelled);
        assertNull(client.playing("เดอะ ไลอ้อน คิง|เดอะ ไลอ้อน คิง|||", 89L * 60_000L, false));
        client.setCancelFlag(null);

        assertEquals("AI must NEVER have been called for any disallowed case", 0, aiCalls.get());

        // 6. DeepL (translation-only) is excluded; general LLM providers are allowed
        assertFalse(GenericMediaClient.supportsAiTitleLookup("deepl"));
        assertFalse(GenericMediaClient.supportsAiTitleLookup(""));
        assertFalse(GenericMediaClient.supportsAiTitleLookup(null));
        assertTrue(GenericMediaClient.supportsAiTitleLookup("gemini"));
        assertTrue(GenericMediaClient.supportsAiTitleLookup("openai"));
        assertTrue(GenericMediaClient.supportsAiTitleLookup("claude"));
        assertTrue(GenericMediaClient.supportsAiTitleLookup("custom"));
    }

    @Test public void aiFallbackResolvesSeriesWithEpisodeExistenceCheck() throws Exception {
        GenericMediaClient.CinemetaCatalogFn catFn = (type, q) -> "series".equals(type) && "Game of Thrones".equals(q)
                ? new JSONArray("[{\"imdb_id\":\"tt0944947\",\"name\":\"Game of Thrones\",\"releaseInfo\":\"2011-2019\"}]")
                : new JSONArray();
        GenericMediaClient.CinemetaMetaFn metaFn = (type, id) -> new JSONObject("{\"meta\":{"
                + "\"id\":\"tt0944947\",\"type\":\"series\",\"name\":\"Game of Thrones\","
                + "\"releaseInfo\":\"2011-2019\","
                + "\"videos\":[{\"season\":1,\"episode\":2,\"name\":\"The Kingsroad\"}]}}");
        GenericMediaClient.AiTitleFn aiFn = (raw, p, d) -> new GenericMediaClient.AiTitleResult("Game of Thrones", 2011);

        GenericMediaClient client = new GenericMediaClient("com.nuvio.tv", null, catFn, metaFn,
                ids -> Collections.emptyMap(), aiFn);

        // S01E02 exists -> adopted
        Emby.Playing ok = client.playing("เกมล่าบัลลังก์|เกมล่าบัลลังก์||S01E02|", 55L * 60_000L, false);
        assertNotNull(ok);
        assertEquals("tt0944947", client.info(ok).imdb);

        // S09E01 does NOT exist -> rejected
        assertNull(client.playing("เกมล่าบัลลังก์|เกมล่าบัลลังก์||S09E01|", 55L * 60_000L, false));
    }
}
