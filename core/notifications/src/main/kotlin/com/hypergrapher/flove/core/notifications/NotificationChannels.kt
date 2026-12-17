package com.hypergrapher.flove.core.notifications

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import com.hypergrapher.flove.core.model.PushTypes
import android.app.NotificationManager as SystemNotifications

/**
 * The channels of docs/design/09-notifications.md section 4. Three of the six are used now; the others arrive with
 * their types. Users can mute a channel in system settings; the in-app switches stop pushes at the server.
 */
object NotificationChannels {
    const val PARTNER = "partner"
    const val REMINDERS = "reminders"
    const val ACCOUNT = "account"

    /** The channel a push type is shown in. Anything unknown goes to Account. */
    fun channelFor(type: String): String =
        when (type) {
            PushTypes.QUESTION_ANSWERED, PushTypes.QUESTIONS_COMPLETED, PushTypes.THREAD_MESSAGE -> PARTNER
            PushTypes.NEW_DAY -> REMINDERS
            else -> ACCOUNT
        }

    /** Creates the channels; calling it again changes nothing. */
    fun create(context: Context) {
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
                ACCOUNT,
                R.string.notif_channel_account_name,
                R.string.notif_channel_account_description,
                NotificationManager.IMPORTANCE_DEFAULT,
            ),
        )
    }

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
