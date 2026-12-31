package com.suboverlay;

import org.junit.Test;

import static org.junit.Assert.*;

/**
 * Unit tests for TV AI API left-pane scroll positioning after page rebuild.
 */
public class AiApiPageTest {

    @Test
    public void alreadyVisibleTopItemKeepsScrollAtTop() {
        assertEquals(0, AiApiPage.computeTvLeftScrollY(0, 400, 1400, 6, 66));
        assertEquals(0, AiApiPage.computeTvLeftScrollY(0, 400, 1400, 330, 396));
    }

    @Test
    public void lowerSelectedItemScrollsToFullyVisiblePosition() {
        // Simulates MiniMax (~12th of 20 items) when leftScroll resets to 0 after rebuild
        int viewportH = 400;
        int contentH = 1400;
        int itemTop = 720;
        int itemBottom = 780;

        int targetY = AiApiPage.computeTvLeftScrollY(0, viewportH, contentH, itemTop, itemBottom);
        assertTrue("Selected item top must be visible", targetY <= itemTop);
        assertTrue("Selected item bottom must be visible", targetY + viewportH >= itemBottom);
        assertTrue("Target scroll must stay within bounds", targetY >= 0 && targetY <= contentH - viewportH);
        assertEquals(550, targetY);
    }

    @Test
    public void lastItemClampsToMaxScrollAndIsFullyVisible() {
        int viewportH = 400;
        int contentH = 1400;
        int itemTop = 1340;
        int itemBottom = 1400;

        int targetY = AiApiPage.computeTvLeftScrollY(0, viewportH, contentH, itemTop, itemBottom);
        assertEquals(1000, targetY);
        assertTrue(targetY <= itemTop && targetY + viewportH >= itemBottom);
    }

    @Test
    public void partiallyClippedItemScrollsUntilCompletelyVisible() {
        int viewportH = 400;
        int contentH = 1400;
        int itemTop = 370;
        int itemBottom = 430;

        int targetY = AiApiPage.computeTvLeftScrollY(0, viewportH, contentH, itemTop, itemBottom);
        assertTrue(targetY <= itemTop);
        assertTrue(targetY + viewportH >= itemBottom);
    }

    @Test
    public void itemAboveCurrentScrollScrollsUpIntoView() {
        int viewportH = 400;
        int contentH = 1400;
        int itemTop = 120;
        int itemBottom = 180;

        int targetY = AiApiPage.computeTvLeftScrollY(600, viewportH, contentH, itemTop, itemBottom);
        assertTrue(targetY <= itemTop);
        assertTrue(targetY + viewportH >= itemBottom);
    }

    @Test
    public void shortContentAndInvalidDimensionsAreSafe() {
        assertEquals(0, AiApiPage.computeTvLeftScrollY(0, 400, 300, 240, 300));
        assertEquals(0, AiApiPage.computeTvLeftScrollY(0, 0, 1400, 720, 780));
        assertEquals(0, AiApiPage.computeTvLeftScrollY(0, 400, 0, 720, 780));
        assertEquals(0, AiApiPage.computeTvLeftScrollY(-10, 0, 1400, 10, 50));
    }

    @Test
    public void customProviderUsesServerAddressLabelWhileDoubaoKeepsEndpointId() {
        assertTrue(AiApiPage.useServerAddressLabelForEndpoint("custom"));
        assertFalse(AiApiPage.useServerAddressLabelForEndpoint("doubao"));
        assertFalse(AiApiPage.useServerAddressLabelForEndpoint("gemini"));
        assertFalse(AiApiPage.useServerAddressLabelForEndpoint(""));
        assertFalse(AiApiPage.useServerAddressLabelForEndpoint(null));
    }
}
