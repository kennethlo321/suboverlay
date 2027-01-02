package com.suboverlay;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import android.content.SharedPreferences;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import javax.xml.parsers.DocumentBuilderFactory;
import org.junit.Test;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;

/**
 * Unit tests for the Silo platform:
 * - MediaMetadata.METADATA_KEY_MEDIA_ID -> 16-byte UUID conversion (all Report Section 3 vectors)
 * - PlatformConfig A-Z ordering & package routing
 * - Jellyfin + Silo simultaneous login/sign-out isolation
 * - Address fallback (:8096) rules
 * - Direct lookup, Resume fallback, Search unique-only fallback, and zero /Sessions calls
 * - Subtitle download 503/429 Retry-After retry and immediate cancellation
 * - Sticky "loading subtitles" notice policy for Silo
 * - Same episode title across two shows (videoCacheKey & Info.mediaId cache isolation)
 * - 20-language string resources for Silo
 */
public class SiloTest {

    private static final List<String> ALL_20_VALUES_DIRS = Arrays.asList(
            "values",
            "values-zh-rTW",
            "values-zh-rCN",
            "values-ja",
            "values-ko",
            "values-es",
            "values-fr",
            "values-de",
            "values-it",
            "values-nl",
            "values-pl",
            "values-pt-rBR",
            "values-cs",
            "values-tr",
            "values-ru",
            "values-uk",
            "values-vi",
            "values-in",
            "values-th",
            "values-hi"
    );

    private static File resolveResDir() {
        File direct = new File("src/main/res");
        if (direct.isDirectory()) return direct;
        File fromRoot = new File("app/src/main/res");
        if (fromRoot.isDirectory()) return fromRoot;
        throw new AssertionError("Could not locate res directory from " + new File(".").getAbsolutePath());
    }

    @Test public void mediaIdToItemIdMatchesAllReportSection3Vectors() {
        assertEquals("02c00106-e0f5-0d00-0000-000000000000",
                Silo.mediaIdToItemId("movie-tmdb-228064"));
        assertEquals("02c00207-b3d6-3900-0000-000000000000",
                Silo.mediaIdToItemId("movie-imdb-tt0944947"));
        assertEquals("02c30306-ba8e-1201-0500-000000000000",
                Silo.mediaIdToItemId("episode-tvdb-296762-1-5"));
        assertEquals("02c30104-f70a-0a64-0000-000000000000",
                Silo.mediaIdToItemId("episode-tmdb-1399-10-100"));
        assertEquals("02c40123-4567-89ab-cdef-0123456789ab",
                Silo.mediaIdToItemId("local-0123456789abcdef0123456789ab"));
        assertEquals("02000000-0000-0000-0000-0000075bcd15",
                Silo.mediaIdToItemId("123456789"));
        assertEquals("02c30305-a7a8-0405-0e00-000000000000",
                Silo.mediaIdToItemId("episode-tvdb-70695-5-14"));
        assertEquals("02c4c420-b89c-f0dd-175c-a100c9e5f7cd",
                Silo.mediaIdToItemId("local-c420b89cf0dd175ca100c9e5f7cd"));
    }

