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
}
