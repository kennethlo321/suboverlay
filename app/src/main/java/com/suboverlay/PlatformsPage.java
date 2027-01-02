package com.suboverlay;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.app.Dialog;
import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.content.res.Configuration;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.net.Uri;
import android.os.Build;
import android.provider.Settings;
import android.text.InputType;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.view.inputmethod.EditorInfo;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import static com.suboverlay.MainActivity.*;

/** Media platforms & Other Players configuration page extracted from MainActivity. */
final class PlatformsPage {
    private final MainActivity a;

    PlatformsPage(MainActivity activity) {
        this.a = activity;
    }

    static TvHelpFocusWiring computeTvHelpFocusWiring(int helpBtnId, int firstCardId) {
        return MainActivity.computeTvHelpFocusWiring(helpBtnId, firstCardId);
    }

    /**
     * Computes the dual-column split geometry: [leftWidthPx, rightWidthPx, equalHeightPx].
     * Right pane height always equals the measured left column height.
     */
    static int[] computeSplitColumns(int totalWidthPx, int gapPx, int leftMeasuredHeightPx) {
        int availW = Math.max(0, totalWidthPx - Math.max(0, gapPx));
        int leftW = availW / 2;
        int rightW = availW - leftW;
        int equalH = Math.max(0, leftMeasuredHeightPx);
        return new int[] { leftW, rightW, equalH };
    }

    /**
     * Computes target scrollY inside the right pane so a focused child is fully visible with margin,
     * and snaps back to 0 whenever the focused child fits from the top (preventing a half-clipped header).
     */
    static int computePaneScrollTargetY(
            int currentScrollY, int viewportH, int contentH, int childTop, int childBottom, int marginPx) {
        if (viewportH <= 0 || contentH <= viewportH) return 0;
        int maxScroll = contentH - viewportH;
        int m = Math.max(0, marginPx);
        if (childBottom + m <= viewportH) return 0;
        int target = Math.max(0, Math.min(currentScrollY, maxScroll));
        int desiredTop = Math.max(0, childTop - m);
        int desiredBottom = Math.min(contentH, childBottom + m);
        if (desiredTop < target) {
            target = desiredTop;
        } else if (desiredBottom > target + viewportH) {
            target = desiredBottom - viewportH;
        }
        return Math.max(0, Math.min(target, maxScroll));
    }

    /**
     * Custom two-column container: always measures the left column first, then measures the right
     * scroll pane with MeasureSpec.EXACTLY using the left column's height so both frames match
     * identically on initial show, platform switches, QR views, and list changes.
     */
    private static final class EqualHeightSplitLayout extends ViewGroup {
        private final int gapPx;

        EqualHeightSplitLayout(Context c, int gapPx) {
            super(c);
            this.gapPx = gapPx;
        }

