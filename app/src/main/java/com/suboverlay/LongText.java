package com.suboverlay;

import android.content.Context;
import android.content.res.Configuration;
import android.util.Log;
import org.json.JSONObject;
import java.util.Collections;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Locale;
import java.util.Map;

/**
 * Loads long localized UI strings from compressed assets/text/<lang>.json on demand,
 * sharing language resolution and English fallback with {@link HelpContent}.
 * Each language file is read at most once and cached by language tag, so switching
 * app language immediately serves the newly selected language.
 */
final class LongText {
    private static final String TAG = "LongText";
    private static final Map<String, Map<String, String>> CACHE = new HashMap<>();

    private LongText() {}

    static String get(Context ctx, String key, Object... args) {
        if (ctx == null || key == null || key.isEmpty()) return "";
        String langTag = HelpContent.resolveAssetLang(ctx);
        String raw = lookup(ctx, langTag, key);
        if (raw == null && !HelpContent.DEFAULT_LANG.equals(langTag)) {
            raw = lookup(ctx, HelpContent.DEFAULT_LANG, key);
        }
        if (raw == null) {
            logWarn("Failed to load key '" + key + "' for lang '" + langTag + "' (and fallback '" + HelpContent.DEFAULT_LANG + "')");
            return "";
        }
        if (args == null || args.length == 0) {
            return raw;
        }
        return format(raw, activeLocale(ctx), args);
    }

    static String format(String raw, Locale locale, Object... args) {
        if (raw == null) return "";
        if (args == null || args.length == 0) return raw;
        try {
            return String.format(locale != null ? locale : Locale.getDefault(), raw, args);
        } catch (Exception e) {
            logWarn("Format failed for template: " + e.getMessage());
            return raw;
        }
    }

    static Map<String, String> parseJson(String jsonText) {
        if (jsonText == null || jsonText.isEmpty()) return null;
        try {
            JSONObject obj = new JSONObject(jsonText);
            Map<String, String> map = new HashMap<>();
            Iterator<String> it = obj.keys();
            while (it.hasNext()) {
                String k = it.next();
                Object v = obj.opt(k);
                if (v instanceof String) {
                    map.put(k, (String) v);
                }
            }
            return Collections.unmodifiableMap(map);
        } catch (Exception ignored) {
            return null;
        }
    }

    static void clearCacheForTest() {
        synchronized (CACHE) {
            CACHE.clear();
        }
    }

    private static String lookup(Context ctx, String langTag, String key) {
        Map<String, String> map = loadLanguage(ctx, langTag);
        return map != null ? map.get(key) : null;
    }

    private static Map<String, String> loadLanguage(Context ctx, String langTag) {
        synchronized (CACHE) {
            if (CACHE.containsKey(langTag)) {
                return CACHE.get(langTag);
            }
        }
        String json = HelpContent.readAssetUtf8(ctx, "text/" + langTag + ".json");
        Map<String, String> parsed = parseJson(json);
        synchronized (CACHE) {
            if (parsed != null) {
                CACHE.put(langTag, parsed);
                return parsed;
            }
            // Cache empty map for non-default missing languages to avoid repeated asset opens;
            // keep default language retryable if a transient failure occurred.
            if (!HelpContent.DEFAULT_LANG.equals(langTag)) {
                CACHE.put(langTag, Collections.emptyMap());
            }
        }
        return null;
    }

    private static Locale activeLocale(Context ctx) {
        try {
            Configuration cfg = ctx.getResources().getConfiguration();
            if (cfg != null && !cfg.getLocales().isEmpty()) {
                return cfg.getLocales().get(0);
            }
        } catch (Throwable ignored) {}
        return Locale.getDefault();
    }

    private static void logWarn(String msg) {
        try {
            Log.w(TAG, msg);
        } catch (Throwable ignored) {}
    }
}
