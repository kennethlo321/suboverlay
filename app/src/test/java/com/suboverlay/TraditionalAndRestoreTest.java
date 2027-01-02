package com.suboverlay;

import static org.junit.Assert.*;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import org.json.JSONObject;
import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

/**
 * Unit tests for:
 * - Item 3: Whole-file / whole-batch Simplified-to-Traditional detection, Japanese kana protection,
 *   and compact longest-match-first phrase fix table (ICU-independent).
 * - Item 4: Same-language dialogue restoration prompt, local audio-language inference,
 *   40-language matching, and restore-mode cache separation.
 */
public class TraditionalAndRestoreTest {

    @Rule public final TemporaryFolder dir = new TemporaryFolder();

    @Before
    public void resetHealth() {
        Translator.resetAllProviderHealth();
    }

    // ==================== Item 3: Traditional conversion ====================

    @Test
    public void phraseFixTableStaysCompactUnder20KB() {
        int bytes = Traditional.phraseFixTableBytes();
        assertTrue("phrase fix table should be non-empty", bytes > 0);
        assertTrue("phrase fix table must stay <= 20 KB, got " + bytes, bytes <= 20 * 1024);
    }

    @Test
    public void isSimplifiedCorpusDistinguishesSimplifiedFromTraditionalAndSkipsKana() {
        List<String> simpFile = Arrays.asList(
                "我们今天去哪里吃饭",
                "这件事情以后再说",
                "我喜欢吃面",
                "杯子里有水",
                "放松一下吧"
        );
        assertTrue("Simplified subtitle file must be detected as Simplified",
                Traditional.isSimplifiedCorpus(simpFile));

        List<String> tradFile = Arrays.asList(
                "我們今天去哪裡吃飯",
                "皇后在宮裡等著",
                "這裡距離車站十公里",
                "茶几上放著熱茶",
                "他總是保持沉著冷靜",
                "台北的夜色很美"
        );
        assertFalse("Traditional subtitle file must not be misclassified as Simplified",
                Traditional.isSimplifiedCorpus(tradFile));

        List<String> japaneseLines = Arrays.asList(
                "これは日本語の字幕です",
                "私たちの世界は広いです",
                "ありがとう、また明日"
        );
        assertFalse("Japanese kana lines must be skipped by Simplified detector",
                Traditional.isSimplifiedCorpus(japaneseLines));

        // Traditional file with a single stray Simplified char must still stay Traditional
        List<String> mostlyTrad = Arrays.asList(
                "這是一個完整的繁體中文字幕檔案",
                "裡面有許多繁體字和對白",
                "只有偶尔出現一兩個簡字"
        );
        assertFalse("Mostly Traditional file with stray Simplified char must not be treated as Simplified",
                Traditional.isSimplifiedCorpus(mostlyTrad));
    }

    @Test
    public void fixConvertedPhrasesFixesKnownIcuMistakesAndPreservesValidWords() {
        // Known ICU mistakes from real subtitle verification
        assertEquals("快點幹活吧", Traditional.fixConvertedPhrases("快點乾活吧"));
        assertEquals("我不幹了", Traditional.fixConvertedPhrases("我不乾了"));
        assertEquals("你在說什麼", Traditional.fixConvertedPhrases("你在說甚麼"));
        assertEquals("大家保持沉默", Traditional.fixConvertedPhrases("大家保持沈默"));
        assertEquals("別再重複了", Traditional.fixConvertedPhrases("別再重復了"));
        assertEquals("請盡快回覆我", Traditional.fixConvertedPhrases("請盡快回復我"));
        assertEquals("今晚一起吃麵", Traditional.fixConvertedPhrases("今晚一起吃面"));
        assertEquals("杯子裡的水涼了", Traditional.fixConvertedPhrases("杯子里的水涼了"));
        assertEquals("腸子裡有個東西", Traditional.fixConvertedPhrases("腸子里有個東西"));
        assertEquals("他感到十分彷徨", Traditional.fixConvertedPhrases("他感到十分徬徨"));
        assertEquals("先幫他包紮傷口", Traditional.fixConvertedPhrases("先幫他包扎傷口"));
        assertEquals("蹲下來繫鞋帶", Traditional.fixConvertedPhrases("蹲下來系鞋帶"));
        assertEquals("她的頭髮很長", Traditional.fixConvertedPhrases("她的頭發很長"));
        assertEquals("老闆娘好", Traditional.fixConvertedPhrases("老板娘好"));
        assertEquals("以後別再這樣", Traditional.fixConvertedPhrases("以后別再這樣"));
        assertEquals("放鬆心情", Traditional.fixConvertedPhrases("放松心情"));
        assertEquals("茶几上放著書", Traditional.fixConvertedPhrases("茶幾上放著書"));

        // Must never break valid Traditional words
        String[] untouched = {
                "皇后駕到",
                "太后娘娘",
                "距離十公里",
                "千里之外",
                "茶几很乾淨",
                "他是我們的嚮導",
                "不要白費力氣掙扎",
                "這塊鋼板很厚",
                "丑時三刻",
                "馬戲團的小丑",
                "頭髮裡面有灰塵",
                "回宿舍休息",
                "別胡說八道",
                "松樹下乘涼",
                "只是開個玩笑",
                "台北的舞台很沉著"
        };
        for (String s : untouched) {
            assertEquals("Valid Traditional phrase must stay unchanged: " + s,
                    s, Traditional.fixConvertedPhrases(s));
        }
    }

