package com.suboverlay;

import static org.junit.Assert.*;

import android.content.SharedPreferences;
import java.lang.reflect.Proxy;
import java.util.HashMap;
import java.util.Map;
import org.junit.Test;

/**
 * Verifies all "Use this AI" button visibility, auto-activation, deletion fallback,
 * Ollama endpoint-only configuration, and legacy-upgrade rules in AiConfig.
 */
public class AiConfigActivationTest {

    private static SharedPreferences inMemoryPrefs(Map<String, Object> store) {
        SharedPreferences.Editor editor = (SharedPreferences.Editor) Proxy.newProxyInstance(
                SharedPreferences.Editor.class.getClassLoader(),
                new Class<?>[] { SharedPreferences.Editor.class },
                (proxy, method, args) -> {
                    String name = method.getName();
                    if ("putString".equals(name) && args != null && args.length == 2) {
                        if (args[1] == null) store.remove((String) args[0]);
                        else store.put((String) args[0], args[1]);
                        return proxy;
                    }
                    if ("putBoolean".equals(name) && args != null && args.length == 2) {
                        store.put((String) args[0], args[1]);
                        return proxy;
                    }
                    if ("remove".equals(name) && args != null && args.length == 1) {
                        store.remove((String) args[0]);
                        return proxy;
                    }
                    if ("clear".equals(name)) {
                        store.clear();
                        return proxy;
                    }
                    if ("commit".equals(name)) return true;
                    return proxy;
                });

        return (SharedPreferences) Proxy.newProxyInstance(
                SharedPreferences.class.getClassLoader(),
                new Class<?>[] { SharedPreferences.class },
                (proxy, method, args) -> {
                    String name = method.getName();
                    if ("edit".equals(name)) return editor;
                    if ("getString".equals(name) && args != null && args.length == 2) {
                        Object v = store.get((String) args[0]);
                        return v instanceof String ? v : args[1];
                    }
                    if ("getBoolean".equals(name) && args != null && args.length == 2) {
                        Object v = store.get((String) args[0]);
                        return v instanceof Boolean ? v : args[1];
                    }
                    if ("contains".equals(name) && args != null && args.length == 1) {
                        return store.containsKey((String) args[0]);
                    }
                    return null;
                });
    }

    // --- Rule 1: All unconfigured -> no active AI, no "Use this AI" button anywhere (including Gemini) ---

    @Test
    public void unconfiguredHasNoActiveBadgeAndNoUseButtonForAnyProvider() {
        Map<String, Object> store = new HashMap<>();
        SharedPreferences prefs = inMemoryPrefs(store);

        assertNull(AiConfig.active(prefs));
        for (AiConfig.Provider p : AiConfig.PROVIDERS) {
            assertFalse("Unconfigured " + p.id + " must not show Use button",
                    AiConfig.canShowUseButton(prefs, p.id));
        }

        // Even if legacy prefs had ai_provider="gemini" without any key, Gemini must not appear active
        store.put("ai_provider", "gemini");
        assertNull(AiConfig.active(prefs));
        assertFalse(AiConfig.canShowUseButton(prefs, "gemini"));
    }

    // --- Rule 2: First configured AI automatically becomes active, regardless of which AI ---

    @Test
    public void firstConfiguredAiAutoActivatesRegardlessOfProvider() {
        for (String id : new String[] { "claude", "deepseek", "gemini", "zhipu" }) {
            SharedPreferences prefs = inMemoryPrefs(new HashMap<>());
            AiConfig.setApiKey(prefs, id, "sk-test-" + id);

            AiConfig.Provider active = AiConfig.active(prefs);
            assertNotNull(active);
            assertEquals(id, active.id);
            // Active AI shows "Active" badge, NOT the "Use this AI" button
            assertFalse(AiConfig.canShowUseButton(prefs, id));
        }
    }

    // --- Rule 3 & 4: Second configured AI does NOT auto-switch; button appears and switches on click ---