    @Test public void mediaIdToItemIdRejectsInvalidOverflowAndNonVideoIds() {
        assertNull(Silo.mediaIdToItemId(null));
        assertNull(Silo.mediaIdToItemId(""));
        assertNull(Silo.mediaIdToItemId("   "));
        assertNull(Silo.mediaIdToItemId("audiobook-tmdb-12345"));
        assertNull(Silo.mediaIdToItemId("music-12345"));
        assertNull(Silo.mediaIdToItemId("movie-unknown-12345"));
        assertNull(Silo.mediaIdToItemId("movie-tmdb-abc"));
        assertNull(Silo.mediaIdToItemId("episode-tmdb-1399-1"));
        assertNull(Silo.mediaIdToItemId("local-0123456789abcdef")); // too short (not 28 hex chars)
        assertNull(Silo.mediaIdToItemId("local-0123456789abcdef0123456789zz")); // non-hex
        // Overflow > 16 bytes: huge series + huge season + huge episode
        assertNull(Silo.mediaIdToItemId("episode-tmdb-18446744073709551615-18446744073709551615-18446744073709551615"));

        assertTrue(Silo.isNonVideoMediaId("audiobook-123"));
        assertTrue(Silo.isNonVideoMediaId("book-456"));
        assertTrue(Silo.isNonVideoMediaId("track-789"));
        assertTrue(Silo.isNonVideoMediaId("music-001"));
        assertFalse(Silo.isNonVideoMediaId("movie-tmdb-228064"));
        assertFalse(Silo.isNonVideoMediaId("episode-tvdb-296762-1-5"));
        assertFalse(Silo.isNonVideoMediaId(""));
    }

    @Test public void platformConfigOrderAndPackageRouting() {
        String[] ids = new String[PlatformConfig.PLATFORMS.length];
        for (int i = 0; i < PlatformConfig.PLATFORMS.length; i++) {
            ids[i] = PlatformConfig.PLATFORMS[i].id;
        }
        assertArrayEquals(new String[] {"emby", "jellyfin", "kodi", "plex", "silo", "stremio"}, ids);

        PlatformConfig.Platform silo = PlatformConfig.byId("silo");
        assertNotNull(silo);
        assertEquals("Silo", silo.name);
        assertEquals("192.168.1.10:8096", silo.defaultHostHint);
        assertArrayEquals(new String[] {"Silo"}, silo.supportedApps);

        assertEquals("silo", MediaClient.platformForPackage("org.siloserver.silo"));
        assertArrayEquals(new String[] {"silo"}, MediaClient.platformsForPackage("org.siloserver.silo"));
    }

    @Test public void jellyfinAndSiloCredentialsAreFullyIsolated() {
        MemPrefs prefs = new MemPrefs();
        prefs.edit()
                .putString("platform_host_jellyfin", "http" + "://192.168.1.10:8096")
                .putString("platform_token_jellyfin", "jf-token-1")
                .putString("platform_uid_jellyfin", "jf-uid-1")
                .putString("platform_user_jellyfin", "alice")
                .putString("platform_host_silo", "http" + "://192.168.1.20:8096")
                .putString("platform_token_silo", "silo-token-2")
                .putString("platform_uid_silo", "silo-uid-2")
                .putString("platform_user_silo", "bob#main")
                .apply();

        assertTrue(PlatformConfig.isSignedIn(prefs, "jellyfin"));
        assertTrue(PlatformConfig.isSignedIn(prefs, "silo"));
        assertFalse(MediaClient.supportsServerSessions(prefs, "org.siloserver.silo"));
        assertTrue(MediaClient.supportsServerSessions(prefs, "org.jellyfin.androidtv"));

        MediaClient jf = MediaClient.forPlatformId(prefs, "jellyfin");
        MediaClient silo = MediaClient.forPlatformId(prefs, "silo");
        assertTrue(jf instanceof Jellyfin);
        assertFalse(jf instanceof Silo);
        assertTrue(silo instanceof Silo);
        assertEquals("http" + "://192.168.1.10:8096", ((Jellyfin) jf).base);
        assertEquals("http" + "://192.168.1.20:8096", ((Silo) silo).base);
        assertEquals("jf-token-1", ((Jellyfin) jf).token);
        assertEquals("silo-token-2", ((Silo) silo).token);

        // Signing out Silo must not affect Jellyfin
        PlatformConfig.signOut(prefs, "silo");
        assertFalse(PlatformConfig.isSignedIn(prefs, "silo"));
        assertTrue(PlatformConfig.isSignedIn(prefs, "jellyfin"));
        assertEquals("jf-token-1", PlatformConfig.token(prefs, "jellyfin"));
        assertEquals("alice", PlatformConfig.accountLabel(prefs, "jellyfin"));
    }

