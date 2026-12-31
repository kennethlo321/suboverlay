package com.suboverlay;

import static org.junit.Assert.assertEquals;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.Test;

public class SrtTest {
    private static final Pattern LEGACY_TIME = Pattern.compile(
            "(?:(\\d+):)?(\\d{2}):(\\d{2})[,.](\\d{1,3})\\s*-->\\s*(?:(\\d+):)?(\\d{2}):(\\d{2})[,.](\\d{1,3}).*");
    private static final Pattern LEGACY_ASS_TIME = Pattern.compile("(\\d+):(\\d{2}):(\\d{2})\\.(\\d{1,3})");

    private static List<Srt.Cue> legacyParse(String file) {
        if (file == null || file.isEmpty()) return Collections.emptyList();
        String cleanFile = file.replace("\uFEFF", "");
        List<Srt.Cue> cues = new ArrayList<>();
        String[] lines = cleanFile.split("\r\n|\r|\n", -1);
        for (int i = 0; i < lines.length; i++) {
            Matcher m = LEGACY_TIME.matcher(lines[i].trim());
            if (!m.matches()) continue;
            StringBuilder text = new StringBuilder();
            int j = i + 1;
            for (; j < lines.length && !lines[j].trim().isEmpty(); j++) {
                if (LEGACY_TIME.matcher(lines[j].trim()).matches()) break;
                if (text.length() > 0) text.append('\n');
                text.append(lines[j].trim());
            }
            String clean = legacyStripTags(text.toString());
            if (!clean.isEmpty()) cues.add(new Srt.Cue(legacyMs(m, 1), legacyMs(m, 5), clean));
            i = j - 1;
        }
        return cues.isEmpty() ? legacyParseAss(lines) : cues;
    }