    @Test
    public void fallbackTableIncludesShangAndCommonCharsUnder15KB() {
        int bytes = Traditional.fallbackTableBytes();
        assertTrue("fallback table must stay <= 15 KB, got " + bytes, bytes <= 15 * 1024);
        assertEquals("先幫他包紮傷口", Traditional.convertSimplifiedLine("先帮他包扎伤口"));
        assertEquals("從僅傳劇嗎搶撿腸舉隊周圍",
                Traditional.fallbackToTraditional("从仅传剧吗抢捡肠举队周围"));
    }

    @Test
    public void fixConvertedPhrasesHandlesAllRealDeviceErrorsAndSurnames() {
        // 喂 vs 餵
        assertEquals("喂", Traditional.fixConvertedPhrases("餵"));
        assertEquals("喂你好", Traditional.fixConvertedPhrases("餵你好"));
        assertEquals("喂，你好", Traditional.fixConvertedPhrases("餵，你好"));
        assertEquals("喂？哪位？", Traditional.fixConvertedPhrases("餵？哪位？"));
        assertEquals("喂誰啊", Traditional.fixConvertedPhrases("餵誰啊"));
        assertEquals("喂哪位", Traditional.fixConvertedPhrases("餵哪位"));
        assertEquals("喂！別跑", Traditional.fixConvertedPhrases("餵！別跑"));
        assertEquals("去餵飯", Traditional.fixConvertedPhrases("去餵飯"));
        assertEquals("餵奶", Traditional.fixConvertedPhrases("餵奶"));
        assertEquals("餵他吃", Traditional.fixConvertedPhrases("餵他吃"));
        assertEquals("餵狗", Traditional.fixConvertedPhrases("餵狗"));

        // 一發子彈 / 炮彈 (not 千鈞一髮)
        assertEquals("一發子彈", Traditional.fixConvertedPhrases("一髮子彈"));
        assertEquals("兩發炮彈", Traditional.fixConvertedPhrases("兩髮炮彈"));
        assertEquals("三發砲彈", Traditional.fixConvertedPhrases("三髮砲彈"));
        assertEquals("千鈞一髮", Traditional.fixConvertedPhrases("千鈞一髮"));

        // 斗篷 / 噁心 / 薑湯 / 醃鹹魚 / 里長 / 高升 / 家具 / 諮詢 / 答覆 / 復甦
        assertEquals("披著斗篷", Traditional.fixConvertedPhrases("披著鬥篷"));
        assertEquals("真噁心", Traditional.fixConvertedPhrases("真惡心"));
        assertEquals("喝碗薑湯", Traditional.fixConvertedPhrases("喝碗姜湯"));
        assertEquals("醃鹹魚", Traditional.fixConvertedPhrases("醃咸魚"));
        assertEquals("去找里長", Traditional.fixConvertedPhrases("去找裡長"));
        assertEquals("步步高升", Traditional.fixConvertedPhrases("步步高昇"));
        assertEquals("買新家具", Traditional.fixConvertedPhrases("買新傢具"));
        assertEquals("免費諮詢", Traditional.fixConvertedPhrases("免費咨詢"));
        assertEquals("等他答覆", Traditional.fixConvertedPhrases("等他答復"));
        assertEquals("經濟復甦", Traditional.fixConvertedPhrases("經濟復蘇"));

        // 姓氏 + 稱謂 / 姓X
        assertEquals("于小姐", Traditional.fixConvertedPhrases("於小姐"));
        assertEquals("于局長", Traditional.fixConvertedPhrases("於局長"));
        assertEquals("于隊長", Traditional.fixConvertedPhrases("於隊長"));
        assertEquals("于院長", Traditional.fixConvertedPhrases("於院長"));
        assertEquals("于主任", Traditional.fixConvertedPhrases("於主任"));
        assertEquals("我姓于", Traditional.fixConvertedPhrases("我姓於"));
        assertEquals("范先生", Traditional.fixConvertedPhrases("範先生"));
        assertEquals("范醫生", Traditional.fixConvertedPhrases("範醫生"));
        assertEquals("范老師", Traditional.fixConvertedPhrases("範老師"));
        assertEquals("他姓范", Traditional.fixConvertedPhrases("他姓範"));
        assertEquals("朴先生", Traditional.fixConvertedPhrases("樸先生"));
        assertEquals("朴總", Traditional.fixConvertedPhrases("樸總"));
        assertEquals("朴哥", Traditional.fixConvertedPhrases("樸哥"));
        assertEquals("朴姐", Traditional.fixConvertedPhrases("樸姐"));
        assertEquals("朴叔", Traditional.fixConvertedPhrases("樸叔"));
        assertEquals("她姓朴", Traditional.fixConvertedPhrases("她姓樸"));
        // 其他姓氏衝突檢查
        assertEquals("郁醫生", Traditional.fixConvertedPhrases("鬱醫生"));
        assertEquals("姓郁", Traditional.fixConvertedPhrases("姓鬱"));
        assertEquals("姜局長", Traditional.fixConvertedPhrases("薑局長"));
        assertEquals("姓姜", Traditional.fixConvertedPhrases("姓薑"));
        assertEquals("余隊長", Traditional.fixConvertedPhrases("餘隊長"));
        assertEquals("姓余", Traditional.fixConvertedPhrases("姓餘"));
        assertEquals("游院長", Traditional.fixConvertedPhrases("遊院長"));
        assertEquals("姓游", Traditional.fixConvertedPhrases("姓遊"));
        assertEquals("鍾主任", Traditional.fixConvertedPhrases("鐘主任"));
        assertEquals("姓鍾", Traditional.fixConvertedPhrases("姓鐘"));
        assertEquals("占老師", Traditional.fixConvertedPhrases("佔老師"));
        assertEquals("姓占", Traditional.fixConvertedPhrases("姓佔"));
        assertEquals("向總", Traditional.fixConvertedPhrases("嚮總"));
        assertEquals("姓向", Traditional.fixConvertedPhrases("姓嚮"));
        // 非姓氏搭配不可誤改
        assertEquals("對於先生來說", Traditional.fixConvertedPhrases("對於先生來說"));
        assertEquals("關於老師的事", Traditional.fixConvertedPhrases("關於老師的事"));
        assertEquals("模範老師", Traditional.fixConvertedPhrases("模範老師"));
        assertEquals("其餘老師", Traditional.fixConvertedPhrases("其餘老師"));
        assertEquals("導遊小姐", Traditional.fixConvertedPhrases("導遊小姐"));
        assertEquals("沈先生", Traditional.fixConvertedPhrases("沈先生"));

        // 周 vs 週
        assertEquals("週日見", Traditional.fixConvertedPhrases("周日見"));
        assertEquals("上週去過", Traditional.fixConvertedPhrases("上周去過"));
        assertEquals("這週很忙", Traditional.fixConvertedPhrases("這周很忙"));
        assertEquals("每週一次", Traditional.fixConvertedPhrases("每周一次"));
        assertEquals("等了一週", Traditional.fixConvertedPhrases("等了一周"));
        assertEquals("過了幾週", Traditional.fixConvertedPhrases("過了幾周"));
        // 周先生 / 周小姐 / 周總 / 周圍 / 周到 / 四周 不改
        assertEquals("周先生", Traditional.fixConvertedPhrases("周先生"));
        assertEquals("周小姐", Traditional.fixConvertedPhrases("周小姐"));
        assertEquals("周總", Traditional.fixConvertedPhrases("周總"));
        assertEquals("周圍很安靜", Traditional.fixConvertedPhrases("周圍很安靜"));
        assertEquals("服務周到", Traditional.fixConvertedPhrases("服務周到"));
        assertEquals("看看四周", Traditional.fixConvertedPhrases("看看四周"));
    }

