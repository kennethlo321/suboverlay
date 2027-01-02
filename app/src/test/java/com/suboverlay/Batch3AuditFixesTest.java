package com.suboverlay;

import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static org.junit.Assert.*;

/**
 * Unit tests for 1.1.4 pre-release batch 3 fixes:
 * 1. Year-in-title matching in Stremio and Plex (Wonder Woman 1984, Blade Runner 2049, 2012, 1917, Dune 1984 vs 2021).
 * 2. AiClient audio-language confidence distinction (confirmed vs conditional restore prompts & cache compatibility).
 * 3. Traditional Chinese Taiwan conversion fixes (着->著, 里->裡, 沖/衝, 只/隻, 復合/複合, 回復/回覆, and Taiwan word fixes).
 */
public class Batch3AuditFixesTest {

    // ===== Item 1: Year-in-title matching =====

    @Test
    public void stremioMatchesMoviesWhoseTitleContainsYear() {
        long now = 1_700_000_000_000L;
        List<Stremio.LibraryEntry> lib = Arrays.asList(
                new Stremio.LibraryEntry("tt7126948", "Wonder Woman 1984", "", "movie", 2020, now, 0L),
                new Stremio.LibraryEntry("tt0451279", "Wonder Woman", "", "movie", 2017, now - 1000, 0L),
                new Stremio.LibraryEntry("tt1856101", "Blade Runner 2049", "", "movie", 2017, now, 0L),
                new Stremio.LibraryEntry("tt0072856", "Death Race 2000", "", "movie", 1975, now, 0L),
                new Stremio.LibraryEntry("tt1190080", "2012", "", "movie", 2009, now, 0L),
                new Stremio.LibraryEntry("tt8579674", "1917", "", "movie", 2019, now, 0L)
        );

        Stremio.LibraryEntry ww84 = Stremio.matchLibraryEntry(lib, "Wonder Woman 1984", 0L, true, now);
        assertNotNull("Wonder Woman 1984 must not be excluded by year 1984 != 2020", ww84);
        assertEquals("tt7126948", ww84.id);

        Stremio.LibraryEntry br2049 = Stremio.matchLibraryEntry(lib, "Blade Runner 2049", 0L, true, now);
        assertNotNull("Blade Runner 2049 must match", br2049);
        assertEquals("tt1856101", br2049.id);

        Stremio.LibraryEntry dr2000 = Stremio.matchLibraryEntry(lib, "Death Race 2000", 0L, true, now);
        assertNotNull("Death Race 2000 must match", dr2000);
        assertEquals("tt0072856", dr2000.id);

        Stremio.LibraryEntry m2012 = Stremio.matchLibraryEntry(lib, "2012", 0L, true, now);
        assertNotNull("2012 must match", m2012);
        assertEquals("tt1190080", m2012.id);

        Stremio.LibraryEntry m1917 = Stremio.matchLibraryEntry(lib, "1917", 0L, true, now);
        assertNotNull("1917 must match", m1917);
        assertEquals("tt8579674", m1917.id);
    }

    @Test
    public void stremioStillDisambiguatesDune1984AndDune2021() {
        long now = 1_700_000_000_000L;
        List<Stremio.LibraryEntry> lib = Arrays.asList(
                new Stremio.LibraryEntry("tt0087182", "Dune", "", "movie", 1984, now, 0L),
                new Stremio.LibraryEntry("tt1160419", "Dune", "", "movie", 2021, now, 0L)
        );

        Stremio.LibraryEntry d1984 = Stremio.matchLibraryEntry(lib, "Dune 1984", 0L, true, now);
        assertNotNull(d1984);
        assertEquals("tt0087182", d1984.id);

        Stremio.LibraryEntry d2021 = Stremio.matchLibraryEntry(lib, "Dune 2021", 0L, true, now);
        assertNotNull(d2021);
        assertEquals("tt1160419", d2021.id);
    }

