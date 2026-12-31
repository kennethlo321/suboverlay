package com.suboverlay;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.SeekableByteChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.zip.Deflater;
import org.junit.Test;

import static org.junit.Assert.*;

/**
 * Unit tests for SubOverlay 1.1 Step 3 (real local sidecar + MKV/WebM subtitles,
 * privacy gate skipping Cinemeta, sidecar priority) and programmatic A-Z sorting.
 */
public class Step3LocalSubtitlesTest {

    // --- 1. MKV / WebM Subtitle Extraction ---

    @Test
    public void mkvExtractUsesCuesIndexWhenAvailable() throws Exception {
        byte[] infoElem = ebmlElem(0x1549A966L, ebmlUInt(0x2AD7B1L, 1_000_000L)); // 1ms scale
        byte[] tracksElem = ebmlElem(0x1654AE6BL, concat(
                ebmlElem(0xAEL, concat(
                        ebmlUInt(0xD7L, 1),
                        ebmlUInt(0x83L, 1),
                        ebmlStr(0x86L, "V_MPEG4/ISO/AVC")
                )),
                ebmlElem(0xAEL, concat(
                        ebmlUInt(0xD7L, 3),
                        ebmlUInt(0x83L, 0x11),
                        ebmlStr(0x86L, "S_TEXT/UTF8")
                ))
        ));

        // Video-only cluster that Cues will skip
        byte[] videoCluster = ebmlElem(0x1F43B675L, concat(
                ebmlUInt(0xE7L, 0),
                ebmlElem(0xA3L, makeBlock(1, 0, 0, new byte[4096]))
        ));
        // Subtitle cluster at timestamp 10_000 ms
        byte[] subCluster = ebmlElem(0x1F43B675L, concat(
                ebmlUInt(0xE7L, 10_000),
                ebmlElem(0xA0L, concat(
                        ebmlElem(0xA1L, makeBlock(3, 500, 0, "Hello Cues".getBytes(StandardCharsets.UTF_8))),
                        ebmlUInt(0x9BL, 2500)
                ))
        ));

        // Compute offsets relative to Segment data start:
        // Layout: [SeekHead][Info][Tracks][videoCluster][subCluster][Cues]
        // Build placeholder SeekHead to find exact size (use fixed-width 4-byte SeekPosition)
        int seekHeadSize = buildSeekHead(0, 0, 0).length;
        int infoPos = seekHeadSize;
        int tracksPos = infoPos + infoElem.length;
        int videoClusterPos = tracksPos + tracksElem.length;
        int subClusterPos = videoClusterPos + videoCluster.length;
        int cuesPos = subClusterPos + subCluster.length;

        byte[] seekHead = buildSeekHead(infoPos, tracksPos, cuesPos);
        assertEquals(seekHeadSize, seekHead.length);

        byte[] cuesElem = ebmlElem(0x1C53BB6BL, ebmlElem(0xBBL, concat(
                ebmlUInt(0xB3L, 10_500),
                ebmlElem(0xB7L, concat(
                        ebmlUInt(0xF7L, 3),
                        ebmlUInt(0xF1L, subClusterPos)
                ))
        )));

        byte[] mkv = wrapMkv(concat(seekHead, infoElem, tracksElem, videoCluster, subCluster, cuesElem));

        MkvSubtitles.ExtractResult res = MkvSubtitles.extractTrack(
                new ByteArrayChannel(mkv), 3, "S_TEXT/UTF8", new AtomicBoolean(false));
        assertTrue(res.usedCues);
        assertEquals(1, res.cueCount);

        List<Srt.Cue> parsed = Srt.parse(res.srt);
        assertEquals(1, parsed.size());
        assertEquals(10_500L, parsed.get(0).start);
        assertEquals(13_000L, parsed.get(0).end);
        assertEquals("Hello Cues", parsed.get(0).text);
    }

