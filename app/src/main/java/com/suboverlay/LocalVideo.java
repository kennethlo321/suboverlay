package com.suboverlay;

import android.Manifest;
import android.content.ContentUris;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.media.MediaExtractor;
import android.media.MediaFormat;
import android.media.MediaMetadataRetriever;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.os.ParcelFileDescriptor;
import android.os.storage.StorageManager;
import android.os.storage.StorageVolume;
import android.provider.MediaStore;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.channels.SeekableByteChannel;
import java.nio.charset.StandardCharsets;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Step 2 prototype: read-only local video discovery (MediaStore + StorageManager/USB),
 * embedded subtitle track listing (MKV/WebM EBML + MP4 MediaExtractor), and sidecar listing.
 * Never modifies, renames, or deletes user files, and never logs titles, filenames, or paths.
 */
final class LocalVideo {
    static final String PREF_EMBEDDED = "local_sub_embedded";
    static final String PREF_SIDECAR = "local_sub_sidecar";

    static final long DURATION_TOLERANCE_MS = 3000L;
    static final long MAX_SIDECAR_BYTES = 20L * 1024L * 1024L;
    private static final int MAX_SCAN_DEPTH = 6;
    private static final int MAX_SCAN_FILES = 5000;
    private static final int MAX_EBML_ELEMENTS = 4096;
    private static final int MAX_TRACKS_BYTES = 2 * 1024 * 1024;

    private static final Set<String> VIDEO_EXTS = new HashSet<>(Arrays.asList(
            "mkv", "webm", "mp4", "m4v", "mov", "avi", "wmv", "flv", "ts", "m2ts", "mpg", "mpeg", "3gp"
    ));
    private static final Set<String> SUB_EXTS = new HashSet<>(Arrays.asList(
            "srt", "ass", "ssa", "vtt"
    ));
    private static final Set<String> SIDECAR_FLAGS = new HashSet<>(Arrays.asList(
            "forced", "sdh", "hi", "cc", "default", "full"
    ));

    private static final Object SCAN_LOCK = new Object();
    private static List<VideoCandidate> cachedDirectScan;

    private LocalVideo() {}

    // =========================================================================
    // Permissions (both optional, default OFF)
    // =========================================================================

    static boolean hasVideoPermission(Context c) {
        if (c == null) return false;
        String perm = Build.VERSION.SDK_INT >= 33
                ? Manifest.permission.READ_MEDIA_VIDEO
                : Manifest.permission.READ_EXTERNAL_STORAGE;
        return c.checkSelfPermission(perm) == PackageManager.PERMISSION_GRANTED;
    }

    /** True on Android 14+ when the user only granted partial video access ("Select photos and videos"). */
    static boolean hasPartialVideoPermission(Context c) {
        if (c == null || Build.VERSION.SDK_INT < 34 || hasVideoPermission(c)) return false;
        return c.checkSelfPermission("android.permission.READ_MEDIA_VISUAL_USER_SELECTED")
                == PackageManager.PERMISSION_GRANTED;
    }

