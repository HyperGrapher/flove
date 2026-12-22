package com.hypergrapher.flove.core.notifications

import android.app.NotificationManager
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** M13 follow-up: a reminder in quiet hours is shown without sound; a silent push is still not shown. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [26])
class NotificationPresenterTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val manager = context.getSystemService(NotificationManager::class.java)
    private val presenter = NotificationPresenter(context, NotificationText(context.resources))

    @Before
    fun channels() = NotificationChannels.create(context)

    private fun push(
        quiet: Boolean = false,
        silent: Boolean = false,
    ) = PushMessages.parse(
        mapOf(
            "event_id" to "o1",
            "type" to "event_reminder",
            "title_key" to "notif_event_reminder_2h_title",
            "body_key" to "notif_event_reminder_body",
            "args" to """{"title":"Lunch"}""",
            "quiet" to quiet.toString(),
            "silent" to silent.toString(),
        ),
    )!!

    @Test
    fun aQuietReminderIsShownOnTheQuietChannel() {
        presenter.show(push(quiet = true))
        val shown = shadowOf(manager).allNotifications.single()
        assertEquals(NotificationChannels.REMINDERS_QUIET, shown.channelId)
        val channel = manager.getNotificationChannel(NotificationChannels.REMINDERS_QUIET)
        assertEquals(NotificationManager.IMPORTANCE_LOW, channel.importance)
        assertEquals(null, channel.sound)
    }

    @Test
    fun aLoudReminderUsesTheRemindersChannel() {
        presenter.show(push())
        assertEquals(NotificationChannels.REMINDERS, shadowOf(manager).allNotifications.single().channelId)
    }

    @Test
    fun aSilentPushShowsNothing() {
        presenter.show(push(silent = true))
        assertEquals(0, shadowOf(manager).allNotifications.size)
    }
}
