package com.simorgh.data

import org.junit.Assert.assertEquals
import org.junit.Test

class ConfigValueTest {

    @Test
    fun getIntConfigValue_null_returnsDefault() {
        assertEquals(42, getIntConfigValue(null, default = 42))
    }

    @Test
    fun getIntConfigValue_intValue_returnsValue() {
        assertEquals(7, getIntConfigValue(ConfigValue.IntValue(7), default = 42))
    }

    @Test
    fun getIntConfigValue_floatValue_truncatesTowardZero() {
        assertEquals(3, getIntConfigValue(ConfigValue.FloatValue(3.9f), default = 42))
        assertEquals(-3, getIntConfigValue(ConfigValue.FloatValue(-3.9f), default = 42))
    }

    @Test
    fun getIntConfigValue_stringValue_returnsZero() {
        assertEquals(0, getIntConfigValue(ConfigValue.StringValue("7"), default = 42))
    }

    @Test
    fun getFloatConfigValue_null_returnsDefault() {
        assertEquals(1.5f, getFloatConfigValue(null, default = 1.5f), 0.0f)
    }

    @Test
    fun getFloatConfigValue_intValue_convertsToFloat() {
        assertEquals(7.0f, getFloatConfigValue(ConfigValue.IntValue(7), default = 1.5f), 0.0f)
    }

    @Test
    fun getFloatConfigValue_floatValue_returnsValue() {
        assertEquals(2.25f, getFloatConfigValue(ConfigValue.FloatValue(2.25f), default = 1.5f), 0.0f)
    }

    @Test
    fun getFloatConfigValue_stringValue_returnsZero() {
        assertEquals(0.0f, getFloatConfigValue(ConfigValue.StringValue("2.25"), default = 1.5f), 0.0f)
    }

    @Test
    fun getStringConfigValue_null_returnsDefault() {
        assertEquals("fallback", getStringConfigValue(null, default = "fallback"))
    }

    @Test
    fun getStringConfigValue_intValue_returnsDecimalText() {
        assertEquals("7", getStringConfigValue(ConfigValue.IntValue(7), default = "fallback"))
    }

    @Test
    fun getStringConfigValue_floatValue_returnsDecimalText() {
        assertEquals("2.25", getStringConfigValue(ConfigValue.FloatValue(2.25f), default = "fallback"))
    }

    @Test
    fun getStringConfigValue_stringValue_returnsValue() {
        assertEquals("simorgh", getStringConfigValue(ConfigValue.StringValue("simorgh"), default = "fallback"))
    }
}
