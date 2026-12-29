package com.simorgh.ui.common.chat

import org.junit.Assert.assertEquals
import org.junit.Test

class MessageActionButtonAlphaTest {

    @Test
    fun messageActionButtonAlpha_enabled_returnsOne() {
        assertEquals(1.0f, messageActionButtonAlpha(enabled = true), 0.0f)
    }

    @Test
    fun messageActionButtonAlpha_disabled_returnsPointThree() {
        assertEquals(0.3f, messageActionButtonAlpha(enabled = false), 0.0f)
    }
}
