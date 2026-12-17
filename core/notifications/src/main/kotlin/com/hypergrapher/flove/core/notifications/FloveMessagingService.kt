package com.hypergrapher.flove.core.notifications

import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ProcessLifecycleOwner
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import com.hypergrapher.flove.core.data.SyncWorker
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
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

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    override fun onNewToken(token: String) {
        scope.launch { registrar.onNewToken(token) }
    }

    override fun onMessageReceived(message: RemoteMessage) {
        val parsed = PushMessages.parse(message.data, message.collapseKey) ?: return
        SyncWorker.enqueue(applicationContext, parsed.type)
        if (parsed.silent) return
        val foreground =
            ProcessLifecycleOwner
                .get()
                .lifecycle.currentState
                .isAtLeast(Lifecycle.State.STARTED)
        if (visible.suppresses(parsed.open, foreground)) return
        presenter.show(parsed)
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }
}
