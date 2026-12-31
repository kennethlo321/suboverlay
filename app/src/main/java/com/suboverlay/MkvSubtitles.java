package com.suboverlay;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.SeekableByteChannel;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.regex.Pattern;
import java.util.zip.DataFormatException;
import java.util.zip.Inflater;

/**
 * Pure-Java, read-only MKV / WebM text subtitle extractor.
 * Never copies or modifies the video, never logs titles/filenames/paths,
 * skips video/audio payloads, uses Cues + CueRelativePosition direct block
 * jumps when available, buffers header reads, supports zlib and header-stripping
 * ContentCompression, converts ASS/SSA blocks to clean SRT, emits optional
 * progressive partial SRT during full scans, and aborts immediately on cancellation.
 */
final class MkvSubtitles {
    static final class CancelledException extends IOException {
        CancelledException() { super("Cancelled"); }
    }

    interface ProgressListener {
        void onPartialSrt(String partialSrt);
    }

    static final class ExtractResult {
        final String srt;
        final boolean usedCues;
        final int cueCount;

        ExtractResult(String srt, boolean usedCues, int cueCount) {
            this.srt = srt == null ? "" : srt;
            this.usedCues = usedCues;
            this.cueCount = cueCount;
        }
    }

    // EBML / Matroska Element IDs
    private static final long ID_EBML = 0x1A45DFA3L;
    private static final long ID_SEGMENT = 0x18538067L;
    private static final long ID_SEEK_HEAD = 0x114D9B74L;
    private static final long ID_SEEK = 0x4DBBL;
    private static final long ID_SEEK_ID = 0x53ABL;
    private static final long ID_SEEK_POSITION = 0x53ACL;
    private static final long ID_INFO = 0x1549A966L;
    private static final long ID_TIMESTAMP_SCALE = 0x2AD7B1L;
    private static final long ID_DURATION = 0x4489L;
    private static final long ID_TRACKS = 0x1654AE6BL;
    private static final long ID_TRACK_ENTRY = 0xAEL;
    private static final long ID_TRACK_NUMBER = 0xD7L;
    private static final long ID_CODEC_ID = 0x86L;
    private static final long ID_DEFAULT_DURATION = 0x23E383L;
    private static final long ID_CONTENT_ENCODINGS = 0x6D80L;
    private static final long ID_CONTENT_ENCODING = 0x6240L;
    private static final long ID_CONTENT_ENCODING_SCOPE = 0x5032L;
    private static final long ID_CONTENT_ENCODING_TYPE = 0x5033L;
    private static final long ID_CONTENT_COMPRESSION = 0x5034L;
    private static final long ID_CONTENT_COMP_ALGO = 0x4254L;
    private static final long ID_CONTENT_COMP_SETTINGS = 0x4255L;
    private static final long ID_CUES = 0x1C53BB6BL;
    private static final long ID_CUE_POINT = 0xBBL;
    private static final long ID_CUE_TIME = 0xB3L;
    private static final long ID_CUE_TRACK_POSITIONS = 0xB7L;
    private static final long ID_CUE_TRACK = 0xF7L;
    private static final long ID_CUE_CLUSTER_POSITION = 0xF1L;
    private static final long ID_CUE_RELATIVE_POSITION = 0xF0L;
    private static final long ID_CUE_DURATION = 0xB2L;
    private static final long ID_CLUSTER = 0x1F43B675L;
    private static final long ID_TIMESTAMP = 0xE7L;
    private static final long ID_BLOCK_GROUP = 0xA0L;
    private static final long ID_BLOCK = 0xA1L;
    private static final long ID_BLOCK_DURATION = 0x9BL;
    private static final long ID_SIMPLE_BLOCK = 0xA3L;

    // Direct block read status
    private static final int BLOCK_MATCHED = 1;
    private static final int BLOCK_INVALID = 0;
    private static final int BLOCK_UNSUPPORTED_LACING = -1;

    // Strict safety bounds against corrupt/malicious files
    private static final int MAX_SEEK_HEAD_BYTES = 256 * 1024;
    private static final int MAX_INFO_BYTES = 256 * 1024;
    private static final int MAX_TRACKS_BYTES = 2 * 1024 * 1024;
    private static final int MAX_CUES_BYTES = 16 * 1024 * 1024;
    private static final int MAX_BLOCK_BYTES = 512 * 1024;
    private static final int MAX_DECOMPRESSED_BYTES = 256 * 1024;
    private static final int MAX_COMP_SETTINGS_BYTES = 4096;
    private static final int MAX_CUES_COUNT = 100_000;
    private static final int MAX_CLUSTERS = 500_000;
    private static final int MAX_ELEMS_PER_CLUSTER = 200_000;
    private static final int MAX_TOP_ELEMS = 600_000;
    private static final int MAX_SRT_CHARS = 8 * 1024 * 1024;
    private static final long DEFAULT_CUE_DURATION_MS = 3000L;
    private static final int DIRECT_READ_CHUNK = 4096;
    private static final int SCAN_READ_CHUNK = 16384;
    private static final long PROGRESS_INTERVAL_MS = 1000L;

    private static final Pattern ASS_DRAWING = Pattern.compile("\\{\\\\[^}]*\\\\p[1-9][^}]*\\}|\\{\\\\p[1-9][^}]*\\}");

    private MkvSubtitles() {}

    static boolean isSupportedCodec(String codecId) {
        if (codecId == null) return false;
        String c = codecId.trim().toUpperCase(Locale.ROOT);
        return "S_TEXT/UTF8".equals(c)
                || "S_TEXT/ASS".equals(c)
                || "S_TEXT/SSA".equals(c)
                || "S_TEXT/WEBVTT".equals(c)
                || "D_WEBVTT/SUBTITLES".equals(c);
    }

    static String shortCodecLabel(String codecId) {
        if (codecId == null) return "SUB";
        String c = codecId.trim().toUpperCase(Locale.ROOT);
        if ("S_TEXT/UTF8".equals(c)) return "SRT";
        if ("S_TEXT/ASS".equals(c)) return "ASS";
        if ("S_TEXT/SSA".equals(c)) return "SSA";
        if ("S_TEXT/WEBVTT".equals(c) || "D_WEBVTT/SUBTITLES".equals(c)) return "VTT";
        return c;
    }

    static String extractTrackToSrt(SeekableByteChannel ch, int trackNumber, String codecHint, AtomicBoolean cancelled)
            throws IOException {
        return extractTrack(ch, trackNumber, codecHint, 0L, null, cancelled).srt;
    }

    static String extractTrackToSrt(SeekableByteChannel ch, int trackNumber, String codecHint,
            long hintPositionMs, ProgressListener progress, AtomicBoolean cancelled) throws IOException {
        return extractTrack(ch, trackNumber, codecHint, hintPositionMs, progress, cancelled).srt;
    }

    static ExtractResult extractTrack(SeekableByteChannel ch, int trackNumber, String codecHint, AtomicBoolean cancelled)
            throws IOException {
        return extractTrackInternal(ch, trackNumber, codecHint, false, MAX_CUES_COUNT, 0L, null, cancelled);
    }

    static ExtractResult extractTrack(SeekableByteChannel ch, int trackNumber, String codecHint,
            long hintPositionMs, ProgressListener progress, AtomicBoolean cancelled) throws IOException {
        return extractTrackInternal(ch, trackNumber, codecHint, false, MAX_CUES_COUNT, hintPositionMs, progress, cancelled);
    }