    @Test
    public void secondConfiguredAiDoesNotAutoSwitchAndShowsUseButtonUntilSelected() {
        SharedPreferences prefs = inMemoryPrefs(new HashMap<>());

        // 1st AI: Claude -> auto-active
        AiConfig.setApiKey(prefs, "claude", "sk-claude-1");
        assertEquals("claude", AiConfig.active(prefs).id);
        assertFalse(AiConfig.canShowUseButton(prefs, "claude"));

        // 2nd AI: DeepSeek -> must NOT auto-switch; Use button appears for DeepSeek only
        AiConfig.setApiKey(prefs, "deepseek", "sk-deepseek-2");
        assertEquals("claude", AiConfig.active(prefs).id);
        assertFalse(AiConfig.canShowUseButton(prefs, "claude"));
        assertTrue(AiConfig.canShowUseButton(prefs, "deepseek"));
        assertFalse(AiConfig.canShowUseButton(prefs, "gemini")); // unconfigured

        // User clicks "Use this AI" on DeepSeek -> switches cleanly
        AiConfig.setActive(prefs, "deepseek");
        assertEquals("deepseek", AiConfig.active(prefs).id);
        assertFalse(AiConfig.canShowUseButton(prefs, "deepseek"));
        assertTrue(AiConfig.canShowUseButton(prefs, "claude"));

        // Unconfigured provider cannot be forced active
        AiConfig.setActive(prefs, "gemini");
        assertEquals("deepseek", AiConfig.active(prefs).id);
    }

    // --- Rule 6: Deleting active AI's key falls back to earliest configured; deleting all -> null ("Not set") ---

    @Test
    public void deletingActiveKeyFallsBackToEarliestConfiguredAndClearsWhenNoneLeft() {
        SharedPreferences prefs = inMemoryPrefs(new HashMap<>());

        // Configure in non-alphabetical order: zhipu (1st), claude (2nd), openai (3rd)
        AiConfig.setApiKey(prefs, "zhipu", "sk-zhipu");
        AiConfig.setApiKey(prefs, "claude", "sk-claude");
        AiConfig.setApiKey(prefs, "openai", "sk-openai");
        assertEquals("zhipu", AiConfig.active(prefs).id);

        // User switches active to openai (3rd configured)
        AiConfig.setActive(prefs, "openai");
        assertEquals("openai", AiConfig.active(prefs).id);

        // Delete active openai key -> must switch to earliest configured remaining (zhipu, NOT alphabetical claude)
        AiConfig.setApiKey(prefs, "openai", "");
        assertEquals("zhipu", AiConfig.active(prefs).id);
        assertFalse(AiConfig.canShowUseButton(prefs, "openai"));

        // Delete active zhipu key -> falls back to claude
        AiConfig.setApiKey(prefs, "zhipu", "");
        assertEquals("claude", AiConfig.active(prefs).id);

        // Delete last remaining key -> active becomes null (home shows "Not set", no Use buttons anywhere)
        AiConfig.setApiKey(prefs, "claude", "");
        assertNull(AiConfig.active(prefs));
        for (AiConfig.Provider p : AiConfig.PROVIDERS) {
            assertFalse(AiConfig.canShowUseButton(prefs, p.id));
        }
    }

    // --- Rule 5: Ollama / Custom with server endpoint only counts as configured ---

    @Test
    public void ollamaWithEndpointOnlyCountsAsConfigured() {
        SharedPreferences prefs = inMemoryPrefs(new HashMap<>());

        // Endpoint only as first AI -> configured and auto-activated
        AiConfig.setEndpoint(prefs, "custom", "192.168.1.10:11434/v1");
        assertTrue(AiConfig.hasKey(prefs, "custom"));
        assertEquals("custom", AiConfig.active(prefs).id);
        assertFalse(AiConfig.canShowUseButton(prefs, "custom"));

        // Add Gemini as 2nd AI -> stays on Ollama, Gemini shows Use button
        AiConfig.setApiKey(prefs, "gemini", "AIza-test");
        assertEquals("custom", AiConfig.active(prefs).id);
        assertTrue(AiConfig.canShowUseButton(prefs, "gemini"));

        // Clear Ollama endpoint -> falls back to Gemini; Ollama no longer shows Use button
        AiConfig.setEndpoint(prefs, "custom", "");
        assertFalse(AiConfig.hasKey(prefs, "custom"));
        assertEquals("gemini", AiConfig.active(prefs).id);
        assertFalse(AiConfig.canShowUseButton(prefs, "custom"));

        // Re-add Ollama endpoint while Gemini is active -> does not auto-switch, shows Use button
        AiConfig.setEndpoint(prefs, "custom", "192.168.1.10:11434/v1");
        assertEquals("gemini", AiConfig.active(prefs).id);
        assertTrue(AiConfig.canShowUseButton(prefs, "custom"));
    }

