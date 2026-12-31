package com.suboverlay;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import android.content.SharedPreferences;
import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.SocketTimeoutException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import javax.xml.parsers.DocumentBuilderFactory;
import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.Test;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;

/**
 * Offline unit tests for Kodi TCP JSON-RPC (port 9090), HTTP fallback, JSON object framing,
 * time/speed conversion, ServerClock explicit speed, all 4 Player.GetItem cases, single-episode
 * IMDb rejection, privacy gating, Kodi-only active server-clock condition, same-title cache
 * differentiation, and 20-language string resources.
 */
public class KodiTest {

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

    @Test public void jsonFramingHandlesConcatenatedSplitNotificationsBracesUtf8SizeAndTimeout() throws Exception {
        // 1. Concatenated objects + interleaved notifications + braces & escapes inside strings
        String stuck = "{\"jsonrpc\":\"2.0\",\"method\":\"Player.OnPlay\",\"params\":{\"data\":{\"title\":\"a}b{c\"}}}"
                + "{\"jsonrpc\":\"2.0\",\"id\":1,\"result\":{\"title\":\"test \\\"quote\\\" } { \\\\ end\"}}"
                + "{\"jsonrpc\":\"2.0\",\"id\":2,\"result\":\"pong\"}";
        Kodi.JsonObjectReader reader = new Kodi.JsonObjectReader(
                new ByteArrayInputStream(stuck.getBytes(StandardCharsets.UTF_8)), 4096);
        JSONObject o1 = new JSONObject(reader.nextObject());
        assertEquals("Player.OnPlay", o1.getString("method"));
        JSONObject o2 = new JSONObject(reader.nextObject());
        assertEquals(1, o2.getInt("id"));
        assertEquals("test \"quote\" } { \\ end", o2.getJSONObject("result").getString("title"));
        JSONObject o3 = new JSONObject(reader.nextObject());
        assertEquals(2, o3.getInt("id"));
        assertEquals("pong", o3.getString("result"));
        assertNull(reader.nextObject());

        // 2. Multi-byte UTF-8 (Chinese) split across TCP packets + interleaved notifications over real loopback socket
        try (MockTcpKodi tcp = new MockTcpKodi((req, out) -> {
            int id = req.getInt("id");
            String notif = "{\"jsonrpc\":\"2.0\",\"method\":\"Player.OnAVStart\",\"params\":{\"msg\":\"通知}中\"}}";
            String wrongId = "{\"jsonrpc\":\"2.0\",\"id\":9999,\"result\":\"wrong\"}";
            String resp = "{\"jsonrpc\":\"2.0\",\"id\":" + id + ",\"result\":{\"label\":\"中文電影測試{片段}\"}}";
            byte[] all = (notif + wrongId + resp).getBytes(StandardCharsets.UTF_8);
            // Send 1 byte at a time so every multi-byte UTF-8 character is split across chunks
            for (int i = 0; i < all.length; i++) {
                out.write(all, i, 1);
                out.flush();
            }
        })) {
            Kodi k = new Kodi();
            k.tcpPort = tcp.port();
            JSONObject r = k.rpcTcp("JSONRPC.Ping", new JSONObject());
            assertEquals("中文電影測試{片段}", r.getJSONObject("result").getString("label"));
        }

        // 3. Response exceeding maxResponseBytes throws FILE_TOO_LARGE
        char[] xs = new char[200];
        Arrays.fill(xs, 'x');
        String big = "{\"jsonrpc\":\"2.0\",\"id\":1,\"result\":\"" + new String(xs) + "\"}";
        Kodi.JsonObjectReader limited = new Kodi.JsonObjectReader(
                new ByteArrayInputStream(big.getBytes(StandardCharsets.UTF_8)), 64);
        try {
            limited.nextObject();
            fail("Expected Emby.Failure FILE_TOO_LARGE");
        } catch (Emby.Failure f) {
            assertEquals(Emby.Failure.Reason.FILE_TOO_LARGE, f.reason);
        }

        // 4. Stalled Kodi socket throws SocketTimeoutException within readTimeoutMs
        try (MockTcpKodi silent = new MockTcpKodi((req, out) -> {
            // Send partial JSON and hang
            out.write("{\"jsonrpc\":\"2.0\",\"id\":".getBytes(StandardCharsets.UTF_8));
            out.flush();
            try { Thread.sleep(2000); } catch (InterruptedException ignored) {}
        })) {
            Kodi k = new Kodi();
            k.tcpPort = silent.port();
            k.readTimeoutMs = 250;
            long t0 = System.currentTimeMillis();
            try {
                k.rpcTcp("JSONRPC.Ping", new JSONObject());
                fail("Expected SocketTimeoutException");
            } catch (SocketTimeoutException expected) {
                long elapsed = System.currentTimeMillis() - t0;
                assertTrue("Timeout should fire promptly, took " + elapsed + "ms", elapsed < 1500L);
            }
        }
    }

    @Test public void kodiTimeToMsConvertsNormalZeroAndNegativeTimes() throws Exception {
        assertEquals(331_640L, Kodi.kodiTimeToMs(new JSONObject(
                "{\"hours\":0,\"minutes\":5,\"seconds\":31,\"milliseconds\":640}")));
        assertEquals(5_760_000L, Kodi.kodiTimeToMs(new JSONObject(
                "{\"hours\":1,\"minutes\":36,\"seconds\":0,\"milliseconds\":0}")));
        assertEquals(0L, Kodi.kodiTimeToMs(new JSONObject(
                "{\"hours\":0,\"minutes\":0,\"seconds\":0,\"milliseconds\":0}")));
        assertEquals(0L, Kodi.kodiTimeToMs(new JSONObject(
                "{\"hours\":0,\"minutes\":0,\"seconds\":-2,\"milliseconds\":-500}")));
        assertEquals(0L, Kodi.kodiTimeToMs(null));
    }

    @Test public void localHostPrefersTcp9090FallsBackToHttpAndMapsErrors() throws Exception {
        assertTrue(Kodi.isLocalHost(""));
        assertTrue(Kodi.isLocalHost(null));
        assertTrue(Kodi.isLocalHost("127.0.0.1"));
        assertTrue(Kodi.isLocalHost("127.0.0.1:8080"));
        assertTrue(Kodi.isLocalHost("http://127.0.0.1:8080/jsonrpc"));
        assertTrue(Kodi.isLocalHost("localhost"));
        assertTrue(Kodi.isLocalHost("LOCALHOST:8080"));
        assertFalse(Kodi.isLocalHost("192.168.1.50:8080"));
        assertFalse(Kodi.isLocalHost("kodi.local:8080"));

        // 1. Blank host + blank credentials connects over TCP 9090 directly
        AtomicInteger tcpHits = new AtomicInteger();
        try (MockTcpKodi tcp = new MockTcpKodi((req, out) -> {
            tcpHits.incrementAndGet();
            String method = req.getString("method");
            JSONObject resp = new JSONObject().put("jsonrpc", "2.0").put("id", req.getInt("id"));
            if ("JSONRPC.Ping".equals(method)) {
                resp.put("result", "pong");
            } else if ("Player.GetActivePlayers".equals(method)) {
                resp.put("result", new JSONArray("[{\"playerid\":1,\"type\":\"video\"}]"));
            } else if ("Player.GetProperties".equals(method)) {
                resp.put("result", new JSONObject("{\"speed\":1,\"time\":{\"hours\":0,\"minutes\":1,\"seconds\":0,\"milliseconds\":0},"
                        + "\"totaltime\":{\"hours\":1,\"minutes\":0,\"seconds\":0,\"milliseconds\":0}}"));
            }
            writeJson(out, resp);
        })) {
            Kodi k = new Kodi();
            k.tcpPort = tcp.port();
            assertEquals("Kodi", k.verify("", "", ""));
            assertEquals("127.0.0.1:" + tcp.port(), k.base);
            assertEquals(1, tcpHits.get());

            // Existing user who saved http://127.0.0.1:8080 automatically uses TCP 9090 first via rpc()
            MemPrefs prefs = new MemPrefs();
            prefs.edit()
                    .putString("platform_host_kodi", "http://127.0.0.1:8080")
                    .putString("platform_user_kodi", "kodi")
                    .putString("platform_token_kodi", "secret")
                    .apply();
            Kodi oldUser = Kodi.fromPrefs(prefs);
            oldUser.tcpPort = tcp.port();
            assertTrue(Kodi.isLocalHost(oldUser.base));
            int before = tcpHits.get();
            MediaClient.SessionState st = oldUser.sessionState("kodi_movie_1");
            assertTrue(st.active);
            assertEquals(60_000L, st.positionMs);
            assertTrue("Old 127.0.0.1:8080 user should route through TCP 9090", tcpHits.get() > before);
        }

        // 2. TCP 9090 unavailable -> falls back to HTTP successfully
        int closedPort = allocateClosedPort();
        AtomicInteger httpHits = new AtomicInteger();
        try (MockHttpKodi http = new MockHttpKodi((body, auth) -> {
            httpHits.incrementAndGet();
            JSONObject req = new JSONObject(body);
            return new HttpResp(200, new JSONObject().put("jsonrpc", "2.0").put("id", req.getInt("id")).put("result", "pong").toString());
        })) {
            Kodi k = new Kodi();
            k.tcpPort = closedPort;
            assertEquals("Kodi", k.verify("127.0.0.1:" + http.port(), "kodi", "pass"));
            assertEquals("http://127.0.0.1:" + http.port(), k.base);
            assertEquals(1, httpHits.get());
        }

        // 3. TCP 9090 unavailable + HTTP 401 -> BAD_CREDENTIALS
        try (MockHttpKodi http401 = new MockHttpKodi((body, auth) -> new HttpResp(401, "Unauthorized"))) {
            Kodi k = new Kodi();
            k.tcpPort = closedPort;
            try {
                k.verify("127.0.0.1:" + http401.port(), "kodi", "wrong");
                fail("Expected BAD_CREDENTIALS");
            } catch (Emby.Failure f) {
                assertEquals(Emby.Failure.Reason.BAD_CREDENTIALS, f.reason);
                assertEquals(401, f.code);
            }
        }

        // 4. Local host where both TCP 9090 and HTTP fail -> KODI_UNREACHABLE (not raw ConnectException)
        int closedHttpPort = allocateClosedPort();
        Kodi unreachable = new Kodi();
        unreachable.tcpPort = closedPort;
        try {
            unreachable.verify("127.0.0.1:" + closedHttpPort, "", "");
            fail("Expected KODI_UNREACHABLE");
        } catch (Emby.Failure f) {
            assertEquals(Emby.Failure.Reason.KODI_UNREACHABLE, f.reason);
        }
    }

