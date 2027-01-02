package com.suboverlay;

/**
 * Pure deterministic D-pad navigation & active-indicator state machine for all two-pane TV/wide
 * pages (Platforms / Other Players, AI API, Online Subtitle API Keys).
 *
 * Designed with zero Android dependencies so every ordering, repeat-key, rebuilding, sign-out,
 * and indicator rule can be exhaustively verified in JVM unit tests.
 */
final class TwoPaneFocusNav {
    /** Delay before rebuilding the right pane while rapidly scrolling left-column cards. */
    static final long RIGHT_PANE_DEBOUNCE_MS = 120L;

    enum Zone { HELP, LEFT_CARD, SIGN_OUT, RIGHT_ITEM, BACK }
    enum Key { UP, DOWN, LEFT, RIGHT, CONFIRM }

    static final class State {
        final Zone zone;
        final int index;
        final int leftCount;
        final int selectedLeft;
        final int rightCount;
        final boolean hasHelp;
        final boolean currentRowHasSignOut;
        final boolean rightRebuilding;

        State(Zone zone, int index, int leftCount, int selectedLeft, int rightCount,
              boolean hasHelp, boolean currentRowHasSignOut, boolean rightRebuilding) {
            this.zone = zone;
            this.index = index;
            this.leftCount = Math.max(0, leftCount);
            this.selectedLeft = selectedLeft;
            this.rightCount = Math.max(0, rightCount);
            this.hasHelp = hasHelp;
            this.currentRowHasSignOut = currentRowHasSignOut;
            this.rightRebuilding = rightRebuilding;
        }
    }

    static final class Decision {
        final Zone targetZone;
        final int targetIndex;
        final boolean flushRightBeforeFocus;
        final boolean consume;

        Decision(Zone targetZone, int targetIndex, boolean flushRightBeforeFocus, boolean consume) {
            this.targetZone = targetZone;
            this.targetIndex = targetIndex;
            this.flushRightBeforeFocus = flushRightBeforeFocus;
            this.consume = consume;
        }
    }

    private TwoPaneFocusNav() {}

    static int clampIndex(int idx, int count) {
        if (count <= 0) return 0;
        if (idx < 0) return 0;
        if (idx >= count) return count - 1;
        return idx;
    }

    /**
     * Only show the 3dp left white vertical bar on the active left card when focus is inside the
     * right pane. When focus is on "?", "Back", "Sign Out", or a left card itself, no bar is shown.
     */
    static boolean shouldShowLeftActiveBar(Zone focusedZone) {
        return focusedZone == Zone.RIGHT_ITEM;
    }

    /**
     * In the two-column help dialog, only show the 3dp left white vertical bar on the active
     * question row when focus moves to the "Close" button.
     */
    static boolean shouldShowHelpQuestionBar(boolean closeFocused) {
        return closeFocused;
    }

