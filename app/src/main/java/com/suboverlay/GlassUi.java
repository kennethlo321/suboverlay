package com.suboverlay;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorFilter;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.LayerDrawable;
import android.graphics.drawable.StateListDrawable;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

/**
 * Glass Pro / iOS-style dark UI primitives for Android TV (zero dependencies).
 */
final class GlassUi {
    static final int BG = 0xFF0B0D12;
    static final int CARD = 0xFF1C1C1E;
    static final int CARD_BORDER = 0xFF2C2C2E;
    static final int WHITE_GLASS_TOP = 0x5CFFFFFF;
    static final int WHITE_GLASS_BOTTOM = 0x42FFFFFF;
    static final int WHITE_GLASS_BORDER = 0x80FFFFFF;
    static final int HELP_FOCUS_FILL = 0xFFF2F2F7;
    static final int HELP_FOCUS_TEXT = 0xFF111111;
    static final int ACTIVE_BAR_COLOR = 0xFFFFFFFF;
    static final int ACTIVE_BAR_WIDTH_DP = 3;
    static final int ACTIVE_BAR_INSET_V_DP = 12;
    static final int GREEN = 0xFF34C759;
    static final int WELCOME_BODY_TEXT = 0xFFE8EDF5;
    static final int WELCOME_SCROLL_HINT = 0xFF9AD8FF;
    static final int RED = 0xFFFF3B30;
    static final int RED_FOCUS = 0xFFFF6961;
    static final int RED_TEXT = 0xFFFF6B6B;
    static final int MUTED = 0xFF9BA5B4;
    static final int MUTED_FOCUSED = 0xFFD5DAE2;
    static final int DIVIDER = 0xFF2C2C2E;

    private GlassUi() {}

    static int dp(Context c, int v) {
        return Math.round(v * c.getResources().getDisplayMetrics().density);
    }

