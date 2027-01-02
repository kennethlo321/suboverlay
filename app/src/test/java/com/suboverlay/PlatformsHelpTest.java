package com.suboverlay;

import org.junit.Test;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

import javax.xml.parsers.DocumentBuilderFactory;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

/**
 * Unit tests for the help "?" button, the 20-language JSON help assets, dynamic UI label
 * substitution, two-column equal-height layout rules, and TV D-pad focus navigation.
 */
public class PlatformsHelpTest {

    /** Maps each Lang.LANGUAGES tag to its corresponding Android res/values* directory. */
    private static final Map<String, String> LANG_TO_VALUES_DIR = new LinkedHashMap<>();
    static {
        LANG_TO_VALUES_DIR.put("en", "values");
        LANG_TO_VALUES_DIR.put("zh-TW", "values-zh-rTW");
        LANG_TO_VALUES_DIR.put("zh-CN", "values-zh-rCN");
        LANG_TO_VALUES_DIR.put("ja", "values-ja");
        LANG_TO_VALUES_DIR.put("ko", "values-ko");
        LANG_TO_VALUES_DIR.put("es", "values-es");
        LANG_TO_VALUES_DIR.put("fr", "values-fr");
        LANG_TO_VALUES_DIR.put("de", "values-de");
        LANG_TO_VALUES_DIR.put("it", "values-it");
        LANG_TO_VALUES_DIR.put("nl", "values-nl");
        LANG_TO_VALUES_DIR.put("pl", "values-pl");
        LANG_TO_VALUES_DIR.put("pt-BR", "values-pt-rBR");
        LANG_TO_VALUES_DIR.put("cs", "values-cs");
        LANG_TO_VALUES_DIR.put("tr", "values-tr");
        LANG_TO_VALUES_DIR.put("ru", "values-ru");
        LANG_TO_VALUES_DIR.put("uk", "values-uk");
        LANG_TO_VALUES_DIR.put("vi", "values-vi");
        LANG_TO_VALUES_DIR.put("id", "values-in");
        LANG_TO_VALUES_DIR.put("th", "values-th");
        LANG_TO_VALUES_DIR.put("hi", "values-hi");
    }

    private static final Set<String> CJK_LANGS = new HashSet<>(Arrays.asList("zh-TW", "zh-CN", "ja"));
    private static final Pattern CJK_PATTERN = Pattern.compile("[\\u4E00-\\u9FFF]");

    private static File resolveMainDir() {
        File direct = new File("src/main");
        if (direct.isDirectory()) return direct;
        File fromRoot = new File("app/src/main");
        if (fromRoot.isDirectory()) return fromRoot;
        throw new AssertionError("Could not locate src/main from " + new File(".").getAbsolutePath());
    }

    private static Map<String, String> loadRawStrings(File xmlFile) throws Exception {
        assertTrue("Missing strings.xml: " + xmlFile.getPath(), xmlFile.isFile());
        Document doc = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(xmlFile);
        NodeList nodes = doc.getElementsByTagName("string");
        Map<String, String> map = new HashMap<>();
        for (int i = 0; i < nodes.getLength(); i++) {
            Element el = (Element) nodes.item(i);
            map.put(el.getAttribute("name"), el.getTextContent());
        }
        return map;
    }

