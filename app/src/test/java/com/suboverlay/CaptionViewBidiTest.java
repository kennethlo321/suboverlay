package com.suboverlay;

import org.junit.Test;

import static org.junit.Assert.*;

/** Unit tests for per-paragraph RTL/BiDi subtitle formatting and settings preview lines. */
public class CaptionViewBidiTest {

    @Test
    public void detectsRtlParagraphsAcrossArabicHebrewPersianDigitsAndMixedEnglish() {
        assertTrue(CaptionView.isRtlParagraph("مرحبا بالعالم!"));
        assertTrue(CaptionView.isRtlParagraph("שלום עולם."));
        assertTrue(CaptionView.isRtlParagraph("پیش‌نمایش: زیرنویس با این اندازه نمایش داده می‌شود."));
        // Leading digits and punctuation
        assertTrue(CaptionView.isRtlParagraph("100% نجاح في عام 2026!"));
        assertTrue(CaptionView.isRtlParagraph("- أهلاً بك في الفيلم."));
        // Leading English brand/name in an RTL sentence must still resolve as RTL
        assertTrue(CaptionView.isRtlParagraph("Netflix يعرض هذا الفيلم اليوم."));
        assertTrue(CaptionView.isRtlParagraph("Google הוא מנוע חיפוש פופולרי."));

        // Pure LTR or LTR sentence quoting a single RTL word stays LTR
        assertFalse(CaptionView.isRtlParagraph("Hello world! 2026."));
        assertFalse(CaptionView.isRtlParagraph("He said مرحبا to everyone in the room."));
        assertFalse(CaptionView.isRtlParagraph("مرحبا means hello in Arabic."));
    }

    @Test
    public void formatBidiTextAppliesPerParagraphDirectionAndLeavesPureLtrUntouched() {
        // Pure LTR / CJK fast path: returned untouched (no RLM/LRM injected)
        String en = "Hello, world!\nHow are you?";
        assertEquals(en, CaptionView.formatBidiText(en));
        String zh = "字幕預覽：播放時會以此大小顯示";
        assertEquals(zh, CaptionView.formatBidiText(zh));

        // Pure RTL gets RLM prefix so trailing punctuation stays on visual left
        String ar = "مرحبا بالعالم!";
        assertEquals(CaptionView.RLM + ar, CaptionView.formatBidiText(ar));

        // Mixed-English RTL starting with Latin gets RLM prefix
        String mixedRtl = "Netflix يعرض هذا الفيلم.";
        assertEquals(CaptionView.RLM + mixedRtl, CaptionView.formatBidiText(mixedRtl));

        // Multi-line dialogue: each paragraph gets its own direction independently
        String multiMixed = "- مرحبا بالعالم.\n- Hello world!";
        assertEquals(CaptionView.RLM + "- مرحبا بالعالم.\n- Hello world!",
                CaptionView.formatBidiText(multiMixed));

        // Two-speaker Arabic dialogue: both lines get RLM prefix and flat() preserves the newline
        String arDialogue = "- مرحبا!\n- أهلاً بك!";
        assertEquals(arDialogue, CaptionView.flat(arDialogue));
        assertEquals(CaptionView.RLM + "- مرحبا!\n" + CaptionView.RLM + "- أهلاً بك!",
                CaptionView.formatBidiText(arDialogue));

        // LTR sentence starting with an RTL word gets LRM prefix so FIRST_STRONG stays LTR
        String ltrLeadingRtl = "مرحبا means hello in Arabic.";
        assertEquals(CaptionView.LRM + ltrLeadingRtl, CaptionView.formatBidiText(ltrLeadingRtl));
    }

    @Test
    public void settingsPreviewLinesSupportRtlLanguagesAndSerbianLatin() {
        String arPreview = MainActivity.previewLineFor("ar", "العربية");
        String hePreview = MainActivity.previewLineFor("he", "עברית");
        String faPreview = MainActivity.previewLineFor("fa", "فارسی");
        assertTrue(CaptionView.isRtlParagraph(arPreview));
        assertTrue(CaptionView.isRtlParagraph(hePreview));
        assertTrue(CaptionView.isRtlParagraph(faPreview));
        assertTrue(CaptionView.formatBidiText(arPreview).startsWith(String.valueOf(CaptionView.RLM)));
        assertTrue(CaptionView.formatBidiText(hePreview).startsWith(String.valueOf(CaptionView.RLM)));
        assertTrue(CaptionView.formatBidiText(faPreview).startsWith(String.valueOf(CaptionView.RLM)));

        // Serbian preview uses Latin script (no Cyrillic characters)
        String srPreview = MainActivity.previewLineFor("sr", "Srpski");
        assertFalse(srPreview.contains("Preview"));
        for (int i = 0; i < srPreview.length(); i++) {
            char c = srPreview.charAt(i);
            assertFalse("Serbian preview should use Latin script", c >= '\u0400' && c <= '\u04FF');
        }
    }
}
