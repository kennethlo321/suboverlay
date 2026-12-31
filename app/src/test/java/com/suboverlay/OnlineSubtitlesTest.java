package com.suboverlay;

import static org.junit.Assert.*;

import java.io.ByteArrayOutputStream;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import org.junit.Test;

public class OnlineSubtitlesTest {
    private static final String STREMIO_API_HOST = "opensubtitles-v3.strem.io";
    private static final String STREMIO_SUB_HOST = "subs5.strem.io";
    private static final String XL_HOST = "subtitle.v.geilijiasu.com";
    private static final String PN_HOST = "www.podnapisi.net";
    private static final String GD_HOST = "api.gestdown.info";
    private static final String GD_ALT_HOST = "api.subvault.tv";
    private static final String SD_API_HOST = "api.subdl.com";
    private static final String SD_DL_HOST = "dl.subdl.com";
    private static final String SS_API_HOST = "api.subsource.net";

    private static String url(String scheme, String host, String path) {
        return scheme + "://" + host + path;
    }

    @Test public void openSubtitlesUrlBuildsMovieAndSeriesEndpoints() {
        assertEquals(
                url("https", STREMIO_API_HOST, "/subtitles/movie/tt0816692.json"),
                OnlineSubtitles.openSubtitlesUrl("tt0816692", 0, 0));
        assertEquals(
                url("https", STREMIO_API_HOST, "/subtitles/series/tt0903747:1:1.json"),
                OnlineSubtitles.openSubtitlesUrl("tt0903747", 1, 1));
        assertNull(OnlineSubtitles.openSubtitlesUrl("", 0, 0));
        assertNull(OnlineSubtitles.openSubtitlesUrl("invalid-id", 1, 2));
    }

    @Test public void xunleiQueryFormatsEpisodeAndMovieNames() {
        Info ep = new Info();
        ep.seriesName = "Breaking Bad";
        ep.season = 1;
        ep.episode = 2;
        assertEquals("Breaking Bad.S01E02", OnlineSubtitles.xunleiQuery(ep));

        Info movie = new Info();
        movie.name = "Interstellar";
        assertEquals("Interstellar", OnlineSubtitles.xunleiQuery(movie));

        Info fallback = new Info();
        fallback.title = "Dune|2021";
        assertEquals("Dune", OnlineSubtitles.xunleiQuery(fallback));
    }

    @Test public void urlWhitelistsRejectUnsafeSchemesAndHosts() {
        assertTrue(OnlineSubtitles.validOpenSubtitlesUrl(url("https", STREMIO_SUB_HOST, "/file/1958506939")));
        assertFalse(OnlineSubtitles.validOpenSubtitlesUrl(url("http", STREMIO_SUB_HOST, "/file/1")));
        assertFalse(OnlineSubtitles.validOpenSubtitlesUrl(url("https", "untrusted.invalid", "/file/1")));

        assertTrue(OnlineSubtitles.validXunleiUrl(url("https", XL_HOST, "/sub/123.srt")));
        assertTrue(OnlineSubtitles.validXunleiUrl(url("https", XL_HOST, "/sub/123.ASS")));
        assertFalse(OnlineSubtitles.validXunleiUrl(url("http", XL_HOST, "/sub/123.srt")));
        assertFalse(OnlineSubtitles.validXunleiUrl(url("https", XL_HOST, "/sub/123.zip")));
        assertFalse(OnlineSubtitles.validXunleiUrl(url("https", "untrusted.invalid", "/sub/123.srt")));

        assertTrue(OnlineSubtitles.validPodnapisiUrl(url("https", PN_HOST, "/subtitles/abc123/download")));
        assertFalse(OnlineSubtitles.validPodnapisiUrl(url("http", PN_HOST, "/subtitles/abc123/download")));
        assertFalse(OnlineSubtitles.validPodnapisiUrl(url("https", PN_HOST, "/other/path")));
        assertFalse(OnlineSubtitles.validPodnapisiUrl(url("https", "untrusted.invalid", "/subtitles/abc123/download")));

        assertTrue(OnlineSubtitles.validGestdownUrl(url("https", GD_HOST, "/subtitles/download/uuid-123")));
        assertTrue(OnlineSubtitles.validGestdownUrl(url("https", GD_ALT_HOST, "/subtitles/download/uuid-123")));
        assertFalse(OnlineSubtitles.validGestdownUrl(url("http", GD_HOST, "/subtitles/download/uuid-123")));
        assertFalse(OnlineSubtitles.validGestdownUrl(url("https", GD_HOST, "/shows/search/test")));

        assertTrue(OnlineSubtitles.validSubdlUrl(url("https", SD_DL_HOST, "/subtitle/123-456.zip")));
        assertFalse(OnlineSubtitles.validSubdlUrl(url("http", SD_DL_HOST, "/subtitle/123.zip")));
        assertFalse(OnlineSubtitles.validSubdlUrl(url("https", "untrusted.invalid", "/subtitle/123.zip")));

        assertTrue(OnlineSubtitles.validSubsourceUrl(url("https", SS_API_HOST, "/api/v1/subtitles/999/download")));
        assertFalse(OnlineSubtitles.validSubsourceUrl(url("http", SS_API_HOST, "/api/v1/subtitles/999/download")));
        assertFalse(OnlineSubtitles.validSubsourceUrl(url("https", SS_API_HOST, "/api/v1/movies/search")));
    }

    @Test public void parseOpenSubtitlesFiltersDuplicatesAndDetectsTraditional() throws Exception {
        String sample1 = url("https", STREMIO_SUB_HOST, "/file/1958506939");
        String sample2 = url("https", STREMIO_SUB_HOST, "/file/1958488704");
        String json = "{\"subtitles\":["
                + "{\"id\":\"1\",\"lang\":\"zht\",\"url\":\"" + sample1 + "\"},"
                + "{\"id\":\"dup\",\"lang\":\"zht\",\"url\":\"" + sample1 + "\"},"
                + "{\"id\":\"2\",\"lang\":\"eng\",\"url\":\"" + sample2 + "\"},"
                + "{\"id\":\"bad\",\"lang\":\"zho\",\"url\":\"" + url("http", STREMIO_SUB_HOST, "/bad") + "\"}"
                + "]}";
        List<OnlineSubtitles.Result> list = OnlineSubtitles.parseOpenSubtitles(json.getBytes(StandardCharsets.UTF_8));
        assertEquals(2, list.size());
        assertEquals("zh", list.get(0).lang);
        assertTrue(list.get(0).traditional);
        assertEquals("en", list.get(1).lang);
        assertFalse(list.get(1).traditional);
    }

    @Test public void parseXunleiExtractsLanguagesAndDuration() throws Exception {
        String u1 = url("https", XL_HOST, "/a/1.srt");
        String u2 = url("https", XL_HOST, "/a/2.ass");
        String json = "{\"code\":0,\"data\":["
                + "{\"name\":\"Interstellar.CHT.srt\",\"url\":\"" + u1 + "\",\"duration\":10140000,\"languages\":[\"繁體\"]},"
                + "{\"name\":\"Interstellar.CHS.ass\",\"url\":\"" + u2 + "\",\"duration\":10135000,\"languages\":[\"简体\"]}"
                + "]}";
        List<OnlineSubtitles.Result> list = OnlineSubtitles.parseXunlei(json.getBytes(StandardCharsets.UTF_8));
        assertEquals(2, list.size());
        assertEquals(OnlineSubtitles.XL, list.get(0).provider);
        assertEquals("zh", list.get(0).lang);
        assertTrue(list.get(0).traditional);
        assertEquals(10140000L, list.get(0).duration);
        assertEquals("zh", list.get(1).lang);
        assertFalse(list.get(1).traditional);
    }

