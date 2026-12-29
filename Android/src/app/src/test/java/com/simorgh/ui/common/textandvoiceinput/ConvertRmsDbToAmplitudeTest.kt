package com.simorgh.ui.common.textandvoiceinput

import org.junit.Assert.assertEquals
import org.junit.Test

class ConvertRmsDbToAmplitudeTest {

    @Test
    fun convertRmsDbToAmplitude_lowerBoundary_returnsZero() {
        assertEquals(0, convertRmsDbToAmplitude(-2f))
    }

    @Test
    fun convertRmsDbToAmplitude_belowLowerBoundary_isClampedToZero() {
        assertEquals(0, convertRmsDbToAmplitude(-100f))
    }

    @Test
    fun convertRmsDbToAmplitude_upperBoundary_returnsMaximum() {
        assertEquals(65_535, convertRmsDbToAmplitude(100f))
    }

    @Test
    fun convertRmsDbToAmplitude_aboveUpperBoundary_isClampedToMaximum() {
        assertEquals(65_535, convertRmsDbToAmplitude(200f))
    }

    @Test
    fun convertRmsDbToAmplitude_midpoint_returnsHalfRangeTruncated() {
        assertEquals(32_767, convertRmsDbToAmplitude(49f))
    }

    @Test
    fun convertRmsDbToAmplitude_fractionalResult_isTruncated() {
        assertEquals(1_927, convertRmsDbToAmplitude(1f))
    }
}
