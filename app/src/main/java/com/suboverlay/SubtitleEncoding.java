package com.suboverlay;

import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.Charset;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.util.Locale;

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

    static String[] charsetsForLang(String norm) {
        if (norm.equals("zh-tw") || norm.equals("zh-hk") || norm.equals("zh-hant")
                || norm.equals("cht") || norm.equals("zht") || norm.equals("big5")) {
            return new String[] {"Big5", "GB18030"};
        }
        if (norm.equals("zh-cn") || norm.equals("zh-sg") || norm.equals("zh-hans")
                || norm.equals("chs") || norm.equals("zhs") || norm.equals("gbk") || norm.equals("gb18030")) {
            return new String[] {"GB18030", "Big5"};
        }
        if (norm.startsWith("ja") || norm.equals("jpn")) {
            return new String[] {"Shift_JIS", "EUC-JP"};
        }
        if (norm.startsWith("ko") || norm.equals("kor")) {
            return new String[] {"x-windows-949", "MS949", "EUC-KR"};
        }
        if (norm.startsWith("ru") || norm.equals("rus") || norm.startsWith("uk") || norm.equals("ukr")) {
            return new String[] {"windows-1251"};
        }
        if (norm.startsWith("pl") || norm.equals("pol") || norm.startsWith("cs") || norm.equals("ces") || norm.equals("cze")) {
            return new String[] {"windows-1250"};
        }
        if (norm.startsWith("tr") || norm.equals("tur")) {
            return new String[] {"windows-1254"};
        }
        if (norm.startsWith("th") || norm.equals("tha")) {
            return new String[] {"windows-874", "TIS-620"};
        }
        if (norm.startsWith("ar") || norm.equals("ara")) {
            return new String[] {"windows-1256"};
        }
        if (norm.startsWith("vi") || norm.equals("vie")) {
            return new String[] {"windows-1258"};
        }
        return new String[] {"windows-1252"};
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