    @Test
    public void plexPrefersFullTitleWithYearOverBaseTitleAndDisambiguatesDune() throws Exception {
        JSONArray wwList = new JSONArray()
                .put(new JSONObject()
                        .put("ratingKey", "100")
                        .put("type", "movie")
                        .put("title", "Wonder Woman")
                        .put("year", 2017)
                        .put("guid", "plex://movie/ww2017"))
                .put(new JSONObject()
                        .put("ratingKey", "101")
                        .put("type", "movie")
                        .put("title", "Wonder Woman 1984")
                        .put("year", 2020)
                        .put("guid", "plex://movie/ww1984"));

        Emby.Playing ww84 = Plex.matchStrictCatalog(wwList, "Wonder Woman 1984", 0L);
        assertNotNull("Plex must match Wonder Woman 1984 even when Wonder Woman is also returned", ww84);
        assertEquals("101", ww84.itemId);

        JSONArray duneList = new JSONArray()
                .put(new JSONObject()
                        .put("ratingKey", "201")
                        .put("type", "movie")
                        .put("title", "Dune")
                        .put("year", 1984)
                        .put("guid", "plex://movie/dune1984"))
                .put(new JSONObject()
                        .put("ratingKey", "202")
                        .put("type", "movie")
                        .put("title", "Dune")
                        .put("year", 2021)
                        .put("guid", "plex://movie/dune2021"));

        Emby.Playing d1984 = Plex.matchStrictCatalog(duneList, "Dune 1984", 0L);
        assertNotNull(d1984);
        assertEquals("201", d1984.itemId);

        Emby.Playing d2021 = Plex.matchStrictCatalog(duneList, "Dune 2021", 0L);
        assertNotNull(d2021);
        assertEquals("202", d2021.itemId);
    }

    // ===== Item 2: AiClient audio-language confidence & cache separation =====

    @Test
    public void aiClientDistinguishesConfirmedAndLocalizedTitleInference() {
        AiClient.AudioLangInference fromAudio = AiClient.inferAudioLanguageWithConfidence("zh", "", "Avengers", "", "");
        assertEquals("zh", fromAudio.language);
        assertTrue("Explicit audio track language must be confident", fromAudio.confident);
        assertEquals(AiClient.RestoreMode.CONFIRMED,
                AiClient.resolveRestoreMode(fromAudio.language, fromAudio.confident, "zh-TW"));

        AiClient.AudioLangInference fromOrig = AiClient.inferAudioLanguageWithConfidence("", "甄嬛傳", "Empresses in the Palace", "", "");
        assertEquals("zh", fromOrig.language);
        assertTrue("Original title script must be confident", fromOrig.confident);
        assertEquals(AiClient.RestoreMode.CONFIRMED,
                AiClient.resolveRestoreMode(fromOrig.language, fromOrig.confident, "zh-TW"));

        AiClient.AudioLangInference localizedZh = AiClient.inferAudioLanguageWithConfidence("", "", "復仇者聯盟", "", "復仇者聯盟");
        assertEquals("zh", localizedZh.language);
        assertFalse("Localized Chinese title without audio/originalTitle must not be confident", localizedZh.confident);
        assertEquals(AiClient.RestoreMode.CONDITIONAL,
                AiClient.resolveRestoreMode(localizedZh.language, localizedZh.confident, "zh-TW"));

        AiClient.AudioLangInference localizedJa = AiClient.inferAudioLanguageWithConfidence("", "", "アベンジャーズ", "", "");
        assertEquals("ja", localizedJa.language);
        assertFalse("Localized Japanese title without audio/originalTitle must not be confident", localizedJa.confident);
        assertEquals(AiClient.RestoreMode.CONDITIONAL,
                AiClient.resolveRestoreMode(localizedJa.language, localizedJa.confident, "ja"));

        AiClient.AudioLangInference localizedKo = AiClient.inferAudioLanguageWithConfidence("", "", "어벤져스", "", "");
        assertEquals("ko", localizedKo.language);
        assertFalse("Localized Korean title without audio/originalTitle must not be confident", localizedKo.confident);
        assertEquals(AiClient.RestoreMode.CONDITIONAL,
                AiClient.resolveRestoreMode(localizedKo.language, localizedKo.confident, "ko"));
    }

