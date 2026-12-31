// Adapted from FFsubsync (Copyright 2019 Stephen Macke, MIT) and Jellume's Dart port.
package com.suboverlay;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

/**
 * Pure-Java subtitle-to-subtitle timing alignment (FFsubsync-style windowed FFT Pearson cross-correlation).
 * Handles constant offsets (up to ±60s), framerate drift (23.976/24/25 fps), and mid-video cuts.
 */
final class SubtitleSync {
    private static final int LIMIT_MS = 60_000;
    private static final int TICK_MS = 40;
    private static final int RADIUS = LIMIT_MS / TICK_MS;

    static final class Result {
        final double scale;
        final int offsetMs;
        final double confidence;
        private final List<long[]> changes; // each: {endMs, startMs, newOffsetMs}

        Result(double scale, int offsetMs, double confidence, List<long[]> changes) {
            this.scale = scale;
            this.offsetMs = offsetMs;
            this.confidence = confidence;
            this.changes = changes;
        }

        int segmentCount() { return 1 + changes.size(); }

        long mapMs(long timeMs) {
            long shift = offsetMs;
            for (long[] c : changes) {
                long end = c[0], start = c[1], offset = c[2];
                if (timeMs <= end) break;
                if (timeMs < start) {
                    long a = Math.round(end * scale) + shift;
                    long b = Math.round(start * scale) + offset;
                    return a + Math.round((double) (b - a) * (timeMs - end) / (start - end));
                }
                shift = offset;
            }
            return Math.round(timeMs * scale) + shift;
        }

        /** Returns a new cue list with timestamps mapped to reference time, dropping reversed/clipped cues. */
        List<Srt.Cue> apply(List<Srt.Cue> cues) {
            List<Srt.Cue> out = new ArrayList<>(cues.size());
            for (Srt.Cue c : cues) {
                long start = Math.max(0L, mapMs(c.start));
                long end = mapMs(c.end);
                if (end > start) out.add(new Srt.Cue(start, end, c.text));
            }
            return out;
        }
    }

    private static final class Span {
        final long start, end;
        Span(long start, long end) { this.start = start; this.end = end; }
    }

    private static final class Window {
        final List<Span> cues;
        final long center;
        Window(List<Span> cues, long center) { this.cues = cues; this.center = center; }
    }

    private static final class Match {
        final Window window;
        final double score;
        final int shift;
        final double margin;
        Match(Window window, double score, int shift, double margin) {
            this.window = window;
            this.score = score;
            this.shift = shift;
            this.margin = margin;
        }
    }

    private SubtitleSync() {}

    /** Aligns target subtitle cues to reference subtitle cues. Returns null when no reliable match exists. */
    static Result align(List<Srt.Cue> reference, List<Srt.Cue> target) {
        if (reference == null || target == null) return null;
        List<Span> ref = speech(reference);
        List<Span> track = speech(target);
        if (ref.size() < 8 || track.size() < 8) return null;
        List<Window> windows = buildWindows(track);
        if (windows.isEmpty()) return null;

        double scale = 1.0;
        List<Match> matches = scan(ref, windows, scale);
        if (!isStrongUnitMatch(matches, windows.size())) {
            double[] ratios = {24.0 / 23.976, 25.0 / 23.976, 25.0 / 24.0};
            for (double ratio : ratios) {
                double[] rates = {ratio, 1.0 / ratio};
                for (double rate : rates) {
                    List<Match> candidate = scan(ref, windows, rate);
                    if (quality(candidate) > quality(matches) + 0.003) {
                        matches = candidate;
                        scale = rate;
                    }
                }
            }
        }

        double refined = refineRate(filterReliable(matches), scale);
        if (refined != scale && refined >= 0.9 && refined <= 1.1) {
            List<Match> candidate = scan(ref, windows, refined);
            if (quality(candidate) >= quality(matches) - 0.005) {
                matches = candidate;
                scale = refined;
            }
        }

        List<Match> accepted = filterReliable(matches);
        if (accepted.isEmpty() || accepted.size() < windows.size() * 0.55) return null;
        if (accepted.size() == 1 && (accepted.get(0).score < 0.65 || accepted.get(0).margin < 0.14)) return null;
        if (accepted.size() == 2 && quality(accepted) < 0.58) return null;

        // Discard an isolated outlier window bracketed by a consistent alignment
        for (int i = accepted.size() - 2; i > 0; i--) {
            int prev = accepted.get(i - 1).shift;
            if (Math.abs(accepted.get(i + 1).shift - prev) <= 400
                    && Math.abs(accepted.get(i).shift - prev) > 550) {
                accepted.remove(i);
            }
        }
        if (accepted.size() < windows.size() * 0.55) return null;

        List<List<Match>> groups = new ArrayList<>();
        for (Match m : accepted) {
            if (groups.isEmpty() || Math.abs(m.shift - groups.get(groups.size() - 1).get(0).shift) > 550) {
                groups.add(new ArrayList<>());
            }
            groups.get(groups.size() - 1).add(m);
        }
        if (groups.size() > 12) return null;

        List<Integer> offsets = new ArrayList<>();
        List<long[]> changes = new ArrayList<>();
        for (List<Match> group : groups) {
            if (groups.size() > 1 && group.size() == 1 && (group.get(0).score < 0.85 || accepted.size() >= 4)) {
                return null;
            }
            int off = fineOffset(ref, group, scale);
            if (Math.abs(off) > LIMIT_MS) return null;
            if (!offsets.isEmpty()) {
                List<Match> prevGroup = groups.get(offsets.size() - 1);
                long before = prevGroup.get(prevGroup.size() - 1).window.center;
                long after = group.get(0).window.center;
                Span cut = findCut(ref, track, scale, before, after, offsets.get(offsets.size() - 1), off);
                if (cut == null || (!changes.isEmpty() && cut.start <= changes.get(changes.size() - 1)[1])) {
                    return null;
                }
                changes.add(new long[] {cut.start, cut.end, off});
            }
            offsets.add(off);
        }

        double conf = Math.max(0.0, Math.min(1.0, quality(accepted) * accepted.size() / windows.size()));
        return new Result(scale, offsets.get(0), conf, changes);
    }

