package com.suboverlay;

import org.junit.Test;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;

import java.io.File;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

import javax.xml.parsers.DocumentBuilderFactory;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

public class LocalizationTest {

    private static final Pattern CJK_PATTERN = Pattern.compile("[\\u4E00-\\u9FFF]");

    private static final Pick.LangLabels ZH_TW_LABELS = new Pick.LangLabels(
            "中文", "繁體中文", "簡體中文", "英文", "日文", "韓文", "未知");

    private static final List<String> ALL_20_VALUES_DIRS = Arrays.asList(
            "values",
            "values-zh-rTW",
            "values-zh-rCN",
            "values-ja",
            "values-ko",
            "values-es",
            "values-fr",
            "values-de",
            "values-it",
            "values-nl",
            "values-pl",
            "values-pt-rBR",
            "values-cs",
            "values-tr",
            "values-ru",
            "values-uk",
            "values-vi",
            "values-in",
            "values-th",
            "values-hi"
    );

    private static final List<String> NEW_STRING_KEYS = Arrays.asList(
            "lang_zh",
            "lang_unknown",
            "online_subs_title",
            "online_subs_searching",
            "online_subs_empty",
            "status_testing_ai_key",
            "ai_err_empty_response",
            "ai_err_key_rejected",
            "sub_forced",
            "provider_xunlei",
            "ai_auto_fallback_title",
            "ai_auto_fallback_desc",
            "notice_ai_switched"
    );

    @Test
    public void englishUiLanguageNamesHaveNoChineseCharacters() {
        String[] codes = {
                "en", "eng", "zh", "zh-TW", "zh-CN", "zh-Hant", "zh-Hans",
                "ja", "jpn", "ko", "kor",
                "fr", "fre", "de", "ger", "es", "spa", "it", "pt", "ru",
                "uk", "pl", "nl", "cs", "tr", "vi", "id", "th", "hi", "ar", "sv",
                "und", "", null, "xyz", "???"
        };
        for (String code : codes) {
            String name = Pick.displayName(Locale.ENGLISH, code, "", null, Pick.LangLabels.ENGLISH);
            assertNotNull("Null name for code: " + code, name);
            assertFalse("Empty name for code: " + code, name.trim().isEmpty());
            assertFalse("Found Chinese character in English UI for code '" + code + "': " + name,
                    CJK_PATTERN.matcher(name).find());
        }

        assertEquals("English", Pick.displayName(Locale.ENGLISH, "en", "", null, Pick.LangLabels.ENGLISH));
        assertEquals("Chinese", Pick.displayName(Locale.ENGLISH, "zh", "", null, Pick.LangLabels.ENGLISH));
        assertEquals("Traditional Chinese", Pick.displayName(Locale.ENGLISH, "zh-TW", "", null, Pick.LangLabels.ENGLISH));
        assertEquals("Simplified Chinese", Pick.displayName(Locale.ENGLISH, "zh-CN", "", null, Pick.LangLabels.ENGLISH));
        assertEquals("Japanese", Pick.displayName(Locale.ENGLISH, "ja", "", null, Pick.LangLabels.ENGLISH));
        assertEquals("Korean", Pick.displayName(Locale.ENGLISH, "ko", "", null, Pick.LangLabels.ENGLISH));
        assertEquals("French", Pick.displayName(Locale.ENGLISH, "fr", "", null, Pick.LangLabels.ENGLISH));
        assertEquals("German", Pick.displayName(Locale.ENGLISH, "de", "", null, Pick.LangLabels.ENGLISH));
        assertEquals("Spanish", Pick.displayName(Locale.ENGLISH, "es", "", null, Pick.LangLabels.ENGLISH));
        assertEquals("Ukrainian", Pick.displayName(Locale.ENGLISH, "uk", "", null, Pick.LangLabels.ENGLISH));
        assertEquals("Vietnamese", Pick.displayName(Locale.ENGLISH, "vi", "", null, Pick.LangLabels.ENGLISH));
        assertEquals("Unknown", Pick.displayName(Locale.ENGLISH, "und", "", null, Pick.LangLabels.ENGLISH));
        assertEquals("Unknown", Pick.displayName(Locale.ENGLISH, "", "", null, Pick.LangLabels.ENGLISH));
        assertEquals("Unknown", Pick.displayName(Locale.ENGLISH, null, "", null, Pick.LangLabels.ENGLISH));
        assertEquals("Unknown", Pick.displayName(Locale.ENGLISH, "xyz", "", null, Pick.LangLabels.ENGLISH));
    }

