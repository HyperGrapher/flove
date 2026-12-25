package com.hypergrapher.flove.core.notifications

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import androidx.core.content.ContextCompat
import com.hypergrapher.flove.core.model.PushTypes
import android.app.NotificationManager as SystemNotifications

/**
 * The channels of docs/design/09-notifications.md section 4. Users can mute a channel in system
 * settings; the in-app switches stop pushes at the server.
 */
object NotificationChannels {
    const val PARTNER = "partner"
    const val REMINDERS = "reminders"
    const val ACCOUNT = "account"
    const val NUDGES = "nudges"
    const val REMINDERS_QUIET = "reminders_quiet"

    /** Arrivals and departures (M20). */
    const val PLACES = "places"

    /** The lasting notification while a trip runs or I always share (M20). */
    const val TRIP = "trip"

    /** The channel a push is shown in: a quiet one (D-207) goes to the silent channel whatever its type. */
    fun channelFor(message: PushMessage): String = if (message.quiet) REMINDERS_QUIET else channelFor(message.type)

    /** The channel a push type is shown in. Anything unknown goes to Account. */
    fun channelFor(type: String): String =
        when (type) {
            PushTypes.QUESTION_ANSWERED, PushTypes.QUESTIONS_COMPLETED, PushTypes.THREAD_MESSAGE -> PARTNER

            PushTypes.MOOD_SET, PushTypes.FEELING_ASKED, PushTypes.DAY_RATED, PushTypes.APPRECIATION_SENT -> PARTNER

            PushTypes.STREAK_MILESTONE -> PARTNER

            PushTypes.MEMORY_CREATED, PushTypes.MEMORY_SIDE_ADDED, PushTypes.MEMORY_SIDE_ASKED -> PARTNER

            PushTypes.LETTER_SEALED, PushTypes.LETTER_DELIVERED, PushTypes.SONG_SHARED,
            PushTypes.OUR_SONG_SET, PushTypes.LISTEN_INVITE, PushTypes.LISTEN_JOINED,
            -> PARTNER

            PushTypes.EVENT_CREATED, PushTypes.EVENT_UPDATED -> PARTNER

            PushTypes.ROUND_SENT, PushTypes.ROUND_GUESSED, PushTypes.ROUND_JUDGED -> PARTNER

            PushTypes.WHO_STARTED, PushTypes.WHO_ANSWERED -> PARTNER

            PushTypes.GAME_TURN, PushTypes.GAME_FINISHED -> PARTNER

            PushTypes.CHECKIN_DONE, PushTypes.DATE_IDEA_MATCH -> PARTNER

            PushTypes.LOCATION_CONSENT_CHANGED -> PARTNER

            PushTypes.PLACE_ARRIVE, PushTypes.PLACE_LEAVE -> PLACES

            PushTypes.TRIP_STARTED, PushTypes.TRIP_NEAR, PushTypes.TRIP_ARRIVED -> PARTNER

            PushTypes.EVENT_REMINDER -> REMINDERS

            PushTypes.NUDGE_SENT, PushTypes.GAME_NUDGE -> NUDGES

            PushTypes.NEW_DAY, PushTypes.RITUAL_REMINDER -> REMINDERS

            else -> ACCOUNT
        }

    /** Creates the channels; calling it again only brings their names into the app's language. */
    fun create(app: Context) {
        val context = ContextCompat.getContextForLanguage(app)
        val manager = context.getSystemService(SystemNotifications::class.java) ?: return
        manager.createNotificationChannel(
            channel(
                context,
                PARTNER,
                R.string.notif_channel_partner_name,
                R.string.notif_channel_partner_description,
                NotificationManager.IMPORTANCE_HIGH,
            ),
        )
        manager.createNotificationChannel(
            channel(
                context,
                REMINDERS,
                R.string.notif_channel_reminders_name,
                R.string.notif_channel_reminders_description,
                NotificationManager.IMPORTANCE_DEFAULT,
            ),
        )
        manager.createNotificationChannel(
            channel(
                context,
                REMINDERS_QUIET,
                R.string.notif_channel_reminders_quiet_name,
                R.string.notif_channel_reminders_quiet_description,
                NotificationManager.IMPORTANCE_LOW,
            ).apply {
                setSound(null, null)
                enableVibration(false)
            },
        )
        manager.createNotificationChannel(
            channel(
                context,
                NUDGES,
                R.string.notif_channel_nudges_name,
                R.string.notif_channel_nudges_description,
                NotificationManager.IMPORTANCE_HIGH,
            ).apply {
                enableVibration(true)
                vibrationPattern = NUDGE_VIBRATION
            },
        )
        manager.createNotificationChannel(
            channel(
                context,
                PLACES,
                R.string.notif_channel_places_name,
                R.string.notif_channel_places_description,
                NotificationManager.IMPORTANCE_DEFAULT,
            ),
        )
        manager.createNotificationChannel(
            channel(
                context,
                TRIP,
                R.string.notif_channel_trip_name,
                R.string.notif_channel_trip_description,
                NotificationManager.IMPORTANCE_LOW,
            ),
        )
        manager.createNotificationChannel(
            channel(
                context,
                ACCOUNT,
                R.string.notif_channel_account_name,
                R.string.notif_channel_account_description,
                NotificationManager.IMPORTANCE_DEFAULT,
            ),
        )
    }

    /** docs/design/09-notifications.md §4: a short double buzz, so a nudge can be felt in a pocket. */
    private val NUDGE_VIBRATION = longArrayOf(0, 180, 120, 180)

    private fun channel(
        context: Context,
        id: String,
        name: Int,
        description: Int,
        importance: Int,
    ): NotificationChannel =
        NotificationChannel(id, context.getString(name), importance).apply {
            this.description = context.getString(description)
        }
}