    private static List<Span> speech(List<Srt.Cue> input) {
        if (input.size() > 100_000) return Collections.emptyList();
        List<Span> sorted = new ArrayList<>();
        for (Srt.Cue c : input) {
            long dur = c.end - c.start;
            if (c.start >= 0 && c.end <= 86_400_000L && dur >= 80 && dur <= 30_000) {
                sorted.add(new Span(c.start, c.end));
            }
        }
        sorted.sort(Comparator.comparingLong(s -> s.start));
        List<Span> spans = new ArrayList<>();
        for (Span s : sorted) {
            if (spans.isEmpty() || s.start > spans.get(spans.size() - 1).end + 60) {
                spans.add(s);
            } else {
                Span last = spans.get(spans.size() - 1);
                spans.set(spans.size() - 1, new Span(last.start, Math.max(s.end, last.end)));
            }
        }
        return spans;
    }

    private static int firstEndingAfter(List<Span> spans, long time) {
        int lo = 0, hi = spans.size();
        while (lo < hi) {
            int mid = (lo + hi) >>> 1;
            if (spans.get(mid).end <= time) lo = mid + 1;
            else hi = mid;
        }
        return lo;
    }

    private static List<Window> buildWindows(List<Span> spans) {
        List<Window> windows = new ArrayList<>();
        int groups = Math.max(1, (int) Math.round(spans.size() / 24.0));
        int size = (int) Math.ceil((double) spans.size() / groups);
        for (int i = 0; i < spans.size(); ) {
            int j = i + 1;
            while (j < spans.size()
                    && j - i < size
                    && spans.get(j).end - spans.get(i).start <= 240_000L) {
                j++;
            }
            if (j - i >= 8 && spans.get(j - 1).end - spans.get(i).start >= 14_000L) {
                long center = (spans.get(i).start + spans.get(j - 1).end) / 2;
                windows.add(new Window(spans.subList(i, j), center));
            }
            i = j;
        }
        if (windows.size() <= 64) return windows;
        List<Window> sampled = new ArrayList<>(64);
        for (int i = 0; i < 64; i++) {
            int idx = (int) Math.round(i * (windows.size() - 1) / 63.0);
            sampled.add(windows.get(idx));
        }
        return sampled;
    }

    private static final class Scratch {
        double[] x = new double[0];
        double[] y = new double[0];
        int[] prefix = new int[0];
        void ensure(int n, int prefLen) {
            if (x.length < n) { x = new double[n]; y = new double[n]; }
            if (prefix.length < prefLen) prefix = new int[prefLen];
            Arrays.fill(x, 0, n, 0.0);
            Arrays.fill(y, 0, n, 0.0);
        }
    }