    @Test public void podnapisiUrlAndParserHandleXml() throws Exception {
        Info ep = new Info();
        ep.seriesName = "Breaking Bad";
        ep.season = 1;
        ep.episode = 2;
        assertEquals(
                url("https", PN_HOST, "/subtitles/search/old?sXML=1&sK=Breaking+Bad&sTS=1&sTE=2"),
                OnlineSubtitles.podnapisiUrl(ep));

        String xml = "<?xml version=\"1.0\" encoding=\"UTF-8\"?><results>"
                + "<subtitle><pid>9c0n</pid><languageName>English</languageName><release>Breaking.Bad.S01E02.720p</release></subtitle>"
                + "<subtitle><pid>9c0n</pid><languageName>English</languageName><release>dup</release></subtitle>"
                + "<subtitle><pid>tw88</pid><languageName>Traditional Chinese</languageName><title>Breaking Bad</title></subtitle>"
                + "<subtitle><pid>../bad</pid><languageName>French</languageName><release>bad</release></subtitle>"
                + "</results>";
        List<OnlineSubtitles.Result> list = OnlineSubtitles.parsePodnapisi(xml.getBytes(StandardCharsets.UTF_8));
        assertEquals(2, list.size());
        assertEquals(OnlineSubtitles.PN, list.get(0).provider);
        assertEquals("en", list.get(0).lang);
        assertEquals(url("https", PN_HOST, "/subtitles/9c0n/download"), list.get(0).url);
        assertEquals("zh", list.get(1).lang);
        assertTrue(list.get(1).traditional);
        assertEquals("Breaking Bad", list.get(1).title);
    }

    @Test public void gestdownParsersExtractShowIdAndSubtitles() throws Exception {
        String showsJson = "{\"shows\":["
                + "{\"id\":\"uuid-other\",\"name\":\"Breaking Bad: Extras\"},"
                + "{\"id\":\"uuid-exact\",\"name\":\"Breaking Bad\"}"
                + "]}";
        assertEquals("uuid-exact",
                OnlineSubtitles.parseGestdownShowId(showsJson.getBytes(StandardCharsets.UTF_8), "breaking bad"));

        String subsJson = "{\"matchingSubtitles\":["
                + "{\"subtitleId\":\"sub-1\",\"version\":\"DIMENSION\",\"completed\":true,\"language\":\"English\",\"downloadUri\":\"/subtitles/download/sub-1\"},"
                + "{\"subtitleId\":\"sub-2\",\"version\":\"WIP\",\"completed\":false,\"language\":\"English\",\"downloadUri\":\"/subtitles/download/sub-2\"},"
                + "{\"subtitleId\":\"sub-3\",\"version\":\"WEB-DL\",\"completed\":true,\"language\":\"French\"}"
                + "]}";
        List<OnlineSubtitles.Result> list = OnlineSubtitles.parseGestdownSubtitles(subsJson.getBytes(StandardCharsets.UTF_8));
        assertEquals(2, list.size());
        assertEquals(OnlineSubtitles.GD, list.get(0).provider);
        assertEquals("en", list.get(0).lang);
        assertEquals(url("https", GD_HOST, "/subtitles/download/sub-1"), list.get(0).url);
        assertEquals("fr", list.get(1).lang);
        assertEquals(url("https", GD_HOST, "/subtitles/download/sub-3"), list.get(1).url);
    }

    @Test public void subdlUrlAndParserHandleImdbAndTitle() throws Exception {
        Info ep = new Info();
        ep.imdb = "tt0903747";
        ep.season = 2;
        ep.episode = 5;
        String u = OnlineSubtitles.subdlUrl(ep, "test-key");
        assertNotNull(u);
        assertTrue(u.startsWith(url("https", SD_API_HOST, "/api/v1/subtitles?api_key=test-key")));
        assertTrue(u.contains("imdb_id=tt0903747"));
        assertTrue(u.contains("type=tv"));
        assertTrue(u.contains("season_number=2&episode_number=5"));
        assertFalse(u.contains("full_season"));
        assertNull(OnlineSubtitles.subdlUrl(ep, ""));

        String json = "{\"status\":true,\"subtitles\":["
                + "{\"release_name\":\"Breaking.Bad.S02E05.CHT\",\"url\":\"/subtitle/111-222.zip\",\"lang\":\"chinese\"},"
                + "{\"name\":\"Breaking.Bad.S02E05.srt\",\"url\":\"/subtitle/333-444.zip\",\"language\":\"JA\"}"
                + "]}";
        List<OnlineSubtitles.Result> list = OnlineSubtitles.parseSubdl(json.getBytes(StandardCharsets.UTF_8));
        assertEquals(2, list.size());
        assertEquals(OnlineSubtitles.SD, list.get(0).provider);
        assertEquals("zh", list.get(0).lang);
        assertTrue(list.get(0).traditional);
        assertEquals(url("https", SD_DL_HOST, "/subtitle/111-222.zip"), list.get(0).url);
        assertEquals("ja", list.get(1).lang);
    }

    @Test public void subsourceParsersExtractMovieIdAndSubtitles() throws Exception {
        String searchJson = "{\"success\":true,\"data\":["
                + "{\"movieId\":101,\"title\":\"Breaking Bad\",\"season\":1},"
                + "{\"movieId\":202,\"title\":\"Breaking Bad\",\"season\":2}"
                + "]}";
        assertEquals("202",
                OnlineSubtitles.parseSubsourceMovieId(searchJson.getBytes(StandardCharsets.UTF_8), 2));

        String subsJson = "{\"success\":true,\"data\":["
                + "{\"subtitleId\":\"555\",\"language\":\"korean\",\"releaseInfo\":[\"Show.S02E01.WEB-DL\"]},"
                + "{\"subtitleId\":\"666\",\"language\":\"chinese_bg_code\",\"releaseInfo\":\"Show.S02E01.Hant\"}"
                + "]}";
        List<OnlineSubtitles.Result> list = OnlineSubtitles.parseSubsourceSubtitles(subsJson.getBytes(StandardCharsets.UTF_8));
        assertEquals(2, list.size());
        assertEquals(OnlineSubtitles.SS, list.get(0).provider);
        assertEquals("ko", list.get(0).lang);
        assertEquals("Show.S02E01.WEB-DL", list.get(0).title);
        assertEquals(url("https", SS_API_HOST, "/api/v1/subtitles/555/download"), list.get(0).url);
        assertEquals("zh", list.get(1).lang);
        assertTrue(list.get(1).traditional);
    }

