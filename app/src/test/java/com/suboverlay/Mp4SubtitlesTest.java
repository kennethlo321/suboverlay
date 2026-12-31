package com.suboverlay;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import org.junit.Test;

import static org.junit.Assert.*;

/**
 * Unit tests for SubOverlay 1.1 MP4 / M4V / MOV embedded text/3gpp-tt subtitles:
 * - tx3g sample decoding (UTF-8, UTF-16BE, UTF-16LE, trailing style boxes, blank lines, bad length, truncated, empty)
 * - Implicit 7s duration cap (fragmented MP4) vs explicit empty-sample duration (> 7s allowed)
 * - QuickTime Macintosh language decoding ("```", "``s", etc.), ISO codes ("eng", "chi"), "und", and garbled guard
 * - Integration: local_mp4 tracks, MP4/MOV labels, sidecar priority, embedded-off gating, cancellation safety
 */
public class Mp4SubtitlesTest {

    // --- 1. Sample Decoding ---

    @Test
    public void decodeSampleHandlesUtf8Utf16BomsStyleBoxesAndBlankLines() {
        // UTF-8 with internal blank lines + trailing tx3g 'styl' box that must be ignored
        byte[] utf8Text = "Line one\n\n  \nLine two".getBytes(StandardCharsets.UTF_8);
        byte[] trailingStyle = new byte[] { 0, 0, 0, 12, 's', 't', 'y', 'l', 0, 1, 0, 0 };
        byte[] utf8Sample = tx3gSample(utf8Text, trailingStyle);
        Mp4Subtitles.Sample s1 = Mp4Subtitles.decodeSample(1000L, utf8Sample, utf8Sample.length);
        assertNotNull(s1);
        assertFalse(s1.empty);
        assertEquals(1000L, s1.timeMs);
        assertEquals("Line one\nLine two", s1.text);

        // UTF-16BE with FE FF BOM
        byte[] beBody = "繁體字幕".getBytes(StandardCharsets.UTF_16BE);
        byte[] bePayload = concat(new byte[] { (byte) 0xFE, (byte) 0xFF }, beBody);
        byte[] beSample = tx3gSample(bePayload, null);
        Mp4Subtitles.Sample sBe = Mp4Subtitles.decodeSample(2000L, beSample, beSample.length);
        assertNotNull(sBe);
        assertEquals("繁體字幕", sBe.text);

        // UTF-16LE with FF FE BOM
        byte[] leBody = "Hello UTF-16LE".getBytes(StandardCharsets.UTF_16LE);
        byte[] lePayload = concat(new byte[] { (byte) 0xFF, (byte) 0xFE }, leBody);
        byte[] leSample = tx3gSample(lePayload, trailingStyle);
        Mp4Subtitles.Sample sLe = Mp4Subtitles.decodeSample(3000L, leSample, leSample.length);
        assertNotNull(sLe);
        assertEquals("Hello UTF-16LE", sLe.text);
    }

    @Test
    public void decodeSampleHandlesMalformedTruncatedAndEmptySamplesSafely() {
        // Less than 2 bytes -> skipped (null)
        assertNull(Mp4Subtitles.decodeSample(1000L, new byte[0], 0));
        assertNull(Mp4Subtitles.decodeSample(1000L, new byte[] { 0x00 }, 1));
        assertNull(Mp4Subtitles.decodeSample(1000L, null, 0));

        // Declared length exceeds actual buffer -> skipped (null)
        byte[] badLen = new byte[] { 0x00, 0x20, 'A', 'B', 'C' };
        assertNull(Mp4Subtitles.decodeSample(1000L, badLen, badLen.length));

        // Length == 0 -> empty terminator sample
        byte[] empty = new byte[] { 0x00, 0x00 };
        Mp4Subtitles.Sample sEmpty = Mp4Subtitles.decodeSample(5000L, empty, empty.length);
        assertNotNull(sEmpty);
        assertTrue(sEmpty.empty);
        assertEquals(5000L, sEmpty.timeMs);
    }

