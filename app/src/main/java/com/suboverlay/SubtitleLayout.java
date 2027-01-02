package com.suboverlay;

/**
 * Pure vertical layout and proportional auto-shrink calculator for main and secondary subtitles.
 * Guarantees that for all 6 x 7 position presets, all 50%..200% sizes, all line counts, and all
 * screen resolutions (TV, landscape/portrait phone & tablet):
 * - Both subtitle blocks stay strictly within [0, screenHeightPx].
 * - Main and secondary subtitles never overlap (same-side different preset, same-side follow/equal,
 *   or opposite-side tall cues).
 * - Normal-length cues keep scale == 1.0f and preserve exact existing margins and ordering.
 */
final class SubtitleLayout {
    static final String[] MAIN_POSITIONS = {
            "bottom_edge", "bottom", "bottom_high", "top_edge", "top", "top_low"
    };
    static final String[] SUB_POSITIONS = {
            "follow", "bottom_edge", "bottom", "bottom_high", "top_edge", "top", "top_low"
    };

    static final float MIN_SCALE = 0.05f;
    static final int BINARY_SEARCH_ITERS = 8;

    interface FitPredicate {
        /** Applies `scale` in [MIN_SCALE, 1.0f] and returns true iff the measured layout fits. */
        boolean fitsAtScale(float scale);
    }

    /**
     * Finds the largest scale in [MIN_SCALE, 1.0f] where `predicate.fitsAtScale(scale)` is true,
     * using binary search (8 iterations; precision < 0.4%, well within 3% of the true maximum).
     * Leaves the predicate applied at the winning scale on return.
     */
    static float findMaxFittingScale(FitPredicate predicate) {
        if (predicate.fitsAtScale(1.0f)) return 1.0f;
        float lo = MIN_SCALE;
        float hi = 1.0f;
        float best = MIN_SCALE;
        for (int i = 0; i < BINARY_SEARCH_ITERS; i++) {
            float mid = (lo + hi) * 0.5f;
            if (predicate.fitsAtScale(mid)) {
                best = mid;
                lo = mid;
            } else {
                hi = mid;
            }
        }
        predicate.fitsAtScale(best);
        return best;
    }

    static final class Result {
        final int mainTopPx;
        final int mainBottomPx;
        final int subTopPx;
        final int subBottomPx;
        final float scale;
        final boolean mainPresent;
        final boolean subPresent;

        Result(int mainTopPx, int mainBottomPx, int subTopPx, int subBottomPx,
               float scale, boolean mainPresent, boolean subPresent) {
            this.mainTopPx = mainTopPx;
            this.mainBottomPx = mainBottomPx;
            this.subTopPx = subTopPx;
            this.subBottomPx = subBottomPx;
            this.scale = scale;
            this.mainPresent = mainPresent;
            this.subPresent = subPresent;
        }
    }

    /**
     * Pure available vertical height (px) for a status notice placed at `marginPx` from either the
     * top or bottom edge of `windowHeightPx`, strictly avoiding overlap with any laid-out main or
     * secondary subtitle block (leaving at least `gapForHeight(windowHeightPx)` between them).
     */
    static int availableNoticeHeightPx(int windowHeightPx, boolean noticeTop, int marginPx, Result subLayout) {
        if (windowHeightPx <= 0) return 0;
        int gap = gapForHeight(windowHeightPx);
        if (noticeTop) {
            int top = Math.max(0, Math.min(windowHeightPx, marginPx));
            int maxBottom = windowHeightPx;
            if (subLayout != null) {
                if (subLayout.mainPresent && subLayout.mainTopPx >= top) {
                    maxBottom = Math.min(maxBottom, subLayout.mainTopPx - gap);
                }
                if (subLayout.subPresent && subLayout.subTopPx >= top) {
                    maxBottom = Math.min(maxBottom, subLayout.subTopPx - gap);
                }
            }
            return Math.max(1, maxBottom - top);
        } else {
            int bottom = Math.max(0, Math.min(windowHeightPx, windowHeightPx - Math.max(0, marginPx)));
            int minTop = 0;
            if (subLayout != null) {
                if (subLayout.mainPresent && subLayout.mainBottomPx <= bottom) {
                    minTop = Math.max(minTop, subLayout.mainBottomPx + gap);
                }
                if (subLayout.subPresent && subLayout.subBottomPx <= bottom) {
                    minTop = Math.max(minTop, subLayout.subBottomPx + gap);
                }
            }
            return Math.max(1, bottom - minTop);
        }
    }

    private SubtitleLayout() {}

    static int marginForHeight(int screenHeightPx, String pos) {
        float frac;
        if ("bottom_edge".equals(pos) || "top_edge".equals(pos)) frac = 0.008f;
        else if ("bottom_high".equals(pos) || "top_low".equals(pos)) frac = 0.115f;
        else frac = 0.045f;
        return Math.max(0, Math.round(screenHeightPx * frac));
    }