    @Test public void extractSubtitleFromZipPicksMatchingEpisodeAndSkipsMacOsx() throws Exception {
        ByteArrayOutputStream raw = new ByteArrayOutputStream();
        try (ZipOutputStream zos = new ZipOutputStream(raw)) {
            zos.putNextEntry(new ZipEntry("__MACOSX/._Show.S01E02.srt"));
            zos.write("junk".getBytes(StandardCharsets.UTF_8));
            zos.closeEntry();

            zos.putNextEntry(new ZipEntry("readme.txt"));
            zos.write("downloaded from web".getBytes(StandardCharsets.UTF_8));
            zos.closeEntry();

            zos.putNextEntry(new ZipEntry("Show.S01E01.srt"));
            zos.write("1\n00:00:01,000 --> 00:00:02,000\nEpisode 1\n".getBytes(StandardCharsets.UTF_8));
            zos.closeEntry();

            zos.putNextEntry(new ZipEntry("Show.S01E02.srt"));
            zos.write("1\n00:00:01,000 --> 00:00:02,000\nEpisode 2\n".getBytes(StandardCharsets.UTF_8));
            zos.closeEntry();
        }
        byte[] zipBytes = raw.toByteArray();
        assertTrue(OnlineSubtitles.isZip(zipBytes));
        assertFalse(OnlineSubtitles.isZip("plain text".getBytes(StandardCharsets.UTF_8)));

        String ep2 = new String(OnlineSubtitles.extractSubtitleFromZip(zipBytes, 1, 2), StandardCharsets.UTF_8);
        assertTrue(ep2.contains("Episode 2"));
        assertFalse(ep2.contains("Episode 1"));

        // Verify local season-pack ZIP cache hits disk without any network call
        java.io.File tempDir = java.nio.file.Files.createTempDirectory("suboverlay_zip_cache").toFile();
        try {
            String packUrl = url("https", SD_DL_HOST, "/subtitle/season1-pack.zip");
            java.io.File cachedZip = OnlineSubtitles.zipCacheFile(tempDir, packUrl);
            assertNotNull(cachedZip);
            java.nio.file.Files.write(cachedZip.toPath(), zipBytes);

            OnlineSubtitles.Result r = new OnlineSubtitles.Result(OnlineSubtitles.SD, "pack1", "Season 1", packUrl, "en", false, 0);
            String fromCacheEp1 = OnlineSubtitles.download(r, OnlineSubtitles.Keys.EMPTY, 1, 1, tempDir);
            String fromCacheEp2 = OnlineSubtitles.download(r, OnlineSubtitles.Keys.EMPTY, 1, 2, tempDir);
            assertTrue(fromCacheEp1.contains("Episode 1"));
            assertTrue(fromCacheEp2.contains("Episode 2"));
        } finally {
            java.io.File[] files = tempDir.listFiles();
            if (files != null) for (java.io.File f : files) f.delete();
            tempDir.delete();
        }
    }

    @Test public void normalizeLangCoversAll20AppLanguages() {
        assertEquals("zh", OnlineSubtitles.normalizeLang("Traditional Chinese"));
        assertEquals("en", OnlineSubtitles.normalizeLang("eng"));
        assertEquals("ja", OnlineSubtitles.normalizeLang("Japanese"));
        assertEquals("ko", OnlineSubtitles.normalizeLang("kor"));
        assertEquals("fr", OnlineSubtitles.normalizeLang("French"));
        assertEquals("de", OnlineSubtitles.normalizeLang("ger"));
        assertEquals("es", OnlineSubtitles.normalizeLang("Spanish"));
        assertEquals("pt", OnlineSubtitles.normalizeLang("Brazilian Portuguese"));
        assertEquals("it", OnlineSubtitles.normalizeLang("Italian"));
        assertEquals("ru", OnlineSubtitles.normalizeLang("Russian"));
        assertEquals("ar", OnlineSubtitles.normalizeLang("Arabic"));
        assertEquals("th", OnlineSubtitles.normalizeLang("Thai"));
        assertEquals("vi", OnlineSubtitles.normalizeLang("Vietnamese"));
        assertEquals("id", OnlineSubtitles.normalizeLang("Indonesian"));
        assertEquals("tr", OnlineSubtitles.normalizeLang("Turkish"));
        assertEquals("pl", OnlineSubtitles.normalizeLang("Polish"));
        assertEquals("nl", OnlineSubtitles.normalizeLang("Dutch"));
        assertEquals("hi", OnlineSubtitles.normalizeLang("Hindi"));
    }

    @Test public void rankPrefersTraditionalAndOpenSubtitles() {
        String sample1 = url("https", STREMIO_SUB_HOST, "/file/1958506939");
        String sample2 = url("https", STREMIO_SUB_HOST, "/file/1958488704");
        List<OnlineSubtitles.Result> list = new java.util.ArrayList<>();
        list.add(new OnlineSubtitles.Result(OnlineSubtitles.OS, "en", "", sample2, "en", false, 0));
        list.add(new OnlineSubtitles.Result(OnlineSubtitles.XL, "zh-t", "xl-cht", url("https", XL_HOST, "/1.srt"), "zh", true, 3600_000));
        list.add(new OnlineSubtitles.Result(OnlineSubtitles.OS, "zh-s", "", sample1, "zh", false, 0));
        list.add(new OnlineSubtitles.Result(OnlineSubtitles.OS, "zh-t", "", sample1, "zh", true, 0));

        OnlineSubtitles.rank(list, "zh", "en", 3600_000);
        assertEquals("zh-t", list.get(0).id);
        assertEquals(OnlineSubtitles.OS, list.get(0).provider);
        assertEquals(OnlineSubtitles.XL, list.get(1).provider);
        assertEquals("zh-s", list.get(2).id);
        assertEquals("en", list.get(3).id);
    }

    @Test public void decodeTextHandlesUtf8Big5AndGbk() throws Exception {
        String trad = "繁體中文測試";
        assertEquals(trad, OnlineSubtitles.decodeText(trad.getBytes(StandardCharsets.UTF_8), true));
        assertEquals(trad, OnlineSubtitles.decodeText(trad.getBytes(Charset.forName("Big5")), true));

        String simp = "简体中文测试";
        assertEquals(simp, OnlineSubtitles.decodeText(simp.getBytes(Charset.forName("GBK")), false));
    }

    @Test public void srtParseHandlesAssDialogue() {
        String ass = "[Script Info]\nTitle: Test\n\n"
                + "[Events]\n"
                + "Format: Layer, Start, End, Style, Name, MarginL, MarginR, MarginV, Effect, Text\n"
                + "Dialogue: 0,0:00:05.50,0:00:08.00,Default,,0,0,0,,{\\an8}第二行\n"
                + "Dialogue: 0,0:00:01.25,0:00:03.75,Default,,0,0,0,,你好，世界\\N第二句\n";
        List<Srt.Cue> cues = Srt.parse(ass);
        assertEquals(2, cues.size());
        assertEquals(1250L, cues.get(0).start);
        assertEquals(3750L, cues.get(0).end);
        assertEquals("你好，世界\n第二句", cues.get(0).text);
        assertEquals(5500L, cues.get(1).start);
        assertEquals("第二行", cues.get(1).text);
    }

