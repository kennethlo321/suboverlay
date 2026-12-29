package com.suboverlay;

import android.content.SharedPreferences;

/**
 * Multi-AI translation provider configuration (14 popular providers, A-Z sorted with active provider pinned first).
 */
final class AiConfig {
    static final class Provider {
        final String id;
        final String displayName;
        final String badgeText;
        final int accentColor;
        final String[] modelIds;
        final String[] modelLabels;
        final boolean needsEndpoint;

        Provider(String id, String displayName, String badgeText, int accentColor,
                 String[] modelIds, String[] modelLabels, boolean needsEndpoint) {
            this.id = id;
            this.displayName = displayName;
            this.badgeText = badgeText;
            this.accentColor = accentColor;
            this.modelIds = modelIds;
            this.modelLabels = modelLabels;
            this.needsEndpoint = needsEndpoint;
        }
    }

    // Strict A-Z alphabetical order
    static final Provider[] PROVIDERS = {
            new Provider("openai", "ChatGPT", "O", 0xFF10A37F,
                    new String[] {"auto", "gpt-4o-mini", "gpt-4.1-mini"},
                    new String[] {"AUTO", "GPT-4o mini", "GPT-4.1 mini"}, false),
            new Provider("claude", "Claude", "C", 0xFFD97757,
                    new String[] {"auto", "claude-haiku-4-5", "claude-sonnet-4-5"},
                    new String[] {"AUTO", "Claude Haiku 4.5", "Claude Sonnet 4.5"}, false),
            new Provider("cohere", "Cohere", "Co", 0xFF39594D,
                    new String[] {"auto", "command-a-03-2025", "command-r7b-12-2024"},
                    new String[] {"AUTO", "Command A", "Command R7B"}, false),
            new Provider("deepseek", "DeepSeek", "D", 0xFF4D6BFE,
                    new String[] {"auto", "deepseek-chat", "deepseek-reasoner"},
                    new String[] {"AUTO", "DeepSeek-V3 (Chat)", "DeepSeek-R1"}, false),
            new Provider("doubao", "Doubao (豆包)", "豆", 0xFF3B82F6,
                    new String[] {"auto", "doubao-1-5-lite-32k", "doubao-1-5-pro-32k"},
                    new String[] {"AUTO", "Doubao 1.5 Lite", "Doubao 1.5 Pro"}, true),
            new Provider("gemini", "Gemini", "G", 0xFF4285F4,
                    new String[] {"auto", Gemini.MODELS[0], Gemini.MODELS[1]},
                    new String[] {"AUTO", "Gemini 3.8 Flash", "Gemini 3.5 Flash-Lite"}, false),
            new Provider("grok", "Grok", "X", 0xFF1D9BF0,
                    new String[] {"auto", "grok-3-mini", "grok-3"},
                    new String[] {"AUTO", "Grok 3 Mini", "Grok 3"}, false),
            new Provider("groq", "Groq", "g", 0xFFF55036,
                    new String[] {"auto", "llama-3.3-70b-versatile", "llama-3.1-8b-instant"},
                    new String[] {"AUTO", "Llama 3.3 70B", "Llama 3.1 8B Instant"}, false),
            new Provider("kimi", "Kimi", "K", 0xFF111116,
                    new String[] {"auto", "kimi-k3.2-flash", "kimi-k3.1-pro"},
                    new String[] {"AUTO", "Kimi K3.2 Flash", "Kimi K3.1 Pro"}, false),
            new Provider("mistral", "Mistral", "M", 0xFFFF8205,
                    new String[] {"auto", "mistral-small-latest", "mistral-medium-latest"},
                    new String[] {"AUTO", "Mistral Small", "Mistral Medium"}, false),
            new Provider("openrouter", "OpenRouter", "OR", 0xFF6366F1,
                    new String[] {"auto", "google/gemini-2.5-flash", "openai/gpt-4.1-mini", "deepseek/deepseek-chat-v3-0324"},
                    new String[] {"AUTO", "Gemini 2.5 Flash", "GPT-4.1 mini", "DeepSeek V3"}, false),
            new Provider("perplexity", "Perplexity", "P", 0xFF20808D,
                    new String[] {"auto", "sonar", "sonar-pro"},
                    new String[] {"AUTO", "Sonar", "Sonar Pro"}, false),
            new Provider("qwen", "Qwen (通義千問)", "Q", 0xFF615CED,
                    new String[] {"auto", "qwen-turbo", "qwen-plus"},
                    new String[] {"AUTO", "Qwen Turbo", "Qwen Plus"}, false),
            new Provider("zhipu", "Zhipu GLM", "Z", 0xFF3855FF,
                    new String[] {"auto", "glm-4.7-flash", "glm-4-flash-250414"},
                    new String[] {"AUTO", "GLM-4.7 Flash", "GLM-4 Flash"}, false),
    };

