package com.simorgh.ui.common.chat

import java.util.Locale
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test

class AudioDurationLabelTest {

    private lateinit var previousLocale: Locale

    @Before
    fun setUp() {
        previousLocale = Locale.getDefault()
        Locale.setDefault(Locale.US)
    }

    @After
    fun tearDown() {
        Locale.setDefault(previousLocale)
    }

    @Test
    fun audioDurationLabel_zero_returnsZeroSeconds() {
        assertEquals("0.0s", audioDurationLabel(0.0))
    }

    @Test
    fun audioDurationLabel_lessThanOneSecond_returnsFraction() {
        assertEquals("0.5s", audioDurationLabel(0.5))
    }

    @Test
    fun audioDurationLabel_severalSeconds_returnsSeconds() {
        assertEquals("12.0s", audioDurationLabel(12.0))
    }

    @Test
    fun audioDurationLabel_rounding_returnsRoundedValue() {
        assertEquals("1.3s", audioDurationLabel(1.26))
    }

    @Test
    fun audioDurationLabel_nan_returnsNanSeconds() {
        assertEquals("NaNs", audioDurationLabel(Double.NaN))
    }
}
