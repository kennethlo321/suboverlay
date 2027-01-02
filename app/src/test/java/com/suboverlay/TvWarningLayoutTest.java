package com.suboverlay;

import org.junit.Test;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;

import java.io.File;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import javax.xml.parsers.DocumentBuilderFactory;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

/**
 * Verifies 1920x1080 TV (960x540dp, density=2.0, fontScale=1.0) two-pane layout geometry
 * and ensures all 20 languages' red warning texts fit completely inside the screen without
 * scrolling, truncation, or dropping below the 11.0sp floor.
 */
public class TvWarningLayoutTest {

    private static final int TV_WIDTH_DP = 960;
    private static final int TV_HEIGHT_DP = 540;
    private static final float TV_DENSITY = 2.0f;

    private static final List<String> ALL_20_VALUE_DIRS = Arrays.asList(
            "values",
            "values-zh-rTW",
            "values-zh-rCN",
            "values-ja",
            "values-ko",
            "values-es",
            "values-fr",
            "values-de",
            "values-pt-rBR",
            "values-it",
            "values-ru",
            "values-vi",
            "values-th",
            "values-in",
            "values-hi",
            "values-tr",
            "values-pl",
            "values-nl",
            "values-uk",
            "values-cs"
    );

    private static final List<String> LONG_LANGUAGE_DIRS = Arrays.asList(
            "values-de",
            "values-fr",
            "values-ru",
            "values-vi",
            "values-hi"
    );

    private static File resolveResDir() {
        File direct = new File("src/main/res");
        if (direct.isDirectory()) return direct;
        File fromRoot = new File("app/src/main/res");
        if (fromRoot.isDirectory()) return fromRoot;
        throw new AssertionError("Could not locate res directory from " + new File(".").getAbsolutePath());
    }

    private static Map<String, String> loadStrings(File xmlFile) throws Exception {
        assertTrue("Missing strings.xml: " + xmlFile.getPath(), xmlFile.isFile());
        Document doc = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(xmlFile);
        NodeList nodes = doc.getElementsByTagName("string");
        Map<String, String> map = new HashMap<>();
        for (int i = 0; i < nodes.getLength(); i++) {
            Element el = (Element) nodes.item(i);
            String name = el.getAttribute("name");
            map.put(name, unescapeAndroidString(el.getTextContent()));
        }
        String dirName = xmlFile.getParentFile().getName();
        String lang = "values".equals(dirName) ? "en"
                : "values-in".equals(dirName) ? "id"
                : "values-pt-rBR".equals(dirName) ? "pt-BR"
                : "values-zh-rCN".equals(dirName) ? "zh-CN"
                : "values-zh-rTW".equals(dirName) ? "zh-TW"
                : dirName.substring("values-".length());
        File jsonFile = new File(new File(xmlFile.getParentFile().getParentFile().getParentFile(), "assets/text"), lang + ".json");
        assertTrue("Missing assets/text JSON: " + jsonFile.getPath(), jsonFile.isFile());
        Map<String, String> longMap = LongText.parseJson(new String(
                java.nio.file.Files.readAllBytes(jsonFile.toPath()), java.nio.charset.StandardCharsets.UTF_8));
        assertNotNull("Invalid JSON: " + jsonFile.getPath(), longMap);
        map.putAll(longMap);
        return map;
    }

    private static String unescapeAndroidString(String raw) {
        if (raw == null || raw.indexOf('\\') < 0) return raw;
        StringBuilder sb = new StringBuilder(raw.length());
        for (int i = 0; i < raw.length(); i++) {
            char c = raw.charAt(i);
            if (c == '\\' && i + 1 < raw.length()) {
                char next = raw.charAt(i + 1);
                if (next == 'n') { sb.append('\n'); i++; }
                else if (next == 't') { sb.append('\t'); i++; }
                else if (next == 'r') { sb.append('\r'); i++; }
                else if (next == '\'') { sb.append('\''); i++; }
                else if (next == '"') { sb.append('"'); i++; }
                else if (next == '\\') { sb.append('\\'); i++; }
                else if (next == '@') { sb.append('@'); i++; }
                else if (next == '?') { sb.append('?'); i++; }
                else if (next == 'u' && i + 5 < raw.length()) {
                    String hex = raw.substring(i + 2, i + 6);
                    boolean validHex = true;
                    for (int h = 0; h < 4; h++) {
                        if (Character.digit(hex.charAt(h), 16) < 0) {
                            validHex = false;
                            break;
                        }
                    }
                    if (validHex) {
                        sb.append((char) Integer.parseInt(hex, 16));
                        i += 5;
                    } else {
                        sb.append(c);
                    }
                } else {
                    sb.append(c);
                }
            } else {
                sb.append(c);
            }
        }
        return sb.toString();
    }

