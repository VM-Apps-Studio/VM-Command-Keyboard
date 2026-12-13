package com.kaushal.commandkeyboard.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RulesTest {
    @Test fun validation() {
        assertTrue(ValidationError.TITLE_EMPTY in ItemValidator.validate(" ", "x", "", "", 1, true))
        assertTrue(ValidationError.CONTENT_EMPTY in ItemValidator.validate("t", "  \n", "", "", 1, true))
        assertTrue(ValidationError.CONTENT_TOO_LONG in ItemValidator.validate("t", "a".repeat(20_001), "", "", 1, true))
        assertTrue(ItemValidator.validate("t", "a".repeat(20_000), "", "", 1, true).isEmpty())
        assertTrue(ValidationError.CATEGORY_INACTIVE in ItemValidator.validate("t", "x", "", "", 1, false))
        assertTrue(ValidationError.CATEGORY_MISSING in ItemValidator.validate("t", "x", "", "", null, null))
    }

    @Test fun unicodeSafeCount() {
        assertEquals(2, "😀😀".charCount())
        assertEquals(6, "नमस्ते".charCount())
        val emoji = "😀".repeat(20_000)
        assertTrue(ItemValidator.validate("t", emoji, "", "", 1, true).isEmpty())
        assertEquals("😀", "😀😀".takeChars(1))
    }

    @Test fun duplicateDetection() {
        val existing = listOf(1L to "git status\r\n", 2L to "other")
        assertEquals(1L, DuplicateDetector.findDuplicate("  git status\n", existing, null))
        assertNull(DuplicateDetector.findDuplicate("git status", existing, 1L))
        assertNull(DuplicateDetector.findDuplicate("git  status", existing, null))
    }

    @Test fun multilineModes() {
        val t = "line1\r\nline2  \n\nline3"
        assertEquals(t, InsertTextBuilder.apply(t, MultilineMode.AS_SAVED))
        assertEquals("line1 line2 line3", InsertTextBuilder.apply(t, MultilineMode.SINGLE_LINE))
        assertTrue(InsertTextBuilder.isMultiline(t))
    }
}