    @Test public void fourGetItemTypesEpisodeImdbGuardAndPrivacyGate() throws Exception {
        // Shared Cinemeta mocks (zero external network calls)
        JSONArray coldCaseSeries = new JSONArray("["
                + "{\"imdb_id\":\"tt6459472\",\"name\":\"Cold Case Files\",\"releaseInfo\":\"2017–\"},"
                + "{\"imdb_id\":\"tt0426666\",\"name\":\"Cold Case Files\",\"releaseInfo\":\"1999–2006\"}"
                + "]");
        JSONArray matrixMovies = new JSONArray("[{\"imdb_id\":\"tt0133093\",\"name\":\"The Matrix\",\"releaseInfo\":\"1999\"}]");
        Map<String, JSONObject> metas = new HashMap<>();
        metas.put("tt6459472", new JSONObject("{\"meta\":{"
                + "\"id\":\"tt6459472\",\"type\":\"series\",\"name\":\"Cold Case Files\","
                + "\"releaseInfo\":\"2017–\",\"runtime\":\"43 min\","
                + "\"videos\":[{\"season\":1,\"episode\":1,\"name\":\"Little Girl Lost\",\"released\":\"2017-02-27T00:00:00.000Z\"}]"
                + "}}"));
        metas.put("tt0426666", new JSONObject("{\"meta\":{"
                + "\"id\":\"tt0426666\",\"type\":\"series\",\"name\":\"Cold Case Files\","
                + "\"releaseInfo\":\"1999–2006\",\"runtime\":\"45 min\","
                + "\"videos\":[{\"season\":1,\"episode\":1,\"name\":\"Hour 1 - Cold Case Files\",\"released\":\"1999-04-12T00:00:00.000Z\"}]"
                + "}}"));

        List<String> cinemetaQueries = new ArrayList<>();
        GenericMediaClient.CinemetaCatalogFn catFn = (type, q) -> {
            cinemetaQueries.add(type + ":" + q);
            if ("series".equals(type) && "Cold Case Files".equalsIgnoreCase(q)) return coldCaseSeries;
            if ("movie".equals(type) && "The Matrix".equalsIgnoreCase(q)) return matrixMovies;
            return new JSONArray();
        };
        GenericMediaClient.CinemetaMetaFn metaFn = (type, id) -> metas.get(id);

        AtomicReference<JSONObject> currentItem = new AtomicReference<>();
        AtomicReference<JSONObject> currentProps = new AtomicReference<>();
        AtomicReference<JSONObject> currentTvShow = new AtomicReference<>();

        try (MockTcpKodi tcp = new MockTcpKodi((req, out) -> {
            int id = req.getInt("id");
            String method = req.getString("method");
            JSONObject resp = new JSONObject().put("jsonrpc", "2.0").put("id", id);
            if ("Player.GetActivePlayers".equals(method)) {
                resp.put("result", new JSONArray("[{\"playerid\":1,\"type\":\"video\"}]"));
            } else if ("Player.GetProperties".equals(method)) {
                resp.put("result", currentProps.get());
            } else if ("Player.GetItem".equals(method)) {
                resp.put("result", new JSONObject().put("item", currentItem.get()));
            } else if ("VideoLibrary.GetTVShowDetails".equals(method)) {
                JSONObject tv = currentTvShow.get();
                if (tv != null) resp.put("result", new JSONObject().put("tvshowdetails", tv));
                else resp.put("error", new JSONObject().put("code", -32602).put("message", "Invalid params"));
            }
            writeJson(out, resp);
        })) {
            Kodi kodi = new Kodi(catFn, metaFn);
            kodi.base = "127.0.0.1:" + tcp.port();
            kodi.tcpPort = tcp.port();

            // Case 1: Library movie (uses title, year, IMDb directly without Cinemeta; totaltime wins over stale runtime)
            cinemetaQueries.clear();
            currentProps.set(new JSONObject("{\"speed\":1,\"time\":{\"hours\":0,\"minutes\":5,\"seconds\":31,\"milliseconds\":640},"
                    + "\"totaltime\":{\"hours\":1,\"minutes\":36,\"seconds\":0,\"milliseconds\":0}}"));
            currentItem.set(new JSONObject("{\"id\":1,\"imdbnumber\":\"tt0063350\",\"label\":\"Night of the Living Dead\","
                    + "\"runtime\":3000,\"title\":\"Night of the Living Dead\",\"type\":\"movie\","
                    + "\"uniqueid\":{\"imdb\":\"tt0063350\"},\"year\":1968}"));
            Emby.Playing pMovie = kodi.playing("", 0L, false);
            assertNotNull(pMovie);
            Info movieInfo = kodi.info(pMovie);
            assertEquals("Night of the Living Dead", movieInfo.name);
            assertEquals(1968, movieInfo.year);
            assertEquals("tt0063350", movieInfo.imdb);
            assertEquals(5_760_000L, movieInfo.duration); // totaltime (5760s) overrides runtime (3000s)
            assertTrue("Library movie with IMDb should not call Cinemeta", cinemetaQueries.isEmpty());

            // Case 2a: Library episode WITH single-episode tt IMDb on item -> MUST ignore item IMDb and use GetTVShowDetails show IMDb
            cinemetaQueries.clear();
            currentProps.set(new JSONObject("{\"speed\":1,\"time\":{\"hours\":0,\"minutes\":0,\"seconds\":0,\"milliseconds\":0},"
                    + "\"totaltime\":{\"hours\":0,\"minutes\":0,\"seconds\":0,\"milliseconds\":0}}"));
            currentItem.set(new JSONObject("{\"episode\":1,\"id\":1,\"tvshowid\":10,\"imdbnumber\":\"tt9999999\","
                    + "\"season\":1,\"showtitle\":\"Cold Case Files\",\"title\":\"Little Girl Lost\",\"type\":\"episode\","
                    + "\"runtime\":2580,\"uniqueid\":{\"imdb\":\"tt8888888\",\"tmdb\":\"1\"}}"));
            currentTvShow.set(new JSONObject("{\"title\":\"Cold Case Files\",\"year\":2017,"
                    + "\"imdbnumber\":\"tt6459472\",\"uniqueid\":{\"imdb\":\"tt6459472\"},\"premiered\":\"2017-02-27\"}"));
            Emby.Playing pEpLib = kodi.playing("", 0L, false);
            assertNotNull(pEpLib);
            Info epLibInfo = kodi.info(pEpLib);
            assertEquals("Cold Case Files", epLibInfo.seriesName);
            assertEquals(1, epLibInfo.season);
            assertEquals(1, epLibInfo.episode);
            assertEquals("Little Girl Lost", epLibInfo.name);
            assertEquals(2017, epLibInfo.year);
            assertEquals("tt6459472", epLibInfo.imdb);
            assertNotEquals("tt9999999", epLibInfo.imdb);
            assertNotEquals("tt8888888", epLibInfo.imdb);
            assertEquals(2_580_000L, epLibInfo.duration); // totaltime == 0 -> falls back to runtime
            assertTrue(cinemetaQueries.isEmpty());

            // Case 2b: Library episode where GetTVShowDetails has NO IMDb (only tmdb) and item has single-episode tt IMDb
            // -> MUST ignore item tt IMDb and resolve series IMDb via Task 1 Cinemeta disambiguation
            cinemetaQueries.clear();
            currentTvShow.set(new JSONObject("{\"title\":\"Cold Case Files\",\"year\":0,"
                    + "\"imdbnumber\":\"70829\",\"uniqueid\":{\"tmdb\":\"70829\"},\"premiered\":\"\"}"));
            Emby.Playing pEpCinemeta = kodi.playing("", 0L, false);
            assertNotNull(pEpCinemeta);
            Info epCinInfo = kodi.info(pEpCinemeta);
            assertEquals("tt6459472", epCinInfo.imdb); // matched 2017 via episode title "Little Girl Lost" & 43m runtime
            assertEquals(2017, epCinInfo.year);
            assertEquals(1, epCinInfo.season);
            assertEquals(1, epCinInfo.episode);
            assertFalse(cinemetaQueries.isEmpty());

            // Case 2c: Library episode with single-episode tt IMDb where neither GetTVShowDetails nor Cinemeta matches -> MUST return null (never reuse episode IMDb!)
            currentItem.set(new JSONObject("{\"episode\":1,\"id\":2,\"tvshowid\":11,\"imdbnumber\":\"tt7777777\","
                    + "\"season\":1,\"showtitle\":\"Unknown Private Show\",\"title\":\"Ep 1\",\"type\":\"episode\","
                    + "\"uniqueid\":{\"imdb\":\"tt7777777\"}}"));
            currentTvShow.set(new JSONObject("{\"title\":\"Unknown Private Show\",\"year\":2024,\"imdbnumber\":\"123\",\"uniqueid\":{\"tmdb\":\"123\"}}"));
            assertNull(kodi.playing("", 0L, false));
            assertTrue(kodi.wasPrivacyRejected());

            // Case 3: Non-library file (title is "", NOT missing!) -> parses filename only (no path), disambiguates via Cinemeta + runtime
            cinemetaQueries.clear();
            currentProps.set(new JSONObject("{\"speed\":1,\"time\":{\"hours\":0,\"minutes\":1,\"seconds\":0,\"milliseconds\":0},"
                    + "\"totaltime\":{\"hours\":0,\"minutes\":43,\"seconds\":0,\"milliseconds\":0}}"));
            currentItem.set(new JSONObject("{\"episode\":-1,\"season\":-1,\"file\":\"/sdcard/Movies/Cold.Case.Files.S01E01.mp4\","
                    + "\"imdbnumber\":\"\",\"label\":\"Cold.Case.Files.S01E01.mp4\",\"runtime\":2580,"
                    + "\"showtitle\":\"\",\"title\":\"\",\"type\":\"unknown\"}"));
            Emby.Playing pFile = kodi.playing("", 0L, false);
            assertNotNull(pFile);
            Info fileInfo = kodi.info(pFile);
            assertEquals("tt6459472", fileInfo.imdb);
            assertEquals("Cold Case Files", fileInfo.seriesName);
            assertEquals(1, fileInfo.season);
            assertEquals(1, fileInfo.episode);
            assertEquals(2_580_000L, fileInfo.duration);
            for (String q : cinemetaQueries) {
                assertFalse("Path must never be sent to Cinemeta: " + q, q.contains("/sdcard/"));
            }

            // Case 3b: Non-library personal video not in Cinemeta -> privacy rejected, returns null
            cinemetaQueries.clear();
            currentItem.set(new JSONObject("{\"episode\":-1,\"season\":-1,\"file\":\"/sdcard/DCIM/Family_Trip_2025.mp4\","
                    + "\"imdbnumber\":\"\",\"label\":\"Family_Trip_2025.mp4\",\"runtime\":600,"
                    + "\"showtitle\":\"\",\"title\":\"\",\"type\":\"unknown\"}"));
            assertNull(kodi.playing("", 0L, false));
            assertTrue(kodi.wasPrivacyRejected());

            // Case 4a: Add-on stream with structured showtitle/season/episode/title/year
            cinemetaQueries.clear();
            currentItem.set(new JSONObject("{\"type\":\"unknown\",\"showtitle\":\"Cold Case Files\",\"title\":\"Hour 1 - Cold Case Files\","
                    + "\"season\":1,\"episode\":1,\"year\":1999,\"label\":\"Cold Case Files 1x01\","
                    + "\"file\":\"plugin://plugin.video.demo/?action=play&id=42\"}"));
            currentProps.set(new JSONObject("{\"speed\":1,\"time\":{\"hours\":0,\"minutes\":0,\"seconds\":0,\"milliseconds\":0},"
                    + "\"totaltime\":{\"hours\":0,\"minutes\":45,\"seconds\":0,\"milliseconds\":0}}"));
            Emby.Playing pAddonEp = kodi.playing("", 0L, false);
            assertNotNull(pAddonEp);
            Info addonEpInfo = kodi.info(pAddonEp);
            assertEquals("tt0426666", addonEpInfo.imdb); // 1999 edition matched via episode title + year + 45m
            assertEquals(1999, addonEpInfo.year);
            assertEquals(1, addonEpInfo.season);
            assertEquals(1, addonEpInfo.episode);

            // Case 4b: Add-on stream with ONLY label + URL in file -> uses label, never sends URL
            cinemetaQueries.clear();
            currentItem.set(new JSONObject("{\"type\":\"unknown\",\"showtitle\":\"\",\"title\":\"\","
                    + "\"season\":-1,\"episode\":-1,\"label\":\"The Matrix (1999)\","
                    + "\"file\":\"https://cdn.example.invalid/secret/path/master.m3u8?token=abc\"}"));
            currentProps.set(new JSONObject("{\"speed\":1,\"time\":{\"hours\":0,\"minutes\":0,\"seconds\":0,\"milliseconds\":0},"
                    + "\"totaltime\":{\"hours\":0,\"minutes\":0,\"seconds\":0,\"milliseconds\":0}}"));
            Emby.Playing pAddonLabel = kodi.playing("", 0L, false);
            assertNotNull(pAddonLabel);
            Info addonLabelInfo = kodi.info(pAddonLabel);
            assertEquals("tt0133093", addonLabelInfo.imdb);
            assertEquals("The Matrix", addonLabelInfo.name);
            assertEquals(1999, addonLabelInfo.year);
            assertEquals(0L, addonLabelInfo.duration); // duration 0 = unknown
            for (String q : cinemetaQueries) {
                assertFalse("URL must never be sent to Cinemeta: " + q, q.contains("https://") || q.contains("token="));
            }
        }
    }

