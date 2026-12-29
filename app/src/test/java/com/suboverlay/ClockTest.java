package com.suboverlay;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

public class ClockTest {
    private final Clock c = new Clock();

    @Test public void addsTheMissingSecondWhilePlaying() {
        assertEquals(10000 + 500 + 1050, c.now(true, 10000, 1000, 1, 1500));
        assertEquals(10000 + 1000 + 1050, c.now(true, 10000, 1000, 2, 1500));
    }

    @Test public void pauseHoldsTheTimeReached() {
        c.now(true, 10000, 1000, 1, 1000);
        assertEquals(12000 + 1050, c.now(false, 12540, 3000, 0, 3000));
        assertEquals(12000 + 1050, c.now(false, 12540, 3000, 0, 60000));
        assertEquals(12000 + 1050, c.now(false, 12540, 9000, 0, 60000));     // the same pause, reported again
        assertEquals(12000 + 1050, c.now(true, 12000, 70000, 1, 70000));     // and playing goes on from there
    }

    @Test public void movingWhilePausedGoesToTheNewPlace() {
        c.now(true, 10000, 1000, 1, 1000);
        c.now(false, 12000, 3000, 0, 3000);
        assertEquals(500000, c.now(false, 500000, 4000, 0, 4000));
    }

    @Test public void startsPaused() {
        assertEquals(7000, c.now(false, 7000, 1000, 0, 5000));
        c.now(true, 10000, 1000, 1, 1000);
        c.reset();
        assertEquals(10000, c.now(false, 10000, 1000, 0, 1000));
    }
}