    private static float glyphWidthFactor(char ch) {
        if (ch >= 0x2E80 && ch <= 0x9FFF) return 1.02f;
        if (ch >= 0xAC00 && ch <= 0xD7AF) return 0.98f;
        if (ch >= 0x3040 && ch <= 0x30FF) return 1.00f;
        if (ch >= 0x0900 && ch <= 0x097F) return 0.66f;
        if (ch >= 0x0E00 && ch <= 0x0E7F) return 0.60f;
        if (ch >= 0x0400 && ch <= 0x04FF) return 0.60f;
        if (ch == ' ') return 0.30f;
        if (ch == 'i' || ch == 'l' || ch == 'I' || ch == '.' || ch == ',' || ch == ':') return 0.32f;
        if (ch == 'm' || ch == 'w' || ch == 'M' || ch == 'W') return 0.85f;
        return 0.57f;
    }

    private static float lineHeightMultiplier(String text) {
        if (text != null) {
            for (int i = 0; i < text.length(); i++) {
                char c = text.charAt(i);
                if (c >= 0x0900 && c <= 0x097F) return 1.45f;
                if (c >= 0x0E00 && c <= 0x0E7F) return 1.42f;
            }
        }
        return 1.32f;
    }

    private static int estimateWrappedLines(String text, float textSizeSp, float availableWidthDp) {
        if (text == null || text.isEmpty() || availableWidthDp <= 0f) return 1;
        float maxW = availableWidthDp * 0.96f;
        int lines = 1;
        float curW = 0f;
        int i = 0, n = text.length();
        while (i < n) {
            char c = text.charAt(i);
            if (c == '\n') { lines++; curW = 0f; i++; continue; }
            if (c >= 0x2E80 || c == ' ') {
                float cw = glyphWidthFactor(c) * textSizeSp;
                if (curW > 0f && curW + cw > maxW) { lines++; curW = (c == ' ') ? 0f : cw; } else curW += cw;
                i++;
            } else {
                int j = i; float wordW = 0f;
                while (j < n) {
                    char wc = text.charAt(j);
                    if (wc == ' ' || wc == '\n' || wc >= 0x2E80) break;
                    wordW += glyphWidthFactor(wc) * textSizeSp; j++;
                }
                if (curW > 0f && curW + wordW > maxW) { lines++; curW = wordW; } else curW += wordW;
                while (curW > maxW) { lines++; curW -= maxW; }
                i = j;
            }
        }
        return lines;
    }

    private static float estimateTextBlockHeightDp(String text, float textSizeSp, float lineSpacingExtraDp, float availableWidthDp) {
        return estimateWrappedLines(text, textSizeSp, availableWidthDp) * (textSizeSp * lineHeightMultiplier(text) + lineSpacingExtraDp);
    }

    private static float chooseWarningTextSizeSp(String text, float availableWidthDp, float availableHeightDp,
            float defaultSp, float minSp, float lineSpacingExtraDp) {
        for (float sp = defaultSp; sp >= minSp - 0.01f; sp -= 0.5f) {
            float candidate = Math.max(minSp, sp);
            if (estimateTextBlockHeightDp(text, candidate, lineSpacingExtraDp, availableWidthDp) <= availableHeightDp) return candidate;
        }
        return minSp;
    }

    @Test
    public void autoSizePxRangePreservesMin11SpAndMax12Point5Sp() {
        assertEquals(22, MainActivity.warnMinPx(TV_DENSITY));
        assertEquals(25, MainActivity.warnMaxPx(TV_DENSITY));
        assertTrue(MainActivity.WARN_MIN_SP >= 11.0f);
        assertEquals(12.5f, MainActivity.WARN_DEFAULT_SP, 0.001f);
    }

