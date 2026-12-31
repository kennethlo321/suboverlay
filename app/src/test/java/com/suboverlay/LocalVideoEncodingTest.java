package com.suboverlay;

import java.io.ByteArrayOutputStream;
import java.nio.ByteBuffer;
import java.nio.CharBuffer;
import java.nio.charset.Charset;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.text.Normalizer;
import org.junit.Test;

import static org.junit.Assert.*;

/**
 * Unit tests for LocalVideo.looksLikeLanguage and LocalVideo.decodeTextBytes across all
 * legacy-encoding languages in SubtitleEncoding.charsetsForLang.
 */
public class LocalVideoEncodingTest {

    private static final String BIG5_SRT =
            "1\n00:00:01,000 --> 00:00:03,000\n你好，今天天氣真不錯。\n\n"
                    + "2\n00:00:04,000 --> 00:00:06,000\n我們一起去看電影吧，謝謝你！\n";

    private static final String GB18030_SRT =
            "1\n00:00:01,000 --> 00:00:03,000\n你好，今天天气真不错。\n\n"
                    + "2\n00:00:04,000 --> 00:00:06,000\n我们一起去看电影吧，谢谢你！\n";

    private static final String FRENCH_GENERAL_SRT =
            "1\n00:00:01,000 --> 00:00:03,000\nBonjour, c'est très bien !\n\n"
                    + "2\n00:00:04,000 --> 00:00:06,000\nPeut-être où nous étions, déjà près de la fenêtre.\n";

    // French with only ê / œ -> decodes to Polish-looking ę / ś in windows-1250
    private static final String FRENCH_PL_TRAP_SRT =
            "1\n00:00:01,000 --> 00:00:03,000\nMême sa sœur est prête.\n\n"
                    + "2\n00:00:04,000 --> 00:00:06,000\nPeut-être demain matin.\n";

    // French with only è / ù / é -> decodes to Czech-looking č / ů / é in windows-1250
    private static final String FRENCH_CS_TRAP_SRT =
            "1\n00:00:01,000 --> 00:00:03,000\nTrès bien, où est mon père ?\n\n"
                    + "2\n00:00:04,000 --> 00:00:06,000\nIl est très fatigué.\n";

    // French with only ç / û -> valid Turkish diacritics in windows-1254
    private static final String FRENCH_TR_TRAP_SRT =
            "1\n00:00:01,000 --> 00:00:03,000\nBen, ça va ?\n\n"
                    + "2\n00:00:04,000 --> 00:00:06,000\nOui, c'est sûr !\n";

    // French with only à / ô / é / ù -> valid Vietnamese diacritics in windows-1258
    private static final String FRENCH_VI_TRAP_SRT =
            "1\n00:00:01,000 --> 00:00:03,000\nVoilà, il est à côté.\n\n"
                    + "2\n00:00:04,000 --> 00:00:06,000\nOù est-il ? C'est déjà fini.\n";

    private static final String[] ALL_PRIMARY_LANGS = {
            null, "", "src", "und", "zh-TW", "zh-CN", "en", "fr", "de", "es", "it", "nl", "pt-BR",
            "ja", "jpn", "ko", "kor", "ru", "rus", "uk", "ukr",
            "pl", "pol", "cs", "ces", "cze", "tr", "tur",
            "th", "tha", "ar", "ara", "vi", "vie"
    };

    private static byte[] encodeStrict(String text, String charsetName) throws Exception {
        ByteBuffer bb = Charset.forName(charsetName).newEncoder()
                .onMalformedInput(CodingErrorAction.REPORT)
                .onUnmappableCharacter(CodingErrorAction.REPORT)
                .encode(CharBuffer.wrap(text));
        byte[] out = new byte[bb.remaining()];
        bb.get(out);
        return out;
    }

    private static byte[] concat(byte[] a, byte[] b) {
        ByteArrayOutputStream out = new ByteArrayOutputStream(a.length + b.length);
        out.write(a, 0, a.length);
        out.write(b, 0, b.length);
        return out.toByteArray();
    }

    // =========================================================================
    // Polish (windows-1250)
    // =========================================================================