    // --- 2. Timing Rules (Fragmented 7s Cap vs Explicit Empty Sample) ---

    @Test
    public void samplesToSrtAppliesImplicitSevenSecondCapWithoutEmptySamples() {
        List<Mp4Subtitles.Sample> samples = Arrays.asList(
                Mp4Subtitles.Sample.textAt(1_000L, "First cue"),     // next at +5s -> ends at 6_000
                Mp4Subtitles.Sample.textAt(6_000L, "Second cue"),    // next at +60s -> capped at 13_000 (+7s)
                Mp4Subtitles.Sample.textAt(66_000L, "Last cue")      // last cue -> ends at 73_000 (+7s)
        );
        String srt = Mp4Subtitles.samplesToSrt(samples);
        List<Srt.Cue> cues = Srt.parse(srt);
        assertEquals(3, cues.size());

        assertEquals(1_000L, cues.get(0).start);
        assertEquals(6_000L, cues.get(0).end);
        assertEquals("First cue", cues.get(0).text);

        assertEquals(6_000L, cues.get(1).start);
        assertEquals(13_000L, cues.get(1).end);
        assertEquals("Second cue", cues.get(1).text);

        assertEquals(66_000L, cues.get(2).start);
        assertEquals(73_000L, cues.get(2).end);
        assertEquals("Last cue", cues.get(2).text);
    }

    @Test
    public void samplesToSrtHonorsExplicitEmptySampleLongerThanSevenSeconds() {
        List<Mp4Subtitles.Sample> samples = Arrays.asList(
                Mp4Subtitles.Sample.textAt(2_000L, "Long explicit cue"),
                Mp4Subtitles.Sample.emptyAt(14_500L) // 12.5 seconds -> MUST NOT be capped at 7s
        );
        List<Srt.Cue> cues = Srt.parse(Mp4Subtitles.samplesToSrt(samples));
        assertEquals(1, cues.size());
        assertEquals(2_000L, cues.get(0).start);
        assertEquals(14_500L, cues.get(0).end);
        assertEquals("Long explicit cue", cues.get(0).text);
    }

    // --- 3. Language Normalization & QuickTime Macintosh Codes ---

    @Test
    public void languageDecodingHandlesMacCodesIsoUndAndGarbled() {
        // QuickTime Macintosh codes: "```" = 0 (English or unset), "``s" = 19 (zh-TW)
        assertEquals(0, Mp4Subtitles.decodeMacLanguageCode("```"));
        assertTrue(Mp4Subtitles.isAmbiguousMacZero("```"));
        assertEquals(19, Mp4Subtitles.decodeMacLanguageCode("``s"));
        assertEquals("zh-TW", Mp4Subtitles.normalizeLanguage("``s"));

        // Mac code 0 checks content first; detects Chinese if content is Chinese, falls back to "en" if inconclusive
        assertEquals("zh", Mp4Subtitles.resolveLanguage("```", "我們今天晚上一起去吃飯吧，順便討論明天的計畫。"));
        assertEquals("en", Mp4Subtitles.resolveLanguage("```", ""));
        assertEquals("en", Mp4Subtitles.resolveLanguage("```", "OK"));

        // Other Macintosh codes: 33 -> zh-CN (0x60+0, 0x60+1, 0x60+1 = "`aa")
        assertEquals("zh-CN", Mp4Subtitles.normalizeLanguage("`aa"));
        // 11 -> ja (0x60+0, 0x60+0, 0x60+11 = "``k")
        assertEquals("ja", Mp4Subtitles.normalizeLanguage("``k"));

        // Standard MP4 ISO 639-2 codes
        assertEquals("en", Mp4Subtitles.normalizeLanguage("eng"));
        assertEquals("zh", Mp4Subtitles.normalizeLanguage("chi"));

        // "und" and unrecognized/garbled codes never leak raw text; use content detection instead
        assertEquals("", Mp4Subtitles.normalizeLanguage("und"));
        assertEquals("", Mp4Subtitles.normalizeLanguage("xyz"));
        assertEquals("", Mp4Subtitles.normalizeLanguage("???"));
        assertEquals("ja", Mp4Subtitles.resolveLanguage("und", "おはようございます。今日はとてもいい天気ですね。"));
        assertEquals("", Mp4Subtitles.resolveLanguage("???", "OK"));
    }

