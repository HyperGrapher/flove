package com.hypergrapher.flove.core.notifications

import com.hypergrapher.flove.core.model.OpenTarget
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PushMessagesTest {
    private val full =
        mapOf(
            "event_id" to "e1",
            "type" to "thread_message",
            "title_key" to "notif_thread_message_title",
            "body_key" to "notif_thread_message_body",
            "args" to """{"name":"Deniz"}""",
            "open" to "flove://open/questions",
            "silent" to "false",
        )

    @Test
    fun aCompletePushParses() {
        val message = PushMessages.parse(full, collapseKey = "thread:s1")!!
        assertEquals("e1", message.eventId)
        assertEquals("thread_message", message.type)
        assertEquals(mapOf("name" to "Deniz"), message.args)
        assertEquals(OpenTarget.Questions, message.open)
        assertEquals("thread:s1", message.collapseKey)
        assertTrue(!message.silent)
    }

    @Test
    fun aPushWithoutItsKeysIsIgnored() {
        assertNull(PushMessages.parse(full - "event_id"))
        assertNull(PushMessages.parse(full - "title_key"))
        assertNull(PushMessages.parse(full + ("type" to " ")))
    }

    @Test
    fun aMalformedArgsIsNoArgumentsNotACrash() {
        assertEquals(emptyMap<String, String>(), PushMessages.parse(full + ("args" to "{not json"))!!.args)
        assertEquals(emptyMap<String, String>(), PushMessages.parse(full + ("args" to "[1,2]"))!!.args)
    }

    @Test
    fun onlyTheTrueFlagIsSilent() {
        assertTrue(PushMessages.parse(full + ("silent" to "true"))!!.silent)
        assertTrue(!PushMessages.parse(full + ("silent" to "1"))!!.silent)
    }

    @Test
    fun aQuietPushIsMarkedAndNotSilent() {
        val message = PushMessages.parse(full + ("quiet" to "true"))!!
        assertTrue(message.quiet && !message.silent)
        assertTrue(!PushMessages.parse(full)!!.quiet)
    }

    @Test
    fun aRefreshFetchesForTheTypeItNames() {
        val refresh = full + mapOf("type" to "refresh", "args" to "{\"type\":\"mood_cleared\"}", "silent" to "true")
        assertEquals("mood_cleared", PushMessages.parse(refresh)!!.syncType)
        val plain = PushMessages.parse(full)!!
        assertEquals(plain.type, plain.syncType)
    }

    // review M18 M1
    @Test
    fun aRefreshWakesOnlyAPhoneWithAWidget() {
        val refresh = PushMessages.parse(full + mapOf("type" to "refresh", "silent" to "true"))!!
        assertTrue(!refresh.wakesFor(widgetsPlaced = false))
        assertTrue(refresh.wakesFor(widgetsPlaced = true))
        assertTrue(PushMessages.parse(full)!!.wakesFor(widgetsPlaced = false))
    }
}
