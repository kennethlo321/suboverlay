package com.suboverlay;

import android.content.SharedPreferences;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.SeekableByteChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.Test;

import static org.junit.Assert.*;

/**
 * Unit tests for SubOverlay 1.1 large MKV CueRelativePosition optimization,
 * fallback scanning, buffered reads, Info codec persistence, legacy Info repair,
 * and cancel-then-replay recovery.
 */
public class LargeMkvAndReplayTest {

    // =========================================================================
    // 1. CueRelativePosition direct read: read count independent of video blocks
    // =========================================================================

    @Test
    public void cueRelativePositionReadsOnlySubtitleBlocksRegardlessOfVideoBlockCount() throws Exception {
        byte[] smallVideoMkv = buildMkvWithVideoBlocks(10, true, false);
        byte[] hugeVideoMkv = buildMkvWithVideoBlocks(250, true, false);
        assertTrue("Expected hugeVideoMkv to be much larger", hugeVideoMkv.length > smallVideoMkv.length * 10);

        CountingByteArrayChannel chSmall = new CountingByteArrayChannel(smallVideoMkv);
        CountingByteArrayChannel chHuge = new CountingByteArrayChannel(hugeVideoMkv);

        MkvSubtitles.ExtractResult resSmall = MkvSubtitles.extractTrack(chSmall, 3, "S_TEXT/UTF8", new AtomicBoolean(false));
        MkvSubtitles.ExtractResult resHuge = MkvSubtitles.extractTrack(chHuge, 3, "S_TEXT/UTF8", new AtomicBoolean(false));

        assertTrue(resSmall.usedCues);
        assertTrue(resHuge.usedCues);
        assertEquals(2, resSmall.cueCount);
        assertEquals(2, resHuge.cueCount);
        assertEquals(resSmall.srt, resHuge.srt);

        List<Srt.Cue> cues = Srt.parse(resHuge.srt);
        assertEquals(2, cues.size());
        assertEquals("Line one", cues.get(0).text);
        assertEquals(10_500L, cues.get(0).start);
        assertEquals(13_500L, cues.get(0).end); // CueDuration = 3000
        assertEquals("Line two", cues.get(1).text);
        assertEquals(60_200L, cues.get(1).start);
        assertEquals(64_200L, cues.get(1).end); // CueDuration = 4000

        // Crucial check: read count does NOT grow with the 25x increase in video blocks
        assertEquals("Read count must not scale with video block count", chSmall.readCount, chHuge.readCount);
        assertTrue("Expected very few reads with CueRelativePosition, got " + chHuge.readCount, chHuge.readCount <= 12);
    }

    // =========================================================================
    // 2. Wrong / invalid CueRelativePosition falls back to scanning that Cluster
    // =========================================================================

    @Test
    public void wrongCueRelativePositionFallsBackToClusterScanWithoutMissingLines() throws Exception {
        byte[] mkv = buildMkvWithVideoBlocks(12, true, true);
        MkvSubtitles.ExtractResult res = MkvSubtitles.extractTrack(
                new CountingByteArrayChannel(mkv), 3, "S_TEXT/UTF8", new AtomicBoolean(false));

        assertTrue(res.usedCues);
        assertEquals(2, res.cueCount);
        List<Srt.Cue> cues = Srt.parse(res.srt);
        assertEquals(2, cues.size());
        assertEquals("Line one", cues.get(0).text);
        assertEquals("Line two", cues.get(1).text);
    }

    // =========================================================================
    // 3. Multiple subtitles in the same Cluster: no misses, no duplicates, duration precedence
    // =========================================================================

