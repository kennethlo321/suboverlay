package com.suboverlay;

import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.Test;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.OutputStream;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.BitSet;
import java.util.Collections;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import static org.junit.Assert.*;

/**
 * Unit tests covering Round 1 code review fixes A3–A9 and B6–B18
 * (A1 is in ClockTest; A2 is in AiClientTest).
 */
public class CodeReviewABTest {

    private static File resolveResDir() {
        File a = new File("app/src/main/res");
        if (a.isDirectory()) return a;
        File b = new File("src/main/res");
        if (b.isDirectory()) return b;
        fail("Could not locate res directory");
        return null;
    }

    private static File resolveJavaFile(String name) {
        File a = new File("app/src/main/java/com/suboverlay/" + name);
        if (a.isFile()) return a;
        File b = new File("src/main/java/com/suboverlay/" + name);
        if (b.isFile()) return b;
        fail("Could not locate " + name);
        return null;
    }

    // --- A3: Plex PIN without strong=true + 20-language expiry strings ---

    @Test
    public void a3_plexPinDoesNotUseStrongParamAndAll20LanguagesHaveExpiryStrings() throws Exception {
        String plexSrc = new String(Files.readAllBytes(resolveJavaFile("Plex.java").toPath()), StandardCharsets.UTF_8);
        assertFalse("Plex PIN must not request strong=true", plexSrc.contains("pins?strong=true"));

        File resDir = resolveResDir();
        String[] dirs = {
                "values", "values-zh-rTW", "values-zh-rCN", "values-ja", "values-ko",
                "values-es", "values-fr", "values-de", "values-it", "values-pt-rBR",
                "values-ru", "values-uk", "values-pl", "values-cs", "values-nl",
                "values-tr", "values-vi", "values-th", "values-in", "values-hi"
        };
        for (String d : dirs) {
            File f = new File(new File(resDir, d), "strings.xml");
            assertTrue("Missing " + f, f.isFile());
            String xml = new String(Files.readAllBytes(f.toPath()), StandardCharsets.UTF_8);
            assertTrue(d + " missing status_plex_pin_expired", xml.contains("name=\"status_plex_pin_expired\""));
            assertTrue(d + " missing plat_plex_retry_code", xml.contains("name=\"plat_plex_retry_code\""));
            if ("values-zh-rTW".equals(d) || "values-zh-rCN".equals(d)) {
                int idx1 = xml.indexOf("name=\"status_plex_pin_expired\"");
                int idx2 = xml.indexOf("name=\"plat_plex_retry_code\"");
                String slice = xml.substring(idx1, Math.min(xml.length(), idx2 + 120));
                assertFalse(d + " must not use 您", slice.contains("您"));
                assertFalse(d + " must not use App", slice.contains("App"));
            }
        }
    }

    // --- A5: Subtitle encoding detection (BOM, Big5, GB18030, Shift_JIS, MS949, Windows-1251/1252) ---