    @Test
    public void mkvExtractFallsBackToFullScanWithoutCuesAndSkipsVideoAudio() throws Exception {
        byte[] infoElem = ebmlElem(0x1549A966L, ebmlUInt(0x2AD7B1L, 1_000_000L));
        byte[] tracksElem = ebmlElem(0x1654AE6BL, concat(
                ebmlElem(0xAEL, concat(ebmlUInt(0xD7L, 1), ebmlUInt(0x83L, 1), ebmlStr(0x86L, "V_VP9"))),
                ebmlElem(0xAEL, concat(ebmlUInt(0xD7L, 2), ebmlUInt(0x83L, 2), ebmlStr(0x86L, "A_OPUS"))),
                ebmlElem(0xAEL, concat(ebmlUInt(0xD7L, 4), ebmlUInt(0x83L, 0x11), ebmlStr(0x86L, "D_WEBVTT/SUBTITLES")))
        ));
        byte[] cluster1 = ebmlElem(0x1F43B675L, concat(
                ebmlUInt(0xE7L, 1000),
                ebmlElem(0xA3L, makeBlock(1, 0, 0, new byte[2048])),
                ebmlElem(0xA3L, makeBlock(2, 10, 0, new byte[512])),
                ebmlElem(0xA0L, concat(
                        ebmlElem(0xA1L, makeBlock(4, 200, 0, "First line".getBytes(StandardCharsets.UTF_8))),
                        ebmlUInt(0x9BL, 1800)
                ))
        ));
        byte[] cluster2 = ebmlElem(0x1F43B675L, concat(
                ebmlUInt(0xE7L, 5000),
                ebmlElem(0xA0L, concat(
                        ebmlElem(0xA1L, makeBlock(4, 0, 0, "Second line".getBytes(StandardCharsets.UTF_8))),
                        ebmlUInt(0x9BL, 2000)
                ))
        ));
        byte[] webm = wrapMkv(concat(infoElem, tracksElem, cluster1, cluster2));

        MkvSubtitles.ExtractResult res = MkvSubtitles.extractTrack(
                new ByteArrayChannel(webm), 4, "D_WEBVTT/SUBTITLES", new AtomicBoolean(false));
        assertFalse(res.usedCues);
        assertEquals(2, res.cueCount);
        List<Srt.Cue> cues = Srt.parse(res.srt);
        assertEquals(2, cues.size());
        assertEquals(1200L, cues.get(0).start);
        assertEquals(3000L, cues.get(0).end);
        assertEquals("First line", cues.get(0).text);
        assertEquals(5000L, cues.get(1).start);
        assertEquals(7000L, cues.get(1).end);
        assertEquals("Second line", cues.get(1).text);
    }

    @Test
    public void mkvExtractSupportsZlibCompression() throws Exception {
        byte[] compressed = zlibCompress("Compressed subtitle!".getBytes(StandardCharsets.UTF_8));
        byte[] compEncoding = ebmlElem(0x6D80L, ebmlElem(0x6240L, concat(
                ebmlUInt(0x5032L, 1),
                ebmlUInt(0x5033L, 0),
                ebmlElem(0x5034L, ebmlUInt(0x4254L, 0)) // algo = 0 (zlib)
        )));
        byte[] tracksElem = ebmlElem(0x1654AE6BL, ebmlElem(0xAEL, concat(
                ebmlUInt(0xD7L, 3),
                ebmlUInt(0x83L, 0x11),
                ebmlStr(0x86L, "S_TEXT/UTF8"),
                compEncoding
        )));
        byte[] cluster = ebmlElem(0x1F43B675L, concat(
                ebmlUInt(0xE7L, 2000),
                ebmlElem(0xA0L, concat(
                        ebmlElem(0xA1L, makeBlock(3, 0, 0, compressed)),
                        ebmlUInt(0x9BL, 1500)
                ))
        ));
        byte[] mkv = wrapMkv(concat(tracksElem, cluster));
        List<Srt.Cue> cues = Srt.parse(MkvSubtitles.extractTrackToSrt(
                new ByteArrayChannel(mkv), 3, "S_TEXT/UTF8", new AtomicBoolean(false)));
        assertEquals(1, cues.size());
        assertEquals("Compressed subtitle!", cues.get(0).text);
    }

