package com.simorgh.ui.common.chat

import org.junit.Assert.assertEquals
import org.junit.Test

class WaveformDurationFractionTest {

    @Test
    fun waveformDurationFraction_zeroDuration_returnsZero() {
        assertEquals(0.0, waveformDurationFraction(durationInSeconds = 0.0, maxDurationSeconds = 30), 0.0)
    }

    @Test
    fun waveformDurationFraction_quarterDuration_returnsQuarter() {
        assertEquals(0.25, waveformDurationFraction(durationInSeconds = 7.5, maxDurationSeconds = 30), 0.0)
    }

    @Test
    fun waveformDurationFraction_halfDuration_returnsHalf() {
        assertEquals(0.5, waveformDurationFraction(durationInSeconds = 15.0, maxDurationSeconds = 30), 0.0)
    }

    @Test
    fun waveformDurationFraction_fullDuration_returnsOne() {
        assertEquals(1.0, waveformDurationFraction(durationInSeconds = 30.0, maxDurationSeconds = 30), 0.0)
    }

    @Test
    fun waveformDurationFraction_aboveCap_returnsAboveOne() {
        assertEquals(2.0, waveformDurationFraction(durationInSeconds = 60.0, maxDurationSeconds = 30), 0.0)
    }
}
