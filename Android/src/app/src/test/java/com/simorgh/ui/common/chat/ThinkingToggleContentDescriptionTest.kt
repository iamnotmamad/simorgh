package com.simorgh.ui.common.chat

import org.junit.Assert.assertEquals
import org.junit.Test

class ThinkingToggleContentDescriptionTest {

    @Test
    fun thinkingToggleContentDescription_expanded_returnsHideThinking() {
        assertEquals("Hide thinking", thinkingToggleContentDescription(isExpanded = true))
    }

    @Test
    fun thinkingToggleContentDescription_collapsed_returnsShowThinking() {
        assertEquals("Show thinking", thinkingToggleContentDescription(isExpanded = false))
    }
}