    /** Fast Cues-only head sample for language detection. Never scans a video without Cues index. */
    static String extractTrackHead(SeekableByteChannel ch, int trackNumber, String codecHint, int maxCues, AtomicBoolean cancelled)
            throws IOException {
        return extractTrackInternal(ch, trackNumber, codecHint, true, Math.max(1, maxCues), 0L, null, cancelled).srt;
    }

    private static final class CueEntry {
        final long clusterPos;     // relative to segDataStart
        final long relativePos;    // relative to cluster dataStart, or -1 if absent
        final long durationUnits;  // CueDuration in segment ticks, or -1 if absent
        final long cueTimeUnits;   // CueTime in segment ticks, or -1 if absent

        CueEntry(long clusterPos, long relativePos, long durationUnits, long cueTimeUnits) {
            this.clusterPos = clusterPos;
            this.relativePos = relativePos;
            this.durationUnits = durationUnits;
            this.cueTimeUnits = cueTimeUnits;
        }
    }

    private static final class InfoMeta {
        final long timestampScaleNs;
        final long durationMs;

        InfoMeta(long timestampScaleNs, long durationMs) {
            this.timestampScaleNs = timestampScaleNs;
            this.durationMs = durationMs;
        }
    }

    private static ExtractResult extractTrackInternal(SeekableByteChannel ch, int trackNumber, String codecHint,
            boolean cuesOnly, int maxCues, long hintPositionMs, ProgressListener progress,
            AtomicBoolean cancelled) throws IOException {
        if (ch == null || trackNumber <= 0) return new ExtractResult("", false, 0);
        checkCancel(cancelled);

        try {
            long fileSize = ch.size();
            if (fileSize <= 0) return new ExtractResult("", false, 0);
            BufferedChannel bc = new BufferedChannel(ch, fileSize, SCAN_READ_CHUNK);
            bc.seek(0);

            EbmlElem ebml = readElemHeader(bc, fileSize);
            if (ebml == null || ebml.id != ID_EBML) return new ExtractResult("", false, 0);
            long segPos = ebml.nextPos(fileSize);
            if (segPos <= 0 || segPos >= fileSize) return new ExtractResult("", false, 0);
            bc.seek(segPos);

            EbmlElem seg = readElemHeader(bc, fileSize);
            if (seg == null || seg.id != ID_SEGMENT) return new ExtractResult("", false, 0);
            long segDataStart = seg.dataStart;
            long segEnd = seg.size < 0 ? fileSize : Math.min(fileSize, seg.dataStart + seg.size);

            long infoOffset = -1L;
            long tracksOffset = -1L;
            long cuesOffset = -1L;
            long firstClusterPos = -1L;

            InfoMeta infoMeta = new InfoMeta(1_000_000L, 0L);
            boolean infoParsed = false;
            TrackMeta trackMeta = null;
            TreeMap<Long, List<CueEntry>> cueClusters = new TreeMap<>();
            boolean cuesParsed = false;

            int topSteps = 0;
            while (bc.position() < segEnd && topSteps++ < 4096) {
                checkCancel(cancelled);
                long elemStart = bc.position();
                EbmlElem el = readElemHeader(bc, segEnd);
                if (el == null) break;

                if (el.id == ID_SEEK_HEAD && el.size > 0 && el.size <= MAX_SEEK_HEAD_BYTES) {
                    long[] found = parseSeekHead(bc, Math.min(segEnd, el.dataStart + el.size));
                    if (found[0] >= 0 && infoOffset < 0) infoOffset = found[0];
                    if (found[1] >= 0 && tracksOffset < 0) tracksOffset = found[1];
                    if (found[2] >= 0 && cuesOffset < 0) cuesOffset = found[2];
                } else if (el.id == ID_INFO && !infoParsed && el.size > 0 && el.size <= MAX_INFO_BYTES) {
                    infoMeta = parseInfo(bc, Math.min(segEnd, el.dataStart + el.size));
                    infoParsed = true;
                } else if (el.id == ID_TRACKS && trackMeta == null && el.size > 0 && el.size <= MAX_TRACKS_BYTES) {
                    trackMeta = parseTracksForNumber(bc, Math.min(segEnd, el.dataStart + el.size), trackNumber);
                } else if (el.id == ID_CUES && !cuesParsed && el.size > 0 && el.size <= MAX_CUES_BYTES) {
                    parseCuesForTrack(bc, Math.min(segEnd, el.dataStart + el.size), trackNumber, cueClusters, cancelled);
                    cuesParsed = true;
                } else if (el.id == ID_CLUSTER) {
                    firstClusterPos = elemStart;
                    break;
                }

                long next = el.nextPos(segEnd);
                if (next <= elemStart) break;
                bc.seek(next);
            }

            // Follow SeekHead offsets for Info / Tracks / Cues located after the first Cluster
            if (!infoParsed && infoOffset >= 0) {
                long target = safeAdd(segDataStart, infoOffset, segEnd);
                if (target >= segDataStart && target < segEnd) {
                    bc.seek(target);
                    EbmlElem el = readElemHeader(bc, segEnd);
                    if (el != null && el.id == ID_INFO && el.size > 0 && el.size <= MAX_INFO_BYTES) {
                        infoMeta = parseInfo(bc, Math.min(segEnd, el.dataStart + el.size));
                    }
                }
            }
            if (trackMeta == null && tracksOffset >= 0) {
                long target = safeAdd(segDataStart, tracksOffset, segEnd);
                if (target >= segDataStart && target < segEnd) {
                    bc.seek(target);
                    EbmlElem el = readElemHeader(bc, segEnd);
                    if (el != null && el.id == ID_TRACKS && el.size > 0 && el.size <= MAX_TRACKS_BYTES) {
                        trackMeta = parseTracksForNumber(bc, Math.min(segEnd, el.dataStart + el.size), trackNumber);
                    }
                }
            }
            if (!cuesParsed && cuesOffset >= 0) {
                long target = safeAdd(segDataStart, cuesOffset, segEnd);
                if (target >= segDataStart && target < segEnd) {
                    bc.seek(target);
                    EbmlElem el = readElemHeader(bc, segEnd);
                    if (el != null && el.id == ID_CUES && el.size > 0 && el.size <= MAX_CUES_BYTES) {
                        parseCuesForTrack(bc, Math.min(segEnd, el.dataStart + el.size), trackNumber, cueClusters, cancelled);
                    }
                }
            }

            String codec = (trackMeta != null && !trackMeta.codecId.isEmpty())
                    ? trackMeta.codecId
                    : (codecHint == null ? "" : codecHint);
            if (!isSupportedCodec(codec)) return new ExtractResult("", false, 0);
            if (trackMeta != null && trackMeta.unsupportedEncoding) return new ExtractResult("", false, 0);

            long timestampScaleNs = infoMeta.timestampScaleNs;
            boolean isAss = isAssCodec(codec);
            long defaultDurMs = (trackMeta != null && trackMeta.defaultDurationNs > 0)
                    ? Math.max(1L, trackMeta.defaultDurationNs / 1_000_000L)
                    : 0L;
            List<EncodingRule> encodings = trackMeta != null ? trackMeta.encodings : Collections.emptyList();

            List<RawCue> rawCues = new ArrayList<>();
            boolean[] unsupportedLacing = { false };
            boolean usedCues = !cueClusters.isEmpty();
            if (cuesOnly && !usedCues) return new ExtractResult("", false, 0);
            int cueCap = Math.min(MAX_CUES_COUNT, Math.max(1, maxCues));

            ProgressState progState = (progress != null && !cuesOnly) ? new ProgressState(progress) : null;

            if (usedCues) {
                List<Map.Entry<Long, List<CueEntry>>> ordered = new ArrayList<>(cueClusters.entrySet());
                boolean allDirect = true;
                for (Map.Entry<Long, List<CueEntry>> entry : ordered) {
                    for (CueEntry ce : entry.getValue()) {
                        if (ce.relativePos < 0) {
                            allDirect = false;
                            break;
                        }
                    }
                    if (!allDirect) break;
                }

                // When scanning clusters without CueRelativePosition, start near current playback position
                if (!allDirect && !cuesOnly && hintPositionMs > 0 && ordered.size() > 1) {
                    int startIdx = findCueClusterStartIndex(ordered, hintPositionMs, timestampScaleNs, infoMeta.durationMs);
                    if (startIdx > 0 && startIdx < ordered.size()) {
                        List<Map.Entry<Long, List<CueEntry>>> rotated = new ArrayList<>(ordered.size());
                        rotated.addAll(ordered.subList(startIdx, ordered.size()));
                        rotated.addAll(ordered.subList(0, startIdx));
                        ordered = rotated;
                    }
                }

                for (Map.Entry<Long, List<CueEntry>> entry : ordered) {
                    checkCancel(cancelled);
                    long relClusterPos = entry.getKey();
                    List<CueEntry> clusterEntries = entry.getValue();
                    long pos = safeAdd(segDataStart, relClusterPos, segEnd);
                    if (pos < segDataStart || pos >= segEnd) continue;

                    boolean clusterAllDirect = !clusterEntries.isEmpty();
                    for (CueEntry ce : clusterEntries) {
                        if (ce.relativePos < 0) {
                            clusterAllDirect = false;
                            break;
                        }
                    }

                    bc.setReadSize(clusterAllDirect ? DIRECT_READ_CHUNK : SCAN_READ_CHUNK);
                    bc.seek(pos);
                    EbmlElem cl = readElemHeader(bc, segEnd);
                    if (cl == null || cl.id != ID_CLUSTER) continue;
                    long clEnd = cl.nextPos(segEnd);

                    if (clusterAllDirect) {
                        boolean ok = readClusterDirect(bc, cl.dataStart, clEnd, clusterEntries,
                                trackNumber, timestampScaleNs, defaultDurMs, isAss, encodings,
                                rawCues, unsupportedLacing, cancelled);
                        if (unsupportedLacing[0]) return new ExtractResult("", true, 0);
                        if (!ok) {
                            bc.setReadSize(SCAN_READ_CHUNK);
                            bc.seek(cl.dataStart);
                            scanCluster(bc, clEnd, trackNumber, timestampScaleNs, defaultDurMs, isAss,
                                    encodings, rawCues, unsupportedLacing, cancelled);
                            if (unsupportedLacing[0]) return new ExtractResult("", true, 0);
                        }
                    } else {
                        scanCluster(bc, clEnd, trackNumber, timestampScaleNs, defaultDurMs, isAss,
                                encodings, rawCues, unsupportedLacing, cancelled);
                        if (unsupportedLacing[0]) return new ExtractResult("", true, 0);
                        if (progState != null) progState.maybeEmit(rawCues);
                    }
                    if (rawCues.size() >= cueCap) break;
                }
            } else {
                bc.setReadSize(SCAN_READ_CHUNK);
                long scanStart = firstClusterPos >= segDataStart ? firstClusterPos : segDataStart;
                long midStart = -1L;
                if (hintPositionMs > 30_000L && infoMeta.durationMs > 0 && (segEnd - scanStart) > 4L * 1024L * 1024L) {
                    double frac = Math.min(0.95, Math.max(0.0, (double) (hintPositionMs - 30_000L) / infoMeta.durationMs));
                    long estPos = scanStart + (long) ((segEnd - scanStart) * frac);
                    midStart = findNextClusterSync(bc, estPos, segEnd, cancelled);
                }

                if (midStart > scanStart && midStart < segEnd) {
                    // Pass 1: near current playback position through end of file
                    if (!scanClusterRange(bc, midStart, segEnd, trackNumber, timestampScaleNs, defaultDurMs,
                            isAss, encodings, rawCues, cueCap, unsupportedLacing, progState, cancelled)) {
                        return new ExtractResult("", false, 0);
                    }
                    // Pass 2: beginning of file up to midStart
                    if (rawCues.size() < cueCap) {
                        if (!scanClusterRange(bc, scanStart, midStart, trackNumber, timestampScaleNs, defaultDurMs,
                                isAss, encodings, rawCues, cueCap, unsupportedLacing, progState, cancelled)) {
                            return new ExtractResult("", false, 0);
                        }
                    }
                } else {
                    if (!scanClusterRange(bc, scanStart, segEnd, trackNumber, timestampScaleNs, defaultDurMs,
                            isAss, encodings, rawCues, cueCap, unsupportedLacing, progState, cancelled)) {
                        return new ExtractResult("", false, 0);
                    }
                }
            }

            checkCancel(cancelled);
            String srt = formatAsSrt(rawCues);
            return new ExtractResult(srt, usedCues, rawCues.size());
        } catch (CancelledException ce) {
            throw ce;
        } catch (Throwable ignored) {
            // Corrupt/truncated/oversized MKV: safely return empty without crashing
            return new ExtractResult("", false, 0);
        }
    }

