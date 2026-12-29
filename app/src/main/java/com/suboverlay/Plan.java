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
