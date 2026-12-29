package com.simorgh.ui.common.chat

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class IsValidWaveformDurationTest {

    @Test
    fun isValidWaveformDuration_validDuration_returnsTrue() {
        assertTrue(isValidWaveformDuration(durationInSeconds = 15.0, maxDurationSeconds = 30))
    }

    @Test
    fun isValidWaveformDuration_zeroDuration_returnsFalse() {
        assertFalse(isValidWaveformDuration(durationInSeconds = 0.0, maxDurationSeconds = 30))
    }

    @Test
    fun isValidWaveformDuration_nanDuration_returnsFalse() {
        assertFalse(isValidWaveformDuration(durationInSeconds = Double.NaN, maxDurationSeconds = 30))
    }

    @Test
    fun isValidWaveformDuration_zeroCap_returnsFalse() {
        assertFalse(isValidWaveformDuration(durationInSeconds = 15.0, maxDurationSeconds = 0))
    }

    @Test
    fun isValidWaveformDuration_negativeDuration_returnsFalse() {
        assertFalse(isValidWaveformDuration(durationInSeconds = -1.0, maxDurationSeconds = 30))
    }
}