    private static List<Match> scan(List<Span> ref, List<Window> windows, double rate) {
        List<Match> out = new ArrayList<>(windows.size());
        Scratch scratch = new Scratch();
        for (Window w : windows) out.add(matchWindow(ref, w, rate, scratch));
        return out;
    }

    private static Match matchWindow(List<Span> ref, Window window, double scale, Scratch scratch) {
        List<Span> cues = window.cues;
        long origin = Math.round(cues.get(0).start * scale);
        int width = (int) Math.round((cues.get(cues.size() - 1).end * scale - origin) / TICK_MS);
        if (width <= 0) return new Match(window, 0, 0, 0);
        int length = width + 2 * RADIUS;
        int n = 1;
        while (n < length) n <<= 1;

        scratch.ensure(n, length + 1);
        double[] x = scratch.x;
        double[] y = scratch.y;
        for (Span s : cues) {
            int a = Math.max(0, (int) Math.round((s.start * scale - origin) / TICK_MS));
            int b = Math.min(width, (int) Math.round((s.end * scale - origin) / TICK_MS));
            if (b > a) Arrays.fill(x, a, b, 1.0);
        }

        long base = origin - LIMIT_MS;
        long endLimit = base + (long) length * TICK_MS;
        for (int i = firstEndingAfter(ref, base); i < ref.size(); i++) {
            Span s = ref.get(i);
            if (s.start >= endLimit) break;
            int a = Math.max(0, (int) Math.round((double) (s.start - base) / TICK_MS));
            int b = Math.min(length, (int) Math.round((double) (s.end - base) / TICK_MS));
            if (b > a) Arrays.fill(y, a, b, 1.0);
        }

        double speech = 0;
        for (int i = 0; i < width; i++) speech += x[i];
        int[] prefix = scratch.prefix;
        prefix[0] = 0;
        for (int i = 0; i < length; i++) prefix[i + 1] = prefix[i] + (int) y[i];

        correlate(x, y, n);

        double best = 0.0;
        int peak = RADIUS;
        for (int i = 0; i <= 2 * RADIUS; i++) {
            int count = prefix[i + width] - prefix[i];
            double variance = speech * (width - speech) * count * (width - count);
            x[i] = variance <= 0 ? 0.0 : (width * x[i] - speech * count) / Math.sqrt(variance);
            if (x[i] > best) {
                best = x[i];
                peak = i;
            }
        }

        double rival = 0.0;
        for (int i = 0; i <= 2 * RADIUS; i++) {
            if (Math.abs(i - peak) * TICK_MS >= 1200) rival = Math.max(rival, x[i]);
        }
        int shift = (peak - RADIUS) * TICK_MS;
        double clamped = Math.max(0.0, Math.min(1.0, best));
        return new Match(window, clamped, shift, best - rival);
    }

    private static List<Match> filterReliable(List<Match> matches) {
        List<Match> out = new ArrayList<>();
        for (Match m : matches) if (m.score >= 0.42 && m.margin >= 0.075) out.add(m);
        return out;
    }

    private static double quality(List<Match> matches) {
        if (matches.isEmpty()) return 0;
        double sum = 0;
        for (Match m : matches) sum += m.score;
        return sum / matches.size();
    }

    /** True when speed 1.0 already aligns almost all windows cleanly with no frame-rate drift. */
    private static boolean isStrongUnitMatch(List<Match> matches, int totalWindows) {
        List<Match> rel = filterReliable(matches);
        if (rel.size() < Math.max(2, (int) Math.ceil(totalWindows * 0.8))) return false;
        if (quality(rel) < 0.72) return false;
        int minShift = Integer.MAX_VALUE;
        int maxShift = Integer.MIN_VALUE;
        for (Match m : rel) {
            if (m.shift < minShift) minShift = m.shift;
            if (m.shift > maxShift) maxShift = m.shift;
        }
        return maxShift - minShift <= 400;
    }

    private static double median(List<Double> values) {
        Collections.sort(values);
        int n = values.size();
        return (values.get((n - 1) / 2) + values.get(n / 2)) / 2.0;
    }

    private static double refineRate(List<Match> matches, double scale) {
        if (matches.size() < 2) return scale;
        List<Double> slopes = new ArrayList<>();
        for (int i = 0; i < matches.size(); i++) {
            for (int j = i + 1; j < matches.size(); j++) {
                long dt = matches.get(j).window.center - matches.get(i).window.center;
                if (dt < 30_000L) continue;
                slopes.add((double) (matches.get(j).shift - matches.get(i).shift) / dt);
            }
        }
        if (slopes.isEmpty()) return scale;
        double slope = median(slopes);
        if (Math.abs(slope) > 0.012 || Math.abs(slope) < 0.000015) return scale;

        List<Double> intercepts = new ArrayList<>(matches.size());
        for (Match m : matches) intercepts.add(m.shift - slope * m.window.center);
        double intercept = median(intercepts);
        int inliers = 0;
        for (Match m : matches) {
            if (Math.abs(m.shift - slope * m.window.center - intercept) < 180.0) inliers++;
        }
        return inliers >= matches.size() * 0.8 ? scale + slope : scale;
    }