    @Test public void fallbackPort8096RulesRespectReverseProxyAndCustomPorts() {
        assertEquals("192.168.1.10:8096", Silo.fallbackPort8096Address("192.168.1.10"));
        assertEquals("http" + "://192.168.1.10:8096", Silo.fallbackPort8096Address("http" + "://192.168.1.10"));
        assertEquals("192.168.1.10:8096", Silo.fallbackPort8096Address("192.168.1.10:8090"));
        assertEquals("http" + "://192.168.1.10:8096", Silo.fallbackPort8096Address("http" + "://192.168.1.10:8090/"));
        assertEquals("https" + "://silo.local:8096", Silo.fallbackPort8096Address("https" + "://silo.local:8090"));

        // Never rewrite explicit :8096, custom ports, explicit HTTPS without port, or reverse proxy paths
        assertNull(Silo.fallbackPort8096Address("192.168.1.10:8096"));
        assertNull(Silo.fallbackPort8096Address("192.168.1.10:8443"));
        assertNull(Silo.fallbackPort8096Address("https" + "://silo.local"));
        assertNull(Silo.fallbackPort8096Address("http" + "://192.168.1.10/silo"));
        assertNull(Silo.fallbackPort8096Address("https" + "://silo.local/silo"));
        assertNull(Silo.fallbackPort8096Address(""));
        assertNull(Silo.fallbackPort8096Address(null));
    }

    @Test public void directLookupPicksClosestMediaSourceSkipsAudioAndNeverCallsSessions() throws Exception {
        AtomicInteger sessionsCalls = new AtomicInteger(0);
        try (MiniHttpServer srv = new MiniHttpServer((path, query) -> {
            if ("/Sessions".equals(path)) {
                sessionsCalls.incrementAndGet();
                return MiniResp.json(200, "[]");
            }
            if ("/Users/u1/Items/02c00106-e0f5-0d00-0000-000000000000".equals(path)) {
                String body = "{\"Id\":\"02c00106-e0f5-0d00-0000-000000000000\",\"Type\":\"Movie\",\"Name\":\"Test Movie\","
                        + "\"MediaSources\":["
                        + "{\"Id\":\"srcA\",\"RunTimeTicks\":70000000000},"
                        + "{\"Id\":\"srcB\",\"RunTimeTicks\":60000000000}"
                        + "]}";
                return MiniResp.json(200, body);
            }
            if ("/Users/u1/Items/02000000-0000-0000-0000-0000075bcd15".equals(path)) {
                String body = "{\"Id\":\"02000000-0000-0000-0000-0000075bcd15\",\"Type\":\"AudioBook\",\"Name\":\"My Book\"}";
                return MiniResp.json(200, body);
            }
            if ("/Users/u1/Items/Resume".equals(path) || "/Items".equals(path)) {
                return MiniResp.json(200, "{\"Items\":[]}");
            }
            return MiniResp.text(404, "Not Found");
        })) {
            Silo s = new Silo("dev1");
            s.base = srv.baseUrl();
            s.token = "tok";
            s.userId = "u1";

            // Session methods are strict no-ops
            assertNull(s.playing("Test Movie", 6000_000L, false));
            assertNull(s.sessionState("any"));
            assertNull(s.deviceSession("org.siloserver.silo", "TV", "TV"));
            assertNull(s.recent("Test Movie", 6000_000L));

            // Direct match picks srcB (6000s is closer to 6010s than 7000s)
            Emby.Playing p = s.findVideo("Test Movie", "movie-tmdb-228064", 6_010_000L);
            assertNotNull(p);
            assertFalse(p.music);
            assertEquals("02c00106-e0f5-0d00-0000-000000000000", p.itemId);
            assertEquals("srcB", p.sourceId);

            // Tie in MediaSource distance (6500s is equidistant from 7000s and 6000s) -> picks first (srcA)
            Emby.Playing tie = s.findVideo("Test Movie", "movie-tmdb-228064", 6_500_000L);
            assertNotNull(tie);
            assertEquals("srcA", tie.sourceId);

            // Duration mismatch > 10% (3000s vs 6000s/7000s) -> rejected and falls through to null
            Emby.Playing badDur = s.findVideo("Test Movie", "movie-tmdb-228064", 3_000_000L);
            assertNull(badDur);

            // AudioBook type -> skipped as music=true
            Emby.Playing audioBook = s.findVideo("My Book", "123456789", 1_000_000L);
            assertNotNull(audioBook);
            assertTrue(audioBook.music);

            // Audiobook mediaId prefix -> skipped without even calling server
            Emby.Playing prefixSkip = s.findVideo("My Book", "audiobook-999", 1_000_000L);
            assertNotNull(prefixSkip);
            assertTrue(prefixSkip.music);

            assertEquals("Silo must never call /Sessions", 0, sessionsCalls.get());
        }
    }

