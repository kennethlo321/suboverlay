package com.suboverlay;

import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.graphics.Point;
import android.graphics.Rect;
import android.os.Build;
import android.util.DisplayMetrics;
import android.view.Display;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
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
    private boolean secondAboveMain;

    CaptionView(Context c, SharedPreferences prefs, int mode) {
        super(c);
        this.mode = mode;
        Lang.preserveTextLocale(this);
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
        int hPad = horizontalPaddingFor(mode, width, height);
        setPadding(hPad, 0, hPad, 0);
        main = new Outline(c, mainPx, mainColorArgb);
        second = new Outline(c, subPx, subColorArgb);
        Locale uiLocale = Lang.uiLocale(c);
        Lang.applyTextLocale(main, uiLocale);
        Lang.applyTextLocale(second, uiLocale);
        if (mode == MODE_NOTICE) {
            addView(main, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT));
        } else {
            if (mode != MODE_SUB_ONLY) {
                addView(main, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT));
            }
            if (mode != MODE_MAIN_ONLY) {
                addView(second, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT));
            }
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

    /** Horizontal padding for overlay wrapping width based on window dimensions. */
    static int horizontalPaddingFor(int mode, int windowWidthPx, int windowHeightPx) {
        return mode == MODE_NOTICE
                ? noticeHorizontalPaddingPx(windowWidthPx, windowHeightPx)
                : Math.max(0, windowWidthPx / 10);
    }

    /** Extra top inset in portrait so a top-edge notice clears phone status bars / cutouts. */
    static int portraitTopSafeMarginPx(int screenWidthPx, int screenHeightPx) {
        return screenWidthPx < screenHeightPx ? Math.round(screenHeightPx * 0.045f) : 0;
    }

    static final int FIXED_LINES_PER_TRACK = 3;
    static final float FIXED_LINE_HEIGHT_MULT = 1.45f;
    static final float FIXED_HEIGHT_MAX_FRAC = 0.60f;

    /**
     * Pure decision for whether overlay windows should use a fixed height instead of WRAP_CONTENT.
     * TV devices (UI_MODE_TYPE_TELEVISION / Fire TV) and devices without a touchscreen use a fixed
     * height so multi-line cues never trigger unreliable WindowManager vertical repositioning.
     * Phones and tablets with touchscreens keep WRAP_CONTENT so large overlay windows never block
     * touch input on Android 12+.
     */
    static boolean shouldUseFixedOverlayHeight(boolean isTvMode, boolean hasTouchscreen) {
        return isTvMode || !hasTouchscreen;
    }

    static boolean useFixedOverlayHeight(Context c) {
        if (c == null) return false;
        boolean isTv = CaptionService.isTelevision(c);
        PackageManager pm = c.getPackageManager();
        boolean hasTouch = pm == null || pm.hasSystemFeature(PackageManager.FEATURE_TOUCHSCREEN);
        return shouldUseFixedOverlayHeight(isTv, hasTouch);
    }

    /**
     * On TV / non-touch devices, keep the overlay root View VISIBLE during playback and toggle
     * only inner text visibility so WindowManager never replays window enter animations per cue.
     * Touch devices (phones/tablets) keep toggling root View visibility so empty overlays never
     * intercept touch on Android 12+.
     */
    static boolean keepRootVisibleBetweenCues(boolean useFixedOverlayHeight) {
        return useFixedOverlayHeight;
    }

    static int rootVisibilityFor(boolean useFixedOverlayHeight, boolean contentVisible) {
        return keepRootVisibleBetweenCues(useFixedOverlayHeight)
                ? View.VISIBLE
                : (contentVisible ? View.VISIBLE : View.INVISIBLE);
    }

    /** Inner LinearLayout gravity matching window edge alignment (top -> TOP, bottom -> BOTTOM). */
    static int contentGravityFor(boolean top) {
        return Gravity.CENTER_HORIZONTAL | (top ? Gravity.TOP : Gravity.BOTTOM);
    }

    private static int blockHeightForLines(float textPx, int lines) {
        if (textPx <= 0f || lines <= 0) return 0;
        int edge = Math.round(textPx / 8f);
        int vPad = (edge / 2) * 2;
        return (int) Math.ceil(textPx * FIXED_LINE_HEIGHT_MULT * lines) + vPad;
    }

    /**
     * Pure fixed overlay window height calculator for TV / non-touch devices.
     * Fits 3 lines of main subtitle, plus 3 lines of secondary subtitle when bilingual in the same
     * window (MODE_BOTH with bilingual=true), capped at 60% of screen height.
     */
    static int fixedOverlayHeightPx(int mode, boolean bilingual, int screenWidthPx, int screenHeightPx,
                                    int mainScalePct, int subScalePct) {
        if (screenHeightPx <= 0) return 0;
        int raw;
        if (mode == MODE_NOTICE) {
            float noticePx = noticeTextSizePx(screenWidthPx, screenHeightPx);
            raw = blockHeightForLines(noticePx, FIXED_LINES_PER_TRACK);
        } else if (mode == MODE_SUB_ONLY) {
            float subPx = textSizePx(screenWidthPx, screenHeightPx, subScalePct, true);
            raw = blockHeightForLines(subPx, FIXED_LINES_PER_TRACK);
        } else {
            float mainPx = textSizePx(screenWidthPx, screenHeightPx, mainScalePct, false);
            raw = blockHeightForLines(mainPx, FIXED_LINES_PER_TRACK);
            if (mode == MODE_BOTH && bilingual) {
                float subPx = textSizePx(screenWidthPx, screenHeightPx, subScalePct, true);
                raw += blockHeightForLines(subPx, FIXED_LINES_PER_TRACK);
            }
        }
        int cap = Math.round(screenHeightPx * FIXED_HEIGHT_MAX_FRAC);
        return Math.max(1, Math.min(raw, Math.max(1, cap)));
    }

    /**
     * Pure growth-only decision when content overflows a fixed-height TV overlay window.
     * Returns a taller height (> currentHeightPx) bounded by availableHeightPx when requiredHeightPx
     * exceeds currentHeightPx; otherwise returns currentHeightPx (never shrinks for short cues).
     */
    static int nextFixedHeightOnOverflow(int currentHeightPx, int requiredHeightPx, int availableHeightPx) {
        int maxAllowed = Math.max(currentHeightPx, availableHeightPx);
        if (requiredHeightPx <= currentHeightPx) return currentHeightPx;
        int target = Math.min(requiredHeightPx, maxAllowed);
        return target > currentHeightPx ? target : currentHeightPx;
    }

    void setVerticalEdge(boolean top) {
        setGravity(contentGravityFor(top));
    }

    int measureRequiredHeightPx(int windowWidthPx) {
        if (windowWidthPx <= 0) return 0;
        int wSpec = MeasureSpec.makeMeasureSpec(windowWidthPx, MeasureSpec.EXACTLY);
        int hSpec = MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED);
        measure(wSpec, hSpec);
        return getMeasuredHeight();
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

    static String mainPos(SharedPreferences prefs) {
        String p = prefs.getString("main_pos", "bottom");
        return (p == null || p.isEmpty()) ? "bottom" : p;
    }

    static String subPos(SharedPreferences prefs) {
        String p = prefs.getString("sub_pos", "follow");
        return (p == null || p.isEmpty()) ? "follow" : p;
    }

    static boolean isTop(SharedPreferences prefs) {
        return isTopPos(mainPos(prefs));
    }

    static boolean isSubSplit(SharedPreferences prefs) {
        return !"follow".equals(subPos(prefs));
    }

    /** True only when main and secondary subtitles are placed on opposite vertical edges (top vs bottom). */
    static boolean isOppositeSideSplit(SharedPreferences prefs) {
        return isSubSplit(prefs) && isTop(prefs) != isSubTop(prefs);
    }

    static boolean isSubTop(SharedPreferences prefs) {
        return isTopPos(subPos(prefs));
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

    /** Updates per-line subtitle text locales (no-op when unchanged to avoid flicker). */
    void setTextLocales(Locale mainLocale, Locale subLocale) {
        if (mainLocale != null) Lang.applyTextLocale(main, mainLocale);
        if (subLocale != null) Lang.applyTextLocale(second, subLocale);
    }

    /** Updates status notice text locale (no-op when unchanged). */
    void setNoticeLocale(Locale locale) {
        if (locale != null) Lang.applyTextLocale(main, locale);
    }

    /** two: a second language belongs here. Its room is kept while it has nothing to say, so the main line stays put. */
    void set(String text, String under, boolean two) {
        main.setFillColor(mainColorArgb);
        if (mode == MODE_SUB_ONLY) {
            put(second, flat(under), GONE);
            invalidate();
            return;
        }
        if (mode == MODE_MAIN_ONLY) {
            put(main, text, GONE);
            invalidate();
            return;
        }
        put(main, two ? flat(text) : text, GONE);
        put(second, flat(under), two ? INVISIBLE : GONE);
        invalidate();
    }

    /**
     * Same-side bilingual setter when main and secondary share one window.
     * In follow mode, keeps the exact existing flattening and reserved secondary line behavior.
     * In same-side non-follow mode, hides empty blocks with GONE so the visible block sits at its exact margin.
     */
    void setSameSide(String text, String under, boolean followMode) {
        main.setFillColor(mainColorArgb);
        if (followMode) {
            put(main, flat(text), GONE);
            put(second, flat(under), INVISIBLE);
        } else {
            put(main, text, GONE);
            put(second, flat(under), GONE);
        }
        invalidate();
    }

    /** Reorders children in MODE_BOTH when user places secondary above main on the same edge. */
    void setSecondAboveMain(boolean secondAbove) {
        if (mode != MODE_BOTH || this.secondAboveMain == secondAbove) return;
        this.secondAboveMain = secondAbove;
        removeAllViews();
        if (secondAbove) {
            addView(second, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT));
            addView(main, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT));
        } else {
            addView(main, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT));
            addView(second, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT));
        }
    }

    /** Temporarily applies a proportional text shrink factor (1.0f restores user size). */
    void setTextScaleFactor(float scale) {
        main.setScaleFactor(scale);
        second.setScaleFactor(scale);
    }

    private int measureChildHeightPx(Outline child, int windowWidthPx) {
        if (windowWidthPx <= 0 || child.getVisibility() == GONE || child.getText().length() == 0) {
            return 0;
        }
        int contentW = Math.max(1, windowWidthPx - getPaddingLeft() - getPaddingRight());
        int wSpec = MeasureSpec.makeMeasureSpec(contentW, MeasureSpec.EXACTLY);
        int hSpec = MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED);
        child.measure(wSpec, hSpec);
        return child.getMeasuredHeight();
    }

    int measureMainHeightPx(int windowWidthPx) {
        return measureChildHeightPx(main, windowWidthPx);
    }

    int measureSubHeightPx(int windowWidthPx) {
        return measureChildHeightPx(second, windowWidthPx);
    }

    private static void setVerticalMargins(View child, int topMargin, int bottomMargin) {
        ViewGroup.LayoutParams raw = child.getLayoutParams();
        if (raw instanceof LayoutParams) {
            LayoutParams lp = (LayoutParams) raw;
            if (lp.topMargin != topMargin || lp.bottomMargin != bottomMargin) {
                lp.topMargin = topMargin;
                lp.bottomMargin = bottomMargin;
                child.setLayoutParams(lp);
            }
        }
    }

    void resetChildMargins() {
        setVerticalMargins(main, 0, 0);
        setVerticalMargins(second, 0, 0);
    }

    /** Positions main and secondary children inside one same-side window to match SubtitleLayout.Result. */
    void applySameSideLayout(SubtitleLayout.Result layout, int outerMarginPx, int screenHeightPx,
                             boolean mainTop, boolean secondAbove) {
        if (mode != MODE_BOTH) return;
        int mainTopM = 0, mainBotM = 0, subTopM = 0, subBotM = 0;
        if (mainTop) {
            int winTop = outerMarginPx;
            if (layout.mainPresent && layout.subPresent) {
                if (secondAbove) {
                    subTopM = Math.max(0, layout.subTopPx - winTop);
                    mainTopM = Math.max(0, layout.mainTopPx - layout.subBottomPx);
                } else {
                    mainTopM = Math.max(0, layout.mainTopPx - winTop);
                    subTopM = Math.max(0, layout.subTopPx - layout.mainBottomPx);
                }
            } else if (layout.mainPresent) {
                mainTopM = Math.max(0, layout.mainTopPx - winTop);
            } else if (layout.subPresent) {
                subTopM = Math.max(0, layout.subTopPx - winTop);
            }
        } else {
            int winBot = screenHeightPx - outerMarginPx;
            if (layout.mainPresent && layout.subPresent) {
                if (secondAbove) {
                    mainBotM = Math.max(0, winBot - layout.mainBottomPx);
                    subBotM = Math.max(0, layout.mainTopPx - layout.subBottomPx);
                } else {
                    subBotM = Math.max(0, winBot - layout.subBottomPx);
                    mainBotM = Math.max(0, layout.subTopPx - layout.mainBottomPx);
                }
            } else if (layout.mainPresent) {
                mainBotM = Math.max(0, winBot - layout.mainBottomPx);
            } else if (layout.subPresent) {
                subBotM = Math.max(0, winBot - layout.subBottomPx);
            }
        }
        setVerticalMargins(main, mainTopM, mainBotM);
        setVerticalMargins(second, subTopM, subBotM);
        invalidate();
    }

    /** Status or error notice: always white regardless of user subtitle color. */
    void setNotice(String text) {
        main.setFillColor(DEFAULT_MAIN_COLOR_INT);
        put(main, text == null ? "" : text, GONE);
        put(second, "", GONE);
        invalidate();
    }

    /** Clears and hides all inner text views so the root window is completely transparent with no stale pixels. */
    void clearContent() {
        put(main, "", GONE);
        put(second, "", GONE);
        invalidate();
    }

    /** Pure check: true when both the root view and at least one inner text line are visible. */
    static boolean hasVisibleContent(int rootVisibility, int mainVisibility, int secondVisibility) {
        return rootVisibility == View.VISIBLE
                && (mainVisibility == View.VISIBLE || secondVisibility == View.VISIBLE);
    }

    /** Pure child visibility for an inner Outline text view. */
    static int childVisibilityFor(boolean hasText, int emptyVisibility) {
        return hasText ? View.VISIBLE : emptyVisibility;
    }

    /** True when both the root view and at least one inner text line are currently visible. */
    boolean hasVisibleContent() {
        return hasVisibleContent(getVisibility(), main.getVisibility(), second.getVisibility());
    }

    /**
     * Applies per-cue overlay visibility: on TV / non-touch devices, keeps the root View VISIBLE
     * and clears inner text when hidden; on touch devices, toggles root View visibility directly.
     */
    void setOverlayVisible(boolean visible, boolean keepRootVisible) {
        if (!visible && keepRootVisible) {
            clearContent();
        }
        int targetRootVis = rootVisibilityFor(keepRootVisible, visible);
        if (getVisibility() != targetRootVis) {
            setVisibility(targetRootVis);
        }
    }

    static final char LRM = '\u200E';
    static final char RLM = '\u200F';

    /** True when the string contains any strong right-to-left character (Arabic, Hebrew, Persian, etc.). */
    static boolean containsRtl(String s) {
        if (s == null || s.isEmpty()) return false;
        for (int i = 0; i < s.length(); i++) {
            byte dir = Character.getDirectionality(s.charAt(i));
            if (dir == Character.DIRECTIONALITY_RIGHT_TO_LEFT
                    || dir == Character.DIRECTIONALITY_RIGHT_TO_LEFT_ARABIC) {
                return true;
            }
        }
        return false;
    }

    /**
     * Determines whether a single paragraph should have RTL base direction based on its content.
     * Compares RTL vs LTR word counts first (so an RTL sentence with an English name/term stays RTL),
     * breaking ties by strong character count, then first strong character.
     */
    static boolean isRtlParagraph(String line) {
        if (line == null || line.isEmpty()) return false;
        int rtlWords = 0, ltrWords = 0;
        int rtlChars = 0, ltrChars = 0;
        int firstStrong = 0;
        int wordDir = 0;

        for (int i = 0; i < line.length(); i++) {
            char ch = line.charAt(i);
            byte dir = Character.getDirectionality(ch);
            boolean isRtl = dir == Character.DIRECTIONALITY_RIGHT_TO_LEFT
                    || dir == Character.DIRECTIONALITY_RIGHT_TO_LEFT_ARABIC;
            boolean isLtr = dir == Character.DIRECTIONALITY_LEFT_TO_RIGHT;
            if (isRtl && ch != RLM) {
                rtlChars++;
                if (firstStrong == 0) firstStrong = -1;
                if (wordDir != -1) {
                    rtlWords++;
                    wordDir = -1;
                }
            } else if (isLtr && ch != LRM) {
                ltrChars++;
                if (firstStrong == 0) firstStrong = 1;
                if (wordDir != 1) {
                    ltrWords++;
                    wordDir = 1;
                }
            } else if (dir != Character.DIRECTIONALITY_NONSPACING_MARK
                    && !Character.isLetterOrDigit(ch)
                    && ch != '\u200C' && ch != '\u200D' && ch != '\'' && ch != '\u2019') {
                wordDir = 0;
            }
        }
        if (rtlChars == 0) return false;
        if (ltrChars == 0) return true;
        if (rtlWords != ltrWords) return rtlWords > ltrWords;
        if (rtlChars != ltrChars) return rtlChars > ltrChars;
        return firstStrong < 0;
    }

    /**
     * Applies per-paragraph BiDi base direction marks (RLM/LRM) based on each paragraph's content
     * so TEXT_DIRECTION_FIRST_STRONG renders sentence-end punctuation, digits, mixed English, and
     * multi-line RTL cues accurately without changing app UI layout direction.
     */
    static String formatBidiText(String s) {
        if (s == null || s.isEmpty() || !containsRtl(s)) return s == null ? "" : s;
        String[] lines = s.split("\n", -1);
        StringBuilder sb = new StringBuilder(s.length() + lines.length);
        for (int i = 0; i < lines.length; i++) {
            if (i > 0) sb.append('\n');
            String line = lines[i];
            if (line.isEmpty()) continue;
            if (isRtlParagraph(line)) {
                if (line.charAt(0) != RLM) sb.append(RLM);
                sb.append(line);
            } else {
                if (firstStrongDir(line) < 0 && line.charAt(0) != LRM) sb.append(LRM);
                sb.append(line);
            }
        }
        return sb.toString();
    }

    private static int firstStrongDir(String line) {
        for (int i = 0; i < line.length(); i++) {
            char ch = line.charAt(i);
            byte dir = Character.getDirectionality(ch);
            if (dir == Character.DIRECTIONALITY_RIGHT_TO_LEFT
                    || dir == Character.DIRECTIONALITY_RIGHT_TO_LEFT_ARABIC) return -1;
            if (dir == Character.DIRECTIONALITY_LEFT_TO_RIGHT) return 1;
        }
        return 0;
    }

    static void put(Outline v, String s, int empty) {
        String formatted = formatBidiText(s);
        if (!formatted.contentEquals(v.getText())) v.setText(formatted);
        v.setVisibility(childVisibilityFor(!s.isEmpty(), empty));
    }

    /** One line where it fits: with two languages every line counts. Two people talking stay on two lines. */
    static String flat(String s) {
        return s.matches("(?s)[-–—－‐].*\\n[-–—－‐].*") ? s : s.replace('\n', ' ');
    }
}
