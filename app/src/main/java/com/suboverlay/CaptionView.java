package com.suboverlay;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Point;
import android.graphics.Rect;
import android.os.Build;
import android.util.DisplayMetrics;
import android.view.Display;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.widget.LinearLayout;
import java.util.Locale;

/** The subtitle as it looks on screen: supports combined or independent top/bottom split overlays at 6 vertical heights. */
final class CaptionView extends LinearLayout {
    static final int MODE_BOTH = 0;
    static final int MODE_MAIN_ONLY = 1;
    static final int MODE_SUB_ONLY = 2;
    static final int MODE_NOTICE = 3;

    static final int SCALE_MIN = 50;
    static final int SCALE_MAX = 200;
    static final int SCALE_STEP = 5;
    static final int SCALE_DEFAULT = 100;
    static final float BASE_FRAC = 0.048f;
    static final float SUB_MULT = 0.85f;

    static final String PREF_MAIN_SCALE = "main_scale";
    static final String PREF_SUB_SCALE = "sub_scale";
    static final String PREF_MAIN_COLOR = "main_color";
    static final String PREF_SUB_COLOR = "sub_color";

    static final int DEFAULT_MAIN_COLOR_INT = 0xFFFFFFFF;
    static final int DEFAULT_SUB_COLOR_INT = 0xFFDDE3E8;

    static final String[] COLOR_HEXES = {
            "FFFFFF", "DDE3E8", "FFE14D", "FFF3B0", "FFB347", "FF9EC4",
            "FF8A80", "9BE58A", "7FE7D0", "7CC8FF", "C7A6FF", "E8C36A"
    };
    static final int[] COLOR_INTS = {
            0xFFFFFFFF, 0xFFDDE3E8, 0xFFFFE14D, 0xFFFFF3B0, 0xFFFFB347, 0xFFFF9EC4,
            0xFFFF8A80, 0xFF9BE58A, 0xFF7FE7D0, 0xFF7CC8FF, 0xFFC7A6FF, 0xFFE8C36A
    };

    private final int mode;
    private final int mainColorArgb;
    private final Outline main, second;

