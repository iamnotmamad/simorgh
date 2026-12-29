package com.simorgh.ui.common.chat

import org.junit.Assert.assertEquals
import org.junit.Test

class AudioPlaybackProgressTest {

    @Test
    fun audioPlaybackProgress_start_returnsZero() {
        assertEquals(0f, audioPlaybackProgress(currentFrames = 0, totalFrames = 100), 0f)
    }

    @Test
    fun audioPlaybackProgress_middle_returnsHalf() {
        assertEquals(0.5f, audioPlaybackProgress(currentFrames = 50, totalFrames = 100), 0f)
    }

    @Test
    fun audioPlaybackProgress_end_returnsOne() {
        assertEquals(1f, audioPlaybackProgress(currentFrames = 100, totalFrames = 100), 0f)
    }

    @Test
    fun audioPlaybackProgress_zeroTotal_returnsZero() {
        assertEquals(0f, audioPlaybackProgress(currentFrames = 10, totalFrames = 0), 0f)
    }

    @Test
    fun audioPlaybackProgress_afterEnd_returnsOne() {
        assertEquals(1f, audioPlaybackProgress(currentFrames = 150, totalFrames = 100), 0f)
    }
}
