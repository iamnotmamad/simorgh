package com.simorgh.ui.common.chat

import org.junit.Assert.assertEquals
import org.junit.Test

class ModelDownloadProgressTest {

    @Test
    fun modelDownloadProgress_zeroReceived_returnsZero() {
        assertEquals(
            0f,
            modelDownloadProgress(receivedBytes = 0L, totalBytes = 100L, fallbackTotalBytes = 200L),
            0f,
        )
    }

    @Test
    fun modelDownloadProgress_halfReceived_returnsHalf() {
        assertEquals(
            0.5f,
            modelDownloadProgress(receivedBytes = 50L, totalBytes = 100L, fallbackTotalBytes = 200L),
            0f,
        )
    }

    @Test
    fun modelDownloadProgress_fullReceived_returnsOne() {
        assertEquals(
            1f,
            modelDownloadProgress(receivedBytes = 100L, totalBytes = 100L, fallbackTotalBytes = 200L),
            0f,
        )
    }

    @Test
    fun modelDownloadProgress_receivedAboveTotal_clampsToOne() {
        assertEquals(
            1f,
            modelDownloadProgress(receivedBytes = 150L, totalBytes = 100L, fallbackTotalBytes = 200L),
            0f,
        )
    }

    @Test
    fun modelDownloadProgress_zeroTotal_usesFallbackTotal() {
        assertEquals(
            0.5f,
            modelDownloadProgress(receivedBytes = 50L, totalBytes = 0L, fallbackTotalBytes = 100L),
            0f,
        )
    }

    @Test
    fun modelDownloadProgress_bothTotalsZero_returnsZero() {
        assertEquals(
            0f,
            modelDownloadProgress(receivedBytes = 50L, totalBytes = 0L, fallbackTotalBytes = 0L),
            0f,
        )
    }
}
