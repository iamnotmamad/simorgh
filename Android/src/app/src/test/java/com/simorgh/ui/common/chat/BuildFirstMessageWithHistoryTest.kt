package com.simorgh.ui.common.chat

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BuildFirstMessageWithHistoryTest {

    @Test
    fun buildFirstMessageWithHistory_emptyHistory_returnsNull() {
        assertNull(
            buildFirstMessageWithHistory(
                history = emptyList(),
                originalShortMessage = originalMessage(),
            ),
        )
    }

    @Test
    fun buildFirstMessageWithHistory_onlyNonTextHistory_returnsNull() {
        assertNull(
            buildFirstMessageWithHistory(
                history = listOf(ChatMessageInfo(content = "info")),
                originalShortMessage = originalMessage(),
            ),
        )
    }

    @Test
    fun buildFirstMessageWithHistory_userAndAgentHistory_usesExactLabels() {
        val result = buildFirstMessageWithHistory(
            history = listOf(
                ChatMessageText(content = "hello", side = ChatSide.USER),
                ChatMessageText(content = "hi", side = ChatSide.AGENT),
            ),
            originalShortMessage = originalMessage(),
        )

        assertNotNull(result)
        assertEquals(
            "User:\nhello\n\nModel:\nhi\n\nUser:\nnow",
            result!!.content,
        )
    }

    @Test
    fun buildFirstMessageWithHistory_systemHistory_usesModelLabel() {
        val result = buildFirstMessageWithHistory(
            history = listOf(
                ChatMessageText(content = "system note", side = ChatSide.SYSTEM),
            ),
            originalShortMessage = originalMessage(),
        )

        assertNotNull(result)
        assertEquals(
            "Model:\nsystem note\n\nUser:\nnow",
            result!!.content,
        )
    }

    @Test
    fun buildFirstMessageWithHistory_preservesOriginalFields() {
        val original = originalMessage()

        val result = buildFirstMessageWithHistory(
            history = listOf(
                ChatMessageText(content = "hello", side = ChatSide.USER),
            ),
            originalShortMessage = original,
        )

        assertNotNull(result)
        result!!
        assertEquals(original.side, result.side)
        assertEquals(original.latencyMs, result.latencyMs)
        assertEquals(original.isMarkdown, result.isMarkdown)
        assertNull(result.llmBenchmarkResult)
        assertEquals(original.accelerator, result.accelerator)
        assertEquals(original.hideSenderLabel, result.hideSenderLabel)
    }

    @Test
    fun buildFirstMessageWithHistory_multipleMessages_preservesOrderAndSkipsNonText() {
        val result = buildFirstMessageWithHistory(
            history = listOf(
                ChatMessageText(content = "first", side = ChatSide.USER),
                ChatMessageInfo(content = "ignored"),
                ChatMessageText(content = "second", side = ChatSide.AGENT),
                ChatMessageText(content = "third", side = ChatSide.USER),
            ),
            originalShortMessage = originalMessage(),
        )

        assertNotNull(result)
        assertEquals(
            "User:\nfirst\n\nModel:\nsecond\n\nUser:\nthird\n\nUser:\nnow",
            result!!.content,
        )
        assertTrue(result.content.indexOf("first") < result.content.indexOf("second"))
    }

    private fun originalMessage(): ChatMessageText {
        return ChatMessageText(
            content = "now",
            side = ChatSide.USER,
            latencyMs = 12.5f,
            isMarkdown = false,
            llmBenchmarkResult = null,
            accelerator = "gpu",
            hideSenderLabel = true,
        )
    }
}
