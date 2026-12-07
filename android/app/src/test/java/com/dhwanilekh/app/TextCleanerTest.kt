package com.dhwanilekh.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TextCleanerTest {

    @Test
    fun emptyAndWhitespaceReturnEmpty() {
        assertEquals("", TextCleaner.clean(""))
        assertEquals("", TextCleaner.clean("   "))
        assertEquals("", TextCleaner.clean(null))
    }

    @Test
    fun spokenPunctuationReplacement() {
        val result = TextCleaner.clean("hello comma how are you question mark")
        assertEquals("Hello, how are you?", result)
    }

    @Test
    fun spokenFullStopAndPeriod() {
        val result = TextCleaner.clean("this is sentence one full stop this is sentence two period")
        assertEquals("This is sentence one. This is sentence two.", result)
    }

    @Test
    fun spokenNewlineCapitalizesNextLine() {
        val result = TextCleaner.clean("dear team comma new line please review this report period")
        assertTrue(result.startsWith("Dear team,\nPlease"))
        assertEquals("Dear team,\nPlease review this report.", result)
    }

    @Test
    fun preservesExistingPunctuation() {
        assertEquals("Is this already punctuated?", TextCleaner.clean("Is this already punctuated?"))
    }
}
