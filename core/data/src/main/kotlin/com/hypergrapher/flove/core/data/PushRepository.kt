package com.hypergrapher.flove.core.data

import com.hypergrapher.flove.core.common.Outcome
import com.hypergrapher.flove.core.model.NotificationPrefs
import com.hypergrapher.flove.core.network.PushDataSource
import com.hypergrapher.flove.core.network.runCatchingFlove
import javax.inject.Inject
import javax.inject.Singleton

/** This phone's push token, the notification preferences and the test push (docs/design/09-notifications.md). */
@Singleton
class PushRepository
    @Inject
    constructor(
        private val source: PushDataSource,
    ) {
        suspend fun registerToken(
            token: String,
            label: String,
        ): Outcome<Unit> = runCatchingFlove { source.registerToken(token, label) }

        /** Tells the server whether this phone has a widget: only then does it get silent `refresh` pushes (M18). */
        suspend fun setTokenWidgets(
            token: String,
            on: Boolean,
        ): Outcome<Unit> = runCatchingFlove { source.setTokenWidgets(token, on) }

        suspend fun unregisterToken(token: String): Outcome<Unit> = runCatchingFlove { source.unregisterToken(token) }

        suspend fun prefs(): Outcome<NotificationPrefs> = runCatchingFlove { source.fetchPrefs() }

        suspend fun savePrefs(prefs: NotificationPrefs): Outcome<Unit> = runCatchingFlove { source.savePrefs(prefs) }

        /** Devices registered for the caller; the push itself goes out a moment later, from the server. */
        suspend fun sendTestPush(): Outcome<Int> = runCatchingFlove { source.sendTestPush() }

        /** How many devices the server has for this account (M6: next to this phone's own token). */
        suspend fun registeredDevices(): Outcome<Int> = runCatchingFlove { source.registeredDevices() }

        /** Today's "New questions are here" push now (testers on the dev project). False: it was sent already today. */
        suspend fun devNewDayNow(): Outcome<Boolean> = runCatchingFlove { source.devNewDayNow() }
    }
