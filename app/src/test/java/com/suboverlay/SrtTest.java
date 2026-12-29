package com.suboverlay;

import static org.junit.Assert.assertEquals;

import java.util.List;
import org.junit.Test;

public class SrtTest {
    @Test public void readsTimesAndText() {
        List<Srt.Cue> c = Srt.parse("\uFEFF1\r\n00:00:01,500 --> 00:00:03,000\r\nこんにちは\r\n元気?\r\n\r\n2\r\n01:02:03.4 --> 01:02:05,000\r\nはい\r\n");
        assertEquals(2, c.size());
        assertEquals(1500, c.get(0).start);
        assertEquals("こんにちは\n元気?", c.get(0).text);
        assertEquals(3723400, c.get(1).start);
    }

    @Test public void dropsStylingAndEmptyLines() {
        List<Srt.Cue> c = Srt.parse("1\n00:00:01,000 --> 00:00:02,000\n{\\an8}<i>先生</i> 3 < 5\n\n2\n00:00:02,000 --> 00:00:03,000\n<b></b>\n");
        assertEquals(1, c.size());
        assertEquals("先生 3 < 5", c.get(0).text);
    }

    @Test public void notASubtitleGivesNothing() {
        assertEquals(0, Srt.parse("<html>Access denied</html>").size());
        assertEquals(0, Srt.parse("").size());
    }
}