    // --- Rule 8: Legacy upgrade (both cases) without altering any saved keys, endpoints, or models ---

    @Test
    public void legacyUpgradePreservesConfiguredActiveAndFallsBackInListOrderWhenUnconfigured() {
        // Case 1: Active AI ("deepseek") is already configured -> stays unchanged; all settings preserved
        {
            Map<String, Object> store = new HashMap<>();
            store.put("ai_provider", "deepseek");
            store.put("ai_key_deepseek", "sk-ds-legacy");
            store.put("ai_model_deepseek", "deepseek-v4-pro");
            store.put("ai_key_openai", "sk-oa-legacy");
            store.put("ai_endpoint_custom", "10.0.0.5:11434/v1");
            SharedPreferences prefs = inMemoryPrefs(store);

            AiConfig.Provider act = AiConfig.active(prefs);
            assertNotNull(act);
            assertEquals("deepseek", act.id);
            assertEquals("sk-ds-legacy", AiConfig.apiKey(prefs, "deepseek"));
            assertEquals("deepseek-v4-pro", AiConfig.model(prefs, "deepseek"));
            assertEquals("sk-oa-legacy", AiConfig.apiKey(prefs, "openai"));
            assertEquals("10.0.0.5:11434/v1", AiConfig.endpoint(prefs, "custom"));
        }

        // Case 2: Active AI ("gemini") is NOT configured, but "zhipu" and "claude" ARE configured (no order key)
        // -> auto-switches to first in PROVIDERS list order ("claude"), preserving all keys, endpoints, models
        {
            Map<String, Object> store = new HashMap<>();
            store.put("ai_provider", "gemini");
            store.put("ai_key_zhipu", "sk-zhipu-legacy");
            store.put("ai_model_zhipu", "glm-4-flash-250414");
            store.put("ai_key_claude", "sk-claude-legacy");
            store.put("ai_model_claude", "claude-sonnet-5-6");
            store.put("ai_endpoint_doubao", "ep-legacy-123");
            SharedPreferences prefs = inMemoryPrefs(store);

            AiConfig.Provider act = AiConfig.active(prefs);
            assertNotNull(act);
            assertEquals("claude", act.id);
            assertFalse(AiConfig.canShowUseButton(prefs, "claude"));
            assertTrue(AiConfig.canShowUseButton(prefs, "zhipu"));
            assertFalse(AiConfig.canShowUseButton(prefs, "gemini"));
            // Verify nothing was cleared or altered
            assertEquals("sk-zhipu-legacy", AiConfig.apiKey(prefs, "zhipu"));
            assertEquals("glm-4-flash-250414", AiConfig.model(prefs, "zhipu"));
            assertEquals("sk-claude-legacy", AiConfig.apiKey(prefs, "claude"));
            assertEquals("claude-sonnet-5-6", AiConfig.model(prefs, "claude"));
            assertEquals("ep-legacy-123", AiConfig.endpoint(prefs, "doubao"));
        }
    }

    // --- Auto-fallback toggle visibility, ordering, and delete/re-add persistence ---

