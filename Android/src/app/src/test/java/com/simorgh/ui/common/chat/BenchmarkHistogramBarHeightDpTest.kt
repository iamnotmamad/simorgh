package com.simorgh.ui.common.chat

import org.junit.Assert.assertEquals
import org.junit.Test

class BenchmarkHistogramBarHeightDpTest {

    @Test
    fun benchmarkHistogramBarHeightDp_zeroCount_returnsMinimum() {
        assertEquals(1f, benchmarkHistogramBarHeightDp(count = 0, maxCount = 10), 0f)
    }

    @Test
    fun benchmarkHistogramBarHeightDp_halfCount_returnsHalfHeight() {
        assertEquals(25f, benchmarkHistogramBarHeightDp(count = 5, maxCount = 10), 0f)
    }

    @Test
    fun benchmarkHistogramBarHeightDp_fullCount_returnsDefaultHeight() {
        assertEquals(50f, benchmarkHistogramBarHeightDp(count = 10, maxCount = 10), 0f)
    }

    @Test
    fun benchmarkHistogramBarHeightDp_aboveMaxCount_clampsToDefaultHeight() {
        assertEquals(50f, benchmarkHistogramBarHeightDp(count = 15, maxCount = 10), 0f)
    }

    @Test
    fun benchmarkHistogramBarHeightDp_zeroMaxCount_returnsMinimum() {
        assertEquals(1f, benchmarkHistogramBarHeightDp(count = 5, maxCount = 0), 0f)
    }

    @Test
    fun benchmarkHistogramBarHeightDp_negativeMaxCount_returnsMinimum() {
        assertEquals(1f, benchmarkHistogramBarHeightDp(count = 5, maxCount = -1), 0f)
    }
}
