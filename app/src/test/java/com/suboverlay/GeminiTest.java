package com.suboverlay;

import static org.junit.Assert.*;

import java.util.Map;
import org.json.JSONObject;
import org.junit.Test;

public class GeminiTest {
    private static String answer(String text) throws Exception {
        return "{\"steps\":[{\"type\":\"thought\",\"content\":[{\"type\":\"text\",\"text\":\"hm\"}]},{\"type\":\"model_output\",\"content\":[{\"type\":\"text\",\"text\":"
                + JSONObject.quote(text) + "}]}]}";
    }

    @Test public void readsTheLinesThatWereAskedFor() throws Exception {
        Map<Integer, String> m = Gemini.read(answer("{\"lines\":[{\"i\":4,\"t\":\"no\"},{\"i\":5,\"t\":\" a \"},{\"i\":6,\"t\":\"\"},{\"i\":7,\"t\":\"b\"},{\"i\":8,\"t\":\"no\"}]}"), 5, 3);
        assertEquals(Map.of(5, "a", 7, "b"), m);
    }

    @Test public void anAnswerCutOffHasNoLines() throws Exception {
        assertTrue(Gemini.read(answer("{\"lines\":[{\"i\":0,\"t\":\"a"), 0, 3).isEmpty());
        assertTrue(Gemini.read("{}", 0, 3).isEmpty());
    }

    @Test public void readsBothKindsOfError() {
        Gemini.Failure f = Gemini.failure(400, "{\"error\":{\"code\":\"safety\",\"message\":\"no\"}}", 0, "KEY");
        assertTrue(f.blocked());
        f = Gemini.failure(400, "[{\"error\":{\"code\":400,\"status\":\"INVALID_ARGUMENT\",\"message\":\"KEY is bad\",\"details\":[{\"reason\":\"API_KEY_INVALID\"}]}}]", 0, "KEY");
        assertTrue(f.badKey());
        assertEquals("… is bad", f.message);
        f = Gemini.failure(429, "{\"error\":{\"code\":429,\"status\":\"RESOURCE_EXHAUSTED\",\"details\":[{\"retryDelay\":\"31.5s\"}]}}", 0, "KEY");
        assertEquals(32, f.wait);
        assertTrue(f.busy());
        f = Gemini.failure(429, "{\"error\":{\"code\":429,\"status\":\"X\",\"message\":\"RequestsPerDay\"}}", 0, "KEY");
        assertEquals("quota_exceeded", f.code);
        assertEquals(7, Gemini.failure(503, "<html>", 7, "KEY").wait);
    }
}
