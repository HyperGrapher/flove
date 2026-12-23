package com.hypergrapher.flove.core.notifications

import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ProcessLifecycleOwner
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import com.hypergrapher.flove.core.data.SyncWorker
import com.hypergrapher.flove.core.datastore.UserPreferences
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import javax.inject.Inject

/**
 * Receives FCM pushes (data-only, so this runs in the background too). Each push first tells the app to refresh the
 * screen it concerns, then shows the notification unless it is silent or the user is already looking at it.
 */
@AndroidEntryPoint
class FloveMessagingService : FirebaseMessagingService() {
    @Inject lateinit var registrar: PushTokenRegistrar

    @Inject lateinit var presenter: NotificationPresenter

    @Inject lateinit var visible: VisibleScreens

    @Inject lateinit var preferences: UserPreferences

    override fun onNewToken(token: String) {
        registrar.onNewToken(token)
    }

    override fun onMessageReceived(message: RemoteMessage) {
        // Firebase calls this on a background thread of its own, and waits for it before it lets the process go
        val widgets = runBlocking { preferences.widgetsPlaced.first() }
        val parsed = PushMessages.parse(message.data, message.collapseKey)?.takeIf { it.wakesFor(widgets) } ?: return
        SyncWorker.enqueue(applicationContext, parsed.syncType)
        if (parsed.silent) return
        val foreground =
            ProcessLifecycleOwner
                .get()
                .lifecycle.currentState
                .isAtLeast(Lifecycle.State.STARTED)
        if (visible.suppresses(parsed.open, foreground)) return
        presenter.show(parsed)
    }
}