        @Override protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
            int totalW = MeasureSpec.getSize(widthMeasureSpec);
            int padH = getPaddingLeft() + getPaddingRight();
            int padV = getPaddingTop() + getPaddingBottom();
            int innerW = Math.max(0, totalW - padH);
            if (getChildCount() < 2) {
                setMeasuredDimension(totalW, padV);
                return;
            }
            View left = getChildAt(0);
            View right = getChildAt(1);
            int[] cols = computeSplitColumns(innerW, gapPx, 0);
            left.measure(
                    MeasureSpec.makeMeasureSpec(cols[0], MeasureSpec.EXACTLY),
                    MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED));
            int[] measured = computeSplitColumns(innerW, gapPx, left.getMeasuredHeight());
            right.measure(
                    MeasureSpec.makeMeasureSpec(measured[1], MeasureSpec.EXACTLY),
                    MeasureSpec.makeMeasureSpec(measured[2], MeasureSpec.EXACTLY));
            setMeasuredDimension(totalW, measured[2] + padV);
        }

        @Override protected void onLayout(boolean changed, int l, int t, int r, int b) {
            if (getChildCount() < 2) return;
            View left = getChildAt(0);
            View right = getChildAt(1);
            int pl = getPaddingLeft();
            int pt = getPaddingTop();
            int lw = left.getMeasuredWidth();
            left.layout(pl, pt, pl + lw, pt + left.getMeasuredHeight());
            int rx = pl + lw + gapPx;
            right.layout(rx, pt, rx + right.getMeasuredWidth(), pt + right.getMeasuredHeight());
        }
    }

    /** ScrollView for the fixed-height right pane that keeps focused rows fully visible and top headers unclipped. */
    private static final class PaneScrollView extends ScrollView {
        private final int focusMarginPx;

        PaneScrollView(Context c, int focusMarginPx) {
            super(c);
            this.focusMarginPx = focusMarginPx;
        }

        @Override public boolean requestChildRectangleOnScreen(View child, android.graphics.Rect rectangle, boolean immediate) {
            if (getChildCount() == 0) return super.requestChildRectangleOnScreen(child, rectangle, immediate);
            int viewportH = getHeight() - getPaddingTop() - getPaddingBottom();
            int contentH = getChildAt(0).getHeight();
            if (viewportH <= 0 || contentH <= viewportH) return false;
            android.graphics.Rect r = new android.graphics.Rect(rectangle);
            offsetDescendantRectToMyCoords(child, r);
            int targetY = computePaneScrollTargetY(getScrollY(), viewportH, contentH, r.top, r.bottom, focusMarginPx);
            if (targetY == getScrollY()) return false;
            if (immediate) scrollTo(0, targetY);
            else smoothScrollTo(0, targetY);
            return true;
        }
    }

    void showPlatforms(String selectedId, boolean inlineQr, String focusTag) {
        if (a.useSingleColumnPhone()) {
            if (selectedId == null || selectedId.isEmpty()) showPlatformsListPhone(focusTag);
            else showPlatformDetailPhone(selectedId, focusTag);
            return;
        }
        boolean isOther = "other".equals(selectedId);
        boolean isTv = CaptionService.isTelevision(a);
        Runnable goBack = inlineQr ? () -> showPlatforms(selectedId, false, "plat_qr") : a::showMain;
        a.start(a.getString(R.string.menu_platforms), null, goBack);
        TextView helpBtn = a.addTitleWithHelp(a.getString(R.string.menu_platforms), HelpContent.PAGE_PLATFORMS, isTv);
        a.pageRebuilder = () -> showPlatforms(selectedId, inlineQr, focusTag);
        PlatformConfig.Platform selected = isOther ? null : PlatformConfig.byId(selectedId);

        EqualHeightSplitLayout split = new EqualHeightSplitLayout(a, a.dp(16));

        // Right pane inside a bounded ScrollView whose height always equals the left column
        PaneScrollView rightScroll = new PaneScrollView(a, a.dp(12));
        rightScroll.setVerticalScrollBarEnabled(false);
        rightScroll.setOverScrollMode(View.OVER_SCROLL_NEVER);
        rightScroll.setSmoothScrollingEnabled(true);
        rightScroll.setFillViewport(true);
        rightScroll.setBackground(GlassUi.rounded(a, GlassUi.CARD, GlassUi.CARD_BORDER, 16, 1));

        LinearLayout right = new LinearLayout(a);
        right.setOrientation(LinearLayout.VERTICAL);
        right.setPadding(a.dp(20), a.dp(isTv ? 12 : 18), a.dp(20), a.dp(isTv ? 12 : 18));
        rightScroll.addView(right, new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        // Full-width red disclaimer placed below both columns; always WRAP_CONTENT height (never fixed)
        TextView platWarn = isTv
                ? a.createTvWarnTextView(tvPlatformWarnAvailableHeightDp(a.getResources().getConfiguration().screenHeightDp))
                : new TextView(a);
        String initialWarnText = isOther ? LongText.get(a, "plat_other_desc") : LongText.get(a, "plat_disclaimer", a.deviceLoc());
        platWarn.setText(initialWarnText);
        platWarn.setTextColor(GlassUi.RED_TEXT);
        platWarn.setLineSpacing(a.dp(isTv ? 2 : 3), 1f);
        platWarn.setPadding(a.dp(6), a.dp(isTv ? TV_WARN_TOP_PAD_DP : 12), a.dp(6), 0);
        if (!isTv) {
            platWarn.setTextSize(12.5f);
        }

        LinearLayout backBtn = GlassUi.settingRow(a, a.getString(R.string.btn_back), null, v -> a.showMain());
        int backId = View.generateViewId();
        backBtn.setId(backId);
        a.platBackBtnId = backId;
        if (isTv) {
            backBtn.setOnFocusChangeListener((v, hasFocus) -> {
                if (hasFocus && a.scroll != null) {
                    a.scroll.post(() -> {
                        if (a.scroll != null && a.scroll.getChildCount() > 0) {
                            int vh = a.scroll.getHeight() - a.scroll.getPaddingTop() - a.scroll.getPaddingBottom();
                            int maxScroll = Math.max(0, a.scroll.getChildAt(0).getHeight() - vh);
                            a.scroll.smoothScrollTo(0, maxScroll);
                        }
                    });
                }
            });
        }

        final String[] currentId = { isOther ? "other" : selected.id };
        final String[] renderedRightId = { currentId[0] };
        final boolean[] rightRebuilding = { false };
        final boolean[] rightBarShown = { false };
        final Runnable[] pendingRebuild = new Runnable[1];
        final Map<String, TextView> leftTitles = new HashMap<>();
        final Map<String, LinearLayout> leftCards = new HashMap<>();
        final List<String> leftOrder = new ArrayList<>();
        final List<View> leftCardList = new ArrayList<>();
        final Map<Integer, View> signOutByRow = new HashMap<>();
        Runnable syncBackUpFocus = () -> {
            if (!isTv) return;
            String tid = resolveTvBackUpTargetId(currentId[0], leftOrder);
            LinearLayout t = tid != null ? leftCards.get(tid) : null;
            if (t != null && t.getId() != View.NO_ID) backBtn.setNextFocusUpId(t.getId());
        };
        final java.util.function.Consumer<Boolean> updateLeftBarVisuals = inRight -> {
            rightBarShown[0] = inRight;
            for (Map.Entry<String, LinearLayout> e : leftCards.entrySet()) {
                boolean activeRow = e.getKey().equals(currentId[0]);
                e.getValue().setBackground(activeRow && inRight
                        ? GlassUi.activeIndicatorCard(a)
                        : GlassUi.defaultCard(a));
            }
        };
        final Runnable rebuildRightNow = () -> {
            if (pendingRebuild[0] != null) {
                right.removeCallbacks(pendingRebuild[0]);
                pendingRebuild[0] = null;
            }
            String targetId = currentId[0];
            if (targetId == null || targetId.equals(renderedRightId[0])) return;
            rightRebuilding[0] = true;
            try {
                renderedRightId[0] = targetId;
                a.pinPolling = false;
                a.closeKeyPage();
                a.back = a::showMain;
                rightScroll.scrollTo(0, 0);
                populatePlatformRightPane(right, targetId, false);
            } finally {
                rightRebuilding[0] = false;
            }
        };
        final java.util.function.BiConsumer<String, Boolean> selectPlatform = (targetId, immediate) -> {
            if (!targetId.equals(currentId[0])) {
                TextView prev = leftTitles.get(currentId[0]);
                if (prev != null) prev.setTypeface(Typeface.DEFAULT);
                currentId[0] = targetId;
                TextView curTitle = leftTitles.get(targetId);
                if (curTitle != null) curTitle.setTypeface(Typeface.DEFAULT_BOLD);
                updateLeftBarVisuals.accept(rightBarShown[0]);
                syncBackUpFocus.run();
                platWarn.setText("other".equals(targetId)
                        ? LongText.get(a, "plat_other_desc")
                        : LongText.get(a, "plat_disclaimer", a.deviceLoc()));
            }
            if (immediate) {
                rebuildRightNow.run();
            } else if (!targetId.equals(renderedRightId[0])) {
                if (pendingRebuild[0] != null) right.removeCallbacks(pendingRebuild[0]);
                pendingRebuild[0] = rebuildRightNow;
                right.postDelayed(pendingRebuild[0], TwoPaneFocusNav.RIGHT_PANE_DEBOUNCE_MS);
            }
        };

        int cardPadV = isTv ? TV_PLAT_CARD_PAD_V_DP : 11;
        int cardGap = isTv ? TV_PLAT_CARD_GAP_DP : 8;
        int badgeDp = isTv ? TV_PLAT_BADGE_DP : 32;
        float nameSp = isTv ? TV_PLAT_NAME_SP : 17f;
        float subSp = isTv ? TV_PLAT_SUB_SP : 12f;

        // Left pane: 5 Server Platforms (most recently signed-in first, rest A-Z) + Other Players
        LinearLayout left = new LinearLayout(a);
        left.setOrientation(LinearLayout.VERTICAL);
        View defaultFocus = null;
        LinearLayout firstCard = null;
        Button firstSignOutBtn = null;
        int leftIdx = 0;

        for (PlatformConfig.Platform p : PlatformConfig.orderedPlatforms(a.prefs)) {
            boolean signedIn = PlatformConfig.isSignedIn(a.prefs, p.id);
            boolean isSel = !isOther && p.id.equals(selected.id);

            LinearLayout line = new LinearLayout(a);
            line.setOrientation(LinearLayout.HORIZONTAL);
            line.setGravity(Gravity.CENTER_VERTICAL);

            LinearLayout card = new LinearLayout(a);
            card.setId(View.generateViewId());
            card.setOrientation(LinearLayout.HORIZONTAL);
            card.setGravity(Gravity.CENTER_VERTICAL);
            card.setFocusable(true);
            card.setClickable(true);
            card.setBackground(GlassUi.defaultCard(a));
            card.setPadding(a.dp(14), a.dp(cardPadV), a.dp(14), a.dp(cardPadV));
            card.setTag("plat_" + p.id);
            leftCards.put(p.id, card);
            leftOrder.add(p.id);
            leftCardList.add(card);

            card.addView(GlassUi.badgeView(a, p.id, p.brandColor, p.name.substring(0, 1), badgeDp));

            LinearLayout txt = new LinearLayout(a);
            txt.setOrientation(LinearLayout.VERTICAL);
            txt.setDuplicateParentStateEnabled(true);
            LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            tlp.leftMargin = a.dp(12);

            TextView name = new TextView(a);
            name.setText(p.name);
            name.setTextSize(nameSp);
            name.setTypeface(isSel ? Typeface.DEFAULT_BOLD : Typeface.DEFAULT);
            name.setTextColor(Color.WHITE);
            name.setSingleLine(true);
            name.setEllipsize(TextUtils.TruncateAt.END);
            txt.addView(name);
            leftTitles.put(p.id, name);

            TextView sub = new TextView(a);
            String host = PlatformConfig.host(a.prefs, p.id);
            sub.setText(signedIn
                    ? (a.getString(R.string.plat_signed_in) + (host.isEmpty() ? "" : " · " + host))
                    : a.getString(R.string.plat_not_signed_in));
            sub.setTextSize(subSp);
            if (signedIn) sub.setTextColor(GlassUi.GREEN);
            else GlassUi.applySecondaryText(sub);
            sub.setSingleLine(true);
            sub.setEllipsize(TextUtils.TruncateAt.END);
            txt.addView(sub);

            card.setOnFocusChangeListener((v, hasFocus) -> {
                if (hasFocus) selectPlatform.accept(p.id, false);
            });
            card.setOnClickListener(v -> {
                selectPlatform.accept(p.id, true);
                focusFirstChild(right);
            });

            card.addView(txt, tlp);
            line.addView(card, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

            if (leftIdx == 0) firstCard = card;
            if (signedIn) {
                Button out = new Button(a);
                out.setId(View.generateViewId());
                out.setText(a.getString(R.string.plat_sign_out));
                out.setAllCaps(false);
                out.setTextSize(13);
                out.setTextColor(Color.WHITE);
                out.setBackground(GlassUi.dangerButton(a));
                if (isTv) {
                    out.setMinHeight(0);
                    out.setMinimumHeight(a.dp(38));
                    out.setPadding(a.dp(12), a.dp(6), a.dp(12), a.dp(6));
                } else {
                    out.setPadding(a.dp(12), a.dp(10), a.dp(12), a.dp(10));
                }
                out.setOnClickListener(v -> confirmSignOut(p));
                LinearLayout.LayoutParams olp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                olp.leftMargin = a.dp(8);
                line.addView(out, olp);
                signOutByRow.put(leftIdx, out);
                if (leftIdx == 0) firstSignOutBtn = out;
            }

            left.addView(line, a.row(leftIdx == 0 ? 0 : cardGap));
            leftIdx++;
            if (isSel) defaultFocus = card;
        }

        // 6th card: Other Players (2 lines: title + "No Sign-in · N enabled")
        int otherCount = OtherPlayersConfig.enabledCount(a.prefs);
        LinearLayout otherCard = new LinearLayout(a);
        otherCard.setId(View.generateViewId());
        otherCard.setOrientation(LinearLayout.HORIZONTAL);
        otherCard.setGravity(Gravity.CENTER_VERTICAL);
        otherCard.setFocusable(true);
        otherCard.setClickable(true);
        otherCard.setBackground(GlassUi.defaultCard(a));
        otherCard.setPadding(a.dp(14), a.dp(cardPadV), a.dp(14), a.dp(cardPadV));
        otherCard.setTag("plat_other");
        if (isTv) otherCard.setNextFocusDownId(backId);
        leftCards.put("other", otherCard);
        leftOrder.add("other");
        leftCardList.add(otherCard);
        otherCard.addView(GlassUi.badgeView(a, "other", 0xFF00B4D8, "▶", badgeDp));

        LinearLayout oTxt = new LinearLayout(a);
        oTxt.setOrientation(LinearLayout.VERTICAL);
        oTxt.setDuplicateParentStateEnabled(true);
        LinearLayout.LayoutParams otlp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        otlp.leftMargin = a.dp(12);
        TextView oName = new TextView(a);
        oName.setText(a.getString(R.string.plat_other_title));
        oName.setTextSize(nameSp);
        oName.setTypeface(isOther ? Typeface.DEFAULT_BOLD : Typeface.DEFAULT);
        oName.setTextColor(Color.WHITE);
        oName.setSingleLine(true);
        oName.setEllipsize(TextUtils.TruncateAt.END);
        oTxt.addView(oName);
        leftTitles.put("other", oName);

        TextView oSub = new TextView(a);
        oSub.setText(formatOtherCardSubtitle(
                a.getString(R.string.plat_other_subtitle),
                otherCount > 0
                        ? a.getResources().getQuantityString(R.plurals.plat_other_summary, otherCount, otherCount)
                        : a.getString(R.string.plat_other_none)));
        oSub.setTextSize(subSp);
        if (otherCount > 0) oSub.setTextColor(GlassUi.GREEN);
        else GlassUi.applySecondaryText(oSub);
        oSub.setSingleLine(true);
        oSub.setEllipsize(TextUtils.TruncateAt.END);
        oTxt.addView(oSub);
        otherCard.addView(oTxt, otlp);
        a.otherPlayersCardRef = otherCard;
        a.otherPlayersCountView = oSub;

        otherCard.setOnFocusChangeListener((v, hasFocus) -> {
            if (hasFocus) selectPlatform.accept("other", false);
        });
        otherCard.setOnClickListener(v -> {
            selectPlatform.accept("other", true);
            focusFirstChild(right);
        });

        left.addView(otherCard, a.row(cardGap));
        if (isOther) defaultFocus = otherCard;

        View inlineFocus = populatePlatformRightPane(right, currentId[0], inlineQr);

        split.addView(left);
        split.addView(rightScroll);
        a.page.addView(split, a.row(8));
        if (isTv) {
            if (firstCard != null) {
                a.wireTvHelpFocus(helpBtn, firstCard, firstSignOutBtn);
            }
            syncBackUpFocus.run();
        }
        a.page.addView(platWarn, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        a.page.addView(backBtn, a.row(12));
        a.bindTwoPaneDpadNavigation(
                helpBtn, leftCardList, signOutByRow, rightScroll, backBtn, null,
                () -> Math.max(0, leftOrder.indexOf(currentId[0])),
                idx -> selectPlatform.accept(leftOrder.get(idx), false),
                rebuildRightNow,
                () -> rightRebuilding[0],
                updateLeftBarVisuals);

        if (inlineFocus != null) {
            inlineFocus.requestFocus();
        } else if (focusTag != null) {
            View target = a.page.findViewWithTag(focusTag);
            View focus = target != null ? target : defaultFocus;
            if (focus != null) focus.requestFocus();
        } else if (defaultFocus != null) {
            defaultFocus.requestFocus();
        }
    }

    /** Phone Level 1: full-width list of Server Platforms + Other Players. */
    void showPlatformsListPhone(String focusTag) {
        a.start("platforms_list", null, a::showMain);
        a.addTitleWithHelp(a.getString(R.string.menu_platforms), HelpContent.PAGE_PLATFORMS, false);
        a.pageRebuilder = () -> showPlatforms(null, false, focusTag);

        for (PlatformConfig.Platform p : PlatformConfig.orderedPlatforms(a.prefs)) {
            boolean signedIn = PlatformConfig.isSignedIn(a.prefs, p.id);
            LinearLayout card = new LinearLayout(a);
            card.setOrientation(LinearLayout.HORIZONTAL);
            card.setGravity(Gravity.CENTER_VERTICAL);
            card.setFocusable(true);
            card.setClickable(true);
            card.setBackground(GlassUi.defaultCard(a));
            card.setPadding(a.dp(14), a.dp(12), a.dp(14), a.dp(12));
            card.setTag("plat_" + p.id);
            card.setOnClickListener(v -> {
                a.savedPageScrollY.put("platforms_list", a.scroll != null ? a.scroll.getScrollY() : 0);
                showPlatformDetailPhone(p.id, null);
            });

            card.addView(GlassUi.badgeView(a, p.id, p.brandColor, p.name.substring(0, 1), 34));

            LinearLayout txt = new LinearLayout(a);
            txt.setOrientation(LinearLayout.VERTICAL);
            txt.setDuplicateParentStateEnabled(true);
            LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            tlp.leftMargin = a.dp(12);

            TextView name = new TextView(a);
            name.setText(p.name);
            name.setTextSize(16);
            name.setTextColor(Color.WHITE);
            txt.addView(name);

            TextView sub = new TextView(a);
            String host = PlatformConfig.host(a.prefs, p.id);
            sub.setText(signedIn
                    ? (a.getString(R.string.plat_signed_in) + (host.isEmpty() ? "" : " · " + host))
                    : a.getString(R.string.plat_not_signed_in));
            sub.setTextSize(12.5f);
            if (signedIn) sub.setTextColor(GlassUi.GREEN);
            else GlassUi.applySecondaryText(sub);
            sub.setSingleLine(true);
            sub.setEllipsize(TextUtils.TruncateAt.END);
            txt.addView(sub);
            card.addView(txt, tlp);

            TextView chev = new TextView(a);
            chev.setText("›");
            chev.setTextSize(20);
            GlassUi.applySecondaryText(chev);
            LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            clp.leftMargin = a.dp(8);
            card.addView(chev, clp);

            a.page.addView(card, a.row(8));
        }

        int otherCount = OtherPlayersConfig.enabledCount(a.prefs);
        LinearLayout otherCard = new LinearLayout(a);
        otherCard.setOrientation(LinearLayout.HORIZONTAL);
        otherCard.setGravity(Gravity.CENTER_VERTICAL);
        otherCard.setFocusable(true);
        otherCard.setClickable(true);
        otherCard.setBackground(GlassUi.defaultCard(a));
        otherCard.setPadding(a.dp(14), a.dp(12), a.dp(14), a.dp(12));
        otherCard.setTag("plat_other");
        otherCard.setOnClickListener(v -> {
            a.savedPageScrollY.put("platforms_list", a.scroll != null ? a.scroll.getScrollY() : 0);
            showPlatformDetailPhone("other", null);
        });
        otherCard.addView(GlassUi.badgeView(a, "other", 0xFF00B4D8, "▶", 34));

        LinearLayout oTxt = new LinearLayout(a);
        oTxt.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams otlp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        otlp.leftMargin = a.dp(12);

        TextView oName = new TextView(a);
        oName.setText(a.getString(R.string.plat_other_title));
        oName.setTextSize(16);
        oName.setTextColor(Color.WHITE);
        oTxt.addView(oName);

        TextView oSubTitle = new TextView(a);
        oSubTitle.setText(a.getString(R.string.plat_other_subtitle));
        oSubTitle.setTextSize(12);
        oSubTitle.setTextColor(GlassUi.MUTED);
        oTxt.addView(oSubTitle);

        TextView oSub = new TextView(a);
        oSub.setText(otherCount > 0
                ? a.getResources().getQuantityString(R.plurals.plat_other_summary, otherCount, otherCount)
                : a.getString(R.string.plat_other_none));
        oSub.setTextSize(12.5f);
        oSub.setTextColor(otherCount > 0 ? GlassUi.GREEN : GlassUi.MUTED);
        oSub.setSingleLine(true);
        oSub.setEllipsize(TextUtils.TruncateAt.END);
        oTxt.addView(oSub);
        otherCard.addView(oTxt, otlp);

        TextView oChev = new TextView(a);
        oChev.setText("›");
        oChev.setTextSize(20);
        oChev.setTextColor(GlassUi.MUTED);
        LinearLayout.LayoutParams oclp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        oclp.leftMargin = a.dp(8);
        otherCard.addView(oChev, oclp);

        a.page.addView(otherCard, a.row(8));
        a.page.addView(GlassUi.settingRow(a, a.getString(R.string.btn_back), null, v -> a.showMain()), a.row(12));
        if (focusTag != null) {
            View target = a.page.findViewWithTag(focusTag);
            if (target != null) target.requestFocus();
        }
    }

    /** Phone Level 2: full-width platform or Other Players detail page (no QR login). */
    private void showPlatformDetailPhone(String selectedId, String focusTag) {
        boolean isOther = "other".equals(selectedId);
        Runnable goBackToList = () -> {
            Integer sy = a.savedPageScrollY.get("platforms_list");
            a.pendingRestoreScrollY = sy != null ? sy : 0;
            showPlatformsListPhone("plat_" + selectedId);
        };
        a.start("platform_detail_" + selectedId, null, goBackToList);
        a.pageRebuilder = () -> showPlatforms(selectedId, false, focusTag);

        if (isOther) {
            LinearLayout hdr = new LinearLayout(a);
            hdr.setOrientation(LinearLayout.HORIZONTAL);
            hdr.setGravity(Gravity.CENTER_VERTICAL);
            hdr.addView(GlassUi.badgeView(a, "other", 0xFF00B4D8, "▶", 38));
            LinearLayout titleCol = new LinearLayout(a);
            titleCol.setOrientation(LinearLayout.VERTICAL);
            LinearLayout.LayoutParams ptlp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            ptlp.leftMargin = a.dp(12);
            TextView pTitle = new TextView(a);
            pTitle.setText(a.getString(R.string.plat_other_title));
            pTitle.setTextSize(22);
            pTitle.setTypeface(Typeface.DEFAULT_BOLD);
            pTitle.setTextColor(Color.WHITE);
            titleCol.addView(pTitle);
            TextView pSub = new TextView(a);
            pSub.setText(a.getString(R.string.plat_other_subtitle));
            pSub.setTextSize(13);
            pSub.setTextColor(GlassUi.MUTED);
            titleCol.addView(pSub);
            hdr.addView(titleCol, ptlp);
            a.page.addView(hdr, a.row(6));

            buildOtherPlayersBody(a.page);

            TextView platWarn = new TextView(a);
            platWarn.setText(LongText.get(a, "plat_other_desc"));
            platWarn.setTextSize(12.5f);
            platWarn.setTextColor(GlassUi.RED_TEXT);
            platWarn.setLineSpacing(a.dp(3), 1f);
            platWarn.setPadding(a.dp(4), a.dp(12), a.dp(4), 0);
            a.page.addView(platWarn, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

            a.page.addView(GlassUi.settingRow(a, a.getString(R.string.btn_back), null, v -> goBackToList.run()), a.row(12));
            if (focusTag != null) {
                View target = a.page.findViewWithTag(focusTag);
                if (target != null) target.requestFocus();
            }
            return;
        }

        PlatformConfig.Platform selected = PlatformConfig.byId(selectedId);
        LinearLayout hdr = new LinearLayout(a);
        hdr.setOrientation(LinearLayout.HORIZONTAL);
        hdr.setGravity(Gravity.CENTER_VERTICAL);
        hdr.addView(GlassUi.badgeView(a, selected.id, selected.brandColor, selected.name.substring(0, 1), 38));
        TextView pTitle = new TextView(a);
        pTitle.setText(selected.name);
        pTitle.setTextSize(22);
        pTitle.setTypeface(Typeface.DEFAULT_BOLD);
        pTitle.setTextColor(Color.WHITE);
        LinearLayout.LayoutParams ptlp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        ptlp.leftMargin = a.dp(12);
        hdr.addView(pTitle, ptlp);
        a.page.addView(hdr, a.row(6));

        LinearLayout card = new LinearLayout(a);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(GlassUi.rounded(a, GlassUi.CARD, GlassUi.CARD_BORDER, 16, 1));
        card.setPadding(a.dp(16), a.dp(16), a.dp(16), a.dp(16));

        boolean selSigned = PlatformConfig.isSignedIn(a.prefs, selected.id);
        String host = PlatformConfig.host(a.prefs, selected.id);
        String acct = PlatformConfig.accountLabel(a.prefs, selected.id);
        TextView stateLine = new TextView(a);
        if (selSigned) {
            String details = host.isEmpty() ? acct : (acct.isEmpty() || acct.equals(selected.name) ? host : acct + " · " + host);
            stateLine.setText(a.getString(R.string.plat_signed_in) + (details.isEmpty() ? "" : " · " + details));
        } else {
            stateLine.setText(a.getString(R.string.plat_not_signed_in));
        }
        stateLine.setTextSize(14);
        stateLine.setTextColor(selSigned ? GlassUi.GREEN : GlassUi.MUTED);
        card.addView(stateLine);

        if (selSigned) {
            Button out = new Button(a);
            out.setText(a.getString(R.string.plat_sign_out));
            out.setAllCaps(false);
            out.setTextSize(15);
            out.setTextColor(Color.WHITE);
            out.setBackground(GlassUi.dangerButton(a));
            out.setPadding(a.dp(16), a.dp(12), a.dp(16), a.dp(12));
            out.setOnClickListener(v -> confirmSignOut(selected));
            card.addView(out, a.row(12));
            if (ServerAppsConfig.supportsCustomApps(selected.id)) {
                card.addView(buildServerCustomAppsRow(selected.id, false), a.row(10));
            }
        } else {
            boolean isStremio = "stremio".equals(selected.id);
            boolean isPlex = "plex".equals(selected.id);
            boolean isEmby = "emby".equals(selected.id);

            if (isPlex) {
                LinearLayout pinBox = new LinearLayout(a);
                pinBox.setOrientation(LinearLayout.VERTICAL);
                TextView pinCodeView = new TextView(a);
                pinCodeView.setTextSize(28);
                pinCodeView.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
                pinCodeView.setTextColor(GlassUi.GREEN);
                pinCodeView.setGravity(Gravity.CENTER_HORIZONTAL);
                pinCodeView.setVisibility(View.GONE);
                pinBox.addView(pinCodeView, a.row(8));

                Button plexLinkBtn = a.primaryBtn("plex.tv/link", v -> {
                    int myGen = ++a.pinPollGen;
                    a.pinPolling = true;
                    pinCodeView.setVisibility(View.VISIBLE);
                    pinCodeView.setText("----");
                    a.setStatus(a.getString(R.string.status_plex_pin_req), GlassUi.MUTED);
                    String dev = a.prefs.getString("device", "suboverlay-tv");
                    a.worker.execute(() -> {
                        try {
                            Plex px = new Plex(dev);
                            Plex.Pin pin = px.requestPin();
                            if (!a.pinPolling || a.pinPollGen != myGen) return;
                            a.ui(() -> {
                                if (!a.pinPolling || a.pinPollGen != myGen) return;
                                pinCodeView.setText(pin.code);
                                a.setStatus(a.getString(R.string.status_plex_pin_enter), GlassUi.MUTED);
                                try {
                                    a.startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse("https" + "://plex.tv/link")));
                                } catch (Exception ignored) {}
                            });
                            for (int i = 0; i < 60 && a.pinPolling && a.pinPollGen == myGen; i++) {
                                Thread.sleep(3000);
                                if (!a.pinPolling || a.pinPollGen != myGen) return;
                                String tok = px.pollPin(pin.id);
                                if (tok != null) {
                                    String srv = px.discoverServer(tok);
                                    if (!a.pinPolling || a.pinPollGen != myGen) return;
                                    String saveTok = px.resolvedToken();
                                    if (saveTok == null || saveTok.isEmpty()) saveTok = tok;
                                    PlatformConfig.saveConnection(a.prefs, "plex", srv, "Plex", saveTok);
                                    a.pinPolling = false;
                                    a.ui(() -> showPlatformDetailPhone("plex", null));
                                    return;
                                }
                            }
                            if (a.pinPolling && a.pinPollGen == myGen) {
                                a.pinPolling = false;
                                a.ui(() -> {
                                    pinCodeView.setText("----");
                                    a.say(a.getString(R.string.status_plex_pin_expired), false);
                                });
                            }
                        } catch (Exception e) {
                            if (a.pinPolling && a.pinPollGen == myGen) {
                                a.pinPolling = false;
                                a.ui(() -> a.say(a.explain(e), false));
                            }
                        }
                    });
                });
                card.addView(plexLinkBtn, a.row(12));
                card.addView(pinBox);
            }

            EditText serverField = isStremio ? null : a.inlineField(card,
                    a.getString(R.string.plat_server) + " (" + selected.defaultHostHint + ")",
                    InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
            if (serverField != null) {
                String prefill = isEmby
                        ? (a.typed != null ? a.typed : a.prefs.getString("base", "").replaceAll("/emby$", ""))
                        : PlatformConfig.host(a.prefs, selected.id);
                serverField.setText(prefill);
            }
            if ("silo".equals(selected.id)) {
                TextView siloAddrHint = new TextView(a);
                siloAddrHint.setText(a.getString(R.string.plat_silo_addr_hint));
                siloAddrHint.setTextSize(12);
                siloAddrHint.setTextColor(GlassUi.MUTED);
                card.addView(siloAddrHint, a.row(4));
            }

            EditText userField = isPlex ? null : a.inlineField(card,
                    isStremio ? a.getString(R.string.plat_email) : a.getString(R.string.plat_user),
                    InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
            if (userField != null && !isEmby) userField.setText(PlatformConfig.accountLabel(a.prefs, selected.id));
            if ("silo".equals(selected.id)) {
                TextView siloProfileHint = new TextView(a);
                siloProfileHint.setText(a.getString(R.string.plat_silo_profile_hint));
                siloProfileHint.setTextSize(12);
                siloProfileHint.setTextColor(GlassUi.MUTED);
                card.addView(siloProfileHint, a.row(4));
            }

            EditText secretField = a.inlineField(card,
                    isPlex ? "X-Plex-Token" : a.getString(R.string.plat_pass),
                    isPlex ? (InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS)
                            : (InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD));
            secretField.setImeOptions(EditorInfo.IME_ACTION_DONE | EditorInfo.IME_FLAG_NO_EXTRACT_UI);

            Button connect = a.primaryBtn(a.getString(R.string.plat_connect), v -> {
                String h = serverField == null ? "" : serverField.getText().toString().trim();
                String u = userField == null ? "" : userField.getText().toString().trim();
                String s = secretField.getText().toString();
                if (isEmby) a.typed = h;
                if (isPlex) {
                    String dev = a.prefs.getString("device", "suboverlay-tv");
                    a.run(a.getString(R.string.status_connecting_to, "Plex"), () -> {
                        Plex px = new Plex(dev);
                        px.verify(h, s);
                        return px;
                    }, px -> {
                        PlatformConfig.saveConnection(a.prefs, "plex", px.base, "Plex", px.token);
                        showPlatformDetailPhone("plex", null);
                    });
                } else {
                    authenticatePlatform(selected, h, u, s);
                }
            });
            card.addView(connect, a.row(12));
            a.status = a.createStatusText(card, "", 14, GlassUi.RED_TEXT, 6);
        }
        a.page.addView(card, a.row(10));

        if (selected.supportedApps != null && selected.supportedApps.length > 0) {
            a.page.addView(buildSupportedAppsBox(selected.supportedApps), a.row(10));
        }

        TextView platWarn = new TextView(a);
        platWarn.setText(LongText.get(a, "plat_disclaimer", a.deviceLoc()));
        platWarn.setTextSize(12.5f);
        platWarn.setTextColor(GlassUi.RED_TEXT);
        platWarn.setLineSpacing(a.dp(3), 1f);
        platWarn.setPadding(a.dp(4), a.dp(12), a.dp(4), 0);
        a.page.addView(platWarn, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        a.page.addView(GlassUi.settingRow(a, a.getString(R.string.btn_back), null, v -> goBackToList.run()), a.row(12));
        if (focusTag != null) {
            View target = a.page.findViewWithTag(focusTag);
            if (target != null) target.requestFocus();
        }
    }

    private View populatePlatformRightPane(LinearLayout right, String selId, boolean inlineQr) {
        View focus = populatePlatformRightPaneBody(right, selId, inlineQr);
        MainActivity.wireLastFocusableDown(right, a.platBackBtnId);
        return focus;
    }

    private View populatePlatformRightPaneBody(LinearLayout right, String selId, boolean inlineQr) {
        right.removeAllViews();
        if ("other".equals(selId)) {
            right.setDescendantFocusability(ViewGroup.FOCUS_AFTER_DESCENDANTS);
            buildOtherPlayersPane(right);
            return null;
        }
        PlatformConfig.Platform selected = PlatformConfig.byId(selId);
        LinearLayout hdr = new LinearLayout(a);
        hdr.setOrientation(LinearLayout.HORIZONTAL);
        hdr.setGravity(Gravity.CENTER_VERTICAL);
        hdr.addView(GlassUi.badgeView(a, selected.id, selected.brandColor, selected.name.substring(0, 1), 38));
        TextView pTitle = new TextView(a);
        pTitle.setText(selected.name);
        pTitle.setTextSize(22);
        pTitle.setTypeface(Typeface.DEFAULT_BOLD);
        pTitle.setTextColor(Color.WHITE);
        LinearLayout.LayoutParams ptlp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        ptlp.leftMargin = a.dp(12);
        hdr.addView(pTitle, ptlp);
        right.addView(hdr);

        boolean selSigned = PlatformConfig.isSignedIn(a.prefs, selected.id);
        boolean hasCustomApps = selSigned && !inlineQr && ServerAppsConfig.supportsCustomApps(selected.id);
        boolean compactUnsigned = !selSigned && !inlineQr
                && selected.supportedApps != null && selected.supportedApps.length >= 12;
        boolean compactPane = hasCustomApps || compactUnsigned;
        String host = PlatformConfig.host(a.prefs, selected.id);
        TextView stateLine = new TextView(a);
        stateLine.setText(selSigned
                ? (a.getString(R.string.plat_signed_in) + (host.isEmpty() ? "" : " · " + host))
                : a.getString(R.string.plat_not_signed_in));
        stateLine.setTextSize(14);
        stateLine.setTextColor(selSigned ? GlassUi.GREEN : GlassUi.MUTED);
        right.addView(stateLine, a.row(compactUnsigned ? 4 : (hasCustomApps ? 5 : 8)));

        if (!inlineQr && selected.supportedApps != null && selected.supportedApps.length > 0) {
            right.addView(buildSupportedAppsBox(selected.supportedApps, compactPane),
                    a.row(compactUnsigned ? 6 : (hasCustomApps ? 7 : 10)));
        }

        // Already signed in: on narrow screens show Sign Out here so it doesn't squeeze left-pane names
        if (selSigned && !inlineQr) {
            if (a.isNarrowScreen()) {
                right.setDescendantFocusability(ViewGroup.FOCUS_AFTER_DESCENDANTS);
                Button out = new Button(a);
                out.setText(a.getString(R.string.plat_sign_out));
                out.setAllCaps(false);
                out.setTextSize(14);
                out.setTextColor(Color.WHITE);
                out.setBackground(GlassUi.dangerButton(a));
                out.setPadding(a.dp(16), a.dp(11), a.dp(16), a.dp(11));
                out.setOnClickListener(v -> confirmSignOut(selected));
                right.addView(out, a.row(12));
            }
            if (hasCustomApps) {
                right.setDescendantFocusability(ViewGroup.FOCUS_AFTER_DESCENDANTS);
                right.addView(buildServerCustomAppsRow(selected.id, true), a.row(7));
                return null;
            }
            if (!a.isNarrowScreen()) {
                right.setDescendantFocusability(ViewGroup.FOCUS_BLOCK_DESCENDANTS);
            }
            return null;
        }

        right.setDescendantFocusability(ViewGroup.FOCUS_AFTER_DESCENDANTS);
        if (inlineQr) {
            if ("plex".equals(selected.id)) {
                a.status = a.createStatusText(right, a.getString(R.string.status_plex_pin_req), 14, GlassUi.MUTED, 6);
                boolean narrow = a.isNarrowScreen();
                TextView codeView = new TextView(a);
                codeView.setText("----");
                codeView.setTextSize(32);
                codeView.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
                codeView.setTextColor(GlassUi.GREEN);
                if (narrow) codeView.setGravity(Gravity.CENTER_HORIZONTAL);

                TextView linkView = new TextView(a);
                linkView.setText("plex.tv/link");
                linkView.setTextSize(15);
                linkView.setTextColor(0xFF64D2FF);
                if (narrow) linkView.setGravity(Gravity.CENTER_HORIZONTAL);

                Button retryPinBtn = a.primaryBtn(a.getString(R.string.plat_plex_retry_code), null);
                retryPinBtn.setVisibility(View.GONE);
                right.addView(a.buildQrBox("https" + "://plex.tv/link", narrow ? 180 : 156, narrow, 14, infoCol -> {
                    infoCol.addView(codeView);
                    infoCol.addView(linkView, a.row(4));
                    infoCol.addView(retryPinBtn, a.row(8));
                }), a.row(10));

                Runnable startPlexInlinePin = () -> {
                    int myGen = ++a.pinPollGen;
                    a.pinPolling = true;
                    codeView.setText("----");
                    retryPinBtn.setVisibility(View.GONE);
                    a.setStatus(a.getString(R.string.status_plex_pin_req), GlassUi.MUTED);
                    String dev = a.prefs.getString("device", "suboverlay-tv");
                    a.worker.execute(() -> {
                        try {
                            Plex px = new Plex(dev);
                            Plex.Pin pin = px.requestPin();
                            if (!a.pinPolling || a.pinPollGen != myGen) return;
                            a.ui(() -> {
                                if (!a.pinPolling || a.pinPollGen != myGen) return;
                                codeView.setText(pin.code);
                                a.setStatus(a.getString(R.string.status_plex_pin_enter), GlassUi.MUTED);
                            });
                            for (int i = 0; i < 60 && a.pinPolling && a.pinPollGen == myGen; i++) {
                                Thread.sleep(3000);
                                if (!a.pinPolling || a.pinPollGen != myGen) return;
                                String tok = px.pollPin(pin.id);
                                if (tok != null) {
                                    String srv = px.discoverServer(tok);
                                    if (!a.pinPolling || a.pinPollGen != myGen) return;
                                    String saveTok = px.resolvedToken();
                                    if (saveTok == null || saveTok.isEmpty()) saveTok = tok;
                                    PlatformConfig.saveConnection(a.prefs, "plex", srv, "Plex", saveTok);
                                    a.pinPolling = false;
                                    a.ui(() -> showPlatforms("plex", false, "plat_plex"));
                                    return;
                                }
                            }
                            if (a.pinPolling && a.pinPollGen == myGen) {
                                a.pinPolling = false;
                                a.ui(() -> {
                                    codeView.setText("----");
                                    a.say(a.getString(R.string.status_plex_pin_expired), false);
                                    retryPinBtn.setVisibility(View.VISIBLE);
                                    retryPinBtn.requestFocus();
                                });
                            }
                        } catch (Exception e) {
                            if (a.pinPolling && a.pinPollGen == myGen) {
                                a.pinPolling = false;
                                a.ui(() -> {
                                    a.say(a.explain(e), false);
                                    retryPinBtn.setVisibility(View.VISIBLE);
                                });
                            }
                        }
                    });
                };
                retryPinBtn.setOnClickListener(v -> startPlexInlinePin.run());
                startPlexInlinePin.run();
            } else {
                a.status = a.createStatusText(right, "", 14, GlassUi.MUTED, 6);
                boolean isStremio = "stremio".equals(selected.id);
                try {
                    KeyPage.PageTexts platTexts = new KeyPage.PageTexts(
                            Lang.get(a),
                            a.getString(R.string.phone_sent_plat),
                            a.getString(R.string.phone_bad_key),
                            a.getString(R.string.phone_project_id),
                            a.getString(R.string.phone_not_found),
                            a.getString(R.string.phone_too_large));
                    String qrNote = "silo".equals(selected.id)
                            ? a.getString(R.string.plat_silo_addr_hint) + " " + a.getString(R.string.plat_silo_profile_hint) + " " + a.getString(R.string.phone_plat_note)
                            : a.getString(R.string.phone_plat_note);
                    a.keyPage = KeyPage.forPlatform(
                            selected.name + " · " + a.getString(R.string.phone_sign_in_title),
                            selected.defaultHostHint,
                            !isStremio,
                            true,
                            isStremio ? a.getString(R.string.plat_email) : a.getString(R.string.plat_user),
                            a.getString(R.string.plat_pass),
                            true,
                            a.getString(R.string.phone_sign_in_btn),
                            qrNote,
                            platTexts,
                            fields -> a.ui(() -> {
                                if (a.keyPage == null) return;
                                // Keep KeyPage open until sign-in succeeds so users can retry on wrong password
                                // without facing a dead QR code on TV (start() closes KeyPage on success/navigation).
                                String hostVal = fields.getOrDefault("host", "").trim();
                                String user = fields.getOrDefault("user", "").trim();
                                String secret = fields.getOrDefault("secret", "");
                                authenticatePlatform(selected, hostVal, user, secret);
                            }));
                    a.keyPage.start();

                    boolean narrow = a.isNarrowScreen();
                    right.addView(a.buildLabeledQrBox(a.keyPage.address(), narrow ? 180 : 156, narrow, 14,
                            a.getString(R.string.plat_login_qr), 15, a.keyPage.address(), 13), a.row(10));
                } catch (IOException e) {
                    a.say(a.getString(R.string.err_no_network), false);
                }
            }

            LinearLayout cancelRow = GlassUi.settingRow(a, a.getString(R.string.btn_cancel), null,
                    v -> showPlatforms(selected.id, false, "plat_qr"));
            right.addView(cancelRow, a.row(12));
            return cancelRow;
        } else {
            LinearLayout qrRow = GlassUi.settingRow(a, a.getString(R.string.plat_login_qr), null,
                    v -> showPlatforms(selected.id, true, null));
            if (compactUnsigned) qrRow.setPadding(a.dp(18), a.dp(9), a.dp(18), a.dp(9));
            qrRow.setTag("plat_qr");
            right.addView(qrRow, a.row(compactUnsigned ? 7 : 12));

            LinearLayout tvRow = GlassUi.settingRow(a, a.getString(a.loginOnDeviceRes()), null, v -> {
                if ("emby".equals(selected.id)) showEmbyTvSignIn(null);
                else showGenericPlatformTvSignIn(selected);
            });
            if (compactUnsigned) tvRow.setPadding(a.dp(18), a.dp(9), a.dp(18), a.dp(9));
            tvRow.setTag("plat_tv");
            right.addView(tvRow, a.row(compactUnsigned ? 6 : 8));
            return null;
        }
    }

    private void confirmSignOut(PlatformConfig.Platform p) {
        Lang.showDialog(a, new AlertDialog.Builder(a)
                .setTitle(p.name)
                .setMessage(a.getString(R.string.plat_sign_out_confirm, p.name))
                .setPositiveButton(R.string.btn_confirm, (d, w) -> {
                    String dev = a.prefs.getString("device", "suboverlay-tv");
                    if ("emby".equals(p.id)) {
                        Emby old = new Emby(dev);
                        old.base = a.emby.base;
                        old.token = a.emby.token;
                        old.userId = a.emby.userId;
                        a.emby.token = a.emby.userId = null;
                        PlatformConfig.signOut(a.prefs, "emby");
                        if (old.base != null && !old.base.isEmpty() && old.token != null && !old.token.isEmpty() && !a.worker.isShutdown()) {
                            a.worker.execute(() -> { try { old.signOut(); } catch (Exception ignored) {} });
                        }
                    } else if ("jellyfin".equals(p.id)) {
                        Jellyfin old = Jellyfin.fromPrefs(a.prefs, dev);
                        PlatformConfig.signOut(a.prefs, "jellyfin");
                        if (!old.base.isEmpty() && !old.token.isEmpty() && !a.worker.isShutdown()) {
                            a.worker.execute(() -> { try { old.signOut(); } catch (Exception ignored) {} });
                        }
                    } else if ("silo".equals(p.id)) {
                        Silo old = Silo.fromPrefs(a.prefs, dev);
                        PlatformConfig.signOut(a.prefs, "silo");
                        if (!old.base.isEmpty() && !old.token.isEmpty() && !a.worker.isShutdown()) {
                            a.worker.execute(() -> { try { old.signOut(); } catch (Exception ignored) {} });
                        }
                    } else {
                        if ("stremio".equals(p.id)) Stremio.clearCache();
                        PlatformConfig.signOut(a.prefs, p.id);
                    }
                    showPlatforms(p.id, false, "plat_" + p.id);
                })
                .setNegativeButton(R.string.btn_cancel, null));
    }

    /**
     * Formats supported app names as plain text separated by "\u00A0· ", keeping the middle dot
     * attached to the end of the preceding name (never starting a new line) and using non-breaking
     * spaces/hyphens inside app names so line wrapping never splits an app name.
     */

    /** Subtle dark info box listing official + verified third-party clients for a server platform. */
    private LinearLayout buildSupportedAppsBox(String[] apps) {
        return buildSupportedAppsBox(apps, false);
    }

    private LinearLayout buildSupportedAppsBox(String[] apps, boolean compact) {
        LinearLayout box = new LinearLayout(a);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setBackground(GlassUi.rounded(a, 0xFF16181D, GlassUi.CARD_BORDER, 12, 1));
        int padV = a.dp(compact ? 7 : 10);
        box.setPadding(a.dp(12), padV, a.dp(12), padV);

        TextView lbl = new TextView(a);
        lbl.setText(a.getString(R.string.plat_supported_apps));
        lbl.setTextSize(11);
        lbl.setAllCaps(true);
        lbl.setLetterSpacing(0.06f);
        lbl.setTypeface(Typeface.DEFAULT_BOLD);
        lbl.setTextColor(GlassUi.MUTED);
        box.addView(lbl);

        TextView appsView = new TextView(a);
        appsView.setText(MainActivity.formatSupportedAppsText(apps));
        appsView.setTextSize(12.5f);
        appsView.setTextColor(0xFFE5E7EB);
        appsView.setLineSpacing(a.dp(compact ? 2 : 4), 1f);
        box.addView(appsView, a.row(compact ? 4 : 7));

        TextView note = new TextView(a);
        note.setText(a.getString(R.string.plat_supported_note));
        note.setTextSize(11.5f);
        note.setTextColor(GlassUi.MUTED);
        box.addView(note, a.row(compact ? 5 : 8));
        return box;
    }

    /** Right pane when Other Players is selected: verified player toggles + custom app picker. */
    private void buildOtherPlayersPane(LinearLayout right) {
        LinearLayout hdr = new LinearLayout(a);
        hdr.setOrientation(LinearLayout.HORIZONTAL);
        hdr.setGravity(Gravity.CENTER_VERTICAL);
        hdr.addView(GlassUi.badgeView(a, "other", 0xFF00B4D8, "▶", 38));

        LinearLayout titleCol = new LinearLayout(a);
        titleCol.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams ptlp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        ptlp.leftMargin = a.dp(12);
        TextView pTitle = new TextView(a);
        pTitle.setText(a.getString(R.string.plat_other_title));
        pTitle.setTextSize(20);
        pTitle.setTypeface(Typeface.DEFAULT_BOLD);
        pTitle.setTextColor(Color.WHITE);
        titleCol.addView(pTitle);
        TextView pSub = new TextView(a);
        pSub.setText(a.getString(R.string.plat_other_subtitle));
        pSub.setTextSize(13);
        pSub.setTextColor(GlassUi.MUTED);
        titleCol.addView(pSub);
        hdr.addView(titleCol, ptlp);
        right.addView(hdr);
        buildOtherPlayersBody(right);
    }

    /** Populates Other Players local-subtitle & player toggles into the given container (shared by TV & Phone). */
    private void buildOtherPlayersBody(LinearLayout right) {
        a.onOtherPlayersPane = true;
        a.otherPlayersRightPane = right;
        TextView desc = new TextView(a);
        desc.setText(a.getString(R.string.plat_other_short_desc));
        desc.setTextSize(12.5f);
        desc.setTextColor(GlassUi.MUTED);
        right.addView(desc, a.row(6));

        // --- Step 2: Optional local video subtitle toggles (default OFF) ---
        boolean embOn = LocalVideo.isEmbeddedEnabled(a, a.prefs);
        right.addView(buildOtherToggleRow(
                "other_local_embedded",
                a.getString(R.string.local_sub_embedded_title),
                a.getString(R.string.local_sub_embedded_desc),
                embOn,
                v -> toggleLocalEmbedded()), a.row(8));

        boolean sideOn = LocalVideo.isSidecarEnabled(a, a.prefs);
        right.addView(buildOtherToggleRow(
                "other_local_sidecar",
                a.getString(R.string.local_sub_sidecar_title),
                a.getString(R.string.local_sub_sidecar_desc),
                sideOn,
                v -> toggleLocalSidecar()), a.row(6));

        View localDiv = new View(a);
        localDiv.setBackgroundColor(GlassUi.DIVIDER);
        LinearLayout.LayoutParams ldlp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, a.dp(1));
        ldlp.topMargin = a.dp(8);
        ldlp.bottomMargin = a.dp(4);
        right.addView(localDiv, ldlp);
        // --- End Step 2 ---

        // Preset verified players (in-place switch updates keep focus and scroll position untouched)
        for (OtherPlayersConfig.Preset preset : OtherPlayersConfig.PRESETS) {
            boolean enabled = OtherPlayersConfig.isPresetEnabled(a.prefs, preset.id);
            right.addView(buildOtherToggleRow(
                    "other_" + preset.id,
                    preset.name,
                    a.getString(preset.noteRes),
                    enabled,
                    v -> {
                        boolean next = !OtherPlayersConfig.isPresetEnabled(a.prefs, preset.id);
                        OtherPlayersConfig.setPresetEnabled(a.prefs, preset.id, next);
                        setOtherRowChecked(v, next);
                        refreshOtherCardSummary();
                    }), a.row(6));
        }

        // User-added custom installed apps sorted A-Z by display name (placed after presets)
        PackageManager pm = a.getPackageManager();
        List<String[]> customRows = new ArrayList<>();
        for (String pkg : OtherPlayersConfig.customPackages(a.prefs)) {
            String appLabel = pkg;
            try {
                CharSequence cs = pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0));
                if (cs != null && cs.length() > 0) appLabel = cs.toString();
            } catch (Exception ignored) {}
            customRows.add(new String[] { pkg, appLabel });
        }
        Collections.sort(customRows, (a, b) -> a[1].compareToIgnoreCase(b[1]));
        for (String[] entry : customRows) {
            String pkg = entry[0];
            String appLabel = entry[1];
            right.addView(buildOtherToggleRow(
                    "other_custom_" + pkg,
                    appLabel,
                    pkg,
                    true,
                    v -> {
                        OtherPlayersConfig.removeCustomPackage(a.prefs, pkg);
                        right.removeView(v);
                        refreshOtherCardSummary();
                        focusOtherRow("other_add");
                    }), a.row(6));
        }

        // Bottom Glass Pro pill button: + Choose other installed app
        TextView addBtn = new TextView(a);
        addBtn.setText(a.getString(R.string.plat_other_choose));
        addBtn.setTextSize(14);
        addBtn.setTypeface(Typeface.DEFAULT_BOLD);
        addBtn.setTextColor(Color.WHITE);
        addBtn.setGravity(Gravity.CENTER);
        addBtn.setFocusable(true);
        addBtn.setClickable(true);
        addBtn.setBackground(GlassUi.glassPillButton(a));
        addBtn.setPadding(a.dp(16), a.dp(11), a.dp(16), a.dp(11));
        addBtn.setTag("other_add");
        addBtn.setOnClickListener(v -> showInstalledAppPicker("other"));
        right.addView(addBtn, a.row(12));
    }

    private static void setOtherRowChecked(View rowView, boolean checked) {
        if (!(rowView instanceof ViewGroup)) return;
        ViewGroup vg = (ViewGroup) rowView;
        for (int i = vg.getChildCount() - 1; i >= 0; i--) {
            View c = vg.getChildAt(i);
            if (c instanceof GlassUi.IosSwitch) {
                ((GlassUi.IosSwitch) c).setState(checked, true);
                return;
            }
        }
    }

    void syncOtherLocalSwitchesInPlace() {
        if (a.otherPlayersRightPane == null) return;
        View embRow = a.otherPlayersRightPane.findViewWithTag("other_local_embedded");
        if (embRow != null) setOtherRowChecked(embRow, LocalVideo.isEmbeddedEnabled(a, a.prefs));
        View sideRow = a.otherPlayersRightPane.findViewWithTag("other_local_sidecar");
        if (sideRow != null) setOtherRowChecked(sideRow, LocalVideo.isSidecarEnabled(a, a.prefs));
    }

    void focusOtherRow(String tag) {
        if (a.otherPlayersRightPane == null || tag == null) return;
        View target = a.otherPlayersRightPane.findViewWithTag(tag);
        if (target != null) target.requestFocus();
    }

    private void refreshOtherCardSummary() {
        if (a.otherPlayersCardRef == null || a.otherPlayersCountView == null) return;
        int otherCount = OtherPlayersConfig.enabledCount(a.prefs);
        a.otherPlayersCountView.setText(formatOtherCardSubtitle(
                a.getString(R.string.plat_other_subtitle),
                otherCount > 0
                        ? a.getResources().getQuantityString(R.plurals.plat_other_summary, otherCount, otherCount)
                        : a.getString(R.string.plat_other_none)));
        if (otherCount > 0) a.otherPlayersCountView.setTextColor(GlassUi.GREEN);
        else GlassUi.applySecondaryText(a.otherPlayersCountView);
    }

    private LinearLayout buildOtherToggleRow(String tag, String title, String subtitle, boolean checked, View.OnClickListener onClick) {
        LinearLayout rowView = new LinearLayout(a);
        rowView.setOrientation(LinearLayout.HORIZONTAL);
        rowView.setGravity(Gravity.CENTER_VERTICAL);
        rowView.setFocusable(true);
        rowView.setClickable(true);
        rowView.setBackground(GlassUi.defaultCard(a));
        rowView.setPadding(a.dp(14), a.dp(9), a.dp(14), a.dp(9));
        rowView.setTag(tag);
        rowView.setOnClickListener(onClick);

        LinearLayout col = new LinearLayout(a);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setDuplicateParentStateEnabled(true);
        TextView tv = new TextView(a);
        tv.setText(title);
        tv.setTextSize(15);
        tv.setTextColor(Color.WHITE);
        col.addView(tv);
        if (subtitle != null && !subtitle.isEmpty()) {
            TextView sub = new TextView(a);
            sub.setText(subtitle);
            sub.setTextSize(11.5f);
            GlassUi.applySecondaryText(sub);
            col.addView(sub);
        }
        rowView.addView(col, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        GlassUi.IosSwitch sw = new GlassUi.IosSwitch(a);
        sw.setState(checked, true);
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        slp.leftMargin = a.dp(10);
        rowView.addView(sw, slp);
        return rowView;
    }

    // --- Step 2: Local video permission handlers (optional, user-initiated only) ---
    boolean isFireTvAllFilesAccess() {
        PackageManager pm = a.getPackageManager();
        boolean fireTv = pm != null && pm.hasSystemFeature("amazon.hardware.fire_tv");
        if (fireTv) return true;
        if (Build.VERSION.SDK_INT < 30 || pm == null) return false;
        String appPkg = null;
        String allPkg = null;
        try {
            ResolveInfo ri1 = pm.resolveActivity(new Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
                    Uri.parse("package:" + a.getPackageName())), 0);
            if (ri1 != null && ri1.activityInfo != null) appPkg = ri1.activityInfo.packageName;
        } catch (Exception ignored) {}
        try {
            ResolveInfo ri2 = pm.resolveActivity(new Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION), 0);
            if (ri2 != null && ri2.activityInfo != null) allPkg = ri2.activityInfo.packageName;
        } catch (Exception ignored) {}
        return MainActivity.shouldUseDirectAdbForSidecar(false, appPkg, allPkg);
    }

    private void toggleLocalEmbedded() {
        boolean currentlyOn = LocalVideo.isEmbeddedEnabled(a, a.prefs);
        if (currentlyOn) {
            a.prefs.edit().putBoolean(LocalVideo.PREF_EMBEDDED, false).apply();
            syncOtherLocalSwitchesInPlace();
            return;
        }
        if (LocalVideo.hasVideoPermission(a)) {
            a.prefs.edit().putBoolean(LocalVideo.PREF_EMBEDDED, true).apply();
            syncOtherLocalSwitchesInPlace();
            return;
        }
        String perm = Build.VERSION.SDK_INT >= 33
                ? Manifest.permission.READ_MEDIA_VIDEO
                : Manifest.permission.READ_EXTERNAL_STORAGE;
        a.requestPermissions(new String[] { perm }, REQ_LOCAL_VIDEO_PERM);
    }

    enum SidecarPrivacyKind {
        LEGACY_STORAGE,
        ADB,
        ALL_FILES_ACCESS
    }

    static SidecarPrivacyKind resolveSidecarPrivacyKind(int sdkInt, boolean fireTvAllFilesAccess) {
        if (sdkInt < 30) return SidecarPrivacyKind.LEGACY_STORAGE;
        return fireTvAllFilesAccess ? SidecarPrivacyKind.ADB : SidecarPrivacyKind.ALL_FILES_ACCESS;
    }

    private void toggleLocalSidecar() {
        boolean currentlyOn = LocalVideo.isSidecarEnabled(a, a.prefs);
        if (currentlyOn) {
            a.prefs.edit().putBoolean(LocalVideo.PREF_SIDECAR, false).apply();
            syncOtherLocalSwitchesInPlace();
            return;
        }
        a.sidecarAdbDeclinedThisAttempt = false;
        if (LocalVideo.hasManageStoragePermission(a)) {
            a.prefs.edit().putBoolean(LocalVideo.PREF_SIDECAR, true).apply();
            LocalVideo.invalidateScanCache();
            syncOtherLocalSwitchesInPlace();
            return;
        }
        boolean fireTvAllFiles = Build.VERSION.SDK_INT >= 30 && isFireTvAllFilesAccess();
        SidecarPrivacyKind kind = resolveSidecarPrivacyKind(Build.VERSION.SDK_INT, fireTvAllFiles);
        if (kind == SidecarPrivacyKind.ADB) {
            Lang.showDialog(a, new AlertDialog.Builder(a)
                    .setTitle(R.string.local_sub_sidecar_title)
                    .setMessage(LongText.get(a, "local_sub_sidecar_privacy_adb"))
                    .setPositiveButton(R.string.btn_confirm, (d, w) -> runSidecarAdbGrant())
                    .setNegativeButton(R.string.btn_cancel, (d, w) -> a.sidecarAdbDeclinedThisAttempt = true)
                    .setOnCancelListener(d -> a.sidecarAdbDeclinedThisAttempt = true));
            return;
        }
        String privacyMsgKey = kind == SidecarPrivacyKind.LEGACY_STORAGE
                ? "local_sub_sidecar_privacy_storage"
                : "local_sub_sidecar_privacy";
        Lang.showDialog(a, new AlertDialog.Builder(a)
                .setTitle(R.string.local_sub_sidecar_title)
                .setMessage(LongText.get(a, privacyMsgKey))
                .setPositiveButton(R.string.btn_confirm, (d, w) -> requestSidecarAccess())
                .setNegativeButton(R.string.btn_cancel, null));
    }

    private void requestSidecarAccess() {
        if (LocalVideo.hasManageStoragePermission(a)) {
            a.prefs.edit().putBoolean(LocalVideo.PREF_SIDECAR, true).apply();
            LocalVideo.invalidateScanCache();
            syncOtherLocalSwitchesInPlace();
            focusOtherRow("other_local_sidecar");
            return;
        }
        if (Build.VERSION.SDK_INT < 30) {
            a.requestPermissions(new String[] { Manifest.permission.READ_EXTERNAL_STORAGE }, REQ_LOCAL_SIDECAR_PERM);
            return;
        }
        if (isFireTvAllFilesAccess()) {
            showSidecarAdbFallbackDialog();
            return;
        }
        a.pendingManageStorageCheck = true;
        try {
            Intent i = new Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
                    Uri.parse("package:" + a.getPackageName()));
            a.startActivity(i);
            return;
        } catch (ActivityNotFoundException ignored) {}
        try {
            a.startActivity(new Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION));
            return;
        } catch (ActivityNotFoundException ignored) {}
        a.pendingManageStorageCheck = false;
        showSidecarAdbFallbackDialog();
    }

    void showSidecarFindAppDialog() {
        if (a.isFinishing() || a.isDestroyed()) return;
        Lang.showDialog(a, new AlertDialog.Builder(a)
                .setTitle(R.string.local_sub_sidecar_title)
                .setMessage(R.string.local_sub_find_app_msg)
                .setPositiveButton(R.string.local_sub_open_settings_again, (d, w) -> requestSidecarAccess())
                .setNegativeButton(R.string.btn_cancel, (d, w) -> {
                    a.sidecarAdbDeclinedThisAttempt = true;
                    focusOtherRow("other_local_sidecar");
                })
                .setOnCancelListener(d -> {
                    a.sidecarAdbDeclinedThisAttempt = true;
                    focusOtherRow("other_local_sidecar");
                }));
    }

    void showSidecarAdbFallbackDialog() {
        if (a.isFinishing() || a.isDestroyed()) return;
        Lang.showDialog(a, new AlertDialog.Builder(a)
                .setTitle(R.string.local_sub_sidecar_title)
                .setMessage(R.string.local_sub_adb_fallback)
                .setPositiveButton(R.string.btn_confirm, (d, w) -> runSidecarAdbGrant())
                .setNegativeButton(R.string.btn_cancel, (d, w) -> {
                    a.sidecarAdbDeclinedThisAttempt = true;
                    focusOtherRow("other_local_sidecar");
                })
                .setOnCancelListener(d -> {
                    a.sidecarAdbDeclinedThisAttempt = true;
                    focusOtherRow("other_local_sidecar");
                }));
    }

    private void runSidecarAdbGrant() {
        if (a.adbSetup == null) a.adbSetup = new AdbSetup(a);
        if (a.sidecarAdbDialog != null && a.sidecarAdbDialog.isShowing()) { try { a.sidecarAdbDialog.dismiss(); } catch (Exception ignored) {} }
        a.sidecarAdbDialog = Lang.showDialog(a, new AlertDialog.Builder(a)
                .setTitle(R.string.local_sub_sidecar_title)
                .setMessage(a.getString(R.string.adb_status_connecting))
                .setCancelable(false));
        a.adbSetup.grantManageStorage(new AdbSetup.Listener() {
            @Override public void onProgress(String message) {
                if (a.isFinishing() || a.isDestroyed()) return;
                if (a.sidecarAdbDialog != null && a.sidecarAdbDialog.isShowing() && message != null && !message.isEmpty()) {
                    a.sidecarAdbDialog.setMessage(message);
                }
            }

            @Override public void onDone(boolean ok, String message, boolean promptStuck) {
                if (a.sidecarAdbDialog != null) {
                    try { a.sidecarAdbDialog.dismiss(); } catch (Exception ignored) {}
                    a.sidecarAdbDialog = null;
                }
                boolean granted = LocalVideo.hasManageStoragePermission(a);
                a.prefs.edit().putBoolean(LocalVideo.PREF_SIDECAR, granted).apply();
                if (granted) LocalVideo.invalidateScanCache();
                if (a.isFinishing() || a.isDestroyed()) return;
                syncOtherLocalSwitchesInPlace();
                focusOtherRow("other_local_sidecar");
                if (granted) {
                    String doneMsg = (message != null && !message.isEmpty()) ? message : a.getString(R.string.adb_status_done);
                    android.widget.Toast.makeText(a, doneMsg, android.widget.Toast.LENGTH_LONG).show();
                } else {
                    String portClosedPermsMsg = a.getString(R.string.adb_status_port_closed);
                    boolean portClosedCanPair = portClosedPermsMsg.equals(message) && Build.VERSION.SDK_INT >= 30;
                    String failMsg = portClosedCanPair
                            ? a.getString(R.string.adb_status_port_closed_dialog)
                            : ((message != null && !message.isEmpty()) ? message : a.getString(R.string.adb_status_failed));
                    AlertDialog.Builder dlg = new AlertDialog.Builder(a)
                            .setTitle(R.string.local_sub_sidecar_title)
                            .setMessage(failMsg)
                            .setOnCancelListener(d -> focusOtherRow("other_local_sidecar"));
                    if (portClosedCanPair) {
                        dlg.setPositiveButton(R.string.adb_go_pair, (d, w) -> {
                            a.permissionsOrigin = PermissionsOrigin.MAIN;
                            a.showPermissions(PairCardLocation.UNDER_PAIR_ROW, "perm_pair", null, false);
                        });
                        dlg.setNegativeButton(R.string.adb_help_close, (d, w) -> focusOtherRow("other_local_sidecar"));
                    } else {
                        dlg.setPositiveButton(R.string.adb_help_close, (d, w) -> focusOtherRow("other_local_sidecar"));
                    }
                    Lang.showDialog(a, dlg);
                }
            }
        });
    }
    // --- End Step 2 ---

    /** Represents one row in the server custom-apps toggle picker (installed or uninstalled). */
    static final class ServerAppPickerItem {
        final String pkg;
        final String label;
        final boolean installed;
        final boolean initiallySelected;

        ServerAppPickerItem(String pkg, String label, boolean installed, boolean initiallySelected) {
            this.pkg = pkg;
            this.label = label;
            this.installed = installed;
            this.initiallySelected = initiallySelected;
        }
    }

    /**
     * Builds the fixed display order for the server custom-apps picker:
     * 1. Already-selected apps first (including uninstalled ones, falling back to pkg as label), sorted A-Z.
     * 2. Remaining selectable installed apps after, sorted A-Z.
     */
    static List<ServerAppPickerItem> buildServerAppPickerItems(
            List<String> selectedPackages,
            Map<String, String> installedCandidates) {
        java.util.LinkedHashSet<String> selectedSet = new java.util.LinkedHashSet<>();
        if (selectedPackages != null) {
            for (String p : selectedPackages) {
                if (p != null && !p.isEmpty()) selectedSet.add(p);
            }
        }
        List<ServerAppPickerItem> items = new ArrayList<>();
        java.util.HashSet<String> seen = new java.util.HashSet<>();

        for (String pkg : selectedSet) {
            boolean inst = installedCandidates != null && installedCandidates.containsKey(pkg);
            String label = inst ? installedCandidates.get(pkg) : pkg;
            if (label == null || label.isEmpty()) label = pkg;
            items.add(new ServerAppPickerItem(pkg, label, inst, true));
            seen.add(pkg);
        }

        if (installedCandidates != null) {
            for (Map.Entry<String, String> e : installedCandidates.entrySet()) {
                String pkg = e.getKey();
                if (pkg == null || pkg.isEmpty() || seen.contains(pkg)) continue;
                String label = (e.getValue() != null && !e.getValue().isEmpty()) ? e.getValue() : pkg;
                items.add(new ServerAppPickerItem(pkg, label, true, false));
                seen.add(pkg);
            }
        }

        Collections.sort(items, (a, b) -> {
            if (a.initiallySelected != b.initiallySelected) {
                return a.initiallySelected ? -1 : 1;
            }
            int cmp = a.label.compareToIgnoreCase(b.label);
            if (cmp != 0) return cmp;
            return a.pkg.compareToIgnoreCase(b.pkg);
        });
        return items;
    }

    /** Toggles a package in ServerAppsConfig for platformId and returns the new selected state. */
    static boolean toggleServerCustomApp(android.content.SharedPreferences prefs, String platformId, String pkg) {
        if (ServerAppsConfig.contains(prefs, platformId, pkg)) {
            ServerAppsConfig.removePackage(prefs, platformId, pkg);
            return false;
        }
        ServerAppsConfig.addPackage(prefs, platformId, pkg);
        return true;
    }

    /** Updates the "N enabled" / "0 enabled" subtitle on the server Other Apps entry row. */
    private void updateServerCustomAppsCount(String platformId, TextView countTv) {
        if (countTv == null) return;
        int count = ServerAppsConfig.packages(a.prefs, platformId).size();
        countTv.setText(count > 0
                ? a.getResources().getQuantityString(R.plurals.plat_other_summary, count, count)
                : a.getString(R.string.plat_other_none));
        countTv.setTextColor(count > 0 ? GlassUi.GREEN : GlassUi.MUTED);
    }

    /**
     * Single fixed-height clickable row ("Other apps" + "N enabled" + "›") for signed-in Emby/Jellyfin.
     * Shared by dual-column right pane and phone single-column detail page.
     */
    private LinearLayout buildServerCustomAppsRow(String platformId, boolean compact) {
        LinearLayout rowView = new LinearLayout(a);
        rowView.setOrientation(LinearLayout.HORIZONTAL);
        rowView.setGravity(Gravity.CENTER_VERTICAL);
        rowView.setFocusable(true);
        rowView.setClickable(true);
        rowView.setBackground(GlassUi.defaultCard(a));
        int padV = a.dp(compact ? 7 : 10);
        rowView.setPadding(a.dp(14), padV, a.dp(14), padV);
        rowView.setTag("server_apps_" + platformId);

        LinearLayout col = new LinearLayout(a);
        col.setOrientation(LinearLayout.VERTICAL);

        TextView titleTv = new TextView(a);
        titleTv.setText(a.getString(R.string.plat_server_apps_title));
        titleTv.setTextSize(15);
        titleTv.setTextColor(Color.WHITE);
        titleTv.setSingleLine(true);
        titleTv.setEllipsize(TextUtils.TruncateAt.END);
        col.addView(titleTv);

        TextView countTv = new TextView(a);
        countTv.setTextSize(12);
        countTv.setSingleLine(true);
        countTv.setEllipsize(TextUtils.TruncateAt.END);
        updateServerCustomAppsCount(platformId, countTv);
        col.addView(countTv);

        rowView.addView(col, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView chevron = new TextView(a);
        chevron.setText("›");
        chevron.setTextSize(17);
        chevron.setTextColor(GlassUi.MUTED);
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        clp.leftMargin = a.dp(10);
        rowView.addView(chevron, clp);

        rowView.setOnClickListener(v -> showServerAppsPicker(platformId, rowView, countTv));
        return rowView;
    }

    /** True for pre-installed system apps that are not user-updated apps. */
    static boolean isPreinstalledSystemApp(int applicationInfoFlags) {
        boolean isSystem = (applicationInfoFlags & android.content.pm.ApplicationInfo.FLAG_SYSTEM) != 0;
        boolean isUpdatedSystem = (applicationInfoFlags & android.content.pm.ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) != 0;
        return isSystem && !isUpdatedSystem;
    }

    /** Delegates to MainActivity's shared GlassUi modal wrapper (reused by pickers and help dialogs). */
    private FrameLayout createPickerWrapper() {
        return a.createGlassModalWrapper();
    }

    /** Delegates to MainActivity's shared scrollable modal body (reused by pickers and help dialogs). */
    private ScrollView createPickerListScroll() {
        return a.createGlassModalScroll();
    }

    /**
     * Opens the GlassUi multi-select toggle modal for signed-in Emby / Jellyfin third-party apps.
     * Selected apps (including uninstalled ones) stay at the top; order stays fixed while open.
     */
    private void showServerAppsPicker(String platformId, View anchorRow, TextView countView) {
        final PackageManager pm = a.getPackageManager();
        java.util.LinkedHashMap<String, String> installedCandidates = new java.util.LinkedHashMap<>();
        String selfPkg = a.getPackageName();
        List<String> selectedPkgs = ServerAppsConfig.packages(a.prefs, platformId);

        for (String cat : new String[] {Intent.CATEGORY_LEANBACK_LAUNCHER, Intent.CATEGORY_LAUNCHER}) {
            Intent intent = new Intent(Intent.ACTION_MAIN);
            intent.addCategory(cat);
            List<ResolveInfo> resolved = pm.queryIntentActivities(intent, 0);
            if (resolved == null) continue;
            for (ResolveInfo ri : resolved) {
                if (ri.activityInfo == null || ri.activityInfo.packageName == null) continue;
                String pkg = ri.activityInfo.packageName;
                if (pkg.equals(selfPkg) || installedCandidates.containsKey(pkg)) continue;
                if (ri.activityInfo.applicationInfo != null
                        && isPreinstalledSystemApp(ri.activityInfo.applicationInfo.flags)) {
                    continue;
                }
                // Exclude built-in clients for this platform (keep user-selected apps so they can be toggled off)
                boolean builtInOnPlatform = false;
                for (String pid : MediaClient.platformsForPackage(pkg)) {
                    if (platformId.equals(pid)) {
                        builtInOnPlatform = true;
                        break;
                    }
                }
                if (builtInOnPlatform) continue;
                CharSequence label = ri.loadLabel(pm);
                String name = (label != null && label.length() > 0) ? label.toString() : pkg;
                installedCandidates.put(pkg, name);
            }
        }

        // Resolve label for any already-selected package that is installed without a launcher activity
        for (String pkg : selectedPkgs) {
            if (installedCandidates.containsKey(pkg)) continue;
            try {
                android.content.pm.ApplicationInfo ai = pm.getApplicationInfo(pkg, 0);
                CharSequence cs = pm.getApplicationLabel(ai);
                String name = (cs != null && cs.length() > 0) ? cs.toString() : pkg;
                installedCandidates.put(pkg, name);
            } catch (Exception ignored) {
                // Uninstalled: intentionally absent from installedCandidates so item.installed == false
            }
        }

        final List<ServerAppPickerItem> items = buildServerAppPickerItems(selectedPkgs, installedCandidates);

        Map<String, Integer> nameCounts = new HashMap<>();
        for (ServerAppPickerItem item : items) {
            String key = item.label.trim().toLowerCase(Locale.ROOT);
            Integer c = nameCounts.get(key);
            nameCounts.put(key, c == null ? 1 : c + 1);
        }

        final Dialog dlg = new Dialog(a);
        dlg.requestWindowFeature(Window.FEATURE_NO_TITLE);
        dlg.setCancelable(true);
        dlg.setCanceledOnTouchOutside(true);

        final boolean[] closed = {false};

        FrameLayout wrapper = createPickerWrapper();

        LinearLayout card = new LinearLayout(a);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(GlassUi.rounded(a, GlassUi.CARD, GlassUi.CARD_BORDER, 20, 1));
        card.setPadding(a.dp(20), a.dp(18), a.dp(20), a.dp(16));

        TextView titleTv = new TextView(a);
        titleTv.setText(a.getString(R.string.plat_server_apps_title));
        titleTv.setTextSize(19);
        titleTv.setTypeface(Typeface.DEFAULT_BOLD);
        titleTv.setTextColor(Color.WHITE);
        card.addView(titleTv);

        PlatformConfig.Platform plat = PlatformConfig.byId(platformId);
        String platformName = plat != null ? plat.name : platformId;
        TextView descTv = new TextView(a);
        descTv.setText(a.getString(R.string.plat_server_apps_desc, platformName));
        descTv.setTextSize(13);
        descTv.setTextColor(0xFFE5E7EB);
        card.addView(descTv, a.row(4));

        final List<ImageView> iconViews = new ArrayList<>();
        final List<String> iconPkgs = new ArrayList<>();
        View firstRow = null;
        View lastRow = null;

        if (items.isEmpty()) {
            TextView emptyTv = new TextView(a);
            emptyTv.setText(a.getString(R.string.plat_other_picker_empty));
            emptyTv.setTextSize(14);
            emptyTv.setTextColor(GlassUi.MUTED);
            card.addView(emptyTv, a.row(12));
        } else {
            ScrollView listScroll = createPickerListScroll();

            LinearLayout listBox = new LinearLayout(a);
            listBox.setOrientation(LinearLayout.VERTICAL);
            listBox.setPadding(0, a.dp(4), 0, a.dp(4));

            for (int i = 0; i < items.size(); i++) {
                final ServerAppPickerItem item = items.get(i);
                Integer dupCount = nameCounts.get(item.label.trim().toLowerCase(Locale.ROOT));
                boolean showPkg = dupCount != null && dupCount > 1;

                LinearLayout rowView = new LinearLayout(a);
                rowView.setId(View.generateViewId());
                rowView.setOrientation(LinearLayout.HORIZONTAL);
                rowView.setGravity(Gravity.CENTER_VERTICAL);
                rowView.setFocusable(true);
                rowView.setClickable(true);
                rowView.setBackground(GlassUi.defaultCard(a));
                rowView.setPadding(a.dp(12), a.dp(9), a.dp(12), a.dp(9));

                if (item.installed) {
                    ImageView iv = new ImageView(a);
                    iv.setScaleType(ImageView.ScaleType.FIT_CENTER);
                    iv.setBackground(GlassUi.rounded(a, 0xFF2B2F3A, GlassUi.CARD_BORDER, 8, 1));
                    LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(a.dp(32), a.dp(32));
                    ilp.rightMargin = a.dp(12);
                    rowView.addView(iv, ilp);
                    iconViews.add(iv);
                    iconPkgs.add(item.pkg);
                } else {
                    View badge = GlassUi.badgeView(a, "uninstalled_" + item.pkg, 0xFF555E6E, "?", 32);
                    LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(a.dp(32), a.dp(32));
                    blp.rightMargin = a.dp(12);
                    rowView.addView(badge, blp);
                }

                LinearLayout col = new LinearLayout(a);
                col.setOrientation(LinearLayout.VERTICAL);
                TextView nameTv = new TextView(a);
                nameTv.setText(item.label);
                nameTv.setTextSize(15);
                nameTv.setTextColor(Color.WHITE);
                nameTv.setSingleLine(true);
                nameTv.setEllipsize(TextUtils.TruncateAt.END);
                col.addView(nameTv);
                if (showPkg && !item.label.equals(item.pkg)) {
                    TextView pkgTv = new TextView(a);
                    pkgTv.setText(item.pkg);
                    pkgTv.setTextSize(11.5f);
                    pkgTv.setTextColor(GlassUi.MUTED);
                    pkgTv.setSingleLine(true);
                    pkgTv.setEllipsize(TextUtils.TruncateAt.END);
                    col.addView(pkgTv);
                }
                rowView.addView(col, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

                final GlassUi.IosSwitch sw = new GlassUi.IosSwitch(a);
                sw.setState(item.initiallySelected, true);
                LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                slp.leftMargin = a.dp(10);
                rowView.addView(sw, slp);

                rowView.setOnClickListener(v -> {
                    boolean next = toggleServerCustomApp(a.prefs, platformId, item.pkg);
                    sw.setState(next, true);
                    updateServerCustomAppsCount(platformId, countView);
                });

                listBox.addView(rowView, a.row(i == 0 ? 0 : 6));
                if (firstRow == null) firstRow = rowView;
                lastRow = rowView;
            }

            listScroll.addView(listBox, new ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            LinearLayout.LayoutParams listLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f);
            listLp.topMargin = a.dp(10);
            card.addView(listScroll, listLp);
        }

        TextView closeBtn = new TextView(a);
        closeBtn.setId(View.generateViewId());
        closeBtn.setText(a.getString(R.string.adb_help_close));
        closeBtn.setTextSize(14);
        closeBtn.setTypeface(Typeface.DEFAULT_BOLD);
        closeBtn.setTextColor(Color.WHITE);
        closeBtn.setGravity(Gravity.CENTER);
        closeBtn.setFocusable(true);
        closeBtn.setClickable(true);
        closeBtn.setBackground(GlassUi.glassPillButton(a));
        closeBtn.setPadding(a.dp(16), a.dp(10), a.dp(16), a.dp(10));
        closeBtn.setOnClickListener(v -> dlg.dismiss());
        card.addView(closeBtn, a.row(12));

        if (firstRow != null) {
            firstRow.setNextFocusUpId(firstRow.getId());
        }
        if (lastRow != null) {
            lastRow.setNextFocusDownId(closeBtn.getId());
            closeBtn.setNextFocusUpId(lastRow.getId());
        }
        closeBtn.setNextFocusDownId(closeBtn.getId());

        int initW = MainActivity.centerPanelWidth(
                a.getResources().getDisplayMetrics().widthPixels, a.dp(540), a.dp(260), a.dp(32));
        wrapper.addView(card, new FrameLayout.LayoutParams(initW, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER));
        dlg.setContentView(wrapper);

        Window w = dlg.getWindow();
        if (w != null) {
            w.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            w.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
            WindowManager.LayoutParams wlp = w.getAttributes();
            wlp.width = WindowManager.LayoutParams.MATCH_PARENT;
            wlp.height = WindowManager.LayoutParams.WRAP_CONTENT;
            wlp.dimAmount = 0.72f;
            wlp.gravity = Gravity.CENTER;
            w.setAttributes(wlp);
        }

        dlg.setOnDismissListener(d -> {
            closed[0] = true;
            updateServerCustomAppsCount(platformId, countView);
            if (anchorRow != null) {
                anchorRow.post(anchorRow::requestFocus);
            }
        });

        dlg.show();
        final View initialFocus = firstRow != null ? firstRow : closeBtn;
        initialFocus.post(initialFocus::requestFocus);

        if (!iconPkgs.isEmpty()) {
            a.worker.execute(() -> {
                for (int i = 0; i < iconPkgs.size(); i++) {
                    if (closed[0]) return;
                    final String pkg = iconPkgs.get(i);
                    final ImageView iv = iconViews.get(i);
                    Drawable loaded = null;
                    try {
                        loaded = pm.getApplicationIcon(pkg);
                    } catch (Exception ignored) {}
                    if (loaded == null || closed[0]) continue;
                    final Drawable icon = loaded;
                    a.ui(() -> {
                        if (!closed[0] && dlg.isShowing()) {
                            iv.setBackground(null);
                            iv.setImageDrawable(icon);
                        }
                    });
                }
            });
        }
    }

    /**
     * Opens a GlassUi modal picker of installed launchable apps for Other Players (No Sign-in).
     */
    private void showInstalledAppPicker(String targetPlatformId) {
        final String triggerTag = "other_add";
        final PackageManager pm = a.getPackageManager();
        java.util.LinkedHashMap<String, String> found = new java.util.LinkedHashMap<>();
        String selfPkg = a.getPackageName();
        List<String> existingCustom = OtherPlayersConfig.customPackages(a.prefs);
        for (String cat : new String[] {Intent.CATEGORY_LEANBACK_LAUNCHER, Intent.CATEGORY_LAUNCHER}) {
            Intent intent = new Intent(Intent.ACTION_MAIN);
            intent.addCategory(cat);
            List<ResolveInfo> resolved = pm.queryIntentActivities(intent, 0);
            if (resolved == null) continue;
            for (ResolveInfo ri : resolved) {
                if (ri.activityInfo == null || ri.activityInfo.packageName == null) continue;
                String pkg = ri.activityInfo.packageName;
                if (pkg.equals(selfPkg) || found.containsKey(pkg)) continue;
                // Skip built-in server clients (handled by Server Platforms) and presets/custom already listed
                if (MediaClient.platformsForPackage(pkg).length > 0) continue;
                if (OtherPlayersConfig.isPresetPackage(pkg) || existingCustom.contains(pkg)) continue;
                CharSequence label = ri.loadLabel(pm);
                String name = (label != null && label.length() > 0) ? label.toString() : pkg;
                found.put(pkg, name);
            }
        }

        final String dialogTitle = a.getString(R.string.plat_other_picker_title);

        final List<java.util.Map.Entry<String, String>> entries = new ArrayList<>(found.entrySet());
        Collections.sort(entries, (e1, e2) -> e1.getValue().compareToIgnoreCase(e2.getValue()));

        // Only show package name under an app when 2+ apps share the same display name
        Map<String, Integer> nameCounts = new HashMap<>();
        for (java.util.Map.Entry<String, String> e : entries) {
            String key = e.getValue().trim().toLowerCase(Locale.ROOT);
            Integer c = nameCounts.get(key);
            nameCounts.put(key, c == null ? 1 : c + 1);
        }

        final Dialog dlg = new Dialog(a);
        dlg.requestWindowFeature(Window.FEATURE_NO_TITLE);
        dlg.setCancelable(true);
        dlg.setCanceledOnTouchOutside(true);

        final boolean[] picked = {false};
        final boolean[] cancelled = {false};

        FrameLayout wrapper = createPickerWrapper();

        LinearLayout card = new LinearLayout(a);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(GlassUi.rounded(a, GlassUi.CARD, GlassUi.CARD_BORDER, 20, 1));
        card.setPadding(a.dp(20), a.dp(18), a.dp(20), a.dp(16));

        TextView titleTv = new TextView(a);
        titleTv.setText(dialogTitle);
        titleTv.setTextSize(19);
        titleTv.setTypeface(Typeface.DEFAULT_BOLD);
        titleTv.setTextColor(Color.WHITE);
        card.addView(titleTv);

        final List<ImageView> iconViews = new ArrayList<>();
        final List<String> iconPkgs = new ArrayList<>();
        View firstRow = null;
        View lastRow = null;

        if (entries.isEmpty()) {
            TextView emptyTv = new TextView(a);
            emptyTv.setText(a.getString(R.string.plat_other_picker_empty));
            emptyTv.setTextSize(14);
            emptyTv.setTextColor(GlassUi.MUTED);
            card.addView(emptyTv, a.row(12));
        } else {
            ScrollView listScroll = createPickerListScroll();

            LinearLayout listBox = new LinearLayout(a);
            listBox.setOrientation(LinearLayout.VERTICAL);
            listBox.setPadding(0, a.dp(4), 0, a.dp(4));

            for (int i = 0; i < entries.size(); i++) {
                final String pkg = entries.get(i).getKey();
                final String name = entries.get(i).getValue();
                Integer dupCount = nameCounts.get(name.trim().toLowerCase(Locale.ROOT));
                boolean showPkg = dupCount != null && dupCount > 1;

                LinearLayout rowView = new LinearLayout(a);
                rowView.setId(View.generateViewId());
                rowView.setOrientation(LinearLayout.HORIZONTAL);
                rowView.setGravity(Gravity.CENTER_VERTICAL);
                rowView.setFocusable(true);
                rowView.setClickable(true);
                rowView.setBackground(GlassUi.defaultCard(a));
                rowView.setPadding(a.dp(12), a.dp(9), a.dp(12), a.dp(9));

                ImageView iv = new ImageView(a);
                iv.setScaleType(ImageView.ScaleType.FIT_CENTER);
                iv.setBackground(GlassUi.rounded(a, 0xFF2B2F3A, GlassUi.CARD_BORDER, 8, 1));
                LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(a.dp(32), a.dp(32));
                ilp.rightMargin = a.dp(12);
                rowView.addView(iv, ilp);
                iconViews.add(iv);
                iconPkgs.add(pkg);

                LinearLayout col = new LinearLayout(a);
                col.setOrientation(LinearLayout.VERTICAL);
                TextView nameTv = new TextView(a);
                nameTv.setText(name);
                nameTv.setTextSize(15);
                nameTv.setTextColor(Color.WHITE);
                nameTv.setSingleLine(true);
                nameTv.setEllipsize(TextUtils.TruncateAt.END);
                col.addView(nameTv);
                if (showPkg) {
                    TextView pkgTv = new TextView(a);
                    pkgTv.setText(pkg);
                    pkgTv.setTextSize(11.5f);
                    pkgTv.setTextColor(GlassUi.MUTED);
                    pkgTv.setSingleLine(true);
                    pkgTv.setEllipsize(TextUtils.TruncateAt.END);
                    col.addView(pkgTv);
                }
                rowView.addView(col, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

                rowView.setOnClickListener(v -> {
                    picked[0] = true;
                    cancelled[0] = true;
                    dlg.dismiss();
                    OtherPlayersConfig.addCustomPackage(a.prefs, pkg);
                    showPlatforms("other", false, "other_custom_" + pkg);
                });

                listBox.addView(rowView, a.row(i == 0 ? 0 : 6));
                if (firstRow == null) firstRow = rowView;
                lastRow = rowView;
            }

            listScroll.addView(listBox, new ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            LinearLayout.LayoutParams listLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f);
            listLp.topMargin = a.dp(10);
            card.addView(listScroll, listLp);
        }

        TextView cancelBtn = new TextView(a);
        cancelBtn.setId(View.generateViewId());
        cancelBtn.setText(a.getString(entries.isEmpty() ? R.string.adb_help_close : R.string.btn_cancel));
        cancelBtn.setTextSize(14);
        cancelBtn.setTypeface(Typeface.DEFAULT_BOLD);
        cancelBtn.setTextColor(Color.WHITE);
        cancelBtn.setGravity(Gravity.CENTER);
        cancelBtn.setFocusable(true);
        cancelBtn.setClickable(true);
        cancelBtn.setBackground(GlassUi.glassPillButton(a));
        cancelBtn.setPadding(a.dp(16), a.dp(10), a.dp(16), a.dp(10));
        cancelBtn.setOnClickListener(v -> dlg.dismiss());
        card.addView(cancelBtn, a.row(12));

        if (firstRow != null) {
            firstRow.setNextFocusUpId(firstRow.getId());
        }
        if (lastRow != null) {
            lastRow.setNextFocusDownId(cancelBtn.getId());
            cancelBtn.setNextFocusUpId(lastRow.getId());
        }
        cancelBtn.setNextFocusDownId(cancelBtn.getId());

        int initW = MainActivity.centerPanelWidth(
                a.getResources().getDisplayMetrics().widthPixels, a.dp(540), a.dp(260), a.dp(32));
        wrapper.addView(card, new FrameLayout.LayoutParams(initW, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER));
        dlg.setContentView(wrapper);

        Window w = dlg.getWindow();
        if (w != null) {
            w.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            w.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
            WindowManager.LayoutParams wlp = w.getAttributes();
            wlp.width = WindowManager.LayoutParams.MATCH_PARENT;
            wlp.height = WindowManager.LayoutParams.WRAP_CONTENT;
            wlp.dimAmount = 0.72f;
            wlp.gravity = Gravity.CENTER;
            w.setAttributes(wlp);
        }

        dlg.setOnDismissListener(d -> {
            cancelled[0] = true;
            if (!picked[0] && a.page != null) {
                View backTarget = a.page.findViewWithTag(triggerTag);
                if (backTarget != null) backTarget.post(backTarget::requestFocus);
            }
        });

        dlg.show();
        final View initialFocus = firstRow != null ? firstRow : cancelBtn;
        initialFocus.post(initialFocus::requestFocus);

        if (!iconPkgs.isEmpty()) {
            a.worker.execute(() -> {
                for (int i = 0; i < iconPkgs.size(); i++) {
                    if (cancelled[0]) return;
                    final String pkg = iconPkgs.get(i);
                    final ImageView iv = iconViews.get(i);
                    Drawable loaded = null;
                    try {
                        loaded = pm.getApplicationIcon(pkg);
                    } catch (Exception ignored) {}
                    if (loaded == null || cancelled[0]) continue;
                    final Drawable icon = loaded;
                    a.ui(() -> {
                        if (!cancelled[0] && dlg.isShowing()) {
                            iv.setBackground(null);
                            iv.setImageDrawable(icon);
                        }
                    });
                }
            });
        }
    }

    void authenticatePlatform(PlatformConfig.Platform p, String host, String user, String secret) {
        String dev = a.prefs.getString("device", "suboverlay-tv");
        if ("emby".equals(p.id)) {
            a.run(a.getString(R.string.status_signing_in_to, "Emby"), () -> {
                Emby cand = new Emby(dev);
                cand.find(host);
                cand.signIn(user, secret);
                return cand;
            }, cand -> {
                a.emby.base = cand.base;
                a.emby.token = cand.token;
                a.emby.userId = cand.userId;
                PlatformConfig.saveEmbyConnection(a.prefs, a.emby.base, a.emby.userId, user, a.emby.token);
                showPlatforms("emby", false, "plat_emby");
            });
        } else if ("jellyfin".equals(p.id)) {
            a.run(a.getString(R.string.status_connecting_to, "Jellyfin"), () -> {
                Jellyfin jf = new Jellyfin(dev);
                jf.find(host);
                jf.signIn(user, secret);
                return jf;
            }, jf -> {
                PlatformConfig.saveConnection(a.prefs, "jellyfin", jf.base, user, jf.token);
                a.prefs.edit().putString("platform_uid_jellyfin", jf.userId).apply();
                showPlatforms("jellyfin", false, "plat_jellyfin");
            });
        } else if ("silo".equals(p.id)) {
            a.run(a.getString(R.string.status_connecting_to, "Silo"), () -> {
                Silo silo = new Silo(dev);
                silo.find(host);
                silo.signIn(user, secret);
                return silo;
            }, silo -> {
                PlatformConfig.saveConnection(a.prefs, "silo", silo.base, user, silo.token);
                a.prefs.edit().putString("platform_uid_silo", silo.userId).apply();
                showPlatforms("silo", false, "plat_silo");
            });
        } else if ("plex".equals(p.id)) {
            a.run(a.getString(R.string.status_connecting_to, "Plex"), () -> {
                Plex px = new Plex(dev);
                px.verify(host, secret);
                return px;
            }, px -> {
                PlatformConfig.saveConnection(a.prefs, "plex", px.base, "Plex", px.token);
                showPlatforms("plex", false, "plat_plex");
            });
        } else if ("kodi".equals(p.id)) {
            a.run(a.getString(R.string.status_connecting_to, "Kodi"), () -> {
                Kodi kd = new Kodi();
                kd.verify(host, user, secret);
                return kd;
            }, kd -> {
                String tok = secret.trim().isEmpty() ? "configured" : secret.trim();
                PlatformConfig.saveConnection(a.prefs, "kodi", kd.base, user, tok);
                showPlatforms("kodi", false, "plat_kodi");
            });
        } else if ("stremio".equals(p.id)) {
            a.run(a.getString(R.string.status_signing_in_to, "Stremio"), () -> {
                Stremio st = new Stremio();
                st.login(user, secret);
                return st;
            }, st -> {
                PlatformConfig.saveConnection(a.prefs, "stremio", "Stremio", user, st.authKey);
                showPlatforms("stremio", false, "plat_stremio");
            });
        }
    }

    private void showEmbyTvSignIn(String message) {
        a.start("Emby — " + a.getString(a.loginOnDeviceRes()), () -> showPlatforms("emby", false, "plat_tv"));
        EditText server = a.field(a.getString(R.string.plat_server) + " (" + PlatformConfig.byId("emby").defaultHostHint + ")",
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
        String old = a.typed != null ? a.typed : a.prefs.getString("base", "").replaceAll("/emby$", "");
        server.setText(old);
        EditText user = a.field(a.getString(R.string.plat_user), InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        EditText password = a.field(a.getString(R.string.plat_pass), InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        password.setImeOptions(EditorInfo.IME_ACTION_DONE | EditorInfo.IME_FLAG_NO_EXTRACT_UI);

        Button next = a.primaryBtn(a.getString(R.string.plat_connect), null);
        String dev = a.prefs.getString("device", "suboverlay-tv");
        next.setOnClickListener(v -> {
            Emby cand = new Emby(dev);
            a.run(a.getString(R.string.status_searching_server), () -> cand.find(server.getText().toString()), name -> {
                boolean plain = cand.base.startsWith("http:");
                a.setStatus(name + (plain ? " (HTTP)" : " (HTTPS)"), plain ? 0xFFFFC46B : GlassUi.GREEN);
                server.setEnabled(false);
                a.typed = server.getText().toString();
                next.setOnClickListener(w -> {
                    String u = user.getText().toString().trim();
                    String pw = password.getText().toString();
                    a.run(a.getString(R.string.status_signing_in), () -> { cand.signIn(u, pw); return null; }, x -> {
                        a.emby.base = cand.base;
                        a.emby.token = cand.token;
                        a.emby.userId = cand.userId;
                        PlatformConfig.saveEmbyConnection(a.prefs, a.emby.base, a.emby.userId, u, a.emby.token);
                        showPlatforms("emby", false, "plat_emby");
                    });
                });
            });
        });
        a.page.addView(next, a.row(10));
        a.status = a.createStatusText(a.page, message == null ? "" : message, 16, GlassUi.RED_TEXT, 6);
        a.page.addView(GlassUi.settingRow(a, a.getString(R.string.btn_back), null, v -> showPlatforms("emby", false, "plat_tv")), a.row(8));
        (old.isEmpty() ? server : user).requestFocus();
    }

    private void showGenericPlatformTvSignIn(PlatformConfig.Platform p) {
        a.start(p.name + " — " + a.getString(a.loginOnDeviceRes()), () -> showPlatforms(p.id, false, "plat_tv"));
        boolean isStremio = "stremio".equals(p.id);
        boolean isPlex = "plex".equals(p.id);
        EditText server = isStremio ? null : a.field(a.getString(R.string.plat_server) + " (" + p.defaultHostHint + ")",
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
        if (server != null) server.setText(PlatformConfig.host(a.prefs, p.id));
        if ("silo".equals(p.id)) {
            TextView siloAddrHint = new TextView(a);
            siloAddrHint.setText(a.getString(R.string.plat_silo_addr_hint));
            siloAddrHint.setTextSize(13);
            siloAddrHint.setTextColor(GlassUi.MUTED);
            a.page.addView(siloAddrHint, a.row(4));
        }

        EditText user = isPlex ? null : a.field(isStremio ? a.getString(R.string.plat_email) : a.getString(R.string.plat_user),
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        if (user != null) user.setText(PlatformConfig.accountLabel(a.prefs, p.id));
        if ("silo".equals(p.id)) {
            TextView siloProfileHint = new TextView(a);
            siloProfileHint.setText(a.getString(R.string.plat_silo_profile_hint));
            siloProfileHint.setTextSize(13);
            siloProfileHint.setTextColor(GlassUi.MUTED);
            a.page.addView(siloProfileHint, a.row(4));
        }

        EditText secret = a.field(isPlex ? "X-Plex-Token" : a.getString(R.string.plat_pass),
                isPlex ? (InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS)
                        : (InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD));
        secret.setImeOptions(EditorInfo.IME_ACTION_DONE | EditorInfo.IME_FLAG_NO_EXTRACT_UI);

        Button connect = a.primaryBtn(a.getString(R.string.plat_connect), v -> {
            String h = server == null ? "" : server.getText().toString().trim();
            String u = user == null ? "" : user.getText().toString().trim();
            String s = secret.getText().toString();
            authenticatePlatform(p, h, u, s);
        });
        a.page.addView(connect, a.row(10));
        a.status = a.createStatusText(a.page, "", 16, GlassUi.RED_TEXT, 6);
        a.page.addView(GlassUi.settingRow(a, a.getString(R.string.btn_back), null, v -> showPlatforms(p.id, false, "plat_tv")), a.row(8));
        if ("kodi".equals(p.id) && PlatformConfig.host(a.prefs, p.id).isEmpty()) {
            connect.requestFocus();
        } else {
            (server != null ? server : user).requestFocus();
        }
    }

}