    @Test
    public void fixConvertedPhrasesPreventsCrossWordMismatchesAndFixesGanSongWei() {
        // 這裡長大 等不可被里長規則誤吃，真正的里長仍須修正
        assertEquals("我在這裡長大", Traditional.fixConvertedPhrases("我在這裡長大"));
        assertEquals("他在那裡長大", Traditional.fixConvertedPhrases("他在那裡長大"));
        assertEquals("你在哪裡長大", Traditional.fixConvertedPhrases("你在哪裡長大"));
        assertEquals("在家裡長大", Traditional.fixConvertedPhrases("在家裡長大"));
        assertEquals("心裡長草", Traditional.fixConvertedPhrases("心裡長草"));
        assertEquals("在城裡長大", Traditional.fixConvertedPhrases("在城裡長大"));
        assertEquals("在村裡長大", Traditional.fixConvertedPhrases("在村裡長大"));
        assertEquals("去找里長", Traditional.fixConvertedPhrases("去找裡長"));
        assertEquals("里長辦公室", Traditional.fixConvertedPhrases("裡長辦公室"));
        // 里: 距離單位跨詞保護
        assertEquals("十公里外", Traditional.fixConvertedPhrases("十公里外"));
        assertEquals("兩英里外", Traditional.fixConvertedPhrases("兩英里外"));
        assertEquals("裡外不是人", Traditional.fixConvertedPhrases("里外不是人"));

        // 我幹的 / 別幹傻事 與乾燥義保護
        assertEquals("我幹的", Traditional.fixConvertedPhrases("我乾的"));
        assertEquals("你幹的", Traditional.fixConvertedPhrases("你乾的"));
        assertEquals("您幹的", Traditional.fixConvertedPhrases("您乾的"));
        assertEquals("他幹的", Traditional.fixConvertedPhrases("他乾的"));
        assertEquals("她幹的", Traditional.fixConvertedPhrases("她乾的"));
        assertEquals("誰幹的", Traditional.fixConvertedPhrases("誰乾的"));
        assertEquals("咱幹的", Traditional.fixConvertedPhrases("咱乾的"));
        assertEquals("我們幹的", Traditional.fixConvertedPhrases("我們乾的"));
        assertEquals("自己幹的", Traditional.fixConvertedPhrases("自己乾的"));
        assertEquals("別人幹的", Traditional.fixConvertedPhrases("別人乾的"));
        assertEquals("也幹的", Traditional.fixConvertedPhrases("也乾的"));
        assertEquals("晒乾的", Traditional.fixConvertedPhrases("晒乾的"));
        assertEquals("曬乾的", Traditional.fixConvertedPhrases("曬乾的"));
        assertEquals("烘乾的", Traditional.fixConvertedPhrases("烘乾的"));
        assertEquals("吹乾的", Traditional.fixConvertedPhrases("吹乾的"));
        assertEquals("擦乾的", Traditional.fixConvertedPhrases("擦乾的"));
        assertEquals("葡萄乾的", Traditional.fixConvertedPhrases("葡萄乾的"));

        assertEquals("別幹傻事", Traditional.fixConvertedPhrases("別乾傻事"));
        assertEquals("別幹蠢事", Traditional.fixConvertedPhrases("別乾蠢事"));
        assertEquals("幹好事", Traditional.fixConvertedPhrases("乾好事"));
        assertEquals("幹大事", Traditional.fixConvertedPhrases("乾大事"));
        assertEquals("幹正事", Traditional.fixConvertedPhrases("乾正事"));
        assertEquals("別幹這種事", Traditional.fixConvertedPhrases("別乾這種事"));
        assertEquals("幹那種事", Traditional.fixConvertedPhrases("乾那種事"));
        assertEquals("你在幹嗎", Traditional.fixConvertedPhrases("你在乾嗎"));
        assertEquals("我幹過", Traditional.fixConvertedPhrases("我乾過"));
        assertEquals("快幹完了", Traditional.fixConvertedPhrases("快乾完了"));
        assertEquals("幹起來", Traditional.fixConvertedPhrases("乾起來"));
        assertEquals("我幹不了", Traditional.fixConvertedPhrases("我乾不了"));
        assertEquals("他幹得了", Traditional.fixConvertedPhrases("他乾得了"));
        assertEquals("床單乾了", Traditional.fixConvertedPhrases("床單乾了"));
        assertEquals("老白乾", Traditional.fixConvertedPhrases("老白乾"));
        assertEquals("擦乾過", Traditional.fixConvertedPhrases("擦乾過"));

        // 松 -> 鬆 全系列與馬拉松保護
        assertEquals("鬆了一口氣", Traditional.fixConvertedPhrases("松了一口氣"));
        assertEquals("鬆了口氣", Traditional.fixConvertedPhrases("松了口氣"));
        assertEquals("鬆一口氣", Traditional.fixConvertedPhrases("松一口氣"));
        assertEquals("他終於鬆口了", Traditional.fixConvertedPhrases("他終於松口了"));
        assertEquals("鬆綁", Traditional.fixConvertedPhrases("松綁"));
        assertEquals("鬆懈", Traditional.fixConvertedPhrases("松懈"));
        assertEquals("鬆散", Traditional.fixConvertedPhrases("松散"));
        assertEquals("鬆軟", Traditional.fixConvertedPhrases("松軟"));
        assertEquals("鬆弛", Traditional.fixConvertedPhrases("松弛"));
        assertEquals("鬆動", Traditional.fixConvertedPhrases("松動"));
        assertEquals("鬆開", Traditional.fixConvertedPhrases("松開"));
        assertEquals("鬆脫", Traditional.fixConvertedPhrases("松脫"));
        assertEquals("別鬆手", Traditional.fixConvertedPhrases("別松手"));
        assertEquals("螺絲鬆了", Traditional.fixConvertedPhrases("螺絲松了"));
        assertEquals("綁得太鬆", Traditional.fixConvertedPhrases("綁得太松"));
        assertEquals("很鬆", Traditional.fixConvertedPhrases("很松"));
        assertEquals("稀鬆平常", Traditional.fixConvertedPhrases("稀松平常"));
        assertEquals("跑完馬拉松了", Traditional.fixConvertedPhrases("跑完馬拉松了"));

        // 連續喂喂喂
        assertEquals("喂喂喂", Traditional.fixConvertedPhrases("餵餵餵"));
        assertEquals("喂喂喂", Traditional.fixConvertedPhrases("喂餵餵"));
        assertEquals("喂喂，聽得到嗎", Traditional.fixConvertedPhrases("餵餵，聽得到嗎"));

        // 其他跨詞誤配保護：面、后、只、发、系、周、回、向、种
        assertEquals("願意面對", Traditional.fixConvertedPhrases("願意面對"));
        assertEquals("吃意麵", Traditional.fixConvertedPhrases("吃意面"));
        assertEquals("裡面包括", Traditional.fixConvertedPhrases("裡面包括"));
        assertEquals("全面包圍", Traditional.fixConvertedPhrases("全面包圍"));
        assertEquals("吃麵包", Traditional.fixConvertedPhrases("吃面包"));
        assertEquals("厚著面皮", Traditional.fixConvertedPhrases("厚著面皮"));
        assertEquals("皇后來了", Traditional.fixConvertedPhrases("皇后來了"));
        assertEquals("太后面前", Traditional.fixConvertedPhrases("太后面前"));
        assertEquals("這只是開始", Traditional.fixConvertedPhrases("這只是開始"));
        assertEquals("那只好算了", Traditional.fixConvertedPhrases("那只好算了"));
        assertEquals("這隻貓", Traditional.fixConvertedPhrases("這只貓"));
        assertEquals("明白發現", Traditional.fixConvertedPhrases("明白發現"));
        assertEquals("市長發表", Traditional.fixConvertedPhrases("市長發表"));
        assertEquals("出發帶上", Traditional.fixConvertedPhrases("出發帶上"));
        assertEquals("一頭白髮", Traditional.fixConvertedPhrases("一頭白發"));
        assertEquals("一頭長髮", Traditional.fixConvertedPhrases("一頭長發"));
        assertEquals("體系上", Traditional.fixConvertedPhrases("體系上"));
        assertEquals("中文系上課", Traditional.fixConvertedPhrases("中文系上課"));
        assertEquals("把安全帶繫上", Traditional.fixConvertedPhrases("把安全帶系上"));
        assertEquals("繞了一周", Traditional.fixConvertedPhrases("繞了一周"));
        assertEquals("上周先生家", Traditional.fixConvertedPhrases("上周先生家"));
        assertEquals("回復正常", Traditional.fixConvertedPhrases("回復正常"));
        assertEquals("請回覆我", Traditional.fixConvertedPhrases("請回復我"));
        assertEquals("嚮導", Traditional.fixConvertedPhrases("嚮導"));
        assertEquals("這種先生", Traditional.fixConvertedPhrases("這種先生"));
    }

