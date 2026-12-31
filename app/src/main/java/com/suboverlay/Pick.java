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

    /** Normalizes 2-letter (ISO 639-1), 3-letter (ISO 639-2/B/T) codes, region tags, and English names. */
    static String lang(String code) {
        if (code == null) return "";
        String c = code.trim().toLowerCase(Locale.ROOT);
        if (c.isEmpty()) return "";

        String base = primarySubtag(c);
        String byCode = normalizeExactCode(base);
        if (byCode != null) return byCode;

        if ("zhtw".equals(c) || "zhcn".equals(c) || "zhhk".equals(c)) return "zh";

        String byName = normalizeEnglishName(c);
        if (byName != null) return byName;

        return c;
    }

    private static String primarySubtag(String c) {
        int dash = c.indexOf('-');
        int under = c.indexOf('_');
        int sep = (dash >= 0 && under >= 0) ? Math.min(dash, under) : Math.max(dash, under);
        return sep >= 0 ? c.substring(0, sep).trim() : c;
    }

    private static String normalizeExactCode(String base) {
        switch (base) {
            case "zh": case "chi": case "zho": case "cmn": case "yue":
            case "cht": case "chs": case "zht": case "zhs":
                return "zh";
            case "ko": case "kor": return "ko";
            case "ja": case "jpn": case "jp": return "ja";
            case "en": case "eng": return "en";
            case "fr": case "fre": case "fra": return "fr";
            case "es": case "spa": return "es";
            case "de": case "ger": case "deu": return "de";
            case "pt": case "por": case "pob": case "pb": return "pt";
            case "ru": case "rus": return "ru";
            case "it": case "ita": return "it";
            case "th": case "tha": return "th";
            case "vi": case "vie": return "vi";
            case "id": case "ind": return "id";
            case "hi": case "hin": return "hi";
            case "tr": case "tur": return "tr";
            case "pl": case "pol": return "pl";
            case "nl": case "dut": case "nld": return "nl";
            case "cs": case "ces": case "cze": return "cs";
            case "uk": case "ukr": return "uk";
            // 26 additional subtitle languages (exact primary subtag match)
            case "ar": case "ara": return "ar";
            case "bg": case "bul": return "bg";
            case "bn": case "ben": return "bn";
            case "bs": case "bos": return "bs";
            case "ca": case "cat": return "ca";
            case "da": case "dan": return "da";
            case "el": case "ell": case "gre": return "el";
            case "et": case "est": return "et";
            case "fa": case "fas": case "per": return "fa";
            case "fi": case "fin": return "fi";
            case "he": case "heb": case "iw": return "he";
            case "hr": case "hrv": case "scr": return "hr";
            case "hu": case "hun": return "hu";
            case "kk": case "kaz": return "kk";
            case "lt": case "lit": return "lt";
            case "lv": case "lav": return "lv";
            case "mk": case "mkd": case "mac": return "mk";
            case "ms": case "msa": case "may": return "ms";
            case "nb": case "no": case "nor": case "nob": case "nno": case "nn": return "nb";
            case "ro": case "ron": case "rum": return "ro";
            case "sk": case "slk": case "slo": return "sk";
            case "sl": case "slv": return "sl";
            case "sq": case "sqi": case "alb": return "sq";
            case "sr": case "srp": case "scc": return "sr";
            case "sv": case "swe": return "sv";
            case "ta": case "tam": return "ta";
            default: return null;
        }
    }

    private static String normalizeEnglishName(String c) {
        if (c.contains("chinese") || c.contains("cantonese") || c.contains("mandarin")) return "zh";
        if (hasWord(c, "english")) return "en";
        if (hasWord(c, "japanese")) return "ja";
        if (hasWord(c, "korean")) return "ko";
        if (hasWord(c, "french")) return "fr";
        if (hasWord(c, "german")) return "de";
        if (hasWord(c, "spanish")) return "es";
        if (hasWord(c, "portuguese") || hasWord(c, "brazilian") || hasWord(c, "brazil")) return "pt";
        if (hasWord(c, "italian")) return "it";
        if (hasWord(c, "russian")) return "ru";
        if (hasWord(c, "arabic")) return "ar";
        if (hasWord(c, "thai")) return "th";
        if (hasWord(c, "vietnamese")) return "vi";
        if (hasWord(c, "indonesian")) return "id";
        if (hasWord(c, "turkish")) return "tr";
        if (hasWord(c, "polish")) return "pl";
        if (hasWord(c, "dutch")) return "nl";
        if (hasWord(c, "hindi")) return "hi";
        if (hasWord(c, "czech")) return "cs";
        if (hasWord(c, "ukrainian")) return "uk";
        if (hasWord(c, "bulgarian")) return "bg";
        if (hasWord(c, "bengali") || hasWord(c, "bangla")) return "bn";
        if (hasWord(c, "bosnian")) return "bs";
        if (hasWord(c, "catalan") || hasWord(c, "valencian")) return "ca";
        if (hasWord(c, "danish")) return "da";
        if (hasWord(c, "greek")) return "el";
        if (hasWord(c, "estonian")) return "et";
        if (hasWord(c, "persian") || hasWord(c, "farsi")) return "fa";
        if (hasWord(c, "finnish")) return "fi";
        if (hasWord(c, "hebrew")) return "he";
        if (hasWord(c, "croatian")) return "hr";
        if (hasWord(c, "hungarian")) return "hu";
        if (hasWord(c, "kazakh")) return "kk";
        if (hasWord(c, "lithuanian")) return "lt";
        if (hasWord(c, "latvian")) return "lv";
        if (hasWord(c, "macedonian")) return "mk";
        if (hasWord(c, "malay") || hasWord(c, "melayu")) return "ms";
        if (hasWord(c, "norwegian") || hasWord(c, "bokmal") || hasWord(c, "bokmål") || hasWord(c, "nynorsk")) return "nb";
        if (hasWord(c, "romanian") || hasWord(c, "moldavian") || hasWord(c, "moldovan")) return "ro";
        if (hasWord(c, "slovak")) return "sk";
        if (hasWord(c, "slovenian") || hasWord(c, "slovene")) return "sl";
        if (hasWord(c, "albanian")) return "sq";
        if (hasWord(c, "serbian")) return "sr";
        if (hasWord(c, "swedish")) return "sv";
        if (hasWord(c, "tamil")) return "ta";
        return null;
    }

    private static boolean hasWord(String text, String word) {
        int n = text.length(), m = word.length();
        int idx = text.indexOf(word);
        while (idx >= 0) {
            boolean leftOk = idx == 0 || !Character.isLetter(text.charAt(idx - 1));
            boolean rightOk = (idx + m == n) || !Character.isLetter(text.charAt(idx + m));
            if (leftOk && rightOk) return true;
            idx = text.indexOf(word, idx + 1);
        }
        return false;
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