    @Test
    public void polishWindows1250PositiveAndShort() throws Exception {
        String realDevice = "Dziękuję, świetnie. Jutro będzie później.";
        byte[] bytes = encodeStrict(realDevice, "windows-1250");
        assertEquals(realDevice, LocalVideo.decodeTextBytes(bytes, bytes.length, null, "pl"));
        assertEquals(realDevice, LocalVideo.decodeTextBytes(bytes, bytes.length, null, "pol"));
        assertTrue(LocalVideo.looksLikeLanguage(realDevice, "pl"));

        String shortSrt = "1\n00:00:01,000 --> 00:00:03,000\n<i>Cześć, jak się masz?</i>\n\n"
                + "2\n00:00:04,000 --> 00:00:06,000\nDziękuję, wszystko w porządku. Zaraz przyjdę.\n";
        byte[] srtBytes = encodeStrict(shortSrt, "windows-1250");
        assertEquals(shortSrt, LocalVideo.decodeTextBytes(srtBytes, srtBytes.length, null, "pl-PL"));
    }

    @Test
    public void polishNegativeRejectsFrenchCzechAndCjk() throws Exception {
        String frTrapIn1250 = new String(encodeStrict(FRENCH_PL_TRAP_SRT, "windows-1252"), Charset.forName("windows-1250"));
        assertFalse(LocalVideo.looksLikeLanguage(frTrapIn1250, "pl"));

        String frGenIn1250 = new String(encodeStrict(FRENCH_GENERAL_SRT, "windows-1252"), Charset.forName("windows-1250"));
        assertFalse(LocalVideo.looksLikeLanguage(frGenIn1250, "pl"));

        String czech = "Děkuji, příště přijdu včas.";
        assertFalse(LocalVideo.looksLikeLanguage(czech, "pl"));

        String big5In1250 = new String(encodeStrict(BIG5_SRT, "Big5"), Charset.forName("windows-1250"));
        assertFalse(LocalVideo.looksLikeLanguage(big5In1250, "pl"));

        String gbIn1250 = new String(encodeStrict(GB18030_SRT, "GB18030"), Charset.forName("windows-1250"));
        assertFalse(LocalVideo.looksLikeLanguage(gbIn1250, "pl"));
    }

    // =========================================================================
    // Czech (windows-1250)
    // =========================================================================

    @Test
    public void czechWindows1250PositiveAndShort() throws Exception {
        String realDevice = "Děkuji, příště přijdu včas.";
        byte[] bytes = encodeStrict(realDevice, "windows-1250");
        assertEquals(realDevice, LocalVideo.decodeTextBytes(bytes, bytes.length, null, "cs"));
        assertEquals(realDevice, LocalVideo.decodeTextBytes(bytes, bytes.length, null, "ces"));
        assertEquals(realDevice, LocalVideo.decodeTextBytes(bytes, bytes.length, null, "cze"));
        assertTrue(LocalVideo.looksLikeLanguage(realDevice, "cs"));

        String shortSrt = "1\n00:00:01,000 --> 00:00:03,000\nPromiň, nerozumím.\n\n"
                + "2\n00:00:04,000 --> 00:00:06,000\nMůžeš to zopakovat? Děkuji moc.\n";
        byte[] srtBytes = encodeStrict(shortSrt, "windows-1250");
        assertEquals(shortSrt, LocalVideo.decodeTextBytes(srtBytes, srtBytes.length, null, "cs-CZ"));
    }

    @Test
    public void czechNegativeRejectsFrenchPolishAndCjk() throws Exception {
        String frTrapIn1250 = new String(encodeStrict(FRENCH_CS_TRAP_SRT, "windows-1252"), Charset.forName("windows-1250"));
        assertFalse(LocalVideo.looksLikeLanguage(frTrapIn1250, "cs"));

        String frGenIn1250 = new String(encodeStrict(FRENCH_GENERAL_SRT, "windows-1252"), Charset.forName("windows-1250"));
        assertFalse(LocalVideo.looksLikeLanguage(frGenIn1250, "cs"));

        String polish = "Dziękuję, świetnie. Jutro będzie później.";
        assertFalse(LocalVideo.looksLikeLanguage(polish, "cs"));

        String big5In1250 = new String(encodeStrict(BIG5_SRT, "Big5"), Charset.forName("windows-1250"));
        assertFalse(LocalVideo.looksLikeLanguage(big5In1250, "cs"));

        String gbIn1250 = new String(encodeStrict(GB18030_SRT, "GB18030"), Charset.forName("windows-1250"));
        assertFalse(LocalVideo.looksLikeLanguage(gbIn1250, "cs"));
    }

