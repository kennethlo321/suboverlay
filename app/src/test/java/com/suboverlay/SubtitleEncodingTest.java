package com.suboverlay;

import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import org.junit.Test;

import static org.junit.Assert.*;

/** Unit tests for legacy subtitle encoding selection across all supported subtitle languages. */
public class SubtitleEncodingTest {

    @Test
    public void mapsLegacyCharsetsByLanguageHint() {
        // windows-1250
        for (String lang : new String[] {"pl", "cs", "hr", "bs", "sl", "sk", "hu", "ro", "sq",
                "hrv", "scr", "bos", "slv", "slk", "slo", "hun", "ron", "rum", "sqi", "alb"}) {
            assertEquals("Expected windows-1250 for " + lang,
                    "windows-1250", SubtitleEncoding.charsetsForLang(lang)[0]);
        }
        // windows-1251
        for (String lang : new String[] {"ru", "uk", "bg", "mk", "kk",
                "rus", "ukr", "bul", "mkd", "mac", "kaz"}) {
            assertEquals("Expected windows-1251 for " + lang,
                    "windows-1251", SubtitleEncoding.charsetsForLang(lang)[0]);
        }
        // windows-1253 (Greek)
        for (String lang : new String[] {"el", "ell", "gre"}) {
            assertEquals("windows-1253", SubtitleEncoding.charsetsForLang(lang)[0]);
        }
        // windows-1255 (Hebrew)
        for (String lang : new String[] {"he", "heb", "iw"}) {
            assertEquals("windows-1255", SubtitleEncoding.charsetsForLang(lang)[0]);
        }
        // windows-1256 (Arabic & Persian)
        for (String lang : new String[] {"ar", "ara", "fa", "fas", "per"}) {
            assertEquals("windows-1256", SubtitleEncoding.charsetsForLang(lang)[0]);
        }
        // windows-1257 (Baltic: Estonian, Lithuanian, Latvian)
        for (String lang : new String[] {"et", "est", "lt", "lit", "lv", "lav"}) {
            assertEquals("windows-1257", SubtitleEncoding.charsetsForLang(lang)[0]);
        }
        // Others default to windows-1252
        for (String lang : new String[] {"en", "de", "es", "fr", "it", "nl", "pt-BR",
                "ca", "da", "fi", "ms", "nb", "sv", "bn", "ta"}) {
            assertEquals("Expected windows-1252 for " + lang,
                    "windows-1252", SubtitleEncoding.charsetsForLang(lang)[0]);
        }
    }

    @Test
    public void decodesWindows1250LanguagesAccurately() {
        Charset cp1250 = Charset.forName("windows-1250");
        assertDecodes("hr", "Dobro jutro, kako ste? Čovjek želi doći što prije.", cp1250);
        assertDecodes("bs", "Možeš li doći večeras? Ništa ne brini.", cp1250);
        assertDecodes("sl", "Živjo, kako si? Čas je za večerjo.", cp1250);
        assertDecodes("sk", "Ďakujem pekne, môžem prísť neskôr.", cp1250);
        assertDecodes("hu", "Köszönöm szépen, gyönyörű idő van.", cp1250);
        assertDecodes("ro", "Bună dimineaţa, mulţumesc şi ne vedem mâine.", cp1250);
        assertDecodes("sq", "Përshëndetje, si jeni? Faleminderit shumë për çdo gjë.", cp1250);
    }

