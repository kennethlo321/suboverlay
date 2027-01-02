package com.suboverlay;

import android.content.Context;
import org.json.JSONArray;
import org.json.JSONObject;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Loads localized help content from assets/help/<lang>.json on demand, falling back to English,
 * and dynamically substitutes UI labels ({string_key}) from strings.xml at display time.
 */
final class HelpContent {

    static final String PAGE_PLATFORMS = "platforms";
    static final String PAGE_SOURCE = "source";
    static final String PAGE_AI = "ai";

    static final int TWO_COLUMN_MIN_WIDTH_DP = 720;
    static final int TWO_COLUMN_MAX_MODAL_WIDTH_DP = 820;

    static final float WIDE_QUESTION_SP = 15f;
    static final float WIDE_TITLE_SP = 19f;
    static final float WIDE_ANSWER_SP = 17f;
    static final float WIDE_ANSWER_MIN_SP = 15f;
    static final float[] WIDE_ANSWER_CANDIDATE_SP = { 17f, 16.5f, 16f, 15.5f, 15f };

    /**
     * Picks the largest answer font size in WIDE_ANSWER_CANDIDATE_SP (17sp down to 15sp) whose
     * measured height fits within maxHeightPx so only overflow items shrink and never below 15sp.
     */
    static float selectAnswerTextSizeSp(int[] heightsAtCandidateSizes, int maxHeightPx) {
        if (heightsAtCandidateSizes == null || heightsAtCandidateSizes.length == 0 || maxHeightPx <= 0) {
            return WIDE_ANSWER_SP;
        }
        int limit = Math.min(heightsAtCandidateSizes.length, WIDE_ANSWER_CANDIDATE_SP.length);
        for (int i = 0; i < limit; i++) {
            if (heightsAtCandidateSizes[i] <= maxHeightPx) {
                return WIDE_ANSWER_CANDIDATE_SP[i];
            }
        }
        return WIDE_ANSWER_MIN_SP;
    }

    static final String DEFAULT_LANG = "en";
    private static final Pattern PLACEHOLDER_PATTERN = Pattern.compile("\\{([a-z0-9_]+)\\}");

    static final Map<String, Integer> UI_LABEL_RES;
    static {
        Map<String, Integer> m = new HashMap<>();
        m.put("plat_supported_apps", R.string.plat_supported_apps);
        m.put("plat_server_apps_title", R.string.plat_server_apps_title);
        m.put("notice_no_server_playback", R.string.notice_no_server_playback);
        m.put("plat_other_title", R.string.plat_other_title);
        m.put("plat_other_choose", R.string.plat_other_choose);
        m.put("local_sub_embedded_title", R.string.local_sub_embedded_title);
        m.put("local_sub_sidecar_title", R.string.local_sub_sidecar_title);
        m.put("menu_source", R.string.menu_source);
        m.put("menu_main_sub", R.string.menu_main_sub);
        m.put("src_auto", R.string.src_auto);
        m.put("src_online_first", R.string.src_online_first);
        m.put("src_ai_first", R.string.src_ai_first);
        m.put("src_autosync", R.string.src_autosync);
        m.put("src_current_video", R.string.src_current_video);
        m.put("src_online_keys", R.string.src_online_keys);
        m.put("src_cache_limit", R.string.src_cache_limit);
        m.put("ai_input_qr", R.string.ai_input_qr);
        m.put("ai_active_badge", R.string.ai_active_badge);
        m.put("ai_use_provider", R.string.ai_use_provider);
        m.put("ai_model_auto", R.string.ai_model_auto);
        m.put("ai_auto_fallback_title", R.string.ai_auto_fallback_title);
        UI_LABEL_RES = Collections.unmodifiableMap(m);
    }

    static final class Item {
        final String question;
        final String answer;

        Item(String question, String answer) {
            this.question = question;
            this.answer = answer;
        }
    }

    static final class Page {
        final String title;
        final List<Item> items;

        Page(String title, List<Item> items) {
            this.title = title;
            this.items = Collections.unmodifiableList(items);
        }
    }

    interface LabelResolver {
        String resolve(String key);
    }

    private HelpContent() {}

    /** Returns true when available width meets the 720dp threshold for the two-column help dialog. */
    static boolean useTwoColumnHelp(int availableWidthDp) {
        return availableWidthDp >= TWO_COLUMN_MIN_WIDTH_DP;
    }

    /**
     * Computes left/right column widths [leftW, rightW] for the two-column help modal.
     * Uses 45% for the single-line question list and 55% for the answer pane.
     */
    static int[] computeHelpSplitColumns(int innerWidthPx, int gapPx) {
        int avail = Math.max(0, innerWidthPx - Math.max(0, gapPx));
        int leftW = (avail * 45) / 100;
        int rightW = avail - leftW;
        return new int[] { leftW, rightW };
    }