    @Test public void filterCandidatesRejectsWrongTitleDurationAndEpisode() {
        Info film = new Info();
        film.name = "Zqx Alpha Film";
        film.originalTitle = "Zqx Alpha Film";
        film.duration = 61L * 60_000L;

        OnlineSubtitles.Result badXunlei = new OnlineSubtitles.Result(
                OnlineSubtitles.XL, "xl1", "aha.ass", url("https", XL_HOST, "/aha.ass"), "zh", false, 15L * 60_000L);
        OnlineSubtitles.Result badXunleiNoDur = new OnlineSubtitles.Result(
                OnlineSubtitles.XL, "xl2", "aha.ass", url("https", XL_HOST, "/aha2.ass"), "zh", false, 0);
        OnlineSubtitles.Result goodXunlei = new OnlineSubtitles.Result(
                OnlineSubtitles.XL, "xl3", "Zqx.Alpha.Film.2024.1080p.srt", url("https", XL_HOST, "/ok.srt"), "zh", true, 60L * 60_000L);

        assertFalse(OnlineSubtitles.matchesCandidate(film, badXunlei));
        assertFalse(OnlineSubtitles.matchesCandidate(film, badXunleiNoDur));
        assertTrue(OnlineSubtitles.matchesCandidate(film, goodXunlei));

        List<OnlineSubtitles.Result> list = new java.util.ArrayList<>();
        list.add(badXunlei);
        list.add(badXunleiNoDur);
        list.add(goodXunlei);
        OnlineSubtitles.filterCandidates(film, list);
        assertEquals(1, list.size());
        assertEquals("xl3", list.get(0).id);

        // Episode mismatch check
        Info ep = new Info();
        ep.seriesName = "Severance";
        ep.season = 2;
        ep.episode = 5;
        ep.duration = 50L * 60_000L;
        OnlineSubtitles.Result wrongEp = new OnlineSubtitles.Result(
                OnlineSubtitles.XL, "ep1", "Severance.S02E01.1080p.srt", url("https", XL_HOST, "/e1.srt"), "zh", false, 50L * 60_000L);
        OnlineSubtitles.Result rightEp = new OnlineSubtitles.Result(
                OnlineSubtitles.XL, "ep5", "Severance.S02E05.1080p.srt", url("https", XL_HOST, "/e5.srt"), "zh", false, 50L * 60_000L);
        assertFalse(OnlineSubtitles.matchesCandidate(ep, wrongEp));
        assertTrue(OnlineSubtitles.matchesCandidate(ep, rightEp));
    }

    @Test public void filterCandidatesExcludesMismatchedMovieYearsButPreservesTitleNumbers() {
        // The Lion King (1994) excludes 2019 on title-searched providers, keeps 1994, 1995 (+-1), and no-year
        Info lk = new Info();
        lk.name = "The Lion King";
        lk.originalTitle = "The Lion King";
        lk.year = 1994;

        OnlineSubtitles.Result pn2019 = new OnlineSubtitles.Result(
                OnlineSubtitles.PN, "p1", "The.Lion.King.2019.1080p.BluRay", url("https", PN_HOST, "/subtitles/p1/download"), "en", false, 0);
        OnlineSubtitles.Result xl2019 = new OnlineSubtitles.Result(
                OnlineSubtitles.XL, "x1", "The.Lion.King.2019.CHT.srt", url("https", XL_HOST, "/lk2019.srt"), "zh", true, 0);
        OnlineSubtitles.Result sdNoImdb2019 = new OnlineSubtitles.Result(
                OnlineSubtitles.SD, "s1", "The.Lion.King.2019.WEB-DL", url("https", SD_DL_HOST, "/subtitle/1.zip"), "en", false, 0);
        OnlineSubtitles.Result ssNoImdb2019 = new OnlineSubtitles.Result(
                OnlineSubtitles.SS, "ss1", "The.Lion.King.2019.BluRay", url("https", SS_API_HOST, "/api/v1/subtitles/1/download"), "en", false, 0);
        OnlineSubtitles.Result pn1994 = new OnlineSubtitles.Result(
                OnlineSubtitles.PN, "p2", "The.Lion.King.1994.1080p.BluRay", url("https", PN_HOST, "/subtitles/p2/download"), "en", false, 0);
        OnlineSubtitles.Result pn1995 = new OnlineSubtitles.Result(
                OnlineSubtitles.PN, "p3", "The.Lion.King.1995.DVD", url("https", PN_HOST, "/subtitles/p3/download"), "en", false, 0);
        OnlineSubtitles.Result pnNoYear = new OnlineSubtitles.Result(
                OnlineSubtitles.PN, "p4", "The.Lion.King.1080p.BluRay", url("https", PN_HOST, "/subtitles/p4/download"), "en", false, 0);

        assertFalse(OnlineSubtitles.matchesCandidate(lk, pn2019));
        assertFalse(OnlineSubtitles.matchesCandidate(lk, xl2019));
        assertFalse(OnlineSubtitles.matchesCandidate(lk, sdNoImdb2019));
        assertFalse(OnlineSubtitles.matchesCandidate(lk, ssNoImdb2019));
        assertTrue(OnlineSubtitles.matchesCandidate(lk, pn1994));
        assertTrue(OnlineSubtitles.matchesCandidate(lk, pn1995));
        assertTrue(OnlineSubtitles.matchesCandidate(lk, pnNoYear));

        // When IMDb is present, SubDL / SubSource are IMDb-searched (not title-searched)
        lk.imdb = "tt0110357";
        assertTrue(OnlineSubtitles.matchesCandidate(lk, sdNoImdb2019));
        assertTrue(OnlineSubtitles.matchesCandidate(lk, ssNoImdb2019));
        // Podnapisi & Xunlei are still title-searched even with IMDb
        assertFalse(OnlineSubtitles.matchesCandidate(lk, pn2019));
        assertFalse(OnlineSubtitles.matchesCandidate(lk, xl2019));

        // Series are NOT filtered by movie year rule
        Info series = new Info();
        series.seriesName = "Cold Case Files";
        series.name = "Cold Case Files";
        series.season = 1;
        series.episode = 1;
        series.year = 1999;
        OnlineSubtitles.Result epSub = new OnlineSubtitles.Result(
                OnlineSubtitles.PN, "e1", "Cold.Case.Files.2017.S01E01.720p", url("https", PN_HOST, "/subtitles/e1/download"), "en", false, 0);
        assertTrue(OnlineSubtitles.matchesMovieYear(series, epSub.title));

        // Movies whose titles contain year-like numbers must NOT treat title numbers as release years
        Info m1917 = new Info();
        m1917.name = "1917";
        m1917.originalTitle = "1917";
        m1917.year = 2019;
        assertTrue(OnlineSubtitles.matchesMovieYear(m1917, "1917.1080p.BluRay.srt"));
        assertTrue(OnlineSubtitles.matchesMovieYear(m1917, "1917.2019.1080p.BluRay.srt"));
        assertFalse(OnlineSubtitles.matchesMovieYear(m1917, "1917.2024.1080p.srt"));

        Info m2012 = new Info();
        m2012.name = "2012";
        m2012.originalTitle = "2012";
        m2012.year = 2009;
        assertTrue(OnlineSubtitles.matchesMovieYear(m2012, "2012.1080p.BluRay.srt"));
        assertTrue(OnlineSubtitles.matchesMovieYear(m2012, "2012.2009.720p.srt"));
        assertFalse(OnlineSubtitles.matchesMovieYear(m2012, "2012.2018.1080p.srt"));

        Info br2049 = new Info();
        br2049.name = "Blade Runner 2049";
        br2049.originalTitle = "Blade Runner 2049";
        br2049.year = 2017;
        assertTrue(OnlineSubtitles.matchesMovieYear(br2049, "Blade.Runner.2049.1080p.BluRay.srt"));
        assertTrue(OnlineSubtitles.matchesMovieYear(br2049, "Blade.Runner.2049.2017.2160p.srt"));
        assertFalse(OnlineSubtitles.matchesMovieYear(br2049, "Blade.Runner.1982.1080p.srt"));

        Info ww1984 = new Info();
        ww1984.name = "Wonder Woman 1984";
        ww1984.originalTitle = "Wonder Woman";
        ww1984.year = 2020;
        assertTrue(OnlineSubtitles.matchesMovieYear(ww1984, "Wonder.Woman.1984.1080p.WEB-DL.srt"));
        assertTrue(OnlineSubtitles.matchesMovieYear(ww1984, "Wonder.Woman.1984.2020.1080p.srt"));
        assertFalse(OnlineSubtitles.matchesMovieYear(ww1984, "Wonder.Woman.2017.1080p.srt"));

        Info dr2000 = new Info();
        dr2000.name = "Death Race 2000";
        dr2000.originalTitle = "Death Race";
        dr2000.year = 1975;
        assertTrue(OnlineSubtitles.matchesMovieYear(dr2000, "Death.Race.2000.DVDRip.srt"));
        assertTrue(OnlineSubtitles.matchesMovieYear(dr2000, "Death.Race.2000.1975.1080p.srt"));
        assertFalse(OnlineSubtitles.matchesMovieYear(dr2000, "Death.Race.2008.1080p.srt"));
    }