    // =========================================================================
    // Turkish (windows-1254)
    // =========================================================================

    @Test
    public void turkishWindows1254PositiveAndShort() throws Exception {
        String realDevice = "Teşekkürler, bugün işe gideceğim.";
        byte[] bytes = encodeStrict(realDevice, "windows-1254");
        assertEquals(realDevice, LocalVideo.decodeTextBytes(bytes, bytes.length, null, "tr"));
        assertEquals(realDevice, LocalVideo.decodeTextBytes(bytes, bytes.length, null, "tur"));
        assertTrue(LocalVideo.looksLikeLanguage(realDevice, "tr"));

        String shortSrt = "1\n00:00:01,000 --> 00:00:03,000\nİyi akşamlar, nasılsın?\n\n"
                + "2\n00:00:04,000 --> 00:00:06,000\nTeşekkürler, yarın görüşürüz.\n";
        byte[] srtBytes = encodeStrict(shortSrt, "windows-1254");
        assertEquals(shortSrt, LocalVideo.decodeTextBytes(srtBytes, srtBytes.length, null, "tr-TR"));
    }

    @Test
    public void turkishNegativeRejectsFrenchGermanAndCjk() throws Exception {
        String frTrapIn1254 = new String(encodeStrict(FRENCH_TR_TRAP_SRT, "windows-1252"), Charset.forName("windows-1254"));
        assertFalse(LocalVideo.looksLikeLanguage(frTrapIn1254, "tr"));

        String frGenIn1254 = new String(encodeStrict(FRENCH_GENERAL_SRT, "windows-1252"), Charset.forName("windows-1254"));
        assertFalse(LocalVideo.looksLikeLanguage(frGenIn1254, "tr"));

        String german = "Schön, guten Morgen. Wie geht es dir?";
        assertFalse(LocalVideo.looksLikeLanguage(german, "tr"));

        String big5In1254 = new String(encodeStrict(BIG5_SRT, "Big5"), Charset.forName("windows-1254"));
        assertFalse(LocalVideo.looksLikeLanguage(big5In1254, "tr"));

        String gbIn1254 = new String(encodeStrict(GB18030_SRT, "GB18030"), Charset.forName("windows-1254"));
        assertFalse(LocalVideo.looksLikeLanguage(gbIn1254, "tr"));
    }

    // =========================================================================
    // Vietnamese (windows-1258)
    // =========================================================================

    @Test
    public void vietnameseWindows1258PositiveAndShort() throws Exception {
        // windows-1258 encodes tones as combining marks after precomposed base vowels (a, â, ă, e, ê, i, o, ô, ơ, u, ư, y)
        String shortDecomposed = "1\n00:00:01,000 --> 00:00:03,000\nCa\u0309m ơn ba\u0323n râ\u0301t nhiê\u0300u.\n\n"
                + "2\n00:00:04,000 --> 00:00:06,000\nHôm nay trơ\u0300i râ\u0301t đe\u0323p.\n";
        byte[] bytes = encodeStrict(shortDecomposed, "windows-1258");
        String decoded = LocalVideo.decodeTextBytes(bytes, bytes.length, null, "vi");
        assertEquals(shortDecomposed, decoded);
        assertEquals(shortDecomposed, LocalVideo.decodeTextBytes(bytes, bytes.length, null, "vie"));
        assertEquals(
                "1\n00:00:01,000 --> 00:00:03,000\nCảm ơn bạn rất nhiều.\n\n"
                        + "2\n00:00:04,000 --> 00:00:06,000\nHôm nay trời rất đẹp.\n",
                Normalizer.normalize(decoded, Normalizer.Form.NFC));

        String shortSrt2 = "Đơ\u0323i tôi ơ\u0309 đây nhe\u0301!\nTôi se\u0303 quay la\u0323i ngay.";
        byte[] bytes2 = encodeStrict(shortSrt2, "windows-1258");
        assertEquals(shortSrt2, LocalVideo.decodeTextBytes(bytes2, bytes2.length, null, "vi-VN"));

        // Precomposed NFC direct check also passes
        assertTrue(LocalVideo.looksLikeLanguage("Xin lỗi, tôi không hiểu. Bạn nói lại đi.", "vi"));
    }

