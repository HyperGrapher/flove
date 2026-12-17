package com.hypergrapher.flove.core.notifications

/** What DevTools needs to know about this phone's push token. Implemented by [PushTokenRegistrar]; faked in tests. */
interface PushTokenStatus {
    /** False when the build has no Firebase configuration: push is off, and DevTools says so. */
    val configured: Boolean

    /** True when Firebase has a token for this phone. */
    suspend fun hasToken(): Boolean
}