    @Test
    public void a5_subtitleEncodingDecodesBomAndLegacyCharsets() {
        String sample = "1\n00:00:01,000 --> 00:00:03,000\n你好世界\n";
        byte[] utf8 = sample.getBytes(StandardCharsets.UTF_8);
        byte[] withBom = new byte[3 + utf8.length];
        withBom[0] = (byte) 0xEF; withBom[1] = (byte) 0xBB; withBom[2] = (byte) 0xBF;
        System.arraycopy(utf8, 0, withBom, 3, utf8.length);
        assertEquals(sample, SubtitleEncoding.decode(withBom, null));

        byte[] utf16le = sample.getBytes(StandardCharsets.UTF_16LE);
        byte[] withLeBom = new byte[2 + utf16le.length];
        withLeBom[0] = (byte) 0xFF; withLeBom[1] = (byte) 0xFE;
        System.arraycopy(utf16le, 0, withLeBom, 2, utf16le.length);
        assertEquals(sample, SubtitleEncoding.decode(withLeBom, null));

        String big5Text = "這是一個繁體中文字幕測試，我們一起看電影。";
        byte[] big5Bytes = big5Text.getBytes(Charset.forName("Big5"));
        assertEquals(big5Text, SubtitleEncoding.decode(big5Bytes, "zh-TW"));
        assertEquals(big5Text, SubtitleEncoding.decode(big5Bytes, ""));

        String gbText = "这是一个简体中文字幕测试，我们一起看电影。";
        byte[] gbBytes = gbText.getBytes(Charset.forName("GB18030"));
        assertEquals(gbText, SubtitleEncoding.decode(gbBytes, "zh-CN"));
        assertEquals(gbText, SubtitleEncoding.decode(gbBytes, ""));

        String jaText = "こんにちは、世界。字幕テストです。";
        byte[] jaBytes = jaText.getBytes(Charset.forName("Shift_JIS"));
        assertEquals(jaText, SubtitleEncoding.decode(jaBytes, "ja"));

        String koText = "안녕하세요, 자막 테스트입니다.";
        byte[] koBytes = koText.getBytes(Charset.forName("MS949"));
        assertEquals(koText, SubtitleEncoding.decode(koBytes, "ko"));

        String ruText = "Привет, мир! Тест субтитров.";
        byte[] ruBytes = ruText.getBytes(Charset.forName("windows-1251"));
        assertEquals(ruText, SubtitleEncoding.decode(ruBytes, "ru"));

        String frText = "Bonjour café résumé naïve.";
        byte[] frBytes = frText.getBytes(Charset.forName("windows-1252"));
        assertEquals(frText, SubtitleEncoding.decode(frBytes, "fr"));
    }

    // --- A6: Non-UTF-8 ZIP filename does not crash ---

    @Test
    public void a6_zipWithNonUtf8GbkFilenameExtractsWithoutThrowing() throws Exception {
        byte[] srtBytes = "1\n00:00:01,000 --> 00:00:02,000\nHello\n".getBytes(StandardCharsets.UTF_8);
        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        try (ZipOutputStream zos = new ZipOutputStream(baos, Charset.forName("GBK"))) {
            zos.putNextEntry(new ZipEntry("中文字幕.S01E01.srt"));
            zos.write(srtBytes);
            zos.closeEntry();
        }
        byte[] extracted = OnlineSubtitles.extractSubtitleFromZip(baos.toByteArray(), 1, 1);
        assertNotNull("Non-UTF-8 ZIP entry should extract cleanly", extracted);
        assertTrue(new String(extracted, StandardCharsets.UTF_8).contains("Hello"));
    }

    // --- A7: Background Info refresh detects track changes ---

    @Test
    public void a7_infoTracksChangedDetectsAddedRemovedOrModifiedTracks() {
        Info a = new Info();
        Emby.Subtitle t1 = new Emby.Subtitle();
        t1.index = 1; t1.language = "en"; t1.title = "English"; t1.text = true;
        a.tracks.add(t1);

        Info b = new Info();
        Emby.Subtitle t1Copy = new Emby.Subtitle();
        t1Copy.index = 1; t1Copy.language = "en"; t1Copy.title = "English"; t1Copy.text = true;
        b.tracks.add(t1Copy);
        assertFalse(CaptionService.infoTracksChanged(a, b));

        Emby.Subtitle t2 = new Emby.Subtitle();
        t2.index = 2; t2.language = "zh"; t2.title = "Chinese"; t2.text = true;
        b.tracks.add(t2);
        assertTrue(CaptionService.infoTracksChanged(a, b));
    }

    // --- A9: Touch left/center/right zones on cycle rows ---

    @Test
    public void a9_cycleTouchZoneSplitsWidthIntoLeftCenterRight() {
        assertEquals(-1, GlassUi.cycleTouchZone(10f, 300));
        assertEquals(-1, GlassUi.cycleTouchZone(89f, 300));
        assertEquals(0, GlassUi.cycleTouchZone(150f, 300));
        assertEquals(1, GlassUi.cycleTouchZone(211f, 300));
        assertEquals(1, GlassUi.cycleTouchZone(299f, 300));
        assertEquals(0, GlassUi.cycleTouchZone(0f, 0));
    }

