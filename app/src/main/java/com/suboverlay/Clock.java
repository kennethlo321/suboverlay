package com.suboverlay;

/**
 * Where the video really is. While playing, the Emby app (com.mb.android) reports a position that is steadily about
 * a second old (measured on a Fire TV against Emby's own subtitle: 0.9 to 1.16 s, also after a pause); at the moment
 * of a pause it reports a fresher one. Other players do not have this lag and use a 0 ms offset.
 */
final class Clock {
    static final long LATE = 1050;
    static final String EMBY_PACKAGE = "com.mb.android";

    private long lateMs;
    private boolean played, held;
    private long position, at, heldPosition, heldTime;
    private float speed;

    Clock() { this(LATE); }

    Clock(long lateMs) { this.lateMs = Math.max(0L, lateMs); }

    static long lateMsForPackage(String pkg) {
        return EMBY_PACKAGE.equals(pkg) ? LATE : 0L;
    }

    synchronized long lateMs() { return lateMs; }

    synchronized void setLateMs(long ms) {
        long next = Math.max(0L, ms);
        if (next != lateMs) {
            lateMs = next;
            reset();
        }
    }

    synchronized void reset() { played = held = false; }

    /** position was reported at time `at`; both clocks in ms. */
    synchronized long now(boolean moving, long position, long at, float speed, long clock) {
        if (moving) {
            played = true;
            held = false;
            this.position = position;
            this.at = at;
            this.speed = speed;
            return position + Math.round((clock - at) * speed) + lateMs;
        }
        if (held && position == heldPosition) return heldTime;
        long reached = this.position + Math.round((at - this.at) * this.speed);
        boolean same = played && !held && Math.abs(reached - position) < 1500;   // else it was moved to another place
        held = true;
        heldPosition = position;
        return heldTime = same ? reached + lateMs : position;
    }
}
