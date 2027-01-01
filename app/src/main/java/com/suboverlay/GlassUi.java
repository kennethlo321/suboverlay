package com.suboverlay;

import android.content.Context;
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
    static final int CARD_FOCUS = 0xFF243530;
    static final int FOCUS_BORDER = 0xFF7FE0B8;
    static final int GREEN = 0xFF34C759;
    static final int WELCOME_BODY_TEXT = 0xFFE8EDF5;
    static final int WELCOME_SCROLL_HINT = 0xFF9AD8FF;
    static final int GREEN_CARD = 0xFF14281E;
    static final int RED = 0xFFFF3B30;
    static final int RED_FOCUS = 0xFFFF6961;
    static final int RED_TEXT = 0xFFFF6B6B;
    static final int MUTED = 0xFF9BA5B4;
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

    static StateListDrawable cardState(Context c, int normalFill, int normalBorder, int focusFill, int focusBorder) {
        StateListDrawable s = new StateListDrawable();
        s.addState(new int[] {android.R.attr.state_focused}, rounded(c, focusFill, focusBorder, 14, 2));
        s.addState(new int[] {android.R.attr.state_pressed}, rounded(c, focusFill, focusBorder, 14, 2));
        s.addState(new int[] {}, rounded(c, normalFill, normalBorder, 14, 1));
        return s;
    }

    static StateListDrawable defaultCard(Context c) {
        return cardState(c, CARD, CARD_BORDER, CARD_FOCUS, FOCUS_BORDER);
    }

    static StateListDrawable greenCard(Context c) {
        return cardState(c, GREEN_CARD, GREEN, 0xFF1D3B2C, FOCUS_BORDER);
    }

    static StateListDrawable dangerButton(Context c) {
        return cardState(c, RED, RED, RED_FOCUS, Color.WHITE);
    }

    static StateListDrawable primaryButton(Context c) {
        return cardState(c, 0xFF2563EB, 0xFF3B82F6, 0xFF3B82F6, Color.WHITE);
    }

    /** Glass Pro style rounded pill action button (e.g. "Open on GitHub ↗"). */
    static StateListDrawable glassPillButton(Context c) {
        StateListDrawable s = new StateListDrawable();
        s.addState(new int[] {android.R.attr.state_focused}, rounded(c, 0xFF354A44, FOCUS_BORDER, 16, 2));
        s.addState(new int[] {android.R.attr.state_pressed}, rounded(c, 0xFF354A44, FOCUS_BORDER, 16, 2));
        s.addState(new int[] {}, rounded(c, 0xFF2C2C30, 0xFF48484D, 16, 1));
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

    /** Vector squircle official brand logos for SubOverlay, platforms, and AI engines. */
    static final class BadgeDrawable extends Drawable {
        private final String kind;
        private final int color;
        private final String letter;
        private final Paint bg = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint fg = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint extra = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint bmpPaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        private android.graphics.Bitmap cache;
        private int cacheW, cacheH;

        BadgeDrawable(String kind, int color, String letter) {
            this(kind, color, letter, null);
        }

        BadgeDrawable(String kind, int color, String letter, java.util.Locale textLocale) {
            this.kind = kind;
            this.color = color;
            this.letter = letter;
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
            if (cache == null || cacheW != bw || cacheH != bh) {
                cache = android.graphics.Bitmap.createBitmap(bw, bh, android.graphics.Bitmap.Config.ARGB_8888);
                cacheW = bw;
                cacheH = bh;
                drawVector(new Canvas(cache), new Rect(0, 0, bw, bh));
            }
            canvas.drawBitmap(cache, b.left, b.top, bmpPaint);
        }

        private void drawVector(Canvas canvas, Rect b) {
            float l = b.left, t = b.top, w = b.width(), h = b.height();
            float radius = w * 0.24f;
            float cx = b.centerX(), cy = b.centerY();
            RectF box = new RectF(b);

            bg.setShader(null);
            fg.setShader(null);
            fg.setStyle(Paint.Style.FILL);
            fg.setColor(Color.WHITE);

            if ("gemini".equals(kind)) {
                // Official Gemini 4-point sparkle with Google blue -> purple -> pink gradient on dark glass
                bg.setColor(0xFF131722);
                canvas.drawRoundRect(box, radius, radius, bg);
                extra.setStyle(Paint.Style.STROKE);
                extra.setStrokeWidth(Math.max(1f, w * 0.03f));
                extra.setColor(0xFF2D364D);
                canvas.drawRoundRect(box, radius, radius, extra);
                fg.setShader(new LinearGradient(l + w * 0.15f, t + h * 0.15f, l + w * 0.85f, t + h * 0.85f,
                        new int[] {0xFF4285F4, 0xFF9B72CB, 0xFFD96570}, null, Shader.TileMode.CLAMP));
                Path p = new Path();
                float r = w * 0.34f, ir = w * 0.07f;
                p.moveTo(cx, cy - r);
                p.quadTo(cx + ir, cy - ir, cx + r, cy);
                p.quadTo(cx + ir, cy + ir, cx, cy + r);
                p.quadTo(cx - ir, cy + ir, cx - r, cy);
                p.quadTo(cx - ir, cy - ir, cx, cy - r);
                p.close();
                canvas.drawPath(p, fg);
                return;
            }

            if ("grok".equals(kind)) {
                // Official xAI Grok orbital ring + diagonal slash on black squircle
                bg.setColor(0xFF0A0A0C);
                canvas.drawRoundRect(box, radius, radius, bg);
                extra.setStyle(Paint.Style.STROKE);
                extra.setStrokeWidth(Math.max(1f, w * 0.03f));
                extra.setColor(0xFF333338);
                canvas.drawRoundRect(box, radius, radius, extra);

                fg.setStyle(Paint.Style.STROKE);
                fg.setStrokeWidth(w * 0.095f);
                fg.setStrokeCap(Paint.Cap.ROUND);
                RectF arc = new RectF(cx - w * 0.25f, cy - h * 0.25f, cx + w * 0.25f, cy + h * 0.25f);
                canvas.drawArc(arc, -25f, 305f, false, fg);
                // Diagonal orbital slash cutting through
                canvas.drawLine(cx - w * 0.28f, cy + h * 0.28f, cx + w * 0.31f, cy - h * 0.31f, fg);
                return;
            }

            if ("claude".equals(kind)) {
                // Official Anthropic Claude terracotta squircle + 12-ray starburst
                bg.setColor(0xFFD97757);
                canvas.drawRoundRect(box, radius, radius, bg);
                fg.setStyle(Paint.Style.STROKE);
                fg.setStrokeCap(Paint.Cap.ROUND);
                fg.setStrokeWidth(w * 0.075f);
                for (int i = 0; i < 12; i++) {
                    double angle = Math.toRadians(i * 30.0 - 12.0);
                    float r1 = w * 0.07f;
                    float r2 = (i % 2 == 0) ? w * 0.31f : w * 0.24f;
                    canvas.drawLine(
                            cx + (float) Math.cos(angle) * r1,
                            cy + (float) Math.sin(angle) * r1,
                            cx + (float) Math.cos(angle) * r2,
                            cy + (float) Math.sin(angle) * r2,
                            fg);
                }
                fg.setStyle(Paint.Style.FILL);
                canvas.drawCircle(cx, cy, w * 0.085f, fg);
                return;
            }

            if ("openai".equals(kind)) {
                // Official OpenAI ChatGPT emerald squircle + 6-petal hexagonal blossom knot
                bg.setColor(0xFF10A37F);
                canvas.drawRoundRect(box, radius, radius, bg);
                fg.setStyle(Paint.Style.STROKE);
                fg.setStrokeWidth(w * 0.075f);
                fg.setStrokeJoin(Paint.Join.ROUND);
                float orbit = w * 0.145f;
                float loopW = w * 0.17f;
                float loopH = w * 0.115f;
                for (int i = 0; i < 6; i++) {
                    canvas.save();
                    canvas.rotate(i * 60f, cx, cy);
                    RectF petal = new RectF(cx - loopW * 0.55f, cy - orbit - loopH, cx + loopW * 1.15f, cy - orbit + loopH * 0.55f);
                    canvas.drawRoundRect(petal, loopH * 0.85f, loopH * 0.85f, fg);
                    canvas.restore();
                }
                return;
            }

            if ("doubao".equals(kind)) {
                // Official Doubao blue-violet gradient squircle + stylized rounded mascot silhouette
                bg.setShader(new LinearGradient(l, t, l + w, t + h,
                        new int[] {0xFF4F8BFF, 0xFF6B5BFF}, null, Shader.TileMode.CLAMP));
                canvas.drawRoundRect(box, radius, radius, bg);
                // Rounded head silhouette
                canvas.drawCircle(cx, cy + h * 0.03f, w * 0.27f, fg);
                // Hair tuft on top
                Path tuft = new Path();
                tuft.moveTo(cx - w * 0.26f, cy - h * 0.04f);
                tuft.quadTo(cx - w * 0.22f, cy - h * 0.34f, cx + w * 0.04f, cy - h * 0.31f);
                tuft.quadTo(cx + w * 0.28f, cy - h * 0.28f, cx + w * 0.26f, cy - h * 0.02f);
                tuft.close();
                canvas.drawPath(tuft, fg);
                // Face eyes & smile cut in brand blue
                extra.setStyle(Paint.Style.FILL);
                extra.setColor(0xFF4F7CFF);
                canvas.drawCircle(cx - w * 0.095f, cy + h * 0.04f, w * 0.042f, extra);
                canvas.drawCircle(cx + w * 0.095f, cy + h * 0.04f, w * 0.042f, extra);
                extra.setStyle(Paint.Style.STROKE);
                extra.setStrokeWidth(w * 0.042f);
                extra.setStrokeCap(Paint.Cap.ROUND);
                RectF smile = new RectF(cx - w * 0.09f, cy + h * 0.08f, cx + w * 0.09f, cy + h * 0.20f);
                canvas.drawArc(smile, 20f, 140f, false, extra);
                return;
            }

            if ("deepseek".equals(kind)) {
                // Official DeepSeek royal blue squircle + whale mark
                bg.setColor(0xFF4D6BFE);
                canvas.drawRoundRect(box, radius, radius, bg);
                Path whale = new Path();
                // Rounded whale body facing left, tail curving up on right
                whale.moveTo(cx - w * 0.27f, cy + h * 0.06f);
                whale.cubicTo(cx - w * 0.30f, cy - h * 0.20f, cx - w * 0.02f, cy - h * 0.26f, cx + w * 0.12f, cy - h * 0.06f);
                whale.quadTo(cx + w * 0.20f, cy - h * 0.02f, cx + w * 0.27f, cy - h * 0.20f);
                whale.quadTo(cx + w * 0.33f, cy - h * 0.06f, cx + w * 0.24f, cy + h * 0.06f);
                whale.cubicTo(cx + w * 0.18f, cy + h * 0.24f, cx - w * 0.22f, cy + h * 0.26f, cx - w * 0.27f, cy + h * 0.06f);
                whale.close();
                canvas.drawPath(whale, fg);
                // Eye dot
                extra.setStyle(Paint.Style.FILL);
                extra.setColor(0xFF4D6BFE);
                canvas.drawCircle(cx - w * 0.13f, cy - h * 0.02f, w * 0.042f, extra);
                return;
            }

            if ("cohere".equals(kind)) {
                // Official Cohere deep forest squircle + signature organic pebble cluster
                bg.setColor(0xFF39594D);
                canvas.drawRoundRect(box, radius, radius, bg);
                extra.setStyle(Paint.Style.FILL);
                // Top-left coral capsule
                extra.setColor(0xFFFF7759);
                RectF p1 = new RectF(cx - w * 0.28f, cy - h * 0.23f, cx + w * 0.14f, cy + h * 0.02f);
                canvas.drawRoundRect(p1, h * 0.125f, h * 0.125f, extra);
                // Bottom-left mint pill
                extra.setColor(0xFF8EE2B8);
                RectF p2 = new RectF(cx - w * 0.24f, cy + h * 0.06f, cx + w * 0.02f, cy + h * 0.26f);
                canvas.drawRoundRect(p2, h * 0.10f, h * 0.10f, extra);
                // Right orchid dot
                extra.setColor(0xFFD18EE2);
                canvas.drawCircle(cx + w * 0.19f, cy + h * 0.11f, w * 0.115f, extra);
                return;
            }

            if ("groq".equals(kind)) {
                // Official Groq vermilion orange squircle + geometric white 'g' loop mark
                bg.setColor(0xFFF55036);
                canvas.drawRoundRect(box, radius, radius, bg);
                fg.setStyle(Paint.Style.STROKE);
                fg.setStrokeWidth(w * 0.105f);
                fg.setStrokeCap(Paint.Cap.ROUND);
                // Upper circle of 'g'
                float gr = w * 0.175f;
                canvas.drawCircle(cx, cy - h * 0.06f, gr, fg);
                // Right stem curving into bottom tail
                Path tail = new Path();
                tail.moveTo(cx + gr, cy - h * 0.06f);
                tail.lineTo(cx + gr, cy + h * 0.14f);
                tail.quadTo(cx + gr, cy + h * 0.30f, cx - w * 0.04f, cy + h * 0.28f);
                canvas.drawPath(tail, fg);
                return;
            }

            if ("kimi".equals(kind)) {
                // Official Moonshot Kimi black squircle + crisp geometric white K + blue dot
                bg.setColor(0xFF0E0E14);
                canvas.drawRoundRect(box, radius, radius, bg);
                extra.setStyle(Paint.Style.STROKE);
                extra.setStrokeWidth(Math.max(1f, w * 0.03f));
                extra.setColor(0xFF2D2D3A);
                canvas.drawRoundRect(box, radius, radius, extra);

                fg.setStyle(Paint.Style.STROKE);
                fg.setStrokeWidth(w * 0.11f);
                fg.setStrokeCap(Paint.Cap.ROUND);
                fg.setStrokeJoin(Paint.Join.ROUND);
                // Vertical stem
                canvas.drawLine(cx - w * 0.19f, cy - h * 0.24f, cx - w * 0.19f, cy + h * 0.24f, fg);
                // Upper & lower chevron arms
                Path arms = new Path();
                arms.moveTo(cx + w * 0.18f, cy - h * 0.24f);
                arms.lineTo(cx - w * 0.12f, cy);
                arms.lineTo(cx + w * 0.19f, cy + h * 0.24f);
                canvas.drawPath(arms, fg);
                // Signature Kimi blue accent dot
                extra.setStyle(Paint.Style.FILL);
                extra.setColor(0xFF3B82F6);
                canvas.drawCircle(cx + w * 0.26f, cy - h * 0.24f, w * 0.065f, extra);
                return;
            }

            if ("minimax".equals(kind)) {
                // MiniMax vibrant rose-magenta squircle + crisp geometric white sound-wave M bars
                bg.setColor(0xFFE91E63);
                canvas.drawRoundRect(box, radius, radius, bg);
                extra.setStyle(Paint.Style.FILL);
                extra.setColor(0xFFFFFFFF);
                float barW = w * 0.085f;
                float barR = barW * 0.5f;
                float[] offsets = {-0.26f, -0.13f, 0f, 0.13f, 0.26f};
                float[] heights = {0.30f, 0.46f, 0.34f, 0.46f, 0.30f};
                for (int i = 0; i < offsets.length; i++) {
                    float bx = cx + w * offsets[i] - barW * 0.5f;
                    float bh = h * heights[i];
                    float by = cy - bh * 0.5f;
                    canvas.drawRoundRect(new RectF(bx, by, bx + barW, by + bh), barR, barR, extra);
                }
                return;
            }

            if ("mistral".equals(kind)) {
                // Official Mistral 5-row pixelated orange-gold gradient M on dark charcoal squircle
                bg.setColor(0xFF18181B);
                canvas.drawRoundRect(box, radius, radius, bg);
                extra.setStyle(Paint.Style.FILL);
                int[] rowColors = {0xFFFFD800, 0xFFFFAF00, 0xFFFF8205, 0xFFFA500F, 0xFFE10500};
                int[][] grid = {
                        {1, 0, 0, 0, 1},
                        {1, 1, 0, 1, 1},
                        {1, 1, 1, 1, 1},
                        {1, 0, 1, 0, 1},
                        {1, 0, 0, 0, 1}
                };
                float cell = w * 0.115f;
                float startX = cx - cell * 2.5f;
                float startY = cy - cell * 2.5f;
                for (int r = 0; r < 5; r++) {
                    extra.setColor(rowColors[r]);
                    for (int c = 0; c < 5; c++) {
                        if (grid[r][c] == 1) {
                            canvas.drawRect(
                                    startX + c * cell,
                                    startY + r * cell,
                                    startX + (c + 1) * cell + 0.5f,
                                    startY + (r + 1) * cell + 0.5f,
                                    extra);
                        }
                    }
                }
                return;
            }

            if ("openrouter".equals(kind)) {
                // Official OpenRouter dark navy squircle + white branching dual-arrow mark
                bg.setColor(0xFF11131C);
                canvas.drawRoundRect(box, radius, radius, bg);
                extra.setStyle(Paint.Style.STROKE);
                extra.setStrokeWidth(Math.max(1f, w * 0.03f));
                extra.setColor(0xFF333952);
                canvas.drawRoundRect(box, radius, radius, extra);

                fg.setStyle(Paint.Style.STROKE);
                fg.setStrokeWidth(w * 0.082f);
                fg.setStrokeCap(Paint.Cap.ROUND);
                fg.setStrokeJoin(Paint.Join.ROUND);
                // Upper branch
                Path up = new Path();
                up.moveTo(cx - w * 0.27f, cy);
                up.cubicTo(cx - w * 0.06f, cy, cx - w * 0.04f, cy - h * 0.20f, cx + w * 0.24f, cy - h * 0.20f);
                canvas.drawPath(up, fg);
                // Lower branch
                Path dn = new Path();
                dn.moveTo(cx - w * 0.27f, cy);
                dn.cubicTo(cx - w * 0.06f, cy, cx - w * 0.04f, cy + h * 0.20f, cx + w * 0.24f, cy + h * 0.20f);
                canvas.drawPath(dn, fg);
                // Arrowheads
                Path ah1 = new Path();
                ah1.moveTo(cx + w * 0.14f, cy - h * 0.30f);
                ah1.lineTo(cx + w * 0.25f, cy - h * 0.20f);
                ah1.lineTo(cx + w * 0.14f, cy - h * 0.10f);
                canvas.drawPath(ah1, fg);
                Path ah2 = new Path();
                ah2.moveTo(cx + w * 0.14f, cy + h * 0.10f);
                ah2.lineTo(cx + w * 0.25f, cy + h * 0.20f);
                ah2.lineTo(cx + w * 0.14f, cy + h * 0.30f);
                canvas.drawPath(ah2, fg);
                return;
            }

            if ("perplexity".equals(kind)) {
                // Official Perplexity teal squircle + white geometric prism / asterisk-book emblem
                bg.setColor(0xFF20808D);
                canvas.drawRoundRect(box, radius, radius, bg);
                fg.setStyle(Paint.Style.STROKE);
                fg.setStrokeWidth(w * 0.068f);
                fg.setStrokeCap(Paint.Cap.ROUND);
                fg.setStrokeJoin(Paint.Join.ROUND);
                // Vertical axis
                canvas.drawLine(cx, cy - h * 0.30f, cx, cy + h * 0.30f, fg);
                // Outer box
                RectF frame = new RectF(cx - w * 0.26f, cy - h * 0.14f, cx + w * 0.26f, cy + h * 0.14f);
                canvas.drawRect(frame, fg);
                // Upper & lower V-diagonals
                Path vTop = new Path();
                vTop.moveTo(cx - w * 0.21f, cy - h * 0.26f);
                vTop.lineTo(cx, cy - h * 0.02f);
                vTop.lineTo(cx + w * 0.21f, cy - h * 0.26f);
                canvas.drawPath(vTop, fg);
                Path vBot = new Path();
                vBot.moveTo(cx - w * 0.21f, cy + h * 0.26f);
                vBot.lineTo(cx, cy + h * 0.02f);
                vBot.lineTo(cx + w * 0.21f, cy + h * 0.26f);
                canvas.drawPath(vBot, fg);
                return;
            }

            if ("qwen".equals(kind)) {
                // Official Alibaba Qwen violet-indigo squircle + 6-point interlocking star/knot
                bg.setShader(new LinearGradient(l, t, l + w, t + h,
                        new int[] {0xFF615CED, 0xFF7C5CFC}, null, Shader.TileMode.CLAMP));
                canvas.drawRoundRect(box, radius, radius, bg);
                fg.setStyle(Paint.Style.STROKE);
                fg.setStrokeWidth(w * 0.072f);
                fg.setStrokeJoin(Paint.Join.ROUND);
                float rOuter = w * 0.30f;
                for (int rot = 0; rot < 2; rot++) {
                    Path tri = new Path();
                    for (int k = 0; k < 3; k++) {
                        double ang = Math.toRadians(k * 120.0 + rot * 60.0 - 90.0);
                        float px = cx + (float) Math.cos(ang) * rOuter;
                        float py = cy + (float) Math.sin(ang) * rOuter;
                        if (k == 0) tri.moveTo(px, py);
                        else tri.lineTo(px, py);
                    }
                    tri.close();
                    canvas.drawPath(tri, fg);
                }
                fg.setStyle(Paint.Style.FILL);
                canvas.drawCircle(cx, cy, w * 0.07f, fg);
                return;
            }

            if ("zhipu".equals(kind)) {
                // Official Zhipu GLM / Z.AI royal blue squircle + geometric stylized Z mark
                bg.setShader(new LinearGradient(l, t, l + w, t + h,
                        new int[] {0xFF3855FF, 0xFF1F3AE0}, null, Shader.TileMode.CLAMP));
                canvas.drawRoundRect(box, radius, radius, bg);
                fg.setStyle(Paint.Style.STROKE);
                fg.setStrokeWidth(w * 0.11f);
                fg.setStrokeCap(Paint.Cap.ROUND);
                fg.setStrokeJoin(Paint.Join.ROUND);
                Path z = new Path();
                z.moveTo(cx - w * 0.22f, cy - h * 0.22f);
                z.lineTo(cx + w * 0.22f, cy - h * 0.22f);
                z.lineTo(cx - w * 0.22f, cy + h * 0.22f);
                z.lineTo(cx + w * 0.22f, cy + h * 0.22f);
                canvas.drawPath(z, fg);
                return;
            }

            if ("emby".equals(kind)) {
                // Official Emby dark squircle + green rotated diamond + white play triangle
                bg.setColor(0xFF141E14);
                canvas.drawRoundRect(box, radius, radius, bg);
                Path diamond = new Path();
                float r = w * 0.37f;
                diamond.moveTo(cx, cy - r);
                diamond.lineTo(cx + r, cy);
                diamond.lineTo(cx, cy + r);
                diamond.lineTo(cx - r, cy);
                diamond.close();
                extra.setStyle(Paint.Style.FILL);
                extra.setColor(0xFF52B54B);
                canvas.drawPath(diamond, extra);
                Path play = new Path();
                play.moveTo(cx - w * 0.11f, cy - h * 0.16f);
                play.lineTo(cx + w * 0.18f, cy);
                play.lineTo(cx - w * 0.11f, cy + h * 0.16f);
                play.close();
                canvas.drawPath(play, fg);
                return;
            }

            if ("plex".equals(kind)) {
                // Official Plex charcoal squircle + golden amber '>' chevron
                bg.setColor(0xFF282A2D);
                canvas.drawRoundRect(box, radius, radius, bg);
                extra.setStyle(Paint.Style.FILL);
                extra.setColor(0xFFE5A00D);
                Path p = new Path();
                p.moveTo(cx - w * 0.17f, cy - h * 0.27f);
                p.lineTo(cx + w * 0.03f, cy - h * 0.27f);
                p.lineTo(cx + w * 0.24f, cy);
                p.lineTo(cx + w * 0.03f, cy + h * 0.27f);
                p.lineTo(cx - w * 0.17f, cy + h * 0.27f);
                p.lineTo(cx + w * 0.04f, cy);
                p.close();
                canvas.drawPath(p, extra);
                return;
            }

            if ("kodi".equals(kind)) {
                // Official Kodi dark squircle + 4-piece blue diamond with signature cross-cuts
                bg.setColor(0xFF10202C);
                canvas.drawRoundRect(box, radius, radius, bg);
                canvas.save();
                canvas.rotate(45f, cx, cy);
                float s = w * 0.25f;
                extra.setStyle(Paint.Style.FILL);
                extra.setColor(0xFF17B2E7);
                canvas.drawRoundRect(new RectF(cx - s, cy - s, cx + s, cy + s), w * 0.06f, w * 0.06f, extra);
                // Signature dark cross-cut channels forming the 4 Kodi tiles
                extra.setColor(0xFF10202C);
                float gap = w * 0.045f;
                canvas.drawRect(cx - s - 2, cy - gap, cx + s + 2, cy + gap, extra);
                canvas.drawRect(cx - gap, cy - s - 2, cx + gap, cy + s + 2, extra);
                canvas.restore();
                // White play accent inside left tile
                Path kp = new Path();
                kp.moveTo(cx - w * 0.06f, cy - h * 0.11f);
                kp.lineTo(cx + w * 0.10f, cy);
                kp.lineTo(cx - w * 0.06f, cy + h * 0.11f);
                kp.close();
                canvas.drawPath(kp, fg);
                return;
            }

            if ("stremio".equals(kind)) {
                // Official Stremio deep violet gradient + rotated translucent square + crisp white play arrow
                bg.setShader(new LinearGradient(l, t, l + w, t + h,
                        new int[] {0xFF7B5BF5, 0xFF4F2CA8}, null, Shader.TileMode.CLAMP));
                canvas.drawRoundRect(box, radius, radius, bg);
                canvas.save();
                canvas.rotate(45f, cx, cy);
                extra.setStyle(Paint.Style.FILL);
                extra.setColor(0x40FFFFFF);
                float s = w * 0.24f;
                canvas.drawRoundRect(new RectF(cx - s, cy - s, cx + s, cy + s), w * 0.05f, w * 0.05f, extra);
                canvas.restore();
                Path play = new Path();
                play.moveTo(cx - w * 0.11f, cy - h * 0.18f);
                play.lineTo(cx + w * 0.20f, cy);
                play.lineTo(cx - w * 0.11f, cy + h * 0.18f);
                play.close();
                canvas.drawPath(play, fg);
                return;
            }

            if ("jellyfin".equals(kind)) {
                // Official Jellyfin purple-to-cyan gradient + rounded A-frame waterdrop + inner drop
                bg.setShader(new LinearGradient(l, t, l + w, t + h,
                        new int[] {0xFFAA5CC3, 0xFF00A4DC}, null, Shader.TileMode.CLAMP));
                canvas.drawRoundRect(box, radius, radius, bg);
                // Outer rounded triangular drop
                Path outer = new Path();
                outer.moveTo(cx, cy - h * 0.30f);
                outer.cubicTo(cx + w * 0.12f, cy - h * 0.18f, cx + w * 0.32f, cy + h * 0.14f, cx + w * 0.26f, cy + h * 0.23f);
                outer.quadTo(cx, cy + h * 0.30f, cx - w * 0.26f, cy + h * 0.23f);
                outer.cubicTo(cx - w * 0.32f, cy + h * 0.14f, cx - w * 0.12f, cy - h * 0.18f, cx, cy - h * 0.30f);
                outer.close();
                canvas.drawPath(outer, fg);
                // Inner cutout in gradient color
                extra.setStyle(Paint.Style.FILL);
                extra.setShader(new LinearGradient(l, t, l + w, t + h,
                        new int[] {0xFFAA5CC3, 0xFF00A4DC}, null, Shader.TileMode.CLAMP));
                Path inner = new Path();
                inner.moveTo(cx, cy - h * 0.13f);
                inner.lineTo(cx + w * 0.14f, cy + h * 0.14f);
                inner.lineTo(cx - w * 0.14f, cy + h * 0.14f);
                inner.close();
                canvas.drawPath(inner, extra);
                // Tiny white inner core drop
                Path core = new Path();
                core.moveTo(cx, cy - h * 0.02f);
                core.lineTo(cx + w * 0.06f, cy + h * 0.10f);
                core.lineTo(cx - w * 0.06f, cy + h * 0.10f);
                core.close();
                canvas.drawPath(core, fg);
                return;
            }

            if ("silo".equals(kind)) {
                // Original geometric Silo badge: ocean-to-indigo gradient + clean stacked rounded bars
                bg.setShader(new LinearGradient(l, t, l + w, t + h,
                        new int[] {0xFF3B82F6, 0xFF1D4ED8}, null, Shader.TileMode.CLAMP));
                canvas.drawRoundRect(box, radius, radius, bg);
                float barW = w * 0.44f;
                float barH = h * 0.11f;
                float barR = barH * 0.5f;
                canvas.drawRoundRect(new RectF(cx - barW / 2f, cy - h * 0.24f, cx + barW / 2f, cy - h * 0.24f + barH), barR, barR, fg);
                canvas.drawRoundRect(new RectF(cx - barW * 0.36f, cy - barH / 2f, cx + barW * 0.36f, cy + barH / 2f), barR, barR, fg);
                canvas.drawRoundRect(new RectF(cx - barW / 2f, cy + h * 0.24f - barH, cx + barW / 2f, cy + h * 0.24f), barR, barR, fg);
                return;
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

            // Default crisp monogram badge (CC, etc.)
            canvas.drawRoundRect(box, radius, radius, bg);
            fg.setTextSize(letter.length() > 1 ? h * 0.42f : h * 0.50f);
            Paint.FontMetrics fm = fg.getFontMetrics();
            canvas.drawText(letter, cx, cy - (fm.ascent + fm.descent) / 2f, fg);
        }

        @Override public void setAlpha(int alpha) { bmpPaint.setAlpha(alpha); }
        @Override public void setColorFilter(ColorFilter cf) { bmpPaint.setColorFilter(cf); }
        @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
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
            right.setTextColor(MUTED);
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
            tv.setTextColor(0xFFD5E8E0);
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
                tv.setTextColor(MUTED);
            } else if (showChevron) {
                android.text.SpannableString ss = new android.text.SpannableString(value + "  ›");
                ss.setSpan(new android.text.style.ForegroundColorSpan(valueColor),
                        0, value.length(), android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                tv.setTextColor(MUTED);
                tv.setText(ss);
            } else {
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
        v.setBackground(new BadgeDrawable(kind, color, letter, Lang.uiLocale(c)));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(c, sizeDp), dp(c, sizeDp));
        v.setLayoutParams(lp);
        return v;
    }
}
