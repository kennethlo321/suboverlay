package com.suboverlay;

import android.icu.text.Transliterator;
import android.os.Build;
import java.nio.charset.Charset;
import java.nio.charset.CharsetEncoder;
import java.util.ArrayList;
import java.util.List;

/**
 * Turns a line in Simplified Chinese into Traditional. Gemini is asked for Traditional and now and then forgets. Lines
 * that are Traditional already are left alone: some characters (后, 只, 里) are right in both and must not be changed.
 */
final class Traditional {
    private static final String ALSO_IN_BIG5 = "个来国会当体无万与号点听礼双医声归么优价儿党厂圣坏庄异怀怜惊扰机构极气洁确种离网胜荐虫触赶适宁吨愿复茧蚕";
    // ^ simplified, though Big5 has them too. Not 灶, 痴, 据, 杰, 范 and the like: those are right in Traditional as well
    private static final String FINE = "着裏台沉";                                    // Hong Kong usage: stays as it is
    private static Transliterator converter, back;
    private static CharsetEncoder big5;
    private static boolean tried;

    private Traditional() {}

    static synchronized String of(String s) {
        if (!tried) {
            tried = true;
            try {
                if (Build.VERSION.SDK_INT >= 29) {
                    back = Transliterator.getInstance("Traditional-Simplified");
                    converter = Transliterator.getInstance("Simplified-Traditional");
                }
                big5 = Charset.forName("Big5").newEncoder();
            } catch (RuntimeException notHere) { converter = null; }
        }
        if (converter == null) return s;
        boolean simplified = false, traditional = false;
        for (int i = 0; i < s.length() && !simplified; i++) simplified = simplified(s.charAt(i));
        if (!simplified) return s;
        for (int i = 0; i < s.length() && !traditional; i++) traditional = !simplified(s.charAt(i)) && traditional(s.charAt(i));
        // Whole, so that 头发 and 发现 come out right. A Traditional line with a slip in it: only the slip
        String all = traditional ? null : converter.transliterate(s);
        if (all != null && all.length() != s.length()) return all;
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (all != null) out.append(FINE.indexOf(c) >= 0 ? c : all.charAt(i));
            else out.append(simplified(c) ? converter.transliterate(String.valueOf(c)) : c);
        }
        return out.toString();
    }

    /** Only ever simplified: not those that are right in both. */
    private static boolean simplified(char c) {
        if (c < 0x4E00 || c > 0x9FFF || FINE.indexOf(c) >= 0) return false;
        return ALSO_IN_BIG5.indexOf(c) >= 0 || (!big5.canEncode(c) && !converter.transliterate(String.valueOf(c)).equals(String.valueOf(c)));
    }

    /** Never found in Simplified. 著, 乾, 瞭, 藉 and 徵 are, now and then. */
    private static boolean traditional(char c) {
        return c >= 0x4E00 && c <= 0x9FFF && "著乾瞭藉徵".indexOf(c) < 0 && !back.transliterate(String.valueOf(c)).equals(String.valueOf(c));
    }

    static List<Srt.Cue> all(List<Srt.Cue> cues) {
        List<Srt.Cue> out = new ArrayList<>();
        for (Srt.Cue c : cues) out.add(new Srt.Cue(c.start, c.end, of(c.text)));
        return out;
    }
}