    @Test
    public void multipleSubtitlesInSameClusterNoMissesNoDuplicatesAndDurationPrecedence() throws Exception {
        byte[] infoElem = ebmlElem(0x1549A966L, ebmlUInt(0x2AD7B1L, 1_000_000L));
        byte[] tracksElem = ebmlElem(0x1654AE6BL, concat(
                ebmlElem(0xAEL, concat(ebmlUInt(0xD7L, 1), ebmlUInt(0x83L, 1), ebmlStr(0x86L, "V_MPEG4/ISO/AVC"))),
                ebmlElem(0xAEL, concat(ebmlUInt(0xD7L, 3), ebmlUInt(0x83L, 0x11), ebmlStr(0x86L, "S_TEXT/UTF8")))
        ));

        byte[] tsElem = ebmlUInt(0xE7L, 20_000);
        byte[] vid1 = ebmlElem(0xA3L, makeBlock(1, 0, 0, new byte[8192]));
        // Cue 1: BlockGroup with BlockDuration=2000, overridden by CueDuration=4000
        byte[] sub1 = ebmlElem(0xA0L, concat(
                ebmlElem(0xA1L, makeBlock(3, 100, 0, "First in cluster".getBytes(StandardCharsets.UTF_8))),
                ebmlUInt(0x9BL, 2000)
        ));
        byte[] vid2 = ebmlElem(0xA3L, makeBlock(1, 500, 0, new byte[8192]));
        // Cue 2: BlockGroup with BlockDuration=2500, NO CueDuration
        byte[] sub2 = ebmlElem(0xA0L, concat(
                ebmlElem(0xA1L, makeBlock(3, 5000, 0, "Second in cluster".getBytes(StandardCharsets.UTF_8))),
                ebmlUInt(0x9BL, 2500)
        ));
        byte[] vid3 = ebmlElem(0xA3L, makeBlock(1, 6000, 0, new byte[8192]));
        // Cue 3: SimpleBlock with NO CueDuration and NO BlockDuration -> default 3000ms
        byte[] sub3 = ebmlElem(0xA3L, makeBlock(3, 10000, 0, "Third in cluster".getBytes(StandardCharsets.UTF_8)));

        int rel1 = tsElem.length + vid1.length;
        int rel2 = rel1 + sub1.length + vid2.length;
        int rel3 = rel2 + sub2.length + vid3.length;

        byte[] cluster = ebmlElem(0x1F43B675L, concat(tsElem, vid1, sub1, vid2, sub2, vid3, sub3));

        int seekHeadSize = buildSeekHead(0, 0, 0).length;
        int infoPos = seekHeadSize;
        int tracksPos = infoPos + infoElem.length;
        int clusterPos = tracksPos + tracksElem.length;
        int cuesPos = clusterPos + cluster.length;
        byte[] seekHead = buildSeekHead(infoPos, tracksPos, cuesPos);

        // Include a duplicate CuePoint for rel1 to verify deduplication
        byte[] cuesElem = ebmlElem(0x1C53BB6BL, concat(
                cuePoint(20_100, 3, clusterPos, rel1, 4000),
                cuePoint(20_100, 3, clusterPos, rel1, -1),
                cuePoint(25_000, 3, clusterPos, rel2, -1),
                cuePoint(30_000, 3, clusterPos, rel3, -1)
        ));

        byte[] mkv = wrapMkv(concat(seekHead, infoElem, tracksElem, cluster, cuesElem));
        MkvSubtitles.ExtractResult res = MkvSubtitles.extractTrack(
                new CountingByteArrayChannel(mkv), 3, "S_TEXT/UTF8", new AtomicBoolean(false));

        assertTrue(res.usedCues);
        assertEquals(3, res.cueCount);
        List<Srt.Cue> cues = Srt.parse(res.srt);
        assertEquals(3, cues.size());

        assertEquals("First in cluster", cues.get(0).text);
        assertEquals(20_100L, cues.get(0).start);
        assertEquals(24_100L, cues.get(0).end); // CueDuration=4000

        assertEquals("Second in cluster", cues.get(1).text);
        assertEquals(25_000L, cues.get(1).start);
        assertEquals(27_500L, cues.get(1).end); // BlockDuration=2500

        assertEquals("Third in cluster", cues.get(2).text);
        assertEquals(30_000L, cues.get(2).start);
        assertEquals(33_000L, cues.get(2).end); // default 3000ms
    }

