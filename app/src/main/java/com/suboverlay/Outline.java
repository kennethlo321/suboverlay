package com.suboverlay;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.text.Layout;
import android.graphics.Typeface;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.TextView;

/** Light text with a dark edge and a soft shadow, readable over any picture. */
final class Outline extends TextView {
    private int color;
    private boolean drawing;
    private float baseTextSizePx;
    private float currentTextSizePx;
    private float currentScaleFactor = 1.0f;

    Outline(Context c, float px, int color) {
        super(c);
        this.color = color;
        this.baseTextSizePx = Math.max(1f, px);
        this.currentTextSizePx = this.baseTextSizePx;
        setTextSize(TypedValue.COMPLEX_UNIT_PX, this.baseTextSizePx);
        setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        setGravity(Gravity.CENTER);
        setTextDirection(View.TEXT_DIRECTION_FIRST_STRONG);
        setIncludeFontPadding(false);
        setSingleLine(false);
        setMaxLines(Integer.MAX_VALUE);
        setEllipsize(null);
        setHorizontallyScrolling(false);
        setBreakStrategy(Layout.BREAK_STRATEGY_BALANCED);          // two even lines, not a long one and a single word
        applyStrokePadding(this.baseTextSizePx);
    }

    private void applyStrokePadding(float px) {
        int edge = Math.max(1, Math.round(px / 8f));
        setPadding(edge, edge / 2, edge, edge / 2);                // room for the edge, or it is cut off
    }

    /** Updates the unscaled base font size in place (e.g. notice size on rotation) without recreating views. */
    void setBaseTextSizePx(float px) {
        float clampedBase = Math.max(1f, px);
        if (Math.abs(clampedBase - baseTextSizePx) < 0.25f) return;
        baseTextSizePx = clampedBase;
        float targetPx = Math.max(1f, baseTextSizePx * currentScaleFactor);
        currentTextSizePx = targetPx;
        setTextSize(TypedValue.COMPLEX_UNIT_PX, targetPx);
        applyStrokePadding(targetPx);
    }

    /** Temporarily scales font size and stroke padding for oversized cues without modifying saved prefs. */
    void setScaleFactor(float factor) {
        float clamped = Math.max(SubtitleLayout.MIN_SCALE, Math.min(1.0f, factor));
        currentScaleFactor = clamped;
        float targetPx = Math.max(1f, baseTextSizePx * clamped);
        if (Math.abs(targetPx - currentTextSizePx) >= 0.25f) {
            currentTextSizePx = targetPx;
            setTextSize(TypedValue.COMPLEX_UNIT_PX, targetPx);
            applyStrokePadding(targetPx);
        }
    }

    void setFillColor(int c) {
        if (this.color != c) {
            this.color = c;
            invalidate();
        }
    }

    @Override protected void onDraw(Canvas canvas) {
        Paint p = getPaint();
        float size = getTextSize();
        drawing = true;                     // the colour changes below must not ask for another draw
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeJoin(Paint.Join.ROUND);
        p.setStrokeWidth(size * 0.13f);
        p.setShadowLayer(size * 0.12f, 0, size * 0.04f, 0xB0000000);
        setTextColor(0xFF101010);
        super.onDraw(canvas);
        p.clearShadowLayer();
        p.setStyle(Paint.Style.FILL);
        setTextColor(color);
        super.onDraw(canvas);
        drawing = false;
    }

    @Override public void invalidate() { if (!drawing) super.invalidate(); }
}