    static boolean hasManageStoragePermission(Context c) {
        if (c == null) return false;
        if (Build.VERSION.SDK_INT >= 30) {
            return Environment.isExternalStorageManager();
        }
        return c.checkSelfPermission(Manifest.permission.READ_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED;
    }

    static boolean isEmbeddedEnabled(Context c, SharedPreferences prefs) {
        return prefs != null && prefs.getBoolean(PREF_EMBEDDED, false) && hasVideoPermission(c);
    }

    static boolean isSidecarEnabled(Context c, SharedPreferences prefs) {
        return prefs != null && prefs.getBoolean(PREF_SIDECAR, false) && hasManageStoragePermission(c);
    }

    static void invalidateScanCache() {
        synchronized (SCAN_LOCK) {
            cachedDirectScan = null;
        }
    }

    // =========================================================================
    // Data Models
    // =========================================================================

    enum Source { MEDIASTORE, DIRECT_SCAN }

    enum MissReason {
        NONE,
        NO_PERMISSION,
        NO_NAME_MATCH,
        DURATION_MISMATCH,
        AMBIGUOUS
    }

    static final class VideoCandidate {
        final long mediaStoreId;
        final String displayName;
        final String mediaTitle;
        final long durationMs;
        final long sizeBytes;
        final long dateModifiedSec;
        final String filePath;
        final Uri contentUri;
        final Source source;

        VideoCandidate(String displayName, String mediaTitle, long durationMs,
                       long sizeBytes, long dateModifiedSec, String filePath, Uri contentUri, Source source) {
            this(-1L, displayName, mediaTitle, durationMs, sizeBytes, dateModifiedSec, filePath, contentUri, source);
        }

        VideoCandidate(long mediaStoreId, String displayName, String mediaTitle, long durationMs,
                       long sizeBytes, long dateModifiedSec, String filePath, Uri contentUri, Source source) {
            this.mediaStoreId = mediaStoreId;
            this.displayName = displayName == null ? "" : displayName;
            this.mediaTitle = mediaTitle == null ? "" : mediaTitle;
            this.durationMs = Math.max(0L, durationMs);
            this.sizeBytes = Math.max(0L, sizeBytes);
            this.dateModifiedSec = Math.max(0L, dateModifiedSec);
            this.filePath = filePath;
            this.contentUri = contentUri;
            this.source = source;
        }
    }

    static final class CandidateMatch {
        final VideoCandidate match;
        final MissReason missReason;
        final long durationDiffMs; // -1 if either duration unknown

        private CandidateMatch(VideoCandidate match, MissReason missReason, long durationDiffMs) {
            this.match = match;
            this.missReason = missReason;
            this.durationDiffMs = durationDiffMs;
        }

        static CandidateMatch found(VideoCandidate match, long diffMs) {
            return new CandidateMatch(match, MissReason.NONE, diffMs);
        }

        static CandidateMatch miss(MissReason reason, long closestDiffMs) {
            return new CandidateMatch(null, reason, closestDiffMs);
        }
    }

    static final class TrackInfo {
        final int trackNumber;
        final String codecId;
        final String language;
        final String name;
        final boolean isDefault;
        final boolean isForced;

        TrackInfo(int trackNumber, String codecId, String language, String name, boolean isDefault, boolean isForced) {
            this.trackNumber = trackNumber;
            this.codecId = codecId == null ? "" : codecId;
            this.language = language == null ? "" : language;
            this.name = name == null ? "" : name;
            this.isDefault = isDefault;
            this.isForced = isForced;
        }
    }

    static final class SidecarInfo {
        final String fileName;
        final String extension;
        final String language;
        final boolean forced;
        final File file;

        SidecarInfo(String fileName, String extension, String language, boolean forced, File file) {
            this.fileName = fileName;
            this.extension = extension;
            this.language = language == null ? "" : language;
            this.forced = forced;
            this.file = file;
        }
    }

    static final class ProbeResult {
        final VideoCandidate matched;
        final MissReason missReason;
        final long durationDiffMs;
        final List<TrackInfo> embeddedTracks;
        final List<SidecarInfo> sidecars;

        ProbeResult(VideoCandidate matched, MissReason missReason, long durationDiffMs,
                    List<TrackInfo> embeddedTracks, List<SidecarInfo> sidecars) {
            this.matched = matched;
            this.missReason = missReason;
            this.durationDiffMs = durationDiffMs;
            this.embeddedTracks = embeddedTracks == null ? Collections.emptyList() : embeddedTracks;
            this.sidecars = sidecars == null ? Collections.emptyList() : sidecars;
        }
    }

    /** Stable privacy-safe itemId: "local_" + SHA-256 prefix of displayName, size, and mtime. */
    static String localItemId(String displayName, long sizeBytes, long dateModifiedSec) {
        String key = (displayName == null ? "" : displayName) + "|" + sizeBytes + "|" + dateModifiedSec;
        try {
            java.security.MessageDigest md = java.security.MessageDigest.getInstance("SHA-256");
            byte[] digest = md.digest(key.getBytes(StandardCharsets.UTF_8));
            StringBuilder hex = new StringBuilder("local_");
            for (int i = 0; i < 8; i++) {
                hex.append(String.format(Locale.ROOT, "%02x", digest[i] & 0xFF));
            }
            return hex.toString();
        } catch (Exception e) {
            return "local_" + Integer.toHexString(key.hashCode());
        }
    }

    /** Privacy-safe fingerprint for a sidecar file: SHA-256 prefix of fileName, size, and mtime. */
    static String sidecarFingerprint(String fileName, long sizeBytes, long lastModifiedMs) {
        String key = (fileName == null ? "" : fileName) + "|" + sizeBytes + "|" + lastModifiedMs;
        try {
            java.security.MessageDigest md = java.security.MessageDigest.getInstance("SHA-256");
            byte[] digest = md.digest(key.getBytes(StandardCharsets.UTF_8));
            StringBuilder hex = new StringBuilder();
            for (int i = 0; i < 6; i++) {
                hex.append(String.format(Locale.ROOT, "%02x", digest[i] & 0xFF));
            }
            return hex.toString();
        } catch (Exception e) {
            return Integer.toHexString(key.hashCode());
        }
    }

    /** Reads up to maxBytes from the start of a sidecar file for fast language detection. */
    static String readSidecarHead(File file, int maxBytes) {
        return readSidecarHead(file, maxBytes, null, null);
    }

    static String readSidecarHead(File file, int maxBytes, String filenameLang, String primarySubLang) {
        if (file == null || !file.isFile() || !file.canRead() || maxBytes <= 0) return "";
        long len = file.length();
        if (len <= 0 || len > MAX_SIDECAR_BYTES) return "";
        int toRead = (int) Math.min(len, maxBytes);
        byte[] buf = new byte[toRead];
        int total = 0;
        try (FileInputStream in = new FileInputStream(file)) {
            while (total < toRead) {
                int n = in.read(buf, total, toRead - total);
                if (n <= 0) break;
                total += n;
            }
        } catch (IOException ignored) {
            return "";
        }
        return decodeTextBytes(buf, total, filenameLang, primarySubLang);
    }

    /**
     * Resolves the encoding hint for local sidecar subtitle files:
     * 1) Explicit language tag from the filename takes priority.
     * 2) Otherwise fall back to the user's primary subtitle language for non-Chinese, non-windows-1252
     *    legacy encodings ONLY after verifying the decoded text actually looks like that language.
     */
    static String resolveEncodingLangHint(String filenameLang, String primarySubLang) {
        if (filenameLang != null) {
            String f = filenameLang.trim().toLowerCase(Locale.ROOT).replace('_', '-');
            if (!f.isEmpty() && !"und".equals(f)) return f;
        }
        return resolvePrimaryFallbackLang(primarySubLang);
    }

    private static String resolvePrimaryFallbackLang(String primarySubLang) {
        if (primarySubLang == null) return null;
        String p = primarySubLang.trim().toLowerCase(Locale.ROOT).replace('_', '-');
        if (p.isEmpty() || "src".equals(p) || "und".equals(p)) return null;
        if (p.startsWith("zh") || "chi".equals(p) || "zho".equals(p)
                || "cht".equals(p) || "chs".equals(p) || "zht".equals(p) || "zhs".equals(p)) {
            return null;
        }
        String[] charsets = SubtitleEncoding.charsetsForLang(p);
        if (charsets.length > 0 && "windows-1252".equals(charsets[0])) return null;
        return p;
    }

    static String decodeTextBytes(byte[] bytes, int len) {
        return decodeTextBytes(bytes, len, null, null);
    }

    static String decodeTextBytes(byte[] bytes, int len, String filenameLang, String primarySubLang) {
        if (bytes == null || len <= 0) return "";
        int n = Math.min(len, bytes.length);

        // 1. Filename has explicit language tag -> keep direct behavior
        if (filenameLang != null) {
            String f = filenameLang.trim().toLowerCase(Locale.ROOT).replace('_', '-');
            if (!f.isEmpty() && !"und".equals(f)) {
                return SubtitleEncoding.decode(bytes, n, f);
            }
        }

        // 2. BOM or strict UTF-8 -> never affected by primary subtitle language
        if ((n >= 3 && (bytes[0] & 0xFF) == 0xEF && (bytes[1] & 0xFF) == 0xBB && (bytes[2] & 0xFF) == 0xBF)
                || (n >= 2 && (bytes[0] & 0xFF) == 0xFF && (bytes[1] & 0xFF) == 0xFE)
                || (n >= 2 && (bytes[0] & 0xFF) == 0xFE && (bytes[1] & 0xFF) == 0xFF)) {
            return SubtitleEncoding.decode(bytes, n, null);
        }
        String utf8 = SubtitleEncoding.tryStrict(bytes, n, StandardCharsets.UTF_8);
        if (utf8 != null) return utf8;

        // 3. No filename tag: speculatively try primary subtitle language legacy charset ONLY if result looks like that language
        String fallbackLang = resolvePrimaryFallbackLang(primarySubLang);
        if (fallbackLang != null) {
            String[] candidates = SubtitleEncoding.charsetsForLang(fallbackLang);
            for (String csName : candidates) {
                String decoded = SubtitleEncoding.tryStrictByName(bytes, n, csName);
                if (decoded != null && looksLikeLanguage(decoded, fallbackLang)) {
                    return decoded;
                }
            }
        }

        // 4. Default auto-detection (Big5 vs GB18030 -> windows-1252)
        return SubtitleEncoding.decode(bytes, n, null);
    }

    /** Checks whether a speculatively decoded non-UTF-8 string plausibly belongs to the target language. */
    static boolean looksLikeLanguage(String text, String lang) {
        if (text == null || text.isEmpty() || lang == null) return false;
        String norm = lang.trim().toLowerCase(Locale.ROOT).replace('_', '-');
        if (norm.isEmpty()) return false;
        int limit = Math.min(text.length(), 4000);
        if (norm.startsWith("ja") || "jpn".equals(norm)) {
            return looksLikeJapanese(text, limit);
        }
        if (norm.startsWith("ko") || "kor".equals(norm)) {
            return looksLikeKorean(text, limit);
        }
        if (norm.startsWith("ru") || "rus".equals(norm) || norm.startsWith("uk") || "ukr".equals(norm)) {
            return looksLikeCyrillic(text, limit);
        }
        if (norm.startsWith("pl") || "pol".equals(norm)) {
            return looksLikePolish(text, limit);
        }
        if (norm.startsWith("cs") || "ces".equals(norm) || "cze".equals(norm)) {
            return looksLikeCzech(text, limit);
        }
        if (norm.startsWith("tr") || "tur".equals(norm)) {
            return looksLikeTurkish(text, limit);
        }
        if (norm.startsWith("th") || "tha".equals(norm)) {
            return looksLikeThai(text, limit);
        }
        if (norm.startsWith("ar") || "ara".equals(norm)) {
            return looksLikeArabic(text, limit);
        }
        if (norm.startsWith("vi") || "vie".equals(norm)) {
            return looksLikeVietnamese(text, limit);
        }
        return false;
    }

    private static boolean looksLikeJapanese(String text, int limit) {
        int kana = 0, kanji = 0, halfwidthKana = 0, otherNonAscii = 0, bad = 0;
        for (int i = 0; i < limit; i++) {
            char c = text.charAt(i);
            if (c == '\r' || c == '\n' || c == '\t' || (c >= 0x20 && c <= 0x7E)) continue;
            if ((c >= 0x3041 && c <= 0x3096) || (c >= 0x309D && c <= 0x309E)
                    || (c >= 0x30A1 && c <= 0x30FA) || (c >= 0x30FC && c <= 0x30FE)) {
                kana++;
            } else if (c >= 0x4E00 && c <= 0x9FFF) {
                kanji++;
            } else if (c >= 0xFF61 && c <= 0xFF9F) {
                halfwidthKana++;
            } else if ((c >= 0x3000 && c <= 0x303F) || (c >= 0xFF00 && c <= 0xFF60) || (c >= 0xFFA0 && c <= 0xFFEF)) {
                // Fullwidth CJK punctuation
            } else if (c < 0x20 || c == 0xFFFD || (c >= 0xE000 && c <= 0xF8FF)) {
                bad++;
            } else {
                otherNonAscii++;
            }
        }
        int total = kana + kanji + halfwidthKana + otherNonAscii + bad;
        return kana >= 2 && bad == 0 && halfwidthKana * 2 <= kana && kana * 100 >= total * 20;
    }

    private static final String COMMON_KO_SYLLABLES =
            "이가은는을를에의로다요하그나너우것수있없안아어지고면서야네해되보알말사자기리시인한정대제마세들우리저때일한전후중";

    private static boolean looksLikeKorean(String text, int limit) {
        int hangul = 0, ksCommon = 0, freqHits = 0, otherNonAscii = 0, bad = 0;
        java.nio.charset.CharsetEncoder eucKr = null;
        try {
            if (java.nio.charset.Charset.isSupported("EUC-KR")) {
                eucKr = java.nio.charset.Charset.forName("EUC-KR").newEncoder();
            }
        } catch (Exception ignored) {}
        for (int i = 0; i < limit; i++) {
            char c = text.charAt(i);
            if (c == '\r' || c == '\n' || c == '\t' || (c >= 0x20 && c <= 0x7E)) continue;
            if (c >= 0xAC00 && c <= 0xD7A3) {
                hangul++;
                if (eucKr == null || eucKr.canEncode(c)) ksCommon++;
                if (COMMON_KO_SYLLABLES.indexOf(c) >= 0) freqHits++;
            } else if ((c >= 0x3000 && c <= 0x303F) || (c >= 0xFF00 && c <= 0xFFEF)) {
                // CJK punctuation
            } else if (c < 0x20 || c == 0xFFFD || (c >= 0xE000 && c <= 0xF8FF)) {
                bad++;
            } else {
                otherNonAscii++;
            }
        }
        int total = hangul + otherNonAscii + bad;
        if (hangul < 2 || bad > 0) return false;
        if (ksCommon * 100 < hangul * 75) return false;
        if (hangul * 100 < total * 70) return false;
        return hangul < 4 || freqHits >= 1;
    }

    private static boolean isStandardCyrillic(char c) {
        return (c >= 0x0410 && c <= 0x044F)
                || c == 0x0401 || c == 0x0451
                || c == 0x0404 || c == 0x0454
                || c == 0x0406 || c == 0x0456
                || c == 0x0407 || c == 0x0457
                || c == 0x0490 || c == 0x0491;
    }

    private static boolean isCyrillicUpper(char c) {
        return (c >= 0x0410 && c <= 0x042F) || c == 0x0401 || c == 0x0404 || c == 0x0406 || c == 0x0407 || c == 0x0490;
    }

    private static boolean isCyrillicVowel(char c) {
        return "АЕЁИОУЫЭЮЯЄІЇаеёиоуыэюяєії".indexOf(c) >= 0;
    }

    private static boolean looksLikeCyrillic(String text, int limit) {
        int cyr = 0, vowels = 0, otherNonAscii = 0, bad = 0;
        int cyrWords = 0, mixedWords = 0, weirdCaseWords = 0;
        boolean inWord = false, wordHasLat = false, wordHasCyr = false;
        boolean wordHasLower = false, wordHasUpperAfterFirst = false, wordWeirdCase = false;
        int wordLen = 0;

        for (int i = 0; i <= limit; i++) {
            char c = i < limit ? text.charAt(i) : ' ';
            boolean isLat = (c >= 'A' && c <= 'Z') || (c >= 'a' && c <= 'z');
            boolean isCyr = isStandardCyrillic(c);
            if (isLat || isCyr) {
                if (!inWord) {
                    inWord = true;
                    wordHasLat = false;
                    wordHasCyr = false;
                    wordHasLower = false;
                    wordHasUpperAfterFirst = false;
                    wordWeirdCase = false;
                    wordLen = 0;
                }
                if (isLat) wordHasLat = true;
                if (isCyr) {
                    wordHasCyr = true;
                    cyr++;
                    if (isCyrillicVowel(c)) vowels++;
                    boolean upper = isCyrillicUpper(c);
                    if (upper) {
                        if (wordLen > 0) wordHasUpperAfterFirst = true;
                        if (wordHasLower) wordWeirdCase = true;
                    } else {
                        wordHasLower = true;
                        if (wordHasUpperAfterFirst) wordWeirdCase = true;
                    }
                }
                wordLen++;
            } else {
                if (inWord) {
                    if (wordHasCyr && wordHasLat) mixedWords++;
                    else if (wordHasCyr) {
                        cyrWords++;
                        if (wordWeirdCase) weirdCaseWords++;
                    }
                    inWord = false;
                }
                if (i < limit) {
                    if (c == '\r' || c == '\n' || c == '\t' || (c >= 0x20 && c <= 0x7E)
                            || c == '«' || c == '»' || c == '—' || c == '–' || c == '…' || c == '№') {
                        // Neutral ASCII & common Cyrillic punctuation
                    } else if (c < 0x20 || c == 0xFFFD || (c >= 0xE000 && c <= 0xF8FF)) {
                        bad++;
                    } else {
                        otherNonAscii++;
                    }
                }
            }
        }
        int total = cyr + otherNonAscii + bad;
        return cyr >= 3 && bad == 0 && mixedWords == 0 && cyrWords >= 1
                && weirdCaseWords * 4 <= cyrWords
                && cyr * 100 >= total * 80
                && vowels * 100 >= cyr * 18 && vowels * 100 <= cyr * 75;
    }

    private static boolean looksLikeThai(String text, int limit) {
        int consonants = 0, vowels = 0, marks = 0, otherNonAscii = 0, bad = 0;
        int mixedWords = 0, invalidCombine = 0;
        boolean prevWasThaiConsonantOrMark = false;
        boolean inWord = false, wordHasLat = false, wordHasThai = false;

        for (int i = 0; i <= limit; i++) {
            char c = i < limit ? text.charAt(i) : ' ';
            boolean isLat = (c >= 'A' && c <= 'Z') || (c >= 'a' && c <= 'z');
            boolean isConsonant = c >= 0x0E01 && c <= 0x0E2E;
            boolean isLeadingOrNormalVowel = c == 0x0E2F || c == 0x0E30 || c == 0x0E32 || c == 0x0E33
                    || (c >= 0x0E40 && c <= 0x0E46);
            boolean isCombineMark = c == 0x0E31 || (c >= 0x0E34 && c <= 0x0E3A) || (c >= 0x0E47 && c <= 0x0E4E);
            boolean isThai = isConsonant || isLeadingOrNormalVowel || isCombineMark;

            if (isLat || isThai) {
                if (!inWord) {
                    inWord = true;
                    wordHasLat = false;
                    wordHasThai = false;
                }
                if (isLat) wordHasLat = true;
                if (isThai) wordHasThai = true;
            } else {
                if (inWord) {
                    if (wordHasThai && wordHasLat) mixedWords++;
                    inWord = false;
                }
            }

            if (i < limit) {
                if (isConsonant) {
                    consonants++;
                    prevWasThaiConsonantOrMark = true;
                } else if (isCombineMark) {
                    marks++;
                    if (!prevWasThaiConsonantOrMark) invalidCombine++;
                } else if (isLeadingOrNormalVowel) {
                    vowels++;
                    prevWasThaiConsonantOrMark = false;
                } else {
                    prevWasThaiConsonantOrMark = false;
                    if (c == '\r' || c == '\n' || c == '\t' || (c >= 0x20 && c <= 0x7E)) {
                        // Neutral ASCII
                    } else if (c < 0x20 || c == 0xFFFD || (c >= 0xE000 && c <= 0xF8FF)) {
                        bad++;
                    } else {
                        otherNonAscii++;
                    }
                }
            }
        }
        int thaiTotal = consonants + vowels + marks;
        int total = thaiTotal + otherNonAscii + bad;
        return consonants >= 2 && (consonants + vowels) >= 3 && bad == 0
                && mixedWords == 0 && invalidCombine == 0
                && thaiTotal * 100 >= total * 80
                && consonants * 100 >= thaiTotal * 40;
    }

    private static final String COMMON_AR_LETTERS = "اليمونرتبهعدسكحفق";

    private static boolean isCoreArabicLetter(char c) {
        return (c >= 0x0621 && c <= 0x063A) || (c >= 0x0641 && c <= 0x064A);
    }

    private static boolean isArabicHaraka(char c) {
        return c >= 0x064B && c <= 0x0652;
    }

    private static boolean looksLikeArabic(String text, int limit) {
        int coreArabic = 0, commonArabic = 0, haraka = 0, otherNonAscii = 0, bad = 0;
        int arabicWords = 0, mixedWords = 0, invalidHaraka = 0, midWordEndOnly = 0;
        boolean inWord = false, wordHasLat = false, wordHasArabic = false;
        boolean prevWasCoreArabic = false, prevWasShadda = false, prevWasEndOnly = false;

        for (int i = 0; i <= limit; i++) {
            char c = i < limit ? text.charAt(i) : ' ';
            boolean isLat = (c >= 'A' && c <= 'Z') || (c >= 'a' && c <= 'z');
            boolean isCore = isCoreArabicLetter(c);
            boolean isHaraka = isArabicHaraka(c);

            if (isLat || isCore || isHaraka) {
                if (!inWord) {
                    inWord = true;
                    wordHasLat = false;
                    wordHasArabic = false;
                    prevWasCoreArabic = false;
                    prevWasShadda = false;
                    prevWasEndOnly = false;
                }
                if (isLat) {
                    wordHasLat = true;
                    prevWasCoreArabic = false;
                    prevWasShadda = false;
                    prevWasEndOnly = false;
                } else if (isCore) {
                    if (prevWasEndOnly) midWordEndOnly++;
                    wordHasArabic = true;
                    coreArabic++;
                    if (COMMON_AR_LETTERS.indexOf(c) >= 0) commonArabic++;
                    prevWasCoreArabic = true;
                    prevWasShadda = false;
                    prevWasEndOnly = (c == 0x0629 || c == 0x0649);
                } else {
                    wordHasArabic = true;
                    haraka++;
                    if (!prevWasCoreArabic && !(prevWasShadda && c != 0x0651)) {
                        invalidHaraka++;
                    }
                    prevWasShadda = (c == 0x0651);
                    prevWasCoreArabic = false;
                }
            } else {
                if (inWord) {
                    if (wordHasArabic && wordHasLat) mixedWords++;
                    else if (wordHasArabic) arabicWords++;
                    inWord = false;
                }
                prevWasCoreArabic = false;
                prevWasShadda = false;
                prevWasEndOnly = false;
                if (i < limit) {
                    if (c == '\r' || c == '\n' || c == '\t' || (c >= 0x20 && c <= 0x7E)
                            || c == 0x060C || c == 0x061F || (c >= 0x0660 && c <= 0x0669)
                            || c == '«' || c == '»' || c == '—' || c == '–' || c == '…' || c == '\u00A0') {
                        // Neutral ASCII, Arabic comma/question mark, Arabic-Indic digits, common punctuation
                    } else if (c < 0x20 || c == 0xFFFD || (c >= 0xE000 && c <= 0xF8FF)) {
                        bad++;
                    } else {
                        otherNonAscii++;
                    }
                }
            }
        }
        int total = coreArabic + otherNonAscii + bad;
        return coreArabic >= 3 && bad == 0 && mixedWords == 0 && invalidHaraka == 0
                && arabicWords >= 1 && midWordEndOnly * 10 <= arabicWords
                && haraka * 2 <= coreArabic
                && coreArabic * 100 >= total * 85
                && commonArabic * 100 >= coreArabic * 45;
    }

    private static final int LATIN_LANG_PL = 1;
    private static final int LATIN_LANG_CS = 2;
    private static final int LATIN_LANG_TR = 3;
    private static final int LATIN_LANG_VI = 4;

    private static final String PL_DIACRITICS = "ąćęłńóśźżĄĆĘŁŃÓŚŹŻ";
    private static final String CS_DIACRITICS = "áčďéěíňóřšťúůýžÁČĎÉĚÍŇÓŘŠŤÚŮÝŽ";
    private static final String TR_DIACRITICS = "çğıİöşüÇĞÖŞÜâîûÂÎÛ";
    private static final String VI_BASE_VOWELS = "aAâÂăĂeEêÊiIoOôÔơƠuUưƯyY";
    private static final String VI_LATIN1_DIACRITICS =
            "ÀÁÂÃÈÉÊÌÍÒÓÔÕÙÚÝàáâãèéêìíòóôõùúýĂăĐđĨĩŨũƠơƯư";

    private static final Set<String> POLISH_COMMON_WORDS = new HashSet<>(Arrays.asList(
            "dziękuję", "dzięki", "proszę", "przepraszam", "cześć", "witam", "dobranoc",
            "świetnie", "dobrze", "bardzo", "oczywiście", "naprawdę", "prawda", "zgoda",
            "wybacz", "spokojnie", "gotowy", "gotowa", "nie", "tak", "ale", "czy", "już",
            "jeszcze", "tylko", "więc", "żeby", "że", "albo", "chyba", "właśnie", "zawsze",
            "nigdy", "teraz", "tutaj", "tam", "stąd", "potem", "zaraz", "później", "wcześniej",
            "dzisiaj", "dziś", "jutro", "wczoraj", "trochę", "dużo", "mało", "lepiej", "gorzej",
            "szybko", "powoli", "wtedy", "dlatego", "ponieważ", "jednak", "raczej", "pewnie",
            "może", "również", "także", "nawet", "prawie", "zupełnie", "całkiem", "bardziej",
            "najbardziej", "wszędzie", "nigdzie", "kiedyś", "często", "rzadko", "nagle",
            "wreszcie", "końcu", "znowu", "znów", "ciągle", "wciąż", "razem", "daleko",
            "blisko", "późno", "wcześnie", "źle", "dosyć", "dość", "się", "tego", "temu",
            "tym", "tej", "tę", "tych", "taki", "taka", "takie", "mnie", "mną", "tobie",
            "ciebie", "cię", "tobą", "jego", "jemu", "nim", "niej", "ją", "jej", "ich",
            "nam", "nami", "wam", "wami", "sobie", "sobą", "mój", "moja", "moje", "twój",
            "twoja", "twoje", "nasz", "nasza", "nasze", "wasz", "wasza", "wasze", "swój",
            "swoją", "swoje", "kto", "kogo", "komu", "czego", "czemu", "czym", "coś", "nic",
            "ktoś", "nikt", "wszystko", "wszyscy", "każdy", "każda", "każde", "który",
            "która", "które", "którzy", "inny", "inna", "inne", "jaki", "jaka", "jakie",
            "jakiś", "jakaś", "jakieś", "gdzie", "kiedy", "dlaczego", "skąd", "dokąd", "jak",
            "dla", "bez", "przez", "przed", "przy", "nad", "między", "obok", "podczas",
            "według", "około", "jest", "jestem", "jesteś", "jesteśmy", "jesteście", "są",
            "być", "był", "była", "było", "byli", "były", "byłem", "byłam", "byłeś", "byłaś",
            "będę", "będziesz", "będzie", "będziemy", "będziecie", "będą", "mam", "masz",
            "mamy", "macie", "mają", "miał", "miała", "miało", "mieli", "miałem", "miałam",
            "mieć", "wiem", "wiesz", "wiemy", "wiecie", "wiedzą", "wiedziałem", "wiedziałam",
            "wiedział", "wiedziała", "wiedzieć", "mogę", "możesz", "możemy", "możecie",
            "mogą", "mógł", "mogła", "mogli", "móc", "można", "muszę", "musisz", "musi",
            "musimy", "musicie", "muszą", "musiał", "musiała", "musiałem", "musieć", "chcę",
            "chcesz", "chce", "chcemy", "chcecie", "chcą", "chciał", "chciała", "chciałem",
            "chciałam", "chcieć", "trzeba", "warto", "robić", "robię", "robisz", "robi",
            "robimy", "zrobić", "zrobię", "zrobisz", "zrobi", "zrobimy", "zrobił", "zrobiła",
            "zrobiłem", "mówić", "mówię", "mówisz", "mówi", "mówimy", "mówił", "mówiła",
            "powiedzieć", "powiem", "powiesz", "powie", "powiedz", "powiedział", "powiedziała",
            "powiedziałem", "widzieć", "widzę", "widzisz", "widzi", "widzimy", "widział",
            "widziała", "widziałem", "zobacz", "zobaczyć", "zobaczymy", "słyszeć", "słyszę",
            "słyszysz", "słyszy", "posłuchaj", "słuchaj", "rozumiem", "rozumiesz", "rozumie",
            "myślę", "myślisz", "myśli", "myślałem", "myślałam", "idę", "idziesz", "idzie",
            "idziemy", "iść", "poszedł", "poszła", "chodź", "chodźmy", "przyjdę", "przyjdzie",
            "przyszedł", "przyszła", "wrócę", "wróci", "wrócił", "wróciła", "wróciłem",
            "wrócić", "daj", "dać", "dam", "dasz", "weź", "wziąć", "zostaw", "zostać",
            "zostań", "poczekaj", "czekaj", "czekam", "pomóż", "pomogę", "pomóc", "kocham",
            "kochasz", "kocha", "lubię", "lubisz", "boję", "bój", "stało", "dzieje", "wygląda",
            "wydaje", "znaczy", "chodzi", "chodziło", "usiądź", "powtórzyć", "porozmawiać",
            "spójrz", "uważaj", "przestań", "spróbuj", "znajdę", "znaleźć", "znasz", "znam",
            "zna", "pamiętam", "pamiętasz", "zapomniałem", "przyjdziesz", "spotkamy", "dzień",
            "dobry", "noc", "rano", "wieczór", "czas", "czasu", "chwila", "chwilę", "domu",
            "ludzie", "ludzi", "człowiek", "życie", "życia", "świat", "świata", "serce",
            "oczy", "ręce", "głowa", "pani", "dziecko", "dzieci", "matka", "ojciec", "brat",
            "siostra", "przyjaciel", "kochanie", "porządku", "sprawa", "sprawy", "rzecz",
            "rzeczy", "miejsce", "droga", "pieniądze", "praca", "pracy", "pomoc", "pomocy",
            "koniec", "początek", "ciężki", "zmęczony", "zmęczona", "szczęśliwy", "pewny",
            "pewna", "ważne", "możliwe", "niemożliwe", "pięknie", "piękny", "piękna", "miło",
            "przykro", "szkoda", "racja", "rację"
    ));

    private static final Set<String> CZECH_COMMON_WORDS = new HashSet<>(Arrays.asList(
            "děkuji", "děkuju", "díky", "prosím", "promiň", "promiňte", "ahoj", "čau",
            "dobrý", "dobrá", "dobré", "dobře", "skvělé", "skvělý", "výborně", "jasně",
            "samozřejmě", "opravdu", "vážně", "pravda", "fajn", "klid", "vydrž", "počkej",
            "počkejte", "nashledanou", "dobrou", "ani", "nebo", "ale", "protože", "když",
            "pokud", "jestli", "aby", "abych", "abys", "abychom", "že", "tak", "taky",
            "také", "už", "ještě", "jen", "jenom", "pouze", "tady", "tam", "sem", "teď",
            "nyní", "pak", "potom", "hned", "brzy", "pozdě", "včas", "dnes", "dneska",
            "zítra", "včera", "příště", "vždy", "vždycky", "nikdy", "často", "občas",
            "zase", "znovu", "stále", "pořád", "moc", "hodně", "málo", "trochu", "velmi",
            "docela", "úplně", "skoro", "téměř", "asi", "možná", "určitě", "přece",
            "vlastně", "prostě", "prý", "dokonce", "jinak", "navíc", "přitom", "proto",
            "tedy", "však", "avšak", "anebo", "rychle", "pomalu", "lépe", "líp", "hůř",
            "pryč", "domů", "ven", "dovnitř", "nahoru", "dolů", "spolu", "dohromady",
            "kolem", "blízko", "daleko", "jsem", "jsi", "jsme", "jste", "jsou", "já",
            "mně", "mě", "mnou", "tebe", "tobě", "tě", "tebou", "jeho", "jemu", "ním",
            "ní", "jí", "jej", "nás", "nám", "námi", "vás", "vám", "vámi", "jich",
            "jimi", "sobě", "sebe", "sebou", "můj", "moje", "má", "tvůj", "tvoje", "tvá",
            "náš", "naše", "váš", "vaše", "svůj", "svoje", "svou", "tento", "tato", "toto",
            "toho", "tomu", "tím", "té", "tyto", "těch", "těm", "těmi", "takový",
            "taková", "takové", "kdo", "koho", "komu", "čeho", "čemu", "čím", "něco",
            "někdo", "nic", "nikdo", "všechno", "všichni", "všechny", "každý", "každá",
            "každé", "který", "která", "které", "kteří", "jiný", "jiná", "jiné", "jaký",
            "jaká", "jaké", "nějaký", "nějaká", "nějaké", "sám", "sama", "sami", "kde",
            "kdy", "proč", "kam", "odkud", "kolik", "jak", "bez", "přes", "před", "při",
            "nad", "mezi", "vedle", "podle", "během", "kvůli", "proti", "místo", "kromě",
            "být", "byl", "byla", "bylo", "byli", "byly", "budu", "budeš", "bude", "budeme",
            "budete", "budou", "není", "nebyl", "nebyla", "nebylo", "nebyli", "nebude",
            "nebýt", "bych", "bys", "bychom", "byste", "mám", "máš", "máme", "máte", "mají",
            "měl", "měla", "mělo", "měli", "mít", "nemám", "nemáš", "nemá", "nemáme",
            "neměl", "neměla", "vím", "víš", "ví", "víme", "víte", "vědí", "věděl", "věděla",
            "vědět", "nevím", "nevíš", "neví", "nevěděl", "můžu", "mohu", "můžeš", "může",
            "můžeme", "můžete", "můžou", "mohou", "mohl", "mohla", "mohli", "nemůžu",
            "nemůžeš", "nemůže", "nemohl", "musím", "musíš", "musí", "musíme", "musíte",
            "musel", "musela", "museli", "muset", "nemusíš", "chci", "chceš", "chce",
            "chceme", "chcete", "chtějí", "chtěl", "chtěla", "chtěli", "chtít", "nechci",
            "nechceš", "nechce", "dělat", "dělám", "děláš", "dělá", "děláme", "dělal",
            "dělala", "udělat", "udělám", "uděláš", "udělá", "udělal", "udělala", "říct",
            "říkat", "říkám", "říkáš", "říká", "říkal", "říkala", "řekl", "řekla", "řekni",
            "řeknu", "vidět", "vidím", "vidíš", "vidí", "vidíme", "viděl", "viděla",
            "podívej", "podívejte", "koukej", "slyšet", "slyším", "slyšíš", "slyší",
            "poslouchej", "rozumím", "rozumíš", "nerozumím", "myslím", "myslíš", "myslí",
            "myslel", "myslela", "jdu", "jdeš", "jde", "jdeme", "jdete", "jdou", "jít",
            "šel", "šla", "šli", "pojď", "pojďme", "přijdu", "přijdeš", "přijde", "přijdeme",
            "přišel", "přišla", "vrátím", "vrátí", "vrátil", "vrátila", "dát", "dám", "dáš",
            "dej", "dejte", "vzít", "vezmu", "vezmi", "nechat", "nech", "nechte", "zůstaň",
            "zůstat", "čekej", "čekám", "pomoct", "pomůžu", "pomoz", "miluju", "miluji",
            "stalo", "děje", "vypadá", "zdá", "znamená", "uvidíme", "uvěřit", "promluvit",
            "zopakovat", "posaď", "přestaň", "zkus", "najdu", "najít", "znám", "znáš", "zná",
            "pamatuji", "pamatuju", "zapomněl", "ráno", "večer", "noc", "čas", "času",
            "chvíli", "chvíle", "doma", "lidé", "lidi", "lidí", "člověk", "život", "života",
            "svět", "světa", "srdce", "oči", "ruce", "hlava", "paní", "dítě", "děti", "máma",
            "táta", "bratr", "sestra", "přítel", "kamarád", "lásko", "pořádku", "věc",
            "věci", "místo", "cesta", "peníze", "práce", "práci", "pomoc", "konec", "začátek",
            "těžký", "těžké", "unavený", "unavená", "šťastný", "jistý", "jistá", "důležité",
            "možné", "nemožné", "krásně", "krásný", "krásná", "líto", "škoda", "pravdu",
            "včerejšek"
    ));

    private static final Set<String> TURKISH_COMMON_WORDS = new HashSet<>(Arrays.asList(
            "ve", "bu", "şu", "bir", "ama", "çok", "daha", "gibi", "için", "kadar", "sonra",
            "önce", "şimdi", "burada", "orada", "nerede", "neden", "niye", "nasıl", "kim",
            "kime", "kimi", "bana", "sana", "ona", "bize", "size", "onlara", "ben", "sen",
            "biz", "siz", "onlar", "benim", "senin", "onun", "bizim", "sizin", "onların",
            "beni", "seni", "onu", "bizi", "sizi", "onları", "bunu", "buna", "bunda",
            "bundan", "bunlar", "şunu", "hiç", "hep", "hepsi", "bazı", "diğer", "başka",
            "bütün", "tüm", "kendi", "kendim", "kendini", "evet", "hayır", "yok", "var",
            "değil", "olur", "olmaz", "oldu", "olacak", "olsun", "olabilir", "etme",
            "ediyorum", "ettim", "tamam", "peki", "tabii", "tabi", "lütfen", "teşekkür",
            "teşekkürler", "sağ", "merhaba", "selam", "günaydın", "hoşça", "hoş", "geldin",
            "geldiniz", "görüşürüz", "görüşmek", "üzgünüm", "özür", "dilerim", "kusura",
            "bakma", "affedersin", "iyi", "iyiyim", "iyisin", "kötü", "güzel", "harika",
            "mükemmel", "doğru", "yanlış", "haklısın", "haklı", "zor", "kolay", "büyük",
            "küçük", "yeni", "eski", "genç", "yaşlı", "uzun", "kısa", "hızlı", "yavaş",
            "erken", "geç", "yakın", "uzak", "sıcak", "soğuk", "açık", "kapalı", "dolu",
            "boş", "hazır", "lazım", "gerek", "gerekir", "şey", "şeyler", "biraz", "fazla",
            "sadece", "yalnız", "hemen", "artık", "hala", "hâlâ", "henüz", "zaten", "belki",
            "kesinlikle", "gerçekten", "aslında", "galiba", "sanırım", "bence", "çünkü",
            "eğer", "fakat", "ancak", "lakin", "yine", "tekrar", "birlikte", "beraber",
            "karşı", "dışarı", "içeri", "yukarı", "aşağı", "bugün", "yarın", "dün", "sabah",
            "akşam", "gece", "geceler", "gün", "günler", "hafta", "yıl", "saat", "dakika",
            "zaman", "vakit", "kere", "defa", "sefer", "insan", "insanlar", "kişi", "adam",
            "kadın", "çocuk", "anne", "baba", "kardeş", "arkadaş", "aşkım", "canım", "hayat",
            "dünya", "kalp", "göz", "ev", "eve", "evde", "iş", "işe", "işte", "yardım",
            "sorun", "haber", "söz", "yer", "yol", "kapı", "yemek", "bilmiyorum", "biliyorum",
            "biliyor", "biliyorsun", "bilmem", "anlıyorum", "anlamıyorum", "anladım",
            "anladın", "istiyorum", "istemiyorum", "istiyorsun", "istedim", "geliyorum",
            "geliyor", "geldim", "geldi", "gel", "gelin", "geleceğim", "gidiyorum",
            "gidiyorsun", "gidiyor", "gittim", "gitti", "git", "gidelim", "gideceğim",
            "gideceğiz", "yapıyorum", "yapıyorsun", "yapıyor", "yaptım", "yaptın", "yaptı",
            "yapacağım", "yapamam", "yapma", "yapalım", "bak", "bakın", "bakıyorum",
            "görüyorum", "gördüm", "gördün", "gördü", "söylüyorum", "söylüyorsun",
            "söyledim", "söyledi", "söyle", "konuşalım", "konuşmak", "bekle", "bekleyin",
            "bekliyorum", "dönüyorum", "döneceğim", "kaldım", "kaldı", "durun", "bırak",
            "merak", "duymadım", "duydun", "düşünüyorum", "seviyorum", "nasılsın",
            "nasılsınız", "nereye", "nereden", "kimse", "hiçbir", "herkes", "herhangi",
            "şöyle", "böyle", "öyle", "yani", "demek", "haydi", "hadi", "eyvallah",
            "inşallah", "maalesef", "keşke", "sanki", "hatta", "üstelik", "ayrıca", "bunun",
            "şunun"
    ));

    private static final String[] TURKISH_SUFFIXES = {
            "ıyorum", "iyorum", "uyorum", "üyorum",
            "ıyorsun", "iyorsun", "uyorsun", "üyorsun",
            "eceğim", "acağım", "eceğiz", "acağız",
            "dım", "tım", "mış", "miş", "muş", "müş",
            "sın", "sün", "sınız", "siniz", "sunuz", "sünüz",
            "ları", "lığı", "liği", "dır", "tır",
            "ğım", "ğim", "ğun", "ğün"
    };

    private static final Set<String> VIETNAMESE_COMMON_WORDS = new HashSet<>(Arrays.asList(
            "tôi", "bạn", "anh", "chị", "em", "chúng", "họ", "mình", "ông", "bà", "cô",
            "chú", "bác", "người", "mọi", "nhau", "tất", "cả", "không", "chưa", "đừng",
            "chẳng", "đã", "đang", "sẽ", "rồi", "có", "được", "bị", "của", "cho", "với",
            "về", "từ", "trong", "ngoài", "trên", "dưới", "giữa", "sau", "trước", "đến",
            "tới", "tại", "ở", "này", "đó", "kia", "đây", "đâu", "nào", "gì", "sao", "vì",
            "nên", "nhưng", "mà", "hoặc", "và", "cũng", "rất", "quá", "lắm", "nhiều", "ít",
            "hơn", "nhất", "chỉ", "vẫn", "còn", "lại", "thêm", "nữa", "luôn", "ngay", "liền",
            "đều", "cứ", "thì", "mới", "vừa", "sắp", "thật", "như", "theo", "bằng", "để",
            "khi", "lúc", "nếu", "tuy", "dù", "vậy", "thế", "nhé", "nha", "nhỉ", "chứ",
            "đấy", "thôi", "ơi", "vâng", "dạ", "ừ", "cảm", "ơn", "xin", "lỗi", "chào",
            "tạm", "biệt", "biết", "hiểu", "nghĩ", "muốn", "cần", "phải", "thể", "làm",
            "đi", "ra", "vào", "lên", "xuống", "quay", "trở", "nói", "nghe", "nhìn", "xem",
            "thấy", "hỏi", "trả", "lời", "đọc", "viết", "ăn", "uống", "ngủ", "sống", "chết",
            "yêu", "thích", "ghét", "sợ", "lắng", "vui", "buồn", "giận", "mệt", "đau",
            "khỏe", "ổn", "tốt", "xấu", "đẹp", "lớn", "nhỏ", "nhanh", "chậm", "sớm", "muộn",
            "đúng", "sai", "dễ", "khó", "cũ", "nóng", "lạnh", "đợi", "chờ", "giúp", "đỡ",
            "gặp", "tìm", "mua", "bán", "lấy", "đưa", "mang", "giữ", "mở", "đóng", "bắt",
            "đầu", "kết", "thúc", "dừng", "chạy", "ngồi", "đứng", "nằm", "cười", "khóc",
            "quên", "nhớ", "hôm", "nay", "ngày", "đêm", "sáng", "trưa", "chiều", "tối",
            "buổi", "tuần", "tháng", "năm", "giờ", "phút", "lần", "thời", "gian", "nhà",
            "tiền", "việc", "chuyện", "điều", "thứ", "cách", "nơi", "chỗ", "đường", "trời",
            "nước", "tên", "mẹ", "bố", "gia", "đình", "bè"
    ));

    private static boolean isVietnameseCombiningTone(char c) {
        return c == 0x0300 || c == 0x0301 || c == 0x0303 || c == 0x0309 || c == 0x0323;
    }

    private static boolean isVietnameseDiacritic(char c) {
        return (c >= 0x1EA0 && c <= 0x1EF9) || VI_LATIN1_DIACRITICS.indexOf(c) >= 0;
    }

    private static boolean isTargetLatinDiacritic(char c, int langKind) {
        switch (langKind) {
            case LATIN_LANG_PL: return PL_DIACRITICS.indexOf(c) >= 0;
            case LATIN_LANG_CS: return CS_DIACRITICS.indexOf(c) >= 0;
            case LATIN_LANG_TR: return TR_DIACRITICS.indexOf(c) >= 0;
            case LATIN_LANG_VI: return isVietnameseDiacritic(c);
            default: return false;
        }
    }

    private static boolean isNeutralLatinPunctuation(char c) {
        return c == '‘' || c == '’' || c == '‚' || c == '“' || c == '”' || c == '„'
                || c == '«' || c == '»' || c == '–' || c == '—' || c == '…' || c == '\u00A0';
    }

    private static boolean hasTurkishSuffix(String lowerWord) {
        if (lowerWord.length() < 5) return false;
        for (String suf : TURKISH_SUFFIXES) {
            if (lowerWord.endsWith(suf)) return true;
        }
        return false;
    }

    private static boolean isCommonLatinWord(String lowerWord, int langKind) {
        switch (langKind) {
            case LATIN_LANG_PL: return POLISH_COMMON_WORDS.contains(lowerWord);
            case LATIN_LANG_CS: return CZECH_COMMON_WORDS.contains(lowerWord);
            case LATIN_LANG_TR: return TURKISH_COMMON_WORDS.contains(lowerWord) || hasTurkishSuffix(lowerWord);
            case LATIN_LANG_VI: return VIETNAMESE_COMMON_WORDS.contains(lowerWord);
            default: return false;
        }
    }

    private static boolean looksLikePolish(String text, int limit) {
        return looksLikeLatinLanguage(text, limit, LATIN_LANG_PL);
    }

    private static boolean looksLikeCzech(String text, int limit) {
        return looksLikeLatinLanguage(text, limit, LATIN_LANG_CS);
    }

    private static boolean looksLikeTurkish(String text, int limit) {
        return looksLikeLatinLanguage(text, limit, LATIN_LANG_TR);
    }

    private static boolean looksLikeVietnamese(String text, int limit) {
        return looksLikeLatinLanguage(text, limit, LATIN_LANG_VI);
    }

    private static int findMarkupTagEnd(String text, int start, int limit, char closeChar, int maxLen) {
        int endBound = Math.min(limit, start + maxLen);
        for (int j = start + 1; j < endBound; j++) {
            char ch = text.charAt(j);
            if (ch == closeChar) return j;
            if (ch == '\n' || ch == '\r' || ch == text.charAt(start)) return -1;
        }
        return -1;
    }

    private static boolean looksLikeLatinLanguage(String text, int limit, int langKind) {
        int asciiLetters = 0, targetDiacritics = 0, foreignNonAscii = 0, bad = 0;
        int totalWords = 0, commonHits = 0, accentedCommonHits = 0, weirdCaseWords = 0;
        StringBuilder wordBuf = new StringBuilder(24);
        boolean wordHasCombining = false;
        boolean prevWasViBaseVowel = false;

        for (int i = 0; i <= limit; i++) {
            // Skip simple SRT HTML tags (<i...>, </i>) and ASS override tags ({\an8})
            if (i < limit) {
                char peek = text.charAt(i);
                if (peek == '<' && i + 1 < limit) {
                    char next = text.charAt(i + 1);
                    if (next == '/' || (next >= 'A' && next <= 'Z') || (next >= 'a' && next <= 'z')) {
                        int tagEnd = findMarkupTagEnd(text, i, limit, '>', 48);
                        if (tagEnd > i) {
                            if (wordBuf.length() > 0) {
                                int[] res = scoreLatinWord(wordBuf, wordHasCombining, langKind);
                                asciiLetters += res[0];
                                targetDiacritics += res[1];
                                foreignNonAscii += res[2];
                                totalWords++;
                                commonHits += res[3];
                                if (res[3] > 0 && res[1] > 0) accentedCommonHits++;
                                weirdCaseWords += res[4];
                                wordBuf.setLength(0);
                                wordHasCombining = false;
                            }
                            prevWasViBaseVowel = false;
                            i = tagEnd;
                            continue;
                        }
                    }
                } else if (peek == '{' && i + 1 < limit && text.charAt(i + 1) == '\\') {
                    int tagEnd = findMarkupTagEnd(text, i, limit, '}', 64);
                    if (tagEnd > i) {
                        if (wordBuf.length() > 0) {
                            int[] res = scoreLatinWord(wordBuf, wordHasCombining, langKind);
                            asciiLetters += res[0];
                            targetDiacritics += res[1];
                            foreignNonAscii += res[2];
                            totalWords++;
                            commonHits += res[3];
                            if (res[3] > 0 && res[1] > 0) accentedCommonHits++;
                            weirdCaseWords += res[4];
                            wordBuf.setLength(0);
                            wordHasCombining = false;
                        }
                        prevWasViBaseVowel = false;
                        i = tagEnd;
                        continue;
                    }
                }
            }

            char c = i < limit ? text.charAt(i) : ' ';
            boolean isCombiningTone = langKind == LATIN_LANG_VI && isVietnameseCombiningTone(c);
            boolean isLetter = (c >= 'A' && c <= 'Z') || (c >= 'a' && c <= 'z') || Character.isLetter(c);

            if (isCombiningTone) {
                if (!prevWasViBaseVowel) return false;
                wordBuf.append(c);
                wordHasCombining = true;
                prevWasViBaseVowel = false;
            } else if (isLetter) {
                wordBuf.append(c);
                prevWasViBaseVowel = langKind == LATIN_LANG_VI && VI_BASE_VOWELS.indexOf(c) >= 0;
            } else {
                if (wordBuf.length() > 0) {
                    int[] res = scoreLatinWord(wordBuf, wordHasCombining, langKind);
                    asciiLetters += res[0];
                    targetDiacritics += res[1];
                    foreignNonAscii += res[2];
                    totalWords++;
                    commonHits += res[3];
                    if (res[3] > 0 && res[1] > 0) accentedCommonHits++;
                    weirdCaseWords += res[4];
                    wordBuf.setLength(0);
                    wordHasCombining = false;
                }
                prevWasViBaseVowel = false;
                if (i < limit) {
                    if (c == '\r' || c == '\n' || c == '\t' || (c >= 0x20 && c <= 0x7E) || isNeutralLatinPunctuation(c)) {
                        // Neutral ASCII or common subtitle punctuation
                    } else if (c < 0x20 || c == 0xFFFD || (c >= 0xE000 && c <= 0xF8FF)) {
                        bad++;
                    } else {
                        foreignNonAscii++;
                    }
                }
            }
        }

        if (bad > 0 || targetDiacritics < 1 || asciiLetters < 2 || totalWords < 1) return false;
        int totalLetters = asciiLetters + targetDiacritics;
        int maxDiacPct = langKind == LATIN_LANG_VI ? 70 : 65;
        if (targetDiacritics * 100 > totalLetters * maxDiacPct) return false;
        int nonAscii = targetDiacritics + foreignNonAscii;
        if (targetDiacritics < 4) {
            if (foreignNonAscii > 0) return false;
        } else if (targetDiacritics * 100 < nonAscii * 85) {
            return false;
        }
        if (weirdCaseWords * 4 > totalWords) return false;
        if (totalWords <= 4) {
            return (commonHits >= 2 || accentedCommonHits >= 1) && commonHits * 100 >= totalWords * 25;
        }
        return commonHits >= 2 && commonHits * 100 >= totalWords * 15;
    }

    /** Returns {asciiLetters, targetDiacritics, foreignNonAscii, commonHit (0/1), weirdCase (0/1)}. */
    private static int[] scoreLatinWord(StringBuilder rawWord, boolean hasCombining, int langKind) {
        String word = hasCombining
                ? Normalizer.normalize(rawWord.toString(), Normalizer.Form.NFC)
                : rawWord.toString();
        int ascii = 0, target = 0, foreign = 0;
        boolean hasLower = false, hasUpperAfterFirst = false, weirdCase = false;
        StringBuilder lower = new StringBuilder(word.length());
        for (int i = 0; i < word.length(); i++) {
            char c = word.charAt(i);
            if ((c >= 'A' && c <= 'Z') || (c >= 'a' && c <= 'z')) {
                ascii++;
            } else if (isTargetLatinDiacritic(c, langKind)) {
                target++;
            } else {
                foreign++;
            }
            if (Character.isUpperCase(c)) {
                if (i > 0) hasUpperAfterFirst = true;
                if (hasLower) weirdCase = true;
            } else if (Character.isLowerCase(c)) {
                hasLower = true;
                if (hasUpperAfterFirst) weirdCase = true;
            }
            if (langKind == LATIN_LANG_TR) {
                if (c == 'I') lower.append('ı');
                else if (c == '\u0130') lower.append('i');
                else lower.append(Character.toLowerCase(c));
            } else {
                lower.append(Character.toLowerCase(c));
            }
        }
        int hit = (foreign == 0 && isCommonLatinWord(lower.toString(), langKind)) ? 1 : 0;
        return new int[] { ascii, target, foreign, hit, weirdCase ? 1 : 0 };
    }

    /** Reads a sidecar subtitle file (<= 20 MB), handling UTF-8 / UTF-16 BOM safely without logging paths. */
    static String readSidecarText(File file) throws IOException {
        return readSidecarText(file, null, null);
    }

    static String readSidecarText(File file, String filenameLang, String primarySubLang) throws IOException {
        if (file == null || !file.isFile() || !file.canRead()) {
            throw new Emby.Failure(404, "Subtitle file not readable.");
        }
        long len = file.length();
        if (len <= 0 || len > MAX_SIDECAR_BYTES) {
            throw new Emby.Failure(413, Emby.Failure.Reason.FILE_TOO_LARGE, "", "Subtitle file too large.");
        }
        byte[] bytes;
        try (FileInputStream in = new FileInputStream(file)) {
            java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream((int) Math.min(len, 65536));
            byte[] buf = new byte[8192];
            long total = 0;
            for (int n; (n = in.read(buf)) > 0; ) {
                total += n;
                if (total > MAX_SIDECAR_BYTES) {
                    throw new Emby.Failure(413, Emby.Failure.Reason.FILE_TOO_LARGE, "", "Subtitle file too large.");
                }
                out.write(buf, 0, n);
            }
            bytes = out.toByteArray();
        }
        return decodeTextBytes(bytes, bytes.length, filenameLang, primarySubLang);
    }

    /** Fast Cues-only head sample for unlabeled MKV tracks; returns "" immediately if no Cues index exists. */
    static String extractMkvSubtitleHead(Context c, VideoCandidate v, int trackNumber, String codecId, AtomicBoolean cancelled) {
        if (v == null || !MkvSubtitles.isSupportedCodec(codecId)) return "";
        if (v.contentUri != null && c != null) {
            try (ParcelFileDescriptor pfd = c.getContentResolver().openFileDescriptor(v.contentUri, "r")) {
                if (pfd != null) {
                    try (FileInputStream fis = new FileInputStream(pfd.getFileDescriptor());
                         FileChannel ch = fis.getChannel()) {
                        return MkvSubtitles.extractTrackHead(ch, trackNumber, codecId, 20, cancelled);
                    }
                }
            } catch (Throwable ignored) {}
        }
        if (v.filePath != null) {
            try (FileInputStream fis = new FileInputStream(new File(v.filePath));
                 FileChannel ch = fis.getChannel()) {
                return MkvSubtitles.extractTrackHead(ch, trackNumber, codecId, 20, cancelled);
            } catch (Throwable ignored) {}
        }
        return "";
    }

    /** Extracts an embedded MKV/WebM text subtitle track to SRT (read-only, never copies the video). */
    static String extractMkvSubtitle(Context c, VideoCandidate v, int trackNumber, String codecId, AtomicBoolean cancelled)
            throws IOException {
        return extractMkvSubtitle(c, v, trackNumber, codecId, 0L, null, cancelled);
    }

    /** Extracts an embedded MKV/WebM text subtitle track to SRT with optional playback position hint and progress callback. */
    static String extractMkvSubtitle(Context c, VideoCandidate v, int trackNumber, String codecId,
            long hintPositionMs, MkvSubtitles.ProgressListener progress, AtomicBoolean cancelled)
            throws IOException {
        if (v == null) return "";
        if (codecId != null && !codecId.isEmpty() && !MkvSubtitles.isSupportedCodec(codecId)) return "";
        if (v.contentUri != null && c != null) {
            try (ParcelFileDescriptor pfd = c.getContentResolver().openFileDescriptor(v.contentUri, "r")) {
                if (pfd != null) {
                    try (FileInputStream fis = new FileInputStream(pfd.getFileDescriptor());
                         FileChannel ch = fis.getChannel()) {
                        return MkvSubtitles.extractTrackToSrt(ch, trackNumber, codecId, hintPositionMs, progress, cancelled);
                    }
                }
            } catch (MkvSubtitles.CancelledException ce) {
                throw ce;
            } catch (Throwable ignored) {}
        }
        if (v.filePath != null) {
            try (FileInputStream fis = new FileInputStream(new File(v.filePath));
                 FileChannel ch = fis.getChannel()) {
                return MkvSubtitles.extractTrackToSrt(ch, trackNumber, codecId, hintPositionMs, progress, cancelled);
            } catch (MkvSubtitles.CancelledException ce) {
                throw ce;
            } catch (Throwable ignored) {}
        }
        return "";
    }

    /** Fast head sample (up to 20 cues) for MP4/M4V/MOV text/3gpp-tt language detection. */
    static String extractMp4SubtitleHead(Context c, VideoCandidate v, int trackIndex, AtomicBoolean cancelled) {
        if (v == null || trackIndex < 0) return "";
        return Mp4Subtitles.extractTrackHead(c, v.contentUri, v.filePath, trackIndex, 20, cancelled);
    }

    /** Extracts an embedded MP4/M4V/MOV text/3gpp-tt subtitle track to SRT (read-only). */
    static String extractMp4Subtitle(Context c, VideoCandidate v, int trackIndex, AtomicBoolean cancelled)
            throws IOException {
        if (v == null || trackIndex < 0) return "";
        return Mp4Subtitles.extractTrackToSrt(c, v.contentUri, v.filePath, trackIndex, cancelled);
    }

    // =========================================================================
    // Pure Matching & Naming Helpers (unit-testable)
    // =========================================================================

    static String fileExtension(String name) {
        if (name == null) return "";
        int dot = name.lastIndexOf('.');
        if (dot <= 0 || dot == name.length() - 1) return "";
        return name.substring(dot + 1).toLowerCase(Locale.ROOT);
    }

    static String stripExtension(String name) {
        if (name == null) return "";
        int dot = name.lastIndexOf('.');
        return dot > 0 ? name.substring(0, dot) : name;
    }

    /** Strips only recognized video extensions so titles like "Movie.2024" stay intact. */
    static String stripVideoExtension(String name) {
        if (name == null) return "";
        String ext = fileExtension(name);
        if (VIDEO_EXTS.contains(ext)) {
            return name.substring(0, name.length() - ext.length() - 1);
        }
        return name;
    }

    /**
     * Exact comparison key: ignores ONLY case, spaces, dots, and underscores.
     * No fuzzy matching.
     */
    static String normalizeKey(String s) {
        if (s == null) return "";
        String stripped = stripVideoExtension(s.trim());
        StringBuilder out = new StringBuilder(stripped.length());
        for (int i = 0; i < stripped.length(); i++) {
            char ch = stripped.charAt(i);
            if (ch == ' ' || ch == '.' || ch == '_') continue;
            out.append(Character.toLowerCase(ch));
        }
        return out.toString();
    }

    static boolean matchesName(String playerTitle, String displayName, String mediaTitle) {
        String target = normalizeKey(playerTitle);
        if (target.isEmpty()) return false;
        if (displayName != null && !displayName.isEmpty() && normalizeKey(displayName).equals(target)) {
            return true;
        }
        return mediaTitle != null && !mediaTitle.isEmpty() && normalizeKey(mediaTitle).equals(target);
    }

    static boolean matchesDuration(long playerMs, long fileMs) {
        if (playerMs > 0 && fileMs > 0) {
            return Math.abs(playerMs - fileMs) <= DURATION_TOLERANCE_MS;
        }
        return true;
    }

    static CandidateMatch selectCandidate(List<VideoCandidate> candidates, String playerTitle, long playerDurationMs) {
        if (candidates == null || candidates.isEmpty()) {
            return CandidateMatch.miss(MissReason.NO_NAME_MATCH, -1L);
        }
        List<VideoCandidate> nameMatches = new ArrayList<>();
        for (VideoCandidate c : candidates) {
            if (c != null && matchesName(playerTitle, c.displayName, c.mediaTitle)) {
                nameMatches.add(c);
            }
        }
        if (nameMatches.isEmpty()) {
            return CandidateMatch.miss(MissReason.NO_NAME_MATCH, -1L);
        }
        if (playerDurationMs <= 0) {
            if (nameMatches.size() == 1 || allSameSize(nameMatches)) {
                return CandidateMatch.found(nameMatches.get(0), -1L);
            }
            return CandidateMatch.miss(MissReason.AMBIGUOUS, -1L);
        }

        List<VideoCandidate> confirmed = new ArrayList<>();
        List<VideoCandidate> unknownDur = new ArrayList<>();
        long closestDiff = -1L;
        for (VideoCandidate c : nameMatches) {
            if (c.durationMs > 0) {
                long diff = Math.abs(playerDurationMs - c.durationMs);
                if (closestDiff < 0 || diff < closestDiff) closestDiff = diff;
                if (diff <= DURATION_TOLERANCE_MS) confirmed.add(c);
            } else {
                unknownDur.add(c);
            }
        }

        if ((confirmed.size() == 1 || (confirmed.size() > 1 && allSameSize(confirmed))) && unknownDur.isEmpty()) {
            VideoCandidate m = confirmed.get(0);
            return CandidateMatch.found(m, Math.abs(playerDurationMs - m.durationMs));
        }
        if (confirmed.isEmpty() && unknownDur.size() == 1 && nameMatches.size() == 1) {
            return CandidateMatch.found(unknownDur.get(0), -1L);
        }
        if (confirmed.isEmpty() && unknownDur.isEmpty()) {
            return CandidateMatch.miss(MissReason.DURATION_MISMATCH, closestDiff);
        }
        if (allSameSize(nameMatches)) {
            VideoCandidate m = !confirmed.isEmpty() ? confirmed.get(0) : nameMatches.get(0);
            long diff = m.durationMs > 0 ? Math.abs(playerDurationMs - m.durationMs) : -1L;
            return CandidateMatch.found(m, diff);
        }
        return CandidateMatch.miss(MissReason.AMBIGUOUS, closestDiff);
    }

    private static boolean allSameSize(List<VideoCandidate> list) {
        if (list == null || list.isEmpty()) return false;
        long size = list.get(0).sizeBytes;
        if (size <= 0L) return false;
        for (int i = 1; i < list.size(); i++) {
            if (list.get(i).sizeBytes != size) return false;
        }
        return true;
    }

    /** Returns the positive MediaStore _ID if rawTitle is purely ASCII digits, or -1L otherwise. */
    static long parseNumericMediaStoreId(String rawTitle) {
        if (rawTitle == null) return -1L;
        String s = rawTitle.trim();
        if (s.isEmpty() || s.length() > 18) return -1L;
        for (int i = 0; i < s.length(); i++) {
            char ch = s.charAt(i);
            if (ch < '0' || ch > '9') return -1L;
        }
        try {
            long id = Long.parseLong(s);
            return id > 0L ? id : -1L;
        } catch (NumberFormatException e) {
            return -1L;
        }
    }

    /**
     * Fallback for players like mpv opening content:// URIs where the reported title is only the numeric
     * MediaStore _ID. Requires playerDurationMs > 0 AND candidate duration within DURATION_TOLERANCE_MS.
     */
    static CandidateMatch selectByMediaStoreId(List<VideoCandidate> candidates, String rawTitle, long playerDurationMs) {
        long id = parseNumericMediaStoreId(rawTitle);
        if (id <= 0L || playerDurationMs <= 0L || candidates == null || candidates.isEmpty()) {
            return CandidateMatch.miss(MissReason.NO_NAME_MATCH, -1L);
        }
        for (VideoCandidate c : candidates) {
            if (c != null && c.mediaStoreId == id) {
                if (c.durationMs <= 0L) {
                    return CandidateMatch.miss(MissReason.DURATION_MISMATCH, -1L);
                }
                long diff = Math.abs(playerDurationMs - c.durationMs);
                if (diff <= DURATION_TOLERANCE_MS) {
                    return CandidateMatch.found(c, diff);
                }
                return CandidateMatch.miss(MissReason.DURATION_MISMATCH, diff);
            }
        }
        return CandidateMatch.miss(MissReason.NO_NAME_MATCH, -1L);
    }

    /** Extracts the volume root before "/Android/data/" for API 28-29 getExternalFilesDirs(null). */
    static String storageRootFromExternalFilesDir(String path) {
        if (path == null || path.isEmpty()) return null;
        String norm = path.replace('\\', '/');
        int idx = norm.indexOf("/Android/data/");
        if (idx <= 0) return null;
        return norm.substring(0, idx);
    }

    /**
     * Strict sidecar matching:
     * Movie.srt, Movie.zh-TW.srt, Movie.en.forced.srt match Movie.mkv;
     * Movie 2.srt and Movie2.srt do NOT match Movie.mkv.
     */
    static SidecarInfo matchSidecar(String videoDisplayName, String subFileName, long sizeBytes, File file) {
        if (videoDisplayName == null || subFileName == null || sizeBytes < 0 || sizeBytes > MAX_SIDECAR_BYTES) {
            return null;
        }
        String ext = fileExtension(subFileName);
        if (!SUB_EXTS.contains(ext)) return null;

        String videoBase = stripVideoExtension(videoDisplayName);
        String subBase = stripExtension(subFileName);
        if (videoBase.isEmpty() || subBase.isEmpty()) return null;

        if (subBase.equalsIgnoreCase(videoBase)) {
            return new SidecarInfo(subFileName, ext, "", false, file);
        }
        if (subBase.length() > videoBase.length() + 1
                && subBase.regionMatches(true, 0, videoBase, 0, videoBase.length())
                && subBase.charAt(videoBase.length()) == '.') {
            String suffix = subBase.substring(videoBase.length() + 1);
            String[] tokens = suffix.split("\\.");
            String lang = "";
            boolean forced = false;
            for (String rawTok : tokens) {
                String tok = rawTok.trim();
                if (tok.isEmpty()) continue;
                String low = tok.toLowerCase(Locale.ROOT);
                if ("forced".equals(low)) {
                    forced = true;
                } else if (!SIDECAR_FLAGS.contains(low) && lang.isEmpty()) {
                    lang = tok;
                }
            }
            return new SidecarInfo(subFileName, ext, lang, forced, file);
        }
        return null;
    }

    /** Extracts raw player title candidates from MediaSession "DISPLAY_TITLE|TITLE|ALBUM|ARTIST|DISPLAY_SUBTITLE|". */
    static String extractRawPlayerTitle(String shown) {
        if (shown == null || shown.isEmpty()) return "";
        String[] parts = shown.split("\\|", -1);
        String displayTitle = parts.length > 0 && parts[0] != null ? parts[0].trim() : "";
        String title = parts.length > 1 && parts[1] != null ? parts[1].trim() : "";
        return !title.isEmpty() ? title : displayTitle;
    }

    // =========================================================================
    // Probe Entry Point
    // =========================================================================

    static ProbeResult probe(Context c, SharedPreferences prefs, String shown,
                             long playerDurationMs, AtomicBoolean cancelled) {
        boolean canEmbedded = isEmbeddedEnabled(c, prefs);
        boolean canSidecar = isSidecarEnabled(c, prefs);
        if (!canEmbedded && !canSidecar) {
            return new ProbeResult(null, MissReason.NO_PERMISSION, -1L, null, null);
        }

        String rawTitle = extractRawPlayerTitle(shown);
        if (rawTitle.isEmpty()) {
            return new ProbeResult(null, MissReason.NO_NAME_MATCH, -1L, null, null);
        }

        // 1. Query MediaStore.Video first
        List<VideoCandidate> mediaStoreList = queryMediaStore(c);
        CandidateMatch m = selectCandidate(mediaStoreList, rawTitle, playerDurationMs);

        // 1b. mpv content:// fallback: if player title is purely numeric (MediaStore _ID) and filename
        // lookup missed, look up by _ID ONLY when duration matches within tolerance.
        if (m.match == null && m.missReason == MissReason.NO_NAME_MATCH) {
            CandidateMatch idMatch = selectByMediaStoreId(mediaStoreList, rawTitle, playerDurationMs);
            if (idMatch.match != null || idMatch.missReason == MissReason.DURATION_MISMATCH) {
                m = idMatch;
            }
        }

        // 2. If not found and All Files Access / sidecar option is enabled, scan mounted storage (including USB)
        if (m.match == null && canSidecar && (cancelled == null || !cancelled.get())) {
            List<VideoCandidate> scanned = getOrScanDirectStorage(c, cancelled);
            if (cancelled != null && cancelled.get()) {
                return new ProbeResult(null, MissReason.NO_NAME_MATCH, -1L, null, null);
            }
            // Populate duration via MediaMetadataRetriever ONLY for name-matched files when player gave duration
            List<VideoCandidate> enriched = enrichDurationsForNameMatches(scanned, rawTitle, playerDurationMs, cancelled);
            CandidateMatch m2 = selectCandidate(enriched, rawTitle, playerDurationMs);
            if (m2.match != null || m.missReason == MissReason.NO_NAME_MATCH) {
                m = m2;
            }
        }

        if (m.match == null) {
            return new ProbeResult(null, m.missReason, m.durationDiffMs, null, null);
        }

        VideoCandidate matched = m.match;
        List<TrackInfo> embedded = canEmbedded ? listEmbeddedTracks(c, matched) : Collections.emptyList();
        List<SidecarInfo> sidecars = (canSidecar && matched.filePath != null)
                ? listSidecars(new File(matched.filePath))
                : Collections.emptyList();

        return new ProbeResult(matched, MissReason.NONE, m.durationDiffMs, embedded, sidecars);
    }

    // =========================================================================
    // MediaStore & Direct Storage Discovery
    // =========================================================================

    private static List<VideoCandidate> queryMediaStore(Context c) {
        List<VideoCandidate> out = new ArrayList<>();
        String[] proj = new String[] {
                MediaStore.Video.Media._ID,
                MediaStore.Video.Media.DISPLAY_NAME,
                MediaStore.Video.Media.TITLE,
                MediaStore.Video.Media.DURATION,
                MediaStore.Video.Media.SIZE,
                MediaStore.Video.Media.DATE_MODIFIED,
                MediaStore.Video.Media.DATA
        };
        try (Cursor cur = c.getContentResolver().query(
                MediaStore.Video.Media.EXTERNAL_CONTENT_URI, proj, null, null, null)) {
            if (cur == null) return out;
            int iId = cur.getColumnIndex(MediaStore.Video.Media._ID);
            int iName = cur.getColumnIndex(MediaStore.Video.Media.DISPLAY_NAME);
            int iTitle = cur.getColumnIndex(MediaStore.Video.Media.TITLE);
            int iDur = cur.getColumnIndex(MediaStore.Video.Media.DURATION);
            int iSize = cur.getColumnIndex(MediaStore.Video.Media.SIZE);
            int iMod = cur.getColumnIndex(MediaStore.Video.Media.DATE_MODIFIED);
            int iData = cur.getColumnIndex(MediaStore.Video.Media.DATA);
            while (cur.moveToNext()) {
                long id = iId >= 0 ? cur.getLong(iId) : -1L;
                String name = iName >= 0 ? cur.getString(iName) : "";
                String title = iTitle >= 0 ? cur.getString(iTitle) : "";
                long dur = iDur >= 0 ? cur.getLong(iDur) : 0L;
                long size = iSize >= 0 ? cur.getLong(iSize) : 0L;
                long mod = iMod >= 0 ? cur.getLong(iMod) : 0L;
                String path = iData >= 0 ? cur.getString(iData) : null;
                Uri uri = id >= 0 ? ContentUris.withAppendedId(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, id) : null;
                out.add(new VideoCandidate(id, name, title, dur, size, mod, path, uri, Source.MEDIASTORE));
            }
        } catch (Throwable ignored) {
            // Permission revoked or MediaStore unavailable
        }
        return out;
    }

    static List<File> mountedStorageRoots(Context c) {
        Set<String> seen = new LinkedHashSet<>();
        List<File> roots = new ArrayList<>();
        if (Build.VERSION.SDK_INT >= 30) {
            StorageManager sm = c.getSystemService(StorageManager.class);
            if (sm != null) {
                for (StorageVolume v : sm.getStorageVolumes()) {
                    if (v == null || !Environment.MEDIA_MOUNTED.equals(v.getState())) continue;
                    File dir = v.getDirectory();
                    if (dir != null && dir.isDirectory() && seen.add(dir.getAbsolutePath())) {
                        roots.add(dir);
                    }
                }
            }
        } else {
            File[] extDirs = c.getExternalFilesDirs(null);
            if (extDirs != null) {
                for (File d : extDirs) {
                    if (d == null) continue;
                    String rootPath = storageRootFromExternalFilesDir(d.getAbsolutePath());
                    if (rootPath != null) {
                        File r = new File(rootPath);
                        if (r.isDirectory() && seen.add(r.getAbsolutePath())) {
                            roots.add(r);
                        }
                    }
                }
            }
        }
        return roots;
    }

    private static List<VideoCandidate> getOrScanDirectStorage(Context c, AtomicBoolean cancelled) {
        synchronized (SCAN_LOCK) {
            if (cachedDirectScan != null) return cachedDirectScan;
        }
        List<VideoCandidate> found = new ArrayList<>();
        List<File> roots = mountedStorageRoots(c);
        int[] count = { 0 };
        for (File root : roots) {
            if (cancelled != null && cancelled.get()) return found;
            scanDir(root, 0, count, found, cancelled);
        }
        if (cancelled == null || !cancelled.get()) {
            synchronized (SCAN_LOCK) {
                cachedDirectScan = found;
            }
        }
        return found;
    }

    private static void scanDir(File dir, int depth, int[] fileCount, List<VideoCandidate> out, AtomicBoolean cancelled) {
        if (dir == null || depth > MAX_SCAN_DEPTH || fileCount[0] >= MAX_SCAN_FILES) return;
        if (cancelled != null && cancelled.get()) return;
        File[] children;
        try {
            children = dir.listFiles();
        } catch (Throwable t) {
            return;
        }
        if (children == null) return;
        for (File f : children) {
            if (fileCount[0] >= MAX_SCAN_FILES || (cancelled != null && cancelled.get())) return;
            String name = f.getName();
            if (name.startsWith(".")) continue;
            if (f.isDirectory()) {
                if (depth == 0 && "Android".equals(name)) continue;
                scanDir(f, depth + 1, fileCount, out, cancelled);
            } else if (f.isFile()) {
                fileCount[0]++;
                if (VIDEO_EXTS.contains(fileExtension(name))) {
                    out.add(new VideoCandidate(name, "", 0L, f.length(), f.lastModified() / 1000L,
                            f.getAbsolutePath(), null, Source.DIRECT_SCAN));
                }
            }
        }
    }

    private static List<VideoCandidate> enrichDurationsForNameMatches(
            List<VideoCandidate> scanned, String rawTitle, long playerDurationMs, AtomicBoolean cancelled) {
        if (playerDurationMs <= 0) return scanned;
        List<VideoCandidate> out = new ArrayList<>();
        for (VideoCandidate c : scanned) {
            if (cancelled != null && cancelled.get()) break;
            if (!matchesName(rawTitle, c.displayName, c.mediaTitle)) continue;
            long dur = c.durationMs;
            if (dur <= 0 && c.filePath != null) {
                dur = readFileDurationMs(c.filePath);
            }
            out.add(new VideoCandidate(c.displayName, c.mediaTitle, dur, c.sizeBytes,
                    c.dateModifiedSec, c.filePath, c.contentUri, c.source));
        }
        return out;
    }

    private static long readFileDurationMs(String path) {
        MediaMetadataRetriever mmr = new MediaMetadataRetriever();
        try {
            mmr.setDataSource(path);
            String d = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION);
            return d != null ? Long.parseLong(d) : 0L;
        } catch (Throwable ignored) {
            return 0L;
        } finally {
            try { mmr.release(); } catch (Throwable ignored) {}
        }
    }