    @Test
    public void zhTwUiLanguageNamesFollowAppLanguage() {
        Locale zhTw = Locale.forLanguageTag("zh-TW");
        assertEquals("英文", Pick.displayName(zhTw, "en", "", null, ZH_TW_LABELS));
        assertEquals("中文", Pick.displayName(zhTw, "zh", "", null, ZH_TW_LABELS));
        assertEquals("繁體中文", Pick.displayName(zhTw, "zh-TW", "", null, ZH_TW_LABELS));
        assertEquals("簡體中文", Pick.displayName(zhTw, "zh-CN", "", null, ZH_TW_LABELS));
        assertEquals("日文", Pick.displayName(zhTw, "ja", "", null, ZH_TW_LABELS));
        assertEquals("韓文", Pick.displayName(zhTw, "ko", "", null, ZH_TW_LABELS));
        assertEquals("未知", Pick.displayName(zhTw, "und", "", null, ZH_TW_LABELS));
        assertEquals("未知", Pick.displayName(zhTw, "", "", null, ZH_TW_LABELS));
        assertEquals("未知", Pick.displayName(zhTw, "xyz", "", null, ZH_TW_LABELS));

        // Non-lang_* languages should use Locale.getDisplayLanguage rather than collapsing to "其他"
        for (String code : new String[]{"fr", "de", "es", "ru"}) {
            String name = Pick.displayName(zhTw, code, "", null, ZH_TW_LABELS);
            assertNotEquals("Should not collapse '" + code + "' to 其他", "其他", name);
            assertNotEquals("Should not collapse '" + code + "' to 未知", "未知", name);
            assertFalse("Should not return raw code for '" + code + "'", code.equalsIgnoreCase(name));
            assertTrue("Expected Chinese display name for '" + code + "' in zh-TW, got: " + name,
                    CJK_PATTERN.matcher(name).find());
        }
    }

    @Test
    public void chineseVariantDetectionFromTitleAndCode() {
        Locale zhTw = Locale.forLanguageTag("zh-TW");
        assertEquals("繁體中文", Pick.displayName(zhTw, "zh", "繁體中文字幕", null, ZH_TW_LABELS));
        assertEquals("簡體中文", Pick.displayName(zhTw, "zh", "简体中文字幕", null, ZH_TW_LABELS));
        assertEquals("中文", Pick.displayName(zhTw, "zh", "Chinese", null, ZH_TW_LABELS));

        assertEquals("Traditional Chinese",
                Pick.displayName(Locale.ENGLISH, "zh", "Traditional", null, Pick.LangLabels.ENGLISH));
        assertEquals("Simplified Chinese",
                Pick.displayName(Locale.ENGLISH, "zh", "Simplified", null, Pick.LangLabels.ENGLISH));
        assertEquals("Traditional Chinese",
                Pick.displayName(Locale.ENGLISH, "zh", "", Boolean.TRUE, Pick.LangLabels.ENGLISH));
        assertEquals("Simplified Chinese",
                Pick.displayName(Locale.ENGLISH, "zh", "", Boolean.FALSE, Pick.LangLabels.ENGLISH));
        assertEquals("Chinese",
                Pick.displayName(Locale.ENGLISH, "zh", "", null, Pick.LangLabels.ENGLISH));
    }

    @Test
    public void onlineSubtitlesEnglishFallbackLabelHasNoChinese() {
        OnlineSubtitles.Result zhTrad = new OnlineSubtitles.Result(
                OnlineSubtitles.XL, "1", "Movie.2024.srt", "", "zh", true, 3600_000L);
        OnlineSubtitles.Result zhSimp = new OnlineSubtitles.Result(
                OnlineSubtitles.OS, "2", "Movie.2024.srt", "", "zh", false, 0L);
        OnlineSubtitles.Result fr = new OnlineSubtitles.Result(
                OnlineSubtitles.OS, "3", "Movie.2024.srt", "", "fr", false, 0L);

        assertFalse("English fallback label must not contain Chinese: " + zhTrad.label(),
                CJK_PATTERN.matcher(zhTrad.label()).find());
        assertTrue(zhTrad.label().contains("[Xunlei]"));
        assertTrue(zhTrad.label().contains("Traditional Chinese"));

        assertFalse("English fallback label must not contain Chinese: " + zhSimp.label(),
                CJK_PATTERN.matcher(zhSimp.label()).find());
        assertTrue(zhSimp.label().contains("Simplified Chinese"));

        assertFalse("English fallback label must not contain Chinese: " + fr.label(),
                CJK_PATTERN.matcher(fr.label()).find());
        assertTrue(fr.label().contains("French"));
    }

