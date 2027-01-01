package com.suboverlay;

import org.junit.Test;
import static org.junit.Assert.*;

/**
 * Pure JVM unit tests for auto-prompt update modal gating (Updater.shouldAutoPromptUpdate)
 * and TV/tablet horizontal settingRow right-hand width capping (GlassUi.horizontalRightMaxWidth).
 */
public class UpdatePromptTest {

    @Test
    public void autoPromptOnlyInAutoCheckMode() {
        assertTrue(Updater.shouldAutoPromptUpdate(
                Updater.MODE_AUTO_CHECK, "1.2.0", null, false));
        assertFalse(Updater.shouldAutoPromptUpdate(
                Updater.MODE_AUTO_UPDATE, "1.2.0", null, false));
        assertFalse(Updater.shouldAutoPromptUpdate(
                Updater.MODE_OFF, "1.2.0", null, false));
        assertFalse(Updater.shouldAutoPromptUpdate(
                null, "1.2.0", null, false));
        assertFalse(Updater.shouldAutoPromptUpdate(
                "unknown_mode", "1.2.0", null, false));
    }

    @Test
    public void autoPromptSkippedWhenSameVersionAlreadyPrompted() {
        assertFalse(Updater.shouldAutoPromptUpdate(
                Updater.MODE_AUTO_CHECK, "1.2.0", "1.2.0", false));
        assertFalse(Updater.shouldAutoPromptUpdate(
                Updater.MODE_AUTO_CHECK, "1.2", "1.2.0", false));
        assertFalse(Updater.shouldAutoPromptUpdate(
                Updater.MODE_AUTO_CHECK, "1.1.9", "1.2.0", false));
    }

    @Test
    public void autoPromptTriggersAgainForNewerVersion() {
        assertTrue(Updater.shouldAutoPromptUpdate(
                Updater.MODE_AUTO_CHECK, "1.2.1", "1.2.0", false));
        assertTrue(Updater.shouldAutoPromptUpdate(
                Updater.MODE_AUTO_CHECK, "1.10.0", "1.2.0", false));
        assertTrue(Updater.shouldAutoPromptUpdate(
                Updater.MODE_AUTO_CHECK, "2.0.0", "1.9.9", false));
        assertTrue(Updater.shouldAutoPromptUpdate(
                Updater.MODE_AUTO_CHECK, "1.2.0", "", false));
    }

    @Test
    public void autoPromptSkippedWhenOnboardingOrWhatsNewShown() {
        assertFalse(Updater.shouldAutoPromptUpdate(
                Updater.MODE_AUTO_CHECK, "1.2.0", null, true));
        assertFalse(Updater.shouldAutoPromptUpdate(
                Updater.MODE_AUTO_CHECK, "2.0.0", "1.2.0", true));
    }

    @Test
    public void autoPromptSkippedWhenNoNewVersionAvailable() {
        assertFalse(Updater.shouldAutoPromptUpdate(
                Updater.MODE_AUTO_CHECK, null, null, false));
        assertFalse(Updater.shouldAutoPromptUpdate(
                Updater.MODE_AUTO_CHECK, "", null, false));
        assertFalse(Updater.shouldAutoPromptUpdate(
                Updater.MODE_AUTO_CHECK, "   ", null, false));
    }

    @Test
    public void horizontalSettingRowKeepsShortValuesUntouchedAndCapsLongValues() {
        // 800dp TV row: short value stays uncapped (Integer.MAX_VALUE)
        assertEquals(Integer.MAX_VALUE,
                GlassUi.horizontalRightMaxWidth(800, 140, 90, 72, 12));
        // Normal cycleRow ("◀   Auto Check   ▶") stays uncapped
        assertEquals(Integer.MAX_VALUE,
                GlassUi.horizontalRightMaxWidth(800, 160, 180, 72, 12));

        // Long release notes on TV: capped at 60% of 800 = 480, leaving 308 >= 150 for title
        int tvCap = GlassUi.horizontalRightMaxWidth(800, 150, 1200, 72, 12);
        assertEquals(480, tvCap);
        assertTrue(800 - 12 - tvCap >= 150);

        // Tablet row with long title + medium-long value: title width takes priority
        // avail=500, gap=12, title=280 -> remaining=208 (< 60% of 500 = 300)
        int tabletCap = GlassUi.horizontalRightMaxWidth(500, 280, 260, 72, 12);
        assertEquals(208, tabletCap);
        assertTrue(500 - 12 - tabletCap >= 280);

        // Extreme title + short value: short value is not crushed to zero
        assertEquals(Integer.MAX_VALUE,
                GlassUi.horizontalRightMaxWidth(500, 460, 50, 72, 12));

        // Invalid / empty dimensions return uncapped
        assertEquals(Integer.MAX_VALUE,
                GlassUi.horizontalRightMaxWidth(0, 100, 200, 72, 12));
        assertEquals(Integer.MAX_VALUE,
                GlassUi.horizontalRightMaxWidth(800, 100, 0, 72, 12));
    }
}
