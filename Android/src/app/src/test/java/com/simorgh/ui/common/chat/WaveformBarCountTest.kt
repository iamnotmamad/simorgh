package com.simorgh.ui.common.chat

import org.junit.Assert.assertEquals
import org.junit.Test

class WaveformBarCountTest {

    @Test
    fun waveformBarCount_zeroDuration_returnsMinimum() {
        assertEquals(16, waveformBarCount(durationInSeconds = 0.0, maxDurationSeconds = 30))
    }

    @Test
    fun waveformBarCount_halfMaxDuration_returns32() {
        assertEquals(32, waveformBarCount(durationInSeconds = 15.0, maxDurationSeconds = 30))
    }

    @Test
    fun waveformBarCount_maxDuration_returnsMaximum() {
        assertEquals(48, waveformBarCount(durationInSeconds = 30.0, maxDurationSeconds = 30))
    }

    @Test
    fun waveformBarCount_aboveMaxDuration_clampsToMaximum() {
        assertEquals(48, waveformBarCount(durationInSeconds = 60.0, maxDurationSeconds = 30))
    }

    @Test
    fun waveformBarCount_negativeDuration_returnsMinimum() {
        assertEquals(16, waveformBarCount(durationInSeconds = -5.0, maxDurationSeconds = 30))
    }

    @Test
    fun waveformBarCount_nanDuration_returnsMinimum() {
        assertEquals(16, waveformBarCount(durationInSeconds = Double.NaN, maxDurationSeconds = 30))
    }

    @Test
    fun waveformBarCount_zeroMaxDuration_returnsMinimum() {
        assertEquals(16, waveformBarCount(durationInSeconds = 15.0, maxDurationSeconds = 0))
    }
}
