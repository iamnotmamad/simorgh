package com.simorgh.ui.common.chat

import org.junit.Assert.assertEquals
import org.junit.Test

class MessageImageGridTest {

    @Test
    fun messageImageGridColumnCount_fourImages_returnsTwo() {
        assertEquals(2, messageImageGridColumnCount(4))
    }

    @Test
    fun messageImageGridColumnCount_twoImages_returnsThree() {
        assertEquals(3, messageImageGridColumnCount(2))
    }

    @Test
    fun messageImageGridColumnCount_threeImages_returnsThree() {
        assertEquals(3, messageImageGridColumnCount(3))
    }

    @Test
    fun messageImageGridColumnCount_fiveImages_returnsThree() {
        assertEquals(3, messageImageGridColumnCount(5))
    }

    @Test
    fun messageImageGridColumnCount_nineImages_returnsThree() {
        assertEquals(3, messageImageGridColumnCount(9))
    }

    @Test
    fun messageImageGridRowCount_zeroImages_returnsZero() {
        assertEquals(0, messageImageGridRowCount(imageCount = 0, columnCount = 3))
    }

    @Test
    fun messageImageGridRowCount_partialRow_roundsUp() {
        assertEquals(2, messageImageGridRowCount(imageCount = 5, columnCount = 3))
    }

    @Test
    fun messageImageGridRowCount_exactRows_returnsRowCount() {
        assertEquals(3, messageImageGridRowCount(imageCount = 9, columnCount = 3))
    }
}
