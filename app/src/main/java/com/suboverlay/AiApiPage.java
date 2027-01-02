package com.suboverlay;

import android.app.Activity;
import android.content.res.Configuration;
import android.graphics.Color;
import android.graphics.Typeface;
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
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import static com.suboverlay.MainActivity.*;

/** AI API configuration page extracted from MainActivity. */
final class AiApiPage {
    private final MainActivity a;

    AiApiPage(MainActivity activity) {
        this.a = activity;
    }

    /** True when the provider's endpoint input expects a required server URL rather than an optional endpoint ID. */
    static boolean useServerAddressLabelForEndpoint(String providerId) {
        return "custom".equals(providerId);
    }

    /**
     * Computes the target scrollY for the TV AI API left provider list so the selected card is
     * completely visible after page rebuild without moving focus.
     */
    static int computeTvLeftScrollY(
            int currentScrollY,
            int viewportHeight,
            int contentHeight,
            int itemTop,
            int itemBottom) {
        if (viewportHeight <= 0 || contentHeight <= 0 || itemBottom <= itemTop) {
            return Math.max(0, currentScrollY);
        }
        int maxScroll = Math.max(0, contentHeight - viewportHeight);
        int cur = Math.max(0, Math.min(maxScroll, currentScrollY));
        if (itemTop >= cur && itemBottom <= cur + viewportHeight) {
            return cur;
        }
        int itemHeight = itemBottom - itemTop;
        int desired = itemHeight >= viewportHeight
                ? itemTop
                : itemTop - (viewportHeight - itemHeight) / 2;
        return Math.max(0, Math.min(maxScroll, desired));
    }

    void showAiApi(String selectedId, String rightMode, String focusTag) {
        if (a.useSingleColumnPhone()) {
            if (selectedId == null || selectedId.isEmpty()) showAiApiListPhone(focusTag);
            else showAiApiDetailPhone(selectedId, focusTag);
            return;
        }
        String mode = rightMode == null ? "menu" : rightMode;
        boolean isTv = CaptionService.isTelevision(a);
        Runnable goBack = "menu".equals(mode) ? a::showMain : () -> showAiApi(selectedId, "menu", "ai_" + mode);
        a.start(a.getString(R.string.menu_ai_api), null, goBack);
        TextView helpBtn = a.addTitleWithHelp(a.getString(R.string.menu_ai_api), HelpContent.PAGE_AI, isTv);
        a.pageRebuilder = () -> showAiApi(selectedId, mode, focusTag);

        AiConfig.Provider active = AiConfig.active(a.prefs);
        AiConfig.Provider[] ordered = AiConfig.orderedProviders(a.prefs);
        AiConfig.Provider selected = AiConfig.byId(selectedId);
        if (selected == null && ordered.length > 0) selected = ordered[0];
        LinearLayout split = new LinearLayout(a);
        split.setOrientation(LinearLayout.HORIZONTAL);

        // Right pane created first so left-pane focus changes can update it in-place without flicker
        LinearLayout right = new LinearLayout(a);
        right.setOrientation(LinearLayout.VERTICAL);
        right.setBackground(GlassUi.rounded(a, GlassUi.CARD, GlassUi.CARD_BORDER, 16, 1));
        right.setPadding(a.dp(isTv ? 18 : 20), a.dp(isTv ? TV_AI_RIGHT_PAD_V_DP : 18),
                a.dp(isTv ? 18 : 20), a.dp(isTv ? TV_AI_RIGHT_PAD_V_DP : 18));

        final String[] currentId = { selected != null ? selected.id : null };
        final String[] renderedRightId = { currentId[0] };
        final boolean[] rightRebuilding = { false };
        final boolean[] rightBarShown = { false };
        final Runnable[] pendingRebuild = new Runnable[1];
        final Map<String, LinearLayout> leftCards = new HashMap<>();
        final Map<String, TextView> leftTitles = new HashMap<>();
        final Map<String, AiConfig.Provider> providersById = new HashMap<>();
        final List<String> leftOrder = new ArrayList<>();
        final List<View> leftCardList = new ArrayList<>();
        final ScrollView[] leftScrollRef = new ScrollView[1];
        LinearLayout backBtn = GlassUi.settingRow(a, a.getString(R.string.btn_back), null, v -> a.showMain());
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
            AiConfig.Provider targetProv = providersById.get(targetId);
            if (targetProv == null) return;
            rightRebuilding[0] = true;
            try {
                renderedRightId[0] = targetId;
                a.closeKeyPage();
                a.back = a::showMain;
                populateAiRightPane(right, targetProv, AiConfig.active(a.prefs), "menu");
            } finally {
                rightRebuilding[0] = false;
            }
        };
        final java.util.function.BiConsumer<AiConfig.Provider, Boolean> selectProvider = (prov, immediate) -> {
            if (prov == null) return;
            if (!prov.id.equals(currentId[0])) {
                TextView prevTitle = currentId[0] != null ? leftTitles.get(currentId[0]) : null;
                if (prevTitle != null) prevTitle.setTypeface(Typeface.DEFAULT);
                currentId[0] = prov.id;
                TextView curTitle = leftTitles.get(prov.id);
                if (curTitle != null) curTitle.setTypeface(Typeface.DEFAULT_BOLD);
                updateLeftBarVisuals.accept(rightBarShown[0]);
                syncBackUpFocus.run();
            }
            if (immediate) {
                rebuildRightNow.run();
            } else if (!prov.id.equals(renderedRightId[0])) {
                if (pendingRebuild[0] != null) right.removeCallbacks(pendingRebuild[0]);
                pendingRebuild[0] = rebuildRightNow;
                right.postDelayed(pendingRebuild[0], TwoPaneFocusNav.RIGHT_PANE_DEBOUNCE_MS);
            }
        };

