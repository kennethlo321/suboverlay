package com.suboverlay;

import android.media.session.PlaybackState;
import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.Test;

import static org.junit.Assert.*;

/**
 * Unit tests for the 5 Step-3 follow-up fixes:
 * 1. Multi-player MediaSession monitoring, priority & foreground tie-breaking, Jellyfin STATE_NONE preservation.
 * 2. Local + Online source priority modes (auto / online_first / ai_first) & lazy Cinemeta gate.
 * 3. Sidecar cache invalidation (name/size/mtime), stable manual selection, and local signature re-check.
 * 4. Automatic language detection for unlabeled / "und" subtitles (all 19 languages + short-text guard).
 * 5. Home video AI prompt privacy (no title or filename leaked when Cinemeta is unmatched).
 */
public class Step3FixesTest {

    // --- 1. Multi-player MediaSession Selection ---

    @Test
    public void backgroundJellyfinStateNoneYieldsToJustPlayerPlaying() {
        // Step A: Jellyfin in background (STATE_NONE), Just Player just opened in foreground (STATE_NONE)
        List<CaptionService.SessionCandidate> beforePlay = Arrays.asList(
                new CaptionService.SessionCandidate("org.jellyfin.androidtv", PlaybackState.STATE_NONE, false),
                new CaptionService.SessionCandidate("com.brouken.player", PlaybackState.STATE_NONE, true)
        );
        assertEquals(1, CaptionService.selectBestSessionIndex(beforePlay));

        // Step B: Just Player starts playing (even without foreground UsageStats permission)
        List<CaptionService.SessionCandidate> justPlaying = Arrays.asList(
                new CaptionService.SessionCandidate("org.jellyfin.androidtv", PlaybackState.STATE_NONE, false),
                new CaptionService.SessionCandidate("com.brouken.player", PlaybackState.STATE_PLAYING, false)
        );
        assertEquals(1, CaptionService.selectBestSessionIndex(justPlaying));
        // Jellyfin (index 0) must NOT treat Just Player's audio as Jellyfin playing
        assertTrue(CaptionService.hasOtherActivePlayer(justPlaying, 0));
    }

    @Test
    public void jellyfinAloneWithStateNonePreservesExistingFallback() {
        List<CaptionService.SessionCandidate> onlyJellyfin = Collections.singletonList(
                new CaptionService.SessionCandidate("org.jellyfin.androidtv", PlaybackState.STATE_NONE, true)
        );
        assertEquals(0, CaptionService.selectBestSessionIndex(onlyJellyfin));
        assertFalse(CaptionService.hasOtherActivePlayer(onlyJellyfin, 0));
    }

    @Test
    public void sessionPriorityOrderAndForegroundTieBreak() {
        List<CaptionService.SessionCandidate> mixed = Arrays.asList(
                new CaptionService.SessionCandidate("a.none", PlaybackState.STATE_NONE, true),
                new CaptionService.SessionCandidate("b.paused", PlaybackState.STATE_PAUSED, true),
                new CaptionService.SessionCandidate("c.buffering", PlaybackState.STATE_BUFFERING, false),
                new CaptionService.SessionCandidate("d.playing", PlaybackState.STATE_PLAYING, false)
        );
        assertEquals(3, CaptionService.selectBestSessionIndex(mixed));

        List<CaptionService.SessionCandidate> noPlaying = Arrays.asList(
                new CaptionService.SessionCandidate("a.paused", PlaybackState.STATE_PAUSED, true),
                new CaptionService.SessionCandidate("b.buffering", PlaybackState.STATE_BUFFERING, false)
        );
        assertEquals(1, CaptionService.selectBestSessionIndex(noPlaying));

        List<CaptionService.SessionCandidate> twoPaused = Arrays.asList(
                new CaptionService.SessionCandidate("a.bg", PlaybackState.STATE_PAUSED, false),
                new CaptionService.SessionCandidate("b.fg", PlaybackState.STATE_PAUSED, true)
        );
        assertEquals(1, CaptionService.selectBestSessionIndex(twoPaused));
    }

    // --- 2. Source Priority Modes & Lazy Cinemeta Gate ---

