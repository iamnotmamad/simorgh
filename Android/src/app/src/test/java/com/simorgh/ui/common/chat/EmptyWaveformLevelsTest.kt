package com.simorgh.ui.common.chat

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class EmptyWaveformLevelsTest {

    @Test
    fun emptyWaveformLevels_zeroBars_returnsEmptyList() {
        assertEquals(0, emptyWaveformLevels(barCount = 0).size)
    }

    @Test
    fun emptyWaveformLevels_oneBar_returnsOneLevel() {
        assertEquals(1, emptyWaveformLevels(barCount = 1).size)
    }

    @Test
    fun emptyWaveformLevels_sixteenBars_returnsSixteenLevels() {
        assertEquals(16, emptyWaveformLevels(barCount = 16).size)
    }

    @Test
    fun emptyWaveformLevels_fortyEightBars_returnsFortyEightLevels() {
        assertEquals(48, emptyWaveformLevels(barCount = 48).size)
    }

    @Test
    fun emptyWaveformLevels_allLevels_areZero() {
        assertTrue(emptyWaveformLevels(barCount = 16).all { it == 0f })
    }
}
