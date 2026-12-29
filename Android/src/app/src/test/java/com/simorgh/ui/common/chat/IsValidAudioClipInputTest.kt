package com.simorgh.ui.common.chat

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class IsValidAudioClipInputTest {

    @Test
    fun isValidAudioClipInput_validInput_returnsTrue() {
        assertTrue(isValidAudioClipInput(audioByteCount = 32000, sampleRate = 16000))
    }

    @Test
    fun isValidAudioClipInput_zeroBytes_returnsFalse() {
        assertFalse(isValidAudioClipInput(audioByteCount = 0, sampleRate = 16000))
    }

    @Test
    fun isValidAudioClipInput_zeroSampleRate_returnsFalse() {
        assertFalse(isValidAudioClipInput(audioByteCount = 32000, sampleRate = 0))
    }

    @Test
    fun isValidAudioClipInput_negativeBytes_returnsFalse() {
        assertFalse(isValidAudioClipInput(audioByteCount = -1, sampleRate = 16000))
    }

    @Test
    fun isValidAudioClipInput_negativeSampleRate_returnsFalse() {
        assertFalse(isValidAudioClipInput(audioByteCount = 32000, sampleRate = -16000))
    }
}