    @Test
    public void conditionalAndConfirmedPromptsDifferForAllSupportedLanguages() {
        for (String lang : new String[] { "zh-TW", "zh-CN", "ja", "ko", "fr" }) {
            String none = AiClient.promptFor(lang, true, AiClient.RestoreMode.NONE);
            String confirmed = AiClient.promptFor(lang, true, AiClient.RestoreMode.CONFIRMED);
            String conditional = AiClient.promptFor(lang, true, AiClient.RestoreMode.CONDITIONAL);
            assertNotEquals("Confirmed prompt must differ from base for " + lang, none, confirmed);
            assertNotEquals("Conditional prompt must differ from base for " + lang, none, conditional);
            assertNotEquals("Conditional prompt must differ from confirmed for " + lang, confirmed, conditional);
        }
    }

    @Test
    public void translatorCacheSeparatesConfirmedAndConditionalRestoreModes() throws Exception {
        JSONObject confirmedCache = new JSONObject().put("restoreMode", "confirmed").put("restore", true);
        JSONObject conditionalCache = new JSONObject().put("restoreMode", "conditional").put("restore", true);
        JSONObject noneCache = new JSONObject().put("restoreMode", "none").put("restore", false);
        JSONObject legacyRestored = new JSONObject().put("restore", true);
        JSONObject legacyNormal = new JSONObject().put("restore", false);

        assertTrue(Translator.isCacheCompatible(confirmedCache, AiClient.RestoreMode.CONFIRMED));
        assertFalse(Translator.isCacheCompatible(confirmedCache, AiClient.RestoreMode.CONDITIONAL));
        assertTrue(Translator.isCacheCompatible(confirmedCache, AiClient.RestoreMode.NONE));

        assertTrue(Translator.isCacheCompatible(conditionalCache, AiClient.RestoreMode.CONDITIONAL));
        assertFalse(Translator.isCacheCompatible(conditionalCache, AiClient.RestoreMode.CONFIRMED));
        assertTrue(Translator.isCacheCompatible(conditionalCache, AiClient.RestoreMode.NONE));

        assertTrue(Translator.isCacheCompatible(noneCache, AiClient.RestoreMode.NONE));
        assertFalse(Translator.isCacheCompatible(noneCache, AiClient.RestoreMode.CONFIRMED));
        assertFalse(Translator.isCacheCompatible(noneCache, AiClient.RestoreMode.CONDITIONAL));

        // Legacy caches: restore=true matches CONFIRMED, NONE accepts any cache; neither silently reuses for CONDITIONAL
        assertTrue(Translator.isCacheCompatible(legacyRestored, AiClient.RestoreMode.CONFIRMED));
        assertFalse(Translator.isCacheCompatible(legacyRestored, AiClient.RestoreMode.CONDITIONAL));
        assertTrue(Translator.isCacheCompatible(legacyRestored, AiClient.RestoreMode.NONE));
        assertTrue(Translator.isCacheCompatible(legacyNormal, AiClient.RestoreMode.NONE));
        assertFalse(Translator.isCacheCompatible(legacyNormal, AiClient.RestoreMode.CONFIRMED));
        assertFalse(Translator.isCacheCompatible(legacyNormal, AiClient.RestoreMode.CONDITIONAL));
    }

    // ===== Item 3: Traditional.java Taiwan Traditional fixes =====