    @Test public void extractFilenameNeverLeaksPathsOrUrls() {
        assertEquals("Cold.Case.Files.S01E01.mp4", Kodi.extractFilename("/sdcard/Movies/Cold.Case.Files.S01E01.mp4"));
        assertEquals("The.Matrix.1999.mkv", Kodi.extractFilename("smb://192.168.1.10/Share/The.Matrix.1999.mkv"));
        assertEquals("Dune (2021).mkv", Kodi.extractFilename("https://cdn.example.invalid/v/Dune%20(2021).mkv?token=secret#frag"));
        assertEquals("Show.S01E02.mkv", Kodi.extractFilename("C:\\Users\\Videos\\Show.S01E02.mkv"));
        assertEquals("", Kodi.extractFilename("plugin://plugin.video.demo/?action=play&url=abc"));
        assertEquals("", Kodi.extractFilename("https://cdn.example.invalid/"));
    }

    @Test public void sessionStateAndServerClockSupportStartZeroNegativeTimePauseAnd15xSpeed() throws Exception {
        AtomicReference<JSONArray> activePlayers = new AtomicReference<>(new JSONArray("[{\"playerid\":1,\"type\":\"video\"}]"));
        AtomicReference<JSONObject> props = new AtomicReference<>(new JSONObject(
                "{\"speed\":1.5,\"time\":{\"hours\":0,\"minutes\":0,\"seconds\":-1,\"milliseconds\":0},"
                        + "\"totaltime\":{\"hours\":0,\"minutes\":0,\"seconds\":0,\"milliseconds\":0}}"));

        try (MockTcpKodi tcp = new MockTcpKodi((req, out) -> {
            int id = req.getInt("id");
            String method = req.getString("method");
            JSONObject resp = new JSONObject().put("jsonrpc", "2.0").put("id", id);
            if ("Player.GetActivePlayers".equals(method)) {
                resp.put("result", activePlayers.get());
            } else if ("Player.GetProperties".equals(method)) {
                resp.put("result", props.get());
            }
            writeJson(out, resp);
        })) {
            Kodi kodi = new Kodi();
            kodi.base = "127.0.0.1:" + tcp.port();
            kodi.tcpPort = tcp.port();

            // Start of playback: negative time & totaltime=0 -> still active, clamped to 0, speed=1.5
            MediaClient.SessionState s0 = kodi.sessionState("kodi_movie_1");
            assertTrue(s0.active);
            assertFalse(s0.paused);
            assertEquals(0L, s0.positionMs);
            assertEquals(0L, s0.durationMs);
            assertEquals(1.5f, s0.speed, 0.001f);

            ServerClock clock = new ServerClock();
            assertTrue(clock.onPoll(s0.positionMs, s0.paused, s0.speed, 1000L));
            assertEquals(1.5f, clock.speed(), 0.001f);
            assertEquals(3000L, clock.positionMs(3000L)); // 2000ms * 1.5x = 3000ms

            // Pause (speed == 0) -> position freezes
            props.set(new JSONObject("{\"speed\":0,\"time\":{\"hours\":0,\"minutes\":0,\"seconds\":3,\"milliseconds\":200},"
                    + "\"totaltime\":{\"hours\":1,\"minutes\":0,\"seconds\":0,\"milliseconds\":0}}"));
            MediaClient.SessionState sPaused = kodi.sessionState("kodi_movie_1");
            assertTrue(sPaused.active);
            assertTrue(sPaused.paused);
            assertEquals(3_200L, sPaused.positionMs);
            clock.onPoll(sPaused.positionMs, sPaused.paused, sPaused.speed, 3200L);
            assertEquals(3_200L, clock.positionMs(50_000L));

            // Stop playback (empty active players) -> active == false
            activePlayers.set(new JSONArray("[]"));
            MediaClient.SessionState sStopped = kodi.sessionState("kodi_movie_1");
            assertFalse(sStopped.active);
        }
    }

