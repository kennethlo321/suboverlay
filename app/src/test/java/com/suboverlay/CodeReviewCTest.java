package com.suboverlay;

import static org.junit.Assert.*;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.Test;

public class CodeReviewCTest {

    @Test
    public void ensureOnlineMetadata_usesYearFallbackForWonderWoman1984AndDeathRace2000() {
        GenericMediaClient.CinemetaFn fake = (type, query, year) -> {
            if (!"movie".equals(type)) return null;
            if ("Wonder Woman 1984".equals(query) && year == 0) {
                return new GenericMediaClient.CinemetaHit("tt7126948", "Wonder Woman 1984");
            }
            if ("Wonder Woman".equals(query) && year == 1984) {
                return new GenericMediaClient.CinemetaHit("tt0451279", "Wonder Woman");
            }
            if ("Death Race 2000".equals(query) && year == 0) {
                return new GenericMediaClient.CinemetaHit("tt0072856", "Death Race 2000");
            }
            if ("Death Race".equals(query) && year == 2000) {
                return new GenericMediaClient.CinemetaHit("tt0452608", "Death Race");
            }
            return null;
        };

        GenericMediaClient c1 = new GenericMediaClient("other", null, fake);
        Info info1 = new Info();
        info1.title = "Wonder Woman 1984.mkv";
        assertTrue(c1.ensureOnlineMetadata(info1));
        assertEquals("tt7126948", info1.imdb);
        assertEquals("Wonder Woman 1984", info1.name);

        GenericMediaClient c2 = new GenericMediaClient("other", null, fake);
        Info info2 = new Info();
        info2.title = "Death Race 2000.mp4";
        assertTrue(c2.ensureOnlineMetadata(info2));
        assertEquals("tt0072856", info2.imdb);
        assertEquals("Death Race 2000", info2.name);
    }

    @Test
    public void ensureOnlineMetadata_retriesAfterTransientIOException() {
        AtomicInteger calls = new AtomicInteger();
        GenericMediaClient.CinemetaFn flaky = (type, query, year) -> {
            if (calls.incrementAndGet() == 1) throw new IOException("offline");
            if ("movie".equals(type) && "Inception".equals(query)) {
                return new GenericMediaClient.CinemetaHit("tt1375666", "Inception");
            }
            return null;
        };
        GenericMediaClient client = new GenericMediaClient("other", null, flaky);
        Info info = new Info();
        info.title = "Inception (2010)";
        assertFalse(client.ensureOnlineMetadata(info));
        assertTrue(client.ensureOnlineMetadata(info));
        assertEquals("tt1375666", info.imdb);
    }

    @Test
    public void serverDiscoveryBackoff_rampsUpSmoothly() {
        assertEquals(2_000L, CaptionService.serverDiscoveryBackoffMs(1));
        assertEquals(4_000L, CaptionService.serverDiscoveryBackoffMs(2));
        assertEquals(8_000L, CaptionService.serverDiscoveryBackoffMs(3));
        assertEquals(10_000L, CaptionService.serverDiscoveryBackoffMs(4));
        assertEquals(10_000L, CaptionService.serverDiscoveryBackoffMs(5));
        assertEquals(10_000L, CaptionService.serverDiscoveryBackoffMs(20));
    }

    @Test
    public void parseLinesJson_salvagesCompletedItemsFromTruncatedJson() {
        String truncated = "{\"lines\":[{\"i\":0,\"t\":\"第一句\"},{\"i\":1,\"t\":\"第二句 \\\"引號\\\"\"},{\"i\":2,\"t\":\"被截斷";
        Map<Integer, String> got = AiClient.parseLinesJson(truncated, 0, 10);
        assertEquals(2, got.size());
        assertEquals("第一句", got.get(0));
        assertEquals("第二句 \"引號\"", got.get(1));
    }

    @Test
    public void localVideo_sameSizeDuplicatesAreNotAmbiguous() {
        LocalVideo.VideoCandidate a = new LocalVideo.VideoCandidate(
                1L, "Movie.2024.mkv", "Movie 2024", 7200_000L, 4_000_000_000L, 100L,
                "/storage/a/Movie.2024.mkv", null, LocalVideo.Source.MEDIASTORE);
        LocalVideo.VideoCandidate b = new LocalVideo.VideoCandidate(
                2L, "Movie.2024.mkv", "Movie 2024", 7200_000L, 4_000_000_000L, 200L,
                "/storage/b/Movie.2024.mkv", null, LocalVideo.Source.MEDIASTORE);
        LocalVideo.CandidateMatch m = LocalVideo.selectCandidate(Arrays.asList(a, b), "Movie 2024", 7200_000L);
        assertNotNull(m.match);
        assertEquals(1L, m.match.mediaStoreId);

        LocalVideo.VideoCandidate diffSize = new LocalVideo.VideoCandidate(
                3L, "Movie.2024.mkv", "Movie 2024", 7200_000L, 5_000_000_000L, 300L,
                "/storage/c/Movie.2024.mkv", null, LocalVideo.Source.MEDIASTORE);
        LocalVideo.CandidateMatch amb = LocalVideo.selectCandidate(Arrays.asList(a, diffSize), "Movie 2024", 7200_000L);
        assertNull(amb.match);
        assertEquals(LocalVideo.MissReason.AMBIGUOUS, amb.missReason);
    }