    private static int fineOffset(List<Span> ref, List<Match> group, double scale) {
        List<Double> shifts = new ArrayList<>(group.size());
        for (Match m : group) shifts.add((double) m.shift);
        int coarse = (int) Math.round(median(shifts));
        List<Double> votes = new ArrayList<>();
        for (Match m : group) {
            for (Span c : m.window.cues) {
                long start = Math.round(c.start * scale);
                long end = Math.round(c.end * scale);
                for (int i = firstEndingAfter(ref, start + coarse - 300); i < ref.size(); i++) {
                    Span r = ref.get(i);
                    if (r.start > end + coarse + 300) break;
                    if (Math.abs(r.start - start - coarse) <= 300) votes.add((double) (r.start - start));
                    if (Math.abs(r.end - end - coarse) <= 300) votes.add((double) (r.end - end));
                }
            }
        }
        return votes.size() < 4 ? coarse : (int) Math.round(median(votes));
    }

    private static long overlap(List<Span> ref, Span cue, double scale, int offset) {
        long a = Math.round(cue.start * scale) + offset;
        long b = Math.round(cue.end * scale) + offset;
        long total = 0;
        for (int i = firstEndingAfter(ref, a); i < ref.size() && ref.get(i).start < b; i++) {
            total += Math.min(ref.get(i).end, b) - Math.max(ref.get(i).start, a);
        }
        return total;
    }

    private static Span findCut(List<Span> ref, List<Span> target, double scale, long from, long to, int oldOff, int newOff) {
        long balance = 0, best = 0;
        int cut = firstEndingAfter(target, from);
        for (int i = cut; i < target.size() && target.get(i).start < to; i++) {
            balance += overlap(ref, target.get(i), scale, oldOff) - overlap(ref, target.get(i), scale, newOff);
            if (balance > best) {
                best = balance;
                cut = i + 1;
            }
        }
        if (cut <= 0 || cut >= target.size()) return null;
        long end = target.get(cut - 1).end;
        long start = target.get(cut).start;
        if (Math.round(end * scale) + oldOff > Math.round(start * scale) + newOff) return null;
        return new Span(end, start);
    }

    /** Real-valued circular cross-correlation packing x and y into one complex radix-2 FFT. */
    private static void correlate(double[] x, double[] y, int n) {
        fft(x, y, n, false);
        for (int k = 0; k <= n / 2; k++) {
            int j = (n - k) % n;
            double a = (x[k] + x[j]) * 0.5;
            double b = (y[k] - y[j]) * 0.5;
            double c = (y[k] + y[j]) * 0.5;
            double d = (x[j] - x[k]) * 0.5;
            x[k] = x[j] = (a * c + b * d) / n;
            y[k] = (a * d - b * c) / n;
            y[j] = -y[k];
        }
        fft(x, y, n, true);
    }

    private static void fft(double[] x, double[] y, int n, boolean inverse) {
        for (int i = 1, j = 0; i < n; i++) {
            int bit = n >> 1;
            while ((j & bit) != 0) {
                j ^= bit;
                bit >>= 1;
            }
            j |= bit;
            if (i < j) {
                double a = x[i], b = y[i];
                x[i] = x[j];
                y[i] = y[j];
                x[j] = a;
                y[j] = b;
            }
        }
        for (int half = 1; half < n; half <<= 1) {
            double angle = (inverse ? Math.PI : -Math.PI) / half;
            double re = Math.cos(angle), im = Math.sin(angle);
            double wr = 1.0, wi = 0.0;
            for (int k = 0; k < half; k++) {
                for (int i = k; i < n; i += half << 1) {
                    int j = i + half;
                    double a = wr * x[j] - wi * y[j];
                    double b = wr * y[j] + wi * x[j];
                    x[j] = x[i] - a;
                    y[j] = y[i] - b;
                    x[i] += a;
                    y[i] += b;
                }
                double next = wr * re - wi * im;
                wi = wr * im + wi * re;
                wr = next;
            }
        }
    }
}
