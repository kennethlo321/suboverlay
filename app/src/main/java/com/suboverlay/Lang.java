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

    /** Subtitle languages: original 20 first in unchanged order, followed by 26 additional languages sorted by name. */
    static final String[][] SUBTITLE_LANGUAGES = {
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
            {"ms", "Bahasa Melayu"},
            {"bs", "Bosanski"},
            {"ca", "Català"},
            {"da", "Dansk"},
            {"et", "Eesti"},
            {"hr", "Hrvatski"},
            {"lv", "Latviešu"},
            {"lt", "Lietuvių"},
            {"hu", "Magyar"},
            {"nb", "Norsk bokmål"},
            {"ro", "Română"},
            {"sq", "Shqip"},
            {"sk", "Slovenčina"},
            {"sl", "Slovenščina"},
            {"sr", "Srpski"},
            {"fi", "Suomi"},
            {"sv", "Svenska"},
            {"el", "Ελληνικά"},
            {"bg", "Български"},
            {"kk", "Қазақша"},
            {"mk", "Македонски"},
            {"he", "עברית"},
            {"ar", "العربية"},
            {"fa", "فارسی"},
            {"bn", "বাংলা"},
            {"ta", "தமிழ்"},
    };

    private static final String PREFS = "emby";
    private static final String KEY = "app_language";
    private static final String KEY_PICKED = "app_language_picked";
    static final String KEY_MAIN_LANG = "main_lang";
    static final String LEGACY_DEFAULT_MAIN_LANG = "zh-TW";
    private static final String DEFAULT = "en";

    private Lang() {}

    static boolean isSupported(String tag) {
        if (tag == null || tag.isEmpty()) return false;
        for (String[] lang : LANGUAGES) if (lang[0].equals(tag)) return true;
        return false;
    }

    /** Returns the configured main subtitle language, falling back to zh-TW for legacy users who never saved main_lang. */
    static String mainSubtitleLang(SharedPreferences prefs) {
        if (prefs == null) return LEGACY_DEFAULT_MAIN_LANG;
        String saved = prefs.getString(KEY_MAIN_LANG, null);
        return (saved == null || saved.isEmpty()) ? LEGACY_DEFAULT_MAIN_LANG : saved;
    }

    /** On first-launch language selection, initializes main_lang to the chosen UI language if not already saved. */
    static void initMainSubtitleLangIfUnset(SharedPreferences prefs, String appLangTag) {
        if (prefs == null || !isSupported(appLangTag)) return;
        if (!prefs.contains(KEY_MAIN_LANG)) {
            prefs.edit().putString(KEY_MAIN_LANG, appLangTag).commit();
        }
    }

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
        Configuration config = new Configuration();
        config.setLocale(Locale.forLanguageTag(tag == null || tag.isEmpty() ? DEFAULT : tag));
        return base.createConfigurationContext(config);
    }
}
