package com.simorgh.ui.common.chat

import com.simorgh.proto.ChatSideProto
import org.junit.Assert.assertEquals
import org.junit.Test

class ChatSideFromProtoTest {

    @Test
    fun chatSideFromProto_user_returnsUser() {
        assertEquals(
            ChatSide.USER,
            chatSideFromProto(ChatSideProto.CHAT_SIDE_USER),
        )
    }

    @Test
    fun chatSideFromProto_model_returnsAgent() {
        assertEquals(
            ChatSide.AGENT,
            chatSideFromProto(ChatSideProto.CHAT_SIDE_MODEL),
        )
    }

    @Test
    fun chatSideFromProto_system_returnsSystem() {
        assertEquals(
            ChatSide.SYSTEM,
            chatSideFromProto(ChatSideProto.CHAT_SIDE_SYSTEM),
        )
    }

    @Test
    fun chatSideFromProto_unspecified_returnsAgent() {
        assertEquals(
            ChatSide.AGENT,
            chatSideFromProto(ChatSideProto.CHAT_SIDE_UNSPECIFIED),
        )
    }
}
