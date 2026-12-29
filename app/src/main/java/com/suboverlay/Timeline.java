package com.suboverlay;

import java.util.ArrayList;
import java.util.List;
import java.util.TreeSet;

/** Which lines are up at a given moment, and when that next changes. */
final class Timeline {
    private Timeline() {}

    static String at(List<Srt.Cue> cues, long ms) {
        StringBuilder s = new StringBuilder();
        for (Srt.Cue c : cues) {
            if (ms < c.start || ms >= c.end || c.text.isEmpty()) continue;       // empty: not translated yet
            if (s.length() > 0) s.append('\n');
            s.append(c.text);
        }
        return s.toString();
    }

    /** The next moment after ms when a line comes or goes; -1 after the last one. */
    static long next(List<Srt.Cue> cues, long ms) {
        long n = Long.MAX_VALUE;
        for (Srt.Cue c : cues) {
            if (c.start > ms) n = Math.min(n, c.start);
            if (c.end > ms) n = Math.min(n, c.end);
        }
        return n == Long.MAX_VALUE ? -1 : n;
    }

    /**
     * Two subtitles made apart differ by a fraction of a second. Moves each start and end of `cues` to the nearest one
     * in `to` within `near` ms, so that both lines come and go together.
     */
    static List<Srt.Cue> snap(List<Srt.Cue> cues, List<Srt.Cue> to, long near) {
        TreeSet<Long> starts = new TreeSet<>(), ends = new TreeSet<>();
        for (Srt.Cue c : to) { starts.add(c.start); ends.add(c.end); }
        List<Srt.Cue> out = new ArrayList<>();
        for (Srt.Cue c : cues) {
            long a = nearest(starts, c.start, near), b = nearest(ends, c.end, near);
            out.add(a < b ? new Srt.Cue(a, b, c.text) : c);
        }
        return out;
    }

    private static long nearest(TreeSet<Long> all, long t, long near) {
        Long a = all.floor(t), b = all.ceiling(t);
        long best = a == null ? b == null ? t : b : b == null || t - a <= b - t ? a : b;
        return Math.abs(best - t) <= near ? best : t;
    }

    /**
     * How well what the player calls the video fits this item. The player writes "S1:E9 - name", and the show apart.
     * 0 not at all; 1 the name is in there somewhere ("Episode 1" in "Episode 10"), so only good if the length fits too;
     * 2 it is the name.
     */
    static int fit(String shown, String name, String series) {
        String n = name.trim();
        if (n.isEmpty() || !shown.contains(n) || !shown.contains(series)) return 0;
        for (String s : shown.split("\\|")) if (s.trim().equals(n) || s.trim().endsWith(" - " + n)) return 2;
        return 1;
    }

    /** The same with both lengths in ms (0: not known): the higher the better, 0 for another video. */
    static int fit(String shown, long duration, String name, String series, long length) {
        int f = fit(shown, name, series);
        boolean known = duration > 0 && length > 0, same = known && Math.abs(duration - length) < 5000;
        return f == 2 ? (same ? 4 : 3) : f == 1 && (same || !known) ? 2 : 0;
    }
}
