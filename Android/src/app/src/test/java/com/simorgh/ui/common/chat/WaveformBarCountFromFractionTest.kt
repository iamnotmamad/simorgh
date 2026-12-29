package com.simorgh.ui.common.chat

import org.junit.Assert.assertEquals
import org.junit.Test

class WaveformBarCountFromFractionTest {

    @Test
    fun waveformBarCountFromFraction_zeroFraction_returnsMinimum() {
        assertEquals(16, waveformBarCountFromFraction(fraction = 0.0))
    }

    @Test
    fun waveformBarCountFromFraction_halfFraction_returnsMiddle() {
        assertEquals(32, waveformBarCountFromFraction(fraction = 0.5))
    }

    @Test
    fun waveformBarCountFromFraction_fullFraction_returnsMaximum() {
        assertEquals(48, waveformBarCountFromFraction(fraction = 1.0))
    }

    @Test
    fun waveformBarCountFromFraction_aboveOne_returnsMaximum() {
        assertEquals(48, waveformBarCountFromFraction(fraction = 2.0))
    }

    @Test
    fun waveformBarCountFromFraction_negativeFraction_returnsMinimum() {
        assertEquals(16, waveformBarCountFromFraction(fraction = -1.0))
    }
}
