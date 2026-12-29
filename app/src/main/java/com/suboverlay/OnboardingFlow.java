package com.suboverlay;

import android.content.Context;
import android.content.SharedPreferences;
import java.util.HashMap;
import java.util.Map;

/**
 * First-install-only onboarding state machine (Language picker -> Welcome card).
 * Mirrors Glass Pro Launcher's WelcomeFlow: synchronous commit, resumable if interrupted by Home,
 * and impossible to bypass until both Step 1 and Step 2 are explicitly completed.
 */
final class OnboardingFlow {
    private static final String PREFS = "emby";
    private static final String KEY_DONE = "welcome_done";
    private static final String KEY_PENDING = "welcome_pending";

    private OnboardingFlow() {}

    static boolean shouldShow(Context ctx) {
        SharedPreferences prefs = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        if (prefs.getBoolean(KEY_PENDING, false)) return true;
        if (prefs.getBoolean(KEY_DONE, false)) return false;
        return !Lang.isPicked(ctx) || !prefs.getBoolean(KEY_DONE, false);
    }

    static boolean isPendingWelcome(Context ctx) {
        SharedPreferences prefs = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        if (prefs.getBoolean(KEY_PENDING, false)) return true;
        return Lang.isPicked(ctx) && !prefs.getBoolean(KEY_DONE, false);
    }

    static void markLanguagePicked(Context ctx) {
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                .putBoolean(KEY_PENDING, true)
                .commit();
    }

    static void markDone(Context ctx) {
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                .putBoolean(KEY_DONE, true)
                .remove(KEY_PENDING)
                .commit();
        Updater.markCurrentVersionSeen(ctx);
    }

    static String title() {
        return "Welcome to SubOverlay";
    }

    /** Exact 20-language dynamic greetings shown under the title as the user moves across language pills. */
    static Map<String, String> greetings() {
        Map<String, String> g = new HashMap<>();
        g.put("en", "Choose your language");
        g.put("zh-TW", "選擇你的語言");
        g.put("zh-CN", "选择你的语言");
        g.put("fr", "Choisissez votre langue");
        g.put("ja", "言語を選択");
        g.put("ko", "언어를 선택하세요");
        g.put("de", "Sprache wählen");
        g.put("es", "Elige tu idioma");
        g.put("pt-BR", "Escolha seu idioma");
        g.put("it", "Scegli la lingua");
        g.put("ru", "Выберите язык");
        g.put("id", "Pilih bahasa Anda");
        g.put("cs", "Vyberte svůj jazyk");
        g.put("nl", "Kies je taal");
        g.put("pl", "Wybierz język");
        g.put("vi", "Chọn ngôn ngữ của bạn");
        g.put("tr", "Dilinizi seçin");
        g.put("uk", "Виберіть мову");
        g.put("hi", "अपनी भाषा चुनें");
        g.put("th", "เลือกภาษาของคุณ");
        return g;
    }
}