    // --- B6: Alternate regional endpoints for Kimi / Qwen / SiliconFlow / Zhipu ---

    @Test
    public void b6_alternateOpenAiEndpointSwitchesBetweenCnAndIntl() {
        String kimiAlt = AiClient.alternateOpenAiEndpoint("kimi", AiClient.openAiEndpoint("kimi"));
        assertNotNull(kimiAlt);
        assertTrue(kimiAlt.contains("api.moonshot.ai"));

        String qwenAlt = AiClient.alternateOpenAiEndpoint("qwen", AiClient.openAiEndpoint("qwen"));
        assertNotNull(qwenAlt);
        assertTrue(qwenAlt.contains("dashscope-intl.aliyuncs.com"));

        String sfAlt = AiClient.alternateOpenAiEndpoint("siliconflow", AiClient.openAiEndpoint("siliconflow"));
        assertNotNull(sfAlt);
        assertTrue(sfAlt.contains("api.siliconflow.com"));

        String zpAlt = AiClient.alternateOpenAiEndpoint("zhipu", AiClient.openAiEndpoint("zhipu"));
        assertNotNull(zpAlt);
        assertTrue(zpAlt.contains("api.z.ai"));

        String oaAlt = AiClient.alternateOpenAiEndpoint("openai", AiClient.openAiEndpoint("openai"));
        assertTrue(oaAlt == null || oaAlt.isEmpty());
    }

    // --- B7 & B9: Gemini.Failure classification (403 region/moderation, 400 xAI bad key, 413/400 tooLarge) ---

    @Test
    public void b7_and_b9_failureClassificationDistinguishesRegionModerationBadKeyAndTooLarge() {
        Gemini.Failure region403 = new Gemini.Failure(403, "PERMISSION_DENIED", "User location is not supported for the API use.", 0);
        assertTrue(region403.place());
        assertFalse(region403.badKey());

        Gemini.Failure mod403 = new Gemini.Failure(403, "content_policy_violation", "Blocked by moderation policy", 0);
        assertTrue(mod403.blocked());
        assertFalse(mod403.badKey());

        Gemini.Failure xai400 = new Gemini.Failure(400, "invalid_request_error", "Incorrect API key provided", 0);
        assertTrue(xai400.badKey());

        Gemini.Failure tooBig413 = new Gemini.Failure(413, "request_too_large", "Payload too large", 0);
        assertTrue(tooBig413.tooLarge());
        assertFalse(tooBig413.badKey());

        Gemini.Failure ctx400 = new Gemini.Failure(400, "invalid_request_error", "maximum context length is 4096 tokens", 0);
        assertTrue(ctx400.tooLarge());
        assertFalse(ctx400.badKey());
    }

    // --- B8 & B10: Dynamic request cap & local model batch cap ---

    @Test
    public void b8_and_b10_dynamicRequestCapAndLocalBatchCap() {
        assertEquals(Integer.MAX_VALUE, Translator.maxSuccessRequestsFor("custom", 5000));
        assertTrue("Long movie should exceed old fixed 60-request cap",
                Translator.maxSuccessRequestsFor("gemini", 2500) > 60);
        assertTrue(Translator.maxSuccessRequestsFor("gemini", 100) >= 60);

        BitSet done = new BitSet(200);
        done.set(0, Plan.FIRST);
        BitSet exclude = new BitSet(200);
        int[] localBatch = Plan.nextOrdered(done, exclude, 200, 0, Plan.FIRST);
        assertNotNull(localBatch);
        assertEquals(2, localBatch.length);
        assertEquals(Plan.FIRST, localBatch[1] - localBatch[0]);
    }

    // --- B11: Multi-file season pack ZIP with no episode match returns null ---

