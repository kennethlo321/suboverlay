package com.suboverlay;

import static org.junit.Assert.*;

import java.util.ArrayList;
import java.util.List;
import org.junit.Test;

public class PickTest {
    private final List<Emby.Subtitle> all = new ArrayList<>();

    private Emby.Subtitle add(String language, String title) {
        Emby.Subtitle t = new Emby.Subtitle();
        t.language = language;
        t.title = title;
        t.sourceId = "s";
        t.index = all.size();
        t.text = true;
        t.forced = title.contains("Forced");
        all.add(t);
        return t;
    }

    @Test public void takesTheLanguageThatIsSpoken() {
        Emby.Subtitle ko = add("kor", "Korean"), ja = add("jpn", "Japanese"), en = add("eng", "English");
        assertSame(en, Pick.choose(all, "eng", null).other);
        assertSame(ko, Pick.choose(all, "kor", null).other);
        assertSame(ja, Pick.choose(all, "jpn", null).other);
        assertSame(en, Pick.choose(all, "tha", null).other);
        assertSame(en, Pick.choose(all, "kor", null).english);
        assertNull(Pick.choose(all, "kor", null).chinese);
    }

    @Test public void forcedComesLast() {
        Emby.Subtitle forced = add("eng", "English Forced"), ko = add("kor", "Korean");
        assertSame(ko, Pick.choose(all, "eng", null).other);
        assertNull(Pick.choose(all, "eng", null).english);
        all.remove(ko);
        assertSame(forced, Pick.choose(all, "eng", null).other);
    }

    @Test public void plainBeforeHardOfHearing() {
        add("eng", "English SDH");
        Emby.Subtitle en = add("eng", "English");
        assertSame(en, Pick.choose(all, "eng", null).other);
    }

    @Test public void chineseIsReadyMadeAndTraditionalFirst() {
        add("chi", "Chinese Simplified");
        Emby.Subtitle hant = add("zh-TW", "Chinese Traditional"), ko = add("kor", "Korean");
        Pick p = Pick.choose(all, "kor", null);
        assertSame(hant, p.chinese);
        assertSame(ko, p.other);
        assertSame(hant, p.used("zh"));
        assertSame(ko, p.used("src"));
    }

    @Test public void whatIsAskedForWins() {
        Emby.Subtitle zh = add("chi", "Chinese"), ko = add("kor", "Korean"), ja = add("jpn", "Japanese");
        Pick p = Pick.choose(all, "kor", ja);
        assertSame(ja, p.other);
        assertNull(p.chinese);
        assertSame(zh, Pick.choose(all, "kor", zh).chinese);
        assertSame(ko, Pick.choose(all, "kor", zh).other);
    }

    @Test public void picturesAreNoUse() {
        add("kor", "Korean").text = false;
        assertNull(Pick.choose(all, "kor", null).other);
    }

    @Test public void theNextEpisodeKeepsTheChoice() {
        add("kor", "Korean");
        add("jpn", "Japanese Forced");
        Emby.Subtitle ja = add("jpn", "Japanese");
        assertSame(ja, Pick.again(all, false, "old", 7, "jpn", "Japanese"));
        assertSame(ja, Pick.again(all, false, "old", 7, "ja", "Japanese (ASS)"));
        assertNull(Pick.again(all, false, "old", 7, "eng", "English"));
        assertSame(all.get(1), Pick.again(all, true, "s", 1, "jpn", ""));
        assertNull(Pick.again(all, true, "s", 9, "jpn", ""));
    }

    @Test public void normalizesAll26NewLanguagesWithAllThreeIsoCodesAndEnglishNames() {
        String[][] cases = {
                {"ar", "ara", "ara", "Arabic", "ar-SA", "ar_EG"},
                {"bg", "bul", "bul", "Bulgarian", "bg-BG", "bg_BG"},
                {"bn", "ben", "ben", "Bengali", "bn-BD", "bn_IN"},
                {"bs", "bos", "bos", "Bosnian", "bs-BA", "bs_BA"},
                {"ca", "cat", "cat", "Catalan", "ca-ES", "ca_ES"},
                {"da", "dan", "dan", "Danish", "da-DK", "da_DK"},
                {"el", "ell", "gre", "Greek", "el-GR", "el_GR"},
                {"et", "est", "est", "Estonian", "et-EE", "est-EE"},
                {"fa", "fas", "per", "Persian", "fa-IR", "Farsi"},
                {"fi", "fin", "fin", "Finnish", "fi-FI", "fi_FI"},
                {"he", "heb", "heb", "Hebrew", "iw", "iw-IL"},
                {"hr", "hrv", "scr", "Croatian", "hr-HR", "hr_HR"},
                {"hu", "hun", "hun", "Hungarian", "hu-HU", "hu_HU"},
                {"kk", "kaz", "kaz", "Kazakh", "kk-KZ", "kk_KZ"},
                {"lt", "lit", "lit", "Lithuanian", "lt-LT", "lt_LT"},
                {"lv", "lav", "lav", "Latvian", "lv-LV", "lv_LV"},
                {"mk", "mkd", "mac", "Macedonian", "mk-MK", "mk_MK"},
                {"ms", "msa", "may", "Malay", "ms-MY", "Bahasa Melayu"},
                {"nb", "nob", "nor", "Norwegian", "no", "nno"},
                {"ro", "ron", "rum", "Romanian", "ro-RO", "ro_RO"},
                {"sk", "slk", "slo", "Slovak", "sk-SK", "sk_SK"},
                {"sl", "slv", "slv", "Slovenian", "sl-SI", "Slovene"},
                {"sq", "sqi", "alb", "Albanian", "sq-AL", "sq_AL"},
                {"sr", "srp", "scc", "Serbian", "sr-Latn", "sr_Cyrl_RS"},
                {"sv", "swe", "swe", "Swedish", "sv-SE", "sv_SE"},
                {"ta", "tam", "tam", "Tamil", "ta-IN", "ta_IN"},
        };
        for (String[] row : cases) {
            String expected = row[0];
            for (String input : row) {
                assertEquals("Pick.lang failed for " + input, expected, Pick.lang(input));
                assertEquals("CaptionService.langFamily failed for " + input, expected, CaptionService.langFamily(input));
            }
        }
        assertEquals("nb", Pick.lang("Norwegian Bokmål"));
        assertEquals("nb", Pick.lang("Norwegian Bokmal"));
        assertEquals("nb", Pick.lang("nb-NO"));
        assertEquals("nb", Pick.lang("no-NO"));
    }

