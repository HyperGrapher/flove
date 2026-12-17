package com.hypergrapher.flove.core.notifications

import android.Manifest
import android.content.Context
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.core.app.NotificationManagerCompat

/** What the phone allows: Android 13 and later need a runtime grant; earlier versions grant it at install. */
object NotificationPermissions {
    const val RUNTIME_PERMISSION = Manifest.permission.POST_NOTIFICATIONS

    /** True when the user must be asked (Android 13 and later). */
    val needsRuntimeRequest: Boolean get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU

    fun allowed(context: Context): Boolean = NotificationManagerCompat.from(context).areNotificationsEnabled()

    /** The system settings page for this app, for a user who denied the permission for good. */
    fun settingsIntent(context: Context): Intent =
        Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
            .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
}