        // Left pane: AI Providers (active pinned first if set, otherwise pure A-Z) in its own scrollable column
        LinearLayout left = new LinearLayout(a);
        left.setOrientation(LinearLayout.VERTICAL);
        View defaultFocus = null;
        LinearLayout firstItem = null;

        for (AiConfig.Provider p : ordered) {
            boolean isSel = selected != null && p.id.equals(selected.id);
            boolean isActive = active != null && p.id.equals(active.id);
            boolean hasKey = AiConfig.hasKey(a.prefs, p.id);

            LinearLayout item = new LinearLayout(a);
            item.setId(View.generateViewId());
            item.setOrientation(LinearLayout.HORIZONTAL);
            item.setGravity(Gravity.CENTER_VERTICAL);
            item.setFocusable(true);
            item.setClickable(true);
            item.setBackground(GlassUi.defaultCard(a));
            item.setPadding(a.dp(14), a.dp(11), a.dp(14), a.dp(11));
            item.setTag("prov_" + p.id);
            leftCards.put(p.id, item);
            providersById.put(p.id, p);
            leftOrder.add(p.id);
            leftCardList.add(item);

            item.setOnFocusChangeListener((v, hasFocus) -> {
                if (hasFocus) selectProvider.accept(p, false);
            });
            item.setOnClickListener(v -> {
                selectProvider.accept(p, true);
                focusFirstChild(right);
            });

            item.addView(GlassUi.badgeView(a, p.id, p.accentColor, p.badgeText, 32));

            LinearLayout txt = new LinearLayout(a);
            txt.setOrientation(LinearLayout.VERTICAL);
            txt.setDuplicateParentStateEnabled(true);
            LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            tlp.leftMargin = a.dp(12);

            TextView name = new TextView(a);
            name.setText(p.displayName + (isActive ? "  ★" : ""));
            name.setTextSize(16);
            name.setTypeface(isSel ? Typeface.DEFAULT_BOLD : Typeface.DEFAULT);
            name.setTextColor(Color.WHITE);
            name.setSingleLine(true);
            name.setEllipsize(TextUtils.TruncateAt.END);
            txt.addView(name);
            leftTitles.put(p.id, name);

            TextView sub = new TextView(a);
            sub.setText(hasKey ? a.getString(R.string.ai_configured) : a.getString(R.string.ai_not_set));
            sub.setTextSize(12);
            if (hasKey) sub.setTextColor(GlassUi.GREEN);
            else GlassUi.applySecondaryText(sub);
            txt.addView(sub);

            item.addView(txt, tlp);
            left.addView(item, a.row(firstItem == null ? 0 : 6));
            if (firstItem == null) firstItem = item;
            if (isSel) defaultFocus = item;
        }
        View inlineFocus = populateAiRightPane(right, selected, active, mode);