    private static final class ProgressState {
        final ProgressListener listener;
        long lastEmitMs;
        int lastEmitCount;

        ProgressState(ProgressListener listener) {
            this.listener = listener;
            this.lastEmitMs = System.currentTimeMillis();
        }

        void maybeEmit(List<RawCue> cues) {
            if (cues.size() <= lastEmitCount) return;
            long now = System.currentTimeMillis();
            boolean firstBatch = lastEmitCount == 0 && cues.size() >= 8;
            if (firstBatch || (now - lastEmitMs) >= PROGRESS_INTERVAL_MS) {
                String partial = formatAsSrt(new ArrayList<>(cues));
                if (!partial.isEmpty()) {
                    lastEmitCount = cues.size();
                    lastEmitMs = now;
                    listener.onPartialSrt(partial);
                }
            }
        }
    }

    private static int findCueClusterStartIndex(
            List<Map.Entry<Long, List<CueEntry>>> ordered,
            long hintPositionMs,
            long timestampScaleNs,
            long durationMs) {
        long targetMs = Math.max(0L, hintPositionMs - 30_000L);
        int bestIdx = -1;
        boolean hasCueTime = false;
        for (int i = 0; i < ordered.size(); i++) {
            List<CueEntry> list = ordered.get(i).getValue();
            long minTime = Long.MAX_VALUE;
            for (CueEntry ce : list) {
                if (ce.cueTimeUnits >= 0) {
                    hasCueTime = true;
                    long ms = scaleToMs(ce.cueTimeUnits, timestampScaleNs);
                    if (ms < minTime) minTime = ms;
                }
            }
            if (minTime <= targetMs) {
                bestIdx = i;
            } else if (hasCueTime && minTime != Long.MAX_VALUE) {
                break;
            }
        }
        if (hasCueTime) return Math.max(0, bestIdx);
        if (durationMs > 0) {
            double frac = Math.min(0.95, Math.max(0.0, (double) targetMs / durationMs));
            return Math.min(ordered.size() - 1, (int) (ordered.size() * frac));
        }
        return 0;
    }