    @Test public void resumeAndSearchFallbackRequireExactNameUnder2sAndUniqueSearchMatch() throws Exception {
        AtomicInteger sessionsCalls = new AtomicInteger(0);
        try (MiniHttpServer srv = new MiniHttpServer((path, query) -> {
            if ("/Sessions".equals(path)) {
                sessionsCalls.incrementAndGet();
                return MiniResp.json(200, "[]");
            }
            if ("/Users/u1/Items/Resume".equals(path)) {
                String body = "{\"Items\":["
                        + "{\"Id\":\"res-1\",\"Type\":\"Episode\",\"Name\":\"Pilot\",\"RunTimeTicks\":27000000000,"
                        + "\"MediaSources\":[{\"Id\":\"rs1\",\"RunTimeTicks\":27000000000}]}"
                        + "]}";
                return MiniResp.json(200, body);
            }
            if ("/Items".equals(path)) {
                if (query != null && query.contains("Duplicate")) {
                    String body = "{\"Items\":["
                            + "{\"Id\":\"dup-1\",\"Type\":\"Episode\",\"Name\":\"Duplicate\",\"RunTimeTicks\":24000000000},"
                            + "{\"Id\":\"dup-2\",\"Type\":\"Episode\",\"Name\":\"Duplicate\",\"RunTimeTicks\":24000000000}"
                            + "]}";
                    return MiniResp.json(200, body);
                }
                if (query != null && query.contains("Unique")) {
                    String body = "{\"Items\":["
                            + "{\"Id\":\"uniq-1\",\"Type\":\"Movie\",\"Name\":\"Unique\",\"RunTimeTicks\":54000000000,"
                            + "\"MediaSources\":[{\"Id\":\"us1\",\"RunTimeTicks\":54000000000}]}"
                            + "]}";
                    return MiniResp.json(200, body);
                }
                return MiniResp.json(200, "{\"Items\":[]}");
            }
            return MiniResp.text(404, "Not Found");
        })) {
            Silo s = new Silo("dev1");
            s.base = srv.baseUrl();
            s.token = "tok";
            s.userId = "u1";

            // Resume match within 2s (2700s vs 2701.5s)
            Emby.Playing res = s.findVideo("Pilot", "", 2_701_500L);
            assertNotNull(res);
            assertEquals("res-1", res.itemId);
            assertEquals("rs1", res.sourceId);

            // Resume mismatch >= 2s (2700s vs 2705s) -> rejected
            assertNull(s.findVideo("Pilot", "", 2_705_000L));

            // Search with two identical matches -> rejected (null)
            assertNull(s.findVideo("Duplicate", "", 2_400_000L));

            // Search with unique exact name + <2s duration -> accepted
            Emby.Playing uniq = s.findVideo("Unique", "", 5_400_500L);
            assertNotNull(uniq);
            assertEquals("uniq-1", uniq.itemId);
            assertEquals("us1", uniq.sourceId);

            assertEquals(0, sessionsCalls.get());
        }
    }