    @Test public void activeServerClockConditionAppliesOnlyToKodiWithZeroDuration() {
        // Official Kodi & Maven's Kodi with duration <= 0 -> true
        assertTrue(CaptionService.shouldUseServerClockWhenActive("org.xbmc.kodi", 0L));
        assertTrue(CaptionService.shouldUseServerClockWhenActive("org.xbmc.kodi", -1L));
        assertTrue(CaptionService.shouldUseServerClockWhenActive("net.kodinerds.maven.kodi", 0L));
        assertTrue(CaptionService.shouldUseServerClockWhenActive("net.kodinerds.maven.kodi21.arm64-v8a", 0L));

        // Kodi with positive duration -> false
        assertFalse(CaptionService.shouldUseServerClockWhenActive("org.xbmc.kodi", 5_760_000L));
        assertFalse(CaptionService.shouldUseServerClockWhenActive("net.kodinerds.maven.kodi21.arm64-v8a", 2_580_000L));

        // All other players -> ALWAYS false even when duration == 0
        assertFalse(CaptionService.shouldUseServerClockWhenActive("tv.emby.embyatv", 0L));
        assertFalse(CaptionService.shouldUseServerClockWhenActive("com.mb.android", 0L));
        assertFalse(CaptionService.shouldUseServerClockWhenActive("org.jellyfin.androidtv", 0L));
        assertFalse(CaptionService.shouldUseServerClockWhenActive("com.plexapp.android", 0L));
        assertFalse(CaptionService.shouldUseServerClockWhenActive("org.siloserver.silo", 0L));
        assertFalse(CaptionService.shouldUseServerClockWhenActive("com.stremio.one", 0L));
        assertFalse(CaptionService.shouldUseServerClockWhenActive("org.videolan.vlc", 0L));
        assertFalse(CaptionService.shouldUseServerClockWhenActive(null, 0L));
    }

    @Test public void kodiCachedInfoCheckRequiresMatchingItemIdAndDurationForSameTitle() {
        Info cached = new Info();
        cached.title = "Night of the Living Dead|Night of the Living Dead|||";
        cached.itemId = "kodi_movie_111";
        cached.duration = 5_760_000L;
        cached.imdb = "tt0063350";

        // Title-only isCachedInfoMatch returns false for Kodi (both official and Maven) so live itemId+duration are checked
        assertFalse(CaptionService.isCachedInfoMatch(cached, "org.xbmc.kodi", cached.title, ""));
        assertFalse(CaptionService.isCachedInfoMatch(cached, "net.kodinerds.maven.kodi21.arm64-v8a", cached.title, ""));
        // Other players unchanged
        assertTrue(CaptionService.isCachedInfoMatch(cached, "tv.emby.embyatv", cached.title, ""));
        assertTrue(CaptionService.isCachedInfoMatch(cached, "org.jellyfin.androidtv", cached.title, ""));

        // Live Kodi check: same itemId + same duration -> match; different itemId or different duration -> mismatch
        assertTrue(CaptionService.isKodiCachedInfoMatch(cached, "kodi_movie_111", 5_760_000L));
        assertTrue(CaptionService.isKodiCachedInfoMatch(cached, "kodi_movie_111", 5_761_000L));
        assertFalse(CaptionService.isKodiCachedInfoMatch(cached, "kodi_movie_222", 5_760_000L));
        assertFalse(CaptionService.isKodiCachedInfoMatch(cached, "kodi_movie_111", 6_600_000L));
        assertFalse(CaptionService.isKodiCachedInfoMatch(cached, "kodi_movie_111", 0L));
        assertFalse(CaptionService.isKodiCachedInfoMatch(null, "kodi_movie_111", 5_760_000L));
    }

    private static MemPrefs prefsWithAiConfigured() {
        MemPrefs prefs = new MemPrefs();
        prefs.edit()
                .putString("ai_provider", "gemini")
                .putString("ai_key_gemini", "test-fake-key")
                .apply();
        return prefs;
    }

    @Test public void kodiNonLibraryForeignFileResolvesViaWikidataWithoutCallingAi() throws Exception {
        GenericMediaClient.resetSharedTitleResolveStateForTest();
        try {
            JSONArray lionKingCatalog = new JSONArray("["
                    + "{\"imdb_id\":\"tt6105098\",\"name\":\"The Lion King\",\"releaseInfo\":\"2019\"},"
                    + "{\"imdb_id\":\"tt0110357\",\"name\":\"The Lion King\",\"releaseInfo\":\"1994\"}"
                    + "]");
            Map<String, JSONObject> metas = new HashMap<>();
            metas.put("tt6105098", new JSONObject("{\"meta\":{\"id\":\"tt6105098\",\"type\":\"movie\",\"name\":\"The Lion King\",\"year\":\"2019\",\"runtime\":\"118 min\"}}"));
            metas.put("tt0110357", new JSONObject("{\"meta\":{\"id\":\"tt0110357\",\"type\":\"movie\",\"name\":\"The Lion King\",\"year\":\"1994\",\"runtime\":\"89 min\"}}"));

            AtomicInteger wdCalls = new AtomicInteger();
            AtomicInteger aiCalls = new AtomicInteger();
            GenericMediaClient.CinemetaCatalogFn catFn = (type, q) ->
                    ("movie".equals(type) && "Le Roi Lion".equalsIgnoreCase(q)) ? lionKingCatalog : new JSONArray();
            GenericMediaClient.CinemetaMetaFn metaFn = (type, id) -> metas.get(id);
            GenericMediaClient.WikidataFn wdFn = ids -> {
                wdCalls.incrementAndGet();
                Map<String, Set<String>> out = new HashMap<>();
                for (String id : ids) {
                    if ("tt0110357".equals(id) || "tt6105098".equals(id)) {
                        out.put(id, new HashSet<>(Arrays.asList("Le Roi Lion", "The Lion King")));
                    }
                }
                return out;
            };
            GenericMediaClient.AiTitleFn aiFn = (raw, p, dur) -> {
                aiCalls.incrementAndGet();
                return new GenericMediaClient.AiTitleResult("The Lion King", 1994);
            };

            JSONObject item = new JSONObject("{\"episode\":-1,\"season\":-1,"
                    + "\"file\":\"/sdcard/Movies/Le Roi Lion (1994).mp4\","
                    + "\"imdbnumber\":\"\",\"label\":\"Le Roi Lion (1994).mp4\","
                    + "\"runtime\":5340,\"showtitle\":\"\",\"title\":\"\",\"type\":\"unknown\"}");
            JSONObject props = new JSONObject("{\"speed\":1,"
                    + "\"time\":{\"hours\":0,\"minutes\":1,\"seconds\":0,\"milliseconds\":0},"
                    + "\"totaltime\":{\"hours\":1,\"minutes\":29,\"seconds\":0,\"milliseconds\":0}}");

            try (MockTcpKodi tcp = new MockTcpKodi((req, out) -> {
                JSONObject resp = new JSONObject().put("jsonrpc", "2.0").put("id", req.getInt("id"));
                String m = req.getString("method");
                if ("Player.GetActivePlayers".equals(m)) resp.put("result", new JSONArray("[{\"playerid\":1,\"type\":\"video\"}]"));
                else if ("Player.GetProperties".equals(m)) resp.put("result", props);
                else if ("Player.GetItem".equals(m)) resp.put("result", new JSONObject().put("item", item));
                writeJson(out, resp);
            })) {
                Kodi kodi = new Kodi(prefsWithAiConfigured(), catFn, metaFn, wdFn, aiFn);
                kodi.base = "127.0.0.1:" + tcp.port();
                kodi.tcpPort = tcp.port();

                Emby.Playing p = kodi.playing("", 0L, false);
                assertNotNull(p);
                Info info = kodi.info(p);
                assertEquals("tt0110357", info.imdb);
                assertEquals(1994, info.year);
                assertEquals("The Lion King", info.name);
                assertTrue("Wikidata should be queried", wdCalls.get() >= 1);
                assertEquals("AI must not be called when Wikidata succeeds or file has extension", 0, aiCalls.get());
            }
        } finally {
            GenericMediaClient.resetSharedTitleResolveStateForTest();
        }
    }

