package com.simorgh.common

import org.junit.Assert.assertEquals
import org.junit.Test

class MaxWavInputFramesTest {

    @Test
    fun maxWavInputFrames_normalValues_multipliesSecondsBySampleRate() {
        assertEquals(
            480_000,
            maxWavInputFrames(maxSeconds = 30, sampleRate = 16_000),
        )
    }

    @Test
    fun maxWavInputFrames_zeroSeconds_returnsZero() {
        assertEquals(
            0,
            maxWavInputFrames(maxSeconds = 0, sampleRate = 16_000),
        )
    }

    @Test
    fun maxWavInputFrames_zeroSampleRate_returnsZero() {
        assertEquals(
            0,
            maxWavInputFrames(maxSeconds = 30, sampleRate = 0),
        )
    }

    @Test
    fun maxWavInputFrames_negativeSeconds_returnsZero() {
        assertEquals(
            0,
            maxWavInputFrames(maxSeconds = -1, sampleRate = 16_000),
        )
    }

    @Test
    fun maxWavInputFrames_negativeSampleRate_returnsZero() {
        assertEquals(
            0,
            maxWavInputFrames(maxSeconds = 30, sampleRate = -16_000),
        )
    }

    @Test
    fun maxWavInputFrames_hugeProduct_isCappedAtIntMax() {
        assertEquals(
            Int.MAX_VALUE,
            maxWavInputFrames(
                maxSeconds = Int.MAX_VALUE,
                sampleRate = Int.MAX_VALUE,
            ),
        )
    }
}
