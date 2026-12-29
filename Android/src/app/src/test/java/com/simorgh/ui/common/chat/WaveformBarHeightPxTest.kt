package com.simorgh.ui.common.chat

import org.junit.Assert.assertEquals
import org.junit.Test

class WaveformBarHeightPxTest {

    @Test
    fun waveformBarHeightPx_zeroLevel_returnsMinimumHeight() {
        assertEquals(1.5f, waveformBarHeightPx(level = 0f, canvasHeightPx = 24f), 0f)
    }

    @Test
    fun waveformBarHeightPx_halfLevel_returnsHalfCanvasHeight() {
        assertEquals(12f, waveformBarHeightPx(level = 0.5f, canvasHeightPx = 24f), 0f)
    }

    @Test
    fun waveformBarHeightPx_fullLevel_returnsCanvasHeight() {
        assertEquals(24f, waveformBarHeightPx(level = 1f, canvasHeightPx = 24f), 0f)
    }

    @Test
    fun waveformBarHeightPx_levelAboveOne_clampsToCanvasHeight() {
        assertEquals(24f, waveformBarHeightPx(level = 1.5f, canvasHeightPx = 24f), 0f)
    }

    @Test
    fun waveformBarHeightPx_negativeLevel_returnsMinimumHeight() {
        assertEquals(1.5f, waveformBarHeightPx(level = -0.5f, canvasHeightPx = 24f), 0f)
    }

    @Test
    fun waveformBarHeightPx_nanLevel_returnsMinimumHeight() {
        assertEquals(1.5f, waveformBarHeightPx(level = Float.NaN, canvasHeightPx = 24f), 0f)
    }

    @Test
    fun waveformBarHeightPx_zeroCanvasHeight_returnsZero() {
        assertEquals(0f, waveformBarHeightPx(level = 0.5f, canvasHeightPx = 0f), 0f)
    }

    @Test
    fun waveformBarHeightPx_canvasSmallerThanMinimum_returnsCanvasHeight() {
        assertEquals(1f, waveformBarHeightPx(level = 0f, canvasHeightPx = 1f), 0f)
    }
}
