package com.suboverlay;

import android.content.Context;
import android.content.SharedPreferences;
import android.view.ViewGroup;
import java.util.Locale;

/**
 * Single full-window (MATCH_PARENT x MATCH_PARENT) overlay host for phones and tablets.
 * Holds main subtitle, secondary subtitle, and status notice as child Outline views and lays
 * them out strictly inside this view's own onLayout(width, height) bounds — which Android
 * WindowManager automatically sizes to the exact usable area outside visible system bars.
 *
 * Never calls updateViewLayout or recreates windows during playback; cue changes, preference
 * changes, rotation, system bar toggles, and split-screen resizes all re-layout children in a
 * single frame with zero slide animation or stale-frame flicker.
 */
final class PhoneOverlayView extends ViewGroup {
    private final Outline mainView;
    private final Outline subView;
    private final Outline noticeView;

    private SharedPreferences prefs;
    private int mainColorArgb;
    private int subColorArgb;

    // Subtitle state
    private String mainText = "";
    private String subText = "";
    private boolean two;
    private boolean tempSubTop;
    private boolean hasSubsForNotice;
    private boolean suppressMainForImageSub;

    // Notice state
    private String noticeText = "";

    // Layout cache (prevents redundant binary search & requestLayout loops)
    private int laidOutW;
    private int laidOutH;
    private boolean layoutDirty = true;

    private boolean lastMainVisible;
    private int lastMainL, lastMainT, lastMainR, lastMainB;
    private boolean lastSubVisible;
    private int lastSubL, lastSubT, lastSubR, lastSubB;
    private boolean lastNoticeVisible;
    private int lastNoticeL, lastNoticeT, lastNoticeR, lastNoticeB;

    PhoneOverlayView(Context c, SharedPreferences prefs) {
        super(c);
        this.prefs = prefs;
        Lang.preserveTextLocale(this);
        int[] full = CaptionView.realScreenSize(c);
        float mainPx = CaptionView.textSizePx(full[0], full[1], CaptionView.mainScale(prefs), false);
        float subPx = CaptionView.textSizePx(full[0], full[1], CaptionView.subScale(prefs), true);
        float noticePx = CaptionView.noticeTextSizePx(full[0], full[1]);
        mainColorArgb = CaptionView.mainColor(prefs);
        subColorArgb = CaptionView.subColor(prefs);

        mainView = new Outline(c, mainPx, mainColorArgb);
        subView = new Outline(c, subPx, subColorArgb);
        noticeView = new Outline(c, noticePx, CaptionView.DEFAULT_MAIN_COLOR_INT);

        Locale uiLocale = Lang.uiLocale(c);
        Lang.applyTextLocale(mainView, uiLocale);
        Lang.applyTextLocale(subView, uiLocale);
        Lang.applyTextLocale(noticeView, uiLocale);

        mainView.setVisibility(GONE);
        subView.setVisibility(GONE);
        noticeView.setVisibility(GONE);

        addView(mainView);
        addView(subView);
        addView(noticeView);
    }

    void refreshPrefs(SharedPreferences prefs) {
        this.prefs = prefs;
        mainColorArgb = CaptionView.mainColor(prefs);
        subColorArgb = CaptionView.subColor(prefs);
        mainView.setFillColor(mainColorArgb);
        subView.setFillColor(subColorArgb);
        markLayoutDirty();
    }

    void markLayoutDirty() {
        layoutDirty = true;
        requestLayout();
        invalidate();
    }

    void setNoticeLocale(Locale locale) {
        if (locale != null) Lang.applyTextLocale(noticeView, locale);
    }

