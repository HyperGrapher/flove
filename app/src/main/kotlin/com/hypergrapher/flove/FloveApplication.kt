package com.hypergrapher.flove

import android.app.Application
import androidx.work.Configuration
import androidx.work.DelegatingWorkerFactory
import com.hypergrapher.flove.core.data.FloveWorkerFactory
import com.hypergrapher.flove.core.location.LocationWorkerFactory
import com.hypergrapher.flove.core.notifications.NotificationChannels
import com.hypergrapher.flove.core.notifications.PushWorkerFactory
import com.hypergrapher.flove.widget.WidgetWorkerFactory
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

    @Inject lateinit var pushWorkerFactory: PushWorkerFactory

    @Inject lateinit var locationWorkerFactory: LocationWorkerFactory

    @Inject lateinit var widgetWorkerFactory: WidgetWorkerFactory

    // The token registrar is started by MainActivity, not here: injecting it builds the session and the Supabase
    // client, which the Application should not do before a screen needs them.
    override fun onCreate() {
        super.onCreate()
        NotificationChannels.create(this)
    }

    override val workManagerConfiguration: Configuration
        get() =
            Configuration
                .Builder()
                .setWorkerFactory(
                    DelegatingWorkerFactory().apply {
                        addFactory(workerFactory)
                        addFactory(pushWorkerFactory)
                        addFactory(locationWorkerFactory)
                        addFactory(widgetWorkerFactory)
                    },
                ).build()
}