    @Test
    public void tvPlatformLeftColumnUsesActualPlatformCountAndCompactSafeCardGeometry() {
        int expectedRows = PlatformConfig.PLATFORMS.length + 1; // all platforms + Other Players
        assertEquals("Left column row count must track PlatformConfig.PLATFORMS + Other Players",
                expectedRows, MainActivity.tvPlatformLeftColumnRowCount());

        float cardDp = MainActivity.tvPlatformCardHeightDp();
        float gapDp = MainActivity.TV_PLAT_CARD_GAP_DP;
        float expectedLeftH = expectedRows * cardDp + (expectedRows - 1) * gapDp;
        assertEquals("Left column height must be computed from actual row count",
                expectedLeftH, MainActivity.tvPlatformLeftColumnHeightDp(), 0.01f);

        // Compact enough for 7+ rows + full red warning, while tall enough to never clip text or focus border
        assertTrue("Card height too small (risks clipping text/focus ring): " + cardDp + "dp", cardDp >= 40f);
        assertTrue("Card height too tall for 7+ rows on 540dp TV: " + cardDp + "dp", cardDp <= 48f);
        assertTrue("Card gap must keep focus rings separated", gapDp >= 4f);
        assertTrue("Vertical padding must keep focus ring clear of text", MainActivity.TV_PLAT_CARD_PAD_V_DP >= 4);

        // Guard: if future platforms push total rows beyond screen capacity, available warning height shrinks to fail layout tests
        float hypothetical11RowsAvail = Math.max(0f,
                TV_HEIGHT_DP - MainActivity.tvHeaderAboveSplitDp()
                        - MainActivity.tvPlatformLeftColumnHeightDp(11) - MainActivity.TV_WARN_TOP_PAD_DP);
        assertTrue("Excess rows must reduce available warning height", hypothetical11RowsAvail < 20f);
    }

    @Test
    public void formatOtherCardSubtitleCombinesExistingStringsIntoSingleLine() {
        assertEquals("無需登入 · 已開啟 0 個",
                MainActivity.formatOtherCardSubtitle("無需登入", "已開啟 0 個"));
        assertEquals("No Sign-in · 2 enabled",
                MainActivity.formatOtherCardSubtitle("No Sign-in", "2 enabled"));
        assertEquals("無需登入", MainActivity.formatOtherCardSubtitle("無需登入", ""));
        assertEquals("已開啟 0 個", MainActivity.formatOtherCardSubtitle(null, "已開啟 0 個"));
    }

    @Test
    public void phoneSingleColumnAndTvTwoPaneRoutingUnchanged() {
        assertTrue(MainActivity.useSingleColumnPhone(false, 411));
        assertFalse(MainActivity.useSingleColumnPhone(true, 960));
        assertEquals(56, MainActivity.pageHorizontalPaddingDp(true, 960));
        assertEquals(16, MainActivity.pageHorizontalPaddingDp(false, 411));
    }

    @Test
    public void all20LanguagesPlatformWarningsFit1080pTvScreenWithoutTruncation() throws Exception {
        File resDir = resolveResDir();
        int actualRows = PlatformConfig.PLATFORMS.length + 1;
        float actualLeftH = MainActivity.tvPlatformLeftColumnHeightDp(actualRows);
        float availW = MainActivity.tvPlatformWarnWidthDp(TV_WIDTH_DP);
        float availH = MainActivity.tvPlatformWarnAvailableHeightDp(TV_HEIGHT_DP);
        float fixedAboveWarn = MainActivity.tvHeaderAboveSplitDp()
                + actualLeftH
                + MainActivity.TV_WARN_TOP_PAD_DP;

        assertEquals("tvPlatformWarnAvailableHeightDp must use actual platform count",
                Math.max(0f, TV_HEIGHT_DP - fixedAboveWarn), availH, 0.01f);

        for (String dir : ALL_20_VALUE_DIRS) {
            Map<String, String> strings = loadStrings(new File(new File(resDir, dir), "strings.xml"));
            String deviceLocTv = strings.get("device_loc_tv");
            String platDisclaimerTpl = strings.get("plat_disclaimer");
            String platOtherDesc = strings.get("plat_other_desc");
            assertNotNull(dir + " missing device_loc_tv", deviceLocTv);
            assertNotNull(dir + " missing plat_disclaimer", platDisclaimerTpl);
            assertNotNull(dir + " missing plat_other_desc", platOtherDesc);

            String platDisclaimer = String.format(platDisclaimerTpl, deviceLocTv);

            // Check every platform's warning plus Other Players
            for (PlatformConfig.Platform p : PlatformConfig.PLATFORMS) {
                float chosenSp = chooseWarningTextSizeSp(
                        platDisclaimer, availW, availH, MainActivity.WARN_DEFAULT_SP, MainActivity.WARN_MIN_SP, 2f);
                assertTrue(dir + "/" + p.id + " font size below WARN_MIN_SP: " + chosenSp,
                        chosenSp >= MainActivity.WARN_MIN_SP - 0.001f);
                assertTrue(dir + "/" + p.id + " font size above WARN_DEFAULT_SP: " + chosenSp,
                        chosenSp <= MainActivity.WARN_DEFAULT_SP + 0.001f);
                float blockH = estimateTextBlockHeightDp(platDisclaimer, chosenSp, 2f, availW);
                float totalH = fixedAboveWarn + blockH;
                assertTrue(dir + "/" + p.id + " overflows 1080p TV screen (" + actualRows + " rows): blockH=" + blockH
                                + "dp > availH=" + availH + "dp (total=" + totalH + "dp, sp=" + chosenSp + ")",
                        blockH <= availH && totalH <= TV_HEIGHT_DP + 0.01f);
            }

            float otherSp = chooseWarningTextSizeSp(
                    platOtherDesc, availW, availH, MainActivity.WARN_DEFAULT_SP, MainActivity.WARN_MIN_SP, 2f);
            assertTrue(dir + "/other font size below WARN_MIN_SP: " + otherSp,
                    otherSp >= MainActivity.WARN_MIN_SP - 0.001f);
            assertTrue(dir + "/other font size above WARN_DEFAULT_SP: " + otherSp,
                    otherSp <= MainActivity.WARN_DEFAULT_SP + 0.001f);
            float otherBlockH = estimateTextBlockHeightDp(platOtherDesc, otherSp, 2f, availW);
            float otherTotalH = fixedAboveWarn + otherBlockH;
            assertTrue(dir + "/other overflows 1080p TV screen (" + actualRows + " rows): blockH=" + otherBlockH
                            + "dp > availH=" + availH + "dp (total=" + otherTotalH + "dp, sp=" + otherSp + ")",
                    otherBlockH <= availH && otherTotalH <= TV_HEIGHT_DP + 0.01f);
        }
    }