    @Test public void subtitleDownloadRetriesOn503And429AndCancelsImmediately() throws Exception {
        AtomicInteger calls503 = new AtomicInteger(0);
        AtomicInteger calls429 = new AtomicInteger(0);
        try (MiniHttpServer srv = new MiniHttpServer((path, query) -> {
            if ("/Videos/item503/src1/Subtitles/2/Stream.srt".equals(path)) {
                int n = calls503.incrementAndGet();
                if (n <= 2) {
                    return MiniResp.text(503, "Extracting").withHeader("Retry-After", "3");
                }
                return MiniResp.text(200, "1\n00:00:01,000 --> 00:00:03,000\nHello Silo\n");
            }
            if ("/Videos/item429/src1/Subtitles/2/Stream.srt".equals(path)) {
                int n = calls429.incrementAndGet();
                if (n == 1) {
                    return MiniResp.text(429, "Too Many Requests").withHeader("Retry-After", "2");
                }
                return MiniResp.text(200, "1\n00:00:01,000 --> 00:00:03,000\nFrom 429\n");
            }
            if ("/Videos/itemCancel/src1/Subtitles/2/Stream.srt".equals(path)) {
                return MiniResp.text(503, "Extracting").withHeader("Retry-After", "60");
            }
            return MiniResp.text(404, "Not Found");
        })) {
            // 1. 503 retry succeeds with fake clock/sleeper
            Silo s = new Silo("dev1");
            s.base = srv.baseUrl();
            s.token = "tok";
            AtomicLong fakeNow = new AtomicLong(1_000_000L);
            AtomicLong sleptTotal = new AtomicLong(0L);
            s.clock = fakeNow::get;
            s.sleeper = (ms, cancel, lock) -> {
                sleptTotal.addAndGet(ms);
                fakeNow.addAndGet(ms);
            };

            Emby.Subtitle sub = new Emby.Subtitle();
            sub.sourceId = "src1";
            sub.index = 2;

            String srt503 = s.download("item503", sub);
            assertTrue(srt503.contains("Hello Silo"));
            assertEquals(3, calls503.get());
            assertEquals(6_000L, sleptTotal.get());

            // 2. 429 retry succeeds
            sleptTotal.set(0L);
            String srt429 = s.download("item429", sub);
            assertTrue(srt429.contains("From 429"));
            assertEquals(2, calls429.get());
            assertEquals(2_000L, sleptTotal.get());

            // 3. Real sleeper + cancel() interrupts 60s wait immediately
            Silo sCancel = new Silo("dev1");
            sCancel.base = srv.baseUrl();
            sCancel.token = "tok";
            sCancel.setCancelFlag(new AtomicBoolean(false));

            Thread canceller = new Thread(() -> {
                try { Thread.sleep(150); } catch (InterruptedException ignored) {}
                sCancel.cancel();
            });
            canceller.start();
            long t0 = System.currentTimeMillis();
            try {
                sCancel.download("itemCancel", sub);
                fail("Expected CancelledException");
            } catch (MkvSubtitles.CancelledException expected) {
                long elapsed = System.currentTimeMillis() - t0;
                assertTrue("Cancel should abort immediately, took " + elapsed + "ms", elapsed < 2000L);
            }
            canceller.join(2000);
        }
    }

