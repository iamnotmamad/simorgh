package com.simorgh.customtasks.agentchat

import java.io.IOException
import java.io.StringReader
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class ReadTextBoundedTest {

    @Test
    fun readTextBounded_emptyText_returnsEmptyString() {
        assertEquals("", readTextBounded(StringReader(""), maxChars = 10))
    }

    @Test
    fun readTextBounded_textBelowLimit_returnsFullText() {
        assertEquals(
            "hello",
            readTextBounded(StringReader("hello"), maxChars = 10),
        )
    }

    @Test
    fun readTextBounded_textExactlyAtLimit_returnsFullText() {
        assertEquals(
            "hello",
            readTextBounded(StringReader("hello"), maxChars = 5),
        )
    }

    @Test
    fun readTextBounded_textOneCharAboveLimit_throwsIOException() {
        val exception = assertThrows(IOException::class.java) {
            readTextBounded(StringReader("hello!"), maxChars = 5)
        }

        assertEquals(
            "File is too large (over 5 characters)",
            exception.message,
        )
    }

    @Test
    fun readTextBounded_multilinePersianText_returnsFullText() {
        val text = "سلام دنیا\nاین یک متن چندخطی است.\nپایان"

        assertEquals(
            text,
            readTextBounded(StringReader(text), maxChars = text.length),
        )
    }

    @Test
    fun readTextBounded_zeroLimit_acceptsEmptyAndRejectsAnyCharacter() {
        assertEquals("", readTextBounded(StringReader(""), maxChars = 0))

        val exception = assertThrows(IOException::class.java) {
            readTextBounded(StringReader("a"), maxChars = 0)
        }
        assertEquals(
            "File is too large (over 0 characters)",
            exception.message,
        )
    }
}