    // =========================================================================
    // 4. MKV without Cues: identical result + progressive partial SRT callback
    // =========================================================================

    @Test
    public void mkvWithoutCuesProducesIdenticalResultAndEmitsPartialProgress() throws Exception {
        byte[] infoElem = ebmlElem(0x1549A966L, ebmlUInt(0x2AD7B1L, 1_000_000L));
        byte[] tracksElem = ebmlElem(0x1654AE6BL, concat(
                ebmlElem(0xAEL, concat(ebmlUInt(0xD7L, 1), ebmlUInt(0x83L, 1), ebmlStr(0x86L, "V_MPEG4/ISO/AVC"))),
                ebmlElem(0xAEL, concat(ebmlUInt(0xD7L, 3), ebmlUInt(0x83L, 0x11), ebmlStr(0x86L, "S_TEXT/UTF8")))
        ));

        ByteArrayOutputStream clusters = new ByteArrayOutputStream();
        for (int i = 0; i < 12; i++) {
            long ts = (i + 1) * 5_000L;
            byte[] cl = ebmlElem(0x1F43B675L, concat(
                    ebmlUInt(0xE7L, ts),
                    ebmlElem(0xA3L, makeBlock(1, 0, 0, new byte[2048])),
                    ebmlElem(0xA0L, concat(
                            ebmlElem(0xA1L, makeBlock(3, 0, 0, ("Cue #" + (i + 1)).getBytes(StandardCharsets.UTF_8))),
                            ebmlUInt(0x9BL, 2000)
                    ))
            ));
            clusters.write(cl);
        }

        byte[] mkv = wrapMkv(concat(infoElem, tracksElem, clusters.toByteArray()));
        List<String> partials = new ArrayList<>();
        MkvSubtitles.ExtractResult res = MkvSubtitles.extractTrack(
                new CountingByteArrayChannel(mkv), 3, "S_TEXT/UTF8", 0L, partials::add, new AtomicBoolean(false));

        assertFalse(res.usedCues);
        assertEquals(12, res.cueCount);
        assertFalse("Expected at least one progressive partial SRT callback", partials.isEmpty());

        List<Srt.Cue> cues = Srt.parse(res.srt);
        assertEquals(12, cues.size());
        assertEquals("Cue #1", cues.get(0).text);
        assertEquals(5_000L, cues.get(0).start);
        assertEquals(7_000L, cues.get(0).end);
        assertEquals("Cue #12", cues.get(11).text);
        assertEquals(60_000L, cues.get(11).start);
    }

    // =========================================================================
    // 5. Info.save() / Info.read() persists and restores codec
    // =========================================================================

    @Test
    public void infoSavesAndRestoresCodecForAllLocalTrackTypes() throws Exception {
        MemPrefs prefs = new MemPrefs();
        Info info = new Info();
        info.title = "Sample Movie";
        info.itemId = "local_abc123";
        info.localSig = "11|local_abc123";

        Emby.Subtitle mkv = new Emby.Subtitle();
        mkv.sourceId = "local_mkv";
        mkv.index = 3;
        mkv.language = "en";
        mkv.title = "English";
        mkv.codec = "S_TEXT/UTF8";
        mkv.text = true;

        Emby.Subtitle mp4 = new Emby.Subtitle();
        mp4.sourceId = "local_mp4";
        mp4.index = 2;
        mp4.language = "ja";
        mp4.title = "MOV";
        mp4.codec = "text/3gpp-tt";
        mp4.text = true;

        Emby.Subtitle side = new Emby.Subtitle();
        side.sourceId = "local_side";
        side.index = 0;
        side.language = "zh";
        side.title = "Sample.zh.srt";
        side.codec = "srt";
        side.cacheTag = "tag1";
        side.text = true;

        info.tracks.add(mkv);
        info.tracks.add(mp4);
        info.tracks.add(side);

        info.save(prefs);
        Info restored = Info.read(prefs);
        assertNotNull(restored);
        assertEquals(3, restored.tracks.size());
        assertEquals("S_TEXT/UTF8", restored.tracks.get(0).codec);
        assertEquals("text/3gpp-tt", restored.tracks.get(1).codec);
        assertEquals("srt", restored.tracks.get(2).codec);
    }