    @Test
    public void all20LanguagesHaveAllNewStringsAndPluralsWithValidFormatSpecifiers() throws Exception {
        File resDir = new File("src/main/res");
        if (!resDir.isDirectory()) resDir = new File("app/src/main/res");
        assertTrue("Expected res directory at " + resDir.getAbsolutePath(), resDir.isDirectory());

        Set<String> slavicDirs = new HashSet<>(Arrays.asList(
                "values-ru", "values-uk", "values-pl", "values-cs"));
        DocumentBuilderFactory dbf = DocumentBuilderFactory.newInstance();

        for (String dirName : ALL_20_VALUES_DIRS) {
            File xmlFile = new File(new File(resDir, dirName), "strings.xml");
            assertTrue("Missing strings.xml in " + dirName, xmlFile.isFile());

            Document doc = dbf.newDocumentBuilder().parse(xmlFile);
            Map<String, String> strings = new HashMap<>();
            NodeList strNodes = doc.getElementsByTagName("string");
            for (int i = 0; i < strNodes.getLength(); i++) {
                Element el = (Element) strNodes.item(i);
                strings.put(el.getAttribute("name"), el.getTextContent());
            }

            for (String key : NEW_STRING_KEYS) {
                String val = strings.get(key);
                assertNotNull("Missing string '" + key + "' in " + dirName, val);
                assertFalse("Empty string '" + key + "' in " + dirName, val.trim().isEmpty());
            }

            String testingKey = strings.get("status_testing_ai_key");
            assertTrue("status_testing_ai_key missing %1$s in " + dirName + ": " + testingKey,
                    testingKey.contains("%1$s"));

            String rejectedKey = strings.get("ai_err_key_rejected");
            assertTrue("ai_err_key_rejected missing %1$s in " + dirName + ": " + rejectedKey,
                    rejectedKey.contains("%1$s"));
            assertTrue("ai_err_key_rejected missing %2$s in " + dirName + ": " + rejectedKey,
                    rejectedKey.contains("%2$s"));

            // Check plurals online_subs_found
            Map<String, String> pluralItems = new HashMap<>();
            NodeList pluralNodes = doc.getElementsByTagName("plurals");
            for (int i = 0; i < pluralNodes.getLength(); i++) {
                Element pEl = (Element) pluralNodes.item(i);
                if ("online_subs_found".equals(pEl.getAttribute("name"))) {
                    NodeList items = pEl.getElementsByTagName("item");
                    for (int j = 0; j < items.getLength(); j++) {
                        Element item = (Element) items.item(j);
                        pluralItems.put(item.getAttribute("quantity"), item.getTextContent());
                    }
                }
            }
            assertFalse("Missing plurals online_subs_found in " + dirName, pluralItems.isEmpty());
            assertTrue("Missing 'other' plural in " + dirName, pluralItems.containsKey("other"));
            for (Map.Entry<String, String> e : pluralItems.entrySet()) {
                assertFalse("Empty plural item " + e.getKey() + " in " + dirName, e.getValue().trim().isEmpty());
                assertTrue("Plural item " + e.getKey() + " missing %d in " + dirName + ": " + e.getValue(),
                        e.getValue().contains("%d"));
            }
            if (slavicDirs.contains(dirName)) {
                for (String q : new String[]{"one", "few", "many", "other"}) {
                    assertTrue("Missing Slavic plural '" + q + "' in " + dirName, pluralItems.containsKey(q));
                }
            }

            if ("values-zh-rTW".equals(dirName)) {
                for (String key : NEW_STRING_KEYS) {
                    String val = strings.get(key);
                    assertFalse("zh-TW string '" + key + "' must not contain 您", val.contains("您"));
                    assertFalse("zh-TW string '" + key + "' must not contain App", val.contains("App"));
                }
            }
        }
    }

