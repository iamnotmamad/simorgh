package com.simorgh.ui.common.chat

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LatencyLabelTest {

    @Test
    fun latencyLabel_negative_returnsNull() {
        assertNull(latencyLabel(-1f))
    }

    @Test
    fun latencyLabel_zero_returnsZeroMilliseconds() {
        assertEquals("0 ms", latencyLabel(0f))
    }

    @Test
    fun latencyLabel_milliseconds_returnsMilliseconds() {
        assertEquals("123 ms", latencyLabel(123f))
    }

    @Test
    fun latencyLabel_seconds_returnsSeconds() {
        assertEquals("1.2 s", latencyLabel(1234f))
    }
}
