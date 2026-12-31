package com.suboverlay;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.util.Map;
import org.junit.Test;

public class AiClientTest {
    @Test public void parsesPlainJsonLines() {
        String raw = "{\"lines\":[{\"i\":10,\"t\":\"你好\"},{\"i\":11,\"t\":\"世界\"},{\"i\":99,\"t\":\"忽略\"}]}";
        Map<Integer, String> out = AiClient.parseLinesJson(raw, 10, 2);
        assertEquals(2, out.size());
        assertEquals("你好", out.get(10));
        assertEquals("世界", out.get(11));
    }

    @Test public void stripsMarkdownCodeFence() {
        String raw = "```json\n{\"lines\":[{\"i\":0,\"t\":\"早安\"}]}\n```";
        Map<Integer, String> out = AiClient.parseLinesJson(raw, 0, 1);
        assertEquals(1, out.size());
        assertEquals("早安", out.get(0));
    }

    @Test public void handlesMalformedJsonGracefully() {
        Map<Integer, String> out = AiClient.parseLinesJson("not json at all", 0, 5);
        assertTrue(out.isEmpty());
    }

    @Test public void resolvesAutoAndDoubaoEndpoint() {
        AiConfig.Provider doubao = AiConfig.byId("doubao");
        assertEquals("ep-2026-custom", AiClient.resolveModel(doubao, "auto", "ep-2026-custom"));
        assertEquals("doubao-1-5-lite-32k", AiClient.resolveModel(doubao, "auto", ""));
        AiConfig.Provider claude = AiConfig.byId("claude");
        assertEquals("claude-haiku-5-5", AiClient.resolveModel(claude, "auto", ""));
        assertEquals("claude-sonnet-5-6", AiClient.resolveModel(claude, "claude-sonnet-5-6", ""));
        assertEquals("gpt-oss-120b", AiClient.resolveModel(AiConfig.byId("cerebras"), "auto", ""));
        assertEquals("gpt-6-luna", AiClient.resolveModel(AiConfig.byId("openai"), "auto", ""));
        assertEquals("deepseek-v4-flash", AiClient.resolveModel(AiConfig.byId("deepseek"), "auto", ""));
        assertEquals("grok-4.3", AiClient.resolveModel(AiConfig.byId("grok"), "auto", ""));
        assertEquals("openai/gpt-oss-20b", AiClient.resolveModel(AiConfig.byId("groq"), "auto", ""));
        assertEquals("google/gemini-3.5-flash-lite", AiClient.resolveModel(AiConfig.byId("openrouter"), "auto", ""));
        assertEquals("qwen/qwen2.5-72b-instruct", AiClient.resolveModel(AiConfig.byId("nvidia"), "auto", ""));
    }

    @Test public void hasTwentyProvidersWithMinimaxAndWithoutGithub() {
        assertEquals(20, AiConfig.PROVIDERS.length);
        assertEquals("cerebras", AiConfig.byId("cerebras").id);
        assertEquals("deepl", AiConfig.byId("deepl").id);
        org.junit.Assert.assertNull(AiConfig.byId("github"));
        assertEquals("minimax", AiConfig.byId("minimax").id);
        assertEquals("nvidia", AiConfig.byId("nvidia").id);
        assertEquals("custom", AiConfig.byId("custom").id);
        assertEquals("siliconflow", AiConfig.byId("siliconflow").id);
    }

    @Test public void legacyGithubUserIsTreatedAsUnconfiguredWithoutCrash() {
        java.util.Map<String, Object> map = new java.util.HashMap<>();
        map.put("ai_provider", "github");
        map.put("ai_key_github", "ghp_old_token");
        android.content.SharedPreferences prefs = (android.content.SharedPreferences) java.lang.reflect.Proxy.newProxyInstance(
                android.content.SharedPreferences.class.getClassLoader(),
                new Class<?>[]{android.content.SharedPreferences.class},
                (proxy, method, args) -> {
                    String n = method.getName();
                    if ("getString".equals(n)) {
                        Object v = map.get(args[0]);
                        return v instanceof String ? (String) v : (String) args[1];
                    }
                    if ("getBoolean".equals(n)) {
                        Object v = map.get(args[0]);
                        return v instanceof Boolean ? (Boolean) v : (Boolean) args[1];
                    }
                    if ("contains".equals(n)) return map.containsKey(args[0]);
                    if ("getAll".equals(n)) return map;
                    return null;
                });
        org.junit.Assert.assertFalse(AiConfig.hasKey(prefs, "github"));
        org.junit.Assert.assertNull(AiConfig.active(prefs));
        assertEquals(0, AiConfig.fallbackTargets(prefs).size());
    }

