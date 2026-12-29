package com.simorgh.ui.common.chat

import com.simorgh.proto.ChatSideProto
import org.junit.Assert.assertEquals
import org.junit.Test

class MapChatSideTest {

    @Test
    fun mapChatSide_user_returnsChatSideUser() {
        assertEquals(
            ChatSideProto.CHAT_SIDE_USER,
            mapChatSide(ChatSide.USER),
        )
    }

    @Test
    fun mapChatSide_agent_returnsChatSideModel() {
        assertEquals(
            ChatSideProto.CHAT_SIDE_MODEL,
            mapChatSide(ChatSide.AGENT),
        )
    }

    @Test
    fun mapChatSide_system_returnsChatSideSystem() {
        assertEquals(
            ChatSideProto.CHAT_SIDE_SYSTEM,
            mapChatSide(ChatSide.SYSTEM),
        )
    }
}