    @Test public void kodiLibraryMovieResolvesViaAiAndLibraryEpisodeResolvesViaWikidata() throws Exception {
        GenericMediaClient.resetSharedTitleResolveStateForTest();
        try {
            JSONArray lionKingCatalog = new JSONArray("["
                    + "{\"imdb_id\":\"tt6105098\",\"name\":\"The Lion King\",\"releaseInfo\":\"2019\"},"
                    + "{\"imdb_id\":\"tt0110357\",\"name\":\"The Lion King\",\"releaseInfo\":\"1994\"}"
                    + "]");
            JSONArray squidGameCatalog = new JSONArray("["
                    + "{\"imdb_id\":\"tt10919420\",\"name\":\"Squid Game\",\"releaseInfo\":\"2021–\"}"
                    + "]");
            Map<String, JSONObject> metas = new HashMap<>();
            metas.put("tt6105098", new JSONObject("{\"meta\":{\"id\":\"tt6105098\",\"type\":\"movie\",\"name\":\"The Lion King\",\"year\":\"2019\",\"runtime\":\"118 min\"}}"));
            metas.put("tt0110357", new JSONObject("{\"meta\":{\"id\":\"tt0110357\",\"type\":\"movie\",\"name\":\"The Lion King\",\"year\":\"1994\",\"runtime\":\"89 min\"}}"));
            metas.put("tt10919420", new JSONObject("{\"meta\":{\"id\":\"tt10919420\",\"type\":\"series\",\"name\":\"Squid Game\",\"releaseInfo\":\"2021–\",\"runtime\":\"55 min\","
                    + "\"videos\":[{\"season\":1,\"episode\":1,\"name\":\"Red Light, Green Light\",\"released\":\"2021-09-17T00:00:00.000Z\"}]}}"));

            AtomicInteger wdCalls = new AtomicInteger();
            AtomicInteger aiCalls = new AtomicInteger();
            GenericMediaClient.CinemetaCatalogFn catFn = (type, q) -> {
                if ("movie".equals(type) && "The Lion King".equalsIgnoreCase(q)) return lionKingCatalog;
                if ("series".equals(type) && "魷魚遊戲".equals(q)) return squidGameCatalog;
                return new JSONArray();
            };
            GenericMediaClient.CinemetaMetaFn metaFn = (type, id) -> metas.get(id);
            GenericMediaClient.WikidataFn wdFn = ids -> {
                wdCalls.incrementAndGet();
                Map<String, Set<String>> out = new HashMap<>();
                if (ids.contains("tt10919420")) {
                    out.put("tt10919420", new HashSet<>(Arrays.asList("魷魚遊戲", "오징어 게임", "Squid Game")));
                }
                return out;
            };
            GenericMediaClient.AiTitleFn aiFn = (raw, p, dur) -> {
                aiCalls.incrementAndGet();
                if ("เดอะ ไลอ้อน คิง".equals(raw)) {
                    return new GenericMediaClient.AiTitleResult("The Lion King", 1994);
                }
                return null;
            };

            AtomicReference<JSONObject> currentItem = new AtomicReference<>();
            AtomicReference<JSONObject> currentProps = new AtomicReference<>();
            AtomicReference<JSONObject> currentTvShow = new AtomicReference<>();

            try (MockTcpKodi tcp = new MockTcpKodi((req, out) -> {
                JSONObject resp = new JSONObject().put("jsonrpc", "2.0").put("id", req.getInt("id"));
                String m = req.getString("method");
                if ("Player.GetActivePlayers".equals(m)) resp.put("result", new JSONArray("[{\"playerid\":1,\"type\":\"video\"}]"));
                else if ("Player.GetProperties".equals(m)) resp.put("result", currentProps.get());
                else if ("Player.GetItem".equals(m)) resp.put("result", new JSONObject().put("item", currentItem.get()));
                else if ("VideoLibrary.GetTVShowDetails".equals(m)) {
                    resp.put("result", new JSONObject().put("tvshowdetails", currentTvShow.get()));
                }
                writeJson(out, resp);
            })) {
                Kodi kodi = new Kodi(prefsWithAiConfigured(), catFn, metaFn, wdFn, aiFn);
                kodi.base = "127.0.0.1:" + tcp.port();
                kodi.tcpPort = tcp.port();

                // 1. Library movie "เดอะ ไลอ้อน คิง" (88 min, file path has .mp4 extension) -> resolved via AI
                currentProps.set(new JSONObject("{\"speed\":1,"
                        + "\"time\":{\"hours\":0,\"minutes\":0,\"seconds\":30,\"milliseconds\":0},"
                        + "\"totaltime\":{\"hours\":1,\"minutes\":28,\"seconds\":0,\"milliseconds\":0}}"));
                currentItem.set(new JSONObject("{\"id\":42,\"type\":\"movie\","
                        + "\"title\":\"เดอะ ไลอ้อน คิง\",\"label\":\"เดอะ ไลอ้อน คิง\","
                        + "\"file\":\"/mnt/nas/Movies/The.Lion.King.1994.mp4\","
                        + "\"runtime\":5280,\"uniqueid\":{\"tmdb\":\"8587\"}}"));
                Emby.Playing pMovie = kodi.playing("", 0L, false);
                assertNotNull(pMovie);
                Info movieInfo = kodi.info(pMovie);
                assertEquals("tt0110357", movieInfo.imdb);
                assertEquals(1994, movieInfo.year);
                assertEquals(1, aiCalls.get());

                // 2. Library episode "魷魚遊戲" S1E1 (file path has .mkv extension) -> resolved via Wikidata without AI
                aiCalls.set(0);
                wdCalls.set(0);
                currentProps.set(new JSONObject("{\"speed\":1,"
                        + "\"time\":{\"hours\":0,\"minutes\":2,\"seconds\":0,\"milliseconds\":0},"
                        + "\"totaltime\":{\"hours\":1,\"minutes\":0,\"seconds\":0,\"milliseconds\":0}}"));
                currentItem.set(new JSONObject("{\"id\":101,\"tvshowid\":20,\"type\":\"episode\","
                        + "\"showtitle\":\"魷魚遊戲\",\"title\":\"一二三，木頭人\","
                        + "\"season\":1,\"episode\":1,\"runtime\":3600,"
                        + "\"file\":\"/mnt/nas/TV/Squid.Game.S01E01.mkv\","
                        + "\"uniqueid\":{\"tmdb\":\"93405\"}}"));
                currentTvShow.set(new JSONObject("{\"title\":\"魷魚遊戲\",\"year\":2021,"
                        + "\"imdbnumber\":\"\",\"uniqueid\":{\"tmdb\":\"93405\"}}"));
                Emby.Playing pEp = kodi.playing("", 0L, false);
                assertNotNull(pEp);
                Info epInfo = kodi.info(pEp);
                assertEquals("tt10919420", epInfo.imdb);
                assertEquals("Squid Game", epInfo.seriesName);
                assertEquals(1, epInfo.season);
                assertEquals(1, epInfo.episode);
                assertEquals(1, wdCalls.get());
                assertEquals(0, aiCalls.get());
            }
        } finally {
            GenericMediaClient.resetSharedTitleResolveStateForTest();
        }
    }

