package com.suboverlay;

import java.util.List;
import org.junit.Test;
import static org.junit.Assert.*;

/** Unit tests for narrow-screen QR layout detection and dynamic chip wrapping. */
public class LayoutLogicTest {

    @Test
    public void narrowScreenMatchesPhonePortraitOnly() {
        assertTrue(MainActivity.isNarrowScreen(360));
        assertTrue(MainActivity.isNarrowScreen(412));
        assertTrue(MainActivity.isNarrowScreen(599));
        assertFalse(MainActivity.isNarrowScreen(600));
        assertFalse(MainActivity.isNarrowScreen(720));
        assertFalse(MainActivity.isNarrowScreen(960));
        assertFalse(MainActivity.isNarrowScreen(0));
        assertFalse(MainActivity.isNarrowScreen(-1));
    }

    @Test
    public void flowWrapWrapsChipsByActualWidth() {
        // Simulates 5 chips (e.g. Jellyfin, Streamyfin, JellyCine, Plezy, Findroid) in a 220px phone pane
        int[] widths = {80, 95, 90, 60, 85};
        List<List<Integer>> rows = FlowWrapLayout.computeRows(widths, 220, 10);
        // Row 0: 80 + 10 + 95 = 185 <= 220 (adding 90 would be 285 > 220)
        // Row 1: 90 + 10 + 60 = 160 <= 220 (adding 85 would be 255 > 220)
        // Row 2: 85
        assertEquals(3, rows.size());
        assertEquals(2, rows.get(0).size());
        assertEquals(2, rows.get(1).size());
        assertEquals(1, rows.get(2).size());
        assertEquals(Integer.valueOf(0), rows.get(0).get(0));
        assertEquals(Integer.valueOf(1), rows.get(0).get(1));
        assertEquals(Integer.valueOf(2), rows.get(1).get(0));
        assertEquals(Integer.valueOf(3), rows.get(1).get(1));
        assertEquals(Integer.valueOf(4), rows.get(2).get(0));
    }

    @Test
    public void flowWrapFitsAllOnWideScreenAndHandlesOversizedChip() {
        int[] widths = {80, 95, 90, 60};
        List<List<Integer>> wide = FlowWrapLayout.computeRows(widths, 500, 10);
        assertEquals(1, wide.size());
        assertEquals(4, wide.get(0).size());

        int[] oversized = {300, 70};
        List<List<Integer>> narrow = FlowWrapLayout.computeRows(oversized, 200, 10);
        assertEquals(2, narrow.size());
        assertEquals(1, narrow.get(0).size());
        assertEquals(1, narrow.get(1).size());

        assertTrue(FlowWrapLayout.computeRows(new int[0], 200, 10).isEmpty());
    }

    @Test
    public void settingRowStacksOnNarrowAiRightPaneForLongAndCjkLabels() {
        // AI API right pane on a 360dp portrait phone (~154dp inner width)
        int avail = 154, minTitle = 72, gap = 12;
        // Chinese: "翻譯模型" (~68) + "◀   自動（推薦）   ▶" (~130)
        assertTrue(GlassUi.shouldStackRow(avail, 68, 130, minTitle, gap));
        // German: "Übersetzungsmodell" (~155) + "◀   Auto (Empfohlen)   ▶" (~185)
        assertTrue(GlassUi.shouldStackRow(avail, 155, 185, minTitle, gap));
        // Russian: "Модель перевода" (~140) + "◀   Авто (Рекомендуется)   ▶" (~195)
        assertTrue(GlassUi.shouldStackRow(avail, 140, 195, minTitle, gap));
        // French: "Modèle de traduction" (~165) + "◀   Auto (Recommandé)   ▶" (~185)
        assertTrue(GlassUi.shouldStackRow(avail, 165, 185, minTitle, gap));
    }

