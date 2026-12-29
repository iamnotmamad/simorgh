package com.simorgh.ui.common.chat

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ShouldUpdatePlaybackProgressTest {

    @Test
    fun shouldUpdatePlaybackProgress_sameTime_returnsFalse() {
        assertFalse(shouldUpdatePlaybackProgress(currentMs = 1000L, lastUpdateMs = 1000L))
    }

    @Test
    fun shouldUpdatePlaybackProgress_lessThanThirtyMs_returnsFalse() {
        assertFalse(shouldUpdatePlaybackProgress(currentMs = 1029L, lastUpdateMs = 1000L))
    }

    @Test
    fun shouldUpdatePlaybackProgress_exactlyThirtyMs_returnsFalse() {
        assertFalse(shouldUpdatePlaybackProgress(currentMs = 1030L, lastUpdateMs = 1000L))
    }

    @Test
    fun shouldUpdatePlaybackProgress_moreThanThirtyMs_returnsTrue() {
        assertTrue(shouldUpdatePlaybackProgress(currentMs = 1031L, lastUpdateMs = 1000L))
    }

    @Test
    fun shouldUpdatePlaybackProgress_earlierTime_returnsFalse() {
        assertFalse(shouldUpdatePlaybackProgress(currentMs = 900L, lastUpdateMs = 1000L))
    }
}