    // =========================================================================
    // Sidecar Subtitle Listing (read-only)
    // =========================================================================

    static List<SidecarInfo> listSidecars(File videoFile) {
        if (videoFile == null) return Collections.emptyList();
        File parent = videoFile.getParentFile();
        if (parent == null || !parent.isDirectory()) return Collections.emptyList();

        List<File> searchDirs = new ArrayList<>();
        searchDirs.add(parent);
        File[] parentChildren = parent.listFiles();
        if (parentChildren != null) {
            for (File sub : parentChildren) {
                if (sub.isDirectory()) {
                    String n = sub.getName();
                    if ("Subs".equalsIgnoreCase(n) || "Subtitles".equalsIgnoreCase(n)) {
                        searchDirs.add(sub);
                    }
                }
            }
        }

        List<SidecarInfo> out = new ArrayList<>();
        String videoName = videoFile.getName();
        for (File dir : searchDirs) {
            File[] files = dir.listFiles();
            if (files == null) continue;
            for (File f : files) {
                if (!f.isFile() || !f.canRead()) continue;
                SidecarInfo info = matchSidecar(videoName, f.getName(), f.length(), f);
                if (info != null) out.add(info);
            }
        }
        return out;
    }

    // =========================================================================
    // Embedded Track Listing (Step 2: MKV/WebM EBML Tracks + MP4 MediaExtractor)
    // =========================================================================

