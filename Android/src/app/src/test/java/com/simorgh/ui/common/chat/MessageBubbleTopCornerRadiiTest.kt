package com.simorgh.ui.common.chat

import org.junit.Assert.assertEquals
import org.junit.Test

class MessageBubbleTopCornerRadiiTest {

    @Test
    fun messageBubbleTopCornerRadii_hardCorner_returnsZeroLeftAndRadiusRight() {
        assertEquals(
            0f to 16f,
            messageBubbleTopCornerRadii(hardCornerAtLeftOrRight = true, radiusPx = 16f),
        )
    }

    @Test
    fun messageBubbleTopCornerRadii_softCorner_returnsRadiusLeftAndZeroRight() {
        assertEquals(
            16f to 0f,
            messageBubbleTopCornerRadii(hardCornerAtLeftOrRight = false, radiusPx = 16f),
        )
    }

    @Test
    fun messageBubbleTopCornerRadii_zeroRadius_returnsZeroForBoth() {
        assertEquals(
            0f to 0f,
            messageBubbleTopCornerRadii(hardCornerAtLeftOrRight = true, radiusPx = 0f),
        )
        assertEquals(
            0f to 0f,
            messageBubbleTopCornerRadii(hardCornerAtLeftOrRight = false, radiusPx = 0f),
        )
    }
}