    private static OnlineSubtitles.Result xlResult(String id, String title, long durationMs) {
        return new OnlineSubtitles.Result(
                OnlineSubtitles.XL, id, title, url("https", XL_HOST, "/" + id + ".srt"), "en", false, durationMs);
    }

    private static OnlineSubtitles.Result osResult(String id, String lang, boolean trad) {
        return new OnlineSubtitles.Result(
                OnlineSubtitles.OS, id, "", url("https", STREMIO_SUB_HOST, "/file/" + id), lang, trad, 0);
    }

    @Test public void strictTitleMatchRealWorldAcceptAndRejectCases() {
        // The Office S01E01
        Info office = new Info();
        office.seriesName = "The Office";
        office.season = 1;
        office.episode = 1;
        office.year = 2005;
        assertTrue(OnlineSubtitles.matchesCandidate(office, xlResult("o1", "The Office [1.01] Pilot.srt", 0)));
        assertTrue(OnlineSubtitles.matchesCandidate(office, xlResult("o2", "The.Office.S01E01.x264.720p.DD2.0.BiT-HDTV.chs.srt", 0)));
        assertTrue(OnlineSubtitles.matchesCandidate(office, xlResult("o3", "The Office S01E01 Pilot 720p h264-CtrlHD(ED2000.COM).mkv_1467529890.srt", 0)));
        assertTrue(OnlineSubtitles.matchesCandidate(office, xlResult("o4", "The.Office.US.S01E01.720p.srt", 0)));
        assertTrue(OnlineSubtitles.matchesCandidate(office, xlResult("o5", "[SubGroup]The.Office.1x01.srt", 0)));
        assertTrue(OnlineSubtitles.matchesCandidate(office, xlResult("o6", "1. The Office E01.srt", 0)));
        assertFalse(OnlineSubtitles.matchesCandidate(office, xlResult("o7", "The Office [1.02] Diversity Day.srt", 0)));

        // House of Cards S01E01 & S02E01 (2013)
        Info hoc = new Info();
        hoc.seriesName = "House of Cards";
        hoc.season = 1;
        hoc.episode = 1;
        hoc.year = 2013;
        assertTrue(OnlineSubtitles.matchesCandidate(hoc, xlResult("h1", "House.of.Cards.S01E01.720p.BluRay.x264-DEiMOS.srt", 0)));
        assertTrue(OnlineSubtitles.matchesCandidate(hoc, xlResult("h2", "House of Cards.01.srt", 0)));
        assertTrue(OnlineSubtitles.matchesCandidate(hoc, xlResult("h3", "纸牌屋.House.of.Cards.S01E01.srt", 0)));
        assertFalse(OnlineSubtitles.matchesCandidate(hoc, xlResult("h4", "House of Cards.02.srt", 0)));
        // Earlier series year (>1 year before 2013) rejected; later season year kept
        assertFalse(OnlineSubtitles.matchesCandidate(hoc, xlResult("h5", "House.of.Cards.1990.S01E01.720p.srt", 0)));
        assertFalse(OnlineSubtitles.matchesCandidate(hoc, xlResult("h6", "House.of.Cards.2011.S01E01.srt", 0)));
        assertTrue(OnlineSubtitles.matchesCandidate(hoc, xlResult("h7", "House.of.Cards.2012.S01E01.srt", 0)));
        Info hocS2 = new Info();
        hocS2.seriesName = "House of Cards";
        hocS2.season = 2;
        hocS2.episode = 1;
        hocS2.year = 2013;
        assertTrue(OnlineSubtitles.matchesCandidate(hocS2, xlResult("h8", "House.of.Cards.2013.S02E01.srt", 0)));
        assertTrue(OnlineSubtitles.matchesCandidate(hocS2, xlResult("h9", "House.of.Cards.2014.S02E01.srt", 0)));

        // The Lion King (1994, 88 min)
        Info lk = new Info();
        lk.name = "The Lion King";
        lk.originalTitle = "The Lion King";
        lk.year = 1994;
        lk.duration = 88L * 60_000L;
        assertTrue(OnlineSubtitles.matchesCandidate(lk, xlResult("l1", "The.Lion.King.1994.BluRay.1080p.x264.DTS-MySilu.chs&eng.ass", 88L * 60_000L)));
        assertTrue(OnlineSubtitles.matchesCandidate(lk, xlResult("l2", "2-狮子王-The.Lion.King-1080I-8GB-2碟-DTS国英三声轨.srt", 88L * 60_000L)));
        assertTrue(OnlineSubtitles.matchesCandidate(lk, xlResult("l3", "The.Lion.King.狮子王.1994.srt", 88L * 60_000L)));
        assertTrue(OnlineSubtitles.matchesCandidate(lk, xlResult("l4", "狮子王-The.Lion.King-1080I.srt", 88L * 60_000L)));
        assertFalse(OnlineSubtitles.matchesCandidate(lk, xlResult("l5", "The.Lion.King.2019.1080p.srt", 88L * 60_000L)));
        assertFalse(OnlineSubtitles.matchesCandidate(lk, xlResult("l6", "The Lion King 2 Simba's Pride.srt", 88L * 60_000L)));
        assertFalse(OnlineSubtitles.matchesCandidate(lk, xlResult("l7", "The.Lion.King.1.5.srt", 88L * 60_000L)));
        assertFalse(OnlineSubtitles.matchesCandidate(lk, xlResult("l8", "狮子王3.ass", 88L * 60_000L)));
        // Even when expected includes Chinese title, sequel must still be rejected
        Info lkZh = new Info();
        lkZh.name = "狮子王";
        lkZh.originalTitle = "The Lion King";
        lkZh.year = 1994;
        assertFalse(OnlineSubtitles.matchesCandidate(lkZh, xlResult("lz1", "狮子王3.ass", 0)));
        assertFalse(OnlineSubtitles.matchesCandidate(lkZh, xlResult("lz2", "狮子王3-The.Lion.King.1994.srt", 0)));
        assertFalse(OnlineSubtitles.matchesCandidate(lkZh, xlResult("lz3", "獅子王 2 - The.Lion.King.srt", 0)));
        assertFalse(OnlineSubtitles.matchesCandidate(lkZh, xlResult("lz4", "狮子王-The Lion King 2 Simba's Pride.srt", 0)));
        assertFalse(OnlineSubtitles.matchesCandidate(lkZh, xlResult("lz5", "The Lion King / 狮子王2.srt", 0)));
        assertTrue(OnlineSubtitles.matchesCandidate(lkZh, xlResult("lz6", "獅子王.1994.1080p.srt", 0)));
        assertTrue(OnlineSubtitles.matchesCandidate(lkZh, xlResult("lz7", "The Lion King / 狮子王.1994.srt", 0)));
        assertTrue(OnlineSubtitles.matchesCandidate(lkZh, xlResult("lz8", "狮子王@@The.Lion.King.1994.srt", 0)));

        // Cold Case Files S01E01 vs Cold Case S01E01
        Info ccf = new Info();
        ccf.seriesName = "Cold Case Files";
        ccf.season = 1;
        ccf.episode = 1;
        ccf.duration = 44L * 60_000L;
        assertFalse(OnlineSubtitles.matchesCandidate(ccf, xlResult("c1", "Cold Case S01E01 720p HDTV DD2.0 x264-Hype.srt", 44L * 60_000L)));
        assertFalse(OnlineSubtitles.matchesCandidate(ccf, xlResult("c2", "Cold.Case.S01E01.Look.Again.srt", 44L * 60_000L)));
        assertFalse(OnlineSubtitles.matchesCandidate(ccf, xlResult("c3",
                "BBC History Cold Case S01E01 Ipswich Man@@BBC.History.Cold.Case.1of4.Ipswich.Man.PDTV.XviD.MP3.MVGroup.org.eng.srt", 44L * 60_000L)));
        assertTrue(OnlineSubtitles.matchesCandidate(ccf, xlResult("c4", "Cold.Case.Files.S01E01.720p.srt", 44L * 60_000L)));

        // Reverse: Cold Case rejects Cold Case Files
        Info cc = new Info();
        cc.seriesName = "Cold Case";
        cc.season = 1;
        cc.episode = 1;
        assertFalse(OnlineSubtitles.matchesCandidate(cc, xlResult("c5", "Cold.Case.Files.S01E01.srt", 0)));
        assertTrue(OnlineSubtitles.matchesCandidate(cc, xlResult("c6", "Cold.Case.S01E01.Look.Again.srt", 0)));
    }