    private static boolean scanClusterRange(
            BufferedChannel bc,
            long startPos,
            long rangeEnd,
            int trackNumber,
            long timestampScaleNs,
            long defaultDurMs,
            boolean isAss,
            List<EncodingRule> encodings,
            List<RawCue> rawCues,
            int cueCap,
            boolean[] unsupportedLacing,
            ProgressState progState,
            AtomicBoolean cancelled) throws IOException {
        bc.seek(startPos);
        int clusters = 0;
        int steps = 0;
        while (bc.position() < rangeEnd && steps++ < MAX_TOP_ELEMS && clusters < MAX_CLUSTERS) {
            checkCancel(cancelled);
            long elemStart = bc.position();
            EbmlElem el = readElemHeader(bc, rangeEnd);
            if (el == null) break;
            long next = el.nextPos(rangeEnd);
            if (el.id == ID_CLUSTER) {
                clusters++;
                scanCluster(bc, next, trackNumber, timestampScaleNs, defaultDurMs, isAss,
                        encodings, rawCues, unsupportedLacing, cancelled);
                if (unsupportedLacing[0]) return false;
                if (progState != null) progState.maybeEmit(rawCues);
                if (rawCues.size() >= cueCap) break;
            }
            if (next <= elemStart) break;
            bc.seek(next);
        }
        return true;
    }

    /**
     * Locates the next valid Cluster header (0x1F 0x43 0xB6 0x75 + valid VINT size + leading Timestamp)
     * starting at or after estPos, scanning at most 8 MB. Returns -1 if not found.
     */
    private static long findNextClusterSync(BufferedChannel bc, long estPos, long segEnd, AtomicBoolean cancelled)
            throws IOException {
        long maxScanEnd = Math.min(segEnd, estPos + 8L * 1024L * 1024L);
        bc.seek(estPos);
        int checked = 0;
        while (bc.position() + 12 < maxScanEnd) {
            if ((checked++ & 0x3FFF) == 0) checkCancel(cancelled);
            long candidate = bc.position();
            int b0 = bc.readByte(maxScanEnd);
            if (b0 != 0x1F) continue;
            if (bc.readByte(maxScanEnd) != 0x43) { bc.seek(candidate + 1); continue; }
            if (bc.readByte(maxScanEnd) != 0xB6) { bc.seek(candidate + 1); continue; }
            if (bc.readByte(maxScanEnd) != 0x75) { bc.seek(candidate + 1); continue; }

            long size = readVint(bc, segEnd, true);
            if (size == Long.MIN_VALUE || (size >= 0 && size < 4)) {
                bc.seek(candidate + 1);
                continue;
            }
            long clDataStart = bc.position();
            long clEnd = size < 0 ? segEnd : Math.min(segEnd, clDataStart + size);
            // Verify a valid leading Timestamp (0xE7) element inside the first few children
            if (hasLeadingTimestamp(bc, clDataStart, clEnd)) {
                return candidate;
            }
            bc.seek(candidate + 1);
        }
        return -1L;
    }

    private static boolean hasLeadingTimestamp(BufferedChannel bc, long clDataStart, long clEnd) throws IOException {
        bc.seek(clDataStart);
        long probeLimit = Math.min(clEnd, clDataStart + 128);
        int steps = 0;
        while (bc.position() < probeLimit && steps++ < 8) {
            long start = bc.position();
            EbmlElem el = readElemHeader(bc, clEnd);
            if (el == null) return false;
            if (el.id == ID_TIMESTAMP && el.size > 0 && el.size <= 8) return true;
            if (el.id == ID_SIMPLE_BLOCK || el.id == ID_BLOCK_GROUP) return false;
            long next = el.nextPos(clEnd);
            if (next <= start) return false;
            bc.seek(next);
        }
        return false;
    }

    /**
     * Reads only the target subtitle blocks inside a Cluster using CueRelativePosition offsets.
     * Reads the Cluster's Timestamp at most once. Returns false if any cue offset is invalid or
     * does not match targetTrack, signaling the caller to fall back to scanCluster().
     */
    private static boolean readClusterDirect(
            BufferedChannel bc,
            long clDataStart,
            long clEnd,
            List<CueEntry> entries,
            int targetTrack,
            long timestampScaleNs,
            long defaultDurMs,
            boolean isAss,
            List<EncodingRule> encodings,
            List<RawCue> out,
            boolean[] unsupportedLacing,
            AtomicBoolean cancelled) throws IOException {
        long clusterTs = readClusterTimestamp(bc, clDataStart, clEnd);

        // Sort by relativePos ascending and deduplicate identical relativePos within this Cluster
        List<CueEntry> sorted = new ArrayList<>(entries);
        sorted.sort(Comparator.comparingLong(a -> a.relativePos));
        List<CueEntry> unique = new ArrayList<>(sorted.size());
        for (CueEntry ce : sorted) {
            if (!unique.isEmpty() && unique.get(unique.size() - 1).relativePos == ce.relativePos) {
                CueEntry prev = unique.get(unique.size() - 1);
                if (prev.durationUnits <= 0 && ce.durationUnits > 0) {
                    unique.set(unique.size() - 1, ce);
                }
            } else {
                unique.add(ce);
            }
        }

        List<RawCue> clusterCues = new ArrayList<>(unique.size());
        for (CueEntry ce : unique) {
            checkCancel(cancelled);
            long blockPos = safeAdd(clDataStart, ce.relativePos, clEnd);
            if (blockPos < clDataStart || blockPos >= clEnd) return false;
            bc.seek(blockPos);
            EbmlElem el = readElemHeader(bc, clEnd);
            if (el == null) return false;

            int status;
            if (el.id == ID_SIMPLE_BLOCK && el.size > 4 && el.size <= MAX_BLOCK_BYTES) {
                status = readBlockIfTarget(bc, Math.min(clEnd, el.dataStart + el.size), targetTrack,
                        clusterTs, timestampScaleNs, ce.durationUnits, defaultDurMs, isAss, encodings, clusterCues);
            } else if (el.id == ID_BLOCK_GROUP && el.size > 0 && el.size <= MAX_BLOCK_BYTES + 1024) {
                status = scanBlockGroup(bc, Math.min(clEnd, el.dataStart + el.size), targetTrack,
                        clusterTs, timestampScaleNs, ce.durationUnits, defaultDurMs, isAss, encodings, clusterCues);
            } else {
                status = BLOCK_INVALID;
            }

            if (status == BLOCK_UNSUPPORTED_LACING) {
                unsupportedLacing[0] = true;
                return true;
            }
            if (status != BLOCK_MATCHED) {
                return false;
            }
        }

        out.addAll(clusterCues);
        return true;
    }