    // =========================================================================
    // 6. Legacy Info without codec still loads cleanly (no 404)
    // =========================================================================

    @Test
    public void legacyInfoWithoutCodecRepairsAndLoadsMkvWithout404() throws Exception {
        File tmpDir = Files.createTempDirectory("suboverlay_legacy_mkv_").toFile();
        File mkvFile = new File(tmpDir, "LegacyMovie.mkv");
        try {
            Files.write(mkvFile.toPath(), buildMkvWithVideoBlocks(5, true, false));
            LocalVideo.VideoCandidate cand = new LocalVideo.VideoCandidate(
                    "LegacyMovie.mkv", "LegacyMovie", 120_000L, mkvFile.length(), mkvFile.lastModified() / 1000L,
                    mkvFile.getAbsolutePath(), null, LocalVideo.Source.DIRECT_SCAN);
            LocalVideo.TrackInfo ti = new LocalVideo.TrackInfo(3, "S_TEXT/UTF8", "en", "English", true, false);
            LocalVideo.ProbeResult probe = new LocalVideo.ProbeResult(
                    cand, null, 0L, Collections.singletonList(ti), Collections.emptyList());

            // Simulate legacy SharedPreferences JSON saved before codec field existed
            MemPrefs prefs = new MemPrefs();
            String itemId = LocalVideo.localItemId(cand.displayName, cand.sizeBytes, cand.dateModifiedSec);
            JSONObject legacyTrack = new JSONObject()
                    .put("source", "local_mkv")
                    .put("index", 3)
                    .put("language", "en")
                    .put("title", "English")
                    .put("forced", false)
                    .put("cacheTag", "");
            JSONObject legacyInfo = new JSONObject()
                    .put("title", "LegacyMovie.mkv")
                    .put("item", itemId)
                    .put("series", "")
                    .put("audio", "")
                    .put("picked", -1)
                    .put("version", "")
                    .put("localSig", "")
                    .put("tracks", new JSONArray().put(legacyTrack));
            prefs.edit().putString("info", legacyInfo.toString()).apply();

            Info restored = Info.read(prefs);
            assertNotNull(restored);
            assertEquals("", restored.tracks.get(0).codec);

            GenericMediaClient client = new GenericMediaClient("org.videolan.vlc",
                    (shown, dur, cancel) -> probe, null);
            client.checkLocalSignature("LegacyMovie.mkv", 120_000L);

            // Even BEFORE refreshSavedLocalTracks, download() with empty/null codec must not 404
            Emby.Subtitle nullCodecTrack = new Emby.Subtitle();
            nullCodecTrack.sourceId = "local_mkv";
            nullCodecTrack.index = 3;
            nullCodecTrack.codec = null;
            String srtDirect = client.download(itemId, nullCodecTrack);
            assertEquals(2, Srt.parse(srtDirect).size());

            // And refreshSavedLocalTracks populates the missing codec on Info
            assertTrue(client.refreshSavedLocalTracks(restored));
            assertEquals("S_TEXT/UTF8", restored.tracks.get(0).codec);
            String srtRestored = client.download(itemId, restored.tracks.get(0));
            assertEquals(2, Srt.parse(srtRestored).size());
        } finally {
            mkvFile.delete();
            tmpDir.delete();
        }
    }

    // =========================================================================
    // 7. Cancel mid-load, then replay same video -> loads normally (MKV & sidecar)
    // =========================================================================

