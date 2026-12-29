package com.simorgh.ui.common

import com.simorgh.data.ValueType
import org.junit.Assert.assertEquals
import org.junit.Test

class GetTextFieldDisplayValueTest {

    @Test
    fun getTextFieldDisplayValue_positiveInt_truncatesFraction() {
        assertEquals("12", getTextFieldDisplayValue(ValueType.INT, 12.9f))
    }

    @Test
    fun getTextFieldDisplayValue_negativeInt_truncatesTowardZero() {
        assertEquals("-12", getTextFieldDisplayValue(ValueType.INT, -12.9f))
    }

    @Test
    fun getTextFieldDisplayValue_float_roundsToOneDecimal() {
        assertEquals("1.3", getTextFieldDisplayValue(ValueType.FLOAT, 1.26f))
        assertEquals("1.2", getTextFieldDisplayValue(ValueType.FLOAT, 1.24f))
    }

    @Test
    fun getTextFieldDisplayValue_double_roundsToOneDecimal() {
        assertEquals("-1.3", getTextFieldDisplayValue(ValueType.DOUBLE, -1.26f))
        assertEquals("2.0", getTextFieldDisplayValue(ValueType.DOUBLE, 2f))
    }

    @Test
    fun getTextFieldDisplayValue_otherType_usesFloatString() {
        assertEquals("1.25", getTextFieldDisplayValue(ValueType.STRING, 1.25f))
    }
}
