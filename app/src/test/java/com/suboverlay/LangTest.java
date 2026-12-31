package com.suboverlay;

import android.content.SharedPreferences;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import org.junit.Test;
import static org.junit.Assert.*;

/** Unit tests for Lang default main subtitle language and first-launch initialization. */
public class LangTest {

    @Test
    public void legacyUserWithoutMainLangKeepsTraditionalChinese() {
        MemPrefs prefs = new MemPrefs();
        assertEquals("zh-TW", Lang.mainSubtitleLang(prefs));
        assertEquals("zh-TW", Lang.mainSubtitleLang(null));
    }

    @Test
    public void freshInstallSetsMainLangToChosenUiLanguage() {
        for (String[] lang : Lang.LANGUAGES) {
            String code = lang[0];
            MemPrefs prefs = new MemPrefs();
            Lang.initMainSubtitleLangIfUnset(prefs, code);
            assertEquals("Fresh install should sync main_lang to " + code, code, Lang.mainSubtitleLang(prefs));
        }
    }

    @Test
    public void initDoesNotOverwriteExistingMainLang() {
        MemPrefs prefs = new MemPrefs();
        prefs.edit().putString(Lang.KEY_MAIN_LANG, "ja").commit();
        Lang.initMainSubtitleLangIfUnset(prefs, "en");
        assertEquals("ja", Lang.mainSubtitleLang(prefs));
    }

    @Test
    public void initIgnoresUnsupportedLanguageCode() {
        MemPrefs prefs = new MemPrefs();
        Lang.initMainSubtitleLangIfUnset(prefs, "xx-INVALID");
        assertFalse(prefs.contains(Lang.KEY_MAIN_LANG));
        assertEquals("zh-TW", Lang.mainSubtitleLang(prefs));
    }

    private static final class MemPrefs implements SharedPreferences {
        final Map<String, Object> map = new HashMap<>();

        @Override public Map<String, ?> getAll() { return new HashMap<>(map); }
        @Override public String getString(String key, String def) {
            Object v = map.get(key);
            return v instanceof String ? (String) v : def;
        }
        @Override public Set<String> getStringSet(String key, Set<String> def) { return def; }
        @Override public int getInt(String key, int def) { return def; }
        @Override public long getLong(String key, long def) { return def; }
        @Override public float getFloat(String key, float def) { return def; }
        @Override public boolean getBoolean(String key, boolean def) { return def; }
        @Override public boolean contains(String key) { return map.containsKey(key); }
        @Override public void registerOnSharedPreferenceChangeListener(OnSharedPreferenceChangeListener l) {}
        @Override public void unregisterOnSharedPreferenceChangeListener(OnSharedPreferenceChangeListener l) {}
        @Override public Editor edit() {
            return new Editor() {
                final Map<String, Object> staged = new HashMap<>();
                final Set<String> removed = new HashSet<>();
                @Override public Editor putString(String k, String v) { staged.put(k, v); return this; }
                @Override public Editor putStringSet(String k, Set<String> v) { staged.put(k, v); return this; }
                @Override public Editor putInt(String k, int v) { staged.put(k, v); return this; }
                @Override public Editor putLong(String k, long v) { staged.put(k, v); return this; }
                @Override public Editor putFloat(String k, float v) { staged.put(k, v); return this; }
                @Override public Editor putBoolean(String k, boolean v) { staged.put(k, v); return this; }
                @Override public Editor remove(String k) { removed.add(k); return this; }
                @Override public Editor clear() { map.clear(); return this; }
                @Override public boolean commit() { apply(); return true; }
                @Override public void apply() {
                    for (String k : removed) map.remove(k);
                    map.putAll(staged);
                }
            };
        }
    }
}
