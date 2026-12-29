package com.suboverlay;

import static org.junit.Assert.*;

import java.net.HttpURLConnection;
import java.net.URL;
import java.util.ArrayList;
import java.util.List;
import org.junit.Assume;
import org.junit.Test;

public class KeyPageTest {
    @Test public void onlyTurnsAwayWhatCannotBeAKey() {
        assertTrue(KeyPage.valid("AIzaTestTestTestTestTestTestTestTest_-1"));
        assertTrue(KeyPage.valid("AQ.Ab8testtesttesttesttest"));
        assertFalse(KeyPage.valid(""));
        assertFalse(KeyPage.valid("short"));
        assertFalse(KeyPage.valid("has a space in the middle of it"));
        assertFalse(KeyPage.valid("line\nbreak-line-break-line-break"));
    }

    @Test public void oddInputDoesNotEndThePage() throws Exception {
        List<String> got = new ArrayList<>();
        KeyPage page;
        try { page = new KeyPage(got::add); } catch (java.io.IOException noNetwork) { Assume.assumeNoException(noNetwork); return; }
        page.start();
        try {
            assertEquals(200, send(page.address(), "key=abc%ZZ"));
            assertEquals(200, send(page.address(), "key=AIzaTestTestTestTestTestTestTestTest_-1"));
            page.join(200);
            assertEquals(List.of("AIzaTestTestTestTestTestTestTestTest_-1"), got);
        } finally { page.close(); }
    }

    private static int send(String to, String form) throws Exception {
        HttpURLConnection c = (HttpURLConnection) new URL(to).openConnection();
        c.setConnectTimeout(3000);
        c.setReadTimeout(3000);
        c.setDoOutput(true);
        c.getOutputStream().write(form.getBytes("US-ASCII"));
        return c.getResponseCode();
    }
}
