package com.simorgh.ui.common.chat

import org.junit.Assert.assertEquals
import org.junit.Test

class AudioClipDurationSecondsTest {

    @Test
    fun audioClipDurationSeconds_zeroBytes_returnsZero() {
        assertEquals(0.0, audioClipDurationSeconds(audioByteCount = 0, sampleRate = 16_000), 0.0)
    }

    @Test
    fun audioClipDurationSeconds_oneSecondOfPcm_returnsOne() {
        assertEquals(1.0, audioClipDurationSeconds(audioByteCount = 32_000, sampleRate = 16_000), 0.0)
    }

    @Test
    fun audioClipDurationSeconds_halfSecondOfPcm_returnsHalf() {
        assertEquals(0.5, audioClipDurationSeconds(audioByteCount = 16_000, sampleRate = 16_000), 0.0)
    }

    @Test
    fun audioClipDurationSeconds_oddByteCount_usesFractionalFrame() {
        assertEquals(0.0015, audioClipDurationSeconds(audioByteCount = 3, sampleRate = 1_000), 0.0)
    }

    @Test
    fun audioClipDurationSeconds_zeroSampleRate_returnsZero() {
        assertEquals(0.0, audioClipDurationSeconds(audioByteCount = 32_000, sampleRate = 0), 0.0)
    }

    @Test
    fun audioClipDurationSeconds_negativeSampleRate_returnsZero() {
        assertEquals(0.0, audioClipDurationSeconds(audioByteCount = 32_000, sampleRate = -16_000), 0.0)
    }

    @Test
    fun audioClipDurationSeconds_negativeByteCount_returnsZero() {
        assertEquals(0.0, audioClipDurationSeconds(audioByteCount = -2, sampleRate = 16_000), 0.0)
    }
}
