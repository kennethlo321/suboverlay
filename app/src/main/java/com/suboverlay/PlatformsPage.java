package com.suboverlay;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.content.res.Configuration;
import android.graphics.Color;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Build;
import android.provider.Settings;
import android.text.InputType;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import static com.suboverlay.MainActivity.*;

/** Media platforms & Other Players configuration page extracted from MainActivity. */
final class PlatformsPage {
    private final MainActivity a;

    PlatformsPage(MainActivity activity) {
        this.a = activity;
    }

    private static final class MaxHeightScrollView extends ScrollView {
        private int maxHeightPx;

        MaxHeightScrollView(Context c) { super(c); }

        void setMaxHeight(int px) {
            if (px > 0 && px != maxHeightPx) {
                maxHeightPx = px;
                requestLayout();
            }
        }

        @Override protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
            if (maxHeightPx > 0) {
                heightMeasureSpec = MeasureSpec.makeMeasureSpec(maxHeightPx, MeasureSpec.AT_MOST);
            }
            super.onMeasure(widthMeasureSpec, heightMeasureSpec);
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
        a.start(a.getString(R.string.menu_platforms), goBack);
        a.pageRebuilder = () -> showPlatforms(selectedId, inlineQr, focusTag);
        PlatformConfig.Platform selected = isOther ? null : PlatformConfig.byId(selectedId);

        LinearLayout split = new LinearLayout(a);
        split.setOrientation(LinearLayout.HORIZONTAL);

        // Right pane inside a bounded ScrollView so its bottom aligns with the left column on TV
        MaxHeightScrollView rightScroll = new MaxHeightScrollView(a);
        rightScroll.setVerticalScrollBarEnabled(false);
        rightScroll.setOverScrollMode(View.OVER_SCROLL_NEVER);
        rightScroll.setSmoothScrollingEnabled(true);
        if (isTv) rightScroll.setFillViewport(true);
        rightScroll.setBackground(GlassUi.rounded(a, GlassUi.CARD, GlassUi.CARD_BORDER, 16, 1));

