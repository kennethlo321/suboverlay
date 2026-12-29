package com.suboverlay;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Bundle;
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
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import javax.net.ssl.SSLException;

/**
 * SubOverlay v1.0 — Glass Pro Launcher-style Android TV settings & onboarding framework.
 */
public class MainActivity extends Activity {
    private interface Work<T> { T run() throws Exception; }
    private interface Done<T> { void with(T result); }
    private interface Getter { String get(); }
    private interface Setter { void set(String value); }
    private interface Formatter { String format(String value); }
    private interface KeyTrap { boolean handle(KeyEvent event); }

    private static final int CENTER_PANEL_DP = 640;
    private static final int PICKER_ROWS = 5;
    private static final int PICKER_CHROME_DP = 180;
    private static final int CENTER_CHROME_DP = 230;

    private static final String[] MAIN_LANGS = {
            "zh-TW", "zh-CN", "en", "ja", "ko",
            "id", "cs", "de", "es", "fr", "it", "nl", "pl", "pt-BR",
            "vi", "tr", "ru", "uk", "hi", "th", "src"
    };
    private static final String[] SUB_LANGS = {
            "off", "src",
            "en", "zh-TW", "zh-CN", "ja", "ko",
            "id", "cs", "de", "es", "fr", "it", "nl", "pl", "pt-BR",
            "vi", "tr", "ru", "uk", "hi", "th"
    };
    private static final String[] MAIN_POS = {"bottom_edge", "bottom", "bottom_high", "top_low", "top", "top_edge"};
    private static final String[] SUB_POS = {"follow", "bottom_edge", "bottom", "bottom_high", "top_low", "top", "top_edge"};
    private static final String[] SRC_MODES = {"auto", "online_first", "ai_first"};
    private static final String[] BOOL_STATES = {"on", "off"};
    private static final String[] UPDATE_MODES = {Updater.MODE_AUTO_CHECK, Updater.MODE_AUTO_UPDATE, Updater.MODE_OFF};

    private final ExecutorService worker = Executors.newCachedThreadPool();
    private SharedPreferences prefs;
    private Emby emby;
    private LinearLayout page;
    private ScrollView scroll;
    private TextView status;
    private boolean busy;
    private volatile boolean installingUpdate;
    private Runnable back;
    private String typed;
    private KeyPage keyPage;
    private boolean keepKeyPageInBackground;
    private AdbSetup adbSetup;
    private boolean onPermissionsPage;
    private FrameLayout root;
    private FrameLayout onboardingOverlay;
    private KeyTrap onboardingKeyTrap;
    private CaptionView preview;
    private CaptionView subPreview;
    private volatile boolean pinPolling;
    private String lastMainFocus = "hero";
    private static java.lang.ref.WeakReference<MainActivity> activeInstance;