    @Test public void picksLiveModelAndCachesAndExcludesNonChat() {
        AiClient.clearLiveModelCache();
        AiConfig.Provider nvidia = AiConfig.byId("nvidia");
        // Built-in model present -> preferred
        assertEquals("qwen/qwen2.5-72b-instruct", AiClient.pickModelFromList(nvidia,
                java.util.Arrays.asList("text-embedding-3", "qwen/qwen2.5-72b-instruct", "fast-mini-9"), null));
        // Built-in missing -> picks newest fast/light chat model, skipping embed/whisper/tts/guard/code
        assertEquals("meta/llama-4.2-turbo", AiClient.pickModelFromList(nvidia,
                java.util.Arrays.asList("whisper-large-v3", "text-embed-mini-99", "meta/llama-3.1-turbo",
                        "meta/llama-4.2-turbo", "coder-flash-9", "llama-guard-4-mini"), null));
        // Custom provider picks first model from /v1/models
        AiConfig.Provider custom = AiConfig.byId("custom");
        assertEquals("my-local-model:latest", AiClient.pickModelFromList(custom,
                java.util.Arrays.asList("my-local-model:latest", "other-mini:7b"), null));
    }

    @Test public void liveAutoModelCachesAndFallsBackOnFetchError() {
        AiClient.ModelsFetcher prev = AiClient.modelsFetcher;
        try {
            AiClient.clearLiveModelCache();
            final int[] calls = {0};
            AiClient.modelsFetcher = (pid, k, ep) -> {
                calls[0]++;
                return java.util.Arrays.asList("nvidia/new-flash-3.6", "nvidia/old-flash-2.0");
            };
            AiConfig.Provider nvidia = AiConfig.byId("nvidia");
            assertEquals("nvidia/new-flash-3.6", AiClient.resolveAutoModelLive(nvidia, "k", "", false, null));
            assertEquals("nvidia/new-flash-3.6", AiClient.resolveAutoModelLive(nvidia, "k", "", false, null));
            assertEquals(1, calls[0]); // cached

            // Refresh excluding failed model picks next candidate
            assertEquals("nvidia/old-flash-2.0", AiClient.resolveAutoModelLive(nvidia, "k", "", true, "nvidia/new-flash-3.6"));
            assertEquals(2, calls[0]);

            // Fetch failure falls back to built-in default
            AiClient.clearLiveModelCache();
            AiClient.modelsFetcher = (pid, k, ep) -> { throw new java.io.IOException("network down"); };
            assertEquals("qwen/qwen2.5-72b-instruct", AiClient.resolveAutoModelLive(nvidia, "k", "", false, null));
        } finally {
            AiClient.modelsFetcher = prev;
            AiClient.clearLiveModelCache();
        }
    }

    @Test public void detectsModelNotFoundFailures() {
        assertTrue(new Gemini.Failure(404, "", "not found", 0).modelNotFound());
        assertTrue(new Gemini.Failure(410, "", "gone", 0).modelNotFound());
        assertTrue(new Gemini.Failure(400, "model_decommissioned", "The model has been decommissioned", 0).modelNotFound());
        assertTrue(new Gemini.Failure(400, "", "Model llama-3 does not exist", 0).modelNotFound());
        org.junit.Assert.assertFalse(new Gemini.Failure(400, "invalid_request", "Missing required field", 0).modelNotFound());
    }

    @Test public void selectsDeepLFreeAndProEndpointsAndLanguages() {
        assertEquals("https://api-free.deepl.com/v2/translate", AiClient.deepLEndpoint("abcd-1234:fx"));
        assertEquals("https://api.deepl.com/v2/translate", AiClient.deepLEndpoint("abcd-1234"));
        assertEquals("ZH-HANT", AiClient.deepLTargetLang("zh-TW"));
        assertEquals("ZH-HANS", AiClient.deepLTargetLang("zh-CN"));
        assertEquals("EN-US", AiClient.deepLTargetLang("en"));
        assertEquals("PT-BR", AiClient.deepLTargetLang("pt-BR"));
        assertEquals("JA", AiClient.deepLTargetLang("ja"));
        assertEquals("KO", AiClient.deepLTargetLang("ko"));
    }

    @Test public void parsesDeepLResponseInOrder() {
        String raw = "{\"translations\":[{\"text\":\"你好\"},{\"text\":\"世界\"}]}";
        Map<Integer, String> out = AiClient.parseDeepLJson(raw, 50, 2);
        assertEquals(2, out.size());
        assertEquals("你好", out.get(50));
        assertEquals("世界", out.get(51));
    }