    /** Reads only the leading Cluster metadata until Timestamp (0xE7) is found; never scans blocks. */
    private static long readClusterTimestamp(BufferedChannel bc, long clDataStart, long clEnd) throws IOException {
        bc.seek(clDataStart);
        int steps = 0;
        while (bc.position() < clEnd && steps++ < 32) {
            long elemStart = bc.position();
            EbmlElem el = readElemHeader(bc, clEnd);
            if (el == null) break;
            if (el.id == ID_TIMESTAMP && el.size > 0 && el.size <= 8) {
                return readUInt(bc, (int) el.size, clEnd);
            }
            if (el.id == ID_SIMPLE_BLOCK || el.id == ID_BLOCK_GROUP) {
                break;
            }
            long next = el.nextPos(clEnd);
            if (next <= elemStart) break;
            bc.seek(next);
        }
        return 0L;
    }

    private static boolean isAssCodec(String codec) {
        if (codec == null) return false;
        String c = codec.trim().toUpperCase(Locale.ROOT);
        return "S_TEXT/ASS".equals(c) || "S_TEXT/SSA".equals(c);
    }

    private static void checkCancel(AtomicBoolean cancelled) throws CancelledException {
        if (cancelled != null && cancelled.get()) throw new CancelledException();
    }

    private static long safeAdd(long a, long b, long limit) {
        if (b < 0 || a > limit - b) return -1L;
        return a + b;
    }

    // =========================================================================
    // Cluster & Block Scanning (skips all non-target track payloads immediately)
    // =========================================================================

    private static void scanCluster(
            BufferedChannel bc,
            long clusterEnd,
            int targetTrack,
            long timestampScaleNs,
            long defaultDurMs,
            boolean isAss,
            List<EncodingRule> encodings,
            List<RawCue> out,
            boolean[] unsupportedLacing,
            AtomicBoolean cancelled) throws IOException {
        long clusterTs = 0L;
        int steps = 0;
        while (bc.position() < clusterEnd && steps++ < MAX_ELEMS_PER_CLUSTER) {
            if ((steps & 63) == 0) checkCancel(cancelled);
            long elemStart = bc.position();
            EbmlElem el = readElemHeader(bc, clusterEnd);
            if (el == null) break;
            long next = el.nextPos(clusterEnd);

            if (el.id == ID_TIMESTAMP && el.size > 0 && el.size <= 8) {
                clusterTs = readUInt(bc, (int) el.size, clusterEnd);
            } else if (el.id == ID_SIMPLE_BLOCK && el.size > 4 && el.size <= MAX_BLOCK_BYTES) {
                int st = readBlockIfTarget(bc, Math.min(clusterEnd, el.dataStart + el.size), targetTrack, clusterTs,
                        timestampScaleNs, -1L, defaultDurMs, isAss, encodings, out);
                if (st == BLOCK_UNSUPPORTED_LACING) {
                    unsupportedLacing[0] = true;
                    return;
                }
            } else if (el.id == ID_BLOCK_GROUP && el.size > 0 && el.size <= MAX_BLOCK_BYTES + 1024) {
                int st = scanBlockGroup(bc, Math.min(clusterEnd, el.dataStart + el.size), targetTrack,
                        clusterTs, timestampScaleNs, -1L, defaultDurMs, isAss, encodings, out);
                if (st == BLOCK_UNSUPPORTED_LACING) {
                    unsupportedLacing[0] = true;
                    return;
                }
            }
            if (out.size() >= MAX_CUES_COUNT) return;
            if (next <= elemStart) break;
            bc.seek(next);
        }
    }

    private static int scanBlockGroup(
            BufferedChannel bc,
            long groupEnd,
            int targetTrack,
            long clusterTs,
            long timestampScaleNs,
            long cueDurationUnits,
            long defaultDurMs,
            boolean isAss,
            List<EncodingRule> encodings,
            List<RawCue> out) throws IOException {
        long blockDataStart = -1L;
        long blockDataEnd = -1L;
        long blockDurationUnits = -1L;
        int steps = 0;
        while (bc.position() < groupEnd && steps++ < 64) {
            long elemStart = bc.position();
            EbmlElem el = readElemHeader(bc, groupEnd);
            if (el == null) break;
            long next = el.nextPos(groupEnd);
            if (el.id == ID_BLOCK && el.size > 4 && el.size <= MAX_BLOCK_BYTES) {
                // Peek track number first so non-target blocks are skipped immediately without reading payload
                long trackNum = readVint(bc, Math.min(groupEnd, el.dataStart + el.size), true);
                if (trackNum == targetTrack) {
                    blockDataStart = el.dataStart;
                    blockDataEnd = Math.min(groupEnd, el.dataStart + el.size);
                }
            } else if (el.id == ID_BLOCK_DURATION && el.size > 0 && el.size <= 8) {
                blockDurationUnits = readUInt(bc, (int) el.size, groupEnd);
            }
            if (next <= elemStart) break;
            bc.seek(next);
        }
        if (blockDataStart >= 0 && blockDataEnd > blockDataStart) {
            long effectiveDurUnits = cueDurationUnits > 0 ? cueDurationUnits : blockDurationUnits;
            bc.seek(blockDataStart);
            return readBlockIfTarget(bc, blockDataEnd, targetTrack, clusterTs, timestampScaleNs,
                    effectiveDurUnits, defaultDurMs, isAss, encodings, out);
        }
        return BLOCK_INVALID;
    }

    private static int readBlockIfTarget(
            BufferedChannel bc,
            long blockEnd,
            int targetTrack,
            long clusterTs,
            long timestampScaleNs,
            long durationUnits,
            long defaultDurMs,
            boolean isAss,
            List<EncodingRule> encodings,
            List<RawCue> out) throws IOException {
        long trackNum = readVint(bc, blockEnd, true);
        if (trackNum != targetTrack) return BLOCK_INVALID; // Skip video/audio payload without reading it!

        long remaining = blockEnd - bc.position();
        if (remaining < 3 || remaining > MAX_BLOCK_BYTES) return BLOCK_INVALID;

        byte[] hdr = bc.readBytes(3, blockEnd);
        if (hdr == null) return BLOCK_INVALID;
        short relTs = (short) (((hdr[0] & 0xFF) << 8) | (hdr[1] & 0xFF));
        int flags = hdr[2] & 0xFF;

        int lacing = (flags >> 1) & 0x03;
        if (lacing != 0) {
            return BLOCK_UNSUPPORTED_LACING;
        }

        int payloadLen = (int) (blockEnd - bc.position());
        if (payloadLen <= 0 || payloadLen > MAX_BLOCK_BYTES) return BLOCK_MATCHED;
        byte[] payload = bc.readBytes(payloadLen, blockEnd);
        if (payload == null) return BLOCK_INVALID;

        byte[] decoded = decodePayload(payload, encodings);
        if (decoded == null || decoded.length == 0) return BLOCK_MATCHED;

        long startMs = scaleToMs(clusterTs + relTs, timestampScaleNs);
        if (startMs < 0) startMs = 0L;
        long durMs = durationUnits > 0
                ? scaleToMs(durationUnits, timestampScaleNs)
                : defaultDurMs;

        String rawText = new String(decoded, StandardCharsets.UTF_8);
        String clean = isAss ? convertAssBlockToText(rawText) : cleanUtf8Block(rawText);
        if (!clean.isEmpty()) {
            out.add(new RawCue(startMs, durMs > 0 ? startMs + durMs : -1L, clean));
        }
        return BLOCK_MATCHED;
    }