    @Test
    public void fixConvertedPhrasesUnifiedGanRuleAndMianpiZhiGuJuan() {
        // 一、面皮保護
        assertEquals("厚著面皮", Traditional.fixConvertedPhrases("厚著面皮"));
        assertEquals("厚著面皮", Traditional.fixConvertedPhrases("厚着面皮"));
        assertEquals("拉下臉面皮", Traditional.fixConvertedPhrases("拉下臉面皮"));
        assertEquals("厚面皮", Traditional.fixConvertedPhrases("厚面皮"));
        assertEquals("薄面皮", Traditional.fixConvertedPhrases("薄面皮"));
        assertEquals("撕破面皮", Traditional.fixConvertedPhrases("撕破面皮"));
        assertEquals("擀麵皮", Traditional.fixConvertedPhrases("擀面皮"));

        // 二、「干／乾／幹」統一四步規則（ICU 轉出 乾 與 原字 干 兩者皆驗證）
        String[][] ganCases = {
                { "你乾了什麼", "你干了什麼", "你幹了什麼" },
                { "不乾", "不干", "不幹" },
                { "我不想乾", "我不想干", "我不想幹" },
                { "老子不乾了", "老子不干了", "老子不幹了" },
                { "你敢乾嗎", "你敢干嗎", "你敢幹嗎" },
                { "他們在乾什麼", "他們在干什麼", "他們在幹什麼" },
                { "乾了這杯", "干了這杯", "乾了這杯" },
                { "我先乾為敬", "我先干為敬", "我先乾為敬" },
                { "頭髮還沒乾", "頭髮還沒干", "頭髮還沒乾" },
                { "衣服乾了", "衣服干了", "衣服乾了" },
                { "眼淚流乾了", "眼淚流干了", "眼淚流乾了" },
                { "這不乾你的事", "這不干你的事", "這不干你的事" },
                { "不乾淨", "不干淨", "不乾淨" },
                { "乾你的活去", "干你的活去", "幹你的活去" },
                { "乾得漂亮", "干得漂亮", "幹得漂亮" },
                { "說乾就乾", "說干就干", "說幹就幹" },
                { "乾我們這行", "干我們這行", "幹我們這行" },
                { "你到底想乾什麼", "你到底想干什麼", "你到底想幹什麼" },
                { "乾等著", "干等著", "乾等著" },
                { "口乾舌燥", "口干舌燥", "口乾舌燥" },
                { "這杯酒乾了它", "這杯酒干了它", "這杯酒乾了它" },
                { "乾一杯", "干一杯", "乾一杯" },
                { "把它擦乾", "把它擦干", "把它擦乾" },
                { "乾涉", "干涉", "干涉" },
                { "乾預", "干預", "干預" },
                { "乾部", "干部", "幹部" },
                { "骨乾", "骨干", "骨幹" },
                { "乾勁", "干勁", "幹勁" },
                { "乾起來", "干起來", "幹起來" },
                { "快乾起來", "快干起來", "快幹起來" },
                { "乾你屁事", "干你屁事", "干你屁事" },
                { "乾我屁事", "干我屁事", "干我屁事" },
                { "乾你何事", "干你何事", "干你何事" },
                { "乾卿底事", "干卿底事", "干卿底事" },
                { "與我何乾", "與我何干", "與我何干" },
                { "任何乾部", "任何干部", "任何幹部" }
        };
        for (String[] row : ganCases) {
            assertEquals("ICU form failed: " + row[0], row[2], Traditional.fixConvertedPhrases(row[0]));
            assertEquals("Fallback form failed: " + row[1], row[2], Traditional.fixConvertedPhrases(row[1]));
        }
        assertEquals("幹起來", Traditional.convertSimplifiedLine("干起来"));
        assertEquals("干你屁事", Traditional.convertSimplifiedLine("干你屁事"));
        assertEquals("與我何干", Traditional.convertSimplifiedLine("与我何干"));

        // 三、一隻隻 / 山谷裡 / 一卷膠帶
        assertEquals("一隻隻", Traditional.fixConvertedPhrases("一只只"));
        assertEquals("一隻隻", Traditional.fixConvertedPhrases("一隻只"));
        assertEquals("山谷裡", Traditional.fixConvertedPhrases("山谷里"));
        assertEquals("一卷膠帶", Traditional.convertSimplifiedLine("一卷胶带"));
        assertEquals("一卷膠帶", Traditional.fixConvertedPhrases("一捲膠帶"));
    }