    @Test
    public void settingRowKeepsSingleLineWhenFitsAndStacksLongFullWidthRows() {
        // Full-width portrait phone (~320dp inner width)
        int avail = 320, minTitle = 72, gap = 12;
        // Short rows stay 1 horizontal line
        assertFalse(GlassUi.shouldStackRow(avail, 75, 70, minTitle, gap));   // Language / English ›
        assertFalse(GlassUi.shouldStackRow(avail, 45, 100, minTitle, gap));  // Size / ◀ Medium ▶
        // Long German/Russian/French rows stack cleanly so title never gets squeezed
        assertTrue(GlassUi.shouldStackRow(avail, 210, 135, minTitle, gap));  // Ungenutzte Untertitel löschen / Nie löschen
        assertTrue(GlassUi.shouldStackRow(avail, 290, 180, minTitle, gap));  // Автоудаление неиспользуемых субтитров
        assertTrue(GlassUi.shouldStackRow(avail, 285, 150, minTitle, gap));  // Suppression auto des sous-titres inactifs
        // Value leaving less than minTitleWidth forces stacking even if title itself is short
        assertTrue(GlassUi.shouldStackRow(240, 50, 170, minTitle, gap));
        // Empty value or invalid width never stacks
        assertFalse(GlassUi.shouldStackRow(avail, 200, 0, minTitle, gap));
        assertFalse(GlassUi.shouldStackRow(0, 100, 100, minTitle, gap));
        // TV & landscape screens never trigger narrow-screen stacking
        assertTrue(GlassUi.isNarrowScreen(360));
        assertFalse(GlassUi.isNarrowScreen(600));
        assertFalse(GlassUi.isNarrowScreen(960));
    }

    @Test
    public void centerPanelWidthFitsPhonePortraitAndPreservesTv() {
        // 411dp portrait phone (tested at 1x and 3x density): fits inside screen with 32dp margin
        int phone1x = MainActivity.centerPanelWidth(411, 640, 280, 32);
        assertEquals(379, phone1x);
        assertTrue(phone1x < 411);

        int phone3x = MainActivity.centerPanelWidth(411 * 3, 640 * 3, 280 * 3, 32 * 3);
        assertEquals(379 * 3, phone3x);
        assertTrue(phone3x < 411 * 3);

        // 960dp TV stays 640dp unchanged
        int tv1x = MainActivity.centerPanelWidth(960, 640, 280, 32);
        assertEquals(640, tv1x);

        int tv2x = MainActivity.centerPanelWidth(960 * 2, 640 * 2, 280 * 2, 32 * 2);
        assertEquals(640 * 2, tv2x);

        // Landscape phone (720dp) also stays 640dp unchanged
        assertEquals(640, MainActivity.centerPanelWidth(720, 640, 280, 32));

        // Very narrow screen clamps to minPanelPx (280dp)
        assertEquals(280, MainActivity.centerPanelWidth(300, 640, 280, 32));
    }

    @Test
    public void colorPickerTwelveDotsStaySingleRowOnTvAndWrapSixPlusSixOnPhone() {
        // 12 color dots, each 34dp wide with 10dp gap (12 * 34 + 11 * 10 = 518dp)
        int[] twelveDots = new int[12];
        for (int i = 0; i < 12; i++) twelveDots[i] = 34;

        // TV / tablet wide container (600dp): fits all 12 in 1 single row
        List<List<Integer>> tvRows = FlowWrapLayout.computeRows(twelveDots, 600, 10, 6);
        assertEquals(1, tvRows.size());
        assertEquals(12, tvRows.get(0).size());

        // 411dp portrait phone inner width (~320dp): wraps cleanly into 2 balanced rows of 6 + 6
        List<List<Integer>> phoneRows = FlowWrapLayout.computeRows(twelveDots, 320, 10, 6);
        assertEquals(2, phoneRows.size());
        assertEquals(6, phoneRows.get(0).size());
        assertEquals(6, phoneRows.get(1).size());

        // Even a 380dp medium width where 8 dots would naively fit still balances to 6 + 6
        List<List<Integer>> mediumRows = FlowWrapLayout.computeRows(twelveDots, 380, 10, 6);
        assertEquals(2, mediumRows.size());
        assertEquals(6, mediumRows.get(0).size());
        assertEquals(6, mediumRows.get(1).size());

        int[] heights = new int[12];
        for (int i = 0; i < 12; i++) heights[i] = 34;
        int[] measured = FlowWrapLayout.measureFlowSize(twelveDots, heights, 320, 10, 10, 6);
        // 6 dots: 6 * 34 + 5 * 10 = 254dp wide, 2 rows: 34 + 10 + 34 = 78dp tall
        assertEquals(254, measured[0]);
        assertEquals(78, measured[1]);
    }

