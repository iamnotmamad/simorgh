package com.simorgh.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DownloadDurationTest {

    @Test
    fun shouldRecordDownloadStart_missingOrInvalidStart_returnsTrue() {
        assertTrue(shouldRecordDownloadStart(0L))
        assertTrue(shouldRecordDownloadStart(-1L))
    }

    @Test
    fun shouldRecordDownloadStart_existingStart_returnsFalse() {
        assertFalse(shouldRecordDownloadStart(1_000L))
    }

    @Test
    fun validDownloadDurationMillis_zeroStart_returnsNull() {
        assertNull(validDownloadDurationMillis(startTimeMillis = 0L, nowMillis = 10_000L))
    }

    @Test
    fun validDownloadDurationMillis_futureStart_returnsNull() {
        assertNull(validDownloadDurationMillis(startTimeMillis = 11_000L, nowMillis = 10_000L))
    }

    @Test
    fun validDownloadDurationMillis_equalStartAndNow_returnsZero() {
        assertEquals(
            0L,
            validDownloadDurationMillis(startTimeMillis = 10_000L, nowMillis = 10_000L),
        )
    }

    @Test
    fun validDownloadDurationMillis_normalDuration_returnsDifference() {
        assertEquals(
            2_500L,
            validDownloadDurationMillis(startTimeMillis = 7_500L, nowMillis = 10_000L),
        )
    }
}