    @Test public void kodiPrivacyGateBlocksAiForFilenamesCameraNamesAndNoPrefs() throws Exception {
        GenericMediaClient.resetSharedTitleResolveStateForTest();
        try {
            AtomicInteger aiCalls = new AtomicInteger();
            GenericMediaClient.CinemetaCatalogFn emptyCat = (type, q) -> new JSONArray();
            GenericMediaClient.CinemetaMetaFn emptyMeta = (type, id) -> null;
            GenericMediaClient.WikidataFn emptyWd = ids -> Collections.emptyMap();
            GenericMediaClient.AiTitleFn aiFn = (raw, p, dur) -> {
                aiCalls.incrementAndGet();
                return new GenericMediaClient.AiTitleResult("The Lion King", 1994);
            };

            AtomicReference<JSONObject> currentItem = new AtomicReference<>();
            JSONObject props90m = new JSONObject("{\"speed\":1,"
                    + "\"time\":{\"hours\":0,\"minutes\":0,\"seconds\":0,\"milliseconds\":0},"
                    + "\"totaltime\":{\"hours\":1,\"minutes\":30,\"seconds\":0,\"milliseconds\":0}}");

            try (MockTcpKodi tcp = new MockTcpKodi((req, out) -> {
                JSONObject resp = new JSONObject().put("jsonrpc", "2.0").put("id", req.getInt("id"));
                String m = req.getString("method");
                if ("Player.GetActivePlayers".equals(m)) resp.put("result", new JSONArray("[{\"playerid\":1,\"type\":\"video\"}]"));
                else if ("Player.GetProperties".equals(m)) resp.put("result", props90m);
                else if ("Player.GetItem".equals(m)) resp.put("result", new JSONObject().put("item", currentItem.get()));
                writeJson(out, resp);
            })) {
                Kodi kodiWithPrefs = new Kodi(prefsWithAiConfigured(), emptyCat, emptyMeta, emptyWd, aiFn);
                kodiWithPrefs.base = "127.0.0.1:" + tcp.port();
                kodiWithPrefs.tcpPort = tcp.port();

                // 1. Non-library file with extension in file & label -> NEVER calls AI
                currentItem.set(new JSONObject("{\"type\":\"unknown\",\"season\":-1,\"episode\":-1,"
                        + "\"file\":\"/sdcard/Movies/Mystery Foreign Film.mp4\","
                        + "\"label\":\"Mystery Foreign Film.mp4\",\"title\":\"\",\"showtitle\":\"\",\"runtime\":5400}"));
                assertNull(kodiWithPrefs.playing("", 0L, false));
                assertTrue(kodiWithPrefs.wasPrivacyRejected());
                assertEquals(0, aiCalls.get());

                // 2. Non-library file where label stripped extension, ONLY file has extension -> NEVER calls AI
                currentItem.set(new JSONObject("{\"type\":\"unknown\",\"season\":-1,\"episode\":-1,"
                        + "\"file\":\"/sdcard/Movies/Another Foreign Film.mkv\","
                        + "\"label\":\"Another Foreign Film\",\"title\":\"\",\"showtitle\":\"\",\"runtime\":5400}"));
                assertNull(kodiWithPrefs.playing("", 0L, false));
                assertEquals(0, aiCalls.get());

                // 3. Non-library camera name (no extension) -> NEVER calls AI
                currentItem.set(new JSONObject("{\"type\":\"unknown\",\"season\":-1,\"episode\":-1,"
                        + "\"file\":\"\",\"label\":\"IMG_20250410_183000\",\"title\":\"\",\"showtitle\":\"\",\"runtime\":5400}"));
                assertNull(kodiWithPrefs.playing("", 0L, false));
                assertEquals(0, aiCalls.get());

                // 4. Non-library DCIM / date path -> NEVER calls AI
                currentItem.set(new JSONObject("{\"type\":\"unknown\",\"season\":-1,\"episode\":-1,"
                        + "\"file\":\"/sdcard/DCIM/2025-04-10_Trip\",\"label\":\"Family Trip\",\"title\":\"\",\"showtitle\":\"\",\"runtime\":5400}"));
                assertNull(kodiWithPrefs.playing("", 0L, false));
                assertEquals(0, aiCalls.get());

                // 5. Library movie (id > 0) whose title ITSELF is a filename or camera name -> NEVER calls AI
                currentItem.set(new JSONObject("{\"id\":77,\"type\":\"movie\","
                        + "\"title\":\"HomeVideo.mp4\",\"label\":\"HomeVideo.mp4\","
                        + "\"file\":\"/mnt/nas/HomeVideo.mp4\",\"runtime\":5400}"));
                assertNull(kodiWithPrefs.playing("", 0L, false));
                assertEquals(0, aiCalls.get());

                currentItem.set(new JSONObject("{\"id\":78,\"type\":\"movie\","
                        + "\"title\":\"VID_20250410\",\"label\":\"VID_20250410\","
                        + "\"file\":\"/mnt/nas/clip.mkv\",\"runtime\":5400}"));
                assertNull(kodiWithPrefs.playing("", 0L, false));
                assertEquals(0, aiCalls.get());

                // 6. No prefs (null prefs, e.g. PlatformsPage login new Kodi()) -> NEVER calls AI even for library movie
                assertNull(new Kodi().prefs);
                assertNotNull(Kodi.fromPrefs(prefsWithAiConfigured()).prefs);
                assertNull(new Stremio().prefs);
                assertNotNull(Stremio.fromPrefs(prefsWithAiConfigured()).prefs);

                Kodi kodiNoPrefs = new Kodi(null, emptyCat, emptyMeta, emptyWd, aiFn);
                kodiNoPrefs.base = "127.0.0.1:" + tcp.port();
                kodiNoPrefs.tcpPort = tcp.port();
                currentItem.set(new JSONObject("{\"id\":79,\"type\":\"movie\","
                        + "\"title\":\"เดอะ ไลอ้อน คิง\",\"label\":\"เดอะ ไลอ้อน คิง\","
                        + "\"file\":\"/mnt/nas/LionKing.mp4\",\"runtime\":5400}"));
                assertNull(kodiNoPrefs.playing("", 0L, false));
                assertEquals("Must not call AI when prefs is null", 0, aiCalls.get());
            }

            // 7. local_ itemId (matchedLocalFile == true) never calls AI even with configured prefs
            Info localInfo = new Info();
            localInfo.itemId = "local_abc123";
            localInfo.title = "เดอะ ไลอ้อน คิง|เดอะ ไลอ้อน คิง|||";
            localInfo.duration = 88L * 60_000L;
            GenericMediaClient.ParsedTitle localParsed = GenericMediaClient.parseTitle(localInfo.title);
            assertNull(GenericMediaClient.resolveCinemeta(
                    prefsWithAiConfigured(), emptyCat, emptyMeta, emptyWd, aiFn,
                    localParsed, localInfo.duration, true, null));
            assertEquals("Must not call AI for local_ matched file", 0, aiCalls.get());
        } finally {
            GenericMediaClient.resetSharedTitleResolveStateForTest();
        }
    }

