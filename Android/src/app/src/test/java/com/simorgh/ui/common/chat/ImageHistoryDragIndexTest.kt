package com.simorgh.ui.common.chat

import org.junit.Assert.assertEquals
import org.junit.Test

class ImageHistoryDragIndexTest {

    @Test
    fun imageHistoryDragIndex_normalMovement_addsDragValue() {
        assertEquals(2, imageHistoryDragIndex(savedIndex = 1, dragValue = 1.2f, itemCount = 5))
    }

    @Test
    fun imageHistoryDragIndex_positiveFraction_truncates() {
        assertEquals(1, imageHistoryDragIndex(savedIndex = 1, dragValue = 0.9f, itemCount = 5))
    }

    @Test
    fun imageHistoryDragIndex_negativeFraction_truncates() {
        assertEquals(1, imageHistoryDragIndex(savedIndex = 2, dragValue = -0.9f, itemCount = 5))
    }

    @Test
    fun imageHistoryDragIndex_belowZero_clampsToZero() {
        assertEquals(0, imageHistoryDragIndex(savedIndex = 0, dragValue = -5f, itemCount = 5))
    }

    @Test
    fun imageHistoryDragIndex_aboveLastIndex_clampsToLastIndex() {
        assertEquals(4, imageHistoryDragIndex(savedIndex = 3, dragValue = 5f, itemCount = 5))
    }

    @Test
    fun imageHistoryDragIndex_zeroItems_returnsZero() {
        assertEquals(0, imageHistoryDragIndex(savedIndex = 0, dragValue = 1f, itemCount = 0))
    }

    @Test
    fun imageHistoryDragIndex_negativeItemCount_returnsZero() {
        assertEquals(0, imageHistoryDragIndex(savedIndex = 0, dragValue = 1f, itemCount = -1))
    }
}