    @Test
    public void b11_seasonPackZipReturnsNullWhenRequestedEpisodeNotFound() throws Exception {
        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        try (ZipOutputStream zos = new ZipOutputStream(baos, StandardCharsets.UTF_8)) {
            zos.putNextEntry(new ZipEntry("Show.S01E01.srt"));
            zos.write("1\n00:00:01,000 --> 00:00:02,000\nEp1\n".getBytes(StandardCharsets.UTF_8));
            zos.closeEntry();
            zos.putNextEntry(new ZipEntry("Show.S01E02.srt"));
            zos.write("1\n00:00:01,000 --> 00:00:02,000\nEp2\n".getBytes(StandardCharsets.UTF_8));
            zos.closeEntry();
        }
        byte[] zip = baos.toByteArray();
        assertNull("Unmatched episode in multi-file ZIP must return null",
                OnlineSubtitles.extractSubtitleFromZip(zip, 1, 5));
        byte[] ep2 = OnlineSubtitles.extractSubtitleFromZip(zip, 1, 2);
        assertNotNull(ep2);
        assertTrue(new String(ep2, StandardCharsets.UTF_8).contains("Ep2"));
    }

    // --- B12: Simplified Chinese ranking & Traditional -> Simplified conversion ---

    @Test
    public void b12_zhCnRanksSimplifiedHigherAndConvertsTraditionalToSimplified() {
        OnlineSubtitles.Result trad = new OnlineSubtitles.Result(
                OnlineSubtitles.SD, "1", "Movie.2024.CHT.Traditional.srt", "", "zh", true, 0);
        OnlineSubtitles.Result simp = new OnlineSubtitles.Result(
                OnlineSubtitles.SD, "2", "Movie.2024.CHS.Simplified.srt", "", "zh", false, 0);

        List<OnlineSubtitles.Result> list = new ArrayList<>(Arrays.asList(trad, simp));
        OnlineSubtitles.rank(list, "zh-CN", "en", 0);
        assertEquals("Simplified must rank ahead of Traditional when show=zh-CN", simp.title, list.get(0).title);

        List<Srt.Cue> tradCues = Collections.singletonList(new Srt.Cue(0, 1000, "我們來看看這個電影的字幕設定"));
        List<Srt.Cue> converted = CaptionService.convertZhScript("zh-CN", tradCues);
        assertEquals("我们来看看这个电影的字幕设定", converted.get(0).text);
    }

    // --- B13: Gestdown show name verification ---

    @Test
    public void b13_gestdownRejectsUnrelatedShowName() throws Exception {
        byte[] json = "{\"shows\":[{\"id\":\"wrong-id\",\"name\":\"Completely Different Show\"}]}"
                .getBytes(StandardCharsets.UTF_8);
        assertNull("Unrelated top result must be rejected",
                OnlineSubtitles.parseGestdownShowId(json, "Breaking Bad"));

        byte[] matchJson = "{\"shows\":[{\"id\":\"bb-123\",\"name\":\"Breaking Bad\"}]}"
                .getBytes(StandardCharsets.UTF_8);
        assertEquals("bb-123", OnlineSubtitles.parseGestdownShowId(matchJson, "Breaking Bad"));
    }

    // --- B14: Plex multi-server & connection priority + per-server accessToken ---