    CaptionView(Context c, SharedPreferences prefs, int mode) {
        super(c);
        this.mode = mode;
        setOrientation(VERTICAL);
        setGravity(Gravity.CENTER_HORIZONTAL);
        int[] screen = realScreenSize(c);
        int width = screen[0];
        int height = screen[1];
        float mainPx = mode == MODE_NOTICE
                ? noticeTextSizePx(width, height)
                : textSizePx(width, height, mainScale(prefs), false);
        float subPx = textSizePx(width, height, subScale(prefs), true);
        mainColorArgb = mode == MODE_NOTICE ? DEFAULT_MAIN_COLOR_INT : mainColor(prefs);
        int subColorArgb = subColor(prefs);
        int hPad = mode == MODE_NOTICE ? noticeHorizontalPaddingPx(width, height) : width / 10;
        setPadding(hPad, 0, hPad, 0);
        main = new Outline(c, mainPx, mainColorArgb);
        second = new Outline(c, subPx, subColorArgb);
        if (mode == MODE_NOTICE) {
            main.setSingleLine(false);
            main.setMaxLines(Integer.MAX_VALUE);
            main.setEllipsize(null);
            main.setHorizontallyScrolling(false);
            addView(main, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT));
        } else {
            if (mode != MODE_SUB_ONLY) addView(main);
            if (mode != MODE_MAIN_ONLY) addView(second);
        }
    }

    /** Clamps a subtitle scale percentage to [50, 200]. */
    static int clampScale(int pct) {
        return Math.max(SCALE_MIN, Math.min(SCALE_MAX, pct));
    }

    /** Converts legacy 4-tier size codes ("s", "m", "l", "xl") to percentage scale. */
    static int legacySizeToScale(String code) {
        if (code == null) return SCALE_DEFAULT;
        switch (code) {
            case "s": return 80;
            case "l": return 120;
            case "xl": return 145;
            default: return 100;
        }
    }

    /**
     * Pure main subtitle scale resolver.
     * Priority: main_scale -> main_size -> size -> 100%.
     */
    static int resolveMainScale(Integer savedMainScale, String legacyMainSize, String legacySize) {
        if (savedMainScale != null) return clampScale(savedMainScale);
        if (legacyMainSize != null && !legacyMainSize.isEmpty()) return legacySizeToScale(legacyMainSize);
        if (legacySize != null && !legacySize.isEmpty()) return legacySizeToScale(legacySize);
        return SCALE_DEFAULT;
    }

    /**
     * Pure secondary subtitle scale resolver.
     * Priority: sub_scale -> sub_size -> resolved main scale.
     */
    static int resolveSubScale(Integer savedSubScale, String legacySubSize, int resolvedMainScale) {
        if (savedSubScale != null) return clampScale(savedSubScale);
        if (legacySubSize != null && !legacySubSize.isEmpty()) return legacySizeToScale(legacySubSize);
        return clampScale(resolvedMainScale);
    }

    static int mainScale(SharedPreferences prefs) {
        Integer saved = prefs.contains(PREF_MAIN_SCALE) ? prefs.getInt(PREF_MAIN_SCALE, SCALE_DEFAULT) : null;
        return resolveMainScale(saved, prefs.getString("main_size", null), prefs.getString("size", null));
    }

    static int subScale(SharedPreferences prefs) {
        Integer saved = prefs.contains(PREF_SUB_SCALE) ? prefs.getInt(PREF_SUB_SCALE, SCALE_DEFAULT) : null;
        return resolveSubScale(saved, prefs.getString("sub_size", null), mainScale(prefs));
    }

    /**
     * Computes subtitle text size in pixels from the shorter edge of the full screen so landscape TV,
     * landscape phone, and portrait phone render at a consistent physical size without overflowing at 200%.
     */
    static float textSizePx(int screenWidthPx, int screenHeightPx, int scalePct, boolean secondary) {
        int shortEdge = Math.min(screenWidthPx, screenHeightPx);
        float px = shortEdge * BASE_FRAC * (clampScale(scalePct) / 100f);
        return secondary ? px * SUB_MULT : px;
    }

    /** Status notice font size: slightly more compact in portrait so long languages wrap comfortably without clipping. */
    static float noticeTextSizePx(int screenWidthPx, int screenHeightPx) {
        int scale = screenWidthPx < screenHeightPx ? 65 : 75;
        return textSizePx(screenWidthPx, screenHeightPx, scale, true);
    }

    /** Status notice horizontal padding: slightly narrower in portrait to maximize wrapping width. */
    static int noticeHorizontalPaddingPx(int screenWidthPx, int screenHeightPx) {
        return screenWidthPx < screenHeightPx ? Math.max(0, screenWidthPx / 16) : Math.max(0, screenWidthPx / 10);
    }

    /** Extra top inset in portrait so a top-edge notice clears phone status bars / cutouts. */
    static int portraitTopSafeMarginPx(int screenWidthPx, int screenHeightPx) {
        return screenWidthPx < screenHeightPx ? Math.round(screenHeightPx * 0.045f) : 0;
    }

    /** Returns the index in COLOR_HEXES for the given hex string, or -1 if unrecognized. */
    static int colorIndex(String hex) {
        if (hex == null) return -1;
        String norm = hex.trim().toUpperCase(Locale.ROOT);
        if (norm.startsWith("#")) norm = norm.substring(1);
        for (int i = 0; i < COLOR_HEXES.length; i++) {
            if (COLOR_HEXES[i].equals(norm)) return i;
        }
        return -1;
    }

    static int resolveColor(String hex, int defaultArgb) {
        int idx = colorIndex(hex);
        return idx >= 0 ? COLOR_INTS[idx] : defaultArgb;
    }

    static int mainColor(SharedPreferences prefs) {
        return resolveColor(prefs.getString(PREF_MAIN_COLOR, null), DEFAULT_MAIN_COLOR_INT);
    }

    static int subColor(SharedPreferences prefs) {
        return resolveColor(prefs.getString(PREF_SUB_COLOR, null), DEFAULT_SUB_COLOR_INT);
    }

    static int mainColorIndex(SharedPreferences prefs) {
        int idx = colorIndex(prefs.getString(PREF_MAIN_COLOR, null));
        return idx >= 0 ? idx : 0;
    }

    static int subColorIndex(SharedPreferences prefs) {
        int idx = colorIndex(prefs.getString(PREF_SUB_COLOR, null));
        return idx >= 0 ? idx : 1;
    }

    /** Full physical screen size in pixels, unaffected by split-screen window bounds. */
    @SuppressWarnings("deprecation")
    static int[] realScreenSize(Context c) {
        WindowManager wm = c.getSystemService(WindowManager.class);
        if (wm != null) {
            if (Build.VERSION.SDK_INT >= 30) {
                Rect b = wm.getMaximumWindowMetrics().getBounds();
                if (b.width() > 0 && b.height() > 0) return new int[] { b.width(), b.height() };
            } else {
                Display d = wm.getDefaultDisplay();
                if (d != null) {
                    Point pt = new Point();
                    d.getRealSize(pt);
                    if (pt.x > 0 && pt.y > 0) return new int[] { pt.x, pt.y };
                }
            }
        }
        DisplayMetrics dm = c.getResources().getDisplayMetrics();
        return new int[] { dm.widthPixels, dm.heightPixels };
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

    /** Vertical margin in px from top or bottom edge for a given position preset (uses full screen height). */
    static int marginFor(Context c, String pos) {
        float frac;
        if ("bottom_edge".equals(pos) || "top_edge".equals(pos)) frac = 0.008f;
        else if ("bottom_high".equals(pos) || "top_low".equals(pos)) frac = 0.115f;
        else frac = 0.045f; // "bottom" / "top" comfortable standard margin
        return Math.round(realScreenSize(c)[1] * frac);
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
        main.setFillColor(mainColorArgb);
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

    /** Status or error notice: always white regardless of user subtitle color. */
    void setNotice(String text) {
        main.setFillColor(DEFAULT_MAIN_COLOR_INT);
        put(main, text == null ? "" : text, GONE);
        put(second, "", GONE);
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
