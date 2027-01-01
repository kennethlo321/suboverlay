package com.suboverlay;

import android.content.SharedPreferences;
import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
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
    public void uiLanguagesUnchangedAndSubtitleLanguageMenusFollowCanonicalOrder() {
        String[][] expectedUi = {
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
        assertEquals(20, Lang.LANGUAGES.length);
        Set<String> uiCodes = new HashSet<>();
        for (int i = 0; i < expectedUi.length; i++) {
            assertEquals(expectedUi[i][0], Lang.LANGUAGES[i][0]);
            assertEquals(expectedUi[i][1], Lang.LANGUAGES[i][1]);
            assertTrue(Lang.isSupported(expectedUi[i][0]));
            uiCodes.add(expectedUi[i][0]);
        }

        String[][] expectedSubtitle = {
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
        assertEquals(46, expectedSubtitle.length);
        assertEquals(46, Lang.SUBTITLE_LANGUAGES.length);
        Set<String> seen = new HashSet<>();
        for (int i = 0; i < expectedSubtitle.length; i++) {
            String code = expectedSubtitle[i][0];
            String name = expectedSubtitle[i][1];
            assertEquals("SUBTITLE_LANGUAGES[" + i + "] code mismatch", code, Lang.SUBTITLE_LANGUAGES[i][0]);
            assertEquals("SUBTITLE_LANGUAGES[" + i + "] name mismatch", name, Lang.SUBTITLE_LANGUAGES[i][1]);
            assertTrue("Duplicate subtitle language code: " + code, seen.add(code));
            assertEquals("UI isSupported mismatch for " + code, uiCodes.contains(code), Lang.isSupported(code));
        }

        // Main subtitle menu: 46 subtitle languages in exact order, followed by "src"
        String[] expectedMainLangs = new String[expectedSubtitle.length + 1];
        for (int i = 0; i < expectedSubtitle.length; i++) {
            expectedMainLangs[i] = expectedSubtitle[i][0];
        }
        expectedMainLangs[expectedSubtitle.length] = "src";
        assertArrayEquals(expectedMainLangs, MainActivity.MAIN_LANGS);

        // Secondary subtitle menu: "off", "src", followed by 46 subtitle languages in exact order
        String[] expectedSubLangs = new String[expectedSubtitle.length + 2];
        expectedSubLangs[0] = "off";
        expectedSubLangs[1] = "src";
        for (int i = 0; i < expectedSubtitle.length; i++) {
            expectedSubLangs[i + 2] = expectedSubtitle[i][0];
        }
        assertArrayEquals(expectedSubLangs, MainActivity.SUB_LANGS);

        // Saved subtitle language preference persists cleanly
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

    @Test
    public void localeForMapsChineseScriptsAndAllSubtitleLanguages() {
        Locale zhTw = Lang.localeFor("zh-TW");
        assertEquals("zh", zhTw.getLanguage());
        assertEquals("Hant", zhTw.getScript());
        assertEquals("TW", zhTw.getCountry());

        Locale zhCn = Lang.localeFor("zh-CN");
        assertEquals("zh", zhCn.getLanguage());
        assertEquals("Hans", zhCn.getScript());
        assertEquals("CN", zhCn.getCountry());

        assertEquals("Hant", Lang.localeFor("zh-Hant").getScript());
        assertEquals("Hant", Lang.localeFor("zh-HK").getScript());
        assertEquals("Hant", Lang.localeFor("cht").getScript());
        assertEquals("Hans", Lang.localeFor("zh-Hans").getScript());
        assertEquals("Hans", Lang.localeFor("zh-SG").getScript());
        assertEquals("Hans", Lang.localeFor("chs").getScript());

        assertEquals("ja", Lang.localeFor("ja").getLanguage());
        assertEquals("ja", Lang.localeFor("jpn").getLanguage());
        assertEquals("ko", Lang.localeFor("ko").getLanguage());
        assertEquals("ko", Lang.localeFor("kor").getLanguage());
        assertEquals("en", Lang.localeFor("en").getLanguage());
        assertEquals("tr", Lang.localeFor("tr").getLanguage());
        assertEquals("BR", Lang.localeFor("pt-BR").getCountry());
        assertEquals("id", Lang.localeFor("id").getLanguage());
        assertEquals("id", Lang.localeFor("in").getLanguage());
        assertEquals("he", Lang.localeFor("he").getLanguage());
        assertEquals("he", Lang.localeFor("iw").getLanguage());

        for (String[] lang : Lang.SUBTITLE_LANGUAGES) {
            Locale loc = Lang.localeFor(lang[0], null);
            assertNotNull("Expected non-null Locale for " + lang[0], loc);
            assertFalse("Expected non-empty language for " + lang[0], loc.getLanguage().isEmpty());
            assertNotEquals("und", loc.getLanguage());
        }

        Locale fallback = Lang.localeFor("zh-TW");
        assertEquals(fallback, Lang.localeFor(null, fallback));
        assertEquals(fallback, Lang.localeFor("", fallback));
        assertEquals(fallback, Lang.localeFor("off", fallback));
        assertEquals(fallback, Lang.localeFor("src", fallback));
        assertEquals(fallback, Lang.localeFor("und", fallback));
    }

    @Test
    public void mainSourceNeverCallsLocaleOrLocaleListSetDefault() throws Exception {
        File srcDir = new File("src/main/java");
        if (!srcDir.isDirectory()) srcDir = new File("app/src/main/java");
        assertTrue("Expected java source dir at " + srcDir.getAbsolutePath(), srcDir.isDirectory());
        Pattern forbidden = Pattern.compile("\\bLocale(?:List)?\\s*\\.\\s*setDefault\\s*\\(");
        int scanned = scanDirForForbiddenPattern(srcDir, forbidden);
        assertTrue("Expected to scan Java source files", scanned > 10);
    }

    private static int scanDirForForbiddenPattern(File dir, Pattern forbidden) throws Exception {
        int count = 0;
        File[] files = dir.listFiles();
        if (files == null) return 0;
        for (File f : files) {
            if (f.isDirectory()) {
                count += scanDirForForbiddenPattern(f, forbidden);
            } else if (f.getName().endsWith(".java")) {
                count++;
                String content = new String(Files.readAllBytes(f.toPath()), StandardCharsets.UTF_8);
                assertFalse("Forbidden Locale/LocaleList.setDefault call in " + f.getName(),
                        forbidden.matcher(content).find());
            }
        }
        return count;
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