    void setSubtitles(String text, String under, boolean two, boolean tempSubTop,
                      Locale mainLocale, Locale subLocale,
                      boolean hasSubsForNotice, boolean suppressMainForImageSub) {
        String safeText = text == null ? "" : text;
        String safeUnder = under == null ? "" : under;
        if (mainLocale != null) Lang.applyTextLocale(mainView, mainLocale);
        if (two && subLocale != null) Lang.applyTextLocale(subView, subLocale);

        this.mainText = safeText;
        this.subText = safeUnder;
        this.two = two;
        this.tempSubTop = tempSubTop;
        this.hasSubsForNotice = hasSubsForNotice;
        this.suppressMainForImageSub = suppressMainForImageSub;

        String mainPos = CaptionView.mainPos(prefs);
        String subPos = tempSubTop ? "top" : CaptionView.subPos(prefs);
        boolean oppositeSplit = two && (tempSubTop || CaptionView.isOppositeSideSplit(prefs));
        boolean sameSideTwo = two && !oppositeSplit;
        boolean isFollow = "follow".equals(subPos);

        String displayMain;
        String displaySub;
        if (!oppositeSplit) {
            if (sameSideTwo) {
                displayMain = isFollow ? CaptionView.flat(safeText) : safeText;
                displaySub = CaptionView.flat(safeUnder);
            } else {
                displayMain = safeText;
                displaySub = "";
            }
        } else {
            displayMain = tempSubTop ? "" : safeText;
            displaySub = CaptionView.flat(safeUnder);
        }

        mainView.setFillColor(mainColorArgb);
        subView.setFillColor(subColorArgb);
        CaptionView.put(mainView, displayMain, GONE);
        CaptionView.put(subView, displaySub, GONE);
        markLayoutDirty();
    }

    void clearSubtitles() {
        mainText = "";
        subText = "";
        two = false;
        tempSubTop = false;
        CaptionView.put(mainView, "", GONE);
        CaptionView.put(subView, "", GONE);
        markLayoutDirty();
    }

    void setNotice(String text, boolean hasSubsForNotice, boolean suppressMainForImageSub, Locale uiLocale) {
        String safe = text == null ? "" : text;
        if (uiLocale != null) Lang.applyTextLocale(noticeView, uiLocale);
        this.noticeText = safe;
        this.hasSubsForNotice = hasSubsForNotice;
        this.suppressMainForImageSub = suppressMainForImageSub;
        noticeView.setFillColor(CaptionView.DEFAULT_MAIN_COLOR_INT);
        CaptionView.put(noticeView, safe, GONE);
        markLayoutDirty();
    }

    boolean hasVisibleNotice() {
        return !noticeText.isEmpty() && noticeView.getVisibility() == VISIBLE;
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        int w = MeasureSpec.getSize(widthMeasureSpec);
        int h = MeasureSpec.getSize(heightMeasureSpec);
        setMeasuredDimension(w, h);
    }

