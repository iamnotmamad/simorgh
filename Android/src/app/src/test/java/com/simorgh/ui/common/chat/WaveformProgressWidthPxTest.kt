package com.simorgh.ui.common.chat

import org.junit.Assert.assertEquals
import org.junit.Test

class WaveformProgressWidthPxTest {

    @Test
    fun waveformProgressWidthPx_zeroProgress_returnsZero() {
        assertEquals(0f, waveformProgressWidthPx(canvasWidthPx = 100f, progress = 0f), 0f)
    }

    @Test
    fun waveformProgressWidthPx_halfProgress_returnsHalfCanvasWidth() {
        assertEquals(50f, waveformProgressWidthPx(canvasWidthPx = 100f, progress = 0.5f), 0f)
    }

    @Test
    fun waveformProgressWidthPx_fullProgress_returnsCanvasWidth() {
        assertEquals(100f, waveformProgressWidthPx(canvasWidthPx = 100f, progress = 1f), 0f)
    }

    @Test
    fun waveformProgressWidthPx_progressAboveOne_clampsToCanvasWidth() {
        assertEquals(100f, waveformProgressWidthPx(canvasWidthPx = 100f, progress = 1.5f), 0f)
    }

    @Test
    fun waveformProgressWidthPx_negativeProgress_returnsZero() {
        assertEquals(0f, waveformProgressWidthPx(canvasWidthPx = 100f, progress = -0.5f), 0f)
    }

    @Test
    fun waveformProgressWidthPx_nanProgress_returnsZero() {
        assertEquals(0f, waveformProgressWidthPx(canvasWidthPx = 100f, progress = Float.NaN), 0f)
    }

    @Test
    fun waveformProgressWidthPx_zeroCanvasWidth_returnsZero() {
        assertEquals(0f, waveformProgressWidthPx(canvasWidthPx = 0f, progress = 0.5f), 0f)
    }
}
