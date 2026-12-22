package com.hypergrapher.flove.core.notifications

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import androidx.compose.ui.graphics.toArgb
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.hypergrapher.flove.core.designsystem.color
import com.hypergrapher.flove.core.model.ActivityType
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/** Shows a push as a notification (docs/design/09-notifications.md sections 3 and 4). */
@Singleton
class NotificationPresenter
    @Inject
    constructor(
        @ApplicationContext private val context: Context,
        private val text: NotificationText,
    ) {
        /**
         * Posts the notification. Does nothing for a silent push (a refresh signal) or when the user has turned
         * notifications off for the app.
         */
        fun show(message: PushMessage) {
            if (message.silent || !NotificationPermissions.allowed(context)) return
            // Android 13 and later: a revoked runtime permission means nothing may be posted.
            if (ContextCompat.checkSelfPermission(context, NotificationPermissions.RUNTIME_PERMISSION) !=
                PackageManager.PERMISSION_GRANTED &&
                NotificationPermissions.needsRuntimeRequest
            ) {
                return
            }
            val tag = message.collapseKey ?: message.type
            val channel = NotificationChannels.channelFor(message)
            val notification =
                NotificationCompat
                    .Builder(context, channel)
                    .setSmallIcon(R.drawable.ic_notification_heart)
                    .setColor(ActivityType.Question.color.toArgb())
                    .setContentTitle(text.title(message))
                    .setContentText(text.body(message))
                    .setStyle(NotificationCompat.BigTextStyle().bigText(text.body(message)))
                    .setContentIntent(contentIntent(message))
                    .setGroup(message.type)
                    .setAutoCancel(true)
                    .setOnlyAlertOnce(false)
                    .setPriority(priorityOf(channel))
                    .build()
            runCatching { NotificationManagerCompat.from(context).notify(tag, NOTIFICATION_ID, notification) }
        }

        private fun priorityOf(channel: String): Int =
            when (channel) {
                NotificationChannels.PARTNER -> NotificationCompat.PRIORITY_HIGH
                NotificationChannels.REMINDERS_QUIET -> NotificationCompat.PRIORITY_LOW
                else -> NotificationCompat.PRIORITY_DEFAULT
            }

        private fun contentIntent(message: PushMessage): PendingIntent {
            val launch =
                context.packageManager.getLaunchIntentForPackage(context.packageName)
                    ?: Intent(Intent.ACTION_MAIN).setPackage(context.packageName)
            val intent =
                launch
                    .setAction(Intent.ACTION_VIEW)
                    .setData(message.openLink?.let(Uri::parse))
                    .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            return PendingIntent.getActivity(
                context,
                message.eventId.hashCode(),
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
        }

        private companion object {
            const val NOTIFICATION_ID = 0
        }
    }
