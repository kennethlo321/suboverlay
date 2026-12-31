package com.suboverlay;

import android.content.Context;
import android.content.SharedPreferences;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/**
 * No-sign-in MediaClient for standalone Android / Android TV players (Nuvio, VLC, Next Player,
 * mpv, Just Player, Kazumi, AnymeX, etc., plus any user-selected installed player).
 * Parses MediaSession title/episode/year metadata and resolves IMDb ID via Stremio Cinemeta,
 * then hands off to OnlineSubtitles (OpenSubtitles v3 + Xunlei) and AI translation.
 */
final class GenericMediaClient implements MediaClient {
    private static final String CINEMETA = "https://v3-cinemeta.strem.io/catalog/";
    private static final int MAX_BYTES = 2 * 1024 * 1024;
    private static final String UA = "SubOverlay/1.0";

    private static final Pattern SE_COLON = Pattern.compile("(?i)\\bS(\\d{1,2})\\s*[:\\-.x]?\\s*E(\\d{1,3})\\b");
    private static final Pattern X_EP = Pattern.compile("(?i)\\b(\\d{1,2})x(\\d{1,3})\\b");
    private static final Pattern EP_ONLY = Pattern.compile("(?i)(?:\\b(?:ep|episode)\\.?\\s*(\\d{1,3})\\b|第\\s*(\\d{1,3})\\s*[集話话])");
    private static final Pattern YEAR = Pattern.compile("\\b((?:19|20)\\d{2})\\b");
    private static final Pattern FILE_EXT = Pattern.compile("(?i)\\.(mkv|mp4|avi|mov|m4v|webm|ts|m2ts|wmv|flv)$");
    private static final Pattern BRACKETS = Pattern.compile("\\[[^\\]]*\\]|\\([^)]*(?:1080p|2160p|720p|480p|4k|uhd|web|bluray|bdrip|remux|hevc|x264|x265|aac|dts|hdr|dv)[^)]*\\)", Pattern.CASE_INSENSITIVE);
    private static final Pattern RELEASE_JUNK = Pattern.compile(
            "(?i)(?:\\b(?:2160p|1080p|720p|480p|4k|uhd|hdr10\\+?|hdr|dv|dovi|dolby\\.?vision|web-?dl|web-?rip|bluray|blu-?ray|bdrip|remux|hdtv|x264|x265|h\\.?264|h\\.?265|hevc|av1|10bit|aac|ac3|eac3|ddp\\d?(?:\\.\\d)?|dts(?:-?hd)?|truehd|atmos|flac|multi|dual|proper|repack)\\b).*$");
    private static final Pattern TRAILING_YEAR = Pattern.compile(
            "^(.*?\\S)\\s*(?:\\(((?:19|20)\\d{2})\\)|[-–—:]\\s*((?:19|20)\\d{2})|\\s+((?:19|20)\\d{2}))$");

    interface LocalProbeFn {
        LocalVideo.ProbeResult probe(String shown, long durationMs, AtomicBoolean cancelled);
    }

    interface CinemetaFn {
        CinemetaHit lookup(String type, String query, int year) throws IOException, JSONException;
    }

    private final String pkg;
    private final Context context;
    private final SharedPreferences prefs;
    private final LocalProbeFn localProbeFn;
    private final CinemetaFn cinemetaFn;
    private volatile AtomicBoolean cancelFlag;

    private ParsedTitle lastParsed;
    private String lastImdb = "";
    private String lastResolvedName = "";
    private long lastDuration;
    private LocalVideo.ProbeResult lastLocalProbe;
    private List<Emby.Subtitle> lastLocalTracks = Collections.emptyList();
    private String lastLocalItemId = "";

    static final class ParsedTitle {
        final String query;
        final String fullQuery;
        final boolean bareTrailingYear;
        final int season;
        final int episode;
        final int year;

        ParsedTitle(String query, int season, int episode, int year) {
            this(query, query, false, season, episode, year);
        }

        ParsedTitle(String query, String fullQuery, boolean bareTrailingYear, int season, int episode, int year) {
            this.query = query == null ? "" : query.trim();
            this.fullQuery = (fullQuery == null || fullQuery.trim().isEmpty()) ? this.query : fullQuery.trim();
            this.bareTrailingYear = bareTrailingYear;
            this.season = season;
            this.episode = episode;
            this.year = year;
        }
    }