    @Test
    public void sourcePriorityMatrixCoversAutoOnlineFirstAndAiFirst() {
        // AUTO: local has main lang -> do NOT search online; lacks main lang -> search online
        assertFalse(CaptionService.shouldTryOnlineBeforeLocal("auto", true, true, true, true, false, false));
        assertFalse(CaptionService.shouldTryOnlineBeforeLocal("auto", true, true, true, false, false, false));
        assertTrue(CaptionService.shouldTryOnlineBeforeLocal("auto", true, false, true, true, false, false));
        assertTrue(CaptionService.shouldTryOnlineBeforeLocal("auto", true, false, true, false, false, false));

        // ONLINE_FIRST: always search online first (unless mainLang is "src" or manual pick)
        assertTrue(CaptionService.shouldTryOnlineBeforeLocal("online_first", true, true, true, true, false, false));
        assertTrue(CaptionService.shouldTryOnlineBeforeLocal("online_first", true, false, true, false, false, false));
        assertFalse(CaptionService.shouldTryOnlineBeforeLocal("online_first", true, false, true, false, true, false));
        assertFalse(CaptionService.shouldTryOnlineBeforeLocal("online_first", true, false, true, false, false, true));

        // AI_FIRST: with AI key & local track -> translate directly (no online); without AI key -> behave like AUTO
        assertFalse(CaptionService.shouldTryOnlineBeforeLocal("ai_first", true, false, true, true, false, false));
        assertFalse(CaptionService.shouldTryOnlineBeforeLocal("ai_first", true, true, true, false, false, false));
        assertTrue(CaptionService.shouldTryOnlineBeforeLocal("ai_first", true, false, true, false, false, false));
    }

    @Test
    public void lazyCinemetaLookupOnlyRunsWhenNeededAndHandlesMissSafely() throws Exception {
        File tmpDir = Files.createTempDirectory("suboverlay_fix2").toFile();
        File enSrt = new File(tmpDir, "Inception.en.srt");
        try {
            Files.write(enSrt.toPath(), "1\n00:00:01,000 --> 00:00:03,000\nWe need to go deeper.\n".getBytes(StandardCharsets.UTF_8));
            LocalVideo.VideoCandidate vid = new LocalVideo.VideoCandidate(
                    "Inception.2010.mkv", "Inception", 8_880_000L, 1_000_000L, 1_700_000_000L,
                    new File(tmpDir, "Inception.2010.mkv").getAbsolutePath(), null, LocalVideo.Source.DIRECT_SCAN);
            LocalVideo.SidecarInfo sc = new LocalVideo.SidecarInfo("Inception.en.srt", "srt", "en", false, enSrt);
            LocalVideo.ProbeResult probe = new LocalVideo.ProbeResult(
                    vid, null, 0L, Collections.emptyList(), Collections.singletonList(sc));

            // Case A: Cinemeta matches when lazily requested (e.g. mainLang = zh-TW, local only has en)
            AtomicInteger cinemetaCalls = new AtomicInteger(0);
            GenericMediaClient clientHit = new GenericMediaClient(
                    "com.brouken.player",
                    (shown, dur, cancel) -> probe,
                    (type, q, y) -> {
                        cinemetaCalls.incrementAndGet();
                        return new GenericMediaClient.CinemetaHit("tt1375666", "Inception");
                    });
            Emby.Playing playing = clientHit.playing("Inception (2010)", 8_880_000L, false);
            assertNotNull(playing);
            assertTrue(playing.itemId.startsWith("local_"));
            assertEquals("playing() must NOT call Cinemeta when local subtitles exist", 0, cinemetaCalls.get());

            Info info = clientHit.info(playing);
            info.title = "Inception (2010)";
            assertEquals("", info.imdb);
            assertTrue(clientHit.ensureOnlineMetadata(info));
            assertEquals(1, cinemetaCalls.get());
            assertEquals("tt1375666", info.imdb);

            // Case B: Home video -> Cinemeta returns null -> imdb remains "" (no subtitle sites called)
            AtomicInteger missCalls = new AtomicInteger(0);
            GenericMediaClient clientMiss = new GenericMediaClient(
                    "com.brouken.player",
                    (shown, dur, cancel) -> probe,
                    (type, q, y) -> {
                        missCalls.incrementAndGet();
                        return null;
                    });
            Emby.Playing pHome = clientMiss.playing("Family_Trip_2026.mkv", 600_000L, false);
            Info homeInfo = clientMiss.info(pHome);
            homeInfo.title = "Family_Trip_2026.mkv";
            assertFalse(clientMiss.ensureOnlineMetadata(homeInfo));
            assertEquals("", homeInfo.imdb);
            assertTrue(missCalls.get() > 0);
        } finally {
            enSrt.delete();
            tmpDir.delete();
        }
    }

    // --- 3. Cache Invalidation, Signature Re-check & Stable Manual Selection ---

