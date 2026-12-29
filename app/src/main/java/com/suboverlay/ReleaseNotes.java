package com.suboverlay;

import android.content.Context;
import android.graphics.Typeface;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.style.LeadingMarginSpan;
import android.text.style.RelativeSizeSpan;
import android.text.style.StyleSpan;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Lightweight Markdown-to-Spannable renderer for the onboarding welcome panel and post-update
 * GitHub release notes overlay (adapted from Glass Pro Launcher).
 */
final class ReleaseNotes {
    private static final int HEADING = 0, BULLET = 1, TEXT = 2, BLANK = 3;

    private static final class Line {
        final int kind;
        final int level;
        String text;

        Line(int kind, int level, String text) {
            this.kind = kind;
            this.level = level;
            this.text = text;
        }
    }

    private static final Pattern IMAGE = Pattern.compile("!\\[[^\\]]*]\\([^)]*\\)");
    private static final Pattern LINK = Pattern.compile("\\[([^\\]]*)]\\([^)]*\\)");
    private static final Pattern AUTOLINK = Pattern.compile("<(https?://[^>\\s]+)>");
    private static final Pattern TAG = Pattern.compile("</?[a-zA-Z][^>]*>");
    private static final Pattern LIST = Pattern.compile("^(\\s*)([-*+]|\\d+[.)])\\s+(.*)$");
    private static final Pattern HEADING_LINE = Pattern.compile("^\\s{0,3}#{1,6}\\s+(.*?)\\s*#*\\s*$");
    private static final Pattern RULE = Pattern.compile("^\\s*([-*_]\\s*){3,}$");

    private ReleaseNotes() {}

    static CharSequence render(Context context, String markdown) {
        List<Line> lines = parse(markdown);
        float density = context.getResources().getDisplayMetrics().density;
        SpannableStringBuilder out = new SpannableStringBuilder();
        for (Line line : lines) {
            if (out.length() > 0) out.append('\n');
            int start = out.length();
            if (line.kind == BLANK) continue;
            if (line.kind == BULLET) {
                int indent = Math.round((4 + 16 * line.level) * density);
                int hang = Math.round(16 * density);
                out.append(line.level == 0 ? "•  " : "◦  ");
                appendBold(out, line.text);
                out.setSpan(new LeadingMarginSpan.Standard(indent, indent + hang), start, out.length(),
                        Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            } else {
                appendBold(out, line.text);
                if (line.kind == HEADING) {
                    out.setSpan(new StyleSpan(Typeface.BOLD), start, out.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                    out.setSpan(new RelativeSizeSpan(1.06f), start, out.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                }
            }
        }
        return out;
    }

    private static List<Line> parse(String md) {
        List<Line> lines = new ArrayList<>();
        if (md == null) return lines;
        boolean fence = false;
        for (String raw : md.replaceAll("(?s)<!--.*?-->", "").replace("\t", "    ").split("\\r?\\n")) {
            String t = raw.trim();
            if (t.startsWith("```") || t.startsWith("~~~")) {
                fence = !fence;
                continue;
            }
            if (fence) continue;
            if (t.isEmpty() || RULE.matcher(t).matches()) {
                if (!lines.isEmpty() && lines.get(lines.size() - 1).kind != BLANK) {
                    lines.add(new Line(BLANK, 0, ""));
                }
                continue;
            }
            Matcher h = HEADING_LINE.matcher(raw);
            if (h.matches()) {
                if (!lines.isEmpty() && lines.get(lines.size() - 1).kind != BLANK) {
                    lines.add(new Line(BLANK, 0, ""));
                }
                lines.add(new Line(HEADING, 0, inline(h.group(1))));
                continue;
            }
            Matcher m = LIST.matcher(raw);
            if (m.matches()) {
                String text = inline(m.group(3));
                if (!text.isEmpty()) lines.add(new Line(BULLET, Math.min(2, m.group(1).length() / 2), text));
                continue;
            }
            if (t.startsWith(">")) t = t.replaceFirst("^>+\\s*", "");
            String text = inline(t);
            if (text.isEmpty()) continue;
            Line last = lines.isEmpty() ? null : lines.get(lines.size() - 1);
            if (last != null && (last.kind == TEXT || last.kind == BULLET)) last.text += " " + text;
            else lines.add(new Line(TEXT, 0, text));
        }
        while (!lines.isEmpty() && lines.get(lines.size() - 1).kind == BLANK) {
            lines.remove(lines.size() - 1);
        }
        return lines;
    }

    private static String inline(String s) {
        s = IMAGE.matcher(s).replaceAll("");
        s = LINK.matcher(s).replaceAll("$1");
        s = AUTOLINK.matcher(s).replaceAll("$1");
        s = TAG.matcher(s).replaceAll("");
        s = s.replace("***", "**").replaceAll("(?<![*\\\\])\\*(?!\\*)", "");
        s = s.replace("`", "").replace("~~", "").replace("__", "")
                .replace("&amp;", "&").replace("&lt;", "<").replace("&gt;", ">").replace("&nbsp;", " ")
                .replaceAll("\\\\([\\\\`*_{}\\[\\]()#+\\-.!|>])", "$1");
        return s.replaceAll("\\s+", " ").trim();
    }

    private static void appendBold(SpannableStringBuilder out, String text) {
        String[] parts = text.split("\\*\\*", -1);
        for (int i = 0; i < parts.length; i++) {
            int start = out.length();
            out.append(parts[i]);
            if (i % 2 == 1 && i < parts.length - 1) {
                out.setSpan(new StyleSpan(Typeface.BOLD), start, out.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            }
        }
    }
}