    GenericMediaClient(String pkg) {
        this(pkg, (Context) null, (SharedPreferences) null);
    }

    GenericMediaClient(String pkg, Context context, SharedPreferences prefs) {
        this.pkg = pkg == null ? "other" : pkg;
        this.context = context == null ? null : context.getApplicationContext();
        this.prefs = prefs;
        this.localProbeFn = (shown, dur, cancel) ->
                (this.context != null && this.prefs != null)
                        ? LocalVideo.probe(this.context, this.prefs, shown, dur, cancel)
                        : null;
        this.cinemetaFn = GenericMediaClient::lookupCinemeta;
    }

    /** Package-private constructor for JVM unit testing without network or Android Context. */
    GenericMediaClient(String pkg, LocalProbeFn localProbeFn, CinemetaFn cinemetaFn) {
        this.pkg = pkg == null ? "other" : pkg;
        this.context = null;
        this.prefs = null;
        this.localProbeFn = localProbeFn;
        this.cinemetaFn = cinemetaFn != null ? cinemetaFn : GenericMediaClient::lookupCinemeta;
    }

    private String lastLocalSig = "";
    private boolean cinemetaAttempted;
    private LocalVideo.ProbeResult preProbed;
    private String preProbedTitle;
    private List<Emby.Subtitle> preProbedTracks;
    private String preProbedSig;
    private volatile long playbackHintPositionMs;
    private volatile MkvSubtitles.ProgressListener mkvProgressListener;

    void setCancelFlag(AtomicBoolean cancelFlag) {
        this.cancelFlag = cancelFlag;
    }

    void setPlaybackHintPositionMs(long positionMs) {
        this.playbackHintPositionMs = Math.max(0L, positionMs);
    }

    void setMkvProgressListener(MkvSubtitles.ProgressListener listener) {
        this.mkvProgressListener = listener;
    }

    /**
     * Repairs legacy saved Info tracks that lack a codec by copying codec from the freshly
     * probed local tracks. Returns true if any track was updated.
     */
    boolean refreshSavedLocalTracks(Info info) {
        if (info == null || info.tracks.isEmpty() || lastLocalTracks.isEmpty()) return false;
        boolean changed = false;
        for (Emby.Subtitle saved : info.tracks) {
            if (saved == null || saved.sourceId == null) continue;
            if (saved.codec != null && !saved.codec.isEmpty()) continue;
            Emby.Subtitle fresh = findFreshLocalTrack(saved);
            if (fresh != null && fresh.codec != null && !fresh.codec.isEmpty()) {
                saved.codec = fresh.codec;
                changed = true;
            }
        }
        return changed;
    }

    private Emby.Subtitle findFreshLocalTrack(Emby.Subtitle target) {
        if (target == null || target.sourceId == null) return null;
        if ("local_side".equals(target.sourceId) && target.title != null && !target.title.isEmpty()) {
            for (Emby.Subtitle f : lastLocalTracks) {
                if ("local_side".equals(f.sourceId) && target.title.equals(f.title)) return f;
            }
        }
        for (Emby.Subtitle f : lastLocalTracks) {
            if (target.sourceId.equals(f.sourceId) && target.index == f.index) return f;
        }
        return null;
    }

    private String resolveLocalMkvCodec(Emby.Subtitle t) {
        if (t != null && t.codec != null && !t.codec.isEmpty()) return t.codec;
        Emby.Subtitle fresh = findFreshLocalTrack(t);
        if (fresh != null && fresh.codec != null && !fresh.codec.isEmpty()) return fresh.codec;
        if (t != null && lastLocalProbe != null && lastLocalProbe.embeddedTracks != null) {
            for (LocalVideo.TrackInfo ti : lastLocalProbe.embeddedTracks) {
                if (ti.trackNumber == t.index && MkvSubtitles.isSupportedCodec(ti.codecId)) {
                    return ti.codecId;
                }
            }
        }
        return "";
    }

