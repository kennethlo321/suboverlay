package com.suboverlay;

import org.junit.Test;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

/**
 * Verifies official brand badge mappings, drawable assets, and resource-shrinking safety
 * for all 20 AI API providers and all 6 playback platforms.
 */
public class BadgeAssetsTest {

    private static File projectAppDir() {
        File cwd = new File(System.getProperty("user.dir", "."));
        if (new File(cwd, "src/main/res").isDirectory()) return cwd;
        File sub = new File(cwd, "app");
        if (new File(sub, "src/main/res").isDirectory()) return sub;
        throw new IllegalStateException("Cannot locate app/src/main/res from " + cwd.getAbsolutePath());
    }

    @Test
    public void allAiProvidersAndPlatformsHaveOfficialBadgeSpecs() {
        Map<String, GlassUi.BadgeSpec> specs = GlassUi.BADGE_SPECS;
        Set<String> expectedIds = new HashSet<>();

        for (AiConfig.Provider p : AiConfig.PROVIDERS) {
            expectedIds.add(p.id);
            GlassUi.BadgeSpec spec = specs.get(p.id);
            assertNotNull("Missing BadgeSpec for AI provider: " + p.id, spec);
            assertTrue("resId must be non-zero for AI provider: " + p.id, spec.resId != 0);
            assertNotNull("resName missing for AI provider: " + p.id, spec.resName);
        }

        for (PlatformConfig.Platform p : PlatformConfig.PLATFORMS) {
            expectedIds.add(p.id);
            GlassUi.BadgeSpec spec = specs.get(p.id);
            assertNotNull("Missing BadgeSpec for platform: " + p.id, spec);
            assertTrue("resId must be non-zero for platform: " + p.id, spec.resId != 0);
            assertNotNull("resName missing for platform: " + p.id, spec.resName);
        }

        assertEquals("Expected 20 AI providers + 6 platforms = 26 badge specs", 26, expectedIds.size());
        assertEquals("BADGE_SPECS size must match all 26 brands exactly", expectedIds.size(), specs.size());
    }

    @Test
    public void badgeColorsScalesAndDarkBordersMatchSpecification() {
        assertSpec("cerebras", "badge_cerebras", 0xFF111116, 0.72f, true);
        assertSpec("openai", "badge_openai", 0xFF111116, 0.66f, true);
        assertSpec("claude", "badge_claude", 0xFF111116, 0.66f, true);
        assertSpec("cohere", "badge_cohere", 0xFF111116, 0.66f, true);
        assertSpec("deepl", "badge_deepl", 0xFF0F2B46, 0.74f, false);
        assertSpec("deepseek", "badge_deepseek", 0xFF111116, 0.72f, true);
        assertSpec("doubao", "badge_doubao", 0xFF111116, 0.68f, true);
        assertSpec("gemini", "badge_gemini", 0xFF111116, 0.72f, true);
        assertSpec("grok", "badge_grok", 0xFF111116, 0.66f, true);
        assertSpec("groq", "badge_groq", 0xFFF55036, 0.62f, false);
        assertSpec("kimi", "badge_kimi", 0xFF111116, 0.62f, true);
        assertSpec("minimax", "badge_minimax", 0xFF111116, 0.68f, true);
        assertSpec("mistral", "badge_mistral", 0xFF111116, 0.64f, true);
        assertSpec("nvidia", "badge_nvidia", 0xFF111116, 0.72f, true);
        assertSpec("custom", "badge_ollama", 0xFF111116, 0.68f, true);
        assertSpec("openrouter", "badge_openrouter", 0xFF111116, 0.70f, true);
        assertSpec("perplexity", "badge_perplexity", 0xFF111116, 0.66f, true);
        assertSpec("qwen", "badge_qwen", 0xFF111116, 0.68f, true);
        assertSpec("siliconflow", "badge_siliconflow", 0xFF111116, 0.70f, true);
        assertSpec("zhipu", "badge_zhipu", 0xFF111116, 0.72f, true);

        assertSpec("emby", "badge_emby", 0xFF111116, 0.72f, true);
        assertSpec("jellyfin", "badge_jellyfin", 0xFF111116, 0.70f, true);
        assertSpec("kodi", "badge_kodi", 0xFF111116, 0.70f, true);
        assertSpec("plex", "badge_plex", 0xFF282A2D, 1.00f, false);
        assertSpec("stremio", "badge_stremio", 0xFF111116, 0.72f, true);
        assertSpec("silo", "badge_silo", 0x00000000, 1.00f, false);
    }

    private static void assertSpec(String kind, String resName, int bgColor, float scale, boolean darkBorder) {
        GlassUi.BadgeSpec spec = GlassUi.BADGE_SPECS.get(kind);
        assertNotNull("Missing spec for " + kind, spec);
        assertEquals("resName mismatch for " + kind, resName, spec.resName);
        assertEquals("bgColor mismatch for " + kind, bgColor, spec.bgColor);
        assertEquals("scale mismatch for " + kind, scale, spec.scale, 0.0001f);
        assertEquals("darkBorder mismatch for " + kind, darkBorder, spec.darkBorder);
    }

    @Test
    public void allReferencedDrawableFilesExistOnDisk() {
        File resDir = new File(projectAppDir(), "src/main/res");
        File drawableDir = new File(resDir, "drawable");
        File nodpiDir = new File(resDir, "drawable-nodpi");

        for (Map.Entry<String, GlassUi.BadgeSpec> entry : GlassUi.BADGE_SPECS.entrySet()) {
            String resName = entry.getValue().resName;
            File xml = new File(drawableDir, resName + ".xml");
            File webp = new File(nodpiDir, resName + ".webp");
            assertTrue("Missing drawable file for " + entry.getKey() + " (" + resName + ")",
                    xml.isFile() || webp.isFile());
        }
    }

    @Test
    public void glassUiUsesDirectRDrawableRefsMutateAndSharedCache() throws Exception {
        File glassUiFile = new File(projectAppDir(), "src/main/java/com/suboverlay/GlassUi.java");
        String src = new String(Files.readAllBytes(glassUiFile.toPath()), StandardCharsets.UTF_8);

        assertFalse("GlassUi must not use getIdentifier for badge drawables", src.contains("getIdentifier"));
        assertTrue("GlassUi must call mutate() on loaded badge drawables", src.contains(".mutate()"));
        assertTrue("GlassUi must keep shared BADGE_BITMAP_CACHE", src.contains("BADGE_BITMAP_CACHE"));
        assertTrue("GlassUi must preserve other players badge", src.contains("\"other\".equals(kind)"));
        assertEquals("Dark badge border must be #FFFFFF 13% (0x21FFFFFF)", 0x21FFFFFF, GlassUi.DARK_BADGE_BORDER);
        assertEquals("Corner radius ratio must remain 0.24", 0.24f, GlassUi.BADGE_CORNER_RATIO, 0.0001f);

        for (GlassUi.BadgeSpec spec : GlassUi.BADGE_SPECS.values()) {
            assertTrue("GlassUi must directly reference R.drawable." + spec.resName,
                    src.contains("R.drawable." + spec.resName));
        }
    }
}
