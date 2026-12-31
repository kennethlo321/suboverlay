package com.suboverlay;

import java.util.ArrayList;
import java.util.BitSet;
import java.util.List;

/** What to translate next: from the line on screen onwards first, then whatever was left behind. */
final class Plan {
    static final int FIRST = 30, REST = 120;

    private Plan() {}

    /** {from, to} (to not included) of the next lines to send, or null when all are done. */
    static int[] next(BitSet done, int total, int current) {
        current = Math.max(0, Math.min(current, total));
        int from = done.nextClearBit(current);
        if (from >= total) from = done.nextClearBit(0);
        if (from >= total) return null;
        // Nothing yet for what is on screen: a short one, so it is back soon
        int most = from >= current && from <= current + 5 ? FIRST : REST;
        int end = done.nextSetBit(from);
        return new int[] {from, Math.min(Math.min(from + most, total), end < 0 ? total : end)};
    }

    /**
     * Translation order:
     * 1. Current position (30 lines) if not yet translated/in-flight.
     * 2. Next 120 lines after current position.
     * 3. Nearest 120 lines before current position.
     * 4. Remaining lines (forward to end, then remaining earlier lines).
     */
    static int[] nextOrdered(BitSet done, BitSet exclude, int total, int current) {
        return nextOrdered(done, exclude, total, current, REST);
    }

    static int[] nextOrdered(BitSet done, BitSet exclude, int total, int current, int maxBatch) {
        if (total <= 0) return null;
        int rest = Math.max(FIRST, maxBatch);
        current = Math.max(0, Math.min(current, total));
        BitSet busy = combineBusy(done, exclude);

        // 1. Immediate current position (30 lines)
        int immFrom = busy.nextClearBit(current);
        if (immFrom < total && immFrom <= current + 5) {
            int end = busy.nextSetBit(immFrom);
            return new int[] {immFrom, Math.min(Math.min(immFrom + FIRST, total), end < 0 ? total : end)};
        }

        // 2. Next batch after current position
        int afterLimit = Math.min(total, current + FIRST + rest);
        if (immFrom < afterLimit) {
            int end = busy.nextSetBit(immFrom);
            return new int[] {immFrom, Math.min(Math.min(immFrom + rest, total), end < 0 ? total : end)};
        }

        // 3. Nearest batch before current position
        if (current > 0) {
            int beforeFloor = Math.max(0, current - rest);
            int lastClear = previousClearBit(busy, current - 1, beforeFloor);
            if (lastClear >= beforeFloor) {
                int start = lastClear;
                while (start > beforeFloor && !busy.get(start - 1)) start--;
                return new int[] {start, lastClear + 1};
            }
        }

        // 4. Remaining lines forward from current, then from 0
        int from = busy.nextClearBit(current);
        if (from >= total) from = busy.nextClearBit(0);
        if (from >= total) return null;
        int end = busy.nextSetBit(from);
        return new int[] {from, Math.min(Math.min(from + rest, total), end < 0 ? total : end)};
    }

    /** Urgent 30-line range at current position, excluding done and optional in-flight bits. */
    static int[] urgentRange(BitSet done, BitSet exclude, int total, int current) {
        if (total <= 0) return null;
        current = Math.max(0, Math.min(current, total - 1));
        BitSet busy = combineBusy(done, exclude);
        int from = busy.nextClearBit(current);
        if (from >= total || from > current + 5) return null;
        int end = busy.nextSetBit(from);
        return new int[] {from, Math.min(Math.min(from + FIRST, total), end < 0 ? total : end)};
    }

    private static BitSet combineBusy(BitSet done, BitSet exclude) {
        BitSet busy = done == null ? new BitSet() : (BitSet) done.clone();
        if (exclude != null) busy.or(exclude);
        return busy;
    }

    private static int previousClearBit(BitSet bits, int fromIndex, int minIndex) {
        for (int i = fromIndex; i >= minIndex; i--) {
            if (!bits.get(i)) return i;
        }
        return -1;
    }

    /** The same lines as stretches {from, to}, with up to 10 lines in between taken along: that is cheaper than one more request. */
    static List<int[]> runs(List<Integer> lines) {
        List<int[]> out = new ArrayList<>();
        for (int i : lines) {
            int[] last = out.isEmpty() ? null : out.get(out.size() - 1);
            if (last != null && i - last[1] <= 10) last[1] = i + 1;
            else out.add(new int[] {i, i + 1});
        }
        return out;
    }

    /** The line on screen at ms, or the next one to come. */
    static int current(List<Srt.Cue> cues, long ms) {
        for (int i = 0; i < cues.size(); i++) if (cues.get(i).end > ms) return i;
        return cues.size();
    }

    /** Already Chinese: Han characters, and next to no kana or hangul. */
    static boolean chinese(List<Srt.Cue> cues) {
        int han = 0, other = 0;
        for (Srt.Cue c : cues) {
            for (int i = 0; i < c.text.length(); i++) {
                char ch = c.text.charAt(i);
                if (ch >= 0x4E00 && ch <= 0x9FFF) han++;
                else if ((ch >= 0x3040 && ch <= 0x30FF) || (ch >= 0xAC00 && ch <= 0xD7A3) || (ch < 0x250 && Character.isLetter(ch))) other++;
            }
        }
        return han > 0 && other < han / 5;
    }
}
