package com.simorgh.ui.common.modelitem

import com.simorgh.data.ModelDownloadStatus
import com.simorgh.data.ModelDownloadStatusType
import org.junit.Assert.assertEquals
import org.junit.Test

class CalculateDownloadProgressTest {

    @Test
    fun calculateDownloadProgress_nullStatus_returnsZero() {
        assertEquals(0f, calculateDownloadProgress(null), 0.0001f)
    }

    @Test
    fun calculateDownloadProgress_zeroOrNegativeTotal_returnsZero() {
        assertEquals(
            0f,
            calculateDownloadProgress(status(totalBytes = 0L, receivedBytes = 10L)),
            0.0001f,
        )
        assertEquals(
            0f,
            calculateDownloadProgress(status(totalBytes = -100L, receivedBytes = 10L)),
            0.0001f,
        )
    }

    @Test
    fun calculateDownloadProgress_normalRatios() {
        assertEquals(
            0f,
            calculateDownloadProgress(status(totalBytes = 100L, receivedBytes = 0L)),
            0.0001f,
        )
        assertEquals(
            0.5f,
            calculateDownloadProgress(status(totalBytes = 100L, receivedBytes = 50L)),
            0.0001f,
        )
        assertEquals(
            1f,
            calculateDownloadProgress(status(totalBytes = 100L, receivedBytes = 100L)),
            0.0001f,
        )
    }

    @Test
    fun calculateDownloadProgress_receivedAboveTotal_isClampedToOne() {
        assertEquals(
            1f,
            calculateDownloadProgress(status(totalBytes = 100L, receivedBytes = 150L)),
            0.0001f,
        )
    }

    @Test
    fun calculateDownloadProgress_negativeReceived_isClampedToZero() {
        assertEquals(
            0f,
            calculateDownloadProgress(status(totalBytes = 100L, receivedBytes = -10L)),
            0.0001f,
        )
    }

    private fun status(
        totalBytes: Long,
        receivedBytes: Long,
    ): ModelDownloadStatus {
        return ModelDownloadStatus(
            status = ModelDownloadStatusType.IN_PROGRESS,
            totalBytes = totalBytes,
            receivedBytes = receivedBytes,
        )
    }
}