    @Test
    public void sidecarModificationChangesCacheNameAndNewSidecarChangesSignature() throws Exception {
        File tmpDir = Files.createTempDirectory("suboverlay_fix3").toFile();
        File srt1 = new File(tmpDir, "Movie.srt");
        File srt2 = new File(tmpDir, "Movie.zh-TW.srt");
        try {
            Files.write(srt1.toPath(), "1\n00:00:01,000 --> 00:00:03,000\nOriginal version\n".getBytes(StandardCharsets.UTF_8));
            LocalVideo.VideoCandidate vid = new LocalVideo.VideoCandidate(
                    "Movie.mkv", "Movie", 120_000L, 50_000_000L, 1_700_000_000L,
                    new File(tmpDir, "Movie.mkv").getAbsolutePath(), null, LocalVideo.Source.DIRECT_SCAN);

            LocalVideo.ProbeResult probe1 = new LocalVideo.ProbeResult(
                    vid, null, 0L, Collections.emptyList(),
                    Collections.singletonList(new LocalVideo.SidecarInfo("Movie.srt", "srt", "", false, srt1)));
            List<Emby.Subtitle> tracks1 = GenericMediaClient.buildLocalTracks(probe1);
            Info info = new Info();
            info.itemId = "local_abcdef0123456789";
            String cacheBefore = CaptionService.trackCacheName(info, tracks1.get(0));

            // Modify content + size + mtime
            Files.write(srt1.toPath(), "1\n00:00:01,000 --> 00:00:03,000\nUpdated subtitle text with more characters!\n".getBytes(StandardCharsets.UTF_8));
            srt1.setLastModified(srt1.lastModified() + 5000L);

            List<Emby.Subtitle> tracks2 = GenericMediaClient.buildLocalTracks(probe1);
            String cacheAfter = CaptionService.trackCacheName(info, tracks2.get(0));
            assertNotEquals("Editing sidecar must produce a new cache filename", cacheBefore, cacheAfter);

            // Adding a second sidecar changes checkLocalSignature() for the same title
            LocalVideo.ProbeResult[] holder = { probe1 };
            GenericMediaClient gc = new GenericMediaClient("org.videolan.vlc", (s, d, c) -> holder[0], null);
            String sigBefore = gc.checkLocalSignature("Movie", 120_000L);

            Files.write(srt2.toPath(), "1\n00:00:01,000 --> 00:00:03,000\n繁體中文字幕\n".getBytes(StandardCharsets.UTF_8));
            holder[0] = new LocalVideo.ProbeResult(
                    vid, null, 0L, Collections.emptyList(),
                    Arrays.asList(
                            new LocalVideo.SidecarInfo("Movie.zh-TW.srt", "srt", "zh-TW", false, srt2),
                            new LocalVideo.SidecarInfo("Movie.srt", "srt", "", false, srt1)
                    ));
            String sigAfter = gc.checkLocalSignature("Movie", 120_000L);
            assertNotEquals("Adding a sidecar must change localSig so find() rebuilds Info", sigBefore, sigAfter);
        } finally {
            srt1.delete();
            srt2.delete();
            tmpDir.delete();
        }
    }

    @Test
    public void manualSidecarSelectionSurvivesListOrderChange() {
        Emby.Subtitle newFirst = new Emby.Subtitle();
        newFirst.sourceId = "local_side";
        newFirst.index = 0;
        newFirst.text = true;
        newFirst.language = "zh-TW";
        newFirst.title = "Movie.zh-TW.srt";

        Emby.Subtitle shiftedPick = new Emby.Subtitle();
        shiftedPick.sourceId = "local_side";
        shiftedPick.index = 1; // Previously index 0!
        shiftedPick.text = true;
        shiftedPick.language = "en";
        shiftedPick.title = "Movie.en.srt";

        Emby.Subtitle matched = Pick.again(
                Arrays.asList(newFirst, shiftedPick), true, "local_side", 0, "en", "Movie.en.srt");
        assertSame("Manual sidecar pick must match by filename even when index shifted", shiftedPick, matched);
    }

    // --- 4. Language Detection (all 19 supported languages + short text guard) ---

