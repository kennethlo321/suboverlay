package com.suboverlay;

import static org.junit.Assert.*;

import java.util.List;
import org.junit.Test;

public class TimelineTest {
    private final List<Srt.Cue> cues = Srt.parse("1\n00:00:01,000 --> 00:00:03,000\nA\n\n2\n00:00:02,000 --> 00:00:04,000\nB\n\n3\n00:00:09,000 --> 00:00:10,000\nC\n");

    @Test public void linesComeGoAndOverlap() {
        assertEquals("", Timeline.at(cues, 999));
        assertEquals("A", Timeline.at(cues, 1000));
        assertEquals("A\nB", Timeline.at(cues, 2500));
        assertEquals("B", Timeline.at(cues, 3000));
        assertEquals("", Timeline.at(cues, 4000));
    }

    @Test public void nextChangeIsAlwaysLater() {
        assertEquals(1000, Timeline.next(cues, 0));
        assertEquals(2000, Timeline.next(cues, 1000));
        assertEquals(3000, Timeline.next(cues, 2000));
        assertEquals(9000, Timeline.next(cues, 4000));
        assertEquals(-1, Timeline.next(cues, 10000));
        assertEquals(-1, Timeline.next(List.of(), 0));
    }

    @Test public void twoSubtitlesComeAndGoTogether() {
        List<Srt.Cue> other = List.of(new Srt.Cue(1200, 2800, "a"), new Srt.Cue(5000, 6000, "b"), new Srt.Cue(8800, 9100, "c"));
        List<Srt.Cue> s = Timeline.snap(other, cues, 400);
        assertEquals(1000, s.get(0).start);
        assertEquals(3000, s.get(0).end);
        assertEquals(5000, s.get(1).start);         // nothing near: as it was
        assertEquals(6000, s.get(1).end);
        assertEquals(9000, s.get(2).start);
        assertEquals(9100, s.get(2).end);
        assertEquals(1200, Timeline.snap(other, List.of(), 400).get(0).start);
    }

    @Test public void aLineNotTranslatedYetTakesNoRoom() {
        assertEquals("A", Timeline.at(List.of(new Srt.Cue(0, 9, "A"), new Srt.Cue(0, 9, "")), 5));
        assertEquals("B", Timeline.at(List.of(new Srt.Cue(0, 9, ""), new Srt.Cue(0, 9, "B")), 5));
    }

    @Test public void titleHasToFitShowAndEpisode() {
        String shown = "S1:E9 - 第 9 集|代考风暴";
        assertEquals(2, Timeline.fit(shown, "第 9 集", "代考风暴"));
        assertEquals(0, Timeline.fit(shown, "第 8 集", "代考风暴"));
        assertEquals(0, Timeline.fit(shown, "第 9 集", "另一套"));
        assertEquals(2, Timeline.fit("電影", "電影", ""));
        assertEquals(0, Timeline.fit("電影", "", ""));
    }

    @Test public void partOfANameOnlyCountsWhenTheLengthFits() {
        String shown = "S1:E10 - Episode 10|Show";
        assertEquals(0, Timeline.fit(shown, 3600_000, "Episode 1", "Show", 3000_000));
        assertEquals(2, Timeline.fit(shown, 3600_000, "Episode 1", "Show", 3601_000));
        assertEquals(2, Timeline.fit(shown, 3600_000, "Episode 1", "Show", 0));         // not known: as before
        assertEquals(3, Timeline.fit(shown, 3600_000, "Episode 10", "Show", 3000_000));
        assertEquals(4, Timeline.fit(shown, 3600_000, "Episode 10", "Show", 3600_000));
        assertEquals(0, Timeline.fit("Dune: Part Two", 9960_000, "Dune", "", 9300_000));
    }
}
