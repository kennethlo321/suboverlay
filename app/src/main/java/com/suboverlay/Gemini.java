package com.suboverlay;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/** One Gemini request: some subtitle lines in, their Chinese out. The key goes in a header and is never logged. */
final class Gemini {
    static final String[] MODELS = {"gemini-3.8-flash", "gemini-3.5-flash-lite"};
    static final String SPARE = MODELS[1];      // when the chosen one is too busy or used up: the cheaper one, never a dearer one

    static final class Failure extends IOException {
        final int http, wait;               // wait: seconds the server asked for, 0 if it didn't say
        final String code, message;         // message: Google's own words, in English
        Failure(int http, String code, String message, int wait) {
            super(http + " " + code);
            this.http = http;
            this.code = code;
            this.message = message;
            this.wait = wait;
        }

        /** A wrong key is a 400 in practice for Gemini/xAI, though the documentation says 401. */
        boolean badKey() {
            if (place() || blocked() || tooLarge()) return false;
            if (http == 401) return true;
            String c = code == null ? "" : code.toLowerCase(java.util.Locale.ROOT);
            String m = message == null ? "" : message.toLowerCase(java.util.Locale.ROOT);
            if ("api_key_invalid".equals(c) || "invalid_api_key".equals(c) || "authentication_error".equals(c)) return true;
            if (http == 400 && (m.contains("incorrect api key") || m.contains("invalid api key")
                    || m.contains("api key not valid") || m.contains("invalid x-api-key")
                    || m.contains("invalid authentication"))) return true;
            return http == 403;
        }
        boolean place() {
            String c = code == null ? "" : code.toLowerCase(java.util.Locale.ROOT);
            String m = message == null ? "" : message.toLowerCase(java.util.Locale.ROOT);
            if (m.contains("location is not supported") || m.contains("not available in your country")
                    || m.contains("not available in your region") || m.contains("unsupported_country_region_territory")
                    || c.contains("unsupported_country") || c.contains("region_not_supported")) {
                return true;
            }
            return http == 403 && (m.contains("country") || m.contains("region") || m.contains("territory"));
        }
        boolean dailyQuota() {
            if ("quota_exceeded".equals(code) || "insufficient_quota".equals(code)) return true;
            if (http == 429 && message != null) {
                String m = message.toLowerCase(java.util.Locale.ROOT);
                return m.contains("perday") || m.contains("per day")
                        || m.contains("daily quota") || m.contains("daily limit");
            }
            return false;
        }
        boolean blocked() {
            String c = code == null ? "" : code.toLowerCase(java.util.Locale.ROOT);
            String m = message == null ? "" : message.toLowerCase(java.util.Locale.ROOT);
            if (http == 400 && c.matches("safety|jailbreak|prohibited_content|blocklist|recitation|language|spii|content_filter|content_policy|moderation")) {
                return true;
            }
            return (http == 400 || http == 403)
                    && (c.contains("content_filter") || c.contains("content_policy") || c.contains("moderation")
                    || m.contains("content policy") || m.contains("content management policy")
                    || m.contains("safety system") || m.contains("moderation"));
        }
        boolean tooLarge() {
            if (http == 413) return true;
            if (http != 400) return false;
            String c = code == null ? "" : code.toLowerCase(java.util.Locale.ROOT);
            String m = message == null ? "" : message.toLowerCase(java.util.Locale.ROOT);
            return c.contains("context_length") || c.contains("token") || c.contains("too_large")
                    || m.contains("context length") || m.contains("maximum context")
                    || m.contains("too many tokens") || m.contains("token limit")
                    || m.contains("payload too large") || m.contains("request too large")
                    || m.contains("exceeds the context") || m.contains("prompt is too long");
        }
        boolean modelNotFound() {
            if (http == 404 || http == 410) return true;
            String c = code == null ? "" : code.toLowerCase(java.util.Locale.ROOT);
            String m = message == null ? "" : message.toLowerCase(java.util.Locale.ROOT);
            if (c.contains("model_not_found") || c.contains("model_decommissioned") || c.contains("not_found")) return true;
            return http == 400 && m.contains("model") && (m.contains("not found") || m.contains("does not exist")
                    || m.contains("decommissioned") || m.contains("deprecated") || m.contains("no longer")
                    || m.contains("invalid model") || m.contains("unknown model"));
        }
        boolean busy() { return http == 429 || http >= 500; }
    }