    @Test
    public void embyParseMediaSources_fallsBackToFirstWhenRememberedSourceMissing() throws Exception {
        JSONObject item = new JSONObject();
        item.put("SeriesId", "");
        JSONArray sources = new JSONArray();
        JSONObject src1 = new JSONObject();
        src1.put("Id", "src_actual");
        JSONArray streams = new JSONArray();
        JSONObject sub = new JSONObject();
        sub.put("Type", "Subtitle");
        sub.put("Index", 2);
        sub.put("Codec", "subrip");
        sub.put("Language", "eng");
        sub.put("DisplayTitle", "English");
        sub.put("IsTextSubtitleStream", true);
        streams.put(sub);
        src1.put("MediaStreams", streams);
        sources.put(src1);

        Emby.Playing p = new Emby.Playing();
        p.itemId = "item1";
        p.sourceId = "src_deleted";

        assertNull(Emby.parseMediaSources(item, sources, p, true));
        Info fallback = Emby.parseMediaSources(item, sources, p, false);
        assertNotNull(fallback);
        assertEquals("src_actual", fallback.sourceId);
        assertEquals(1, fallback.tracks.size());
    }

    @Test
    public void previewLineFor_supportsAllTwentyLanguages() {
        String[] langs = {
                "zh-CN", "zh-TW", "en", "ja", "ko", "de", "es", "fr", "it", "pt-BR",
                "ru", "th", "vi", "id", "in", "cs", "nl", "pl", "tr", "uk", "hi", "src"
        };
        for (String code : langs) {
            String line = MainActivity.previewLineFor(code, "FALLBACK");
            assertNotNull(line);
            assertFalse("Missing preview line for " + code, line.contains("FALLBACK"));
        }
    }

    @Test
    public void stringsXml_cleanupPluralsAndPartialVideoMessageAcross20Languages() throws Exception {
        File res = new File("src/main/res");
        if (!res.isDirectory()) res = new File("app/src/main/res");
        assertTrue(res.isDirectory());

        String[] removed = {
                "perm_open_overlay", "timing_hint", "plat_token", "plat_saved_note", "about_version"
        };
        File[] dirs = res.listFiles(f -> f.isDirectory()
                && (f.getName().equals("values") || f.getName().startsWith("values-"))
                && new File(f, "strings.xml").isFile());
        assertNotNull(dirs);
        assertEquals(20, dirs.length);

        for (File dir : dirs) {
            File xmlFile = new File(dir, "strings.xml");
            String xml = new String(Files.readAllBytes(xmlFile.toPath()), StandardCharsets.UTF_8);
            for (String dead : removed) {
                assertFalse(dir.getName() + " still contains " + dead, xml.contains("name=\"" + dead + "\""));
            }
            assertTrue(dir.getName() + " missing local_sub_partial_video_msg",
                    xml.contains("name=\"local_sub_partial_video_msg\""));
            assertTrue(dir.getName() + " missing local_sub_open_settings",
                    xml.contains("name=\"local_sub_open_settings\""));
            if ("values-zh-rTW".equals(dir.getName()) || "values-zh-rCN".equals(dir.getName())) {
                int idx = xml.indexOf("local_sub_partial_video_msg");
                String slice = xml.substring(idx, xml.indexOf("</string>", idx));
                assertFalse(dir.getName() + " must not use 'App'", slice.contains("App"));
                assertFalse(dir.getName() + " must not use '您'", slice.contains("您"));
            }
            if (Arrays.asList("values-cs", "values-pl", "values-ru", "values-uk").contains(dir.getName())) {
                String[] parts = xml.split("<plurals ");
                for (int i = 1; i < parts.length; i++) {
                    String block = parts[i].substring(0, parts[i].indexOf("</plurals>"));
                    assertTrue(dir.getName() + " plurals missing one", block.contains("quantity=\"one\""));
                    assertTrue(dir.getName() + " plurals missing few", block.contains("quantity=\"few\""));
                    assertTrue(dir.getName() + " plurals missing many", block.contains("quantity=\"many\""));
                    assertTrue(dir.getName() + " plurals missing other", block.contains("quantity=\"other\""));
                }
            }
        }
    }

    @Test
    public void stringsXml_noUnescapedSingleQuotesOrInvalidEscapesAcross20Languages() throws Exception {
        File res = new File("src/main/res");
        if (!res.isDirectory()) res = new File("app/src/main/res");
        File[] dirs = res.listFiles(f -> f.isDirectory()
                && (f.getName().equals("values") || f.getName().startsWith("values-"))
                && new File(f, "strings.xml").isFile());
        assertNotNull(dirs);
        assertEquals(20, dirs.length);

        java.util.regex.Pattern entryPattern = java.util.regex.Pattern.compile(
                "<(string|item)\\b[^>]*>([\\s\\S]*?)</\\1>");
        for (File dir : dirs) {
            String xml = new String(Files.readAllBytes(new File(dir, "strings.xml").toPath()), StandardCharsets.UTF_8);
            java.util.regex.Matcher m = entryPattern.matcher(xml);
            while (m.find()) {
                String val = m.group(2)
                        .replace("&quot;", "\"")
                        .replace("&apos;", "'")
                        .replace("&lt;", "<")
                        .replace("&gt;", ">")
                        .replace("&amp;", "&");
                boolean inDoubleQuotes = false;
                for (int i = 0; i < val.length(); i++) {
                    char ch = val.charAt(i);
                    if (ch == '\\') {
                        assertTrue(dir.getName() + " trailing backslash in: " + val, i + 1 < val.length());
                        char next = val.charAt(i + 1);
                        if (next == 'u') {
                            assertTrue(dir.getName() + " invalid unicode escape in: " + val, i + 5 < val.length());
                            String hex = val.substring(i + 2, i + 6);
                            assertTrue(dir.getName() + " non-hex unicode escape \\u" + hex + " in: " + val,
                                    hex.matches("[0-9a-fA-F]{4}"));
                            i += 5;
                        } else {
                            assertTrue(dir.getName() + " invalid escape \\" + next + " in: " + val,
                                    next == '\'' || next == '"' || next == '\\' || next == 'n'
                                            || next == 't' || next == 'r' || next == '?' || next == '@');
                            i++;
                        }
                    } else if (ch == '"') {
                        inDoubleQuotes = !inDoubleQuotes;
                    } else if (ch == '\'' && !inDoubleQuotes) {
                        fail(dir.getName() + " has unescaped single quote in: " + val);
                    }
                }
            }
        }
    }