        LinearLayout right = new LinearLayout(a);
        right.setOrientation(LinearLayout.VERTICAL);
        right.setPadding(a.dp(20), a.dp(isTv ? 14 : 18), a.dp(20), a.dp(isTv ? 14 : 18));
        rightScroll.addView(right, new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        // Full-width red disclaimer placed below both columns; switches content when Other Players is selected
        TextView platWarn = new TextView(a);
        String initialWarnText = isOther ? a.getString(R.string.plat_other_desc) : a.getString(R.string.plat_disclaimer, a.deviceLoc());
        platWarn.setText(initialWarnText);
        platWarn.setTextColor(GlassUi.RED_TEXT);
        platWarn.setLineSpacing(a.dp(isTv ? 2 : 3), 1f);
        platWarn.setPadding(a.dp(6), a.dp(isTv ? TV_WARN_TOP_PAD_DP : 12), a.dp(6), 0);
        if (isTv) {
            a.applyTvWarnAutoSize(platWarn);
        } else {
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
        final Map<String, TextView> leftTitles = new HashMap<>();
        final Map<String, LinearLayout> leftCards = new HashMap<>();
        final List<String> leftOrder = new ArrayList<>();
        Runnable syncBackUpFocus = () -> {
            if (!isTv) return;
            String tid = resolveTvBackUpTargetId(currentId[0], leftOrder);
            LinearLayout t = tid != null ? leftCards.get(tid) : null;
            if (t != null && t.getId() != View.NO_ID) backBtn.setNextFocusUpId(t.getId());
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
            card.setBackground(signedIn ? GlassUi.greenCard(a) : GlassUi.defaultCard(a));
            card.setPadding(a.dp(14), a.dp(cardPadV), a.dp(14), a.dp(cardPadV));
            card.setTag("plat_" + p.id);
            leftCards.put(p.id, card);
            leftOrder.add(p.id);

            card.addView(GlassUi.badgeView(a, p.id, p.brandColor, p.name.substring(0, 1), badgeDp));

            LinearLayout txt = new LinearLayout(a);
            txt.setOrientation(LinearLayout.VERTICAL);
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
            sub.setTextColor(signedIn ? GlassUi.GREEN : GlassUi.MUTED);
            sub.setSingleLine(true);
            sub.setEllipsize(TextUtils.TruncateAt.END);
            txt.addView(sub);

            Runnable selectPlat = () -> {
                if (p.id.equals(currentId[0])) return;
                TextView prev = leftTitles.get(currentId[0]);
                if (prev != null) prev.setTypeface(Typeface.DEFAULT);
                currentId[0] = p.id;
                name.setTypeface(Typeface.DEFAULT_BOLD);
                syncBackUpFocus.run();
                a.pinPolling = false;
                a.closeKeyPage();
                a.back = a::showMain;
                platWarn.setText(a.getString(R.string.plat_disclaimer, a.deviceLoc()));
                rightScroll.scrollTo(0, 0);
                populatePlatformRightPane(right, p.id, false);
            };
            card.setOnFocusChangeListener((v, hasFocus) -> {
                if (hasFocus) selectPlat.run();
            });
            card.setOnClickListener(v -> {
                if (!p.id.equals(currentId[0])) {
                    selectPlat.run();
                } else {
                    focusFirstChild(right);
                }
            });

            card.addView(txt, tlp);
            line.addView(card, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

            if (signedIn) {
                Button out = new Button(a);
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
            }

            left.addView(line, a.row((isTv && leftIdx == 0) ? 0 : cardGap));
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
        otherCard.setBackground(otherCount > 0 ? GlassUi.greenCard(a) : GlassUi.defaultCard(a));
        otherCard.setPadding(a.dp(14), a.dp(cardPadV), a.dp(14), a.dp(cardPadV));
        otherCard.setTag("plat_other");
        if (isTv) otherCard.setNextFocusDownId(backId);
        leftCards.put("other", otherCard);
        leftOrder.add("other");
        otherCard.addView(GlassUi.badgeView(a, "other", 0xFF00B4D8, "▶", badgeDp));

        LinearLayout oTxt = new LinearLayout(a);
        oTxt.setOrientation(LinearLayout.VERTICAL);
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
        oSub.setTextColor(otherCount > 0 ? GlassUi.GREEN : GlassUi.MUTED);
        oSub.setSingleLine(true);
        oSub.setEllipsize(TextUtils.TruncateAt.END);
        oTxt.addView(oSub);
        otherCard.addView(oTxt, otlp);
        a.otherPlayersCardRef = otherCard;
        a.otherPlayersCountView = oSub;

        Runnable selectOther = () -> {
            if ("other".equals(currentId[0])) return;
            TextView prev = leftTitles.get(currentId[0]);
            if (prev != null) prev.setTypeface(Typeface.DEFAULT);
            currentId[0] = "other";
            oName.setTypeface(Typeface.DEFAULT_BOLD);
            syncBackUpFocus.run();
            a.pinPolling = false;
            a.closeKeyPage();
            a.back = a::showMain;
            platWarn.setText(a.getString(R.string.plat_other_desc));
            rightScroll.scrollTo(0, 0);
            populatePlatformRightPane(right, "other", false);
        };
        otherCard.setOnFocusChangeListener((v, hasFocus) -> {
            if (hasFocus) selectOther.run();
        });
        otherCard.setOnClickListener(v -> {
            if (!"other".equals(currentId[0])) {
                selectOther.run();
            } else {
                focusFirstChild(right);
            }
        });

        left.addView(otherCard, a.row(cardGap));
        if (isOther) defaultFocus = otherCard;

        View inlineFocus = populatePlatformRightPane(right, currentId[0], inlineQr);

        if (isTv) {
            LinearLayout.LayoutParams leftLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 0.50f);
            leftLp.rightMargin = a.dp(16);
            split.addView(left, leftLp);
            split.addView(rightScroll, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 0.50f));
            left.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> {
                int h = b - t;
                if (h > 0) {
                    rightScroll.setMaxHeight(h);
                    ViewGroup.LayoutParams rlp = rightScroll.getLayoutParams();
                    if (rlp != null && rlp.height != h) {
                        rlp.height = h;
                        rightScroll.setLayoutParams(rlp);
                    }
                }
            });
            a.page.addView(split, a.row(8));
        } else {
            rightScroll.removeAllViews();
            right.setBackground(GlassUi.rounded(a, GlassUi.CARD, GlassUi.CARD_BORDER, 16, 1));
            LinearLayout.LayoutParams leftLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 0.50f);
            leftLp.rightMargin = a.dp(16);
            split.addView(left, leftLp);
            split.addView(right, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 0.50f));
            a.page.addView(split, a.row(8));
        }
        if (isTv) {
            syncBackUpFocus.run();
            backBtn.setOnKeyListener((v, keyCode, event) -> {
                if (keyCode == android.view.KeyEvent.KEYCODE_DPAD_UP
                        && event.getAction() == android.view.KeyEvent.ACTION_DOWN) {
                    String tid = resolveTvBackUpTargetId(currentId[0], leftOrder);
                    LinearLayout t = tid != null ? leftCards.get(tid) : null;
                    if (t != null && t.isAttachedToWindow()) {
                        if (a.scroll != null) a.scroll.scrollTo(0, 0);
                        t.requestFocus();
                        return true;
                    }
                }
                return false;
            });
        }
        int platWarnH = isTv
                ? a.dp(Math.round(tvPlatformWarnAvailableHeightDp(a.getResources().getConfiguration().screenHeightDp) + TV_WARN_TOP_PAD_DP))
                : ViewGroup.LayoutParams.WRAP_CONTENT;
        a.page.addView(platWarn, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, platWarnH));
        a.page.addView(backBtn, a.row(12));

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
        a.start("platforms_list", a.getString(R.string.menu_platforms), a::showMain);
        a.pageRebuilder = () -> showPlatforms(null, false, focusTag);

        for (PlatformConfig.Platform p : PlatformConfig.orderedPlatforms(a.prefs)) {
            boolean signedIn = PlatformConfig.isSignedIn(a.prefs, p.id);
            LinearLayout card = new LinearLayout(a);
            card.setOrientation(LinearLayout.HORIZONTAL);
            card.setGravity(Gravity.CENTER_VERTICAL);
            card.setFocusable(true);
            card.setClickable(true);
            card.setBackground(signedIn ? GlassUi.greenCard(a) : GlassUi.defaultCard(a));
            card.setPadding(a.dp(14), a.dp(12), a.dp(14), a.dp(12));
            card.setTag("plat_" + p.id);
            card.setOnClickListener(v -> {
                a.savedPageScrollY.put("platforms_list", a.scroll != null ? a.scroll.getScrollY() : 0);
                showPlatformDetailPhone(p.id, null);
            });

            card.addView(GlassUi.badgeView(a, p.id, p.brandColor, p.name.substring(0, 1), 34));

            LinearLayout txt = new LinearLayout(a);
            txt.setOrientation(LinearLayout.VERTICAL);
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
            sub.setTextColor(signedIn ? GlassUi.GREEN : GlassUi.MUTED);
            sub.setSingleLine(true);
            sub.setEllipsize(TextUtils.TruncateAt.END);
            txt.addView(sub);
            card.addView(txt, tlp);

            TextView chev = new TextView(a);
            chev.setText("›");
            chev.setTextSize(20);
            chev.setTextColor(GlassUi.MUTED);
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
        otherCard.setBackground(otherCount > 0 ? GlassUi.greenCard(a) : GlassUi.defaultCard(a));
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
            platWarn.setText(a.getString(R.string.plat_other_desc));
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
        platWarn.setText(a.getString(R.string.plat_disclaimer, a.deviceLoc()));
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
        String host = PlatformConfig.host(a.prefs, selected.id);
        TextView stateLine = new TextView(a);
        stateLine.setText(selSigned
                ? (a.getString(R.string.plat_signed_in) + (host.isEmpty() ? "" : " · " + host))
                : a.getString(R.string.plat_not_signed_in));
        stateLine.setTextSize(14);
        stateLine.setTextColor(selSigned ? GlassUi.GREEN : GlassUi.MUTED);
        right.addView(stateLine, a.row(8));

        if (!inlineQr && selected.supportedApps != null && selected.supportedApps.length > 0) {
            right.addView(buildSupportedAppsBox(selected.supportedApps), a.row(10));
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
                return null;
            }
            right.setDescendantFocusability(ViewGroup.FOCUS_BLOCK_DESCENDANTS);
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
            qrRow.setTag("plat_qr");
            right.addView(qrRow, a.row(12));

            LinearLayout tvRow = GlassUi.settingRow(a, a.getString(a.loginOnDeviceRes()), null, v -> {
                if ("emby".equals(selected.id)) showEmbyTvSignIn(null);
                else showGenericPlatformTvSignIn(selected);
            });
            tvRow.setTag("plat_tv");
            right.addView(tvRow, a.row(8));
            return null;
        }
    }

    private void confirmSignOut(PlatformConfig.Platform p) {
        new AlertDialog.Builder(a)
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
                .setNegativeButton(R.string.btn_cancel, null)
                .show();
    }

    /**
     * Formats supported app names as plain text separated by "\u00A0· ", keeping the middle dot
     * attached to the end of the preceding name (never starting a new line) and using non-breaking
     * spaces/hyphens inside app names so line wrapping never splits an app name.
     */

    /** Subtle dark info box listing official + verified third-party clients for a server platform. */
    private LinearLayout buildSupportedAppsBox(String[] apps) {
        LinearLayout box = new LinearLayout(a);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setBackground(GlassUi.rounded(a, 0xFF16181D, GlassUi.CARD_BORDER, 12, 1));
        box.setPadding(a.dp(12), a.dp(10), a.dp(12), a.dp(10));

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
        appsView.setLineSpacing(a.dp(4), 1f);
        box.addView(appsView, a.row(7));

        TextView note = new TextView(a);
        note.setText(a.getString(R.string.plat_supported_note));
        note.setTextSize(11.5f);
        note.setTextColor(GlassUi.MUTED);
        box.addView(note, a.row(8));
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
        addBtn.setOnClickListener(v -> showInstalledAppPicker());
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
        a.otherPlayersCardRef.setBackground(otherCount > 0 ? GlassUi.greenCard(a) : GlassUi.defaultCard(a));
        a.otherPlayersCountView.setText(formatOtherCardSubtitle(
                a.getString(R.string.plat_other_subtitle),
                otherCount > 0
                        ? a.getResources().getQuantityString(R.plurals.plat_other_summary, otherCount, otherCount)
                        : a.getString(R.string.plat_other_none)));
        a.otherPlayersCountView.setTextColor(otherCount > 0 ? GlassUi.GREEN : GlassUi.MUTED);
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
        TextView tv = new TextView(a);
        tv.setText(title);
        tv.setTextSize(15);
        tv.setTextColor(Color.WHITE);
        col.addView(tv);
        if (subtitle != null && !subtitle.isEmpty()) {
            TextView sub = new TextView(a);
            sub.setText(subtitle);
            sub.setTextSize(11.5f);
            sub.setTextColor(GlassUi.MUTED);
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
            new AlertDialog.Builder(a)
                    .setTitle(R.string.local_sub_sidecar_title)
                    .setMessage(R.string.local_sub_sidecar_privacy_adb)
                    .setPositiveButton(R.string.btn_confirm, (d, w) -> runSidecarAdbGrant())
                    .setNegativeButton(R.string.btn_cancel, (d, w) -> a.sidecarAdbDeclinedThisAttempt = true)
                    .setOnCancelListener(d -> a.sidecarAdbDeclinedThisAttempt = true)
                    .show();
            return;
        }
        int privacyMsgRes = kind == SidecarPrivacyKind.LEGACY_STORAGE
                ? R.string.local_sub_sidecar_privacy_storage
                : R.string.local_sub_sidecar_privacy;
        new AlertDialog.Builder(a)
                .setTitle(R.string.local_sub_sidecar_title)
                .setMessage(privacyMsgRes)
                .setPositiveButton(R.string.btn_confirm, (d, w) -> requestSidecarAccess())
                .setNegativeButton(R.string.btn_cancel, null)
                .show();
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
        new AlertDialog.Builder(a)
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
                })
                .show();
    }

    void showSidecarAdbFallbackDialog() {
        if (a.isFinishing() || a.isDestroyed()) return;
        new AlertDialog.Builder(a)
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
                })
                .show();
    }

    private void runSidecarAdbGrant() {
        if (a.adbSetup == null) a.adbSetup = new AdbSetup(a);
        if (a.sidecarAdbDialog != null && a.sidecarAdbDialog.isShowing()) { try { a.sidecarAdbDialog.dismiss(); } catch (Exception ignored) {} }
        a.sidecarAdbDialog = new AlertDialog.Builder(a)
                .setTitle(R.string.local_sub_sidecar_title)
                .setMessage(a.getString(R.string.adb_status_connecting))
                .setCancelable(false)
                .show();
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
                    dlg.show();
                }
            }
        });
    }
    // --- End Step 2 ---

    /** Opens an Android TV-friendly picker of installed launchable apps to add to Other Players (No Sign-in). */
    private void showInstalledAppPicker() {
        PackageManager pm = a.getPackageManager();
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
                // Skip server clients (handled by Server Platforms) and presets already listed above
                if (MediaClient.platformsForPackage(pkg).length > 0) continue;
                if (OtherPlayersConfig.isPresetPackage(pkg) || existingCustom.contains(pkg)) continue;
                CharSequence label = ri.loadLabel(pm);
                String name = (label != null && label.length() > 0) ? label.toString() : pkg;
                found.put(pkg, name);
            }
        }
        if (found.isEmpty()) {
            new AlertDialog.Builder(a)
                    .setTitle(R.string.plat_other_picker_title)
                    .setMessage(R.string.plat_other_picker_empty)
                    .setPositiveButton(R.string.adb_help_close, null)
                    .show();
            return;
        }
        List<java.util.Map.Entry<String, String>> entries = new ArrayList<>(found.entrySet());
        Collections.sort(entries, (e1, e2) -> e1.getValue().compareToIgnoreCase(e2.getValue()));
        String[] labels = new String[entries.size()];
        for (int i = 0; i < entries.size(); i++) {
            labels[i] = entries.get(i).getValue() + "  (" + entries.get(i).getKey() + ")";
        }
        new AlertDialog.Builder(a)
                .setTitle(R.string.plat_other_picker_title)
                .setItems(labels, (d, which) -> {
                    String pkg = entries.get(which).getKey();
                    OtherPlayersConfig.addCustomPackage(a.prefs, pkg);
                    showPlatforms("other", false, "other_custom_" + pkg);
                })
                .setNegativeButton(R.string.btn_cancel, null)
                .show();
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