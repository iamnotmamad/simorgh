package com.simorgh.ui.common.chat

import org.junit.Assert.assertEquals
import org.junit.Test

class MessageLayoutLabelsTest {

    @Test
    fun benchmarkProgressLabel_warmingUp_usesWarmupProgress() {
        assertEquals(
            "2/5",
            benchmarkProgressLabel(
                isWarmingUp = true,
                warmupCurrent = 2,
                warmupTotal = 5,
                iterationCurrent = 7,
                iterationTotal = 10,
            ),
        )
    }

    @Test
    fun benchmarkProgressLabel_notWarmingUp_usesIterationProgress() {
        assertEquals(
            "7/10",
            benchmarkProgressLabel(
                isWarmingUp = false,
                warmupCurrent = 2,
                warmupTotal = 5,
                iterationCurrent = 7,
                iterationTotal = 10,
            ),
        )
    }

    @Test
    fun imageHistoryLabel_addsOneToCurrentIndex() {
        assertEquals(
            "1/4",
            imageHistoryLabel(currentIndex = 0, totalIterations = 4),
        )
        assertEquals(
            "4/4",
            imageHistoryLabel(currentIndex = 3, totalIterations = 4),
        )
    }
}