    @Test
    public void apiKeyPages_hideInputWhenKeySetAndFocusSkipsRemove() {
        assertTrue(MainActivity.shouldShowKeyInput(""));
        assertTrue(MainActivity.shouldShowKeyInput(null));
        assertFalse(MainActivity.shouldShowKeyInput("sk-123456"));

        assertEquals(0, MainActivity.resolvePostKeySaveFocusIndex(
                Arrays.asList("ai_model", "ai_clear"), "ai_clear"));
        assertEquals(1, MainActivity.resolvePostKeySaveFocusIndex(
                Arrays.asList("ai_clear", "ai_model"), "ai_clear"));
        assertEquals(-1, MainActivity.resolvePostKeySaveFocusIndex(
                java.util.Collections.singletonList("subkey_clear"), "subkey_clear"));
    }

    @Test
    public void embyFindPaths_triesEmbyFirstUnlessAlreadyEndingWithEmby() {
        Emby emby = new Emby("dev-1");
        String host = "http" + "://192.168.1.5:8096";
        assertArrayEquals(new String[] { "/emby", "" }, emby.findPaths(host));
        assertArrayEquals(new String[] { "" }, emby.findPaths(host + "/emby"));
        assertArrayEquals(new String[] { "" }, emby.findPaths(host + "/EMBY"));
    }

    @Test
    public void siloJellyfinEmby_tokenOnlyOnDownloadNeverOnFindOrRedirect() throws Exception {
        final String secretToken = "tok-secret-98765";
        final List<String> primaryRequests = java.util.Collections.synchronizedList(new ArrayList<>());
        final List<String> redirectRequests = java.util.Collections.synchronizedList(new ArrayList<>());

        try (java.net.ServerSocket redirectSrv = new java.net.ServerSocket(0);
             java.net.ServerSocket primarySrv = new java.net.ServerSocket(0)) {
            final int redirectPort = redirectSrv.getLocalPort();
            final int primaryPort = primarySrv.getLocalPort();

            Thread redirectThread = new Thread(() -> {
                while (!redirectSrv.isClosed()) {
                    try (java.net.Socket s = redirectSrv.accept()) {
                        String req = readHttpHeaders(s.getInputStream());
                        redirectRequests.add(req);
                        String body = "1\n00:00:01,000 --> 00:00:02,000\nRedirected\n";
                        byte[] bytes = body.getBytes(java.nio.charset.StandardCharsets.UTF_8);
                        String resp = "HTTP/1.1 200 OK\r\nContent-Length: " + bytes.length + "\r\nConnection: close\r\n\r\n";
                        s.getOutputStream().write(resp.getBytes(java.nio.charset.StandardCharsets.ISO_8859_1));
                        s.getOutputStream().write(bytes);
                        s.getOutputStream().flush();
                    } catch (IOException ignored) {}
                }
            });
            redirectThread.setDaemon(true);
            redirectThread.start();

            Thread primaryThread = new Thread(() -> {
                while (!primarySrv.isClosed()) {
                    try (java.net.Socket s = primarySrv.accept()) {
                        String req = readHttpHeaders(s.getInputStream());
                        primaryRequests.add(req);
                        String firstLine = req.split("\r\n", 2)[0];
                        String resp;
                        byte[] bytes;
                        if (firstLine.contains("/System/Info/Public")) {
                            bytes = "{\"ServerName\":\"TestSrv\",\"Id\":\"srv1\"}".getBytes(java.nio.charset.StandardCharsets.UTF_8);
                            resp = "HTTP/1.1 200 OK\r\nContent-Type: application/json\r\nContent-Length: " + bytes.length + "\r\nConnection: close\r\n\r\n";
                        } else if (firstLine.contains("/Subtitles/2/Stream.srt")) {
                            bytes = new byte[0];
                            resp = "HTTP/1.1 302 Found\r\nLocation: " + "http" + "://127.0.0.1:" + redirectPort + "/cdn/sub.srt\r\nContent-Length: 0\r\nConnection: close\r\n\r\n";
                        } else {
                            bytes = "1\n00:00:01,000 --> 00:00:02,000\nDirect\n".getBytes(java.nio.charset.StandardCharsets.UTF_8);
                            resp = "HTTP/1.1 200 OK\r\nContent-Length: " + bytes.length + "\r\nConnection: close\r\n\r\n";
                        }
                        s.getOutputStream().write(resp.getBytes(java.nio.charset.StandardCharsets.ISO_8859_1));
                        if (bytes.length > 0) s.getOutputStream().write(bytes);
                        s.getOutputStream().flush();
                    } catch (IOException ignored) {}
                }
            });
            primaryThread.setDaemon(true);
            primaryThread.start();

            String baseUrl = "http" + "://127.0.0.1:" + primaryPort;
            Jellyfin[] clients = new Jellyfin[] {
                    new Silo("dev-silo"),
                    new Jellyfin("dev-jf"),
                    new Emby("dev-emby")
            };
            for (Jellyfin client : clients) {
                client.token = secretToken;
                primaryRequests.clear();
                redirectRequests.clear();

                // 1. find() must NOT send token
                client.find(baseUrl);
                assertFalse(client.displayName + " find() sent no request", primaryRequests.isEmpty());
                for (String r : primaryRequests) {
                    assertFalse(client.displayName + " find() leaked token: " + r, r.contains(secretToken));
                }

                // 2. download() direct MUST send token
                primaryRequests.clear();
                Emby.Subtitle directSub = new Emby.Subtitle();
                directSub.sourceId = "src1";
                directSub.index = 1;
                String directBody = client.download("item1", directSub);
                assertTrue(directBody.contains("Direct"));
                assertEquals(1, primaryRequests.size());
                assertTrue(client.displayName + " download() missing token: " + primaryRequests.get(0),
                        primaryRequests.get(0).contains(secretToken));

                // 3. download() redirect: initial server gets token, redirected target must NOT get token
                primaryRequests.clear();
                redirectRequests.clear();
                Emby.Subtitle redirSub = new Emby.Subtitle();
                redirSub.sourceId = "src1";
                redirSub.index = 2;
                String redirBody = client.download("item1", redirSub);
                assertTrue(redirBody.contains("Redirected"));
                assertEquals(1, primaryRequests.size());
                assertTrue(client.displayName + " redirect initial request missing token",
                        primaryRequests.get(0).contains(secretToken));
                assertEquals(1, redirectRequests.size());
                assertFalse(client.displayName + " redirected download leaked token: " + redirectRequests.get(0),
                        redirectRequests.get(0).contains(secretToken));
                assertFalse(client.displayName + " redirected download sent Authorization header",
                        redirectRequests.get(0).toLowerCase(java.util.Locale.ROOT).contains("authorization:"));
                assertFalse(client.displayName + " redirected download sent X-Emby-Token header",
                        redirectRequests.get(0).toLowerCase(java.util.Locale.ROOT).contains("x-emby-token:"));
            }
        }
    }

