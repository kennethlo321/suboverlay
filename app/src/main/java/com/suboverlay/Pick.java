package com.suboverlay;

import java.util.List;
import java.util.Locale;

/** Which of a video's subtitles to use. */
final class Pick {
    Emby.Subtitle chinese, other, english;      // other: the one to translate, or to show as the original

    /** Emby has "ko", "kor", "zh-TW", "chi", "yue"… */
    static String lang(String code) {
        String c = code == null ? "" : code.toLowerCase(Locale.ROOT);
        return c.matches("(zh|chi|zho|cmn|yue|cht|chs).*") ? "zh" : c.startsWith("ko") ? "ko" : c.startsWith("ja") || c.startsWith("jpn") ? "ja"
                : c.startsWith("en") ? "en" : c;
    }

    static String name(String code) {
        switch (lang(code)) {
            case "zh": return "中文";
            case "ko": return "韓文";
            case "ja": return "日文";
            case "en": return "英文";
            default: return "其他";
        }
    }

    /** audio: the language spoken. wanted: the one asked for, or null. */
    static Pick choose(List<Emby.Subtitle> all, String audio, Emby.Subtitle wanted) {
        Pick p = new Pick();
        int zh = Integer.MAX_VALUE, other = zh, en = zh;
        for (Emby.Subtitle t : all) {
            if (!t.text) continue;
            String l = lang(t.language);
            // A forced one only has the odd foreign line or sign: last of all. One for the hard of hearing: after its equal
            int rank = (t.forced ? 1000 : 0) + (t.title.matches("(?i).*(\\bsdh\\b|\\bcc\\b|hearing).*") ? 1 : 0);
            if (l.equals("zh")) {
                rank += t.title.matches("(?i).*(简|簡|simplified|hans|chs|zh-cn).*") ? 2 : 0;
                if (rank < zh) { zh = rank; p.chinese = t; }
                continue;
            }
            if (l.equals("en") && rank < en) { en = rank; p.english = t; }
            rank += l.equals(lang(audio)) ? 0 : l.equals("en") ? 10 : l.equals("ja") ? 20 : l.equals("ko") ? 30 : 40;
            if (rank < other) { other = rank; p.other = t; }
        }
        if (zh >= 1000 && other < 1000) p.chinese = null;       // better translated in full than a few lines ready-made
        if (en >= 1000) p.english = null;
        if (wanted == null) return p;
        String l = lang(wanted.language);
        if (l.equals("zh")) p.chinese = wanted;
        else { p.other = wanted; p.chinese = null; }            // asked for by name: this is the one to translate
        if (l.equals("en")) p.english = wanted;
        return p;
    }

    /** The one the settings page names. */
    Emby.Subtitle used(String show) {
        if (show.equals("en") && english != null) return english;
        if (show.equals("src") || show.equals("en") || chinese == null) return other != null ? other : chinese;
        return chinese;
    }

    /**
     * The subtitle picked in this app: exactly that one in the same video, the same kind in the show's other episodes.
     * Null when it says nothing about this video.
     */
    static Emby.Subtitle again(List<Emby.Subtitle> all, boolean sameVideo, String source, int index, String language, String title) {
        Emby.Subtitle close = null;
        for (Emby.Subtitle t : all) {
            if (!t.text) continue;
            if (sameVideo) { if (t.index == index && t.sourceId.equals(source)) return t; continue; }
            if (!lang(t.language).equals(lang(language))) continue;
            if (t.title.equals(title)) return t;
            if (close == null || (close.forced && !t.forced)) close = t;
        }
        return close;
    }
}