    /**
     * Re-probes local storage and computes a fingerprint covering toggle states, matched video,
     * and every local subtitle's filename/size/mtime. Caches the probe so playing() won't double-scan.
     */
    String checkLocalSignature(String shown, long duration) {
        preProbed = null;
        preProbedTitle = shown;
        preProbedTracks = null;
        preProbedSig = null;
        boolean emb = prefs != null && prefs.getBoolean(LocalVideo.PREF_EMBEDDED, false);
        boolean side = prefs != null && prefs.getBoolean(LocalVideo.PREF_SIDECAR, false);
        StringBuilder sig = new StringBuilder();
        sig.append(emb ? "1" : "0").append(side ? "1" : "0").append("|");
        if (localProbeFn != null) {
            LocalVideo.ProbeResult probe = localProbeFn.probe(shown, duration, cancelFlag);
            preProbed = probe;
            if (probe != null && probe.matched != null) {
                String itemId = LocalVideo.localItemId(
                        probe.matched.displayName, probe.matched.sizeBytes, probe.matched.dateModifiedSec);
                List<Emby.Subtitle> tracks = buildLocalTracks(context, probe, cancelFlag, primarySubLang());
                preProbedTracks = tracks;
                sig.append(itemId);
                for (Emby.Subtitle t : tracks) {
                    sig.append("|").append(t.sourceId).append(":").append(t.index)
                            .append(":").append(t.title == null ? "" : t.title)
                            .append(":").append(t.cacheTag == null ? "" : t.cacheTag);
                }
                if (!tracks.isEmpty()) {
                    lastLocalProbe = probe;
                    lastLocalTracks = tracks;
                    lastLocalItemId = itemId;
                }
            }
        }
        lastLocalSig = sig.toString();
        preProbedSig = lastLocalSig;
        return lastLocalSig;
    }


    /**
     * Lazily queries Cinemeta for a local_ Info when online subtitle search is actually needed
     * (or manually triggered from the Current Video page). Returns true iff an IMDb ID is available.
     */
    boolean ensureOnlineMetadata(Info info) {
        if (info == null) return false;
        if (info.imdb != null && !info.imdb.isEmpty()) return true;
        if (cinemetaAttempted) return false;
        String raw = (info.title != null && !info.title.isEmpty()) ? info.title : info.name;
        ParsedTitle parsed = parseTitle(raw);
        if (parsed.query.isEmpty()) {
            cinemetaAttempted = true;
            return false;
        }
        try {
            boolean isSeries = parsed.season > 0 && parsed.episode > 0;
            String[] types = isSeries ? new String[] {"series", "movie"} : new String[] {"movie", "series"};
            CinemetaHit hit = lookupWithYearFallback(cinemetaFn, parsed, types);
            cinemetaAttempted = true;
            if (hit != null && !hit.imdb.isEmpty()) {
                info.imdb = hit.imdb;
                info.name = !hit.name.isEmpty() ? hit.name : parsed.query;
                info.originalTitle = parsed.query;
                if (isSeries) {
                    info.seriesName = info.name;
                    info.season = parsed.season;
                    info.episode = parsed.episode;
                }
                return true;
            }
        } catch (IOException ignored) {
            // Transient network failure: leave cinemetaAttempted false so a later retry can succeed.
        } catch (Exception ignored) {
            cinemetaAttempted = true;
        }
        return false;
    }

    /** Convenience helper for manual Online Subtitles lookup in MainActivity. */
    static boolean resolveCinemetaInto(Info info) {
        return new GenericMediaClient("other").ensureOnlineMetadata(info);
    }

    private String primarySubLang() {
        return prefs != null ? Lang.mainSubtitleLang(prefs) : null;
    }

    static List<Emby.Subtitle> buildLocalTracks(LocalVideo.ProbeResult probe) {
        return buildLocalTracks(null, probe, null, null);
    }

    static List<Emby.Subtitle> buildLocalTracks(Context context, LocalVideo.ProbeResult probe, AtomicBoolean cancel) {
        return buildLocalTracks(context, probe, cancel, null);
    }

