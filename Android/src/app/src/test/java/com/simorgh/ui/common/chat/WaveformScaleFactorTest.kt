package com.simorgh.ui.common.chat

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class WaveformScaleFactorTest {

    @Test
    fun waveformScaleFactor_maxOne_returnsPointNine() {
        assertEquals(0.9f, waveformScaleFactor(1f), 0f)
    }

    @Test
    fun waveformScaleFactor_maxPointNine_returnsOne() {
        assertEquals(1f, waveformScaleFactor(0.9f), 0f)
    }

    @Test
    fun waveformScaleFactor_smallMax_returnsGreaterThanOne() {
        assertEquals(2f, waveformScaleFactor(0.45f), 0.0001f)
    }

    @Test
    fun waveformScaleFactor_maxAboveOne_returnsLessThanPointNine() {
        assertEquals(0.5f, waveformScaleFactor(1.8f), 0.0001f)
    }

    @Test
    fun waveformScaleFactor_nan_returnsNan() {
        assertTrue(waveformScaleFactor(Float.NaN).isNaN())
    }
}