    @Test
    public void normalizeLanguageRecognizesAll26NewLanguagesAndGuardsConfusingCodes() {
        String[][] cases = {
                {"ar", "ara", "ara", "Arabic", "ar-EG"},
                {"bg", "bul", "bul", "Bulgarian", "bg-BG"},
                {"bn", "ben", "ben", "Bengali", "bn-BD"},
                {"bs", "bos", "bos", "Bosnian", "bs-BA"},
                {"ca", "cat", "cat", "Catalan", "ca-ES"},
                {"da", "dan", "dan", "Danish", "da-DK"},
                {"el", "ell", "gre", "Greek", "el-GR"},
                {"et", "est", "est", "Estonian", "et-EE"},
                {"fa", "fas", "per", "Persian", "Farsi"},
                {"fi", "fin", "fin", "Finnish", "fi-FI"},
                {"he", "heb", "iw", "Hebrew", "he-IL"},
                {"hr", "hrv", "scr", "Croatian", "hr-HR"},
                {"hu", "hun", "hun", "Hungarian", "hu-HU"},
                {"kk", "kaz", "kaz", "Kazakh", "kk-KZ"},
                {"lt", "lit", "lit", "Lithuanian", "lt-LT"},
                {"lv", "lav", "lav", "Latvian", "lv-LV"},
                {"mk", "mkd", "mac", "Macedonian", "mk-MK"},
                {"ms", "msa", "may", "Malay", "ms-MY"},
                {"nb", "nob", "nor", "Norwegian", "no", "nno", "Norwegian Bokmål"},
                {"ro", "ron", "rum", "Romanian", "ro-RO"},
                {"sk", "slk", "slo", "Slovak", "sk-SK"},
                {"sl", "slv", "slv", "Slovenian", "sl-SI"},
                {"sq", "sqi", "alb", "Albanian", "sq-AL"},
                {"sr", "srp", "scc", "Serbian", "sr-Latn"},
                {"sv", "swe", "swe", "Swedish", "sv-SE"},
                {"ta", "tam", "tam", "Tamil", "ta-IN"},
        };
        for (String[] row : cases) {
            String expected = row[0];
            for (String input : row) {
                assertEquals("Mp4Subtitles.normalizeLanguage failed for " + input,
                        expected, Mp4Subtitles.normalizeLanguage(input));
            }
        }
        // Confusing codes must not misclassify
        assertEquals("et", Mp4Subtitles.normalizeLanguage("est"));
        assertEquals("es", Mp4Subtitles.normalizeLanguage("es-ES"));
        assertEquals("ro", Mp4Subtitles.normalizeLanguage("rum"));
        assertEquals("ru", Mp4Subtitles.normalizeLanguage("rus"));
        assertEquals("", Mp4Subtitles.normalizeLanguage("arm"));
        assertEquals("", Mp4Subtitles.normalizeLanguage("hye"));
        assertEquals("", Mp4Subtitles.normalizeLanguage("Armenian"));
        assertEquals("", Mp4Subtitles.normalizeLanguage("Malayalam"));
    }

    // --- 4. Integration: Priority, Container Labels, Toggle Gating & Cancel Safety ---

