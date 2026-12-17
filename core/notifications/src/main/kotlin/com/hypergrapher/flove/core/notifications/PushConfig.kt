package com.hypergrapher.flove.core.notifications

/**
 * The Firebase project values from google-services.json, filled in by the app's build (BuildConfig). Blank values mean
 * push is not configured for this build: the app runs without push and says so in DevTools.
 */
data class PushConfig(
    val appId: String,
    val apiKey: String,
    val projectId: String,
    val senderId: String,
) {
    val isConfigured: Boolean get() =
        appId.isNotBlank() && apiKey.isNotBlank() && projectId.isNotBlank() &&
            senderId.isNotBlank()
}
