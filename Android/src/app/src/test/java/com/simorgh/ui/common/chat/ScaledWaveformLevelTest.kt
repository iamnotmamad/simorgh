package com.simorgh.ui.common.chat

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ScaledWaveformLevelTest {

    @Test
    fun scaledWaveformLevel_zeroLevel_returnsZero() {
        assertEquals(0f, scaledWaveformLevel(level = 0f, scaleFactor = 1.8f), 0f)
    }

    @Test
    fun scaledWaveformLevel_normalLevel_returnsProduct() {
        assertEquals(0.45f, scaledWaveformLevel(level = 0.25f, scaleFactor = 1.8f), 0.0001f)
    }

    @Test
    fun scaledWaveformLevel_maximumLevel_reachesPointNine() {
        val maxLevel = 0.5f
        assertEquals(
            0.9f,
            scaledWaveformLevel(maxLevel, waveformScaleFactor(maxLevel)),
            0.0001f
        )
    }

    @Test
    fun scaledWaveformLevel_scaleFactorOne_returnsLevel() {
        assertEquals(0.4f, scaledWaveformLevel(level = 0.4f, scaleFactor = 1f), 0f)
    }

    @Test
    fun scaledWaveformLevel_nanLevel_returnsNan() {
        assertTrue(scaledWaveformLevel(level = Float.NaN, scaleFactor = 1.8f).isNaN())
    }
}
