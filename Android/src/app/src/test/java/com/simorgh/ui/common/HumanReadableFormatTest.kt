package com.simorgh.ui.common

import org.junit.Assert.assertEquals
import org.junit.Test

class HumanReadableFormatTest {

    @Test
    fun humanReadableSize_byteBoundaries() {
        assertEquals("999 B", 999L.humanReadableSize())
        assertEquals("1.0 kB", 1_000L.humanReadableSize())
        assertEquals("1.0 KiB", 1_024L.humanReadableSize(si = false))
    }

    @Test
    fun humanReadableSize_siUnits() {
        assertEquals("1.5 MB", 1_500_000L.humanReadableSize())
        assertEquals("1.2 GB", 1_234_567_890L.humanReadableSize())
    }

    @Test
    fun humanReadableSize_binaryUnits() {
        assertEquals(
            "1.5 MiB",
            1_572_864L.humanReadableSize(si = false),
        )
        assertEquals(
            "1.5 GiB",
            1_610_612_736L.humanReadableSize(si = false),
        )
    }

    @Test
    fun humanReadableSize_extraDecimalOnlyForGbAndAbove() {
        assertEquals(
            "1.2 MB",
            1_234_567L.humanReadableSize(extraDecimalForGbAndAbove = true),
        )
        assertEquals(
            "1.23 GB",
            1_234_567_890L.humanReadableSize(extraDecimalForGbAndAbove = true),
        )
        assertEquals(
            "1.23 GiB",
            1_324_997_416L.humanReadableSize(
                si = false,
                extraDecimalForGbAndAbove = true,
            ),
        )
    }

    @Test
    fun humanReadableDuration_boundaries() {
        assertEquals("999 ms", 999f.humanReadableDuration())
        assertEquals("1.0 s", 1_000f.humanReadableDuration())
        assertEquals("59.9 s", 59_900f.humanReadableDuration())
        assertEquals("1.0 min", 60_000f.humanReadableDuration())
        assertEquals("59.9 min", 3_594_000f.humanReadableDuration())
        assertEquals("1.0 h", 3_600_000f.humanReadableDuration())
    }

    @Test
    fun formatToHourMinSecond_negativeAndSubSecond() {
        assertEquals("-", (-1L).formatToHourMinSecond())
        assertEquals("0 sec", 0L.formatToHourMinSecond())
        assertEquals("0 sec", 999L.formatToHourMinSecond())
    }

    @Test
    fun formatToHourMinSecond_secondsMinutesAndHours() {
        assertEquals("5 sec", 5_000L.formatToHourMinSecond())
        assertEquals("1 min 5 sec", 65_000L.formatToHourMinSecond())
        assertEquals("1 h", 3_600_000L.formatToHourMinSecond())
        assertEquals("1 h 2 min 3 sec", 3_723_000L.formatToHourMinSecond())
    }
}
