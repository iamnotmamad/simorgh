package com.simorgh.ui.common.chat

import org.junit.Assert.assertEquals
import org.junit.Test

class CommonConfigKeysTest {

    @Test
    fun commonConfigKeys_bothEmpty_returnsEmpty() {
        assertEquals(emptyList<String>(), commonConfigKeys(emptySet(), emptySet()))
    }

    @Test
    fun commonConfigKeys_onlyCommonKeysAreReturned() {
        assertEquals(
            listOf("temperature", "topK"),
            commonConfigKeys(
                oldKeys = linkedSetOf("temperature", "oldOnly", "topK"),
                newKeys = linkedSetOf("topK", "temperature", "newOnly"),
            ),
        )
    }

    @Test
    fun commonConfigKeys_preservesOldKeyOrder() {
        assertEquals(
            listOf("first", "second", "third"),
            commonConfigKeys(
                oldKeys = linkedSetOf("first", "second", "third"),
                newKeys = linkedSetOf("third", "first", "second"),
            ),
        )
    }

    @Test
    fun commonConfigKeys_noIntersection_returnsEmpty() {
        assertEquals(
            emptyList<String>(),
            commonConfigKeys(
                oldKeys = linkedSetOf("oldOnly"),
                newKeys = linkedSetOf("newOnly"),
            ),
        )
    }
}