    @Test public void kodiFivePollsCallAiAtMostOnceAndOriginalTitleCallsAiOnlyOnce() throws Exception {
        GenericMediaClient.resetSharedTitleResolveStateForTest();
        try {
            JSONArray lionKingCatalog = new JSONArray(
                    "[{\"imdb_id\":\"tt0110357\",\"name\":\"The Lion King\",\"releaseInfo\":\"1994\"}]");
            JSONObject lionKingMeta = new JSONObject(
                    "{\"meta\":{\"id\":\"tt0110357\",\"type\":\"movie\",\"name\":\"The Lion King\",\"year\":\"1994\",\"runtime\":\"89 min\"}}");

            List<String> catQueries = Collections.synchronizedList(new ArrayList<>());
            AtomicInteger catCalls = new AtomicInteger();
            AtomicInteger aiCalls = new AtomicInteger();
            AtomicReference<GenericMediaClient.AiTitleResult> aiAnswer = new AtomicReference<>();

            GenericMediaClient.CinemetaCatalogFn catFn = (type, q) -> {
                catCalls.incrementAndGet();
                catQueries.add(type + ":" + q);
                if ("movie".equals(type) && "The Lion King".equalsIgnoreCase(q)) return lionKingCatalog;
                return new JSONArray();
            };
            GenericMediaClient.CinemetaMetaFn metaFn = (type, id) -> "tt0110357".equals(id) ? lionKingMeta : null;
            GenericMediaClient.WikidataFn emptyWd = ids -> Collections.emptyMap();
            GenericMediaClient.AiTitleFn aiFn = (raw, p, dur) -> {
                aiCalls.incrementAndGet();
                return aiAnswer.get();
            };

            AtomicReference<JSONObject> currentItem = new AtomicReference<>();
            JSONObject props88m = new JSONObject("{\"speed\":1,"
                    + "\"time\":{\"hours\":0,\"minutes\":0,\"seconds\":10,\"milliseconds\":0},"
                    + "\"totaltime\":{\"hours\":1,\"minutes\":28,\"seconds\":0,\"milliseconds\":0}}");

            try (MockTcpKodi tcp = new MockTcpKodi((req, out) -> {
                JSONObject resp = new JSONObject().put("jsonrpc", "2.0").put("id", req.getInt("id"));
                String m = req.getString("method");
                if ("Player.GetActivePlayers".equals(m)) resp.put("result", new JSONArray("[{\"playerid\":1,\"type\":\"video\"}]"));
                else if ("Player.GetProperties".equals(m)) resp.put("result", props88m);
                else if ("Player.GetItem".equals(m)) resp.put("result", new JSONObject().put("item", currentItem.get()));
                writeJson(out, resp);
            })) {
                MemPrefs prefs = prefsWithAiConfigured();

                // 1. Same unmatched movie polled 5 times on same Kodi instance -> AI called once, Cinemeta not re-queried on polls 2..5
                aiAnswer.set(null);
                aiCalls.set(0);
                catCalls.set(0);
                currentItem.set(new JSONObject("{\"id\":201,\"type\":\"movie\","
                        + "\"title\":\"不存在的電影\",\"label\":\"不存在的電影\","
                        + "\"file\":\"/mnt/nas/Unknown.mp4\",\"runtime\":5280}"));
                Kodi sameKodi = new Kodi(prefs, catFn, metaFn, emptyWd, aiFn);
                sameKodi.base = "127.0.0.1:" + tcp.port();
                sameKodi.tcpPort = tcp.port();
                int firstCatCalls = 0;
                for (int i = 0; i < 5; i++) {
                    assertNull(sameKodi.playing("", 0L, false));
                    assertTrue(sameKodi.wasPrivacyRejected());
                    if (i == 0) firstCatCalls = catCalls.get();
                }
                assertEquals("AI must be called at most once across 5 polls (miss)", 1, aiCalls.get());
                assertEquals("Definitive miss must not re-query Cinemeta on repeated polls", firstCatCalls, catCalls.get());

                // 2. Same movie queried 5 times across fresh Kodi instances -> shared AI session cache keeps AI calls at 1
                aiAnswer.set(new GenericMediaClient.AiTitleResult("The Lion King", 1994));
                aiCalls.set(0);
                currentItem.set(new JSONObject("{\"id\":202,\"type\":\"movie\","
                        + "\"title\":\"เดอะ ไลอ้อน คิง\",\"label\":\"เดอะ ไลอ้อน คิง\","
                        + "\"file\":\"/mnt/nas/LionKing.mp4\",\"runtime\":5280}"));
                for (int i = 0; i < 5; i++) {
                    Kodi freshKodi = new Kodi(prefs, catFn, metaFn, emptyWd, aiFn);
                    freshKodi.base = "127.0.0.1:" + tcp.port();
                    freshKodi.tcpPort = tcp.port();
                    Emby.Playing p = freshKodi.playing("", 0L, false);
                    assertNotNull(p);
                    assertEquals("tt0110357", freshKodi.info(p).imdb);
                }
                assertEquals("AI must be called at most once across 5 queries (hit)", 1, aiCalls.get());

                // 3. Movie with both title AND different originaltitle missing -> tries both in Cinemeta, calls AI ONLY ONCE
                aiAnswer.set(null);
                aiCalls.set(0);
                catQueries.clear();
                currentItem.set(new JSONObject("{\"id\":203,\"type\":\"movie\","
                        + "\"title\":\"中文片名甲\",\"originaltitle\":\"Original Title Beta\","
                        + "\"label\":\"中文片名甲\",\"file\":\"/mnt/nas/Beta.mp4\",\"runtime\":5280}"));
                Kodi origMissKodi = new Kodi(prefs, catFn, metaFn, emptyWd, aiFn);
                origMissKodi.base = "127.0.0.1:" + tcp.port();
                origMissKodi.tcpPort = tcp.port();
                assertNull(origMissKodi.playing("", 0L, false));
                assertTrue(origMissKodi.wasPrivacyRejected());
                assertTrue("Should search localized title first", catQueries.contains("movie:中文片名甲"));
                assertTrue("Should search originaltitle before AI", catQueries.contains("movie:Original Title Beta"));
                assertEquals("Must call AI only once when both title and originaltitle miss", 1, aiCalls.get());

                // 4. Movie where title misses Cinemeta but originaltitle matches Cinemeta -> 0 AI calls
                aiCalls.set(0);
                currentItem.set(new JSONObject("{\"id\":204,\"type\":\"movie\","
                        + "\"title\":\"เดอะ ไลอ้อน คิง\",\"originaltitle\":\"The Lion King\","
                        + "\"label\":\"เดอะ ไลอ้อน คิง\",\"file\":\"/mnt/nas/LionKing.mp4\",\"runtime\":5280}"));
                Kodi origHitKodi = new Kodi(prefs, catFn, metaFn, emptyWd, aiFn);
                origHitKodi.base = "127.0.0.1:" + tcp.port();
                origHitKodi.tcpPort = tcp.port();
                Emby.Playing pOrig = origHitKodi.playing("", 0L, false);
                assertNotNull(pOrig);
                assertEquals("tt0110357", origHitKodi.info(pOrig).imdb);
                assertEquals("Must not call AI when originaltitle matches Cinemeta/Wikidata", 0, aiCalls.get());
            }
        } finally {
            GenericMediaClient.resetSharedTitleResolveStateForTest();
        }
    }