    @Test
    public void traditionalAllConvertsWholeSimplifiedFileAndProtectsTraditionalAndKana() {
        List<Srt.Cue> simpCues = Arrays.asList(
                new Srt.Cue(0, 1000, "这是一个简体字幕测试"),
                new Srt.Cue(1000, 2000, "今晚一起吃面"),
                new Srt.Cue(2000, 3000, "杯子里有水"),
                new Srt.Cue(3000, 4000, "以后再说吧"),
                new Srt.Cue(4000, 5000, "先帮他包扎伤口"),
                new Srt.Cue(5000, 6000, "蹲下来系鞋带"),
                new Srt.Cue(6000, 7000, "ありがとう、また明日")
        );
        List<Srt.Cue> converted = Traditional.all(simpCues);
        assertEquals("這是一個簡體字幕測試", converted.get(0).text);
        assertEquals("今晚一起吃麵", converted.get(1).text);
        assertEquals("杯子裡有水", converted.get(2).text);
        assertEquals("以後再說吧", converted.get(3).text);
        assertEquals("先幫他包紮傷口", converted.get(4).text);
        assertEquals("蹲下來繫鞋帶", converted.get(5).text);
        assertEquals("ありがとう、また明日", converted.get(6).text);

        List<Srt.Cue> tradCues = Arrays.asList(
                new Srt.Cue(0, 1000, "皇后在宮裡等著"),
                new Srt.Cue(1000, 2000, "距離十公里"),
                new Srt.Cue(2000, 3000, "茶几上的杯子"),
                new Srt.Cue(3000, 4000, "保持沉著冷靜"),
                new Srt.Cue(4000, 5000, "台北的舞台")
        );
        List<Srt.Cue> kept = Traditional.all(tradCues);
        for (int i = 0; i < tradCues.size(); i++) {
            assertEquals(tradCues.get(i).text, kept.get(i).text);
        }
    }

