package com.simorgh.ui.common.chat

import org.junit.Assert.assertEquals
import org.junit.Test

class WaveformBarLeftPxTest {

    @Test
    fun waveformBarLeftPx_firstBar_returnsZero() {
        assertEquals(0f, waveformBarLeftPx(index = 0, barWidthPx = 2f, barSpacePx = 2f), 0f)
    }

    @Test
    fun waveformBarLeftPx_secondBar_returnsWidthPlusSpace() {
        assertEquals(4f, waveformBarLeftPx(index = 1, barWidthPx = 2f, barSpacePx = 2f), 0f)
    }

    @Test
    fun waveformBarLeftPx_negativeIndex_returnsZero() {
        assertEquals(0f, waveformBarLeftPx(index = -1, barWidthPx = 2f, barSpacePx = 2f), 0f)
    }

    @Test
    fun waveformBarLeftPx_negativeWidth_treatsWidthAsZero() {
        assertEquals(2f, waveformBarLeftPx(index = 1, barWidthPx = -2f, barSpacePx = 2f), 0f)
    }

    @Test
    fun waveformBarLeftPx_negativeSpace_treatsSpaceAsZero() {
        assertEquals(2f, waveformBarLeftPx(index = 1, barWidthPx = 2f, barSpacePx = -2f), 0f)
    }

    @Test
    fun waveformBarLeftPx_nanWidth_treatsWidthAsZero() {
        assertEquals(2f, waveformBarLeftPx(index = 1, barWidthPx = Float.NaN, barSpacePx = 2f), 0f)
    }

    @Test
    fun waveformBarLeftPx_nanSpace_treatsSpaceAsZero() {
        assertEquals(2f, waveformBarLeftPx(index = 1, barWidthPx = 2f, barSpacePx = Float.NaN), 0f)
    }
}
