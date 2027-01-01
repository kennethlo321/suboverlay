package com.suboverlay;

import android.app.AlertDialog;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.Configuration;
import android.graphics.Paint;
import android.os.LocaleList;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.widget.TextView;
import java.util.Collections;
import java.util.Locale;
import java.util.Set;
import java.util.WeakHashMap;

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

    /** Subtitle languages (46): English, Traditional Chinese, and Simplified Chinese first, then all others A-Z by native name with non-Latin scripts after Z. */
    static final String[][] SUBTITLE_LANGUAGES = {
            {"en", "English"},
            {"zh-TW", "繁體中文"},
            {"zh-CN", "简体中文"},
            {"id", "Bahasa Indonesia"},
            {"ms", "Bahasa Melayu"},
            {"bs", "Bosanski"},
            {"ca", "Català"},
            {"cs", "Čeština"},
            {"da", "Dansk"},
            {"de", "Deutsch"},
            {"et", "Eesti"},
            {"es", "Español"},
            {"fr", "Français"},
            {"hr", "Hrvatski"},
            {"it", "Italiano"},
            {"lv", "Latviešu"},
            {"lt", "Lietuvių"},
            {"hu", "Magyar"},
            {"nl", "Nederlands"},
            {"nb", "Norsk bokmål"},
            {"pl", "Polski"},
            {"pt-BR", "Português (Brasil)"},
            {"ro", "Română"},
            {"sq", "Shqip"},
            {"sk", "Slovenčina"},
            {"sl", "Slovenščina"},
            {"sr", "Srpski"},
            {"fi", "Suomi"},
            {"sv", "Svenska"},
            {"vi", "Tiếng Việt"},
            {"tr", "Türkçe"},
            {"el", "Ελληνικά"},
            {"bg", "Български"},
            {"kk", "Қазақша"},
            {"mk", "Македонски"},
            {"ru", "Русский"},
            {"uk", "Українська"},
            {"he", "עברית"},
            {"ar", "العربية"},
            {"fa", "فارسی"},
            {"hi", "हिन्दी"},
            {"bn", "বাংলা"},
            {"ta", "தமிழ்"},
            {"th", "ไทย"},
            {"ja", "日本語"},
            {"ko", "한국어"},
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

    private static final Set<View> CUSTOM_TEXT_LOCALE_VIEWS =
            Collections.synchronizedSet(Collections.newSetFromMap(new WeakHashMap<>()));

    static Locale localeFor(String tag) {
        return localeFor(tag, Locale.ENGLISH);
    }

    /**
     * Converts a language tag or ISO code to a Locale with explicit script for Traditional/Simplified Chinese
     * (zh-Hant-TW / zh-Hans-CN) so Android CJK font fallback picks the right glyph and punctuation metrics.
     * Never calls Locale.setDefault or LocaleList.setDefault.
     */
    static Locale localeFor(String tag, Locale fallback) {
        if (tag == null) return fallback;
        String trimmed = tag.trim();
        if (trimmed.isEmpty()) return fallback;
        String c = trimmed.replace('_', '-').toLowerCase(Locale.ROOT);
        if ("off".equals(c) || "src".equals(c) || "und".equals(c) || "unknown".equals(c)) {
            return fallback;
        }
        if ("zh-tw".equals(c) || "zh-hant".equals(c) || "zh-hant-tw".equals(c)
                || "zhtw".equals(c) || "cht".equals(c) || "zht".equals(c) || "traditional".equals(c)) {
            return Locale.forLanguageTag("zh-Hant-TW");
        }
        if ("zh-hk".equals(c) || "zh-hant-hk".equals(c) || "zhhk".equals(c)) {
            return Locale.forLanguageTag("zh-Hant-HK");
        }
        if ("zh-mo".equals(c) || "zh-hant-mo".equals(c) || "zhmo".equals(c)) {
            return Locale.forLanguageTag("zh-Hant-MO");
        }
        if ("zh-cn".equals(c) || "zh-hans".equals(c) || "zh-hans-cn".equals(c)
                || "zhcn".equals(c) || "chs".equals(c) || "zhs".equals(c) || "simplified".equals(c)) {
            return Locale.forLanguageTag("zh-Hans-CN");
        }
        if ("zh-sg".equals(c) || "zh-hans-sg".equals(c) || "zhsg".equals(c)) {
            return Locale.forLanguageTag("zh-Hans-SG");
        }
        if (c.startsWith("zh-")) {
            if (c.contains("-hant") || c.contains("-tw")) return Locale.forLanguageTag("zh-Hant-TW");
            if (c.contains("-hk")) return Locale.forLanguageTag("zh-Hant-HK");
            if (c.contains("-mo")) return Locale.forLanguageTag("zh-Hant-MO");
            if (c.contains("-hans") || c.contains("-cn")) return Locale.forLanguageTag("zh-Hans-CN");
            if (c.contains("-sg")) return Locale.forLanguageTag("zh-Hans-SG");
        }
        if ("pt-br".equals(c) || "pob".equals(c) || "pb".equals(c)) {
            return Locale.forLanguageTag("pt-BR");
        }
        if ("in".equals(c)) return Locale.forLanguageTag("id");
        if ("iw".equals(c)) return Locale.forLanguageTag("he");

        String bcp47 = trimmed.replace('_', '-');
        if (!c.contains("-")) {
            String norm = Pick.lang(c);
            if (norm != null && norm.length() == 2) bcp47 = norm;
        }
        Locale loc = Locale.forLanguageTag(bcp47);
        String lang = loc.getLanguage();
        if (lang == null || lang.isEmpty() || "und".equals(lang)) {
            String norm = Pick.lang(c);
            if (norm != null && norm.length() == 2) {
                loc = Locale.forLanguageTag(norm);
                lang = loc.getLanguage();
            }
        }
        return (lang == null || lang.isEmpty() || "und".equals(lang)) ? fallback : loc;
    }

    static Locale uiLocale(Context context) {
        return context == null ? Locale.ENGLISH : localeFor(get(context));
    }

    static void applyTextLocale(TextView tv, Locale locale) {
        if (tv == null || locale == null) return;
        LocaleList cur = tv.getTextLocales();
        if (cur != null && cur.size() == 1 && locale.equals(cur.get(0))) return;
        tv.setTextLocales(new LocaleList(locale));
    }

    static void applyTextLocale(Paint paint, Locale locale) {
        if (paint == null || locale == null) return;
        LocaleList cur = paint.getTextLocales();
        if (cur != null && cur.size() == 1 && locale.equals(cur.get(0))) return;
        paint.setTextLocales(new LocaleList(locale));
    }

    /** Marks a view (and its subtree) as managing its own text locale so the root UI locale installer skips it. */
    static void preserveTextLocale(View view) {
        if (view != null) CUSTOM_TEXT_LOCALE_VIEWS.add(view);
    }

    /** Applies a specific locale to a TextView and exempts it from root UI locale overrides. */
    static void setCustomTextLocale(TextView tv, Locale locale) {
        if (tv == null) return;
        CUSTOM_TEXT_LOCALE_VIEWS.add(tv);
        applyTextLocale(tv, locale);
    }

    /**
     * Applies {@code locale} to every TextView (including EditText/Button) under {@code root} and installs
     * hierarchy listeners so dynamically added child views automatically inherit the UI text locale.
     */
    static void installTextLocaleTree(View root, final Locale locale) {
        if (root == null || locale == null) return;
        if (CUSTOM_TEXT_LOCALE_VIEWS.contains(root)) return;
        if (root instanceof TextView) {
            applyTextLocale((TextView) root, locale);
        }
        if (root instanceof ViewGroup) {
            ViewGroup vg = (ViewGroup) root;
            vg.setOnHierarchyChangeListener(new ViewGroup.OnHierarchyChangeListener() {
                @Override public void onChildViewAdded(View parent, View child) {
                    installTextLocaleTree(child, locale);
                }
                @Override public void onChildViewRemoved(View parent, View child) {}
            });
            for (int i = 0; i < vg.getChildCount(); i++) {
                installTextLocaleTree(vg.getChildAt(i), locale);
            }
        }
    }

    static AlertDialog showDialog(Context context, AlertDialog.Builder builder) {
        AlertDialog dlg = builder.create();
        return showDialog(context, dlg);
    }

    static AlertDialog showDialog(Context context, AlertDialog dlg) {
        dlg.show();
        Window w = dlg.getWindow();
        if (w != null) installTextLocaleTree(w.getDecorView(), uiLocale(context));
        return dlg;
    }

    static Context wrap(Context base) {
        return wrap(base, get(base));
    }

    static Context wrap(Context base, String tag) {
        Configuration config = new Configuration();
        config.setLocale(localeFor(tag));
        return base.createConfigurationContext(config);
    }
}
