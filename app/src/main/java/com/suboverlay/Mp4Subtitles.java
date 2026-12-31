package com.suboverlay;

import android.content.Context;
import android.media.MediaExtractor;
import android.media.MediaFormat;
import android.net.Uri;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Read-only MP4 / M4V / MOV embedded text subtitle extractor using Android's MediaExtractor.
 * Supports only text/3gpp-tt (tx3g / mov_text); never selects video/audio tracks, never logs
 * titles/filenames/paths, decodes QuickTime Macintosh language codes, and supports immediate cancel.
 */
final class Mp4Subtitles {
    static final String MIME_3GPP_TT = "text/3gpp-tt";
    static final int MAX_SAMPLE_BYTES = 64 * 1024;
    static final int MAX_TOTAL_TEXT_BYTES = 20 * 1024 * 1024;
    static final long MAX_IMPLICIT_DURATION_MS = 7_000L;

    private static final Set<String> KNOWN_LANGS = new HashSet<>(Arrays.asList(
            "zh", "en", "ja", "ko", "fr", "es", "de", "pt", "ru", "it",
            "th", "vi", "id", "ar", "hi", "tr", "pl", "nl", "cs", "uk",
            "bg", "bn", "bs", "ca", "da", "el", "et", "fa", "fi", "he",
            "hr", "hu", "kk", "lt", "lv", "mk", "ms", "nb", "ro", "sk",
            "sl", "sq", "sr", "sv", "ta"
    ));

    static final class Sample {
        final long timeMs;
        final String text;
        final boolean empty;

        Sample(long timeMs, String text, boolean empty) {
            this.timeMs = Math.max(0L, timeMs);
            this.text = text == null ? "" : text;
            this.empty = empty;
        }

        static Sample emptyAt(long timeMs) {
            return new Sample(timeMs, "", true);
        }

        static Sample textAt(long timeMs, String text) {
            return new Sample(timeMs, text, false);
        }
    }

    private Mp4Subtitles() {}

    static boolean isSupportedMime(String mime) {
        return mime != null && MIME_3GPP_TT.equalsIgnoreCase(mime.trim());
    }

    static String containerLabel(String videoFileName) {
        return "mov".equals(LocalVideo.fileExtension(videoFileName)) ? "MOV" : "MP4";
    }

    // =========================================================================
    // Language Code Normalization (ISO 639 + QuickTime Macintosh Codes)
    // =========================================================================

    /**
     * Decodes a 3-character QuickTime Macintosh language string (each char - 0x60 packed into 15 bits).
     * Returns the Macintosh language code (0..0x3FF) if valid, or -1 if not a Macintosh code.
     */
    static int decodeMacLanguageCode(String raw) {
        if (raw == null || raw.length() != 3) return -1;
        int c0 = raw.charAt(0) - 0x60;
        int c1 = raw.charAt(1) - 0x60;
        int c2 = raw.charAt(2) - 0x60;
        if (c0 < 0 || c0 > 31 || c1 < 0 || c1 > 31 || c2 < 0 || c2 > 31) return -1;
        int code = (c0 << 10) | (c1 << 5) | c2;
        return code < 0x400 ? code : -1;
    }

    /** True when raw is Macintosh language code 0 ("```"), which may mean English or unset. */
    static boolean isAmbiguousMacZero(String raw) {
        return decodeMacLanguageCode(raw) == 0;
    }

    /**
     * Normalizes an MP4/MOV language tag to a clean language code (never garbled text).
     * Returns "" for unset, "und", unknown Macintosh codes, or unrecognized/garbled codes.
     * Note: Macintosh code 0 ("```") returns "" here so caller runs SubtitleLang first and falls back to "en".
     */
    static String normalizeLanguage(String raw) {
        if (raw == null) return "";
        int mac = decodeMacLanguageCode(raw);
        if (mac >= 0) {
            return mapMacLanguageCode(mac);
        }
        String trimmed = raw.trim();
        if (SubtitleLang.needsDetection(trimmed)) return "";
        // Reject non-ASCII or garbled characters (allow space and å/Å for English names like "Norwegian Bokmål")
        for (int i = 0; i < trimmed.length(); i++) {
            char ch = trimmed.charAt(i);
            if (!((ch >= 'A' && ch <= 'Z') || (ch >= 'a' && ch <= 'z')
                    || ch == '-' || ch == '_' || ch == ' ' || ch == '\u00E5' || ch == '\u00C5')) {
                return "";
            }
        }
        String low = trimmed.toLowerCase(Locale.ROOT).replace('_', '-');
        if (low.equals("zh-tw") || low.equals("zh-hant") || low.equals("cht")) return "zh-TW";
        if (low.equals("zh-cn") || low.equals("zh-hans") || low.equals("chs")) return "zh-CN";
        String norm = Pick.lang(low);
        return KNOWN_LANGS.contains(norm) ? norm : "";
    }

