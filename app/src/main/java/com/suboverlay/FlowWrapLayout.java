package com.suboverlay;

import android.content.Context;
import android.view.View;
import android.view.ViewGroup;
import java.util.ArrayList;
import java.util.List;

/**
 * Simple width-aware flow container that wraps child chips onto new lines
 * based on actual measured width, preventing clipping on narrow phone screens.
 */
final class FlowWrapLayout extends ViewGroup {
    private final int hGap;
    private final int vGap;
    private final int maxItemsPerWrappedRow;

    FlowWrapLayout(Context context, int hGapPx, int vGapPx) {
        this(context, hGapPx, vGapPx, 0);
    }

    FlowWrapLayout(Context context, int hGapPx, int vGapPx, int maxItemsPerWrappedRow) {
        super(context);
        this.hGap = Math.max(0, hGapPx);
        this.vGap = Math.max(0, vGapPx);
        this.maxItemsPerWrappedRow = Math.max(0, maxItemsPerWrappedRow);
    }

    /**
     * Pure layout helper: splits child widths into rows that fit within {@code maxWidth}.
     * Always places at least one item per row even if an item exceeds {@code maxWidth}.
     */
    static List<List<Integer>> computeRows(int[] widths, int maxWidth, int gap) {
        return computeRows(widths, maxWidth, gap, 0);
    }

    /**
     * Pure layout helper with balanced wrap support: keeps all items on 1 row when they fit
     * within {@code maxWidth}; when wrapping is required and {@code maxItemsPerWrappedRow > 0},
     * caps each wrapped row at {@code maxItemsPerWrappedRow} (e.g. 12 colors -> 6 + 6).
     */
    static List<List<Integer>> computeRows(int[] widths, int maxWidth, int gap, int maxItemsPerWrappedRow) {
        List<List<Integer>> rows = new ArrayList<>();
        if (widths == null || widths.length == 0) return rows;
        int limit = Math.max(1, maxWidth);
        int g = Math.max(0, gap);
        long singleRowW = 0;
        for (int i = 0; i < widths.length; i++) {
            if (i > 0) singleRowW += g;
            singleRowW += Math.max(0, widths[i]);
        }
        boolean needsWrap = singleRowW > limit;
        int rowCap = (needsWrap && maxItemsPerWrappedRow > 0) ? maxItemsPerWrappedRow : Integer.MAX_VALUE;
        List<Integer> cur = new ArrayList<>();
        int curW = 0;
        for (int i = 0; i < widths.length; i++) {
            int w = Math.max(0, widths[i]);
            if (!cur.isEmpty() && (curW + g + w > limit || cur.size() >= rowCap)) {
                rows.add(cur);
                cur = new ArrayList<>();
                curW = 0;
            }
            if (!cur.isEmpty()) curW += g;
            cur.add(i);
            curW += w;
        }
        if (!cur.isEmpty()) rows.add(cur);
        return rows;
    }

    /** Pure Java spec modes (independent of android.view.View.MeasureSpec for unit tests). */
    static final int MODE_UNSPECIFIED = 0;
    static final int MODE_EXACTLY = 1;
    static final int MODE_AT_MOST = 2;
    static final int LP_MATCH_PARENT = -1;
    static final int LP_WRAP_CONTENT = -2;

    /**
     * Pure Java child dimension resolver: returns {@code int[] {mode, size}}.
     * Fixed LayoutParams dimensions (>= 0) always resolve to MODE_EXACTLY so pure View
     * subclasses (e.g. ColorDotView) never collapse to 0 height or full-row width.
     */
    static int[] resolveChildDimension(int parentMode, int parentSize, int lpSize) {
        int size = Math.max(0, parentSize);
        if (lpSize >= 0) {
            return new int[] { MODE_EXACTLY, lpSize };
        }
        if (lpSize == LP_MATCH_PARENT) {
            if (parentMode == MODE_EXACTLY) return new int[] { MODE_EXACTLY, size };
            if (parentMode == MODE_AT_MOST) return new int[] { MODE_AT_MOST, size };
            return new int[] { MODE_UNSPECIFIED, 0 };
        }
        // LP_WRAP_CONTENT
        if (parentMode == MODE_EXACTLY || parentMode == MODE_AT_MOST) {
            return new int[] { MODE_AT_MOST, size };
        }
        return new int[] { MODE_UNSPECIFIED, 0 };
    }

    /**
     * Pure Java layout size calculator: returns {@code int[] {widestRowPx, totalHeightPx, rowCount}}.
     */
    static int[] measureFlowSize(int[] widths, int[] heights, int maxAvail, int hGap, int vGap) {
        return measureFlowSize(widths, heights, maxAvail, hGap, vGap, 0);
    }

