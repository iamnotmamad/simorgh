package com.simorgh.common

import org.junit.Assert.assertEquals
import org.junit.Test

class CalculateInSampleSizeTest {

    @Test
    fun calculateInSampleSize_smallerImage_returnsOne() {
        assertEquals(
            1,
            calculateInSampleSize(
                width = 800, height = 600,
                reqWidth = 1_000,
                reqHeight = 1_000,
            ),
        )
    }

    @Test
    fun calculateInSampleSize_exactSize_returnsOne() {
        assertEquals(
            1,
            calculateInSampleSize(
                width = 1_000, height = 1_000,
                reqWidth = 1_000,
                reqHeight = 1_000,
            ),
        )
    }

    @Test
    fun calculateInSampleSize_largeImage_returnsLargestRoundedRatio() {
        assertEquals(
            4,
            calculateInSampleSize(
                width = 4_000, height = 3_000,
                reqWidth = 1_000,
                reqHeight = 1_000,
            ),
        )
    }

    @Test
    fun calculateInSampleSize_widthRatioRoundsToTwo() {
        assertEquals(
            2,
            calculateInSampleSize(
                width = 1_900, height = 1_000,
                reqWidth = 1_000,
                reqHeight = 1_000,
            ),
        )
    }

    @Test
    fun calculateInSampleSize_onlyHeightLarger_usesHeightRatio() {
        assertEquals(
            3,
            calculateInSampleSize(
                width = 800, height = 3_000,
                reqWidth = 1_000,
                reqHeight = 1_000,
            ),
        )
    }
}