    @Test
    public void mkvExtractSupportsHeaderStrippingCompression() throws Exception {
        byte[] strippedPrefix = "0,0,Default,,0,0,0,,".getBytes(StandardCharsets.UTF_8);
        byte[] compEncoding = ebmlElem(0x6D80L, ebmlElem(0x6240L, concat(
                ebmlUInt(0x5032L, 1),
                ebmlUInt(0x5033L, 0),
                ebmlElem(0x5034L, concat(
                        ebmlUInt(0x4254L, 3), // algo = 3 (header stripping)
                        ebmlElem(0x4255L, strippedPrefix)
                ))
        )));
        byte[] tracksElem = ebmlElem(0x1654AE6BL, ebmlElem(0xAEL, concat(
                ebmlUInt(0xD7L, 5),
                ebmlUInt(0x83L, 0x11),
                ebmlStr(0x86L, "S_TEXT/ASS"),
                compEncoding
        )));
        byte[] cluster = ebmlElem(0x1F43B675L, concat(
                ebmlUInt(0xE7L, 4000),
                ebmlElem(0xA0L, concat(
                        ebmlElem(0xA1L, makeBlock(5, 0, 0, "{\\i1}Restored header\\NLine 2".getBytes(StandardCharsets.UTF_8))),
                        ebmlUInt(0x9BL, 2000)
                ))
        ));
        byte[] mkv = wrapMkv(concat(tracksElem, cluster));
        List<Srt.Cue> cues = Srt.parse(MkvSubtitles.extractTrackToSrt(
                new ByteArrayChannel(mkv), 5, "S_TEXT/ASS", new AtomicBoolean(false)));
        assertEquals(1, cues.size());
        assertEquals("Restored header\nLine 2", cues.get(0).text);
    }

    @Test
    public void mkvAssConversionStripsTagsHandlesLineBreaksAndSkipsDrawings() throws Exception {
        byte[] tracksElem = ebmlElem(0x1654AE6BL, ebmlElem(0xAEL, concat(
                ebmlUInt(0xD7L, 2),
                ebmlUInt(0x83L, 0x11),
                ebmlStr(0x86L, "S_TEXT/ASS")
        )));
        byte[] cluster = ebmlElem(0x1F43B675L, concat(
                ebmlUInt(0xE7L, 1000),
                ebmlElem(0xA0L, concat(
                        ebmlElem(0xA1L, makeBlock(2, 0, 0,
                                "1,0,Default,Speaker,0,0,0,,{\\an8\\b1}Hello,\\hworld!\\NSecond line"
                                        .getBytes(StandardCharsets.UTF_8))),
                        ebmlUInt(0x9BL, 2000)
                )),
                // Vector drawing line -> should be skipped
                ebmlElem(0xA0L, concat(
                        ebmlElem(0xA1L, makeBlock(2, 2500, 0,
                                "2,0,Sign,,0,0,0,,{\\p1}m 0 0 l 100 0 100 100{\\p0}"
                                        .getBytes(StandardCharsets.UTF_8))),
                        ebmlUInt(0x9BL, 1000)
                ))
        ));
        byte[] mkv = wrapMkv(concat(tracksElem, cluster));
        List<Srt.Cue> cues = Srt.parse(MkvSubtitles.extractTrackToSrt(
                new ByteArrayChannel(mkv), 2, "S_TEXT/ASS", new AtomicBoolean(false)));
        assertEquals(1, cues.size());
        assertEquals("Hello, world!\nSecond line", cues.get(0).text);
    }

    @Test
    public void mkvUnsupportedLacingReturnsNoSubtitle() throws Exception {
        byte[] tracksElem = ebmlElem(0x1654AE6BL, ebmlElem(0xAEL, concat(
                ebmlUInt(0xD7L, 3),
                ebmlUInt(0x83L, 0x11),
                ebmlStr(0x86L, "S_TEXT/UTF8")
        )));
        // flags = 0x02 (Xiph lacing) -> unsupported, must be skipped safely
        byte[] cluster = ebmlElem(0x1F43B675L, concat(
                ebmlUInt(0xE7L, 1000),
                ebmlElem(0xA0L, concat(
                        ebmlElem(0xA1L, makeBlock(3, 0, 0x02, "Laced text".getBytes(StandardCharsets.UTF_8))),
                        ebmlUInt(0x9BL, 2000)
                ))
        ));
        byte[] mkv = wrapMkv(concat(tracksElem, cluster));
        MkvSubtitles.ExtractResult res = MkvSubtitles.extractTrack(
                new ByteArrayChannel(mkv), 3, "S_TEXT/UTF8", new AtomicBoolean(false));
        assertEquals(0, res.cueCount);
        assertEquals("", res.srt);
    }