    private static final String KEY_ACTIVE = "ai_provider";

    private AiConfig() {}

    static Provider byId(String id) {
        for (Provider p : PROVIDERS) if (p.id.equals(id)) return p;
        for (Provider p : PROVIDERS) if ("gemini".equals(p.id)) return p;
        return PROVIDERS[0];
    }

    /** Returns the active (default) provider first, followed by all other providers in A-Z order. */
    static Provider[] orderedProviders(SharedPreferences prefs) {
        Provider act = active(prefs);
        Provider[] out = new Provider[PROVIDERS.length];
        out[0] = act;
        int idx = 1;
        for (Provider p : PROVIDERS) {
            if (!p.id.equals(act.id)) out[idx++] = p;
        }
        return out;
    }

    static Provider active(SharedPreferences prefs) {
        return byId(prefs.getString(KEY_ACTIVE, "gemini"));
    }

    static void setActive(SharedPreferences prefs, String id) {
        prefs.edit().putString(KEY_ACTIVE, byId(id).id).apply();
    }

    static String apiKey(SharedPreferences prefs, String id) {
        String k = SecretStore.get(prefs, "ai_key_" + id);
        if (k.isEmpty() && "gemini".equals(id)) {
            String legacy = prefs.getString("key", "");
            if (legacy != null && !legacy.isEmpty()) {
                // Migrate legacy plaintext Gemini key into encrypted ai_key_gemini and remove duplicate.
                SharedPreferences.Editor e = prefs.edit();
                SecretStore.put(e, "ai_key_gemini", legacy);
                e.remove("key").apply();
                return legacy.trim();
            }
        }
        return k;
    }

    static void setApiKey(SharedPreferences prefs, String id, String key) {
        SharedPreferences.Editor e = prefs.edit();
        SecretStore.put(e, "ai_key_" + id, key);
        if ("gemini".equals(id)) e.remove("key");
        e.apply();
    }

    static String endpoint(SharedPreferences prefs, String id) {
        return prefs.getString("ai_endpoint_" + id, "");
    }

    static void setEndpoint(SharedPreferences prefs, String id, String endpoint) {
        SharedPreferences.Editor e = prefs.edit();
        String trimmed = endpoint == null ? "" : endpoint.trim();
        if (trimmed.isEmpty()) e.remove("ai_endpoint_" + id);
        else e.putString("ai_endpoint_" + id, trimmed);
        e.apply();
    }

    static String model(SharedPreferences prefs, String id) {
        String m = prefs.getString("ai_model_" + id, "auto");
        Provider p = byId(id);
        for (String valid : p.modelIds) if (valid.equals(m)) return m;
        return "auto";
    }

    static void setModel(SharedPreferences prefs, String id, String modelId) {
        prefs.edit().putString("ai_model_" + id, modelId).apply();
    }

    static String modelLabel(Provider p, String modelId, String autoText) {
        for (int i = 0; i < p.modelIds.length; i++) {
            if (p.modelIds[i].equals(modelId)) {
                return "AUTO".equals(p.modelLabels[i]) ? autoText : p.modelLabels[i];
            }
        }
        return autoText;
    }

    static boolean hasKey(SharedPreferences prefs, String id) {
        return !apiKey(prefs, id).isEmpty();
    }

    static String maskKey(String key) {
        if (key == null || key.isEmpty()) return "";
        if (key.length() <= 8) return "••••••••";
        return key.substring(0, 4) + "••••••••" + key.substring(key.length() - 4);
    }
}
