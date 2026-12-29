package com.simorgh.common

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertSame
import org.junit.Test

class ResampleTest {

    @Test
    fun resample_equalRates_returnsSameArray() {
        val input = shortArrayOf(0, 100, 200)

        val result = resample(
            inputSamples = input,
            originalSampleRate = 16_000,
            targetSampleRate = 16_000,
            channels = 1,
        )

        assertSame(input, result)
    }

    @Test
    fun resample_monoUpsample_usesLinearInterpolation() {
        val result = resample(
            inputSamples = shortArrayOf(0, 100, 200),
            originalSampleRate = 8_000,
            targetSampleRate = 16_000,
            channels = 1,
        )

        assertArrayEquals(
            shortArrayOf(0, 50, 100, 150, 200, 100),
            result,
        )
    }

    @Test
    fun resample_stereoInterleaved_keepsChannelsSeparate() {
        val result = resample(
            inputSamples = shortArrayOf(
                0, 1_000,
                100, 1_100,
                200, 1_200,
            ),
            originalSampleRate = 8_000,
            targetSampleRate = 16_000,
            channels = 2,
        )

        assertArrayEquals(
            shortArrayOf(
                0, 1_000,
                50, 1_050,
                100, 1_100,
                150, 1_150,
                200, 1_200,
                100, 600,
            ),
            result,
        )
    }

    @Test
    fun resample_emptyInput_returnsEmptyArray() {
        val result = resample(
            inputSamples = ShortArray(0),
            originalSampleRate = 8_000,
            targetSampleRate = 16_000,
            channels = 1,
        )

        assertArrayEquals(ShortArray(0), result)
    }

    @Test
    fun resample_downsample_reducesFrameCount() {
        val result = resample(
            inputSamples = shortArrayOf(0, 100, 200, 300),
            originalSampleRate = 16_000,
            targetSampleRate = 8_000,
            channels = 1,
        )

        assertArrayEquals(shortArrayOf(0, 200), result)
    }
}
