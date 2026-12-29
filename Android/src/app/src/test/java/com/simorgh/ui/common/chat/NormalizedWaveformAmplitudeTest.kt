package com.simorgh.ui.common.chat

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class NormalizedWaveformAmplitudeTest {

    @Test
    fun normalizedWaveformAmplitude_zero_returnsZero() {
        assertEquals(0f, normalizedWaveformAmplitude(0.0), 0f)
    }

    @Test
    fun normalizedWaveformAmplitude_halfAmplitude_returnsHalf() {
        assertEquals(0.5f, normalizedWaveformAmplitude(16_383.5), 0f)
    }

    @Test
    fun normalizedWaveformAmplitude_fullAmplitude_returnsOne() {
        assertEquals(1f, normalizedWaveformAmplitude(32_767.0), 0f)
    }

    @Test
    fun normalizedWaveformAmplitude_aboveMaximum_returnsOne() {
        assertEquals(1f, normalizedWaveformAmplitude(65_534.0), 0f)
    }

    @Test
    fun normalizedWaveformAmplitude_negative_returnsZero() {
        assertEquals(0f, normalizedWaveformAmplitude(-32_767.0), 0f)
    }

    @Test
    fun normalizedWaveformAmplitude_nan_returnsNan() {
        assertTrue(normalizedWaveformAmplitude(Double.NaN).isNaN())
    }
}
