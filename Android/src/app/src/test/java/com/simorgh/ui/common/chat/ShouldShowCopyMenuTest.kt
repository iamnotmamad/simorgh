package com.simorgh.ui.common.chat

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ShouldShowCopyMenuTest {

    @Test
    fun shouldShowCopyMenu_normalText_returnsTrue() {
        assertTrue(shouldShowCopyMenu("hello"))
    }

    @Test
    fun shouldShowCopyMenu_emptyText_returnsFalse() {
        assertFalse(shouldShowCopyMenu(""))
    }

    @Test
    fun shouldShowCopyMenu_whitespaceOnly_returnsFalse() {
        assertFalse(shouldShowCopyMenu("  \n\t  "))
    }

    @Test
    fun shouldShowCopyMenu_textWithSurroundingWhitespace_returnsTrue() {
        assertTrue(shouldShowCopyMenu("  hello  "))
    }
}
