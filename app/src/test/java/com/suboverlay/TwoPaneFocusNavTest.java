package com.suboverlay;

import static org.junit.Assert.*;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import org.junit.Test;

/**
 * Unit tests for deterministic two-pane D-pad navigation (TwoPaneFocusNav),
 * single-active-focus visual constants, wrap-content warning height across all 20 languages,
 * and static verification that no test file uses com.sun.* APIs.
 */
public class TwoPaneFocusNavTest {

    // 1. Complete left-column sequence (single & repeated DOWN/UP) never enters right pane
    @Test
    public void leftColumnUpDownSequenceAndRepeatsNeverEnterRightPane() {
        int leftCount = 7; // 6 platforms + Other Players
        TwoPaneFocusNav.Zone zone = TwoPaneFocusNav.Zone.HELP;
        int idx = 0;
        int selected = 0;

        // Walk DOWN from HELP -> 0 -> 1 -> ... -> 6 -> BACK -> BACK (repeated)
        for (int step = 0; step < leftCount + 3; step++) {
            TwoPaneFocusNav.State st = new TwoPaneFocusNav.State(
                    zone, idx, leftCount, selected, 5, true, idx == 0, false);
            TwoPaneFocusNav.Decision d = TwoPaneFocusNav.decide(st, TwoPaneFocusNav.Key.DOWN);
            assertTrue("DOWN must always be consumed", d.consume);
            assertNotEquals("DOWN in left column must never enter RIGHT_ITEM",
                    TwoPaneFocusNav.Zone.RIGHT_ITEM, d.targetZone);
            if (step < leftCount) {
                assertEquals(TwoPaneFocusNav.Zone.LEFT_CARD, d.targetZone);
                assertEquals(step, d.targetIndex);
                selected = d.targetIndex;
            } else {
                assertEquals(TwoPaneFocusNav.Zone.BACK, d.targetZone);
            }
            zone = d.targetZone;
            idx = d.targetIndex;
        }

        // Walk UP from BACK -> selected (6) -> 5 -> ... -> 0 -> HELP -> HELP (repeated)
        for (int step = 0; step < leftCount + 3; step++) {
            TwoPaneFocusNav.State st = new TwoPaneFocusNav.State(
                    zone, idx, leftCount, selected, 5, true, idx == 0, false);
            TwoPaneFocusNav.Decision d = TwoPaneFocusNav.decide(st, TwoPaneFocusNav.Key.UP);
            assertTrue("UP must always be consumed", d.consume);
            assertNotEquals("UP from BACK or left column must never enter RIGHT_ITEM",
                    TwoPaneFocusNav.Zone.RIGHT_ITEM, d.targetZone);
            if (step == 0) {
                assertEquals(TwoPaneFocusNav.Zone.LEFT_CARD, d.targetZone);
                assertEquals(selected, d.targetIndex);
            } else if (step < leftCount) {
                assertEquals(TwoPaneFocusNav.Zone.LEFT_CARD, d.targetZone);
                assertEquals(leftCount - 1 - step, d.targetIndex);
                selected = d.targetIndex;
            } else {
                assertEquals(TwoPaneFocusNav.Zone.HELP, d.targetZone);
            }
            zone = d.targetZone;
            idx = d.targetIndex;
        }
    }

    // 2. BACK pressing UP returns to currently selected left card (any index), then continues UP in left column
    @Test
    public void backUpReturnsToSelectedLeftCardAndContinuesUpWithoutEnteringRightPane() {
        for (int sel = 0; sel < 7; sel++) {
            TwoPaneFocusNav.State atBack = new TwoPaneFocusNav.State(
                    TwoPaneFocusNav.Zone.BACK, 0, 7, sel, 4, true, false, false);
            TwoPaneFocusNav.Decision up1 = TwoPaneFocusNav.decide(atBack, TwoPaneFocusNav.Key.UP);
            assertTrue(up1.consume);
            assertEquals(TwoPaneFocusNav.Zone.LEFT_CARD, up1.targetZone);
            assertEquals(sel, up1.targetIndex);

            // Second UP continues upward in left column (or HELP from row 0)
            TwoPaneFocusNav.State atCard = new TwoPaneFocusNav.State(
                    up1.targetZone, up1.targetIndex, 7, sel, 4, true, false, false);
            TwoPaneFocusNav.Decision up2 = TwoPaneFocusNav.decide(atCard, TwoPaneFocusNav.Key.UP);
            assertTrue(up2.consume);
            if (sel == 0) {
                assertEquals(TwoPaneFocusNav.Zone.HELP, up2.targetZone);
            } else {
                assertEquals(TwoPaneFocusNav.Zone.LEFT_CARD, up2.targetZone);
                assertEquals(sel - 1, up2.targetIndex);
            }

            // DOWN / LEFT / RIGHT on BACK stay on BACK
            for (TwoPaneFocusNav.Key k : new TwoPaneFocusNav.Key[] {
                    TwoPaneFocusNav.Key.DOWN, TwoPaneFocusNav.Key.LEFT, TwoPaneFocusNav.Key.RIGHT }) {
                TwoPaneFocusNav.Decision stay = TwoPaneFocusNav.decide(atBack, k);
                assertTrue(stay.consume);
                assertEquals(TwoPaneFocusNav.Zone.BACK, stay.targetZone);
            }
        }
    }