    static List<Emby.Subtitle> buildLocalTracks(Context context, LocalVideo.ProbeResult probe, AtomicBoolean cancel, String primarySubLang) {
        if (probe == null || probe.matched == null) return Collections.emptyList();
        List<Emby.Subtitle> out = new ArrayList<>();
        // 1. Sidecar files first (sourceId = "local_side", index = list order, text = true)
        for (int i = 0; i < probe.sidecars.size(); i++) {
            LocalVideo.SidecarInfo s = probe.sidecars.get(i);
            Emby.Subtitle sub = new Emby.Subtitle();
            sub.sourceId = "local_side";
            sub.index = i;
            sub.text = true;
            sub.codec = s.extension;
            sub.language = s.language == null ? "" : s.language;
            sub.forced = s.forced;
            sub.title = s.fileName;
            long fSize = s.file != null ? s.file.length() : 0L;
            long fMtime = s.file != null ? s.file.lastModified() : 0L;
            sub.cacheTag = LocalVideo.sidecarFingerprint(s.fileName, fSize, fMtime);
            if (SubtitleLang.needsDetection(sub.language) && s.file != null) {
                String head = LocalVideo.readSidecarHead(s.file, 8192, s.language, primarySubLang);
                String detected = SubtitleLang.detectFromRawSubtitle(head);
                if (!detected.isEmpty()) sub.language = detected;
            }
            out.add(sub);
        }
        // 2. Embedded text subtitle tracks (MKV/WebM -> local_mkv, MP4/M4V/MOV -> local_mp4)
        for (LocalVideo.TrackInfo t : probe.embeddedTracks) {
            if (MkvSubtitles.isSupportedCodec(t.codecId)) {
                Emby.Subtitle sub = new Emby.Subtitle();
                sub.sourceId = "local_mkv";
                sub.index = t.trackNumber;
                sub.text = true;
                sub.codec = t.codecId;
                sub.language = t.language == null ? "" : t.language;
                sub.forced = t.isForced;
                sub.title = (t.name != null && !t.name.isEmpty())
                        ? t.name
                        : MkvSubtitles.shortCodecLabel(t.codecId);
                if (SubtitleLang.needsDetection(sub.language)) {
                    // Fast Cues-only head sample (never scans a full MKV without Cues)
                    String head = LocalVideo.extractMkvSubtitleHead(context, probe.matched, t.trackNumber, t.codecId, cancel);
                    String detected = SubtitleLang.detectFromRawSubtitle(head);
                    if (!detected.isEmpty()) sub.language = detected;
                }
                out.add(sub);
            } else if (Mp4Subtitles.isSupportedMime(t.codecId)) {
                Emby.Subtitle sub = new Emby.Subtitle();
                sub.sourceId = "local_mp4";
                sub.index = t.trackNumber;
                sub.text = true;
                sub.codec = t.codecId;
                sub.forced = t.isForced;
                sub.title = (t.name != null && !t.name.isEmpty())
                        ? t.name
                        : Mp4Subtitles.containerLabel(probe.matched.displayName);
                String normLang = Mp4Subtitles.normalizeLanguage(t.language);
                if (!normLang.isEmpty()) {
                    sub.language = normLang;
                } else {
                    String head = LocalVideo.extractMp4SubtitleHead(context, probe.matched, t.trackNumber, cancel);
                    sub.language = Mp4Subtitles.resolveLanguage(t.language, head);
                }
                out.add(sub);
            }
        }
        return out;
    }

    @Override public String platformId() { return "other"; }