    @Test public void normalizesCustomEndpointAndModelOverride() {
        AiConfig.Provider custom = AiConfig.byId("custom");
        assertEquals("qwen2.5:7b", AiClient.resolveModel(custom, "auto", "192.168.1.10:11434/v1"));
        assertEquals("llama3.2:3b", AiClient.resolveModel(custom, "auto", "192.168.1.10:11434/v1|llama3.2:3b"));
        String httpScheme = "http" + "://";
        String httpsScheme = "https" + "://";
        assertEquals(httpScheme + "192.168.1.10:11434/v1/chat/completions",
                AiClient.resolveCustomEndpointUrl("192.168.1.10:11434"));
        assertEquals(httpScheme + "192.168.1.10:11434/v1/chat/completions",
                AiClient.resolveCustomEndpointUrl("192.168.1.10:11434/v1/"));
        assertEquals(httpScheme + "192.168.1.10:11434/v1/chat/completions",
                AiClient.resolveCustomEndpointUrl("192.168.1.10:11434/v1|llama3.2:3b"));
        assertEquals(httpsScheme + "localhost:8443/v2/chat/completions",
                AiClient.resolveCustomEndpointUrl(httpsScheme + "localhost:8443/v2/chat/completions"));
        assertEquals("", AiClient.resolveCustomEndpointUrl("   "));
    }

    @Test public void languageNamesAndSerbianLatinPromptCoverAllNewLanguages() {
        String[][] expected = {
                {"ar", "Arabic", "العربية"},
                {"bg", "Bulgarian", "Български"},
                {"bn", "Bengali", "বাংলা"},
                {"bs", "Bosnian", "Bosanski"},
                {"ca", "Catalan", "Català"},
                {"da", "Danish", "Dansk"},
                {"el", "Greek", "Ελληνικά"},
                {"et", "Estonian", "Eesti"},
                {"fa", "Persian", "فارسی"},
                {"fi", "Finnish", "Suomi"},
                {"he", "Hebrew", "עברית"},
                {"hr", "Croatian", "Hrvatski"},
                {"hu", "Hungarian", "Magyar"},
                {"kk", "Kazakh", "Қазақша"},
                {"lt", "Lithuanian", "Lietuvių"},
                {"lv", "Latvian", "Latviešu"},
                {"mk", "Macedonian", "Македонски"},
                {"ms", "Malay", "Bahasa Melayu"},
                {"nb", "Norwegian Bokmål", "Norsk bokmål"},
                {"ro", "Romanian", "Română"},
                {"sk", "Slovak", "Slovenčina"},
                {"sl", "Slovenian", "Slovenščina"},
                {"sq", "Albanian", "Shqip"},
                {"sr", "Serbian", "Srpski"},
                {"sv", "Swedish", "Svenska"},
                {"ta", "Tamil", "தமிழ்"},
        };
        for (String[] row : expected) {
            String name = AiClient.languageName(row[0]);
            assertTrue("Missing English name for " + row[0] + ": " + name, name.contains(row[1]));
            assertTrue("Missing native name for " + row[0] + ": " + name, name.contains(row[2]));
        }
        String srPrompt = AiClient.promptFor("sr", true);
        assertTrue(srPrompt.contains("Serbian (Srpski)"));
        assertTrue(srPrompt.toLowerCase(java.util.Locale.ROOT).contains("latin"));
        assertTrue(srPrompt.toLowerCase(java.util.Locale.ROOT).contains("never cyrillic"));
    }

    @Test public void deepLMapsNewLanguagesAndRejectsUnsupportedWithoutFallingBackToEnglish() throws Exception {
        String[] codes = {
                "ar", "bg", "bn", "bs", "ca", "da", "el", "et", "fa", "fi",
                "he", "hr", "hu", "kk", "lt", "lv", "mk", "ms", "nb", "ro",
                "sk", "sl", "sq", "sr", "sv", "ta"
        };
        for (String c : codes) {
            assertEquals(c.toUpperCase(java.util.Locale.US), AiClient.deepLTargetLang(c));
        }
        assertEquals("NB", AiClient.deepLTargetLang("no"));
        assertEquals("HE", AiClient.deepLTargetLang("iw"));

        // Unsupported language must return null (never silently EN-US) and throw a clear Gemini.Failure
        org.junit.Assert.assertNull(AiClient.deepLTargetLang("xx-unknown"));
        org.junit.Assert.assertNull(AiClient.deepLTargetLang("arm"));
        try {
            AiClient.translate("deepl", "fake-key:fx", "auto", "", "xx-unknown", "",
                    java.util.Collections.emptyList(), 0,
                    java.util.Collections.singletonList("Hello"), java.util.Collections.emptyList());
            org.junit.Assert.fail("Expected Gemini.Failure for unsupported DeepL target language");
        } catch (Gemini.Failure f) {
            assertEquals(400, f.http);
            assertEquals("unsupported_language", f.code);
            org.junit.Assert.assertFalse("Must not be misclassified as content-blocked", f.blocked());
            org.junit.Assert.assertFalse("Must not be misclassified as badKey", f.badKey());
        }

        // Server-side DeepL 400 target_lang error is tagged as unsupported_language
        Gemini.Failure srvErr = AiClient.toFailure(400,
                "{\"message\":\"Value for 'target_lang' not supported.\"}", 0, "fake-key", "deepl");
        assertEquals(400, srvErr.http);
        assertEquals("unsupported_language", srvErr.code);
        org.junit.Assert.assertFalse(srvErr.blocked());
        org.junit.Assert.assertFalse(srvErr.badKey());
    }
}