    private static String readHttpHeaders(java.io.InputStream in) throws IOException {
        java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
        int b;
        int state = 0;
        while ((b = in.read()) != -1) {
            out.write(b);
            if (state == 0 && b == '\r') state = 1;
            else if (state == 1 && b == '\n') state = 2;
            else if (state == 2 && b == '\r') state = 3;
            else if (state == 3 && b == '\n') break;
            else state = (b == '\r') ? 1 : 0;
        }
        return out.toString("ISO-8859-1");
    }

    @Test
    public void fourPages_platformIdsExistInPlatformConfigAndEverySignInPlatformHandled() throws Exception {
        java.io.File srcDir = new java.io.File("app/src/main/java/com/suboverlay");
        if (!srcDir.isDirectory()) srcDir = new java.io.File("src/main/java/com/suboverlay");
        assertTrue("Source dir not found", srcDir.isDirectory());

        String[] pageFiles = { "MainActivity.java", "PlatformsPage.java", "AiApiPage.java", "PermissionsPage.java" };
        java.util.regex.Pattern platIdRef = java.util.regex.Pattern.compile(
                "\"([a-zA-Z0-9._-]+)\"\\.equals\\((?:selected|p)\\.id\\)"
                        + "|PlatformConfig\\.(?:byId|signOut|isSignedIn|user|host|token|displayName)\\([^)]*\"([a-zA-Z0-9._-]+)\"\\)"
                        + "|showPlatforms\\(\"([a-zA-Z0-9._-]+)\"");

        String platformsPageSrc = null;
        for (String name : pageFiles) {
            String src = new String(java.nio.file.Files.readAllBytes(new java.io.File(srcDir, name).toPath()),
                    java.nio.charset.StandardCharsets.UTF_8);
            if ("PlatformsPage.java".equals(name)) platformsPageSrc = src;
            java.util.regex.Matcher m = platIdRef.matcher(src);
            while (m.find()) {
                String id = m.group(1) != null ? m.group(1) : (m.group(2) != null ? m.group(2) : m.group(3));
                if ("other".equals(id)) continue;
                assertNotNull(name + " references unknown platform id: " + id, PlatformConfig.byId(id));
            }
        }

        assertNotNull(platformsPageSrc);
        int authStart = platformsPageSrc.indexOf("void authenticatePlatform(");
        assertTrue("authenticatePlatform not found in PlatformsPage.java", authStart >= 0);
        int authEnd = platformsPageSrc.indexOf("void showEmbyTvSignIn(", authStart);
        assertTrue("showEmbyTvSignIn not found after authenticatePlatform", authEnd > authStart);
        String authBody = platformsPageSrc.substring(authStart, authEnd);

        for (PlatformConfig.Platform p : PlatformConfig.PLATFORMS) {
            assertTrue("PlatformsPage.authenticatePlatform missing handler for platform: " + p.id,
                    authBody.contains("\"" + p.id + "\".equals(p.id)"));
        }
    }

