package com.simorgh.ui.common.chat

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class WaveformMaxLevelTest {

    @Test
    fun waveformMaxLevel_singleLevel_returnsIt() {
        assertEquals(0.4f, waveformMaxLevel(listOf(0.4f)), 0f)
    }

    @Test
    fun waveformMaxLevel_multipleLevels_returnsMaximum() {
        assertEquals(0.8f, waveformMaxLevel(listOf(0.2f, 0.8f, 0.5f)), 0f)
    }

    @Test
    fun waveformMaxLevel_zeroLevels_returnsZero() {
        assertEquals(0f, waveformMaxLevel(listOf(0f, 0f, 0f)), 0f)
    }

    @Test
    fun waveformMaxLevel_negativeLevels_returnsLeastNegative() {
        assertEquals(-0.2f, waveformMaxLevel(listOf(-0.8f, -0.2f, -0.5f)), 0f)
    }

    @Test
    fun waveformMaxLevel_nanLevel_returnsNan() {
        assertTrue(waveformMaxLevel(listOf(0.2f, Float.NaN, 0.5f)).isNaN())
    }
}