    @Test
    public void sidecarTakesPriorityOverLocalMp4ForSameLanguage() {
        Emby.Subtitle mp4En = new Emby.Subtitle();
        mp4En.sourceId = "local_mp4";
        mp4En.index = 2;
        mp4En.text = true;
        mp4En.language = "en";

        Emby.Subtitle sidecarEn = new Emby.Subtitle();
        sidecarEn.sourceId = "local_side";
        sidecarEn.index = 0;
        sidecarEn.text = true;
        sidecarEn.language = "en";

        Pick pick = Pick.choose(Arrays.asList(mp4En, sidecarEn), "en", null);
        assertSame(sidecarEn, pick.other);

        // Build tracks for MP4 and MOV: verifies sourceId, labels, and MIME filtering
        LocalVideo.VideoCandidate movVid = new LocalVideo.VideoCandidate(
                "Clip.mov", "Clip", 60_000L, 1_000_000L, 100L, null, null, LocalVideo.Source.MEDIASTORE);
        LocalVideo.TrackInfo movSub = new LocalVideo.TrackInfo(2, "text/3gpp-tt", "``s", "", false, false);
        LocalVideo.TrackInfo unsupportedPgs = new LocalVideo.TrackInfo(3, "application/pgs", "eng", "", false, false);
        LocalVideo.ProbeResult probeMov = new LocalVideo.ProbeResult(
                movVid, null, 0L, Arrays.asList(movSub, unsupportedPgs), Collections.emptyList());

        List<Emby.Subtitle> built = GenericMediaClient.buildLocalTracks(probeMov);
        assertEquals(1, built.size());
        assertEquals("local_mp4", built.get(0).sourceId);
        assertEquals(2, built.get(0).index);
        assertEquals("zh-TW", built.get(0).language);
        assertEquals("MOV", built.get(0).title);
        assertEquals("MP4", Mp4Subtitles.containerLabel("Movie.m4v"));
        assertEquals("MP4", Mp4Subtitles.containerLabel("Movie.mp4"));
    }

    @Test
    public void embeddedDisabledListsNoLocalMp4Tracks() {
        // When PREF_EMBEDDED is OFF, LocalVideo.probe passes empty embeddedTracks
        LocalVideo.VideoCandidate mp4Vid = new LocalVideo.VideoCandidate(
                "Movie.mp4", "Movie", 60_000L, 1_000_000L, 100L, null, null, LocalVideo.Source.MEDIASTORE);
        LocalVideo.ProbeResult probeEmbeddedOff = new LocalVideo.ProbeResult(
                mp4Vid, null, 0L, Collections.emptyList(), Collections.emptyList());
        assertTrue(GenericMediaClient.buildLocalTracks(probeEmbeddedOff).isEmpty());
    }

    @Test
    public void cancelledExtractionThrowsCancelledExceptionAndWritesNoCache() throws Exception {
        File tmpDir = Files.createTempDirectory("suboverlay_mp4_cancel").toFile();
        File cacheFile = new File(tmpDir, "local_test_local_mp4_2.srt");
        try {
            AtomicBoolean cancelled = new AtomicBoolean(true);
            try {
                Mp4Subtitles.extractTrackToSrt(null, null, "/nonexistent/video.mp4", 2, cancelled);
                fail("Expected MkvSubtitles.CancelledException");
            } catch (MkvSubtitles.CancelledException expected) {
                // Must abort before writing any cache file
                assertFalse("Cancelled extraction must never write cache", cacheFile.exists());
            }
        } finally {
            cacheFile.delete();
            tmpDir.delete();
        }
    }

    // --- Helpers ---

    private static byte[] tx3gSample(byte[] textBytes, byte[] trailingBox) {
        int len = textBytes.length;
        byte[] header = new byte[] { (byte) ((len >> 8) & 0xFF), (byte) (len & 0xFF) };
        return trailingBox == null ? concat(header, textBytes) : concat(header, textBytes, trailingBox);
    }

    private static byte[] concat(byte[]... parts) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        for (byte[] p : parts) out.write(p, 0, p.length);
        return out.toByteArray();
    }
}
