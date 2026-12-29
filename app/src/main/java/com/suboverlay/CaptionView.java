package com.suboverlay;

import android.content.Context;
import android.content.SharedPreferences;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import java.util.Arrays;

/** The subtitle as it looks on screen: supports combined or independent top/bottom split overlays at 6 vertical heights. */
final class CaptionView extends LinearLayout {
    static final int MODE_BOTH = 0;
    static final int MODE_MAIN_ONLY = 1;
    static final int MODE_SUB_ONLY = 2;

    static final String[] SIZES = {"s", "m", "l", "xl"};
    private static final float[] TEXT = {0.038f, 0.048f, 0.058f, 0.07f};

    private final int mode;
    private final Outline main, second;


    CaptionView(Context c, SharedPreferences prefs, int mode) {
        super(c);
        this.mode = mode;
        setOrientation(VERTICAL);
        setGravity(Gravity.CENTER_HORIZONTAL);
        int width = getResources().getDisplayMetrics().widthPixels;
        int height = getResources().getDisplayMetrics().heightPixels;
        String mainSizeKey = prefs.getString("main_size", prefs.getString("size", "m"));
        String subSizeKey = prefs.getString("sub_size", mainSizeKey);
        float mainPx = height * TEXT[Math.max(0, Arrays.asList(SIZES).indexOf(mainSizeKey))];
        float subPx = height * TEXT[Math.max(0, Arrays.asList(SIZES).indexOf(subSizeKey))] * 0.85f;
        setPadding(width / 10, 0, width / 10, 0);
        main = new Outline(c, mainPx, 0xFFFFFFFF);
        second = new Outline(c, subPx, 0xFFDDE3E8);
        if (mode != MODE_SUB_ONLY) addView(main);
        if (mode != MODE_MAIN_ONLY) addView(second);
    }

    static boolean isTopPos(String pos) {
        return pos != null && pos.startsWith("top");
    }

    static boolean isTop(SharedPreferences prefs) {
        return isTopPos(prefs.getString("main_pos", "bottom"));
    }

    static boolean isSubSplit(SharedPreferences prefs) {
        String subPos = prefs.getString("sub_pos", "follow");
        return !"follow".equals(subPos);
    }

    static boolean isSubTop(SharedPreferences prefs) {
        return isTopPos(prefs.getString("sub_pos", "follow"));
    }

    /** Vertical margin in px from top or bottom edge for a given position preset. */
    static int marginFor(Context c, String pos) {
        float frac;
        if ("bottom_edge".equals(pos) || "top_edge".equals(pos)) frac = 0.008f;
        else if ("bottom_high".equals(pos) || "top_low".equals(pos)) frac = 0.115f;
        else frac = 0.045f; // "bottom" / "top" comfortable standard margin
        return Math.round(c.getResources().getDisplayMetrics().heightPixels * frac);
    }

    static int mainMargin(Context c, SharedPreferences prefs) {
        return marginFor(c, prefs.getString("main_pos", "bottom"));
    }

    static int subMargin(Context c, SharedPreferences prefs) {
        String subPos = prefs.getString("sub_pos", "follow");
        if ("follow".equals(subPos)) return mainMargin(c, prefs);
        return marginFor(c, subPos);
    }

    /** two: a second language belongs here. Its room is kept while it has nothing to say, so the main line stays put. */
    void set(String text, String under, boolean two) {
        if (mode == MODE_SUB_ONLY) {
            put(second, flat(under), GONE);
            return;
        }
        if (mode == MODE_MAIN_ONLY) {
            put(main, text, GONE);
            return;
        }
        put(main, two ? flat(text) : text, GONE);
        put(second, flat(under), two ? INVISIBLE : GONE);
    }

    private static void put(Outline v, String s, int empty) {
        if (!s.contentEquals(v.getText())) v.setText(s);
        v.setVisibility(s.isEmpty() ? empty : View.VISIBLE);
    }

    /** One line where it fits: with two languages every line counts. Two people talking stay on two lines. */
    static String flat(String s) {
        return s.matches("(?s)[-–—－‐].*\\n[-–—－‐].*") ? s : s.replace('\n', ' ');
    }
}
