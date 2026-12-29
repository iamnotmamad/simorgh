package com.simorgh.ui.common.chat

import org.junit.Assert.assertEquals
import org.junit.Test

class FilterLogsTest {

    private val logs = listOf(
        LogMessage(level = LogMessageLevel.Info, message = "Model loaded"),
        LogMessage(level = LogMessageLevel.Warning, message = "Model is slow"),
        LogMessage(level = LogMessageLevel.Error, message = "Download failed"),
    )

    @Test
    fun filterLogs_textMatch_isCaseInsensitive() {
        assertEquals(
            logs.take(2),
            filterLogs(logs, "model", setOf(LogMessageLevel.Info, LogMessageLevel.Warning, LogMessageLevel.Error)),
        )
    }

    @Test
    fun filterLogs_filterText_isTrimmed() {
        assertEquals(
            listOf(logs[2]),
            filterLogs(logs, "  failed  ", setOf(LogMessageLevel.Error)),
        )
    }

    @Test
    fun filterLogs_selectedLevel_isKept() {
        assertEquals(
            listOf(logs[1]),
            filterLogs(logs, "", setOf(LogMessageLevel.Warning)),
        )
    }

    @Test
    fun filterLogs_unselectedLevel_isRemoved() {
        assertEquals(
            emptyList<LogMessage>(),
            filterLogs(logs, "failed", setOf(LogMessageLevel.Info)),
        )
    }

    @Test
    fun filterLogs_blankFilter_keepsSelectedLevels() {
        assertEquals(
            logs,
            filterLogs(logs, "   ", setOf(LogMessageLevel.Info, LogMessageLevel.Warning, LogMessageLevel.Error)),
        )
    }

    @Test
    fun filterLogs_emptySelectedLevels_returnsEmpty() {
        assertEquals(
            emptyList<LogMessage>(),
            filterLogs(logs, "", emptySet()),
        )
    }
}