    @Test
    public void cancelMidLoadThenReplaySameVideoLoadsNormally() throws Exception {
        File tmpDir = Files.createTempDirectory("suboverlay_replay_").toFile();
        File mkvFile = new File(tmpDir, "ReplayMovie.mkv");
        File srtFile = new File(tmpDir, "ReplayMovie.en.srt");
        try {
            Files.write(mkvFile.toPath(), buildMkvWithVideoBlocks(8, true, false));
            Files.write(srtFile.toPath(),
                    "1\n00:00:01,000 --> 00:00:03,000\nSidecar hello\n\n".getBytes(StandardCharsets.UTF_8));

            LocalVideo.VideoCandidate cand = new LocalVideo.VideoCandidate(
                    "ReplayMovie.mkv", "ReplayMovie", 120_000L, mkvFile.length(), mkvFile.lastModified() / 1000L,
                    mkvFile.getAbsolutePath(), null, LocalVideo.Source.DIRECT_SCAN);
            LocalVideo.TrackInfo ti = new LocalVideo.TrackInfo(3, "S_TEXT/UTF8", "en", "English", true, false);
            LocalVideo.SidecarInfo si = new LocalVideo.SidecarInfo("ReplayMovie.en.srt", "srt", "en", false, srtFile);
            LocalVideo.ProbeResult probe = new LocalVideo.ProbeResult(
                    cand, null, 0L, Collections.singletonList(ti), Collections.singletonList(si));

            MemPrefs prefs = new MemPrefs();
            GenericMediaClient firstClient = new GenericMediaClient("org.videolan.vlc",
                    (shown, dur, cancel) -> probe, null);
            AtomicBoolean firstCancel = new AtomicBoolean(false);
            firstClient.setCancelFlag(firstCancel);

            Emby.Playing playing = firstClient.playing("ReplayMovie.mkv", 120_000L, false);
            assertNotNull(playing);
            Info info = firstClient.info(playing);
            info.title = "ReplayMovie.mkv";
            info.save(prefs);

            // Simulate user stopping playback mid-load
            firstCancel.set(true);
            Emby.Subtitle mkvTrack = info.tracks.get(1);
            assertEquals("local_mkv", mkvTrack.sourceId);
            try {
                firstClient.download(info.itemId, mkvTrack);
                fail("Expected MkvSubtitles.CancelledException when cancelled mid-load");
            } catch (MkvSubtitles.CancelledException expected) {
                // OK
            }

            // Simulate replaying the exact same video (reading saved Info, fresh client & cancel flag)
            Info replayedInfo = Info.read(prefs);
            assertNotNull(replayedInfo);
            assertEquals("S_TEXT/UTF8", replayedInfo.tracks.get(1).codec);

            GenericMediaClient replayClient = new GenericMediaClient("org.videolan.vlc",
                    (shown, dur, cancel) -> probe, null);
            replayClient.setCancelFlag(new AtomicBoolean(false));
            String sig = replayClient.checkLocalSignature("ReplayMovie.mkv", 120_000L);
            assertEquals(replayedInfo.localSig, sig);

            // Both local_mkv and local_side load cleanly on replay / after cache clear
            String mkvSrt = replayClient.download(replayedInfo.itemId, replayedInfo.tracks.get(1));
            List<Srt.Cue> mkvCues = Srt.parse(mkvSrt);
            assertEquals(2, mkvCues.size());
            assertEquals("Line one", mkvCues.get(0).text);
            assertEquals("Line two", mkvCues.get(1).text);

            String sideSrt = replayClient.download(replayedInfo.itemId, replayedInfo.tracks.get(0));
            List<Srt.Cue> sideCues = Srt.parse(sideSrt);
            assertEquals(1, sideCues.size());
            assertEquals("Sidecar hello", sideCues.get(0).text);
        } finally {
            mkvFile.delete();
            srtFile.delete();
            tmpDir.delete();
        }
    }