        LinearLayout rightCol = new LinearLayout(a);
        rightCol.setOrientation(LinearLayout.VERTICAL);
        rightCol.addView(right, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        boolean hasFallbackToggle = active != null && selected != null && selected.id.equals(active.id)
                && AiConfig.canShowAutoFallback(a.prefs);
        TextView aiWarn = isTv
                ? a.createTvWarnTextView(tvAiWarnAvailableHeightDp(a.getResources().getConfiguration().screenHeightDp, 6, hasFallbackToggle))
                : new TextView(a);
        String aiWarnText = LongText.get(a, "ai_disclaimer", a.deviceLoc());
        aiWarn.setText(aiWarnText);
        aiWarn.setTextColor(GlassUi.RED_TEXT);
        aiWarn.setLineSpacing(a.dp(isTv ? 2 : 3), 1f);
        aiWarn.setPadding(a.dp(6), a.dp(isTv ? TV_WARN_TOP_PAD_DP : 12), a.dp(6), 0);
        if (!isTv) {
            aiWarn.setTextSize(12.5f);
        }
        rightCol.addView(aiWarn, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        if (isTv) {
            ScrollView leftScroll = new ScrollView(a);
            leftScroll.setVerticalScrollBarEnabled(false);
            leftScroll.setOverScrollMode(View.OVER_SCROLL_NEVER);
            leftScroll.addView(left, new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            leftScrollRef[0] = leftScroll;
            int leftH = a.dp(Math.max(320, Math.min(410, a.getResources().getConfiguration().screenHeightDp - 175)));
            LinearLayout.LayoutParams leftLp = new LinearLayout.LayoutParams(0, leftH, 0.40f);
            leftLp.rightMargin = a.dp(16);
            split.addView(leftScroll, leftLp);
            split.addView(rightCol, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 0.60f));
            a.page.addView(split, a.row(8));
            final View selectedCard = defaultFocus;
            if (selectedCard != null) {
                leftScroll.addOnLayoutChangeListener(new View.OnLayoutChangeListener() {
                    @Override
                    public void onLayoutChange(View v, int l, int t, int r, int b,
                                               int ol, int ot, int or, int ob) {
                        int viewportH = leftScroll.getHeight()
                                - leftScroll.getPaddingTop() - leftScroll.getPaddingBottom();
                        int contentH = leftScroll.getChildCount() > 0
                                ? leftScroll.getChildAt(0).getHeight() : 0;
                        if (viewportH <= 0 || contentH <= 0 || selectedCard.getHeight() <= 0) return;
                        leftScroll.removeOnLayoutChangeListener(this);
                        int targetY = computeTvLeftScrollY(
                                leftScroll.getScrollY(), viewportH, contentH,
                                selectedCard.getTop(), selectedCard.getBottom());
                        if (targetY != leftScroll.getScrollY()) {
                            leftScroll.scrollTo(0, targetY);
                        }
                    }
                });
            }
        } else {
            LinearLayout.LayoutParams leftLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 0.40f);
            leftLp.rightMargin = a.dp(16);
            split.addView(left, leftLp);
            split.addView(rightCol, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 0.60f));
            a.page.addView(split, a.row(8));
        }
        if (isTv) {
            if (firstItem != null) {
                a.wireTvHelpFocus(helpBtn, firstItem, null);
            }
            syncBackUpFocus.run();
        }
        a.bindTwoPaneDpadNavigation(
                helpBtn, leftCardList, null, right, backBtn, leftScrollRef[0],
                () -> Math.max(0, leftOrder.indexOf(currentId[0])),
                idx -> selectProvider.accept(providersById.get(leftOrder.get(idx)), false),
                rebuildRightNow,
                () -> rightRebuilding[0],
                updateLeftBarVisuals);
        a.page.addView(backBtn, a.row(12));