    @Test public void twoShowsWithSameEpisodeTitleDoNotCollideInCacheOrVideoKey() throws Exception {
        String pkg = "org.siloserver.silo";
        String title = "Episode 1";
        String mediaIdShowA = "episode-tvdb-296762-1-1";
        String mediaIdShowB = "episode-tvdb-70695-1-1";

        String keyA = CaptionService.videoCacheKey(pkg, title, mediaIdShowA);
        String keyB = CaptionService.videoCacheKey(pkg, title, mediaIdShowB);
        assertNotEquals(keyA, keyB);
        assertTrue(keyA.contains(mediaIdShowA));
        assertTrue(keyB.contains(mediaIdShowB));

        // Info persistence preserves mediaId
        MemPrefs infoPrefs = new MemPrefs();
        Info info = new Info();
        info.title = title;
        info.mediaId = mediaIdShowA;
        info.itemId = Silo.mediaIdToItemId(mediaIdShowA);
        info.duration = 2_700_000L;
        info.save(infoPrefs);

        Info loaded = Info.read(infoPrefs);
        assertNotNull(loaded);
        assertEquals(mediaIdShowA, loaded.mediaId);
        assertTrue(CaptionService.isCachedInfoMatch(loaded, pkg, title, mediaIdShowA));
        assertFalse(CaptionService.isCachedInfoMatch(loaded, pkg, title, mediaIdShowB));
        assertFalse(CaptionService.isCachedInfoMatch(loaded, pkg, title, ""));
    }

    @Test public void all20LanguagesIncludeSiloStringsAndWelcomeOrder() throws Exception {
        File resDir = resolveResDir();

        File textDir = new File(resDir.getParentFile(), "assets/text");
        assertTrue("Expected assets/text dir", textDir.isDirectory());

        for (String dir : ALL_20_VALUES_DIRS) {
            File xml = new File(new File(resDir, dir), "strings.xml");
            assertTrue("Missing " + xml.getPath(), xml.isFile());
            Map<String, String> map = parseStrings(xml);
            String lang = "values".equals(dir) ? "en"
                    : "values-in".equals(dir) ? "id"
                    : "values-pt-rBR".equals(dir) ? "pt-BR"
                    : "values-zh-rCN".equals(dir) ? "zh-CN"
                    : "values-zh-rTW".equals(dir) ? "zh-TW"
                    : dir.substring("values-".length());
            File jsonFile = new File(textDir, lang + ".json");
            assertTrue("Missing " + jsonFile.getPath(), jsonFile.isFile());
            Map<String, String> longMap = LongText.parseJson(new String(
                    java.nio.file.Files.readAllBytes(jsonFile.toPath()), java.nio.charset.StandardCharsets.UTF_8));
            assertNotNull("Invalid JSON: " + jsonFile.getPath(), longMap);
            map.putAll(longMap);

            assertNotNull(dir + " missing plat_silo_addr_hint", map.get("plat_silo_addr_hint"));
            assertFalse(dir + " empty plat_silo_addr_hint", map.get("plat_silo_addr_hint").trim().isEmpty());
            assertNotNull(dir + " missing plat_silo_profile_hint", map.get("plat_silo_profile_hint"));
            assertFalse(dir + " empty plat_silo_profile_hint", map.get("plat_silo_profile_hint").trim().isEmpty());

            String intro = map.get("welcome_intro");
            String last = map.get("welcome_last_step");
            assertNotNull(dir + " missing welcome_intro", intro);
            assertNotNull(dir + " missing welcome_last_step", last);

            int pIntro = intro.indexOf("Plex");
            int sIntro = intro.indexOf("Silo");
            int stIntro = intro.indexOf("Stremio");
            assertTrue(dir + " welcome_intro must order Plex < Silo < Stremio",
                    pIntro >= 0 && sIntro > pIntro && stIntro > sIntro);

            int pLast = last.indexOf("Plex");
            int sLast = last.indexOf("Silo");
            int stLast = last.indexOf("Stremio");
            assertTrue(dir + " welcome_last_step must order Plex < Silo < Stremio",
                    pLast >= 0 && sLast > pLast && stLast > sLast);

            if ("values-zh-rTW".equals(dir)) {
                String addr = map.get("plat_silo_addr_hint");
                String prof = map.get("plat_silo_profile_hint");
                assertFalse("zh-TW must not use 您", addr.contains("您") || prof.contains("您"));
                assertFalse("zh-TW must not use App", addr.contains("App") || prof.contains("App"));
                assertTrue("zh-TW addr hint must mention 8096 and 8090",
                        addr.contains("8096") && addr.contains("8090"));
                assertTrue("zh-TW profile hint must mention #", prof.contains("#"));
            }
        }
    }