    @Test public void kodiDoesNotPermanentlyCacheWikidataTimeoutOr429AsNotFound() throws Exception {
        GenericMediaClient.resetSharedTitleResolveStateForTest();
        try {
            JSONArray lionKingCatalog = new JSONArray(
                    "[{\"imdb_id\":\"tt0110357\",\"name\":\"The Lion King\",\"releaseInfo\":\"1994\"}]");
            JSONObject lionKingMeta = new JSONObject(
                    "{\"meta\":{\"id\":\"tt0110357\",\"type\":\"movie\",\"name\":\"The Lion King\",\"year\":\"1994\",\"runtime\":\"89 min\"}}");

            GenericMediaClient.CinemetaCatalogFn catFn = (type, q) ->
                    ("movie".equals(type) && "Le Roi Lion".equalsIgnoreCase(q)) ? lionKingCatalog : new JSONArray();
            GenericMediaClient.CinemetaMetaFn metaFn = (type, id) -> "tt0110357".equals(id) ? lionKingMeta : null;

            // File without year and mismatched duration (60 min vs 89 min) so Wikidata error fallback does not auto-adopt
            JSONObject item = new JSONObject("{\"episode\":-1,\"season\":-1,"
                    + "\"file\":\"/sdcard/Movies/Le Roi Lion.mp4\","
                    + "\"imdbnumber\":\"\",\"label\":\"Le Roi Lion.mp4\","
                    + "\"runtime\":3600,\"showtitle\":\"\",\"title\":\"\",\"type\":\"unknown\"}");
            JSONObject props60m = new JSONObject("{\"speed\":1,"
                    + "\"time\":{\"hours\":0,\"minutes\":0,\"seconds\":0,\"milliseconds\":0},"
                    + "\"totaltime\":{\"hours\":1,\"minutes\":0,\"seconds\":0,\"milliseconds\":0}}");

            try (MockTcpKodi tcp = new MockTcpKodi((req, out) -> {
                JSONObject resp = new JSONObject().put("jsonrpc", "2.0").put("id", req.getInt("id"));
                String m = req.getString("method");
                if ("Player.GetActivePlayers".equals(m)) resp.put("result", new JSONArray("[{\"playerid\":1,\"type\":\"video\"}]"));
                else if ("Player.GetProperties".equals(m)) resp.put("result", props60m);
                else if ("Player.GetItem".equals(m)) resp.put("result", new JSONObject().put("item", item));
                writeJson(out, resp);
            })) {
                // 1. Wikidata timeout on first poll -> NOT permanently remembered; succeeds when Wikidata recovers
                AtomicBoolean failWithTimeout = new AtomicBoolean(true);
                GenericMediaClient.WikidataFn flakyTimeoutWd = ids -> {
                    if (failWithTimeout.get()) {
                        try { Thread.sleep(300L); } catch (InterruptedException ie) { Thread.currentThread().interrupt(); }
                    }
                    return Collections.singletonMap("tt0110357", new HashSet<>(Arrays.asList("Le Roi Lion", "The Lion King")));
                };
                Kodi timeoutKodi = new Kodi(null, catFn, metaFn, flakyTimeoutWd, null,
                        new GenericMediaClient.WikidataCooldown(), 80L);
                timeoutKodi.base = "127.0.0.1:" + tcp.port();
                timeoutKodi.tcpPort = tcp.port();

                assertNull(timeoutKodi.playing("", 0L, false));
                assertFalse("Wikidata timeout must not set permanent privacy rejection", timeoutKodi.wasPrivacyRejected());

                failWithTimeout.set(false);
                Emby.Playing recovered = timeoutKodi.playing("", 0L, false);
                assertNotNull("Kodi must retry after Wikidata timeout instead of permanently remembering miss", recovered);
                assertEquals("tt0110357", timeoutKodi.info(recovered).imdb);

                // 2. Wikidata 429 on first poll -> NOT permanently remembered; succeeds after cooldown expires
                long[] fakeNow = { 1_000_000L };
                GenericMediaClient.WikidataCooldown cooldown = new GenericMediaClient.WikidataCooldown(() -> fakeNow[0]);
                AtomicBoolean failWith429 = new AtomicBoolean(true);
                AtomicInteger wdCalls = new AtomicInteger();
                GenericMediaClient.WikidataFn flaky429Wd = ids -> {
                    wdCalls.incrementAndGet();
                    if (failWith429.get()) throw new GenericMediaClient.WikidataRateLimitException();
                    return Collections.singletonMap("tt0110357", new HashSet<>(Arrays.asList("Le Roi Lion", "The Lion King")));
                };
                Kodi rateLimitedKodi = new Kodi(null, catFn, metaFn, flaky429Wd, null, cooldown, 5_000L);
                rateLimitedKodi.base = "127.0.0.1:" + tcp.port();
                rateLimitedKodi.tcpPort = tcp.port();

                assertNull(rateLimitedKodi.playing("", 0L, false));
                assertFalse("Wikidata 429 must not set permanent privacy rejection", rateLimitedKodi.wasPrivacyRejected());
                assertEquals(1, wdCalls.get());

                // During 10-min cooldown: Wikidata is skipped (0 extra calls) and still not permanently cached
                failWith429.set(false);
                assertNull(rateLimitedKodi.playing("", 0L, false));
                assertEquals("Cooldown must suppress Wikidata calls", 1, wdCalls.get());

                // After 10-min cooldown expires: Kodi succeeds via Wikidata
                fakeNow[0] += GenericMediaClient.WIKIDATA_429_COOLDOWN_MS + 1L;
                Emby.Playing afterCooldown = rateLimitedKodi.playing("", 0L, false);
                assertNotNull("Kodi must succeed once Wikidata 429 cooldown expires", afterCooldown);
                assertEquals("tt0110357", rateLimitedKodi.info(afterCooldown).imdb);
                assertEquals(2, wdCalls.get());
            }
        } finally {
            GenericMediaClient.resetSharedTitleResolveStateForTest();
        }
    }

    @Test public void all20LanguagesIncludeKodiLocalUnreachableMessage() throws Exception {
        File resDir = resolveResDir();
        for (String dir : ALL_20_VALUES_DIRS) {
            File xml = new File(new File(resDir, dir), "strings.xml");
            assertTrue("Missing " + xml.getPath(), xml.isFile());
            Map<String, String> map = parseStrings(xml);
            String msg = map.get("err_kodi_local_unreachable");
            assertNotNull(dir + " missing err_kodi_local_unreachable", msg);
            assertFalse(dir + " empty err_kodi_local_unreachable", msg.trim().isEmpty());
            assertTrue(dir + " must mention Kodi", msg.contains("Kodi"));
            assertFalse(dir + " must not contain App", msg.contains("App"));
            if ("values-zh-rTW".equals(dir)) {
                assertFalse("zh-TW must not use 您", msg.contains("您"));
            }
        }
    }

    private static int allocateClosedPort() throws IOException {
        try (ServerSocket s = new ServerSocket(0, 1, InetAddress.getLoopbackAddress())) {
            return s.getLocalPort();
        }
    }

    private static void writeJson(OutputStream out, JSONObject obj) throws IOException {
        out.write(obj.toString().getBytes(StandardCharsets.UTF_8));
        out.flush();
    }

    private static Map<String, String> parseStrings(File xml) throws Exception {
        DocumentBuilderFactory dbf = DocumentBuilderFactory.newInstance();
        Document doc = dbf.newDocumentBuilder().parse(xml);
        NodeList nodes = doc.getElementsByTagName("string");
        Map<String, String> map = new HashMap<>();
        for (int i = 0; i < nodes.getLength(); i++) {
            Element el = (Element) nodes.item(i);
            map.put(el.getAttribute("name"), el.getTextContent());
        }
        return map;
    }

    private interface TcpHandler {
        void handle(JSONObject req, OutputStream out) throws Exception;
    }

    private static final class MockTcpKodi implements AutoCloseable {
        private final ServerSocket server;

        MockTcpKodi(TcpHandler handler) throws IOException {
            server = new ServerSocket(0, 16, InetAddress.getLoopbackAddress());
            Thread t = new Thread(() -> {
                while (!server.isClosed()) {
                    try (Socket s = server.accept()) {
                        s.setSoTimeout(3000);
                        Kodi.JsonObjectReader reader = new Kodi.JsonObjectReader(s.getInputStream(), 1024 * 1024);
                        String raw = reader.nextObject();
                        if (raw != null) {
                            handler.handle(new JSONObject(raw), s.getOutputStream());
                        }
                    } catch (Exception ignored) {
                        if (server.isClosed()) return;
                    }
                }
            }, "mock-kodi-tcp");
            t.setDaemon(true);
            t.start();
        }

        int port() { return server.getLocalPort(); }

        @Override public void close() throws IOException { server.close(); }
    }

    private static final class HttpResp {
        final int code;
        final String body;
        HttpResp(int code, String body) {
            this.code = code;
            this.body = body == null ? "" : body;
        }
    }

    private interface HttpHandler {
        HttpResp handle(String body, String authHeader) throws Exception;
    }

    private static final class MockHttpKodi implements AutoCloseable {
        private final ServerSocket server;

        MockHttpKodi(HttpHandler handler) throws IOException {
            server = new ServerSocket(0, 16, InetAddress.getLoopbackAddress());
            Thread t = new Thread(() -> {
                while (!server.isClosed()) {
                    try (Socket s = server.accept()) {
                        s.setSoTimeout(3000);
                        InputStream in = s.getInputStream();
                        StringBuilder head = new StringBuilder();
                        for (int c; head.indexOf("\r\n\r\n") < 0 && (c = in.read()) >= 0; ) {
                            head.append((char) c);
                        }
                        if (head.length() == 0) continue;
                        int contentLen = 0;
                        String auth = null;
                        for (String line : head.toString().split("\r\n")) {
                            String lower = line.toLowerCase(java.util.Locale.ROOT);
                            if (lower.startsWith("content-length:")) {
                                contentLen = Integer.parseInt(line.substring("content-length:".length()).trim());
                            } else if (lower.startsWith("authorization:")) {
                                auth = line.substring("authorization:".length()).trim();
                            }
                        }
                        byte[] reqBody = new byte[contentLen];
                        int read = 0;
                        while (read < contentLen) {
                            int n = in.read(reqBody, read, contentLen - read);
                            if (n < 0) break;
                            read += n;
                        }
                        HttpResp resp = handler.handle(new String(reqBody, StandardCharsets.UTF_8), auth);
                        byte[] payload = resp.body.getBytes(StandardCharsets.UTF_8);
                        String hdr = "HTTP/1.1 " + resp.code + " OK\r\n"
                                + "Content-Type: application/json\r\n"
                                + "Content-Length: " + payload.length + "\r\n"
                                + "Connection: close\r\n\r\n";
                        OutputStream out = s.getOutputStream();
                        out.write(hdr.getBytes(StandardCharsets.UTF_8));
                        out.write(payload);
                        out.flush();
                    } catch (Exception ignored) {
                        if (server.isClosed()) return;
                    }
                }
            }, "mock-kodi-http");
            t.setDaemon(true);
            t.start();
        }

        int port() { return server.getLocalPort(); }

        @Override public void close() throws IOException { server.close(); }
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