    @Test
    public void traditional3aConvertsZheToZhuAlways() {
        assertEquals("看著她", Traditional.fixConvertedPhrases("看着她"));
        assertEquals("穿著外套", Traditional.fixConvertedPhrases("穿着外套"));
        assertEquals("睡著了", Traditional.fixConvertedPhrases("睡着了"));
        assertEquals("著火了", Traditional.fixConvertedPhrases("着火了"));
        assertEquals("別著急", Traditional.fixConvertedPhrases("別着急"));
        assertEquals("保持沉著", Traditional.fixConvertedPhrases("保持沈着"));
        assertEquals("保持沉著", Traditional.fixConvertedPhrases("保持沉着"));
        assertEquals("安全著陸", Traditional.fixConvertedPhrases("安全着陸"));
        assertEquals("繫著安全帶", Traditional.fixConvertedPhrases("系着安全帶"));
    }

    @Test
    public void traditional3bConvertsLocativeLiWhilePreservingDistanceAndForeignNames() {
        String[][] positive = {
                { "教室里很安靜", "教室裡很安靜" },
                { "在辦公室里加班", "在辦公室裡加班" },
                { "回宿舍里拿東西", "回宿舍裡拿東西" },
                { "鑰匙留在車里", "鑰匙留在車裡" },
                { "監獄里很冷", "監獄裡很冷" },
                { "學校里很多人", "學校裡很多人" },
                { "房間里沒人", "房間裡沒人" },
                { "資料在電腦里", "資料在電腦裡" },
                { "錢包在包里", "錢包在包裡" },
                { "他在醫院里", "他在醫院裡" },
                { "店里打折", "店裡打折" },
                { "浴室里有人", "浴室裡有人" },
                { "冰箱里有牛奶", "冰箱裡有牛奶" },
                { "手機里存著照片", "手機裡存著照片" },
                { "森林里迷路了", "森林裡迷路了" },
                { "這個世界里", "這個世界裡" },
                { "故事里的主角", "故事裡的主角" },
                { "生活里的小事", "生活裡的小事" },
                { "記憶里的畫面", "記憶裡的畫面" },
                { "腦海里浮現", "腦海裡浮現" },
                { "血液里的秘密", "血液裡的秘密" },
                { "人群里找到他", "人群裡找到他" },
                { "名單里有你", "名單裡有你" },
                { "照片里的人", "照片裡的人" },
                { "游戲里的道具", "遊戲裡的道具" },
                { "海里有魚", "海裡有魚" }
        };
        for (String[] tc : positive) {
            assertEquals("Locative 里 must become 裡: " + tc[0], tc[1], Traditional.fixConvertedPhrases(tc[0]));
        }

        String[] negative = {
                "距離十公里",
                "開了五英里",
                "距離海岸3海里",
                "航行十海里",
                "千里之外",
                "十里長街",
                "新的里程碑",
                "回到故里",
                "敦親睦鄰里",
                "造福鄉里",
                "去找里長",
                "飛往里約熱內盧",
                "法國里昂",
                "葡萄牙里斯本",
                "哈里波特",
                "克里斯來了",
                "西西里島",
                "佛羅里達州",
                "新德里",
                "阿里山",
                "特里和加里",
                "馬里共和國",
                "車里雅賓斯克"
        };
        for (String s : negative) {
            assertEquals("Non-locative 里 must remain unchanged: " + s, s, Traditional.fixConvertedPhrases(s));
        }
    }

