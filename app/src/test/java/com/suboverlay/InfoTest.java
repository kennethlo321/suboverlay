package com.suboverlay;

import static org.junit.Assert.*;

import android.content.SharedPreferences;
import java.lang.reflect.Proxy;
import java.util.HashMap;
import java.util.Map;
import org.junit.Test;

public class InfoTest {
    private final Map<String, Object> kept = new HashMap<>();
    private final SharedPreferences prefs = prefs();

    /** Just enough of one: strings. */
    private SharedPreferences prefs() {
        Object editor = Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[] {SharedPreferences.Editor.class}, (p, m, a) -> {
            if (m.getName().equals("putString")) kept.put((String) a[0], a[1]);
            if (m.getName().equals("remove")) kept.remove(a[0]);
            return m.getName().equals("apply") ? null : p;
        });
        return (SharedPreferences) Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[] {SharedPreferences.class}, (p, m, a) ->
                m.getName().equals("edit") ? editor : m.getName().equals("getString") ? kept.getOrDefault(a[0], a[1]) : null);
    }

    private static Info episode(String id, int index) {
        Info i = new Info();
        i.title = "E" + id;
        i.itemId = id;
        i.series = "show";
        i.audio = "kor";
        i.picked = index;
        i.sourceId = "v" + id;
        Emby.Subtitle t = new Emby.Subtitle();
        t.sourceId = "v" + id;
        t.index = index;
        t.language = "jpn";
        t.title = "Japanese";
        t.text = true;
        i.tracks.add(t);
        return i;
    }

    @Test public void comesBackAsItWas() throws Exception {
        Info ep = episode("1", 3);
        ep.year = 1994;
        ep.save(prefs);
        Info i = Info.read(prefs);
        assertEquals("E1", i.title);
        assertEquals("1", i.itemId);
        assertEquals("v1", i.sourceId);
        assertEquals(3, i.picked);
        assertEquals(1994, i.year);
        assertEquals("jpn", i.tracks.get(0).language);
        assertEquals(3, i.wanted(prefs).index);
    }

    @Test public void oneSavedBeforeVersionsWereStillReads() throws Exception {
        episode("1", 3).save(prefs);
        kept.put("info", ((String) kept.get("info")).replaceAll("\"version\":\"v1\",?", ""));
        assertEquals("", Info.read(prefs).sourceId);
    }

    @Test public void oldSavedInfoWithoutYearReadsAsZero() throws Exception {
        Info ep = episode("1", 3);
        ep.year = 2019;
        ep.save(prefs);
        org.json.JSONObject raw = new org.json.JSONObject((String) kept.get("info"));
        raw.remove("year");
        kept.put("info", raw.toString());
        Info read = Info.read(prefs);
        assertNotNull(read);
        assertEquals(0, read.year);
        assertEquals("1", read.itemId);
    }

    @Test public void nothingOrRubbishIsNoInfo() {
        assertNull(Info.read(prefs));
        kept.put("info", "{\"title\":");
        assertNull(Info.read(prefs));
    }

    @Test public void aChoiceGoesOnToTheNextEpisode() {
        Info one = episode("1", 3), two = episode("2", 4);
        one.own(prefs, one.tracks.get(0));
        assertEquals(4, two.own(prefs).index);
        two.series = "another";
        assertNull(two.own(prefs));
    }

    @Test public void theTitleIsSaidOnce() { assertEquals("a　b", Info.plain("a|b|a| |")); }
}
