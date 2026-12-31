package com.suboverlay;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.SeekableByteChannel;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import org.junit.Test;

import static org.junit.Assert.*;

/**
 * Unit tests for SubOverlay 1.1 Step 2:
 * - Strict filename/title & duration (<= 3s) matching rules
 * - Ambiguous/duplicate file rejection
 * - API 28-29 storage root extraction from getExternalFilesDirs(null)
 * - Sidecar subtitle strict matching
 * - MKV/WebM EBML track listing (front Tracks, tail Tracks via SeekHead, corrupt/truncated safety)
 */
public class LocalVideoTest {

    @Test
    public void durationToleranceAllows3SecondsRejects4Seconds() {
        assertTrue(LocalVideo.matchesDuration(600_000L, 600_000L));
        assertTrue(LocalVideo.matchesDuration(600_000L, 603_000L));
        assertTrue(LocalVideo.matchesDuration(603_000L, 600_000L));
        assertFalse(LocalVideo.matchesDuration(600_000L, 604_000L));
        assertFalse(LocalVideo.matchesDuration(604_000L, 600_000L));
        // Unknown duration on either side returns true (uniqueness checked in selectCandidate)
        assertTrue(LocalVideo.matchesDuration(0L, 600_000L));
        assertTrue(LocalVideo.matchesDuration(600_000L, 0L));
    }

    @Test
    public void matchingIgnoresOnlyCaseSpacesDotsUnderscoresAndSupportsMediaTitle() {
        assertTrue(LocalVideo.matchesName("The Matrix", "the.matrix.mkv", ""));
        assertTrue(LocalVideo.matchesName("The_Matrix", "THE MATRIX.mp4", ""));
        assertTrue(LocalVideo.matchesName("Movie.2024", "Movie 2024.mkv", ""));
        // Filename differs from MediaStore TITLE -> matches via TITLE
        assertTrue(LocalVideo.matchesName("Spirited Away", "VID_0042.mkv", "Spirited Away"));
        // No fuzzy matching
        assertFalse(LocalVideo.matchesName("Movie", "Movie 2.mkv", ""));
        assertFalse(LocalVideo.matchesName("The Matrix", "The Matrix Reloaded.mkv", ""));
    }

    @Test
    public void candidateSelectionHandlesDuplicatesAndDurationDisambiguation() {
        LocalVideo.VideoCandidate cut1 = new LocalVideo.VideoCandidate(
                "Dune.mkv", "Dune", 9_300_000L, 5_000_000_000L, 100L, "/storage/a/Dune.mkv", null, LocalVideo.Source.MEDIASTORE);
        LocalVideo.VideoCandidate cut2 = new LocalVideo.VideoCandidate(
                "Dune.mkv", "Dune", 9_600_000L, 6_000_000_000L, 200L, "/storage/b/Dune.mkv", null, LocalVideo.Source.MEDIASTORE);

        // Same name, different durations -> picks the one within 3s
        LocalVideo.CandidateMatch m1 = LocalVideo.selectCandidate(Arrays.asList(cut1, cut2), "Dune", 9_302_500L);
        assertSame(cut1, m1.match);
        assertEquals(2500L, m1.durationDiffMs);

        // Duration off by 4s -> DURATION_MISMATCH
        LocalVideo.CandidateMatch mMiss = LocalVideo.selectCandidate(Collections.singletonList(cut1), "Dune", 9_304_000L);
        assertNull(mMiss.match);
        assertEquals(LocalVideo.MissReason.DURATION_MISMATCH, mMiss.missReason);
        assertEquals(4000L, mMiss.durationDiffMs);

        // Two distinct files with same duration but different sizes -> AMBIGUOUS (never guess)
        LocalVideo.VideoCandidate dup = new LocalVideo.VideoCandidate(
                "Dune.mkv", "Dune", 9_300_000L, 6_000_000_000L, 100L, "/storage/c/Dune.mkv", null, LocalVideo.Source.MEDIASTORE);
        LocalVideo.CandidateMatch mAmb = LocalVideo.selectCandidate(Arrays.asList(cut1, dup), "Dune", 9_300_000L);
        assertNull(mAmb.match);
        assertEquals(LocalVideo.MissReason.AMBIGUOUS, mAmb.missReason);

        // Single file with unknown duration -> allowed when sole match
        LocalVideo.VideoCandidate unk = new LocalVideo.VideoCandidate(
                "Home.mkv", "", 0L, 1_000_000L, 10L, "/usb/Home.mkv", null, LocalVideo.Source.DIRECT_SCAN);
        LocalVideo.CandidateMatch mUnk = LocalVideo.selectCandidate(Collections.singletonList(unk), "Home", 120_000L);
        assertSame(unk, mUnk.match);
        assertEquals(-1L, mUnk.durationDiffMs);
    }