    @Test
    public void b14_plexPrioritizesOwnedLocalConnectionAndSavesServerAccessToken() throws Exception {
        try (ServerSocket reachableSrv = new ServerSocket(0)) {
            int port = reachableSrv.getLocalPort();
            Thread srvThread = new Thread(() -> {
                while (!reachableSrv.isClosed()) {
                    try (Socket s = reachableSrv.accept()) {
                        s.setSoTimeout(3000);
                        java.io.InputStream is = s.getInputStream();
                        int matched = 0;
                        int b;
                        while ((b = is.read()) != -1) {
                            if ((matched == 0 || matched == 2) && b == '\r') matched++;
                            else if ((matched == 1 || matched == 3) && b == '\n') matched++;
                            else matched = (b == '\r') ? 1 : 0;
                            if (matched == 4) break;
                        }
                        OutputStream os = s.getOutputStream();
                        os.write("HTTP/1.1 200 OK\r\nContent-Length: 2\r\nConnection: close\r\n\r\n{}".getBytes(StandardCharsets.US_ASCII));
                        os.flush();
                    } catch (Exception ignored) {
                        if (reachableSrv.isClosed()) break;
                    }
                }
            });
            srvThread.setDaemon(true);
            srvThread.start();

            String localDead = "http:" + "//127.0.0.1:1";
            String localLive = "http:" + "//127.0.0.1:" + port;
            JSONArray resources = new JSONArray();
            JSONObject shared = new JSONObject()
                    .put("provides", "server")
                    .put("owned", false)
                    .put("accessToken", "shared-token")
                    .put("connections", new JSONArray().put(
                            new JSONObject().put("uri", localDead).put("local", true).put("relay", false)));
            JSONObject owned = new JSONObject()
                    .put("provides", "server")
                    .put("owned", true)
                    .put("accessToken", "owned-server-token")
                    .put("connections", new JSONArray()
                            .put(new JSONObject().put("uri", localLive).put("local", false).put("relay", false))
                            .put(new JSONObject().put("uri", localDead).put("local", true).put("relay", false)));
            resources.put(shared).put(owned);

            Plex px = new Plex("test-dev");
            String chosen = px.selectReachableServer(resources, "account-token");
            assertEquals(localLive, chosen);
            assertEquals("owned-server-token", px.resolvedToken());
        }
    }

    // --- B15: Title ending with 4-digit year (Blade Runner 2049, Wonder Woman 1984, Death Race 2000) ---

    @Test
    public void b15_titleYearParsingPreservesFullTitleForYearNamedMovies() {
        GenericMediaClient.ParsedTitle br = GenericMediaClient.parseTitle("Blade Runner 2049");
        assertEquals("Blade Runner 2049", br.query);
        assertEquals(0, br.year);

        GenericMediaClient.ParsedTitle ww = GenericMediaClient.parseTitle("Wonder Woman 1984");
        assertEquals("Wonder Woman 1984", ww.fullQuery);
        assertEquals("Wonder Woman", ww.query);
        assertEquals(1984, ww.year);
        assertTrue(ww.bareTrailingYear);

        GenericMediaClient.ParsedTitle dr = GenericMediaClient.parseTitle("Death Race 2000");
        assertEquals("Death Race 2000", dr.fullQuery);
        assertEquals("Death Race", dr.query);
        assertEquals(2000, dr.year);
        assertTrue(dr.bareTrailingYear);

        GenericMediaClient.ParsedTitle paren = GenericMediaClient.parseTitle("Inception (2010)");
        assertEquals("Inception", paren.query);
        assertEquals(2010, paren.year);
        assertFalse(paren.bareTrailingYear);
    }

    // --- B16: Stremio never guesses with recent() ---

    @Test
    public void b16_stremioRecentAlwaysReturnsNull() {
        Stremio stremio = new Stremio();
        assertNull(stremio.recent("Some Movie", 6000000L));
    }

    // --- B18: Android 9 fallback S2T/T2S table <= 15 KB and works cleanly ---

    @Test
    public void b18_traditionalFallbackTableUnder15KbAndConvertsBothDirections() {
        int bytes = Traditional.fallbackTableBytes();
        assertTrue("Fallback table must be <= 15 KB, was " + bytes + " bytes", bytes <= 15 * 1024);
        assertEquals("這是一個測試，我們看電影，後只里着不變",
                Traditional.fallbackToTraditional("这是一个测试，我们看电影，後只里着不变"));
        assertEquals("这是一个测试，我们看电影，后只里着不变",
                Traditional.fallbackToSimplified("這是一個測試，我們看電影，後隻裡著不變"));
    }
}