    @Test
    public void mkvCorruptAndTruncatedFilesTerminateSafelyWithoutCrashOrOom() throws Exception {
        byte[][] badInputs = new byte[][] {
                new byte[0],
                new byte[] { 0x00, 0x01, 0x02, 0x03, 0x04 },
                // Valid EBML magic, absurdly huge Segment size, truncated immediately
                new byte[] { 0x1A, 0x45, (byte) 0xDF, (byte) 0xA3, (byte) 0x81, 0x00,
                        0x18, 0x53, (byte) 0x80, 0x67, 0x01, 0x7F, (byte) 0xFF, (byte) 0xFF,
                        (byte) 0xFF, (byte) 0xFF, (byte) 0xFF, (byte) 0xFE },
                // Corrupt zlib payload inside valid cluster
                wrapMkv(concat(
                        ebmlElem(0x1654AE6BL, ebmlElem(0xAEL, concat(
                                ebmlUInt(0xD7L, 3), ebmlUInt(0x83L, 0x11), ebmlStr(0x86L, "S_TEXT/UTF8"),
                                ebmlElem(0x6D80L, ebmlElem(0x6240L, ebmlElem(0x5034L, ebmlUInt(0x4254L, 0))))
                        ))),
                        ebmlElem(0x1F43B675L, concat(
                                ebmlUInt(0xE7L, 1000),
                                ebmlElem(0xA0L, ebmlElem(0xA1L, makeBlock(3, 0, 0, new byte[] { 0x78, (byte) 0x9C, 0x05, 0x06, 0x07 })))
                        ))
                ))
        };
        for (byte[] bad : badInputs) {
            MkvSubtitles.ExtractResult res = MkvSubtitles.extractTrack(
                    new ByteArrayChannel(bad), 3, "S_TEXT/UTF8", new AtomicBoolean(false));
            assertEquals(0, res.cueCount);
        }
    }

    @Test
    public void mkvExtractAbortsImmediatelyOnCancellation() {
        byte[] mkv = wrapMkv(ebmlElem(0x1F43B675L, ebmlUInt(0xE7L, 0)));
        AtomicBoolean cancelled = new AtomicBoolean(true);
        try {
            MkvSubtitles.extractTrack(new ByteArrayChannel(mkv), 3, "S_TEXT/UTF8", cancelled);
            fail("Expected MkvSubtitles.CancelledException");
        } catch (MkvSubtitles.CancelledException expected) {
            // pass
        } catch (IOException other) {
            fail("Expected CancelledException, got: " + other);
        }
    }

    // --- 2. Sidecars, VTT mm:ss.mmm, & Sidecar Priority ---

    @Test
    public void srtParseSupportsVttWithoutHours() {
        String vtt = "WEBVTT\n\n"
                + "00:01.250 --> 00:03.500\n"
                + "Short VTT cue\n\n"
                + "12:34.567 --> 12:38.000 align:center\n"
                + "<i>Styled</i> line\n";
        List<Srt.Cue> cues = Srt.parse(vtt);
        assertEquals(2, cues.size());
        assertEquals(1_250L, cues.get(0).start);
        assertEquals(3_500L, cues.get(0).end);
        assertEquals("Short VTT cue", cues.get(0).text);
        assertEquals((12 * 60 + 34) * 1000L + 567L, cues.get(1).start);
        assertEquals((12 * 60 + 38) * 1000L, cues.get(1).end);
        assertEquals("Styled line", cues.get(1).text);
    }

    @Test
    public void sidecarMatchingCoversCaseLanguageForcedAndEmptyLanguageForAi() {
        LocalVideo.SidecarInfo sameName = LocalVideo.matchSidecar("Movie.mkv", "Movie.srt", 100, null);
        assertNotNull(sameName);
        assertEquals("", sameName.language);

        LocalVideo.SidecarInfo withLang = LocalVideo.matchSidecar("Movie.mkv", "movie.en.vtt", 100, null);
        assertNotNull(withLang);
        assertEquals("en", withLang.language);

        LocalVideo.SidecarInfo forced = LocalVideo.matchSidecar("Movie.mkv", "MOVIE.ZH-TW.FORCED.ASS", 100, null);
        assertNotNull(forced);
        assertEquals("ZH-TW", forced.language);
        assertTrue(forced.forced);

        // Movie 2.srt must NOT match Movie.mkv
        assertNull(LocalVideo.matchSidecar("Movie.mkv", "Movie 2.srt", 100, null));

        // Empty-language sidecar is still selected as AI translation source (pick.other)
        Emby.Subtitle noLangSidecar = new Emby.Subtitle();
        noLangSidecar.sourceId = "local_side";
        noLangSidecar.index = 0;
        noLangSidecar.text = true;
        noLangSidecar.language = "";
        Pick pick = Pick.choose(Collections.singletonList(noLangSidecar), "", null);
        assertSame(noLangSidecar, pick.other);
    }

