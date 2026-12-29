package com.simorgh.ui.common.chat

import com.simorgh.data.ModelDownloadStatusType
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ModelDownloadingStatusTest {

    @Test
    fun isModelDownloadingStatus_null_returnsFalse() {
        assertFalse(isModelDownloadingStatus(null))
    }

    @Test
    fun isModelDownloadingStatus_notDownloaded_returnsFalse() {
        assertFalse(isModelDownloadingStatus(ModelDownloadStatusType.NOT_DOWNLOADED))
    }

    @Test
    fun isModelDownloadingStatus_partiallyDownloaded_returnsTrue() {
        assertTrue(isModelDownloadingStatus(ModelDownloadStatusType.PARTIALLY_DOWNLOADED))
    }

    @Test
    fun isModelDownloadingStatus_inProgress_returnsTrue() {
        assertTrue(isModelDownloadingStatus(ModelDownloadStatusType.IN_PROGRESS))
    }

    @Test
    fun isModelDownloadingStatus_unzipping_returnsTrue() {
        assertTrue(isModelDownloadingStatus(ModelDownloadStatusType.UNZIPPING))
    }

    @Test
    fun isModelDownloadingStatus_succeeded_returnsFalse() {
        assertFalse(isModelDownloadingStatus(ModelDownloadStatusType.SUCCEEDED))
    }

    @Test
    fun isModelDownloadingStatus_failed_returnsFalse() {
        assertFalse(isModelDownloadingStatus(ModelDownloadStatusType.FAILED))
    }
}
