package com.suboverlay;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.app.Dialog;
import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.content.res.Configuration;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.os.PowerManager;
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
import java.net.SocketTimeoutException;
import java.net.UnknownHostException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import javax.net.ssl.SSLException;

/**
 * SubOverlay v1.0 — Glass Pro Launcher-style Android TV settings & onboarding framework.
 */
public class MainActivity extends Activity {
    interface Work<T> { T run() throws Exception; }
    interface Done<T> { void with(T result); }
    interface Getter { String get(); }
    interface Setter { void set(String value); }
    interface Formatter { String format(String value); }
    interface KeyTrap { boolean handle(KeyEvent event); }

    private static final int CENTER_PANEL_DP = 640;
    private static final String BUY_ME_A_COFFEE_LABEL = "☕ Buy Me a Coffee";
    private static final String BUY_ME_A_COFFEE_URL = "https://buymeacoffee.com/kennethlo1w";
    private static final int PICKER_ROWS = 5;
    private static final int PICKER_CHROME_DP = 180;
    private static final int CENTER_CHROME_DP = 230;

    static final String[] MAIN_LANGS = buildMainLangs();
    static final String[] SUB_LANGS = buildSubLangs();

    private static String[] buildMainLangs() {
        String[] out = new String[Lang.SUBTITLE_LANGUAGES.length + 1];
        for (int i = 0; i < Lang.SUBTITLE_LANGUAGES.length; i++) {
            out[i] = Lang.SUBTITLE_LANGUAGES[i][0];
        }
        out[Lang.SUBTITLE_LANGUAGES.length] = "src";
        return out;
    }

    private static String[] buildSubLangs() {
        String[] out = new String[Lang.SUBTITLE_LANGUAGES.length + 2];
        out[0] = "off";
        out[1] = "src";
        for (int i = 0; i < Lang.SUBTITLE_LANGUAGES.length; i++) {
            out[i + 2] = Lang.SUBTITLE_LANGUAGES[i][0];
        }
        return out;
    }
    private static final String[] MAIN_POS = {"bottom_edge", "bottom", "bottom_high", "top_low", "top", "top_edge"};
    private static final String[] SUB_POS = {"follow", "bottom_edge", "bottom", "bottom_high", "top_low", "top", "top_edge"};
    private static final String[] SRC_MODES = {"auto", "online_first", "ai_first"};
    private static final String[] BOOL_STATES = {"on", "off"};
    private static final String[] UPDATE_MODES = {Updater.MODE_AUTO_CHECK, Updater.MODE_AUTO_UPDATE, Updater.MODE_OFF};

    final ExecutorService worker = Executors.newCachedThreadPool();
    SharedPreferences prefs;
    Emby emby;
    LinearLayout page;
    PageScrollView scroll;
    android.view.ViewTreeObserver.OnGlobalFocusChangeListener twoPaneFocusListener;
    View.OnAttachStateChangeListener twoPaneAttachListener;
    String currentPageKey;
    TextView status;
    boolean busy;
    volatile boolean installingUpdate;
    Runnable back;
    String typed;
    KeyPage keyPage;
    boolean keepKeyPageInBackground;
    enum PermissionsOrigin { MAIN, ABOUT }
    static final String ABOUT_PERM_FOCUS_TAG = "about_perm";
    static final String ABOUT_GUIDE_FOCUS_TAG = "about_guide";
    static final long BATTERY_QUICK_RETURN_MS = 1_000L;
    AdbSetup adbSetup;
    boolean onPermissionsPage;
    PermissionsOrigin permissionsOrigin = PermissionsOrigin.MAIN;
    boolean permissionsPairCardOpen;
    enum PairCardLocation { NONE, UNDER_PAIR_ROW, UNDER_BATTERY_ROW }
    PairCardLocation permPairCardLocation = PairCardLocation.NONE;
    long batterySettingsLaunchedAtMs;
    String pendingPermReturnTag;
    static final long PERM_POLL_INTERVAL_MS = 2_000L;
    final android.os.Handler permPollHandler = new android.os.Handler(android.os.Looper.getMainLooper());
    Runnable permPollRunnable;
    String lastPermSnapshot = "";
    boolean permAllDoneLockTop;
    TextView permStatusBanner;
    LinearLayout permOverlayRow, permNotifRow, permUsageRow, permBatteryRow, permDirectRow, permPairRow, permBackRow;
    View permPairCardView;
    // --- Step 2: Local video prototype ---
    static final int REQ_LOCAL_VIDEO_PERM = 4302;
    static final int REQ_LOCAL_SIDECAR_PERM = 4303;
    boolean pendingManageStorageCheck;
    boolean sidecarAdbDeclinedThisAttempt;
    AlertDialog sidecarAdbDialog;
    boolean onOtherPlayersPane;
    LinearLayout otherPlayersRightPane;
    LinearLayout otherPlayersCardRef;
    TextView otherPlayersCountView;
    int platBackBtnId = View.NO_ID;
    // --- End Step 2 ---

    // TV two-pane layout constants (1920x1080 TV = 960x540dp at density 2.0, fontScale 1.0)
    static final int TV_PLAT_CARD_PAD_V_DP = 5;      // ~44dp = 88px per card (fits 7 rows + full red warning)
    static final int TV_PLAT_CARD_GAP_DP = 4;        // 4dp = 8px between cards
    static final int TV_PLAT_BADGE_DP = 26;
    static final float TV_PLAT_NAME_SP = 15.0f;
    static final float TV_PLAT_SUB_SP = 10.5f;
    static final int TV_AI_RIGHT_PAD_V_DP = 10;
    static final int TV_AI_BADGE_DP = 32;
    static final float TV_AI_TITLE_SP = 19f;
    static final int TV_AI_ROW_PAD_V_DP = 7;
    static final int TV_AI_ROW_GAP_DP = 5;
    static final float TV_AI_ROW_TITLE_SP = 15f;
    static final float TV_AI_ROW_VALUE_SP = 13.5f;
    static final int TV_WARN_TOP_PAD_DP = 8;
    static final float WARN_DEFAULT_SP = 12.5f;
    static final float WARN_MIN_SP = 11.0f;

    /** Combines "No Sign-in" and enabled count into a single compact 2nd line without new translations. */
    static String formatOtherCardSubtitle(String noSignInLabel, String countSummary) {
        String a = noSignInLabel == null ? "" : noSignInLabel.trim();
        String b = countSummary == null ? "" : countSummary.trim();
        if (a.isEmpty()) return b;
        if (b.isEmpty()) return a;
        return a + " · " + b;
    }

    /** Estimated single platform card height in dp on TV two-pane (fontScale 1.0). */
    static float tvPlatformCardHeightDp() {
        return TV_PLAT_CARD_PAD_V_DP * 2f + TV_PLAT_NAME_SP * 1.32f + TV_PLAT_SUB_SP * 1.32f;
    }

    /** Actual number of rows in the TV Platforms left column (all server platforms + Other Players). */
    static int tvPlatformLeftColumnRowCount() {
        return PlatformConfig.PLATFORMS.length + 1;
    }

    /** Total height of the TV Platforms left column in dp for the given row count. */
    static float tvPlatformLeftColumnHeightDp(int rowCount) {
        if (rowCount <= 0) return 0f;
        return rowCount * tvPlatformCardHeightDp() + (rowCount - 1) * TV_PLAT_CARD_GAP_DP;
    }

    /** Total height of the TV Platforms left column in dp using actual platform count + Other Players. */
    static float tvPlatformLeftColumnHeightDp() {
        return tvPlatformLeftColumnHeightDp(tvPlatformLeftColumnRowCount());
    }

    /** Top chrome height above split (page top padding 26 + title margin 6 + 28sp title ~37 + split margin 8). */
    static float tvHeaderAboveSplitDp() {
        return 26f + 6f + 28f * 1.32f + 8f;
    }

    /** Available height in dp for full-width platWarn below split on TV without scrolling. */
    static float tvPlatformWarnAvailableHeightDp(int screenHeightDp) {
        return Math.max(0f, screenHeightDp - tvHeaderAboveSplitDp() - tvPlatformLeftColumnHeightDp() - TV_WARN_TOP_PAD_DP);
    }

    /** Available width in dp for full-width platWarn on TV. */
    static float tvPlatformWarnWidthDp(int screenWidthDp) {
        return Math.max(240f, screenWidthDp - pageHorizontalPaddingDp(true, screenWidthDp) * 2f - 12f);
    }

    /** Worst-case TV AI API right card height in dp (6 rows: Use, QR, TV, Endpoint, Model, Clear Key). */
    static float tvAiRightCardHeightDp(int rowCount) {
        float headerH = TV_AI_BADGE_DP;
        float keyLabelH = 4f + 13f * 1.32f;
        float rowH = TV_AI_ROW_PAD_V_DP * 2f + TV_AI_ROW_TITLE_SP * 1.32f;
        return TV_AI_RIGHT_PAD_V_DP * 2f + headerH + keyLabelH + rowCount * (rowH + TV_AI_ROW_GAP_DP);
    }

    /** Available height in dp for aiWarn below the right card on TV (worst-case 6 rows). */
    static float tvAiWarnAvailableHeightDp(int screenHeightDp, int maxRows) {
        return tvAiWarnAvailableHeightDp(screenHeightDp, maxRows, false);
    }

    /** Available height in dp for aiWarn below the right card on TV, accounting for the 2-AI auto-fallback switch. */
    static float tvAiWarnAvailableHeightDp(int screenHeightDp, int maxRows, boolean hasFallbackToggle) {
        float extra = hasFallbackToggle ? 18f : 0f;
        return Math.max(40f, screenHeightDp - tvHeaderAboveSplitDp() - tvAiRightCardHeightDp(maxRows) - TV_WARN_TOP_PAD_DP - extra);
    }

    /** Available width in dp for aiWarn inside the 60% right column on TV. */
    static float tvAiWarnWidthDp(int screenWidthDp) {
        float contentW = screenWidthDp - pageHorizontalPaddingDp(true, screenWidthDp) * 2f;
        return Math.max(200f, (contentW - 16f) * 0.60f - 12f);
    }

    static int warnMinPx(float scaledDensity) {
        return Math.max(1, Math.round(WARN_MIN_SP * scaledDensity));
    }

    static int warnMaxPx(float scaledDensity) {
        return Math.max(warnMinPx(scaledDensity), Math.round(WARN_DEFAULT_SP * scaledDensity));
    }

    void applyTvWarnAutoSize(TextView warn) {
        float sd = getResources().getDisplayMetrics().scaledDensity;
        warn.setGravity(Gravity.TOP);
        warn.setMaxLines(Integer.MAX_VALUE);
        warn.setAutoSizeTextTypeUniformWithConfiguration(
                warnMinPx(sd), warnMaxPx(sd), 1, android.util.TypedValue.COMPLEX_UNIT_PX);
    }

