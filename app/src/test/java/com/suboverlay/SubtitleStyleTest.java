package com.suboverlay;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.Test;

import static org.junit.Assert.*;

/**
 * Unit tests for SubOverlay 1.1 Step 1:
 * - Legacy 4-tier size conversion & priority order
 * - 50%-200% clamping & short-edge pixel sizing
 * - 12-color palette resolution & invalid-color fallback
 * - 20-language strings.xml verification (field_color added, legacy sizes removed, no redundant "字幕"/"字體")
 */
public class SubtitleStyleTest {

    @Test
    public void legacySizeToScaleMapsAllFourTiers() {
        assertEquals(80, CaptionView.legacySizeToScale("s"));
        assertEquals(100, CaptionView.legacySizeToScale("m"));
        assertEquals(120, CaptionView.legacySizeToScale("l"));
        assertEquals(145, CaptionView.legacySizeToScale("xl"));
        assertEquals(100, CaptionView.legacySizeToScale(null));
        assertEquals(100, CaptionView.legacySizeToScale("unknown"));
    }

    @Test
    public void mainScaleResolutionPriorityOrder() {
        // None set -> 100%
        assertEquals(100, CaptionView.resolveMainScale(null, null, null));
        // Only legacy "size"
        assertEquals(80, CaptionView.resolveMainScale(null, null, "s"));
        assertEquals(145, CaptionView.resolveMainScale(null, null, "xl"));
        // Only "main_size" (overrides "size")
        assertEquals(120, CaptionView.resolveMainScale(null, "l", "s"));
        assertEquals(120, CaptionView.resolveMainScale(null, "l", null));
        // All three set -> main_scale wins
        assertEquals(165, CaptionView.resolveMainScale(165, "l", "s"));
    }

    @Test
    public void subScaleResolutionPriorityAndLegacyInheritance() {
        // Unset sub_scale & sub_size -> inherits resolved main scale
        int mainFromLegacy = CaptionView.resolveMainScale(null, null, "xl");
        assertEquals(145, CaptionView.resolveSubScale(null, null, mainFromLegacy));

        // Legacy sub_size set -> overrides main scale
        assertEquals(80, CaptionView.resolveSubScale(null, "s", 145));

        // Explicit sub_scale wins over sub_size and main
        assertEquals(135, CaptionView.resolveSubScale(135, "s", 145));
    }

    @Test
    public void scaleClampedBetween50And200() {
        assertEquals(50, CaptionView.clampScale(0));
        assertEquals(50, CaptionView.clampScale(-10));
        assertEquals(50, CaptionView.clampScale(49));
        assertEquals(50, CaptionView.clampScale(50));
        assertEquals(100, CaptionView.clampScale(100));
        assertEquals(200, CaptionView.clampScale(200));
        assertEquals(200, CaptionView.clampScale(205));
        assertEquals(200, CaptionView.clampScale(999));

        assertEquals(50, CaptionView.resolveMainScale(10, "xl", "l"));
        assertEquals(200, CaptionView.resolveSubScale(350, "s", 100));
    }

    @Test
    public void textSizeUsesShorterEdgeAndSecondaryMultiplier() {
        // Portrait phone (1080x2400) and landscape phone (2400x1080) share short edge = 1080
        float portraitMain = CaptionView.textSizePx(1080, 2400, 100, false);
        float landscapeMain = CaptionView.textSizePx(2400, 1080, 100, false);
        assertEquals(1080 * 0.048f, portraitMain, 0.01f);
        assertEquals(portraitMain, landscapeMain, 0.001f);

        // 200% is exactly 2x of 100%, and secondary is 0.85x of main
        float main200 = CaptionView.textSizePx(1080, 2400, 200, false);
        assertEquals(portraitMain * 2f, main200, 0.01f);
        float sub100 = CaptionView.textSizePx(1920, 1080, 100, true);
        assertEquals(1080 * 0.048f * 0.85f, sub100, 0.01f);
    }

    @Test
    public void colorPaletteValidationAndFallback() {
        assertEquals(12, CaptionView.COLOR_HEXES.length);
        assertEquals(12, CaptionView.COLOR_INTS.length);

        assertEquals(0xFFFFFFFF, CaptionView.resolveColor("FFFFFF", CaptionView.DEFAULT_MAIN_COLOR_INT));
        assertEquals(0xFFFFE14D, CaptionView.resolveColor("ffe14d", CaptionView.DEFAULT_MAIN_COLOR_INT));
        assertEquals(0xFF7CC8FF, CaptionView.resolveColor("#7CC8FF", CaptionView.DEFAULT_SUB_COLOR_INT));

        // Unrecognized or dark colors must fall back to defaults
        assertEquals(0xFFFFFFFF, CaptionView.resolveColor("000000", CaptionView.DEFAULT_MAIN_COLOR_INT));
        assertEquals(0xFFDDE3E8, CaptionView.resolveColor("INVALID", CaptionView.DEFAULT_SUB_COLOR_INT));
        assertEquals(0xFFDDE3E8, CaptionView.resolveColor(null, CaptionView.DEFAULT_SUB_COLOR_INT));
    }

    @Test
    public void settingFieldNamesRemoveRedundantSubtitleWordsAndHaveColorInAll20Locales() throws Exception {
        File resDir = new File("src/main/res");
        if (!resDir.isDirectory()) resDir = new File("app/src/main/res");
        assertTrue("res directory not found", resDir.isDirectory());

        String[] cjkLocales = { "values-zh-rTW", "values-zh-rCN", "values-ja" };
        for (String loc : cjkLocales) {
            String xml = new String(Files.readAllBytes(new File(resDir, loc + "/strings.xml").toPath()), StandardCharsets.UTF_8);
            for (String key : new String[] { "field_position", "field_size", "field_timing", "field_color" }) {
                String val = extractString(xml, key);
                assertNotNull(loc + " missing " + key, val);
                assertFalse(loc + " " + key + " still contains 字幕: " + val, val.contains("字幕"));
                assertFalse(loc + " " + key + " still contains 字體: " + val, val.contains("字體"));
                assertFalse(loc + " " + key + " still contains 字体: " + val, val.contains("字体"));
            }
        }

        // Verify all 20 values* folders have field_color and removed size_s/m/l/xl
        File[] dirs = resDir.listFiles((d, name) -> name.equals("values") || name.startsWith("values-"));
        assertNotNull(dirs);
        int checked = 0;
        for (File d : dirs) {
            File sf = new File(d, "strings.xml");
            if (!sf.isFile()) continue;
            checked++;
            String xml = new String(Files.readAllBytes(sf.toPath()), StandardCharsets.UTF_8);
            assertNotNull(d.getName() + " missing field_color", extractString(xml, "field_color"));
            assertNull(d.getName() + " still has size_s", extractString(xml, "size_s"));
            assertNull(d.getName() + " still has size_m", extractString(xml, "size_m"));
            assertNull(d.getName() + " still has size_l", extractString(xml, "size_l"));
            assertNull(d.getName() + " still has size_xl", extractString(xml, "size_xl"));
        }
        assertEquals(20, checked);
    }

    private static String extractString(String xml, String name) {
        Matcher m = Pattern.compile("<string\\s+name=\"" + Pattern.quote(name) + "\">([^<]*)</string>").matcher(xml);
        return m.find() ? m.group(1) : null;
    }
}
