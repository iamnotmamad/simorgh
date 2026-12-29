package com.simorgh.ui.common.chat

import org.junit.Assert.assertEquals
import org.junit.Test

class MessageSingleImageSizeTest {

    @Test
    fun messageSingleImageSize_smallerThanMax_returnsOriginalSize() {
        assertEquals(120 to 80, messageSingleImageSize(120, 80, maxSize = 200))
    }

    @Test
    fun messageSingleImageSize_exactlyMax_entersScaling() {
        assertEquals(200 to 100, messageSingleImageSize(200, 100, maxSize = 200))
    }

    @Test
    fun messageSingleImageSize_horizontal_scalesHeight() {
        assertEquals(200 to 100, messageSingleImageSize(400, 200, maxSize = 200))
    }

    @Test
    fun messageSingleImageSize_vertical_scalesWidth() {
        assertEquals(100 to 200, messageSingleImageSize(200, 400, maxSize = 200))
    }

    @Test
    fun messageSingleImageSize_largeSquare_returnsMaxSquare() {
        assertEquals(200 to 200, messageSingleImageSize(500, 500, maxSize = 200))
    }

    @Test
    fun messageSingleImageSize_extremelyWide_heightIsAtLeastOne() {
        assertEquals(200 to 1, messageSingleImageSize(10_000, 1, maxSize = 200))
    }

    @Test
    fun messageSingleImageSize_extremelyTall_widthIsAtLeastOne() {
        assertEquals(1 to 200, messageSingleImageSize(1, 10_000, maxSize = 200))
    }
}