    @Test
    public void traditional3cDistinguishesChongWaterAndChongCharge() {
        String[][] toWaterChong = {
                { "去衝水", "去沖水" },
                { "先衝澡", "先沖澡" },
                { "剛衝了個澡", "剛沖了個澡" },
                { "去衝涼", "去沖涼" },
                { "幫我衝咖啡", "幫我沖咖啡" },
                { "給客人衝茶", "給客人沖茶" },
                { "用熱水衝泡", "用熱水沖泡" },
                { "記得衝廁所", "記得沖廁所" },
                { "用清水衝洗", "用清水沖洗" },
                { "忘了衝馬桶", "忘了沖馬桶" },
                { "味道被衝淡了", "味道被沖淡了" },
                { "被洪水衝走了", "被洪水沖走了" }
        };
        for (String[] tc : toWaterChong) {
            assertEquals("Water/brew/rinse must use 沖: " + tc[0], tc[1], Traditional.fixConvertedPhrases(tc[0]));
        }

        String[][] toChargeChong = {
                { "別太沖動", "別太衝動" },
                { "發生沖突", "發生衝突" },
                { "沖破防線", "衝破防線" },
                { "立刻沖過去", "立刻衝過去" },
                { "別沖我喊", "別衝我喊" }
        };
        for (String[] tc : toChargeChong) {
            assertEquals("Charge/conflict/toward must use 衝: " + tc[0], tc[1], Traditional.fixConvertedPhrases(tc[0]));
        }
        assertEquals("需要緩衝時間", Traditional.fixConvertedPhrases("需要緩衝時間"));
    }

    @Test
    public void traditional3dFixesZhiAdverbWhilePreservingClassifier() {
        assertEquals("唯一只有他知道", Traditional.fixConvertedPhrases("唯一隻有他知道"));
        assertEquals("第一只是藉口", Traditional.fixConvertedPhrases("第一隻是藉口"));
        assertEquals("唯一只有他知道", Traditional.fixConvertedPhrases("唯一只有他知道"));
        assertEquals("第一只是藉口", Traditional.fixConvertedPhrases("第一只是藉口"));
        assertEquals("這只不過是誤會", Traditional.fixConvertedPhrases("這隻不過是誤會"));
        assertEquals("那只好算了", Traditional.fixConvertedPhrases("那隻好算了"));

        assertEquals("一隻是貓，一隻是狗", Traditional.fixConvertedPhrases("一隻是貓，一隻是狗"));
        assertEquals("第一隻貓很可愛", Traditional.fixConvertedPhrases("第一隻貓很可愛"));
        assertEquals("這隻狗很乖", Traditional.fixConvertedPhrases("這隻狗很乖"));
    }

    @Test
    public void traditional3eDistinguishesFuHeAndHuiFu() {
        // 複合 vs 復合
        assertEquals("他們復合了", Traditional.fixConvertedPhrases("他們複合了"));
        assertEquals("他跟前女友復合了", Traditional.fixConvertedPhrases("他跟前女友複合了"));
        assertEquals("我想復合", Traditional.fixConvertedPhrases("我想複合"));
        assertEquals("他跑來求復合", Traditional.fixConvertedPhrases("他跑來求複合"));
        assertEquals("他們復合了", Traditional.fixConvertedPhrases("他們復合了"));

        assertEquals("這是複合材料", Traditional.fixConvertedPhrases("這是復合材料"));
        assertEquals("複合式餐廳", Traditional.fixConvertedPhrases("復合式餐廳"));
        assertEquals("他拿著複合弓", Traditional.fixConvertedPhrases("他拿着復合弓"));
        assertEquals("這是複合材料", Traditional.fixConvertedPhrases("這是複合材料"));

        // 回覆 vs 回復
        assertEquals("他還沒回覆我", Traditional.fixConvertedPhrases("他還沒回復我"));
        assertEquals("請盡快回覆訊息", Traditional.fixConvertedPhrases("請盡快回復訊息"));
        assertEquals("體力還沒回復", Traditional.fixConvertedPhrases("體力還沒回覆"));
        assertEquals("意識終於回復了", Traditional.fixConvertedPhrases("意識終於回覆了"));
        assertEquals("傷口慢慢回復原狀", Traditional.fixConvertedPhrases("傷口慢慢回覆原狀"));
        assertEquals("心情漸漸回復平靜", Traditional.fixConvertedPhrases("心情漸漸回覆平靜"));
        assertEquals("身體回復健康", Traditional.fixConvertedPhrases("身體回覆健康"));
        assertEquals("一切回復正常", Traditional.fixConvertedPhrases("一切回復正常"));
        assertEquals("先回復體力", Traditional.fixConvertedPhrases("先回復體力"));
    }