    static int[] measureFlowSize(int[] widths, int[] heights, int maxAvail, int hGap, int vGap, int maxItemsPerWrappedRow) {
        List<List<Integer>> rows = computeRows(widths, maxAvail, hGap, maxItemsPerWrappedRow);
        int totalH = 0;
        int widest = 0;
        for (int r = 0; r < rows.size(); r++) {
            List<Integer> row = rows.get(r);
            int rowW = 0, rowH = 0;
            for (int c = 0; c < row.size(); c++) {
                int idx = row.get(c);
                if (c > 0) rowW += hGap;
                rowW += Math.max(0, widths[idx]);
                int h = (heights != null && idx < heights.length) ? Math.max(0, heights[idx]) : 0;
                if (h > rowH) rowH = h;
            }
            if (rowW > widest) widest = rowW;
            if (r > 0) totalH += vGap;
            totalH += rowH;
        }
        return new int[] { widest, totalH, rows.size() };
    }

    private static int toAndroidSpec(int[] dim) {
        int mode = dim[0] == MODE_EXACTLY ? MeasureSpec.EXACTLY
                : dim[0] == MODE_AT_MOST ? MeasureSpec.AT_MOST
                : MeasureSpec.UNSPECIFIED;
        return MeasureSpec.makeMeasureSpec(dim[1], mode);
    }

    @Override protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        int specMode = MeasureSpec.getMode(widthMeasureSpec);
        int specWidth = MeasureSpec.getSize(widthMeasureSpec);
        int padL = getPaddingLeft(), padR = getPaddingRight();
        int padT = getPaddingTop(), padB = getPaddingBottom();
        int maxAvail = (specMode == MeasureSpec.UNSPECIFIED)
                ? Integer.MAX_VALUE
                : Math.max(1, specWidth - padL - padR);

        int count = getChildCount();
        int[] widths = new int[count];
        int[] heights = new int[count];
        int parentWMode = (maxAvail == Integer.MAX_VALUE) ? MODE_UNSPECIFIED : MODE_AT_MOST;
        int parentWSize = (maxAvail == Integer.MAX_VALUE) ? 0 : maxAvail;

        for (int i = 0; i < count; i++) {
            View child = getChildAt(i);
            if (child.getVisibility() == GONE) continue;
            LayoutParams lp = child.getLayoutParams();
            int lpW = lp != null ? lp.width : LP_WRAP_CONTENT;
            int lpH = lp != null ? lp.height : LP_WRAP_CONTENT;
            int childWSpec = toAndroidSpec(resolveChildDimension(parentWMode, parentWSize, lpW));
            int childHSpec = toAndroidSpec(resolveChildDimension(MODE_UNSPECIFIED, 0, lpH));
            child.measure(childWSpec, childHSpec);
            widths[i] = child.getMeasuredWidth();
            heights[i] = child.getMeasuredHeight();
        }

        List<List<Integer>> rows = computeRows(widths, maxAvail, hGap, maxItemsPerWrappedRow);
        for (int r = 0; r < rows.size(); r++) {
            List<Integer> row = rows.get(r);
            if (row.size() < 2) continue;
            int rowH = 0;
            for (int c = 0; c < row.size(); c++) {
                int h = heights[row.get(c)];
                if (h > rowH) rowH = h;
            }
            if (rowH <= 0) continue;
            for (int c = 0; c < row.size(); c++) {
                int idx = row.get(c);
                View child = getChildAt(idx);
                if (child.getVisibility() == GONE || heights[idx] >= rowH) continue;
                LayoutParams lp = child.getLayoutParams();
                if (lp == null || lp.height == LayoutParams.WRAP_CONTENT) {
                    child.measure(
                            MeasureSpec.makeMeasureSpec(widths[idx], MeasureSpec.EXACTLY),
                            MeasureSpec.makeMeasureSpec(rowH, MeasureSpec.EXACTLY));
                    heights[idx] = child.getMeasuredHeight();
                }
            }
        }

        int[] flow = measureFlowSize(widths, heights, maxAvail, hGap, vGap, maxItemsPerWrappedRow);
        int widest = flow[0];
        int totalH = padT + padB + flow[1];

        int finalW = (specMode == MeasureSpec.EXACTLY)
                ? specWidth
                : resolveSize(widest + padL + padR, widthMeasureSpec);
        int finalH = resolveSize(totalH, heightMeasureSpec);
        setMeasuredDimension(finalW, finalH);
    }

    @Override protected void onLayout(boolean changed, int l, int t, int r, int b) {
        int padL = getPaddingLeft(), padR = getPaddingRight();
        int maxAvail = Math.max(1, (r - l) - padL - padR);
        int count = getChildCount();
        int[] widths = new int[count];
        for (int i = 0; i < count; i++) {
            View child = getChildAt(i);
            widths[i] = child.getVisibility() == GONE ? 0 : child.getMeasuredWidth();
        }
        List<List<Integer>> rows = computeRows(widths, maxAvail, hGap, maxItemsPerWrappedRow);
        int y = getPaddingTop();
        for (int rowIdx = 0; rowIdx < rows.size(); rowIdx++) {
            List<Integer> row = rows.get(rowIdx);
            int x = padL;
            int rowH = 0;
            for (int c = 0; c < row.size(); c++) {
                View child = getChildAt(row.get(c));
                if (child.getVisibility() == GONE) continue;
                int cw = child.getMeasuredWidth();
                int ch = child.getMeasuredHeight();
                child.layout(x, y, x + cw, y + ch);
                x += cw + hGap;
                if (ch > rowH) rowH = ch;
            }
            y += rowH + vGap;
        }
    }
}
