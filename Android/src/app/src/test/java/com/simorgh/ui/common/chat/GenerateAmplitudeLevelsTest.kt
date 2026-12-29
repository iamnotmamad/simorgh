package com.simorgh.ui.common.chat

import java.nio.ByteBuffer
import java.nio.ByteOrder
import org.junit.Assert.assertEquals
import org.junit.Test

class GenerateAmplitudeLevelsTest {

    @Test
    fun generateAmplitudeLevels_emptyData_returnsZeroLevels() {
        assertLevels(
            expected = listOf(0f, 0f, 0f),
            actual = generateAmplitudeLevels(ByteArray(0), barCount = 3),
        )
    }

    @Test
    fun generateAmplitudeLevels_singleByte_returnsZeroLevels() {
        assertLevels(
            expected = listOf(0f, 0f),
            actual = generateAmplitudeLevels(byteArrayOf(127), barCount = 2),
        )
    }

    @Test
    fun generateAmplitudeLevels_silence_returnsZeroLevels() {
        assertLevels(
            expected = listOf(0f, 0f, 0f, 0f),
            actual = generateAmplitudeLevels(pcm(0, 0, 0, 0), barCount = 4),
        )
    }

    @Test
    fun generateAmplitudeLevels_maximumSamples_areNormalizedToPointNine() {
        assertLevels(
            expected = listOf(0.9f, 0.9f, 0.9f),
            actual = generateAmplitudeLevels(
                pcm(Short.MAX_VALUE, (-32_767).toShort(), Short.MIN_VALUE),
                barCount = 3,
            ),
        )
    }

    @Test
    fun generateAmplitudeLevels_chunks_useMaximumAbsoluteSample() {
        assertLevels(
            expected = listOf(0.45f, 0.9f),
            actual = generateAmplitudeLevels(
                pcm(100, -200, 300, 400),
                barCount = 2,
            ),
        )
    }

    @Test
    fun generateAmplitudeLevels_trailingEmptyChunks_areZero() {
        assertLevels(
            expected = listOf(0.9f, 0f, 0f),
            actual = generateAmplitudeLevels(
                pcm(Short.MAX_VALUE),
                barCount = 3,
            ),
        )
    }

    private fun pcm(vararg samples: Short): ByteArray {
        val buffer = ByteBuffer.allocate(samples.size * 2)
            .order(ByteOrder.LITTLE_ENDIAN)
        samples.forEach(buffer::putShort)
        return buffer.array()
    }

    private fun assertLevels(expected: List<Float>, actual: List<Float>) {
        assertEquals(expected.size, actual.size)
        expected.zip(actual).forEach { (expectedLevel, actualLevel) ->
            assertEquals(expectedLevel.toDouble(), actualLevel.toDouble(), 0.000_001)
        }
    }
}
