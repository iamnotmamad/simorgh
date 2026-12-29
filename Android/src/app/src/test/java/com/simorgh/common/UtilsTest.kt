package com.simorgh.common

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UtilsTest {

    @Test
    fun cleanUpMediapipeTaskErrorMessage_withoutTrace_returnsMessage() {
        assertEquals(
            "model failed to load",
            cleanUpMediapipeTaskErrorMessage("model failed to load"),
        )
    }

    @Test
    fun cleanUpMediapipeTaskErrorMessage_withTrace_stripsTrace() {
        assertEquals(
            "model failed to load\n",
            cleanUpMediapipeTaskErrorMessage(
                "model failed to load\n=== Source Location Trace ===\nfile.cc:1",
            ),
        )
    }

    @Test
    fun cleanUpMediapipeTaskErrorMessage_tooLong_returnsPersianHint() {
        assertEquals(
            "متن ورودی بیش از حد طولانی است. لطفاً متن را کوتاه کنید.",
            cleanUpMediapipeTaskErrorMessage("Input is TOO LONG for this model"),
        )
    }

    @Test
    fun processLlmResponse_replacesEscapedNewlines() {
        assertEquals("line one\nline two", processLlmResponse("line one\\nline two"))
    }

    @Test
    fun processLlmResponse_withoutEscapedNewlines_returnsSameText() {
        assertEquals("plain response", processLlmResponse("plain response"))
    }

    @Test
    fun calculatePeakAmplitude_emptyBuffer_returnsZero() {
        assertEquals(0, calculatePeakAmplitude(ByteArray(0), bytesRead = 0))
    }

    @Test
    fun calculatePeakAmplitude_littleEndianSamples_returnsLargestAbsoluteValue() {
        // Samples: 100, -2000, 500 as little-endian 16-bit values.
        val buffer = byteArrayOf(
            0x64, 0x00,
            0x30, 0xF8.toByte(),
            0xF4.toByte(), 0x01,
        )

        assertEquals(2000, calculatePeakAmplitude(buffer, bytesRead = buffer.size))
    }

    @Test
    fun calculatePeakAmplitude_respectsBytesRead() {
        // Samples: 100, -2000; only the first sample is inside bytesRead.
        val buffer = byteArrayOf(
            0x64, 0x00,
            0x30, 0xF8.toByte(),
        )

        assertEquals(100, calculatePeakAmplitude(buffer, bytesRead = 2))
    }

    @Test
    fun calculatePeakAmplitude_minimumShort_returns32768() {
        // Sample: -32768 as a little-endian 16-bit value.
        val buffer = byteArrayOf(0x00, 0x80.toByte())

        assertEquals(32768, calculatePeakAmplitude(buffer, bytesRead = buffer.size))
    }

    @Test
    fun convertStringToJsonObject_validObject_parsesAllValueTypes() {
        val result = convertStringToJsonObject(
            """{"name":"Simorgh","count":42,"enabled":true,"missing":null,"nested":{"value":"x"}}""",
        )

        assertEquals("Simorgh", result.get("name").asString)
        assertEquals(42, result.get("count").asInt)
        assertTrue(result.get("enabled").asBoolean)
        assertTrue(result.get("missing").isJsonNull)
        assertEquals("x", result.getAsJsonObject("nested").get("value").asString)
    }

    @Test
    fun convertStringToJsonObject_emptyObject_returnsEmptyObject() {
        val result = convertStringToJsonObject("{}")

        assertTrue(result.entrySet().isEmpty())
    }

    @Test
    fun convertStringToJsonObject_malformedJson_returnsEmptyObject() {
        val result = convertStringToJsonObject("""{"name":""")

        assertTrue(result.entrySet().isEmpty())
    }

    @Test
    fun convertStringToJsonObject_array_returnsEmptyObject() {
        val result = convertStringToJsonObject("""["a","b"]""")

        assertTrue(result.entrySet().isEmpty())
    }

    @Test
    fun convertStringToJsonObject_primitiveValues_returnEmptyObject() {
        assertTrue(convertStringToJsonObject(""""text"""").entrySet().isEmpty())
        assertTrue(convertStringToJsonObject("42").entrySet().isEmpty())
        assertTrue(convertStringToJsonObject("true").entrySet().isEmpty())
        assertFalse(convertStringToJsonObject("""{"value":true}""").entrySet().isEmpty())
    }

    @Test
    fun convertStringToJsonObject_emptyString_returnsEmptyObject() {
        val result = convertStringToJsonObject("")

        assertTrue(result.entrySet().isEmpty())
    }
}
