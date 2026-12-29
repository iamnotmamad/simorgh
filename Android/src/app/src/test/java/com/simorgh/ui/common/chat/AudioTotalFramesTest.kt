package com.simorgh.ui.common.chat

import org.junit.Assert.assertEquals
import org.junit.Test

class AudioTotalFramesTest {

    @Test
    fun audioTotalFrames_emptyData_returnsZero() {
        assertEquals(0, audioTotalFrames(rawDataSize = 0))
    }

    @Test
    fun audioTotalFrames_oneFrame_returnsOne() {
        assertEquals(1, audioTotalFrames(rawDataSize = 2))
    }

    @Test
    fun audioTotalFrames_multipleFrames_returnsHalfSize() {
        assertEquals(5, audioTotalFrames(rawDataSize = 10))
    }

    @Test
    fun audioTotalFrames_oddByteCount_returnsFloor() {
        assertEquals(5, audioTotalFrames(rawDataSize = 11))
    }

    @Test
    fun audioTotalFrames_largeData_returnsHalfSize() {
        assertEquals(500_000, audioTotalFrames(rawDataSize = 1_000_000))
    }
}
