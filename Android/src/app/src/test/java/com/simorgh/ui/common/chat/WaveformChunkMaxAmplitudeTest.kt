package com.simorgh.ui.common.chat

import org.junit.Assert.assertEquals
import org.junit.Test

class WaveformChunkMaxAmplitudeTest {

    @Test
    fun waveformChunkMaxAmplitude_zeroSample_keepsCurrentMax() {
        assertEquals(100.0, waveformChunkMaxAmplitude(currentMax = 100.0, sample = 0), 0.0)
    }

    @Test
    fun waveformChunkMaxAmplitude_smallerPositiveSample_keepsCurrentMax() {
        assertEquals(100.0, waveformChunkMaxAmplitude(currentMax = 100.0, sample = 50), 0.0)
    }

    @Test
    fun waveformChunkMaxAmplitude_largerPositiveSample_updatesMax() {
        assertEquals(200.0, waveformChunkMaxAmplitude(currentMax = 100.0, sample = 200), 0.0)
    }

    @Test
    fun waveformChunkMaxAmplitude_largerNegativeSample_updatesMax() {
        assertEquals(200.0, waveformChunkMaxAmplitude(currentMax = 100.0, sample = -200), 0.0)
    }

    @Test
    fun waveformChunkMaxAmplitude_shortMinimum_returnsPositiveMagnitude() {
        assertEquals(
            32768.0,
            waveformChunkMaxAmplitude(currentMax = 0.0, sample = Short.MIN_VALUE),
            0.0
        )
    }
}