    private Gemini() {}

    static final int CONNECT_TIMEOUT_MS = 8000;
    static final int DEFAULT_READ_TIMEOUT_MS = 120000;

    /** before holds pairs {original, Chinese}. The answer may lack lines: the caller checks. */
    static Map<Integer, String> translate(String key, String model, String to, String show, List<String[]> before, int from, List<String> lines,
            List<String> after) throws IOException, JSONException {
        return translate(key, model, to, show, before, from, lines, after, DEFAULT_READ_TIMEOUT_MS);
    }

    static Map<Integer, String> translate(String key, String model, String to, String show, List<String[]> before, int from, List<String> lines,
            List<String> after, int readTimeoutMs) throws IOException, JSONException {
        return translate(key, model, to, show, before, from, lines, after, readTimeoutMs, false);
    }

    static Map<Integer, String> translate(String key, String model, String to, String show, List<String[]> before, int from, List<String> lines,
            List<String> after, int readTimeoutMs, boolean restoreOriginal) throws IOException, JSONException {
        return translate(key, model, to, show, before, from, lines, after, readTimeoutMs,
                restoreOriginal ? AiClient.RestoreMode.CONFIRMED : AiClient.RestoreMode.NONE);
    }

    static Map<Integer, String> translate(String key, String model, String to, String show, List<String[]> before, int from, List<String> lines,
            List<String> after, int readTimeoutMs, AiClient.RestoreMode restoreMode) throws IOException, JSONException {
        JSONObject input = new JSONObject();
        if (show != null && !show.trim().isEmpty()) input.put("show", show.trim());
        JSONArray b = new JSONArray(), l = new JSONArray();
        for (String[] p : before) b.put(new JSONObject().put("original", p[0]).put("t", p[1]));
        for (int i = 0; i < lines.size(); i++) l.put(new JSONObject().put("i", from + i).put("original", lines.get(i)));
        input.put("before", b).put("lines", l).put("after", new JSONArray(after));

        JSONObject line = new JSONObject().put("type", "object").put("properties", new JSONObject()
                .put("i", new JSONObject().put("type", "integer")).put("t", new JSONObject().put("type", "string")))
                .put("required", new JSONArray().put("i").put("t"));
        JSONObject schema = new JSONObject().put("type", "object").put("properties", new JSONObject()
                .put("lines", new JSONObject().put("type", "array").put("items", line))).put("required", new JSONArray().put("lines"));
        JSONObject body = new JSONObject().put("model", model)
                .put("store", false)                                    // Google keeps no copy for later retrieval
                .put("system_instruction", AiClient.promptFor(to, false, restoreMode))
                .put("input", input.toString())
                .put("response_format", new JSONObject().put("type", "text").put("mime_type", "application/json").put("schema", schema))
                .put("generation_config", new JSONObject().put("thinking_level", "low").put("max_output_tokens", 24000));

        return read(post(key, body.toString(), readTimeoutMs), from, lines.size());
    }