    @Test
    public void localVideo_decodeTextBytes_usesFilenameLangThenPrimaryLangWithoutBreakingUtf8Big5Gb18030() throws Exception {
        // 1. UTF-8 unchanged
        String utf8Sample = "1\n00:00:01,000 --> 00:00:02,000\n你好 Привет こんにちは 안녕\n";
        byte[] utf8Bytes = utf8Sample.getBytes(java.nio.charset.StandardCharsets.UTF_8);
        assertEquals(utf8Sample, LocalVideo.decodeTextBytes(utf8Bytes, utf8Bytes.length, "ru", "ja"));

        // 2. Big5 without filename tag remains unchanged regardless of primarySubLang (zh-CN, zh-TW, en, null)
        String big5Sample = "1\n00:00:01,000 --> 00:00:02,000\n這是一個繁體中文字幕測試，我們一起去看看吧！\n";
        byte[] big5Bytes = big5Sample.getBytes(java.nio.charset.Charset.forName("Big5"));
        assertEquals(big5Sample, LocalVideo.decodeTextBytes(big5Bytes, big5Bytes.length, "", null));
        assertEquals(big5Sample, LocalVideo.decodeTextBytes(big5Bytes, big5Bytes.length, "", "zh-CN"));
        assertEquals(big5Sample, LocalVideo.decodeTextBytes(big5Bytes, big5Bytes.length, "", "en"));

        // 3. GB18030 without filename tag remains unchanged regardless of primarySubLang (zh-TW, zh-CN, en, null)
        String gbSample = "1\n00:00:01,000 --> 00:00:02,000\n这是一个简体中文字幕测试，我们一起去看看吧！\n";
        byte[] gbBytes = gbSample.getBytes(java.nio.charset.Charset.forName("GB18030"));
        assertEquals(gbSample, LocalVideo.decodeTextBytes(gbBytes, gbBytes.length, "", null));
        assertEquals(gbSample, LocalVideo.decodeTextBytes(gbBytes, gbBytes.length, "", "zh-TW"));
        assertEquals(gbSample, LocalVideo.decodeTextBytes(gbBytes, gbBytes.length, "", "en"));

        // 4. Cyrillic (windows-1251): filename tag first, then primarySubLang fallback
        String ruSample = "1\n00:00:01,000 --> 00:00:02,000\nПривет, мир! Это тест русских субтитров.\n";
        byte[] ruBytes = ruSample.getBytes(java.nio.charset.Charset.forName("windows-1251"));
        assertEquals(ruSample, LocalVideo.decodeTextBytes(ruBytes, ruBytes.length, "ru", "zh-TW"));
        assertEquals(ruSample, LocalVideo.decodeTextBytes(ruBytes, ruBytes.length, "", "ru"));

        // 5. Japanese (Shift_JIS): filename tag first, then primarySubLang fallback
        String jaSample = "1\n00:00:01,000 --> 00:00:02,000\nこんにちは、これは日本語の字幕テストです。\n";
        byte[] jaBytes = jaSample.getBytes(java.nio.charset.Charset.forName("Shift_JIS"));
        assertEquals(jaSample, LocalVideo.decodeTextBytes(jaBytes, jaBytes.length, "ja", "zh-TW"));
        assertEquals(jaSample, LocalVideo.decodeTextBytes(jaBytes, jaBytes.length, "", "ja"));
        // Filename tag overrides primarySubLang
        assertEquals(jaSample, LocalVideo.decodeTextBytes(jaBytes, jaBytes.length, "ja", "ru"));

        // 6. Korean (x-windows-949 / EUC-KR): filename tag first, then primarySubLang fallback
        String koSample = "1\n00:00:01,000 --> 00:00:02,000\n안녕하세요, 한국어 자막 테스트입니다.\n";
        byte[] koBytes = koSample.getBytes(java.nio.charset.Charset.forName("x-windows-949"));
        assertEquals(koSample, LocalVideo.decodeTextBytes(koBytes, koBytes.length, "ko", "zh-TW"));
        assertEquals(koSample, LocalVideo.decodeTextBytes(koBytes, koBytes.length, "", "ko"));
    }