    @Test
    public void sidecarTakesPriorityOverEmbeddedForSameLanguage() {
        Emby.Subtitle embeddedEn = new Emby.Subtitle();
        embeddedEn.sourceId = "local_mkv";
        embeddedEn.index = 3;
        embeddedEn.text = true;
        embeddedEn.language = "en";

        Emby.Subtitle sidecarEn = new Emby.Subtitle();
        sidecarEn.sourceId = "local_side";
        sidecarEn.index = 0;
        sidecarEn.text = true;
        sidecarEn.language = "en";

        // Put embedded first in list to prove Pick prefers sidecar regardless of order
        Pick pickEn = Pick.choose(Arrays.asList(embeddedEn, sidecarEn), "en", null);
        assertSame(sidecarEn, pickEn.other);

        Emby.Subtitle embeddedZh = new Emby.Subtitle();
        embeddedZh.sourceId = "local_mkv";
        embeddedZh.index = 4;
        embeddedZh.text = true;
        embeddedZh.language = "zh-TW";

        Emby.Subtitle sidecarZh = new Emby.Subtitle();
        sidecarZh.sourceId = "local_side";
        sidecarZh.index = 1;
        sidecarZh.text = true;
        sidecarZh.language = "zh-TW";

        Pick pickZh = Pick.choose(Arrays.asList(embeddedZh, sidecarZh), "en", null);
        assertSame(sidecarZh, pickZh.chinese);
    }

    // --- 3. GenericMediaClient Local Subtitle Integration & Privacy Gate ---

    @Test
    public void localSubtitlesSkipCinemetaAndDownloadOffline() throws Exception {
        File tmpDir = Files.createTempDirectory("suboverlay_step3").toFile();
        File srtFile = new File(tmpDir, "PrivateHomeVideo.srt");
        try {
            String srtBody = "1\n00:00:01,000 --> 00:00:03,000\nLocal sidecar line\n";
            Files.write(srtFile.toPath(), srtBody.getBytes(StandardCharsets.UTF_8));

            LocalVideo.VideoCandidate vid = new LocalVideo.VideoCandidate(
                    "PrivateHomeVideo.mkv", "PrivateHomeVideo", 120_000L, 50_000_000L, 1_700_000_000L,
                    new File(tmpDir, "PrivateHomeVideo.mkv").getAbsolutePath(), null, LocalVideo.Source.DIRECT_SCAN);
            LocalVideo.SidecarInfo sidecar = new LocalVideo.SidecarInfo(
                    "PrivateHomeVideo.srt", "srt", "", false, srtFile);
            LocalVideo.TrackInfo mkvTrack = new LocalVideo.TrackInfo(3, "S_TEXT/UTF8", "eng", "English", true, false);
            LocalVideo.ProbeResult probe = new LocalVideo.ProbeResult(
                    vid, null, 0L, Collections.singletonList(mkvTrack), Collections.singletonList(sidecar));

            AtomicInteger cinemetaCalls = new AtomicInteger(0);
            GenericMediaClient client = new GenericMediaClient(
                    "org.videolan.vlc",
                    (shown, dur, cancel) -> probe,
                    (type, q, y) -> {
                        cinemetaCalls.incrementAndGet();
                        return new GenericMediaClient.CinemetaHit("tt9999999", q);
                    });

            Emby.Playing playing = client.playing("PrivateHomeVideo", 120_000L, false);
            assertNotNull(playing);
            assertTrue("itemId must start with local_", playing.itemId.startsWith("local_"));
            assertEquals("Cinemeta MUST NOT be called when local subtitles exist", 0, cinemetaCalls.get());

            Info info = client.info(playing);
            assertEquals(playing.itemId, info.itemId);
            assertEquals(2, info.tracks.size());
            assertEquals("local_side", info.tracks.get(0).sourceId);
            assertEquals(0, info.tracks.get(0).index);
            assertTrue(info.tracks.get(0).text);
            assertEquals("local_mkv", info.tracks.get(1).sourceId);
            assertEquals(3, info.tracks.get(1).index);
            assertTrue(info.tracks.get(1).text);

            // Download sidecar offline (zero network)
            String downloaded = client.download(info.itemId, info.tracks.get(0));
            assertEquals(srtBody, downloaded);
        } finally {
            srtFile.delete();
            tmpDir.delete();
        }
    }