    static void notifyUpdateError(int msgRes) {
        MainActivity a = activeInstance != null ? activeInstance.get() : null;
        if (a != null) a.ui(() -> a.say(a.getString(msgRes), false));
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
                if (res == Updater.Check.NEWER && Updater.MODE_AUTO_UPDATE.equals(Updater.mode(this))) {
                    Updater.Release rel = Updater.available(this);
                    if (rel != null) {
                        try { Updater.install(this, rel, pct -> {}); } catch (Exception ignored) {}
                    }
                }
            }
        });

        page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setPadding(dp(56), dp(26), dp(56), dp(26));
        scroll = new ScrollView(this);
        scroll.setBackgroundColor(GlassUi.BG);
        scroll.setFillViewport(true);
        scroll.addView(page);
        root = new FrameLayout(this);
        root.setBackgroundColor(GlassUi.BG);
        root.addView(scroll);
        setContentView(root);

        if (OnboardingFlow.shouldShow(this)) {
            openOnboardingFlow();
        } else {
            showMain();
            if (Updater.shouldShowWhatsNew(this)) showWhatsNewOverlay();
        }
    }

    @Override protected void onResume() {
        super.onResume();
        if (OnboardingFlow.shouldShow(this) && onboardingOverlay == null) {
            openOnboardingFlow();
            return;
        }
        if (missingPermissions().isEmpty() && prefs.getBoolean("on", true)) CaptionService.wake(this);
        else CaptionService.shutdown(this);
        if (onPermissionsPage && missingPermissions().isEmpty()) {
            showPermissions(false, "perm_refresh");
        }
    }

    @Override protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == AdbSetup.VPN_REQUEST && adbSetup != null) {
            adbSetup.onVpnResult(resultCode == RESULT_OK);
        }
    }

    @Override public boolean dispatchKeyEvent(KeyEvent event) {
        if (onboardingKeyTrap != null && onboardingKeyTrap.handle(event)) return true;
        return super.dispatchKeyEvent(event);
    }

    @Override protected void onStop() {
        super.onStop();
        if (keyPage != null && !keepKeyPageInBackground) closeKeyPage();
    }

    @Override protected void onDestroy() {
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
        if (onboardingOverlay != null) {
            root.removeView(onboardingOverlay);
            onboardingOverlay = null;
        }
        scroll.setAlpha(1f);
        scroll.setDescendantFocusability(ViewGroup.FOCUS_AFTER_DESCENDANTS);
    }

    private android.graphics.drawable.GradientDrawable frostedCardBg() {
        android.graphics.drawable.GradientDrawable g = new android.graphics.drawable.GradientDrawable();
        g.setCornerRadius(dp(24));
        g.setColor(Color.argb(68, 255, 255, 255));
        g.setStroke(Math.max(1, dp(1)), Color.argb(140, 255, 255, 255));
        return g;
    }

    /** Centered 640dp frosted language picker shared by fresh-install onboarding (non-skippable) and in-app Language setting (Back returns). */
    private void showLanguageCard(boolean onboarding) {
        final String currentTag = Lang.get(this);
        final int count = Lang.LANGUAGES.length;
        String[] codes = new String[count];
        String[] labels = new String[count];
        for (int i = 0; i < count; i++) {
            codes[i] = Lang.LANGUAGES[i][0];
            labels[i] = Lang.LANGUAGES[i][1];
        }
        showFrostedLangPicker(
                onboarding ? OnboardingFlow.title() : getString(R.string.choose_language),
                onboarding ? "Choose your language" : OnboardingFlow.greetings().getOrDefault(currentTag, "Choose your language"),
                codes,
                labels,
                onboarding ? null : currentTag,
                onboarding,
                OnboardingFlow.greetings(),
                chosen -> {
                    Lang.set(MainActivity.this, chosen);
                    if (onboarding) {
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
            String currentCode,
            boolean onboarding,
            java.util.Map<String, String> dynamicSubtitles,
            Setter onChosen,
            Runnable onCancel) {
        clearOnboardingOverlay();
        scroll.setAlpha(0f);
        scroll.setDescendantFocusability(ViewGroup.FOCUS_BLOCK_DESCENDANTS);

        FrameLayout overlay = new FrameLayout(this);
        overlay.setBackgroundColor(onboarding ? Color.rgb(122, 127, 134) : GlassUi.BG);
        overlay.setClickable(true);
        overlay.setElevation(dp(100));

        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setGravity(Gravity.CENTER_HORIZONTAL);
        card.setPadding(dp(36), dp(28), dp(36), dp(28));
        card.setBackground(onboarding ? frostedCardBg() : GlassUi.rounded(this, GlassUi.CARD, GlassUi.CARD_BORDER, 24, 1));

        TextView title = new TextView(this);
        title.setText(titleText);
        title.setTextColor(Color.WHITE);
        title.setTextSize(26);
        title.setTypeface(null, Typeface.BOLD);
        title.setGravity(Gravity.CENTER);
        card.addView(title, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        TextView subtitle = new TextView(this);
        subtitle.setText(initialSubtitle);
        subtitle.setTextColor(onboarding ? Color.argb(220, 255, 255, 255) : GlassUi.MUTED);
        subtitle.setTextSize(15);
        subtitle.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams subLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        subLp.topMargin = dp(6);
        subLp.bottomMargin = dp(22);
        card.addView(subtitle, subLp);

        final int count = codes.length;
        final TextView[] pillsArr = new TextView[count];

        final int focusTextColor = onboarding ? Color.rgb(22, 26, 34) : Color.WHITE;

        final int pillW = dp(244), pillH = dp(44), gapX = dp(14), gapY = dp(10);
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
        final Runnable renderSel = () -> {
            if (sel[0] >= 0) {
                int top = listPad + sel[0] / 2 * rowStep, peek = gapY + pillH / 2;
                int from = langScroll.getScrollY();
                int to = Math.max(top + pillH + peek - listH, Math.min(top - peek, from));
                langScroll.smoothScrollTo(0, Math.max(0, Math.min(to, 2 * listPad + rows * rowStep - gapY - listH)));
            }
            for (int i = 0; i < count; i++) {
                TextView p = pillsArr[i];
                if (i == sel[0]) {
                    p.setBackground(pillBg(onboarding, true));
                    p.setTextColor(focusTextColor);
                    p.setTypeface(null, Typeface.BOLD);
                    p.animate().scaleX(1.05f).scaleY(1.05f).setDuration(120).start();
                    if (dynamicSubtitles != null) {
                        String g = dynamicSubtitles.get(codes[i]);
                        if (g != null && !g.contentEquals(subtitle.getText())) {
                            subtitle.animate().alpha(0f).setDuration(80).withEndAction(() -> {
                                subtitle.setText(g);
                                subtitle.animate().alpha(1f).setDuration(140).start();
                            }).start();
                        }
                    }
                } else {
                    p.setBackground(pillBg(onboarding, false));
                    p.setTextColor(Color.WHITE);
                    p.setTypeface(null, Typeface.NORMAL);
                    p.animate().scaleX(1f).scaleY(1f).setDuration(120).start();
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
                dp(CENTER_PANEL_DP), ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER);
        overlay.addView(card, cardLp);
        onboardingOverlay = overlay;
        root.addView(overlay, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        overlay.bringToFront();
        renderSel.run();
    }

    /** Step 2: Glass Pro Launcher centered 640dp frosted Welcome panel (non-skippable, requires D-pad before OK). */
    private void showOnboardingWelcome() {
        clearOnboardingOverlay();
        scroll.setAlpha(0f);
        scroll.setDescendantFocusability(ViewGroup.FOCUS_BLOCK_DESCENDANTS);

        FrameLayout overlay = new FrameLayout(this);
        overlay.setBackgroundColor(Color.rgb(122, 127, 134));
        overlay.setClickable(true);
        overlay.setElevation(dp(100));

        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(36), dp(28), dp(36), dp(28));
        card.setBackground(frostedCardBg());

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
        body.setText(ReleaseNotes.render(this, getString(R.string.welcome_body)));
        body.setTextColor(Color.argb(235, 255, 255, 255));
        body.setTextSize(16);
        body.setLineSpacing(dp(5), 1f);
        body.setPadding(0, dp(14), 0, dp(14));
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
        div.setBackgroundColor(Color.argb(80, 255, 255, 255));
        LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Math.max(1, dp(1)));
        dlp.topMargin = dp(14);
        dlp.bottomMargin = dp(16);
        card.addView(div, dlp);

        final android.graphics.drawable.GradientDrawable btnIdle = new android.graphics.drawable.GradientDrawable();
        btnIdle.setCornerRadius(dp(22));
        btnIdle.setColor(Color.argb(30, 255, 255, 255));
        btnIdle.setStroke(Math.max(1, dp(1)), Color.argb(90, 255, 255, 255));

        final android.graphics.drawable.GradientDrawable btnFocus = new android.graphics.drawable.GradientDrawable();
        btnFocus.setCornerRadius(dp(22));
        btnFocus.setColor(Color.argb(245, 255, 255, 255));

        final TextView startBtn = new TextView(this);
        startBtn.setText(getString(R.string.welcome_start));
        startBtn.setGravity(Gravity.CENTER);
        startBtn.setTextSize(16);
        startBtn.setTextColor(Color.WHITE);
        startBtn.setBackground(btnIdle);
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(48));
        card.addView(startBtn, blp);

        final boolean[] btnSelected = {false}; // require D-pad before confirming (Glass Pro guard)
        final Runnable renderBtn = () -> {
            if (btnSelected[0]) {
                startBtn.setBackground(btnFocus);
                startBtn.setTextColor(Color.rgb(22, 26, 34));
                startBtn.setTypeface(null, Typeface.BOLD);
                startBtn.animate().scaleX(1.02f).scaleY(1.02f).setDuration(120).start();
            } else {
                startBtn.setBackground(btnIdle);
                startBtn.setTextColor(Color.WHITE);
                startBtn.setTypeface(null, Typeface.NORMAL);
                startBtn.animate().scaleX(1f).scaleY(1f).setDuration(120).start();
            }
        };

        final Runnable finishWelcome = () -> {
            OnboardingFlow.markDone(MainActivity.this);
            clearOnboardingOverlay();
            showMain();
        };

        startBtn.setOnClickListener(v -> finishWelcome.run());

        onboardingKeyTrap = ev -> {
            int code = ev.getKeyCode();
            if (ev.getAction() != KeyEvent.ACTION_DOWN) return true;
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
                if (!btnSelected[0]) return true; // require D-pad before confirming
                finishWelcome.run();
                return true;
            }
            // Swallow BACK, LEFT, RIGHT, MENU so Step 2 can never be skipped
            return true;
        };

        FrameLayout.LayoutParams cardLp = new FrameLayout.LayoutParams(
                dp(CENTER_PANEL_DP), ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER);
        overlay.addView(card, cardLp);
        onboardingOverlay = overlay;
        root.addView(overlay, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        overlay.bringToFront();
        renderBtn.run();
    }

    /**
     * Post-update What's New changelog modal: exact same centered 640dp frosted glass card and
     * onboarding palette, smoothly fading out the entire main screen while visible.
     */
    private void showWhatsNewOverlay() {
        clearOnboardingOverlay();
        scroll.setDescendantFocusability(ViewGroup.FOCUS_BLOCK_DESCENDANTS);
        scroll.animate().alpha(0f).setDuration(220).start();

        final String curVer = Updater.currentVersion(this);

        FrameLayout overlay = new FrameLayout(this);
        overlay.setBackgroundColor(Color.rgb(122, 127, 134));
        overlay.setClickable(true);
        overlay.setElevation(dp(100));
        overlay.setAlpha(0f);

        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(36), dp(28), dp(36), dp(28));
        card.setBackground(frostedCardBg());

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
        body.setTextColor(Color.argb(235, 255, 255, 255));
        body.setTextSize(16);
        body.setLineSpacing(dp(5), 1f);
        body.setPadding(0, dp(14), 0, dp(14));

        String cached = Updater.savedChangelogForCurrent(this);
        if (cached != null) {
            body.setText(ReleaseNotes.render(this, cached));
        } else {
            body.setText(getString(R.string.whats_new_loading));
            worker.execute(() -> {
                String fetched = Updater.fetchNotesForVersion(MainActivity.this, curVer);
                ui(() -> {
                    if (onboardingOverlay != overlay) return;
                    if (fetched != null && !fetched.isEmpty()) {
                        body.setText(ReleaseNotes.render(MainActivity.this, fetched));
                    } else {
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
        div.setBackgroundColor(Color.argb(80, 255, 255, 255));
        LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Math.max(1, dp(1)));
        dlp.topMargin = dp(14);
        dlp.bottomMargin = dp(16);
        card.addView(div, dlp);

        android.graphics.drawable.GradientDrawable btnFocus = new android.graphics.drawable.GradientDrawable();
        btnFocus.setCornerRadius(dp(22));
        btnFocus.setColor(Color.argb(245, 255, 255, 255));

        TextView okBtn = new TextView(this);
        okBtn.setText(getString(R.string.whats_new_ok));
        okBtn.setGravity(Gravity.CENTER);
        okBtn.setTextSize(16);
        okBtn.setTypeface(null, Typeface.BOLD);
        okBtn.setTextColor(Color.rgb(22, 26, 34));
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
                dp(CENTER_PANEL_DP), ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER);
        overlay.addView(card, cardLp);
        onboardingOverlay = overlay;
        root.addView(overlay, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        overlay.bringToFront();
        overlay.animate().alpha(1f).setDuration(240).start();
    }

    private android.graphics.drawable.GradientDrawable pillBg(boolean onboarding, boolean focused) {
        if (onboarding) {
            android.graphics.drawable.GradientDrawable g = new android.graphics.drawable.GradientDrawable();
            g.setCornerRadius(dp(22));
            if (focused) {
                g.setColor(Color.argb(245, 255, 255, 255));
            } else {
                g.setColor(Color.argb(30, 255, 255, 255));
                g.setStroke(Math.max(1, dp(1)), Color.argb(75, 255, 255, 255));
            }
            return g;
        }
        return focused
                ? GlassUi.rounded(this, GlassUi.CARD_FOCUS, GlassUi.FOCUS_BORDER, 22, 2)
                : GlassUi.rounded(this, 0xFF24262B, GlassUi.CARD_BORDER, 22, 1);
    }

    // =========================================================================
    // Main Screen (Exact 1 -> 8 Order)
    // =========================================================================

    private List<String> missingPermissions() {
        List<String> miss = new ArrayList<>();
        if (!Settings.canDrawOverlays(this)) miss.add(getString(R.string.perm_overlay));
        String listeners = Settings.Secure.getString(getContentResolver(), "enabled_notification_listeners");
        if (listeners == null || !listeners.contains(getPackageName() + "/")) miss.add(getString(R.string.perm_notif));
        if (!Front.allowed(this)) miss.add(getString(R.string.perm_usage));
        return miss;
    }

    private void showMain() {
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
        String mainSummary = subLangName(prefs.getString("main_lang", "zh-TW"))
                + " · " + posName(prefs.getString("main_pos", "bottom"))
                + " · " + sizeName(prefs.getString("main_size", prefs.getString("size", "m")));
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
                + " · " + sizeName(prefs.getString("sub_size", prefs.getString("size", "m")));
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
        String aiSummary = activeAi.displayName + " · " + (AiConfig.hasKey(prefs, activeAi.id)
                ? getString(R.string.ai_configured) : getString(R.string.ai_not_set));
        LinearLayout rAi = GlassUi.settingRow(this, getString(R.string.menu_ai_api), aiSummary, v -> {
            lastMainFocus = "ai_api";
            showAiApi(activeAi.id, "menu", null);
        });
        rAi.setTag("ai_api");
        page.addView(rAi, row(8));

        // 6. Platforms
        int connected = PlatformConfig.signedInCount(prefs);
        String platSummary = connected > 0
                ? getString(R.string.plat_signed_count, connected)
                : getString(R.string.plat_none_connected);
        LinearLayout rPlat = GlassUi.settingRow(this, getString(R.string.menu_platforms), platSummary, v -> {
            lastMainFocus = "platforms";
            showPlatforms(PlatformConfig.orderedPlatforms(prefs)[0].id, false, null);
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

        status = text("", 15, GlassUi.MUTED);
        View restore = page.findViewWithTag(lastMainFocus);
        (restore != null ? restore : hero).requestFocus();
    }

    // =========================================================================
    // 1b. Permissions & ADB Setup
    // =========================================================================

    private void showPermissions() {
        showPermissions(false, null);
    }

    private void showPermissions(boolean showPairCard, String focusTag) {
        start(getString(R.string.perm_page_title), this::showMain);
        onPermissionsPage = true;
        List<String> miss = missingPermissions();
        if (miss.isEmpty()) {
            text(getString(R.string.perm_all_granted), 18, GlassUi.GREEN);
        } else {
            text(getString(R.string.perm_missing_prefix) + String.join(getString(R.string.perm_list_sep), miss), 17, GlassUi.RED_TEXT);
        }

        // No-Computer ADB Auto-Setup section
        TextView adbHeader = text(getString(R.string.adb_nocomp_title), 17, Color.WHITE);
        adbHeader.setTypeface(Typeface.DEFAULT_BOLD);
        ((LinearLayout.LayoutParams) adbHeader.getLayoutParams()).topMargin = dp(10);
        text(getString(R.string.adb_nocomp_desc), 14, GlassUi.MUTED);

        final TextView adbStatus = new TextView(this);
        adbStatus.setTextSize(15);
        adbStatus.setTextColor(Color.WHITE);
        adbStatus.setBackground(GlassUi.rounded(this, GlassUi.CARD, GlassUi.FOCUS_BORDER, 12, 1));
        adbStatus.setPadding(dp(16), dp(12), dp(16), dp(12));
        adbStatus.setVisibility(View.GONE);

        AdbSetup.Listener setupListener = new AdbSetup.Listener() {
            @Override public void onProgress(String msg) {
                adbStatus.setVisibility(View.VISIBLE);
                adbStatus.setTextColor(Color.WHITE);
                adbStatus.setText(msg);
            }
            @Override public void onDone(boolean ok, String msg, boolean promptStuck) {
                adbStatus.setVisibility(View.VISIBLE);
                adbStatus.setTextColor(ok ? GlassUi.GREEN : GlassUi.RED_TEXT);
                adbStatus.setText(msg);
                if (ok) {
                    closeKeyPage();
                    if (prefs.getBoolean("on", true)) CaptionService.wake(MainActivity.this);
                    page.postDelayed(() -> {
                        if (onPermissionsPage && !isDestroyed()) showPermissions(false, "perm_refresh");
                    }, 900);
                } else if (promptStuck && !isFinishing() && !isDestroyed()) {
                    new AlertDialog.Builder(MainActivity.this)
                            .setTitle(R.string.adb_direct_title)
                            .setMessage(msg)
                            .setPositiveButton(R.string.adb_open_dev_options, (d, w) -> {
                                try { startActivity(new Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS)); }
                                catch (Exception e) {
                                    try { startActivity(new Intent(Settings.ACTION_SETTINGS)); } catch (Exception ignored) {}
                                }
                            })
                            .setNegativeButton(R.string.btn_back, null)
                            .show();
                }
            }
        };

        boolean allGranted = miss.isEmpty();
        LinearLayout directRow = GlassUi.settingRow(this, getString(R.string.adb_direct_title),
                allGranted ? "✓" : getString(R.string.adb_direct_badge), v -> adbSetup.runDirect(setupListener));
        directRow.setTag("perm_direct");
        GlassUi.setRowEnabled(directRow, !allGranted);
        page.addView(directRow, row(8));
        page.addView(adbStatus, row(8));

        LinearLayout pairRow = null;
        if (android.os.Build.VERSION.SDK_INT >= 30) {
            pairRow = GlassUi.settingRow(this, getString(R.string.adb_pair_title),
                    allGranted ? "✓" : " ", v -> showPermissions(!showPairCard, "perm_pair"));
            pairRow.setTag("perm_pair");
            GlassUi.setRowEnabled(pairRow, !allGranted);
            page.addView(pairRow, row(8));

            if (!allGranted && showPairCard) {
                LinearLayout pairCard = new LinearLayout(this);
                pairCard.setOrientation(LinearLayout.VERTICAL);
                pairCard.setBackground(GlassUi.rounded(this, GlassUi.CARD, GlassUi.CARD_BORDER, 16, 1));
                pairCard.setPadding(dp(20), dp(16), dp(20), dp(16));

                TextView steps = new TextView(this);
                steps.setText(getString(R.string.adb_pair_steps));
                steps.setTextColor(0xFFE0E5EE);
                steps.setTextSize(14);
                steps.setLineSpacing(dp(4), 1f);
                pairCard.addView(steps, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

                try {
                    KeyPage.PageTexts pairTexts = new KeyPage.PageTexts(
                            Lang.get(this),
                            getString(R.string.phone_sent_pair),
                            getString(R.string.phone_bad_key),
                            getString(R.string.phone_project_id),
                            getString(R.string.phone_not_found),
                            getString(R.string.phone_too_large));
                    keyPage = KeyPage.forAdbPair(
                            getString(R.string.adb_pair_title),
                            getString(R.string.adb_pair_code_hint),
                            getString(R.string.adb_pair_port_hint),
                            getString(R.string.adb_pair_submit),
                            getString(R.string.adb_nocomp_desc),
                            getString(R.string.adb_help_btn),
                            getString(R.string.adb_help_title),
                            getString(R.string.adb_help_sub),
                            getString(R.string.adb_help_steps),
                            getString(R.string.adb_help_note),
                            getString(R.string.adb_help_close),
                            pairTexts,
                            fields -> {
                                String code = fields.getOrDefault("code", "").trim();
                                String portStr = fields.getOrDefault("port", "").trim();
                                int manualPort = 0;
                                try { if (!portStr.isEmpty()) manualPort = Integer.parseInt(portStr); }
                                catch (NumberFormatException ignored) {}
                                final int p = manualPort;
                                ui(() -> adbSetup.pairAndSetUp(code, p, setupListener));
                            });
                    keepKeyPageInBackground = true;
                    keyPage.start();

                    LinearLayout qrRow = new LinearLayout(this);
                    qrRow.setOrientation(LinearLayout.HORIZONTAL);
                    qrRow.setGravity(Gravity.CENTER_VERTICAL);
                    LinearLayout.LayoutParams qrRowLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                    qrRowLp.topMargin = dp(12);
                    qrRowLp.bottomMargin = dp(12);

                    ImageView qrImg = new ImageView(this);
                    qrImg.setImageBitmap(picture(QrCode.encode(keyPage.address(), QrCode.ECC_M)));
                    qrRow.addView(qrImg, new LinearLayout.LayoutParams(dp(150), dp(150)));

                    TextView urlTv = new TextView(this);
                    urlTv.setText(keyPage.address());
                    urlTv.setTextColor(0xFF7FE0B8);
                    urlTv.setTextSize(14);
                    urlTv.setTypeface(Typeface.MONOSPACE);
                    LinearLayout.LayoutParams urlLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
                    urlLp.leftMargin = dp(16);
                    qrRow.addView(urlTv, urlLp);
                    pairCard.addView(qrRow, qrRowLp);
                } catch (IOException e) {
                    TextView err = new TextView(this);
                    err.setText(getString(R.string.err_no_network));
                    err.setTextColor(GlassUi.RED_TEXT);
                    err.setTextSize(14);
                    pairCard.addView(err, row(8));
                }

                LinearLayout devBtn = GlassUi.settingRow(this, getString(R.string.adb_open_dev_options), "↗", v -> {
                    try {
                        startActivity(new Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS));
                    } catch (Exception e) {
                        try { startActivity(new Intent(Settings.ACTION_SETTINGS)); }
                        catch (Exception ignored) {}
                    }
                });
                devBtn.setTag("perm_dev_opt");
                pairCard.addView(devBtn, row(4));
                page.addView(pairCard, row(8));
            }
        }

        LinearLayout recheck = GlassUi.settingRow(this, getString(R.string.perm_refresh), null,
                v -> showPermissions(false, "perm_refresh"));
        recheck.setTag("perm_refresh");
        page.addView(recheck, row(8));

        // PC ADB fallback commands for advanced users
        TextView pcGuide = text(getString(R.string.perm_adb_guide), 14, GlassUi.MUTED);
        ((LinearLayout.LayoutParams) pcGuide.getLayoutParams()).topMargin = dp(12);
        String pkg = getPackageName();
        String cmd = "adb shell appops set " + pkg + " SYSTEM_ALERT_WINDOW allow"
                + "\nadb shell cmd notification allow_listener " + pkg + "/" + CaptionService.class.getName()
                + "\nadb shell appops set " + pkg + " GET_USAGE_STATS allow";
        TextView code = new TextView(this);
        code.setText(cmd);
        code.setTextSize(13);
        code.setTypeface(Typeface.MONOSPACE);
        code.setTextColor(0xFF7FE0B8);
        code.setBackground(GlassUi.rounded(this, GlassUi.CARD, GlassUi.CARD_BORDER, 12, 1));
        code.setPadding(dp(16), dp(12), dp(16), dp(12));
        page.addView(code, row(8));

        page.addView(GlassUi.settingRow(this, getString(R.string.btn_back), null, v -> showMain()), row(8));

        View target = focusTag != null ? page.findViewWithTag(focusTag) : null;
        if (target == null) target = miss.isEmpty() ? recheck : directRow;
        target.requestFocus();
    }

    // =========================================================================
    // 2. Main Subtitle & 3. Secondary Subtitle
    // =========================================================================

    private void showMainSub() {
        start(getString(R.string.menu_main_sub), this::showMain);

        LinearLayout[] langRowRef = new LinearLayout[1];
        LinearLayout langRow = GlassUi.settingRow(this, getString(R.string.field_language),
                subLangName(prefs.getString("main_lang", "zh-TW")), v -> {
                    String[] labels = new String[MAIN_LANGS.length];
                    for (int i = 0; i < MAIN_LANGS.length; i++) labels[i] = subLangName(MAIN_LANGS[i]);
                    showFrostedLangPicker(
                            getString(R.string.menu_main_sub),
                            getString(R.string.choose_language),
                            MAIN_LANGS,
                            labels,
                            prefs.getString("main_lang", "zh-TW"),
                            false,
                            null,
                            chosen -> {
                                clearOnboardingOverlay();
                                prefs.edit().putString("main_lang", chosen).apply();
                                syncShowMode();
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
                sizeName(prefs.getString("main_size", prefs.getString("size", "m"))), null);
        bindCycle(sizeRow, CaptionView.SIZES,
                () -> prefs.getString("main_size", prefs.getString("size", "m")),
                next -> {
                    prefs.edit().putString("main_size", next).putString("size", next).apply();
                    sample(false);
                },
                this::sizeName);
        page.addView(sizeRow, row(8));

        LinearLayout timingRow = GlassUi.cycleRow(this, getString(R.string.field_timing), timingValue(), v -> {
            prefs.edit().remove("shift").apply();
            GlassUi.setCycleValue((LinearLayout) v, timingValue());
        });
        timingRow.setOnKeyListener((v, code, e) -> {
            int step = code == KeyEvent.KEYCODE_DPAD_LEFT ? -100 : code == KeyEvent.KEYCODE_DPAD_RIGHT ? 100 : 0;
            if (step == 0) return false;
            if (e.getAction() == KeyEvent.ACTION_DOWN) {
                int now = Math.max(-5000, Math.min(5000, prefs.getInt("shift", 0) + step));
                prefs.edit().putInt("shift", now).apply();
                GlassUi.setCycleValue(timingRow, timingValue());
            }
            return true;
        });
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
                sizeName(prefs.getString("sub_size", prefs.getString("size", "m"))), null);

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
                            prefs.getString("sub_lang", "off"),
                            false,
                            null,
                            chosen -> {
                                clearOnboardingOverlay();
                                prefs.edit().putString("sub_lang", chosen).apply();
                                syncShowMode();
                                GlassUi.setRowValue(langRowRef[0], subLangName(chosen));
                                boolean enabled = !"off".equals(chosen);
                                GlassUi.setRowEnabled(posRow, enabled);
                                GlassUi.setRowEnabled(sizeRow, enabled);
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

        bindCycle(sizeRow, CaptionView.SIZES,
                () -> prefs.getString("sub_size", prefs.getString("size", "m")),
                next -> {
                    prefs.edit().putString("sub_size", next).apply();
                    sample(true);
                },
                this::sizeName);
        GlassUi.setRowEnabled(sizeRow, initOn);
        page.addView(sizeRow, row(8));

        page.addView(GlassUi.settingRow(this, getString(R.string.btn_back), null, v -> showMain()), row(12));
        langRow.requestFocus();
        if (initOn) sample(true);
    }

    private void syncShowMode() {
        String mainLang = prefs.getString("main_lang", "zh-TW");
        String subLang = prefs.getString("sub_lang", "off");
        String show;
        if ("src".equals(mainLang)) {
            show = "src";
        } else if ("en".equals(mainLang)) {
            show = "off".equals(subLang) ? "en" : "both";
        } else {
            if ("en".equals(subLang)) show = "zhen";
            else if (!"off".equals(subLang)) show = "both";
            else show = "zh";
        }
        prefs.edit().putString("show", show).apply();
    }

    private void clearPreview() {
        if (preview != null) { root.removeView(preview); preview = null; }
        if (subPreview != null) { root.removeView(subPreview); subPreview = null; }
    }

    private String previewLineFor(String langCode) {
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
            case "src": return "Original subtitle preview";
            default: return "Preview (" + subLangName(langCode) + ")";
        }
    }

    private void sample(boolean subPage) {
        clearPreview();
        String mainLang = prefs.getString("main_lang", "zh-TW");
        String subLang = prefs.getString("sub_lang", "off");
        boolean two = !"off".equals(subLang);
        if (subPage && !two) return;
        boolean split = two && CaptionView.isSubSplit(prefs);
        String mainText = previewLineFor(mainLang);
        String subText = two ? previewLineFor(subLang) : "";

        preview = new CaptionView(this, prefs, split ? CaptionView.MODE_MAIN_ONLY : CaptionView.MODE_BOTH);
        preview.set(mainText, split ? "" : subText, !split && two);
        boolean top = CaptionView.isTop(prefs);
        int mainMargin = CaptionView.mainMargin(this, prefs);
        FrameLayout.LayoutParams p = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT,
                top ? Gravity.TOP : Gravity.BOTTOM);
        if (top) p.topMargin = mainMargin;
        else p.bottomMargin = mainMargin;
        root.addView(preview, p);

        if (split) {
            subPreview = new CaptionView(this, prefs, CaptionView.MODE_SUB_ONLY);
            subPreview.set("", subText, true);
            boolean subTop = CaptionView.isSubTop(prefs);
            int subMargin = CaptionView.subMargin(this, prefs);
            FrameLayout.LayoutParams sp = new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT,
                    subTop ? Gravity.TOP : Gravity.BOTTOM);
            if (subTop) sp.topMargin = subMargin;
            else sp.bottomMargin = subMargin;
            root.addView(subPreview, sp);
        }
    }

    // =========================================================================
    // 4. Subtitle Source (Priority + FFsubsync + Current Video Pick/Online Search)
    // =========================================================================

    private void showSourceSettings() {
        start(getString(R.string.menu_source), this::showMain);

        LinearLayout modeRow = GlassUi.settingRow(this, getString(R.string.src_mode),
                srcModeName(prefs.getString("src_mode", "auto")), null);
        bindCycle(modeRow, SRC_MODES,
                () -> prefs.getString("src_mode", "auto"),
                next -> prefs.edit().putString("src_mode", next).putBoolean("online", !"ai_first".equals(next)).apply(),
                this::srcModeName);
        page.addView(modeRow, row(8));

        LinearLayout syncRow = GlassUi.settingRow(this, getString(R.string.src_autosync),
                getString(prefs.getBoolean("autosync", true) ? R.string.state_on : R.string.state_off), null);
        bindCycle(syncRow, BOOL_STATES,
                () -> prefs.getBoolean("autosync", true) ? "on" : "off",
                next -> prefs.edit().putBoolean("autosync", "on".equals(next)).apply(),
                val -> getString("on".equals(val) ? R.string.state_on : R.string.state_off));
        page.addView(syncRow, row(8));

        LinearLayout curRow = GlassUi.settingRow(this, getString(R.string.src_current_video),
                currentVideoSummary(), v -> showSources());
        page.addView(curRow, row(8));

        page.addView(GlassUi.settingRow(this, getString(R.string.btn_back), null, v -> showMain()), row(12));
        modeRow.requestFocus();
    }

    private String currentVideoSummary() {
        Info info = Info.read(prefs);
        if (info == null) return getString(R.string.src_no_video);
        OnlineSubtitles.Result online = info.onlinePick(prefs);
        if (online != null) return Pick.name(online.lang);
        Emby.Subtitle own = info.own(prefs);
        return own != null ? Pick.name(own.language) : getString(R.string.src_auto);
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
                LinearLayout r = GlassUi.settingRow(this, (t == own ? "✓  " : "") + Pick.name(t.language) + "  " + t.title,
                        null, v -> { info.own(prefs, t); showSourceSettings(); });
                page.addView(r, row(6));
                if (t == own) r.requestFocus();
            }
            LinearLayout searchOnline = GlassUi.settingRow(this,
                    (online != null ? "✓  " : "") + "OpenSubtitles / Xunlei", null, v -> showOnlineSearch(info));
            page.addView(searchOnline, row(8));
            if (online != null) searchOnline.requestFocus();
        }
        LinearLayout up = GlassUi.settingRow(this, getString(R.string.btn_back), null, v -> showSourceSettings());
        page.addView(up, row(12));
        if (info == null) up.requestFocus();
    }

    private void showOnlineSearch(Info info) {
        start("OpenSubtitles / Xunlei", this::showSources);
        text(Info.plain(info.title), 18, Color.WHITE);
        status = text("", 16, GlassUi.MUTED);
        LinearLayout backBtn = GlassUi.settingRow(this, getString(R.string.btn_back), null, v -> showSources());
        page.addView(backBtn, row(10));
        backBtn.requestFocus();

        String mainLang = prefs.getString("main_lang", "zh-TW");
        run("Searching...", () -> OnlineSubtitles.search(info, mainLang, true), results -> {
            if (results.isEmpty()) {
                status.setText("No online subtitles found.");
                return;
            }
            status.setText(results.size() + " found:");
            OnlineSubtitles.Result current = info.onlinePick(prefs);
            int insertAt = page.indexOfChild(backBtn);
            int limit = Math.min(12, results.size());
            for (int i = 0; i < limit; i++) {
                OnlineSubtitles.Result r = results.get(i);
                boolean picked = current != null && current.url.equals(r.url);
                LinearLayout rowView = GlassUi.settingRow(this, (picked ? "✓  " : "") + r.label(), null, v -> {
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

    private void showAiApi(String selectedId, String rightMode, String focusTag) {
        String mode = rightMode == null ? "menu" : rightMode;
        Runnable goBack = "menu".equals(mode) ? this::showMain : () -> showAiApi(selectedId, "menu", "ai_" + mode);
        start(getString(R.string.menu_ai_api), goBack);

        AiConfig.Provider selected = AiConfig.byId(selectedId);
        AiConfig.Provider active = AiConfig.active(prefs);

        LinearLayout split = new LinearLayout(this);
        split.setOrientation(LinearLayout.HORIZONTAL);

        // Left pane: AI Providers (active pinned first, rest A-Z) in its own scrollable column
        LinearLayout left = new LinearLayout(this);
        left.setOrientation(LinearLayout.VERTICAL);
        View defaultFocus = null;

        for (AiConfig.Provider p : AiConfig.orderedProviders(prefs)) {
            boolean isSel = p.id.equals(selected.id);
            boolean isActive = p.id.equals(active.id);
            boolean hasKey = AiConfig.hasKey(prefs, p.id);

            LinearLayout item = new LinearLayout(this);
            item.setOrientation(LinearLayout.HORIZONTAL);
            item.setGravity(Gravity.CENTER_VERTICAL);
            item.setFocusable(true);
            item.setClickable(true);
            item.setBackground(isSel ? GlassUi.greenCard(this) : GlassUi.defaultCard(this));
            item.setPadding(dp(14), dp(11), dp(14), dp(11));
            item.setTag("prov_" + p.id);
            item.setOnClickListener(v -> showAiApi(p.id, "menu", "prov_" + p.id));

            item.addView(GlassUi.badgeView(this, p.id, p.accentColor, p.badgeText, 32));

            LinearLayout txt = new LinearLayout(this);
            txt.setOrientation(LinearLayout.VERTICAL);
            LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            tlp.leftMargin = dp(12);

            TextView name = new TextView(this);
            name.setText(p.displayName + (isActive ? "  ★" : ""));
            name.setTextSize(16);
            name.setTextColor(Color.WHITE);
            name.setSingleLine(true);
            name.setEllipsize(TextUtils.TruncateAt.END);
            txt.addView(name);

            TextView sub = new TextView(this);
            sub.setText(hasKey ? getString(R.string.ai_configured) : getString(R.string.ai_not_set));
            sub.setTextSize(12);
            sub.setTextColor(hasKey ? GlassUi.GREEN : GlassUi.MUTED);
            txt.addView(sub);

            item.addView(txt, tlp);
            left.addView(item, row(6));
            if (isSel) defaultFocus = item;
        }
        ScrollView leftScroll = new ScrollView(this);
        leftScroll.setVerticalScrollBarEnabled(false);
        leftScroll.setOverScrollMode(View.OVER_SCROLL_NEVER);
        leftScroll.addView(left, new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        int leftH = dp(Math.max(320, Math.min(410, getResources().getConfiguration().screenHeightDp - 175)));
        LinearLayout.LayoutParams leftLp = new LinearLayout.LayoutParams(0, leftH, 0.40f);
        leftLp.rightMargin = dp(16);
        split.addView(leftScroll, leftLp);

        // Right pane: Selected AI Detail (inline QR / inline TV input / menu)
        LinearLayout right = new LinearLayout(this);
        right.setOrientation(LinearLayout.VERTICAL);
        right.setBackground(GlassUi.rounded(this, GlassUi.CARD, GlassUi.CARD_BORDER, 16, 1));
        right.setPadding(dp(20), dp(18), dp(20), dp(18));

        LinearLayout hdr = new LinearLayout(this);
        hdr.setOrientation(LinearLayout.HORIZONTAL);
        hdr.setGravity(Gravity.CENTER_VERTICAL);
        hdr.addView(GlassUi.badgeView(this, selected.id, selected.accentColor, selected.badgeText, 38));
        TextView pTitle = new TextView(this);
        pTitle.setText(selected.displayName);
        pTitle.setTextSize(22);
        pTitle.setTypeface(Typeface.DEFAULT_BOLD);
        pTitle.setTextColor(Color.WHITE);
        LinearLayout.LayoutParams ptlp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        ptlp.leftMargin = dp(12);
        hdr.addView(pTitle, ptlp);

        if (selected.id.equals(active.id)) {
            TextView badge = new TextView(this);
            badge.setText(getString(R.string.ai_active_badge));
            badge.setTextSize(13);
            badge.setTextColor(GlassUi.GREEN);
            hdr.addView(badge);
        }
        right.addView(hdr);

        String curKey = AiConfig.apiKey(prefs, selected.id);
        TextView keyLabel = new TextView(this);
        keyLabel.setText(getString(R.string.ai_api_key) + ": "
                + (curKey.isEmpty() ? getString(R.string.ai_not_set) : AiConfig.maskKey(curKey)));
        keyLabel.setTextSize(14);
        keyLabel.setTextColor(curKey.isEmpty() ? GlassUi.MUTED : GlassUi.GREEN);
        right.addView(keyLabel, row(10));

        View inlineFocus = null;

        if ("qr".equals(mode)) {
            status = inlineText(right, "", 14, GlassUi.RED_TEXT);
            try {
                KeyPage.PageTexts keyTexts = new KeyPage.PageTexts(
                        Lang.get(this),
                        getString(R.string.phone_sent_key),
                        getString(R.string.phone_bad_key),
                        getString(R.string.phone_project_id),
                        getString(R.string.phone_not_found),
                        getString(R.string.phone_too_large));
                keyPage = KeyPage.forAiKey(
                        selected.displayName + " " + getString(R.string.ai_api_key),
                        getString(R.string.ai_api_key),
                        getString(R.string.phone_save_btn),
                        getString(R.string.phone_key_note),
                        keyTexts,
                        key -> ui(() -> {
                            if (keyPage == null) return;
                            tryAiKey(key, selected);
                        }));
                keyPage.start();
                LinearLayout qrBox = new LinearLayout(this);
                qrBox.setOrientation(LinearLayout.HORIZONTAL);
                qrBox.setGravity(Gravity.CENTER_VERTICAL);
                ImageView qr = new ImageView(this);
                qr.setImageBitmap(picture(QrCode.encode(keyPage.address(), QrCode.ECC_M)));
                qrBox.addView(qr, new LinearLayout.LayoutParams(dp(160), dp(160)));

                LinearLayout qrInfo = new LinearLayout(this);
                qrInfo.setOrientation(LinearLayout.VERTICAL);
                LinearLayout.LayoutParams qilp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
                qilp.leftMargin = dp(16);
                TextView qrTitle = new TextView(this);
                qrTitle.setText(getString(R.string.ai_input_qr));
                qrTitle.setTextSize(16);
                qrTitle.setTypeface(Typeface.DEFAULT_BOLD);
                qrTitle.setTextColor(Color.WHITE);
                qrInfo.addView(qrTitle);

                TextView urlView = new TextView(this);
                urlView.setText(keyPage.address());
                urlView.setTextSize(14);
                urlView.setTextColor(0xFF64D2FF);
                LinearLayout.LayoutParams ulp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                ulp.topMargin = dp(6);
                qrInfo.addView(urlView, ulp);
                qrBox.addView(qrInfo, qilp);
                right.addView(qrBox, row(10));
            } catch (IOException e) {
                say("Network unavailable. Check TV Wi-Fi or Ethernet.", false);
            }
            LinearLayout cancelRow = GlassUi.settingRow(this, getString(R.string.btn_cancel), null,
                    v -> showAiApi(selected.id, "menu", "ai_qr"));
            right.addView(cancelRow, row(12));
            inlineFocus = cancelRow;
        } else if ("tv".equals(mode)) {
            String hint = curKey.isEmpty() ? getString(R.string.ai_api_key) : AiConfig.maskKey(curKey);
            EditText input = inlineField(right, hint,
                    InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
            input.setImeOptions(EditorInfo.IME_ACTION_DONE | EditorInfo.IME_FLAG_NO_EXTRACT_UI);
            status = inlineText(right, "", 14, GlassUi.RED_TEXT);

            LinearLayout btns = new LinearLayout(this);
            btns.setOrientation(LinearLayout.HORIZONTAL);
            Button save = primaryBtn(getString(R.string.ai_save), v -> {
                String k = input.getText().toString().trim();
                if (k.isEmpty()) {
                    showAiApi(selected.id, "menu", "ai_tv");
                } else {
                    tryAiKey(k, selected);
                }
            });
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
            cancel.setOnClickListener(v -> showAiApi(selected.id, "menu", "ai_tv"));
            btns.addView(cancel, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            right.addView(btns, row(10));
            inlineFocus = input;
        } else if ("endpoint".equals(mode)) {
            EditText input = inlineField(right, "ep-xxxxxxxx",
                    InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
            input.setText(AiConfig.endpoint(prefs, selected.id));
            input.setImeOptions(EditorInfo.IME_ACTION_DONE | EditorInfo.IME_FLAG_NO_EXTRACT_UI);

            LinearLayout btns = new LinearLayout(this);
            btns.setOrientation(LinearLayout.HORIZONTAL);
            Button save = primaryBtn(getString(R.string.ai_save), v -> {
                AiConfig.setEndpoint(prefs, selected.id, input.getText().toString());
                showAiApi(selected.id, "menu", "ai_ep");
            });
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
            cancel.setOnClickListener(v -> showAiApi(selected.id, "menu", "ai_ep"));
            btns.addView(cancel, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            right.addView(btns, row(10));
            inlineFocus = input;
        } else {
            if (!selected.id.equals(active.id)) {
                LinearLayout useRow = GlassUi.settingRow(this, getString(R.string.ai_use_provider), null, v -> {
                    AiConfig.setActive(prefs, selected.id);
                    showAiApi(selected.id, "menu", "prov_" + selected.id);
                });
                useRow.setTag("ai_use");
                right.addView(useRow, row(10));
            }

            LinearLayout qrRow = GlassUi.settingRow(this, getString(R.string.ai_input_qr), null,
                    v -> showAiApi(selected.id, "qr", null));
            qrRow.setTag("ai_qr");
            right.addView(qrRow, row(8));

            LinearLayout tvRow = GlassUi.settingRow(this, getString(R.string.ai_input_tv), null,
                    v -> showAiApi(selected.id, "tv", null));
            tvRow.setTag("ai_tv");
            right.addView(tvRow, row(8));

            if (selected.needsEndpoint) {
                String ep = AiConfig.endpoint(prefs, selected.id);
                LinearLayout epRow = GlassUi.settingRow(this, getString(R.string.ai_endpoint),
                        ep.isEmpty() ? getString(R.string.ai_not_set) : ep,
                        v -> showAiApi(selected.id, "endpoint", null));
                epRow.setTag("ai_ep");
                right.addView(epRow, row(8));
            }

            String curModel = AiConfig.model(prefs, selected.id);
            String curModelLabel = AiConfig.modelLabel(selected, curModel, getString(R.string.ai_model_auto));
            LinearLayout modelRow = GlassUi.settingRow(this, getString(R.string.ai_model), curModelLabel, null);
            modelRow.setTag("ai_model");
            bindCycle(modelRow, selected.modelIds,
                    () -> AiConfig.model(prefs, selected.id),
                    next -> AiConfig.setModel(prefs, selected.id, next),
                    val -> AiConfig.modelLabel(selected, val, getString(R.string.ai_model_auto)));
            right.addView(modelRow, row(8));

            if (!curKey.isEmpty()) {
                LinearLayout clearRow = GlassUi.settingRow(this, getString(R.string.ai_clear_key), null, v -> {
                    AiConfig.setApiKey(prefs, selected.id, "");
                    showAiApi(selected.id, "menu", "ai_qr");
                });
                clearRow.setBackground(GlassUi.dangerButton(this));
                right.addView(clearRow, row(10));
            }
        }

        LinearLayout rightCol = new LinearLayout(this);
        rightCol.setOrientation(LinearLayout.VERTICAL);
        rightCol.addView(right, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        TextView aiWarn = new TextView(this);
        aiWarn.setText(getString(R.string.ai_disclaimer));
        aiWarn.setTextSize(12.5f);
        aiWarn.setTextColor(GlassUi.RED_TEXT);
        aiWarn.setLineSpacing(dp(3), 1f);
        aiWarn.setPadding(dp(6), dp(12), dp(6), 0);
        rightCol.addView(aiWarn, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        split.addView(rightCol, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 0.60f));
        page.addView(split, row(8));
        page.addView(GlassUi.settingRow(this, getString(R.string.btn_back), null, v -> showMain()), row(12));

        if (inlineFocus != null) {
            inlineFocus.requestFocus();
        } else if (focusTag != null) {
            View target = page.findViewWithTag(focusTag);
            View focus = target != null ? target : defaultFocus;
            if (focus != null) focus.requestFocus();
        } else if (defaultFocus != null) {
            defaultFocus.requestFocus();
        }
    }

    private void tryAiKey(String key, AiConfig.Provider p) {
        String model = AiConfig.model(prefs, p.id);
        String endpoint = AiConfig.endpoint(prefs, p.id);
        run("Testing " + p.displayName + " API key...", () -> {
            try {
                String t = AiClient.translate(p.id, key, model, endpoint, "zh", "", Collections.emptyList(), 0,
                        Collections.singletonList("Hello."), Collections.emptyList()).get(0);
                if (t == null || t.isEmpty()) throw new IOException("Empty translation response.");
                return "OK";
            } catch (Gemini.Failure e) {
                if (e.busy()) return "OK (HTTP " + e.http + ")";
                throw new IOException(p.displayName + " rejected key (" + (e.http + " " + e.code).trim() + ")");
            }
        }, said -> {
            AiConfig.setApiKey(prefs, p.id, key);
            AiConfig.setActive(prefs, p.id);
            showAiApi(p.id, "menu", "prov_" + p.id);
        });
    }

    // =========================================================================
    // 6. Platforms (Two-Pane: 5 Platforms with Official Logo, Inline QR Login)
    // =========================================================================

    private void showPlatforms(String selectedId, boolean inlineQr, String focusTag) {
        Runnable goBack = inlineQr ? () -> showPlatforms(selectedId, false, "plat_qr") : this::showMain;
        start(getString(R.string.menu_platforms), goBack);
        PlatformConfig.Platform selected = PlatformConfig.byId(selectedId);

        LinearLayout split = new LinearLayout(this);
        split.setOrientation(LinearLayout.HORIZONTAL);

        // Left pane: 5 Platforms (most recently signed-in first, rest A-Z)
        LinearLayout left = new LinearLayout(this);
        left.setOrientation(LinearLayout.VERTICAL);
        View defaultFocus = null;

        for (PlatformConfig.Platform p : PlatformConfig.orderedPlatforms(prefs)) {
            boolean signedIn = PlatformConfig.isSignedIn(prefs, p.id);
            boolean isSel = p.id.equals(selected.id);

            LinearLayout line = new LinearLayout(this);
            line.setOrientation(LinearLayout.HORIZONTAL);
            line.setGravity(Gravity.CENTER_VERTICAL);

            LinearLayout card = new LinearLayout(this);
            card.setOrientation(LinearLayout.HORIZONTAL);
            card.setGravity(Gravity.CENTER_VERTICAL);
            card.setFocusable(true);
            card.setClickable(true);
            card.setBackground(signedIn ? GlassUi.greenCard(this) : GlassUi.defaultCard(this));
            card.setPadding(dp(14), dp(11), dp(14), dp(11));
            card.setTag("plat_" + p.id);
            card.setOnClickListener(v -> showPlatforms(p.id, false, "plat_" + p.id));

            card.addView(GlassUi.badgeView(this, p.id, p.brandColor, p.name.substring(0, 1), 32));

            LinearLayout txt = new LinearLayout(this);
            txt.setOrientation(LinearLayout.VERTICAL);
            LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            tlp.leftMargin = dp(12);

            TextView name = new TextView(this);
            name.setText(p.name);
            name.setTextSize(17);
            name.setTypeface(isSel ? Typeface.DEFAULT_BOLD : Typeface.DEFAULT);
            name.setTextColor(Color.WHITE);
            txt.addView(name);

            TextView sub = new TextView(this);
            String host = PlatformConfig.host(prefs, p.id);
            sub.setText(signedIn
                    ? (getString(R.string.plat_signed_in) + (host.isEmpty() ? "" : " · " + host))
                    : getString(R.string.plat_not_signed_in));
            sub.setTextSize(12);
            sub.setTextColor(signedIn ? GlassUi.GREEN : GlassUi.MUTED);
            sub.setSingleLine(true);
            txt.addView(sub);

            card.addView(txt, tlp);
            line.addView(card, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

            // Separate red Sign Out button beside signed-in platform
            if (signedIn) {
                Button out = new Button(this);
                out.setText(getString(R.string.plat_sign_out));
                out.setAllCaps(false);
                out.setTextSize(13);
                out.setTextColor(Color.WHITE);
                out.setBackground(GlassUi.dangerButton(this));
                out.setPadding(dp(12), dp(10), dp(12), dp(10));
                out.setOnClickListener(v -> confirmSignOut(p));
                LinearLayout.LayoutParams olp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                olp.leftMargin = dp(8);
                line.addView(out, olp);
            }

            left.addView(line, row(8));
            if (isSel) defaultFocus = card;
        }
        LinearLayout.LayoutParams leftLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 0.50f);
        leftLp.rightMargin = dp(16);
        split.addView(left, leftLp);

        // Right pane: Selected Platform Login Options (Inline QR / Dedicated TV Login)
        LinearLayout right = new LinearLayout(this);
        right.setOrientation(LinearLayout.VERTICAL);
        right.setBackground(GlassUi.rounded(this, GlassUi.CARD, GlassUi.CARD_BORDER, 16, 1));
        right.setPadding(dp(20), dp(18), dp(20), dp(18));

        LinearLayout hdr = new LinearLayout(this);
        hdr.setOrientation(LinearLayout.HORIZONTAL);
        hdr.setGravity(Gravity.CENTER_VERTICAL);
        hdr.addView(GlassUi.badgeView(this, selected.id, selected.brandColor, selected.name.substring(0, 1), 38));
        TextView pTitle = new TextView(this);
        pTitle.setText(selected.name);
        pTitle.setTextSize(22);
        pTitle.setTypeface(Typeface.DEFAULT_BOLD);
        pTitle.setTextColor(Color.WHITE);
        LinearLayout.LayoutParams ptlp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        ptlp.leftMargin = dp(12);
        hdr.addView(pTitle, ptlp);
        right.addView(hdr);

        boolean selSigned = PlatformConfig.isSignedIn(prefs, selected.id);
        TextView stateLine = new TextView(this);
        stateLine.setText(selSigned ? getString(R.string.plat_signed_in) : getString(R.string.plat_not_signed_in));
        stateLine.setTextSize(14);
        stateLine.setTextColor(selSigned ? GlassUi.GREEN : GlassUi.MUTED);
        right.addView(stateLine, row(8));

        View inlineFocus = null;

        if (inlineQr) {
            if ("plex".equals(selected.id)) {
                status = inlineText(right, "Requesting Plex PIN...", 14, GlassUi.MUTED);
                LinearLayout qrBox = new LinearLayout(this);
                qrBox.setOrientation(LinearLayout.HORIZONTAL);
                qrBox.setGravity(Gravity.CENTER_VERTICAL);
                ImageView qr = new ImageView(this);
                qr.setImageBitmap(picture(QrCode.encode("https://plex.tv/link", QrCode.ECC_M)));
                qrBox.addView(qr, new LinearLayout.LayoutParams(dp(156), dp(156)));

                LinearLayout infoCol = new LinearLayout(this);
                infoCol.setOrientation(LinearLayout.VERTICAL);
                LinearLayout.LayoutParams iclp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
                iclp.leftMargin = dp(14);

                TextView codeView = new TextView(this);
                codeView.setText("----");
                codeView.setTextSize(32);
                codeView.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
                codeView.setTextColor(GlassUi.GREEN);
                infoCol.addView(codeView);

                TextView linkView = new TextView(this);
                linkView.setText("plex.tv/link");
                linkView.setTextSize(15);
                linkView.setTextColor(0xFF64D2FF);
                infoCol.addView(linkView, row(4));
                qrBox.addView(infoCol, iclp);
                right.addView(qrBox, row(10));

                pinPolling = true;
                String dev = prefs.getString("device", "suboverlay-tv");
                worker.execute(() -> {
                    try {
                        Plex px = new Plex(dev);
                        Plex.Pin pin = px.requestPin();
                        ui(() -> {
                            codeView.setText(pin.code);
                            status.setText("Open plex.tv/link on your phone and enter the code.");
                        });
                        for (int i = 0; i < 60 && pinPolling; i++) {
                            Thread.sleep(3000);
                            if (!pinPolling) return;
                            String tok = px.pollPin(pin.id);
                            if (tok != null) {
                                String srv = px.discoverServer(tok);
                                PlatformConfig.saveConnection(prefs, "plex", srv, "Plex", tok);
                                pinPolling = false;
                                ui(() -> showPlatforms("plex", false, "plat_plex"));
                                return;
                            }
                        }
                    } catch (Exception e) {
                        if (pinPolling) ui(() -> say(explain(e), false));
                    }
                });
            } else {
                status = inlineText(right, "", 14, GlassUi.MUTED);
                boolean isStremio = "stremio".equals(selected.id);
                try {
                    KeyPage.PageTexts platTexts = new KeyPage.PageTexts(
                            Lang.get(this),
                            getString(R.string.phone_sent_plat),
                            getString(R.string.phone_bad_key),
                            getString(R.string.phone_project_id),
                            getString(R.string.phone_not_found),
                            getString(R.string.phone_too_large));
                    keyPage = KeyPage.forPlatform(
                            selected.name + " · " + getString(R.string.phone_sign_in_title),
                            selected.defaultHostHint,
                            !isStremio,
                            true,
                            isStremio ? getString(R.string.plat_email) : getString(R.string.plat_user),
                            getString(R.string.plat_pass),
                            true,
                            getString(R.string.phone_sign_in_btn),
                            getString(R.string.phone_plat_note),
                            platTexts,
                            fields -> ui(() -> {
                                if (keyPage == null) return;
                                closeKeyPage();
                                String host = fields.getOrDefault("host", "").trim();
                                String user = fields.getOrDefault("user", "").trim();
                                String secret = fields.getOrDefault("secret", "");
                                authenticatePlatform(selected, host, user, secret);
                            }));
                    keyPage.start();

                    LinearLayout qrBox = new LinearLayout(this);
                    qrBox.setOrientation(LinearLayout.HORIZONTAL);
                    qrBox.setGravity(Gravity.CENTER_VERTICAL);
                    ImageView qr = new ImageView(this);
                    qr.setImageBitmap(picture(QrCode.encode(keyPage.address(), QrCode.ECC_M)));
                    qrBox.addView(qr, new LinearLayout.LayoutParams(dp(156), dp(156)));

                    LinearLayout infoCol = new LinearLayout(this);
                    infoCol.setOrientation(LinearLayout.VERTICAL);
                    LinearLayout.LayoutParams iclp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
                    iclp.leftMargin = dp(14);

                    TextView hint = new TextView(this);
                    hint.setText(getString(R.string.plat_login_qr));
                    hint.setTextSize(15);
                    hint.setTypeface(Typeface.DEFAULT_BOLD);
                    hint.setTextColor(Color.WHITE);
                    infoCol.addView(hint);

                    TextView urlView = new TextView(this);
                    urlView.setText(keyPage.address());
                    urlView.setTextSize(13);
                    urlView.setTextColor(0xFF64D2FF);
                    infoCol.addView(urlView, row(6));
                    qrBox.addView(infoCol, iclp);
                    right.addView(qrBox, row(10));
                } catch (IOException e) {
                    say(getString(R.string.err_no_network), false);
                }
            }

            LinearLayout cancelRow = GlassUi.settingRow(this, getString(R.string.btn_cancel), null,
                    v -> showPlatforms(selected.id, false, "plat_qr"));
            right.addView(cancelRow, row(12));
            inlineFocus = cancelRow;
        } else {
            LinearLayout qrRow = GlassUi.settingRow(this, getString(R.string.plat_login_qr), null,
                    v -> showPlatforms(selected.id, true, null));
            qrRow.setTag("plat_qr");
            right.addView(qrRow, row(12));

            LinearLayout tvRow = GlassUi.settingRow(this, getString(R.string.plat_login_tv), null, v -> {
                if ("emby".equals(selected.id)) showEmbyTvSignIn(null);
                else showGenericPlatformTvSignIn(selected);
            });
            tvRow.setTag("plat_tv");
            right.addView(tvRow, row(8));
        }

        LinearLayout rightCol = new LinearLayout(this);
        rightCol.setOrientation(LinearLayout.VERTICAL);
        rightCol.addView(right, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        TextView platWarn = new TextView(this);
        platWarn.setText(getString(R.string.plat_disclaimer));
        platWarn.setTextSize(12.5f);
        platWarn.setTextColor(GlassUi.RED_TEXT);
        platWarn.setLineSpacing(dp(3), 1f);
        platWarn.setPadding(dp(6), dp(12), dp(6), 0);
        rightCol.addView(platWarn, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        split.addView(rightCol, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 0.50f));
        page.addView(split, row(8));
        page.addView(GlassUi.settingRow(this, getString(R.string.btn_back), null, v -> showMain()), row(12));

        if (inlineFocus != null) {
            inlineFocus.requestFocus();
        } else if (focusTag != null) {
            View target = page.findViewWithTag(focusTag);
            View focus = target != null ? target : defaultFocus;
            if (focus != null) focus.requestFocus();
        } else if (defaultFocus != null) {
            defaultFocus.requestFocus();
        }
    }

    private void confirmSignOut(PlatformConfig.Platform p) {
        new AlertDialog.Builder(this)
                .setTitle(p.name)
                .setMessage(getString(R.string.plat_sign_out_confirm, p.name))
                .setPositiveButton(R.string.btn_confirm, (d, w) -> {
                    if ("emby".equals(p.id)) {
                        worker.execute(() -> {
                            try { emby.signOut(); } catch (Exception ignored) {}
                            emby.token = emby.userId = null;
                            PlatformConfig.signOut(prefs, "emby");
                            ui(() -> showPlatforms(p.id, false, "plat_" + p.id));
                        });
                    } else {
                        PlatformConfig.signOut(prefs, p.id);
                        showPlatforms(p.id, false, "plat_" + p.id);
                    }
                })
                .setNegativeButton(R.string.btn_cancel, null)
                .show();
    }

    private void authenticatePlatform(PlatformConfig.Platform p, String host, String user, String secret) {
        String dev = prefs.getString("device", "suboverlay-tv");
        if ("emby".equals(p.id)) {
            run("Signing in to Emby...", () -> {
                emby.find(host);
                emby.signIn(user, secret);
                return null;
            }, x -> {
                PlatformConfig.saveEmbyConnection(prefs, emby.base, emby.userId, user, emby.token);
                showPlatforms("emby", false, "plat_emby");
            });
        } else if ("jellyfin".equals(p.id)) {
            run("Connecting to Jellyfin...", () -> {
                Jellyfin jf = new Jellyfin(dev);
                jf.find(host);
                jf.signIn(user, secret);
                return jf;
            }, jf -> {
                PlatformConfig.saveConnection(prefs, "jellyfin", jf.base, user, jf.token);
                prefs.edit().putString("platform_uid_jellyfin", jf.userId).apply();
                showPlatforms("jellyfin", false, "plat_jellyfin");
            });
        } else if ("kodi".equals(p.id)) {
            run("Connecting to Kodi...", () -> {
                Kodi kd = new Kodi();
                kd.verify(host, user, secret);
                return kd;
            }, kd -> {
                String tok = secret.trim().isEmpty() ? "configured" : secret.trim();
                PlatformConfig.saveConnection(prefs, "kodi", kd.base, user, tok);
                showPlatforms("kodi", false, "plat_kodi");
            });
        } else if ("stremio".equals(p.id)) {
            run("Signing in to Stremio...", () -> {
                Stremio st = new Stremio();
                st.login(user, secret);
                return st;
            }, st -> {
                PlatformConfig.saveConnection(prefs, "stremio", "Stremio", user, st.authKey);
                showPlatforms("stremio", false, "plat_stremio");
            });
        }
    }

    private void showEmbyTvSignIn(String message) {
        start("Emby — " + getString(R.string.plat_login_tv), () -> showPlatforms("emby", false, "plat_tv"));
        EditText server = field(getString(R.string.plat_server) + " (" + PlatformConfig.byId("emby").defaultHostHint + ")",
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
        String old = typed != null ? typed : prefs.getString("base", "").replaceAll("/emby$", "");
        server.setText(old);
        EditText user = field(getString(R.string.plat_user), InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        EditText password = field(getString(R.string.plat_pass), InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        password.setImeOptions(EditorInfo.IME_ACTION_DONE | EditorInfo.IME_FLAG_NO_EXTRACT_UI);

        Button next = primaryBtn(getString(R.string.plat_connect), null);
        next.setOnClickListener(v -> run("Searching server...", () -> emby.find(server.getText().toString()), name -> {
            boolean plain = emby.base.startsWith("http:");
            status.setText(name + (plain ? " (HTTP)" : " (HTTPS)"));
            status.setTextColor(plain ? 0xFFFFC46B : GlassUi.GREEN);
            server.setEnabled(false);
            typed = server.getText().toString();
            next.setOnClickListener(w -> {
                String u = user.getText().toString().trim();
                String pw = password.getText().toString();
                run("Signing in...", () -> { emby.signIn(u, pw); return null; }, x -> {
                    PlatformConfig.saveEmbyConnection(prefs, emby.base, emby.userId, u, emby.token);
                    showPlatforms("emby", false, "plat_emby");
                });
            });
        }));
        page.addView(next, row(10));
        status = text(message == null ? "" : message, 16, GlassUi.RED_TEXT);
        page.addView(GlassUi.settingRow(this, getString(R.string.btn_back), null, v -> showPlatforms("emby", false, "plat_tv")), row(8));
        (old.isEmpty() ? server : user).requestFocus();
    }

    private void showGenericPlatformTvSignIn(PlatformConfig.Platform p) {
        start(p.name + " — " + getString(R.string.plat_login_tv), () -> showPlatforms(p.id, false, "plat_tv"));
        boolean isStremio = "stremio".equals(p.id);
        boolean isPlex = "plex".equals(p.id);
        EditText server = isStremio ? null : field(getString(R.string.plat_server) + " (" + p.defaultHostHint + ")",
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
        if (server != null) server.setText(PlatformConfig.host(prefs, p.id));

        EditText user = isPlex ? null : field(isStremio ? "Email" : getString(R.string.plat_user),
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        if (user != null) user.setText(PlatformConfig.accountLabel(prefs, p.id));

        EditText secret = field(isPlex ? "X-Plex-Token" : getString(R.string.plat_pass),
                isPlex ? (InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS)
                        : (InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD));
        secret.setImeOptions(EditorInfo.IME_ACTION_DONE | EditorInfo.IME_FLAG_NO_EXTRACT_UI);

        Button connect = primaryBtn(getString(R.string.plat_connect), v -> {
            String h = server == null ? "" : server.getText().toString().trim();
            String u = user == null ? "" : user.getText().toString().trim();
            String s = secret.getText().toString();
            String dev = prefs.getString("device", "suboverlay-tv");
            if ("jellyfin".equals(p.id)) {
                run("Connecting to Jellyfin...", () -> {
                    Jellyfin jf = new Jellyfin(dev);
                    jf.find(h);
                    jf.signIn(u, s);
                    return jf;
                }, jf -> {
                    PlatformConfig.saveConnection(prefs, "jellyfin", jf.base, u, jf.token);
                    prefs.edit().putString("platform_uid_jellyfin", jf.userId).apply();
                    showPlatforms("jellyfin", false, "plat_jellyfin");
                });
            } else if ("plex".equals(p.id)) {
                run("Connecting to Plex...", () -> {
                    Plex px = new Plex(dev);
                    px.verify(h, s);
                    return px;
                }, px -> {
                    PlatformConfig.saveConnection(prefs, "plex", px.base, "Plex", px.token);
                    showPlatforms("plex", false, "plat_plex");
                });
            } else if ("kodi".equals(p.id)) {
                run("Connecting to Kodi...", () -> {
                    Kodi kd = new Kodi();
                    kd.verify(h, u, s);
                    return kd;
                }, kd -> {
                    String tok = s.trim().isEmpty() ? "configured" : s.trim();
                    PlatformConfig.saveConnection(prefs, "kodi", kd.base, u, tok);
                    showPlatforms("kodi", false, "plat_kodi");
                });
            } else if ("stremio".equals(p.id)) {
                run("Signing in to Stremio...", () -> {
                    Stremio st = new Stremio();
                    st.login(u, s);
                    return st;
                }, st -> {
                    PlatformConfig.saveConnection(prefs, "stremio", "Stremio", u, st.authKey);
                    showPlatforms("stremio", false, "plat_stremio");
                });
            }
        });
        page.addView(connect, row(10));
        status = text("", 16, GlassUi.RED_TEXT);
        page.addView(GlassUi.settingRow(this, getString(R.string.btn_back), null, v -> showPlatforms(p.id, false, "plat_tv")), row(8));
        (server != null ? server : user).requestFocus();
    }

    // =========================================================================
    // 8. About (Glass Pro Launcher Card Style + Update Mode + Check Now)
    // =========================================================================

    private void showAbout(String focusTag) {
        start(getString(R.string.menu_about), this::showMain);

        // First card styled after Glass Pro Launcher About card
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.HORIZONTAL);
        card.setGravity(Gravity.TOP);
        card.setBackground(GlassUi.rounded(this, GlassUi.CARD, GlassUi.CARD_BORDER, 20, 1));
        card.setPadding(dp(24), dp(22), dp(24), dp(22));

        ImageView appIcon = new ImageView(this);
        appIcon.setImageResource(R.drawable.app_banner);
        appIcon.setScaleType(ImageView.ScaleType.CENTER_CROP);
        appIcon.setOutlineProvider(new android.view.ViewOutlineProvider() {
            @Override public void getOutline(View v, android.graphics.Outline outline) {
                outline.setRoundRect(0, 0, v.getWidth(), v.getHeight(), dp(14));
            }
        });
        appIcon.setClipToOutline(true);
        card.addView(appIcon, new LinearLayout.LayoutParams(dp(112), dp(63)));

        LinearLayout infoCol = new LinearLayout(this);
        infoCol.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams iclp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        iclp.leftMargin = dp(20);

        TextView appTitle = new TextView(this);
        appTitle.setText(getString(R.string.app_name) + " " + Updater.currentVersion(this));
        appTitle.setTextSize(23);
        appTitle.setTypeface(Typeface.DEFAULT_BOLD);
        appTitle.setTextColor(Color.WHITE);
        infoCol.addView(appTitle);

        TextView desc = new TextView(this);
        desc.setText(getString(R.string.about_desc));
        desc.setTextSize(15);
        desc.setTextColor(GlassUi.MUTED);
        desc.setLineSpacing(dp(3), 1f);
        LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        dlp.topMargin = dp(6);
        infoCol.addView(desc, dlp);

        Button openGh = new Button(this);
        openGh.setText(getString(R.string.about_open_github));
        openGh.setAllCaps(false);
        openGh.setTextSize(15);
        openGh.setTextColor(Color.WHITE);
        openGh.setBackground(GlassUi.glassPillButton(this));
        openGh.setPadding(dp(22), dp(10), dp(22), dp(10));
        openGh.setTag("about_gh");
        openGh.setOnClickListener(v -> openGitHubDialog());
        LinearLayout.LayoutParams glp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        glp.topMargin = dp(16);
        infoCol.addView(openGh, glp);

        card.addView(infoCol, iclp);
        page.addView(card, row(8));

        LinearLayout modeRow = GlassUi.settingRow(this, getString(R.string.about_update_mode),
                updateModeName(Updater.mode(this)), null);
        modeRow.setTag("about_mode");
        bindCycle(modeRow, UPDATE_MODES,
                () -> Updater.mode(this),
                next -> Updater.setMode(this, next),
                this::updateModeName);
        page.addView(modeRow, row(12));

        Updater.Release rel = Updater.available(this);
        if (rel != null) {
            LinearLayout installRow = GlassUi.settingRow(this,
                    getString(R.string.update_install, rel.version), rel.notes, v -> {
                        if (installingUpdate || worker.isShutdown()) return;
                        installingUpdate = true;
                        status.setText(getString(R.string.update_downloading, rel.version));
                        status.setTextColor(GlassUi.GREEN);
                        worker.execute(() -> {
                            try {
                                Updater.install(this, rel, pct -> ui(() -> status.setText(
                                        pct >= 0
                                                ? getString(R.string.update_downloading_pct, rel.version, pct)
                                                : getString(R.string.update_downloading, rel.version))));
                                ui(() -> status.setText(getString(R.string.update_installing)));
                            } catch (Exception e) {
                                ui(() -> say(getString(R.string.update_failed_install), false));
                            } finally {
                                installingUpdate = false;
                            }
                        });
                    });
            installRow.setBackground(GlassUi.greenCard(this));
            installRow.setTag("about_install");
            page.addView(installRow, row(8));
        }

        LinearLayout checkRow = GlassUi.settingRow(this, getString(R.string.update_check_now), null, v ->
                run(getString(R.string.update_checking), () -> Updater.check(this), res -> {
                    if (res == Updater.Check.NEWER) showAbout("about_install");
                    else if (res == Updater.Check.UP_TO_DATE) say(getString(R.string.update_up_to_date), true);
                    else say(getString(R.string.update_failed), false);
                }));
        checkRow.setTag("about_check");
        page.addView(checkRow, row(8));

        status = text("", 15, GlassUi.MUTED);
        page.addView(GlassUi.settingRow(this, getString(R.string.btn_back), null, v -> showMain()), row(8));

        View target = focusTag != null ? page.findViewWithTag(focusTag) : null;
        (target != null ? target : openGh).requestFocus();
    }

    private void openGitHubDialog() {
        Intent browser = new Intent(Intent.ACTION_VIEW, Uri.parse(Updater.GITHUB_URL));
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setGravity(Gravity.CENTER_HORIZONTAL);
        box.setPadding(dp(24), dp(20), dp(24), dp(12));

        ImageView qr = new ImageView(this);
        qr.setImageBitmap(picture(QrCode.encode(Updater.GITHUB_URL, QrCode.ECC_M)));
        box.addView(qr, new LinearLayout.LayoutParams(dp(190), dp(190)));

        TextView link = new TextView(this);
        link.setText(Updater.GITHUB_URL);
        link.setTextSize(14);
        link.setTextColor(0xFF64D2FF);
        link.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(12);
        box.addView(link, lp);

        AlertDialog.Builder b = new AlertDialog.Builder(this)
                .setTitle(getString(R.string.about_github))
                .setView(box)
                .setNegativeButton(R.string.btn_back, null);
        if (browser.resolveActivity(getPackageManager()) != null) {
            b.setPositiveButton(R.string.about_open_github, (d, w) -> {
                try { startActivity(browser); } catch (Exception ignored) {}
            });
        }
        b.show();
    }

    // =========================================================================
    // Helpers (In-Place Cycling, D-Pad Left/Right, Language Labels)
    // =========================================================================

    private void bindCycle(LinearLayout rowView, String[] values, Getter getter, Setter setter, Formatter formatter) {
        rowView.setOnClickListener(v -> {
            if (!v.isEnabled()) return;
            String next = stepIn(values, getter.get(), 1);
            setter.set(next);
            GlassUi.setCycleValue(rowView, formatter.format(next));
        });
        rowView.setOnKeyListener((v, code, e) -> {
            if (!v.isEnabled()) return false;
            int delta = code == KeyEvent.KEYCODE_DPAD_LEFT ? -1 : code == KeyEvent.KEYCODE_DPAD_RIGHT ? 1 : 0;
            if (delta == 0) return false;
            if (e.getAction() == KeyEvent.ACTION_DOWN) {
                String next = stepIn(values, getter.get(), delta);
                setter.set(next);
                GlassUi.setCycleValue(rowView, formatter.format(next));
            }
            return true;
        });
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
                for (String[] lang : Lang.LANGUAGES) {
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

    private String sizeName(String code) {
        switch (code) {
            case "s": return getString(R.string.size_s);
            case "l": return getString(R.string.size_l);
            case "xl": return getString(R.string.size_xl);
            default: return getString(R.string.size_m);
        }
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

    private void closeKeyPage() {
        keepKeyPageInBackground = false;
        if (keyPage != null) keyPage.close();
        keyPage = null;
    }

    private static Bitmap picture(QrCode q) {
        int n = q.size + 8;
        Bitmap b = Bitmap.createBitmap(n * 8, n * 8, Bitmap.Config.RGB_565);
        for (int y = 0; y < n * 8; y++)
            for (int x = 0; x < n * 8; x++)
                b.setPixel(x, y, q.get(x / 8 - 4, y / 8 - 4) ? Color.BLACK : Color.WHITE);
        return b;
    }

    private <T> void run(String doing, Work<T> work, Done<T> done) {
        if (busy || worker.isShutdown()) return;
        busy = true;
        if (status != null) {
            status.setTextColor(Color.WHITE);
            status.setText(doing);
        }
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

    private static String explain(Exception e) {
        if (e instanceof Emby.Failure) return "HTTP " + ((Emby.Failure) e).code + " " + e.getMessage();
        if (e.getClass() == IOException.class && e.getMessage() != null) return e.getMessage();
        if (e instanceof UnknownHostException) return "Host not found.";
        if (e instanceof SocketTimeoutException) return "Connection timed out.";
        if (e instanceof SSLException) return "TLS/SSL handshake failed.";
        return "Connection failed: " + e.getClass().getSimpleName();
    }

    private void ui(Runnable r) { runOnUiThread(() -> { if (!isDestroyed()) r.run(); }); }

    private void say(String s, boolean good) {
        if (status == null) return;
        status.setText(s);
        status.setTextColor(good ? GlassUi.GREEN : GlassUi.RED_TEXT);
        scroll.smoothScrollTo(0, 0);
    }

    private void start(String title, Runnable goBack) {
        busy = false;
        pinPolling = false;
        onPermissionsPage = false;
        closeKeyPage();
        clearPreview();
        back = goBack;
        page.removeAllViews();
        if (title != null && !title.isEmpty()) {
            TextView t = text(title, 28, Color.WHITE);
            t.setTypeface(Typeface.DEFAULT_BOLD);
        }
    }

    private TextView text(String s, int sp, int color) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(sp);
        t.setTextColor(color);
        page.addView(t, row(6));
        return t;
    }

    private TextView inlineText(LinearLayout parent, String s, int sp, int color) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(sp);
        t.setTextColor(color);
        parent.addView(t, row(6));
        return t;
    }

    private EditText inlineField(LinearLayout parent, String hint, int type) {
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

    private EditText field(String hint, int type) {
        return inlineField(page, hint, type);
    }

    private Button primaryBtn(String label, View.OnClickListener click) {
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

    private LinearLayout.LayoutParams row(int topDp) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        p.topMargin = dp(topDp);
        return p;
    }

    private int dp(int v) { return GlassUi.dp(this, v); }
}
