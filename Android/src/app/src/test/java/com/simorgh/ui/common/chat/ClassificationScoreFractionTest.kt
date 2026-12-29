package com.simorgh.ui.common.chat

import org.junit.Assert.assertEquals
import org.junit.Test

class ClassificationScoreFractionTest {

    @Test
    fun classificationScoreFraction_zero_returnsZero() {
        assertEquals(0f, classificationScoreFraction(0f), 0f)
    }

    @Test
    fun classificationScoreFraction_normalScore_returnsSameScore() {
        assertEquals(0.42f, classificationScoreFraction(0.42f), 0f)
    }

    @Test
    fun classificationScoreFraction_one_returnsOne() {
        assertEquals(1f, classificationScoreFraction(1f), 0f)
    }

    @Test
    fun classificationScoreFraction_negativeScore_clampsToZero() {
        assertEquals(0f, classificationScoreFraction(-0.25f), 0f)
    }

    @Test
    fun classificationScoreFraction_aboveOne_clampsToOne() {
        assertEquals(1f, classificationScoreFraction(1.25f), 0f)
    }

    @Test
    fun classificationScoreFraction_nan_returnsZero() {
        assertEquals(0f, classificationScoreFraction(Float.NaN), 0f)
    }
}