    @Test
    public void all20LanguagesAiWarningsFit1080pTvScreenEvenWithMax6Rows() throws Exception {
        File resDir = resolveResDir();
        float availW = MainActivity.tvAiWarnWidthDp(TV_WIDTH_DP);
        // Worst-case 6 rows on right card (e.g. Ollama / Custom / Doubao with Endpoint + Model + Clear Key + Use)
        int maxRows = 6;
        float availH = MainActivity.tvAiWarnAvailableHeightDp(TV_HEIGHT_DP, maxRows);
        float fixedAboveWarn = MainActivity.tvHeaderAboveSplitDp()
                + MainActivity.tvAiRightCardHeightDp(maxRows)
                + MainActivity.TV_WARN_TOP_PAD_DP;

        for (String dir : ALL_20_VALUE_DIRS) {
            Map<String, String> strings = loadStrings(new File(new File(resDir, dir), "strings.xml"));
            String deviceLocTv = strings.get("device_loc_tv");
            String aiDisclaimerTpl = strings.get("ai_disclaimer");
            assertNotNull(dir + " missing device_loc_tv", deviceLocTv);
            assertNotNull(dir + " missing ai_disclaimer", aiDisclaimerTpl);

            String aiDisclaimer = String.format(aiDisclaimerTpl, deviceLocTv);
            float chosenSp = chooseWarningTextSizeSp(
                    aiDisclaimer, availW, availH, MainActivity.WARN_DEFAULT_SP, MainActivity.WARN_MIN_SP, 2f);

            assertTrue(dir + "/ai_disclaimer font size below 11.0sp floor: " + chosenSp,
                    chosenSp >= MainActivity.WARN_MIN_SP - 0.001f);
            assertTrue(dir + "/ai_disclaimer font size above 12.5sp default: " + chosenSp,
                    chosenSp <= MainActivity.WARN_DEFAULT_SP + 0.001f);

            float blockH = estimateTextBlockHeightDp(aiDisclaimer, chosenSp, 2f, availW);
            float totalH = fixedAboveWarn + blockH;
            assertTrue(dir + "/ai_disclaimer overflows 1080p TV screen: blockH=" + blockH
                            + "dp > availH=" + availH + "dp (total=" + totalH + "dp, sp=" + chosenSp + ")",
                    blockH <= availH && totalH <= TV_HEIGHT_DP + 0.01f);
        }
    }