    @Test
    public void welcomeStartButtonNoScaleAndWhatsNewUsesDarkGlassStyle() throws Exception {
        // Shared modal horizontal padding matches phone (22dp) and TV/tablet (36dp)
        assertEquals(22, MainActivity.modalCardHorizontalPaddingDp(true));
        assertEquals(36, MainActivity.modalCardHorizontalPaddingDp(false));

        java.io.File src = new java.io.File("app/src/main/java/com/suboverlay/MainActivity.java");
        if (!src.isFile()) src = new java.io.File("src/main/java/com/suboverlay/MainActivity.java");
        assertTrue("MainActivity.java must exist", src.isFile());
        String code = new String(java.nio.file.Files.readAllBytes(src.toPath()), java.nio.charset.StandardCharsets.UTF_8);

        // 1. Old frostedCardBg() helper and old grey background / white button removed completely
        assertFalse("frostedCardBg() must be removed when unused", code.contains("frostedCardBg"));
        assertFalse("Old grey overlay rgb(122, 127, 134) must be removed", code.contains("Color.rgb(122, 127, 134)"));
        assertFalse("Old white button dark text rgb(22, 26, 34) must be removed", code.contains("Color.rgb(22, 26, 34)"));
        assertFalse("Old white button fill argb(245, 255, 255, 255) must be removed", code.contains("Color.argb(245, 255, 255, 255)"));

        // 2. Welcome startBtn must NOT scaleX/scaleY or disable card clipping; language pill 1.05x stays intact
        int welcomeStart = code.indexOf("private void showOnboardingWelcome(boolean replayFromAbout)");
        int whatsNewStart = code.indexOf("private void showWhatsNewOverlay()");
        int pillBgStart = code.indexOf("private android.graphics.drawable.GradientDrawable pillBg(");
        assertTrue(welcomeStart > 0 && whatsNewStart > welcomeStart && pillBgStart > whatsNewStart);

        String welcomeBody = code.substring(welcomeStart, whatsNewStart);
        assertFalse("Welcome startBtn must not scaleX", welcomeBody.contains("startBtn.animate().scaleX"));
        assertFalse("Welcome card must not disable clipChildren", welcomeBody.contains("setClipChildren(false)"));
        assertTrue("Language grid 1.05x scale animation must remain untouched", code.contains("scaleX(1.05f).scaleY(1.05f)"));

        // 3. What's New overlay uses dark glass palette and shared phone padding
        String whatsNewBody = code.substring(whatsNewStart, pillBgStart);
        assertTrue(whatsNewBody.contains("overlay.setBackgroundColor(GlassUi.BG)"));
        assertTrue(whatsNewBody.contains("modalCardHorizontalPaddingDp(isNarrowScreen())"));
        assertTrue(whatsNewBody.contains("GlassUi.rounded(this, GlassUi.CARD, GlassUi.CARD_BORDER, 24, 1)"));
        assertTrue(whatsNewBody.contains("body.setTextColor(GlassUi.WELCOME_BODY_TEXT)"));
        assertTrue(whatsNewBody.contains("GlassUi.rounded(this, GlassUi.CARD_FOCUS, GlassUi.FOCUS_BORDER, 22, 2)"));
        assertTrue(whatsNewBody.contains("okBtn.setTextColor(Color.WHITE)"));
    }

