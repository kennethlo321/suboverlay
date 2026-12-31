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

    @Test
    public void uiLanguagesUnchangedAndSubtitleLanguagesInclude26NewSortedEntries() {
        assertEquals(20, Lang.LANGUAGES.length);
        assertEquals(46, Lang.SUBTITLE_LANGUAGES.length);

        // First 20 entries in SUBTITLE_LANGUAGES must match LANGUAGES in exact order
        for (int i = 0; i < Lang.LANGUAGES.length; i++) {
            assertEquals(Lang.LANGUAGES[i][0], Lang.SUBTITLE_LANGUAGES[i][0]);
            assertEquals(Lang.LANGUAGES[i][1], Lang.SUBTITLE_LANGUAGES[i][1]);
            assertTrue(Lang.isSupported(Lang.LANGUAGES[i][0]));
        }

        // All 26 new subtitle languages must NOT alter UI isSupported()
        String[][] expectedNew = {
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
        assertEquals(26, expectedNew.length);
        Set<String> seen = new HashSet<>();
        for (int i = 0; i < Lang.SUBTITLE_LANGUAGES.length; i++) {
            assertTrue("Duplicate subtitle language code: " + Lang.SUBTITLE_LANGUAGES[i][0],
                    seen.add(Lang.SUBTITLE_LANGUAGES[i][0]));
        }
        for (int i = 0; i < expectedNew.length; i++) {
            String code = expectedNew[i][0];
            String name = expectedNew[i][1];
            assertEquals(code, Lang.SUBTITLE_LANGUAGES[20 + i][0]);
            assertEquals(name, Lang.SUBTITLE_LANGUAGES[20 + i][1]);
            assertFalse("UI isSupported must remain false for subtitle-only lang " + code, Lang.isSupported(code));
        }

        // Main & secondary arrays in MainActivity contain all 46 subtitle languages + special options
        assertEquals(47, MainActivity.MAIN_LANGS.length);
        assertEquals("zh-TW", MainActivity.MAIN_LANGS[0]);
        assertEquals("src", MainActivity.MAIN_LANGS[MainActivity.MAIN_LANGS.length - 1]);
        assertEquals(48, MainActivity.SUB_LANGS.length);
        assertEquals("off", MainActivity.SUB_LANGS[0]);
        assertEquals("src", MainActivity.SUB_LANGS[1]);

        // Saved new subtitle language preference persists cleanly
        MemPrefs prefs = new MemPrefs();
        prefs.edit().putString(Lang.KEY_MAIN_LANG, "ar").commit();
        assertEquals("ar", Lang.mainSubtitleLang(prefs));
        prefs.edit().putString(Lang.KEY_MAIN_LANG, "bs").commit();
        assertEquals("bs", Lang.mainSubtitleLang(prefs));
    }

    @Test
    public void langPickerScrollPositionsCurrentOptionAndStepsSmoothly() {
        // 48 items -> 24 rows, pillH=44, gapY=10, listPad=4, listH=296, contentH=1294, maxScroll=998
        int rows = 24, listPad = 4, pillH = 44, gapY = 10, listH = 296;
        // First row opens at top (0)
        assertEquals(0, MainActivity.langPickerScrollY(0, rows, listPad, pillH, gapY, listH, 0, true));
        // Middle item (row 10, index 20) opens centered in viewport
        int midY = MainActivity.langPickerScrollY(20, rows, listPad, pillH, gapY, listH, 0, true);
        assertTrue("Middle selection should scroll down on open, got " + midY, midY > 300 && midY < 550);
        // Last item (row 23, index 47) opens clamped at maxScroll (998)
        assertEquals(998, MainActivity.langPickerScrollY(47, rows, listPad, pillH, gapY, listH, 0, true));
        // D-pad moving down past visible viewport advances scrollY
        int stepDown = MainActivity.langPickerScrollY(12, rows, listPad, pillH, gapY, listH, 0, false);
        assertTrue("Moving down to row 6 should scroll down", stepDown > 0);
        // D-pad moving up above current scrollY scrolls back up
        int stepUp = MainActivity.langPickerScrollY(2, rows, listPad, pillH, gapY, listH, 500, false);
        assertTrue("Moving up to row 1 should scroll up", stepUp < 100);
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