    @Test
    public void vietnameseNegativeRejectsFrenchInvalidCombiningAndCjk() throws Exception {
        String frTrapIn1258 = new String(encodeStrict(FRENCH_VI_TRAP_SRT, "windows-1252"), Charset.forName("windows-1258"));
        assertFalse(LocalVideo.looksLikeLanguage(frTrapIn1258, "vi"));

        String frGenIn1258 = new String(encodeStrict(FRENCH_GENERAL_SRT, "windows-1252"), Charset.forName("windows-1258"));
        assertFalse(LocalVideo.looksLikeLanguage(frGenIn1258, "vi"));

        // Stray combining tone after consonant or space must be rejected
        assertFalse(LocalVideo.looksLikeLanguage("Xin l\u0303oi tôi không hiêu.", "vi"));
        assertFalse(LocalVideo.looksLikeLanguage(" \u0301Cảm ơn bạn rất nhiều.", "vi"));

        String big5In1258 = new String(encodeStrict(BIG5_SRT, "Big5"), Charset.forName("windows-1258"));
        assertFalse(LocalVideo.looksLikeLanguage(big5In1258, "vi"));

        String gbIn1258 = new String(encodeStrict(GB18030_SRT, "GB18030"), Charset.forName("windows-1258"));
        assertFalse(LocalVideo.looksLikeLanguage(gbIn1258, "vi"));
    }

    // =========================================================================
    // Arabic (windows-1256)
    // =========================================================================

    @Test
    public void arabicWindows1256PositiveAndNegative() throws Exception {
        String shortSrt = "1\n00:00:01,000 --> 00:00:03,000\nمرحبا، كيف حالك؟\n\n"
                + "2\n00:00:04,000 --> 00:00:06,000\nأنا بخير، شكرا لك. إلى اللقاء.\n";
        byte[] bytes = encodeStrict(shortSrt, "windows-1256");
        assertEquals(shortSrt, LocalVideo.decodeTextBytes(bytes, bytes.length, null, "ar"));
        assertEquals(shortSrt, LocalVideo.decodeTextBytes(bytes, bytes.length, null, "ara"));

        String gbIn1256 = new String(encodeStrict(GB18030_SRT, "GB18030"), Charset.forName("windows-1256"));
        assertFalse(LocalVideo.looksLikeLanguage(gbIn1256, "ar"));

        String big5In1256 = new String(encodeStrict(BIG5_SRT, "Big5"), Charset.forName("windows-1256"));
        assertFalse(LocalVideo.looksLikeLanguage(big5In1256, "ar"));

        String frIn1256 = new String(encodeStrict(FRENCH_GENERAL_SRT, "windows-1252"), Charset.forName("windows-1256"));
        assertFalse(LocalVideo.looksLikeLanguage(frIn1256, "ar"));
    }

    // =========================================================================
    // Existing languages preserved: Japanese, Korean, Russian, Ukrainian, Thai
    // =========================================================================