    /**
     * Resolves final language using raw metadata plus optional content head sample.
     * Macintosh code 0 ("```") checks content first and falls back to "en" if inconclusive.
     */
    static String resolveLanguage(String raw, String sampleText) {
        boolean macZero = isAmbiguousMacZero(raw);
        String norm = normalizeLanguage(raw);
        if (!norm.isEmpty()) return norm;
        if (sampleText != null && !sampleText.isEmpty()) {
            String detected = SubtitleLang.detectFromRawSubtitle(sampleText);
            if (!detected.isEmpty()) return detected;
        }
        return macZero ? "en" : "";
    }

    private static String mapMacLanguageCode(int code) {
        switch (code) {
            case 0: return "";        // English or unset -> let caller detect content first, fallback "en"
            case 1: return "fr";
            case 2: return "de";
            case 3: return "it";
            case 4: return "nl";
            case 5: return "sv";
            case 6: return "es";
            case 7: return "da";
            case 8: return "pt";
            case 9: return "nb";
            case 10: return "he";
            case 11: return "ja";
            case 12: return "ar";
            case 13: return "fi";
            case 14: return "el";
            case 17: return "tr";
            case 18: return "hr";
            case 19: return "zh-TW";
            case 21: return "hi";
            case 22: return "th";
            case 23: return "ko";
            case 24: return "lt";
            case 25: return "pl";
            case 26: return "hu";
            case 27: return "et";
            case 28: return "lv";
            case 31: return "fa";
            case 32: return "ru";
            case 33: return "zh-CN";
            case 36: return "sq";
            case 37: return "ro";
            case 38: return "cs";
            case 39: return "sk";
            case 40: return "sl";
            case 42: return "sr";
            case 43: return "mk";
            case 44: return "bg";
            case 45: return "uk";
            case 48: return "kk";
            case 67: return "bn";
            case 74: return "ta";
            case 80: return "vi";
            case 81: return "id";
            case 83: return "ms";
            case 130: return "ca";
            default: return "";
        }
    }

    // =========================================================================
    // Pure Sample Decoding & SRT Formatting (Android-independent, unit-testable)
    // =========================================================================

    /**
     * Decodes a single tx3g / text/3gpp-tt sample payload:
     * 2-byte big-endian text length + UTF-8 (or BOM-indicated UTF-16) text + optional trailing style boxes.
     * Returns null when the sample is truncated/malformed and should be skipped.
     */
    static Sample decodeSample(long timeMs, byte[] data, int len) {
        if (data == null || len < 2 || len > data.length) return null;
        int textLen = ((data[0] & 0xFF) << 8) | (data[1] & 0xFF);
        if (textLen == 0) return Sample.emptyAt(timeMs);
        if (2 + textLen > len) return null;

        String raw;
        if (textLen >= 2 && (data[2] & 0xFF) == 0xFE && (data[3] & 0xFF) == 0xFF) {
            raw = new String(data, 4, textLen - 2, StandardCharsets.UTF_16BE);
        } else if (textLen >= 2 && (data[2] & 0xFF) == 0xFF && (data[3] & 0xFF) == 0xFE) {
            raw = new String(data, 4, textLen - 2, StandardCharsets.UTF_16LE);
        } else {
            int off = 2;
            int cnt = textLen;
            if (cnt >= 3 && (data[2] & 0xFF) == 0xEF && (data[3] & 0xFF) == 0xBB && (data[4] & 0xFF) == 0xBF) {
                off = 5;
                cnt -= 3;
            }
            raw = new String(data, off, cnt, StandardCharsets.UTF_8);
        }

        String cleaned = cleanCueText(raw);
        if (cleaned.isEmpty()) return Sample.emptyAt(timeMs);
        return Sample.textAt(timeMs, cleaned);
    }

    /** Removes blank lines inside cue text so Srt.parse will not split/terminate the cue early. */
    private static String cleanCueText(String raw) {
        if (raw == null || raw.isEmpty()) return "";
        String norm = raw.replace("\r\n", "\n").replace('\r', '\n');
        String[] lines = norm.split("\n", -1);
        StringBuilder sb = new StringBuilder();
        for (String line : lines) {
            String t = line.trim();
            if (t.isEmpty()) continue;
            if (sb.length() > 0) sb.append('\n');
            sb.append(t);
        }
        return sb.toString();
    }

