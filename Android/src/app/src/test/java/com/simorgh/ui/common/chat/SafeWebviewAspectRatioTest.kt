package com.simorgh.ui.common.chat

import org.junit.Assert.assertEquals
import org.junit.Test

class SafeWebviewAspectRatioTest {

    @Test
    fun safeWebviewAspectRatio_normalRatio_returnsRatio() {
        assertEquals(1.5f, safeWebviewAspectRatio(1.5f), 0f)
    }

    @Test
    fun safeWebviewAspectRatio_belowMinimum_returnsMinimum() {
        assertEquals(0.1f, safeWebviewAspectRatio(0.05f), 0f)
    }

    @Test
    fun safeWebviewAspectRatio_aboveMaximum_returnsMaximum() {
        assertEquals(10f, safeWebviewAspectRatio(20f), 0f)
    }

    @Test
    fun safeWebviewAspectRatio_zero_returnsDefault() {
        assertEquals(1.333f, safeWebviewAspectRatio(0f), 0f)
    }

    @Test
    fun safeWebviewAspectRatio_negative_returnsDefault() {
        assertEquals(1.333f, safeWebviewAspectRatio(-1f), 0f)
    }

    @Test
    fun safeWebviewAspectRatio_nan_returnsDefault() {
        assertEquals(1.333f, safeWebviewAspectRatio(Float.NaN), 0f)
    }

    @Test
    fun safeWebviewAspectRatio_infinite_returnsDefault() {
        assertEquals(1.333f, safeWebviewAspectRatio(Float.POSITIVE_INFINITY), 0f)
        assertEquals(1.333f, safeWebviewAspectRatio(Float.NEGATIVE_INFINITY), 0f)
    }
}