    @Test
    public void storageRootExtractionForApi28And29() {
        assertEquals("/storage/emulated/0",
                LocalVideo.storageRootFromExternalFilesDir("/storage/emulated/0/Android/data/com.suboverlay/files"));
        assertEquals("/storage/1A2B-3C4D",
                LocalVideo.storageRootFromExternalFilesDir("/storage/1A2B-3C4D/Android/data/com.suboverlay/files"));
        assertNull(LocalVideo.storageRootFromExternalFilesDir("/data/user/0/com.suboverlay/files"));
        assertNull(LocalVideo.storageRootFromExternalFilesDir(null));
    }

    @Test
    public void sidecarStrictMatchingRules() {
        LocalVideo.SidecarInfo plain = LocalVideo.matchSidecar("Movie.mkv", "Movie.srt", 1024, null);
        assertNotNull(plain);
        assertEquals("", plain.language);
        assertEquals("srt", plain.extension);
        assertFalse(plain.forced);

        LocalVideo.SidecarInfo zhTw = LocalVideo.matchSidecar("Movie.mkv", "movie.zh-TW.ass", 2048, null);
        assertNotNull(zhTw);
        assertEquals("zh-TW", zhTw.language);
        assertEquals("ass", zhTw.extension);
        assertFalse(zhTw.forced);

        LocalVideo.SidecarInfo enForced = LocalVideo.matchSidecar("Movie.mkv", "Movie.en.forced.vtt", 512, null);
        assertNotNull(enForced);
        assertEquals("en", enForced.language);
        assertTrue(enForced.forced);

        // Movie 2.srt and Movie2.srt must NOT match Movie.mkv
        assertNull(LocalVideo.matchSidecar("Movie.mkv", "Movie 2.srt", 1024, null));
        assertNull(LocalVideo.matchSidecar("Movie.mkv", "Movie2.srt", 1024, null));
        // Over 20 MB rejected
        assertNull(LocalVideo.matchSidecar("Movie.mkv", "Movie.srt", LocalVideo.MAX_SIDECAR_BYTES + 1, null));
        // Unsupported extension rejected
        assertNull(LocalVideo.matchSidecar("Movie.mkv", "Movie.txt", 100, null));
    }