    static GradientDrawable rounded(Context c, int fill, int stroke, int radiusDp, int strokeDp) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(fill);
        g.setCornerRadius(dp(c, radiusDp));
        if (strokeDp > 0) g.setStroke(dp(c, strokeDp), stroke);
        return g;
    }

    /**
     * Single centralized "White Glass" focused/pressed surface:
     * translucent top-to-bottom white gradient (30% -> 20% white) overlaid on CARD (0xFF1C1C1E)
     * with a 1dp 34% white border (0x57FFFFFF), preserving exact corner radius and size.
     */
    static Drawable whiteGlassFocus(Context c, int radiusDp) {
        float r = dp(c, radiusDp);
        GradientDrawable base = new GradientDrawable();
        base.setColor(CARD);
        base.setCornerRadius(r);

        GradientDrawable glass = new GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                new int[] {WHITE_GLASS_TOP, WHITE_GLASS_BOTTOM});
        glass.setCornerRadius(r);
        glass.setStroke(dp(c, 1), WHITE_GLASS_BORDER);

        return new LayerDrawable(new Drawable[] {base, glass});
    }

    /** Solid white circular focused/pressed surface for the "?" help button. */
    static Drawable helpFocusOval(Context c) {
        GradientDrawable solid = new GradientDrawable();
        solid.setShape(GradientDrawable.OVAL);
        solid.setColor(HELP_FOCUS_FILL);
        return solid;
    }

    /** Text color state list for the "?" help button: dark on solid white when focused/pressed, white otherwise. */
    static ColorStateList helpButtonTextColors() {
        return new ColorStateList(
                new int[][] {
                        new int[] {android.R.attr.state_focused},
                        new int[] {android.R.attr.state_pressed},
                        new int[] {}
                },
                new int[] {HELP_FOCUS_TEXT, HELP_FOCUS_TEXT, Color.WHITE}
        );
    }

    /**
     * Idle card surface with a 3dp-wide rounded white vertical bar inside the left edge
     * (12dp top/bottom inset) without adding padding or shifting text. Shown ONLY when focus
     * is in the paired right pane (or on the Close button in the help dialog).
     */
    static Drawable activeBarSurface(Context c, int normalFill, int normalBorder, int radiusDp) {
        final Drawable base = normalFill == 0 && normalBorder == 0
                ? new android.graphics.drawable.ColorDrawable(0)
                : rounded(c, normalFill, normalBorder, radiusDp, 1);
        final float barW = dp(c, ACTIVE_BAR_WIDTH_DP);
        final float insetV = dp(c, ACTIVE_BAR_INSET_V_DP);
        final float insetLeft = dp(c, 3);
        final float minBarH = dp(c, 12);
        final float barRadius = barW / 2f;
        final Paint barPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        barPaint.setColor(ACTIVE_BAR_COLOR);
        final RectF barRect = new RectF();
        return new Drawable() {
            @Override public void draw(Canvas canvas) {
                android.graphics.Rect b = getBounds();
                base.setBounds(b);
                base.draw(canvas);
                int h = b.height();
                if (h <= 0) return;
                float vPad = insetV;
                if (h - 2f * vPad < minBarH) {
                    vPad = Math.max(0f, (h - Math.min(minBarH, h * 0.6f)) / 2f);
                }
                barRect.set(b.left + insetLeft, b.top + vPad, b.left + insetLeft + barW, b.bottom - vPad);
                canvas.drawRoundRect(barRect, barRadius, barRadius, barPaint);
            }
            @Override public void setAlpha(int alpha) { base.setAlpha(alpha); barPaint.setAlpha(alpha); }
            @Override public void setColorFilter(android.graphics.ColorFilter cf) { base.setColorFilter(cf); barPaint.setColorFilter(cf); }
            @Override public int getOpacity() { return android.graphics.PixelFormat.TRANSLUCENT; }
        };
    }

    /** Stateful card using the centralized White Glass focus/press style over a custom idle surface. */
    static StateListDrawable whiteGlassCard(Context c, int normalFill, int normalBorder, int radiusDp) {
        StateListDrawable s = new StateListDrawable();
        s.addState(new int[] {android.R.attr.state_focused}, whiteGlassFocus(c, radiusDp));
        s.addState(new int[] {android.R.attr.state_pressed}, whiteGlassFocus(c, radiusDp));
        s.addState(new int[] {}, rounded(c, normalFill, normalBorder, radiusDp, 1));
        return s;
    }

    /** Stateful left-column card with the 3dp white inner-left indicator bar when unfocused (right pane focused). */
    static StateListDrawable activeIndicatorCard(Context c) {
        return activeIndicatorCard(c, CARD, CARD_BORDER, 14);
    }

    static StateListDrawable activeIndicatorCard(Context c, int normalFill, int normalBorder, int radiusDp) {
        StateListDrawable s = new StateListDrawable();
        s.addState(new int[] {android.R.attr.state_focused}, whiteGlassFocus(c, radiusDp));
        s.addState(new int[] {android.R.attr.state_pressed}, whiteGlassFocus(c, radiusDp));
        s.addState(new int[] {}, activeBarSurface(c, normalFill, normalBorder, radiusDp));
        return s;
    }

    /** Normal idle card (no pale white fill or bright border when unfocused). */
    static StateListDrawable selectedCard(Context c) {
        return defaultCard(c);
    }

    static StateListDrawable selectedCard(Context c, int radiusDp) {
        return whiteGlassCard(c, CARD, CARD_BORDER, radiusDp);
    }

    /** Secondary text color state list: brighter 0xFFD5DAE2 when parent card is focused/pressed, MUTED otherwise. */
    static ColorStateList secondaryTextColors() {
        return new ColorStateList(
                new int[][] {
                        new int[] {android.R.attr.state_focused},
                        new int[] {android.R.attr.state_pressed},
                        new int[] {}
                },
                new int[] {MUTED_FOCUSED, MUTED_FOCUSED, MUTED}
        );
    }

    /** Applies focus-responsive secondary text color without disturbing layout or focus listeners. */
    static void applySecondaryText(TextView tv) {
        if (tv == null) return;
        tv.setDuplicateParentStateEnabled(true);
        tv.setTextColor(secondaryTextColors());
    }

    static StateListDrawable cardState(Context c, int normalFill, int normalBorder, int focusFill, int focusBorder) {
        StateListDrawable s = new StateListDrawable();
        s.addState(new int[] {android.R.attr.state_focused}, rounded(c, focusFill, focusBorder, 14, 2));
        s.addState(new int[] {android.R.attr.state_pressed}, rounded(c, focusFill, focusBorder, 14, 2));
        s.addState(new int[] {}, rounded(c, normalFill, normalBorder, 14, 1));
        return s;
    }

    static StateListDrawable defaultCard(Context c) {
        return whiteGlassCard(c, CARD, CARD_BORDER, 14);
    }

    static StateListDrawable greenCard(Context c) {
        return defaultCard(c);
    }

    static StateListDrawable dangerButton(Context c) {
        return cardState(c, RED, RED, RED_FOCUS, Color.WHITE);
    }

    static StateListDrawable primaryButton(Context c) {
        return cardState(c, 0xFF2563EB, 0xFF3B82F6, 0xFF3B82F6, Color.WHITE);
    }

    /** Glass Pro style rounded pill action button (e.g. "Open on GitHub ↗"). */
    static StateListDrawable glassPillButton(Context c) {
        return whiteGlassCard(c, 0xFF2C2C30, 0xFF48484D, 16);
    }

    /** Circular translucent help ("?") button matching Glass Pro style, solid white when focused. */
    static StateListDrawable helpCircleButton(Context c) {
        GradientDrawable normal = new GradientDrawable();
        normal.setShape(GradientDrawable.OVAL);
        normal.setColor(0x17FFFFFF);
        normal.setStroke(dp(c, 1), 0x3DFFFFFF);

        StateListDrawable s = new StateListDrawable();
        s.addState(new int[] {android.R.attr.state_focused}, helpFocusOval(c));
        s.addState(new int[] {android.R.attr.state_pressed}, helpFocusOval(c));
        s.addState(new int[] {}, normal);
        return s;
    }

    /** Crisp iOS-style pill toggle switch drawn natively on Canvas. */
    static final class IosSwitch extends View {
        private boolean checked;
        private boolean enabledVisual = true;
        private final Paint track = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint thumb = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF rect = new RectF();

        IosSwitch(Context c) {
            super(c);
            setFocusable(false);
        }

        void setState(boolean checked, boolean enabledVisual) {
            this.checked = checked;
            this.enabledVisual = enabledVisual;
            invalidate();
        }

        @Override protected void onMeasure(int w, int h) {
            setMeasuredDimension(dp(getContext(), 54), dp(getContext(), 32));
        }

        @Override protected void onDraw(Canvas canvas) {
            float w = getWidth(), h = getHeight(), r = h / 2f;
            rect.set(0, 0, w, h);
            if (!enabledVisual) track.setColor(0xFF2C2C2E);
            else track.setColor(checked ? GREEN : 0xFF3A3A3C);
            canvas.drawRoundRect(rect, r, r, track);

            float pad = dp(getContext(), 3);
            float tr = r - pad;
            float cx = (checked && enabledVisual) ? (w - pad - tr) : (pad + tr);
            thumb.setColor(enabledVisual ? Color.WHITE : 0xFF7A7A80);
            canvas.drawCircle(cx, r, tr, thumb);
        }
    }

    static final int DARK_BADGE_BG = 0xFF111116;
    static final int DARK_BADGE_BORDER = 0x21FFFFFF; // #FFFFFF 13%
    static final float BADGE_CORNER_RATIO = 0.24f;
    private static final int BADGE_CACHE_MAX_ENTRIES = 64;

    static final class BadgeSpec {
        final int resId;
        final String resName;
        final int bgColor;
        final float scale;
        final boolean darkBorder;

        BadgeSpec(int resId, String resName, int bgColor, float scale, boolean darkBorder) {
            this.resId = resId;
            this.resName = resName;
            this.bgColor = bgColor;
            this.scale = scale;
            this.darkBorder = darkBorder;
        }
    }

    static final java.util.Map<String, BadgeSpec> BADGE_SPECS = buildBadgeSpecs();

    private static java.util.Map<String, BadgeSpec> buildBadgeSpecs() {
        java.util.LinkedHashMap<String, BadgeSpec> m = new java.util.LinkedHashMap<>();
        // AI API providers (20)
        addBadgeSpec(m, "cerebras", R.drawable.badge_cerebras, "badge_cerebras", DARK_BADGE_BG, 0.72f);
        addBadgeSpec(m, "openai", R.drawable.badge_openai, "badge_openai", DARK_BADGE_BG, 0.66f);
        addBadgeSpec(m, "claude", R.drawable.badge_claude, "badge_claude", DARK_BADGE_BG, 0.66f);
        addBadgeSpec(m, "cohere", R.drawable.badge_cohere, "badge_cohere", DARK_BADGE_BG, 0.66f);
        addBadgeSpec(m, "deepl", R.drawable.badge_deepl, "badge_deepl", 0xFF0F2B46, 0.74f);
        addBadgeSpec(m, "deepseek", R.drawable.badge_deepseek, "badge_deepseek", DARK_BADGE_BG, 0.72f);
        addBadgeSpec(m, "doubao", R.drawable.badge_doubao, "badge_doubao", DARK_BADGE_BG, 0.68f);
        addBadgeSpec(m, "gemini", R.drawable.badge_gemini, "badge_gemini", DARK_BADGE_BG, 0.72f);
        addBadgeSpec(m, "grok", R.drawable.badge_grok, "badge_grok", DARK_BADGE_BG, 0.66f);
        addBadgeSpec(m, "groq", R.drawable.badge_groq, "badge_groq", 0xFFF55036, 0.62f);
        addBadgeSpec(m, "kimi", R.drawable.badge_kimi, "badge_kimi", DARK_BADGE_BG, 0.62f);
        addBadgeSpec(m, "minimax", R.drawable.badge_minimax, "badge_minimax", DARK_BADGE_BG, 0.68f);
        addBadgeSpec(m, "mistral", R.drawable.badge_mistral, "badge_mistral", DARK_BADGE_BG, 0.64f);
        addBadgeSpec(m, "nvidia", R.drawable.badge_nvidia, "badge_nvidia", DARK_BADGE_BG, 0.72f);
        addBadgeSpec(m, "custom", R.drawable.badge_ollama, "badge_ollama", DARK_BADGE_BG, 0.68f);
        addBadgeSpec(m, "openrouter", R.drawable.badge_openrouter, "badge_openrouter", DARK_BADGE_BG, 0.70f);
        addBadgeSpec(m, "perplexity", R.drawable.badge_perplexity, "badge_perplexity", DARK_BADGE_BG, 0.66f);
        addBadgeSpec(m, "qwen", R.drawable.badge_qwen, "badge_qwen", DARK_BADGE_BG, 0.68f);
        addBadgeSpec(m, "siliconflow", R.drawable.badge_siliconflow, "badge_siliconflow", DARK_BADGE_BG, 0.70f);
        addBadgeSpec(m, "zhipu", R.drawable.badge_zhipu, "badge_zhipu", DARK_BADGE_BG, 0.72f);
        // Playback platforms (6)
        addBadgeSpec(m, "emby", R.drawable.badge_emby, "badge_emby", DARK_BADGE_BG, 0.72f);
        addBadgeSpec(m, "jellyfin", R.drawable.badge_jellyfin, "badge_jellyfin", DARK_BADGE_BG, 0.70f);
        addBadgeSpec(m, "kodi", R.drawable.badge_kodi, "badge_kodi", DARK_BADGE_BG, 0.70f);
        addBadgeSpec(m, "plex", R.drawable.badge_plex, "badge_plex", 0xFF282A2D, 1.00f);
        addBadgeSpec(m, "stremio", R.drawable.badge_stremio, "badge_stremio", DARK_BADGE_BG, 0.72f);
        m.put("silo", new BadgeSpec(R.drawable.badge_silo, "badge_silo", Color.TRANSPARENT, 1.00f, false));
        return java.util.Collections.unmodifiableMap(m);
    }

    private static void addBadgeSpec(java.util.Map<String, BadgeSpec> m, String kind,
                                     int resId, String resName, int bgColor, float scale) {
        m.put(kind, new BadgeSpec(resId, resName, bgColor, scale, bgColor == DARK_BADGE_BG));
    }

    private static final java.util.LinkedHashMap<String, android.graphics.Bitmap> BADGE_BITMAP_CACHE =
            new java.util.LinkedHashMap<String, android.graphics.Bitmap>(BADGE_CACHE_MAX_ENTRIES, 0.75f, true) {
                @Override protected boolean removeEldestEntry(
                        java.util.Map.Entry<String, android.graphics.Bitmap> eldest) {
                    return size() > BADGE_CACHE_MAX_ENTRIES;
                }
            };

    private static android.graphics.Bitmap getCachedBadgeBitmap(String key) {
        synchronized (BADGE_BITMAP_CACHE) {
            android.graphics.Bitmap bmp = BADGE_BITMAP_CACHE.get(key);
            return (bmp != null && !bmp.isRecycled()) ? bmp : null;
        }
    }

    private static void putCachedBadgeBitmap(String key, android.graphics.Bitmap bmp) {
        synchronized (BADGE_BITMAP_CACHE) {
            BADGE_BITMAP_CACHE.put(key, bmp);
        }
    }

    /** Official brand badges rendered from vector/webp drawables with shared pixel-exact Bitmap cache. */
    static final class BadgeDrawable extends Drawable {
        private final Context appContext;
        private final String kind;
        private final int color;
        private final String letter;
        private final java.util.Locale textLocale;
        private final Paint bg = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint fg = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint extra = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint bmpPaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);

        BadgeDrawable(String kind, int color, String letter) {
            this(null, kind, color, letter, null);
        }

        BadgeDrawable(Context context, String kind, int color, String letter, java.util.Locale textLocale) {
            this.appContext = context != null ? context.getApplicationContext() : null;
            this.kind = kind;
            this.color = color;
            this.letter = letter != null ? letter : "";
            this.textLocale = textLocale;
            bg.setColor(color);
            fg.setColor(Color.WHITE);
            fg.setTextAlign(Paint.Align.CENTER);
            fg.setTypeface(Typeface.DEFAULT_BOLD);
            if (textLocale != null) Lang.applyTextLocale(fg, textLocale);
        }

        @Override public void draw(Canvas canvas) {
            Rect b = getBounds();
            int bw = b.width(), bh = b.height();
            if (bw <= 0 || bh <= 0) return;
            String cacheKey = buildCacheKey(bw, bh);
            android.graphics.Bitmap bmp = getCachedBadgeBitmap(cacheKey);
            if (bmp == null) {
                bmp = android.graphics.Bitmap.createBitmap(bw, bh, android.graphics.Bitmap.Config.ARGB_8888);
                drawBadge(new Canvas(bmp), new Rect(0, 0, bw, bh));
                putCachedBadgeBitmap(cacheKey, bmp);
            }
            canvas.drawBitmap(bmp, b.left, b.top, bmpPaint);
        }

        private String buildCacheKey(int bw, int bh) {
            BadgeSpec spec = kind != null ? BADGE_SPECS.get(kind) : null;
            if (spec != null && appContext != null) {
                return kind + "@" + bw + "x" + bh;
            }
            if ("other".equals(kind)) {
                return "other@" + bw + "x" + bh;
            }
            return (kind != null ? kind : "") + "#" + Integer.toHexString(color)
                    + ":" + letter + ":" + (textLocale != null ? textLocale.toLanguageTag() : "")
                    + "@" + bw + "x" + bh;
        }

        private void drawBadge(Canvas canvas, Rect b) {
            float l = b.left, t = b.top, w = b.width(), h = b.height();
            float radius = w * BADGE_CORNER_RATIO;
            float cx = b.centerX(), cy = b.centerY();
            RectF box = new RectF(b);

            bg.setShader(null);
            fg.setShader(null);
            fg.setStyle(Paint.Style.FILL);
            fg.setColor(Color.WHITE);

            BadgeSpec spec = kind != null ? BADGE_SPECS.get(kind) : null;
            if (spec != null && appContext != null) {
                Drawable raw = appContext.getDrawable(spec.resId);
                if (raw != null) {
                    Drawable logo = raw.mutate();
                    logo.setFilterBitmap(true);
                    Path clip = new Path();
                    clip.addRoundRect(box, radius, radius, Path.Direction.CW);
                    int saveCount = canvas.save();
                    canvas.clipPath(clip);
                    if (spec.bgColor != Color.TRANSPARENT) {
                        bg.setColor(spec.bgColor);
                        canvas.drawRoundRect(box, radius, radius, bg);
                    }
                    int iw = logo.getIntrinsicWidth();
                    int ih = logo.getIntrinsicHeight();
                    if (iw <= 0 || ih <= 0) {
                        iw = 1;
                        ih = 1;
                    }
                    float maxSide = Math.min(w, h) * spec.scale;
                    float dw, dh;
                    if (iw >= ih) {
                        dw = maxSide;
                        dh = maxSide * ((float) ih / (float) iw);
                    } else {
                        dh = maxSide;
                        dw = maxSide * ((float) iw / (float) ih);
                    }
                    int left = Math.round(cx - dw * 0.5f);
                    int top = Math.round(cy - dh * 0.5f);
                    int right = Math.round(cx + dw * 0.5f);
                    int bottom = Math.round(cy + dh * 0.5f);
                    logo.setBounds(left, top, right, bottom);
                    logo.draw(canvas);
                    canvas.restoreToCount(saveCount);
                    if (spec.darkBorder) {
                        float strokeW = Math.max(1f, w * 0.025f);
                        float inset = strokeW * 0.5f;
                        RectF borderBox = new RectF(l + inset, t + inset, l + w - inset, t + h - inset);
                        float borderRadius = Math.max(0f, radius - inset);
                        extra.setStyle(Paint.Style.STROKE);
                        extra.setShader(null);
                        extra.setColor(DARK_BADGE_BORDER);
                        extra.setStrokeWidth(strokeW);
                        canvas.drawRoundRect(borderBox, borderRadius, borderRadius, extra);
                    }
                    return;
                }
            }

            if ("other".equals(kind)) {
                // Cyan-to-teal gradient squircle + crisp white circle & play triangle (Other Players)
                bg.setShader(new LinearGradient(l, t, l + w, t + h,
                        new int[] {0xFF00C2E0, 0xFF0088A8}, null, Shader.TileMode.CLAMP));
                canvas.drawRoundRect(box, radius, radius, bg);
                extra.setStyle(Paint.Style.STROKE);
                extra.setShader(null);
                extra.setColor(0xB8FFFFFF);
                extra.setStrokeWidth(Math.max(1.5f, w * 0.065f));
                canvas.drawCircle(cx, cy, w * 0.29f, extra);
                Path play = new Path();
                play.moveTo(cx - w * 0.08f, cy - h * 0.14f);
                play.lineTo(cx + w * 0.15f, cy);
                play.lineTo(cx - w * 0.08f, cy + h * 0.14f);
                play.close();
                canvas.drawPath(play, fg);
                return;
            }

            // Monogram fallback only when no drawable resource exists
            bg.setColor(color);
            canvas.drawRoundRect(box, radius, radius, bg);
            fg.setTextSize(letter.length() > 1 ? h * 0.42f : h * 0.50f);
            Paint.FontMetrics fm = fg.getFontMetrics();
            canvas.drawText(letter, cx, cy - (fm.ascent + fm.descent) / 2f, fg);
        }

        @Override public void setAlpha(int alpha) { bmpPaint.setAlpha(alpha); }
        @Override public void setColorFilter(ColorFilter cf) { bmpPaint.setColorFilter(cf); }
        @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
    }

    /** Crisp custom-drawn accordion chevron (⌄ collapsed / ⌃ expanded), ~12dp wide, 2dp stroke, MUTED color. */
    static final class ChevronView extends View {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path path = new Path();
        private final float chevW;
        private final float chevH;
        private boolean expanded;

        ChevronView(Context c) {
            super(c);
            paint.setStyle(Paint.Style.STROKE);
            paint.setColor(MUTED);
            paint.setStrokeWidth(dp(c, 2));
            paint.setStrokeCap(Paint.Cap.ROUND);
            paint.setStrokeJoin(Paint.Join.ROUND);
            chevW = dp(c, 12);
            chevH = dp(c, 6);
        }

        void setExpanded(boolean expanded) {
            if (this.expanded == expanded) return;
            this.expanded = expanded;
            invalidate();
        }

        @Override protected void onDraw(Canvas canvas) {
            float cx = getWidth() / 2f;
            float cy = getHeight() / 2f;
            float hw = chevW / 2f;
            float hh = chevH / 2f;
            path.reset();
            if (expanded) {
                path.moveTo(cx - hw, cy + hh);
                path.lineTo(cx, cy - hh);
                path.lineTo(cx + hw, cy + hh);
            } else {
                path.moveTo(cx - hw, cy - hh);
                path.lineTo(cx, cy + hh);
                path.lineTo(cx + hw, cy - hh);
            }
            canvas.drawPath(path, paint);
        }
    }

    /** True on narrow portrait phone screens (< 600dp) where 2-column or long rows need stacking. */
    static boolean isNarrowScreen(int screenWidthDp) {
        return screenWidthDp > 0 && screenWidthDp < 600;
    }

    /**
     * Pure layout decision for settingRow / cycleRow on narrow screens:
     * returns true when title and value should stack vertically (title on top, value below)
     * so the title always keeps sufficient readable width and is never squeezed to zero.
     */
    static boolean shouldStackRow(int availableWidth, int titleWidth, int valueWidth,
                                  int minTitleWidth, int gap) {
        if (availableWidth <= 0 || valueWidth <= 0) return false;
        int g = Math.max(0, gap);
        int remainingForTitle = availableWidth - valueWidth - g;
        if (remainingForTitle < Math.max(0, minTitleWidth)) return true;
        return titleWidth + g + valueWidth > availableWidth;
    }

    /**
     * Pure horizontal-mode width cap for a settingRow's right-hand value on TV and tablets:
     * keeps short values untouched (returns Integer.MAX_VALUE) while capping long values at
     * ~60% of availableWidth and prioritizing the title's needed width so the title is never
     * squeezed into vertical single-character wrapping.
     */
    static int horizontalRightMaxWidth(int availableWidth, int titleWidth, int valueWidth,
                                       int minTitleWidth, int gap) {
        if (availableWidth <= 0 || valueWidth <= 0) return Integer.MAX_VALUE;
        int g = Math.max(0, gap);
        int usable = Math.max(0, availableWidth - g);
        int sixtyPct = (availableWidth * 60) / 100;
        int minTitle = Math.min(Math.max(0, minTitleWidth), usable);
        int minRightFloor = Math.min(valueWidth, (availableWidth * 25) / 100);
        int maxTitleBudget = Math.max(minTitle, usable - minRightFloor);
        int neededTitle = Math.min(Math.max(minTitle, Math.max(0, titleWidth)), maxTitleBudget);
        int remainingAfterTitle = Math.max(0, usable - neededTitle);
        int cap = Math.min(sixtyPct, remainingAfterTitle);
        return valueWidth > cap ? cap : Integer.MAX_VALUE;
    }

    /**
     * Adaptive LinearLayout for settingRow / cycleRow: keeps the exact 1-line horizontal layout
     * on TV and landscape screens (capping overly long right-side values to 1 line with ellipsis
     * so the left title is never crushed), and automatically stacks into 2 lines (title above,
     * value below) on narrow portrait screens whenever the title would otherwise be squeezed.
     */
    private static final class SettingRowLayout extends LinearLayout {
        private final boolean allowStack;
        private final int minTitleW;
        private final int gapPx;
        private final int stackGapPx;
        private boolean stacked;
        private int lastRightMaxW = Integer.MAX_VALUE;
        private boolean lastRightClamped;

        SettingRowLayout(Context c) {
            super(c);
            int sw = c.getResources().getConfiguration().screenWidthDp;
            this.allowStack = isNarrowScreen(sw);
            this.minTitleW = dp(c, 72);
            this.gapPx = dp(c, 12);
            this.stackGapPx = dp(c, 6);
            setOrientation(HORIZONTAL);
            setGravity(Gravity.CENTER_VERTICAL);
        }

        private static int naturalSingleLineWidth(TextView tv) {
            CharSequence text = tv.getText();
            if (text == null || text.length() == 0) return 0;
            float textW = android.text.Layout.getDesiredWidth(text, tv.getPaint());
            return (int) Math.ceil(textW) + tv.getCompoundPaddingLeft() + tv.getCompoundPaddingRight();
        }

        private void applyRightCap(TextView right, int cap) {
            boolean clamp = cap != Integer.MAX_VALUE;
            if (cap == lastRightMaxW && clamp == lastRightClamped) return;
            lastRightMaxW = cap;
            lastRightClamped = clamp;
            right.setMaxWidth(cap);
            if (clamp) {
                right.setMaxLines(1);
                right.setEllipsize(android.text.TextUtils.TruncateAt.END);
            } else {
                right.setMaxLines(Integer.MAX_VALUE);
                right.setEllipsize(null);
            }
        }

        private void applyMode(boolean stack) {
            stacked = stack;
            super.setOrientation(stack ? VERTICAL : HORIZONTAL);
            super.setGravity(stack ? Gravity.START : Gravity.CENTER_VERTICAL);
            if (getChildCount() < 2) return;
            View left = getChildAt(0);
            View right = getChildAt(1);
            LayoutParams llp = (LayoutParams) left.getLayoutParams();
            LayoutParams rlp = (LayoutParams) right.getLayoutParams();
            if (stack) {
                llp.width = LayoutParams.MATCH_PARENT;
                llp.weight = 0f;
                llp.rightMargin = 0;
                rlp.width = LayoutParams.MATCH_PARENT;
                rlp.topMargin = stackGapPx;
            } else {
                llp.width = 0;
                llp.weight = 1f;
                llp.rightMargin = gapPx;
                rlp.width = LayoutParams.WRAP_CONTENT;
                rlp.topMargin = 0;
            }
            left.setLayoutParams(llp);
            right.setLayoutParams(rlp);
        }

        @Override protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
            if (getChildCount() >= 2
                    && MeasureSpec.getMode(widthMeasureSpec) != MeasureSpec.UNSPECIFIED) {
                View left = getChildAt(0);
                View right = getChildAt(1);
                if (right.getVisibility() != GONE) {
                    int availW = Math.max(0, MeasureSpec.getSize(widthMeasureSpec)
                            - getPaddingLeft() - getPaddingRight());
                    int leftW;
                    int rightW;
                    if (left instanceof TextView) {
                        leftW = naturalSingleLineWidth((TextView) left);
                    } else {
                        int unspec = MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED);
                        left.measure(unspec, unspec);
                        leftW = left.getMeasuredWidth();
                    }
                    if (right instanceof TextView) {
                        rightW = naturalSingleLineWidth((TextView) right);
                    } else {
                        int unspec = MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED);
                        right.measure(unspec, unspec);
                        rightW = right.getMeasuredWidth();
                    }
                    if (allowStack) {
                        boolean wantStack = shouldStackRow(availW, leftW, rightW, minTitleW, gapPx);
                        if (wantStack != stacked) {
                            applyMode(wantStack);
                        }
                        if (right instanceof TextView) {
                            applyRightCap((TextView) right, Integer.MAX_VALUE);
                        }
                    } else if (right instanceof TextView) {
                        int cap = horizontalRightMaxWidth(availW, leftW, rightW, minTitleW, gapPx);
                        applyRightCap((TextView) right, cap);
                    }
                }
            }
            super.onMeasure(widthMeasureSpec, heightMeasureSpec);
        }
    }

    /** Creates a sleek 1-line setting row with title on left and current value + chevron on right. */
    static LinearLayout settingRow(Context c, String title, String value, View.OnClickListener click) {
        SettingRowLayout row = new SettingRowLayout(c);
        row.setFocusable(true);
        row.setClickable(true);
        row.setBackground(defaultCard(c));
        row.setPadding(dp(c, 18), dp(c, 13), dp(c, 18), dp(c, 13));
        row.setOnClickListener(click);

        TextView left = new TextView(c);
        left.setText(title);
        left.setTextSize(17);
        left.setTextColor(Color.WHITE);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        if (value != null && !value.isEmpty()) lp.rightMargin = dp(c, 12);
        row.addView(left, lp);

        if (value != null && !value.isEmpty()) {
            TextView right = new TextView(c);
            right.setText(value + "  ›");
            right.setTextSize(15);
            applySecondaryText(right);
            row.addView(right, new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT));
        }
        return row;
    }

    /** Creates a 1-line left/right adjustable row showing "◀  value  ▶" so D-pad Left/Right is immediately obvious. */
    static LinearLayout cycleRow(Context c, String title, String value, View.OnClickListener click) {
        LinearLayout row = settingRow(c, title, " ", click);
        setCycleValue(row, value);
        return row;
    }

    /** Updates a settingRow's right-hand value label in place without rebuilding the page or losing focus. */
    static void setRowValue(LinearLayout row, String value) {
        if (row == null || row.getChildCount() < 2) return;
        View child = row.getChildAt(1);
        if (child instanceof TextView) {
            ((TextView) child).setText(value == null || value.isEmpty() ? "" : value + "  ›");
            row.requestLayout();
        }
    }

    /** Updates a cycleRow's right-hand value with crisp "◀  value  ▶" affordance. */
    static void setCycleValue(LinearLayout row, String value) {
        if (row == null || row.getChildCount() < 2) return;
        View child = row.getChildAt(1);
        if (child instanceof TextView) {
            TextView tv = (TextView) child;
            tv.setText(value == null || value.isEmpty() ? "" : "◀   " + value + "   ▶");
            applySecondaryText(tv);
            row.requestLayout();
        }
    }

    /** Pure hit-zone helper for cycleRow touch: -1 = left arrow, +1 = right arrow, 0 = center value. */
    static int cycleTouchZone(float x, int width) {
        if (width <= 0) return 0;
        if (x < width * 0.30f) return -1;
        if (x > width * 0.70f) return 1;
        return 0;
    }

    /**
     * Enables direct touch tapping on the "◀   value   ▶" area of a cycleRow without changing
     * TV D-pad remote behavior (touch listeners only fire for pointer/touch events).
     * When repeatOnHold is true, holding the left or right arrow repeats continuously.
     */
    static void bindCycleTouch(LinearLayout row, Runnable onLeft, Runnable onRight, Runnable onCenter,
                               boolean repeatOnHold) {
        if (row == null || row.getChildCount() < 2) return;
        View valueView = row.getChildAt(1);
        if (!(valueView instanceof TextView)) return;
        final boolean[] repeated = {false};
        final int[] activeZone = {0};
        final Runnable[] repeatTask = new Runnable[1];
        repeatTask[0] = () -> {
            if (!row.isEnabled()) return;
            if (activeZone[0] == -1 && onLeft != null) {
                repeated[0] = true;
                onLeft.run();
                valueView.postDelayed(repeatTask[0], 100);
            } else if (activeZone[0] == 1 && onRight != null) {
                repeated[0] = true;
                onRight.run();
                valueView.postDelayed(repeatTask[0], 100);
            }
        };
        valueView.setOnTouchListener((v, event) -> {
            if (!row.isEnabled()) return false;
            int action = event.getActionMasked();
            if (action == android.view.MotionEvent.ACTION_DOWN) {
                int zone = cycleTouchZone(event.getX(), v.getWidth());
                activeZone[0] = zone;
                repeated[0] = false;
                if (repeatOnHold && zone != 0) {
                    v.removeCallbacks(repeatTask[0]);
                    v.postDelayed(repeatTask[0], 350);
                }
                return true;
            }
            if (action == android.view.MotionEvent.ACTION_UP) {
                v.removeCallbacks(repeatTask[0]);
                if (!repeated[0]) {
                    int zone = cycleTouchZone(event.getX(), v.getWidth());
                    if (zone == -1 && onLeft != null) onLeft.run();
                    else if (zone == 1 && onRight != null) onRight.run();
                    else if (onCenter != null) onCenter.run();
                }
                activeZone[0] = 0;
                return true;
            }
            if (action == android.view.MotionEvent.ACTION_CANCEL) {
                v.removeCallbacks(repeatTask[0]);
                activeZone[0] = 0;
                repeated[0] = false;
                return true;
            }
            return false;
        });
    }

    /** Updates a settingRow's right-hand status text, color, and optional chevron ("›"). */
    static void setRowStatus(LinearLayout row, String value, int valueColor, boolean showChevron) {
        if (row == null || row.getChildCount() < 2) return;
        View child = row.getChildAt(1);
        if (child instanceof TextView) {
            TextView tv = (TextView) child;
            if (value == null || value.isEmpty()) {
                tv.setText("");
                applySecondaryText(tv);
            } else if (showChevron) {
                if (valueColor == MUTED) {
                    applySecondaryText(tv);
                    tv.setText(value + "  ›");
                } else {
                    android.text.SpannableString ss = new android.text.SpannableString(value + "  ›");
                    ss.setSpan(new android.text.style.ForegroundColorSpan(valueColor),
                            0, value.length(), android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                    applySecondaryText(tv);
                    tv.setText(ss);
                }
            } else if (valueColor == MUTED) {
                applySecondaryText(tv);
                tv.setText(value);
            } else {
                tv.setDuplicateParentStateEnabled(false);
                tv.setText(value);
                tv.setTextColor(valueColor);
            }
            row.requestLayout();
        }
    }

    /** Visually greys out and locks a settingRow against D-pad focus when disabled. */
    static void setRowEnabled(LinearLayout row, boolean enabled) {
        setRowEnabled(row, enabled, false);
    }

    /**
     * Visually greys out and locks a settingRow against D-pad focus when disabled.
     * When keepValueBright is true, the card background and left title dim while the
     * right-hand status label stays clearly readable.
     */
    static void setRowEnabled(LinearLayout row, boolean enabled, boolean keepValueBright) {
        if (row == null) return;
        row.setEnabled(enabled);
        row.setFocusable(enabled);
        row.setClickable(enabled);
        if (enabled) {
            row.setAlpha(1f);
            Drawable bg = row.getBackground();
            if (bg != null) bg.mutate().setAlpha(255);
            for (int i = 0; i < row.getChildCount(); i++) row.getChildAt(i).setAlpha(1f);
        } else if (keepValueBright && row.getChildCount() >= 2) {
            row.setAlpha(1f);
            Drawable bg = row.getBackground();
            if (bg != null) bg.mutate().setAlpha(Math.round(255 * 0.42f));
            row.getChildAt(0).setAlpha(0.42f);
            row.getChildAt(1).setAlpha(1f);
        } else {
            row.setAlpha(0.38f);
        }
    }

    interface ColorPick {
        void onPick(int index);
    }

    /** Circular color swatch dot; draws a crisp white outer ring when selected. */
    static final class ColorDotView extends View {
        private final int fillColor;
        private final int defaultSizePx;
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private boolean picked;

        ColorDotView(Context c, int fillColor, boolean picked, int defaultSizePx) {
            super(c);
            this.fillColor = fillColor;
            this.picked = picked;
            this.defaultSizePx = Math.max(1, defaultSizePx);
        }

        void setPicked(boolean picked) {
            if (this.picked != picked) {
                this.picked = picked;
                invalidate();
            }
        }

        @Override protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
            setMeasuredDimension(
                    resolveSize(defaultSizePx, widthMeasureSpec),
                    resolveSize(defaultSizePx, heightMeasureSpec));
        }

        @Override protected void onDraw(Canvas canvas) {
            float cx = getWidth() / 2f;
            float cy = getHeight() / 2f;
            float outerR = Math.min(cx, cy) - dp(getContext(), 1);
            if (picked) {
                float ringW = Math.max(2f, dp(getContext(), 2));
                paint.setStyle(Paint.Style.STROKE);
                paint.setStrokeWidth(ringW);
                paint.setColor(Color.WHITE);
                canvas.drawCircle(cx, cy, outerR - ringW / 2f, paint);

                paint.setStyle(Paint.Style.FILL);
                paint.setColor(fillColor);
                canvas.drawCircle(cx, cy, Math.max(2f, outerR - ringW - dp(getContext(), 2)), paint);
            } else {
                float innerR = Math.max(2f, outerR - dp(getContext(), 2));
                paint.setStyle(Paint.Style.FILL);
                paint.setColor(fillColor);
                canvas.drawCircle(cx, cy, innerR, paint);

                paint.setStyle(Paint.Style.STROKE);
                paint.setStrokeWidth(Math.max(1f, dp(getContext(), 1)));
                paint.setColor(0x55FFFFFF);
                canvas.drawCircle(cx, cy, innerR, paint);
            }
        }
    }

    /** Pure layout result for colorRow: side-by-side (1 row or balanced 2 rows) vs stacked. */
    static final class ColorRowPlan {
        final boolean stacked;
        final int dotsPerRow;
        final int dotsWidthPx;

        ColorRowPlan(boolean stacked, int dotsPerRow, int dotsWidthPx) {
            this.stacked = stacked;
            this.dotsPerRow = dotsPerRow;
            this.dotsWidthPx = dotsWidthPx;
        }
    }

    /**
     * Pure layout decision for colorRow based on actual measured widths:
     * - Keeps title on the left and all dots in 1 row on the right when title + gap + 1-row dots fit.
     * - Otherwise keeps title on the left and wraps dots into balanced rows (e.g. 6 + 6) on the right
     *   whenever the single-line title + gap + wrapped-row dots fit.
     * - Falls back to vertical stacking (title above, dots below) only when the title cannot fit
     *   on 1 line beside the wrapped dots.
     */
    static ColorRowPlan resolveColorRowPlan(int availableWidth, int titleWidth, int dotCount,
                                            int dotSize, int dotGap, int titleGap, int maxWrappedPerRow) {
        if (dotCount <= 0) {
            return new ColorRowPlan(false, 0, 0);
        }
        int dSize = Math.max(1, dotSize);
        int dGap = Math.max(0, dotGap);
        int tGap = Math.max(0, titleGap);
        int tW = Math.max(0, titleWidth);
        int singleRowW = dotCount * dSize + (dotCount - 1) * dGap;
        if (availableWidth <= 0 || tW + tGap + singleRowW <= availableWidth) {
            return new ColorRowPlan(false, dotCount, singleRowW);
        }
        int wrappedCols = (maxWrappedPerRow > 0 && dotCount > maxWrappedPerRow)
                ? maxWrappedPerRow : dotCount;
        int wrappedRowW = wrappedCols * dSize + (wrappedCols - 1) * dGap;
        if (tW + tGap + wrappedRowW <= availableWidth) {
            return new ColorRowPlan(false, wrappedCols, wrappedRowW);
        }
        return new ColorRowPlan(true, wrappedCols, wrappedRowW);
    }

    /**
     * Adaptive LinearLayout for colorRow: keeps title on the left (vertically centered) and dots on the right
     * in 1 row (12) on wide screens or balanced 2 rows (6 + 6) on portrait phones; falls back to vertical
     * stacking only when the measured single-line title cannot fit beside the wrapped dots.
     */
    private static final class ColorRowLayout extends LinearLayout {
        private final int dotCount;
        private final int dotSizePx;
        private final int dotGapPx;
        private final int maxWrappedPerRow;
        private final int gapPx;
        private final int stackGapPx;
        private boolean applied;
        private boolean stacked;
        private int appliedDotsWidth = LayoutParams.WRAP_CONTENT;

        ColorRowLayout(Context c, int dotCount, int dotSizePx, int dotGapPx, int maxWrappedPerRow) {
            super(c);
            this.dotCount = dotCount;
            this.dotSizePx = dotSizePx;
            this.dotGapPx = dotGapPx;
            this.maxWrappedPerRow = maxWrappedPerRow;
            this.gapPx = dp(c, 12);
            this.stackGapPx = dp(c, 10);
            setOrientation(HORIZONTAL);
            setGravity(Gravity.CENTER_VERTICAL);
        }

        private void applyPlan(boolean stack, int dotsWidth) {
            applied = true;
            stacked = stack;
            appliedDotsWidth = dotsWidth;
            super.setOrientation(stack ? VERTICAL : HORIZONTAL);
            super.setGravity(stack ? Gravity.START : Gravity.CENTER_VERTICAL);
            if (getChildCount() < 2) return;
            View left = getChildAt(0);
            View right = getChildAt(1);
            LayoutParams llp = (LayoutParams) left.getLayoutParams();
            LayoutParams rlp = (LayoutParams) right.getLayoutParams();
            if (stack) {
                llp.width = LayoutParams.MATCH_PARENT;
                llp.weight = 0f;
                llp.rightMargin = 0;
                rlp.width = LayoutParams.MATCH_PARENT;
                rlp.topMargin = stackGapPx;
            } else {
                llp.width = 0;
                llp.weight = 1f;
                llp.rightMargin = gapPx;
                rlp.width = dotsWidth;
                rlp.topMargin = 0;
            }
            left.setLayoutParams(llp);
            right.setLayoutParams(rlp);
        }

        @Override protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
            if (getChildCount() >= 2 && MeasureSpec.getMode(widthMeasureSpec) != MeasureSpec.UNSPECIFIED) {
                View left = getChildAt(0);
                int unspec = MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED);
                left.measure(unspec, unspec);
                int availW = Math.max(0, MeasureSpec.getSize(widthMeasureSpec)
                        - getPaddingLeft() - getPaddingRight());
                ColorRowPlan plan = resolveColorRowPlan(
                        availW, left.getMeasuredWidth(), dotCount, dotSizePx, dotGapPx, gapPx, maxWrappedPerRow);
                int desiredDotsW = plan.stacked ? LayoutParams.MATCH_PARENT : plan.dotsWidthPx;
                if (!applied || plan.stacked != stacked || desiredDotsW != appliedDotsWidth) {
                    applyPlan(plan.stacked, desiredDotsW);
                }
            }
            super.onMeasure(widthMeasureSpec, heightMeasureSpec);
        }
    }

    /**
     * Setting row with a row of selectable color dots (no color names needed).
     * D-pad Left/Right or OK cycles colors on TV; tapping any dot directly picks it on phone/tablet.
     * Keeps title left (vertically centered) and dots right (12 in 1 row on wide screens, 6 + 6 on phone),
     * falling back to vertical stacking only when the measured title cannot fit on 1 line beside the dots.
     */
    static LinearLayout colorRow(Context c, String title, int[] colors, int initialIndex, ColorPick onPick) {
        boolean narrow = isNarrowScreen(c.getResources().getConfiguration().screenWidthDp);
        int dotSize = dp(c, narrow ? 24 : 26);
        int dotGap = dp(c, narrow ? 6 : 7);
        int maxWrappedPerRow = colors.length > 6 ? 6 : 0;
        ColorRowLayout row = new ColorRowLayout(c, colors.length, dotSize, dotGap, maxWrappedPerRow);
        row.setFocusable(true);
        row.setClickable(true);
        row.setBackground(defaultCard(c));
        row.setPadding(dp(c, 18), dp(c, 13), dp(c, 18), dp(c, 13));

        TextView left = new TextView(c);
        left.setText(title);
        left.setTextSize(17);
        left.setTextColor(Color.WHITE);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        lp.rightMargin = dp(c, 12);
        row.addView(left, lp);

        FlowWrapLayout dotsWrap = new FlowWrapLayout(c, dotGap, dotGap, maxWrappedPerRow);
        final int[] cur = { Math.max(0, Math.min(colors.length - 1, initialIndex)) };
        final ColorDotView[] dots = new ColorDotView[colors.length];

        Runnable updateDots = () -> {
            for (int i = 0; i < dots.length; i++) {
                dots[i].setPicked(i == cur[0]);
            }
        };

        for (int i = 0; i < colors.length; i++) {
            final int idx = i;
            ColorDotView dot = new ColorDotView(c, colors[i], i == cur[0], dotSize);
            dot.setClickable(true);
            dot.setFocusable(false);
            dot.setOnClickListener(v -> {
                if (!row.isEnabled()) return;
                cur[0] = idx;
                updateDots.run();
                if (onPick != null) onPick.onPick(idx);
            });
            dots[i] = dot;
            dotsWrap.addView(dot, new ViewGroup.LayoutParams(dotSize, dotSize));
        }

        row.addView(dotsWrap, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT));

        row.setOnClickListener(v -> {
            if (!v.isEnabled()) return;
            cur[0] = (cur[0] + 1) % colors.length;
            updateDots.run();
            if (onPick != null) onPick.onPick(cur[0]);
        });
        row.setOnKeyListener((v, code, e) -> {
            if (!v.isEnabled()) return false;
            int delta = code == android.view.KeyEvent.KEYCODE_DPAD_LEFT ? -1
                    : code == android.view.KeyEvent.KEYCODE_DPAD_RIGHT ? 1 : 0;
            if (delta == 0) return false;
            if (e.getAction() == android.view.KeyEvent.ACTION_DOWN) {
                cur[0] = (cur[0] + delta + colors.length) % colors.length;
                updateDots.run();
                if (onPick != null) onPick.onPick(cur[0]);
            }
            return true;
        });

        return row;
    }

    static View badgeView(Context c, String kind, int color, String letter, int sizeDp) {
        View v = new View(c);
        v.setBackground(new BadgeDrawable(c, kind, color, letter, Lang.uiLocale(c)));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(c, sizeDp), dp(c, sizeDp));
        v.setLayoutParams(lp);
        return v;
    }
}