    @Test
    public void traditional3fFixesTaiwanWordsWithoutBreakingSurnamesOrValidWords() {
        String[][] fixes = {
                { "台風要來了", "颱風要來了" },
                { "農歷新年", "農曆新年" },
                { "牆上的掛歷", "牆上的掛曆" },
                { "翻開日歷", "翻開日曆" },
                { "余下的錢", "餘下的錢" },
                { "把鈎子掛好", "把鉤子掛好" },
                { "衣櫃掛鈎", "衣櫃掛鉤" },
                { "魚鈎掉了", "魚鉤掉了" },
                { "折疊桌子", "摺疊桌子" },
                { "陪孩子折紙", "陪孩子摺紙" },
                { "寫下注釋", "寫下註釋" },
                { "看一下備注", "看一下備註" },
                { "命中注定", "命中註定" },
                { "拿一根牙簽", "拿一根牙籤" },
                { "舊膠卷", "舊膠捲" },
                { "別想蒙騙我", "別想矇騙我" },
                { "子曰詩雲", "子曰詩云" },
                { "值得贊美", "值得讚美" },
                { "大家都很稱贊", "大家都很稱讚" },
                { "令人贊嘆", "令人讚嘆" },
                { "全力抵御", "全力抵禦" },
                { "病人蘇醒了", "病人甦醒了" },
                { "全場喝彩", "全場喝采" },
                { "發生大飢荒", "發生大饑荒" },
                { "大家前僕後繼", "大家前仆後繼" },
                { "老鷹在空中回旋", "老鷹在空中迴旋" },
                { "因果輪回", "因果輪迴" },
                { "世界巡回演出", "世界巡迴演出" },
                { "肩膀很酸痛", "肩膀很痠痛" },
                { "到櫃台結帳", "到櫃檯結帳" },
                { "到櫃臺結帳", "到櫃檯結帳" },
                { "認真念書", "認真唸書" }
        };
        for (String[] tc : fixes) {
            assertEquals("Taiwan Traditional fix failed for: " + tc[0], tc[1], Traditional.fixConvertedPhrases(tc[0]));
        }

        String[] preserved = {
                "余先生你好",
                "蘇小姐來了",
                "台風穩健",
                "這件衣服打折",
                "學注音符號",
                "請在這裡簽名",
                "內蒙古草原",
                "我完全贊成",
                "酸甜苦辣",
                "我很思念家鄉"
        };
        for (String s : preserved) {
            assertEquals("Valid word or surname must stay unchanged: " + s, s, Traditional.fixConvertedPhrases(s));
        }
    }

    // ===== Batch 4: Additional Traditional fixes (3a, 3b, 3c) =====

