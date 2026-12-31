package com.suboverlay;

import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.Charset;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;

/**
 * Shared subtitle text decoder used by local sidecar files, online subtitles, and Plex external subtitles.
 * Order: BOM (UTF-8 / UTF-16) -> strict UTF-8 -> language-specific legacy charset -> Big5 vs GB18030 heuristic -> windows-1252.
 */
final class SubtitleEncoding {
    private SubtitleEncoding() {}

    static String decode(byte[] bytes, String langHint) {
        return decode(bytes, bytes == null ? 0 : bytes.length, langHint);
    }

    static String decode(byte[] bytes, int len, String langHint) {
        if (bytes == null || len <= 0) return "";
        int n = Math.min(len, bytes.length);

        // 1. BOM detection
        if (n >= 3 && (bytes[0] & 0xFF) == 0xEF && (bytes[1] & 0xFF) == 0xBB && (bytes[2] & 0xFF) == 0xBF) {
            return new String(bytes, 3, n - 3, StandardCharsets.UTF_8);
        }
        if (n >= 2 && (bytes[0] & 0xFF) == 0xFF && (bytes[1] & 0xFF) == 0xFE) {
            return new String(bytes, 2, n - 2, StandardCharsets.UTF_16LE);
        }
        if (n >= 2 && (bytes[0] & 0xFF) == 0xFE && (bytes[1] & 0xFF) == 0xFF) {
            return new String(bytes, 2, n - 2, StandardCharsets.UTF_16BE);
        }

        // 2. Strict UTF-8
        String utf8 = tryStrict(bytes, n, StandardCharsets.UTF_8);
        if (utf8 != null) return utf8;

        // 3. Language-specific legacy charset
        String norm = normalizeHint(langHint);
        if (!norm.isEmpty() && !isAmbiguousChinese(norm)) {
            if (isSerbianHint(norm)) {
                String sr = decodeSerbianLegacy(bytes, n);
                if (sr != null) return sr;
            }
            String[] candidates = charsetsForLang(norm);
            for (String csName : candidates) {
                String decoded = tryStrictByName(bytes, n, csName);
                if (decoded != null) return decoded;
            }
            // Relaxed decode with primary language charset if strict failed on minor bad bytes
            if (candidates.length > 0) {
                String relaxed = tryRelaxedByName(bytes, n, candidates[0]);
                if (relaxed != null) return relaxed;
            }
        }

        // 4. Unknown language or generic Chinese: compare Big5 vs GB18030 by plausibility
        String big5 = tryStrictByName(bytes, n, "Big5");
        String gb = tryStrictByName(bytes, n, "GB18030");
        if (big5 != null && gb != null) {
            return cjkPlausibility(big5) >= cjkPlausibility(gb) ? big5 : gb;
        }
        if (big5 != null) return big5;
        if (gb != null) return gb;

        // 5. Fallback to windows-1252, then UTF-8 replacement
        String win1252 = tryRelaxedByName(bytes, n, "windows-1252");
        return win1252 != null ? win1252 : new String(bytes, 0, n, StandardCharsets.UTF_8);
    }

    private static String normalizeHint(String langHint) {
        if (langHint == null) return "";
        return langHint.trim().toLowerCase(Locale.ROOT).replace('_', '-');
    }

    private static boolean isAmbiguousChinese(String norm) {
        return "zh".equals(norm) || "chi".equals(norm) || "zho".equals(norm) || "und".equals(norm);
    }

    private static boolean isSerbianHint(String norm) {
        return "sr".equals(Pick.lang(norm));
    }

    static String[] charsetsForLang(String norm) {
        if (norm == null || norm.isEmpty()) return new String[] {"windows-1252"};
        if (norm.equals("zh-tw") || norm.equals("zh-hk") || norm.equals("zh-hant")
                || norm.equals("cht") || norm.equals("zht") || norm.equals("big5")) {
            return new String[] {"Big5", "GB18030"};
        }
        if (norm.equals("zh-cn") || norm.equals("zh-sg") || norm.equals("zh-hans")
                || norm.equals("chs") || norm.equals("zhs") || norm.equals("gbk") || norm.equals("gb18030")) {
            return new String[] {"GB18030", "Big5"};
        }
        String canon = Pick.lang(norm);
        switch (canon) {
            case "ja":
                return new String[] {"Shift_JIS", "EUC-JP"};
            case "ko":
                return new String[] {"x-windows-949", "MS949", "EUC-KR"};
            case "ru": case "uk": case "bg": case "mk": case "kk":
                return new String[] {"windows-1251"};
            case "pl": case "cs": case "hr": case "bs": case "sl": case "sk": case "hu": case "ro": case "sq":
                return new String[] {"windows-1250"};
            case "sr":
                return new String[] {"windows-1250", "windows-1251"};
            case "el":
                return new String[] {"windows-1253"};
            case "tr":
                return new String[] {"windows-1254"};
            case "he":
                return new String[] {"windows-1255"};
            case "ar": case "fa":
                return new String[] {"windows-1256"};
            case "et": case "lt": case "lv":
                return new String[] {"windows-1257"};
            case "vi":
                return new String[] {"windows-1258"};
            case "th":
                return new String[] {"windows-874", "TIS-620"};
            default:
                return new String[] {"windows-1252"};
        }
    }

