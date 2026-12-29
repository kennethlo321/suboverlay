package com.suboverlay;

import static org.junit.Assert.*;

import java.util.BitSet;
import java.util.List;
import org.junit.Test;

public class PlanTest {
    private static List<Srt.Cue> one(String s) { return List.of(new Srt.Cue(0, 1000, s), new Srt.Cue(2000, 3000, s)); }

    @Test public void startsAtTheScreenThenGoesOnThenBack() {
        BitSet done = new BitSet();
        assertArrayEquals(new int[] {400, 430}, Plan.next(done, 800, 400));
        done.set(400, 430);
        assertArrayEquals(new int[] {430, 550}, Plan.next(done, 800, 402));
        done.set(430, 800);
        assertArrayEquals(new int[] {0, 120}, Plan.next(done, 800, 500));
        done.set(0, 390);
        assertArrayEquals(new int[] {390, 400}, Plan.next(done, 800, 500));      // stops at what is done
        done.set(390, 400);
        assertNull(Plan.next(done, 800, 500));
    }

    @Test public void endsAndOddPositions() {
        assertArrayEquals(new int[] {790, 800}, Plan.next(new BitSet(), 800, 790));
        assertArrayEquals(new int[] {0, 5}, Plan.next(new BitSet(), 5, 99));
        assertNull(Plan.next(new BitSet(), 0, 0));
    }

    @Test public void everyLineIsAskedForOnce() {
        BitSet done = new BitSet();
        int asks = 0, lines = 0;
        for (int[] r; (r = Plan.next(done, 803, 300)) != null; asks++) { lines += r[1] - r[0]; done.set(r[0], r[1]); }
        assertEquals(803, lines);
        assertTrue("" + asks, asks <= 9);
    }

    @Test public void findsTheLineOnScreen() {
        assertEquals(0, Plan.current(one("a"), 500));
        assertEquals(1, Plan.current(one("a"), 1500));
        assertEquals(2, Plan.current(one("a"), 9000));
    }

    @Test public void knowsChinese() {
        assertTrue(Plan.chinese(one("你怎麼會在這裡？")));
        assertFalse(Plan.chinese(one("先生、代わりに試験を受けてください")));
        assertFalse(Plan.chinese(one("선생님")));
        assertFalse(Plan.chinese(one("Hello there")));
    }

    @Test public void missingLinesGoTogetherOnlyWhenNear() {
        java.util.List<int[]> r = Plan.runs(java.util.List.of(0, 1, 12, 119));
        assertEquals(2, r.size());
        assertArrayEquals(new int[] {0, 13}, r.get(0));
        assertArrayEquals(new int[] {119, 120}, r.get(1));
    }
}