    @Test
    public void japaneseShiftJisAndEucJpPositiveAndNegative() throws Exception {
        String jaSrt = "1\n00:00:01,000 --> 00:00:03,000\nこんにちは、お元気ですか？\n\n"
                + "2\n00:00:04,000 --> 00:00:06,000\nはい、ありがとう。また明日。\n";
        byte[] sjis = encodeStrict(jaSrt, "Shift_JIS");
        assertEquals(jaSrt, LocalVideo.decodeTextBytes(sjis, sjis.length, null, "ja"));
        assertEquals(jaSrt, LocalVideo.decodeTextBytes(sjis, sjis.length, null, "jpn"));

        byte[] eucjp = encodeStrict(jaSrt, "EUC-JP");
        assertEquals(jaSrt, LocalVideo.decodeTextBytes(eucjp, eucjp.length, null, "ja"));

        assertFalse(LocalVideo.looksLikeLanguage("Bonjour, c'est très bien.", "ja"));
        assertFalse(LocalVideo.looksLikeLanguage(BIG5_SRT, "ja"));
    }

    @Test
    public void koreanCp949PositiveAndNegative() throws Exception {
        String koSrt = "1\n00:00:01,000 --> 00:00:03,000\n안녕하세요, 오늘 기분이 어때요?\n\n"
                + "2\n00:00:04,000 --> 00:00:06,000\n정말 고마워요. 내일 봐요.\n";
        byte[] cp949 = encodeStrict(koSrt, "x-windows-949");
        assertEquals(koSrt, LocalVideo.decodeTextBytes(cp949, cp949.length, null, "ko"));
        assertEquals(koSrt, LocalVideo.decodeTextBytes(cp949, cp949.length, null, "kor"));

        assertFalse(LocalVideo.looksLikeLanguage("Bonjour, c'est très bien.", "ko"));
        assertFalse(LocalVideo.looksLikeLanguage(GB18030_SRT, "ko"));
    }

    @Test
    public void russianAndUkrainianWindows1251PositiveAndNegative() throws Exception {
        String ruSrt = "1\n00:00:01,000 --> 00:00:03,000\nПривет, как дела?\n\n"
                + "2\n00:00:04,000 --> 00:00:06,000\nСпасибо, всё хорошо. Увидимся завтра.\n";
        byte[] ruBytes = encodeStrict(ruSrt, "windows-1251");
        assertEquals(ruSrt, LocalVideo.decodeTextBytes(ruBytes, ruBytes.length, null, "ru"));
        assertEquals(ruSrt, LocalVideo.decodeTextBytes(ruBytes, ruBytes.length, null, "rus"));

        String ukSrt = "1\n00:00:01,000 --> 00:00:03,000\nПривіт, як справи?\n\n"
                + "2\n00:00:04,000 --> 00:00:06,000\nДякую, все добре. Побачимося завтра.\n";
        byte[] ukBytes = encodeStrict(ukSrt, "windows-1251");
        assertEquals(ukSrt, LocalVideo.decodeTextBytes(ukBytes, ukBytes.length, null, "uk"));
        assertEquals(ukSrt, LocalVideo.decodeTextBytes(ukBytes, ukBytes.length, null, "ukr"));

        String frIn1251 = new String(encodeStrict(FRENCH_GENERAL_SRT, "windows-1252"), Charset.forName("windows-1251"));
        assertFalse(LocalVideo.looksLikeLanguage(frIn1251, "ru"));
        assertFalse(LocalVideo.looksLikeLanguage(frIn1251, "uk"));
    }

    @Test
    public void thaiWindows874PositiveAndNegative() throws Exception {
        String thSrt = "1\n00:00:01,000 --> 00:00:03,000\nสวัสดีครับ สบายดีไหม\n\n"
                + "2\n00:00:04,000 --> 00:00:06,000\nขอบคุณมากครับ เจอกันพรุ่งนี้\n";
        byte[] thBytes = encodeStrict(thSrt, "windows-874");
        assertEquals(thSrt, LocalVideo.decodeTextBytes(thBytes, thBytes.length, null, "th"));
        assertEquals(thSrt, LocalVideo.decodeTextBytes(thBytes, thBytes.length, null, "tha"));

        String frIn874 = new String(encodeStrict(FRENCH_GENERAL_SRT, "windows-1252"), Charset.forName("windows-874"));
        assertFalse(LocalVideo.looksLikeLanguage(frIn874, "th"));
    }

    // =========================================================================
    // Global Invariants: Big5, GB18030, French 1252, UTF-8/16, Filename Tag
    // =========================================================================