    @Override public Emby.Playing playing(String shown, long duration, boolean lastTry) throws IOException, JSONException {
        lastLocalProbe = null;
        lastLocalTracks = Collections.emptyList();
        lastLocalItemId = "";
        lastImdb = "";
        cinemetaAttempted = false;
        lastDuration = Math.max(0, duration);

        // 1. Local subtitles first: if sidecar or MKV/WebM text tracks exist, skip Cinemeta here
        // (CaptionService.prepare() will lazily call ensureOnlineMetadata() only if online search is needed)
        if (localProbeFn != null) {
            LocalVideo.ProbeResult probe;
            List<Emby.Subtitle> reusedTracks = null;
            String reusedSig = null;
            if (preProbed != null && shown != null && shown.equals(preProbedTitle)) {
                probe = preProbed;
                reusedTracks = preProbedTracks;
                reusedSig = preProbedSig;
                preProbed = null;
                preProbedTracks = null;
                preProbedSig = null;
            } else {
                probe = localProbeFn.probe(shown, duration, cancelFlag);
            }
            if (cancelFlag != null && cancelFlag.get()) return null;
            boolean emb = prefs != null && prefs.getBoolean(LocalVideo.PREF_EMBEDDED, false);
            boolean side = prefs != null && prefs.getBoolean(LocalVideo.PREF_SIDECAR, false);
            if (probe != null && probe.matched != null) {
                List<Emby.Subtitle> localTracks = reusedTracks != null
                        ? reusedTracks
                        : buildLocalTracks(context, probe, cancelFlag, primarySubLang());
                String itemId = LocalVideo.localItemId(
                        probe.matched.displayName, probe.matched.sizeBytes, probe.matched.dateModifiedSec);
                if (reusedSig != null) {
                    lastLocalSig = reusedSig;
                } else {
                    StringBuilder sig = new StringBuilder();
                    sig.append(emb ? "1" : "0").append(side ? "1" : "0").append("|").append(itemId);
                    for (Emby.Subtitle t : localTracks) {
                        sig.append("|").append(t.sourceId).append(":").append(t.index)
                                .append(":").append(t.title == null ? "" : t.title)
                                .append(":").append(t.cacheTag == null ? "" : t.cacheTag);
                    }
                    lastLocalSig = sig.toString();
                }
                if (!localTracks.isEmpty()) {
                    lastLocalProbe = probe;
                    lastLocalTracks = localTracks;
                    lastLocalItemId = itemId;
                    if (lastDuration <= 0 && probe.matched.durationMs > 0) lastDuration = probe.matched.durationMs;
                    lastResolvedName = LocalVideo.stripVideoExtension(probe.matched.displayName);
                    Emby.Playing p = new Emby.Playing();
                    p.itemId = lastLocalItemId;
                    return p;
                }
            } else {
                lastLocalSig = (emb ? "1" : "0") + (side ? "1" : "0") + "|";
            }
        }

        // 2. Fallback: no local subtitles found -> existing Cinemeta + online subtitle flow
        ParsedTitle parsed = parseTitle(shown);
        if (parsed.query.isEmpty()) return null;
        lastParsed = parsed;
        lastResolvedName = parsed.query;

        // Privacy gate: only proceed if Cinemeta matches a real movie or series.
        // Unmatched personal/home videos return null and are never sent to other subtitle sites or AI.
        try {
            boolean isSeries = parsed.season > 0 && parsed.episode > 0;
            String[] types = isSeries ? new String[] {"series", "movie"} : new String[] {"movie", "series"};
            CinemetaHit hit = lookupWithYearFallback(cinemetaFn, parsed, types);
            if (hit != null && !hit.imdb.isEmpty()) {
                lastImdb = hit.imdb;
                if (!hit.name.isEmpty()) lastResolvedName = hit.name;
            }
        } catch (Exception ignored) {
            return null;
        }

        if (lastImdb.isEmpty()) return null;

        Emby.Playing p = new Emby.Playing();
        p.itemId = parsed.season > 0 && parsed.episode > 0
                ? lastImdb + ":" + parsed.season + ":" + parsed.episode
                : lastImdb;
        return p;
    }

    @Override public Emby.Playing recent(String shown, long duration) {
        return null;
    }

    @Override public Info info(Emby.Playing p) {
        Info out = new Info();
        out.itemId = p.itemId;
        out.duration = lastDuration;
        out.localSig = lastLocalSig;
        if (p != null && p.itemId != null && p.itemId.equals(lastLocalItemId) && !lastLocalTracks.isEmpty()) {
            out.imdb = "";
            out.name = lastResolvedName;
            out.tracks.addAll(lastLocalTracks);
            return out;
        }
        out.imdb = lastImdb;
        if (lastParsed != null) {
            out.name = lastResolvedName.isEmpty() ? lastParsed.query : lastResolvedName;
            out.originalTitle = lastParsed.query;
            if (lastParsed.season > 0 && lastParsed.episode > 0) {
                out.seriesName = out.name;
                out.season = lastParsed.season;
                out.episode = lastParsed.episode;
            }
        }
        return out;
    }

