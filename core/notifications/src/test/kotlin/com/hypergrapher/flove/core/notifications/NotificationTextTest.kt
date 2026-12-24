package com.hypergrapher.flove.core.notifications

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class NotificationTextTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val text = NotificationText(context)

    private fun message(
        titleKey: String,
        bodyKey: String = "notif_question_answered_body",
        args: Map<String, String> = mapOf("name" to "Deniz"),
    ) = PushMessage(
        eventId = "e",
        type = "question_answered",
        titleKey = titleKey,
        bodyKey = bodyKey,
        args = args,
        openLink = null,
        open = null,
        silent = false,
        collapseKey = null,
    )

    @Test
    fun theServerKeysResolveWithThePartnersName() {
        assertEquals("Deniz answered a question", text.title(message("notif_question_answered_title")))
        assertEquals("Tap to open today's questions.", text.body(message("notif_question_answered_title")))
    }

    @Test
    fun aKeyThisVersionDoesNotKnowFallsBackToTheGenericLine() {
        val unknown = message("notif_from_the_future_title")
        assertEquals("Something new in Flove", text.title(unknown))
        assertEquals(
            "Open Flove to see it.",
            text.body(message("notif_from_the_future_title", "notif_from_the_future_body")),
        )
    }

    @Test
    fun aKeyThatIsNotANotificationKeyFallsBackToo() {
        assertEquals("Something new in Flove", text.title(message("app_name")))
    }

    // review 2026-12-19: the push names the feeling itself
    @Test
    fun aFeelingPushTitleIsTheSentenceForItsMood() {
        val args = mapOf("name" to "Deniz", "mood" to "tired")
        assertEquals("Deniz is feeling tired", text.title(message("notif_mood_set_title", args = args)))
        assertEquals(
            "Deniz misses you",
            text.title(message("notif_mood_set_title", args = args + ("mood" to "miss_you"))),
        )
        assertEquals("Tap to see it on Home.", text.body(message("notif_mood_set_title", "notif_mood_set_body", args)))
    }

    @Test
    fun aFeelingPushWithoutAKnownMoodKeepsTheGenericTitle() {
        assertEquals("Deniz shared how they feel", text.title(message("notif_mood_set_title")))
        val unknown = mapOf("name" to "Deniz", "mood" to "from_the_future")
        assertEquals("Deniz shared how they feel", text.title(message("notif_mood_set_title", args = unknown)))
    }

    @Test
    fun everyMoodKeyHasASentence() {
        for (key in com.hypergrapher.flove.core.model.rituals.MoodKeys.all) {
            val title = text.title(message("notif_mood_set_title", args = mapOf("name" to "Deniz", "mood" to key)))
            assertTrue(
                "no sentence for $key: $title",
                title.startsWith("Deniz ") && title != "Deniz shared how they feel",
            )
        }
    }

    @Test
    fun theMemoryPushesHaveTheirOwnTextsOnThePartnerChannel() {
        val created = message("notif_memory_created_title", "notif_memory_created_body")
        assertEquals("Deniz added a memory", text.title(created))
        assertEquals("Tap to see it and write your side.", text.body(created))
        val side = message("notif_memory_side_added_title", "notif_memory_side_added_body")
        assertEquals("Deniz wrote their side of a memory", text.title(side))
        assertEquals("Tap to read both sides.", text.body(side))
        assertEquals(NotificationChannels.PARTNER, NotificationChannels.channelFor("memory_created"))
        assertEquals(NotificationChannels.PARTNER, NotificationChannels.channelFor("memory_side_added"))
    }

    @Test
    fun theAskPushHasItsOwnTexts() {
        val ask = message("notif_feeling_asked_title", "notif_feeling_asked_body")
        assertEquals("Deniz wants to know how you're feeling", text.title(ask))
        assertEquals("Tap to share how you feel.", text.body(ask))
        assertTrue(NotificationChannels.channelFor("feeling_asked") == NotificationChannels.PARTNER)
    }

    @Test
    fun theChannelNamesAreCreatedAndAvailable() {
        NotificationChannels.create(context)
        assertTrue(NotificationChannels.channelFor("question_answered") == NotificationChannels.PARTNER)
        assertTrue(NotificationChannels.channelFor("new_day") == NotificationChannels.REMINDERS)
        assertTrue(NotificationChannels.channelFor("premium_changed") == NotificationChannels.ACCOUNT)
    }

    // review M13 2026-12-22, L5: a birthday reminder is worded here, from whose birthday it is
    @Test
    fun aBirthdayReminderSaysWhoseItIs() {
        val partner = mapOf("title" to "Deniz", "kind" to "birthday", "own" to "false")
        val mine = partner + ("own" to "true")
        val key = "notif_event_reminder_tomorrow_title"
        assertEquals("Tomorrow: Deniz's birthday", text.title(message(key, args = partner)))
        assertEquals("Tomorrow: your birthday", text.title(message(key, args = mine)))
    }

    // M13 follow-up: a "Just me" event of the partner is "added", not "planned"
    @Test
    fun theAddedPushNamesTheEvent() {
        val added = message("notif_event_added_title", args = mapOf("name" to "Deniz", "title" to "Dentist"))
        assertEquals("Deniz added Dentist to the calendar", text.title(added))
    }

    @Test
    fun anArrivalNamesThePlace() {
        val args = mapOf("name" to "Deniz", "title" to "Home")
        assertEquals("Deniz arrived at Home", text.title(message("notif_place_arrive_title", args = args)))
    }

    @Test
    fun aTripTellsStartNearAndThere() {
        val args = mapOf("name" to "Deniz")
        assertEquals("Deniz is on the way", text.title(message("notif_trip_started_title", args = args)))
        assertEquals("Deniz is almost there", text.title(message("notif_trip_near_title", args = args)))
        assertEquals("Deniz has arrived", text.title(message("notif_trip_arrived_title", args = args)))
    }
}