    private static Map<String, String> parseStrings(File xml) throws Exception {
        DocumentBuilderFactory dbf = DocumentBuilderFactory.newInstance();
        Document doc = dbf.newDocumentBuilder().parse(xml);
        NodeList nodes = doc.getElementsByTagName("string");
        Map<String, String> map = new HashMap<>();
        for (int i = 0; i < nodes.getLength(); i++) {
            Element el = (Element) nodes.item(i);
            map.put(el.getAttribute("name"), unescapeAndroidString(el.getTextContent()));
        }
        return map;
    }

    private static String unescapeAndroidString(String raw) {
        if (raw == null || raw.indexOf('\\') < 0) return raw;
        StringBuilder sb = new StringBuilder(raw.length());
        for (int i = 0; i < raw.length(); i++) {
            char c = raw.charAt(i);
            if (c == '\\' && i + 1 < raw.length()) {
                char next = raw.charAt(i + 1);
                if (next == 'n') { sb.append('\n'); i++; }
                else if (next == 't') { sb.append('\t'); i++; }
                else if (next == 'r') { sb.append('\r'); i++; }
                else if (next == '\'') { sb.append('\''); i++; }
                else if (next == '"') { sb.append('"'); i++; }
                else if (next == '\\') { sb.append('\\'); i++; }
                else if (next == '@') { sb.append('@'); i++; }
                else if (next == '?') { sb.append('?'); i++; }
                else if (next == 'u' && i + 5 < raw.length()) {
                    String hex = raw.substring(i + 2, i + 6);
                    boolean validHex = true;
                    for (int h = 0; h < 4; h++) {
                        if (Character.digit(hex.charAt(h), 16) < 0) {
                            validHex = false;
                            break;
                        }
                    }
                    if (validHex) {
                        sb.append((char) Integer.parseInt(hex, 16));
                        i += 5;
                    } else {
                        sb.append(c);
                    }
                } else {
                    sb.append(c);
                }
            } else {
                sb.append(c);
            }
        }
        return sb.toString();
    }

    private interface MiniHandler {
        MiniResp handle(String path, String query);
    }

    private static final class MiniResp {
        final int code;
        final String contentType;
        final String body;
        final Map<String, String> headers = new HashMap<>();

        private MiniResp(int code, String contentType, String body) {
            this.code = code;
            this.contentType = contentType;
            this.body = body == null ? "" : body;
        }

        static MiniResp json(int code, String body) {
            return new MiniResp(code, "application/json", body);
        }

        static MiniResp text(int code, String body) {
            return new MiniResp(code, "text/plain; charset=utf-8", body);
        }

        MiniResp withHeader(String k, String v) {
            headers.put(k, v);
            return this;
        }
    }

    private static final class MiniHttpServer implements AutoCloseable {
        private final ServerSocket server;