    /** The lines in an answer, without what wasn't asked for. None at all if it was cut off. */
    static Map<Integer, String> read(String answer, int from, int count) throws JSONException {
        JSONObject r = new JSONObject(answer);
        StringBuilder text = new StringBuilder();
        JSONArray steps = r.optJSONArray("steps");
        for (int i = 0; steps != null && i < steps.length(); i++) {
            JSONObject s = steps.getJSONObject(i);
            JSONArray content = "model_output".equals(s.optString("type")) ? s.optJSONArray("content") : null;
            for (int k = 0; content != null && k < content.length(); k++)
                if ("text".equals(content.getJSONObject(k).optString("type"))) text.append(content.getJSONObject(k).optString("text"));
        }
        Map<Integer, String> out = new HashMap<>();
        JSONArray got;
        try { got = new JSONObject(text.toString()).getJSONArray("lines"); }
        catch (JSONException cutOff) { return out; }                    // "incomplete": the caller asks for fewer
        for (int i = 0; i < got.length(); i++) {
            JSONObject o = got.optJSONObject(i);
            int n = o == null ? -1 : o.optInt("i", -1);
            String t = o == null ? "" : o.optString("t").trim();
            if (n >= from && n < from + count && !t.isEmpty()) out.put(n, t);
        }
        return out;
    }

    private static String post(String key, String body, int readTimeoutMs) throws IOException {
        String endpoint = BuildConfig.GEMINI + "/v1beta/interactions";
        if (!BuildConfig.DEBUG && !endpoint.startsWith("https://")) throw new IOException("HTTPS required");
        HttpURLConnection c = (HttpURLConnection) new URL(endpoint).openConnection();
        Translator.registerActiveConnection(c);
        try {
            byte[] b = body.getBytes(StandardCharsets.UTF_8);
            c.setInstanceFollowRedirects(false);                        // the key goes to Google and nowhere else
            c.setConnectTimeout(CONNECT_TIMEOUT_MS);
            c.setReadTimeout(readTimeoutMs > 0 ? readTimeoutMs : DEFAULT_READ_TIMEOUT_MS);
            c.setDoOutput(true);
            c.setRequestProperty("Content-Type", "application/json");
            c.setRequestProperty("Connection", "close");
            c.setRequestProperty("Api-Revision", "2026-05-20");
            c.setRequestProperty("x-goog-api-key", key);
            c.setFixedLengthStreamingMode(b.length);
            c.getOutputStream().write(b);
            int http = c.getResponseCode();
            if (http == 200) return readStream(c.getInputStream());
            String said = "";
            try { said = readStream(c.getErrorStream()); } catch (IOException | NullPointerException ignored) { }     // the number will do
            throw failure(http, said, Math.max(0, c.getHeaderFieldInt("Retry-After", 0)), key);
        } finally {
            Translator.unregisterActiveConnection(c);
            c.disconnect();
        }
    }

    /** Two shapes are in use: {"error":{"code":"safety",…}} and Google's older [{"error":{"code":400,"status":…,"details":[…]}}]. */
    static Failure failure(int http, String said, int wait, String key) {
        String code = "", message = "";
        try {
            JSONObject e = (said.trim().startsWith("[") ? new JSONArray(said).getJSONObject(0) : new JSONObject(said)).getJSONObject("error");
            String rawMsg = e.optString("message");
            message = (key != null && !key.isEmpty()) ? rawMsg.replace(key, "…") : rawMsg;
            code = e.opt("code") instanceof String ? e.optString("code") : e.optString("status");
            JSONArray details = e.optJSONArray("details");
            for (int i = 0; details != null && i < details.length(); i++) {
                JSONObject d = details.getJSONObject(i);
                if (d.has("reason")) code = d.getString("reason");
                String delay = d.optString("retryDelay");               // "31s" or "31.5s"
                if (delay.matches("[0-9.]+s")) wait = (int) Math.ceil(Double.parseDouble(delay.substring(0, delay.length() - 1)));
            }
            if (http == 429 && said.contains("PerDay")) code = "quota_exceeded";
        } catch (JSONException | NumberFormatException ignored) {
            // not in either shape: the number will do
        }
        return new Failure(http, code, message, wait);
    }

    static String readStream(InputStream in) throws IOException {
        try (InputStream i = in) {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] b = new byte[16384];
            for (int n; (n = i.read(b)) > 0 && out.size() < 4 << 20; ) out.write(b, 0, n);
            return out.toString(StandardCharsets.UTF_8.name());
        }
    }
}
