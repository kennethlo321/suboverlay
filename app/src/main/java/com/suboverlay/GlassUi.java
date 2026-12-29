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

        BadgeDrawable(String kind, int color, String letter) {
            this.kind = kind;
            this.color = color;
            this.letter = letter;
            bg.setColor(color);
            fg.setColor(Color.WHITE);
            fg.setTextAlign(Paint.Align.CENTER);
            fg.setTypeface(Typeface.DEFAULT_BOLD);
        }

        @Override public void draw(Canvas canvas) {
            Rect b = getBounds();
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

            // Default crisp monogram badge (CC, etc.)
            canvas.drawRoundRect(box, radius, radius, bg);
            fg.setTextSize(letter.length() > 1 ? h * 0.42f : h * 0.50f);
            Paint.FontMetrics fm = fg.getFontMetrics();
            canvas.drawText(letter, cx, cy - (fm.ascent + fm.descent) / 2f, fg);
        }

        @Override public void setAlpha(int alpha) { bg.setAlpha(alpha); fg.setAlpha(alpha); extra.setAlpha(alpha); }
        @Override public void setColorFilter(ColorFilter cf) { bg.setColorFilter(cf); fg.setColorFilter(cf); extra.setColorFilter(cf); }
        @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
    }

    /** Creates a sleek 1-line setting row with title on left and current value + chevron on right. */
    static LinearLayout settingRow(Context c, String title, String value, View.OnClickListener click) {
        LinearLayout row = new LinearLayout(c);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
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
        row.addView(left, lp);

        if (value != null && !value.isEmpty()) {
            TextView right = new TextView(c);
            right.setText(value + "  ›");
            right.setTextSize(15);
            right.setTextColor(MUTED);
            row.addView(right);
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
        }
    }

    /** Visually greys out and locks a settingRow against D-pad focus when disabled. */
    static void setRowEnabled(LinearLayout row, boolean enabled) {
        if (row == null) return;
        row.setEnabled(enabled);
        row.setFocusable(enabled);
        row.setClickable(enabled);
        row.setAlpha(enabled ? 1f : 0.38f);
    }

    static View badgeView(Context c, String kind, int color, String letter, int sizeDp) {
        View v = new View(c);
        v.setBackground(new BadgeDrawable(kind, color, letter));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(c, sizeDp), dp(c, sizeDp));
        v.setLayoutParams(lp);
        return v;
    }
}
