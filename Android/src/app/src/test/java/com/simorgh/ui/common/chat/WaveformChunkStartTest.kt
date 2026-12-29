package com.simorgh.ui.common.chat

import org.junit.Assert.assertEquals
import org.junit.Test

class WaveformChunkStartTest {

    @Test
    fun waveformChunkStart_zeroIndex_returnsZero() {
        assertEquals(0, waveformChunkStart(index = 0, chunkSize = 10))
    }

    @Test
    fun waveformChunkStart_middleIndex_returnsProduct() {
        assertEquals(50, waveformChunkStart(index = 5, chunkSize = 10))
    }

    @Test
    fun waveformChunkStart_finalIndex_returnsProduct() {
        assertEquals(90, waveformChunkStart(index = 9, chunkSize = 10))
    }

    @Test
    fun waveformChunkStart_chunkSizeOne_returnsIndex() {
        assertEquals(7, waveformChunkStart(index = 7, chunkSize = 1))
    }

    @Test
    fun waveformChunkStart_chunkSizeZero_returnsZero() {
        assertEquals(0, waveformChunkStart(index = 7, chunkSize = 0))
    }
}