    @Test
    public void colorRowPlanUsesSideBySideSixPlusSixOnPhoneStacksWhenTitleCannotFitAndSingleRowOnWide() {
        // 411dp portrait phone (card inner width ~330dp, 12 narrow dots: 24dp dot, 6dp gap, 12dp title gap)
        // 6 dots = 6 * 24 + 5 * 6 = 174dp; 12 dots = 12 * 24 + 11 * 6 = 354dp
        GlassUi.ColorRowPlan phoneZh = GlassUi.resolveColorRowPlan(330, 34, 12, 24, 6, 12, 6);
        assertFalse(phoneZh.stacked);
        assertEquals(6, phoneZh.dotsPerRow);
        assertEquals(174, phoneZh.dotsWidthPx);

        GlassUi.ColorRowPlan phoneFr = GlassUi.resolveColorRowPlan(330, 60, 12, 24, 6, 12, 6);
        assertFalse(phoneFr.stacked);
        assertEquals(6, phoneFr.dotsPerRow);
        assertEquals(174, phoneFr.dotsWidthPx);

        // Medium width (400dp) where 12 dots alone fit (354dp) but title + gap + 12 dots (426dp) would clip title
        GlassUi.ColorRowPlan mediumPhone = GlassUi.resolveColorRowPlan(400, 60, 12, 24, 6, 12, 6);
        assertFalse(mediumPhone.stacked);
        assertEquals(6, mediumPhone.dotsPerRow);
        assertEquals(174, mediumPhone.dotsWidthPx);

        // 320dp portrait phone (card inner width ~244dp) with large font or long title -> falls back to stacked
        GlassUi.ColorRowPlan narrowLargeFont = GlassUi.resolveColorRowPlan(244, 72, 12, 24, 6, 12, 6);
        assertTrue(narrowLargeFont.stacked);

        GlassUi.ColorRowPlan narrowLongTitle = GlassUi.resolveColorRowPlan(244, 95, 12, 24, 6, 12, 6);
        assertTrue(narrowLongTitle.stacked);

        // Exact fit boundary on 320dp phone: 58 + 12 + 174 = 244 fits side-by-side; 59 overflows -> stacks
        assertFalse(GlassUi.resolveColorRowPlan(244, 58, 12, 24, 6, 12, 6).stacked);
        assertTrue(GlassUi.resolveColorRowPlan(244, 59, 12, 24, 6, 12, 6).stacked);

        // Wide screen (TV / tablet / landscape: 26dp dot, 7dp gap -> 12 dots = 389dp) stays 1 single row of 12
        GlassUi.ColorRowPlan tvPlan = GlassUi.resolveColorRowPlan(604, 60, 12, 26, 7, 12, 6);
        assertFalse(tvPlan.stacked);
        assertEquals(12, tvPlan.dotsPerRow);
        assertEquals(389, tvPlan.dotsWidthPx);

        GlassUi.ColorRowPlan tabletPlan = GlassUi.resolveColorRowPlan(532, 60, 12, 26, 7, 12, 6);
        assertFalse(tabletPlan.stacked);
        assertEquals(12, tabletPlan.dotsPerRow);
        assertEquals(389, tabletPlan.dotsWidthPx);
    }

