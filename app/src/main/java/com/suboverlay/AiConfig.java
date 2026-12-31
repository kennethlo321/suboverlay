package com.suboverlay;

import android.content.SharedPreferences;

/**
 * Multi-AI translation provider configuration (20 popular providers, A-Z sorted with active provider pinned first).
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

    // Strict A-Z alphabetical order (20 popular AI providers)
    static final Provider[] PROVIDERS = {
            new Provider("cerebras", "Cerebras", "Ce", 0xFF7C3AED,
                    new String[] {"auto", "gpt-oss-120b", "llama-3.3-70b", "llama3.1-8b"},
                    new String[] {"AUTO", "GPT-OSS 120B", "Llama 3.3 70B", "Llama 3.1 8B"}, false),
            new Provider("openai", "ChatGPT", "O", 0xFF10A37F,
                    new String[] {"auto", "gpt-6-luna", "gpt-4.1-mini", "gpt-4o-mini"},
                    new String[] {"AUTO", "GPT-6 Luna", "GPT-4.1 mini", "GPT-4o mini"}, false),
            new Provider("claude", "Claude", "C", 0xFFD97757,
                    new String[] {"auto", "claude-haiku-5-5", "claude-sonnet-5-6"},
                    new String[] {"AUTO", "Claude Haiku 5.5", "Claude Sonnet 5.6"}, false),
            new Provider("cohere", "Cohere", "Co", 0xFF39594D,
                    new String[] {"auto", "command-a-03-2025", "command-r7b-12-2024"},
                    new String[] {"AUTO", "Command A", "Command R7B"}, false),
            new Provider("deepl", "DeepL", "DL", 0xFF0F2B46,
                    new String[] {"auto", "quality_optimized", "latency_optimized"},
                    new String[] {"AUTO", "Quality Optimized", "Latency Optimized"}, false),
            new Provider("deepseek", "DeepSeek", "D", 0xFF4D6BFE,
                    new String[] {"auto", "deepseek-v4-flash", "deepseek-v4-pro"},
                    new String[] {"AUTO", "DeepSeek-V4 Flash", "DeepSeek-V4 Pro"}, false),
            new Provider("doubao", "Doubao (豆包)", "豆", 0xFF3B82F6,
                    new String[] {"auto", "doubao-1-5-lite-32k", "doubao-1-5-pro-32k"},
                    new String[] {"AUTO", "Doubao 1.5 Lite", "Doubao 1.5 Pro"}, true),
            new Provider("gemini", "Gemini", "G", 0xFF4285F4,
                    new String[] {"auto", Gemini.MODELS[0], Gemini.MODELS[1]},
                    new String[] {"AUTO", "Gemini 3.8 Flash", "Gemini 3.5 Flash-Lite"}, false),
            new Provider("grok", "Grok", "X", 0xFF1D9BF0,
                    new String[] {"auto", "grok-4.3", "grok-3-mini", "grok-3"},
                    new String[] {"AUTO", "Grok 4.3", "Grok 3 Mini", "Grok 3"}, false),
            new Provider("groq", "Groq", "g", 0xFFF55036,
                    new String[] {"auto", "openai/gpt-oss-20b", "openai/gpt-oss-120b", "qwen/qwen3.6-27b"},
                    new String[] {"AUTO", "GPT-OSS 20B", "GPT-OSS 120B", "Qwen 3.6 27B"}, false),
            new Provider("kimi", "Kimi", "K", 0xFF111116,
                    new String[] {"auto", "kimi-k3.2-flash", "kimi-k3.1-pro"},
                    new String[] {"AUTO", "Kimi K3.2 Flash", "Kimi K3.1 Pro"}, false),
            new Provider("minimax", "MiniMax", "MM", 0xFFE91E63,
                    new String[] {"auto", "MiniMax-M3", "MiniMax-M3.1-Flash", "MiniMax-M4"},
                    new String[] {"AUTO", "MiniMax-M3", "MiniMax-M3.1-Flash", "MiniMax-M4"}, false),
            new Provider("mistral", "Mistral", "M", 0xFFFF8205,
                    new String[] {"auto", "mistral-small-latest", "mistral-medium-latest"},
                    new String[] {"AUTO", "Mistral Small", "Mistral Medium"}, false),
            new Provider("nvidia", "NVIDIA NIM", "NV", 0xFF76B900,
                    new String[] {"auto", "qwen/qwen2.5-72b-instruct"},
                    new String[] {"AUTO", "Qwen 2.5 72B"}, false),
            new Provider("custom", "Ollama / Custom", "OL", 0xFF1E293B,
                    new String[] {"auto", "qwen2.5:7b", "llama3.1:8b", "gemma3:12b"},
                    new String[] {"AUTO", "qwen2.5:7b", "llama3.1:8b", "gemma3:12b"}, true),
            new Provider("openrouter", "OpenRouter", "OR", 0xFF6366F1,
                    new String[] {"auto", "google/gemini-3.5-flash-lite", "google/gemini-3.6-flash"},
                    new String[] {"AUTO", "Gemini 3.5 Flash-Lite", "Gemini 3.6 Flash"}, false),
            new Provider("perplexity", "Perplexity", "P", 0xFF20808D,
                    new String[] {"auto", "sonar", "sonar-pro"},
                    new String[] {"AUTO", "Sonar", "Sonar Pro"}, false),
            new Provider("qwen", "Qwen (通義千問)", "Q", 0xFF615CED,
                    new String[] {"auto", "qwen-turbo", "qwen-plus"},
                    new String[] {"AUTO", "Qwen Turbo", "Qwen Plus"}, false),
            new Provider("siliconflow", "SiliconFlow (硅基流動)", "SF", 0xFF6D28D9,
                    new String[] {"auto", "Qwen/Qwen2.5-7B-Instruct", "deepseek-ai/DeepSeek-V3"},
                    new String[] {"AUTO", "Qwen 2.5 7B", "DeepSeek-V3"}, false),
            new Provider("zhipu", "Zhipu GLM", "Z", 0xFF3855FF,
                    new String[] {"auto", "glm-4.7-flash", "glm-4-flash-250414"},
                    new String[] {"AUTO", "GLM-4.7 Flash", "GLM-4 Flash"}, false),
    };

    private static final String KEY_ACTIVE = "ai_provider";
    private static final String KEY_CONFIG_ORDER = "ai_configured_order";
    private static final String KEY_AUTO_FALLBACK = "ai_auto_fallback";

    private AiConfig() {}

    static Provider byId(String id) {
        if (id == null || id.isEmpty()) return null;
        for (Provider p : PROVIDERS) if (p.id.equals(id)) return p;
        return null;
    }

    /** Returns the active provider first (if set), followed by all other providers in pure A-Z order. */
    static Provider[] orderedProviders(SharedPreferences prefs) {
        Provider act = active(prefs);
        Provider[] out = new Provider[PROVIDERS.length];
        if (act == null) {
            System.arraycopy(PROVIDERS, 0, out, 0, PROVIDERS.length);
            return out;
        }
        out[0] = act;
        int idx = 1;
        for (Provider p : PROVIDERS) {
            if (!p.id.equals(act.id)) out[idx++] = p;
        }
        return out;
    }

    /**
     * Returns the active configured AI provider, or null when no AI is configured.
     * Upgrade rules:
     * - If the currently selected AI is configured, keep it unchanged.
     * - If the currently selected AI is not configured (or unset) but another AI is configured,
     *   auto-select the earliest configured one (or first in list order on legacy upgrade).
     * - Never clears or alters any saved keys, endpoints, or models.
     */
    static Provider active(SharedPreferences prefs) {
        String saved = prefs.getString(KEY_ACTIVE, null);
        if (saved != null && !saved.isEmpty()) {
            Provider p = byId(saved);
            if (p != null && hasKey(prefs, p.id)) {
                return p;
            }
            Provider fallback = earliestConfigured(prefs);
            if (fallback != null) {
                prefs.edit().putString(KEY_ACTIVE, fallback.id).apply();
                return fallback;
            }
            return null;
        }
        Provider fallback = earliestConfigured(prefs);
        if (fallback != null) {
            prefs.edit().putString(KEY_ACTIVE, fallback.id).apply();
            return fallback;
        }
        return null;
    }

    static void setActive(SharedPreferences prefs, String id) {
        Provider p = byId(id);
        if (p == null) {
            prefs.edit().remove(KEY_ACTIVE).apply();
        } else if (hasKey(prefs, p.id)) {
            prefs.edit().putString(KEY_ACTIVE, p.id).apply();
        }
    }

    /** True only when the provider is configured AND is not the currently active AI. */
    static boolean canShowUseButton(SharedPreferences prefs, String id) {
        if (!hasKey(prefs, id)) return false;
        Provider act = active(prefs);
        return act == null || !id.equals(act.id);
    }

    /** User preference for auto-switching to another configured AI when unavailable (default OFF). */
    static boolean autoFallback(SharedPreferences prefs) {
        return prefs.getBoolean(KEY_AUTO_FALLBACK, false);
    }

    static void setAutoFallback(SharedPreferences prefs, boolean enabled) {
        prefs.edit().putBoolean(KEY_AUTO_FALLBACK, enabled).apply();
    }

    /** Returns all configured providers in the order they were configured (never includes unconfigured AIs). */
    static java.util.List<Provider> configuredProvidersInOrder(SharedPreferences prefs) {
        java.util.List<Provider> out = new java.util.ArrayList<>();
        java.util.Set<String> seen = new java.util.HashSet<>();
        for (String cid : readConfiguredOrder(prefs)) {
            Provider p = byId(cid);
            if (p != null && hasKey(prefs, p.id) && seen.add(p.id)) out.add(p);
        }
        for (Provider p : PROVIDERS) {
            if (hasKey(prefs, p.id) && seen.add(p.id)) out.add(p);
        }
        return out;
    }

    /** Toggle is only shown when at least 2 AIs are configured. */
    static boolean canShowAutoFallback(SharedPreferences prefs) {
        return configuredProvidersInOrder(prefs).size() >= 2;
    }

    /**
     * Builds the ordered fallback chain for Translator: active AI first, then the remaining configured AIs
     * in configured-order sequence. Returns only the active AI if autoFallback is OFF or <2 AIs are configured.
     */
    static java.util.List<Translator.ProviderTarget> fallbackTargets(SharedPreferences prefs) {
        java.util.List<Translator.ProviderTarget> out = new java.util.ArrayList<>();
        Provider act = active(prefs);
        if (act == null) return out;
        out.add(new Translator.ProviderTarget(act.id, apiKey(prefs, act.id), model(prefs, act.id), endpoint(prefs, act.id)));
        if (!autoFallback(prefs)) return out;
        java.util.List<Provider> configured = configuredProvidersInOrder(prefs);
        if (configured.size() < 2) return out;
        int start = -1;
        for (int i = 0; i < configured.size(); i++) {
            if (configured.get(i).id.equals(act.id)) { start = i; break; }
        }
        if (start < 0) {
            for (Provider p : configured) {
                if (!p.id.equals(act.id)) {
                    out.add(new Translator.ProviderTarget(p.id, apiKey(prefs, p.id), model(prefs, p.id), endpoint(prefs, p.id)));
                }
            }
        } else {
            for (int step = 1; step < configured.size(); step++) {
                Provider p = configured.get((start + step) % configured.size());
                out.add(new Translator.ProviderTarget(p.id, apiKey(prefs, p.id), model(prefs, p.id), endpoint(prefs, p.id)));
            }
        }
        return out;
    }

    static String apiKey(SharedPreferences prefs, String id) {
        if (id == null || id.isEmpty()) return "";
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
        if (id == null || id.isEmpty() || byId(id) == null) return;
        SharedPreferences.Editor e = prefs.edit();
        SecretStore.put(e, "ai_key_" + id, key);
        if ("gemini".equals(id)) {
            e.remove("key");
        }
        e.apply();
        Translator.resetProviderHealth(id);
        reconcileAfterConfigChange(prefs, id);
    }

    static String endpoint(SharedPreferences prefs, String id) {
        if (id == null || id.isEmpty()) return "";
        return prefs.getString("ai_endpoint_" + id, "");
    }

    static void setEndpoint(SharedPreferences prefs, String id, String endpoint) {
        if (id == null || id.isEmpty() || byId(id) == null) return;
        SharedPreferences.Editor e = prefs.edit();
        String trimmed = endpoint == null ? "" : endpoint.trim();
        if (trimmed.isEmpty()) e.remove("ai_endpoint_" + id);
        else e.putString("ai_endpoint_" + id, trimmed);
        e.apply();
        Translator.resetProviderHealth(id);
        reconcileAfterConfigChange(prefs, id);
    }

    private static void reconcileAfterConfigChange(SharedPreferences prefs, String id) {
        boolean configured = hasKey(prefs, id);
        java.util.List<String> order = readConfiguredOrder(prefs);
        boolean orderChanged = false;
        if (configured) {
            if (!order.contains(id)) {
                order.add(id);
                orderChanged = true;
            }
        } else {
            if (order.remove(id)) {
                orderChanged = true;
            }
        }

        SharedPreferences.Editor e = prefs.edit();
        if (orderChanged) {
            if (order.isEmpty()) e.remove(KEY_CONFIG_ORDER);
            else e.putString(KEY_CONFIG_ORDER, joinOrder(order));
        }

        String savedActive = prefs.getString(KEY_ACTIVE, null);
        boolean activeValid = savedActive != null && byId(savedActive) != null && hasKey(prefs, savedActive);
        if (configured) {
            if (!activeValid) {
                // First configured AI automatically becomes active; never auto-switch if another AI is active.
                e.putString(KEY_ACTIVE, id);
            }
        } else {
            if (!activeValid) {
                Provider next = earliestConfigured(prefs, order);
                if (next != null) e.putString(KEY_ACTIVE, next.id);
                else e.remove(KEY_ACTIVE);
            }
        }
        e.apply();
    }

    private static Provider earliestConfigured(SharedPreferences prefs) {
        return earliestConfigured(prefs, readConfiguredOrder(prefs));
    }

    private static Provider earliestConfigured(SharedPreferences prefs, java.util.List<String> order) {
        for (String cid : order) {
            Provider p = byId(cid);
            if (p != null && hasKey(prefs, p.id)) return p;
        }
        for (Provider p : PROVIDERS) {
            if (hasKey(prefs, p.id)) return p;
        }
        return null;
    }

    private static java.util.List<String> readConfiguredOrder(SharedPreferences prefs) {
        java.util.List<String> out = new java.util.ArrayList<>();
        String raw = prefs.getString(KEY_CONFIG_ORDER, "");
        if (raw == null || raw.isEmpty()) return out;
        for (String part : raw.split(",")) {
            String t = part.trim();
            if (!t.isEmpty() && byId(t) != null && !out.contains(t)) out.add(t);
        }
        return out;
    }

    private static String joinOrder(java.util.List<String> order) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < order.size(); i++) {
            if (i > 0) sb.append(',');
            sb.append(order.get(i));
        }
        return sb.toString();
    }

    static String model(SharedPreferences prefs, String id) {
        Provider p = byId(id);
        if (p == null) return "auto";
        String m = prefs.getString("ai_model_" + id, "auto");
        for (String valid : p.modelIds) if (valid.equals(m)) return m;
        return "auto";
    }

    static void setModel(SharedPreferences prefs, String id, String modelId) {
        if (id == null || id.isEmpty()) return;
        prefs.edit().putString("ai_model_" + id, modelId).apply();
        Translator.resetProviderHealth(id);
    }

    static String modelLabel(Provider p, String modelId, String autoText) {
        if (p == null) return autoText;
        for (int i = 0; i < p.modelIds.length; i++) {
            if (p.modelIds[i].equals(modelId)) {
                return "AUTO".equals(p.modelLabels[i]) ? autoText : p.modelLabels[i];
            }
        }
        return autoText;
    }

    static boolean hasKey(SharedPreferences prefs, String id) {
        if (id == null || id.isEmpty() || byId(id) == null) return false;
        if (!apiKey(prefs, id).isEmpty()) return true;
        return "custom".equals(id) && !endpoint(prefs, id).isEmpty();
    }

    static String maskKey(String key) {
        if (key == null || key.isEmpty()) return "";
        if (key.length() <= 8) return "••••••••";
        return key.substring(0, 4) + "••••••••" + key.substring(key.length() - 4);
    }
}