    // =========================================================================
    // Synthetic MKV Builder & Counting SeekableByteChannel
    // =========================================================================

    private static byte[] buildMkvWithVideoBlocks(int videoBlocksPerCluster, boolean withRelPos, boolean corruptRelPos)
            throws IOException {
        byte[] infoElem = ebmlElem(0x1549A966L, ebmlUInt(0x2AD7B1L, 1_000_000L));
        byte[] tracksElem = ebmlElem(0x1654AE6BL, concat(
                ebmlElem(0xAEL, concat(ebmlUInt(0xD7L, 1), ebmlUInt(0x83L, 1), ebmlStr(0x86L, "V_MPEG4/ISO/AVC"))),
                ebmlElem(0xAEL, concat(ebmlUInt(0xD7L, 3), ebmlUInt(0x83L, 0x11), ebmlStr(0x86L, "S_TEXT/UTF8")))
        ));

        byte[] videoPayload = new byte[8192];
        byte[] oneVideoBlock = ebmlElem(0xA3L, makeBlock(1, 0, 0, videoPayload));

        // Cluster 1 at 10_000 ms
        byte[] ts1 = ebmlUInt(0xE7L, 10_000);
        ByteArrayOutputStream c1Body = new ByteArrayOutputStream();
        c1Body.write(ts1);
        int firstVidRel1 = ts1.length;
        for (int i = 0; i < videoBlocksPerCluster; i++) c1Body.write(oneVideoBlock);
        int subRel1 = c1Body.size();
        c1Body.write(ebmlElem(0xA0L, concat(
                ebmlElem(0xA1L, makeBlock(3, 500, 0, "Line one".getBytes(StandardCharsets.UTF_8))),
                ebmlUInt(0x9BL, 3000)
        )));
        byte[] cluster1 = ebmlElem(0x1F43B675L, c1Body.toByteArray());

        // Cluster 2 at 60_000 ms
        byte[] ts2 = ebmlUInt(0xE7L, 60_000);
        ByteArrayOutputStream c2Body = new ByteArrayOutputStream();
        c2Body.write(ts2);
        for (int i = 0; i < videoBlocksPerCluster; i++) c2Body.write(oneVideoBlock);
        int subRel2 = c2Body.size();
        c2Body.write(ebmlElem(0xA0L, concat(
                ebmlElem(0xA1L, makeBlock(3, 200, 0, "Line two".getBytes(StandardCharsets.UTF_8))),
                ebmlUInt(0x9BL, 4000)
        )));
        byte[] cluster2 = ebmlElem(0x1F43B675L, c2Body.toByteArray());

        int seekHeadSize = buildSeekHead(0, 0, 0).length;
        int infoPos = seekHeadSize;
        int tracksPos = infoPos + infoElem.length;
        int c1Pos = tracksPos + tracksElem.length;
        int c2Pos = c1Pos + cluster1.length;
        int cuesPos = c2Pos + cluster2.length;
        byte[] seekHead = buildSeekHead(infoPos, tracksPos, cuesPos);

        long rel1Arg = withRelPos ? (corruptRelPos ? firstVidRel1 : subRel1) : -1L;
        long rel2Arg = withRelPos ? (corruptRelPos ? (c2Body.size() + 9999) : subRel2) : -1L;

        byte[] cuesElem = ebmlElem(0x1C53BB6BL, concat(
                cuePoint(10_500, 3, c1Pos, rel1Arg, 3000),
                cuePoint(60_200, 3, c2Pos, rel2Arg, 4000)
        ));

        return wrapMkv(concat(seekHead, infoElem, tracksElem, cluster1, cluster2, cuesElem));
    }