    private static List<TrackInfo> listEmbeddedTracks(Context c, VideoCandidate v) {
        String ext = fileExtension(v.displayName);
        if ("mkv".equals(ext) || "webm".equals(ext)) {
            return listMkvTracksForCandidate(c, v);
        }
        if ("mp4".equals(ext) || "m4v".equals(ext) || "mov".equals(ext)) {
            return listMp4Tracks(c, v);
        }
        return Collections.emptyList();
    }

    private static List<TrackInfo> listMkvTracksForCandidate(Context c, VideoCandidate v) {
        if (v.contentUri != null) {
            try (ParcelFileDescriptor pfd = c.getContentResolver().openFileDescriptor(v.contentUri, "r")) {
                if (pfd != null) {
                    try (FileInputStream fis = new FileInputStream(pfd.getFileDescriptor());
                         FileChannel ch = fis.getChannel()) {
                        return listMkvTracks(ch);
                    }
                }
            } catch (Throwable ignored) {}
        }
        if (v.filePath != null) {
            try (FileInputStream fis = new FileInputStream(new File(v.filePath));
                 FileChannel ch = fis.getChannel()) {
                return listMkvTracks(ch);
            } catch (Throwable ignored) {}
        }
        return Collections.emptyList();
    }

    private static List<TrackInfo> listMp4Tracks(Context c, VideoCandidate v) {
        List<TrackInfo> out = new ArrayList<>();
        MediaExtractor ex = new MediaExtractor();
        try {
            if (v.contentUri != null) {
                ex.setDataSource(c, v.contentUri, null);
            } else if (v.filePath != null) {
                ex.setDataSource(v.filePath);
            } else {
                return out;
            }
            int n = ex.getTrackCount();
            for (int i = 0; i < n; i++) {
                MediaFormat fmt = ex.getTrackFormat(i);
                String mime = fmt.getString(MediaFormat.KEY_MIME);
                if (!Mp4Subtitles.isSupportedMime(mime)) continue;
                String lang = fmt.containsKey(MediaFormat.KEY_LANGUAGE)
                        ? fmt.getString(MediaFormat.KEY_LANGUAGE) : "";
                out.add(new TrackInfo(i, mime, lang, "", false, false));
            }
        } catch (Throwable ignored) {
            // Broken TV MediaExtractor: treat as no tracks, never crash
        } finally {
            try { ex.release(); } catch (Throwable ignored) {}
        }
        return out;
    }

