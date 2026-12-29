package com.simorgh.ui.common.chat

import org.junit.Assert.assertEquals
import org.junit.Test

class ToggleLogLevelTest {

    @Test
    fun toggleLogLevel_unselectedLevel_isAdded() {
        assertEquals(
            setOf(LogMessageLevel.Info, LogMessageLevel.Error),
            toggleLogLevel(setOf(LogMessageLevel.Info), LogMessageLevel.Error),
        )
    }

    @Test
    fun toggleLogLevel_selectedLevel_isRemoved() {
        assertEquals(
            setOf(LogMessageLevel.Info),
            toggleLogLevel(
                setOf(LogMessageLevel.Info, LogMessageLevel.Error),
                LogMessageLevel.Error,
            ),
        )
    }

    @Test
    fun toggleLogLevel_otherLevels_areKept() {
        assertEquals(
            setOf(LogMessageLevel.Info, LogMessageLevel.Warning),
            toggleLogLevel(
                setOf(LogMessageLevel.Info, LogMessageLevel.Warning, LogMessageLevel.Error),
                LogMessageLevel.Error,
            ),
        )
    }

    @Test
    fun toggleLogLevel_emptySet_addsLevel() {
        assertEquals(
            setOf(LogMessageLevel.Warning),
            toggleLogLevel(emptySet(), LogMessageLevel.Warning),
        )
    }
}