    @Test
    public void minimax_providerCountOrderingAndWelcomeIntroMatch() throws Exception {
        assertEquals(20, AiConfig.PROVIDERS.length);
        AiConfig.Provider mm = AiConfig.byId("minimax");
        assertNotNull(mm);
        assertEquals("MiniMax", mm.displayName);
        assertEquals(4, mm.modelIds.length);
        assertEquals("auto", mm.modelIds[0]);
        assertEquals("MiniMax-M3", mm.modelIds[1]);
        assertEquals("MiniMax-M3.1-Flash", mm.modelIds[2]);
        assertEquals("MiniMax-M4", mm.modelIds[3]);

        int kimiIdx = -1, mmIdx = -1, mistralIdx = -1;
        String prevName = null;
        for (int i = 0; i < AiConfig.PROVIDERS.length; i++) {
            AiConfig.Provider p = AiConfig.PROVIDERS[i];
            if ("kimi".equals(p.id)) kimiIdx = i;
            if ("minimax".equals(p.id)) mmIdx = i;
            if ("mistral".equals(p.id)) mistralIdx = i;
            if (!"custom".equals(p.id)) {
                if (prevName != null) {
                    assertTrue("Providers not sorted A-Z: " + prevName + " vs " + p.displayName,
                            prevName.compareToIgnoreCase(p.displayName) < 0);
                }
                prevName = p.displayName;
            }
        }
        assertTrue(kimiIdx >= 0 && mmIdx == kimiIdx + 1 && mistralIdx == mmIdx + 1);

        // Verify welcome_intro in all 20 language strings.xml files matches AiConfig.PROVIDERS.length (20)
        java.io.File resDir = new java.io.File("app/src/main/res");
        if (!resDir.isDirectory()) resDir = new java.io.File("src/main/res");
        assertTrue("res dir not found", resDir.isDirectory());
        java.io.File[] dirs = resDir.listFiles(f -> f.isDirectory() && (f.getName().equals("values") || f.getName().startsWith("values-")));
        assertNotNull(dirs);
        int checked = 0;
        String expectedCount = String.valueOf(AiConfig.PROVIDERS.length);
        java.util.regex.Pattern pIntro = java.util.regex.Pattern.compile("<string\\s+name=\"welcome_intro\"[^>]*>(.*?)</string>", java.util.regex.Pattern.DOTALL);
        for (java.io.File d : dirs) {
            java.io.File sf = new java.io.File(d, "strings.xml");
            if (!sf.isFile()) continue;
            String xml = new String(java.nio.file.Files.readAllBytes(sf.toPath()), java.nio.charset.StandardCharsets.UTF_8);
            java.util.regex.Matcher m = pIntro.matcher(xml);
            assertTrue("Missing welcome_intro in " + d.getName(), m.find());
            String intro = m.group(1);
            assertTrue("welcome_intro in " + d.getName() + " does not contain " + expectedCount + ": " + intro,
                    intro.contains(expectedCount));
            checked++;
        }
        assertEquals(20, checked);
    }

    @Test
    public void minimax_requestBodyThinkingAndNoTemperaturePerModel() throws Exception {
        org.json.JSONObject m3 = AiClient.buildOpenAiCompatRequestBody("minimax", "MiniMax-M3", "sys", "{}");
        assertFalse("MiniMax-M3 must not send temperature", m3.has("temperature"));
        assertFalse("MiniMax-M3 must not send reasoning_effort", m3.has("reasoning_effort"));
        assertNotNull("MiniMax-M3 must send thinking", m3.optJSONObject("thinking"));
        assertEquals("disabled", m3.getJSONObject("thinking").getString("type"));

        for (String model : new String[]{"MiniMax-M3.1-Flash", "MiniMax-M4"}) {
            org.json.JSONObject body = AiClient.buildOpenAiCompatRequestBody("minimax", model, "sys", "{}");
            assertFalse(model + " must not send temperature", body.has("temperature"));
            assertFalse(model + " must not send thinking", body.has("thinking"));
            assertEquals("low", body.getString("reasoning_effort"));
        }
    }

    @Test
    public void minimax_autoModelFallbackFromM3ToM31Flash() throws Exception {
        AiClient.ModelsFetcher origFetcher = AiClient.modelsFetcher;
        AiClient.JsonPoster origPoster = AiClient.jsonPoster;
        AiClient.clearLiveModelCache();
        try {
            AiClient.modelsFetcher = (providerId, key, endpoint) -> java.util.Collections.emptyList();
            java.util.List<String> requestedModels = new java.util.ArrayList<>();
            AiClient.jsonPoster = (url, body, authHeader, authValue, extraHeader, extraValue, secret, allowHttp, providerId, timeoutMs) -> {
                String model;
                try {
                    model = new org.json.JSONObject(body).getString("model");
                } catch (org.json.JSONException e) {
                    throw new IOException(e);
                }
                requestedModels.add(model);
                if ("MiniMax-M3".equals(model)) {
                    throw new Gemini.Failure(404, "model_not_found", "MiniMax-M3 unavailable", 0);
                }
                return "{\"choices\":[{\"message\":{\"content\":\"{\\\"lines\\\":[{\\\"i\\\":0,\\\"t\\\":\\\"你好\\\"}]}\"}}],\"base_resp\":{\"status_code\":0,\"status_msg\":\"\"}}";
            };
            java.util.Map<Integer, String> res = AiClient.translate(
                    "minimax", "sk-test", "auto", "", "zh-TW", "Show",
                    java.util.Collections.emptyList(), 0,
                    java.util.Collections.singletonList("Hello"),
                    java.util.Collections.emptyList());
            assertEquals("你好", res.get(0));
            assertEquals(java.util.Arrays.asList("MiniMax-M3", "MiniMax-M3.1-Flash"), requestedModels);
        } finally {
            AiClient.modelsFetcher = origFetcher;
            AiClient.jsonPoster = origPoster;
            AiClient.clearLiveModelCache();
        }
    }

