package com.simorgh.ui.common.chat

import org.junit.Assert.assertEquals
import org.junit.Test

class WaveformBarWidthPxTest {

    @Test
    fun waveformBarWidthPx_oneBar_returnsCanvasWidth() {
        assertEquals(
            62f,
            waveformBarWidthPx(canvasWidthPx = 62f, barCount = 1, barSpacePx = 2f),
            0f,
        )
    }

    @Test
    fun waveformBarWidthPx_sixteenBars_subtractsSpacesBetweenBars() {
        assertEquals(
            2f,
            waveformBarWidthPx(canvasWidthPx = 62f, barCount = 16, barSpacePx = 2f),
            0f,
        )
    }

    @Test
    fun waveformBarWidthPx_zeroBars_returnsZero() {
        assertEquals(
            0f,
            waveformBarWidthPx(canvasWidthPx = 62f, barCount = 0, barSpacePx = 2f),
            0f,
        )
    }

    @Test
    fun waveformBarWidthPx_zeroCanvasWidth_returnsZero() {
        assertEquals(
            0f,
            waveformBarWidthPx(canvasWidthPx = 0f, barCount = 16, barSpacePx = 2f),
            0f,
        )
    }

    @Test
    fun waveformBarWidthPx_negativeSpace_treatsSpaceAsZero() {
        assertEquals(
            2f,
            waveformBarWidthPx(canvasWidthPx = 32f, barCount = 16, barSpacePx = -2f),
            0f,
        )
    }

    @Test
    fun waveformBarWidthPx_nanCanvasWidth_returnsZero() {
        assertEquals(
            0f,
            waveformBarWidthPx(canvasWidthPx = Float.NaN, barCount = 16, barSpacePx = 2f),
            0f,
        )
    }

    @Test
    fun waveformBarWidthPx_nanSpace_treatsSpaceAsZero() {
        assertEquals(
            2f,
            waveformBarWidthPx(canvasWidthPx = 32f, barCount = 16, barSpacePx = Float.NaN),
            0f,
        )
    }
}