    static long scaleToMs(long units, long timestampScaleNs) {
        if (timestampScaleNs <= 0) return units;
        // Avoid overflow for large timestamps
        double ms = (units * (double) timestampScaleNs) / 1_000_000.0;
        if (ms < 0) return 0L;
        if (ms > Long.MAX_VALUE / 2.0) return Long.MAX_VALUE / 2;
        return Math.round(ms);
    }

    /**
     * Converts a Matroska S_TEXT/ASS or S_TEXT/SSA block payload
     * ("ReadOrder,Layer,Style,Name,MarginL,MarginR,MarginV,Effect,Text") into clean subtitle text.
     */
    static String convertAssBlockToText(String payload) {
        if (payload == null || payload.isEmpty()) return "";
        String text = payload;
        int commas = 0;
        for (int i = 0; i < payload.length(); i++) {
            if (payload.charAt(i) == ',') {
                commas++;
                if (commas == 8) {
                    text = payload.substring(i + 1);
                    break;
                }
            }
        }
        // Skip vector drawing commands (e.g., {\p1}m 0 0 l 100 100)
        if (ASS_DRAWING.matcher(text).find()) return "";
        text = text.replace("\\N", "\n").replace("\\n", "\n").replace("\\h", " ");
        return Srt.stripTags(text);
    }

    private static String cleanUtf8Block(String payload) {
        if (payload == null || payload.isEmpty()) return "";
        return Srt.stripTags(payload.replace("\r\n", "\n").replace('\r', '\n'));
    }

    // =========================================================================
    // ContentCompression decoding (zlib + header stripping)
    // =========================================================================

    private static final class EncodingRule {
        final int algo; // 0 = zlib, 3 = header stripping
        final byte[] settings;

        EncodingRule(int algo, byte[] settings) {
            this.algo = algo;
            this.settings = settings;
        }
    }

    private static byte[] decodePayload(byte[] data, List<EncodingRule> rules) {
        if (rules == null || rules.isEmpty()) return data;
        byte[] cur = data;
        // Matroska applies encodings in order during muxing; decode in reverse order
        for (int i = rules.size() - 1; i >= 0; i--) {
            EncodingRule r = rules.get(i);
            if (r.algo == 3) {
                if (r.settings != null && r.settings.length > 0) {
                    if (r.settings.length + cur.length > MAX_DECOMPRESSED_BYTES) return null;
                    byte[] combined = new byte[r.settings.length + cur.length];
                    System.arraycopy(r.settings, 0, combined, 0, r.settings.length);
                    System.arraycopy(cur, 0, combined, r.settings.length, cur.length);
                    cur = combined;
                }
            } else if (r.algo == 0) {
                cur = inflateZlib(cur);
                if (cur == null) return null;
            } else {
                return null;
            }
        }
        return cur;
    }

    private static byte[] inflateZlib(byte[] input) {
        Inflater inf = new Inflater();
        try {
            inf.setInput(input);
            ByteArrayOutputStream out = new ByteArrayOutputStream(Math.min(input.length * 2, 4096));
            byte[] buf = new byte[4096];
            while (!inf.finished()) {
                int n = inf.inflate(buf);
                if (n > 0) {
                    if (out.size() + n > MAX_DECOMPRESSED_BYTES) return null;
                    out.write(buf, 0, n);
                } else if (inf.needsInput() || inf.needsDictionary()) {
                    break;
                }
            }
            return out.toByteArray();
        } catch (DataFormatException e) {
            return null;
        } finally {
            inf.end();
        }
    }

    // =========================================================================
    // Header Parsers: SeekHead, Info, Tracks (with ContentEncodings), Cues
    // =========================================================================

    private static long[] parseSeekHead(BufferedChannel bc, long end) throws IOException {
        long[] res = { -1L, -1L, -1L }; // [Info, Tracks, Cues]
        int steps = 0;
        while (bc.position() < end && steps++ < 512) {
            long start = bc.position();
            EbmlElem el = readElemHeader(bc, end);
            if (el == null) break;
            if (el.id == ID_SEEK && el.size > 0 && el.size <= 128) {
                long seekEnd = Math.min(end, el.dataStart + el.size);
                long seekId = -1L;
                long seekPos = -1L;
                int inner = 0;
                while (bc.position() < seekEnd && inner++ < 16) {
                    long sStart = bc.position();
                    EbmlElem sub = readElemHeader(bc, seekEnd);
                    if (sub == null) break;
                    if (sub.id == ID_SEEK_ID && sub.size > 0 && sub.size <= 8) {
                        seekId = readUInt(bc, (int) sub.size, seekEnd);
                    } else if (sub.id == ID_SEEK_POSITION && sub.size > 0 && sub.size <= 8) {
                        seekPos = readUInt(bc, (int) sub.size, seekEnd);
                    }
                    long sNext = sub.nextPos(seekEnd);
                    if (sNext <= sStart) break;
                    bc.seek(sNext);
                }
                if (seekPos >= 0) {
                    if (seekId == ID_INFO && res[0] < 0) res[0] = seekPos;
                    else if (seekId == ID_TRACKS && res[1] < 0) res[1] = seekPos;
                    else if (seekId == ID_CUES && res[2] < 0) res[2] = seekPos;
                }
            }
            long next = el.nextPos(end);
            if (next <= start) break;
            bc.seek(next);
        }
        return res;
    }

    private static InfoMeta parseInfo(BufferedChannel bc, long end) throws IOException {
        long scale = 1_000_000L;
        double durationUnits = 0.0;
        int steps = 0;
        while (bc.position() < end && steps++ < 256) {
            long start = bc.position();
            EbmlElem el = readElemHeader(bc, end);
            if (el == null) break;
            if (el.id == ID_TIMESTAMP_SCALE && el.size > 0 && el.size <= 8) {
                long v = readUInt(bc, (int) el.size, end);
                if (v > 0) scale = v;
            } else if (el.id == ID_DURATION && (el.size == 4 || el.size == 8)) {
                double d = readFloat(bc, (int) el.size, end);
                if (d > 0 && Double.isFinite(d)) durationUnits = d;
            }
            long next = el.nextPos(end);
            if (next <= start) break;
            bc.seek(next);
        }
        long durMs = durationUnits > 0.0 ? Math.round((durationUnits * (double) scale) / 1_000_000.0) : 0L;
        return new InfoMeta(scale, Math.max(0L, durMs));
    }

    private static final class TrackMeta {
        final String codecId;
        final long defaultDurationNs;
        final List<EncodingRule> encodings;
        final boolean unsupportedEncoding;

        TrackMeta(String codecId, long defaultDurationNs, List<EncodingRule> encodings, boolean unsupportedEncoding) {
            this.codecId = codecId == null ? "" : codecId;
            this.defaultDurationNs = defaultDurationNs;
            this.encodings = encodings;
            this.unsupportedEncoding = unsupportedEncoding;
        }
    }

    private static TrackMeta parseTracksForNumber(BufferedChannel bc, long end, int targetTrack) throws IOException {
        int steps = 0;
        while (bc.position() < end && steps++ < 1024) {
            long start = bc.position();
            EbmlElem el = readElemHeader(bc, end);
            if (el == null) break;
            if (el.id == ID_TRACK_ENTRY && el.size > 0 && el.size <= 131072) {
                TrackMeta m = parseTrackEntryForNumber(bc, Math.min(end, el.dataStart + el.size), targetTrack);
                if (m != null) return m;
            }
            long next = el.nextPos(end);
            if (next <= start) break;
            bc.seek(next);
        }
        return null;
    }