    @Test
    public void longLanguagesDeFrRuViHiFitAllThreeWarningsAtSafeFontSize() throws Exception {
        File resDir = resolveResDir();
        float platW = MainActivity.tvPlatformWarnWidthDp(TV_WIDTH_DP);
        float platH = MainActivity.tvPlatformWarnAvailableHeightDp(TV_HEIGHT_DP);
        float aiW = MainActivity.tvAiWarnWidthDp(TV_WIDTH_DP);
        float aiH = MainActivity.tvAiWarnAvailableHeightDp(TV_HEIGHT_DP, 6);

        for (String dir : LONG_LANGUAGE_DIRS) {
            Map<String, String> strings = loadStrings(new File(new File(resDir, dir), "strings.xml"));
            String dev = strings.get("device_loc_tv");
            String plat = String.format(strings.get("plat_disclaimer"), dev);
            String other = strings.get("plat_other_desc");
            String ai = String.format(strings.get("ai_disclaimer"), dev);

            float spPlat = chooseWarningTextSizeSp(plat, platW, platH, 12.5f, 11.0f, 2f);
            float spOther = chooseWarningTextSizeSp(other, platW, platH, 12.5f, 11.0f, 2f);
            float spAi = chooseWarningTextSizeSp(ai, aiW, aiH, 12.5f, 11.0f, 2f);

            assertTrue(dir + " plat_disclaimer height",
                    estimateTextBlockHeightDp(plat, spPlat, 2f, platW) <= platH);
            assertTrue(dir + " plat_other_desc height",
                    estimateTextBlockHeightDp(other, spOther, 2f, platW) <= platH);
            assertTrue(dir + " ai_disclaimer height",
                    estimateTextBlockHeightDp(ai, spAi, 2f, aiW) <= aiH);
        }
    }

    @Test
    public void all20LanguagesAiWarningsFit1080pTvWhenTwoAisConfigured() throws Exception {
        File resDir = resolveResDir();
        float availW = MainActivity.tvAiWarnWidthDp(TV_WIDTH_DP);
        // With 2+ AIs configured, the auto-fallback toggle row is shown on the right card
        int maxRows = 6;
        float availH = MainActivity.tvAiWarnAvailableHeightDp(TV_HEIGHT_DP, maxRows, true);
        float fixedAboveWarn = TV_HEIGHT_DP - availH;

        for (String dir : ALL_20_VALUE_DIRS) {
            Map<String, String> strings = loadStrings(new File(new File(resDir, dir), "strings.xml"));
            String deviceLocTv = strings.get("device_loc_tv");
            String aiDisclaimer = String.format(strings.get("ai_disclaimer"), deviceLocTv);

            float chosenSp = chooseWarningTextSizeSp(
                    aiDisclaimer, availW, availH, MainActivity.WARN_DEFAULT_SP, MainActivity.WARN_MIN_SP, 2f);
            assertTrue(dir + "/ai_disclaimer (2 AIs) font size below 11.0sp floor: " + chosenSp,
                    chosenSp >= MainActivity.WARN_MIN_SP - 0.001f);

            float blockH = estimateTextBlockHeightDp(aiDisclaimer, chosenSp, 2f, availW);
            float totalH = fixedAboveWarn + blockH;
            assertTrue(dir + "/ai_disclaimer (2 AIs) overflows 1080p TV screen: blockH=" + blockH
                            + "dp > availH=" + availH + "dp (total=" + totalH + "dp, sp=" + chosenSp + ")",
                    blockH <= availH && totalH <= TV_HEIGHT_DP + 0.01f);
        }
    }

    @Test
    public void all20LanguagesWarningsFitPhone411dpAndTablet800dpWithoutOverlap() throws Exception {
        File resDir = resolveResDir();
        float phoneWidthDp = 411f - 2f * MainActivity.pageHorizontalPaddingDp(false, 411);
        float tabletWidthDp = 800f - 2f * MainActivity.pageHorizontalPaddingDp(false, 800);

        for (String dir : ALL_20_VALUE_DIRS) {
            Map<String, String> strings = loadStrings(new File(new File(resDir, dir), "strings.xml"));
            String dev = strings.get("device_loc_device");
            String plat = String.format(strings.get("plat_disclaimer"), dev);
            String other = strings.get("plat_other_desc");
            String ai = String.format(strings.get("ai_disclaimer"), dev);

            for (String text : new String[]{plat, other, ai}) {
                float phoneH = estimateTextBlockHeightDp(text, 12.5f, 2f, phoneWidthDp);
                float tabletH = estimateTextBlockHeightDp(text, 12.5f, 2f, tabletWidthDp);
                assertTrue(dir + " phone warning must have positive finite height", phoneH > 12f && phoneH < 320f);
                assertTrue(dir + " tablet warning must have positive finite height", tabletH > 12f && tabletH < 200f);
            }
        }
    }
}