    @Test
    public void decodesWindows1251_1253_1255_1256_1257_1252LanguagesAccurately() {
        Charset cp1251 = Charset.forName("windows-1251");
        assertDecodes("bg", "Здравей, как си? Аз съм добре, благодаря ти много.", cp1251);
        assertDecodes("mk", "Добро утро, како си? Веќе е доцна, довидување.", cp1251);
        assertDecodes("kk", "Астана мен Алматы — улкен калалар.", cp1251);

        Charset cp1253 = Charset.forName("windows-1253");
        assertDecodes("el", "Καλημέρα, πώς είσαι; Όλα είναι καλά.", cp1253);

        Charset cp1255 = Charset.forName("windows-1255");
        assertDecodes("he", "שלום לכולם, מה שלומכם היום?", cp1255);
        assertDecodes("iw", "שלום לכולם, מה שלומכם היום?", cp1255);

        Charset cp1256 = Charset.forName("windows-1256");
        assertDecodes("ar", "مرحبا بالعالم، كيف حالك اليوم؟", cp1256);
        assertDecodes("fa", "سلام، حال شما چطور است؟ پدر و گربه هستند.", cp1256);

        Charset cp1257 = Charset.forName("windows-1257");
        assertDecodes("et", "Tere! Šokolaad ja žurnaal, kõik läheb hästi.", cp1257);
        assertDecodes("est", "Tere! Šokolaad ja žurnaal, kõik läheb hästi.", cp1257);
        assertDecodes("lt", "Labas rytas! Ačiū labai, viskas gerai, žinau kodėl.", cp1257);
        assertDecodes("lv", "Labrīt! Paldies, ļoti labi, es zinu kāpēc.", cp1257);

        Charset cp1252 = Charset.forName("windows-1252");
        assertDecodes("da", "Hvad gør vi nu? Måske ses vi på lørdag.", cp1252);
        assertDecodes("sv", "Varför är det så? Vi ses här på lördag.", cp1252);
        assertDecodes("ca", "Això és molt bo, gràcies per tot!", cp1252);
    }

    @Test
    public void serbianDisambiguatesLegacyWindows1250LatinAndWindows1251CyrillicWithoutTransliteration() {
        Charset cp1250 = Charset.forName("windows-1250");
        Charset cp1251 = Charset.forName("windows-1251");

        // 1. Serbian Latin encoded in windows-1250
        String srLatin = "Dobro jutro! Šta radiš? Nešto već znam, hoćeš li doći?";
        byte[] latinBytes = srLatin.getBytes(cp1250);
        assertEquals(srLatin, SubtitleEncoding.decode(latinBytes, "sr"));
        assertEquals(srLatin, SubtitleEncoding.decode(latinBytes, "srp"));
        assertEquals(srLatin, SubtitleEncoding.decode(latinBytes, "scc"));

        // 2. Serbian Cyrillic encoded in windows-1251 (no unmapped 1250 byte -> both strict 1250 and 1251 succeed!)
        String srCyrAmbig = "Добро јутро! Шта радиш? Нешто већ знам, хоћеш ли доћи?";
        byte[] cyrAmbigBytes = srCyrAmbig.getBytes(cp1251);
        assertNotNull("Expected strict windows-1250 to succeed for this byte sequence",
                SubtitleEncoding.tryStrictByName(cyrAmbigBytes, cyrAmbigBytes.length, "windows-1250"));
        assertNotNull("Expected strict windows-1251 to succeed for this byte sequence",
                SubtitleEncoding.tryStrictByName(cyrAmbigBytes, cyrAmbigBytes.length, "windows-1251"));
        assertEquals(srCyrAmbig, SubtitleEncoding.decode(cyrAmbigBytes, "sr"));

        // 3. Serbian Cyrillic containing 'ђ' (0x90, unmapped in windows-1250 -> strict 1250 rejects, strict 1251 succeeds)
        String srCyrDje = "Дођи овамо, молим те! Нешто већ знам.";
        byte[] cyrDjeBytes = srCyrDje.getBytes(cp1251);
        assertEquals(srCyrDje, SubtitleEncoding.decode(cyrDjeBytes, "sr"));

        // 4. UTF-8 Serbian Cyrillic and Latin are preserved as-is without conversion
        assertEquals(srCyrDje, SubtitleEncoding.decode(srCyrDje.getBytes(StandardCharsets.UTF_8), "sr"));
        assertEquals(srLatin, SubtitleEncoding.decode(srLatin.getBytes(StandardCharsets.UTF_8), "sr"));
    }

    private static void assertDecodes(String hint, String expected, Charset legacyCharset) {
        byte[] encoded = expected.getBytes(legacyCharset);
        assertEquals("Failed decoding hint=" + hint + " with " + legacyCharset.name(),
                expected, SubtitleEncoding.decode(encoded, hint));
    }
}