    private static TrackMeta parseTrackEntryForNumber(BufferedChannel bc, long end, int targetTrack) throws IOException {
        int trackNum = -1;
        String codecId = "";
        long defaultDurNs = 0L;
        List<EncodingRule> encodings = new ArrayList<>();
        boolean unsupported = false;

        int steps = 0;
        while (bc.position() < end && steps++ < 256) {
            long start = bc.position();
            EbmlElem el = readElemHeader(bc, end);
            if (el == null) break;
            if (el.id == ID_TRACK_NUMBER && el.size > 0 && el.size <= 8) {
                trackNum = (int) readUInt(bc, (int) el.size, end);
            } else if (el.id == ID_CODEC_ID && el.size > 0 && el.size <= 128) {
                codecId = readUtf8(bc, (int) el.size, end);
            } else if (el.id == ID_DEFAULT_DURATION && el.size > 0 && el.size <= 8) {
                defaultDurNs = readUInt(bc, (int) el.size, end);
            } else if (el.id == ID_CONTENT_ENCODINGS && el.size > 0 && el.size <= 32768) {
                if (!parseContentEncodings(bc, Math.min(end, el.dataStart + el.size), encodings)) {
                    unsupported = true;
                }
            }
            long next = el.nextPos(end);
            if (next <= start) break;
            bc.seek(next);
        }
        if (trackNum != targetTrack) return null;
        return new TrackMeta(codecId, defaultDurNs, encodings, unsupported);
    }

    private static boolean parseContentEncodings(BufferedChannel bc, long end, List<EncodingRule> out) throws IOException {
        int steps = 0;
        while (bc.position() < end && steps++ < 32) {
            long start = bc.position();
            EbmlElem el = readElemHeader(bc, end);
            if (el == null) break;
            if (el.id == ID_CONTENT_ENCODING && el.size > 0 && el.size <= 16384) {
                if (!parseContentEncoding(bc, Math.min(end, el.dataStart + el.size), out)) return false;
            }
            long next = el.nextPos(end);
            if (next <= start) break;
            bc.seek(next);
        }
        return true;
    }

    private static boolean parseContentEncoding(BufferedChannel bc, long end, List<EncodingRule> out) throws IOException {
        long scope = 1L; // default: all frame contents
        long type = 0L;  // default: compression
        int algo = 0;    // default: zlib
        byte[] settings = null;
        boolean hasCompression = false;

        int steps = 0;
        while (bc.position() < end && steps++ < 32) {
            long start = bc.position();
            EbmlElem el = readElemHeader(bc, end);
            if (el == null) break;
            if (el.id == ID_CONTENT_ENCODING_SCOPE && el.size > 0 && el.size <= 4) {
                scope = readUInt(bc, (int) el.size, end);
            } else if (el.id == ID_CONTENT_ENCODING_TYPE && el.size > 0 && el.size <= 4) {
                type = readUInt(bc, (int) el.size, end);
            } else if (el.id == ID_CONTENT_COMPRESSION && el.size > 0 && el.size <= 8192) {
                hasCompression = true;
                long cEnd = Math.min(end, el.dataStart + el.size);
                int cSteps = 0;
                while (bc.position() < cEnd && cSteps++ < 16) {
                    long csStart = bc.position();
                    EbmlElem ce = readElemHeader(bc, cEnd);
                    if (ce == null) break;
                    if (ce.id == ID_CONTENT_COMP_ALGO && ce.size > 0 && ce.size <= 4) {
                        algo = (int) readUInt(bc, (int) ce.size, cEnd);
                    } else if (ce.id == ID_CONTENT_COMP_SETTINGS && ce.size > 0 && ce.size <= MAX_COMP_SETTINGS_BYTES) {
                        settings = bc.readBytes((int) ce.size, cEnd);
                    }
                    long csNext = ce.nextPos(cEnd);
                    if (csNext <= csStart) break;
                    bc.seek(csNext);
                }
            }
            long next = el.nextPos(end);
            if (next <= start) break;
            bc.seek(next);
        }
        // Only apply frame-scope encodings (bit 0)
        if ((scope & 1L) == 0L) return true;
        if (type != 0L) return false; // Encryption not supported
        if (hasCompression) {
            if (algo != 0 && algo != 3) return false;
            out.add(new EncodingRule(algo, settings));
        }
        return true;
    }

    private static void parseCuesForTrack(
            BufferedChannel bc,
            long end,
            int targetTrack,
            TreeMap<Long, List<CueEntry>> outClusters,
            AtomicBoolean cancelled) throws IOException {
        int steps = 0;
        while (bc.position() < end && steps++ < 400_000) {
            if ((steps & 255) == 0) checkCancel(cancelled);
            long start = bc.position();
            EbmlElem el = readElemHeader(bc, end);
            if (el == null) break;
            if (el.id == ID_CUE_POINT && el.size > 0 && el.size <= 4096) {
                parseCuePoint(bc, Math.min(end, el.dataStart + el.size), targetTrack, outClusters);
            }
            long next = el.nextPos(end);
            if (next <= start) break;
            bc.seek(next);
        }
    }

    private static void parseCuePoint(
            BufferedChannel bc,
            long end,
            int targetTrack,
            TreeMap<Long, List<CueEntry>> outClusters) throws IOException {
        long cueTime = -1L;
        List<CueEntry> pending = null;
        int steps = 0;
        while (bc.position() < end && steps++ < 64) {
            long start = bc.position();
            EbmlElem el = readElemHeader(bc, end);
            if (el == null) break;
            if (el.id == ID_CUE_TIME && el.size > 0 && el.size <= 8) {
                cueTime = readUInt(bc, (int) el.size, end);
            } else if (el.id == ID_CUE_TRACK_POSITIONS && el.size > 0 && el.size <= 512) {
                long tpEnd = Math.min(end, el.dataStart + el.size);
                long cueTrack = -1L;
                long clusterPos = -1L;
                long relPos = -1L;
                long cueDur = -1L;
                int inner = 0;
                while (bc.position() < tpEnd && inner++ < 16) {
                    long iStart = bc.position();
                    EbmlElem sub = readElemHeader(bc, tpEnd);
                    if (sub == null) break;
                    if (sub.id == ID_CUE_TRACK && sub.size > 0 && sub.size <= 8) {
                        cueTrack = readUInt(bc, (int) sub.size, tpEnd);
                    } else if (sub.id == ID_CUE_CLUSTER_POSITION && sub.size > 0 && sub.size <= 8) {
                        clusterPos = readUInt(bc, (int) sub.size, tpEnd);
                    } else if (sub.id == ID_CUE_RELATIVE_POSITION && sub.size > 0 && sub.size <= 8) {
                        relPos = readUInt(bc, (int) sub.size, tpEnd);
                    } else if (sub.id == ID_CUE_DURATION && sub.size > 0 && sub.size <= 8) {
                        cueDur = readUInt(bc, (int) sub.size, tpEnd);
                    }
                    long iNext = sub.nextPos(tpEnd);
                    if (iNext <= iStart) break;
                    bc.seek(iNext);
                }
                if (cueTrack == targetTrack && clusterPos >= 0) {
                    if (pending == null) pending = new ArrayList<>(2);
                    pending.add(new CueEntry(clusterPos, relPos, cueDur, cueTime));
                }
            }
            long next = el.nextPos(end);
            if (next <= start) break;
            bc.seek(next);
        }
        if (pending != null) {
            for (CueEntry ce : pending) {
                CueEntry finalEntry = (ce.cueTimeUnits < 0 && cueTime >= 0)
                        ? new CueEntry(ce.clusterPos, ce.relativePos, ce.durationUnits, cueTime)
                        : ce;
                outClusters.computeIfAbsent(finalEntry.clusterPos, k -> new ArrayList<>(2)).add(finalEntry);
            }
        }
    }

