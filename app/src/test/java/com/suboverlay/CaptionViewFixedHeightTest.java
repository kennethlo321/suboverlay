package com.suboverlay;

import android.view.Gravity;
import android.view.View;
import org.junit.Test;

import static org.junit.Assert.*;

/**
 * Unit tests for TV fixed-height overlay window calculations, device selection,
 * top/bottom alignment, grow-only overflow rebuild rules, per-cue visibility rules,
 * and disabled window animations across all overlay windows.
 */
public class CaptionViewFixedHeightTest {

    @Test
    public void selectsFixedHeightOnTvOrNonTouchAndWrapContentOnTouchDevices() {
        // Android TV / Fire TV (no touchscreen)
        assertTrue(CaptionView.shouldUseFixedOverlayHeight(true, false));
        // TV UI mode even if device reports touchscreen
        assertTrue(CaptionView.shouldUseFixedOverlayHeight(true, true));
        // Non-TV box without touchscreen
        assertTrue(CaptionView.shouldUseFixedOverlayHeight(false, false));
        // Phone / tablet with touchscreen keeps WRAP_CONTENT
        assertFalse(CaptionView.shouldUseFixedOverlayHeight(false, true));
    }

    @Test
    public void alignsContentToWindowEdgeForTopAndBottom() {
        assertEquals(Gravity.CENTER_HORIZONTAL | Gravity.TOP, CaptionView.contentGravityFor(true));
        assertEquals(Gravity.CENTER_HORIZONTAL | Gravity.BOTTOM, CaptionView.contentGravityFor(false));
    }

    @Test
    public void fixedHeightScalesWithSubtitleSizeSingleBilingualAndCapsAt60Percent() {
        int w = 1920;
        int h = 1080;
        int cap60 = Math.round(h * 0.60f); // 648 px

        int single50 = CaptionView.fixedOverlayHeightPx(CaptionView.MODE_BOTH, false, w, h, 50, 50);
        int single100 = CaptionView.fixedOverlayHeightPx(CaptionView.MODE_BOTH, false, w, h, 100, 100);
        int single150 = CaptionView.fixedOverlayHeightPx(CaptionView.MODE_BOTH, false, w, h, 150, 150);
        int single200 = CaptionView.fixedOverlayHeightPx(CaptionView.MODE_BOTH, false, w, h, 200, 200);

        // Monotonically increases with scale and fits at least 3 lines of main text
        assertTrue(single50 > 0);
        assertTrue(single50 < single100);
        assertTrue(single100 < single150);
        assertTrue(single150 < single200);
        assertTrue(single100 >= Math.ceil(CaptionView.textSizePx(w, h, 100, false) * 3f));
        assertTrue(single200 <= cap60);

        // MODE_MAIN_ONLY matches single-language MODE_BOTH
        assertEquals(single100,
                CaptionView.fixedOverlayHeightPx(CaptionView.MODE_MAIN_ONLY, true, w, h, 100, 100));

        // Bilingual in same window adds room for 3 lines of secondary subtitle
        int bi100 = CaptionView.fixedOverlayHeightPx(CaptionView.MODE_BOTH, true, w, h, 100, 100);
        int sub100 = CaptionView.fixedOverlayHeightPx(CaptionView.MODE_SUB_ONLY, false, w, h, 100, 100);
        assertEquals(single100 + sub100, bi100);
        assertTrue(bi100 <= cap60);

        // Bilingual at 200% exceeds 60% of 1080p and must clamp to 60% cap
        int bi200 = CaptionView.fixedOverlayHeightPx(CaptionView.MODE_BOTH, true, w, h, 200, 200);
        assertEquals(cap60, bi200);

        // Notice window fits 3 lines of notice text and stays well within cap
        int noticeH = CaptionView.fixedOverlayHeightPx(CaptionView.MODE_NOTICE, false, w, h, 100, 100);
        assertTrue(noticeH >= Math.ceil(CaptionView.noticeTextSizePx(w, h) * 3f));
        assertTrue(noticeH <= cap60);

        // 4K TV (3840x2160) clamps at 60% of 2160 = 1296 px
        int cap4k = Math.round(2160 * 0.60f);
        assertEquals(cap4k,
                CaptionView.fixedOverlayHeightPx(CaptionView.MODE_BOTH, true, 3840, 2160, 200, 200));
    }