    @Test
    public void all20LanguagesHaveEveryBaseStringKeyWithNoMissingTranslations() throws Exception {
        File resDir = new File("src/main/res");
        if (!resDir.isDirectory()) resDir = new File("app/src/main/res");
        assertTrue("Expected res directory at " + resDir.getAbsolutePath(), resDir.isDirectory());

        DocumentBuilderFactory dbf = DocumentBuilderFactory.newInstance();
        Document baseDoc = dbf.newDocumentBuilder().parse(new File(new File(resDir, "values"), "strings.xml"));
        NodeList baseNodes = baseDoc.getElementsByTagName("string");
        Set<String> baseKeys = new HashSet<>();
        for (int i = 0; i < baseNodes.getLength(); i++) {
            baseKeys.add(((Element) baseNodes.item(i)).getAttribute("name"));
        }
        assertTrue("Expected base strings.xml to have >200 keys", baseKeys.size() > 200);

        String[] requiredRecentKeys = {
                "local_sub_embedded_title", "local_sub_embedded_desc",
                "local_sub_sidecar_title", "local_sub_sidecar_desc",
                "local_sub_adb_fallback",
                "notice_prefix", "notice_ai_translating", "notice_subs_ready",
                "notice_switched_online", "notice_ai_slow", "notice_ai_spare_model",
                "notice_no_network", "notice_ai_retrying", "notice_ai_switched"
        };
        for (String k : requiredRecentKeys) {
            assertTrue("Base strings.xml missing key: " + k, baseKeys.contains(k));
        }

        String[] aiErrKeys = {
                "ai_err_bad_key", "ai_err_quota", "ai_err_region", "ai_err_billing",
                "ai_err_rate_limit", "ai_err_unreachable", "ai_err_failed", "ai_err_failed_detail"
        };

        for (String dirName : ALL_20_VALUES_DIRS) {
            File xmlFile = new File(new File(resDir, dirName), "strings.xml");
            Document doc = dbf.newDocumentBuilder().parse(xmlFile);
            Map<String, String> strings = new HashMap<>();
            NodeList nodes = doc.getElementsByTagName("string");
            for (int i = 0; i < nodes.getLength(); i++) {
                Element el = (Element) nodes.item(i);
                strings.put(el.getAttribute("name"), el.getTextContent());
            }
            for (String key : baseKeys) {
                String val = strings.get(key);
                assertNotNull("Missing string '" + key + "' in " + dirName, val);
                assertFalse("Empty string '" + key + "' in " + dirName, val.trim().isEmpty());
            }
            assertTrue("notice_prefix missing %1$s in " + dirName,
                    strings.get("notice_prefix").contains("%1$s"));
            assertTrue("notice_prefix missing SubOverlay in " + dirName,
                    strings.get("notice_prefix").contains("SubOverlay"));
            assertTrue("notice_ai_translating missing %1$s in " + dirName,
                    strings.get("notice_ai_translating").contains("%1$s"));
            assertTrue("notice_ai_spare_model missing %1$s in " + dirName,
                    strings.get("notice_ai_spare_model").contains("%1$s"));
            assertTrue("notice_ai_retrying missing %1$s in " + dirName,
                    strings.get("notice_ai_retrying").contains("%1$s"));
            assertTrue("notice_ai_switched missing %1$s in " + dirName,
                    strings.get("notice_ai_switched").contains("%1$s"));
            assertTrue("notice_ai_switched missing %2$s in " + dirName,
                    strings.get("notice_ai_switched").contains("%2$s"));
            for (String errKey : aiErrKeys) {
                assertFalse(errKey + " must not embed SubOverlay prefix in " + dirName,
                        strings.get(errKey).contains("SubOverlay"));
            }
            if ("values-zh-rTW".equals(dirName) || "values-zh-rCN".equals(dirName)) {
                for (String key : requiredRecentKeys) {
                    String val = strings.get(key);
                    assertFalse(dirName + " '" + key + "' must not contain 您", val.contains("您"));
                    assertFalse(dirName + " '" + key + "' must not contain App", val.contains("App"));
                }
            }
            if ("values-zh-rTW".equals(dirName)) {
                assertEquals("SubOverlay：%1$s", strings.get("notice_prefix"));
                assertEquals("%1$s 正在翻譯字幕…", strings.get("notice_ai_translating"));
                assertEquals("字幕已準備好", strings.get("notice_subs_ready"));
                assertEquals("已改用線上字幕", strings.get("notice_switched_online"));
                assertEquals("翻譯需要多一點時間，先顯示原文", strings.get("notice_ai_slow"));
                assertEquals("%1$s 主模型暫時無法使用，正在改用備用模型…", strings.get("notice_ai_spare_model"));
                assertEquals("沒有網路連線，恢復後會自動重試", strings.get("notice_no_network"));
            }
        }
    }

