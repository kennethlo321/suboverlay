package com.suboverlay;

import static org.junit.Assert.*;

import java.io.InputStream;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;

/** Against a small pretend server. */
public class EmbyTest {
    private ServerSocket server;
    private final Map<String, String> pages = new HashMap<>();              // path up to "?" -> body, or "302 /elsewhere"
    private final List<String> requests = Collections.synchronizedList(new ArrayList<>());
    private Emby emby;

    @Before public void start() throws Exception {
        server = new ServerSocket(0, 10, InetAddress.getLoopbackAddress());
        Thread t = new Thread(() -> {
            while (true) try (Socket s = server.accept()) {
                InputStream in = s.getInputStream();
                StringBuilder head = new StringBuilder();
                for (int c; head.indexOf("\r\n\r\n") < 0 && (c = in.read()) >= 0; ) head.append((char) c);
                requests.add(head.toString());
                String page = pages.get(head.toString().split(" ")[1].split("\\?")[0]);
                byte[] b = page == null || page.startsWith("302 ") ? new byte[0] : page.getBytes("UTF-8");
                String status = page == null ? "404 No" : page.startsWith("302 ") ? "302 Found\r\nLocation: " + page.substring(4) : "200 OK";
                s.getOutputStream().write(("HTTP/1.1 " + status + "\r\nContent-Length: " + b.length + "\r\nConnection: close\r\n\r\n").getBytes("UTF-8"));
                s.getOutputStream().write(b);
            } catch (Exception closed) { if (server.isClosed()) return; }
        });
        t.setDaemon(true);
        t.start();
        emby = new Emby("test");
        emby.base = "http://127.0.0.1:" + server.getLocalPort();
        emby.token = "SECRET";
        emby.userId = "me";
    }

    @After public void stop() throws Exception { server.close(); }

    private static String session(String user, String id, String name, String series, long seconds, String type) {
        return "{\"UserId\":\"" + user + "\",\"NowPlayingItem\":{\"Id\":\"" + id + "\",\"Name\":\"" + name + "\",\"SeriesName\":\"" + series
                + "\",\"RunTimeTicks\":" + seconds * 10_000_000 + ",\"MediaType\":\"" + type + "\"},\"PlayState\":{\"MediaSourceId\":\"v-" + id + "\"}}";
    }

    @Test public void anotherEpisodeOnTheSameAccountIsNotTaken() throws Exception {
        String one = session("me", "1", "Episode 1", "Show", 3000, "Video"), ten = session("me", "10", "Episode 10", "Show", 3600, "Video");
        pages.put("/Sessions", "[" + one + "," + ten + "]");
        assertEquals("10", emby.playing("S1:E10 - Episode 10|Show", 3600_000, false).itemId);
        pages.put("/Sessions", "[" + one + "]");
        assertNull(emby.playing("S1:E10 - Episode 10|Show", 3600_000, true));
    }

    @Test public void theLengthDecidesBetweenTheSameNames() throws Exception {
        pages.put("/Sessions", "[" + session("me", "old", "Dune", "", 8200, "Video") + "," + session("me", "new", "Dune", "", 9300, "Video") + "]");
        assertEquals("new", emby.playing("Dune", 9301_000, false).itemId);
    }

    @Test public void theLastTryGoesByLengthButNeverTakesMusicOrSomeoneElse() throws Exception {
        String film = session("me", "f", "Other name", "", 5000, "Video");
        pages.put("/Sessions", "[" + film + "," + session("me", "m", "Song", "", 5000, "Audio") + "," + session("you", "y", "Film", "", 5000, "Video") + "]");
        assertNull(emby.playing("Film", 5000_000, false));
        assertEquals("f", emby.playing("Film", 5000_000, true).itemId);
    }

    @Test public void continueWatchingPicksTheRightEpisode() throws Exception {
        pages.put("/Users/me/Items/Resume", "{\"Items\":[{\"Id\":\"1\",\"Name\":\"Episode 1\",\"SeriesName\":\"Show\",\"RunTimeTicks\":30000000000},"
                + "{\"Id\":\"10\",\"Name\":\"Episode 10\",\"SeriesName\":\"Show\",\"RunTimeTicks\":36000000000}]}");
        assertEquals("10", emby.recent("S1:E10 - Episode 10|Show", 3600_000).itemId);
        assertNull(emby.recent("S1:E11 - Episode 11|Show", 3500_000));
    }

    @Test public void theVersionBeingPlayedIsRemembered() throws Exception {
        String stream = "\"MediaStreams\":[{\"Type\":\"Subtitle\",\"Index\":%d,\"Codec\":\"srt\",\"Language\":\"kor\"}]}";
        pages.put("/Users/me/Items/x", "{\"MediaSources\":[{\"Id\":\"A\"," + String.format(stream, 2) + ",{\"Id\":\"B\"," + String.format(stream, 5) + "]}");
        Emby.Playing p = new Emby.Playing();
        p.itemId = "x";
        p.sourceId = "B";
        Info i = emby.info(p);
        assertEquals("B", i.sourceId);
        assertEquals(5, i.tracks.get(0).index);
        p.sourceId = null;
        assertEquals("", emby.info(p).sourceId);
    }

    @Test public void theTokenStaysWithTheServer() throws Exception {
        pages.put("/Videos/x/A/Subtitles/2/Stream.srt", "302 /files/a.srt");
        pages.put("/files/a.srt", "hello");
        Emby.Subtitle t = new Emby.Subtitle();
        t.sourceId = "A";
        t.index = 2;
        assertEquals("hello", emby.download("x", t));
        assertTrue(requests.get(0).contains("SECRET"));
        assertFalse(requests.get(1).contains("SECRET"));
        assertFalse(requests.get(1).contains("X-Emby-Authorization"));
    }
}
