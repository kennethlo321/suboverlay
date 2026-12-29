package com.suboverlay;

import static org.junit.Assert.*;

import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.util.List;
import org.junit.Test;

public class OnlineSubtitlesTest {
    private static final String STREMIO_API_HOST = "opensubtitles-v3.strem.io";
    private static final String STREMIO_SUB_HOST = "subs5.strem.io";
    private static final String XL_HOST = "subtitle.v.geilijiasu.com";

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
}
