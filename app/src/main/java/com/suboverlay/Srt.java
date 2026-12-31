package com.suboverlay;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Reads an .srt file into timed lines. */
final class Srt {
    static final class Cue {
        final long start, end;
        final String text;
        Cue(long start, long end, String text) { this.start = start; this.end = end; this.text = text; }
    }

    private static final Pattern LINE_SPLIT = Pattern.compile("\r\n|\r|\n");
    private static final Pattern TIME = Pattern.compile(
            "(?:(\\d+):)?(\\d{2}):(\\d{2})[,.](\\d{1,3})\\s*-->\\s*(?:(\\d+):)?(\\d{2}):(\\d{2})[,.](\\d{1,3}).*");

    private static final Pattern ASS_TIME = Pattern.compile("(\\d+):(\\d{2}):(\\d{2})\\.(\\d{1,3})");
    private static final Pattern ASS_TAG = Pattern.compile("\\{\\\\[^}]*\\}");
    private static final Pattern HTML_TAG = Pattern.compile("</?[a-zA-Z][^>]*>");

    private Srt() {}

    static List<Cue> parse(String file) {
        if (file == null || file.isEmpty()) return java.util.Collections.emptyList();
        String cleanFile = file.indexOf('\uFEFF') >= 0 ? file.replace("\uFEFF", "") : file;
        List<Cue> cues = new ArrayList<>();
        String[] lines = LINE_SPLIT.split(cleanFile, -1);
        Matcher timeMatcher = TIME.matcher("");
        boolean hasNextTime = false;
        long nextStart = 0L, nextEnd = 0L;
        for (int i = 0; i < lines.length; i++) {
            long start, end;
            if (hasNextTime) {
                start = nextStart;
                end = nextEnd;
                hasNextTime = false;
            } else {
                String raw = lines[i];
                if (raw.length() < 17 || raw.indexOf("-->") < 7) continue;
                String trimmed = raw.trim();
                if (!maybeTimeLine(trimmed) || !timeMatcher.reset(trimmed).matches()) continue;
                start = ms(timeMatcher, 1);
                end = ms(timeMatcher, 5);
            }
            StringBuilder text = new StringBuilder();
            int j = i + 1;
            for (; j < lines.length; j++) {
                String line = lines[j].trim();
                if (line.isEmpty()) break;
                if (maybeTimeLine(line) && timeMatcher.reset(line).matches()) {
                    nextStart = ms(timeMatcher, 1);
                    nextEnd = ms(timeMatcher, 5);
                    hasNextTime = true;
                    break;
                }
                if (text.length() > 0) text.append('\n');
                text.append(line);
            }
            // Styling left over from .ass files: {\an8}, <i>, <font ...>
            String clean = stripTags(text.toString());
            if (!clean.isEmpty()) cues.add(new Cue(start, end, clean));
            i = j - 1;
        }
        return cues.isEmpty() ? parseAss(lines) : cues;
    }

    /** Cheap pre-check to skip lines that cannot match TIME (min length 17, leading digit, "-->" with >=7 chars before and >=7 after). */
    private static boolean maybeTimeLine(String trimmed) {
        int len = trimmed.length();
        if (len < 17) return false;
        char c0 = trimmed.charAt(0);
        if (c0 < '0' || c0 > '9') return false;
        int arrow = trimmed.indexOf("-->");
        return arrow >= 7 && len - arrow >= 10;
    }

    /** Parses .ass / .ssa [Events] Dialogue lines into timed cues. */
    private static List<Cue> parseAss(String[] lines) {
        List<Cue> cues = new ArrayList<>();
        int startCol = 1, endCol = 2, textCol = 9;
        boolean inEvents = false;
        for (String raw : lines) {
            String line = raw.trim();
            if (line.equalsIgnoreCase("[Events]")) { inEvents = true; continue; }
            if (line.startsWith("[") && line.endsWith("]")) { inEvents = false; continue; }
            if (inEvents && line.regionMatches(true, 0, "Format:", 0, 7)) {
                String[] cols = line.substring(7).split(",");
                for (int i = 0; i < cols.length; i++) {
                    String col = cols[i].trim().toLowerCase(Locale.ROOT);
                    if (col.equals("start")) startCol = i;
                    else if (col.equals("end")) endCol = i;
                    else if (col.equals("text")) textCol = i;
                }
                continue;
            }
            if (!line.regionMatches(true, 0, "Dialogue:", 0, 9)) continue;
            String body = line.substring(9).trim();
            String[] parts = body.split(",", textCol + 1);
            if (parts.length <= Math.max(textCol, Math.max(startCol, endCol))) continue;
            long start = assMs(parts[startCol].trim()), end = assMs(parts[endCol].trim());
            if (start < 0 || end <= start) continue;
            String text = stripTags(parts[textCol].replace("\\N", "\n").replace("\\n", "\n").replace("\\h", " "));
            if (!text.isEmpty()) cues.add(new Cue(start, end, text));
        }
        cues.sort((a, b) -> Long.compare(a.start, b.start));
        return cues;
    }

    static String stripTags(String s) {
        if (s.indexOf('{') >= 0) s = ASS_TAG.matcher(s).replaceAll("");
        if (s.indexOf('<') >= 0) s = HTML_TAG.matcher(s).replaceAll("");
        return s.trim();
    }

    static String formatTime(long ms) {
        long clamped = Math.max(0L, ms);
        long h = clamped / 3_600_000L;
        long m = (clamped / 60_000L) % 60L;
        long s = (clamped / 1_000L) % 60L;
        long rem = clamped % 1_000L;
        return String.format(Locale.ROOT, "%02d:%02d:%02d,%03d", h, m, s, rem);
    }

    private static long assMs(String s) {
        Matcher m = ASS_TIME.matcher(s);
        if (!m.matches()) return -1;
        String f = (m.group(4) + "00").substring(0, 3);
        return ((Long.parseLong(m.group(1)) * 60 + Long.parseLong(m.group(2))) * 60
                + Long.parseLong(m.group(3))) * 1000 + Long.parseLong(f);
    }

    private static long ms(Matcher m, int g) {
        String hStr = m.group(g);
        long h = (hStr == null || hStr.isEmpty()) ? 0L : Long.parseLong(hStr);
        String frac = m.group(g + 3);
        long ms = Long.parseLong(frac);
        if (frac.length() == 1) ms *= 100L;
        else if (frac.length() == 2) ms *= 10L;
        return ((h * 60 + Long.parseLong(m.group(g + 1))) * 60
                + Long.parseLong(m.group(g + 2))) * 1000 + ms;
    }

    static String clock(long ms) {
        long s = ms / 1000;
        return s >= 3600 ? String.format("%d:%02d:%02d", s / 3600, s / 60 % 60, s % 60)
                : String.format("%02d:%02d", s / 60, s % 60);
    }
}