    // =========================================================================
    // Lightweight EBML / Matroska Tracks Reader (SeekHead + Tracks, read-only)
    // =========================================================================

    private static final long ID_EBML = 0x1A45DFA3L;
    private static final long ID_SEGMENT = 0x18538067L;
    private static final long ID_SEEK_HEAD = 0x114D9B74L;
    private static final long ID_SEEK = 0x4DBBL;
    private static final long ID_SEEK_ID = 0x53ABL;
    private static final long ID_SEEK_POSITION = 0x53ACL;
    private static final long ID_TRACKS = 0x1654AE6BL;
    private static final long ID_CLUSTER = 0x1F43B675L;
    private static final long ID_TRACK_ENTRY = 0xAEL;
    private static final long ID_TRACK_NUMBER = 0xD7L;
    private static final long ID_TRACK_TYPE = 0x83L;
    private static final long ID_FLAG_DEFAULT = 0x88L;
    private static final long ID_FLAG_FORCED = 0x55AAL;
    private static final long ID_NAME = 0x536EL;
    private static final long ID_LANGUAGE = 0x22B59CL;
    private static final long ID_LANGUAGE_IETF = 0x22B59DL;
    private static final long ID_CODEC_ID = 0x86L;

    /**
     * Reads subtitle tracks from an MKV or WebM SeekableByteChannel (pure Java, unit-testable).
     * Uses SeekHead when Tracks is placed at the end of the file; safely terminates on corrupt/truncated data.
     */
    static List<TrackInfo> listMkvTracks(SeekableByteChannel ch) {
        List<TrackInfo> out = new ArrayList<>();
        if (ch == null) return out;
        try {
            long fileSize = ch.size();
            if (fileSize <= 0) return out;
            MkvSubtitles.BufferedChannel bc = new MkvSubtitles.BufferedChannel(ch, fileSize, 4096);
            bc.seek(0);

            // Verify EBML header and find Segment
            MkvSubtitles.EbmlElem first = MkvSubtitles.readElemHeader(bc, fileSize);
            if (first == null || first.id != ID_EBML) return out;
            long segPos = first.nextPos(fileSize);
            if (segPos <= 0 || segPos >= fileSize) return out;
            bc.seek(segPos);

            MkvSubtitles.EbmlElem seg = MkvSubtitles.readElemHeader(bc, fileSize);
            if (seg == null || seg.id != ID_SEGMENT) return out;
            long segDataStart = seg.dataStart;
            long segEnd = seg.size < 0 ? fileSize : Math.min(fileSize, seg.dataStart + seg.size);

            long tracksOffset = -1L;
            int steps = 0;
            while (bc.position() < segEnd && steps++ < MAX_EBML_ELEMENTS) {
                MkvSubtitles.EbmlElem el = MkvSubtitles.readElemHeader(bc, segEnd);
                if (el == null) break;
                if (el.id == ID_TRACKS) {
                    if (el.size > 0 && el.size <= MAX_TRACKS_BYTES) {
                        parseTracks(bc, Math.min(segEnd, el.dataStart + el.size), out);
                    }
                    return out;
                }
                if (el.id == ID_SEEK_HEAD && el.size > 0 && el.size <= 256 * 1024) {
                    long foundOff = findTracksOffsetInSeekHead(bc, Math.min(segEnd, el.dataStart + el.size));
                    if (foundOff >= 0) tracksOffset = foundOff;
                } else if (el.id == ID_CLUSTER) {
                    break; // Reached media data without seeing Tracks directly
                }
                long next = el.nextPos(segEnd);
                if (next <= el.dataStart && el.size != 0) break;
                bc.seek(next);
            }

            // If Tracks was referenced at the tail via SeekHead, jump directly there
            if (tracksOffset >= 0) {
                long target = segDataStart + tracksOffset;
                if (target >= segDataStart && target < segEnd) {
                    bc.seek(target);
                    MkvSubtitles.EbmlElem tr = MkvSubtitles.readElemHeader(bc, segEnd);
                    if (tr != null && tr.id == ID_TRACKS && tr.size > 0 && tr.size <= MAX_TRACKS_BYTES) {
                        parseTracks(bc, Math.min(segEnd, tr.dataStart + tr.size), out);
                    }
                }
            }
        } catch (Throwable ignored) {
            // Corrupt/truncated file: return safely without crashing
        }
        return out;
    }

