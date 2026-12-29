package com.simorgh.ui.common.chat

import org.junit.Assert.assertEquals
import org.junit.Test

class ImageHistoryDisplaySizeTest {

    @Test
    fun imageHistoryDisplaySize_square_returns200By200() {
        assertEquals(200 to 200, imageHistoryDisplaySize(500, 500))
    }

    @Test
    fun imageHistoryDisplaySize_horizontal_scalesHeight() {
        assertEquals(200 to 100, imageHistoryDisplaySize(400, 200))
    }

    @Test
    fun imageHistoryDisplaySize_vertical_scalesWidth() {
        assertEquals(100 to 200, imageHistoryDisplaySize(200, 400))
    }

    @Test
    fun imageHistoryDisplaySize_fractionalResult_truncates() {
        assertEquals(200 to 132, imageHistoryDisplaySize(300, 199))
    }

    @Test
    fun imageHistoryDisplaySize_extremelyWide_heightIsAtLeastOne() {
        assertEquals(200 to 1, imageHistoryDisplaySize(10_000, 1))
    }

    @Test
    fun imageHistoryDisplaySize_extremelyTall_widthIsAtLeastOne() {
        assertEquals(1 to 200, imageHistoryDisplaySize(1, 10_000))
    }
}