    /**
     * Computes the exact focus target for a single D-pad key press (including repeat presses).
     * Never delegates to Android's geometric focus search: every handled direction returns
     * {@code consume == true}.
     */
    static Decision decide(State s, Key key) {
        if (s == null || key == null) {
            return new Decision(Zone.LEFT_CARD, 0, false, false);
        }
        int safeSelected = clampIndex(s.selectedLeft, s.leftCount);

        switch (s.zone) {
            case HELP:
                switch (key) {
                    case DOWN:
                        if (s.leftCount > 0) return new Decision(Zone.LEFT_CARD, 0, false, true);
                        return new Decision(Zone.BACK, 0, false, true);
                    case UP:
                    case LEFT:
                    case RIGHT:
                        return new Decision(Zone.HELP, 0, false, true);
                    case CONFIRM:
                        return new Decision(Zone.HELP, 0, false, false);
                }
                break;

            case LEFT_CARD: {
                int i = clampIndex(s.index, s.leftCount);
                switch (key) {
                    case UP:
                        if (i > 0) return new Decision(Zone.LEFT_CARD, i - 1, false, true);
                        if (s.hasHelp) return new Decision(Zone.HELP, 0, false, true);
                        return new Decision(Zone.LEFT_CARD, 0, false, true);
                    case DOWN:
                        if (i + 1 < s.leftCount) return new Decision(Zone.LEFT_CARD, i + 1, false, true);
                        return new Decision(Zone.BACK, 0, false, true);
                    case LEFT:
                        return new Decision(Zone.LEFT_CARD, i, false, true);
                    case RIGHT:
                        if (s.currentRowHasSignOut) {
                            return new Decision(Zone.SIGN_OUT, i, false, true);
                        }
                        if (s.rightRebuilding) {
                            return new Decision(Zone.LEFT_CARD, i, false, true);
                        }
                        return new Decision(Zone.RIGHT_ITEM, 0, true, true);
                    case CONFIRM:
                        if (s.rightRebuilding) {
                            return new Decision(Zone.LEFT_CARD, i, false, true);
                        }
                        return new Decision(Zone.RIGHT_ITEM, 0, true, true);
                }
                break;
            }

            case SIGN_OUT: {
                int i = clampIndex(s.index, s.leftCount);
                switch (key) {
                    case UP:
                        if (i > 0) return new Decision(Zone.LEFT_CARD, i - 1, false, true);
                        if (s.hasHelp) return new Decision(Zone.HELP, 0, false, true);
                        return new Decision(Zone.LEFT_CARD, 0, false, true);
                    case DOWN:
                        if (i + 1 < s.leftCount) return new Decision(Zone.LEFT_CARD, i + 1, false, true);
                        return new Decision(Zone.BACK, 0, false, true);
                    case LEFT:
                        return new Decision(Zone.LEFT_CARD, i, false, true);
                    case RIGHT:
                        if (s.rightRebuilding) {
                            return new Decision(Zone.SIGN_OUT, i, false, true);
                        }
                        return new Decision(Zone.RIGHT_ITEM, 0, true, true);
                    case CONFIRM:
                        return new Decision(Zone.SIGN_OUT, i, false, false);
                }
                break;
            }

            case RIGHT_ITEM: {
                int r = clampIndex(s.index, s.rightCount);
                if (s.rightRebuilding) {
                    if (key == Key.LEFT && s.leftCount > 0) {
                        return new Decision(Zone.LEFT_CARD, safeSelected, false, true);
                    }
                    return new Decision(Zone.RIGHT_ITEM, r, false, true);
                }
                switch (key) {
                    case UP:
                        if (r > 0) return new Decision(Zone.RIGHT_ITEM, r - 1, false, true);
                        return new Decision(Zone.RIGHT_ITEM, 0, false, true);
                    case DOWN:
                        if (r + 1 < s.rightCount) return new Decision(Zone.RIGHT_ITEM, r + 1, false, true);
                        return new Decision(Zone.BACK, 0, false, true);
                    case LEFT:
                        if (s.leftCount > 0) return new Decision(Zone.LEFT_CARD, safeSelected, false, true);
                        return new Decision(Zone.RIGHT_ITEM, r, false, true);
                    case RIGHT:
                        return new Decision(Zone.RIGHT_ITEM, r, false, true);
                    case CONFIRM:
                        return new Decision(Zone.RIGHT_ITEM, r, false, false);
                }
                break;
            }

            case BACK:
                switch (key) {
                    case UP:
                        if (s.leftCount > 0) return new Decision(Zone.LEFT_CARD, safeSelected, false, true);
                        if (s.hasHelp) return new Decision(Zone.HELP, 0, false, true);
                        return new Decision(Zone.BACK, 0, false, true);
                    case DOWN:
                    case LEFT:
                    case RIGHT:
                        return new Decision(Zone.BACK, 0, false, true);
                    case CONFIRM:
                        return new Decision(Zone.BACK, 0, false, false);
                }
                break;
        }
        return new Decision(s.zone, s.index, false, false);
    }
}
