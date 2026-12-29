package com.suboverlay;

import static org.junit.Assert.*;

import java.util.ArrayList;
import java.util.List;
import org.junit.Test;

public class PickTest {
    private final List<Emby.Subtitle> all = new ArrayList<>();

    private Emby.Subtitle add(String language, String title) {
        Emby.Subtitle t = new Emby.Subtitle();
        t.language = language;
        t.title = title;
        t.sourceId = "s";
        t.index = all.size();
        t.text = true;
        t.forced = title.contains("Forced");
        all.add(t);
        return t;
    }

    @Test public void takesTheLanguageThatIsSpoken() {
        Emby.Subtitle ko = add("kor", "Korean"), ja = add("jpn", "Japanese"), en = add("eng", "English");
        assertSame(en, Pick.choose(all, "eng", null).other);
        assertSame(ko, Pick.choose(all, "kor", null).other);
        assertSame(ja, Pick.choose(all, "jpn", null).other);
        assertSame(en, Pick.choose(all, "tha", null).other);
        assertSame(en, Pick.choose(all, "kor", null).english);
        assertNull(Pick.choose(all, "kor", null).chinese);
    }

    @Test public void forcedComesLast() {
        Emby.Subtitle forced = add("eng", "English Forced"), ko = add("kor", "Korean");
        assertSame(ko, Pick.choose(all, "eng", null).other);
        assertNull(Pick.choose(all, "eng", null).english);
        all.remove(ko);
        assertSame(forced, Pick.choose(all, "eng", null).other);
    }

    @Test public void plainBeforeHardOfHearing() {
        add("eng", "English SDH");
        Emby.Subtitle en = add("eng", "English");
        assertSame(en, Pick.choose(all, "eng", null).other);
    }

    @Test public void chineseIsReadyMadeAndTraditionalFirst() {
        add("chi", "Chinese Simplified");
        Emby.Subtitle hant = add("zh-TW", "Chinese Traditional"), ko = add("kor", "Korean");
        Pick p = Pick.choose(all, "kor", null);
        assertSame(hant, p.chinese);
        assertSame(ko, p.other);
        assertSame(hant, p.used("zh"));
        assertSame(ko, p.used("src"));
    }

    @Test public void whatIsAskedForWins() {
        Emby.Subtitle zh = add("chi", "Chinese"), ko = add("kor", "Korean"), ja = add("jpn", "Japanese");
        Pick p = Pick.choose(all, "kor", ja);
        assertSame(ja, p.other);
        assertNull(p.chinese);
        assertSame(zh, Pick.choose(all, "kor", zh).chinese);
        assertSame(ko, Pick.choose(all, "kor", zh).other);
    }

    @Test public void picturesAreNoUse() {
        add("kor", "Korean").text = false;
        assertNull(Pick.choose(all, "kor", null).other);
    }

    @Test public void theNextEpisodeKeepsTheChoice() {
        add("kor", "Korean");
        add("jpn", "Japanese Forced");
        Emby.Subtitle ja = add("jpn", "Japanese");
        assertSame(ja, Pick.again(all, false, "old", 7, "jpn", "Japanese"));
        assertSame(ja, Pick.again(all, false, "old", 7, "ja", "Japanese (ASS)"));
        assertNull(Pick.again(all, false, "old", 7, "eng", "English"));
        assertSame(all.get(1), Pick.again(all, true, "s", 1, "jpn", ""));
        assertNull(Pick.again(all, true, "s", 9, "jpn", ""));
    }
}
