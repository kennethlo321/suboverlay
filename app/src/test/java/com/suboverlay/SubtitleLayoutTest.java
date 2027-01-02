package com.suboverlay;

import org.junit.Test;

import static org.junit.Assert.*;

/**
 * Exhaustive unit tests for SubtitleLayout covering all 6 x 7 position presets,
 * 50%..200% (step 25%) main/sub scale pairs, 0..10 lines each, and 5 TV/phone/tablet resolutions.
 */
public class SubtitleLayoutTest {

    private static final int[][] SCREENS = {
            { 1920, 1080 },
            { 1280, 720 },
            { 3840, 2160 },
            { 1080, 2400 },
            { 2400, 1080 },
    };

    private static final int[] SCALES = { 50, 75, 100, 125, 150, 175, 200 };

    private static int measuredHeightForLines(int screenW, int screenH, int scalePct, boolean secondary, int lines) {
        if (lines <= 0) return 0;
        float textPx = CaptionView.textSizePx(screenW, screenH, scalePct, secondary);
        int edge = Math.max(1, Math.round(textPx / 8f));
        int vPad = (edge / 2) * 2;
        return (int) Math.ceil(textPx * CaptionView.FIXED_LINE_HEIGHT_MULT * lines) + vPad;
    }

    @Test
    public void exhaustiveMatrixNeverClipsOrOverlapsAndPreservesNormalScale() {
        long checked = 0;
        for (int[] screen : SCREENS) {
            int w = screen[0];
            int h = screen[1];
            for (String mainPos : SubtitleLayout.MAIN_POSITIONS) {
                for (String subPos : SubtitleLayout.SUB_POSITIONS) {
                    boolean isFollow = "follow".equals(subPos);
                    boolean mainTop = CaptionView.isTopPos(mainPos);
                    boolean subTop = isFollow ? mainTop : CaptionView.isTopPos(subPos);
                    boolean sameSide = isFollow || (mainTop == subTop);
                    boolean secondAboveMain = sameSide && SubtitleLayout.isSecondAboveMain(mainPos, subPos);

                    for (int mainScale : SCALES) {
                        for (int subScale : SCALES) {
                            for (int mainLines = 0; mainLines <= 10; mainLines++) {
                                int mainH = measuredHeightForLines(w, h, mainScale, false, mainLines);
                                for (int subLines = 0; subLines <= 10; subLines++) {
                                    int subH = measuredHeightForLines(w, h, subScale, true, subLines);
                                    SubtitleLayout.Result r = SubtitleLayout.compute(
                                            w, h, mainPos, subPos, mainScale, subScale, mainH, subH);
                                    checked++;

                                    assertTrue("scale out of range",
                                            r.scale >= SubtitleLayout.MIN_SCALE && r.scale <= 1.0f);

                                    if (mainLines > 0) {
                                        assertTrue("main should be present", r.mainPresent);
                                        assertTrue("mainTopPx < 0", r.mainTopPx >= 0);
                                        assertTrue("mainBottomPx <= mainTopPx", r.mainBottomPx > r.mainTopPx);
                                        assertTrue("mainBottomPx > screenH", r.mainBottomPx <= h);
                                    } else {
                                        assertFalse("main should be absent", r.mainPresent);
                                    }

                                    if (subLines > 0) {
                                        assertTrue("sub should be present", r.subPresent);
                                        assertTrue("subTopPx < 0", r.subTopPx >= 0);
                                        assertTrue("subBottomPx <= subTopPx", r.subBottomPx > r.subTopPx);
                                        assertTrue("subBottomPx > screenH", r.subBottomPx <= h);
                                    } else {
                                        assertFalse("sub should be absent", r.subPresent);
                                    }

                                    if (mainLines > 0 && subLines > 0) {
                                        boolean noOverlap = r.mainBottomPx <= r.subTopPx || r.subBottomPx <= r.mainTopPx;
                                        assertTrue("overlap at " + w + "x" + h + " " + mainPos + "/" + subPos
                                                + " " + mainScale + "%/" + subScale + "% lines=" + mainLines + "/" + subLines,
                                                noOverlap);

                                        if (isFollow || mainPos.equals(subPos)) {
                                            assertTrue("follow/equal must keep main above sub",
                                                    r.mainBottomPx <= r.subTopPx);
                                        } else if (sameSide) {
                                            if (secondAboveMain) {
                                                assertTrue("same-side order must keep sub above main",
                                                        r.subBottomPx <= r.mainTopPx);
                                            } else {
                                                assertTrue("same-side order must keep main above sub",
                                                        r.mainBottomPx <= r.subTopPx);
                                            }
                                        } else {
                                            if (mainTop) {
                                                assertTrue("opposite-side main(top) must stay above sub(bottom)",
                                                        r.mainBottomPx <= r.subTopPx);
                                            } else {
                                                assertTrue("opposite-side sub(top) must stay above main(bottom)",
                                                        r.subBottomPx <= r.mainTopPx);
                                            }
                                        }
                                    }

                                    // Normal length (<= 2 lines each at 100%) must never be shrunk
                                    if (mainScale == 100 && subScale == 100 && mainLines <= 2 && subLines <= 2) {
                                        assertEquals("normal cue should not shrink at " + w + "x" + h
                                                + " " + mainPos + "/" + subPos,
                                                1.0f, r.scale, 0.0001f);
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
        assertEquals(5L * 6 * 7 * 7 * 7 * 11 * 11, checked);
    }

    @Test
    public void bottomEdgeMainAndBottomHighSubAt200PercentNeverOverlapAndPreserveOrder() {
        int w = 1920, h = 1080;
        // 617 + 426 + 9 (bottom_edge margin) + 9 (gap) = 1061 <= 1080: fits without shrinking
        int mainH = 617;
        int subH = 426;
        SubtitleLayout.Result fitsR = SubtitleLayout.compute(
                w, h, "bottom_edge", "bottom_high", 200, 200, mainH, subH);

        assertTrue(fitsR.mainTopPx >= 0 && fitsR.mainBottomPx <= h);
        assertTrue(fitsR.subTopPx >= 0 && fitsR.subBottomPx <= h);
        assertTrue("sub (bottom_high) must stay strictly above main (bottom_edge)",
                fitsR.subBottomPx <= fitsR.mainTopPx);
        assertEquals("617 + 426 fits inside 1080 and must keep scale == 1.0",
                1.0f, fitsR.scale, 0.0001f);

        // Truly oversized pair: 700 + 500 + 9 + 9 = 1218 > 1080 -> must auto-shrink proportionally
        SubtitleLayout.Result shrinkR = SubtitleLayout.compute(
                w, h, "bottom_edge", "bottom_high", 200, 200, 700, 500);
        assertTrue(shrinkR.mainTopPx >= 0 && shrinkR.mainBottomPx <= h);
        assertTrue(shrinkR.subTopPx >= 0 && shrinkR.subBottomPx <= h);
        assertTrue("oversized sub (bottom_high) must stay strictly above main (bottom_edge)",
                shrinkR.subBottomPx <= shrinkR.mainTopPx);
        assertTrue("truly oversized pair must auto-shrink proportionally", shrinkR.scale < 1.0f);

        // Short cues keep exact user margins without shrinking
        SubtitleLayout.Result shortR = SubtitleLayout.compute(
                w, h, "bottom_edge", "bottom_high", 100, 100, 60, 50);
        assertEquals(1.0f, shortR.scale, 0.0001f);
        assertEquals(h - SubtitleLayout.marginForHeight(h, "bottom_edge"), shortR.mainBottomPx);
        assertEquals(h - SubtitleLayout.marginForHeight(h, "bottom_high"), shortR.subBottomPx);
    }

    @Test
    public void binarySearchFindsMaxFittingScaleWithinThreePercentWithLineReflow() {
        // Simulate realistic text reflow: at scale s, each line fits floor(16 / s) chars,
        // and each line is (120 * s) px tall. With 96 chars and 500px available height:
        // at s=1.0 -> 6 lines * 120 = 720px (overflows).
        // Naive one-shot ratio 500/720 = 0.694, whereas true max fitting scale is much higher
        // because shrinking reduces wrapped line count.
        final int totalChars = 96;
        final int availH = 500;
        final int[] lastAppliedHeight = new int[1];

        java.util.function.Function<Float, Integer> measure = s -> {
            int charsPerLine = Math.max(1, (int) Math.floor(16.0 / s));
            int lines = (totalChars + charsPerLine - 1) / charsPerLine;
            return (int) Math.ceil(lines * 120.0 * s);
        };

        // Reference brute-force true max scale at 0.001 resolution
        float trueMax = SubtitleLayout.MIN_SCALE;
        for (int step = 1000; step >= 50; step--) {
            float s = step / 1000f;
            if (measure.apply(s) <= availH) {
                trueMax = s;
                break;
            }
        }

        float found = SubtitleLayout.findMaxFittingScale(s -> {
            int h = measure.apply(s);
            lastAppliedHeight[0] = h;
            return h <= availH;
        });

        assertTrue("found scale must fit", lastAppliedHeight[0] <= availH);
        assertTrue("found scale must be within 3% of true max (found=" + found + ", trueMax=" + trueMax + ")",
                found >= trueMax - 0.03f && found <= trueMax + 0.001f);
        // Must beat naive single-shot ratio (500/720 = 0.694) substantially due to reflow
        assertTrue("binary search must avoid overshrinking (found=" + found + ")", found > 0.78f);

        // Already fitting at 1.0 returns 1.0 immediately
        final int[] calls = { 0 };
        float exact = SubtitleLayout.findMaxFittingScale(s -> {
            calls[0]++;
            return true;
        });
        assertEquals(1.0f, exact, 0.0001f);
        assertEquals(1, calls[0]);
    }

    @Test
    public void singleWindowPhoneHeightsNeverClipOrOverlapIncludingNotice() {
        // { windowW, windowH, fullScreenW, fullScreenH }
        int[][] windows = {
                { 1080, 1857, 1080, 1920 }, // portrait phone with 63px bottom bar
                { 1920, 1017, 1920, 1080 }, // landscape phone with 63px bottom bar
                { 1080, 1920, 1080, 1920 }, // portrait phone full height (bars hidden)
                { 1920, 1080, 1920, 1080 }, // landscape phone full height (bars hidden)
        };
        int[] testScales = { 50, 100, 200 };
        int[] testLines = { 1, 3, 6 };

        for (int[] cfg : windows) {
            int winW = cfg[0];
            int winH = cfg[1];
            int fullW = cfg[2];
            int fullH = cfg[3];

            for (String mainPos : SubtitleLayout.MAIN_POSITIONS) {
                for (String subPos : SubtitleLayout.SUB_POSITIONS) {
                    for (int mainScale : testScales) {
                        for (int subScale : testScales) {
                            for (int lines : testLines) {
                                // Font size base stays anchored to full screen short edge
                                int mainH = measuredHeightForLines(fullW, fullH, mainScale, false, lines);
                                int subH = measuredHeightForLines(fullW, fullH, subScale, true, lines);
                                SubtitleLayout.Result r = SubtitleLayout.compute(
                                        winW, winH, mainPos, subPos, mainScale, subScale, mainH, subH);

                                assertTrue("mainTopPx < 0", r.mainTopPx >= 0);
                                assertTrue("mainBottomPx > winH", r.mainBottomPx <= winH);
                                assertTrue("subTopPx < 0", r.subTopPx >= 0);
                                assertTrue("subBottomPx > winH", r.subBottomPx <= winH);
                                assertTrue("overlap at " + winW + "x" + winH + " " + mainPos + "/" + subPos
                                                + " " + mainScale + "%/" + subScale + "%",
                                        r.mainBottomPx <= r.subTopPx || r.subBottomPx <= r.mainTopPx);

                                // Notice available height at top_edge and bottom_edge stays strictly inside [0, winH]
                                // and never overlaps main or sub subtitles
                                int topEdgeM = SubtitleLayout.marginForHeight(winH, "top_edge");
                                int availTop = SubtitleLayout.availableNoticeHeightPx(winH, true, topEdgeM, r);
                                assertTrue(availTop >= 1 && topEdgeM + availTop <= winH);

                                int botEdgeM = SubtitleLayout.marginForHeight(winH, "bottom_edge");
                                int availBot = SubtitleLayout.availableNoticeHeightPx(winH, false, botEdgeM, r);
                                assertTrue(availBot >= 1 && (winH - botEdgeM) - availBot >= 0);
                            }
                        }
                    }
                }
            }
        }
    }

    @Test
    public void tvParametersAndLayoutRemainIdenticalAndPhoneAlphaWithinTouchLimit() {
        // Phone single-window alpha must stay <= 0.8f for Android 12+ touch pass-through
        assertTrue("PHONE_OVERLAY_ALPHA must be <= 0.8f",
                CaptionService.PHONE_OVERLAY_ALPHA > 0f && CaptionService.PHONE_OVERLAY_ALPHA <= 0.8f);

        // TV device mode selection and visibility rules unchanged
        assertTrue(CaptionView.shouldUseFixedOverlayHeight(true, false));
        assertTrue(CaptionView.shouldUseFixedOverlayHeight(true, true));
        assertTrue(CaptionView.shouldUseFixedOverlayHeight(false, false));
        assertFalse(CaptionView.shouldUseFixedOverlayHeight(false, true));
        assertTrue(CaptionView.keepRootVisibleBetweenCues(true));
        assertFalse(CaptionView.keepRootVisibleBetweenCues(false));
        assertEquals(R.style.SubOverlay_NoWindowAnimation,
                CaptionService.overlayWindowAnimationsFor(CaptionView.MODE_BOTH));
        assertEquals(R.style.SubOverlay_NoWindowAnimation,
                CaptionService.overlayWindowAnimationsFor(CaptionView.MODE_MAIN_ONLY));
        assertEquals(R.style.SubOverlay_NoWindowAnimation,
                CaptionService.overlayWindowAnimationsFor(CaptionView.MODE_SUB_ONLY));
        assertEquals(R.style.SubOverlay_NoWindowAnimation,
                CaptionService.overlayWindowAnimationsFor(CaptionView.MODE_NOTICE));

        // TV 1920x1080 exact margin, horizontal padding, and layout preservation
        int w = 1920, h = 1080;
        assertEquals(Math.round(h * 0.008f), SubtitleLayout.marginForHeight(h, "bottom_edge"));
        assertEquals(Math.round(h * 0.045f), SubtitleLayout.marginForHeight(h, "bottom"));
        assertEquals(Math.round(h * 0.115f), SubtitleLayout.marginForHeight(h, "bottom_high"));
        assertEquals(Math.round(h * 0.008f), SubtitleLayout.marginForHeight(h, "top_edge"));
        assertEquals(Math.round(h * 0.045f), SubtitleLayout.marginForHeight(h, "top"));
        assertEquals(Math.round(h * 0.115f), SubtitleLayout.marginForHeight(h, "top_low"));
        assertEquals(w / 10, CaptionView.horizontalPaddingFor(CaptionView.MODE_BOTH, w, h));
        assertEquals(CaptionView.noticeHorizontalPaddingPx(w, h),
                CaptionView.horizontalPaddingFor(CaptionView.MODE_NOTICE, w, h));
    }
}