        if (inlineFocus != null) {
            inlineFocus.requestFocus();
        } else if ("ai_after_save".equals(focusTag)) {
            focusAfterKeySave(right, "ai_clear", defaultFocus);
        } else if ("ai_first_right".equals(focusTag)) {
            focusFirstChild(right);
        } else if (focusTag != null) {
            View target = a.page.findViewWithTag(focusTag);
            if (target != null) {
                target.requestFocus();
            } else if (focusTag.startsWith("ai_")) {
                focusFirstChild(right);
            } else if (defaultFocus != null) {
                defaultFocus.requestFocus();
            }
        } else if (defaultFocus != null) {
            defaultFocus.requestFocus();
        }
    }

    /** Phone Level 1: full-width list of AI providers (scrolls with outer PageScrollView). */
    void showAiApiListPhone(String focusTag) {
        a.start("ai_api_list", null, a::showMain);
        a.addTitleWithHelp(a.getString(R.string.menu_ai_api), HelpContent.PAGE_AI, false);
        a.pageRebuilder = () -> showAiApi(null, "menu", focusTag);
        AiConfig.Provider active = AiConfig.active(a.prefs);

        for (AiConfig.Provider p : AiConfig.orderedProviders(a.prefs)) {
            boolean isActive = active != null && p.id.equals(active.id);
            boolean hasKey = AiConfig.hasKey(a.prefs, p.id);

            LinearLayout item = new LinearLayout(a);
            item.setOrientation(LinearLayout.HORIZONTAL);
            item.setGravity(Gravity.CENTER_VERTICAL);
            item.setFocusable(true);
            item.setClickable(true);
            item.setBackground(GlassUi.defaultCard(a));
            item.setPadding(a.dp(14), a.dp(12), a.dp(14), a.dp(12));
            item.setTag("prov_" + p.id);
            item.setOnClickListener(v -> {
                a.savedPageScrollY.put("ai_api_list", a.scroll != null ? a.scroll.getScrollY() : 0);
                showAiApiDetailPhone(p.id, null);
            });

            item.addView(GlassUi.badgeView(a, p.id, p.accentColor, p.badgeText, 34));

            LinearLayout txt = new LinearLayout(a);
            txt.setOrientation(LinearLayout.VERTICAL);
            txt.setDuplicateParentStateEnabled(true);
            LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            tlp.leftMargin = a.dp(12);

            TextView name = new TextView(a);
            name.setText(p.displayName + (isActive ? "  ★" : ""));
            name.setTextSize(16);
            name.setTextColor(Color.WHITE);
            txt.addView(name);

            TextView sub = new TextView(a);
            sub.setText(hasKey ? a.getString(R.string.ai_configured) : a.getString(R.string.ai_not_set));
            sub.setTextSize(12.5f);
            if (hasKey) sub.setTextColor(GlassUi.GREEN);
            else GlassUi.applySecondaryText(sub);
            txt.addView(sub);
            item.addView(txt, tlp);

            TextView chev = new TextView(a);
            chev.setText("›");
            chev.setTextSize(20);
            GlassUi.applySecondaryText(chev);
            LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            clp.leftMargin = a.dp(8);
            item.addView(chev, clp);

            a.page.addView(item, a.row(8));
        }
        a.page.addView(GlassUi.settingRow(a, a.getString(R.string.btn_back), null, v -> a.showMain()), a.row(12));
        if (focusTag != null) {
            View target = a.page.findViewWithTag(focusTag);
            if (target != null) target.requestFocus();
        }
    }

    /** Phone Level 2: full-width AI provider detail page (no QR paste; direct API KEY input + Save). */
    private void showAiApiDetailPhone(String selectedId, String focusTag) {
        AiConfig.Provider selected = AiConfig.byId(selectedId);
        if (selected == null) {
            showAiApiListPhone(null);
            return;
        }
        AiConfig.Provider active = AiConfig.active(a.prefs);
        Runnable goBackToList = () -> {
            Integer sy = a.savedPageScrollY.get("ai_api_list");
            a.pendingRestoreScrollY = sy != null ? sy : 0;
            showAiApiListPhone("prov_" + selected.id);
        };
        a.start("ai_detail_" + selected.id, null, goBackToList);
        a.pageRebuilder = () -> showAiApi(selected.id, "menu", focusTag);

        LinearLayout hdr = new LinearLayout(a);
        hdr.setOrientation(LinearLayout.HORIZONTAL);
        hdr.setGravity(Gravity.CENTER_VERTICAL);
        hdr.addView(GlassUi.badgeView(a, selected.id, selected.accentColor, selected.badgeText, 38));
        TextView pTitle = new TextView(a);
        pTitle.setText(selected.displayName);
        pTitle.setTextSize(22);
        pTitle.setTypeface(Typeface.DEFAULT_BOLD);
        pTitle.setTextColor(Color.WHITE);
        LinearLayout.LayoutParams ptlp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        ptlp.leftMargin = a.dp(12);
        hdr.addView(pTitle, ptlp);
        if (active != null && selected.id.equals(active.id)) {
            TextView badge = new TextView(a);
            badge.setText(a.getString(R.string.ai_active_badge));
            badge.setTextSize(13);
            badge.setTextColor(GlassUi.GREEN);
            hdr.addView(badge);
        }
        a.page.addView(hdr, a.row(6));

        LinearLayout card = new LinearLayout(a);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(GlassUi.rounded(a, GlassUi.CARD, GlassUi.CARD_BORDER, 16, 1));
        card.setPadding(a.dp(16), a.dp(16), a.dp(16), a.dp(16));

        String curKey = AiConfig.apiKey(a.prefs, selected.id);
        boolean showKeyInput = shouldShowKeyInput(curKey);
        TextView keyLabel = new TextView(a);
        keyLabel.setText(a.getString(R.string.ai_api_key) + ": "
                + (showKeyInput ? a.getString(R.string.ai_not_set) : AiConfig.maskKey(curKey)));
        keyLabel.setTextSize(14);
        keyLabel.setTextColor(showKeyInput ? GlassUi.MUTED : GlassUi.GREEN);
        card.addView(keyLabel);

        if (showKeyInput) {
            EditText input = a.inlineField(card, a.getString(R.string.ai_api_key),
                    InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
            input.setImeOptions(EditorInfo.IME_ACTION_DONE | EditorInfo.IME_FLAG_NO_EXTRACT_UI);
            a.status = a.createStatusText(card, "", 14, GlassUi.RED_TEXT, 6);

            Button save = a.primaryBtn(a.getString(R.string.ai_save), v -> {
                String k = input.getText().toString().trim();
                if (!k.isEmpty()) a.tryAiKey(k, selected);
            });
            card.addView(save, a.row(10));
        }

        if (AiConfig.canShowUseButton(a.prefs, selected.id)) {
            LinearLayout useRow = GlassUi.settingRow(a, a.getString(R.string.ai_use_provider), null, v -> {
                AiConfig.setActive(a.prefs, selected.id);
                showAiApiDetailPhone(selected.id, "ai_first_right");
            });
            useRow.setTag("ai_use");
            card.addView(useRow, a.row(10));
        }

        if (selected.needsEndpoint) {
            TextView epLbl = new TextView(a);
            epLbl.setText(a.getString(useServerAddressLabelForEndpoint(selected.id)
                    ? R.string.plat_server : R.string.ai_endpoint));
            epLbl.setTextSize(13);
            epLbl.setTextColor(GlassUi.MUTED);
            card.addView(epLbl, a.row(12));

            String epHint = "custom".equals(selected.id) ? "192.168.1.10:11434/v1" : "ep-xxxxxxxx";
            EditText epInput = a.inlineField(card, epHint,
                    InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
            epInput.setText(AiConfig.endpoint(a.prefs, selected.id));
            epInput.setImeOptions(EditorInfo.IME_ACTION_DONE | EditorInfo.IME_FLAG_NO_EXTRACT_UI);
            Button epSave = a.primaryBtn(a.getString(R.string.ai_save), v -> {
                AiConfig.setEndpoint(a.prefs, selected.id, epInput.getText().toString());
                showAiApiDetailPhone(selected.id, "ai_ep");
            });
            epSave.setTag("ai_ep");
            card.addView(epSave, a.row(8));
        }

        String curModel = AiConfig.model(a.prefs, selected.id);
        String curModelLabel = AiConfig.modelLabel(selected, curModel, a.getString(R.string.ai_model_auto));
        LinearLayout modelRow = GlassUi.cycleRow(a, a.getString(R.string.ai_model), curModelLabel, null);
        modelRow.setTag("ai_model");
        a.bindCycle(modelRow, selected.modelIds,
                () -> AiConfig.model(a.prefs, selected.id),
                next -> AiConfig.setModel(a.prefs, selected.id, next),
                val -> AiConfig.modelLabel(selected, val, a.getString(R.string.ai_model_auto)));
        card.addView(modelRow, a.row(10));

        if (active != null && selected.id.equals(active.id) && AiConfig.canShowAutoFallback(a.prefs)) {
            card.addView(createAiAutoFallbackRow(false), a.row(10));
        }

        if (!showKeyInput) {
            LinearLayout clearRow = GlassUi.settingRow(a, a.getString(R.string.ai_clear_key), null, v -> {
                AiConfig.setApiKey(a.prefs, selected.id, "");
                showAiApiDetailPhone(selected.id, "ai_first_right");
            });
            clearRow.setBackground(GlassUi.dangerButton(a));
            clearRow.setTag("ai_clear");
            card.addView(clearRow, a.row(10));
        }

        a.page.addView(card, a.row(10));

        TextView aiWarn = new TextView(a);
        aiWarn.setText(LongText.get(a, "ai_disclaimer", a.deviceLoc()));
        aiWarn.setTextSize(12.5f);
        aiWarn.setTextColor(GlassUi.RED_TEXT);
        aiWarn.setLineSpacing(a.dp(3), 1f);
        aiWarn.setPadding(a.dp(4), a.dp(12), a.dp(4), 0);
        a.page.addView(aiWarn, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        a.page.addView(GlassUi.settingRow(a, a.getString(R.string.btn_back), null, v -> goBackToList.run()), a.row(12));
        if ("ai_after_save".equals(focusTag)) {
            focusAfterKeySave(card, "ai_clear", null);
        } else if ("ai_first_right".equals(focusTag)) {
            focusFirstChild(card);
        } else if (focusTag != null) {
            View target = a.page.findViewWithTag(focusTag);
            if (target != null) target.requestFocus();
            else if (focusTag.startsWith("ai_")) focusFirstChild(card);
        }
    }

    private View populateAiRightPane(LinearLayout right, AiConfig.Provider selected, AiConfig.Provider active, String mode) {
        right.removeAllViews();
        if (selected == null) {
            TextView title = new TextView(a);
            title.setText(a.getString(R.string.menu_ai_api));
            title.setTextSize(20);
            title.setTypeface(Typeface.DEFAULT_BOLD);
            title.setTextColor(Color.WHITE);
            right.addView(title);

            TextView sub = new TextView(a);
            sub.setText(a.getString(R.string.ai_not_set));
            sub.setTextSize(14);
            sub.setTextColor(GlassUi.MUTED);
            right.addView(sub, a.row(8));
            return null;
        }

        boolean isTv = CaptionService.isTelevision(a);
        LinearLayout hdr = new LinearLayout(a);
        hdr.setOrientation(LinearLayout.HORIZONTAL);
        hdr.setGravity(Gravity.CENTER_VERTICAL);
        hdr.addView(GlassUi.badgeView(a, selected.id, selected.accentColor, selected.badgeText, isTv ? TV_AI_BADGE_DP : 38));
        TextView pTitle = new TextView(a);
        pTitle.setText(selected.displayName);
        pTitle.setTextSize(isTv ? TV_AI_TITLE_SP : 22f);
        pTitle.setTypeface(Typeface.DEFAULT_BOLD);
        pTitle.setTextColor(Color.WHITE);
        LinearLayout.LayoutParams ptlp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        ptlp.leftMargin = a.dp(12);
        hdr.addView(pTitle, ptlp);

        if (active != null && selected.id.equals(active.id)) {
            TextView badge = new TextView(a);
            badge.setText(a.getString(R.string.ai_active_badge));
            badge.setTextSize(13);
            badge.setTextColor(GlassUi.GREEN);
            hdr.addView(badge);
        }
        right.addView(hdr);

        String curKey = AiConfig.apiKey(a.prefs, selected.id);
        TextView keyLabel = new TextView(a);
        keyLabel.setText(a.getString(R.string.ai_api_key) + ": "
                + (curKey.isEmpty() ? a.getString(R.string.ai_not_set) : AiConfig.maskKey(curKey)));
        keyLabel.setTextSize(isTv ? 13f : 14f);
        keyLabel.setTextColor(curKey.isEmpty() ? GlassUi.MUTED : GlassUi.GREEN);
        right.addView(keyLabel, a.row(isTv ? 4 : 10));

        View inlineFocus = null;
        int rowGap = isTv ? TV_AI_ROW_GAP_DP : 8;

        if ("qr".equals(mode)) {
            a.status = a.createStatusText(right, "", 14, GlassUi.RED_TEXT, 6);
            try {
                KeyPage.PageTexts keyTexts = new KeyPage.PageTexts(
                        Lang.get(a),
                        a.getString(R.string.phone_sent_key),
                        a.getString(R.string.phone_bad_key),
                        a.getString(R.string.phone_project_id),
                        a.getString(R.string.phone_not_found),
                        a.getString(R.string.phone_too_large));
                a.keyPage = KeyPage.forAiKey(
                        selected.displayName + " " + a.getString(R.string.ai_api_key),
                        a.getString(R.string.ai_api_key),
                        a.getString(R.string.phone_save_btn),
                        a.getString(R.string.phone_key_note),
                        keyTexts,
                        key -> a.ui(() -> {
                            if (a.keyPage == null) return;
                            a.tryAiKey(key, selected);
                        }));
                a.keyPage.start();
                boolean narrow = a.isNarrowScreen();
                right.addView(a.buildLabeledQrBox(a.keyPage.address(), narrow ? 180 : (isTv ? 148 : 160),
                        narrow, 16, a.getString(R.string.ai_input_qr), 16, a.keyPage.address(), 14), a.row(isTv ? 8 : 10));
            } catch (IOException e) {
                a.say(a.getString(R.string.err_no_network), false);
            }
            LinearLayout cancelRow = GlassUi.settingRow(a, a.getString(R.string.btn_cancel), null,
                    v -> showAiApi(selected.id, "menu", "ai_qr"));
            if (isTv) a.compactTvSettingRow(cancelRow);
            right.addView(cancelRow, a.row(isTv ? 8 : 12));
            inlineFocus = cancelRow;
        } else if ("tv".equals(mode)) {
            String hint = curKey.isEmpty() ? a.getString(R.string.ai_api_key) : AiConfig.maskKey(curKey);
            EditText input = a.inlineField(right, hint,
                    InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
            input.setImeOptions(EditorInfo.IME_ACTION_DONE | EditorInfo.IME_FLAG_NO_EXTRACT_UI);
            a.status = a.createStatusText(right, "", 14, GlassUi.RED_TEXT, 6);

            LinearLayout btns = new LinearLayout(a);
            btns.setOrientation(LinearLayout.HORIZONTAL);
            Button save = a.primaryBtn(a.getString(R.string.ai_save), v -> {
                String k = input.getText().toString().trim();
                if (k.isEmpty()) {
                    showAiApi(selected.id, "menu", "ai_tv");
                } else {
                    a.tryAiKey(k, selected);
                }
            });
            LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            slp.rightMargin = a.dp(10);
            btns.addView(save, slp);

            Button cancel = new Button(a);
            cancel.setText(a.getString(R.string.btn_cancel));
            cancel.setAllCaps(false);
            cancel.setTextSize(16);
            cancel.setTextColor(Color.WHITE);
            cancel.setBackground(GlassUi.defaultCard(a));
            cancel.setPadding(a.dp(18), a.dp(12), a.dp(18), a.dp(12));
            cancel.setOnClickListener(v -> showAiApi(selected.id, "menu", "ai_tv"));
            btns.addView(cancel, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            right.addView(btns, a.row(10));
            inlineFocus = input;
        } else if ("endpoint".equals(mode)) {
            TextView epLbl = new TextView(a);
            epLbl.setText(a.getString(useServerAddressLabelForEndpoint(selected.id)
                    ? R.string.plat_server : R.string.ai_endpoint));
            epLbl.setTextSize(13);
            epLbl.setTextColor(GlassUi.MUTED);
            right.addView(epLbl, a.row(8));

            String epHint = "custom".equals(selected.id) ? "192.168.1.10:11434/v1" : "ep-xxxxxxxx";
            EditText input = a.inlineField(right, epHint,
                    InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
            input.setText(AiConfig.endpoint(a.prefs, selected.id));
            input.setImeOptions(EditorInfo.IME_ACTION_DONE | EditorInfo.IME_FLAG_NO_EXTRACT_UI);

            LinearLayout btns = new LinearLayout(a);
            btns.setOrientation(LinearLayout.HORIZONTAL);
            Button save = a.primaryBtn(a.getString(R.string.ai_save), v -> {
                AiConfig.setEndpoint(a.prefs, selected.id, input.getText().toString());
                showAiApi(selected.id, "menu", "ai_ep");
            });
            LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            slp.rightMargin = a.dp(10);
            btns.addView(save, slp);

            Button cancel = new Button(a);
            cancel.setText(a.getString(R.string.btn_cancel));
            cancel.setAllCaps(false);
            cancel.setTextSize(16);
            cancel.setTextColor(Color.WHITE);
            cancel.setBackground(GlassUi.defaultCard(a));
            cancel.setPadding(a.dp(18), a.dp(12), a.dp(18), a.dp(12));
            cancel.setOnClickListener(v -> showAiApi(selected.id, "menu", "ai_ep"));
            btns.addView(cancel, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            right.addView(btns, a.row(10));
            inlineFocus = input;
        } else {
            if (AiConfig.canShowUseButton(a.prefs, selected.id)) {
                LinearLayout useRow = GlassUi.settingRow(a, a.getString(R.string.ai_use_provider), null, v -> {
                    AiConfig.setActive(a.prefs, selected.id);
                    showAiApi(selected.id, "menu", "ai_first_right");
                });
                if (isTv) a.compactTvSettingRow(useRow);
                useRow.setTag("ai_use");
                right.addView(useRow, a.row(isTv ? rowGap : 10));
            }

            boolean showKeyInput = shouldShowKeyInput(curKey);
            if (showKeyInput) {
                LinearLayout qrRow = GlassUi.settingRow(a, a.getString(R.string.ai_input_qr), null,
                        v -> showAiApi(selected.id, "qr", null));
                if (isTv) a.compactTvSettingRow(qrRow);
                qrRow.setTag("ai_qr");
                right.addView(qrRow, a.row(rowGap));

                LinearLayout tvRow = GlassUi.settingRow(a, a.getString(a.enterOnDeviceRes()), null,
                        v -> showAiApi(selected.id, "tv", null));
                if (isTv) a.compactTvSettingRow(tvRow);
                tvRow.setTag("ai_tv");
                right.addView(tvRow, a.row(rowGap));
            }

            if (selected.needsEndpoint) {
                String ep = AiConfig.endpoint(a.prefs, selected.id);
                int epLabelRes = useServerAddressLabelForEndpoint(selected.id)
                        ? R.string.plat_server : R.string.ai_endpoint;
                LinearLayout epRow = GlassUi.settingRow(a, a.getString(epLabelRes),
                        ep.isEmpty() ? a.getString(R.string.ai_not_set) : ep,
                        v -> showAiApi(selected.id, "endpoint", null));
                if (isTv) a.compactTvSettingRow(epRow);
                epRow.setTag("ai_ep");
                right.addView(epRow, a.row(rowGap));
            }

            String curModel = AiConfig.model(a.prefs, selected.id);
            String curModelLabel = AiConfig.modelLabel(selected, curModel, a.getString(R.string.ai_model_auto));
            LinearLayout modelRow = GlassUi.cycleRow(a, a.getString(R.string.ai_model), curModelLabel, null);
            if (isTv) a.compactTvSettingRow(modelRow);
            modelRow.setTag("ai_model");
            a.bindCycle(modelRow, selected.modelIds,
                    () -> AiConfig.model(a.prefs, selected.id),
                    next -> AiConfig.setModel(a.prefs, selected.id, next),
                    val -> AiConfig.modelLabel(selected, val, a.getString(R.string.ai_model_auto)));
            right.addView(modelRow, a.row(rowGap));

            if (active != null && selected.id.equals(active.id) && AiConfig.canShowAutoFallback(a.prefs)) {
                right.addView(createAiAutoFallbackRow(isTv), a.row(rowGap));
            }

            if (!showKeyInput) {
                LinearLayout clearRow = GlassUi.settingRow(a, a.getString(R.string.ai_clear_key), null, v -> {
                    AiConfig.setApiKey(a.prefs, selected.id, "");
                    showAiApi(selected.id, "menu", "ai_first_right");
                });
                if (isTv) a.compactTvSettingRow(clearRow);
                clearRow.setBackground(GlassUi.dangerButton(a));
                clearRow.setTag("ai_clear");
                right.addView(clearRow, a.row(isTv ? rowGap : 10));
            }
        }
        return inlineFocus;
    }

    private LinearLayout createAiAutoFallbackRow(boolean compactTv) {
        LinearLayout rowView = new LinearLayout(a);
        rowView.setOrientation(LinearLayout.HORIZONTAL);
        rowView.setGravity(Gravity.CENTER_VERTICAL);
        rowView.setFocusable(true);
        rowView.setClickable(true);
        rowView.setBackground(GlassUi.defaultCard(a));
        rowView.setPadding(a.dp(16), a.dp(compactTv ? TV_AI_ROW_PAD_V_DP : 12), a.dp(16), a.dp(compactTv ? TV_AI_ROW_PAD_V_DP : 12));
        rowView.setTag("ai_auto_fallback");

        LinearLayout textCol = new LinearLayout(a);
        textCol.setOrientation(LinearLayout.VERTICAL);
        textCol.setDuplicateParentStateEnabled(true);
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        tlp.rightMargin = a.dp(12);

        TextView title = new TextView(a);
        title.setText(a.getString(R.string.ai_auto_fallback_title));
        title.setTextSize(compactTv ? TV_AI_ROW_TITLE_SP : 16f);
        title.setTextColor(Color.WHITE);
        textCol.addView(title);

        TextView desc = new TextView(a);
        desc.setText(a.getString(R.string.ai_auto_fallback_desc));
        desc.setTextSize(compactTv ? 10.5f : 12f);
        GlassUi.applySecondaryText(desc);
        desc.setMaxLines(2);
        LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        dlp.topMargin = a.dp(2);
        textCol.addView(desc, dlp);
        rowView.addView(textCol, tlp);

        TextView state = new TextView(a);
        state.setTextSize(compactTv ? TV_AI_ROW_VALUE_SP : 15f);
        Runnable renderState = () -> {
            boolean on = AiConfig.autoFallback(a.prefs);
            state.setText(a.getString(on ? R.string.state_on : R.string.state_off));
            if (on) state.setTextColor(GlassUi.GREEN);
            else GlassUi.applySecondaryText(state);
            state.setTypeface(on ? Typeface.DEFAULT_BOLD : Typeface.DEFAULT);
        };
        renderState.run();
        rowView.addView(state, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        rowView.setOnClickListener(v -> {
            AiConfig.setAutoFallback(a.prefs, !AiConfig.autoFallback(a.prefs));
            renderState.run();
        });
        return rowView;
    }

}