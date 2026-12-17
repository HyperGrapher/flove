package com.hypergrapher.flove

import com.hypergrapher.flove.core.notifications.PushConfig
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

/** The Firebase values of this build (empty when not configured; see app/build.gradle.kts). */
@Module
@InstallIn(SingletonComponent::class)
object PushConfigModule {
    @Provides
    fun pushConfig(): PushConfig =
        PushConfig(
            appId = BuildConfig.FCM_APP_ID,
            apiKey = BuildConfig.FCM_API_KEY,
            projectId = BuildConfig.FCM_PROJECT_ID,
            senderId = BuildConfig.FCM_SENDER_ID,
        )
}
