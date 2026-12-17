package com.hypergrapher.flove

import android.app.Application
import androidx.work.Configuration
import com.hypergrapher.flove.core.data.FloveWorkerFactory
import com.hypergrapher.flove.core.notifications.NotificationChannels
import com.hypergrapher.flove.core.notifications.PushTokenRegistrar
import dagger.hilt.android.HiltAndroidApp
import javax.inject.Inject

/**
 * Keep [onCreate] free of heavy work: cold start on the Galaxy S7 Edge must stay under 2 seconds.
 * WorkManager starts on demand (the default initializer is removed in the manifest) with our worker factory.
 */
@HiltAndroidApp
class FloveApplication :
    Application(),
    Configuration.Provider {
    @Inject lateinit var workerFactory: FloveWorkerFactory

    @Inject lateinit var pushRegistrar: PushTokenRegistrar

    override fun onCreate() {
        super.onCreate()
        NotificationChannels.create(this)
        pushRegistrar.start()
    }

    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder().setWorkerFactory(workerFactory).build()
}