    @Test
    public void unlabeledBig5Gb18030AndFrench1252UnchangedForEveryPrimaryLang() throws Exception {
        byte[] big5Bytes = encodeStrict(BIG5_SRT, "Big5");
        byte[] gbBytes = encodeStrict(GB18030_SRT, "GB18030");
        byte[][] frenchSamples = {
                encodeStrict(FRENCH_GENERAL_SRT, "windows-1252"),
                encodeStrict(FRENCH_PL_TRAP_SRT, "windows-1252"),
                encodeStrict(FRENCH_CS_TRAP_SRT, "windows-1252"),
                encodeStrict(FRENCH_TR_TRAP_SRT, "windows-1252"),
                encodeStrict(FRENCH_VI_TRAP_SRT, "windows-1252")
        };

        String baselineBig5 = LocalVideo.decodeTextBytes(big5Bytes, big5Bytes.length, null, null);
        String baselineGb = LocalVideo.decodeTextBytes(gbBytes, gbBytes.length, null, null);
        assertEquals(BIG5_SRT, baselineBig5);
        assertEquals(GB18030_SRT, baselineGb);

        String[] baselineFrench = new String[frenchSamples.length];
        for (int i = 0; i < frenchSamples.length; i++) {
            baselineFrench[i] = LocalVideo.decodeTextBytes(frenchSamples[i], frenchSamples[i].length, null, null);
        }

        for (String primary : ALL_PRIMARY_LANGS) {
            assertEquals("Big5 must not change for primary=" + primary,
                    baselineBig5, LocalVideo.decodeTextBytes(big5Bytes, big5Bytes.length, null, primary));
            assertEquals("GB18030 must not change for primary=" + primary,
                    baselineGb, LocalVideo.decodeTextBytes(gbBytes, gbBytes.length, null, primary));
            for (int i = 0; i < frenchSamples.length; i++) {
                assertEquals("French 1252 sample #" + i + " must not change for primary=" + primary,
                        baselineFrench[i],
                        LocalVideo.decodeTextBytes(frenchSamples[i], frenchSamples[i].length, null, primary));
            }
        }
    }

    @Test
    public void utf8AndUtf16UnaffectedByPrimaryLang() {
        String sample = "Dziękuję, świetnie. 你好世界. Teşekkürler.";
        byte[] utf8 = sample.getBytes(StandardCharsets.UTF_8);
        byte[] utf8Bom = concat(new byte[] { (byte) 0xEF, (byte) 0xBB, (byte) 0xBF }, utf8);
        byte[] utf16Le = concat(new byte[] { (byte) 0xFF, (byte) 0xFE }, sample.getBytes(StandardCharsets.UTF_16LE));
        byte[] utf16Be = concat(new byte[] { (byte) 0xFE, (byte) 0xFF }, sample.getBytes(StandardCharsets.UTF_16BE));

        for (String primary : ALL_PRIMARY_LANGS) {
            assertEquals(sample, LocalVideo.decodeTextBytes(utf8, utf8.length, null, primary));
            assertEquals(sample, LocalVideo.decodeTextBytes(utf8Bom, utf8Bom.length, null, primary));
            assertEquals(sample, LocalVideo.decodeTextBytes(utf16Le, utf16Le.length, null, primary));
            assertEquals(sample, LocalVideo.decodeTextBytes(utf16Be, utf16Be.length, null, primary));
        }
    }

    @Test
    public void explicitFilenameTagTakesPriorityOverPrimaryLang() throws Exception {
        String polish = "Dziękuję, świetnie. Jutro będzie później.";
        byte[] plBytes = encodeStrict(polish, "windows-1250");
        assertEquals(polish, LocalVideo.decodeTextBytes(plBytes, plBytes.length, "pl", "ja"));
        assertEquals(polish, LocalVideo.decodeTextBytes(plBytes, plBytes.length, "pl", "tr"));

        String turkish = "Teşekkürler, bugün işe gideceğim.";
        byte[] trBytes = encodeStrict(turkish, "windows-1254");
        assertEquals(turkish, LocalVideo.decodeTextBytes(trBytes, trBytes.length, "tr", "pl"));
    }
}
