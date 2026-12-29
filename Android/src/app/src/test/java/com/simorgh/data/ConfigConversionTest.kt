package com.simorgh.data

import org.junit.Assert.assertEquals
import org.junit.Test

class ConfigConversionTest {

    @Test
    fun convertValueToTargetType_intFromNumbersAndBoolean() {
        assertEquals(7, convertValueToTargetType(7, ValueType.INT))
        assertEquals(7, convertValueToTargetType(7L, ValueType.INT))
        assertEquals(7, convertValueToTargetType(7.9f, ValueType.INT))
        assertEquals(-7, convertValueToTargetType(-7.9, ValueType.INT))
        assertEquals(1, convertValueToTargetType(true, ValueType.INT))
        assertEquals(0, convertValueToTargetType(false, ValueType.INT))
    }

    @Test
    fun convertValueToTargetType_intFromString_trimsAndParsesFloatFallback() {
        assertEquals(42, convertValueToTargetType(" 42 ", ValueType.INT))
        assertEquals(42, convertValueToTargetType("42.9", ValueType.INT))
        assertEquals(0, convertValueToTargetType("not-a-number", ValueType.INT))
    }

    @Test
    fun convertValueToTargetType_floatFromNumbersBooleanAndString() {
        assertEquals(7f, convertValueToTargetType(7, ValueType.FLOAT))
        assertEquals(7.5f, convertValueToTargetType(7.5, ValueType.FLOAT))
        assertEquals(1f, convertValueToTargetType(true, ValueType.FLOAT))
        assertEquals(0f, convertValueToTargetType(false, ValueType.FLOAT))
        assertEquals(2.5f, convertValueToTargetType(" 2.5 ", ValueType.FLOAT))
        assertEquals(0f, convertValueToTargetType("invalid", ValueType.FLOAT))
    }

    @Test
    fun convertValueToTargetType_doubleFromNumbersBooleanAndString() {
        assertEquals(7.0, convertValueToTargetType(7L, ValueType.DOUBLE))
        assertEquals(7.5, convertValueToTargetType(7.5f, ValueType.DOUBLE))
        assertEquals(1.0, convertValueToTargetType(true, ValueType.DOUBLE))
        assertEquals(0.0, convertValueToTargetType(false, ValueType.DOUBLE))
        assertEquals(2.5, convertValueToTargetType(" 2.5 ", ValueType.DOUBLE))
        assertEquals(0.0, convertValueToTargetType("invalid", ValueType.DOUBLE))
    }

    @Test
    fun convertValueToTargetType_booleanFromNumbers() {
        assertEquals(true, convertValueToTargetType(1, ValueType.BOOLEAN))
        assertEquals(false, convertValueToTargetType(0, ValueType.BOOLEAN))
        assertEquals(true, convertValueToTargetType(-1L, ValueType.BOOLEAN))
        assertEquals(false, convertValueToTargetType(0L, ValueType.BOOLEAN))
        assertEquals(true, convertValueToTargetType(0.001f, ValueType.BOOLEAN))
        assertEquals(false, convertValueToTargetType(0.0000001f, ValueType.BOOLEAN))
        assertEquals(true, convertValueToTargetType(-0.001, ValueType.BOOLEAN))
        assertEquals(false, convertValueToTargetType(0.0, ValueType.BOOLEAN))
    }

    @Test
    fun convertValueToTargetType_booleanFromString() {
        assertEquals(true, convertValueToTargetType(" true ", ValueType.BOOLEAN))
        assertEquals(true, convertValueToTargetType("1", ValueType.BOOLEAN))
        assertEquals(true, convertValueToTargetType("YES", ValueType.BOOLEAN))
        assertEquals(true, convertValueToTargetType("On", ValueType.BOOLEAN))
        assertEquals(false, convertValueToTargetType("false", ValueType.BOOLEAN))
        assertEquals(false, convertValueToTargetType("0", ValueType.BOOLEAN))
        assertEquals(false, convertValueToTargetType("anything", ValueType.BOOLEAN))
    }

    @Test
    fun convertValueToTargetType_stringUsesToString() {
        assertEquals("42", convertValueToTargetType(42, ValueType.STRING))
        assertEquals("true", convertValueToTargetType(true, ValueType.STRING))
        assertEquals("text", convertValueToTargetType("text", ValueType.STRING))
    }

    @Test
    fun getConfigValueString_floatUsesUsLocaleAndTwoDecimals() {
        val config = NumberSliderConfig(
            key = ConfigKey(id = "temperature", label = "Temperature"),
            sliderMin = 0f,
            sliderMax = 2f,
            defaultValue = 0.7f,
            valueType = ValueType.FLOAT,
        )

        assertEquals("1.25", getConfigValueString(1.25f, config))
        assertEquals("1.20", getConfigValueString(1.2, config))
        assertEquals("0.00", getConfigValueString("not-a-number", config))
    }

    @Test
    fun getConfigValueString_nonFloatUsesStringValue() {
        val config = LabelConfig(
            key = ConfigKey(id = "label", label = "Label"),
            defaultValue = "default",
        )

        assertEquals("hello", getConfigValueString("hello", config))
        assertEquals("42", getConfigValueString(42, config))
    }
}
