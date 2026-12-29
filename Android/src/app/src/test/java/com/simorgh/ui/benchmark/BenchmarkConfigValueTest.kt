package com.simorgh.ui.benchmark

import com.simorgh.data.ConfigKey
import org.junit.Assert.assertEquals
import org.junit.Test

class BenchmarkConfigValueTest {

    @Test
    fun getStringConfigValue_existingValue_readsByLabelNotId() {
        val key = ConfigKey(id = "threads_id", label = "Threads")
        val values = mapOf<String, Any>(
            "threads_id" to "wrong",
            "Threads" to 4,
        )

        assertEquals("4", getStringConfigValue(values, key))
    }

    @Test
    fun getStringConfigValue_missingKey_returnsEmptyString() {
        val key = ConfigKey(id = "missing_id", label = "Missing")

        assertEquals("", getStringConfigValue(emptyMap(), key))
    }

    @Test
    fun getIntConfigValue_numericValue_readsByLabelNotId() {
        val key = ConfigKey(id = "threads_id", label = "Threads")
        val values = mapOf<String, Any>(
            "threads_id" to 99,
            "Threads" to 4,
        )

        assertEquals(4, getIntConfigValue(values, key))
    }

    @Test
    fun getIntConfigValue_numericString_convertsToInt() {
        val key = ConfigKey(id = "threads_id", label = "Threads")
        val values = mapOf<String, Any>("Threads" to "8")

        assertEquals(8, getIntConfigValue(values, key))
    }

    @Test
    fun getIntConfigValue_missingKey_returnsZero() {
        val key = ConfigKey(id = "missing_id", label = "Missing")

        assertEquals(0, getIntConfigValue(emptyMap(), key))
    }
}
