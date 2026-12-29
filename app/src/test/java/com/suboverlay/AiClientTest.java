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
        assertEquals("claude-haiku-4-5", AiClient.resolveModel(claude, "auto", ""));
        assertEquals("claude-sonnet-4-5", AiClient.resolveModel(claude, "claude-sonnet-4-5", ""));
    }
}
