package com.hypergrapher.flove.core.notifications

import android.content.Context
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions

/**
 * Starts Firebase from the values in [PushConfig]. Done in code rather than by the google-services plugin, so a build
 * without a client entry for one flavour still builds (decisions.md D-77).
 */
object FirebaseSetup {
    /** True when Firebase is ready to use; false when the build has no push configuration. */
    @Synchronized
    fun ensure(
        context: Context,
        config: PushConfig,
    ): Boolean {
        if (!config.isConfigured) return false
        if (FirebaseApp.getApps(context).isNotEmpty()) return true
        FirebaseApp.initializeApp(
            context,
            FirebaseOptions
                .Builder()
                .setApplicationId(config.appId)
                .setApiKey(config.apiKey)
                .setProjectId(config.projectId)
                .setGcmSenderId(config.senderId)
                .build(),
        )
        return true
    }
}
