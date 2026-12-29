package com.simorgh.ui.llmchat

import java.io.StringReader
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ReadTextUpToTest {

    @Test
    fun readTextUpTo_shorterThanLimit_returnsWholeText() {
        assertEquals(
            "hello",
            readTextUpTo(StringReader("hello"), maxChars = 10),
        )
    }

    @Test
    fun readTextUpTo_exactlyAtLimit_returnsWholeText() {
        assertEquals(
            "hello",
            readTextUpTo(StringReader("hello"), maxChars = 5),
        )
    }

    @Test
    fun readTextUpTo_oneCharacterOverLimit_returnsNull() {
        assertNull(
            readTextUpTo(StringReader("hello!"), maxChars = 5),
        )
    }

    @Test
    fun readTextUpTo_emptyText_returnsEmptyString() {
        assertEquals(
            "",
            readTextUpTo(StringReader(""), maxChars = 5),
        )
    }

    @Test
    fun readTextUpTo_zeroLimit_emptyTextReturnsEmptyString() {
        assertEquals(
            "",
            readTextUpTo(StringReader(""), maxChars = 0),
        )
    }

    @Test
    fun readTextUpTo_zeroLimit_anyCharacterReturnsNull() {
        assertNull(
            readTextUpTo(StringReader("a"), maxChars = 0),
        )
    }
}