    /**
     * Serbian legacy subtitles exist in both Latin (windows-1250) and Cyrillic (windows-1251).
     * Tries strict windows-1250 and strict windows-1251 first, then chooses the more plausible script.
     */
    private static String decodeSerbianLegacy(byte[] bytes, int n) {
        String win1250 = tryStrictByName(bytes, n, "windows-1250");
        String win1251 = tryStrictByName(bytes, n, "windows-1251");
        if (win1250 != null && win1251 != null) {
            return scoreSerbian1250(win1250) >= scoreSerbian1251(win1251) ? win1250 : win1251;
        }
        if (win1250 != null) return win1250;
        if (win1251 != null) return win1251;
        String r1250 = tryRelaxedByName(bytes, n, "windows-1250");
        String r1251 = tryRelaxedByName(bytes, n, "windows-1251");
        if (r1250 != null && r1251 != null) {
            return scoreSerbian1250(r1250) >= scoreSerbian1251(r1251) ? r1250 : r1251;
        }
        return r1250 != null ? r1250 : r1251;
    }

    private static final String SR_LATIN_DIACRITICS = "čćđšžČĆĐŠŽ";
    private static final String SR_CYRILLIC_UNIQUE = "ЂђЈјЉљЊњЋћЏџ";
    private static final String NON_SR_CYRILLIC = "ЁёЙйЩщЪъЫыЬьЭэЮюЯяЄєІіЇїҐґ";

    private static final Set<String> SR_LATIN_WORDS = new HashSet<>(Arrays.asList(
            "što", "šta", "će", "ću", "ćeš", "ćemo", "ćete", "već", "još", "može", "možda",
            "čovek", "život", "nešto", "ništa", "zašto", "dobro", "kako", "nije", "sam",
            "smo", "ste", "ali", "ovo", "tako", "samo", "ovde", "znam", "kada", "gde", "hoću", "doći"
    ));

    private static final Set<String> SR_CYRILLIC_WORDS = new HashSet<>(Arrays.asList(
            "што", "шта", "ће", "ћу", "ћеш", "ћемо", "ћете", "већ", "још", "може", "можда",
            "човек", "живот", "нешто", "ништа", "зашто", "добро", "како", "није", "сам",
            "смо", "сте", "али", "ово", "тако", "само", "овде", "знам", "када", "где",
            "да", "не", "је", "су", "за", "од", "на", "са", "хоћу", "доћи"
    ));

    private static int scoreSerbian1250(String text) {
        int score = 0;
        int limit = Math.min(text.length(), 4000);
        int wordAscii = 0, wordNonAscii = 0;
        StringBuilder word = new StringBuilder(24);

        for (int i = 0; i <= limit; i++) {
            char c = i < limit ? text.charAt(i) : ' ';
            if ((c >= 'A' && c <= 'Z') || (c >= 'a' && c <= 'z')) {
                score += 2;
                wordAscii++;
                word.append(Character.toLowerCase(c));
            } else if (SR_LATIN_DIACRITICS.indexOf(c) >= 0) {
                score += 6;
                wordNonAscii++;
                word.append(Character.toLowerCase(c));
            } else if (Character.isLetter(c)) {
                score -= 8;
                wordNonAscii++;
                word.append(Character.toLowerCase(c));
            } else {
                if (word.length() > 0) {
                    if (SR_LATIN_WORDS.contains(word.toString())) score += 10;
                    int totalW = wordAscii + wordNonAscii;
                    if (totalW >= 2 && wordNonAscii * 2 > totalW) score -= 10;
                    word.setLength(0);
                    wordAscii = 0;
                    wordNonAscii = 0;
                }
                if (i < limit) {
                    if (c == '\r' || c == '\n' || c == '\t' || (c >= 0x20 && c <= 0x7E)
                            || c == '–' || c == '—' || c == '…' || c == '„' || c == '“' || c == '”'
                            || c == '‘' || c == '’' || c == '«' || c == '»' || c == '\u00A0') {
                        // Neutral ASCII and common punctuation
                    } else if (c < 0x20 || c == 0xFFFD || (c >= 0xE000 && c <= 0xF8FF)) {
                        score -= 15;
                    } else {
                        score -= 8;
                    }
                }
            }
        }
        return score;
    }