    private static List<Srt.Cue> legacyParseAss(String[] lines) {
        List<Srt.Cue> cues = new ArrayList<>();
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
            long start = legacyAssMs(parts[startCol].trim()), end = legacyAssMs(parts[endCol].trim());
            if (start < 0 || end <= start) continue;
            String text = legacyStripTags(parts[textCol].replace("\\N", "\n").replace("\\n", "\n").replace("\\h", " "));
            if (!text.isEmpty()) cues.add(new Srt.Cue(start, end, text));
        }
        cues.sort((a, b) -> Long.compare(a.start, b.start));
        return cues;
    }

    private static String legacyStripTags(String s) {
        return s.replaceAll("\\{\\\\[^}]*\\}", "").replaceAll("</?[a-zA-Z][^>]*>", "").trim();
    }

    private static long legacyAssMs(String s) {
        Matcher m = LEGACY_ASS_TIME.matcher(s);
        if (!m.matches()) return -1;
        String f = (m.group(4) + "00").substring(0, 3);
        return ((Long.parseLong(m.group(1)) * 60 + Long.parseLong(m.group(2))) * 60
                + Long.parseLong(m.group(3))) * 1000 + Long.parseLong(f);
    }

    private static long legacyMs(Matcher m, int g) {
        String hStr = m.group(g);
        long h = (hStr == null || hStr.isEmpty()) ? 0L : Long.parseLong(hStr);
        String f = (m.group(g + 3) + "00").substring(0, 3);
        return ((h * 60 + Long.parseLong(m.group(g + 1))) * 60
                + Long.parseLong(m.group(g + 2))) * 1000 + Long.parseLong(f);
    }

    private static void assertMatchesLegacy(String input) {
        List<Srt.Cue> expected = legacyParse(input);
        List<Srt.Cue> actual = Srt.parse(input);
        assertEquals("cue count mismatch", expected.size(), actual.size());
        for (int i = 0; i < expected.size(); i++) {
            assertEquals("cue[" + i + "].start", expected.get(i).start, actual.get(i).start);
            assertEquals("cue[" + i + "].end", expected.get(i).end, actual.get(i).end);
            assertEquals("cue[" + i + "].text", expected.get(i).text, actual.get(i).text);
        }
    }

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
        assertEquals(0, Srt.parse(null).size());
    }

    @Test public void stripTagsMatchesLegacyVerbatim() {
        String[] samples = {
            "",
            "   plain text without tags   ",
            "No tags\nTwo lines",
            "{\\an8}<i>Hello</i> <font color=\"#fff\">World</font>",
            "<b></b>",
            "3 < 5 and 7 > 2",
            "{not an ass tag} stays",
            "{\\pos(10,20)}Line 1\n{\\i1}Line 2{\\i0}",
            "{\\<nested>}Keep me",
            "  <i>  padded  </i>  ",
            "<i></i>\nSecond line"
        };
        for (String s : samples) {
            assertEquals("stripTags mismatch for: " + s, legacyStripTags(s), Srt.stripTags(s));
        }
    }

    @Test public void srtFormatsAndEdgeCasesMatchLegacyVerbatim() {
        // BOM + CRLF + CR + LF + blank lines + whitespace-only lines
        String mixedEndings = "\uFEFF1\r\n"
                + "   00:00:01,5 --> 00:00:03.25   \r\n"
                + "  Line one  \r\n"
                + "  Line two  \r\n"
                + "   \t  \r\n"
                + "\r"
                + "2\r"
                + "\t01:02,05-->01:04,009 align:start position:0%\r"
                + "{\\an8}<i>Styled</i> & 3 < 5\r"
                + "\r"
                + "3\n"
                + "00:01:05,000   -->   00:01:08,100\n"
                + "Arrow in text: A --> B\n"
                + "00:01 --> 00:02\n"
                + "1234567 --> 8901234\n"
                + "\n"
                + "\uFEFF4\n"
                + "10:00:00,000 --> 10:00:01,000\n"
                + "<b></b>\n";
        assertMatchesLegacy(mixedEndings);
        List<Srt.Cue> parsed = Srt.parse(mixedEndings);
        assertEquals(3, parsed.size());
        assertEquals(1500L, parsed.get(0).start);
        assertEquals(3250L, parsed.get(0).end);
        assertEquals("Line one\nLine two", parsed.get(0).text);
        assertEquals(62050L, parsed.get(1).start);
        assertEquals(64009L, parsed.get(1).end);
        assertEquals("Styled & 3 < 5", parsed.get(1).text);
        assertEquals("Arrow in text: A --> B\n00:01 --> 00:02\n1234567 --> 8901234", parsed.get(2).text);
    }

    @Test public void srtWithoutCueNumbersOrBlankLinesMatchesLegacyVerbatim() {
        String noNumbersNoBlanks = ""
                + "00:00:01,000 --> 00:00:02,000\n"
                + "First\n"
                + "00:00:02,000 --> 00:00:03,000\n"
                + "00:00:03,000 --> 00:00:04,500\n"
                + "Third line 1\n"
                + "Third line 2\n"
                + "  00:05.0-->00:06.5  \n"
                + "Fourth\n"
                + "00:07,0 --> 00:08,0\n"
                + "{\\an8}<i></i>\n"
                + "00:09,0 --> 00:10,0\n"
                + "Fifth";
        assertMatchesLegacy(noNumbersNoBlanks);
        List<Srt.Cue> parsed = Srt.parse(noNumbersNoBlanks);
        assertEquals(4, parsed.size());
        assertEquals("First", parsed.get(0).text);
        assertEquals("Third line 1\nThird line 2", parsed.get(1).text);
        assertEquals("Fourth", parsed.get(2).text);
        assertEquals(5000L, parsed.get(2).start);
        assertEquals(6500L, parsed.get(2).end);
        assertEquals("Fifth", parsed.get(3).text);
    }

    @Test public void assAndSsaParsingMatchesLegacyVerbatim() {
        String ass = "\uFEFF[Script Info]\r\n"
                + "Title: Sample\r\n"
                + "\r\n"
                + "[Events]\r\n"
                + "Format: Layer, Start, End, Style, Name, MarginL, MarginR, MarginV, Effect, Text\r\n"
                + "Dialogue: 0,0:00:05.50,0:00:08.00,Default,,0,0,0,,Second{\\i1} cue\\Nwith arrow --> here\r\n"
                + "Dialogue: 0,0:00:01.05,0:00:03.00,Default,,0,0,0,,{\\an8}First\\hline, with comma\r\n"
                + "Dialogue: 0,0:00:09.00,0:00:09.00,Default,,0,0,0,,Zero duration ignored\r\n"
                + "Dialogue: 0,0:00:10.00,0:00:12.00,Default,,0,0,0,,{\\an8}<i></i>\r\n";
        assertMatchesLegacy(ass);
        List<Srt.Cue> parsed = Srt.parse(ass);
        assertEquals(2, parsed.size());
        assertEquals(1050L, parsed.get(0).start);
        assertEquals("First line, with comma", parsed.get(0).text);
        assertEquals(5500L, parsed.get(1).start);
        assertEquals("Second cue\nwith arrow --> here", parsed.get(1).text);
    }

    @Test public void shortestTimeLineFormatsMatchLegacyVerbatim() {
        String shortest = ""
                + "00:00,0-->00:00,1\n"
                + "Min comma 17 chars\n"
                + "00:00.2-->00:00.3\n"
                + "Adjacent min dot 17 chars\n"
                + "\n"
                + "0:00:01,0-->0:00:02,0\n"
                + "Single digit hour\n"
                + "\n"
                + "\t 00:03,4-->00:04,5 \t\n"
                + "Padded min 17 chars\n"
                + "00:0,0-->00:00,1\n"
                + "00:00,0-->00:0,1\n"
                + "a0:00,0-->00:00,1\n"
                + "\u0660\u0660:\u0660\u0660,\u0660-->\u0660\u0660:\u0660\u0661,\u0660\n";
        assertMatchesLegacy(shortest);
        List<Srt.Cue> parsed = Srt.parse(shortest);
        assertEquals(4, parsed.size());
        assertEquals(0L, parsed.get(0).start);
        assertEquals(100L, parsed.get(0).end);
        assertEquals("Min comma 17 chars", parsed.get(0).text);
        assertEquals(200L, parsed.get(1).start);
        assertEquals(300L, parsed.get(1).end);
        assertEquals("Adjacent min dot 17 chars", parsed.get(1).text);
        assertEquals(1000L, parsed.get(2).start);
        assertEquals(2000L, parsed.get(2).end);
        assertEquals("Single digit hour", parsed.get(2).text);
        assertEquals(3400L, parsed.get(3).start);
        assertEquals(4500L, parsed.get(3).end);
        assertEquals("Padded min 17 chars\n00:0,0-->00:00,1\n00:00,0-->00:0,1\na0:00,0-->00:00,1\n\u0660\u0660:\u0660\u0660,\u0660-->\u0660\u0660:\u0660\u0661,\u0660",
                parsed.get(3).text);
    }

    @Test public void largeSrtMatchesLegacyVerbatim() {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < 400; i++) {
            int sec = i * 2;
            int h = sec / 3600, m = (sec / 60) % 60, s = sec % 60;
            if (i % 3 != 0) sb.append(i + 1).append("\r\n");
            sb.append(String.format(Locale.ROOT, "%02d:%02d:%02d,%03d --> %02d:%02d:%02d.%d\r\n",
                    h, m, s, (i * 13) % 1000, h, m, (s + 1) % 60, (i % 9) + 1));
            if (i % 5 == 0) sb.append("{\\an8}<i>Tagged line ").append(i).append("</i>\r\n");
            else if (i % 7 == 0) sb.append("Text with --> arrow ").append(i).append("\r\n");
            else sb.append("Plain dialogue line ").append(i).append("\r\n");
            if (i % 4 != 0) sb.append("\r\n");
        }
        assertMatchesLegacy(sb.toString());
    }
}