    @Test
    public void all20LanguagesWelcomeIntroMentions20And46() throws Exception {
        File resDir = new File("src/main/res");
        if (!resDir.isDirectory()) resDir = new File("app/src/main/res");
        assertTrue("Expected res directory at " + resDir.getAbsolutePath(), resDir.isDirectory());

        File textDir = new File(resDir.getParentFile(), "assets/text");
        assertTrue("Expected assets/text dir at " + textDir.getAbsolutePath(), textDir.isDirectory());
        for (String dirName : ALL_20_VALUES_DIRS) {
            String lang = "values".equals(dirName) ? "en"
                    : "values-in".equals(dirName) ? "id"
                    : "values-pt-rBR".equals(dirName) ? "pt-BR"
                    : "values-zh-rCN".equals(dirName) ? "zh-CN"
                    : "values-zh-rTW".equals(dirName) ? "zh-TW"
                    : dirName.substring("values-".length());
            File jsonFile = new File(textDir, lang + ".json");
            assertTrue("Missing assets/text JSON for " + dirName, jsonFile.isFile());
            String raw = new String(java.nio.file.Files.readAllBytes(jsonFile.toPath()), java.nio.charset.StandardCharsets.UTF_8);
            org.json.JSONObject obj = new org.json.JSONObject(raw);
            String welcomeIntro = obj.optString("welcome_intro", null);
            assertNotNull("Missing welcome_intro in " + jsonFile.getName(), welcomeIntro);
            assertTrue("welcome_intro missing '20' in " + dirName + ": " + welcomeIntro,
                    welcomeIntro.contains("20"));
            assertTrue("welcome_intro missing '46' in " + dirName + ": " + welcomeIntro,
                    welcomeIntro.contains("46"));
            if ("values".equals(dirName)) {
                assertTrue("English welcome_intro missing expected language line",
                        welcomeIntro.contains("The app comes in 20 languages, and subtitles in 46."));
            } else if ("values-zh-rTW".equals(dirName)) {
                assertTrue("zh-TW welcome_intro missing expected language line",
                        welcomeIntro.contains("應用程式介面有 20 種語言，字幕語言有 46 種。"));
                assertFalse("zh-TW welcome_intro must not contain App", welcomeIntro.contains("App"));
            } else if ("values-zh-rCN".equals(dirName)) {
                assertTrue("zh-CN welcome_intro missing 应用界面",
                        welcomeIntro.contains("应用界面"));
                assertFalse("zh-CN welcome_intro must not contain App", welcomeIntro.contains("App"));
            }
        }
    }

    @Test
    public void all20LanguagesServerAppsDescContainsPlatformPlaceholder() throws Exception {
        File resDir = new File("src/main/res");
        if (!resDir.isDirectory()) {
            resDir = new File("app/src/main/res");
        }
        assertTrue("Expected res directory at " + resDir.getAbsolutePath(), resDir.isDirectory());

        DocumentBuilderFactory dbf = DocumentBuilderFactory.newInstance();
        for (String dirName : ALL_20_VALUES_DIRS) {
            File xmlFile = new File(new File(resDir, dirName), "strings.xml");
            assertTrue("Missing strings.xml in " + dirName, xmlFile.isFile());

            Document doc = dbf.newDocumentBuilder().parse(xmlFile);
            String desc = null;
            NodeList nodes = doc.getElementsByTagName("string");
            for (int i = 0; i < nodes.getLength(); i++) {
                Element el = (Element) nodes.item(i);
                if ("plat_server_apps_desc".equals(el.getAttribute("name"))) {
                    desc = el.getTextContent();
                    break;
                }
            }
            assertNotNull("Missing plat_server_apps_desc in " + dirName, desc);
            assertTrue("plat_server_apps_desc missing %1$s in " + dirName + ": " + desc,
                    desc.contains("%1$s"));
            if ("values-zh-rTW".equals(dirName)) {
                assertEquals(
                        "選擇支援 %1$s 的第三方應用程式。不支援 %1$s 的應用程式，即使開啟也不會生效。",
                        desc);
                assertFalse("zh-TW plat_server_apps_desc must not contain 您", desc.contains("您"));
                assertFalse("zh-TW plat_server_apps_desc must not contain App", desc.contains("App"));
            } else if ("values-zh-rCN".equals(dirName)) {
                assertEquals(
                        "选择支持 %1$s 的第三方应用。不支持 %1$s 的应用，即使开启也不会生效。",
                        desc);
            } else if ("values".equals(dirName)) {
                assertTrue("English plat_server_apps_desc missing expected warning",
                        desc.contains("Choose third-party apps that support %1$s.")
                                && desc.contains("support %1$s")
                                && desc.contains("work even if you turn them on."));
            }
        }
    }
}