    @Test
    public void batch4_3aExpandedLocativeLiAndForeignNameProtection() {
        String[][] positive = {
                { "家庭里很溫暖", "家庭裡很溫暖" },
                { "歷史里記載", "歷史裡記載" },
                { "視頻里的畫面", "視頻裡的畫面" },
                { "數學系里的人", "數學系裡的人" },
                { "系統里的檔案", "系統裡的檔案" },
                { "軍營里很安靜", "軍營裡很安靜" },
                { "工棚里避雨", "工棚裡避雨" },
                { "棺里空無一物", "棺裡空無一物" },
                { "沙里藏著貝殼", "沙裡藏著貝殼" },
                { "縣里發的通知", "縣裡發的通知" },
                { "街里很熱鬧", "街裡很熱鬧" },
                { "巷里沒燈", "巷裡沒燈" },
                { "島里只有一條路", "島裡只有一條路" },
                { "港里停滿船", "港裡停滿船" },
                { "牢里很暗", "牢裡很暗" },
                { "籠里的鳥", "籠裡的鳥" },
                { "罐里裝著糖", "罐裡裝著糖" },
                { "桶里都是水", "桶裡都是水" },
                { "缸里的魚", "缸裡的魚" },
                { "爐里燒著火", "爐裡燒著火" },
                { "帳里有人", "帳裡有人" },
                { "盤里的菜", "盤裡的菜" },
                { "硬碟里的影片", "硬碟裡的影片" },
                { "褲里塞著鈔票", "褲裡塞著鈔票" },
                { "雪里留下腳印", "雪裡留下腳印" },
                { "雨里奔跑", "雨裡奔跑" },
                { "泥里打滾", "泥裡打滾" },
                { "草里有蟲", "草裡有蟲" }
        };
        for (String[] tc : positive) {
            assertEquals("Expanded locative 里 must become 裡: " + tc[0], tc[1], Traditional.fixConvertedPhrases(tc[0]));
        }

        String[] negative = {
                "馬里共和國",
                "阿里山",
                "哈里來了",
                "克里希納",
                "新德里",
                "特里和加里",
                "巴里島",
                "亨里克",
                "西里爾字母",
                "佛羅里達",
                "兩縣里相鄰"
        };
        for (String s : negative) {
            assertEquals("Foreign name or numeric 縣里 must remain unchanged: " + s, s, Traditional.fixConvertedPhrases(s));
        }
    }

    @Test
    public void batch4_3bWaterChongWithInterveningQuantifiers() {
        String[][] positive = {
                { "幫我衝杯咖啡", "幫我沖杯咖啡" },
                { "衝兩杯茶", "沖兩杯茶" },
                { "衝一壺茶", "沖一壺茶" },
                { "衝點牛奶", "沖點牛奶" },
                { "衝些奶粉", "沖些奶粉" },
                { "衝了杯咖啡", "沖了杯咖啡" },
                { "衝個澡再睡", "沖個澡再睡" },
                { "去衝了個涼", "去沖了個涼" }
        };
        for (String[] tc : positive) {
            assertEquals("Water/brew 衝 with quantifier must become 沖: " + tc[0], tc[1], Traditional.fixConvertedPhrases(tc[0]));
        }

        String[] negative = {
                "別衝我喊",
                "衝破防線",
                "衝進水裡",
                "衝下水救人",
                "一時衝動",
                "發生衝突",
                "緩衝空間"
        };
        for (String s : negative) {
            assertEquals("Charge/conflict 衝 must remain unchanged: " + s, s, Traditional.fixConvertedPhrases(s));
        }
    }

    @Test
    public void batch4_3cStandaloneZanAndAdditionalTaiwanWords() {
        String[][] positive = {
                { "贊", "讚" },
                { "贊！", "讚！" },
                { "贊!", "讚!" },
                { "在旁邊念咒", "在旁邊唸咒" },
                { "每天念經", "每天唸經" },
                { "打開台燈", "打開檯燈" },
                { "打開臺燈", "打開檯燈" },
                { "對她鐘情", "對她鍾情" },
                { "一見鐘情", "一見鍾情" },
                { "蒸了兩個花卷", "蒸了兩個花捲" },
                { "天干物燥小心火燭", "天乾物燥小心火燭" },
                { "他突然僕倒在地", "他突然仆倒在地" },
                { "覺得背酸", "覺得背痠" },
                { "走得腿酸", "走得腿痠" },
                { "提得手酸", "提得手痠" },
                { "渾身酸軟", "渾身痠軟" }
        };
        for (String[] tc : positive) {
            assertEquals("Batch 4 Taiwan word fix failed: " + tc[0], tc[1], Traditional.fixConvertedPhrases(tc[0]));
        }

        String[] negative = {
                "我贊成你的意見",
                "贊助商名單",
                "懷念過去",
                "台北的夜色",
                "時鐘壞了",
                "交出試卷",
                "天干地支",
                "忠實的僕人",
                "酸甜可口",
                "這個颱風很穩"
        };
        for (String s : negative) {
            assertEquals("Valid word must remain unchanged: " + s, s, Traditional.fixConvertedPhrases(s));
        }
    }