    private static int scoreSerbian1251(String text) {
        int score = 0;
        int limit = Math.min(text.length(), 4000);
        int pureCyrWords = 0, mixedWords = 0;
        boolean wordHasLat = false, wordHasCyr = false;
        boolean wordHasLower = false, wordHasUpperAfterFirst = false, wordWeirdCase = false;
        int wordLen = 0;
        StringBuilder word = new StringBuilder(24);

        for (int i = 0; i <= limit; i++) {
            char c = i < limit ? text.charAt(i) : ' ';
            boolean isLat = (c >= 'A' && c <= 'Z') || (c >= 'a' && c <= 'z');
            boolean isCyr = c >= 0x0400 && c <= 0x04FF && Character.isLetter(c);
            if (isLat || isCyr) {
                if (isLat) {
                    wordHasLat = true;
                } else {
                    wordHasCyr = true;
                    if (SR_CYRILLIC_UNIQUE.indexOf(c) >= 0) {
                        score += 6;
                    } else if (NON_SR_CYRILLIC.indexOf(c) >= 0) {
                        score -= 2;
                    } else {
                        score += 3;
                    }
                    if (Character.isUpperCase(c)) {
                        if (wordLen > 0) wordHasUpperAfterFirst = true;
                        if (wordHasLower) wordWeirdCase = true;
                    } else if (Character.isLowerCase(c)) {
                        wordHasLower = true;
                        if (wordHasUpperAfterFirst) wordWeirdCase = true;
                    }
                }
                word.append(Character.toLowerCase(c));
                wordLen++;
            } else {
                if (wordLen > 0) {
                    if (wordHasCyr && wordHasLat) {
                        mixedWords++;
                        score -= 25;
                    } else if (wordHasCyr) {
                        pureCyrWords++;
                        if (wordWeirdCase) score -= 8;
                        if (SR_CYRILLIC_WORDS.contains(word.toString())) score += 10;
                    }
                    word.setLength(0);
                    wordHasLat = false;
                    wordHasCyr = false;
                    wordHasLower = false;
                    wordHasUpperAfterFirst = false;
                    wordWeirdCase = false;
                    wordLen = 0;
                }
                if (i < limit) {
                    if (c == '\r' || c == '\n' || c == '\t' || (c >= 0x20 && c <= 0x7E)
                            || c == '–' || c == '—' || c == '…' || c == '„' || c == '“' || c == '”'
                            || c == '‘' || c == '’' || c == '«' || c == '»' || c == '№' || c == '\u00A0') {
                        // Neutral ASCII and common punctuation
                    } else if (c < 0x20 || c == 0xFFFD || (c >= 0xE000 && c <= 0xF8FF)) {
                        score -= 15;
                    } else {
                        score -= 8;
                    }
                }
            }
        }
        if (pureCyrWords == 0 && mixedWords > 0) score -= 30;
        return score;
    }

    static String tryStrict(byte[] bytes, int len, Charset cs) {
        try {
            return cs.newDecoder()
                    .onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT)
                    .decode(ByteBuffer.wrap(bytes, 0, len))
                    .toString();
        } catch (CharacterCodingException e) {
            return null;
        }
    }

    static String tryStrictByName(byte[] bytes, int len, String charsetName) {
        try {
            if (!Charset.isSupported(charsetName)) return null;
            return tryStrict(bytes, len, Charset.forName(charsetName));
        } catch (Exception e) {
            return null;
        }
    }

    private static String tryRelaxedByName(byte[] bytes, int len, String charsetName) {
        try {
            if (!Charset.isSupported(charsetName)) return null;
            return new String(bytes, 0, len, Charset.forName(charsetName));
        } catch (Exception e) {
            return null;
        }
    }

    /**
     * Scores decoded CJK text plausibility for disambiguating Big5 vs GB18030 when no language hint is available.
     * Rewards common CJK ideographs & CJK punctuation; penalizes control chars, PUA, and obscure symbol blocks.
     */
    private static int cjkPlausibility(String text) {
        int score = 0;
        int limit = Math.min(text.length(), 4000);
        for (int i = 0; i < limit; i++) {
            char c = text.charAt(i);
            if (c >= 0x4E00 && c <= 0x9FFF) {
                score += 2;
                // Bonus for top-frequency Chinese subtitle characters
                if (COMMON_ZH.indexOf(c) >= 0) score += 6;
            } else if ((c >= 0x3000 && c <= 0x303F) || (c >= 0xFF00 && c <= 0xFFEF)) {
                score += 1;
            } else if (c == '\r' || c == '\n' || c == '\t' || (c >= 0x20 && c <= 0x7E)) {
                // neutral ASCII
            } else if (c < 0x20 || (c >= 0xE000 && c <= 0xF8FF) || c == 0xFFFD) {
                score -= 10;
            } else {
                score -= 3;
            }
        }
        return score;
    }

    // High-frequency Chinese characters spanning both Traditional and Simplified subtitles
    private static final String COMMON_ZH =
            "的一是不了人我在有他這為之大來以個中上們到說國和地也子時道出而要於就下得可你年生"
            + "这为来个们说国时于对会没还进过让给从那请谢问听见看知觉想爱快好坏真假吗呢吧啊哦"
            + "對會沒還進過讓給從請謝問聽見看覺愛壞嗎呢吧啊哦什麼怎麼為什麼";
}