    // 3. Sign-out button present (signed-in platform) vs absent (unsigned platform / Other / AI / Keys)
    @Test
    public void signOutPresentVsAbsentNavigation() {
        // Signed-in platform at row 0 (has sign-out)
        TwoPaneFocusNav.State signedInRow0 = new TwoPaneFocusNav.State(
                TwoPaneFocusNav.Zone.LEFT_CARD, 0, 7, 0, 3, true, true, false);
        TwoPaneFocusNav.Decision rightToSignOut = TwoPaneFocusNav.decide(signedInRow0, TwoPaneFocusNav.Key.RIGHT);
        assertTrue(rightToSignOut.consume);
        assertEquals(TwoPaneFocusNav.Zone.SIGN_OUT, rightToSignOut.targetZone);
        assertEquals(0, rightToSignOut.targetIndex);
        assertFalse(rightToSignOut.flushRightBeforeFocus);

        // From SIGN_OUT(0): UP -> HELP, DOWN -> LEFT_CARD(1), LEFT -> LEFT_CARD(0), RIGHT -> RIGHT_ITEM(0) with flush
        TwoPaneFocusNav.State onSignOut0 = new TwoPaneFocusNav.State(
                TwoPaneFocusNav.Zone.SIGN_OUT, 0, 7, 0, 3, true, true, false);
        assertEquals(TwoPaneFocusNav.Zone.HELP, TwoPaneFocusNav.decide(onSignOut0, TwoPaneFocusNav.Key.UP).targetZone);
        TwoPaneFocusNav.Decision soDown = TwoPaneFocusNav.decide(onSignOut0, TwoPaneFocusNav.Key.DOWN);
        assertEquals(TwoPaneFocusNav.Zone.LEFT_CARD, soDown.targetZone);
        assertEquals(1, soDown.targetIndex);
        TwoPaneFocusNav.Decision soLeft = TwoPaneFocusNav.decide(onSignOut0, TwoPaneFocusNav.Key.LEFT);
        assertEquals(TwoPaneFocusNav.Zone.LEFT_CARD, soLeft.targetZone);
        assertEquals(0, soLeft.targetIndex);
        TwoPaneFocusNav.Decision soRight = TwoPaneFocusNav.decide(onSignOut0, TwoPaneFocusNav.Key.RIGHT);
        assertEquals(TwoPaneFocusNav.Zone.RIGHT_ITEM, soRight.targetZone);
        assertEquals(0, soRight.targetIndex);
        assertTrue(soRight.flushRightBeforeFocus);
        assertFalse("CONFIRM on SIGN_OUT lets click trigger sign-out dialog",
                TwoPaneFocusNav.decide(onSignOut0, TwoPaneFocusNav.Key.CONFIRM).consume);

        // Signed-in platform at row 1 (second signed-in): UP -> LEFT_CARD(0), DOWN -> LEFT_CARD(2)
        TwoPaneFocusNav.State onSignOut1 = new TwoPaneFocusNav.State(
                TwoPaneFocusNav.Zone.SIGN_OUT, 1, 7, 1, 3, true, true, false);
        TwoPaneFocusNav.Decision so1Up = TwoPaneFocusNav.decide(onSignOut1, TwoPaneFocusNav.Key.UP);
        assertEquals(TwoPaneFocusNav.Zone.LEFT_CARD, so1Up.targetZone);
        assertEquals(0, so1Up.targetIndex);
        TwoPaneFocusNav.Decision so1Down = TwoPaneFocusNav.decide(onSignOut1, TwoPaneFocusNav.Key.DOWN);
        assertEquals(TwoPaneFocusNav.Zone.LEFT_CARD, so1Down.targetZone);
        assertEquals(2, so1Down.targetIndex);

        // Unsigned platform (no sign-out): RIGHT and CONFIRM enter right pane immediately with flush
        TwoPaneFocusNav.State unsignedRow2 = new TwoPaneFocusNav.State(
                TwoPaneFocusNav.Zone.LEFT_CARD, 2, 7, 2, 4, true, false, false);
        TwoPaneFocusNav.Decision enterRight = TwoPaneFocusNav.decide(unsignedRow2, TwoPaneFocusNav.Key.RIGHT);
        assertTrue(enterRight.consume);
        assertEquals(TwoPaneFocusNav.Zone.RIGHT_ITEM, enterRight.targetZone);
        assertEquals(0, enterRight.targetIndex);
        assertTrue(enterRight.flushRightBeforeFocus);

        TwoPaneFocusNav.Decision enterConfirm = TwoPaneFocusNav.decide(unsignedRow2, TwoPaneFocusNav.Key.CONFIRM);
        assertTrue(enterConfirm.consume);
        assertEquals(TwoPaneFocusNav.Zone.RIGHT_ITEM, enterConfirm.targetZone);
        assertEquals(0, enterConfirm.targetIndex);
        assertTrue(enterConfirm.flushRightBeforeFocus);
    }