    // ===== Batch 5: 啓->啟, 賬->帳, phrase fixes, 衝一下, 準是, and foreign 里 names =====

    @Test
    public void batch5_1ConvertsQiAndZhangUniversally() {
        String[][] fixes = {
                { "系統啓動", "系統啟動" },
                { "得到啓發", "得到啟發" },
                { "開啓設定", "開啟設定" },
                { "重新重啓", "重新重啟" },
                { "重要的啓示", "重要的啟示" },
                { "銀行賬戶", "銀行帳戶" },
                { "收到賬單", "收到帳單" },
                { "找他算賬", "找他算帳" }
        };
        for (String[] tc : fixes) {
            assertEquals("Universal 啓/賬 fix failed: " + tc[0], tc[1], Traditional.fixConvertedPhrases(tc[0]));
        }
        assertEquals("銀行帳戶", Traditional.fallbackToTraditional("银行账户"));
    }

    @Test
    public void batch5_2FixesPhrasesChongYiXiaAndSentenceStartZhunShi() {
        String[][] positive = {
                { "創造奇跡", "創造奇蹟" },
                { "雇用新員工", "僱用新員工" },
                { "被公司解雇", "被公司解僱" },
                { "情況非常凶險", "情況非常兇險" },
                { "不要在室內抽煙", "不要在室內抽菸" },
                { "買一包香煙", "買一包香菸" },
                { "禁止吸煙", "禁止吸菸" },
                { "決定戒煙", "決定戒菸" },
                { "嚴重復合傷", "嚴重複合傷" },
                { "去衝一下", "去沖一下" },
                { "先衝一下，馬上出來", "先沖一下，馬上出來" },
                { "快去衝一下！", "快去沖一下！" },
                { "准是他幹的", "準是他幹的" },
                { "准是她忘了", "準是她忘了" },
                { "准是你拿走了", "準是你拿走了" },
                { "准是我記錯了", "準是我記錯了" },
                { "准是有問題", "準是有問題" },
                { "准是這個人", "準是這個人" },
                { "准是那件事", "準是那件事" }
        };
        for (String[] tc : positive) {
            assertEquals("Batch 5 phrase/contextual fix failed: " + tc[0], tc[1], Traditional.fixConvertedPhrases(tc[0]));
        }

        String[] negative = {
                "他是我的雇主",
                "濃濃的煙霧",
                "今晚有煙火",
                "引擎開始冒煙",
                "嚴重複合傷",
                "衝一下防線",
                "先衝一下前面",
                "不准是他",
                "批准是第一步",
                "准是好事"
        };
        for (String s : negative) {
            assertEquals("Valid word or non-matching context must stay unchanged: " + s, s, Traditional.fixConvertedPhrases(s));
        }
    }

    @Test
    public void batch5_3ProtectsForeignLiNamesRegardlessOfPrecedingChar() {
        String[] protectedNames = {
                "殺手里昂",
                "電影里昂",
                "房子里奧",
                "手裡里德",
                "家手里德",
                "車里奇",
                "故事里根",
                "手里斯",
                "森林里維",
                "車里卡多",
                "電影里約"
        };
        for (String s : protectedNames) {
            assertEquals("Protected foreign 里 name must not become 裡: " + s, s, Traditional.fixConvertedPhrases(s));
        }
        // Normal locative 手裡 still converts when not followed by a protected foreign name
        assertEquals("手裡拿著書", Traditional.fixConvertedPhrases("手里拿着書"));
        assertEquals("車裡很涼快", Traditional.fixConvertedPhrases("車里很涼快"));
    }
}