    @Test public void strictTitleMatchNormalizationSpecialTitlesAndEmptyExpected() {
        // Dune rejects Dune Part Two
        Info dune = new Info();
        dune.name = "Dune";
        dune.year = 2021;
        assertFalse(OnlineSubtitles.matchesCandidate(dune, xlResult("d1", "Dune.Part.Two.2024.1080p.srt", 0)));
        assertFalse(OnlineSubtitles.matchesTitle(dune, "Dune.Part.Two.2024"));
        assertTrue(OnlineSubtitles.matchesCandidate(dune, xlResult("d2", "Dune.2021.1080p.srt", 0)));

        // Alien rejects Aliens and Alien 3
        Info alien = new Info();
        alien.name = "Alien";
        alien.year = 1979;
        assertFalse(OnlineSubtitles.matchesTitle(alien, "Aliens.1986"));
        assertFalse(OnlineSubtitles.matchesTitle(alien, "Alien.3"));
        assertTrue(OnlineSubtitles.matchesCandidate(alien, xlResult("a1", "Alien.1979.1080p.srt", 0)));

        // Short & numeric titles: It, Up, 1917, 2012
        Info it = new Info();
        it.name = "It";
        it.year = 2017;
        assertTrue(OnlineSubtitles.matchesCandidate(it, xlResult("it1", "It.2017.1080p.BluRay.srt", 0)));
        assertFalse(OnlineSubtitles.matchesTitle(it, "It.Chapter.Two.2019.srt"));

        Info up = new Info();
        up.name = "Up";
        up.year = 2009;
        assertTrue(OnlineSubtitles.matchesCandidate(up, xlResult("up1", "Up.2009.720p.BluRay.srt", 0)));
        assertFalse(OnlineSubtitles.matchesTitle(up, "Up.in.the.Air.2009.srt"));

        Info m1917 = new Info();
        m1917.name = "1917";
        m1917.year = 2019;
        assertTrue(OnlineSubtitles.matchesCandidate(m1917, xlResult("y1", "1917.2019.1080p.BluRay.srt", 0)));
        assertTrue(OnlineSubtitles.matchesCandidate(m1917, xlResult("y2", "1917.1080p.BluRay.srt", 0)));

        Info m2012 = new Info();
        m2012.name = "2012";
        m2012.year = 2009;
        assertTrue(OnlineSubtitles.matchesCandidate(m2012, xlResult("y3", "2012.2009.720p.BluRay.srt", 0)));
        assertTrue(OnlineSubtitles.matchesCandidate(m2012, xlResult("y4", "2012.1080p.BluRay.srt", 0)));

        // Punctuation, accents, digits inside word
        Info mi = new Info();
        mi.name = "Mission: Impossible - Fallout";
        mi.year = 2018;
        assertTrue(OnlineSubtitles.matchesCandidate(mi, xlResult("mi1", "Mission.Impossible.Fallout.2018.1080p.srt", 0)));

        Info amelie = new Info();
        amelie.name = "Amélie";
        amelie.year = 2001;
        assertTrue(OnlineSubtitles.matchesCandidate(amelie, xlResult("am1", "Amelie.2001.srt", 0)));

        Info se7en = new Info();
        se7en.name = "Se7en";
        se7en.year = 1995;
        assertTrue(OnlineSubtitles.matchesCandidate(se7en, xlResult("s7", "Se7en.1995.1080p.srt", 0)));

        // & vs and, leading The/A/An, trailing Roman numeral only
        Info law = new Info();
        law.seriesName = "Law & Order";
        law.season = 1;
        law.episode = 1;
        assertTrue(OnlineSubtitles.matchesTitle(law, "Law.and.Order.S01E01.720p.srt"));

        Info quiet = new Info();
        quiet.name = "A Quiet Place";
        assertTrue(OnlineSubtitles.matchesTitle(quiet, "Quiet.Place.2018.1080p.srt"));

        Info rocky2 = new Info();
        rocky2.name = "Rocky II";
        assertTrue(OnlineSubtitles.matchesTitle(rocky2, "Rocky.2.1979.1080p.srt"));

        Info henry = new Info();
        henry.name = "Henry II of England";
        assertFalse(OnlineSubtitles.matchesTitle(henry, "Henry.2.of.England.srt"));

        // CJK: Simplified/Traditional equivalence, Japanese dakuten preserved, Korean exact
        Info cjkEp = new Info();
        cjkEp.seriesName = "紙牌屋";
        cjkEp.season = 1;
        cjkEp.episode = 1;
        assertTrue(OnlineSubtitles.matchesTitle(cjkEp, "纸牌屋.第一季第1集.chs.srt"));

        Info jp = new Info();
        jp.name = "ドラゴンボール";
        assertTrue(OnlineSubtitles.matchesTitle(jp, "ドラゴンボール.1080p.srt"));
        assertFalse(OnlineSubtitles.matchesTitle(jp, "トラコンホール.1080p.srt"));

        Info ko = new Info();
        ko.name = "기생충";
        assertTrue(OnlineSubtitles.matchesTitle(ko, "기생충.2019.1080p.srt"));

        // Empty expected titles must be rejected
        Info empty = new Info();
        assertFalse(OnlineSubtitles.matchesTitle(empty, "The.Lion.King.1994.srt"));
        assertFalse(OnlineSubtitles.matchesCandidate(empty, xlResult("e0", "The.Lion.King.1994.srt", 0)));
    }

