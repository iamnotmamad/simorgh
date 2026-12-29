package com.simorgh.ui.common

import org.junit.Assert.assertEquals
import org.junit.Test

class TaskColorIndexTest {

    @Test
    fun taskColorIndex_zeroIndex_returnsZero() {
        assertEquals(0, taskColorIndex(index = 0, colorCount = 4))
    }

    @Test
    fun taskColorIndex_indexInsideRange_returnsSameIndex() {
        assertEquals(2, taskColorIndex(index = 2, colorCount = 4))
    }

    @Test
    fun taskColorIndex_indexEqualToColorCount_wrapsToZero() {
        assertEquals(0, taskColorIndex(index = 4, colorCount = 4))
    }

    @Test
    fun taskColorIndex_indexAboveColorCount_wrapsCyclically() {
        assertEquals(1, taskColorIndex(index = 9, colorCount = 4))
    }

    @Test
    fun taskColorIndex_negativeIndex_returnsZero() {
        assertEquals(0, taskColorIndex(index = -1, colorCount = 4))
        assertEquals(0, taskColorIndex(index = -100, colorCount = 4))
    }
}