    @Test
    public void mkvAndWebmTrackListingParsesFrontTracksAndTailTracksViaSeekHead() throws Exception {
        byte[] tracksBody = concat(
                // Video track (TrackType = 1) -> should be ignored
                ebmlElem(0xAEL, concat(
                        ebmlUInt(0xD7L, 1),
                        ebmlUInt(0x83L, 1),
                        ebmlStr(0x86L, "V_MPEG4/ISO/AVC")
                )),
                // SRT subtitle track (TrackType = 0x11)
                ebmlElem(0xAEL, concat(
                        ebmlUInt(0xD7L, 3),
                        ebmlUInt(0x83L, 0x11),
                        ebmlStr(0x86L, "S_TEXT/UTF8"),
                        ebmlStr(0x22B59CL, "eng"),
                        ebmlStr(0x536EL, "English")
                )),
                // WebM VTT subtitle track with IETF language & forced flag
                ebmlElem(0xAEL, concat(
                        ebmlUInt(0xD7L, 4),
                        ebmlUInt(0x83L, 0x11),
                        ebmlStr(0x86L, "D_WEBVTT/SUBTITLES"),
                        ebmlStr(0x22B59DL, "zh-TW"),
                        ebmlUInt(0x55AAL, 1)
                )),
                // PGS image subtitle track (listed so diagnostic shows it, isTextSubtitle() == false)
                ebmlElem(0xAEL, concat(
                        ebmlUInt(0xD7L, 5),
                        ebmlUInt(0x83L, 0x11),
                        ebmlStr(0x86L, "S_HDMV/PGS"),
                        ebmlStr(0x22B59CL, "jpn")
                ))
        );
        byte[] tracksElem = ebmlElem(0x1654AE6BL, tracksBody);

        // Case 1: Tracks near start of Segment
        byte[] mkvFront = concat(
                ebmlElem(0x1A45DFA3L, new byte[] { 0x42, (byte) 0x86, (byte) 0x81, 0x01 }),
                ebmlElem(0x18538067L, tracksElem)
        );
        List<LocalVideo.TrackInfo> frontTracks = LocalVideo.listMkvTracks(new ByteArrayChannel(mkvFront));
        assertEquals(3, frontTracks.size());
        assertEquals("S_TEXT/UTF8", frontTracks.get(0).codecId);
        assertEquals("eng", frontTracks.get(0).language);
        assertTrue(MkvSubtitles.isSupportedCodec(frontTracks.get(0).codecId));
        assertEquals("D_WEBVTT/SUBTITLES", frontTracks.get(1).codecId);
        assertEquals("zh-TW", frontTracks.get(1).language);
        assertTrue(frontTracks.get(1).isForced);
        assertTrue(MkvSubtitles.isSupportedCodec(frontTracks.get(1).codecId));
        assertEquals("S_HDMV/PGS", frontTracks.get(2).codecId);
        assertFalse(MkvSubtitles.isSupportedCodec(frontTracks.get(2).codecId));

        // Case 2: Tracks placed at the tail after a Cluster, located via SeekHead
        byte[] clusterElem = ebmlElem(0x1F43B675L, new byte[64]);
        // Build SeekHead with fixed 2-byte SeekPosition so we know its exact size
        byte[] seekPlaceholder = ebmlElem(0x114D9B74L, ebmlElem(0x4DBBL, concat(
                ebmlBytes(0x53ABL, new byte[] { 0x16, 0x54, (byte) 0xAE, 0x6B }),
                ebmlBytes(0x53ACL, new byte[] { 0x00, 0x00 })
        )));
        int tracksOffsetInSeg = seekPlaceholder.length + clusterElem.length;
        byte[] seekHead = ebmlElem(0x114D9B74L, ebmlElem(0x4DBBL, concat(
                ebmlBytes(0x53ABL, new byte[] { 0x16, 0x54, (byte) 0xAE, 0x6B }),
                ebmlBytes(0x53ACL, new byte[] { (byte) ((tracksOffsetInSeg >> 8) & 0xFF), (byte) (tracksOffsetInSeg & 0xFF) })
        )));
        byte[] mkvTail = concat(
                ebmlElem(0x1A45DFA3L, new byte[] { 0x42, (byte) 0x86, (byte) 0x81, 0x01 }),
                ebmlElem(0x18538067L, concat(seekHead, clusterElem, tracksElem))
        );
        List<LocalVideo.TrackInfo> tailTracks = LocalVideo.listMkvTracks(new ByteArrayChannel(mkvTail));
        assertEquals(3, tailTracks.size());
        assertEquals("zh-TW", tailTracks.get(1).language);
    }

    @Test
    public void corruptOrTruncatedMkvReturnsSafelyWithoutCrashing() {
        assertTrue(LocalVideo.listMkvTracks(new ByteArrayChannel(new byte[0])).isEmpty());
        assertTrue(LocalVideo.listMkvTracks(new ByteArrayChannel(new byte[] { 0x00, 0x00, 0x00, 0x00 })).isEmpty());
        // Valid EBML header ID but truncated size & garbage payload
        assertTrue(LocalVideo.listMkvTracks(new ByteArrayChannel(new byte[] {
                0x1A, 0x45, (byte) 0xDF, (byte) 0xA3, (byte) 0xFF, (byte) 0xFF
        })).isEmpty());
    }