    @Test
    public void minimax_http401RetriesAlternateEndpointAndRemembersIt() throws Exception {
        AiClient.JsonPoster origPoster = AiClient.jsonPoster;
        AiClient.clearLiveModelCache();
        try {
            String intlUrl = "https" + "://api.minimax.io/v1/chat/completions";
            String cnUrl = "https" + "://api.minimaxi.com/v1/chat/completions";
            assertEquals(intlUrl, AiClient.openAiEndpoint("minimax"));

            java.util.List<String> calledUrls = new java.util.ArrayList<>();
            AiClient.jsonPoster = (url, body, authHeader, authValue, extraHeader, extraValue, secret, allowHttp, providerId, timeoutMs) -> {
                calledUrls.add(url);
                if (intlUrl.equals(url)) {
                    throw new Gemini.Failure(401, "invalid_api_key", "HTTP 401", 0);
                }
                return "{\"choices\":[{\"message\":{\"content\":\"{\\\"lines\\\":[{\\\"i\\\":0,\\\"t\\\":\\\"成功\\\"}]}\"}}],\"base_resp\":{\"status_code\":0,\"status_msg\":\"\"}}";
            };
            java.util.Map<Integer, String> first = AiClient.translate(
                    "minimax", "sk-cn-key", "MiniMax-M3", "", "zh-TW", "Show",
                    java.util.Collections.emptyList(), 0,
                    java.util.Collections.singletonList("Success"),
                    java.util.Collections.emptyList());
            assertEquals("成功", first.get(0));
            assertEquals(java.util.Arrays.asList(intlUrl, cnUrl), calledUrls);
            assertEquals(cnUrl, AiClient.openAiEndpoint("minimax"));

            // Subsequent call directly uses remembered CN endpoint
            calledUrls.clear();
            java.util.Map<Integer, String> second = AiClient.translate(
                    "minimax", "sk-cn-key", "MiniMax-M3", "", "zh-TW", "Show",
                    java.util.Collections.emptyList(), 0,
                    java.util.Collections.singletonList("Success"),
                    java.util.Collections.emptyList());
            assertEquals("成功", second.get(0));
            assertEquals(java.util.Collections.singletonList(cnUrl), calledUrls);

            // Also verify HTTP 200 with base_resp.status_code == 1004 retries alternate endpoint
            AiClient.clearLiveModelCache();
            calledUrls.clear();
            AiClient.jsonPoster = (url, body, authHeader, authValue, extraHeader, extraValue, secret, allowHttp, providerId, timeoutMs) -> {
                calledUrls.add(url);
                if (intlUrl.equals(url)) {
                    return "{\"base_resp\":{\"status_code\":1004,\"status_msg\":\"login fail\"}}";
                }
                return "{\"choices\":[{\"message\":{\"content\":\"{\\\"lines\\\":[{\\\"i\\\":0,\\\"t\\\":\\\"中國版\\\"}]}\"}}],\"base_resp\":{\"status_code\":0,\"status_msg\":\"\"}}";
            };
            java.util.Map<Integer, String> third = AiClient.translate(
                    "minimax", "sk-cn-key", "MiniMax-M3", "", "zh-TW", "Show",
                    java.util.Collections.emptyList(), 0,
                    java.util.Collections.singletonList("CN"),
                    java.util.Collections.emptyList());
            assertEquals("中國版", third.get(0));
            assertEquals(java.util.Arrays.asList(intlUrl, cnUrl), calledUrls);
            assertEquals(cnUrl, AiClient.openAiEndpoint("minimax"));
        } finally {
            AiClient.jsonPoster = origPoster;
            AiClient.clearLiveModelCache();
        }
    }

    @Test
    public void minimax_baseRespStatusCodesMapToExistingFailures() throws Exception {
        assertNull(AiClient.checkMinimaxBaseResp(new org.json.JSONObject("{\"base_resp\":{\"status_code\":0,\"status_msg\":\"\"}}"), "k"));

        Gemini.Failure rateLimit = AiClient.checkMinimaxBaseResp(new org.json.JSONObject("{\"base_resp\":{\"status_code\":1002,\"status_msg\":\"rate limit\"}}"), "k");
        assertNotNull(rateLimit);
        assertTrue(rateLimit.busy());
        assertFalse(rateLimit.dailyQuota());
        assertFalse(rateLimit.badKey());

        Gemini.Failure badKey = AiClient.checkMinimaxBaseResp(new org.json.JSONObject("{\"base_resp\":{\"status_code\":1004,\"status_msg\":\"bad key\"}}"), "k");
        assertNotNull(badKey);
        assertTrue(badKey.badKey());

        Gemini.Failure noBalance = AiClient.checkMinimaxBaseResp(new org.json.JSONObject("{\"base_resp\":{\"status_code\":1008,\"status_msg\":\"insufficient balance\"}}"), "k");
        assertNotNull(noBalance);
        assertTrue(noBalance.dailyQuota());
        assertFalse(noBalance.badKey());
    }

    @Test
    public void minimax_thinkingContentNeverLeaksIntoSubtitles() throws Exception {
        AiClient.JsonPoster origPoster = AiClient.jsonPoster;
        AiClient.clearLiveModelCache();
        try {
            AiClient.jsonPoster = (url, body, authHeader, authValue, extraHeader, extraValue, secret, allowHttp, providerId, timeoutMs) ->
                    "{\"choices\":[{\"message\":{"
                    + "\"reasoning_content\":\"This internal reasoning must never appear in subtitles.\","
                    + "\"content\":\"<think>Hidden thinking block\\nwith lines</think>\\n{\\\"lines\\\":[{\\\"i\\\":0,\\\"t\\\":\\\"乾淨字幕\\\"}]}\""
                    + "}}],\"base_resp\":{\"status_code\":0,\"status_msg\":\"\"}}";
            java.util.Map<Integer, String> res = AiClient.translate(
                    "minimax", "sk-test", "MiniMax-M4", "", "zh-TW", "Show",
                    java.util.Collections.emptyList(), 0,
                    java.util.Collections.singletonList("Clean subtitle"),
                    java.util.Collections.emptyList());
            assertEquals(1, res.size());
            assertEquals("乾淨字幕", res.get(0));
            assertFalse(res.get(0).contains("reasoning"));
            assertFalse(res.get(0).contains("Hidden thinking"));
        } finally {
            AiClient.jsonPoster = origPoster;
            AiClient.clearLiveModelCache();
        }
    }