    private static long findTracksOffsetInSeekHead(MkvSubtitles.BufferedChannel bc, long end) throws IOException {
        int steps = 0;
        while (bc.position() < end && steps++ < 512) {
            MkvSubtitles.EbmlElem el = MkvSubtitles.readElemHeader(bc, end);
            if (el == null) break;
            if (el.id == ID_SEEK && el.size > 0 && el.size <= 64) {
                long seekEnd = Math.min(end, el.dataStart + el.size);
                long seekId = -1L;
                long seekPos = -1L;
                int innerSteps = 0;
                while (bc.position() < seekEnd && innerSteps++ < 16) {
                    MkvSubtitles.EbmlElem sub = MkvSubtitles.readElemHeader(bc, seekEnd);
                    if (sub == null) break;
                    if (sub.id == ID_SEEK_ID && sub.size > 0 && sub.size <= 8) {
                        seekId = MkvSubtitles.readUInt(bc, (int) sub.size, seekEnd);
                    } else if (sub.id == ID_SEEK_POSITION && sub.size > 0 && sub.size <= 8) {
                        seekPos = MkvSubtitles.readUInt(bc, (int) sub.size, seekEnd);
                    }
                    bc.seek(sub.nextPos(seekEnd));
                }
                if (seekId == ID_TRACKS && seekPos >= 0) return seekPos;
            }
            long next = el.nextPos(end);
            if (next <= el.dataStart && el.size != 0) break;
            bc.seek(next);
        }
        return -1L;
    }

