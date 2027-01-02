package com.suboverlay;

import org.junit.Test;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import javax.xml.parsers.DocumentBuilderFactory;

import static org.junit.Assert.*;

/**
 * Verifies compressed long UI texts in assets/text/<lang>.json:
 * - All 20 languages have all 12 non-empty keys with placeholder counts matching English.
 * - No leftover unescaped Android XML escape sequences (newline, quote, Unicode escapes, &amp;, &lt;).
 * - All LongText.get(...) keys referenced in main source exist in JSON, and no moved key remains in strings.xml.
 * - LongText.format(...) skips String.format when no args are passed (safe for literal '%').
 */
public class LongTextTest {

    private static final List<String> MOVED_KEYS = Arrays.asList(
            "welcome_intro",
            "welcome_body",
            "welcome_body_mobile",
            "welcome_last_step",
            "ai_disclaimer",
            "plat_disclaimer",
            "plat_other_desc",
            "adb_help_steps",
            "adb_pair_steps",
            "local_sub_sidecar_privacy",
            "local_sub_sidecar_privacy_storage",
            "local_sub_sidecar_privacy_adb"
    );

    private static final Pattern FORMAT_SPEC = Pattern.compile("%(?:\\d+\\$)?[-#+ 0,(]*\\d*(?:\\.\\d+)?[a-zA-Z]");

    private static File resolveMainDir() {
        File direct = new File("src/main");
        if (direct.isDirectory()) return direct;
        File fromRoot = new File("app/src/main");
        if (fromRoot.isDirectory()) return fromRoot;
        throw new AssertionError("Cannot locate app/src/main from " + new File(".").getAbsolutePath());
    }

    private static int countPlaceholders(String s) {
        int count = 0;
        Matcher m = FORMAT_SPEC.matcher(s);
        while (m.find()) count++;
        return count;
    }

    @Test
    public void all20JsonFilesHaveAll12NonEmptyKeysMatchingEnglishPlaceholdersAndNoRawEscapes() throws Exception {
        File textDir = new File(resolveMainDir(), "assets/text");
        assertTrue("Missing assets/text directory", textDir.isDirectory());

        File enFile = new File(textDir, "en.json");
        assertTrue("Missing en.json", enFile.isFile());
        Map<String, String> enMap = LongText.parseJson(new String(Files.readAllBytes(enFile.toPath()), StandardCharsets.UTF_8));
        assertNotNull("Failed to parse en.json", enMap);
        assertEquals("en.json must have exactly 12 keys", MOVED_KEYS.size(), enMap.size());

        int[] enCounts = new int[MOVED_KEYS.size()];
        for (int i = 0; i < MOVED_KEYS.size(); i++) {
            String k = MOVED_KEYS.get(i);
            String v = enMap.get(k);
            assertNotNull("en.json missing " + k, v);
            assertFalse("en.json empty " + k, v.trim().isEmpty());
            enCounts[i] = countPlaceholders(v);
        }
        // ai_disclaimer and plat_disclaimer take 1 placeholder (%1$s); the other 10 take 0
        assertEquals(1, enCounts[MOVED_KEYS.indexOf("ai_disclaimer")]);
        assertEquals(1, enCounts[MOVED_KEYS.indexOf("plat_disclaimer")]);

        assertEquals("Expected 20 supported languages", 20, Lang.LANGUAGES.length);
        for (String[] langEntry : Lang.LANGUAGES) {
            String lang = langEntry[0];
            File jf = new File(textDir, lang + ".json");
            assertTrue("Missing JSON for language: " + lang, jf.isFile());
            String raw = new String(Files.readAllBytes(jf.toPath()), StandardCharsets.UTF_8);
            assertFalse(lang + ".json should be minified without pretty-print newlines", raw.contains("\n"));

            Map<String, String> map = LongText.parseJson(raw);
            assertNotNull("Invalid JSON in " + lang + ".json", map);
            assertEquals(lang + ".json key count mismatch", MOVED_KEYS.size(), map.size());

            for (int i = 0; i < MOVED_KEYS.size(); i++) {
                String k = MOVED_KEYS.get(i);
                String val = map.get(k);
                assertNotNull(lang + ".json missing key: " + k, val);
                assertFalse(lang + ".json blank key: " + k, val.trim().isEmpty());
                assertEquals(lang + ".json placeholder count mismatch for " + k,
                        enCounts[i], countPlaceholders(val));
                assertFalse(lang + ".json[" + k + "] contains unescaped \\n", val.contains("\\n"));
                assertFalse(lang + ".json[" + k + "] contains unescaped \\'", val.contains("\\'"));
                assertFalse(lang + ".json[" + k + "] contains unescaped \\\"", val.contains("\\\""));
                assertFalse(lang + ".json[" + k + "] contains unescaped \\u00", val.contains("\\u00"));
                assertFalse(lang + ".json[" + k + "] contains unescaped &amp;", val.contains("&amp;"));
                assertFalse(lang + ".json[" + k + "] contains unescaped &lt;", val.contains("&lt;"));
            }
        }
    }