    /**
     * Converts a sequence of decoded tx3g samples into SRT text.
     * - Empty sample (len == 0) explicitly ends the previous cue with no 7s cap.
     * - Missing empty sample (e.g. fragmented MP4): ends at next cue's start, capped at 7s.
     * - Last cue with no empty sample: ends at start + 7s.
     */
    static String samplesToSrt(List<Sample> samples) {
        if (samples == null || samples.isEmpty()) return "";
        StringBuilder srt = new StringBuilder();
        int idx = 1;
        Sample open = null;

        for (Sample s : samples) {
            if (s == null) continue;
            if (s.empty) {
                if (open != null) {
                    if (s.timeMs > open.timeMs) {
                        if (!appendCue(srt, idx++, open.timeMs, s.timeMs, open.text)) break;
                    }
                    open = null;
                }
            } else {
                if (open != null) {
                    long implicitEnd = open.timeMs + MAX_IMPLICIT_DURATION_MS;
                    long endMs = s.timeMs > open.timeMs ? Math.min(s.timeMs, implicitEnd) : implicitEnd;
                    if (!appendCue(srt, idx++, open.timeMs, endMs, open.text)) break;
                }
                open = s;
            }
        }
        if (open != null) {
            appendCue(srt, idx, open.timeMs, open.timeMs + MAX_IMPLICIT_DURATION_MS, open.text);
        }
        return srt.toString();
    }

    private static boolean appendCue(StringBuilder srt, int index, long startMs, long endMs, String text) {
        if (text == null || text.isEmpty() || endMs <= startMs) return true;
        if (srt.length() + text.length() + 48 > MAX_TOTAL_TEXT_BYTES) return false;
        srt.append(index).append('\n')
                .append(Srt.formatTime(startMs)).append(" --> ").append(Srt.formatTime(endMs)).append('\n')
                .append(text).append("\n\n");
        return true;
    }

    // =========================================================================
    // Android MediaExtractor Extraction (read-only, subtitle track only)
    // =========================================================================

    static String extractTrackToSrt(Context c, Uri contentUri, String filePath, int trackIndex, AtomicBoolean cancelled)
            throws IOException {
        return extractInternal(c, contentUri, filePath, trackIndex, Integer.MAX_VALUE, cancelled);
    }

    /** Reads only the first maxCues non-empty cues for fast language detection. */
    static String extractTrackHead(Context c, Uri contentUri, String filePath, int trackIndex, int maxCues, AtomicBoolean cancelled) {
        try {
            return extractInternal(c, contentUri, filePath, trackIndex, Math.max(1, maxCues), cancelled);
        } catch (Throwable ignored) {
            return "";
        }
    }

    private static String extractInternal(Context c, Uri contentUri, String filePath, int trackIndex,
            int maxNonEmptyCues, AtomicBoolean cancelled) throws IOException {
        if (trackIndex < 0) return "";
        if (cancelled != null && cancelled.get()) throw new MkvSubtitles.CancelledException();

        MediaExtractor ex = new MediaExtractor();
        try {
            if (contentUri != null && c != null) {
                ex.setDataSource(c, contentUri, null);
            } else if (filePath != null) {
                ex.setDataSource(filePath);
            } else {
                return "";
            }
            if (trackIndex >= ex.getTrackCount()) return "";
            MediaFormat fmt = ex.getTrackFormat(trackIndex);
            if (!isSupportedMime(fmt.getString(MediaFormat.KEY_MIME))) return "";

            // Select ONLY the requested subtitle track (never video or audio)
            ex.selectTrack(trackIndex);

            List<Sample> samples = new ArrayList<>();
            ByteBuffer buf = ByteBuffer.allocate(4096);
            int nonEmptyCount = 0;
            long totalTextBytes = 0L;

            while (true) {
                if (cancelled != null && cancelled.get()) {
                    throw new MkvSubtitles.CancelledException();
                }
                long timeUs = ex.getSampleTime();
                if (timeUs < 0) break;

                long sampleSize = ex.getSampleSize();
                if (sampleSize < 0 || sampleSize > MAX_SAMPLE_BYTES) {
                    if (!ex.advance()) break;
                    continue;
                }
                int need = (int) sampleSize;
                if (buf.capacity() < need) {
                    buf = ByteBuffer.allocate(Math.min(MAX_SAMPLE_BYTES, Math.max(need, buf.capacity() * 2)));
                }
                buf.clear();
                int read = ex.readSampleData(buf, 0);
                if (read >= 2) {
                    Sample s = decodeSample(timeUs / 1000L, buf.array(), read);
                    if (s != null) {
                        samples.add(s);
                        if (!s.empty) {
                            nonEmptyCount++;
                            totalTextBytes += s.text.length() * 2L;
                            if (nonEmptyCount >= maxNonEmptyCues || totalTextBytes >= MAX_TOTAL_TEXT_BYTES) {
                                break;
                            }
                        }
                    }
                }
                if (!ex.advance()) break;
            }
            if (cancelled != null && cancelled.get()) {
                throw new MkvSubtitles.CancelledException();
            }
            return samplesToSrt(samples);
        } catch (MkvSubtitles.CancelledException ce) {
            throw ce;
        } catch (Throwable ignored) {
            // Broken extractor or malformed MP4/MOV: treat as no subtitle, never crash
            return "";
        } finally {
            try { ex.release(); } catch (Throwable ignored) {}
        }
    }
}
