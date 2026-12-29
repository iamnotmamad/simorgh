package com.simorgh.ui.common.chat

import org.junit.Assert.assertEquals
import org.junit.Test

class ClampZoomScaleTest {

    @Test
    fun clampZoomScale_normalScale_returnsSameScale() {
        assertEquals(2f, clampZoomScale(2f, minScale = 1f, maxScale = 4f), 0f)
    }

    @Test
    fun clampZoomScale_exactlyMin_returnsMin() {
        assertEquals(1f, clampZoomScale(1f, minScale = 1f, maxScale = 4f), 0f)
    }

    @Test
    fun clampZoomScale_exactlyMax_returnsMax() {
        assertEquals(4f, clampZoomScale(4f, minScale = 1f, maxScale = 4f), 0f)
    }

    @Test
    fun clampZoomScale_belowMin_clampsToMin() {
        assertEquals(1f, clampZoomScale(0.5f, minScale = 1f, maxScale = 4f), 0f)
    }

    @Test
    fun clampZoomScale_aboveMax_clampsToMax() {
        assertEquals(4f, clampZoomScale(5f, minScale = 1f, maxScale = 4f), 0f)
    }

    @Test
    fun clampZoomScale_nan_returnsMin() {
        assertEquals(1f, clampZoomScale(Float.NaN, minScale = 1f, maxScale = 4f), 0f)
    }
}