    @Test public void rankForNonChineseFollowsMainSubAudioEnOtherWithoutChineseBias() {
        // Spanish user with French secondary on Japanese audio: es -> fr -> ja -> en -> zh/de
        List<OnlineSubtitles.Result> list = new java.util.ArrayList<>();
        list.add(osResult("zh-t", "zh", true));
        list.add(osResult("zh-s", "zh", false));
        list.add(osResult("de", "de", false));
        list.add(osResult("en", "en", false));
        list.add(osResult("ja", "ja", false));
        list.add(osResult("fr", "fr", false));
        list.add(osResult("es", "es", false));

        OnlineSubtitles.rank(list, "es", "fr", "ja", 3600_000L);
        assertEquals("es", list.get(0).id);
        assertEquals("fr", list.get(1).id);
        assertEquals("ja", list.get(2).id);
        assertEquals("en", list.get(3).id);
        // Chinese is no longer ranked before English (or audio)
        int enIdx = -1, zhIdx = -1;
        for (int i = 0; i < list.size(); i++) {
            if ("en".equals(list.get(i).id)) enIdx = i;
            if ("zh-t".equals(list.get(i).id)) zhIdx = i;
        }
        assertTrue(enIdx >= 0 && zhIdx > enIdx);

        // Spanish user without secondary subtitle on Korean audio: es -> ko -> en -> zh
        List<OnlineSubtitles.Result> noSub = new java.util.ArrayList<>();
        noSub.add(osResult("zh", "zh", true));
        noSub.add(osResult("en", "en", false));
        noSub.add(osResult("ko", "ko", false));
        OnlineSubtitles.rank(noSub, "es", "off", "ko", 3600_000L);
        assertEquals("ko", noSub.get(0).id);
        assertEquals("en", noSub.get(1).id);
        assertEquals("zh", noSub.get(2).id);

        // Spanish user who explicitly configured zh-TW as secondary subtitle: es -> zh-TW -> zh-CN -> ja -> en -> fr
        List<OnlineSubtitles.Result> zhSub = new java.util.ArrayList<>();
        zhSub.add(osResult("fr", "fr", false));
        zhSub.add(osResult("en", "en", false));
        zhSub.add(osResult("ja", "ja", false));
        zhSub.add(osResult("zh-s", "zh", false));
        zhSub.add(osResult("zh-t", "zh", true));
        OnlineSubtitles.rank(zhSub, "es", "zh-TW", "ja", 3600_000L);
        assertEquals("zh-t", zhSub.get(0).id);
        assertEquals("zh-s", zhSub.get(1).id);
        assertEquals("ja", zhSub.get(2).id);
        assertEquals("en", zhSub.get(3).id);
        assertEquals("fr", zhSub.get(4).id);

        // Chinese main ranking remains unchanged (zh-CN prefers simplified, then traditional, then en, then other)
        List<OnlineSubtitles.Result> zhMain = new java.util.ArrayList<>();
        zhMain.add(osResult("ja", "ja", false));
        zhMain.add(osResult("en", "en", false));
        zhMain.add(osResult("zh-t", "zh", true));
        zhMain.add(osResult("zh-s", "zh", false));
        OnlineSubtitles.rank(zhMain, "zh-CN", "off", "ja", 3600_000L);
        assertEquals("zh-s", zhMain.get(0).id);
        assertEquals("zh-t", zhMain.get(1).id);
        assertEquals("en", zhMain.get(2).id);
        assertEquals("ja", zhMain.get(3).id);
    }

    @Test public void filterAutoLanguagesRestrictsWithoutAiAndAllowsWithAiOrSrc() {
        // Without AI: Spanish main, no secondary -> only es and en allowed (zh/ja/fr removed)
        List<OnlineSubtitles.Result> noAi = new java.util.ArrayList<>();
        noAi.add(osResult("zh", "zh", true));
        noAi.add(osResult("ja", "ja", false));
        noAi.add(osResult("fr", "fr", false));
        noAi.add(osResult("en", "en", false));
        noAi.add(osResult("es", "es", false));
        OnlineSubtitles.filterAutoLanguages(noAi, "es", "off", "ja", false);
        assertEquals(2, noAi.size());
        assertEquals("en", noAi.get(0).id);
        assertEquals("es", noAi.get(1).id);

        // Without AI when only non-allowed languages exist -> empty (treated as not found)
        List<OnlineSubtitles.Result> onlyOther = new java.util.ArrayList<>();
        onlyOther.add(osResult("zh", "zh", false));
        onlyOther.add(osResult("ru", "ru", false));
        OnlineSubtitles.filterAutoLanguages(onlyOther, "es", "off", "ja", false);
        assertTrue(onlyOther.isEmpty());

        // Without AI with secondary language configured: main, sub, and en allowed
        List<OnlineSubtitles.Result> withSub = new java.util.ArrayList<>();
        withSub.add(osResult("zh", "zh", false));
        withSub.add(osResult("ja", "ja", false));
        withSub.add(osResult("fr", "fr", false));
        withSub.add(osResult("en", "en", false));
        OnlineSubtitles.filterAutoLanguages(withSub, "es", "fr", "ja", false);
        assertEquals(2, withSub.size());
        assertEquals("fr", withSub.get(0).id);
        assertEquals("en", withSub.get(1).id);

        // Without AI with secondary = "src": original audio language is also allowed
        List<OnlineSubtitles.Result> withSrcSub = new java.util.ArrayList<>();
        withSrcSub.add(osResult("zh", "zh", false));
        withSrcSub.add(osResult("ja", "ja", false));
        withSrcSub.add(osResult("en", "en", false));
        OnlineSubtitles.filterAutoLanguages(withSrcSub, "es", "src", "ja", false);
        assertEquals(2, withSrcSub.size());
        assertEquals("ja", withSrcSub.get(0).id);
        assertEquals("en", withSrcSub.get(1).id);

        // Without AI when main = "src": behavior unchanged (all kept)
        List<OnlineSubtitles.Result> srcMain = new java.util.ArrayList<>();
        srcMain.add(osResult("zh", "zh", false));
        srcMain.add(osResult("ja", "ja", false));
        srcMain.add(osResult("fr", "fr", false));
        OnlineSubtitles.filterAutoLanguages(srcMain, "src", "off", "ja", false);
        assertEquals(3, srcMain.size());

        // With AI configured: unrestricted (all languages kept because AI can translate)
        List<OnlineSubtitles.Result> withAi = new java.util.ArrayList<>();
        withAi.add(osResult("zh", "zh", false));
        withAi.add(osResult("ja", "ja", false));
        withAi.add(osResult("fr", "fr", false));
        OnlineSubtitles.filterAutoLanguages(withAi, "es", "off", "ja", true);
        assertEquals(3, withAi.size());
    }

