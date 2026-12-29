package com.simorgh.ui.common.chat

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LogSourceLabelTest {

    @Test
    fun logSourceLabel_sourceAndLineNumber_returnsBoth() {
        assertEquals(
            "ChatViewModel.kt:42",
            logSourceLabel(LogMessage(source = "ChatViewModel.kt", lineNumber = 42)),
        )
    }

    @Test
    fun logSourceLabel_sourceWithoutLineNumber_returnsSource() {
        assertEquals(
            "ChatViewModel.kt",
            logSourceLabel(LogMessage(source = "ChatViewModel.kt", lineNumber = -1)),
        )
    }

    @Test
    fun logSourceLabel_emptySource_returnsNull() {
        assertNull(logSourceLabel(LogMessage(source = "", lineNumber = -1)))
    }

    @Test
    fun logSourceLabel_emptySourceWithLineNumber_returnsNull() {
        assertNull(logSourceLabel(LogMessage(source = "", lineNumber = 42)))
    }
}
