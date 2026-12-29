package com.simorgh.ui.common

import org.junit.Assert.assertEquals
import org.junit.Test

class DeviceMemoryInGbTest {

    @Test
    fun deviceMemoryInGb_sevenAndHalfGibibytes_roundsUpToEight() {
        assertMemory(8f, gibibytes(7.5))
    }

    @Test
    fun deviceMemoryInGb_fiveAndHalfGibibytes_roundsUpToSix() {
        assertMemory(6f, gibibytes(5.5))
    }

    @Test
    fun deviceMemoryInGb_exactlyEightGibibytes_returnsEight() {
        assertMemory(8f, gibibytes(8.0))
    }

    @Test
    fun deviceMemoryInGb_justAboveEight_neverReturnsLessThanRaw() {
        assertMemory(8.05f, gibibytes(8.05))
    }

    @Test
    fun deviceMemoryInGb_eightPointTwoGibibytes_roundsUpToNine() {
        assertMemory(9f, gibibytes(8.2))
    }

    @Test
    fun deviceMemoryInGb_zeroBytes_returnsZero() {
        assertMemory(0f, 0L)
    }

    private fun gibibytes(value: Double): Long {
        return (value * 1_073_741_824.0).toLong()
    }

    private fun assertMemory(expected: Float, rawBytes: Long) {
        assertEquals(
            expected.toDouble(),
            deviceMemoryInGb(rawBytes).toDouble(),
            0.001,
        )
    }
}
