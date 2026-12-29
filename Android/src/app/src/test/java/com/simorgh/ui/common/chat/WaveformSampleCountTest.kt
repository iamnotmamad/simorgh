package com.simorgh.ui.common.chat

import org.junit.Assert.assertEquals
import org.junit.Test

class WaveformSampleCountTest {

    @Test
    fun waveformSampleCount_emptyData_returnsZero() {
        assertEquals(0, waveformSampleCount(rawDataSize = 0))
    }

    @Test
    fun waveformSampleCount_oneSample_returnsOne() {
        assertEquals(1, waveformSampleCount(rawDataSize = 2))
    }

    @Test
    fun waveformSampleCount_multipleSamples_returnsHalfSize() {
        assertEquals(5, waveformSampleCount(rawDataSize = 10))
    }

    @Test
    fun waveformSampleCount_oddByteCount_returnsFloor() {
        assertEquals(5, waveformSampleCount(rawDataSize = 11))
    }

    @Test
    fun waveformSampleCount_largeData_returnsHalfSize() {
        assertEquals(500_000, waveformSampleCount(rawDataSize = 1_000_000))
    }
}