    @Test public void normalizeLangCoversAll26NewLanguagesAndConfusingCodes() {
        String[][] cases = {
                {"ar", "ara", "ara", "Arabic", "ar-SA"},
                {"bg", "bul", "bul", "Bulgarian", "bg-BG"},
                {"bn", "ben", "ben", "Bengali", "Bangla"},
                {"bs", "bos", "bos", "Bosnian", "bs-BA"},
                {"ca", "cat", "cat", "Catalan", "ca-ES"},
                {"da", "dan", "dan", "Danish", "da-DK"},
                {"el", "ell", "gre", "Greek", "el-GR"},
                {"et", "est", "est", "Estonian", "et-EE"},
                {"fa", "fas", "per", "Persian", "Farsi"},
                {"fi", "fin", "fin", "Finnish", "fi-FI"},
                {"he", "heb", "iw", "Hebrew", "he-IL"},
                {"hr", "hrv", "scr", "Croatian", "hr-HR"},
                {"hu", "hun", "hun", "Hungarian", "hu-HU"},
                {"kk", "kaz", "kaz", "Kazakh", "kk-KZ"},
                {"lt", "lit", "lit", "Lithuanian", "lt-LT"},
                {"lv", "lav", "lav", "Latvian", "lv-LV"},
                {"mk", "mkd", "mac", "Macedonian", "mk-MK"},
                {"ms", "msa", "may", "Malay", "ms-MY"},
                {"nb", "nob", "nor", "Norwegian", "no", "nno", "Norwegian Bokmål"},
                {"ro", "ron", "rum", "Romanian", "ro-RO"},
                {"sk", "slk", "slo", "Slovak", "sk-SK"},
                {"sl", "slv", "slv", "Slovenian", "sl-SI"},
                {"sq", "sqi", "alb", "Albanian", "sq-AL"},
                {"sr", "srp", "scc", "Serbian", "sr-Latn"},
                {"sv", "swe", "swe", "Swedish", "sv-SE"},
                {"ta", "tam", "tam", "Tamil", "ta-IN"},
        };
        for (String[] row : cases) {
            String expected = row[0];
            for (String input : row) {
                assertEquals("OnlineSubtitles.normalizeLang failed for " + input,
                        expected, OnlineSubtitles.normalizeLang(input));
            }
        }
        // Confusing code guards
        assertEquals("et", OnlineSubtitles.normalizeLang("est"));
        assertEquals("es", OnlineSubtitles.normalizeLang("es-419"));
        assertEquals("ro", OnlineSubtitles.normalizeLang("rum"));
        assertEquals("ru", OnlineSubtitles.normalizeLang("rus"));
        assertNotEquals("ar", OnlineSubtitles.normalizeLang("arm"));
        assertNotEquals("ar", OnlineSubtitles.normalizeLang("hye"));
        assertNotEquals("ar", OnlineSubtitles.normalizeLang("Armenian"));
        assertNotEquals("ms", OnlineSubtitles.normalizeLang("Malayalam"));
    }

    @Test public void bosnianUsesCroatianFallbackWithTrueBosnianFirst() {
        // Main = bs: true bs > hr fallback > secondary (de) > audio (ja) > en > sr
        List<OnlineSubtitles.Result> mainBs = new java.util.ArrayList<>();
        mainBs.add(osResult("sr", "sr", false));
        mainBs.add(osResult("en", "en", false));
        mainBs.add(osResult("ja", "ja", false));
        mainBs.add(osResult("de", "de", false));
        mainBs.add(osResult("hr", "hr", false));
        mainBs.add(osResult("bs", "bs", false));
        OnlineSubtitles.rank(mainBs, "bs", "de", "ja", 3600_000L);
        assertEquals("bs", mainBs.get(0).id);
        assertEquals("hr", mainBs.get(1).id);
        assertEquals("de", mainBs.get(2).id);
        assertEquals("ja", mainBs.get(3).id);
        assertEquals("en", mainBs.get(4).id);
        assertEquals("sr", mainBs.get(5).id);

        // Even with worse provider/duration, true bs still beats hr
        List<OnlineSubtitles.Result> bsVsHr = new java.util.ArrayList<>();
        bsVsHr.add(new OnlineSubtitles.Result(OnlineSubtitles.OS, "hr-exact", "",
                url("https", STREMIO_SUB_HOST, "/file/hr1"), "hr", false, 3600_000L));
        bsVsHr.add(new OnlineSubtitles.Result(OnlineSubtitles.PN, "bs-pn", "",
                url("https", PN_HOST, "/subtitles/bs1/download"), "bs", false, 3800_000L));
        OnlineSubtitles.rank(bsVsHr, "bs", "off", "en", 3600_000L);
        assertEquals("bs-pn", bsVsHr.get(0).id);
        assertEquals("hr-exact", bsVsHr.get(1).id);

        // Without AI: main=bs keeps bs, hr, en (drops sr, fr)
        List<OnlineSubtitles.Result> autoMainBs = new java.util.ArrayList<>();
        autoMainBs.add(osResult("sr", "sr", false));
        autoMainBs.add(osResult("fr", "fr", false));
        autoMainBs.add(osResult("hr", "hr", false));
        autoMainBs.add(osResult("en", "en", false));
        OnlineSubtitles.filterAutoLanguages(autoMainBs, "bs", "off", "en", false);
        assertEquals(2, autoMainBs.size());
        assertEquals("hr", autoMainBs.get(0).id);
        assertEquals("en", autoMainBs.get(1).id);

        // Without AI: secondary=bs keeps main(de), bs, hr, en (drops sr)
        List<OnlineSubtitles.Result> autoSubBs = new java.util.ArrayList<>();
        autoSubBs.add(osResult("sr", "sr", false));
        autoSubBs.add(osResult("hr", "hr", false));
        autoSubBs.add(osResult("de", "de", false));
        OnlineSubtitles.filterAutoLanguages(autoSubBs, "de", "bs", "en", false);
        assertEquals(2, autoSubBs.size());
        assertEquals("hr", autoSubBs.get(0).id);
        assertEquals("de", autoSubBs.get(1).id);

        // Secondary=bs ranking: main(de) > bs > hr > audio(ja) > en
        List<OnlineSubtitles.Result> subBsRank = new java.util.ArrayList<>();
        subBsRank.add(osResult("en", "en", false));
        subBsRank.add(osResult("ja", "ja", false));
        subBsRank.add(osResult("hr", "hr", false));
        subBsRank.add(osResult("bs", "bs", false));
        subBsRank.add(osResult("de", "de", false));
        OnlineSubtitles.rank(subBsRank, "de", "bs", "ja", 3600_000L);
        assertEquals("de", subBsRank.get(0).id);
        assertEquals("bs", subBsRank.get(1).id);
        assertEquals("hr", subBsRank.get(2).id);
        assertEquals("ja", subBsRank.get(3).id);
        assertEquals("en", subBsRank.get(4).id);

        // Only bs gets hr fallback: hr does NOT accept bs, sr does NOT accept hr
        List<OnlineSubtitles.Result> hrOnly = new java.util.ArrayList<>();
        hrOnly.add(osResult("bs", "bs", false));
        OnlineSubtitles.filterAutoLanguages(hrOnly, "hr", "off", "en", false);
        assertTrue(hrOnly.isEmpty());

        List<OnlineSubtitles.Result> srOnly = new java.util.ArrayList<>();
        srOnly.add(osResult("hr", "hr", false));
        OnlineSubtitles.filterAutoLanguages(srOnly, "sr", "off", "en", false);
        assertTrue(srOnly.isEmpty());
    }
}