    @Test
    public void noLocalSubtitlesFallsBackToCinemeta() throws Exception {
        AtomicInteger cinemetaCalls = new AtomicInteger(0);
        GenericMediaClient client = new GenericMediaClient(
                "org.videolan.vlc",
                (shown, dur, cancel) -> new LocalVideo.ProbeResult(
                        null, null, -1L,
                        Collections.emptyList(), Collections.emptyList()),
                (type, q, y) -> {
                    cinemetaCalls.incrementAndGet();
                    return new GenericMediaClient.CinemetaHit("tt0133093", "The Matrix");
                });

        Emby.Playing playing = client.playing("The Matrix (1999)", 8_160_000L, false);
        assertNotNull(playing);
        assertEquals(1, cinemetaCalls.get());
        assertFalse(playing.itemId.startsWith("local_"));
    }

    // --- 4. Programmatic A-Z Sorting ---

    @Test
    public void platformConfigSupportedAppsAreSortedAlphabetically() {
        assertArrayEquals(
                new String[] { "Emby", "Emby TV", "JellyCine", "Moonfin", "Nuvio", "OpalPlayer", "Plezy", "Serenity", "Zerk-Play" },
                PlatformConfig.byId("emby").supportedApps);
        assertArrayEquals(
                new String[] { "AFinity", "DUNE", "Findroid", "Fladder", "Jellybeam", "JellyCine", "Jellyfin TV",
                        "JellyPlay", "Litefin", "Moonfin", "Navigator", "Nuvio", "OpalPlayer", "Plezy",
                        "Streamyfin", "Swiftly", "VoidTV", "Wholphin", "Zerk-Play" },
                PlatformConfig.byId("jellyfin").supportedApps);
        assertArrayEquals(
                new String[] { "Kodi", "Maven's Kodi" },
                PlatformConfig.byId("kodi").supportedApps);
        assertArrayEquals(
                new String[] { "OpalPlayer", "Plex", "Plezy" },
                PlatformConfig.byId("plex").supportedApps);
        assertArrayEquals(
                new String[] { "Navigator", "Stremio", "Stremio TV" },
                PlatformConfig.byId("stremio").supportedApps);
    }

    @Test
    public void otherPlayersPresetsAreSortedAlphabetically() {
        List<String> actual = new ArrayList<>();
        for (OtherPlayersConfig.Preset p : OtherPlayersConfig.PRESETS) {
            actual.add(p.name);
        }
        List<String> expected = Arrays.asList(
                "AnymeX", "Dartotsu", "Just Player", "Kazumi", "LocalViewer",
                "mpv", "mpvEx", "mpvium", "mpvKt", "mpvRx",
                "Next Player", "Nuvio", "Only Player", "REX-Player", "Shiru", "VLC");
        assertEquals(expected, actual);
    }

    // --- EBML / Matroska Test Helpers ---

    private static byte[] wrapMkv(byte[] segmentBody) {
        return concat(
                ebmlElem(0x1A45DFA3L, new byte[] { 0x42, (byte) 0x86, (byte) 0x81, 0x01 }),
                ebmlElem(0x18538067L, segmentBody)
        );
    }

    private static byte[] buildSeekHead(int infoPos, int tracksPos, int cuesPos) {
        return ebmlElem(0x114D9B74L, concat(
                seekEntry(new byte[] { 0x15, 0x49, (byte) 0xA9, 0x66 }, infoPos),
                seekEntry(new byte[] { 0x16, 0x54, (byte) 0xAE, 0x6B }, tracksPos),
                seekEntry(new byte[] { 0x1C, 0x53, (byte) 0xBB, 0x6B }, cuesPos)
        ));
    }