    /**
     * Computes the locked equal height for both panes of the two-column help modal so switching
     * questions never causes the dialog height to jump, while capping at available height on
     * shorter screens (e.g. phone landscape).
     */
    static int computeHelpSplitHeight(int leftNaturalHeightPx, int maxRightContentHeightPx, int maxAvailableHeightPx) {
        int desired = Math.max(Math.max(0, leftNaturalHeightPx), Math.max(0, maxRightContentHeightPx));
        if (maxAvailableHeightPx > 0) {
            return Math.min(desired, maxAvailableHeightPx);
        }
        return desired;
    }

    /** Substitutes {string_key} placeholders using the supplied resolver. */
    static String substitute(String template, LabelResolver resolver) {
        if (template == null || template.isEmpty() || template.indexOf('{') < 0) {
            return template == null ? "" : template;
        }
        Matcher m = PLACEHOLDER_PATTERN.matcher(template);
        StringBuffer sb = new StringBuffer();
        while (m.find()) {
            String key = m.group(1);
            String replacement = resolver != null ? resolver.resolve(key) : null;
            if (replacement == null) replacement = m.group(0);
            m.appendReplacement(sb, Matcher.quoteReplacement(replacement));
        }
        m.appendTail(sb);
        return sb.toString();
    }

    /** Extracts all {string_key} placeholder names referenced in text. */
    static Set<String> extractPlaceholders(String text) {
        Set<String> out = new LinkedHashSet<>();
        if (text == null || text.isEmpty()) return out;
        Matcher m = PLACEHOLDER_PATTERN.matcher(text);
        while (m.find()) {
            out.add(m.group(1));
        }
        return out;
    }

    /** Normalizes a resolved UI label for inline display inside help copy (strips leading "+ "). */
    static String normalizeLabel(String key, String rawLabel) {
        if (rawLabel == null) return "";
        String trimmed = rawLabel.trim();
        if ("plat_other_choose".equals(key) && trimmed.startsWith("+ ")) {
            return trimmed.substring(2).trim();
        }
        return trimmed;
    }

    /** Parses a single page from raw JSON text and applies placeholder substitution. */
    static Page parsePage(String jsonText, String pageId, LabelResolver resolver) throws Exception {
        JSONObject root = new JSONObject(jsonText);
        JSONObject pageObj = root.optJSONObject(pageId);
        if (pageObj == null) return null;
        String title = substitute(pageObj.optString("title", ""), resolver);
        JSONArray arr = pageObj.optJSONArray("items");
        List<Item> items = new ArrayList<>();
        if (arr != null) {
            for (int i = 0; i < arr.length(); i++) {
                JSONObject it = arr.optJSONObject(i);
                if (it == null) continue;
                String q = substitute(it.optString("q", ""), resolver);
                String a = substitute(it.optString("a", ""), resolver);
                items.add(new Item(q, a));
            }
        }
        return new Page(title, items);
    }

    /** Reads only the page title (for accessibility contentDescription) on demand. */
    static String loadTitle(Context ctx, String pageId) {
        Page p = load(ctx, pageId);
        return p != null ? p.title : "";
    }

    /** Resolves the active app language tag for localized JSON assets, defaulting to English. */
    static String resolveAssetLang(Context ctx) {
        if (ctx == null) return DEFAULT_LANG;
        String tag = Lang.get(ctx);
        return (tag == null || tag.isEmpty()) ? DEFAULT_LANG : tag;
    }

    /** Reads a UTF-8 asset file into a String, or returns null on any I/O failure. */
    static String readAssetUtf8(Context ctx, String assetPath) {
        if (ctx == null || assetPath == null) return null;
        try (InputStream is = ctx.getAssets().open(assetPath)) {
            ByteArrayOutputStream bos = new ByteArrayOutputStream();
            byte[] buf = new byte[4096];
            int n;
            while ((n = is.read(buf)) != -1) {
                bos.write(buf, 0, n);
            }
            return new String(bos.toByteArray(), StandardCharsets.UTF_8);
        } catch (Exception ignored) {
            return null;
        }
    }

    /** Loads the specified help page for the active app language, falling back to English. */
    static Page load(Context ctx, String pageId) {
        if (ctx == null || pageId == null) return new Page("", Collections.emptyList());
        String langTag = resolveAssetLang(ctx);
        LabelResolver resolver = key -> resolveUiLabel(ctx, key);
        Page page = tryLoadFromAsset(ctx, langTag, pageId, resolver);
        if (page == null && !DEFAULT_LANG.equals(langTag)) {
            page = tryLoadFromAsset(ctx, DEFAULT_LANG, pageId, resolver);
        }
        return page != null ? page : new Page("", Collections.emptyList());
    }

    private static String resolveUiLabel(Context ctx, String key) {
        Integer resId = UI_LABEL_RES.get(key);
        if (resId == null) return null;
        return normalizeLabel(key, ctx.getString(resId));
    }

    private static Page tryLoadFromAsset(Context ctx, String langTag, String pageId, LabelResolver resolver) {
        String json = readAssetUtf8(ctx, "help/" + langTag + ".json");
        if (json == null) return null;
        try {
            return parsePage(json, pageId, resolver);
        } catch (Exception ignored) {
            return null;
        }
    }
}
