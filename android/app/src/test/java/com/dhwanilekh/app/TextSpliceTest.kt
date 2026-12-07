package com.dhwanilekh.app

import org.junit.Assert.assertEquals
import org.junit.Test

class TextSpliceTest {

    @Test
    fun insertsIntoEmptyField() {
        val (text, cursor) = DhwaniLekhAccessibilityService.buildSplicedText("", 0, 0, "Hello world.")
        assertEquals("Hello world.", text)
        assertEquals(12, cursor)
    }

    @Test
    fun appendsWithLeadingSpaceWhenCursorFollowsWord() {
        val (text, cursor) = DhwaniLekhAccessibilityService.buildSplicedText("Hi", 2, 2, "there.")
        assertEquals("Hi there.", text)
        assertEquals(9, cursor)
    }

    @Test
    fun insertsAtMiddleCursorWithoutExtraSpaceAfterSpace() {
        val (text, cursor) = DhwaniLekhAccessibilityService.buildSplicedText("Hello world", 6, 6, "big ")
        assertEquals("Hello big world", text)
        assertEquals(10, cursor)
    }

    @Test
    fun replacesSelectedRange() {
        val (text, cursor) = DhwaniLekhAccessibilityService.buildSplicedText("Hello old world", 6, 9, "new")
        assertEquals("Hello new world", text)
        assertEquals(9, cursor)
    }
}