    @Test
    public void previewLayoutFloatsWhenClearDocksWhenOverlappingAndPreservesTvAndScrollSpace() {
        // 1. TV always floats regardless of overlap
        MainActivity.PreviewLayoutPlan tvPlan = MainActivity.resolvePreviewLayout(
                true, 540, 0, 26, 520, false, 60, 80, false, false, 0, 0, 80, 21, 200, 8);
        assertFalse(tvPlan.dockAtBottom);
        assertEquals(0, tvPlan.dockHeightPx);

        // 2. Phone portrait with ample space below settings: floats normally
        MainActivity.PreviewLayoutPlan portraitClear = MainActivity.resolvePreviewLayout(
                false, 850, 0, 26, 500, false, 40, 90, false, false, 0, 0, 90, 21, 382, 8);
        assertFalse(portraitClear.dockAtBottom);
        assertEquals(0, portraitClear.dockHeightPx);

        // 3. Phone landscape (411dp tall) with bottom_high overlapping settings: docks at bottom
        MainActivity.PreviewLayoutPlan landscapeOverlap = MainActivity.resolvePreviewLayout(
                false, 411, 0, 26, 420, false, 100, 70, false, false, 0, 0, 70, 21, 185, 8);
        assertTrue(landscapeOverlap.dockAtBottom);
        assertEquals(91, landscapeOverlap.dockHeightPx);
        assertFalse(landscapeOverlap.dockScrollable);

        // 4. Phone portrait with max font size (contentBottom > rootHeight): docks at bottom
        MainActivity.PreviewLayoutPlan portraitMaxFont = MainActivity.resolvePreviewLayout(
                false, 780, 48, 26, 820, false, 40, 120, false, false, 0, 0, 120, 21, 329, 8);
        assertTrue(portraitMaxFont.dockAtBottom);
        // Dock height includes bottom navigation bar inset (120 + 21 + 48 = 189)
        assertEquals(189, portraitMaxFont.dockHeightPx);
        assertFalse(portraitMaxFont.dockScrollable);

        // 5. Preview at top overlaps page title/rows: docks at bottom
        MainActivity.PreviewLayoutPlan topOverlap = MainActivity.resolvePreviewLayout(
                false, 850, 0, 26, 500, true, 30, 80, false, false, 0, 0, 80, 21, 382, 8);
        assertTrue(topOverlap.dockAtBottom);
        assertEquals(101, topOverlap.dockHeightPx);

        // 6. Split mode: main fits at bottom, secondary at top overlaps settings -> docks both at bottom
        MainActivity.PreviewLayoutPlan splitOverlap = MainActivity.resolvePreviewLayout(
                false, 850, 0, 26, 500, false, 40, 70, true, true, 30, 60, 134, 21, 382, 8);
        assertTrue(splitOverlap.dockAtBottom);
        assertEquals(155, splitOverlap.dockHeightPx);
        assertFalse(splitOverlap.dockScrollable);

        // 7. 200% huge wrapping preview on short landscape screen: caps dock height so list keeps minListHeightPx
        MainActivity.PreviewLayoutPlan huge200 = MainActivity.resolvePreviewLayout(
                false, 411, 0, 26, 480, false, 40, 260, false, false, 0, 0, 260, 21, 185, 8);
        assertTrue(huge200.dockAtBottom);
        assertEquals(411 - 185, huge200.dockHeightPx);
        assertTrue(huge200.dockScrollable);
    }

    @Test
    public void aboutButtonsUseSideBySideWhenBothFitAndStackWhenEitherOverflows() {
        // 560dp wide phone: inner card width ~492dp, gap 10dp -> half = 241dp
        // Both buttons (~165dp, ~175dp) fit cleanly side-by-side
        assertFalse(MainActivity.shouldStackAboutButtons(492, 165, 175, 10));

        // 411dp phone: inner card width ~343dp, gap 10dp -> half = 166dp
        // CJK "在 GitHub 開啟 ↗" (~150dp) + "☕ Buy Me a Coffee" (~175dp) -> second overflows -> stack
        assertTrue(MainActivity.shouldStackAboutButtons(343, 150, 175, 10));

        // 320dp phone at 1.3x font scale: inner width ~252dp, gap 10dp -> half = 121dp -> stack
        assertTrue(MainActivity.shouldStackAboutButtons(252, 220, 230, 10));

        // Exact boundary: (350 - 10) / 2 = 170
        assertFalse(MainActivity.shouldStackAboutButtons(350, 170, 170, 10));
        assertTrue(MainActivity.shouldStackAboutButtons(350, 171, 160, 10));
        assertTrue(MainActivity.shouldStackAboutButtons(350, 160, 171, 10));

        // Invalid width defaults to stacking
        assertTrue(MainActivity.shouldStackAboutButtons(0, 100, 100, 10));
        assertTrue(MainActivity.shouldStackAboutButtons(10, 100, 100, 10));
    }

    @Test
    public void wideNonTvWrapButtonsStaySideBySideWhenSumFitsAndStackWhenOverflowing() {
        // Landscape phone / tablet card inner width ~680dp, gap 12dp: two content-width buttons fit
        assertFalse(MainActivity.shouldStackWrapButtons(680, 170, 185, 12));

        // Asymmetric long localized label still fits when total <= availableWidth
        assertFalse(MainActivity.shouldStackWrapButtons(500, 290, 198, 12));

        // Overflow by 1px triggers vertical stacking (large font / long language)
        assertTrue(MainActivity.shouldStackWrapButtons(500, 291, 198, 12));

        // Invalid width defaults to stacking
        assertTrue(MainActivity.shouldStackWrapButtons(0, 100, 100, 12));
    }
}