    @Test public void avoidsConfusingLanguageCodeCollisionsAndPreservesExisting20() {
        // Slovak vs Slovenian
        assertEquals("sk", Pick.lang("slo"));
        assertEquals("sk", Pick.lang("slk"));
        assertEquals("sl", Pick.lang("slv"));
        assertEquals("sl", Pick.lang("sl"));
        assertEquals("sl", Pick.lang("sl-SI"));
        // Serbian vs Croatian
        assertEquals("sr", Pick.lang("srp"));
        assertEquals("sr", Pick.lang("scc"));
        assertEquals("hr", Pick.lang("hrv"));
        assertEquals("hr", Pick.lang("scr"));
        // Estonian must NOT be misclassified as Spanish
        assertEquals("et", Pick.lang("est"));
        assertEquals("et", Pick.lang("est-EE"));
        assertEquals("et", Pick.lang("Estonian"));
        assertEquals("es", Pick.lang("es"));
        assertEquals("es", Pick.lang("es-419"));
        assertEquals("es", Pick.lang("spa"));
        assertEquals("es", Pick.lang("Spanish"));
        // Armenian must NOT be misclassified as Arabic
        assertNotEquals("ar", Pick.lang("arm"));
        assertNotEquals("ar", Pick.lang("hye"));
        assertNotEquals("ar", Pick.lang("Armenian"));
        assertEquals("ar", Pick.lang("ar"));
        assertEquals("ar", Pick.lang("ar-EG"));
        assertEquals("ar", Pick.lang("ara"));
        // Romanian "rum" must NOT be misclassified as Russian
        assertEquals("ro", Pick.lang("rum"));
        assertEquals("ro", Pick.lang("ron"));
        assertEquals("ru", Pick.lang("ru"));
        assertEquals("ru", Pick.lang("rus"));
        // Malayalam must NOT be misclassified as Malay
        assertNotEquals("ms", Pick.lang("Malayalam"));
        // Existing 20 languages remain unchanged
        assertEquals("zh", Pick.lang("zh-TW"));
        assertEquals("zh", Pick.lang("chi"));
        assertEquals("zh", Pick.lang("zho"));
        assertEquals("en", Pick.lang("eng"));
        assertEquals("ja", Pick.lang("jpn"));
        assertEquals("ko", Pick.lang("kor"));
        assertEquals("fr", Pick.lang("fre"));
        assertEquals("fr", Pick.lang("fra"));
        assertEquals("de", Pick.lang("ger"));
        assertEquals("de", Pick.lang("deu"));
        assertEquals("pt", Pick.lang("pt-BR"));
        assertEquals("pt", Pick.lang("pob"));
        assertEquals("it", Pick.lang("ita"));
        assertEquals("th", Pick.lang("tha"));
        assertEquals("vi", Pick.lang("vie"));
        assertEquals("id", Pick.lang("ind"));
        assertEquals("hi", Pick.lang("hin"));
        assertEquals("tr", Pick.lang("tur"));
        assertEquals("pl", Pick.lang("pol"));
        assertEquals("nl", Pick.lang("dut"));
        assertEquals("nl", Pick.lang("nld"));
        assertEquals("cs", Pick.lang("ces"));
        assertEquals("cs", Pick.lang("cze"));
        assertEquals("uk", Pick.lang("ukr"));
    }

    @Test public void bosnianTrackFallsBackToCroatianOnlyWhenBosnianMissing() {
        Emby.Subtitle hr = add("hrv", "Croatian");
        Emby.Subtitle sr = add("srp", "Serbian");
        Emby.Subtitle en = add("eng", "English");
        Pick pNoBs = Pick.choose(all, "eng", null);

        // No Bosnian track -> bs falls back to hr
        assertSame(hr, CaptionService.trackForLang(all, "bs", pNoBs));
        // Only bs falls back: sr does not fall back to hr, sk does not fall back to cs, etc.
        assertSame(sr, CaptionService.trackForLang(all, "sr", pNoBs));
        assertNull(CaptionService.trackForLang(all, "sl", pNoBs));
        assertTrue(CaptionService.langMatches("bs", "hr"));
        assertTrue(CaptionService.langMatches("bs", "bs"));
        assertFalse(CaptionService.langMatches("hr", "bs"));
        assertFalse(CaptionService.langMatches("sr", "hr"));
        assertFalse(CaptionService.langMatches("sk", "cs"));

        // When true Bosnian track exists, it takes priority over Croatian
        Emby.Subtitle bs = add("bos", "Bosnian");
        Pick pWithBs = Pick.choose(all, "eng", null);
        assertSame(bs, CaptionService.trackForLang(all, "bs", pWithBs));
        assertSame(hr, CaptionService.trackForLang(all, "hr", pWithBs));
        assertSame(en, CaptionService.trackForLang(all, "en", pWithBs));
    }
}