    private static byte[] cuePoint(long cueTime, int track, long clusterPos, long relPos, long cueDuration)
            throws IOException {
        ByteArrayOutputStream tp = new ByteArrayOutputStream();
        tp.write(ebmlUInt(0xF7L, track));
        tp.write(ebmlUInt(0xF1L, clusterPos));
        if (relPos >= 0) tp.write(ebmlUInt(0xF0L, relPos));
        if (cueDuration > 0) tp.write(ebmlUInt(0xB2L, cueDuration));
        return ebmlElem(0xBBL, concat(
                ebmlUInt(0xB3L, cueTime),
                ebmlElem(0xB7L, tp.toByteArray())
        ));
    }

    private static byte[] wrapMkv(byte[] segmentPayload) throws IOException {
        byte[] ebml = ebmlElem(0x1A45DFA3L, ebmlStr(0x4282L, "matroska"));
        byte[] seg = ebmlElem(0x18538067L, segmentPayload);
        return concat(ebml, seg);
    }

    private static byte[] buildSeekHead(int infoPos, int tracksPos, int cuesPos) throws IOException {
        return ebmlElem(0x114D9B74L, concat(
                seekEntry(0x1549A966L, infoPos),
                seekEntry(0x1654AE6BL, tracksPos),
                seekEntry(0x1C53BB6BL, cuesPos)
        ));
    }

    private static byte[] seekEntry(long id, int pos) throws IOException {
        return ebmlElem(0x4DBBL, concat(
                ebmlUInt(0x53ABL, id),
                ebmlElem(0x53ACL, new byte[] {
                        (byte) ((pos >> 24) & 0xFF),
                        (byte) ((pos >> 16) & 0xFF),
                        (byte) ((pos >> 8) & 0xFF),
                        (byte) (pos & 0xFF)
                })
        ));
    }

    private static byte[] makeBlock(int trackNumber, int relTs, int flags, byte[] payload) {
        byte[] out = new byte[4 + payload.length];
        out[0] = (byte) (0x80 | (trackNumber & 0x7F));
        out[1] = (byte) ((relTs >> 8) & 0xFF);
        out[2] = (byte) (relTs & 0xFF);
        out[3] = (byte) (flags & 0xFF);
        System.arraycopy(payload, 0, out, 4, payload.length);
        return out;
    }