    @Override public String download(String itemId, Emby.Subtitle t) throws IOException {
        if (t != null && "local_side".equals(t.sourceId)) {
            if (lastLocalProbe == null) {
                throw new Emby.Failure(404, "Local sidecar subtitle unavailable.");
            }
            // Match by filename first so list-order changes never read the wrong file
            if (t.title != null && !t.title.isEmpty()) {
                for (LocalVideo.SidecarInfo s : lastLocalProbe.sidecars) {
                    if (t.title.equals(s.fileName)) {
                        return LocalVideo.readSidecarText(s.file, s.language, primarySubLang());
                    }
                }
            }
            if (t.index < 0 || t.index >= lastLocalProbe.sidecars.size()) {
                throw new Emby.Failure(404, "Local sidecar subtitle unavailable.");
            }
            LocalVideo.SidecarInfo fallbackSidecar = lastLocalProbe.sidecars.get(t.index);
            return LocalVideo.readSidecarText(fallbackSidecar.file, fallbackSidecar.language, primarySubLang());
        }
        if (t != null && "local_mkv".equals(t.sourceId)) {
            if (lastLocalProbe == null || lastLocalProbe.matched == null) {
                throw new Emby.Failure(404, "Local video unavailable.");
            }
            String codec = resolveLocalMkvCodec(t);
            String srt = LocalVideo.extractMkvSubtitle(context, lastLocalProbe.matched, t.index, codec,
                    playbackHintPositionMs, mkvProgressListener, cancelFlag);
            if (srt == null || srt.isEmpty()) {
                throw new Emby.Failure(404, "No embedded text subtitle cues.");
            }
            return srt;
        }
        if (t != null && "local_mp4".equals(t.sourceId)) {
            if (lastLocalProbe == null || lastLocalProbe.matched == null) {
                throw new Emby.Failure(404, "Local video unavailable.");
            }
            String srt = LocalVideo.extractMp4Subtitle(context, lastLocalProbe.matched, t.index, cancelFlag);
            if (srt == null || srt.isEmpty()) {
                throw new Emby.Failure(404, "No embedded text subtitle cues.");
            }
            return srt;
        }
        throw new Emby.Failure(404, "Online subtitles only.");
    }

    /**
     * Parses MediaSession metadata string ("DISPLAY_TITLE|TITLE|ALBUM|ARTIST|DISPLAY_SUBTITLE|")
     * from players such as Nuvio, VLC, Next Player, mpv, Just Player, mpvKt, Kazumi, AnymeX, Dartotsu.
     */
    static ParsedTitle parseTitle(String shown) {
        if (shown == null || shown.trim().isEmpty()) return new ParsedTitle("", 0, 0, 0);
        String[] parts = shown.split("\\|", -1);
        String displayTitle = part(parts, 0);
        String title = part(parts, 1);
        String album = part(parts, 2);
        String artist = part(parts, 3);
        String subtitle = part(parts, 4);

        // Prefer TITLE over DISPLAY_TITLE when identical or when DISPLAY_TITLE is blank (VLC only sets DISPLAY_TITLE in carMode)
        String primary = !title.isEmpty() ? title : displayTitle;
        if (primary.isEmpty()) primary = !album.isEmpty() ? album : artist;

        // Some anime apps (e.g. AnymeX) put "Ep 5: Title" in TITLE and the show name in ARTIST/ALBUM
        if (looksLikeEpisodeLabelOnly(primary) && (!album.isEmpty() || !artist.isEmpty())) {
            String show = !album.isEmpty() ? album : artist;
            String epPart = primary;
            primary = show;
            if (subtitle.isEmpty()) subtitle = epPart;
        }

        int season = 0, episode = 0, year = 0;
        String combined = primary + " " + artist + " " + subtitle + " " + album;

        Matcher m = SE_COLON.matcher(combined);
        if (m.find()) {
            season = parseInt(m.group(1));
            episode = parseInt(m.group(2));
        } else {
            Matcher mx = X_EP.matcher(combined);
            if (mx.find()) {
                season = parseInt(mx.group(1));
                episode = parseInt(mx.group(2));
            } else {
                Matcher me = EP_ONLY.matcher(combined);
                if (me.find()) {
                    season = 1;
                    episode = parseInt(me.group(1) != null ? me.group(1) : me.group(2));
                }
            }
        }

        // Extract year from artist/subtitle first (NuvioTV puts movie releaseYear in ARTIST)
        Matcher ym = YEAR.matcher(artist + " " + subtitle);
        if (ym.find()) {
            year = parseInt(ym.group(1));
        }

        TitleYear ty = extractTitleAndYear(primary);
        if (ty.title.isEmpty() && !displayTitle.isEmpty()) {
            ty = extractTitleAndYear(displayTitle);
        }
        if (year == 0 && ty.year > 0) {
            year = ty.year;
        }
        return new ParsedTitle(ty.title, ty.fullTitle, ty.bareTrailingYear, season, episode, year);
    }

