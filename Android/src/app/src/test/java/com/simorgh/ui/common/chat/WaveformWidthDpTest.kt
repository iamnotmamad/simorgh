package com.simorgh.ui.common.chat

import org.junit.Assert.assertEquals
import org.junit.Test

class WaveformWidthDpTest {

    @Test
    fun waveformWidthDp_zeroBars_returnsZero() {
        assertEquals(0, waveformWidthDp(barCount = 0))
    }

    @Test
    fun waveformWidthDp_oneBar_returnsBarWidth() {
        assertEquals(2, waveformWidthDp(barCount = 1))
    }

    @Test
    fun waveformWidthDp_sixteenBars_returns62() {
        assertEquals(62, waveformWidthDp(barCount = 16))
    }

    @Test
    fun waveformWidthDp_fortyEightBars_returns190() {
        assertEquals(190, waveformWidthDp(barCount = 48))
    }

    @Test
    fun waveformWidthDp_negativeBars_returnsZero() {
        assertEquals(0, waveformWidthDp(barCount = -3))
    }
}
