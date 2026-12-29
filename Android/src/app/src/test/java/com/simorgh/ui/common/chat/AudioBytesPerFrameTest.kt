package com.simorgh.ui.common.chat

import org.junit.Assert.assertEquals
import org.junit.Test

class AudioBytesPerFrameTest {

    @Test
    fun audioBytesPerFrame_oneBytePerSample_returnsOne() {
        assertEquals(1, audioBytesPerFrame(bytesPerSample = 1))
    }

    @Test
    fun audioBytesPerFrame_twoBytesPerSample_returnsTwo() {
        assertEquals(2, audioBytesPerFrame(bytesPerSample = 2))
    }

    @Test
    fun audioBytesPerFrame_threeBytesPerSample_returnsThree() {
        assertEquals(3, audioBytesPerFrame(bytesPerSample = 3))
    }

    @Test
    fun audioBytesPerFrame_fourBytesPerSample_returnsFour() {
        assertEquals(4, audioBytesPerFrame(bytesPerSample = 4))
    }

    @Test
    fun audioBytesPerFrame_zeroBytesPerSample_returnsZero() {
        assertEquals(0, audioBytesPerFrame(bytesPerSample = 0))
    }
}