    private static byte[] seekEntry(byte[] idBytes, int pos) {
        byte[] posBytes = new byte[] {
                (byte) ((pos >>> 24) & 0xFF),
                (byte) ((pos >>> 16) & 0xFF),
                (byte) ((pos >>> 8) & 0xFF),
                (byte) (pos & 0xFF)
        };
        return ebmlElem(0x4DBBL, concat(
                ebmlElem(0x53ABL, idBytes),
                ebmlElem(0x53ACL, posBytes)
        ));
    }

    private static byte[] makeBlock(int trackNum, int relTime, int flags, byte[] payload) {
        byte[] trackVint = encodeSizeVint(trackNum);
        byte[] header = new byte[trackVint.length + 3];
        System.arraycopy(trackVint, 0, header, 0, trackVint.length);
        header[trackVint.length] = (byte) ((relTime >> 8) & 0xFF);
        header[trackVint.length + 1] = (byte) (relTime & 0xFF);
        header[trackVint.length + 2] = (byte) (flags & 0xFF);
        return concat(header, payload);
    }

    private static byte[] zlibCompress(byte[] input) {
        Deflater deflater = new Deflater();
        deflater.setInput(input);
        deflater.finish();
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buf = new byte[256];
        while (!deflater.finished()) {
            int n = deflater.deflate(buf);
            out.write(buf, 0, n);
        }
        deflater.end();
        return out.toByteArray();
    }

    private static byte[] ebmlElem(long id, byte[] payload) {
        byte[] idBytes = encodeId(id);
        byte[] sizeBytes = encodeSizeVint(payload.length);
        return concat(idBytes, sizeBytes, payload);
    }

    private static byte[] ebmlUInt(long id, long val) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        if (val == 0) {
            out.write(0);
        } else {
            int shift = 56;
            while (shift > 0 && ((val >>> shift) & 0xFFL) == 0) shift -= 8;
            while (shift >= 0) {
                out.write((int) ((val >>> shift) & 0xFFL));
                shift -= 8;
            }
        }
        return ebmlElem(id, out.toByteArray());
    }

    private static byte[] ebmlStr(long id, String s) {
        return ebmlElem(id, s.getBytes(StandardCharsets.UTF_8));
    }

    private static byte[] encodeId(long id) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        int shift = 56;
        while (shift > 0 && ((id >>> shift) & 0xFFL) == 0) shift -= 8;
        while (shift >= 0) {
            out.write((int) ((id >>> shift) & 0xFFL));
            shift -= 8;
        }
        return out.toByteArray();
    }

    private static byte[] encodeSizeVint(int size) {
        if (size < 0x7F) return new byte[] { (byte) (0x80 | size) };
        if (size < 0x3FFF) return new byte[] { (byte) (0x40 | (size >> 8)), (byte) (size & 0xFF) };
        return new byte[] {
                (byte) (0x20 | ((size >> 16) & 0x1F)),
                (byte) ((size >> 8) & 0xFF),
                (byte) (size & 0xFF)
        };
    }

    private static byte[] concat(byte[]... parts) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        for (byte[] p : parts) out.write(p, 0, p.length);
        return out.toByteArray();
    }

    private static final class ByteArrayChannel implements SeekableByteChannel {
        private final byte[] data;
        private int pos;
        private boolean open = true;

        ByteArrayChannel(byte[] data) { this.data = data; }

        @Override public int read(ByteBuffer dst) {
            if (pos >= data.length) return -1;
            int n = Math.min(dst.remaining(), data.length - pos);
            dst.put(data, pos, n);
            pos += n;
            return n;
        }
        @Override public int write(ByteBuffer src) { throw new UnsupportedOperationException(); }
        @Override public long position() { return pos; }
        @Override public SeekableByteChannel position(long newPosition) {
            pos = (int) Math.max(0, Math.min(data.length, newPosition));
            return this;
        }
        @Override public long size() { return data.length; }
        @Override public SeekableByteChannel truncate(long size) { throw new UnsupportedOperationException(); }
        @Override public boolean isOpen() { return open; }
        @Override public void close() { open = false; }
    }
}