    @Test
    public void mkvTrackLanguagesNormalizeNewIso639CodesAndConfusingTags() {
        String[][] tracksSpec = {
                {"slo", "sk"}, {"slk", "sk"}, {"slv", "sl"}, {"srp", "sr"}, {"scc", "sr"},
                {"hrv", "hr"}, {"scr", "hr"}, {"est", "et"}, {"per", "fa"}, {"fas", "fa"},
                {"rum", "ro"}, {"ron", "ro"}, {"gre", "el"}, {"ell", "el"}, {"alb", "sq"},
                {"sqi", "sq"}, {"mac", "mk"}, {"mkd", "mk"}, {"may", "ms"}, {"msa", "ms"},
                {"nob", "nb"}, {"nno", "nb"}, {"nor", "nb"}, {"heb", "he"}, {"ara", "ar"},
        };
        ByteArrayOutputStream tracksBody = new ByteArrayOutputStream();
        for (int i = 0; i < tracksSpec.length; i++) {
            byte[] entry = ebmlElem(0xAEL, concat(
                    ebmlUInt(0xD7L, i + 1),
                    ebmlUInt(0x83L, 0x11),
                    ebmlStr(0x86L, "S_TEXT/UTF8"),
                    ebmlStr(0x22B59CL, tracksSpec[i][0])
            ));
            tracksBody.write(entry, 0, entry.length);
        }
        // Also verify LanguageIETF with script/region subtag (e.g. sr-Latn)
        byte[] ietfEntry = ebmlElem(0xAEL, concat(
                ebmlUInt(0xD7L, tracksSpec.length + 1),
                ebmlUInt(0x83L, 0x11),
                ebmlStr(0x86L, "S_TEXT/UTF8"),
                ebmlStr(0x22B59CL, "srp"),
                ebmlStr(0x22B59DL, "sr-Latn")
        ));
        tracksBody.write(ietfEntry, 0, ietfEntry.length);

        byte[] mkv = concat(
                ebmlElem(0x1A45DFA3L, new byte[] { 0x42, (byte) 0x86, (byte) 0x81, 0x01 }),
                ebmlElem(0x18538067L, ebmlElem(0x1654AE6BL, tracksBody.toByteArray()))
        );
        List<LocalVideo.TrackInfo> parsed = LocalVideo.listMkvTracks(new ByteArrayChannel(mkv));
        assertEquals(tracksSpec.length + 1, parsed.size());
        for (int i = 0; i < tracksSpec.length; i++) {
            assertEquals("MKV tag " + tracksSpec[i][0],
                    tracksSpec[i][1], Pick.lang(parsed.get(i).language));
        }
        assertEquals("sr-Latn", parsed.get(tracksSpec.length).language);
        assertEquals("sr", Pick.lang(parsed.get(tracksSpec.length).language));
    }

    // --- Minimal EBML test helpers ---

    private static byte[] ebmlElem(long id, byte[] payload) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        writeRawId(out, id);
        writeVintSize(out, payload.length);
        out.write(payload, 0, payload.length);
        return out.toByteArray();
    }

    private static byte[] ebmlUInt(long id, int value) {
        return ebmlElem(id, new byte[] { (byte) (value & 0xFF) });
    }

    private static byte[] ebmlStr(long id, String s) {
        return ebmlElem(id, s.getBytes(StandardCharsets.UTF_8));
    }

    private static byte[] ebmlBytes(long id, byte[] b) {
        return ebmlElem(id, b);
    }

    private static void writeRawId(ByteArrayOutputStream out, long id) {
        int bytes = id <= 0xFF ? 1 : id <= 0xFFFF ? 2 : id <= 0xFFFFFF ? 3 : 4;
        for (int i = bytes - 1; i >= 0; i--) out.write((int) ((id >> (8 * i)) & 0xFF));
    }

    private static void writeVintSize(ByteArrayOutputStream out, int len) {
        if (len < 0x7F) {
            out.write(0x80 | len);
        } else {
            out.write(0x40 | ((len >> 8) & 0x3F));
            out.write(len & 0xFF);
        }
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
        @Override public int write(ByteBuffer src) throws IOException { throw new IOException("read-only"); }
        @Override public long position() { return pos; }
        @Override public SeekableByteChannel position(long newPosition) {
            this.pos = (int) Math.max(0, Math.min(data.length, newPosition));
            return this;
        }
        @Override public long size() { return data.length; }
        @Override public SeekableByteChannel truncate(long size) throws IOException { throw new IOException("read-only"); }
        @Override public boolean isOpen() { return open; }
        @Override public void close() { open = false; }
    }
}