    // =========================================================================
    // SRT Serialization
    // =========================================================================

    private static final class RawCue {
        final long startMs;
        final long endMs; // -1 if block had no explicit duration
        final String text;

        RawCue(long startMs, long endMs, String text) {
            this.startMs = startMs;
            this.endMs = endMs;
            this.text = text;
        }
    }

    private static String formatAsSrt(List<RawCue> cues) {
        if (cues.isEmpty()) return "";
        cues.sort((a, b) -> Long.compare(a.startMs, b.startMs));
        StringBuilder sb = new StringBuilder(Math.min(cues.size() * 64, 65536));
        int num = 1;
        for (int i = 0; i < cues.size(); i++) {
            RawCue c = cues.get(i);
            long endMs = c.endMs;
            if (endMs <= c.startMs) {
                long fallback = c.startMs + DEFAULT_CUE_DURATION_MS;
                if (i + 1 < cues.size() && cues.get(i + 1).startMs > c.startMs) {
                    fallback = Math.min(fallback, cues.get(i + 1).startMs);
                }
                endMs = Math.max(c.startMs + 500L, fallback);
            }
            String entry = num + "\n" + Srt.formatTime(c.startMs) + " --> " + Srt.formatTime(endMs) + "\n" + c.text + "\n\n";
            if (sb.length() + entry.length() > MAX_SRT_CHARS) break;
            sb.append(entry);
            num++;
        }
        return sb.toString();
    }

    // =========================================================================
    // Buffered SeekableByteChannel Reader & Low-level EBML Helpers
    // =========================================================================

    static final class BufferedChannel {
        final SeekableByteChannel ch;
        final long fileSize;
        final byte[] buf = new byte[32 * 1024];
        int readSize;
        long bufStart = 0L;
        int bufLen = 0;
        long pos = 0L;

        BufferedChannel(SeekableByteChannel ch, long fileSize, int initialReadSize) {
            this.ch = ch;
            this.fileSize = fileSize;
            setReadSize(initialReadSize);
        }

        void setReadSize(int size) {
            this.readSize = Math.max(512, Math.min(buf.length, size));
        }

        long position() {
            return pos;
        }

        void seek(long newPos) {
            if (newPos < 0L) newPos = 0L;
            else if (newPos > fileSize) newPos = fileSize;
            this.pos = newPos;
        }

        private boolean refill(long limit) throws IOException {
            if (pos >= limit || pos >= fileSize) return false;
            ch.position(pos);
            int toRead = (int) Math.min(readSize, Math.min(buf.length, fileSize - pos));
            if (toRead <= 0) return false;
            ByteBuffer bb = ByteBuffer.wrap(buf, 0, toRead);
            int r = ch.read(bb);
            if (r <= 0) return false;
            bufStart = pos;
            bufLen = r;
            return true;
        }

        int readByte(long limit) throws IOException {
            if (pos >= limit) return -1;
            if (pos >= bufStart && pos < bufStart + bufLen) {
                return buf[(int) (pos++ - bufStart)] & 0xFF;
            }
            if (!refill(limit)) return -1;
            return buf[(int) (pos++ - bufStart)] & 0xFF;
        }

        byte[] readBytes(int n, long limit) throws IOException {
            if (n < 0 || pos + n > limit) return null;
            if (n == 0) return new byte[0];
            byte[] out = new byte[n];
            int off = 0;
            while (off < n) {
                if (pos >= bufStart && pos < bufStart + bufLen) {
                    int avail = (int) Math.min(n - off, (bufStart + bufLen) - pos);
                    System.arraycopy(buf, (int) (pos - bufStart), out, off, avail);
                    pos += avail;
                    off += avail;
                } else if (n - off >= readSize) {
                    ch.position(pos);
                    ByteBuffer bb = ByteBuffer.wrap(out, off, n - off);
                    int r = readFully(ch, bb);
                    if (r <= 0) return null;
                    pos += r;
                    off += r;
                } else {
                    if (!refill(limit)) return null;
                }
            }
            return out;
        }
    }

    static final class EbmlElem {
        final long id;
        final long size; // -1 = unknown size
        final long dataStart;

        EbmlElem(long id, long size, long dataStart) {
            this.id = id;
            this.size = size;
            this.dataStart = dataStart;
        }

        long nextPos(long limit) {
            if (size < 0) return limit;
            if (size > limit - dataStart) return limit;
            return dataStart + size;
        }
    }

    static EbmlElem readElemHeader(BufferedChannel bc, long limit) throws IOException {
        if (bc.position() >= limit) return null;
        long id = readVint(bc, limit, false);
        if (id <= 0) return null;
        long size = readVint(bc, limit, true);
        if (size == Long.MIN_VALUE) return null;
        return new EbmlElem(id, size, bc.position());
    }

    static long readVint(BufferedChannel bc, long limit, boolean stripMarker) throws IOException {
        int first = bc.readByte(limit);
        if (first <= 0) return stripMarker ? Long.MIN_VALUE : -1L;

        int len = 1;
        int mask = 0x80;
        while (len <= 8 && (first & mask) == 0) {
            len++;
            mask >>= 1;
        }
        if (len > 8 || bc.position() + (len - 1) > limit) {
            return stripMarker ? Long.MIN_VALUE : -1L;
        }
        long val = stripMarker ? (first & (mask - 1)) : first;
        for (int i = 1; i < len; i++) {
            int b = bc.readByte(limit);
            if (b < 0) return stripMarker ? Long.MIN_VALUE : -1L;
            val = (val << 8) | (b & 0xFFL);
        }
        if (stripMarker) {
            long allOnes = (1L << (7 * len)) - 1L;
            if (val == allOnes) return -1L;
        }
        return val;
    }

    static long readUInt(BufferedChannel bc, int n, long limit) throws IOException {
        long v = 0L;
        for (int i = 0; i < n; i++) {
            int b = bc.readByte(limit);
            if (b < 0) return 0L;
            v = (v << 8) | (b & 0xFFL);
        }
        return v;
    }

    private static double readFloat(BufferedChannel bc, int n, long limit) throws IOException {
        long bits = readUInt(bc, n, limit);
        if (n == 4) return Float.intBitsToFloat((int) bits);
        if (n == 8) return Double.longBitsToDouble(bits);
        return 0.0;
    }

    static String readUtf8(BufferedChannel bc, int n, long limit) throws IOException {
        byte[] arr = bc.readBytes(n, limit);
        if (arr == null) return "";
        int len = n;
        while (len > 0 && arr[len - 1] == 0) len--;
        return new String(arr, 0, len, StandardCharsets.UTF_8);
    }

    private static int readFully(SeekableByteChannel ch, ByteBuffer buf) throws IOException {
        int total = 0;
        while (buf.hasRemaining()) {
            int r = ch.read(buf);
            if (r <= 0) break;
            total += r;
        }
        return total;
    }
}