    /** B15: For bare trailing 4-digit numbers (e.g. Wonder Woman 1984), search full title first, then stripped+year. */
    static CinemetaHit lookupWithYearFallback(CinemetaFn fn, ParsedTitle parsed, String[] types) throws IOException, JSONException {
        if (parsed.bareTrailingYear && !parsed.fullQuery.equals(parsed.query)) {
            for (String type : types) {
                CinemetaHit exact = fn.lookup(type, parsed.fullQuery, 0);
                if (exact != null && !exact.imdb.isEmpty()
                        && exact.name != null && exact.name.trim().equalsIgnoreCase(parsed.fullQuery)) {
                    return exact;
                }
            }
        }
        for (String type : types) {
            CinemetaHit hit = fn.lookup(type, parsed.query, parsed.year);
            if (hit != null && !hit.imdb.isEmpty()) return hit;
        }
        return null;
    }

    private static boolean looksLikeEpisodeLabelOnly(String s) {
        if (s == null) return false;
        String t = s.trim();
        return t.matches("(?i)^(?:ep\\.?|episode|s\\d+e\\d+|第\\s*\\d+\\s*[集話话]).*");
    }

    private static final class TitleYear {
        final String title;
        final String fullTitle;
        final boolean bareTrailingYear;
        final int year;
        TitleYear(String title, String fullTitle, boolean bareTrailingYear, int year) {
            this.title = title;
            this.fullTitle = fullTitle;
            this.bareTrailingYear = bareTrailingYear;
            this.year = year;
        }
    }

    static int maxValidReleaseYear() {
        return java.util.Calendar.getInstance().get(java.util.Calendar.YEAR) + 1;
    }


    private static TitleYear extractTitleAndYear(String raw) {
        if (raw == null) return new TitleYear("", "", false, 0);
        String s = FILE_EXT.matcher(raw.trim()).replaceFirst("");
        s = BRACKETS.matcher(s).replaceAll(" ");
        // Strip everything from S01E02 / 1x02 / release tags onward
        Matcher se = SE_COLON.matcher(s);
        if (se.find() && se.start() > 1) s = s.substring(0, se.start());
        Matcher xe = X_EP.matcher(s);
        if (xe.find() && xe.start() > 1) s = s.substring(0, xe.start());
        s = RELEASE_JUNK.matcher(s).replaceFirst("");
        s = s.replace('.', ' ').replace('_', ' ');
        s = s.replaceAll("\\s*[-–—:]\\s*$", "");
        s = s.replaceAll("\\s+", " ").trim();

        int year = 0;
        String fullTitle = s;
        boolean bareTrailing = false;
        Matcher ty = TRAILING_YEAR.matcher(s);
        if (ty.matches()) {
            String candidate = ty.group(1).replaceAll("\\s*[-–—:]\\s*$", "").trim();
            if (!candidate.isEmpty()) {
                boolean isBare = ty.group(2) == null && ty.group(3) == null && ty.group(4) != null;
                String yStr = ty.group(2) != null ? ty.group(2)
                        : (ty.group(3) != null ? ty.group(3) : ty.group(4));
                int parsedYear = parseInt(yStr);
                if (parsedYear > 0 && parsedYear <= maxValidReleaseYear()) {
                    year = parsedYear;
                    s = candidate;
                    bareTrailing = isBare;
                }
            }
        }
        return new TitleYear(s, fullTitle, bareTrailing, year);
    }

    private static String part(String[] parts, int idx) {
        return idx < parts.length && parts[idx] != null ? parts[idx].trim() : "";
    }

    private static int parseInt(String s) {
        try { return Integer.parseInt(s); } catch (Exception e) { return 0; }
    }