    @Test
    public void translatorCleansAiBatchTogetherAsWhole() throws Exception {
        File cacheFile = new File(dir.getRoot(), "zh-TW/batch.json");
        List<Srt.Cue> cues = Arrays.asList(
                new Srt.Cue(0, 1000, "We are going to eat today"),
                new Srt.Cue(1000, 2000, "I like eating noodles"),
                new Srt.Cue(2000, 3000, "There is water in the cup"),
                new Srt.Cue(3000, 4000, "Talk about it later")
        );
        Map<Integer, String> delivered = new HashMap<>();
        Translator t = new Translator(cacheFile, "key", Gemini.MODELS[0], "zh-TW", "Test", cues, new Translator.Host() {
            @Override public int current() { return 0; }
            @Override public void translated(Map<Integer, String> all) { delivered.putAll(all); }
            @Override public void stopped(String why) { fail("unexpected stop: " + why); }
        }) {
            @Override Map<Integer, String> request(String use, List<String[]> before, int from, List<String> l, List<String> after) {
                Map<Integer, String> m = new HashMap<>();
                m.put(0, "我们今天去吃饭");
                m.put(1, "我喜欢吃面");
                m.put(2, "杯子里有水");
                m.put(3, "以后再说");
                return m;
            }
            @Override void rest(long ms) {}
        };
        t.run();

        assertEquals("我們今天去吃飯", delivered.get(0));
        assertEquals("我喜歡吃麵", delivered.get(1));
        assertEquals("杯子裡有水", delivered.get(2));
        assertEquals("以後再說", delivered.get(3));
    }

    // ==================== Item 4: Same-language dialogue restoration ====================

    @Test
    public void inferAudioLanguageUsesAudioFirstThenOriginalTitleScript() {
        assertEquals("zh", AiClient.inferAudioLanguage("chi", "Let the Bullets Fly", "讓子彈飛", "", ""));
        assertEquals("ko", AiClient.inferAudioLanguage("kor", "Parasite", "寄生上流", "", ""));
        assertEquals("ja", AiClient.inferAudioLanguage("jpn", "Spirited Away", "神隱少女", "", ""));
        assertEquals("fr", AiClient.inferAudioLanguage("fre", "Amélie", "艾蜜莉的異想世界", "", ""));
        assertEquals("en", AiClient.inferAudioLanguage("eng", "Inception", "全面啟動", "", ""));

        // Missing audio: infer from originalTitle script
        assertEquals("zh", AiClient.inferAudioLanguage("", "讓子彈飛", "Let the Bullets Fly", "", ""));
        assertEquals("ko", AiClient.inferAudioLanguage("", "기생충", "寄生上流", "", ""));
        assertEquals("ja", AiClient.inferAudioLanguage("", "千と千尋の神隠し", "神隱少女", "", ""));

        // Hollywood film with English originalTitle + Chinese localized title MUST NOT be inferred as Chinese
        assertEquals("", AiClient.inferAudioLanguage("", "Inception", "全面啟動", "", ""));
        assertEquals("", AiClient.inferAudioLanguage("und", "The Matrix", "駭客任務", "", ""));

        // Missing both audio and originalTitle: fall back to title/name script
        assertEquals("zh", AiClient.inferAudioLanguage("", "", "無間道", "", ""));
    }

