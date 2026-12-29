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

    private static final Pattern TIME = Pattern.compile(
            "(\\d+):(\\d{2}):(\\d{2})[,.](\\d{1,3})\\s*-->\\s*(\\d+):(\\d{2}):(\\d{2})[,.](\\d{1,3}).*");

    private static final Pattern ASS_TIME = Pattern.compile("(\\d+):(\\d{2}):(\\d{2})\\.(\\d{1,3})");

    private Srt() {}

    static List<Cue> parse(String file) {
        String cleanFile = file.replace("\uFEFF", "");
        List<Cue> cues = new ArrayList<>();
        String[] lines = cleanFile.split("\r\n|\r|\n", -1);
        for (int i = 0; i < lines.length; i++) {
            Matcher m = TIME.matcher(lines[i].trim());
            if (!m.matches()) continue;
            StringBuilder text = new StringBuilder();
            int j = i + 1;
            for (; j < lines.length && !lines[j].trim().isEmpty(); j++) {
                if (TIME.matcher(lines[j].trim()).matches()) break;
                if (text.length() > 0) text.append('\n');
                text.append(lines[j].trim());
            }
            // Styling left over from .ass files: {\an8}, <i>, <font ...>
            String clean = stripTags(text.toString());
            if (!clean.isEmpty()) cues.add(new Cue(ms(m, 1), ms(m, 5), clean));
            i = j - 1;
        }
        return cues.isEmpty() ? parseAss(lines) : cues;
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

    private static String stripTags(String s) {
        return s.replaceAll("\\{\\\\[^}]*\\}", "").replaceAll("</?[a-zA-Z][^>]*>", "").trim();
    }

    private static long assMs(String s) {
        Matcher m = ASS_TIME.matcher(s);
        if (!m.matches()) return -1;
        String f = (m.group(4) + "00").substring(0, 3);
        return ((Long.parseLong(m.group(1)) * 60 + Long.parseLong(m.group(2))) * 60
                + Long.parseLong(m.group(3))) * 1000 + Long.parseLong(f);
    }

    private static long ms(Matcher m, int g) {
        String f = (m.group(g + 3) + "00").substring(0, 3);
        return ((Long.parseLong(m.group(g)) * 60 + Long.parseLong(m.group(g + 1))) * 60
                + Long.parseLong(m.group(g + 2))) * 1000 + Long.parseLong(f);
    }

    static String clock(long ms) {
        long s = ms / 1000;
        return s >= 3600 ? String.format("%d:%02d:%02d", s / 3600, s / 60 % 60, s % 60)
                : String.format("%02d:%02d", s / 60, s % 60);
    }
}