    // 4. Right pane navigation: first item UP stays, last item DOWN -> BACK, LEFT -> selected left card
    @Test
    public void rightPaneNavigationStaysAtTopGoesToBackAtBottomAndLeftReturnsToSelected() {
        TwoPaneFocusNav.State topRight = new TwoPaneFocusNav.State(
                TwoPaneFocusNav.Zone.RIGHT_ITEM, 0, 7, 3, 4, true, false, false);
        TwoPaneFocusNav.Decision upAtTop = TwoPaneFocusNav.decide(topRight, TwoPaneFocusNav.Key.UP);
        assertTrue(upAtTop.consume);
        assertEquals(TwoPaneFocusNav.Zone.RIGHT_ITEM, upAtTop.targetZone);
        assertEquals(0, upAtTop.targetIndex);

        TwoPaneFocusNav.Decision leftFromRight = TwoPaneFocusNav.decide(topRight, TwoPaneFocusNav.Key.LEFT);
        assertTrue(leftFromRight.consume);
        assertEquals(TwoPaneFocusNav.Zone.LEFT_CARD, leftFromRight.targetZone);
        assertEquals(3, leftFromRight.targetIndex);

        TwoPaneFocusNav.State bottomRight = new TwoPaneFocusNav.State(
                TwoPaneFocusNav.Zone.RIGHT_ITEM, 3, 7, 3, 4, true, false, false);
        TwoPaneFocusNav.Decision downAtBottom = TwoPaneFocusNav.decide(bottomRight, TwoPaneFocusNav.Key.DOWN);
        assertTrue(downAtBottom.consume);
        assertEquals(TwoPaneFocusNav.Zone.BACK, downAtBottom.targetZone);

        // RIGHT stays in place, CONFIRM passes through to click listener
        assertEquals(TwoPaneFocusNav.Zone.RIGHT_ITEM, TwoPaneFocusNav.decide(bottomRight, TwoPaneFocusNav.Key.RIGHT).targetZone);
        assertFalse(TwoPaneFocusNav.decide(bottomRight, TwoPaneFocusNav.Key.CONFIRM).consume);
    }

    // 5. While right pane is rebuilding: never delegates to system search, keeps focus safe or returns to left card
    @Test
    public void rightPaneRebuildingNeverFallsBackToSystemSearch() {
        TwoPaneFocusNav.State leftWhileRebuilding = new TwoPaneFocusNav.State(
                TwoPaneFocusNav.Zone.LEFT_CARD, 2, 7, 2, 0, true, false, true);
        TwoPaneFocusNav.Decision tryRight = TwoPaneFocusNav.decide(leftWhileRebuilding, TwoPaneFocusNav.Key.RIGHT);
        assertTrue(tryRight.consume);
        assertEquals(TwoPaneFocusNav.Zone.LEFT_CARD, tryRight.targetZone);
        assertEquals(2, tryRight.targetIndex);

        TwoPaneFocusNav.Decision tryConfirm = TwoPaneFocusNav.decide(leftWhileRebuilding, TwoPaneFocusNav.Key.CONFIRM);
        assertTrue(tryConfirm.consume);
        assertEquals(TwoPaneFocusNav.Zone.LEFT_CARD, tryConfirm.targetZone);

        TwoPaneFocusNav.State rightWhileRebuilding = new TwoPaneFocusNav.State(
                TwoPaneFocusNav.Zone.RIGHT_ITEM, 1, 7, 2, 4, true, false, true);
        assertTrue(TwoPaneFocusNav.decide(rightWhileRebuilding, TwoPaneFocusNav.Key.UP).consume);
        assertEquals(TwoPaneFocusNav.Zone.RIGHT_ITEM,
                TwoPaneFocusNav.decide(rightWhileRebuilding, TwoPaneFocusNav.Key.DOWN).targetZone);
        TwoPaneFocusNav.Decision escapeLeft = TwoPaneFocusNav.decide(rightWhileRebuilding, TwoPaneFocusNav.Key.LEFT);
        assertTrue(escapeLeft.consume);
        assertEquals(TwoPaneFocusNav.Zone.LEFT_CARD, escapeLeft.targetZone);
        assertEquals(2, escapeLeft.targetIndex);
    }