    @Test
    public void isSameDialogueLanguageMatchesAllLanguageFamiliesAndRejectsMismatches() {
        assertTrue(AiClient.isSameDialogueLanguage("zh", "zh-TW"));
        assertTrue(AiClient.isSameDialogueLanguage("chi", "zh-TW"));
        assertTrue(AiClient.isSameDialogueLanguage("cmn", "zh-CN"));
        assertTrue(AiClient.isSameDialogueLanguage("yue", "zh-TW"));
        assertTrue(AiClient.isSameDialogueLanguage("ko", "ko"));
        assertTrue(AiClient.isSameDialogueLanguage("kor", "ko"));
        assertTrue(AiClient.isSameDialogueLanguage("ja", "ja"));
        assertTrue(AiClient.isSameDialogueLanguage("jpn", "ja"));
        assertTrue(AiClient.isSameDialogueLanguage("fr", "fr"));
        assertTrue(AiClient.isSameDialogueLanguage("fra", "fr"));
        assertTrue(AiClient.isSameDialogueLanguage("pt", "pt-BR"));
        assertTrue(AiClient.isSameDialogueLanguage("por", "pt-BR"));
        assertTrue(AiClient.isSameDialogueLanguage("es", "es"));
        assertTrue(AiClient.isSameDialogueLanguage("en", "en"));
        assertTrue(AiClient.isSameDialogueLanguage("de", "de"));
        assertTrue(AiClient.isSameDialogueLanguage("th", "th"));

        assertFalse(AiClient.isSameDialogueLanguage("en", "zh-TW"));
        assertFalse(AiClient.isSameDialogueLanguage("ja", "zh-TW"));
        assertFalse(AiClient.isSameDialogueLanguage("ko", "en"));
        assertFalse(AiClient.isSameDialogueLanguage("", "zh-TW"));
        assertFalse(AiClient.isSameDialogueLanguage("und", "zh-TW"));
        assertFalse(AiClient.isSameDialogueLanguage(null, "en"));
    }

    @Test
    public void promptForLeavesNormalModeIdenticalAndAppendsRestoreRuleOnlyWhenRestoring() {
        String[] langs = { "zh-TW", "zh-CN", "ja", "ko", "en", "fr", "es", "de", "pt-BR", "th", "sr" };
        for (String lang : langs) {
            assertEquals("normal prompt (no json) must be byte-for-byte identical for " + lang,
                    AiClient.promptFor(lang, false), AiClient.promptFor(lang, false, false));
            assertEquals("normal prompt (with json) must be byte-for-byte identical for " + lang,
                    AiClient.promptFor(lang, true), AiClient.promptFor(lang, true, false));

            String base = AiClient.promptFor(lang, false, false);
            String restored = AiClient.promptFor(lang, false, true);
            assertTrue("restored prompt must extend base prompt for " + lang,
                    restored.startsWith(base) && restored.length() > base.length());

            String restoredWithJson = AiClient.promptFor(lang, true, true);
            assertTrue("restored prompt with json must end with JSON rule for " + lang,
                    restoredWithJson.contains("Respond ONLY with a valid JSON object"));
        }

        String zhTwRestore = AiClient.promptFor("zh-TW", false, true);
        assertTrue(zhTwRestore.contains("原本對白就是中文"));
        assertFalse(zhTwRestore.contains("這種語言"));

        String zhCnRestore = AiClient.promptFor("zh-CN", false, true);
        assertTrue(zhCnRestore.contains("原本对白就是中文"));
        assertFalse(zhCnRestore.contains("这种语言"));

        assertTrue(AiClient.promptFor("ja", false, true).contains("日本語"));
        assertTrue(AiClient.promptFor("ko", false, true).contains("한국어"));

        String enRestore = AiClient.promptFor("en", false, true);
        assertTrue(enRestore.contains("original spoken dialogue is in English"));
        assertFalse(enRestore.contains("the same target language"));

        String frRestore = AiClient.promptFor("fr", false, true);
        assertTrue(frRestore.contains("original spoken dialogue is in French (Français)"));
        assertFalse(frRestore.contains("the same target language"));

        String ptRestore = AiClient.promptFor("pt-BR", false, true);
        assertTrue(ptRestore.contains("original spoken dialogue is in Brazilian Portuguese (Português do Brasil)"));
    }

    @Test
    public void aiShowTitleIncludesSeriesNameWithEpisodeTitle() {
        Info ep = new Info();
        ep.seriesName = "慶餘年";
        ep.title = "S1:E2 - 某集名稱";
        assertEquals("慶餘年 - S1:E2 - 某集名稱", CaptionService.aiShowTitle(ep));

        Info alreadyPrefixed = new Info();
        alreadyPrefixed.seriesName = "Breaking Bad";
        alreadyPrefixed.title = "Breaking Bad - S1:E1 - Pilot";
        assertEquals("Breaking Bad - S1:E1 - Pilot", CaptionService.aiShowTitle(alreadyPrefixed));

        Info movie = new Info();
        movie.title = "Inception";
        assertEquals("Inception", CaptionService.aiShowTitle(movie));

        Info kodiEp = new Info();
        kodiEp.itemId = "kodi_123";
        kodiEp.imdb = "tt0903747";
        kodiEp.seriesName = "Breaking Bad";
        kodiEp.name = "Pilot";
        assertEquals("Breaking Bad - Pilot", CaptionService.aiShowTitle(kodiEp));

        Info homeVideo = new Info();
        homeVideo.itemId = "local_999";
        homeVideo.seriesName = "Family";
        homeVideo.name = "Birthday";
        assertEquals("", CaptionService.aiShowTitle(homeVideo));
    }

