package com.simorgh.ui.common.chat

import org.junit.Assert.assertEquals
import org.junit.Test

class WaveformChunkEndTest {

    @Test
    fun waveformChunkEnd_middleChunk_returnsStartPlusSize() {
        assertEquals(30, waveformChunkEnd(chunkStart = 20, chunkSize = 10, sampleCount = 100))
    }

    @Test
    fun waveformChunkEnd_finalChunkExact_returnsSampleCount() {
        assertEquals(100, waveformChunkEnd(chunkStart = 90, chunkSize = 10, sampleCount = 100))
    }

    @Test
    fun waveformChunkEnd_pastEnd_returnsSampleCount() {
        assertEquals(100, waveformChunkEnd(chunkStart = 95, chunkSize = 10, sampleCount = 100))
    }

    @Test
    fun waveformChunkEnd_startAtEnd_returnsSampleCount() {
        assertEquals(100, waveformChunkEnd(chunkStart = 100, chunkSize = 10, sampleCount = 100))
    }

    @Test
    fun waveformChunkEnd_startAfterEnd_returnsSampleCount() {
        assertEquals(100, waveformChunkEnd(chunkStart = 110, chunkSize = 10, sampleCount = 100))
    }
}