    /**
     * Creates a TV warning TextView that ALWAYS measures to WRAP_CONTENT height (never a fixed
     * remaining-screen box), shrinking font size smoothly from WARN_DEFAULT_SP down to WARN_MIN_SP
     * only when long languages would exceed maxFitHeightDp — and never truncating text.
     */
    TextView createTvWarnTextView(final float maxFitHeightDp) {
        final int lineExtraPx = dp(2);
        final int maxFitPx = Math.max(0, dp(Math.round(maxFitHeightDp)));
        TextView tv = new TextView(this) {
            @Override protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
                int availW = MeasureSpec.getSize(widthMeasureSpec) - getPaddingLeft() - getPaddingRight();
                CharSequence cs = getText();
                if (availW > 0 && cs != null && cs.length() > 0) {
                    float chosen = WARN_DEFAULT_SP;
                    if (maxFitPx > 0) {
                        android.text.TextPaint tp = new android.text.TextPaint(getPaint());
                        for (float sp = WARN_DEFAULT_SP; sp >= WARN_MIN_SP - 0.01f; sp -= 0.5f) {
                            float trySp = Math.max(WARN_MIN_SP, sp);
                            tp.setTextSize(android.util.TypedValue.applyDimension(
                                    android.util.TypedValue.COMPLEX_UNIT_SP, trySp, getResources().getDisplayMetrics()));
                            android.text.StaticLayout sl = android.text.StaticLayout.Builder
                                    .obtain(cs, 0, cs.length(), tp, availW)
                                    .setLineSpacing(lineExtraPx, 1f)
                                    .setIncludePad(true)
                                    .build();
                            chosen = trySp;
                            if (sl.getHeight() <= maxFitPx) break;
                        }
                    }
                    float targetPx = android.util.TypedValue.applyDimension(
                            android.util.TypedValue.COMPLEX_UNIT_SP, chosen, getResources().getDisplayMetrics());
                    if (Math.abs(getTextSize() - targetPx) > 0.5f) {
                        setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, chosen);
                    }
                }
                super.onMeasure(widthMeasureSpec, MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED));
            }
        };
        tv.setGravity(Gravity.TOP);
        tv.setMaxLines(Integer.MAX_VALUE);
        tv.setTextSize(WARN_DEFAULT_SP);
        return tv;
    }

    /** Collects visible, focusable descendant views inside a container in visual tree order. */
    static List<View> collectFocusableViews(ViewGroup root) {
        List<View> out = new ArrayList<>();
        collectFocusableInto(root, out);
        return out;
    }

    private static void collectFocusableInto(ViewGroup vg, List<View> out) {
        if (vg == null || vg.getVisibility() != View.VISIBLE) return;
        for (int i = 0; i < vg.getChildCount(); i++) {
            View child = vg.getChildAt(i);
            if (child.getVisibility() != View.VISIBLE) continue;
            if (child.isFocusable() && child.isEnabled()) {
                out.add(child);
            } else if (child instanceof ViewGroup) {
                collectFocusableInto((ViewGroup) child, out);
            }
        }
    }

    static boolean isDescendantOf(View view, View ancestor) {
        if (view == null || ancestor == null) return false;
        View cur = view;
        while (cur != null) {
            if (cur == ancestor) return true;
            android.view.ViewParent p = cur.getParent();
            cur = p instanceof View ? (View) p : null;
        }
        return false;
    }

    /**
     * Wires deterministic D-pad ACTION_DOWN (including repeat) navigation and the right-pane-only
     * 3dp left active indicator bar for any two-pane page (Platforms, AI API, Online Subtitle Keys).
     */
    void clearTwoPaneFocusListener() {
        if (page != null) {
            if (twoPaneFocusListener != null) {
                android.view.ViewTreeObserver vto = page.getViewTreeObserver();
                if (vto != null && vto.isAlive()) {
                    vto.removeOnGlobalFocusChangeListener(twoPaneFocusListener);
                }
            }
            if (twoPaneAttachListener != null) {
                page.removeOnAttachStateChangeListener(twoPaneAttachListener);
            }
        }
        twoPaneFocusListener = null;
        twoPaneAttachListener = null;
    }

    void bindTwoPaneDpadNavigation(
            final View helpBtn,
            final List<View> leftCards,
            final Map<Integer, View> signOutByRow,
            final ViewGroup rightContainer,
            final View backBtn,
            final ScrollView leftScroll,
            final java.util.function.IntSupplier getSelectedLeft,
            final java.util.function.IntConsumer selectLeftDebounced,
            final Runnable flushRightNow,
            final java.util.function.BooleanSupplier isRightRebuilding,
            final java.util.function.Consumer<Boolean> updateLeftBarVisuals) {
        clearTwoPaneFocusListener();
        final Runnable syncBar = () -> {
            View focused = getCurrentFocus();
            boolean inRight = isDescendantOf(focused, rightContainer);
            updateLeftBarVisuals.accept(inRight);
        };
        final android.view.ViewTreeObserver.OnGlobalFocusChangeListener gfListener = (oldFocus, newFocus) -> {
            if (backBtn != null && !backBtn.isAttachedToWindow()) return;
            boolean inRight = isDescendantOf(newFocus, rightContainer);
            updateLeftBarVisuals.accept(inRight);
            if (newFocus != null && (newFocus == helpBtn || leftCards.contains(newFocus)
                    || (signOutByRow != null && signOutByRow.containsValue(newFocus)))) {
                if (scroll != null && scroll.getScrollY() != 0) scroll.scrollTo(0, 0);
            }
        };
        if (page != null) {
            final View.OnAttachStateChangeListener attachListener = new View.OnAttachStateChangeListener() {
                @Override public void onViewAttachedToWindow(View v) {}
                @Override public void onViewDetachedFromWindow(View v) {
                    android.view.ViewTreeObserver vto = v.getViewTreeObserver();
                    if (vto != null && vto.isAlive()) {
                        vto.removeOnGlobalFocusChangeListener(gfListener);
                    }
                    v.removeOnAttachStateChangeListener(this);
                    if (twoPaneFocusListener == gfListener) twoPaneFocusListener = null;
                    if (twoPaneAttachListener == this) twoPaneAttachListener = null;
                }
            };
            twoPaneFocusListener = gfListener;
            twoPaneAttachListener = attachListener;
            page.getViewTreeObserver().addOnGlobalFocusChangeListener(gfListener);
            page.addOnAttachStateChangeListener(attachListener);
        }

        pageKeyHandler = ev -> {
            int code = ev.getKeyCode();
            TwoPaneFocusNav.Key navKey = null;
            if (code == KeyEvent.KEYCODE_DPAD_UP) navKey = TwoPaneFocusNav.Key.UP;
            else if (code == KeyEvent.KEYCODE_DPAD_DOWN) navKey = TwoPaneFocusNav.Key.DOWN;
            else if (code == KeyEvent.KEYCODE_DPAD_LEFT) navKey = TwoPaneFocusNav.Key.LEFT;
            else if (code == KeyEvent.KEYCODE_DPAD_RIGHT) navKey = TwoPaneFocusNav.Key.RIGHT;
            else if (code == KeyEvent.KEYCODE_DPAD_CENTER || code == KeyEvent.KEYCODE_ENTER) {
                navKey = TwoPaneFocusNav.Key.CONFIRM;
            }
            if (navKey == null) return false;
            if (ev.getAction() != KeyEvent.ACTION_DOWN) return false;

            View cur = getCurrentFocus();
            if (cur instanceof EditText) {
                if (navKey == TwoPaneFocusNav.Key.LEFT || navKey == TwoPaneFocusNav.Key.RIGHT
                        || navKey == TwoPaneFocusNav.Key.CONFIRM) {
                    return false;
                }
            }

            TwoPaneFocusNav.Zone curZone;
            int curIdx = 0;
            int leftCount = leftCards.size();
            int selectedLeft = TwoPaneFocusNav.clampIndex(getSelectedLeft.getAsInt(), leftCount);
            List<View> rightItems = collectFocusableViews(rightContainer);

            if (helpBtn != null && cur == helpBtn) {
                curZone = TwoPaneFocusNav.Zone.HELP;
            } else if (cur == backBtn) {
                curZone = TwoPaneFocusNav.Zone.BACK;
            } else if (leftCards.indexOf(cur) >= 0) {
                curZone = TwoPaneFocusNav.Zone.LEFT_CARD;
                curIdx = leftCards.indexOf(cur);
            } else {
                int signOutRow = -1;
                if (signOutByRow != null) {
                    for (Map.Entry<Integer, View> e : signOutByRow.entrySet()) {
                        if (e.getValue() == cur) { signOutRow = e.getKey(); break; }
                    }
                }
                if (signOutRow >= 0) {
                    curZone = TwoPaneFocusNav.Zone.SIGN_OUT;
                    curIdx = signOutRow;
                } else if (isDescendantOf(cur, rightContainer)) {
                    if ((navKey == TwoPaneFocusNav.Key.LEFT || navKey == TwoPaneFocusNav.Key.RIGHT)
                            && cur != null && cur.getParent() instanceof LinearLayout) {
                        LinearLayout parentRow = (LinearLayout) cur.getParent();
                        if (parentRow.getOrientation() == LinearLayout.HORIZONTAL && parentRow != rightContainer) {
                            List<View> siblings = collectFocusableViews(parentRow);
                            int si = siblings.indexOf(cur);
                            if (navKey == TwoPaneFocusNav.Key.RIGHT && si >= 0 && si + 1 < siblings.size()) {
                                siblings.get(si + 1).requestFocus();
                                return true;
                            }
                            if (navKey == TwoPaneFocusNav.Key.LEFT && si > 0) {
                                siblings.get(si - 1).requestFocus();
                                return true;
                            }
                        }
                    }
                    curZone = TwoPaneFocusNav.Zone.RIGHT_ITEM;
                    curIdx = Math.max(0, rightItems.indexOf(cur));
                } else {
                    if (leftCount > 0 && leftCards.get(selectedLeft).isAttachedToWindow()) {
                        if (scroll != null) scroll.scrollTo(0, 0);
                        leftCards.get(selectedLeft).requestFocus();
                    }
                    return true;
                }
            }

            boolean rowHasSignOut = (curZone == TwoPaneFocusNav.Zone.LEFT_CARD || curZone == TwoPaneFocusNav.Zone.SIGN_OUT)
                    && signOutByRow != null && signOutByRow.containsKey(curIdx);
            TwoPaneFocusNav.State st = new TwoPaneFocusNav.State(
                    curZone, curIdx, leftCount, selectedLeft, rightItems.size(),
                    helpBtn != null, rowHasSignOut, isRightRebuilding.getAsBoolean());
            TwoPaneFocusNav.Decision d = TwoPaneFocusNav.decide(st, navKey);
            if (!d.consume) return false;

            switch (d.targetZone) {
                case HELP:
                    if (helpBtn != null && helpBtn.isAttachedToWindow()) {
                        if (scroll != null) scroll.scrollTo(0, 0);
                        helpBtn.requestFocus();
                    }
                    break;
                case LEFT_CARD:
                    if (d.targetIndex >= 0 && d.targetIndex < leftCount) {
                        View target = leftCards.get(d.targetIndex);
                        if (target.isAttachedToWindow()) {
                            selectLeftDebounced.accept(d.targetIndex);
                            if (leftScroll != null && leftScroll.getHeight() > 0 && leftScroll.getChildCount() > 0) {
                                int vh = leftScroll.getHeight() - leftScroll.getPaddingTop() - leftScroll.getPaddingBottom();
                                int ch = leftScroll.getChildAt(0).getHeight();
                                int ty = AiApiPage.computeTvLeftScrollY(leftScroll.getScrollY(), vh, ch, target.getTop(), target.getBottom());
                                if (ty != leftScroll.getScrollY()) leftScroll.scrollTo(0, ty);
                            }
                            if (scroll != null) scroll.scrollTo(0, 0);
                            target.requestFocus();
                        }
                    }
                    break;
                case SIGN_OUT:
                    if (signOutByRow != null) {
                        View so = signOutByRow.get(d.targetIndex);
                        if (so != null && so.isAttachedToWindow()) {
                            if (scroll != null) scroll.scrollTo(0, 0);
                            so.requestFocus();
                        }
                    }
                    break;
                case RIGHT_ITEM:
                    if (d.flushRightBeforeFocus) {
                        flushRightNow.run();
                        rightItems = collectFocusableViews(rightContainer);
                    }
                    if (!rightItems.isEmpty()) {
                        int ti = TwoPaneFocusNav.clampIndex(d.targetIndex, rightItems.size());
                        View rt = rightItems.get(ti);
                        if (rt != null && rt.isAttachedToWindow()) rt.requestFocus();
                    }
                    break;
                case BACK:
                    if (backBtn != null && backBtn.isAttachedToWindow()) {
                        backBtn.requestFocus();
                        if (scroll != null) {
                            scroll.post(() -> {
                                if (scroll != null && scroll.getChildCount() > 0 && backBtn.isFocused()) {
                                    int vh = scroll.getHeight() - scroll.getPaddingTop() - scroll.getPaddingBottom();
                                    int maxScroll = Math.max(0, scroll.getChildAt(0).getHeight() - vh);
                                    scroll.smoothScrollTo(0, maxScroll);
                                }
                            });
                        }
                    }
                    break;
            }
            syncBar.run();
            return true;
        };
    }

    void compactTvSettingRow(LinearLayout row) {
        if (row == null) return;
        row.setPadding(dp(16), dp(TV_AI_ROW_PAD_V_DP), dp(16), dp(TV_AI_ROW_PAD_V_DP));
        if (row.getChildCount() >= 1 && row.getChildAt(0) instanceof TextView) {
            ((TextView) row.getChildAt(0)).setTextSize(TV_AI_ROW_TITLE_SP);
        }
        if (row.getChildCount() >= 2 && row.getChildAt(1) instanceof TextView) {
            ((TextView) row.getChildAt(1)).setTextSize(TV_AI_ROW_VALUE_SP);
        }
    }

    static void wireLastFocusableDown(ViewGroup container, int targetDownId) {
        if (container == null || targetDownId == View.NO_ID) return;
        View last = findLastFocusable(container);
        if (last != null) last.setNextFocusDownId(targetDownId);
    }

    private static View findLastFocusable(ViewGroup container) {
        if (container == null || container.getDescendantFocusability() == ViewGroup.FOCUS_BLOCK_DESCENDANTS) return null;
        for (int i = container.getChildCount() - 1; i >= 0; i--) {
            View child = container.getChildAt(i);
            if (child.getVisibility() != View.VISIBLE) continue;
            if (child.isFocusable()) return child;
            if (child instanceof ViewGroup) {
                View inner = findLastFocusable((ViewGroup) child);
                if (inner != null) return inner;
            }
        }
        return null;
    }
    private FrameLayout root;
    private FrameLayout onboardingOverlay;
    private KeyTrap onboardingKeyTrap;
    KeyTrap pageKeyHandler;
    private CaptionView preview;
    private CaptionView subPreview;
    private LinearLayout previewDock;
    private int previewGen;
    private View.OnLayoutChangeListener previewLayoutListener;
    private boolean previewSubPage;
    volatile boolean pinPolling;
    volatile int pinPollGen;
    private boolean lastSingleColPhone;
    Runnable pageRebuilder;
    private String lastMainFocus = "hero";
    final Map<String, Integer> savedPageScrollY = new HashMap<>();
    int pendingRestoreScrollY = -1;
    private boolean activityResumed;
    private boolean showedStartupOverlayThisLaunch;
    private Runnable updateModalInstallerOpened;
    private java.util.function.IntConsumer updateModalErrorHandler;
    private Runnable updateModalConfigRefresher;
    private static java.lang.ref.WeakReference<MainActivity> activeInstance;

    static MainActivity foregroundActivity() {
        MainActivity a = activeInstance != null ? activeInstance.get() : null;
        if (a != null && a.activityResumed && !a.isFinishing() && !a.isDestroyed()) {
            return a;
        }
        return null;
    }

    static void notifyUpdateError(int msgRes) {
        MainActivity a = activeInstance != null ? activeInstance.get() : null;
        if (a != null) a.ui(() -> a.onUpdateError(msgRes));
    }

    static void notifyUpdateInstallerOpened() {
        MainActivity a = activeInstance != null ? activeInstance.get() : null;
        if (a != null) a.ui(() -> {
            if (a.updateModalInstallerOpened != null) a.updateModalInstallerOpened.run();
        });
    }

    private void onUpdateError(int msgRes) {
        say(getString(msgRes), false);
        if (updateModalErrorHandler != null) {
            updateModalErrorHandler.accept(msgRes);
        }
    }

    /** Narrow portrait phone screen where 2-column QR layouts would squash the QR and URL. */
    static boolean isNarrowScreen(int screenWidthDp) {
        return screenWidthDp > 0 && screenWidthDp < 600;
    }

    boolean isNarrowScreen() {
        return isNarrowScreen(getResources().getConfiguration().screenWidthDp);
    }

    /** True only on portrait phones (<600dp and not TV); TV and >=600dp tablets/landscape stay 2-column. */
    static boolean useSingleColumnPhone(boolean isTv, int screenWidthDp) {
        return !isTv && isNarrowScreen(screenWidthDp);
    }

    boolean useSingleColumnPhone() {
        return useSingleColumnPhone(CaptionService.isTelevision(this),
                getResources().getConfiguration().screenWidthDp);
    }

    static int pageHorizontalPaddingDp(boolean isTv, int screenWidthDp) {
        return useSingleColumnPhone(isTv, screenWidthDp) ? 16 : 56;
    }

    /** Responsive width for centered overlay dialogs (language picker, welcome, What's New). */
    static int centerPanelWidth(int screenWidthPx, int maxPanelPx, int minPanelPx, int marginPx) {
        return Math.min(maxPanelPx, Math.max(minPanelPx, screenWidthPx - marginPx));
    }

    private int centerPanelWidth() {
        return centerPanelWidth(
                getResources().getDisplayMetrics().widthPixels,
                dp(CENTER_PANEL_DP),
                dp(280),
                dp(32));
    }

    String deviceLoc() {
        return getString(CaptionService.isTelevision(this) ? R.string.device_loc_tv : R.string.device_loc_mobile);
    }

    int loginOnDeviceRes() {
        return CaptionService.isTelevision(this) ? R.string.plat_login_tv : R.string.plat_login_device;
    }

    int enterOnDeviceRes() {
        return CaptionService.isTelevision(this) ? R.string.ai_input_tv : R.string.ai_input_device;
    }

    @Override protected void attachBaseContext(Context base) {
        super.attachBaseContext(Lang.wrap(base));
    }

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        activeInstance = new java.lang.ref.WeakReference<>(this);
        adbSetup = new AdbSetup(this);
        prefs = getSharedPreferences("emby", MODE_PRIVATE);
        String device = prefs.getString("device", null);
        if (device == null) prefs.edit().putString("device", device = UUID.randomUUID().toString()).apply();
        emby = new Emby(device);
        emby.base = prefs.getString("base", null);
        emby.token = PlatformConfig.token(prefs, "emby");
        emby.userId = prefs.getString("user", null);

        worker.execute(() -> {
            CaptionService.clear(this);
            if (Updater.due(this)) {
                Updater.Check res = Updater.check(this);
                if (res == Updater.Check.NEWER) {
                    String mode = Updater.mode(this);
                    if (Updater.MODE_AUTO_UPDATE.equals(mode)) {
                        Updater.Release rel = Updater.available(this);
                        if (rel != null) {
                            try { Updater.install(this, rel, pct -> {}); } catch (Exception ignored) {}
                        }
                    } else if (Updater.MODE_AUTO_CHECK.equals(mode)) {
                        ui(() -> {
                            refreshMainAboutBadgeIfOnMain();
                            maybeAutoPromptUpdate(true);
                        });
                    }
                }
            }
        });

        page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        int hPad = dp(pageHorizontalPaddingDp(CaptionService.isTelevision(this),
                getResources().getConfiguration().screenWidthDp));
        page.setPadding(hPad, dp(26), hPad, dp(26));
        scroll = new PageScrollView(this);
        scroll.setBackgroundColor(GlassUi.BG);
        scroll.setFillViewport(true);
        scroll.addView(page);
        root = new FrameLayout(this);
        root.setBackgroundColor(GlassUi.BG);
        root.addView(scroll);
        setContentView(root);
        Lang.installTextLocaleTree(root, Lang.uiLocale(this));

        if (OnboardingFlow.shouldShow(this)) {
            showedStartupOverlayThisLaunch = true;
            openOnboardingFlow();
        } else {
            showMain();
            if (Updater.shouldShowWhatsNew(this)) {
                showedStartupOverlayThisLaunch = true;
                showWhatsNewOverlay();
            } else {
                maybeAutoPromptUpdate(false);
            }
        }
    }

    @Override protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        // Re-entering from launcher/home/adb keeps the current page and any unsaved user input intact.
    }

    @Override protected void onResume() {
        super.onResume();
        activeInstance = new java.lang.ref.WeakReference<>(this);
        activityResumed = true;
        if (OnboardingFlow.shouldShow(this) && onboardingOverlay == null) {
            showedStartupOverlayThisLaunch = true;
            openOnboardingFlow();
            return;
        }
        if (missingPermissions().isEmpty() && prefs.getBoolean("on", true)) CaptionService.wake(this);
        else CaptionService.shutdown(this);
        String returnedPermTag = pendingPermReturnTag;
        pendingPermReturnTag = null;
        boolean returnedFromBattery = batterySettingsLaunchedAtMs > 0L;
        if (returnedFromBattery) batterySettingsLaunchedAtMs = 0L;
        if (onPermissionsPage) {
            refreshPermissionsInPlaceIfChanged();
            if (returnedPermTag != null && page != null) {
                View v = page.findViewWithTag(returnedPermTag);
                if (v != null && v.isFocusable()) v.requestFocus();
            }
            permissionsPage.startPermissionsPoller();
        }
        // --- Step 2: Local video prototype (re-check All Files Access on return from Settings) ---
        if (pendingManageStorageCheck) {
            pendingManageStorageCheck = false;
            boolean granted = LocalVideo.hasManageStoragePermission(this);
            prefs.edit().putBoolean(LocalVideo.PREF_SIDECAR, granted).apply();
            if (granted) LocalVideo.invalidateScanCache();
            if (onOtherPlayersPane) {
                syncOtherLocalSwitchesInPlace();
                focusOtherRow("other_local_sidecar");
            }
            if (!sidecarAdbDeclinedThisAttempt && Build.VERSION.SDK_INT >= 30) {
                SidecarReturnAction action = resolveSidecarReturnAction(granted, platformsPage.isFireTvAllFilesAccess(), false);
                if (action == SidecarReturnAction.SHOW_ADB_FALLBACK) {
                    platformsPage.showSidecarAdbFallbackDialog();
                } else if (action == SidecarReturnAction.SHOW_FIND_APP_RETRY) {
                    platformsPage.showSidecarFindAppDialog();
                }
            }
        } else if (onOtherPlayersPane) {
            syncOtherLocalSwitchesInPlace();
        }
        // --- End Step 2 ---
    }

    @Override public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        // --- Step 2: Local video prototype ---
        boolean granted = grantResults != null && grantResults.length > 0
                && grantResults[0] == PackageManager.PERMISSION_GRANTED;
        if (requestCode == REQ_LOCAL_VIDEO_PERM) {
            boolean fullGranted = granted && LocalVideo.hasVideoPermission(this);
            prefs.edit().putBoolean(LocalVideo.PREF_EMBEDDED, fullGranted).apply();
            if (!fullGranted && LocalVideo.hasPartialVideoPermission(this)) {
                Lang.showDialog(this, new AlertDialog.Builder(this)
                        .setTitle(R.string.local_sub_embedded_title)
                        .setMessage(R.string.local_sub_partial_video_msg)
                        .setPositiveButton(R.string.local_sub_open_settings, (d, w) -> {
                            try {
                                startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                        Uri.parse("package:" + getPackageName())));
                            } catch (Exception ignored) {}
                        })
                        .setNegativeButton(R.string.btn_cancel, null));
            }
            if (onOtherPlayersPane) {
                syncOtherLocalSwitchesInPlace();
                focusOtherRow("other_local_embedded");
            } else {
                showPlatforms("other", false, "other_local_embedded");
            }
        } else if (requestCode == REQ_LOCAL_SIDECAR_PERM) {
            prefs.edit().putBoolean(LocalVideo.PREF_SIDECAR, granted).apply();
            if (granted) LocalVideo.invalidateScanCache();
            if (onOtherPlayersPane) {
                syncOtherLocalSwitchesInPlace();
                focusOtherRow("other_local_sidecar");
            } else {
                showPlatforms("other", false, "other_local_sidecar");
            }
        }
        // --- End Step 2 ---
    }

    @Override public void onConfigurationChanged(Configuration newConfig) {
        super.onConfigurationChanged(newConfig);
        boolean nowSingleCol = useSingleColumnPhone(CaptionService.isTelevision(this), newConfig.screenWidthDp);
        if (page != null) {
            int hPad = dp(pageHorizontalPaddingDp(CaptionService.isTelevision(this), newConfig.screenWidthDp));
            page.setPadding(hPad, dp(26), hPad, dp(26));
        }
        if (nowSingleCol != lastSingleColPhone && pageRebuilder != null) {
            View focused = getCurrentFocus();
            Object focusTag = focused != null ? focused.getTag() : null;
            List<String> savedInputs = new ArrayList<>();
            collectEditTexts(page, savedInputs);
            lastSingleColPhone = nowSingleCol;
            Runnable rebuild = pageRebuilder;
            rebuild.run();
            restoreEditTexts(page, savedInputs, new int[]{0});
            if (focusTag != null && page != null) {
                View target = page.findViewWithTag(focusTag);
                if (target != null) target.requestFocus();
            }
            if (updateModalConfigRefresher != null) updateModalConfigRefresher.run();
            return;
        }
        lastSingleColPhone = nowSingleCol;
        if (updateModalConfigRefresher != null) updateModalConfigRefresher.run();
        if (preview != null || subPreview != null || previewDock != null) {
            final boolean sub = previewSubPage;
            root.post(() -> {
                if (preview != null || subPreview != null || previewDock != null) {
                    sample(sub);
                }
            });
        }
    }

    private static void collectEditTexts(View root, List<String> out) {
        if (root instanceof EditText) {
            CharSequence cs = ((EditText) root).getText();
            out.add(cs == null ? "" : cs.toString());
        } else if (root instanceof ViewGroup) {
            ViewGroup vg = (ViewGroup) root;
            for (int i = 0; i < vg.getChildCount(); i++) collectEditTexts(vg.getChildAt(i), out);
        }
    }

    private static void restoreEditTexts(View root, List<String> saved, int[] idx) {
        if (idx[0] >= saved.size()) return;
        if (root instanceof EditText) {
            String val = saved.get(idx[0]++);
            if (val != null && !val.isEmpty()) ((EditText) root).setText(val);
        } else if (root instanceof ViewGroup) {
            ViewGroup vg = (ViewGroup) root;
            for (int i = 0; i < vg.getChildCount(); i++) restoreEditTexts(vg.getChildAt(i), saved, idx);
        }
    }

    @Override protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == AdbSetup.VPN_REQUEST && adbSetup != null) {
            adbSetup.onVpnResult(resultCode == RESULT_OK);
        }
    }

    @Override public boolean dispatchKeyEvent(KeyEvent event) {
        int code = event.getKeyCode();
        if (code == KeyEvent.KEYCODE_VOLUME_UP || code == KeyEvent.KEYCODE_VOLUME_DOWN
                || code == KeyEvent.KEYCODE_VOLUME_MUTE) {
            return super.dispatchKeyEvent(event);
        }
        if (onboardingKeyTrap != null && onboardingKeyTrap.handle(event)) return true;
        if (pageKeyHandler != null && pageKeyHandler.handle(event)) return true;
        return super.dispatchKeyEvent(event);
    }

    @Override protected void onPause() {
        activityResumed = false;
        stopPermissionsPoller();
        super.onPause();
    }

    @Override protected void onStop() {
        stopPermissionsPoller();
        super.onStop();
        if (keyPage != null && !keepKeyPageInBackground) closeKeyPage();
    }

    @Override protected void onDestroy() {
        stopPermissionsPoller();
        closeKeyPage();
        worker.shutdownNow();
        super.onDestroy();
    }

    @Override public void onBackPressed() {
        if (onboardingKeyTrap != null) return;
        if (back != null) back.run();
        else super.onBackPressed();
    }

    // =========================================================================
    // 0. Onboarding: Exact Glass Pro Launcher 2-Step Non-Skippable Flow
    // =========================================================================

    private void openOnboardingFlow() {
        if (OnboardingFlow.isPendingWelcome(this)) showOnboardingWelcome();
        else showLanguageCard(true);
    }

    private void clearOnboardingOverlay() {
        onboardingKeyTrap = null;
        updateModalInstallerOpened = null;
        updateModalErrorHandler = null;
        updateModalConfigRefresher = null;
        if (onboardingOverlay != null) {
            root.removeView(onboardingOverlay);
            onboardingOverlay = null;
        }
        scroll.setAlpha(1f);
        scroll.setDescendantFocusability(ViewGroup.FOCUS_AFTER_DESCENDANTS);
    }

    static int modalCardHorizontalPaddingDp(boolean narrow) {
        return narrow ? 22 : 36;
    }

    /** Centered 640dp frosted language picker shared by fresh-install onboarding (non-skippable) and in-app Language setting (Back returns). */
    private void showLanguageCard(boolean onboarding) {
        final String currentTag = Lang.get(this);
        final int count = Lang.LANGUAGES.length;
        String[] codes = new String[count];
        String[] labels = new String[count];
        Locale[] pillLocales = new Locale[count];
        for (int i = 0; i < count; i++) {
            codes[i] = Lang.LANGUAGES[i][0];
            labels[i] = Lang.LANGUAGES[i][1];
            pillLocales[i] = Lang.localeFor(codes[i]);
        }
        showFrostedLangPicker(
                onboarding ? OnboardingFlow.title() : getString(R.string.choose_language),
                onboarding ? "Choose your language" : OnboardingFlow.greetings().getOrDefault(currentTag, "Choose your language"),
                codes,
                labels,
                pillLocales,
                onboarding ? null : currentTag,
                onboarding,
                OnboardingFlow.greetings(),
                chosen -> {
                    Lang.set(MainActivity.this, chosen);
                    if (onboarding) {
                        Lang.initMainSubtitleLangIfUnset(prefs, chosen);
                        OnboardingFlow.markLanguagePicked(MainActivity.this);
                    } else {
                        clearOnboardingOverlay();
                    }
                    root.post(this::recreate);
                },
                onboarding ? null : () -> {
                    clearOnboardingOverlay();
                    View restore = page.findViewWithTag(lastMainFocus);
                    if (restore != null) restore.requestFocus();
                }
        );
    }

    /** Reusable centered 640dp frosted 2-column language picker card (app language, main subtitle, secondary subtitle). */
    private void showFrostedLangPicker(
            String titleText,
            String initialSubtitle,
            String[] codes,
            String[] labels,
            Locale[] pillLocales,
            String currentCode,
            boolean onboarding,
            java.util.Map<String, String> dynamicSubtitles,
            Setter onChosen,
            Runnable onCancel) {
        clearOnboardingOverlay();
        scroll.setAlpha(0f);
        scroll.setDescendantFocusability(ViewGroup.FOCUS_BLOCK_DESCENDANTS);

        FrameLayout overlay = new FrameLayout(this);
        overlay.setBackgroundColor(GlassUi.BG);
        overlay.setClickable(true);
        overlay.setElevation(dp(100));

        final int panelW = centerPanelWidth();
        final int cardPadH = dp(isNarrowScreen() ? 20 : 36);
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setGravity(Gravity.CENTER_HORIZONTAL);
        card.setPadding(cardPadH, dp(28), cardPadH, dp(28));
        card.setBackground(GlassUi.rounded(this, GlassUi.CARD, GlassUi.CARD_BORDER, 24, 1));

        TextView title = new TextView(this);
        title.setText(titleText);
        title.setTextColor(Color.WHITE);
        title.setTextSize(26);
        title.setTypeface(null, Typeface.BOLD);
        title.setGravity(Gravity.CENTER);
        card.addView(title, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        TextView subtitle = new TextView(this);
        subtitle.setText(initialSubtitle);
        if (dynamicSubtitles != null) {
            Lang.setCustomTextLocale(subtitle, onboarding ? Locale.ENGLISH : Lang.localeFor(currentCode, Lang.uiLocale(this)));
        }
        subtitle.setTextColor(GlassUi.MUTED);
        subtitle.setTextSize(15);
        subtitle.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams subLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        subLp.topMargin = dp(6);
        subLp.bottomMargin = dp(22);
        card.addView(subtitle, subLp);

        final int count = codes.length;
        final TextView[] pillsArr = new TextView[count];

        final int focusTextColor = Color.WHITE;

        final int pillH = dp(44), gapX = dp(14), gapY = dp(10);
        final int pillW = Math.min(dp(244), Math.max(dp(110), (panelW - 2 * cardPadH - dp(20) - gapX) / 2));
        final int listPad = dp(4), rowStep = pillH + gapY;

        LinearLayout list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        list.setGravity(Gravity.CENTER_HORIZONTAL);
        list.setClipChildren(false);
        list.setClipToPadding(false);
        list.setPadding(0, listPad, 0, listPad);

        for (int i = 0; i < count; i += 2) {
            LinearLayout pairRow = new LinearLayout(this);
            pairRow.setOrientation(LinearLayout.HORIZONTAL);
            pairRow.setGravity(Gravity.CENTER);
            pairRow.setClipChildren(false);
            pairRow.setClipToPadding(false);
            pairRow.setPadding(dp(10), 0, dp(10), 0);
            LinearLayout.LayoutParams rLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            if (i > 0) rLp.topMargin = gapY;

            for (int col = 0; col < 2; col++) {
                int idx = i + col;
                LinearLayout.LayoutParams pLp = new LinearLayout.LayoutParams(pillW, pillH);
                if (col == 1) pLp.leftMargin = gapX;
                if (idx >= count) {
                    pairRow.addView(new View(this), pLp);
                    continue;
                }
                TextView pill = new TextView(this);
                if (pillLocales != null && idx < pillLocales.length && pillLocales[idx] != null) {
                    Lang.setCustomTextLocale(pill, pillLocales[idx]);
                }
                boolean isCur = !onboarding && currentCode != null && codes[idx].equals(currentCode);
                pill.setText((isCur ? "✓  " : "") + labels[idx]);
                pill.setGravity(Gravity.CENTER);
                pill.setPadding(dp(10), 0, dp(10), 0);
                pill.setTextSize(15);
                pill.setSingleLine(true);
                pill.setEllipsize(TextUtils.TruncateAt.END);
                pill.setBackground(pillBg(onboarding, false));
                pill.setTextColor(Color.WHITE);
                pillsArr[idx] = pill;
                pairRow.addView(pill, pLp);
            }
            list.addView(pairRow, rLp);
        }

        final int rows = (count + 1) / 2;
        int room = dp(getResources().getConfiguration().screenHeightDp - PICKER_CHROME_DP) - pillH / 2;
        int whole = Math.max(2, Math.min(PICKER_ROWS, room / Math.max(1, rowStep)));
        final int listH = 2 * listPad + (rows > whole ? whole * rowStep + pillH / 2 - listPad : rows * rowStep - gapY);

        final ScrollView langScroll = new ScrollView(this);
        langScroll.setFocusable(false);
        langScroll.setVerticalScrollBarEnabled(false);
        langScroll.setOverScrollMode(View.OVER_SCROLL_NEVER);
        langScroll.addView(list, new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        card.addView(langScroll, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, listH));

        int initSel = -1;
        if (!onboarding) {
            initSel = 0;
            if (currentCode != null) {
                for (int i = 0; i < count; i++) {
                    if (codes[i].equals(currentCode)) { initSel = i; break; }
                }
            }
        }
        final int[] sel = {initSel}; // onboarding requires D-pad movement before OK can confirm
        final int[] prevSel = {-1};
        final boolean[] pickerReady = {false};
        final Runnable renderSel = () -> {
            if (sel[0] >= 0 && pickerReady[0]) {
                int targetY = langPickerScrollY(sel[0], rows, listPad, pillH, gapY, listH, langScroll.getScrollY(), false);
                langScroll.smoothScrollTo(0, targetY);
            }
            int oldIdx = prevSel[0];
            int newIdx = sel[0];
            prevSel[0] = newIdx;
            if (oldIdx >= 0 && oldIdx < count && oldIdx != newIdx) {
                TextView p = pillsArr[oldIdx];
                p.setBackground(pillBg(onboarding, false));
                p.setTextColor(Color.WHITE);
                p.setTypeface(null, Typeface.NORMAL);
                p.animate().scaleX(1f).scaleY(1f).setDuration(120).start();
            }
            if (newIdx >= 0 && newIdx < count) {
                TextView p = pillsArr[newIdx];
                p.setBackground(pillBg(onboarding, true));
                p.setTextColor(focusTextColor);
                p.setTypeface(null, Typeface.BOLD);
                p.animate().scaleX(1.05f).scaleY(1.05f).setDuration(120).start();
                if (dynamicSubtitles != null) {
                    String g = dynamicSubtitles.get(codes[newIdx]);
                    Locale subLoc = Lang.localeFor(codes[newIdx], Lang.uiLocale(MainActivity.this));
                    if (g != null && !g.contentEquals(subtitle.getText())) {
                        subtitle.animate().alpha(0f).setDuration(80).withEndAction(() -> {
                            Lang.setCustomTextLocale(subtitle, subLoc);
                            subtitle.setText(g);
                            subtitle.animate().alpha(1f).setDuration(140).start();
                        }).start();
                    }
                }
            }
        };

        final Runnable confirm = () -> {
            if (sel[0] < 0 || sel[0] >= count) return;
            String chosen = codes[sel[0]];
            onboardingKeyTrap = null;
            if (onChosen != null) onChosen.set(chosen);
        };

        for (int i = 0; i < count; i++) {
            final int idx = i;
            pillsArr[i].setOnClickListener(v -> {
                sel[0] = idx;
                confirm.run();
            });
        }

        onboardingKeyTrap = ev -> {
            int code = ev.getKeyCode();
            if (ev.getAction() != KeyEvent.ACTION_DOWN) return true;
            if (sel[0] < 0) {
                if (code == KeyEvent.KEYCODE_DPAD_RIGHT) {
                    sel[0] = count > 1 ? 1 : 0;
                    renderSel.run();
                } else if (code == KeyEvent.KEYCODE_DPAD_DOWN
                        || code == KeyEvent.KEYCODE_DPAD_LEFT
                        || code == KeyEvent.KEYCODE_DPAD_UP) {
                    sel[0] = 0;
                    renderSel.run();
                }
                return true;
            }
            if (code == KeyEvent.KEYCODE_DPAD_RIGHT) {
                if (sel[0] % 2 == 0 && sel[0] + 1 < count) { sel[0]++; renderSel.run(); }
                return true;
            }
            if (code == KeyEvent.KEYCODE_DPAD_LEFT) {
                if (sel[0] % 2 == 1) { sel[0]--; renderSel.run(); }
                return true;
            }
            if (code == KeyEvent.KEYCODE_DPAD_DOWN) {
                if (sel[0] + 2 < count) { sel[0] += 2; renderSel.run(); }
                else if (sel[0] == count - 2 && count % 2 == 1) { sel[0] = count - 1; renderSel.run(); }
                return true;
            }
            if (code == KeyEvent.KEYCODE_DPAD_UP) {
                if (sel[0] - 2 >= 0) { sel[0] -= 2; renderSel.run(); }
                return true;
            }
            if (code == KeyEvent.KEYCODE_DPAD_CENTER || code == KeyEvent.KEYCODE_ENTER
                    || code == KeyEvent.KEYCODE_NUMPAD_ENTER || code == KeyEvent.KEYCODE_BUTTON_A) {
                confirm.run();
                return true;
            }
            if (!onboarding && code == KeyEvent.KEYCODE_BACK) {
                if (onCancel != null) onCancel.run();
                else clearOnboardingOverlay();
                return true;
            }
            // Swallow BACK (during onboarding), MENU, and all other keys
            return true;
        };

        FrameLayout.LayoutParams cardLp = new FrameLayout.LayoutParams(
                panelW, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER);
        overlay.addView(card, cardLp);
        onboardingOverlay = overlay;
        root.addView(overlay, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        overlay.bringToFront();
        renderSel.run();
        pickerReady[0] = true;
        if (sel[0] >= 0) {
            final int initTargetY = langPickerScrollY(sel[0], rows, listPad, pillH, gapY, listH, 0, true);
            langScroll.post(() -> langScroll.scrollTo(0, initTargetY));
        }
    }

    /** Computes target ScrollView Y for the 2-column language picker (centered on initial open, peek-scrolling on D-pad move). */
    static int langPickerScrollY(int selIndex, int rows, int listPad, int pillH, int gapY,
            int listH, int currentScrollY, boolean initialOpen) {
        if (selIndex < 0 || rows <= 0 || listH <= 0) return 0;
        int rowStep = pillH + gapY;
        int contentH = 2 * listPad + rows * rowStep - gapY;
        int maxScroll = Math.max(0, contentH - listH);
        if (maxScroll == 0) return 0;
        int top = listPad + (selIndex / 2) * rowStep;
        int to;
        if (initialOpen) {
            to = top + pillH / 2 - listH / 2;
        } else {
            int peek = gapY + pillH / 2;
            to = Math.max(top + pillH + peek - listH, Math.min(top - peek, currentScrollY));
        }
        return Math.max(0, Math.min(to, maxScroll));
    }

    static String buildWelcomeText(String intro, String steps, String lastStep, String footer) {
        return intro + "\n\n" + steps + "\n\n" + lastStep + "\n\n" + footer;
    }

    /** Step 2: Centered 640dp dark glass Welcome panel (non-skippable on fresh install; replayable from About). */
    private void showOnboardingWelcome() {
        showOnboardingWelcome(false);
    }

    private void showOnboardingWelcome(boolean replayFromAbout) {
        clearOnboardingOverlay();
        scroll.setAlpha(0f);
        scroll.setDescendantFocusability(ViewGroup.FOCUS_BLOCK_DESCENDANTS);

        FrameLayout overlay = new FrameLayout(this);
        overlay.setBackgroundColor(GlassUi.BG);
        overlay.setClickable(true);
        overlay.setElevation(dp(100));

        final int cardPadH = dp(modalCardHorizontalPaddingDp(isNarrowScreen()));
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(cardPadH, dp(28), cardPadH, dp(28));
        card.setBackground(GlassUi.rounded(this, GlassUi.CARD, GlassUi.CARD_BORDER, 24, 1));

        TextView title = new TextView(this);
        title.setText(getString(R.string.welcome_title));
        title.setTextColor(Color.WHITE);
        title.setTextSize(24);
        title.setTypeface(null, Typeface.BOLD);
        card.addView(title, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        int bodyMaxH = Math.max(dp(160), dp(getResources().getConfiguration().screenHeightDp - CENTER_CHROME_DP));
        final ScrollView bodyScroll = new ScrollView(this);
        bodyScroll.setFocusable(false);
        bodyScroll.setVerticalScrollBarEnabled(false);
        bodyScroll.setOverScrollMode(View.OVER_SCROLL_NEVER);

        final TextView body = new TextView(this);
        String stepsKey = CaptionService.isTelevision(this) ? "welcome_body" : "welcome_body_mobile";
        String welcomeText = buildWelcomeText(
                LongText.get(this, "welcome_intro"),
                LongText.get(this, stepsKey),
                LongText.get(this, "welcome_last_step"),
                getString(R.string.welcome_footer));
        body.setText(ReleaseNotes.render(this, welcomeText));
        body.setTextColor(GlassUi.WELCOME_BODY_TEXT);
        body.setTextSize(16);
        body.setLineSpacing(dp(5), 1f);
        body.setPadding(0, dp(14), 0, dp(14));
        bodyScroll.addView(body, new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        LinearLayout.LayoutParams bslp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        bslp.topMargin = dp(6);
        card.addView(bodyScroll, bslp);

        final TextView scrollHint = new TextView(this);
        scrollHint.setText(getString(R.string.welcome_scroll_hint));
        scrollHint.setTextColor(GlassUi.WELCOME_SCROLL_HINT);
        scrollHint.setTextSize(13);
        scrollHint.setGravity(Gravity.CENTER);
        scrollHint.setVisibility(View.GONE);
        LinearLayout.LayoutParams shlp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        shlp.topMargin = dp(6);
        card.addView(scrollHint, shlp);

        final Runnable updateScrollHint = () -> {
            int remaining = body.getHeight() - bodyScroll.getHeight() - bodyScroll.getScrollY();
            scrollHint.setVisibility(remaining > dp(4) ? View.VISIBLE : View.GONE);
        };
        bodyScroll.setOnScrollChangeListener((v, sx, sy, osx, osy) -> updateScrollHint.run());
        bodyScroll.post(() -> {
            if (bodyScroll.getHeight() > bodyMaxH) {
                ViewGroup.LayoutParams lp = bodyScroll.getLayoutParams();
                lp.height = bodyMaxH;
                bodyScroll.setLayoutParams(lp);
                bodyScroll.post(updateScrollHint);
            } else {
                updateScrollHint.run();
            }
        });

        View div = new View(this);
        div.setBackgroundColor(GlassUi.CARD_BORDER);
        LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Math.max(1, dp(1)));
        dlp.topMargin = dp(14);
        dlp.bottomMargin = dp(16);
        card.addView(div, dlp);

        final android.graphics.drawable.Drawable btnIdle =
                GlassUi.rounded(this, 0xFF24262B, GlassUi.CARD_BORDER, 22, 1);
        final android.graphics.drawable.Drawable btnFocus =
                GlassUi.whiteGlassFocus(this, 22);

        final TextView startBtn = new TextView(this);
        startBtn.setText(getString(replayFromAbout ? R.string.adb_help_close : R.string.welcome_start));
        startBtn.setGravity(Gravity.CENTER);
        startBtn.setTextSize(16);
        startBtn.setTextColor(Color.WHITE);
        startBtn.setBackground(btnIdle);
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(48));
        card.addView(startBtn, blp);

        final boolean[] btnSelected = {replayFromAbout}; // fresh install requires D-pad before confirming
        final Runnable renderBtn = () -> {
            if (btnSelected[0]) {
                startBtn.setBackground(btnFocus);
                startBtn.setTextColor(Color.WHITE);
                startBtn.setTypeface(null, Typeface.BOLD);
            } else {
                startBtn.setBackground(btnIdle);
                startBtn.setTextColor(Color.WHITE);
                startBtn.setTypeface(null, Typeface.NORMAL);
            }
        };

        final Runnable finishWelcome = () -> {
            if (!replayFromAbout) {
                OnboardingFlow.markDone(MainActivity.this);
            }
            clearOnboardingOverlay();
            if (replayFromAbout) showAbout(ABOUT_GUIDE_FOCUS_TAG);
            else showMain();
        };

        startBtn.setOnClickListener(v -> finishWelcome.run());

        onboardingKeyTrap = ev -> {
            int code = ev.getKeyCode();
            if (ev.getAction() != KeyEvent.ACTION_DOWN) return true;
            if (replayFromAbout && code == KeyEvent.KEYCODE_BACK) {
                finishWelcome.run();
                return true;
            }
            if (code == KeyEvent.KEYCODE_DPAD_DOWN) {
                int maxScroll = Math.max(0, body.getHeight() - bodyScroll.getHeight());
                if (bodyScroll.getScrollY() < maxScroll) {
                    bodyScroll.smoothScrollBy(0, body.getLineHeight() * 4);
                } else if (!btnSelected[0]) {
                    btnSelected[0] = true;
                    renderBtn.run();
                }
                return true;
            }
            if (code == KeyEvent.KEYCODE_DPAD_UP) {
                if (btnSelected[0] && bodyScroll.getScrollY() > 0) {
                    btnSelected[0] = false;
                    renderBtn.run();
                } else if (bodyScroll.getScrollY() > 0) {
                    bodyScroll.smoothScrollBy(0, -body.getLineHeight() * 4);
                } else if (!btnSelected[0]) {
                    btnSelected[0] = true;
                    renderBtn.run();
                }
                return true;
            }
            if (code == KeyEvent.KEYCODE_DPAD_CENTER || code == KeyEvent.KEYCODE_ENTER
                    || code == KeyEvent.KEYCODE_NUMPAD_ENTER || code == KeyEvent.KEYCODE_BUTTON_A) {
                if (!btnSelected[0]) return true; // require D-pad before confirming on fresh install
                finishWelcome.run();
                return true;
            }
            // Swallow BACK (on fresh install), LEFT, RIGHT, MENU
            return true;
        };

        FrameLayout.LayoutParams cardLp = new FrameLayout.LayoutParams(
                centerPanelWidth(), ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER);
        overlay.addView(card, cardLp);
        onboardingOverlay = overlay;
        root.addView(overlay, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        overlay.bringToFront();
        renderBtn.run();
    }

    /**
     * Post-update What's New changelog modal: centered 640dp dark glass card matching the
     * Welcome overlay palette, smoothly fading out the entire main screen while visible.
     */
    private void showWhatsNewOverlay() {
        clearOnboardingOverlay();
        scroll.setDescendantFocusability(ViewGroup.FOCUS_BLOCK_DESCENDANTS);
        scroll.animate().alpha(0f).setDuration(220).start();

        final String curVer = Updater.currentVersion(this);

        FrameLayout overlay = new FrameLayout(this);
        overlay.setBackgroundColor(GlassUi.BG);
        overlay.setClickable(true);
        overlay.setElevation(dp(100));
        overlay.setAlpha(0f);

        final int cardPadH = dp(modalCardHorizontalPaddingDp(isNarrowScreen()));
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(cardPadH, dp(28), cardPadH, dp(28));
        card.setBackground(GlassUi.rounded(this, GlassUi.CARD, GlassUi.CARD_BORDER, 24, 1));

        TextView title = new TextView(this);
        title.setText(getString(R.string.whats_new_title, curVer));
        title.setTextColor(Color.WHITE);
        title.setTextSize(24);
        title.setTypeface(null, Typeface.BOLD);
        card.addView(title, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        int bodyMaxH = Math.max(dp(160), dp(getResources().getConfiguration().screenHeightDp - CENTER_CHROME_DP));
        final ScrollView bodyScroll = new ScrollView(this);
        bodyScroll.setFocusable(false);
        bodyScroll.setVerticalScrollBarEnabled(false);
        bodyScroll.setOverScrollMode(View.OVER_SCROLL_NEVER);

        final TextView body = new TextView(this);
        body.setTextColor(GlassUi.WELCOME_BODY_TEXT);
        body.setTextSize(16);
        body.setLineSpacing(dp(5), 1f);
        body.setPadding(0, dp(14), 0, dp(14));

        String cached = Updater.savedChangelogForCurrent(this);
        if (cached != null) {
            Lang.setCustomTextLocale(body, Locale.ENGLISH);
            body.setText(ReleaseNotes.render(this, cached));
        } else {
            Lang.applyTextLocale(body, Lang.uiLocale(this));
            body.setText(getString(R.string.whats_new_loading));
            worker.execute(() -> {
                String fetched = Updater.fetchNotesForVersion(MainActivity.this, curVer);
                ui(() -> {
                    if (onboardingOverlay != overlay) return;
                    if (fetched != null && !fetched.isEmpty()) {
                        Lang.setCustomTextLocale(body, Locale.ENGLISH);
                        body.setText(ReleaseNotes.render(MainActivity.this, fetched));
                    } else {
                        Lang.applyTextLocale(body, Lang.uiLocale(MainActivity.this));
                        body.setText(getString(R.string.whats_new_fallback));
                    }
                    bodyScroll.post(() -> {
                        if (bodyScroll.getHeight() > bodyMaxH) {
                            ViewGroup.LayoutParams lp = bodyScroll.getLayoutParams();
                            lp.height = bodyMaxH;
                            bodyScroll.setLayoutParams(lp);
                        }
                    });
                });
            });
        }

        bodyScroll.addView(body, new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        LinearLayout.LayoutParams bslp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        bslp.topMargin = dp(6);
        card.addView(bodyScroll, bslp);
        bodyScroll.post(() -> {
            if (bodyScroll.getHeight() > bodyMaxH) {
                ViewGroup.LayoutParams lp = bodyScroll.getLayoutParams();
                lp.height = bodyMaxH;
                bodyScroll.setLayoutParams(lp);
            }
        });

        View div = new View(this);
        div.setBackgroundColor(GlassUi.CARD_BORDER);
        LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Math.max(1, dp(1)));
        dlp.topMargin = dp(14);
        dlp.bottomMargin = dp(16);
        card.addView(div, dlp);

        android.graphics.drawable.Drawable btnFocus =
                GlassUi.whiteGlassFocus(this, 22);

        TextView okBtn = new TextView(this);
        okBtn.setText(getString(R.string.whats_new_ok));
        okBtn.setGravity(Gravity.CENTER);
        okBtn.setTextSize(16);
        okBtn.setTypeface(null, Typeface.BOLD);
        okBtn.setTextColor(Color.WHITE);
        okBtn.setBackground(btnFocus);
        card.addView(okBtn, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(48)));

        final Runnable dismiss = () -> {
            Updater.markCurrentVersionSeen(MainActivity.this);
            onboardingKeyTrap = null;
            overlay.animate().alpha(0f).setDuration(200).withEndAction(() -> {
                clearOnboardingOverlay();
                scroll.setAlpha(0f);
                scroll.animate().alpha(1f).setDuration(220).start();
                View restore = page.findViewWithTag(lastMainFocus);
                if (restore != null) restore.requestFocus();
            }).start();
        };

        okBtn.setOnClickListener(v -> dismiss.run());

        onboardingKeyTrap = ev -> {
            int code = ev.getKeyCode();
            if (ev.getAction() != KeyEvent.ACTION_DOWN) return true;
            if (code == KeyEvent.KEYCODE_DPAD_DOWN) {
                bodyScroll.smoothScrollBy(0, body.getLineHeight() * 4);
                return true;
            }
            if (code == KeyEvent.KEYCODE_DPAD_UP) {
                bodyScroll.smoothScrollBy(0, -body.getLineHeight() * 4);
                return true;
            }
            if (code == KeyEvent.KEYCODE_DPAD_CENTER || code == KeyEvent.KEYCODE_ENTER
                    || code == KeyEvent.KEYCODE_NUMPAD_ENTER || code == KeyEvent.KEYCODE_BUTTON_A
                    || code == KeyEvent.KEYCODE_BACK) {
                dismiss.run();
                return true;
            }
            return true;
        };

        FrameLayout.LayoutParams cardLp = new FrameLayout.LayoutParams(
                centerPanelWidth(), ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER);
        overlay.addView(card, cardLp);
        onboardingOverlay = overlay;
        root.addView(overlay, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        overlay.bringToFront();
        overlay.animate().alpha(1f).setDuration(240).start();
    }

    private android.graphics.drawable.Drawable pillBg(boolean onboarding, boolean focused) {
        return focused
                ? GlassUi.whiteGlassFocus(this, 22)
                : GlassUi.rounded(this, 0xFF24262B, GlassUi.CARD_BORDER, 22, 1);
    }

    // =========================================================================
    // Main Screen (Exact 1 -> 8 Order)
    // =========================================================================

    List<String> missingPermissions() {
        List<String> miss = new ArrayList<>();
        if (!Settings.canDrawOverlays(this)) miss.add(getString(R.string.perm_overlay));
        String listeners = Settings.Secure.getString(getContentResolver(), "enabled_notification_listeners");
        if (listeners == null || !listeners.contains(getPackageName() + "/")) miss.add(getString(R.string.perm_notif));
        if (!Front.allowed(this)) miss.add(getString(R.string.perm_usage));
        return miss;
    }

    void showMain() {
        start(getString(R.string.app_name), null);
        List<String> missing = missingPermissions();
        boolean ready = missing.isEmpty();
        if (ready && prefs.getBoolean("on", true)) CaptionService.wake(this);
        else CaptionService.shutdown(this);

        // 1. Compact Prominent Floating Subtitles Toggle Card (no CC badge, balanced height)
        LinearLayout hero = new LinearLayout(this);
        hero.setOrientation(LinearLayout.HORIZONTAL);
        hero.setGravity(Gravity.CENTER_VERTICAL);
        hero.setFocusable(true);
        hero.setClickable(true);
        hero.setBackground(GlassUi.defaultCard(this));
        hero.setPadding(dp(20), dp(16), dp(20), dp(16));
        hero.setTag("hero");

        LinearLayout heroText = new LinearLayout(this);
        heroText.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams htp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        htp.rightMargin = dp(16);

        TextView heroTitle = new TextView(this);
        heroTitle.setText(getString(R.string.hero_title));
        heroTitle.setTextSize(19);
        heroTitle.setTypeface(Typeface.DEFAULT_BOLD);
        heroTitle.setTextColor(ready ? Color.WHITE : GlassUi.MUTED);
        heroText.addView(heroTitle);

        TextView heroDesc = new TextView(this);
        heroDesc.setText(getString(R.string.hero_desc));
        heroDesc.setTextSize(13.5f);
        heroDesc.setTextColor(GlassUi.MUTED);
        LinearLayout.LayoutParams hdp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        hdp.topMargin = dp(2);
        heroText.addView(heroDesc, hdp);

        if (!ready) {
            TextView warn = new TextView(this);
            warn.setText(getString(R.string.perm_missing_prefix) + String.join(getString(R.string.perm_list_sep), missing));
            warn.setTextSize(13.5f);
            warn.setTextColor(GlassUi.RED_TEXT);
            LinearLayout.LayoutParams wp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            wp.topMargin = dp(4);
            heroText.addView(warn, wp);

            TextView hint = new TextView(this);
            hint.setText(getString(R.string.perm_tap_hint));
            hint.setTextSize(13);
            hint.setTextColor(0xFF64D2FF);
            heroText.addView(hint);
        }
        hero.addView(heroText, htp);

        GlassUi.IosSwitch sw = new GlassUi.IosSwitch(this);
        boolean isOn = ready && prefs.getBoolean("on", true);
        sw.setState(isOn, ready);
        hero.addView(sw);

        hero.setOnClickListener(v -> {
            lastMainFocus = "hero";
            if (!ready) {
                permissionsOrigin = PermissionsOrigin.MAIN;
                showPermissions();
                return;
            }
            boolean now = !prefs.getBoolean("on", true);
            prefs.edit().putBoolean("on", now).commit();
            sw.setState(now, true);
            if (now) CaptionService.wake(this);
            else CaptionService.shutdown(this);
        });
        page.addView(hero, row(10));

        // 2. Main Subtitle
        String mainSummary = subLangName(Lang.mainSubtitleLang(prefs))
                + " · " + posName(prefs.getString("main_pos", "bottom"))
                + " · " + CaptionView.mainScale(prefs) + "%";
        LinearLayout rMain = GlassUi.settingRow(this, getString(R.string.menu_main_sub), mainSummary, v -> {
            lastMainFocus = "main_sub";
            showMainSub();
        });
        rMain.setTag("main_sub");
        page.addView(rMain, row(8));

        // 3. Secondary Subtitle
        String subLang = prefs.getString("sub_lang", "off");
        String subSummary = "off".equals(subLang)
                ? getString(R.string.lang_off)
                : subLangName(subLang) + " · " + posName(prefs.getString("sub_pos", "follow"))
                + " · " + CaptionView.subScale(prefs) + "%";
        LinearLayout rSub = GlassUi.settingRow(this, getString(R.string.menu_sub_sub), subSummary, v -> {
            lastMainFocus = "sub_sub";
            showSubSub();
        });
        rSub.setTag("sub_sub");
        page.addView(rSub, row(8));

        // 4. Subtitle Source
        LinearLayout rSrc = GlassUi.settingRow(this, getString(R.string.menu_source), srcModeName(prefs.getString("src_mode", "auto")), v -> {
            lastMainFocus = "source";
            showSourceSettings();
        });
        rSrc.setTag("source");
        page.addView(rSrc, row(8));

        // 5. AI API
        AiConfig.Provider activeAi = AiConfig.active(prefs);
        String aiSummary = activeAi == null
                ? getString(R.string.ai_not_set)
                : activeAi.displayName + " · " + (AiConfig.hasKey(prefs, activeAi.id)
                        ? getString(R.string.ai_configured) : getString(R.string.ai_not_set));
        LinearLayout rAi = GlassUi.settingRow(this, getString(R.string.menu_ai_api), aiSummary, v -> {
            lastMainFocus = "ai_api";
            if (useSingleColumnPhone()) aiApiPage.showAiApiListPhone(null);
            else showAiApi(activeAi != null ? activeAi.id : null, "menu", null);
        });
        rAi.setTag("ai_api");
        page.addView(rAi, row(8));

        // 6. Platforms
        int connected = PlatformConfig.signedInCount(prefs);
        int otherEnabled = OtherPlayersConfig.enabledCount(prefs);
        String platSummary;
        if (connected > 0 && otherEnabled > 0) {
            platSummary = getResources().getQuantityString(R.plurals.plat_signed_count, connected, connected)
                    + " · " + getResources().getQuantityString(R.plurals.plat_main_other_count, otherEnabled, otherEnabled);
        } else if (connected > 0) {
            platSummary = getResources().getQuantityString(R.plurals.plat_signed_count, connected, connected);
        } else if (otherEnabled > 0) {
            platSummary = getResources().getQuantityString(R.plurals.plat_main_other_count, otherEnabled, otherEnabled);
        } else {
            platSummary = getString(R.string.plat_none_connected);
        }
        LinearLayout rPlat = GlassUi.settingRow(this, getString(R.string.menu_platforms), platSummary, v -> {
            lastMainFocus = "platforms";
            if (useSingleColumnPhone()) platformsPage.showPlatformsListPhone(null);
            else showPlatforms(PlatformConfig.orderedPlatforms(prefs)[0].id, false, null);
        });
        rPlat.setTag("platforms");
        page.addView(rPlat, row(8));

        // 7. App Language
        LinearLayout rLang = GlassUi.settingRow(this, getString(R.string.menu_language), Lang.name(this), v -> {
            lastMainFocus = "language";
            showLanguageCard(false);
        });
        rLang.setTag("language");
        page.addView(rLang, row(8));

        // 8. About
        Updater.Release avail = Updater.available(this);
        String verText = avail != null
                ? getString(R.string.update_available_badge, avail.version)
                : "v" + Updater.currentVersion(this);
        LinearLayout rAbout = GlassUi.settingRow(this, getString(R.string.menu_about), verText, v -> {
            lastMainFocus = "about";
            showAbout(null);
        });
        rAbout.setTag("about");
        page.addView(rAbout, row(8));

        status = createStatusText(page, "", 15, GlassUi.MUTED, 6);
        View restore = page.findViewWithTag(lastMainFocus);
        (restore != null ? restore : hero).requestFocus();
    }

    // =========================================================================
    // 1b. Permissions & ADB Setup
    // =========================================================================

    static final class PermRowState {
        final String label;
        final boolean green;
        final boolean showChevron;
        PermRowState(String label, boolean green, boolean showChevron) {
            this.label = label;
            this.green = green;
            this.showChevron = showChevron;
        }
    }

    static String aboutPermissionsBadge(boolean requiredAllGranted, String configuredLabel, String notSetLabel) {
        return requiredAllGranted ? configuredLabel : notSetLabel;
    }

    static PermRowState aboutPermissionsRowState(boolean requiredAllGranted, String configuredLabel, String notSetLabel) {
        return new PermRowState(
                aboutPermissionsBadge(requiredAllGranted, configuredLabel, notSetLabel),
                requiredAllGranted,
                true);
    }

    static PermRowState permissionActionRowState(boolean completed, String configuredLabel, String pendingLabel) {
        return new PermRowState(
                completed ? configuredLabel : pendingLabel,
                completed,
                !completed);
    }

    static String buildPcAdbCommands(String pkg) {
        return "adb shell appops set " + pkg + " SYSTEM_ALERT_WINDOW allow"
                + "\nadb shell cmd notification allow_listener " + pkg + "/" + CaptionService.class.getName()
                + "\nadb shell appops set " + pkg + " GET_USAGE_STATS allow"
                + "\nadb shell cmd deviceidle whitelist +" + pkg;
    }

    static boolean isUsableSettingsActivityName(String className) {
        if (className == null || className.trim().isEmpty()) return false;
        return !className.toLowerCase(java.util.Locale.US).contains("stub");
    }

    static boolean shouldShowBatteryUnavailableOnReturn(boolean isTv, long elapsedMs, boolean batteryExempt) {
        if (batteryExempt || !isTv) return false;
        return elapsedMs >= 0L && elapsedMs < BATTERY_QUICK_RETURN_MS;
    }

    static boolean tryOpenBatterySettings(Runnable tryPrimary, Runnable tryFallback, Runnable onUnavailable) {
        return tryOpenBatterySettings("com.android.settings.BatteryActivity", tryPrimary,
                "com.android.settings.BatterySettings", tryFallback, onUnavailable);
    }

    static boolean tryOpenBatterySettings(String primaryClassName, Runnable tryPrimary,
                                          String fallbackClassName, Runnable tryFallback,
                                          Runnable onUnavailable) {
        if (isUsableSettingsActivityName(primaryClassName)) {
            try {
                tryPrimary.run();
                return true;
            } catch (Exception ignored) {}
        }
        if (isUsableSettingsActivityName(fallbackClassName)) {
            try {
                tryFallback.run();
                return true;
            } catch (Exception ignored) {}
        }
        if (onUnavailable != null) onUnavailable.run();
        return false;
    }

    String resolveActivityClassName(Intent intent) {
        try {
            android.content.pm.ResolveInfo ri = getPackageManager().resolveActivity(intent, 0);
            return (ri != null && ri.activityInfo != null) ? ri.activityInfo.name : null;
        } catch (Exception e) {
            return null;
        }
    }

    static boolean shouldShowMobilePermissionRows(boolean isTv) {
        return !isTv;
    }

    static boolean shouldUseNotificationListenerDetail(int sdkInt) {
        return sdkInt >= 30;
    }

    static boolean shouldShowRestrictedSettingsHint(boolean isTv, int sdkInt) {
        return !isTv && sdkInt >= 33;
    }

    static boolean hasNotificationAccess(String enabledListeners, String pkg) {
        return enabledListeners != null && pkg != null && enabledListeners.contains(pkg + "/");
    }

    void showPermissionNoSettingsPrompt(int titleRes, TextView adbStatus, View focusTarget) {
        String tip = getString(R.string.perm_no_settings);
        if (adbStatus != null) {
            adbStatus.setVisibility(View.VISIBLE);
            adbStatus.setTextColor(0xFFFFB74D);
            adbStatus.setText(tip);
        }
        if (!isFinishing() && !isDestroyed()) {
            AlertDialog dlg = new AlertDialog.Builder(MainActivity.this)
                    .setTitle(titleRes)
                    .setMessage(tip)
                    .setPositiveButton(R.string.btn_back, null)
                    .create();
            dlg.setOnDismissListener(d -> {
                if (focusTarget != null) focusTarget.requestFocus();
            });
            Lang.showDialog(MainActivity.this, dlg);
        } else if (focusTarget != null) {
            focusTarget.requestFocus();
        }
    }

    void openMobilePermissionSettings(String permType, int titleRes, TextView adbStatus, View focusTarget) {
        Intent primary;
        Intent fallback = null;
        String pkg = getPackageName();
        if ("overlay".equals(permType)) {
            primary = new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:" + pkg));
            fallback = new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION);
        } else if ("notif".equals(permType)) {
            if (shouldUseNotificationListenerDetail(Build.VERSION.SDK_INT)) {
                primary = new Intent(Settings.ACTION_NOTIFICATION_LISTENER_DETAIL_SETTINGS);
                primary.putExtra(Settings.EXTRA_NOTIFICATION_LISTENER_COMPONENT_NAME,
                        new android.content.ComponentName(pkg, CaptionService.class.getName()).flattenToString());
                fallback = new Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS);
            } else {
                primary = new Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS);
            }
        } else {
            primary = new Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS, Uri.parse("package:" + pkg));
            fallback = new Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS);
        }
        String primaryCls = resolveActivityClassName(primary);
        String fallbackCls = fallback != null ? resolveActivityClassName(fallback) : null;
        final Intent fb = fallback;
        boolean opened = tryOpenBatterySettings(
                primaryCls, () -> startActivity(primary),
                fallbackCls, fb != null ? () -> startActivity(fb) : null,
                () -> showPermissionNoSettingsPrompt(titleRes, adbStatus, focusTarget));
        if (opened) {
            pendingPermReturnTag = "perm_" + permType;
        }
    }

    enum BatteryClickAction {
        OPEN_SYSTEM_SETTINGS,
        RUN_DIRECT_ADB,
        RUN_PAIRED_ADB_OR_EXPAND_PAIR_CARD,
        EXPAND_PAIR_CARD_BELOW_BATTERY
    }

    /** Pure device routing helper for clicking the background/battery row on the Permissions page. */
    static BatteryClickAction resolveBatteryClickAction(boolean isTv, boolean isFireTv, int sdkInt, boolean hasPairedAdb) {
        if (!isTv) return BatteryClickAction.OPEN_SYSTEM_SETTINGS;
        if (isFireTv || sdkInt <= 29) return BatteryClickAction.RUN_DIRECT_ADB;
        return hasPairedAdb
                ? BatteryClickAction.RUN_PAIRED_ADB_OR_EXPAND_PAIR_CARD
                : BatteryClickAction.EXPAND_PAIR_CARD_BELOW_BATTERY;
    }

    static final class PermPageStates {
        final boolean allRequiredGranted;
        final boolean batteryExempt;
        final boolean allDone;
        final PermRowState overlay, notif, usage, direct, pair, battery;
        final boolean overlayEnabled, notifEnabled, usageEnabled, directEnabled, pairEnabled, batteryEnabled;
        final String defaultFocusTag;

        PermPageStates(boolean allRequiredGranted, boolean batteryExempt,
                       PermRowState overlay, boolean overlayEnabled,
                       PermRowState notif, boolean notifEnabled,
                       PermRowState usage, boolean usageEnabled,
                       PermRowState direct, boolean directEnabled,
                       PermRowState pair, boolean pairEnabled,
                       PermRowState battery, boolean batteryEnabled,
                       String defaultFocusTag) {
            this.allRequiredGranted = allRequiredGranted;
            this.batteryExempt = batteryExempt;
            this.allDone = allRequiredGranted && batteryExempt;
            this.overlay = overlay; this.overlayEnabled = overlayEnabled;
            this.notif = notif; this.notifEnabled = notifEnabled;
            this.usage = usage; this.usageEnabled = usageEnabled;
            this.direct = direct; this.directEnabled = directEnabled;
            this.pair = pair; this.pairEnabled = pairEnabled;
            this.battery = battery; this.batteryEnabled = batteryEnabled;
            this.defaultFocusTag = defaultFocusTag;
        }
    }

    /** Pure state calculator for every row on the Permissions page. */
    static PermPageStates computePermissionPageStates(
            boolean isTv, boolean hasOverlay, boolean hasNotif, boolean hasUsage, boolean batteryExempt,
            String configuredLabel, String allowLabel, String directBadge) {
        boolean allReq = hasOverlay && hasNotif && hasUsage;
        boolean allDone = allReq && batteryExempt;
        PermRowState overlay = permissionActionRowState(hasOverlay, configuredLabel, allowLabel);
        PermRowState notif = permissionActionRowState(hasNotif, configuredLabel, allowLabel);
        PermRowState usage = permissionActionRowState(hasUsage, configuredLabel, allowLabel);
        PermRowState direct = allReq ? new PermRowState("", false, false) : new PermRowState(directBadge, false, true);
        PermRowState pair = allReq ? new PermRowState("", false, false) : new PermRowState(" ", false, true);
        PermRowState battery = permissionActionRowState(batteryExempt, configuredLabel, allowLabel);
        String focus;
        if (allDone) {
            focus = "perm_back";
        } else if (!isTv) {
            if (!hasOverlay) focus = "perm_overlay";
            else if (!hasNotif) focus = "perm_notif";
            else if (!hasUsage) focus = "perm_usage";
            else focus = "perm_battery";
        } else {
            focus = allReq ? "perm_battery" : "perm_direct";
        }
        return new PermPageStates(
                allReq, batteryExempt,
                overlay, !hasOverlay,
                notif, !hasNotif,
                usage, !hasUsage,
                direct, !allReq,
                pair, !allReq,
                battery, !batteryExempt,
                focus);
    }

    /** Pure target resolver for TV Back button DPAD_UP focus on two-pane Platforms / AI API pages. */
    static String resolveTvBackUpTargetId(String currentId, List<String> availableIds) {
        if (availableIds == null || availableIds.isEmpty()) return null;
        if (currentId != null && availableIds.contains(currentId)) return currentId;
        return availableIds.get(0);
    }

    private final PermissionsPage permissionsPage = new PermissionsPage(this);
    private final AiApiPage aiApiPage = new AiApiPage(this);
    private final PlatformsPage platformsPage = new PlatformsPage(this);

    void stopPermissionsPoller() { permissionsPage.stopPermissionsPoller(); }
    void refreshPermissionsInPlaceIfChanged() { permissionsPage.refreshPermissionsInPlaceIfChanged(); }
    void showPermissions() { permissionsPage.showPermissions(); }
    void showPermissions(PairCardLocation pairLoc, String focusTag, String initialStatusMsg, boolean initialStatusOk) { permissionsPage.showPermissions(pairLoc, focusTag, initialStatusMsg, initialStatusOk); }
    // =========================================================================
    // 2. Main Subtitle & 3. Secondary Subtitle
    // =========================================================================

    private void showMainSub() {
        start(getString(R.string.menu_main_sub), this::showMain);

        LinearLayout[] langRowRef = new LinearLayout[1];
        LinearLayout langRow = GlassUi.settingRow(this, getString(R.string.field_language),
                subLangName(Lang.mainSubtitleLang(prefs)), v -> {
                    String[] labels = new String[MAIN_LANGS.length];
                    for (int i = 0; i < MAIN_LANGS.length; i++) labels[i] = subLangName(MAIN_LANGS[i]);
                    showFrostedLangPicker(
                            getString(R.string.menu_main_sub),
                            getString(R.string.choose_language),
                            MAIN_LANGS,
                            labels,
                            subLangPickerLocales(MAIN_LANGS),
                            Lang.mainSubtitleLang(prefs),
                            false,
                            null,
                            chosen -> {
                                clearOnboardingOverlay();
                                prefs.edit().putString("main_lang", chosen).apply();
                                GlassUi.setRowValue(langRowRef[0], subLangName(chosen));
                                sample(false);
                                langRowRef[0].requestFocus();
                            },
                            () -> {
                                clearOnboardingOverlay();
                                langRowRef[0].requestFocus();
                            }
                    );
                });
        langRowRef[0] = langRow;
        page.addView(langRow, row(8));

        LinearLayout posRow = GlassUi.cycleRow(this, getString(R.string.field_position),
                posName(prefs.getString("main_pos", "bottom")), null);
        bindCycle(posRow, MAIN_POS,
                () -> prefs.getString("main_pos", "bottom"),
                next -> {
                    prefs.edit().putString("main_pos", next).apply();
                    sample(false);
                },
                this::posName);
        page.addView(posRow, row(8));

        LinearLayout sizeRow = GlassUi.cycleRow(this, getString(R.string.field_size),
                CaptionView.mainScale(prefs) + "%", null);
        bindScaleRow(sizeRow, () -> CaptionView.mainScale(prefs), next -> {
            prefs.edit().putInt(CaptionView.PREF_MAIN_SCALE, next).apply();
            sample(false);
        });
        page.addView(sizeRow, row(8));

        LinearLayout colorRow = GlassUi.colorRow(this, getString(R.string.field_color),
                CaptionView.COLOR_INTS, CaptionView.mainColorIndex(prefs), idx -> {
                    prefs.edit().putString(CaptionView.PREF_MAIN_COLOR, CaptionView.COLOR_HEXES[idx]).apply();
                    sample(false);
                });
        page.addView(colorRow, row(8));

        LinearLayout timingRow = GlassUi.cycleRow(this, getString(R.string.field_timing), timingValue(), v -> {
            prefs.edit().remove("shift").apply();
            GlassUi.setCycleValue((LinearLayout) v, timingValue());
        });
        timingRow.setOnKeyListener((v, code, e) -> {
            int step = code == KeyEvent.KEYCODE_DPAD_LEFT ? -100 : code == KeyEvent.KEYCODE_DPAD_RIGHT ? 100 : 0;
            if (step == 0) return false;
            if (e.getAction() == KeyEvent.ACTION_DOWN) {
                adjustTimingShift(timingRow, step);
            }
            return true;
        });
        GlassUi.bindCycleTouch(timingRow,
                () -> adjustTimingShift(timingRow, -100),
                () -> adjustTimingShift(timingRow, 100),
                () -> {
                    prefs.edit().remove("shift").apply();
                    GlassUi.setCycleValue(timingRow, timingValue());
                },
                true);
        page.addView(timingRow, row(8));

        page.addView(GlassUi.settingRow(this, getString(R.string.btn_back), null, v -> showMain()), row(12));
        langRow.requestFocus();
        sample(false);
    }

    private void showSubSub() {
        start(getString(R.string.menu_sub_sub), this::showMain);

        String initSub = prefs.getString("sub_lang", "off");
        boolean initOn = !"off".equals(initSub);

        LinearLayout posRow = GlassUi.cycleRow(this, getString(R.string.field_position),
                posName(prefs.getString("sub_pos", "follow")), null);
        LinearLayout sizeRow = GlassUi.cycleRow(this, getString(R.string.field_size),
                CaptionView.subScale(prefs) + "%", null);
        LinearLayout colorRow = GlassUi.colorRow(this, getString(R.string.field_color),
                CaptionView.COLOR_INTS, CaptionView.subColorIndex(prefs), idx -> {
                    prefs.edit().putString(CaptionView.PREF_SUB_COLOR, CaptionView.COLOR_HEXES[idx]).apply();
                    sample(true);
                });

        LinearLayout[] langRowRef = new LinearLayout[1];
        LinearLayout langRow = GlassUi.settingRow(this, getString(R.string.field_language),
                subLangName(initSub), v -> {
                    String[] labels = new String[SUB_LANGS.length];
                    for (int i = 0; i < SUB_LANGS.length; i++) labels[i] = subLangName(SUB_LANGS[i]);
                    showFrostedLangPicker(
                            getString(R.string.menu_sub_sub),
                            getString(R.string.choose_language),
                            SUB_LANGS,
                            labels,
                            subLangPickerLocales(SUB_LANGS),
                            prefs.getString("sub_lang", "off"),
                            false,
                            null,
                            chosen -> {
                                clearOnboardingOverlay();
                                prefs.edit().putString("sub_lang", chosen).apply();
                                GlassUi.setRowValue(langRowRef[0], subLangName(chosen));
                                boolean enabled = !"off".equals(chosen);
                                GlassUi.setRowEnabled(posRow, enabled);
                                GlassUi.setRowEnabled(sizeRow, enabled);
                                GlassUi.setRowEnabled(colorRow, enabled);
                                if (enabled) sample(true);
                                else clearPreview();
                                langRowRef[0].requestFocus();
                            },
                            () -> {
                                clearOnboardingOverlay();
                                langRowRef[0].requestFocus();
                            }
                    );
                });
        langRowRef[0] = langRow;
        page.addView(langRow, row(8));

        bindCycle(posRow, SUB_POS,
                () -> prefs.getString("sub_pos", "follow"),
                next -> {
                    prefs.edit().putString("sub_pos", next).apply();
                    sample(true);
                },
                this::posName);
        GlassUi.setRowEnabled(posRow, initOn);
        page.addView(posRow, row(8));

        bindScaleRow(sizeRow, () -> CaptionView.subScale(prefs), next -> {
            prefs.edit().putInt(CaptionView.PREF_SUB_SCALE, next).apply();
            sample(true);
        });
        GlassUi.setRowEnabled(sizeRow, initOn);
        page.addView(sizeRow, row(8));

        GlassUi.setRowEnabled(colorRow, initOn);
        page.addView(colorRow, row(8));

        page.addView(GlassUi.settingRow(this, getString(R.string.btn_back), null, v -> showMain()), row(12));
        langRow.requestFocus();
        if (initOn) sample(true);
    }

    /** Pure layout plan for the Main/Secondary Subtitle preview on phone/tablet vs TV. */
    static final class PreviewLayoutPlan {
        final boolean dockAtBottom;
        final int dockHeightPx;
        final boolean dockScrollable;

        PreviewLayoutPlan(boolean dockAtBottom, int dockHeightPx, boolean dockScrollable) {
            this.dockAtBottom = dockAtBottom;
            this.dockHeightPx = dockHeightPx;
            this.dockScrollable = dockScrollable;
        }
    }

    /**
     * Pure layout decision for subtitle preview placement based on actual measured heights:
     * - TV: always floats at the user's chosen position (unchanged).
     * - Phone/tablet: floats when neither main nor split secondary preview overlaps the measured
     *   settings content [contentTopPx, contentBottomPx] and both fit within [0, usableHeight];
     *   otherwise docks at the bottom above the navigation bar while preserving minListHeightPx
     *   for the scrollable settings list above it.
     */
    static PreviewLayoutPlan resolvePreviewLayout(
            boolean isTv,
            int rootHeightPx,
            int bottomInsetPx,
            int contentTopPx,
            int contentBottomPx,
            boolean mainTop,
            int mainMarginPx,
            int mainPreviewHeightPx,
            boolean hasSplitSub,
            boolean subTop,
            int subMarginPx,
            int subPreviewHeightPx,
            int dockContentHeightPx,
            int dockVerticalChromePx,
            int minListHeightPx,
            int clearancePx) {
        if (isTv || rootHeightPx <= 0 || mainPreviewHeightPx <= 0) {
            return new PreviewLayoutPlan(false, 0, false);
        }
        int safeBottom = Math.max(0, bottomInsetPx);
        int usableH = Math.max(0, rootHeightPx - safeBottom);
        int gap = Math.max(0, clearancePx);

        int mainStart = mainTop ? mainMarginPx : (usableH - mainMarginPx - mainPreviewHeightPx);
        int mainEnd = mainStart + mainPreviewHeightPx;
        boolean mainOverlaps = mainStart < 0 || mainEnd > usableH
                || (mainStart < contentBottomPx + gap && mainEnd > contentTopPx - gap);

        boolean subOverlaps = false;
        if (hasSplitSub && subPreviewHeightPx > 0) {
            int subStart = subTop ? subMarginPx : (usableH - subMarginPx - subPreviewHeightPx);
            int subEnd = subStart + subPreviewHeightPx;
            subOverlaps = subStart < 0 || subEnd > usableH
                    || (subStart < contentBottomPx + gap && subEnd > contentTopPx - gap)
                    || (subStart < mainEnd && subEnd > mainStart);
        }

        if (!mainOverlaps && !subOverlaps) {
            return new PreviewLayoutPlan(false, 0, false);
        }

        int desiredDock = Math.max(1, dockContentHeightPx) + Math.max(0, dockVerticalChromePx);
        int reservedList = Math.max(0, Math.min(usableH, minListHeightPx));
        int maxDock = Math.max(0, usableH - reservedList);
        boolean scrollable = desiredDock > maxDock;
        int actualDock = Math.min(desiredDock, maxDock);
        return new PreviewLayoutPlan(true, actualDock + safeBottom, scrollable);
    }

    private static void detachFromParent(View v) {
        if (v != null && v.getParent() instanceof ViewGroup) {
            ((ViewGroup) v.getParent()).removeView(v);
        }
    }

    private void setScrollBottomMargin(int bottomMarginPx) {
        if (scroll == null) return;
        ViewGroup.LayoutParams raw = scroll.getLayoutParams();
        if (!(raw instanceof FrameLayout.LayoutParams)) return;
        FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) raw;
        if (lp.bottomMargin != bottomMarginPx) {
            lp.bottomMargin = bottomMarginPx;
            scroll.setLayoutParams(lp);
        }
    }

    private int bottomNavInsetForDock() {
        if (root == null) return 0;
        android.view.WindowInsets wi = root.getRootWindowInsets();
        if (wi == null) return 0;
        int navBottom = Build.VERSION.SDK_INT >= 30
                ? wi.getInsets(android.view.WindowInsets.Type.navigationBars()).bottom
                : wi.getSystemWindowInsetBottom();
        if (navBottom <= 0) return 0;
        View decor = getWindow() != null ? getWindow().getDecorView() : null;
        if (decor == null || decor.getHeight() <= 0) return 0;
        int[] rootLoc = new int[2];
        int[] decorLoc = new int[2];
        root.getLocationOnScreen(rootLoc);
        decor.getLocationOnScreen(decorLoc);
        int rootBottom = rootLoc[1] + root.getHeight();
        int decorBottom = decorLoc[1] + decor.getHeight();
        int overlapWithNav = rootBottom - (decorBottom - navBottom);
        return Math.max(0, Math.min(navBottom, overlapWithNav));
    }

    private void clearPreview() {
        previewGen++;
        if (previewLayoutListener != null && root != null) {
            root.removeOnLayoutChangeListener(previewLayoutListener);
            previewLayoutListener = null;
        }
        if (preview != null) { detachFromParent(preview); preview = null; }
        if (subPreview != null) { detachFromParent(subPreview); subPreview = null; }
        if (previewDock != null) { detachFromParent(previewDock); previewDock = null; }
        setScrollBottomMargin(0);
    }

    private String previewLineFor(String langCode) {
        return previewLineFor(langCode, subLangName(langCode));
    }

    static String previewLineFor(String langCode, String fallbackName) {
        if (langCode == null) return "Preview (" + fallbackName + ")";
        switch (langCode) {
            case "zh-CN": return "字幕预览：播放时会以此大小显示";
            case "zh-TW": return "字幕預覽：播放時會以此大小顯示";
            case "en": return "Preview: subtitles will appear at this size";
            case "ja": return "プレビュー：字幕はこの大きさで表示されます";
            case "ko": return "미리보기: 자막이 이 크기로 표시됩니다";
            case "de": return "Vorschau: Untertitel erscheinen in dieser Größe";
            case "es": return "Vista previa: los subtítulos se mostrarán así";
            case "fr": return "Aperçu : les sous-titres s'afficheront à cette taille";
            case "it": return "Anteprima: i sottotitoli appariranno così";
            case "pt-BR": return "Prévia: as legendas aparecerão neste tamanho";
            case "ru": return "Предпросмотр: субтитры будут такого размера";
            case "th": return "ตัวอย่าง: คำบรรยายจะแสดงด้วยขนาดนี้";
            case "vi": return "Xem trước: phụ đề sẽ hiển thị ở cỡ chữ này";
            case "id":
            case "in": return "Pratinjau: subtitle akan ditampilkan sebesar ini";
            case "cs": return "Náhled: titulky se zobrazí v této velikosti";
            case "nl": return "Voorbeeld: ondertitels worden op deze grootte weergegeven";
            case "pl": return "Podgląd: napisy będą wyświetlane w tym rozmiarze";
            case "tr": return "Önizleme: altyazılar bu boyutta görünecek";
            case "uk": return "Попередній перегляд: субтитри будуть такого розміру";
            case "hi": return "पूर्वावलोकन: सबटाइटल इस आकार में दिखाई देंगे";
            case "ar": return "معاينة: ستظهر الترجمة بهذا الحجم.";
            case "bg": return "Преглед: субтитрите ще се показват с този размер";
            case "bn": return "প্রিভিউ: সাবটাইটেল এই আকারে দেখানো হবে";
            case "bs": return "Pregled: titlovi će se prikazivati u ovoj veličini";
            case "ca": return "Previsualització: els subtítols es mostraran amb aquesta mida";
            case "da": return "Forhåndsvisning: undertekster vises i denne størrelse";
            case "el": return "Προεπισκόπηση: οι υπότιτλοι θα εμφανίζονται σε αυτό το μέγεθος";
            case "et": return "Eelvaade: subtiitrid kuvatakse selles suuruses";
            case "fa": return "پیش‌نمایش: زیرنویس با این اندازه نمایش داده می‌شود.";
            case "fi": return "Esikatselu: tekstitykset näkyvät tässä koossa";
            case "he": return "תצוגה מקדימה: הכתוביות יופיעו בגודל זה.";
            case "hr": return "Pretpregled: titlovi će se prikazivati u ovoj veličini";
            case "hu": return "Előnézet: a feliratok ebben a méretben jelennek meg";
            case "kk": return "Алдын ала қарау: субтитрлер осы өлшемде көрсетіледі";
            case "lt": return "Peržiūra: subtitrai bus rodomi tokio dydžio";
            case "lv": return "Priekšskatījums: subtitri tiks rādīti šajā izmērā";
            case "mk": return "Преглед: титловите ќе се прикажуваат со оваа големина";
            case "ms": return "Pratonton: sari kata akan dipaparkan pada saiz ini";
            case "nb": return "Forhåndsvisning: undertekster vises i denne størrelsen";
            case "ro": return "Previzualizare: subtitrările vor apărea la această dimensiune";
            case "sk": return "Náhľad: titulky sa zobrazia v tejto veľkosti";
            case "sl": return "Predogled: podnapisi bodo prikazani v tej velikosti";
            case "sq": return "Parapamje: titrat do të shfaqen në këtë madhësi";
            case "sr": return "Pregled: titlovi će se prikazivati u ovoj veličini";
            case "sv": return "Förhandsvisning: undertexter visas i den här storleken";
            case "ta": return "முன்னோட்டம்: துணைத் தலைப்புகள் இந்த அளவில் தோன்றும்";
            case "src": return "Original subtitle preview";
            default: return "Preview (" + fallbackName + ")";
        }
    }

    private void sample(boolean subPage) {
        previewSubPage = subPage;
        clearPreview();
        String mainLang = Lang.mainSubtitleLang(prefs);
        String subLang = prefs.getString("sub_lang", "off");
        boolean two = !"off".equals(subLang);
        if (subPage && !two) return;
        boolean split = two && CaptionView.isSubSplit(prefs);
        String mainText = previewLineFor(mainLang);
        String subText = two ? previewLineFor(subLang) : "";

        Locale uiLoc = Lang.uiLocale(this);
        Locale mainLoc = Lang.localeFor(mainLang, uiLoc);
        Locale subLoc = two ? Lang.localeFor(subLang, uiLoc) : uiLoc;
        preview = new CaptionView(this, prefs, split ? CaptionView.MODE_MAIN_ONLY : CaptionView.MODE_BOTH);
        preview.setTextLocales(mainLoc, split ? null : subLoc);
        preview.set(mainText, split ? "" : subText, !split && two);
        if (split) {
            subPreview = new CaptionView(this, prefs, CaptionView.MODE_SUB_ONLY);
            subPreview.setTextLocales(null, subLoc);
            subPreview.set("", subText, true);
        }

        if (CaptionService.isTelevision(this)) {
            addFloatingPreviewViews(0);
            return;
        }

        final int gen = previewGen;
        previewLayoutListener = (v, l, t, r, b, oldL, oldT, oldR, oldB) -> {
            if (gen != previewGen) return;
            if ((r - l) != (oldR - oldL) || (b - t) != (oldB - oldT)) {
                root.post(() -> applyPhonePreviewLayout(gen));
            }
        };
        root.addOnLayoutChangeListener(previewLayoutListener);
        if (root.getWidth() > 0 && root.getHeight() > 0) {
            applyPhonePreviewLayout(gen);
        } else {
            root.post(() -> applyPhonePreviewLayout(gen));
        }
    }

    private void addFloatingPreviewViews(int bottomInsetPx) {
        boolean top = CaptionView.isTop(prefs);
        int mainMargin = CaptionView.mainMargin(this, prefs);
        FrameLayout.LayoutParams p = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT,
                top ? Gravity.TOP : Gravity.BOTTOM);
        if (top) p.topMargin = mainMargin;
        else p.bottomMargin = mainMargin + Math.max(0, bottomInsetPx);
        root.addView(preview, p);

        if (subPreview != null) {
            boolean subTop = CaptionView.isSubTop(prefs);
            int subMargin = CaptionView.subMargin(this, prefs);
            FrameLayout.LayoutParams sp = new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT,
                    subTop ? Gravity.TOP : Gravity.BOTTOM);
            if (subTop) sp.topMargin = subMargin;
            else sp.bottomMargin = subMargin + Math.max(0, bottomInsetPx);
            root.addView(subPreview, sp);
        }
    }

    private void applyPhonePreviewLayout(int gen) {
        if (gen != previewGen || preview == null || root == null || page == null) return;
        int rootW = root.getWidth();
        int rootH = root.getHeight();
        if (rootW <= 0 || rootH <= 0) return;

        detachFromParent(preview);
        detachFromParent(subPreview);
        if (previewDock != null) {
            detachFromParent(previewDock);
            previewDock = null;
        }

        int exactW = View.MeasureSpec.makeMeasureSpec(rootW, View.MeasureSpec.EXACTLY);
        int unspec = View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED);
        page.measure(exactW, unspec);
        int contentTop = page.getPaddingTop();
        int contentBottom = page.getMeasuredHeight();

        preview.measure(exactW, unspec);
        int mainH = preview.getMeasuredHeight();
        int subH = 0;
        if (subPreview != null) {
            subPreview.measure(exactW, unspec);
            subH = subPreview.getMeasuredHeight();
        }
        int dockGap = dp(4);
        int dockContentH = subPreview != null ? (mainH + dockGap + subH) : mainH;
        int bottomInset = bottomNavInsetForDock();
        int usableH = Math.max(0, rootH - bottomInset);
        int minListH = Math.min(usableH / 2, Math.max(dp(140), Math.round(usableH * 0.45f)));
        int dockPadV = dp(10);
        int dividerH = Math.max(1, dp(1));
        int dockChromeH = dividerH + dockPadV * 2;

        PreviewLayoutPlan plan = resolvePreviewLayout(
                false,
                rootH,
                bottomInset,
                contentTop,
                contentBottom,
                CaptionView.isTop(prefs),
                CaptionView.mainMargin(this, prefs),
                mainH,
                subPreview != null,
                CaptionView.isSubTop(prefs),
                CaptionView.subMargin(this, prefs),
                subH,
                dockContentH,
                dockChromeH,
                minListH,
                dp(8));

        if (!plan.dockAtBottom) {
            setScrollBottomMargin(0);
            addFloatingPreviewViews(bottomInset);
            return;
        }

        setScrollBottomMargin(plan.dockHeightPx);
        previewDock = new LinearLayout(this);
        previewDock.setOrientation(LinearLayout.VERTICAL);
        previewDock.setBackgroundColor(GlassUi.BG);
        previewDock.setClickable(true);
        previewDock.setFocusable(false);

        View divider = new View(this);
        divider.setBackgroundColor(GlassUi.CARD_BORDER);
        previewDock.addView(divider, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dividerH));

        LinearLayout dockInner = new LinearLayout(this);
        dockInner.setOrientation(LinearLayout.VERTICAL);
        dockInner.setPadding(0, dockPadV, 0, dockPadV + bottomInset);
        boolean subFirst = subPreview != null && CaptionView.isSubTop(prefs) && !CaptionView.isTop(prefs);
        if (subFirst) {
            dockInner.addView(subPreview, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            LinearLayout.LayoutParams mlp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            mlp.topMargin = dockGap;
            dockInner.addView(preview, mlp);
        } else {
            dockInner.addView(preview, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            if (subPreview != null) {
                LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                slp.topMargin = dockGap;
                dockInner.addView(subPreview, slp);
            }
        }

        if (plan.dockScrollable) {
            ScrollView dockScroll = new ScrollView(this);
            dockScroll.setFillViewport(true);
            dockScroll.addView(dockInner, new ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            previewDock.addView(dockScroll, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        } else {
            previewDock.addView(dockInner, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        }

        FrameLayout.LayoutParams dlp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, plan.dockHeightPx, Gravity.BOTTOM);
        root.addView(previewDock, dlp);
    }

    // =========================================================================
    // 4. Subtitle Source (Priority + FFsubsync + Current Video Pick/Online Search)
    // =========================================================================

    void showSourceSettings() {
        boolean isTv = CaptionService.isTelevision(this);
        start(getString(R.string.menu_source), null, this::showMain);
        TextView helpBtn = addTitleWithHelp(getString(R.string.menu_source), HelpContent.PAGE_SOURCE, isTv);

        LinearLayout modeRow = GlassUi.cycleRow(this, getString(R.string.src_mode),
                srcModeName(prefs.getString("src_mode", "auto")), null);
        bindCycle(modeRow, SRC_MODES,
                () -> prefs.getString("src_mode", "auto"),
                next -> prefs.edit().putString("src_mode", next).putBoolean("online", true).apply(),
                this::srcModeName);
        page.addView(modeRow, row(8));
        if (isTv) {
            wireTvHelpFocus(helpBtn, modeRow, null);
        }

        LinearLayout syncRow = GlassUi.cycleRow(this, getString(R.string.src_autosync),
                getString(prefs.getBoolean("autosync", true) ? R.string.state_on : R.string.state_off), null);
        bindCycle(syncRow, BOOL_STATES,
                () -> prefs.getBoolean("autosync", true) ? "on" : "off",
                next -> prefs.edit().putBoolean("autosync", "on".equals(next)).apply(),
                val -> getString("on".equals(val) ? R.string.state_on : R.string.state_off));
        page.addView(syncRow, row(8));

        LinearLayout pipRow = GlassUi.cycleRow(this, getString(R.string.src_pip_subs),
                getString(CaptionService.isPipSubsEnabled(this, prefs) ? R.string.state_on : R.string.state_off), null);
        bindCycle(pipRow, BOOL_STATES,
                () -> CaptionService.isPipSubsEnabled(this, prefs) ? "on" : "off",
                next -> prefs.edit().putBoolean(CaptionService.PREF_PIP_SUBS, "on".equals(next)).apply(),
                val -> getString("on".equals(val) ? R.string.state_on : R.string.state_off));
        page.addView(pipRow, row(8));

        LinearLayout curRow = GlassUi.settingRow(this, getString(R.string.src_current_video),
                currentVideoSummary(), v -> showSources());
        page.addView(curRow, row(8));

        LinearLayout subKeysRow = GlassUi.settingRow(this, getString(R.string.src_online_keys),
                subtitleKeysSummary(), v -> showSubtitleKeys(OnlineSubtitles.SD, "menu"));
        page.addView(subKeysRow, row(8));

        final String[] cacheSizeVals = { "50", "100", "250", "500", "1024", "2048" };
        LinearLayout cacheSizeRow = GlassUi.cycleRow(this, getString(R.string.src_cache_limit),
                cacheSizeLabel(prefs.getString(CaptionService.PREF_CACHE_MAX_MB, "100")), null);
        bindCycle(cacheSizeRow, cacheSizeVals,
                () -> prefs.getString(CaptionService.PREF_CACHE_MAX_MB, "100"),
                next -> {
                    prefs.edit().putString(CaptionService.PREF_CACHE_MAX_MB, next).apply();
                    worker.execute(() -> CaptionService.clear(this));
                },
                this::cacheSizeLabel);
        page.addView(cacheSizeRow, row(8));

        final String[] cacheDayVals = { "1", "3", "7", "14", "30", "90", "0" };
        LinearLayout cacheDaysRow = GlassUi.cycleRow(this, getString(R.string.src_cache_days),
                cacheDaysLabel(prefs.getString(CaptionService.PREF_CACHE_DAYS, "7")), null);
        bindCycle(cacheDaysRow, cacheDayVals,
                () -> prefs.getString(CaptionService.PREF_CACHE_DAYS, "7"),
                next -> {
                    prefs.edit().putString(CaptionService.PREF_CACHE_DAYS, next).apply();
                    worker.execute(() -> CaptionService.clear(this));
                },
                this::cacheDaysLabel);
        page.addView(cacheDaysRow, row(8));

        LinearLayout[] clearRowRef = new LinearLayout[1];
        Runnable[] pendingSizeReset = new Runnable[1];
        LinearLayout clearCacheRow = GlassUi.settingRow(this, getString(R.string.src_cache_clear),
                "…", v -> {
                    if (worker.isShutdown()) return;
                    worker.execute(() -> {
                        CaptionService.clearAllCache(this);
                        String sizeText = formatBytes(CaptionService.cacheSizeBytes(this));
                        ui(() -> {
                            LinearLayout r = clearRowRef[0];
                            if (r == null || r.getChildCount() <= 1 || !(r.getChildAt(1) instanceof TextView)) return;
                            if (pendingSizeReset[0] != null) r.removeCallbacks(pendingSizeReset[0]);
                            TextView valTv = (TextView) r.getChildAt(1);
                            valTv.setText(getString(R.string.src_cache_cleared));
                            valTv.setTextColor(GlassUi.GREEN);
                            pendingSizeReset[0] = () -> {
                                valTv.setText(sizeText + "  ›");
                                valTv.setTextColor(GlassUi.MUTED);
                            };
                            r.postDelayed(pendingSizeReset[0], 1500L);
                        });
                    });
                });
        clearRowRef[0] = clearCacheRow;
        page.addView(clearCacheRow, row(8));
        worker.execute(() -> {
            String sizeText = formatBytes(CaptionService.cacheSizeBytes(this));
            clearCacheRow.post(() -> {
                if (clearCacheRow.getChildCount() > 1 && clearCacheRow.getChildAt(1) instanceof TextView) {
                    ((TextView) clearCacheRow.getChildAt(1)).setText(sizeText + "  ›");
                }
            });
        });

        page.addView(GlassUi.settingRow(this, getString(R.string.btn_back), null, v -> showMain()), row(12));
        modeRow.requestFocus();
    }

    private String cacheSizeLabel(String mbVal) {
        if ("1024".equals(mbVal)) return "1 GB";
        if ("2048".equals(mbVal)) return "2 GB";
        return (mbVal == null || mbVal.isEmpty() ? "100" : mbVal) + " MB";
    }

    private String cacheDaysLabel(String daysVal) {
        if ("0".equals(daysVal)) return getString(R.string.src_cache_never);
        int days = 7;
        if (daysVal != null && !daysVal.isEmpty()) {
            try { days = Integer.parseInt(daysVal); } catch (NumberFormatException ignored) {}
        }
        return getResources().getQuantityString(R.plurals.src_cache_days_fmt, days, days);
    }

    private static String formatBytes(long bytes) {
        if (bytes < 1024L * 1024L) return String.format(java.util.Locale.ROOT, "%.1f KB", bytes / 1024.0);
        if (bytes < 1024L * 1024L * 1024L) return String.format(java.util.Locale.ROOT, "%.1f MB", bytes / (1024.0 * 1024.0));
        return String.format(java.util.Locale.ROOT, "%.2f GB", bytes / (1024.0 * 1024.0 * 1024.0));
    }

    static String formatSubtitleKeysSummary(boolean hasSubdl, boolean hasSubsource, String notSetLabel) {
        if (hasSubdl && hasSubsource) return "SubDL · SubSource";
        if (hasSubdl) return "SubDL";
        if (hasSubsource) return "SubSource";
        return notSetLabel;
    }

    private String subtitleKeysSummary() {
        OnlineSubtitles.Keys k = OnlineSubtitles.Keys.from(prefs);
        return formatSubtitleKeysSummary(k.hasSubdl(), k.hasSubsource(), getString(R.string.ai_not_set));
    }

    private void showSubtitleKeys(String selected, String mode) {
        String initId = OnlineSubtitles.SS.equals(selected) ? OnlineSubtitles.SS : OnlineSubtitles.SD;
        start(getString(R.string.src_online_keys), this::showSourceSettings);
        text(getString(R.string.src_online_keys_desc), 14, GlassUi.MUTED);

        boolean narrow = isNarrowScreen();
        boolean isTv = CaptionService.isTelevision(this);

        LinearLayout split = new LinearLayout(this);
        split.setOrientation(narrow ? LinearLayout.VERTICAL : LinearLayout.HORIZONTAL);

        LinearLayout right = new LinearLayout(this);
        right.setOrientation(LinearLayout.VERTICAL);
        right.setBackground(GlassUi.rounded(this, GlassUi.CARD, GlassUi.CARD_BORDER, 16, 1));
        right.setPadding(dp(20), dp(18), dp(20), dp(18));

        final String[] currentId = { initId };
        final String[] renderedRightId = { initId };
        final boolean[] rightRebuilding = { false };
        final boolean[] rightBarShown = { false };
        final Runnable[] pendingRebuild = new Runnable[1];
        final Map<String, LinearLayout> leftCards = new HashMap<>();
        final Map<String, TextView> leftTitles = new HashMap<>();
        final Map<String, TextView> leftSubs = new HashMap<>();
        final List<String> leftOrder = new ArrayList<>();
        final List<View> leftCardList = new ArrayList<>();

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
                closeKeyPage();
                back = this::showSourceSettings;
                populateSubtitleKeyRightPane(right, targetId, isTv, false, leftSubs, leftCards, null);
            } finally {
                rightRebuilding[0] = false;
            }
        };

        final java.util.function.Consumer<Boolean> updateLeftBarVisuals = inRight -> {
            rightBarShown[0] = inRight;
            for (Map.Entry<String, LinearLayout> e : leftCards.entrySet()) {
                boolean activeRow = e.getKey().equals(currentId[0]);
                e.getValue().setBackground(activeRow && inRight
                        ? GlassUi.activeIndicatorCard(this)
                        : GlassUi.defaultCard(this));
            }
        };

        final java.util.function.BiConsumer<String, Boolean> selectProvider = (id, immediate) -> {
            if (!id.equals(currentId[0])) {
                TextView prevTitle = leftTitles.get(currentId[0]);
                if (prevTitle != null) prevTitle.setTypeface(Typeface.DEFAULT);
                currentId[0] = id;
                TextView curTitle = leftTitles.get(id);
                if (curTitle != null) curTitle.setTypeface(Typeface.DEFAULT_BOLD);
                updateLeftBarVisuals.accept(rightBarShown[0]);
            }
            if (immediate) {
                rebuildRightNow.run();
            } else if (!id.equals(renderedRightId[0])) {
                if (pendingRebuild[0] != null) right.removeCallbacks(pendingRebuild[0]);
                pendingRebuild[0] = rebuildRightNow;
                right.postDelayed(pendingRebuild[0], TwoPaneFocusNav.RIGHT_PANE_DEBOUNCE_MS);
            }
        };

        LinearLayout left = new LinearLayout(this);
        left.setOrientation(LinearLayout.VERTICAL);
        View defaultFocus = null;

        String[][] providers = {
                { OnlineSubtitles.SD, "SubDL", "SD", "3B82F6" },
                { OnlineSubtitles.SS, "SubSource", "SS", "8B5CF6" }
        };

        for (String[] p : providers) {
            final String id = p[0];
            final String nameStr = p[1];
            final String badge = p[2];
            final int accent = (int) Long.parseLong("FF" + p[3], 16);
            final String prefKey = OnlineSubtitles.SD.equals(id) ? OnlineSubtitles.KEY_SUBDL : OnlineSubtitles.KEY_SUBSOURCE;
            boolean isSel = id.equals(initId);
            boolean hasKey = !SecretStore.get(prefs, prefKey).isEmpty();

            LinearLayout card = new LinearLayout(this);
            card.setOrientation(LinearLayout.HORIZONTAL);
            card.setGravity(Gravity.CENTER_VERTICAL);
            card.setFocusable(true);
            card.setClickable(true);
            card.setBackground(GlassUi.defaultCard(this));
            card.setPadding(dp(14), dp(11), dp(14), dp(11));
            card.setTag("subprov_" + id);
            leftCards.put(id, card);
            leftOrder.add(id);
            leftCardList.add(card);

            card.addView(GlassUi.badgeView(this, id, accent, badge, 32));

            LinearLayout txt = new LinearLayout(this);
            txt.setOrientation(LinearLayout.VERTICAL);
            txt.setDuplicateParentStateEnabled(true);
            LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            tlp.leftMargin = dp(12);

            TextView titleTv = new TextView(this);
            titleTv.setText(nameStr);
            titleTv.setTextSize(16);
            titleTv.setTypeface(isSel ? Typeface.DEFAULT_BOLD : Typeface.DEFAULT);
            titleTv.setTextColor(Color.WHITE);
            titleTv.setSingleLine(true);
            txt.addView(titleTv);
            leftTitles.put(id, titleTv);

            TextView subTv = new TextView(this);
            subTv.setText(hasKey ? getString(R.string.ai_configured) : getString(R.string.ai_not_set));
            subTv.setTextSize(12);
            if (hasKey) subTv.setTextColor(GlassUi.GREEN);
            else GlassUi.applySecondaryText(subTv);
            txt.addView(subTv);
            leftSubs.put(id, subTv);

            card.addView(txt, tlp);

            card.setOnFocusChangeListener((v, hasFocus) -> {
                if (hasFocus) selectProvider.accept(id, false);
            });
            card.setOnClickListener(v -> {
                selectProvider.accept(id, true);
                focusFirstChild(right);
            });

            left.addView(card, row(leftOrder.size() == 1 ? 0 : 6));
            if (isSel) defaultFocus = card;
        }

        populateSubtitleKeyRightPane(right, initId, isTv, "tv".equals(mode), leftSubs, leftCards, null);

        if (narrow) {
            split.addView(left, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            rlp.topMargin = dp(10);
            split.addView(right, rlp);
        } else {
            LinearLayout.LayoutParams leftLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 0.38f);
            leftLp.rightMargin = dp(16);
            split.addView(left, leftLp);
            split.addView(right, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 0.62f));
        }
        page.addView(split, row(8));
        LinearLayout backBtn = GlassUi.settingRow(this, getString(R.string.btn_back), null, v -> showSourceSettings());
        page.addView(backBtn, row(12));
        if (!narrow) {
            bindTwoPaneDpadNavigation(
                    null, leftCardList, null, right, backBtn, null,
                    () -> Math.max(0, leftOrder.indexOf(currentId[0])),
                    idx -> selectProvider.accept(leftOrder.get(idx), false),
                    rebuildRightNow,
                    () -> rightRebuilding[0],
                    updateLeftBarVisuals);
        }
        if (defaultFocus != null) defaultFocus.requestFocus();
    }

    private void populateSubtitleKeyRightPane(
            LinearLayout right,
            String providerId,
            boolean isTv,
            boolean tvInputMode,
            Map<String, TextView> leftSubs,
            Map<String, LinearLayout> leftCards,
            String focusTag) {
        closeKeyPage();
        right.removeAllViews();

        boolean isSubdl = OnlineSubtitles.SD.equals(providerId);
        String prefKey = isSubdl ? OnlineSubtitles.KEY_SUBDL : OnlineSubtitles.KEY_SUBSOURCE;
        String displayName = isSubdl ? "SubDL" : "SubSource";
        String badge = isSubdl ? "SD" : "SS";
        int accent = isSubdl ? 0xFF3B82F6 : 0xFF8B5CF6;
        String curKey = SecretStore.get(prefs, prefKey);
        boolean showInput = shouldShowKeyInput(curKey);

        Runnable updateLeftSub = () -> {
            TextView sub = leftSubs.get(providerId);
            if (sub == null) return;
            boolean configured = !SecretStore.get(prefs, prefKey).isEmpty();
            sub.setText(configured ? getString(R.string.ai_configured) : getString(R.string.ai_not_set));
            sub.setTextColor(configured ? GlassUi.GREEN : GlassUi.MUTED);
        };

        LinearLayout hdr = new LinearLayout(this);
        hdr.setOrientation(LinearLayout.HORIZONTAL);
        hdr.setGravity(Gravity.CENTER_VERTICAL);
        hdr.addView(GlassUi.badgeView(this, providerId, accent, badge, 36));
        TextView pTitle = new TextView(this);
        pTitle.setText(displayName);
        pTitle.setTextSize(21);
        pTitle.setTypeface(Typeface.DEFAULT_BOLD);
        pTitle.setTextColor(Color.WHITE);
        LinearLayout.LayoutParams ptlp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        ptlp.leftMargin = dp(12);
        hdr.addView(pTitle, ptlp);
        if (!showInput) {
            TextView masked = new TextView(this);
            masked.setText(AiConfig.maskKey(curKey));
            masked.setTextSize(13);
            masked.setTextColor(GlassUi.GREEN);
            hdr.addView(masked);
        }
        right.addView(hdr);

        TextView hintTv = new TextView(this);
        hintTv.setText(getString(isSubdl ? R.string.src_subdl_hint : R.string.src_subsource_hint));
        hintTv.setTextSize(13.5f);
        hintTv.setTextColor(GlassUi.MUTED);
        hintTv.setLineSpacing(dp(2), 1f);
        right.addView(hintTv, row(8));

        if (!showInput) {
            LinearLayout clearRow = GlassUi.settingRow(this, getString(R.string.src_clear_key), null, v -> {
                OnlineSubtitles.saveKey(prefs, prefKey, "");
                updateLeftSub.run();
                populateSubtitleKeyRightPane(right, providerId, isTv, false, leftSubs, leftCards, isTv ? "subkey_tv" : "subkey_input");
            });
            clearRow.setBackground(GlassUi.dangerButton(this));
            clearRow.setTag("subkey_clear");
            right.addView(clearRow, row(10));

            if ("subkey_after_save".equals(focusTag)) {
                focusAfterKeySave(right, "subkey_clear", leftCards.get(providerId));
            } else if (focusTag != null) {
                View target = right.findViewWithTag(focusTag);
                if (target != null) target.requestFocus();
                else {
                    View leftCard = leftCards.get(providerId);
                    if (leftCard != null) leftCard.requestFocus();
                }
            }
            return;
        }

        if (!isTv || tvInputMode) {
            if (isTv) {
                back = () -> {
                    back = this::showSourceSettings;
                    populateSubtitleKeyRightPane(right, providerId, true, false, leftSubs, leftCards, "subkey_tv");
                };
            }
            EditText input = inlineField(right, getString(R.string.ai_api_key),
                    InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
            input.setImeOptions(EditorInfo.IME_ACTION_DONE | EditorInfo.IME_FLAG_NO_EXTRACT_UI);
            input.setTag("subkey_input");

            LinearLayout btns = new LinearLayout(this);
            btns.setOrientation(LinearLayout.HORIZONTAL);
            Button save = primaryBtn(getString(R.string.ai_save), v -> {
                String k = input.getText().toString().trim();
                if (!k.isEmpty()) {
                    OnlineSubtitles.saveKey(prefs, prefKey, k);
                    updateLeftSub.run();
                    back = this::showSourceSettings;
                    populateSubtitleKeyRightPane(right, providerId, isTv, false, leftSubs, leftCards, "subkey_after_save");
                } else if (isTv) {
                    back = this::showSourceSettings;
                    populateSubtitleKeyRightPane(right, providerId, true, false, leftSubs, leftCards, "subkey_tv");
                }
            });
            save.setTag("subkey_save");
            if (isTv) {
                LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
                slp.rightMargin = dp(10);
                btns.addView(save, slp);

                Button cancel = new Button(this);
                cancel.setText(getString(R.string.btn_cancel));
                cancel.setAllCaps(false);
                cancel.setTextSize(16);
                cancel.setTextColor(Color.WHITE);
                cancel.setBackground(GlassUi.defaultCard(this));
                cancel.setPadding(dp(18), dp(12), dp(18), dp(12));
                cancel.setOnClickListener(v -> {
                    back = this::showSourceSettings;
                    populateSubtitleKeyRightPane(right, providerId, true, false, leftSubs, leftCards, "subkey_tv");
                });
                btns.addView(cancel, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            } else {
                btns.addView(save, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            }
            right.addView(btns, row(10));

            if (focusTag != null) {
                View target = right.findViewWithTag(focusTag);
                if (target != null) target.requestFocus();
            } else if (tvInputMode) {
                input.requestFocus();
            }
            return;
        }

        // TV mode: inline QR Code + phone URL, then "Enter on TV"
        status = createStatusText(right, "", 13, GlassUi.RED_TEXT, 8);
        try {
            KeyPage.PageTexts keyTexts = new KeyPage.PageTexts(
                    Lang.get(this),
                    getString(R.string.phone_sent_key),
                    getString(R.string.phone_bad_key),
                    getString(R.string.phone_project_id),
                    getString(R.string.phone_not_found),
                    getString(R.string.phone_too_large));
            keyPage = KeyPage.forAiKey(
                    displayName + " " + getString(R.string.ai_api_key),
                    getString(R.string.ai_api_key),
                    getString(R.string.phone_save_btn),
                    getString(R.string.phone_key_note),
                    keyTexts,
                    key -> ui(() -> {
                        if (keyPage == null) return;
                        OnlineSubtitles.saveKey(prefs, prefKey, key);
                        updateLeftSub.run();
                        populateSubtitleKeyRightPane(right, providerId, true, false, leftSubs, leftCards, "subkey_after_save");
                    }));
            keyPage.start();
            right.addView(buildLabeledQrBox(keyPage.address(), 144, false, 16,
                    getString(R.string.ai_input_qr), 15, keyPage.address(), 14), row(12));
        } catch (IOException e) {
            say(getString(R.string.src_network_unavailable), false);
        }

        LinearLayout tvRow = GlassUi.settingRow(this, getString(R.string.ai_input_tv), null, v ->
                populateSubtitleKeyRightPane(right, providerId, true, true, leftSubs, leftCards, null));
        tvRow.setTag("subkey_tv");
        right.addView(tvRow, row(12));

        if (focusTag != null) {
            View target = right.findViewWithTag(focusTag);
            if (target != null) target.requestFocus();
            else {
                View leftCard = leftCards.get(providerId);
                if (leftCard != null) leftCard.requestFocus();
            }
        }
    }

    private String currentVideoSummary() {
        Info info = Info.read(prefs);
        if (info == null) return getString(R.string.src_no_video);
        OnlineSubtitles.Result online = info.onlinePick(prefs);
        if (online != null) return Pick.displayName(this, online.lang, online.title, "zh".equals(online.lang) ? online.traditional : null);
        Emby.Subtitle own = info.own(prefs);
        return own != null ? Pick.displayName(this, own.language, own.title, null) : getString(R.string.src_auto);
    }

    private void showSources() {
        start(getString(R.string.src_current_video), this::showSourceSettings);
        Info info = Info.read(prefs);
        if (info == null) {
            TextView empty = new TextView(this);
            empty.setText(getString(R.string.src_no_video_hint));
            empty.setTextSize(16);
            empty.setTextColor(GlassUi.MUTED);
            empty.setLineSpacing(dp(4), 1f);
            empty.setBackground(GlassUi.rounded(this, GlassUi.CARD, GlassUi.CARD_BORDER, 14, 1));
            empty.setPadding(dp(20), dp(18), dp(20), dp(18));
            page.addView(empty, row(12));
        } else {
            text(Info.plain(info.title), 18, Color.WHITE);
            Emby.Subtitle own = info.own(prefs);
            OnlineSubtitles.Result online = info.onlinePick(prefs);
            LinearLayout auto = GlassUi.settingRow(this, (own == null && online == null ? "✓  " : "") + getString(R.string.src_auto),
                    null, v -> { info.own(prefs, null); showSourceSettings(); });
            page.addView(auto, row(8));
            auto.requestFocus();
            for (Emby.Subtitle t : info.tracks) {
                String titlePart = t.title == null ? "" : t.title;
                if (t.forced && !titlePart.matches("(?i).*(forced|強制|强制).*")) {
                    titlePart = titlePart.isEmpty()
                            ? getString(R.string.sub_forced)
                            : titlePart + " (" + getString(R.string.sub_forced) + ")";
                }
                LinearLayout r = GlassUi.settingRow(this, (t == own ? "✓  " : "") + Pick.displayName(this, t.language, t.title, null) + "  " + titlePart,
                        null, v -> { info.own(prefs, t); showSourceSettings(); });
                page.addView(r, row(6));
                if (t == own) r.requestFocus();
            }
            LinearLayout searchOnline = GlassUi.settingRow(this,
                    (online != null ? "✓  " : "") + getString(R.string.online_subs_title), null, v -> showOnlineSearch(info));
            page.addView(searchOnline, row(8));
            if (online != null) searchOnline.requestFocus();
        }
        LinearLayout up = GlassUi.settingRow(this, getString(R.string.btn_back), null, v -> showSourceSettings());
        page.addView(up, row(12));
        if (info == null) up.requestFocus();
    }

    private void showOnlineSearch(Info info) {
        start(getString(R.string.online_subs_title), this::showSources);
        text(Info.plain(info.title), 18, Color.WHITE);
        status = createStatusText(page, "", 16, GlassUi.MUTED, 6);
        LinearLayout backBtn = GlassUi.settingRow(this, getString(R.string.btn_back), null, v -> showSources());
        page.addView(backBtn, row(10));
        backBtn.requestFocus();

        String mainLang = Lang.mainSubtitleLang(prefs);
        OnlineSubtitles.Keys keys = OnlineSubtitles.Keys.from(prefs);
        run(getString(R.string.online_subs_searching), () -> {
            if (info.itemId != null && info.itemId.startsWith("local_") && (info.imdb == null || info.imdb.isEmpty())) {
                if (!GenericMediaClient.resolveCinemetaInto(prefs, info)) {
                    return java.util.Collections.<OnlineSubtitles.Result>emptyList();
                }
                try { info.save(prefs); } catch (Exception ignored) {}
            }
            return OnlineSubtitles.search(info, mainLang, true, keys);
        }, results -> {
            if (results.isEmpty()) {
                setStatus(getString(R.string.online_subs_empty), GlassUi.MUTED);
                return;
            }
            int limit = Math.min(20, results.size());
            setStatus(getResources().getQuantityString(R.plurals.online_subs_found, limit, limit), GlassUi.MUTED);
            OnlineSubtitles.Result current = info.onlinePick(prefs);
            int insertAt = page.indexOfChild(backBtn);
            for (int i = 0; i < limit; i++) {
                OnlineSubtitles.Result r = results.get(i);
                boolean picked = current != null && current.url.equals(r.url);
                LinearLayout rowView = GlassUi.settingRow(this, (picked ? "✓  " : "") + r.label(this), null, v -> {
                    info.onlinePick(prefs, r);
                    showSourceSettings();
                });
                page.addView(rowView, insertAt + i, row(6));
                if (i == 0 || picked) rowView.requestFocus();
            }
        });
    }

    // =========================================================================
    // 5. AI API (Two-Pane: 6 Providers on Left, Inline QR / TV Input on Right)
    // =========================================================================

    void showAiApi(String selectedId, String rightMode, String focusTag) { aiApiPage.showAiApi(selectedId, rightMode, focusTag); }
    static boolean shouldShowKeyInput(String apiKey) {
        return apiKey == null || apiKey.trim().isEmpty();
    }

    static int resolvePostKeySaveFocusIndex(List<String> rightFocusableTags, String removeTag) {
        if (rightFocusableTags != null) {
            for (int i = 0; i < rightFocusableTags.size(); i++) {
                String tag = rightFocusableTags.get(i);
                if (removeTag == null || !removeTag.equals(tag)) return i;
            }
        }
        return -1;
    }

    static void focusFirstChild(ViewGroup container) {
        if (container == null || container.getDescendantFocusability() == ViewGroup.FOCUS_BLOCK_DESCENDANTS) return;
        for (int i = 0; i < container.getChildCount(); i++) {
            View child = container.getChildAt(i);
            if (child.isFocusable() && child.getVisibility() == View.VISIBLE) {
                child.requestFocus();
                return;
            }
        }
    }

    static void focusAfterKeySave(ViewGroup right, String removeTag, View fallbackLeftSelected) {
        if (right != null && right.getDescendantFocusability() != ViewGroup.FOCUS_BLOCK_DESCENDANTS) {
            List<View> candidates = new ArrayList<>();
            List<String> tags = new ArrayList<>();
            for (int i = 0; i < right.getChildCount(); i++) {
                View child = right.getChildAt(i);
                if (child.isFocusable() && child.getVisibility() == View.VISIBLE) {
                    candidates.add(child);
                    Object tag = child.getTag();
                    tags.add(tag instanceof String ? (String) tag : null);
                }
            }
            int idx = resolvePostKeySaveFocusIndex(tags, removeTag);
            if (idx >= 0) {
                candidates.get(idx).requestFocus();
                return;
            }
        }
        if (fallbackLeftSelected != null) fallbackLeftSelected.requestFocus();
    }

    void tryAiKey(String key, AiConfig.Provider p) {
        String model = AiConfig.model(prefs, p.id);
        String endpoint = AiConfig.endpoint(prefs, p.id);
        run(getString(R.string.status_testing_ai_key, p.displayName), () -> {
            try {
                String t = AiClient.translate(p.id, key, model, endpoint, "zh", "", Collections.emptyList(), 0,
                        Collections.singletonList("Hello."), Collections.emptyList()).get(0);
                if (t == null || t.isEmpty()) throw new IOException(getString(R.string.ai_err_empty_response));
                return "OK";
            } catch (Gemini.Failure e) {
                if (e.busy()) return "OK (HTTP " + e.http + ")";
                throw new IOException(getString(R.string.ai_err_key_rejected, p.displayName, (e.http + " " + e.code).trim()));
            }
        }, said -> {
            closeKeyPage();
            AiConfig.setApiKey(prefs, p.id, key);
            showAiApi(p.id, "menu", "ai_after_save");
        });
    }

    // =========================================================================
    // 6. Platforms (Two-Pane: 5 Platforms with Official Logo, Inline QR Login)
    // =========================================================================

    /** ScrollView that caps its measured height to match a sibling column while auto-scrolling on D-pad focus. */
    void showPlatforms(String selectedId, boolean inlineQr, String focusTag) { platformsPage.showPlatforms(selectedId, inlineQr, focusTag); }
    void syncOtherLocalSwitchesInPlace() { platformsPage.syncOtherLocalSwitchesInPlace(); }
    void focusOtherRow(String tag) { platformsPage.focusOtherRow(tag); }
    void authenticatePlatform(PlatformConfig.Platform p, String host, String user, String secret) { platformsPage.authenticatePlatform(p, host, user, secret); }
    LinearLayout buildQrBox(String qrData, int qrSizeDp, boolean stackVertical, int infoGapDp,
            java.util.function.Consumer<LinearLayout> fillInfo) {
        LinearLayout qrBox = new LinearLayout(this);
        qrBox.setOrientation(stackVertical ? LinearLayout.VERTICAL : LinearLayout.HORIZONTAL);
        qrBox.setGravity(stackVertical ? Gravity.CENTER_HORIZONTAL : Gravity.CENTER_VERTICAL);
        ImageView qr = new ImageView(this);
        qr.setImageBitmap(picture(QrCode.encode(qrData, QrCode.ECC_M)));
        int qrSize = dp(qrSizeDp);
        qrBox.addView(qr, new LinearLayout.LayoutParams(qrSize, qrSize));

        LinearLayout infoCol = new LinearLayout(this);
        infoCol.setOrientation(LinearLayout.VERTICAL);
        if (stackVertical) infoCol.setGravity(Gravity.CENTER_HORIZONTAL);
        LinearLayout.LayoutParams iclp = stackVertical
                ? new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
                : new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        if (stackVertical) iclp.topMargin = dp(12); else iclp.leftMargin = dp(infoGapDp);
        fillInfo.accept(infoCol);
        qrBox.addView(infoCol, iclp);
        return qrBox;
    }

    LinearLayout buildLabeledQrBox(String qrData, int qrSizeDp, boolean stackVertical, int infoGapDp,
            String titleText, float titleSp, String urlText, float urlSp) {
        return buildQrBox(qrData, qrSizeDp, stackVertical, infoGapDp, infoCol -> {
            TextView title = new TextView(this);
            title.setText(titleText);
            title.setTextSize(titleSp);
            title.setTypeface(Typeface.DEFAULT_BOLD);
            title.setTextColor(Color.WHITE);
            if (stackVertical) title.setGravity(Gravity.CENTER_HORIZONTAL);
            infoCol.addView(title);

            TextView urlView = new TextView(this);
            urlView.setText(urlText);
            urlView.setTextSize(urlSp);
            urlView.setTextColor(0xFF64D2FF);
            if (stackVertical) urlView.setGravity(Gravity.CENTER_HORIZONTAL);
            LinearLayout.LayoutParams ulp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            ulp.topMargin = dp(6);
            infoCol.addView(urlView, ulp);
        });
    }

    // =========================================================================
    // 8. About (Glass Pro Launcher Card Style + Update Mode + Check Now)
    // =========================================================================

    void showAbout(String focusTag) {
        start(getString(R.string.menu_about), this::showMain);
        pageRebuilder = () -> showAbout(focusTag);

        int ghId = View.generateViewId();
        int coffeeId = View.generateViewId();
        int modeRowId = View.generateViewId();
        Button openGh = buildAboutPillButton(getString(R.string.about_open_github), "about_gh", ghId);
        openGh.setOnClickListener(v -> openExternalLinkDialog(getString(R.string.about_github), Updater.GITHUB_URL, openGh));
        Button coffeeBtn = buildAboutPillButton(BUY_ME_A_COFFEE_LABEL, "about_coffee", coffeeId);
        coffeeBtn.setOnClickListener(v -> openExternalLinkDialog(BUY_ME_A_COFFEE_LABEL, BUY_ME_A_COFFEE_URL, coffeeBtn));

        LinearLayout card = new LinearLayout(this);
        card.setBackground(GlassUi.rounded(this, GlassUi.CARD, GlassUi.CARD_BORDER, 20, 1));

        ImageView appIcon = new ImageView(this);
        appIcon.setImageResource(R.drawable.app_banner);
        appIcon.setScaleType(ImageView.ScaleType.CENTER_CROP);
        appIcon.setOutlineProvider(new android.view.ViewOutlineProvider() {
            @Override public void getOutline(View v, android.graphics.Outline outline) {
                outline.setRoundRect(0, 0, v.getWidth(), v.getHeight(), dp(14));
            }
        });
        appIcon.setClipToOutline(true);

        TextView appTitle = new TextView(this);
        appTitle.setText(getString(R.string.app_name) + " " + Updater.currentVersion(this));
        appTitle.setTypeface(Typeface.DEFAULT_BOLD);
        appTitle.setTextColor(Color.WHITE);

        TextView desc = new TextView(this);
        desc.setText(getString(R.string.about_desc));
        desc.setTextColor(GlassUi.MUTED);
        desc.setLineSpacing(dp(3), 1f);

        if (useSingleColumnPhone()) {
            card.setOrientation(LinearLayout.VERTICAL);
            card.setPadding(dp(18), dp(18), dp(18), dp(18));

            LinearLayout topRow = new LinearLayout(this);
            topRow.setOrientation(LinearLayout.HORIZONTAL);
            topRow.setGravity(Gravity.CENTER_VERTICAL);
            topRow.addView(appIcon, new LinearLayout.LayoutParams(dp(72), dp(41)));
            float sd = getResources().getDisplayMetrics().scaledDensity;
            appTitle.setTextSize(20);
            appTitle.setMaxLines(1);
            appTitle.setGravity(Gravity.CENTER_VERTICAL);
            appTitle.setMinHeight(dp(26));
            appTitle.setAutoSizeTextTypeUniformWithConfiguration(
                    dp(13), Math.max(dp(14), Math.round(20f * sd)), 1, android.util.TypedValue.COMPLEX_UNIT_PX);
            LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            tlp.setMarginStart(dp(12));
            topRow.addView(appTitle, tlp);
            card.addView(topRow);

            desc.setTextSize(14.5f);
            card.addView(desc, row(12));

            openGh.setGravity(Gravity.CENTER);
            openGh.setMinWidth(0);
            openGh.setMinimumWidth(0);
            openGh.setPadding(dp(14), dp(12), dp(14), dp(12));

            coffeeBtn.setGravity(Gravity.CENTER);
            coffeeBtn.setMinWidth(0);
            coffeeBtn.setMinimumWidth(0);
            coffeeBtn.setPadding(dp(14), dp(12), dp(14), dp(12));

            AdaptiveTwoButtonRow btnRow = new AdaptiveTwoButtonRow(
                    this, openGh, coffeeBtn, dp(10), dp(10), modeRowId);
            card.addView(btnRow, row(14));
        } else if (!CaptionService.isTelevision(this)) {
            // Wide non-TV screens (landscape phone / tablet): 2-row card so buttons align with logo's left edge
            card.setOrientation(LinearLayout.VERTICAL);
            card.setPadding(dp(24), dp(22), dp(24), dp(22));

            LinearLayout topRow = new LinearLayout(this);
            topRow.setOrientation(LinearLayout.HORIZONTAL);
            topRow.setGravity(Gravity.CENTER_VERTICAL);
            topRow.addView(appIcon, new LinearLayout.LayoutParams(dp(112), dp(63)));

            LinearLayout infoCol = new LinearLayout(this);
            infoCol.setOrientation(LinearLayout.VERTICAL);
            LinearLayout.LayoutParams iclp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            iclp.setMarginStart(dp(20));

            appTitle.setTextSize(23);
            infoCol.addView(appTitle);

            desc.setTextSize(15);
            LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            dlp.topMargin = dp(6);
            infoCol.addView(desc, dlp);

            topRow.addView(infoCol, iclp);
            card.addView(topRow, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

            openGh.setGravity(Gravity.CENTER);
            coffeeBtn.setGravity(Gravity.CENTER);
            AdaptiveTwoButtonRow btnRow = new AdaptiveTwoButtonRow(
                    this, openGh, coffeeBtn, dp(12), dp(10), modeRowId, false);
            card.addView(btnRow, row(16));
        } else {
            // TV: Glass Pro Launcher horizontal card layout (unchanged)
            card.setOrientation(LinearLayout.HORIZONTAL);
            card.setGravity(Gravity.TOP);
            card.setPadding(dp(24), dp(22), dp(24), dp(22));
            card.addView(appIcon, new LinearLayout.LayoutParams(dp(112), dp(63)));

            LinearLayout infoCol = new LinearLayout(this);
            infoCol.setOrientation(LinearLayout.VERTICAL);
            LinearLayout.LayoutParams iclp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            iclp.leftMargin = dp(20);

            appTitle.setTextSize(23);
            infoCol.addView(appTitle);

            desc.setTextSize(15);
            LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            dlp.topMargin = dp(6);
            infoCol.addView(desc, dlp);

            FlowWrapLayout actionBtns = new FlowWrapLayout(this, dp(12), dp(10));
            actionBtns.addView(openGh, new ViewGroup.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            actionBtns.addView(coffeeBtn, new ViewGroup.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            openGh.setNextFocusRightId(coffeeId);
            coffeeBtn.setNextFocusLeftId(ghId);
            coffeeBtn.setNextFocusDownId(modeRowId);

            LinearLayout.LayoutParams glp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            glp.topMargin = dp(16);
            infoCol.addView(actionBtns, glp);
            card.addView(infoCol, iclp);
        }
        page.addView(card, row(8));

        final LinearLayout[] checkRowRef = new LinearLayout[1];
        LinearLayout modeRow = GlassUi.cycleRow(this, getString(R.string.about_update_mode),
                updateModeName(Updater.mode(this)), null);
        modeRow.setId(modeRowId);
        modeRow.setTag("about_mode");
        bindCycle(modeRow, UPDATE_MODES,
                () -> Updater.mode(this),
                next -> {
                    Updater.setMode(this, next);
                    Updater.Release cur = Updater.available(this);
                    GlassUi.setRowValue(checkRowRef[0], cur != null
                            ? getString(R.string.update_available_badge, cur.version) : "");
                },
                this::updateModeName);
        page.addView(modeRow, row(12));

        Updater.Release avail = Updater.available(this);
        LinearLayout checkRow = GlassUi.settingRow(this, getString(R.string.update_check_now), " ", v ->
                run(getString(R.string.update_checking), () -> Updater.check(this), res -> {
                    if (res == Updater.Check.NEWER) {
                        Updater.Release found = Updater.available(this);
                        GlassUi.setRowValue(checkRowRef[0], found != null
                                ? getString(R.string.update_available_badge, found.version) : "");
                        setStatus("", GlassUi.MUTED);
                        if (found != null) showUpdateOverlay(found, "about_check");
                    } else if (res == Updater.Check.UP_TO_DATE) {
                        GlassUi.setRowValue(checkRowRef[0], "");
                        say(getString(R.string.update_up_to_date), true);
                    } else {
                        Updater.Release cached = Updater.available(this);
                        say(getString(R.string.update_failed), false);
                        if (cached != null) {
                            GlassUi.setRowValue(checkRowRef[0],
                                    getString(R.string.update_available_badge, cached.version));
                            showUpdateOverlay(cached, "about_check");
                        }
                    }
                }));
        checkRowRef[0] = checkRow;
        GlassUi.setRowValue(checkRow, avail != null
                ? getString(R.string.update_available_badge, avail.version) : "");
        checkRow.setTag("about_check");
        page.addView(checkRow, row(8));

        PermRowState permState = aboutPermissionsRowState(
                missingPermissions().isEmpty(), getString(R.string.ai_configured), getString(R.string.ai_not_set));
        LinearLayout permRow = GlassUi.settingRow(this, getString(R.string.perm_page_title), permState.label, v -> {
            permissionsOrigin = PermissionsOrigin.ABOUT;
            showPermissions();
        });
        if (permState.green) {
            GlassUi.setRowStatus(permRow, permState.label, GlassUi.GREEN, permState.showChevron);
        }
        permRow.setTag(ABOUT_PERM_FOCUS_TAG);
        page.addView(permRow, row(8));

        LinearLayout guideRow = GlassUi.settingRow(this, getString(R.string.about_user_guide), null, v -> showOnboardingWelcome(true));
        guideRow.setTag(ABOUT_GUIDE_FOCUS_TAG);
        page.addView(guideRow, row(8));

        status = createStatusText(page, "", 15, GlassUi.MUTED, 6);
        page.addView(GlassUi.settingRow(this, getString(R.string.btn_back), null, v -> showMain()), row(8));

        View target = focusTag != null ? page.findViewWithTag(focusTag) : null;
        (target != null ? target : openGh).requestFocus();
    }

    private boolean isOnMainPage() {
        return back == null && getString(R.string.app_name).equals(currentPageKey);
    }

    private void refreshMainAboutBadgeIfOnMain() {
        if (!isOnMainPage() || page == null) return;
        View aboutRow = page.findViewWithTag("about");
        if (!(aboutRow instanceof LinearLayout)) return;
        Updater.Release avail = Updater.available(this);
        String verText = avail != null
                ? getString(R.string.update_available_badge, avail.version)
                : "v" + Updater.currentVersion(this);
        GlassUi.setRowValue((LinearLayout) aboutRow, verText);
    }

    private void maybeAutoPromptUpdate(boolean requireResumed) {
        if (isDestroyed() || isFinishing()) return;
        if (requireResumed && !activityResumed) return;
        if (!isOnMainPage()) return;
        if (onboardingOverlay != null) return;
        if (sidecarAdbDialog != null && sidecarAdbDialog.isShowing()) return;
        Updater.Release rel = Updater.available(this);
        if (rel == null) return;
        if (!Updater.shouldAutoPromptUpdate(
                Updater.mode(this),
                rel.version,
                Updater.promptedVersion(this),
                showedStartupOverlayThisLaunch)) {
            return;
        }
        Updater.markVersionPrompted(this, rel.version);
        showUpdateOverlay(rel, null);
    }

    /**
     * Update available modal: centered 640dp dark glass card matching showWhatsNewOverlay,
     * with scrollable Markdown release notes, inline download/install progress, and
     * side-by-side Install / Cancel buttons (stacked on narrow phones when needed).
     */
    private void showUpdateOverlay(Updater.Release rel, String returnFocusTag) {
        if (rel == null || isDestroyed() || isFinishing()) return;
        String capturedTag = returnFocusTag;
        if (capturedTag == null) {
            View cur = getCurrentFocus();
            if (cur != null && cur.getTag() instanceof String) {
                capturedTag = (String) cur.getTag();
            } else {
                capturedTag = lastMainFocus;
            }
        }
        final String finalRestoreTag = capturedTag;

        clearOnboardingOverlay();
        scroll.setDescendantFocusability(ViewGroup.FOCUS_BLOCK_DESCENDANTS);
        scroll.animate().alpha(0f).setDuration(220).start();

        final FrameLayout overlay = new FrameLayout(this);
        overlay.setBackgroundColor(GlassUi.BG);
        overlay.setClickable(true);
        overlay.setElevation(dp(100));
        overlay.setAlpha(0f);

        final LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        int cardPadH = dp(modalCardHorizontalPaddingDp(isNarrowScreen()));
        card.setPadding(cardPadH, dp(28), cardPadH, dp(28));
        card.setBackground(GlassUi.rounded(this, GlassUi.CARD, GlassUi.CARD_BORDER, 24, 1));

        TextView title = new TextView(this);
        title.setText(getString(R.string.update_available_badge, rel.version));
        title.setTextColor(Color.WHITE);
        title.setTextSize(24);
        title.setTypeface(null, Typeface.BOLD);
        card.addView(title, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        CharSequence renderedNotes = "";
        if (rel.body != null && !rel.body.trim().isEmpty()) {
            renderedNotes = ReleaseNotes.render(this, rel.body);
        }
        if (renderedNotes.length() == 0 && rel.notes != null && !rel.notes.trim().isEmpty()) {
            renderedNotes = ReleaseNotes.render(this, rel.notes);
        }

        final ScrollView bodyScroll;
        final TextView body;
        if (renderedNotes.length() > 0) {
            bodyScroll = new ScrollView(this);
            bodyScroll.setFocusable(false);
            bodyScroll.setVerticalScrollBarEnabled(false);
            bodyScroll.setOverScrollMode(View.OVER_SCROLL_NEVER);

            body = new TextView(this);
            Lang.preserveTextLocale(body);
            body.setText(renderedNotes);
            body.setTextColor(GlassUi.WELCOME_BODY_TEXT);
            body.setTextSize(16);
            body.setLineSpacing(dp(5), 1f);
            body.setPadding(0, dp(14), 0, dp(14));

            bodyScroll.addView(body, new ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            LinearLayout.LayoutParams bslp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            bslp.topMargin = dp(6);
            card.addView(bodyScroll, bslp);
        } else {
            bodyScroll = null;
            body = null;
        }

        View div = new View(this);
        div.setBackgroundColor(GlassUi.CARD_BORDER);
        LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Math.max(1, dp(1)));
        dlp.topMargin = dp(14);
        dlp.bottomMargin = dp(16);
        card.addView(div, dlp);

        final TextView modalStatus = new TextView(this);
        modalStatus.setTextSize(14.5f);
        modalStatus.setTextColor(GlassUi.GREEN);
        modalStatus.setVisibility(View.GONE);
        LinearLayout.LayoutParams mslp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        mslp.bottomMargin = dp(12);
        card.addView(modalStatus, mslp);

        final android.graphics.drawable.Drawable btnIdle =
                GlassUi.rounded(this, 0xFF24262B, GlassUi.CARD_BORDER, 22, 1);
        final android.graphics.drawable.Drawable btnFocus =
                GlassUi.whiteGlassFocus(this, 22);

        final TextView installBtn = new TextView(this);
        installBtn.setText(getString(R.string.update_install, rel.version));
        installBtn.setGravity(Gravity.CENTER);
        installBtn.setTextSize(16);
        installBtn.setTextColor(Color.WHITE);
        installBtn.setSingleLine(true);
        installBtn.setEllipsize(TextUtils.TruncateAt.END);
        installBtn.setPadding(dp(12), 0, dp(12), 0);

        final TextView cancelBtn = new TextView(this);
        cancelBtn.setText(getString(R.string.btn_cancel));
        cancelBtn.setGravity(Gravity.CENTER);
        cancelBtn.setTextSize(16);
        cancelBtn.setTextColor(Color.WHITE);
        cancelBtn.setSingleLine(true);
        cancelBtn.setEllipsize(TextUtils.TruncateAt.END);
        cancelBtn.setPadding(dp(12), 0, dp(12), 0);

        final LinearLayout btnRow = new LinearLayout(this) {
            @Override protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
                super.onMeasure(widthMeasureSpec, heightMeasureSpec);
                if (getChildCount() >= 2) {
                    View c0 = getChildAt(0);
                    View c1 = getChildAt(1);
                    int h0 = c0.getMeasuredHeight();
                    int h1 = c1.getMeasuredHeight();
                    int maxH = Math.max(h0, h1);
                    if (h0 != h1 && maxH > 0) {
                        if (h0 < maxH) {
                            c0.measure(MeasureSpec.makeMeasureSpec(c0.getMeasuredWidth(), MeasureSpec.EXACTLY),
                                    MeasureSpec.makeMeasureSpec(maxH, MeasureSpec.EXACTLY));
                        }
                        if (h1 < maxH) {
                            c1.measure(MeasureSpec.makeMeasureSpec(c1.getMeasuredWidth(), MeasureSpec.EXACTLY),
                                    MeasureSpec.makeMeasureSpec(maxH, MeasureSpec.EXACTLY));
                        }
                        int padV = getPaddingTop() + getPaddingBottom();
                        int totalH = getOrientation() == VERTICAL
                                ? padV + maxH * 2 + ((LayoutParams) c1.getLayoutParams()).topMargin
                                : padV + maxH;
                        setMeasuredDimension(getMeasuredWidth(), resolveSize(totalH, heightMeasureSpec));
                    }
                }
            }
        };
        btnRow.setBaselineAligned(false);
        btnRow.addView(installBtn);
        btnRow.addView(cancelBtn);
        card.addView(btnRow, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        final Runnable layoutButtons = () -> {
            int curPadH = dp(modalCardHorizontalPaddingDp(isNarrowScreen()));
            int innerW = centerPanelWidth() - curPadH * 2;
            int gap = dp(12);
            int padBtn = dp(28);
            int installW = (int) Math.ceil(android.text.Layout.getDesiredWidth(installBtn.getText(), installBtn.getPaint())) + padBtn;
            int cancelW = (int) Math.ceil(android.text.Layout.getDesiredWidth(cancelBtn.getText(), cancelBtn.getPaint())) + padBtn;
            boolean stack = isNarrowScreen() && shouldStackAboutButtons(innerW, installW, cancelW, gap);
            btnRow.setOrientation(stack ? LinearLayout.VERTICAL : LinearLayout.HORIZONTAL);
            if (stack) {
                installBtn.setSingleLine(false);
                installBtn.setEllipsize(null);
                installBtn.setMinHeight(dp(48));
                installBtn.setPadding(dp(14), dp(10), dp(14), dp(10));
                cancelBtn.setSingleLine(false);
                cancelBtn.setEllipsize(null);
                cancelBtn.setMinHeight(dp(48));
                cancelBtn.setPadding(dp(14), dp(10), dp(14), dp(10));
                LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                clp.topMargin = dp(10);
                installBtn.setLayoutParams(ilp);
                cancelBtn.setLayoutParams(clp);
            } else {
                installBtn.setSingleLine(true);
                installBtn.setEllipsize(TextUtils.TruncateAt.END);
                installBtn.setPadding(dp(12), 0, dp(12), 0);
                cancelBtn.setSingleLine(true);
                cancelBtn.setEllipsize(TextUtils.TruncateAt.END);
                cancelBtn.setPadding(dp(12), 0, dp(12), 0);
                LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(0, dp(48), 1f);
                ilp.setMarginEnd(gap);
                LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(0, dp(48), 1f);
                installBtn.setLayoutParams(ilp);
                cancelBtn.setLayoutParams(clp);
            }
        };
        layoutButtons.run();

        final Runnable applyBodyMaxHeight = () -> {
            if (bodyScroll == null || body == null) return;
            bodyScroll.post(() -> {
                if (onboardingOverlay != overlay) return;
                int maxH = Math.max(dp(160), dp(getResources().getConfiguration().screenHeightDp - CENTER_CHROME_DP));
                ViewGroup.LayoutParams lp = bodyScroll.getLayoutParams();
                int desired = body.getHeight();
                lp.height = desired > maxH ? maxH : ViewGroup.LayoutParams.WRAP_CONTENT;
                bodyScroll.setLayoutParams(lp);
            });
        };
        applyBodyMaxHeight.run();

        final int[] focusedBtn = {0}; // 0 = Install (default), 1 = Cancel
        final boolean[] busyInModal = {installingUpdate};
        final boolean[] dismissed = {false};
        final String[] lastProgressText = {null};
        final int[] lastProgressColor = {GlassUi.GREEN};

        final Runnable renderBtns = () -> {
            boolean installFocused = focusedBtn[0] == 0;
            installBtn.setBackground(installFocused ? btnFocus : btnIdle);
            installBtn.setTypeface(null, installFocused ? Typeface.BOLD : Typeface.NORMAL);
            installBtn.setAlpha(busyInModal[0] ? 0.5f : 1f);
            cancelBtn.setBackground(!installFocused ? btnFocus : btnIdle);
            cancelBtn.setTypeface(null, !installFocused ? Typeface.BOLD : Typeface.NORMAL);
        };
        if (installingUpdate) {
            String msg = getString(R.string.update_downloading, rel.version);
            lastProgressText[0] = msg;
            lastProgressColor[0] = GlassUi.GREEN;
            setStatus(modalStatus, msg, GlassUi.GREEN);
        }
        renderBtns.run();

        final Runnable dismiss = () -> {
            if (dismissed[0]) return;
            dismissed[0] = true;
            if (busyInModal[0] && lastProgressText[0] != null) {
                setStatus(lastProgressText[0], lastProgressColor[0]);
            }
            onboardingKeyTrap = null;
            updateModalInstallerOpened = null;
            updateModalErrorHandler = null;
            updateModalConfigRefresher = null;
            overlay.animate().alpha(0f).setDuration(200).withEndAction(() -> {
                if (onboardingOverlay == overlay) {
                    clearOnboardingOverlay();
                } else {
                    root.removeView(overlay);
                }
                scroll.setAlpha(0f);
                scroll.animate().alpha(1f).setDuration(220).start();
                View restore = page != null && finalRestoreTag != null ? page.findViewWithTag(finalRestoreTag) : null;
                if (restore == null && page != null && lastMainFocus != null) {
                    restore = page.findViewWithTag(lastMainFocus);
                }
                if (restore != null) restore.requestFocus();
            }).start();
        };

        final Runnable startInstall = () -> {
            if (busyInModal[0] || installingUpdate || worker.isShutdown()) return;
            installingUpdate = true;
            busyInModal[0] = true;
            renderBtns.run();
            String initialMsg = getString(R.string.update_downloading, rel.version);
            lastProgressText[0] = initialMsg;
            lastProgressColor[0] = GlassUi.GREEN;
            setStatus(modalStatus, initialMsg, GlassUi.GREEN);
            worker.execute(() -> {
                try {
                    Updater.install(MainActivity.this, rel, pct -> ui(() -> {
                        String msg = pct >= 0
                                ? getString(R.string.update_downloading_pct, rel.version, pct)
                                : getString(R.string.update_downloading, rel.version);
                        lastProgressText[0] = msg;
                        lastProgressColor[0] = GlassUi.GREEN;
                        if (onboardingOverlay == overlay && !dismissed[0]) {
                            setStatus(modalStatus, msg, GlassUi.GREEN);
                        } else {
                            setStatus(msg, GlassUi.GREEN);
                        }
                    }));
                    ui(() -> {
                        String msg = getString(R.string.update_installing);
                        lastProgressText[0] = msg;
                        lastProgressColor[0] = GlassUi.GREEN;
                        if (onboardingOverlay == overlay && !dismissed[0]) {
                            setStatus(modalStatus, msg, GlassUi.GREEN);
                        } else {
                            setStatus(msg, GlassUi.GREEN);
                        }
                    });
                } catch (Exception e) {
                    ui(() -> {
                        String msg = getString(R.string.update_failed_install);
                        lastProgressText[0] = msg;
                        lastProgressColor[0] = GlassUi.RED_TEXT;
                        busyInModal[0] = false;
                        if (onboardingOverlay == overlay && !dismissed[0]) {
                            renderBtns.run();
                            setStatus(modalStatus, msg, GlassUi.RED_TEXT);
                        } else {
                            say(msg, false);
                        }
                    });
                } finally {
                    installingUpdate = false;
                }
            });
        };

        installBtn.setOnClickListener(v -> {
            focusedBtn[0] = 0;
            renderBtns.run();
            startInstall.run();
        });
        cancelBtn.setOnClickListener(v -> {
            focusedBtn[0] = 1;
            renderBtns.run();
            dismiss.run();
        });

        updateModalInstallerOpened = () -> {
            if (onboardingOverlay == overlay && !dismissed[0]) {
                dismiss.run();
            }
        };
        updateModalErrorHandler = msgRes -> {
            if (onboardingOverlay == overlay && !dismissed[0]) {
                busyInModal[0] = false;
                String msg = getString(msgRes);
                lastProgressText[0] = msg;
                lastProgressColor[0] = GlassUi.RED_TEXT;
                renderBtns.run();
                setStatus(modalStatus, msg, GlassUi.RED_TEXT);
            }
        };

        onboardingKeyTrap = ev -> {
            int code = ev.getKeyCode();
            if (ev.getAction() != KeyEvent.ACTION_DOWN) return true;
            if (code == KeyEvent.KEYCODE_DPAD_DOWN) {
                if (bodyScroll != null && body != null) {
                    bodyScroll.smoothScrollBy(0, body.getLineHeight() * 4);
                }
                return true;
            }
            if (code == KeyEvent.KEYCODE_DPAD_UP) {
                if (bodyScroll != null && body != null) {
                    bodyScroll.smoothScrollBy(0, -body.getLineHeight() * 4);
                }
                return true;
            }
            if (code == KeyEvent.KEYCODE_DPAD_RIGHT) {
                boolean isRtl = getResources().getConfiguration().getLayoutDirection() == View.LAYOUT_DIRECTION_RTL;
                focusedBtn[0] = isRtl ? 0 : 1;
                renderBtns.run();
                return true;
            }
            if (code == KeyEvent.KEYCODE_DPAD_LEFT) {
                boolean isRtl = getResources().getConfiguration().getLayoutDirection() == View.LAYOUT_DIRECTION_RTL;
                focusedBtn[0] = isRtl ? 1 : 0;
                renderBtns.run();
                return true;
            }
            if (code == KeyEvent.KEYCODE_DPAD_CENTER || code == KeyEvent.KEYCODE_ENTER
                    || code == KeyEvent.KEYCODE_NUMPAD_ENTER || code == KeyEvent.KEYCODE_BUTTON_A) {
                if (focusedBtn[0] == 0) startInstall.run();
                else dismiss.run();
                return true;
            }
            if (code == KeyEvent.KEYCODE_BACK) {
                dismiss.run();
                return true;
            }
            return true;
        };

        final FrameLayout.LayoutParams cardLp = new FrameLayout.LayoutParams(
                centerPanelWidth(), ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER);
        overlay.addView(card, cardLp);
        updateModalConfigRefresher = () -> {
            if (onboardingOverlay != overlay || dismissed[0]) return;
            int newPadH = dp(modalCardHorizontalPaddingDp(isNarrowScreen()));
            card.setPadding(newPadH, dp(28), newPadH, dp(28));
            cardLp.width = centerPanelWidth();
            card.setLayoutParams(cardLp);
            layoutButtons.run();
            applyBodyMaxHeight.run();
        };
        onboardingOverlay = overlay;
        root.addView(overlay, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        overlay.bringToFront();
        overlay.animate().alpha(1f).setDuration(240).start();
    }

    /**
     * Pure layout decision for two full-width action buttons on narrow phones:
     * returns true (stack vertically, each full width) when either button's natural single-line
     * width cannot fit inside half of the available card inner width without truncation.
     */
    static boolean shouldStackAboutButtons(int availableWidth, int btn1Width, int btn2Width, int gap) {
        if (availableWidth <= 0) return true;
        int g = Math.max(0, gap);
        int half = (availableWidth - g) / 2;
        if (half <= 0) return true;
        return btn1Width > half || btn2Width > half;
    }

    /**
     * Pure layout decision for wrap-content 2-button rows on wide non-TV screens:
     * returns true (stack vertically) when both natural widths plus the gap exceed availableWidth.
     */
    static boolean shouldStackWrapButtons(int availableWidth, int btn1Width, int btn2Width, int gap) {
        if (availableWidth <= 0) return true;
        int g = Math.max(0, gap);
        return (long) btn1Width + g + btn2Width > availableWidth;
    }

    /**
     * Adaptive 2-button container: places two buttons side-by-side (equal-width when
     * fillWidthWhenHorizontal is true, or left-aligned wrap-content when false) when both labels
     * fit cleanly, and automatically stacks them full-width vertically whenever they overflow.
     */
    private static final class AdaptiveTwoButtonRow extends LinearLayout {
        private final Button first;
        private final Button second;
        private final int hGapPx;
        private final int vGapPx;
        private final int nextDownId;
        private final boolean fillWidthWhenHorizontal;
        private final int bufferPx;
        private Boolean stackedState;

        AdaptiveTwoButtonRow(Context c, Button first, Button second, int hGapPx, int vGapPx, int nextDownId) {
            this(c, first, second, hGapPx, vGapPx, nextDownId, true);
        }

        AdaptiveTwoButtonRow(Context c, Button first, Button second, int hGapPx, int vGapPx, int nextDownId,
                             boolean fillWidthWhenHorizontal) {
            super(c);
            this.first = first;
            this.second = second;
            this.hGapPx = hGapPx;
            this.vGapPx = vGapPx;
            this.nextDownId = nextDownId;
            this.fillWidthWhenHorizontal = fillWidthWhenHorizontal;
            this.bufferPx = GlassUi.dp(c, 4);
            setBaselineAligned(false);
            setOrientation(HORIZONTAL);
            addView(first);
            addView(second);
        }

        private static int naturalButtonWidth(Button b) {
            CharSequence t = b.getText();
            float textW = (t == null || t.length() == 0)
                    ? 0f : android.text.Layout.getDesiredWidth(t, b.getPaint());
            int contentW = (int) Math.ceil(textW) + b.getCompoundPaddingLeft() + b.getCompoundPaddingRight();
            return Math.max(contentW, b.getMinimumWidth());
        }

        private void applyMode(boolean stack) {
            stackedState = stack;
            setOrientation(stack ? VERTICAL : HORIZONTAL);
            setGravity(stack ? Gravity.NO_GRAVITY : (Gravity.START | Gravity.CENTER_VERTICAL));
            setBaselineAligned(false);
            boolean isRtl = getResources().getConfiguration().getLayoutDirection() == View.LAYOUT_DIRECTION_RTL;
            if (stack) {
                first.setSingleLine(false);
                first.setEllipsize(null);
                second.setSingleLine(false);
                second.setEllipsize(null);
                LayoutParams lp1 = new LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                LayoutParams lp2 = new LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                lp2.topMargin = vGapPx;
                first.setLayoutParams(lp1);
                second.setLayoutParams(lp2);
                first.setNextFocusRightId(View.NO_ID);
                first.setNextFocusLeftId(View.NO_ID);
                first.setNextFocusDownId(second.getId());
                second.setNextFocusRightId(View.NO_ID);
                second.setNextFocusLeftId(View.NO_ID);
                second.setNextFocusUpId(first.getId());
                second.setNextFocusDownId(nextDownId);
            } else {
                first.setSingleLine(true);
                first.setEllipsize(null);
                second.setSingleLine(true);
                second.setEllipsize(null);
                LayoutParams lp1 = fillWidthWhenHorizontal
                        ? new LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f)
                        : new LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                lp1.setMarginEnd(hGapPx);
                LayoutParams lp2 = fillWidthWhenHorizontal
                        ? new LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f)
                        : new LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                first.setLayoutParams(lp1);
                second.setLayoutParams(lp2);
                if (isRtl) {
                    first.setNextFocusLeftId(second.getId());
                    first.setNextFocusRightId(View.NO_ID);
                    second.setNextFocusRightId(first.getId());
                    second.setNextFocusLeftId(View.NO_ID);
                } else {
                    first.setNextFocusRightId(second.getId());
                    first.setNextFocusLeftId(View.NO_ID);
                    second.setNextFocusLeftId(first.getId());
                    second.setNextFocusRightId(View.NO_ID);
                }
                first.setNextFocusDownId(nextDownId);
                second.setNextFocusUpId(View.NO_ID);
                second.setNextFocusDownId(nextDownId);
            }
        }

        @Override protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
            if (MeasureSpec.getMode(widthMeasureSpec) != MeasureSpec.UNSPECIFIED) {
                int availW = Math.max(0, MeasureSpec.getSize(widthMeasureSpec)
                        - getPaddingLeft() - getPaddingRight());
                int w1 = naturalButtonWidth(first) + bufferPx;
                int w2 = naturalButtonWidth(second) + bufferPx;
                boolean wantStack = fillWidthWhenHorizontal
                        ? shouldStackAboutButtons(availW, w1, w2, hGapPx)
                        : shouldStackWrapButtons(availW, w1, w2, hGapPx);
                if (stackedState == null || stackedState != wantStack) {
                    applyMode(wantStack);
                }
            }
            super.onMeasure(widthMeasureSpec, heightMeasureSpec);
            int h1 = first.getMeasuredHeight();
            int h2 = second.getMeasuredHeight();
            int maxH = Math.max(h1, h2);
            if (h1 != h2 && maxH > 0) {
                if (h1 < maxH) {
                    first.measure(MeasureSpec.makeMeasureSpec(first.getMeasuredWidth(), MeasureSpec.EXACTLY),
                            MeasureSpec.makeMeasureSpec(maxH, MeasureSpec.EXACTLY));
                }
                if (h2 < maxH) {
                    second.measure(MeasureSpec.makeMeasureSpec(second.getMeasuredWidth(), MeasureSpec.EXACTLY),
                            MeasureSpec.makeMeasureSpec(maxH, MeasureSpec.EXACTLY));
                }
                int padV = getPaddingTop() + getPaddingBottom();
                int totalH = Boolean.TRUE.equals(stackedState)
                        ? padV + maxH * 2 + vGapPx
                        : padV + maxH;
                setMeasuredDimension(getMeasuredWidth(), resolveSize(totalH, heightMeasureSpec));
            }
        }
    }

    private Button buildAboutPillButton(String label, String tag, int viewId) {
        Button btn = new Button(this);
        btn.setId(viewId);
        btn.setText(label);
        btn.setAllCaps(false);
        btn.setSingleLine(true);
        btn.setTextSize(15);
        btn.setTextColor(Color.WHITE);
        btn.setBackground(GlassUi.glassPillButton(this));
        btn.setPadding(dp(22), dp(10), dp(22), dp(10));
        btn.setTag(tag);
        return btn;
    }

    private void openExternalLinkDialog(String title, String url, View returnFocus) {
        Intent browser = new Intent(Intent.ACTION_VIEW, Uri.parse(url));
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setGravity(Gravity.CENTER_HORIZONTAL);
        box.setPadding(dp(24), dp(20), dp(24), dp(12));

        ImageView qr = new ImageView(this);
        qr.setImageBitmap(picture(QrCode.encode(url, QrCode.ECC_M)));
        box.addView(qr, new LinearLayout.LayoutParams(dp(190), dp(190)));

        TextView link = new TextView(this);
        link.setText(url);
        link.setTextSize(14);
        link.setTextColor(0xFF64D2FF);
        link.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(12);
        box.addView(link, lp);

        AlertDialog.Builder b = new AlertDialog.Builder(this)
                .setTitle(title)
                .setView(box)
                .setNegativeButton(R.string.btn_back, null);
        if (browser.resolveActivity(getPackageManager()) != null) {
            b.setPositiveButton(R.string.about_open_browser, (d, w) -> {
                try { startActivity(browser); } catch (Exception ignored) {}
            });
        }
        AlertDialog dlg = b.create();
        if (returnFocus != null) {
            dlg.setOnDismissListener(d -> returnFocus.post(returnFocus::requestFocus));
        }
        Lang.showDialog(this, dlg);
    }

    // =========================================================================
    // Helpers (In-Place Cycling, D-Pad Left/Right, Language Labels)
    // =========================================================================

    private void adjustTimingShift(LinearLayout timingRow, int step) {
        int now = Math.max(-5000, Math.min(5000, prefs.getInt("shift", 0) + step));
        prefs.edit().putInt("shift", now).apply();
        GlassUi.setCycleValue(timingRow, timingValue());
    }

    void bindCycle(LinearLayout rowView, String[] values, Getter getter, Setter setter, Formatter formatter) {
        Runnable stepFwd = () -> {
            if (!rowView.isEnabled()) return;
            String next = stepIn(values, getter.get(), 1);
            setter.set(next);
            GlassUi.setCycleValue(rowView, formatter.format(next));
        };
        Runnable stepBack = () -> {
            if (!rowView.isEnabled()) return;
            String next = stepIn(values, getter.get(), -1);
            setter.set(next);
            GlassUi.setCycleValue(rowView, formatter.format(next));
        };
        rowView.setOnClickListener(v -> stepFwd.run());
        rowView.setOnKeyListener((v, code, e) -> {
            if (!v.isEnabled()) return false;
            int delta = code == KeyEvent.KEYCODE_DPAD_LEFT ? -1 : code == KeyEvent.KEYCODE_DPAD_RIGHT ? 1 : 0;
            if (delta == 0) return false;
            if (e.getAction() == KeyEvent.ACTION_DOWN) {
                if (delta < 0) stepBack.run(); else stepFwd.run();
            }
            return true;
        });
        GlassUi.bindCycleTouch(rowView, stepBack, stepFwd, stepFwd, false);
    }

    private interface IntGetter { int get(); }
    private interface IntSetter { void set(int value); }

    private void bindScaleRow(LinearLayout rowView, IntGetter getter, IntSetter setter) {
        Runnable stepWrap = () -> {
            if (!rowView.isEnabled()) return;
            int cur = getter.get();
            int next = cur >= CaptionView.SCALE_MAX ? CaptionView.SCALE_MIN : CaptionView.clampScale(cur + CaptionView.SCALE_STEP);
            setter.set(next);
            GlassUi.setCycleValue(rowView, next + "%");
        };
        Runnable stepBack = () -> {
            if (!rowView.isEnabled()) return;
            int next = CaptionView.clampScale(getter.get() - CaptionView.SCALE_STEP);
            setter.set(next);
            GlassUi.setCycleValue(rowView, next + "%");
        };
        Runnable stepFwd = () -> {
            if (!rowView.isEnabled()) return;
            int next = CaptionView.clampScale(getter.get() + CaptionView.SCALE_STEP);
            setter.set(next);
            GlassUi.setCycleValue(rowView, next + "%");
        };
        rowView.setOnClickListener(v -> stepWrap.run());
        rowView.setOnKeyListener((v, code, e) -> {
            if (!v.isEnabled()) return false;
            int step = code == KeyEvent.KEYCODE_DPAD_LEFT ? -CaptionView.SCALE_STEP
                    : code == KeyEvent.KEYCODE_DPAD_RIGHT ? CaptionView.SCALE_STEP : 0;
            if (step == 0) return false;
            if (e.getAction() == KeyEvent.ACTION_DOWN) {
                if (step < 0) stepBack.run(); else stepFwd.run();
            }
            return true;
        });
        GlassUi.bindCycleTouch(rowView, stepBack, stepFwd, stepWrap, false);
    }

    private static boolean isSubLangNativeLabel(String code) {
        if (code == null) return false;
        switch (code) {
            case "off":
            case "src":
            case "zh-TW":
            case "zh-CN":
            case "en":
            case "ja":
            case "ko":
                return false;
            default:
                return true;
        }
    }

    private static Locale[] subLangPickerLocales(String[] codes) {
        Locale[] out = new Locale[codes.length];
        for (int i = 0; i < codes.length; i++) {
            if (isSubLangNativeLabel(codes[i])) out[i] = Lang.localeFor(codes[i]);
        }
        return out;
    }

    private String subLangName(String code) {
        if (code == null || "off".equals(code)) return getString(R.string.lang_off);
        switch (code) {
            case "zh-TW": return getString(R.string.lang_zh_tw);
            case "zh-CN": return getString(R.string.lang_zh_cn);
            case "en": return getString(R.string.lang_en);
            case "ja": return getString(R.string.lang_ja);
            case "ko": return getString(R.string.lang_ko);
            case "src": return getString(R.string.lang_src);
            default:
                for (String[] lang : Lang.SUBTITLE_LANGUAGES) {
                    if (lang[0].equals(code)) return lang[1];
                }
                return code;
        }
    }

    private String posName(String code) {
        if ("bottom_edge".equals(code)) return getString(R.string.pos_bottom_edge);
        if ("bottom_high".equals(code)) return getString(R.string.pos_bottom_high);
        if ("top_low".equals(code)) return getString(R.string.pos_top_low);
        if ("top".equals(code)) return getString(R.string.pos_top);
        if ("top_edge".equals(code)) return getString(R.string.pos_top_edge);
        if ("follow".equals(code)) return getString(R.string.pos_follow);
        return getString(R.string.pos_bottom);
    }


    private String srcModeName(String code) {
        if ("online_first".equals(code)) return getString(R.string.src_online_first);
        if ("ai_first".equals(code)) return getString(R.string.src_ai_first);
        return getString(R.string.src_auto);
    }

    private String updateModeName(String code) {
        if (Updater.MODE_AUTO_UPDATE.equals(code)) return getString(R.string.update_auto_update);
        if (Updater.MODE_OFF.equals(code)) return getString(R.string.update_off);
        return getString(R.string.update_auto_check);
    }

    private String timingValue() {
        int ms = prefs.getInt("shift", 0);
        if (ms == 0) return getString(R.string.timing_standard);
        float sec = Math.abs(ms) / 1000f;
        return ms < 0 ? getString(R.string.timing_early, sec) : getString(R.string.timing_late, sec);
    }

    private static String stepIn(String[] arr, String cur, int delta) {
        int i = Arrays.asList(arr).indexOf(cur);
        if (i < 0) i = 0;
        return arr[(i + delta + arr.length) % arr.length];
    }

    void closeKeyPage() {
        keepKeyPageInBackground = false;
        if (keyPage != null) keyPage.close();
        keyPage = null;
    }

    static Bitmap picture(QrCode q) {
        int n = q.size + 8;
        int w = n * 8;
        int[] px = new int[w * w];
        for (int y = 0; y < w; y++) {
            int qy = y / 8 - 4;
            int rowOff = y * w;
            for (int x = 0; x < w; x++) {
                px[rowOff + x] = q.get(x / 8 - 4, qy) ? Color.BLACK : Color.WHITE;
            }
        }
        Bitmap b = Bitmap.createBitmap(w, w, Bitmap.Config.RGB_565);
        b.setPixels(px, 0, w, 0, 0, w, w);
        return b;
    }

    <T> void run(String doing, Work<T> work, Done<T> done) {
        if (busy || worker.isShutdown()) return;
        busy = true;
        setStatus(doing, Color.WHITE);
        TextView mine = status;
        worker.execute(() -> {
            try {
                T r = work.run();
                ui(() -> { busy = false; if (mine == status) done.with(r); });
            } catch (Exception e) {
                ui(() -> {
                    busy = false;
                    if (mine != status) return;
                    say(explain(e), false);
                });
            }
        });
    }

    String explain(Exception e) {
        if (e instanceof Emby.Failure) {
            Emby.Failure f = (Emby.Failure) e;
            String target = f.target == null || f.target.isEmpty() ? "" : f.target;
            if (f.reason == Emby.Failure.Reason.BAD_CREDENTIALS || f.code == 401) {
                return f.reason == Emby.Failure.Reason.MISSING_CREDENTIALS
                        ? getString(R.string.err_missing_credentials)
                        : getString(R.string.err_bad_credentials);
            }
            if (f.reason == Emby.Failure.Reason.EMPTY_HOST) return getString(R.string.err_empty_host);
            if (f.reason == Emby.Failure.Reason.SERVER_NOT_FOUND) {
                return target.isEmpty() ? getString(R.string.err_server_not_found_generic) : getString(R.string.err_server_not_found, target);
            }
            if (f.reason == Emby.Failure.Reason.NOT_SERVER) {
                return target.isEmpty() ? getString(R.string.err_server_not_found_generic) : getString(R.string.err_not_server, target);
            }
            if (f.reason == Emby.Failure.Reason.KODI_UNREACHABLE) return getString(R.string.err_kodi_local_unreachable);
            if (f.reason == Emby.Failure.Reason.REDIRECT_FAILED) return getString(R.string.err_redirect_failed);
            if (f.reason == Emby.Failure.Reason.FILE_TOO_LARGE) return getString(R.string.err_file_too_large);
            if (f.reason == Emby.Failure.Reason.HTTP_ERROR && f.code > 0) return getString(R.string.err_http_code, f.code);
            if (f.code > 0) return getString(R.string.err_http_code, f.code);
            return f.getMessage() != null && !f.getMessage().isEmpty() ? f.getMessage() : getString(R.string.err_conn_failed_generic);
        }
        if (e instanceof UnknownHostException) return getString(R.string.err_host_not_found);
        if (e instanceof SocketTimeoutException) return getString(R.string.err_timeout);
        if (e instanceof SSLException) return getString(R.string.err_ssl);
        if (e.getClass() == IOException.class && e.getMessage() != null && !e.getMessage().isEmpty()) return e.getMessage();
        return getString(R.string.err_conn_failed, e.getClass().getSimpleName());
    }

    void ui(Runnable r) { runOnUiThread(() -> { if (!isDestroyed()) r.run(); }); }

    /**
     * Computes the target scrollY when entering or reloading a page.
     * Switching to a different page always starts at 0; reloading the same page preserves prior scrollY.
     */
    static int initialPageScrollY(String previousPageKey, String nextPageKey, int currentScrollY) {
        return initialPageScrollY(previousPageKey, nextPageKey, currentScrollY, 0);
    }

    static int initialPageScrollY(String previousPageKey, String nextPageKey, int currentScrollY, int savedTargetScrollY) {
        if (previousPageKey != null && previousPageKey.equals(nextPageKey)) {
            return Math.max(0, currentScrollY);
        }
        return Math.max(0, savedTargetScrollY);
    }

    /**
     * Computes the ScrollView Y delta needed when focus moves to a child.
     * In D-pad / non-touch mode, if the focused item is already completely visible when scrollY = 0
     * (childBottom <= viewportHeight), returns -currentScrollY so the page scrolls back to the top
     * and keeps the page title fully visible. Touch scrolling is left unaffected.
     */
    static int computeFocusScrollDelta(
            int currentScrollY,
            int viewportHeight,
            int childTop,
            int childBottom,
            boolean touchMode) {
        if (viewportHeight <= 0) return 0;
        if (!touchMode && childBottom <= viewportHeight) {
            return -currentScrollY;
        }
        int screenTop = currentScrollY;
        int screenBottom = currentScrollY + viewportHeight;
        if (childBottom > screenBottom && childTop > screenTop) {
            return (childBottom - childTop > viewportHeight)
                    ? (childTop - screenTop)
                    : (childBottom - screenBottom);
        }
        if (childTop < screenTop && childBottom < screenBottom) {
            return (childBottom - childTop > viewportHeight)
                    ? (childBottom - screenBottom)
                    : (childTop - screenTop);
        }
        return 0;
    }

    enum SidecarReturnAction {
        ENABLE,
        SHOW_ADB_FALLBACK,
        SHOW_FIND_APP_RETRY
    }

    static SidecarReturnAction resolveSidecarReturnAction(
            boolean granted,
            boolean isFireTvOrAmazon,
            boolean settingsOpenFailed) {
        if (granted) return SidecarReturnAction.ENABLE;
        if (isFireTvOrAmazon || settingsOpenFailed) return SidecarReturnAction.SHOW_ADB_FALLBACK;
        return SidecarReturnAction.SHOW_FIND_APP_RETRY;
    }

    static boolean shouldUseDirectAdbForSidecar(boolean isFireTvFeature, String appAllFilesPkg, String allFilesPkg) {
        if (isFireTvFeature) return true;
        if (appAllFilesPkg != null && appAllFilesPkg.toLowerCase(java.util.Locale.ROOT).startsWith("com.amazon.")) return true;
        return allFilesPkg != null && allFilesPkg.toLowerCase(java.util.Locale.ROOT).startsWith("com.amazon.");
    }

    static String formatSupportedAppsText(String[] apps) {
        if (apps == null || apps.length == 0) return "";
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < apps.length; i++) {
            if (apps[i] == null || apps[i].isEmpty()) continue;
            if (sb.length() > 0) sb.append("\u00A0· ");
            sb.append(apps[i].replace(' ', '\u00A0').replace('-', '\u2011'));
        }
        return sb.toString();
    }

    static final class PageScrollView extends ScrollView {
        PageScrollView(Context c) { super(c); }

        @Override protected int computeScrollDeltaToGetChildRectOnScreen(android.graphics.Rect rect) {
            if (getChildCount() == 0) return 0;
            int viewportHeight = getHeight() - getPaddingTop() - getPaddingBottom();
            int delta = computeFocusScrollDelta(getScrollY(), viewportHeight, rect.top, rect.bottom, isInTouchMode());
            int contentHeight = getChildAt(0).getHeight();
            int maxScroll = Math.max(0, contentHeight - viewportHeight);
            int target = Math.max(0, Math.min(maxScroll, getScrollY() + delta));
            return target - getScrollY();
        }
    }

    TextView createStatusText(LinearLayout parent, String initialText, int sp, int color, int topMarginDp) {
        TextView t = new TextView(this);
        t.setTextSize(sp);
        t.setTextColor(color);
        boolean empty = initialText == null || initialText.isEmpty();
        t.setText(empty ? "" : initialText);
        t.setVisibility(empty ? View.GONE : View.VISIBLE);
        parent.addView(t, row(topMarginDp));
        return t;
    }

    void setStatus(TextView tv, String text, int color) {
        if (tv == null) return;
        boolean empty = text == null || text.isEmpty();
        tv.setText(empty ? "" : text);
        tv.setTextColor(color);
        tv.setVisibility(empty ? View.GONE : View.VISIBLE);
    }

    void setStatus(String text, int color) {
        setStatus(status, text, color);
    }

    void say(String s, boolean good) {
        setStatus(status, s, good ? GlassUi.GREEN : GlassUi.RED_TEXT);
    }

    void start(String title, Runnable goBack) {
        start(title, title, goBack);
    }

    void start(String pageKey, String title, Runnable goBack) {
        String nextPageKey = pageKey == null ? "" : pageKey;
        int savedY = pendingRestoreScrollY >= 0 ? pendingRestoreScrollY : 0;
        pendingRestoreScrollY = -1;
        int targetScrollY = initialPageScrollY(currentPageKey, nextPageKey, scroll == null ? 0 : scroll.getScrollY(), savedY);
        currentPageKey = nextPageKey;
        lastSingleColPhone = useSingleColumnPhone();
        pageRebuilder = null;
        pageKeyHandler = null;
        clearTwoPaneFocusListener();
        busy = false;
        pinPolling = false;
        pinPollGen++;
        stopPermissionsPoller();
        onPermissionsPage = false;
        permissionsPairCardOpen = false;
        permPairCardLocation = PairCardLocation.NONE;
        permPairCardView = null;
        permAllDoneLockTop = false;
        permStatusBanner = null;
        permOverlayRow = permNotifRow = permUsageRow = permBatteryRow = permDirectRow = permPairRow = permBackRow = null;
        onOtherPlayersPane = false;
        otherPlayersRightPane = null;
        otherPlayersCardRef = null;
        otherPlayersCountView = null;
        platBackBtnId = View.NO_ID;
        status = null;
        closeKeyPage();
        clearPreview();
        back = goBack;
        page.removeAllViews();
        page.setTouchDelegate(null);
        if (scroll != null) {
            scroll.scrollTo(0, targetScrollY);
            final int restoreY = targetScrollY;
            final String keySnap = nextPageKey;
            scroll.post(() -> {
                if (!keySnap.equals(currentPageKey) || scroll == null || scroll.getChildCount() == 0) return;
                if (permAllDoneLockTop) {
                    scroll.scrollTo(0, 0);
                    return;
                }
                int vh = scroll.getHeight() - scroll.getPaddingTop() - scroll.getPaddingBottom();
                int maxScroll = Math.max(0, scroll.getChildAt(0).getHeight() - vh);
                if (restoreY > 0) {
                    scroll.scrollTo(0, Math.min(restoreY, maxScroll));
                } else {
                    View focused = getCurrentFocus();
                    if (focused != null && !scroll.isInTouchMode()) {
                        android.graphics.Rect r = new android.graphics.Rect();
                        focused.getDrawingRect(r);
                        try {
                            scroll.offsetDescendantRectToMyCoords(focused, r);
                            int delta = computeFocusScrollDelta(scroll.getScrollY(), vh, r.top, r.bottom, false);
                            int target = Math.max(0, Math.min(maxScroll, scroll.getScrollY() + delta));
                            if (target != scroll.getScrollY()) scroll.scrollTo(0, target);
                        } catch (IllegalArgumentException ignored) {}
                    }
                }
            });
        }
        if (title != null && !title.isEmpty()) {
            TextView t = text(title, 28, Color.WHITE);
            t.setTypeface(Typeface.DEFAULT_BOLD);
        }
    }

    TextView text(String s, int sp, int color) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(sp);
        t.setTextColor(color);
        page.addView(t, row(6));
        return t;
    }

    EditText inlineField(LinearLayout parent, String hint, int type) {
        EditText e = new EditText(this);
        e.setHint(hint);
        e.setSingleLine(true);
        e.setInputType(type);
        e.setTextSize(16);
        e.setTextColor(Color.WHITE);
        e.setHintTextColor(GlassUi.MUTED);
        e.setImeOptions(EditorInfo.IME_ACTION_NEXT | EditorInfo.IME_FLAG_NO_EXTRACT_UI);
        e.setBackground(GlassUi.defaultCard(this));
        e.setPadding(dp(14), dp(11), dp(14), dp(11));
        parent.addView(e, row(10));
        return e;
    }

    EditText field(String hint, int type) {
        return inlineField(page, hint, type);
    }

    Button primaryBtn(String label, View.OnClickListener click) {
        Button b = new Button(this);
        b.setText(label);
        b.setAllCaps(false);
        b.setTextSize(17);
        b.setTextColor(Color.WHITE);
        b.setBackground(GlassUi.primaryButton(this));
        b.setPadding(dp(22), dp(12), dp(22), dp(12));
        b.setOnClickListener(click);
        return b;
    }

    static final int HELP_BUTTON_SIZE_DP = 28;
    static final int HELP_BUTTON_GAP_DP = 10;
    static final int HELP_BUTTON_MIN_TOUCH_DP = 44;


    /** Pure TV D-pad focus wiring between a page header "?" help button and the first content row. */
    static final class TvHelpFocusWiring {
        final int firstCardUpId;
        final int firstSignOutUpId;
        final int helpDownId;
        final int helpLeftId;
        final int helpRightId;
        final int helpUpId;

        TvHelpFocusWiring(int firstCardUpId, int firstSignOutUpId,
                int helpDownId, int helpLeftId, int helpRightId, int helpUpId) {
            this.firstCardUpId = firstCardUpId;
            this.firstSignOutUpId = firstSignOutUpId;
            this.helpDownId = helpDownId;
            this.helpLeftId = helpLeftId;
            this.helpRightId = helpRightId;
            this.helpUpId = helpUpId;
        }
    }

    static TvHelpFocusWiring computeTvHelpFocusWiring(int helpBtnId, int firstItemId) {
        return new TvHelpFocusWiring(
                helpBtnId,
                helpBtnId,
                firstItemId,
                helpBtnId,
                helpBtnId,
                helpBtnId);
    }

    /** Wires TV D-pad UP from the first row to the header "?" button and DOWN/trapped L/R/U on "?". */
    void wireTvHelpFocus(TextView helpBtn, View firstItem, View firstRowSecondary) {
        if (helpBtn == null || firstItem == null) return;
        if (helpBtn.getId() == View.NO_ID) helpBtn.setId(View.generateViewId());
        if (firstItem.getId() == View.NO_ID) firstItem.setId(View.generateViewId());
        TvHelpFocusWiring wiring = computeTvHelpFocusWiring(helpBtn.getId(), firstItem.getId());
        firstItem.setNextFocusUpId(wiring.firstCardUpId);
        if (firstRowSecondary != null) {
            if (firstRowSecondary.getId() == View.NO_ID) firstRowSecondary.setId(View.generateViewId());
            firstRowSecondary.setNextFocusUpId(wiring.firstSignOutUpId);
        }
        helpBtn.setNextFocusDownId(wiring.helpDownId);
        helpBtn.setNextFocusLeftId(wiring.helpLeftId);
        helpBtn.setNextFocusRightId(wiring.helpRightId);
        helpBtn.setNextFocusUpId(wiring.helpUpId);
    }

    /** Available vertical space in px after subtracting status bar and navigation bar. */
    int modalUsableHeightPx(View anchor, int fallbackHeightPx) {
        int usableH = fallbackHeightPx;
        if (Build.VERSION.SDK_INT >= 30) {
            android.view.WindowMetrics wm = getWindowManager().getCurrentWindowMetrics();
            android.graphics.Insets bars = wm.getWindowInsets()
                    .getInsets(android.view.WindowInsets.Type.systemBars());
            int h = wm.getBounds().height() - bars.top - bars.bottom;
            if (h > 0) usableH = h;
        } else {
            View decor = getWindow() != null ? getWindow().getDecorView() : null;
            if (decor != null) {
                android.graphics.Rect vis = new android.graphics.Rect();
                decor.getWindowVisibleDisplayFrame(vis);
                if (vis.height() > 0) usableH = vis.height();
            }
            android.view.WindowInsets wi = anchor.getRootWindowInsets();
            if (wi == null && decor != null) wi = decor.getRootWindowInsets();
            if (wi != null) {
                int insetH = fallbackHeightPx
                        - wi.getSystemWindowInsetTop() - wi.getSystemWindowInsetBottom();
                if (insetH > 0) usableH = Math.min(usableH, insetH);
            }
        }
        return usableH;
    }

    /** Shared GlassUi modal wrapper enforcing status/nav-bar-aware max height and centered panel width. */
    FrameLayout createGlassModalWrapper() {
        return createGlassModalWrapper(540);
    }

    /** Shared GlassUi modal wrapper with configurable max panel width in dp. */
    FrameLayout createGlassModalWrapper(final int maxWidthDp) {
        FrameLayout wrapper = new FrameLayout(this) {
            @Override protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
                int sw = getResources().getDisplayMetrics().widthPixels;
                int wMode = MeasureSpec.getMode(widthMeasureSpec);
                int specW = MeasureSpec.getSize(widthMeasureSpec);
                if ((wMode == MeasureSpec.AT_MOST || wMode == MeasureSpec.EXACTLY) && specW > 0) {
                    sw = Math.min(sw, specW);
                }
                int sh = getResources().getDisplayMetrics().heightPixels;
                int usableH = modalUsableHeightPx(this, sh);
                int hMode = MeasureSpec.getMode(heightMeasureSpec);
                int specH = MeasureSpec.getSize(heightMeasureSpec);
                if ((hMode == MeasureSpec.AT_MOST || hMode == MeasureSpec.EXACTLY) && specH > 0) {
                    usableH = Math.min(usableH, specH);
                }
                int padH = dp(16);
                int cardW = centerPanelWidth(sw, dp(maxWidthDp), dp(260), padH * 2);
                if (getChildCount() > 0) {
                    View child = getChildAt(0);
                    FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) child.getLayoutParams();
                    if (lp.width != cardW) {
                        lp.width = cardW;
                        child.setLayoutParams(lp);
                    }
                }
                int maxH = Math.max(dp(180), usableH);
                super.onMeasure(
                        MeasureSpec.makeMeasureSpec(sw, MeasureSpec.EXACTLY),
                        MeasureSpec.makeMeasureSpec(maxH, MeasureSpec.AT_MOST));
            }
        };
        wrapper.setPadding(dp(16), dp(16), dp(16), dp(16));
        return wrapper;
    }

    /** Shared scrollable modal body: caps at remaining height on landscape phone and auto-shrinks when short. */
    ScrollView createGlassModalScroll() {
        ScrollView listScroll = new ScrollView(this) {
            @Override protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
                int sh = getResources().getDisplayMetrics().heightPixels;
                int preferredMaxH = Math.min(dp(440), (int) (sh * 0.56f));
                int mode = MeasureSpec.getMode(heightMeasureSpec);
                int availH = (mode == MeasureSpec.EXACTLY || mode == MeasureSpec.AT_MOST)
                        ? MeasureSpec.getSize(heightMeasureSpec)
                        : preferredMaxH;
                int maxListH = Math.max(0, Math.min(availH, preferredMaxH));
                super.onMeasure(widthMeasureSpec,
                        MeasureSpec.makeMeasureSpec(maxListH, MeasureSpec.AT_MOST));
            }
        };
        listScroll.setVerticalScrollBarEnabled(true);
        listScroll.setSmoothScrollingEnabled(true);
        listScroll.setFocusable(false);
        return listScroll;
    }

    /**
     * Shared page title row with an inline circular "?" help button immediately to its right.
     * On touch devices, expands the hit area to at least 44dp via TouchDelegate without increasing
     * the header row height or changing the gap to the cards below.
     */
    TextView addTitleWithHelp(String titleText, String helpPageId, boolean isTv) {
        LinearLayout titleRow = new LinearLayout(this);
        titleRow.setOrientation(LinearLayout.HORIZONTAL);
        titleRow.setGravity(Gravity.CENTER_VERTICAL);

        TextView titleTv = new TextView(this);
        titleTv.setText(titleText);
        titleTv.setTextSize(28);
        titleTv.setTypeface(Typeface.DEFAULT_BOLD);
        titleTv.setTextColor(Color.WHITE);
        titleRow.addView(titleTv, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        final TextView helpBtn = new TextView(this);
        helpBtn.setId(View.generateViewId());
        helpBtn.setText("?");
        helpBtn.setTextSize(15f);
        helpBtn.setTypeface(Typeface.DEFAULT_BOLD);
        helpBtn.setTextColor(GlassUi.helpButtonTextColors());
        helpBtn.setGravity(Gravity.CENTER);
        helpBtn.setIncludeFontPadding(false);
        helpBtn.setFocusable(true);
        helpBtn.setClickable(true);
        helpBtn.setContentDescription(HelpContent.loadTitle(this, helpPageId));
        helpBtn.setTag("page_help");
        helpBtn.setBackground(GlassUi.helpCircleButton(this));

        LinearLayout.LayoutParams hlp = new LinearLayout.LayoutParams(
                dp(HELP_BUTTON_SIZE_DP), dp(HELP_BUTTON_SIZE_DP));
        hlp.leftMargin = dp(HELP_BUTTON_GAP_DP);
        titleRow.addView(helpBtn, hlp);

        page.addView(titleRow, row(6));

        if (!isTv) {
            final int minTouchPx = dp(HELP_BUTTON_MIN_TOUCH_DP);
            titleRow.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> {
                if (helpBtn.getWidth() <= 0 || helpBtn.getHeight() <= 0) return;
                android.graphics.Rect rect = new android.graphics.Rect();
                helpBtn.getDrawingRect(rect);
                try {
                    page.offsetDescendantRectToMyCoords(helpBtn, rect);
                } catch (IllegalArgumentException ignored) {
                    return;
                }
                int extraW = Math.max(0, minTouchPx - rect.width());
                int extraH = Math.max(0, minTouchPx - rect.height());
                rect.inset(-(extraW + 1) / 2, -(extraH + 1) / 2);
                page.setTouchDelegate(new android.view.TouchDelegate(rect, helpBtn));
            });
        } else {
            helpBtn.setOnFocusChangeListener((v, hasFocus) -> {
                if (hasFocus && scroll != null) scroll.scrollTo(0, 0);
            });
        }

        helpBtn.setOnClickListener(v -> showHelpDialog(helpPageId, helpBtn));
        return helpBtn;
    }

    /**
     * Equal-height two-column container for the wide (>=720dp) help modal.
     * Follows EqualHeightSplitLayout's measurement rules and locks pane height to the larger of
     * the full question list and the tallest answer across all items so switching questions never
     * causes the dialog height to jump, while capping at available height on landscape phones.
     */
    private final class HelpSplitLayout extends ViewGroup {
        private final int gapPx;
        private final List<HelpContent.Item> items;
        private final LinearLayout leftList;
        private final LinearLayout measureBox;
        private final TextView measureQ;
        private final TextView measureA;
        private final TextView rightBodyTv;
        private final int[] selectedIdx;
        private final float[] itemAnswerSp;
        private int cachedRightW = -1;
        private int cachedAvailH = -1;
        private int cachedMaxRightH = 0;

        HelpSplitLayout(int gapPx, List<HelpContent.Item> items, LinearLayout leftList,
                java.util.Locale uiLoc, TextView rightBodyTv, int[] selectedIdx) {
            super(MainActivity.this);
            this.gapPx = gapPx;
            this.items = items;
            this.leftList = leftList;
            this.rightBodyTv = rightBodyTv;
            this.selectedIdx = selectedIdx;
            this.itemAnswerSp = new float[items.size()];
            java.util.Arrays.fill(this.itemAnswerSp, HelpContent.WIDE_ANSWER_SP);

            this.measureBox = new LinearLayout(MainActivity.this);
            this.measureBox.setOrientation(LinearLayout.VERTICAL);
            this.measureBox.setPadding(dp(16), dp(14), dp(16), dp(14));

            this.measureQ = new TextView(MainActivity.this);
            this.measureQ.setTextSize(HelpContent.WIDE_TITLE_SP);
            this.measureQ.setTypeface(Typeface.DEFAULT_BOLD);
            Lang.applyTextLocale(this.measureQ, uiLoc);
            this.measureBox.addView(this.measureQ);

            this.measureA = new TextView(MainActivity.this);
            this.measureA.setTextSize(HelpContent.WIDE_ANSWER_SP);
            this.measureA.setLineSpacing(dp(3), 1.08f);
            Lang.applyTextLocale(this.measureA, uiLoc);
            this.measureBox.addView(this.measureA, row(8));
        }

        float getAnswerSp(int idx) {
            return (idx >= 0 && idx < itemAnswerSp.length) ? itemAnswerSp[idx] : HelpContent.WIDE_ANSWER_SP;
        }

        private int computeMaxRightHeight(int rightWidthPx, int innerAvailH) {
            if (rightWidthPx == cachedRightW && innerAvailH == cachedAvailH) return cachedMaxRightH;
            int maxH = 0;
            int wSpec = MeasureSpec.makeMeasureSpec(Math.max(0, rightWidthPx), MeasureSpec.EXACTLY);
            int hSpec = MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED);
            float[] candidates = HelpContent.WIDE_ANSWER_CANDIDATE_SP;
            int[] heights = new int[candidates.length];
            for (int i = 0; i < items.size(); i++) {
                HelpContent.Item item = items.get(i);
                measureQ.setText(item.question);
                measureA.setText(item.answer);
                for (int c = 0; c < candidates.length; c++) {
                    measureA.setTextSize(candidates[c]);
                    measureBox.measure(wSpec, hSpec);
                    heights[c] = measureBox.getMeasuredHeight();
                }
                float chosenSp = HelpContent.selectAnswerTextSizeSp(heights, innerAvailH);
                itemAnswerSp[i] = chosenSp;
                int chosenH = heights[heights.length - 1];
                for (int c = 0; c < candidates.length; c++) {
                    if (candidates[c] == chosenSp) {
                        chosenH = heights[c];
                        break;
                    }
                }
                if (chosenH > maxH) maxH = chosenH;
            }
            cachedRightW = rightWidthPx;
            cachedAvailH = innerAvailH;
            cachedMaxRightH = maxH;
            if (rightBodyTv != null && selectedIdx != null && selectedIdx[0] >= 0 && selectedIdx[0] < itemAnswerSp.length) {
                final float targetSp = itemAnswerSp[selectedIdx[0]];
                rightBodyTv.post(() -> rightBodyTv.setTextSize(targetSp));
            }
            return maxH;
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
            View leftPane = getChildAt(0);
            View rightPane = getChildAt(1);
            int[] cols = HelpContent.computeHelpSplitColumns(innerW, gapPx);
            int leftW = cols[0];
            int rightW = cols[1];

            int leftPadH = leftPane.getPaddingLeft() + leftPane.getPaddingRight();
            int leftPadV = leftPane.getPaddingTop() + leftPane.getPaddingBottom();
            if (leftPane instanceof ViewGroup && ((ViewGroup) leftPane).getChildCount() > 0) {
                View inner = ((ViewGroup) leftPane).getChildAt(0);
                leftPadH += inner.getPaddingLeft() + inner.getPaddingRight();
                leftPadV += inner.getPaddingTop() + inner.getPaddingBottom();
            }
            leftList.measure(
                    MeasureSpec.makeMeasureSpec(Math.max(0, leftW - leftPadH), MeasureSpec.EXACTLY),
                    MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED));
            int leftNaturalH = leftList.getMeasuredHeight() + leftPadV;

            int hMode = MeasureSpec.getMode(heightMeasureSpec);
            int availH = (hMode == MeasureSpec.EXACTLY || hMode == MeasureSpec.AT_MOST)
                    ? Math.max(0, MeasureSpec.getSize(heightMeasureSpec) - padV)
                    : 0;

            int rightPadH = rightPane.getPaddingLeft() + rightPane.getPaddingRight();
            int rightPadV = rightPane.getPaddingTop() + rightPane.getPaddingBottom();
            int innerAvailH = availH > 0 ? Math.max(0, availH - rightPadV) : 0;
            int maxRightH = computeMaxRightHeight(Math.max(0, rightW - rightPadH), innerAvailH) + rightPadV;
            int finalH = HelpContent.computeHelpSplitHeight(leftNaturalH, maxRightH, availH);

            leftPane.measure(
                    MeasureSpec.makeMeasureSpec(leftW, MeasureSpec.EXACTLY),
                    MeasureSpec.makeMeasureSpec(finalH, MeasureSpec.EXACTLY));
            rightPane.measure(
                    MeasureSpec.makeMeasureSpec(rightW, MeasureSpec.EXACTLY),
                    MeasureSpec.makeMeasureSpec(finalH, MeasureSpec.EXACTLY));
            setMeasuredDimension(totalW, finalH + padV);
        }

        @Override protected void onLayout(boolean changed, int l, int t, int r, int b) {
            if (getChildCount() < 2) return;
            View leftPane = getChildAt(0);
            View rightPane = getChildAt(1);
            int pl = getPaddingLeft();
            int pt = getPaddingTop();
            int lw = leftPane.getMeasuredWidth();
            leftPane.layout(pl, pt, pl + lw, pt + leftPane.getMeasuredHeight());
            int rx = pl + lw + gapPx;
            rightPane.layout(rx, pt, rx + rightPane.getMeasuredWidth(), pt + rightPane.getMeasuredHeight());
        }
    }

    /**
     * Shared GlassUi help modal reading localized Q&A JSON on demand.
     * Uses a locked equal-height two-column split when available width >= 720dp (TV, phone landscape,
     * tablet) and a single-column accordion on portrait phones. Restores focus to anchorBtn on dismiss.
     */
    void showHelpDialog(String helpPageId, View anchorBtn) {
        final HelpContent.Page helpPage = HelpContent.load(this, helpPageId);
        final List<HelpContent.Item> items = helpPage.items;
        final java.util.Locale uiLoc = Lang.uiLocale(this);
        final android.util.DisplayMetrics dm = getResources().getDisplayMetrics();
        final int availWidthDp = Math.round(dm.widthPixels / Math.max(0.5f, dm.density));
        final boolean twoCol = HelpContent.useTwoColumnHelp(availWidthDp);
        final int modalMaxWidthDp = twoCol ? HelpContent.TWO_COLUMN_MAX_MODAL_WIDTH_DP : 540;

        final Dialog dlg = new Dialog(this);
        dlg.requestWindowFeature(Window.FEATURE_NO_TITLE);
        dlg.setCancelable(true);
        dlg.setCanceledOnTouchOutside(true);

        FrameLayout wrapper = createGlassModalWrapper(modalMaxWidthDp);

        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(GlassUi.rounded(this, GlassUi.CARD, GlassUi.CARD_BORDER, 20, 1));
        card.setPadding(dp(twoCol ? 18 : 16), dp(twoCol ? 14 : 16), dp(twoCol ? 18 : 4), dp(14));

        TextView titleTv = new TextView(this);
        titleTv.setText(helpPage.title);
        titleTv.setTextSize(twoCol ? 18f : 19f);
        titleTv.setTypeface(Typeface.DEFAULT_BOLD);
        titleTv.setTextColor(Color.WHITE);
        Lang.applyTextLocale(titleTv, uiLoc);
        LinearLayout.LayoutParams titleLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        if (!twoCol) titleLp.rightMargin = dp(12);
        card.addView(titleTv, titleLp);

        final TextView closeBtn = new TextView(this);
        closeBtn.setId(View.generateViewId());
        closeBtn.setText(getString(R.string.adb_help_close));
        closeBtn.setTextSize(14);
        closeBtn.setTypeface(Typeface.DEFAULT_BOLD);
        closeBtn.setTextColor(Color.WHITE);
        closeBtn.setGravity(Gravity.CENTER);
        closeBtn.setFocusable(true);
        closeBtn.setClickable(true);
        closeBtn.setBackground(GlassUi.glassPillButton(this));
        closeBtn.setPadding(dp(16), dp(9), dp(16), dp(9));
        closeBtn.setOnClickListener(v -> dlg.dismiss());
        closeBtn.setNextFocusDownId(closeBtn.getId());
        closeBtn.setNextFocusLeftId(closeBtn.getId());
        closeBtn.setNextFocusRightId(closeBtn.getId());

        final View[] initialFocusRef = new View[] { closeBtn };

        if (twoCol) {
            final FrameLayout leftFrame = new FrameLayout(this);
            leftFrame.setBackground(GlassUi.rounded(this, 0xFF242426, GlassUi.CARD_BORDER, 14, 1));
            leftFrame.setPadding(dp(6), dp(6), dp(2), dp(6));

            final ScrollView leftScroll = new ScrollView(this);
            leftScroll.setVerticalScrollBarEnabled(true);
            leftScroll.setScrollBarStyle(View.SCROLLBARS_OUTSIDE_OVERLAY);
            leftScroll.setSmoothScrollingEnabled(true);
            leftScroll.setFocusable(false);
            leftScroll.setPadding(0, 0, dp(6), 0);
            leftScroll.setClipToPadding(false);
            leftFrame.addView(leftScroll, new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

            final LinearLayout leftList = new LinearLayout(this);
            leftList.setOrientation(LinearLayout.VERTICAL);
            leftScroll.addView(leftList, new ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

            final ScrollView rightScroll = new ScrollView(this);
            rightScroll.setVerticalScrollBarEnabled(true);
            rightScroll.setSmoothScrollingEnabled(true);
            rightScroll.setFocusable(false);
            rightScroll.setBackground(GlassUi.rounded(this, 0xFF242426, GlassUi.CARD_BORDER, 14, 1));

            final LinearLayout rightBox = new LinearLayout(this);
            rightBox.setOrientation(LinearLayout.VERTICAL);
            rightBox.setPadding(dp(16), dp(14), dp(16), dp(14));

            final TextView rightTitleTv = new TextView(this);
            rightTitleTv.setTextSize(HelpContent.WIDE_TITLE_SP);
            rightTitleTv.setTypeface(Typeface.DEFAULT_BOLD);
            rightTitleTv.setTextColor(Color.WHITE);
            Lang.applyTextLocale(rightTitleTv, uiLoc);
            rightBox.addView(rightTitleTv);

            final TextView rightBodyTv = new TextView(this);
            rightBodyTv.setTextSize(HelpContent.WIDE_ANSWER_SP);
            rightBodyTv.setTextColor(0xFFE5E7EB);
            rightBodyTv.setLineSpacing(dp(3), 1.08f);
            Lang.applyTextLocale(rightBodyTv, uiLoc);
            rightBox.addView(rightBodyTv, row(8));

            rightScroll.addView(rightBox, new ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

            final int count = items.size();
            final TextView[] qRows = new TextView[count];
            final int[] selectedIdx = new int[] { -1 };
            final boolean[] closeFocused = new boolean[] { false };
            final HelpSplitLayout[] splitRef = new HelpSplitLayout[1];

            final Runnable syncQuestionVisuals = () -> {
                boolean showBar = TwoPaneFocusNav.shouldShowHelpQuestionBar(closeFocused[0]);
                for (int i = 0; i < count; i++) {
                    boolean isSel = (i == selectedIdx[0]);
                    qRows[i].setBackground(isSel && showBar
                            ? GlassUi.activeIndicatorCard(this, 0x00000000, 0x00000000, 12)
                            : GlassUi.whiteGlassCard(this, 0x00000000, 0x00000000, 12));
                    qRows[i].setTextColor(isSel ? Color.WHITE : GlassUi.MUTED);
                    qRows[i].setTypeface(isSel ? Typeface.DEFAULT_BOLD : Typeface.DEFAULT);
                }
            };

            final java.util.function.IntConsumer selectQuestion = idx -> {
                if (idx < 0 || idx >= count) return;
                if (selectedIdx[0] == idx) return;
                selectedIdx[0] = idx;
                syncQuestionVisuals.run();

                HelpContent.Item it = items.get(idx);
                rightTitleTv.setText(it.question);
                rightBodyTv.setTextSize(splitRef[0] != null ? splitRef[0].getAnswerSp(idx) : HelpContent.WIDE_ANSWER_SP);
                rightBodyTv.setText(it.answer);
                rightScroll.scrollTo(0, 0);
            };

            for (int i = 0; i < count; i++) {
                final int idx = i;
                TextView qRow = new TextView(this);
                qRow.setId(View.generateViewId());
                qRow.setText(items.get(i).question);
                qRow.setTextSize(HelpContent.WIDE_QUESTION_SP);
                qRow.setTextColor(GlassUi.secondaryTextColors());
                qRow.setSingleLine(true);
                qRow.setEllipsize(android.text.TextUtils.TruncateAt.END);
                qRow.setIncludeFontPadding(false);
                qRow.setFocusable(true);
                qRow.setClickable(true);
                qRow.setPadding(dp(10), dp(8), dp(10), dp(8));
                qRow.setBackground(GlassUi.whiteGlassCard(this, 0x00000000, 0x00000000, 12));
                Lang.applyTextLocale(qRow, uiLoc);
                qRow.setOnFocusChangeListener((v, hasFocus) -> {
                    if (hasFocus) {
                        closeFocused[0] = false;
                        selectQuestion.accept(idx);
                        syncQuestionVisuals.run();
                    }
                });
                qRow.setOnClickListener(v -> {
                    closeFocused[0] = false;
                    selectQuestion.accept(idx);
                    v.requestFocus();
                });
                qRows[i] = qRow;
                leftList.addView(qRow, row(i == 0 ? 0 : 4));
            }
            closeBtn.setOnFocusChangeListener((v, hasFocus) -> {
                closeFocused[0] = hasFocus;
                syncQuestionVisuals.run();
            });

            HelpSplitLayout split = new HelpSplitLayout(dp(12), items, leftList, uiLoc, rightBodyTv, selectedIdx);
            splitRef[0] = split;
            split.addView(leftFrame);
            split.addView(rightScroll);

            if (count > 0) {
                for (int i = 0; i < count; i++) {
                    qRows[i].setNextFocusLeftId(qRows[i].getId());
                    qRows[i].setNextFocusRightId(qRows[i].getId());
                    qRows[i].setNextFocusUpId(i == 0 ? qRows[0].getId() : qRows[i - 1].getId());
                    qRows[i].setNextFocusDownId(i == count - 1 ? closeBtn.getId() : qRows[i + 1].getId());
                }
                closeBtn.setNextFocusUpId(qRows[count - 1].getId());
                selectQuestion.accept(0);
                initialFocusRef[0] = qRows[0];
            } else {
                closeBtn.setNextFocusUpId(closeBtn.getId());
            }
            LinearLayout.LayoutParams splitLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f);
            splitLp.topMargin = dp(10);
            card.addView(split, splitLp);
        } else {
            final ScrollView contentScroll = createGlassModalScroll();
            contentScroll.setScrollBarStyle(View.SCROLLBARS_OUTSIDE_OVERLAY);
            contentScroll.setPadding(0, 0, dp(12), 0);
            contentScroll.setClipToPadding(false);
            final LinearLayout contentBox = new LinearLayout(this);
            contentBox.setOrientation(LinearLayout.VERTICAL);
            contentBox.setPadding(0, dp(2), 0, dp(2));

            final int count = items.size();
            final LinearLayout[] itemCards = new LinearLayout[count];
            final GlassUi.ChevronView[] chevrons = new GlassUi.ChevronView[count];
            final TextView[] answers = new TextView[count];
            final int[] expandedIdx = new int[] { -1 };

            final java.util.function.IntConsumer setExpanded = idx -> {
                int prev = expandedIdx[0];
                int next = (prev == idx) ? -1 : idx;
                expandedIdx[0] = next;
                if (prev >= 0 && prev < count) {
                    answers[prev].setVisibility(View.GONE);
                    chevrons[prev].setExpanded(false);
                    itemCards[prev].setBackground(GlassUi.whiteGlassCard(this, 0xFF242426, GlassUi.CARD_BORDER, 14));
                }
                if (next >= 0 && next < count) {
                    answers[next].setVisibility(View.VISIBLE);
                    chevrons[next].setExpanded(true);
                    itemCards[next].setBackground(GlassUi.whiteGlassCard(this, 0xFF242426, GlassUi.CARD_BORDER, 14));
                }
            };

            for (int i = 0; i < count; i++) {
                final int idx = i;
                HelpContent.Item it = items.get(i);

                LinearLayout itemCard = new LinearLayout(this);
                itemCard.setOrientation(LinearLayout.VERTICAL);
                itemCard.setBackground(GlassUi.whiteGlassCard(this, 0xFF242426, GlassUi.CARD_BORDER, 14));
                itemCard.setPadding(dp(14), dp(12), dp(14), dp(12));
                itemCard.setClickable(true);
                itemCard.setFocusable(true);

                LinearLayout headerRow = new LinearLayout(this);
                headerRow.setOrientation(LinearLayout.HORIZONTAL);
                headerRow.setGravity(Gravity.TOP);

                TextView qTv = new TextView(this);
                qTv.setText(it.question);
                qTv.setTextSize(14.5f);
                qTv.setTypeface(Typeface.DEFAULT_BOLD);
                qTv.setTextColor(Color.WHITE);
                Lang.applyTextLocale(qTv, uiLoc);
                LinearLayout.LayoutParams qlp = new LinearLayout.LayoutParams(
                        0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
                qlp.rightMargin = dp(8);
                headerRow.addView(qTv, qlp);

                GlassUi.ChevronView chevron = new GlassUi.ChevronView(this);
                int firstLineH = Math.max(dp(14), qTv.getLineHeight());
                headerRow.addView(chevron, new LinearLayout.LayoutParams(dp(14), firstLineH));

                itemCard.addView(headerRow);

                TextView aTv = new TextView(this);
                aTv.setText(it.answer);
                aTv.setTextSize(13.5f);
                aTv.setTextColor(0xFFE5E7EB);
                aTv.setLineSpacing(dp(2), 1f);
                aTv.setVisibility(View.GONE);
                Lang.applyTextLocale(aTv, uiLoc);
                itemCard.addView(aTv, row(8));

                itemCard.setOnClickListener(v -> setExpanded.accept(idx));

                itemCards[i] = itemCard;
                chevrons[i] = chevron;
                answers[i] = aTv;
                contentBox.addView(itemCard, row(i == 0 ? 0 : 8));
            }
            if (count > 0) {
                setExpanded.accept(0);
            }

            contentScroll.addView(contentBox, new ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            LinearLayout.LayoutParams scrollLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f);
            scrollLp.topMargin = dp(12);
            card.addView(contentScroll, scrollLp);
            closeBtn.setNextFocusUpId(closeBtn.getId());
        }

        LinearLayout.LayoutParams closeLp = row(10);
        if (!twoCol) closeLp.rightMargin = dp(12);
        card.addView(closeBtn, closeLp);

        int initW = centerPanelWidth(
                dm.widthPixels, dp(modalMaxWidthDp), dp(260), dp(32));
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
            if (anchorBtn != null) {
                anchorBtn.post(anchorBtn::requestFocus);
            }
        });

        dlg.show();
        initialFocusRef[0].post(initialFocusRef[0]::requestFocus);
    }

    LinearLayout.LayoutParams row(int topDp) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        p.topMargin = dp(topDp);
        return p;
    }

    int dp(int v) { return GlassUi.dp(this, v); }
}