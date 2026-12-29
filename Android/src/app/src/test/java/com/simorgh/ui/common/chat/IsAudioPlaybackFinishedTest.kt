package com.simorgh.ui.common.chat

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class IsAudioPlaybackFinishedTest {

    @Test
    fun isAudioPlaybackFinished_start_returnsFalse() {
        assertFalse(isAudioPlaybackFinished(currentFrames = 0, totalFrames = 100))
    }

    @Test
    fun isAudioPlaybackFinished_middle_returnsFalse() {
        assertFalse(isAudioPlaybackFinished(currentFrames = 50, totalFrames = 100))
    }

    @Test
    fun isAudioPlaybackFinished_exactEnd_returnsTrue() {
        assertTrue(isAudioPlaybackFinished(currentFrames = 100, totalFrames = 100))
    }

    @Test
    fun isAudioPlaybackFinished_afterEnd_returnsTrue() {
        assertTrue(isAudioPlaybackFinished(currentFrames = 150, totalFrames = 100))
    }

    @Test
    fun isAudioPlaybackFinished_zeroTotal_returnsTrue() {
        assertTrue(isAudioPlaybackFinished(currentFrames = 0, totalFrames = 0))
    }
}