    @Test
    public void translatorCacheReusesOldCacheInNormalModeAndRetranslatesOnlyInRestoreMode() throws Exception {
        File cacheFile = new File(dir.getRoot(), "zh-TW/movie.json");
        cacheFile.getParentFile().mkdirs();

        // Pre-populate legacy cache (no "restore" flag)
        JSONObject legacyLines = new JSONObject().put("0", "舊翻譯零").put("1", "舊翻譯一").put("2", "舊翻譯二");
        JSONObject legacyRoot = new JSONObject().put("count", 3).put("lines", legacyLines);
        Files.write(cacheFile.toPath(), legacyRoot.toString().getBytes(StandardCharsets.UTF_8));

        List<Srt.Cue> cues = Arrays.asList(
                new Srt.Cue(0, 1000, "Line zero"),
                new Srt.Cue(1000, 2000, "Line one"),
                new Srt.Cue(2000, 3000, "Line two")
        );

        // 1. Normal mode (audio="en", target="zh-TW"): MUST reuse legacy cache with 0 AI calls
        AtomicInteger normalCalls = new AtomicInteger();
        Map<Integer, String> normalOut = new HashMap<>();
        Translator normalT = new Translator(cacheFile, "key", Gemini.MODELS[0], "zh-TW", "Movie", cues, new Translator.Host() {
            @Override public int current() { return 0; }
            @Override public void translated(Map<Integer, String> all) { normalOut.putAll(all); }
            @Override public void stopped(String why) { fail("unexpected stop: " + why); }
        }) {
            @Override Map<Integer, String> request(String use, List<String[]> before, int from, List<String> l, List<String> after) throws IOException {
                normalCalls.incrementAndGet();
                return Collections.emptyMap();
            }
            @Override void rest(long ms) {}
        };
        normalT.setAudioLanguage("en");
        assertFalse(normalT.isRestoreOriginalMode());
        normalT.run();
        assertEquals("Normal mode must reuse existing cache without AI calls", 0, normalCalls.get());
        assertEquals("舊翻譯零", normalOut.get(0));

        // 2. Restore mode (audio="zh", target="zh-TW"): MUST ignore legacy cache and re-translate
        AtomicInteger restoreCalls = new AtomicInteger();
        Map<Integer, String> restoreOut = new HashMap<>();
        Translator restoreT = new Translator(cacheFile, "key", Gemini.MODELS[0], "zh-TW", "無間道", cues, new Translator.Host() {
            @Override public int current() { return 0; }
            @Override public void translated(Map<Integer, String> all) { restoreOut.putAll(all); }
            @Override public void stopped(String why) { fail("unexpected stop: " + why); }
        }) {
            @Override Map<Integer, String> request(String use, List<String[]> before, int from, List<String> l, List<String> after) {
                restoreCalls.incrementAndGet();
                Map<Integer, String> m = new HashMap<>();
                m.put(0, "還原對白零");
                m.put(1, "還原對白一");
                m.put(2, "還原對白二");
                return m;
            }
            @Override void rest(long ms) {}
        };
        restoreT.setAudioLanguage("zh");
        assertTrue(restoreT.isRestoreOriginalMode());
        restoreT.run();
        assertEquals("Restore mode must re-translate legacy cache once", 1, restoreCalls.get());
        assertEquals("還原對白零", restoreOut.get(0));

        // Verify saved cache now carries "restore": true
        JSONObject saved = new JSONObject(new String(Files.readAllBytes(cacheFile.toPath()), StandardCharsets.UTF_8));
        assertTrue("Restored cache must mark restore=true", saved.optBoolean("restore", false));

        // 3. Subsequent restore-mode run MUST reuse the restored cache with 0 AI calls
        AtomicInteger restoreCallsAgain = new AtomicInteger();
        Map<Integer, String> restoreOutAgain = new HashMap<>();
        Translator restoreAgainT = new Translator(cacheFile, "key", Gemini.MODELS[0], "zh-TW", "無間道", cues, new Translator.Host() {
            @Override public int current() { return 0; }
            @Override public void translated(Map<Integer, String> all) { restoreOutAgain.putAll(all); }
            @Override public void stopped(String why) { fail("unexpected stop: " + why); }
        }) {
            @Override Map<Integer, String> request(String use, List<String[]> before, int from, List<String> l, List<String> after) {
                restoreCallsAgain.incrementAndGet();
                return Collections.emptyMap();
            }
            @Override void rest(long ms) {}
        };
        restoreAgainT.setAudioLanguage("zh");
        restoreAgainT.run();
        assertEquals("Subsequent restore mode must reuse restore=true cache", 0, restoreCallsAgain.get());
        assertEquals("還原對白一", restoreOutAgain.get(1));
    }
}
