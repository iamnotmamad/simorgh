package com.simorgh.customtasks.agentchat

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class IntentActionTest {

    @Test
    fun from_validActions_returnMatchingEnumValues() {
        assertEquals(IntentAction.SEND_EMAIL, IntentAction.from("send_email"))
        assertEquals(IntentAction.SEND_SMS, IntentAction.from("send_sms"))
        assertEquals(
            IntentAction.CREATE_CALENDAR_EVENT,
            IntentAction.from("create_calendar_event"),
        )
        assertEquals(
            IntentAction.READ_CALENDAR_EVENTS,
            IntentAction.from("read_calendar_events"),
        )
        assertEquals(
            IntentAction.GET_CURRENT_DATE_AND_TIME,
            IntentAction.from("get_current_date_and_time"),
        )
        assertEquals(
            IntentAction.SCHEDULE_NOTIFICATION,
            IntentAction.from("schedule_notification"),
        )
    }

    @Test
    fun from_uppercaseAction_returnsNull() {
        assertNull(IntentAction.from("SEND_EMAIL"))
        assertNull(IntentAction.from("Send_Email"))
    }

    @Test
    fun from_actionWithOuterSpaces_returnsNull() {
        assertNull(IntentAction.from(" send_email"))
        assertNull(IntentAction.from("send_email "))
        assertNull(IntentAction.from(" send_email "))
    }

    @Test
    fun from_emptyAction_returnsNull() {
        assertNull(IntentAction.from(""))
    }

    @Test
    fun from_unknownAction_returnsNull() {
        assertNull(IntentAction.from("delete_email"))
        assertNull(IntentAction.from("unknown"))
    }
}