    static int gapForHeight(int screenHeightPx) {
        return Math.max(4, Math.round(screenHeightPx * 0.008f));
    }

    static boolean isSameSide(String mainPos, String subPos) {
        if (subPos == null || subPos.isEmpty() || "follow".equals(subPos)) return true;
        return CaptionView.isTopPos(mainPos) == CaptionView.isTopPos(subPos);
    }

    /**
     * Returns true when both subtitles share the same edge in one window and the secondary subtitle
     * should be placed visually above the main subtitle (e.g. main=bottom_edge & sub=bottom_high,
     * or main=top_low & sub=top_edge). When follow or equal positions, main is always above sub.
     */
    static boolean isSecondAboveMain(String mainPos, String subPos) {
        String mp = normalizeMainPos(mainPos);
        String sp = normalizeSubPos(subPos);
        if ("follow".equals(sp) || mp.equals(sp)) return false;
        boolean mainTop = CaptionView.isTopPos(mp);
        boolean subTop = CaptionView.isTopPos(sp);
        if (mainTop != subTop) return false;
        int mMain = marginForHeight(1000, mp);
        int mSub = marginForHeight(1000, sp);
        return mainTop ? (mSub < mMain) : (mSub > mMain);
    }

    /** Outer (closer-to-screen-edge) margin for a same-side combined window. */
    static int sameSideOuterMarginPx(int screenHeightPx, String mainPos, String subPos) {
        String mp = normalizeMainPos(mainPos);
        String sp = normalizeSubPos(subPos);
        int mMain = marginForHeight(screenHeightPx, mp);
        if ("follow".equals(sp) || mp.equals(sp)) return mMain;
        int mSub = marginForHeight(screenHeightPx, sp);
        return Math.min(mMain, mSub);
    }

