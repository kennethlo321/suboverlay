package com.suboverlay;

import android.content.Context;
import java.util.List;
import java.util.Locale;

/** Which of a video's subtitles to use. */
final class Pick {
    Emby.Subtitle chinese, other, english;      // other: the one to translate, or to show as the original

    static final class LangLabels {
        final String zh, zhTw, zhCn, en, ja, ko, unknown;
        LangLabels(String zh, String zhTw, String zhCn, String en, String ja, String ko, String unknown) {
            this.zh = zh;
            this.zhTw = zhTw;
            this.zhCn = zhCn;
            this.en = en;
            this.ja = ja;
            this.ko = ko;
            this.unknown = unknown;
        }
        static final LangLabels ENGLISH = new LangLabels(
                "Chinese", "Traditional Chinese", "Simplified Chinese",
                "English", "Japanese", "Korean", "Unknown");
    }

    /** Normalizes 2-letter (ISO 639-1) and 3-letter (ISO 639-2/B/T) codes used by Emby/Jellyfin/Plex. */
    static String lang(String code) {
        String c = code == null ? "" : code.trim().toLowerCase(Locale.ROOT);
        if (c.isEmpty()) return "";
        if (c.matches("(zh|chi|zho|cmn|yue|cht|chs).*")) return "zh";
        if (c.startsWith("ko")) return "ko";
        if (c.startsWith("ja") || c.startsWith("jpn")) return "ja";
        if (c.startsWith("en")) return "en";
        if (c.startsWith("fr") || c.startsWith("fre") || c.startsWith("fra")) return "fr";
        if (c.startsWith("es") || c.startsWith("spa")) return "es";
        if (c.startsWith("de") || c.startsWith("ger") || c.startsWith("deu")) return "de";
        if (c.startsWith("pt") || c.startsWith("por") || c.startsWith("pob")) return "pt";
        if (c.startsWith("ru") || c.startsWith("rus")) return "ru";
        if (c.startsWith("it") || c.startsWith("ita")) return "it";
        if (c.startsWith("th") || c.startsWith("tha")) return "th";
        if (c.startsWith("vi") || c.startsWith("vie")) return "vi";
        if (c.startsWith("id") || c.startsWith("ind")) return "id";
        if (c.startsWith("ar") || c.startsWith("ara")) return "ar";
        if (c.startsWith("hi") || c.startsWith("hin")) return "hi";
        if (c.startsWith("tr") || c.startsWith("tur")) return "tr";
        if (c.startsWith("pl") || c.startsWith("pol")) return "pl";
        if (c.startsWith("nl") || c.startsWith("dut") || c.startsWith("nld")) return "nl";
        if (c.startsWith("cs") || c.startsWith("ces") || c.startsWith("cze")) return "cs";
        if (c.startsWith("uk") || c.startsWith("ukr")) return "uk";
        return c;
    }

    /** Localized display name following the app's active language. */
    static String displayName(Context c, String rawCode, String trackTitle, Boolean knownTraditional) {
        if (c == null) {
            return displayName(Locale.ENGLISH, rawCode, trackTitle, knownTraditional, LangLabels.ENGLISH);
        }
        Locale appLocale = Locale.forLanguageTag(Lang.get(c));
        LangLabels labels = new LangLabels(
                c.getString(R.string.lang_zh),
                c.getString(R.string.lang_zh_tw),
                c.getString(R.string.lang_zh_cn),
                c.getString(R.string.lang_en),
                c.getString(R.string.lang_ja),
                c.getString(R.string.lang_ko),
                c.getString(R.string.lang_unknown)
        );
        return displayName(appLocale, rawCode, trackTitle, knownTraditional, labels);
    }

