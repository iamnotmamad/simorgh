package com.simorgh.ui.common.chat

import java.util.Locale
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test

class RecordingElapsedSecondsLabelTest {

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
    fun recordingElapsedSecondsLabel_zero_returnsZero() {
        assertEquals("0.0", recordingElapsedSecondsLabel(0L))
    }

    @Test
    fun recordingElapsedSecondsLabel_lessThanOneSecond_returnsFraction() {
        assertEquals("0.5", recordingElapsedSecondsLabel(500L))
    }

    @Test
    fun recordingElapsedSecondsLabel_severalSeconds_returnsSeconds() {
        assertEquals("12.0", recordingElapsedSecondsLabel(12_000L))
    }

    @Test
    fun recordingElapsedSecondsLabel_rounding_returnsRoundedValue() {
        assertEquals("1.3", recordingElapsedSecondsLabel(1_260L))
    }

    @Test
    fun recordingElapsedSecondsLabel_negative_returnsNegativeValue() {
        assertEquals("-0.5", recordingElapsedSecondsLabel(-500L))
    }
}