    @Test
    public void all20LanguageJsonFilesHaveMatchingCountsNonEmptyTextAndValidUiPlaceholders() throws Exception {
        File mainDir = resolveMainDir();
        File resDir = new File(mainDir, "res");
        File helpDir = new File(mainDir, "assets/help");
        assertTrue("Missing assets/help directory: " + helpDir.getPath(), helpDir.isDirectory());

        assertEquals("Expected all 20 languages", 20, LANG_TO_VALUES_DIR.size());
        assertEquals("Lang.LANGUAGES count must match", 20, Lang.LANGUAGES.length);

        String[] pageIds = { HelpContent.PAGE_PLATFORMS, HelpContent.PAGE_SOURCE, HelpContent.PAGE_AI };
        int[] expectedCounts = { 7, 8, 8 };

        for (Map.Entry<String, String> entry : LANG_TO_VALUES_DIR.entrySet()) {
            String langTag = entry.getKey();
            String valuesDir = entry.getValue();

            File jsonFile = new File(helpDir, langTag + ".json");
            assertTrue("Missing help JSON for " + langTag + ": " + jsonFile.getPath(), jsonFile.isFile());
            String jsonText = new String(Files.readAllBytes(jsonFile.toPath()), StandardCharsets.UTF_8);

            File xmlFile = new File(new File(resDir, valuesDir), "strings.xml");
            Map<String, String> strings = loadRawStrings(xmlFile);

            // Confirm old help strings were moved out of strings.xml
            for (String key : strings.keySet()) {
                assertFalse(valuesDir + " should not keep legacy key " + key,
                        key.startsWith("plat_help_") || key.startsWith("src_help_") || key.startsWith("ai_help_"));
            }

            HelpContent.LabelResolver resolver = key -> {
                assertTrue(langTag + " placeholder {" + key + "} not registered in HelpContent.UI_LABEL_RES",
                        HelpContent.UI_LABEL_RES.containsKey(key));
                String raw = strings.get(key);
                assertNotNull(valuesDir + " missing UI label key " + key + " referenced by " + langTag + ".json", raw);
                assertFalse(valuesDir + " empty UI label key " + key, raw.trim().isEmpty());
                return HelpContent.normalizeLabel(key, raw.replace("\\'", "'").replace("\\\"", "\""));
            };

            for (int p = 0; p < pageIds.length; p++) {
                String pageId = pageIds[p];
                HelpContent.Page page = HelpContent.parsePage(jsonText, pageId, resolver);
                assertNotNull(langTag + " missing page " + pageId, page);
                assertFalse(langTag + " empty title for " + pageId, page.title.trim().isEmpty());
                assertEquals(langTag + " wrong item count for " + pageId, expectedCounts[p], page.items.size());

                assertFalse(langTag + " unresolved placeholder in title: " + page.title,
                        page.title.contains("{") || page.title.contains("}"));

                for (int i = 0; i < page.items.size(); i++) {
                    HelpContent.Item item = page.items.get(i);
                    assertFalse(langTag + " " + pageId + "[" + i + "] empty question", item.question.trim().isEmpty());
                    assertFalse(langTag + " " + pageId + "[" + i + "] empty answer", item.answer.trim().isEmpty());
                    assertFalse(langTag + " " + pageId + "[" + i + "] unresolved placeholder in q: " + item.question,
                            item.question.contains("{") || item.question.contains("}"));
                    assertFalse(langTag + " " + pageId + "[" + i + "] unresolved placeholder in a: " + item.answer,
                            item.answer.contains("{") || item.answer.contains("}"));

                    if (!CJK_LANGS.contains(langTag)) {
                        assertFalse(langTag + " unexpected CJK in " + pageId + "[" + i + "] q",
                                CJK_PATTERN.matcher(item.question).find());
                        assertFalse(langTag + " unexpected CJK in " + pageId + "[" + i + "] a",
                                CJK_PATTERN.matcher(item.answer).find());
                    }
                    if ("zh-TW".equals(langTag)) {
                        assertFalse("zh-TW must not use 您 in " + pageId + "[" + i + "]",
                                item.question.contains("您") || item.answer.contains("您"));
                        assertFalse("zh-TW must not use App in " + pageId + "[" + i + "]",
                                item.question.contains("App") || item.answer.contains("App"));
                    }
                }
            }
        }
    }

    @Test
    public void twoColumnHelpLayoutEnforces720dpThresholdAndLockedEqualPaneHeight() {
        assertFalse("Portrait phone (<720dp) uses single-column accordion",
                HelpContent.useTwoColumnHelp(390));
        assertFalse("719dp stays single-column",
                HelpContent.useTwoColumnHelp(719));
        assertTrue("720dp switches to two-column split",
                HelpContent.useTwoColumnHelp(720));
        assertTrue("TV 960dp uses two-column split",
                HelpContent.useTwoColumnHelp(960));
        assertEquals(820, HelpContent.TWO_COLUMN_MAX_MODAL_WIDTH_DP);

        // Columns split cleanly with gap accounted for
        int[] cols = HelpContent.computeHelpSplitColumns(780, 12);
        assertEquals(768, cols[0] + cols[1]);
        assertTrue("Right answer pane is wider than left question list", cols[1] > cols[0]);

        // Equal height locks to max(leftListHeight, tallestAnswerHeight) when screen has room
        assertEquals(340, HelpContent.computeHelpSplitHeight(340, 260, 420));
        assertEquals(360, HelpContent.computeHelpSplitHeight(300, 360, 420));

        // Caps cleanly at available height on shorter screens (e.g. phone landscape) so both scroll
        assertEquals(210, HelpContent.computeHelpSplitHeight(340, 260, 210));
    }

    @Test
    public void tvHelpFocusWiringRoutesUpFromFirstRowAndDownFromHelpAndTrapsLeftRight() {
        int helpId = 101;
        int firstCardId = 202;

        MainActivity.TvHelpFocusWiring wiring =
                MainActivity.computeTvHelpFocusWiring(helpId, firstCardId);

        // Pressing UP from first item or its secondary button moves focus to "?"
        assertEquals(helpId, wiring.firstCardUpId);
        assertEquals(helpId, wiring.firstSignOutUpId);

        // Pressing DOWN from "?" returns focus to the first item
        assertEquals(firstCardId, wiring.helpDownId);

        // Pressing LEFT, RIGHT, or UP from "?" keeps focus on "?"
        assertEquals(helpId, wiring.helpLeftId);
        assertEquals(helpId, wiring.helpRightId);
        assertEquals(helpId, wiring.helpUpId);
    }