    @Test
    public void overflowCheckGrowsOnlyNeverShrinksAndBoundsToAvailableScreen() {
        int initial = 238;
        int available = 1031;

        // Shorter cue must never shrink the window
        assertEquals(initial, CaptionView.nextFixedHeightOnOverflow(initial, 90, available));
        // Exact fit does not rebuild
        assertEquals(initial, CaptionView.nextFixedHeightOnOverflow(initial, initial, available));
        // Overflow triggers growth to required height
        assertEquals(320, CaptionView.nextFixedHeightOnOverflow(initial, 320, available));
        // Overflow beyond available screen height clamps to available screen height
        assertEquals(available, CaptionView.nextFixedHeightOnOverflow(initial, 1200, available));
        // Once at available screen height, further overflow returns same height (no rebuild loop)
        assertEquals(available, CaptionView.nextFixedHeightOnOverflow(available, 1200, available));
    }

    @Test
    public void tvKeepsRootVisibleBetweenCuesAndHidesInnerContentWhenEmpty() {
        boolean tvFixed = CaptionView.shouldUseFixedOverlayHeight(true, false);
        assertTrue(CaptionView.keepRootVisibleBetweenCues(tvFixed));

        // Cue showing: root stays VISIBLE and inner text is VISIBLE
        assertEquals(View.VISIBLE, CaptionView.rootVisibilityFor(tvFixed, true));
        assertEquals(View.VISIBLE, CaptionView.childVisibilityFor(true, View.GONE));
        assertTrue(CaptionView.hasVisibleContent(View.VISIBLE, View.VISIBLE, View.GONE));

        // Gap between cues (no subtitle): root stays VISIBLE, inner text is GONE, content hidden
        assertEquals(View.VISIBLE, CaptionView.rootVisibilityFor(tvFixed, false));
        assertEquals(View.GONE, CaptionView.childVisibilityFor(false, View.GONE));
        assertFalse(CaptionView.hasVisibleContent(View.VISIBLE, View.GONE, View.GONE));

        // Next cue showing: root stays VISIBLE (no INVISIBLE -> VISIBLE window transition)
        assertEquals(View.VISIBLE, CaptionView.rootVisibilityFor(tvFixed, true));
        assertTrue(CaptionView.hasVisibleContent(View.VISIBLE, View.VISIBLE, View.VISIBLE));
    }

    @Test
    public void phoneKeepsOriginalRootVisibilityToggling() {
        boolean phoneFixed = CaptionView.shouldUseFixedOverlayHeight(false, true);
        assertFalse(CaptionView.keepRootVisibleBetweenCues(phoneFixed));

        assertEquals(View.VISIBLE, CaptionView.rootVisibilityFor(phoneFixed, true));
        assertEquals(View.INVISIBLE, CaptionView.rootVisibilityFor(phoneFixed, false));
        assertFalse(CaptionView.hasVisibleContent(View.INVISIBLE, View.VISIBLE, View.GONE));
    }

    @Test
    public void allThreeOverlayWindowTypesDisableWindowAnimations() {
        int noAnim = R.style.SubOverlay_NoWindowAnimation;
        assertNotEquals(0, noAnim);

        // Main subtitle window (combined and split)
        assertEquals(noAnim, CaptionService.overlayWindowAnimationsFor(CaptionView.MODE_BOTH));
        assertEquals(noAnim, CaptionService.overlayWindowAnimationsFor(CaptionView.MODE_MAIN_ONLY));
        // Secondary subtitle window
        assertEquals(noAnim, CaptionService.overlayWindowAnimationsFor(CaptionView.MODE_SUB_ONLY));
        // Status notice window
        assertEquals(noAnim, CaptionService.overlayWindowAnimationsFor(CaptionView.MODE_NOTICE));
    }
}
