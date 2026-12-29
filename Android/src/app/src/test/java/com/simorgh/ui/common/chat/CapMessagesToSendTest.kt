package com.simorgh.ui.common.chat

import org.junit.Assert.assertEquals
import org.junit.Test

class CapMessagesToSendTest {

    @Test
    fun capMessagesToSend_belowLimit_keepsAllItems() {
        assertEquals(
            listOf("a", "b"),
            capMessagesToSend(listOf("a", "b"), maxCount = 10),
        )
    }

    @Test
    fun capMessagesToSend_atLimit_keepsAllItems() {
        assertEquals(
            listOf(1, 2, 3),
            capMessagesToSend(listOf(1, 2, 3), maxCount = 3),
        )
    }

    @Test
    fun capMessagesToSend_aboveLimit_keepsFirstItemsInOrder() {
        assertEquals(
            listOf("first", "second"),
            capMessagesToSend(listOf("first", "second", "third"), maxCount = 2),
        )
    }

    @Test
    fun capMessagesToSend_emptyList_staysEmpty() {
        assertEquals(
            emptyList<String>(),
            capMessagesToSend(emptyList<String>(), maxCount = 1),
        )
    }
}