    private static int measureOutlineHeight(Outline child, int contentWidthPx) {
        if (contentWidthPx <= 0 || child.getVisibility() == GONE || child.getText().length() == 0) {
            return 0;
        }
        int wSpec = MeasureSpec.makeMeasureSpec(contentWidthPx, MeasureSpec.EXACTLY);
        int hSpec = MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED);
        child.measure(wSpec, hSpec);
        return child.getMeasuredHeight();
    }

    @Override
    protected void onLayout(boolean changed, int l, int t, int r, int b) {
        int w = r - l;
        int h = b - t;
        if (w <= 0 || h <= 0) {
            mainView.layout(0, 0, 0, 0);
            subView.layout(0, 0, 0, 0);
            noticeView.layout(0, 0, 0, 0);
            return;
        }
        if (changed || w != laidOutW || h != laidOutH || layoutDirty) {
            layoutDirty = false;
            laidOutW = w;
            laidOutH = h;
            recomputeChildLayout(w, h);
        }
        applyCachedBounds();
    }

    private void recomputeChildLayout(int w, int h) {
        int[] full = CaptionView.realScreenSize(getContext());
        int mainScale = CaptionView.mainScale(prefs);
        int subScale = CaptionView.subScale(prefs);

        // Font size base stays anchored to full screen short edge so normal short cues never shrink.
        mainView.setBaseTextSizePx(CaptionView.textSizePx(full[0], full[1], mainScale, false));
        subView.setBaseTextSizePx(CaptionView.textSizePx(full[0], full[1], subScale, true));
        noticeView.setBaseTextSizePx(CaptionView.noticeTextSizePx(full[0], full[1]));

        String mainPos = CaptionView.mainPos(prefs);
        String rawSubPos = tempSubTop ? "top" : CaptionView.subPos(prefs);
        boolean oppositeSplit = two && (tempSubTop || CaptionView.isOppositeSideSplit(prefs));
        boolean sameSideTwo = two && !oppositeSplit;
        String effectiveSubPos = (oppositeSplit || sameSideTwo) ? rawSubPos : "follow";

        int subHPad = CaptionView.horizontalPaddingFor(CaptionView.MODE_BOTH, w, h);
        int subContentW = Math.max(1, w - subHPad * 2);

        boolean hasMainText = mainView.getVisibility() == VISIBLE && mainView.getText().length() > 0;
        boolean hasSubText = subView.getVisibility() == VISIBLE && subView.getText().length() > 0;

        SubtitleLayout.Result subLayout = null;
        if (hasMainText || hasSubText) {
            final SubtitleLayout.Result[] holder = new SubtitleLayout.Result[1];
            SubtitleLayout.findMaxFittingScale(scale -> {
                mainView.setScaleFactor(scale);
                subView.setScaleFactor(scale);
                int mH = hasMainText ? measureOutlineHeight(mainView, subContentW) : 0;
                int sH = hasSubText ? measureOutlineHeight(subView, subContentW) : 0;
                SubtitleLayout.Result res = SubtitleLayout.compute(
                        w, h, mainPos, effectiveSubPos, mainScale, subScale, mH, sH);
                holder[0] = res;
                return res.scale >= 0.999f;
            });
            subLayout = holder[0];
        }

        if (subLayout != null && subLayout.mainPresent) {
            lastMainVisible = true;
            lastMainL = subHPad;
            lastMainT = subLayout.mainTopPx;
            lastMainR = Math.max(subHPad, w - subHPad);
            lastMainB = subLayout.mainBottomPx;
        } else {
            lastMainVisible = false;
            lastMainL = lastMainT = lastMainR = lastMainB = 0;
        }

        if (subLayout != null && subLayout.subPresent) {
            lastSubVisible = true;
            lastSubL = subHPad;
            lastSubT = subLayout.subTopPx;
            lastSubR = Math.max(subHPad, w - subHPad);
            lastSubB = subLayout.subBottomPx;
        } else {
            lastSubVisible = false;
            lastSubL = lastSubT = lastSubR = lastSubB = 0;
        }

        boolean hasNotice = noticeView.getVisibility() == VISIBLE && noticeView.getText().length() > 0;
        if (!hasNotice) {
            lastNoticeVisible = false;
            lastNoticeL = lastNoticeT = lastNoticeR = lastNoticeB = 0;
            return;
        }

        boolean portrait = w < h;
        boolean mainTop = CaptionView.isTop(prefs);
        int mainMarginPx = SubtitleLayout.marginForHeight(h, mainPos);
        boolean mainOccupiesTop = hasSubsForNotice && !suppressMainForImageSub && mainTop;
        boolean mainOccupiesBottom = hasSubsForNotice && (suppressMainForImageSub || !mainTop);
        boolean subOccupiesTop = hasSubsForNotice && oppositeSplit && (suppressMainForImageSub || CaptionView.isSubTop(prefs));
        boolean subOccupiesBottom = hasSubsForNotice && oppositeSplit && !suppressMainForImageSub && !CaptionView.isSubTop(prefs);
        boolean topOccupied = mainOccupiesTop || subOccupiesTop;
        boolean bottomOccupied = mainOccupiesBottom || subOccupiesBottom;

        int topSubtitleBottomPx = 0;
        if (mainOccupiesTop) {
            int topMarginPx = sameSideTwo
                    ? SubtitleLayout.sameSideOuterMarginPx(h, mainPos, rawSubPos)
                    : mainMarginPx;
            int estH = Math.round(CaptionView.textSizePx(full[0], full[1], mainScale, false) * (sameSideTwo ? 3.8f : 2.5f));
            int actualBottom = (subLayout != null && subLayout.mainPresent) ? subLayout.mainBottomPx : 0;
            topSubtitleBottomPx = Math.max(topSubtitleBottomPx, Math.max(actualBottom, topMarginPx + estH));
        }
        if (subOccupiesTop) {
            int subMarginPx = suppressMainForImageSub
                    ? SubtitleLayout.marginForHeight(h, "top")
                    : ("follow".equals(rawSubPos) ? mainMarginPx : SubtitleLayout.marginForHeight(h, rawSubPos));
            int estH = Math.round(CaptionView.textSizePx(full[0], full[1], subScale, true) * 1.8f);
            int actualBottom = (subLayout != null && subLayout.subPresent) ? subLayout.subBottomPx : 0;
            topSubtitleBottomPx = Math.max(topSubtitleBottomPx, Math.max(actualBottom, subMarginPx + estH));
        }

        NoticePolicy.Placement pl = NoticePolicy.resolvePlacement(
                hasSubsForNotice,
                mainTop,
                mainMarginPx,
                topOccupied,
                bottomOccupied,
                SubtitleLayout.marginForHeight(h, "top_edge"),
                SubtitleLayout.marginForHeight(h, "bottom_edge"),
                topSubtitleBottomPx,
                h,
                portrait,
                0); // Window bounds already exclude status bar / cutout.

        boolean noticeTop = pl.gravity == NoticePolicy.PhysicalGravity.TOP;
        int marginY = pl.marginPx;
        int noticeHPad = CaptionView.horizontalPaddingFor(CaptionView.MODE_NOTICE, w, h);
        int noticeContentW = Math.max(1, w - noticeHPad * 2);
        int availNoticeH = SubtitleLayout.availableNoticeHeightPx(h, noticeTop, marginY, subLayout);

        final int[] noticeHHolder = new int[1];
        SubtitleLayout.findMaxFittingScale(scale -> {
            noticeView.setScaleFactor(scale);
            int nh = measureOutlineHeight(noticeView, noticeContentW);
            noticeHHolder[0] = nh;
            return nh <= availNoticeH;
        });
        int noticeH = Math.min(availNoticeH, noticeHHolder[0]);
        int nTop;
        int nBottom;
        if (noticeTop) {
            nTop = Math.max(0, Math.min(h - Math.max(1, noticeH), marginY));
            nBottom = Math.min(h, nTop + noticeH);
        } else {
            nBottom = Math.max(0, Math.min(h, h - Math.max(0, marginY)));
            nTop = Math.max(0, nBottom - noticeH);
        }

        lastNoticeVisible = noticeH > 0;
        lastNoticeL = noticeHPad;
        lastNoticeT = nTop;
        lastNoticeR = Math.max(noticeHPad, w - noticeHPad);
        lastNoticeB = nBottom;
    }

    private void applyCachedBounds() {
        if (lastMainVisible) {
            mainView.layout(lastMainL, lastMainT, lastMainR, lastMainB);
        } else {
            mainView.layout(0, 0, 0, 0);
        }
        if (lastSubVisible) {
            subView.layout(lastSubL, lastSubT, lastSubR, lastSubB);
        } else {
            subView.layout(0, 0, 0, 0);
        }
        if (lastNoticeVisible) {
            noticeView.layout(lastNoticeL, lastNoticeT, lastNoticeR, lastNoticeB);
        } else {
            noticeView.layout(0, 0, 0, 0);
        }
    }
}