    static final class CinemetaHit {
        final String imdb;
        final String name;
        CinemetaHit(String imdb, String name) { this.imdb = imdb; this.name = name; }
    }

    private static CinemetaHit lookupCinemeta(String type, String query, int year) throws IOException, JSONException {
        String url = CINEMETA + type + "/top/search=" + URLEncoder.encode(query, "UTF-8") + ".json";
        byte[] bytes = getBytes(url);
        JSONObject root = new JSONObject(new String(bytes, StandardCharsets.UTF_8));
        return selectBestCinemetaHit(root.optJSONArray("metas"), query, year);
    }

    /**
     * Selects the best matching movie/series from Cinemeta search results.
     * Requires a genuine title match so home videos or unrelated filenames are rejected.
     */
    static CinemetaHit selectBestCinemetaHit(JSONArray metas, String query, int year) {
        if (metas == null || metas.length() == 0) return null;
        String qNorm = normalize(query);
        if (qNorm.isEmpty()) return null;
        java.util.Set<String> qTokens = titleTokens(query);

        CinemetaHit best = null;
        int bestScore = -1;
        for (int i = 0; i < Math.min(metas.length(), 8); i++) {
            JSONObject m = metas.optJSONObject(i);
            if (m == null) continue;
            String id = m.optString("imdb_id", m.optString("id", "")).trim();
            if (!id.matches("tt\\d+")) continue;
            String name = m.optString("name", "").trim();
            String release = m.optString("releaseInfo", "");
            String nNorm = normalize(name);
            if (nNorm.isEmpty()) continue;

            int titleScore = 0;
            if (nNorm.equals(qNorm)) {
                titleScore = 100;
            } else if ((nNorm.contains(qNorm) || qNorm.contains(nNorm))
                    && Math.min(nNorm.length(), qNorm.length()) >= 4
                    && Math.min(nNorm.length(), qNorm.length()) * 10 >= Math.max(nNorm.length(), qNorm.length()) * 6) {
                titleScore = 65;
            } else if (!qTokens.isEmpty()) {
                java.util.Set<String> nTokens = titleTokens(name);
                if (!nTokens.isEmpty()) {
                    int overlap = 0;
                    for (String t : qTokens) if (nTokens.contains(t)) overlap++;
                    if (overlap > 0
                            && overlap * 4 >= qTokens.size() * 3
                            && overlap * 5 >= nTokens.size() * 3) {
                        titleScore = 55;
                    }
                }
            }
            if (titleScore == 0) continue;

            int score = titleScore;
            if (year > 0 && release.contains(String.valueOf(year))) score += 40;
            score += Math.max(0, 10 - i);
            if (score > bestScore) {
                bestScore = score;
                best = new CinemetaHit(id, name);
            }
        }
        return best;
    }

    private static String normalize(String s) {
        return s == null ? "" : s.toLowerCase(Locale.ROOT).replaceAll("[^\\p{L}\\p{N}]+", "");
    }

    private static java.util.Set<String> titleTokens(String s) {
        java.util.Set<String> out = new java.util.LinkedHashSet<>();
        if (s == null) return out;
        for (String part : s.toLowerCase(Locale.ROOT).split("[^\\p{L}\\p{N}]+")) {
            if (!part.isEmpty()) out.add(part);
        }
        return out;
    }

    private static byte[] getBytes(String rawUrl) throws IOException {
        HttpURLConnection c = (HttpURLConnection) new URL(rawUrl).openConnection();
        try {
            c.setInstanceFollowRedirects(true);
            c.setConnectTimeout(6000);
            c.setReadTimeout(8000);
            c.setRequestProperty("User-Agent", UA);
            c.setRequestProperty("Connection", "close");
            int code = c.getResponseCode();
            if (code < 200 || code >= 300) throw new IOException("HTTP " + code);
            try (InputStream in = c.getInputStream()) {
                ByteArrayOutputStream out = new ByteArrayOutputStream();
                byte[] buf = new byte[8192];
                for (int n; (n = in.read(buf)) > 0; ) {
                    out.write(buf, 0, n);
                    if (out.size() > MAX_BYTES) throw new IOException("Cinemeta response too large");
                }
                return out.toByteArray();
            }
        } finally {
            c.disconnect();
        }
    }
}