    // 6. Page without Help button (Online Subtitle API Keys): UP at row 0 stays at row 0
    @Test
    public void noHelpButtonStaysAtFirstLeftCardOnUp() {
        TwoPaneFocusNav.State row0 = new TwoPaneFocusNav.State(
                TwoPaneFocusNav.Zone.LEFT_CARD, 0, 2, 0, 3, false, false, false);
        TwoPaneFocusNav.Decision up = TwoPaneFocusNav.decide(row0, TwoPaneFocusNav.Key.UP);
        assertTrue(up.consume);
        assertEquals(TwoPaneFocusNav.Zone.LEFT_CARD, up.targetZone);
        assertEquals(0, up.targetIndex);
    }

    // 7. Single-active-focus indicator rules & upgraded White Glass / Help focus constants
    @Test
    public void singleActiveIndicatorAndVisualConstantsMatchSpec() {
        assertTrue(TwoPaneFocusNav.shouldShowLeftActiveBar(TwoPaneFocusNav.Zone.RIGHT_ITEM));
        assertFalse(TwoPaneFocusNav.shouldShowLeftActiveBar(TwoPaneFocusNav.Zone.HELP));
        assertFalse(TwoPaneFocusNav.shouldShowLeftActiveBar(TwoPaneFocusNav.Zone.LEFT_CARD));
        assertFalse(TwoPaneFocusNav.shouldShowLeftActiveBar(TwoPaneFocusNav.Zone.SIGN_OUT));
        assertFalse(TwoPaneFocusNav.shouldShowLeftActiveBar(TwoPaneFocusNav.Zone.BACK));

        assertTrue(TwoPaneFocusNav.shouldShowHelpQuestionBar(true));
        assertFalse(TwoPaneFocusNav.shouldShowHelpQuestionBar(false));

        assertEquals(0x5CFFFFFF, GlassUi.WHITE_GLASS_TOP);
        assertEquals(0x42FFFFFF, GlassUi.WHITE_GLASS_BOTTOM);
        assertEquals(0x80FFFFFF, GlassUi.WHITE_GLASS_BORDER);
        assertEquals(0xFFF2F2F7, GlassUi.HELP_FOCUS_FILL);
        assertEquals(0xFF111111, GlassUi.HELP_FOCUS_TEXT);
        assertEquals(3, GlassUi.ACTIVE_BAR_WIDTH_DP);
        assertEquals(12, GlassUi.ACTIVE_BAR_INSET_V_DP);
        assertEquals(120L, TwoPaneFocusNav.RIGHT_PANE_DEBOUNCE_MS);
    }

    // 8. Warning views in PlatformsPage and AiApiPage must ALWAYS use WRAP_CONTENT height (never fixed height)
    @Test
    public void warningViewsUseWrapContentHeightNotFixedScreenBox() throws Exception {
        File mainJava = new File("src/main/java/com/suboverlay");
        if (!mainJava.isDirectory()) mainJava = new File("app/src/main/java/com/suboverlay");
        assertTrue(mainJava.isDirectory());

        String platSrc = new String(Files.readAllBytes(new File(mainJava, "PlatformsPage.java").toPath()), StandardCharsets.UTF_8);
        assertFalse("PlatformsPage must not assign fixed platWarnH height", platSrc.contains("int platWarnH"));
        assertTrue("PlatformsPage must add platWarn with WRAP_CONTENT height",
                platSrc.contains("a.page.addView(platWarn, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))"));

        String aiSrc = new String(Files.readAllBytes(new File(mainJava, "AiApiPage.java").toPath()), StandardCharsets.UTF_8);
        assertFalse("AiApiPage must not assign fixed boxH height to aiWarn", aiSrc.contains("int boxH ="));
        assertTrue("AiApiPage must add aiWarn with WRAP_CONTENT height",
                aiSrc.contains("rightCol.addView(aiWarn, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))"));
    }

    // 9. Static check: no test file in app/src/test may import or reference com.sun.*
    @Test
    public void noTestFileReferencesComSunPackage() throws Exception {
        File testDir = new File("src/test/java");
        if (!testDir.isDirectory()) testDir = new File("app/src/test/java");
        assertTrue(testDir.isDirectory());
        scanNoComSun(testDir);
    }

    private static void scanNoComSun(File dir) throws Exception {
        File[] files = dir.listFiles();
        if (files == null) return;
        for (File f : files) {
            if (f.isDirectory()) {
                scanNoComSun(f);
            } else if (f.getName().endsWith(".java") && !f.getName().equals("TwoPaneFocusNavTest.java")) {
                String content = new String(Files.readAllBytes(f.toPath()), StandardCharsets.UTF_8);
                assertFalse("Test file must not reference com.sun.*: " + f.getName(),
                        content.contains("com.sun."));
            }
        }
    }
}