    /** Pure JVM-testable language display name formatter. */
    static String displayName(Locale appLocale, String rawCode, String trackTitle,
            Boolean knownTraditional, LangLabels labels) {
        Locale loc = appLocale != null ? appLocale : Locale.ENGLISH;
        LangLabels lbl = labels != null ? labels : LangLabels.ENGLISH;
        if (rawCode == null || SubtitleLang.needsDetection(rawCode)) return lbl.unknown;
        String norm = lang(rawCode);
        if (norm.isEmpty()) return lbl.unknown;

        if ("zh".equals(norm)) {
            Boolean trad = knownTraditional;
            if (trad == null) trad = detectChineseVariant(rawCode, trackTitle);
            if (Boolean.TRUE.equals(trad)) return lbl.zhTw;
            if (Boolean.FALSE.equals(trad)) return lbl.zhCn;
            return lbl.zh;
        }
        if ("en".equals(norm)) return lbl.en;
        if ("ja".equals(norm)) return lbl.ja;
        if ("ko".equals(norm)) return lbl.ko;

        // Validate ASCII-like tag before passing to Locale
        String tag = norm.replace('_', '-');
        if (!tag.matches("[a-zA-Z]{2,3}(?:-[a-zA-Z0-9]{2,8})*")) return lbl.unknown;
        Locale target = Locale.forLanguageTag(tag);
        String disp = target.getDisplayLanguage(loc);
        if (disp == null || disp.trim().isEmpty()
                || disp.equalsIgnoreCase(tag)
                || disp.equalsIgnoreCase(rawCode.trim())) {
            return lbl.unknown;
        }
        disp = disp.trim();
        if (Character.isLowerCase(disp.charAt(0))) {
            disp = disp.substring(0, 1).toUpperCase(loc) + disp.substring(1);
        }
        return disp;
    }

    private static Boolean detectChineseVariant(String rawCode, String trackTitle) {
        String c = rawCode == null ? "" : rawCode.trim().toLowerCase(Locale.ROOT).replace('_', '-');
        if (c.contains("hant") || c.contains("cht") || c.endsWith("-tw") || c.endsWith("-hk") || c.endsWith("-mo")) {
            return Boolean.TRUE;
        }
        if (c.contains("hans") || c.contains("chs") || c.endsWith("-cn") || c.endsWith("-sg")) {
            return Boolean.FALSE;
        }
        if (trackTitle != null && !trackTitle.isEmpty()) {
            if (trackTitle.matches("(?i).*(繁|正體|正体|traditional|hant|cht|zh-tw|zh-hk|big5).*")) {
                return Boolean.TRUE;
            }
            if (trackTitle.matches("(?i).*(简|簡|simplified|hans|chs|zh-cn|gb).*")) {
                return Boolean.FALSE;
            }
        }
        return null;
    }

    /** audio: the language spoken. wanted: the one asked for, or null. */
    static Pick choose(List<Emby.Subtitle> all, String audio, Emby.Subtitle wanted) {
        Pick p = new Pick();
        int zh = Integer.MAX_VALUE, other = zh, en = zh;
        for (Emby.Subtitle t : all) {
            if (!t.text) continue;
            String l = lang(t.language);
            // A forced one only has the odd foreign line or sign: last of all.
            // Same language: sidecar ("local_side") always beats embedded ("local_mkv" / "local_mp4").
            int rank = (t.forced ? 1000 : 0)
                    + (("local_mkv".equals(t.sourceId) || "local_mp4".equals(t.sourceId)) ? 4 : 0)
                    + (t.title != null && t.title.matches("(?i).*(\\bsdh\\b|\\bcc\\b|hearing).*") ? 1 : 0);
            if (l.equals("zh")) {
                rank += (t.title != null && t.title.matches("(?i).*(简|簡|simplified|hans|chs|zh-cn).*")) ? 2 : 0;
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
            if (sameVideo) {
                if ("local_side".equals(source)) {
                    if (t.sourceId.equals(source) && t.title != null && t.title.equals(title)) return t;
                    continue;
                }
                if (t.index == index && t.sourceId.equals(source)) return t;
                continue;
            }
            if (!lang(t.language).equals(lang(language))) continue;
            if (t.title.equals(title)) return t;
            if (close == null || (close.forced && !t.forced)) close = t;
        }
        return close;
    }
}
