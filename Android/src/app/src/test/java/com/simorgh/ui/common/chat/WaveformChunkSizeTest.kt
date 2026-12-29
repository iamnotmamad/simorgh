package com.simorgh.ui.common.chat

import org.junit.Assert.assertEquals
import org.junit.Test

class WaveformChunkSizeTest {

    @Test
    fun waveformChunkSize_exactDivision_returnsQuotient() {
        assertEquals(10, waveformChunkSize(sampleCount = 100, barCount = 10))
    }

    @Test
    fun waveformChunkSize_remainder_roundsUp() {
        assertEquals(11, waveformChunkSize(sampleCount = 101, barCount = 10))
    }

    @Test
    fun waveformChunkSize_fewerSamplesThanBars_returnsOne() {
        assertEquals(1, waveformChunkSize(sampleCount = 5, barCount = 10))
    }

    @Test
    fun waveformChunkSize_oneSample_returnsOne() {
        assertEquals(1, waveformChunkSize(sampleCount = 1, barCount = 10))
    }

    @Test
    fun waveformChunkSize_zeroSamples_returnsZero() {
        assertEquals(0, waveformChunkSize(sampleCount = 0, barCount = 10))
    }
}
