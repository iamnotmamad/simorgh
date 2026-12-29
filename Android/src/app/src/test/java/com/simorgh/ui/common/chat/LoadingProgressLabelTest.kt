package com.simorgh.ui.common.chat

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LoadingProgressLabelTest {

    @Test
    fun loadingProgressLabel_nullMessage_returnsNull() {
        assertNull(loadingProgressLabel(null))
    }

    @Test
    fun loadingProgressLabel_emptyLabel_returnsNull() {
        assertNull(loadingProgressLabel(ChatMessageLoading(extraProgressLabel = "")))
    }

    @Test
    fun loadingProgressLabel_text_returnsText() {
        assertEquals(
            "Loading model",
            loadingProgressLabel(ChatMessageLoading(extraProgressLabel = "Loading model")),
        )
    }

    @Test
    fun loadingProgressLabel_textWithSpaces_preservesSpaces() {
        assertEquals(
            "  Loading model  ",
            loadingProgressLabel(ChatMessageLoading(extraProgressLabel = "  Loading model  ")),
        )
    }
}