    private static byte[] ebmlElem(long id, byte[] payload) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        writeId(out, id);
        writeVintSize(out, payload.length);
        out.write(payload);
        return out.toByteArray();
    }

    private static byte[] ebmlUInt(long id, long val) throws IOException {
        ByteArrayOutputStream b = new ByteArrayOutputStream();
        if (val == 0) {
            b.write(0);
        } else {
            byte[] tmp = new byte[8];
            int n = 0;
            long v = val;
            while (v > 0) {
                tmp[7 - n] = (byte) (v & 0xFF);
                v >>>= 8;
                n++;
            }
            b.write(tmp, 8 - n, n);
        }
        return ebmlElem(id, b.toByteArray());
    }

    private static byte[] ebmlStr(long id, String s) throws IOException {
        return ebmlElem(id, s.getBytes(StandardCharsets.UTF_8));
    }

    private static void writeId(ByteArrayOutputStream out, long id) {
        if (id <= 0xFFL) {
            out.write((int) id);
        } else if (id <= 0xFFFFL) {
            out.write((int) ((id >> 8) & 0xFF));
            out.write((int) (id & 0xFF));
        } else if (id <= 0xFFFFFFL) {
            out.write((int) ((id >> 16) & 0xFF));
            out.write((int) ((id >> 8) & 0xFF));
            out.write((int) (id & 0xFF));
        } else {
            out.write((int) ((id >> 24) & 0xFF));
            out.write((int) ((id >> 16) & 0xFF));
            out.write((int) ((id >> 8) & 0xFF));
            out.write((int) (id & 0xFF));
        }
    }

    private static void writeVintSize(ByteArrayOutputStream out, long size) {
        if (size < 0x7FL) {
            out.write((int) (0x80 | size));
        } else if (size < 0x3FFFL) {
            out.write((int) (0x40 | ((size >> 8) & 0x3F)));
            out.write((int) (size & 0xFF));
        } else if (size < 0x1FFFFFL) {
            out.write((int) (0x20 | ((size >> 16) & 0x1F)));
            out.write((int) ((size >> 8) & 0xFF));
            out.write((int) (size & 0xFF));
        } else {
            out.write((int) (0x10 | ((size >> 24) & 0x0F)));
            out.write((int) ((size >> 16) & 0xFF));
            out.write((int) ((size >> 8) & 0xFF));
            out.write((int) (size & 0xFF));
        }
    }

    private static byte[] concat(byte[]... parts) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        for (byte[] p : parts) out.write(p);
        return out.toByteArray();
    }

    private static final class CountingByteArrayChannel implements SeekableByteChannel {
        private final byte[] data;
        private long pos = 0;
        private boolean open = true;
        int readCount = 0;
        long bytesRead = 0;

        CountingByteArrayChannel(byte[] data) {
            this.data = data;
        }

        @Override public int read(ByteBuffer dst) {
            if (pos >= data.length) return -1;
            int n = (int) Math.min(dst.remaining(), data.length - pos);
            dst.put(data, (int) pos, n);
            pos += n;
            readCount++;
            bytesRead += n;
            return n;
        }

        @Override public int write(ByteBuffer src) { throw new UnsupportedOperationException(); }
        @Override public long position() { return pos; }
        @Override public SeekableByteChannel position(long newPosition) {
            this.pos = Math.max(0, newPosition);
            return this;
        }
        @Override public long size() { return data.length; }
        @Override public SeekableByteChannel truncate(long size) { throw new UnsupportedOperationException(); }
        @Override public boolean isOpen() { return open; }
        @Override public void close() { open = false; }
    }

    private static final class MemPrefs implements SharedPreferences {
        private final Map<String, Object> map = new HashMap<>();

        @Override public Map<String, ?> getAll() { return new HashMap<>(map); }
        @Override public String getString(String k, String d) { return map.containsKey(k) ? (String) map.get(k) : d; }
        @Override public Set<String> getStringSet(String k, Set<String> d) { return d; }
        @Override public int getInt(String k, int d) { return map.containsKey(k) ? (Integer) map.get(k) : d; }
        @Override public long getLong(String k, long d) { return map.containsKey(k) ? (Long) map.get(k) : d; }
        @Override public float getFloat(String k, float d) { return map.containsKey(k) ? (Float) map.get(k) : d; }
        @Override public boolean getBoolean(String k, boolean d) { return map.containsKey(k) ? (Boolean) map.get(k) : d; }
        @Override public boolean contains(String k) { return map.containsKey(k); }
        @Override public void registerOnSharedPreferenceChangeListener(OnSharedPreferenceChangeListener l) {}
        @Override public void unregisterOnSharedPreferenceChangeListener(OnSharedPreferenceChangeListener l) {}

        @Override public Editor edit() {
            return new Editor() {
                private final Map<String, Object> pending = new HashMap<>();
                private final Set<String> removed = new HashSet<>();
                private boolean clearAll;

                @Override public Editor putString(String k, String v) { pending.put(k, v); return this; }
                @Override public Editor putStringSet(String k, Set<String> v) { pending.put(k, v); return this; }
                @Override public Editor putInt(String k, int v) { pending.put(k, v); return this; }
                @Override public Editor putLong(String k, long v) { pending.put(k, v); return this; }
                @Override public Editor putFloat(String k, float v) { pending.put(k, v); return this; }
                @Override public Editor putBoolean(String k, boolean v) { pending.put(k, v); return this; }
                @Override public Editor remove(String k) { removed.add(k); return this; }
                @Override public Editor clear() { clearAll = true; return this; }
                @Override public boolean commit() { apply(); return true; }
                @Override public void apply() {
                    if (clearAll) map.clear();
                    for (String k : removed) map.remove(k);
                    map.putAll(pending);
                }
            };
        }
    }
}