    @Test
    public void allLongTextKeysInMainJavaExistInJsonAndNoMovedKeyRemainsInStringsXml() throws Exception {
        File mainDir = resolveMainDir();
        File enFile = new File(mainDir, "assets/text/en.json");
        Map<String, String> enMap = LongText.parseJson(new String(Files.readAllBytes(enFile.toPath()), StandardCharsets.UTF_8));
        assertNotNull(enMap);

        // Scan all Java files under app/src/main/java
        File javaDir = new File(mainDir, "java/com/suboverlay");
        File[] javaFiles = javaDir.listFiles(f -> f.isFile() && f.getName().endsWith(".java"));
        assertNotNull(javaFiles);

        Pattern directKey = Pattern.compile("LongText\\.get\\([^,]+,\\s*\"([a-z0-9_]+)\"");
        Set<String> movedSet = new HashSet<>(MOVED_KEYS);
        int foundDirectCalls = 0;

        for (File jf : javaFiles) {
            String src = new String(Files.readAllBytes(jf.toPath()), StandardCharsets.UTF_8);
            Matcher m = directKey.matcher(src);
            while (m.find()) {
                String key = m.group(1);
                assertTrue("Unknown LongText key '" + key + "' in " + jf.getName(), enMap.containsKey(key));
                foundDirectCalls++;
            }
            for (String moved : movedSet) {
                assertFalse(jf.getName() + " still references R.string." + moved,
                        src.contains("R.string." + moved));
            }
        }
        assertTrue("Expected LongText.get(...) calls in main source", foundDirectCalls >= 8);

        // Verify none of the 20 strings.xml files still define any of the 12 moved keys
        File resDir = new File(mainDir, "res");
        File[] valueDirs = resDir.listFiles(f -> f.isDirectory() && f.getName().startsWith("values")
                && new File(f, "strings.xml").isFile());
        assertNotNull(valueDirs);
        assertEquals(20, valueDirs.length);

        DocumentBuilderFactory dbf = DocumentBuilderFactory.newInstance();
        for (File vd : valueDirs) {
            Document doc = dbf.newDocumentBuilder().parse(new File(vd, "strings.xml"));
            NodeList nodes = doc.getElementsByTagName("string");
            for (int i = 0; i < nodes.getLength(); i++) {
                String name = ((Element) nodes.item(i)).getAttribute("name");
                assertFalse(vd.getName() + "/strings.xml must not contain moved key " + name,
                        movedSet.contains(name));
            }
        }
    }

    @Test
    public void longTextFormatSkipsStringFormatWhenNoArgsAndFormatsWhenArgsProvided() {
        assertEquals("100% safe without %s error", LongText.format("100% safe without %s error", Locale.US));
        assertEquals("100% safe without %s error", LongText.format("100% safe without %s error", Locale.US, (Object[]) null));
        assertEquals("Stored locally on this TV only.",
                LongText.format("Stored locally %1$s only.", Locale.US, "on this TV"));
        assertNull(LongText.parseJson(null));
        assertNull(LongText.parseJson("not json"));
    }
}
