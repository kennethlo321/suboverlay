package com.suboverlay;

import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.Configuration;
import java.util.Locale;

/**
 * App language manager (20 languages, identical order and mechanism to Glass Pro Launcher).
 * Texts live in res/values-xx/strings.xml.
 */
final class Lang {
    static final String[][] LANGUAGES = {
            {"en", "English"},
            {"zh-TW", "繁體中文"},
            {"zh-CN", "简体中文"},
            {"id", "Bahasa Indonesia"},
            {"cs", "Čeština"},
            {"de", "Deutsch"},
            {"es", "Español"},
            {"fr", "Français"},
            {"it", "Italiano"},
            {"nl", "Nederlands"},
            {"pl", "Polski"},
            {"pt-BR", "Português (Brasil)"},
            {"vi", "Tiếng Việt"},
            {"tr", "Türkçe"},
            {"ru", "Русский"},
            {"uk", "Українська"},
            {"hi", "हिन्दी"},
            {"th", "ไทย"},
            {"ja", "日本語"},
            {"ko", "한국어"},
    };

    private static final String PREFS = "emby";
    private static final String KEY = "app_language";
    private static final String KEY_PICKED = "app_language_picked";
    private static final String DEFAULT = "en";

    private Lang() {}

    static boolean isPicked(Context context) {
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(KEY_PICKED, false);
    }

    static String get(Context context) {
        String tag = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY, DEFAULT);
        for (String[] lang : LANGUAGES) if (lang[0].equals(tag)) return tag;
        return DEFAULT;
    }

    static String name(Context context) {
        String tag = get(context);
        for (String[] lang : LANGUAGES) if (lang[0].equals(tag)) return lang[1];
        return LANGUAGES[0][1];
    }

    static void set(Context context, String tag) {
        SharedPreferences.Editor e = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit();
        e.putString(KEY, tag).putBoolean(KEY_PICKED, true).commit();
    }

    static Context wrap(Context base) {
        return wrap(base, get(base));
    }

    static Context wrap(Context base, String tag) {
        Configuration config = new Configuration(base.getResources().getConfiguration());
        config.setLocale(Locale.forLanguageTag(tag == null || tag.isEmpty() ? DEFAULT : tag));
        return base.createConfigurationContext(config);
    }
}
