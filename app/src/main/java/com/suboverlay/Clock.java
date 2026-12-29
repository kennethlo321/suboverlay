package com.suboverlay;

/**
 * Where the video really is. While playing, the Emby app reports a position that is steadily about a second old
 * (measured on a Fire TV against Emby's own subtitle: 0.9 to 1.16 s, also after a pause); at the moment of a pause it
 * reports a fresher one. So the second is added while playing, and a pause simply holds the time reached.
 */
final class Clock {
    static final long LATE = 1050;

    private boolean played, held;
    private long position, at, heldPosition, heldTime;
    private float speed;

    void reset() { played = held = false; }

    /** position was reported at time `at`; both clocks in ms. */
    long now(boolean moving, long position, long at, float speed, long clock) {
        if (moving) {
            played = true;
            held = false;
            this.position = position;
            this.at = at;
            this.speed = speed;
            return position + Math.round((clock - at) * speed) + LATE;
        }
        if (held && position == heldPosition) return heldTime;
        long reached = this.position + Math.round((at - this.at) * this.speed);
        boolean same = played && !held && Math.abs(reached - position) < 1500;   // else it was moved to another place
        held = true;
        heldPosition = position;
        return heldTime = same ? reached + LATE : position;
    }
}
