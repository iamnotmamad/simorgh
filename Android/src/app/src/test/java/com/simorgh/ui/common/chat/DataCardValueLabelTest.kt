package com.simorgh.ui.common.chat

import java.util.Locale
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test

class DataCardValueLabelTest {

    private lateinit var originalLocale: Locale

    @Before
    fun setUp() {
        originalLocale = Locale.getDefault()
        Locale.setDefault(Locale.US)
    }

    @After
    fun tearDown() {
        Locale.setDefault(originalLocale)
    }

    @Test
    fun dataCardValueLabel_placeholder_returnsDash() {
        assertEquals("-", dataCardValueLabel(value = 12.34f, showPlaceholder = true))
    }

    @Test
    fun dataCardValueLabel_nullValue_returnsDash() {
        assertEquals("-", dataCardValueLabel(value = null, showPlaceholder = false))
    }

    @Test
    fun dataCardValueLabel_value_formatsTwoDecimals() {
        assertEquals("12.30", dataCardValueLabel(value = 12.3f, showPlaceholder = false))
    }

    @Test
    fun dataCardValueLabel_value_roundsToTwoDecimals() {
        assertEquals("12.35", dataCardValueLabel(value = 12.345f, showPlaceholder = false))
    }
}