    @Test
    public void languageDetectionCoversAllSupportedLanguagesAndShortGuard() {
        // Script-based languages
        assertEquals("zh", SubtitleLang.detect("我們今天晚上一起去吃飯吧，順便討論明天的計畫。"));
        assertEquals("ja", SubtitleLang.detect("おはようございます。今日はとてもいい天気ですね。"));
        assertEquals("ko", SubtitleLang.detect("안녕하세요. 오늘 시간이 있으면 같이 저녁 먹을까요?"));
        assertEquals("th", SubtitleLang.detect("สวัสดีครับ วันนี้อากาศดีมากเลย เราไปเดินเล่นกันไหม"));
        assertEquals("hi", SubtitleLang.detect("नमस्ते, आज मौसम बहुत अच्छा है। क्या हम बाहर चलें?"));
        assertEquals("ru", SubtitleLang.detect("Привет, как твои дела? Мы должны успеть на поезд сегодня."));
        assertEquals("uk", SubtitleLang.detect("Привіт, як твої справи? Їхати потрібно сьогодні вранці, є новини."));

        // Latin-script languages
        assertEquals("en", SubtitleLang.detect("What are you doing here? I don't think we have enough time for this."));
        assertEquals("es", SubtitleLang.detect("¿Qué estás haciendo aquí? Creo que tenemos que salir ahora mismo, pero espera."));
        assertEquals("fr", SubtitleLang.detect("Qu'est-ce que vous faites ici ? Je ne suis pas sûr que nous avons le temps."));
        assertEquals("de", SubtitleLang.detect("Was machst du hier? Ich glaube nicht, dass wir genug Zeit dafür haben, Straße."));
        assertEquals("it", SubtitleLang.detect("Che cosa stai facendo qui? Non penso che abbiamo molto tempo per questo, grazie."));
        assertEquals("nl", SubtitleLang.detect("Wat doe je hier? Ik denk niet dat wij genoeg tijd hebben voor dit alles."));
        assertEquals("pl", SubtitleLang.detect("Co ty tutaj robisz? Nie wiem, czy mamy jeszcze czas, żeby tam pójść."));
        assertEquals("pt", SubtitleLang.detect("O que você está fazendo aqui? Não acho que temos muito tempo para isso."));
        assertEquals("cs", SubtitleLang.detect("Co tady děláš? Myslím, že už nemáme moc času, protože musíme jít."));
        assertEquals("tr", SubtitleLang.detect("Burada ne yapıyorsun? Bunun için çok fazla zamanımız olduğunu sanmıyorum."));
        assertEquals("vi", SubtitleLang.detect("Bạn đang làm gì ở đây vậy? Tôi không nghĩ chúng ta có đủ thời gian đâu."));
        assertEquals("id", SubtitleLang.detect("Apa yang kamu lakukan di sini? Saya tidak yakin kita punya cukup waktu untuk ini."));

        // Short / ambiguous text must stay unknown ("")
        assertEquals("", SubtitleLang.detect("OK"));
        assertEquals("", SubtitleLang.detect("Hi!"));
        assertEquals("", SubtitleLang.detect("12345"));
        assertEquals("", SubtitleLang.detect("Oh no"));
    }

    @Test
    public void unlabeledEnglishSidecarIsDetectedBeforeSelection() throws Exception {
        File tmpDir = Files.createTempDirectory("suboverlay_fix4").toFile();
        File unlabeled = new File(tmpDir, "Movie.srt");
        try {
            String content = "1\n00:00:01,000 --> 00:00:04,000\nWhat are you doing here?\n\n"
                    + "2\n00:00:05,000 --> 00:00:08,000\nI don't think we have enough time for this.\n";
            Files.write(unlabeled.toPath(), content.getBytes(StandardCharsets.UTF_8));

            LocalVideo.VideoCandidate vid = new LocalVideo.VideoCandidate(
                    "Movie.mkv", "Movie", 120_000L, 10_000_000L, 1_700_000_000L,
                    new File(tmpDir, "Movie.mkv").getAbsolutePath(), null, LocalVideo.Source.DIRECT_SCAN);
            LocalVideo.SidecarInfo sc = new LocalVideo.SidecarInfo("Movie.srt", "srt", "", false, unlabeled);
            LocalVideo.ProbeResult probe = new LocalVideo.ProbeResult(
                    vid, null, 0L, Collections.emptyList(), Collections.singletonList(sc));

            List<Emby.Subtitle> tracks = GenericMediaClient.buildLocalTracks(probe);
            assertEquals(1, tracks.size());
            assertEquals("en", tracks.get(0).language);
        } finally {
            unlabeled.delete();
            tmpDir.delete();
        }
    }

    // --- 5. Home Video AI Prompt Privacy ---

    @Test
    public void homeVideoAiPromptOmitsTitleAndFilename() throws Exception {
        Info home = new Info();
        home.itemId = "local_1234567890abcdef";
        home.title = "My_Private_Family_Wedding_2026.mkv";
        home.name = "My_Private_Family_Wedding_2026";
        home.imdb = ""; // Unmatched by Cinemeta

        String show = CaptionService.aiShowTitle(home);
        assertEquals("", show);

        String json = AiClient.buildInputJson(
                show, Collections.emptyList(), 0,
                Collections.singletonList("Hello everyone!"), Collections.emptyList());
        assertFalse("AI prompt must NOT contain 'show' key for home videos", json.contains("\"show\""));
        assertFalse("AI prompt must NOT contain filename or title", json.contains("Wedding"));
        assertTrue("AI prompt must still contain subtitle dialogue", json.contains("Hello everyone!"));

        // Contrast: Cinemeta-matched local movie uses official name, not raw filename
        Info movie = new Info();
        movie.itemId = "local_fedcba0987654321";
        movie.title = "Inception.2010.1080p.BluRay.mkv";
        movie.name = "Inception";
        movie.imdb = "tt1375666";
        assertEquals("Inception", CaptionService.aiShowTitle(movie));
    }
}
