package com.suboverlay;

import static org.junit.Assert.*;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;
import org.junit.Test;

public class SubtitleSyncTest {
    private static List<Srt.Cue> fixture(long seed, int count) {
        Random r = new Random(seed);
        long t = 65_000;
        List<Srt.Cue> out = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            long start = t + 300 + r.nextInt(3400);
            t = start + 700 + r.nextInt(2600);
            out.add(new Srt.Cue(start, t, "line " + i));
        }
        return out;
    }

    private interface Mapper { long map(long t); }

    private static List<Srt.Cue> mapped(List<Srt.Cue> cues, Mapper m) {
        List<Srt.Cue> out = new ArrayList<>(cues.size());
        for (Srt.Cue c : cues) out.add(new Srt.Cue(m.map(c.start), m.map(c.end), c.text));
        return out;
    }

    @Test public void constantOffsetsAlignAccurately() {
        List<Srt.Cue> target = fixture(42, 120);
        int[] offsets = {-60_000, -1943, 0, 4231, 60_000};
        for (int offset : offsets) {
            SubtitleSync.Result res = SubtitleSync.align(mapped(target, t -> t + offset), target);
            assertNotNull("offset=" + offset, res);
            assertEquals(1.0, res.scale, 1e-6);
            assertEquals(offset, res.offsetMs);
            assertEquals(1, res.segmentCount());
            assertTrue(res.confidence >= 0.95 && res.confidence <= 1.0);
            assertEquals(12345L + offset, res.mapMs(12345L));
        }
    }

    @Test public void framerateDriftAndLinearScaleAlign() {
        List<Srt.Cue> target = fixture(42, 120);
        double[] rates = {25.0 / 23.976, 24.0 / 25.0, 23.976 / 24.0, 1.0045};
        for (double rate : rates) {
            Mapper m = t -> Math.round(t * rate) - 1234;
            SubtitleSync.Result res = SubtitleSync.align(mapped(target, m), target);
            assertNotNull("rate=" + rate, res);
            assertEquals(1, res.segmentCount());
            for (Srt.Cue c : target) {
                assertTrue(Math.abs(res.mapMs(c.start) - m.map(c.start)) <= 80);
                assertTrue(Math.abs(res.mapMs(c.end) - m.map(c.end)) <= 80);
            }
        }
    }

    @Test public void midVideoCutSplitsIntoTwoSegments() {
        List<Srt.Cue> target = fixture(42, 120);
        long splitAt = target.get(57).start;
        Mapper m = t -> t + (t < splitAt ? -3200 : 6400);
        SubtitleSync.Result res = SubtitleSync.align(mapped(target, m), target);
        assertNotNull(res);
        assertEquals(2, res.segmentCount());
        for (Srt.Cue c : target) {
            assertEquals(m.map(c.start), res.mapMs(c.start));
            assertEquals(m.map(c.end), res.mapMs(c.end));
        }
    }

    @Test public void handlesSplitOmittedAndJitteredCues() {
        List<Srt.Cue> target = fixture(42, 120);
        List<Srt.Cue> ref = new ArrayList<>();
        for (int i = 0; i < target.size(); i++) {
            if (i % 9 == 0) continue;
            Srt.Cue c = target.get(i);
            long mid = (c.start + c.end) / 2;
            ref.add(new Srt.Cue(c.start + 2020 + (i % 80), mid + 1920, "a"));
            ref.add(new Srt.Cue(mid + 2090, c.end + 1950, "b"));
        }
        Collections.reverse(ref);
        SubtitleSync.Result res = SubtitleSync.align(ref, target);
        assertNotNull(res);
        long lastEnd = target.get(target.size() - 1).end;
        assertTrue(Math.abs(res.mapMs(lastEnd) - (lastEnd + 2000)) <= 170);
    }

    @Test public void rejectsUnrelatedAndRegularCadence() {
        List<Srt.Cue> target = fixture(42, 120);
        for (int seed = 0; seed < 6; seed++) {
            assertNull(SubtitleSync.align(fixture(seed, 120), target));
        }
        List<Srt.Cue> regular = new ArrayList<>();
        for (int i = 0; i < 100; i++) regular.add(new Srt.Cue(i * 3000L, i * 3000L + 1500L, "x"));
        assertNull(SubtitleSync.align(regular, regular));
        assertNull(SubtitleSync.align(Collections.emptyList(), target));
    }

    @Test public void applyReturnsAlignedCues() {
        List<Srt.Cue> target = fixture(42, 80);
        List<Srt.Cue> ref = mapped(target, t -> t + 2500);
        SubtitleSync.Result res = SubtitleSync.align(ref, target);
        assertNotNull(res);
        List<Srt.Cue> aligned = res.apply(target);
        assertEquals(target.size(), aligned.size());
        assertEquals(res.mapMs(target.get(0).start), aligned.get(0).start);
        assertTrue(Math.abs(aligned.get(0).start - (target.get(0).start + 2500)) <= 40);
        assertEquals(target.get(0).text, aligned.get(0).text);
    }
}