    private static void parseTracks(MkvSubtitles.BufferedChannel bc, long end, List<TrackInfo> out) throws IOException {
        int steps = 0;
        while (bc.position() < end && steps++ < 1024) {
            MkvSubtitles.EbmlElem el = MkvSubtitles.readElemHeader(bc, end);
            if (el == null) break;
            if (el.id == ID_TRACK_ENTRY && el.size > 0 && el.size <= 65536) {
                long entryEnd = Math.min(end, el.dataStart + el.size);
                TrackInfo info = parseTrackEntry(bc, entryEnd);
                if (info != null) out.add(info);
            }
            long next = el.nextPos(end);
            if (next <= el.dataStart && el.size != 0) break;
            bc.seek(next);
        }
    }

    private static TrackInfo parseTrackEntry(MkvSubtitles.BufferedChannel bc, long end) throws IOException {
        int trackNumber = 0;
        int trackType = 0;
        String codecId = "";
        String lang = "";
        String langIetf = "";
        String name = "";
        boolean isDefault = true; // Matroska spec default for FlagDefault is 1
        boolean isForced = false;
        int steps = 0;
        while (bc.position() < end && steps++ < 256) {
            MkvSubtitles.EbmlElem el = MkvSubtitles.readElemHeader(bc, end);
            if (el == null) break;
            if (el.id == ID_TRACK_NUMBER && el.size > 0 && el.size <= 8) {
                trackNumber = (int) MkvSubtitles.readUInt(bc, (int) el.size, end);
            } else if (el.id == ID_TRACK_TYPE && el.size > 0 && el.size <= 4) {
                trackType = (int) MkvSubtitles.readUInt(bc, (int) el.size, end);
            } else if (el.id == ID_FLAG_DEFAULT && el.size > 0 && el.size <= 4) {
                isDefault = MkvSubtitles.readUInt(bc, (int) el.size, end) != 0;
            } else if (el.id == ID_FLAG_FORCED && el.size > 0 && el.size <= 4) {
                isForced = MkvSubtitles.readUInt(bc, (int) el.size, end) != 0;
            } else if (el.id == ID_CODEC_ID && el.size > 0 && el.size <= 128) {
                codecId = MkvSubtitles.readUtf8(bc, (int) el.size, end);
            } else if (el.id == ID_LANGUAGE && el.size > 0 && el.size <= 32) {
                lang = MkvSubtitles.readUtf8(bc, (int) el.size, end);
            } else if (el.id == ID_LANGUAGE_IETF && el.size > 0 && el.size <= 32) {
                langIetf = MkvSubtitles.readUtf8(bc, (int) el.size, end);
            } else if (el.id == ID_NAME && el.size > 0 && el.size <= 512) {
                name = MkvSubtitles.readUtf8(bc, (int) el.size, end);
            }
            long next = el.nextPos(end);
            if (next <= el.dataStart && el.size != 0) break;
            bc.seek(next);
        }
        // TrackType 0x11 (17) == subtitle
        if (trackType != 0x11) return null;
        String finalLang = !langIetf.isEmpty() ? langIetf : lang;
        return new TrackInfo(trackNumber, codecId, finalLang, name, isDefault, isForced);
    }
}
