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

    Outline(Context c, float px, int color) {
        super(c);
        this.color = color;
        setTextSize(TypedValue.COMPLEX_UNIT_PX, px);
        setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        setGravity(Gravity.CENTER);
        setTextDirection(View.TEXT_DIRECTION_FIRST_STRONG);
        setIncludeFontPadding(false);
        setBreakStrategy(Layout.BREAK_STRATEGY_BALANCED);          // two even lines, not a long one and a single word
        int edge = Math.round(px / 8);
        setPadding(edge, edge / 2, edge, edge / 2);                     // room for the edge, or it is cut off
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
