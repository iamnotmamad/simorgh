package com.simorgh.customtasks.agentchat

import java.util.Calendar
import java.util.Date
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class ParseStrictDateTest {

    @Test
    fun parseStrictDate_datePattern_returnsDateFields() {
        val date = IntentHandler.parseStrictDate(
            value = "2026-12-29",
            pattern = "yyyy-MM-dd",
        )

        assertNotNull(date)
        assertDateFields(
            date = date!!,
            year = 2026,
            month = Calendar.DECEMBER,
            day = 29,
            hour = 0,
            minute = 0,
            second = 0,
        )
    }

    @Test
    fun parseStrictDate_dateTimePattern_returnsDateAndTimeFields() {
        val date = IntentHandler.parseStrictDate(
            value = "2026-12-29T04:30:15",
            pattern = "yyyy-MM-dd'T'HH:mm:ss",
        )

        assertNotNull(date)
        assertDateFields(
            date = date!!,
            year = 2026,
            month = Calendar.DECEMBER,
            day = 29,
            hour = 4,
            minute = 30,
            second = 15,
        )
    }

    @Test
    fun parseStrictDate_impossibleDate_returnsNull() {
        assertNull(
            IntentHandler.parseStrictDate(
                value = "2026-02-31",
                pattern = "yyyy-MM-dd",
            ),
        )
    }

    @Test
    fun parseStrictDate_trailingSuffix_returnsNull() {
        assertNull(
            IntentHandler.parseStrictDate(
                value = "2026-12-29extra",
                pattern = "yyyy-MM-dd",
            ),
        )
        assertNull(
            IntentHandler.parseStrictDate(
                value = "2026-12-29T04:30:15Z",
                pattern = "yyyy-MM-dd'T'HH:mm:ss",
            ),
        )
    }

    @Test
    fun parseStrictDate_emptyValue_returnsNull() {
        assertNull(
            IntentHandler.parseStrictDate(
                value = "",
                pattern = "yyyy-MM-dd",
            ),
        )
    }

    @Test
    fun parseStrictDate_mismatchedPattern_returnsNull() {
        assertNull(
            IntentHandler.parseStrictDate(
                value = "29/12/2026",
                pattern = "yyyy-MM-dd",
            ),
        )
        assertNull(
            IntentHandler.parseStrictDate(
                value = "2026-12-29",
                pattern = "yyyy-MM-dd'T'HH:mm:ss",
            ),
        )
    }

    private fun assertDateFields(
        date: Date,
        year: Int,
        month: Int,
        day: Int,
        hour: Int,
        minute: Int,
        second: Int,
    ) {
        val calendar = Calendar.getInstance().apply { time = date }

        assertEquals(year, calendar.get(Calendar.YEAR))
        assertEquals(month, calendar.get(Calendar.MONTH))
        assertEquals(day, calendar.get(Calendar.DAY_OF_MONTH))
        assertEquals(hour, calendar.get(Calendar.HOUR_OF_DAY))
        assertEquals(minute, calendar.get(Calendar.MINUTE))
        assertEquals(second, calendar.get(Calendar.SECOND))
    }
}