        MiniHttpServer(MiniHandler handler) throws IOException {
            server = new ServerSocket(0, 16, InetAddress.getLoopbackAddress());
            Thread t = new Thread(() -> {
                while (!server.isClosed()) {
                    try (Socket sock = server.accept()) {
                        InputStream in = sock.getInputStream();
                        StringBuilder head = new StringBuilder();
                        for (int c; head.indexOf("\r\n\r\n") < 0 && (c = in.read()) >= 0; ) {
                            head.append((char) c);
                        }
                        if (head.length() == 0) continue;
                        String firstLine = head.toString().split("\r\n")[0];
                        String[] parts = firstLine.split(" ");
                        String rawTarget = parts.length >= 2 ? parts[1] : "/";
                        int qIdx = rawTarget.indexOf('?');
                        String path = qIdx >= 0 ? rawTarget.substring(0, qIdx) : rawTarget;
                        String query = qIdx >= 0 ? rawTarget.substring(qIdx + 1) : null;

                        MiniResp resp = handler.handle(path, query);
                        byte[] payload = resp.body.getBytes(StandardCharsets.UTF_8);
                        StringBuilder sb = new StringBuilder();
                        sb.append("HTTP/1.1 ").append(resp.code).append(" OK\r\n");
                        sb.append("Content-Type: ").append(resp.contentType).append("\r\n");
                        sb.append("Content-Length: ").append(payload.length).append("\r\n");
                        for (Map.Entry<String, String> h : resp.headers.entrySet()) {
                            sb.append(h.getKey()).append(": ").append(h.getValue()).append("\r\n");
                        }
                        sb.append("Connection: close\r\n\r\n");
                        OutputStream out = sock.getOutputStream();
                        out.write(sb.toString().getBytes(StandardCharsets.UTF_8));
                        out.write(payload);
                        out.flush();
                    } catch (Exception ignored) {
                        if (server.isClosed()) return;
                    }
                }
            });
            t.setDaemon(true);
            t.start();
        }

        String baseUrl() {
            return "http" + "://127.0.0.1:" + server.getLocalPort();
        }

        @Override public void close() throws IOException {
            server.close();
        }
    }

    private static final class MemPrefs implements SharedPreferences {
        final Map<String, Object> map = new HashMap<>();

        @Override public Map<String, ?> getAll() { return new HashMap<>(map); }
        @Override public String getString(String k, String def) {
            Object v = map.get(k);
            return v instanceof String ? (String) v : def;
        }
        @SuppressWarnings("unchecked")
        @Override public Set<String> getStringSet(String k, Set<String> def) {
            Object v = map.get(k);
            return v instanceof Set ? (Set<String>) v : def;
        }
        @Override public int getInt(String k, int def) {
            Object v = map.get(k);
            return v instanceof Integer ? (Integer) v : def;
        }
        @Override public long getLong(String k, long def) {
            Object v = map.get(k);
            return v instanceof Long ? (Long) v : def;
        }
        @Override public float getFloat(String k, float def) {
            Object v = map.get(k);
            return v instanceof Float ? (Float) v : def;
        }
        @Override public boolean getBoolean(String k, boolean def) {
            Object v = map.get(k);
            return v instanceof Boolean ? (Boolean) v : def;
        }
        @Override public boolean contains(String k) { return map.containsKey(k); }
        @Override public Editor edit() { return new MemEditor(); }
        @Override public void registerOnSharedPreferenceChangeListener(OnSharedPreferenceChangeListener l) {}
        @Override public void unregisterOnSharedPreferenceChangeListener(OnSharedPreferenceChangeListener l) {}

        final class MemEditor implements Editor {
            final Map<String, Object> staged = new HashMap<>();
            final Set<String> removed = new HashSet<>();
            boolean clearAll = false;

            @Override public Editor putString(String k, String v) { staged.put(k, v); return this; }
            @Override public Editor putStringSet(String k, Set<String> v) { staged.put(k, v); return this; }
            @Override public Editor putInt(String k, int v) { staged.put(k, v); return this; }
            @Override public Editor putLong(String k, long v) { staged.put(k, v); return this; }
            @Override public Editor putFloat(String k, float v) { staged.put(k, v); return this; }
            @Override public Editor putBoolean(String k, boolean v) { staged.put(k, v); return this; }
            @Override public Editor remove(String k) { removed.add(k); return this; }
            @Override public Editor clear() { clearAll = true; return this; }
            @Override public boolean commit() { apply(); return true; }
            @Override public void apply() {
                if (clearAll) map.clear();
                for (String k : removed) map.remove(k);
                for (Map.Entry<String, Object> e : staged.entrySet()) {
                    if (e.getValue() == null) map.remove(e.getKey());
                    else map.put(e.getKey(), e.getValue());
                }
            }
        }
    }
}