    @Test
    public void helpButtonGeometryPreservesTitleSpacingAndPhoneTouchTarget() {
        assertEquals(10, MainActivity.HELP_BUTTON_GAP_DP);
        assertTrue("Mobile touch target must be at least 44dp",
                MainActivity.HELP_BUTTON_MIN_TOUCH_DP >= 44);
        assertTrue("Visible circle must fit within 28sp title height so card gap stays unchanged",
                MainActivity.HELP_BUTTON_SIZE_DP <= 32);
    }

    @Test
    public void helpAnswerFontSizeDefaultsTo17SpAndShrinksPerItemToMinimum15Sp() {
        assertEquals(15f, HelpContent.WIDE_QUESTION_SP, 0.001f);
        assertEquals(19f, HelpContent.WIDE_TITLE_SP, 0.001f);
        assertEquals(17f, HelpContent.WIDE_ANSWER_SP, 0.001f);
        assertEquals(15f, HelpContent.WIDE_ANSWER_MIN_SP, 0.001f);

        // Fits at 17sp -> stays 17sp
        int[] heightsFit = { 340, 320, 300, 285, 270 };
        assertEquals(17f, HelpContent.selectAnswerTextSizeSp(heightsFit, 360), 0.001f);

        // Overflows at 17sp and 16.5sp, fits at 16sp -> shrinks to 16sp
        int[] heightsNeed16 = { 410, 385, 355, 330, 310 };
        assertEquals(16f, HelpContent.selectAnswerTextSizeSp(heightsNeed16, 360), 0.001f);

        // Even 15sp exceeds available height -> clamps at 15sp minimum
        int[] heightsTooTall = { 500, 480, 460, 440, 420 };
        assertEquals(15f, HelpContent.selectAnswerTextSizeSp(heightsTooTall, 360), 0.001f);
    }

    @Test
    public void appSrcMainContainsNoLegacyGreenFocusOrGreenCardColors() throws Exception {
        String[] bannedHex = {
                "0xFF243530",
                "0xFF7FE0B8",
                "0xFF354A44",
                "0xFF14281E",
                "0xFF1D3B2C"
        };
        File mainDir = new File("src/main");
        if (!mainDir.isDirectory()) mainDir = new File("app/src/main");
        assertTrue("app/src/main directory must exist", mainDir.isDirectory());

        List<String> violations = new ArrayList<>();
        scanForBannedColors(mainDir, bannedHex, violations);
        assertTrue("Found legacy green focus/card color literals in app/src/main: " + violations,
                violations.isEmpty());
    }

    private static void scanForBannedColors(File dir, String[] bannedHex, List<String> violations) throws Exception {
        File[] files = dir.listFiles();
        if (files == null) return;
        for (File f : files) {
            if (f.isDirectory()) {
                scanForBannedColors(f, bannedHex, violations);
            } else if (f.getName().endsWith(".java") || f.getName().endsWith(".xml")) {
                String content = new String(Files.readAllBytes(f.toPath()), StandardCharsets.UTF_8);
                String lower = content.toLowerCase(Locale.ROOT);
                for (String hex : bannedHex) {
                    if (lower.contains(hex.toLowerCase(Locale.ROOT))) {
                        violations.add(f.getPath() + " -> " + hex);
                    }
                }
            }
        }
    }

    @Test
    public void all20LanguagesHelpQuestionsDoNotStartWithQuotationMark() throws Exception {
        File helpDir = new File(resolveMainDir(), "assets/help");
        assertTrue("Missing assets/help directory: " + helpDir.getPath(), helpDir.isDirectory());

        String openingQuotes = "\"'「『“”„«»‘’‹›《》〈〉";
        String[] pageIds = { HelpContent.PAGE_PLATFORMS, HelpContent.PAGE_SOURCE, HelpContent.PAGE_AI };
        List<String> violations = new ArrayList<>();

        for (String langTag : LANG_TO_VALUES_DIR.keySet()) {
            File jsonFile = new File(helpDir, langTag + ".json");
            assertTrue("Missing help JSON for " + langTag, jsonFile.isFile());
            String jsonText = new String(Files.readAllBytes(jsonFile.toPath()), StandardCharsets.UTF_8);
            for (String pageId : pageIds) {
                HelpContent.Page page = HelpContent.parsePage(jsonText, pageId, key -> key);
                assertNotNull(langTag + " missing page " + pageId, page);
                for (int i = 0; i < page.items.size(); i++) {
                    String q = page.items.get(i).question.trim();
                    if (!q.isEmpty() && openingQuotes.indexOf(q.charAt(0)) >= 0) {
                        violations.add(langTag + " " + pageId + "[" + i + "]: " + q);
                    }
                }
            }
        }
        assertTrue("Help questions must not start with a quotation mark: " + violations, violations.isEmpty());
    }
}