    static Result compute(
            int screenWidthPx,
            int screenHeightPx,
            String mainPos,
            String subPos,
            int mainScalePct,
            int subScalePct,
            int mainMeasuredHeightPx,
            int subMeasuredHeightPx) {
        // screenWidthPx, mainScalePct, subScalePct are accepted as part of the pure layout contract;
        // measured heights already reflect width and user-selected scale percentages.
        int h = Math.max(1, screenHeightPx);
        String mp = normalizeMainPos(mainPos);
        String sp = normalizeSubPos(subPos);
        boolean isFollow = "follow".equals(sp);
        boolean mainTop = CaptionView.isTopPos(mp);
        boolean subTop = isFollow ? mainTop : CaptionView.isTopPos(sp);
        boolean sameSide = isFollow || (mainTop == subTop);

        int mMain = marginForHeight(h, mp);
        int mSub = isFollow ? mMain : marginForHeight(h, sp);
        int gap = gapForHeight(h);

        int rawMain = Math.max(0, mainMeasuredHeightPx);
        int rawSub = Math.max(0, subMeasuredHeightPx);
        boolean hasMain = rawMain > 0;
        boolean hasSub = rawSub > 0;

        if (!hasMain && !hasSub) {
            return new Result(0, 0, 0, 0, 1.0f, false, false);
        }

        if (hasMain && !hasSub) {
            int avail = Math.max(1, h - mMain);
            float scale = rawMain <= avail ? 1.0f : clampScale((float) avail / (float) rawMain);
            int eff = rawMain <= avail ? rawMain : Math.min(avail, Math.max(1, (int) Math.floor(rawMain * scale)));
            int top = mainTop ? mMain : (h - mMain - eff);
            return new Result(top, top + eff, 0, 0, scale, true, false);
        }

        if (!hasMain) {
            int avail = Math.max(1, h - mSub);
            float scale = rawSub <= avail ? 1.0f : clampScale((float) avail / (float) rawSub);
            int eff = rawSub <= avail ? rawSub : Math.min(avail, Math.max(1, (int) Math.floor(rawSub * scale)));
            int top = subTop ? mSub : (h - mSub - eff);
            return new Result(0, 0, top, top + eff, scale, false, true);
        }

        if (sameSide && (isFollow || mp.equals(sp))) {
            int sep = isFollow ? 0 : gap;
            int avail = Math.max(2, h - mMain);
            int total = rawMain + sep + rawSub;
            float scale;
            int effMain;
            int effSub;
            int effSep;
            if (total <= avail) {
                scale = 1.0f;
                effMain = rawMain;
                effSub = rawSub;
                effSep = sep;
            } else {
                effSep = Math.min(sep, Math.max(0, avail - 2));
                int availText = Math.max(2, avail - effSep);
                scale = clampScale((float) availText / (float) (rawMain + rawSub));
                int[] pair = scalePair(rawMain, rawSub, scale, availText);
                effMain = pair[0];
                effSub = pair[1];
            }
            if (mainTop) {
                int mt = mMain;
                int mb = mt + effMain;
                int st = mb + effSep;
                int sb = st + effSub;
                return new Result(mt, mb, st, sb, scale, true, true);
            } else {
                int sb = h - mMain;
                int st = sb - effSub;
                int mb = st - effSep;
                int mt = mb - effMain;
                return new Result(mt, mb, st, sb, scale, true, true);
            }
        }

        if (sameSide) {
            boolean mainIsOuter = mMain < mSub;
            int outerMargin = Math.min(mMain, mSub);
            int innerDesiredMargin = Math.max(mMain, mSub);
            int rawOuter = mainIsOuter ? rawMain : rawSub;
            int rawInner = mainIsOuter ? rawSub : rawMain;

            float scale;
            int effOuter;
            int effInner;
            int actualInnerMargin;

            int minInnerMargin = outerMargin + rawOuter + gap;
            int desiredInnerMargin = Math.max(innerDesiredMargin, minInnerMargin);
            if (desiredInnerMargin + rawInner <= h) {
                scale = 1.0f;
                effOuter = rawOuter;
                effInner = rawInner;
                actualInnerMargin = desiredInnerMargin;
            } else if (minInnerMargin + rawInner <= h) {
                scale = 1.0f;
                effOuter = rawOuter;
                effInner = rawInner;
                actualInnerMargin = h - rawInner;
            } else {
                int avail = Math.max(2, h - outerMargin);
                int effSep = Math.min(gap, Math.max(0, avail - 2));
                int availText = Math.max(2, avail - effSep);
                scale = clampScale((float) availText / (float) (rawOuter + rawInner));
                int[] pair = scalePair(rawOuter, rawInner, scale, availText);
                effOuter = pair[0];
                effInner = pair[1];
                actualInnerMargin = outerMargin + effOuter + effSep;
            }

            int outerTop, outerBot, innerTop, innerBot;
            if (mainTop) {
                outerTop = outerMargin;
                outerBot = outerTop + effOuter;
                innerTop = actualInnerMargin;
                innerBot = innerTop + effInner;
            } else {
                outerBot = h - outerMargin;
                outerTop = outerBot - effOuter;
                innerBot = h - actualInnerMargin;
                innerTop = innerBot - effInner;
            }

            if (mainIsOuter) {
                return new Result(outerTop, outerBot, innerTop, innerBot, scale, true, true);
            } else {
                return new Result(innerTop, innerBot, outerTop, outerBot, scale, true, true);
            }
        }

        // Opposite sides: one TOP, one BOTTOM
        boolean mainIsTop = mainTop;
        int mTop = mainIsTop ? mMain : mSub;
        int mBot = mainIsTop ? mSub : mMain;
        int rawTop = mainIsTop ? rawMain : rawSub;
        int rawBot = mainIsTop ? rawSub : rawMain;

        float scale;
        int effTop;
        int effBot;
        if (mTop + rawTop + gap + rawBot + mBot <= h) {
            scale = 1.0f;
            effTop = rawTop;
            effBot = rawBot;
        } else {
            int effSep = Math.min(gap, Math.max(0, h - mTop - mBot - 2));
            int availText = Math.max(2, h - mTop - mBot - effSep);
            scale = clampScale((float) availText / (float) (rawTop + rawBot));
            int[] pair = scalePair(rawTop, rawBot, scale, availText);
            effTop = pair[0];
            effBot = pair[1];
        }

        int topTop = mTop;
        int topBot = topTop + effTop;
        int botBot = h - mBot;
        int botTop = botBot - effBot;
        if (mainIsTop) {
            return new Result(topTop, topBot, botTop, botBot, scale, true, true);
        } else {
            return new Result(botTop, botBot, topTop, topBot, scale, true, true);
        }
    }

    private static String normalizeMainPos(String pos) {
        return (pos == null || pos.isEmpty()) ? "bottom" : pos;
    }

    private static String normalizeSubPos(String pos) {
        return (pos == null || pos.isEmpty()) ? "follow" : pos;
    }

    private static float clampScale(float s) {
        if (Float.isNaN(s) || Float.isInfinite(s)) return 1.0f;
        return Math.max(MIN_SCALE, Math.min(1.0f, s));
    }

    private static int[] scalePair(int a, int b, float scale, int maxSum) {
        int sa = Math.max(1, (int) Math.floor(a * scale));
        int sb = Math.max(1, (int) Math.floor(b * scale));
        while (sa + sb > maxSum && (sa > 1 || sb > 1)) {
            if (sa >= sb && sa > 1) sa--;
            else if (sb > 1) sb--;
        }
        return new int[] { sa, sb };
    }
}
