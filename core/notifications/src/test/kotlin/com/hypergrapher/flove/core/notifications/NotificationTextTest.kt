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

    @Test
    fun theChannelNamesAreCreatedAndAvailable() {
        NotificationChannels.create(context)
        assertTrue(NotificationChannels.channelFor("question_answered") == NotificationChannels.PARTNER)
        assertTrue(NotificationChannels.channelFor("new_day") == NotificationChannels.REMINDERS)
        assertTrue(NotificationChannels.channelFor("premium_changed") == NotificationChannels.ACCOUNT)
    }
}