    @Test
    public void autoFallbackDefaultsOffAndShowsOnlyWithTwoOrMoreConfiguredAis() {
        SharedPreferences prefs = inMemoryPrefs(new HashMap<>());
        assertFalse(AiConfig.autoFallback(prefs));
        assertFalse(AiConfig.canShowAutoFallback(prefs));

        // 1 AI configured -> still hidden
        AiConfig.setApiKey(prefs, "gemini", "AIza-1");
        assertFalse(AiConfig.canShowAutoFallback(prefs));
        assertEquals(1, AiConfig.fallbackTargets(prefs).size());

        // 2 AIs configured -> toggle shown, still OFF by default
        AiConfig.setApiKey(prefs, "deepseek", "sk-ds-1");
        assertTrue(AiConfig.canShowAutoFallback(prefs));
        assertFalse(AiConfig.autoFallback(prefs));
        // When OFF, fallbackTargets only contains active AI
        java.util.List<Translator.ProviderTarget> offTargets = AiConfig.fallbackTargets(prefs);
        assertEquals(1, offTargets.size());
        assertEquals("gemini", offTargets.get(0).providerId);

        // Turn ON -> fallbackTargets includes active + other configured AIs
        AiConfig.setAutoFallback(prefs, true);
        assertTrue(AiConfig.autoFallback(prefs));
        java.util.List<Translator.ProviderTarget> onTargets = AiConfig.fallbackTargets(prefs);
        assertEquals(2, onTargets.size());
        assertEquals("gemini", onTargets.get(0).providerId);
        assertEquals("deepseek", onTargets.get(1).providerId);
    }

    @Test
    public void autoFallbackOrderFollowsConfiguredOrderAndNeverIncludesUnconfigured() {
        SharedPreferences prefs = inMemoryPrefs(new HashMap<>());
        // Configure in specific order: zhipu (1st), claude (2nd), custom/ollama (3rd), openai (4th)
        AiConfig.setApiKey(prefs, "zhipu", "sk-zhipu");
        AiConfig.setApiKey(prefs, "claude", "sk-claude");
        AiConfig.setEndpoint(prefs, "custom", "192.168.1.5:11434/v1");
        AiConfig.setApiKey(prefs, "openai", "sk-openai");
        // Switch active to claude (2nd)
        AiConfig.setActive(prefs, "claude");
        AiConfig.setAutoFallback(prefs, true);

        java.util.List<Translator.ProviderTarget> targets = AiConfig.fallbackTargets(prefs);
        assertEquals(4, targets.size());
        // Active first, then next configured AIs in circular configured order: custom, openai, zhipu (never unconfigured)
        assertEquals("claude", targets.get(0).providerId);
        assertEquals("custom", targets.get(1).providerId);
        assertEquals("openai", targets.get(2).providerId);
        assertEquals("zhipu", targets.get(3).providerId);
        for (Translator.ProviderTarget t : targets) {
            assertTrue("Target must be usable: " + t.providerId, t.isUsable());
        }
    }

    @Test
    public void autoFallbackHidesOnDeleteToOneAiAndRestoresChoiceWhenSecondReadded() {
        SharedPreferences prefs = inMemoryPrefs(new HashMap<>());
        AiConfig.setApiKey(prefs, "gemini", "AIza-1");
        AiConfig.setApiKey(prefs, "openai", "sk-oa-1");
        AiConfig.setAutoFallback(prefs, true);
        assertTrue(AiConfig.canShowAutoFallback(prefs));
        assertTrue(AiConfig.autoFallback(prefs));
        assertEquals(2, AiConfig.fallbackTargets(prefs).size());

        // Delete 2nd AI down to 1 -> toggle hidden, fallbackTargets has only 1 AI, but saved preference is preserved
        AiConfig.setApiKey(prefs, "openai", "");
        assertFalse(AiConfig.canShowAutoFallback(prefs));
        assertEquals(1, AiConfig.fallbackTargets(prefs).size());
        assertEquals("gemini", AiConfig.fallbackTargets(prefs).get(0).providerId);

        // Add another 2nd AI -> toggle reappears and restores previous ON choice
        AiConfig.setApiKey(prefs, "deepseek", "sk-ds-1");
        assertTrue(AiConfig.canShowAutoFallback(prefs));
        assertTrue(AiConfig.autoFallback(prefs));
        java.util.List<Translator.ProviderTarget> restored = AiConfig.fallbackTargets(prefs);
        assertEquals(2, restored.size());
        assertEquals("gemini", restored.get(0).providerId);
        assertEquals("deepseek", restored.get(1).providerId);
    }
}