    @Test
    public void localVideo_primarySubLangDoesNotCorruptUnlabeledBig5Gb18030OrWin1252French() throws Exception {
        String big5Sample = "1\n00:00:01,000 --> 00:00:02,000\n這是一個繁體中文字幕測試，我們一起去看看吧！\n";
        byte[] big5Bytes = big5Sample.getBytes(java.nio.charset.Charset.forName("Big5"));
        String big5NoHint = LocalVideo.decodeTextBytes(big5Bytes, big5Bytes.length, "", null);

        String gbSample = "1\n00:00:01,000 --> 00:00:02,000\n这是一个简体中文字幕测试，我们一起去看看吧！\n";
        byte[] gbBytes = gbSample.getBytes(java.nio.charset.Charset.forName("GB18030"));
        String gbNoHint = LocalVideo.decodeTextBytes(gbBytes, gbBytes.length, "", null);

        String frSample = "1\n00:00:01,000 --> 00:00:02,000\nBonjour ! C'est très agréable, voilà un café français à Paris.\n";
        byte[] frBytes = frSample.getBytes(java.nio.charset.Charset.forName("windows-1252"));
        String frNoHint = LocalVideo.decodeTextBytes(frBytes, frBytes.length, "", null);

        assertEquals(big5Sample, big5NoHint);
        assertEquals(gbSample, gbNoHint);
        assertEquals(frSample, frNoHint);

        for (String primaryLang : new String[]{"ja", "ko", "ru", "th"}) {
            assertEquals("Big5 corrupted under primarySubLang=" + primaryLang,
                    big5NoHint, LocalVideo.decodeTextBytes(big5Bytes, big5Bytes.length, "", primaryLang));
            assertEquals("GB18030 corrupted under primarySubLang=" + primaryLang,
                    gbNoHint, LocalVideo.decodeTextBytes(gbBytes, gbBytes.length, "", primaryLang));
            assertEquals("windows-1252 French corrupted under primarySubLang=" + primaryLang,
                    frNoHint, LocalVideo.decodeTextBytes(frBytes, frBytes.length, "", primaryLang));
        }
    }

    @Test
    public void localVideo_primarySubLangDecodesMatchingLegacyCharsetsAndUtf8Unaffected() throws Exception {
        String jaSample = "1\n00:00:01,000 --> 00:00:02,000\nこんにちは、これは日本語の字幕テストです。\n";
        byte[] jaBytes = jaSample.getBytes(java.nio.charset.Charset.forName("Shift_JIS"));
        assertEquals(jaSample, LocalVideo.decodeTextBytes(jaBytes, jaBytes.length, "", "ja"));

        // Halfwidth Katakana alone must not count as valid Japanese fullwidth Kana
        assertFalse(LocalVideo.looksLikeLanguage("ｱｲｳｴｵｶｷｸｹｺｻｼｽｾｿ", "ja"));

        String koSample = "1\n00:00:01,000 --> 00:00:02,000\n안녕하세요, 한국어 자막 테스트입니다.\n";
        byte[] koBytes = koSample.getBytes(java.nio.charset.Charset.forName("x-windows-949"));
        assertEquals(koSample, LocalVideo.decodeTextBytes(koBytes, koBytes.length, "", "ko"));

        String ruSample = "1\n00:00:01,000 --> 00:00:02,000\nПривет, мир! Это тест русских субтитров.\n";
        byte[] ruBytes = ruSample.getBytes(java.nio.charset.Charset.forName("windows-1251"));
        assertEquals(ruSample, LocalVideo.decodeTextBytes(ruBytes, ruBytes.length, "", "ru"));

        String thSample = "1\n00:00:01,000 --> 00:00:02,000\nสวัสดีครับ นี่คือการทดสอบคำบรรยายภาษาไทย\n";
        byte[] thBytes = thSample.getBytes(java.nio.charset.Charset.forName("windows-874"));
        assertEquals(thSample, LocalVideo.decodeTextBytes(thBytes, thBytes.length, "", "th"));

        // UTF-8 files must be completely unaffected under any primary subtitle language
        String utf8Sample = "1\n00:00:01,000 --> 00:00:02,000\n繁體 简体 Français こんにちは 안녕하세요 Привет สวัสดี\n";
        byte[] utf8Bytes = utf8Sample.getBytes(java.nio.charset.StandardCharsets.UTF_8);
        for (String primaryLang : new String[]{"ja", "ko", "ru", "th", "zh-TW", "en", null}) {
            assertEquals("UTF-8 affected under primarySubLang=" + primaryLang,
                    utf8Sample, LocalVideo.decodeTextBytes(utf8Bytes, utf8Bytes.length, "", primaryLang));
        }
    }
}
