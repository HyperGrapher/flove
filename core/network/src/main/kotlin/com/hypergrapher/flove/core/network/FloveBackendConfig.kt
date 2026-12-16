package com.hypergrapher.flove.core.network

/**
 * Backend address from the build (docs/design/01-architecture.md §9). Only the publishable key ever ships
 * in the app. Empty values mean "not configured": the app shows a screen for that instead of crashing.
 */
data class FloveBackendConfig(
    val url: String,
    val publishableKey: String,
    /** OAuth Web client id for Google sign-in. Optional: without it only the Google button is disabled. */
    val googleWebClientId: String = "",
) {
    /** Names of the missing build values, for the "Backend not configured" screen. Never the values. */
    val missing: List<String>
        get() =
            buildList {
                if (url.isBlank()) add("SUPABASE_URL")
                if (publishableKey.isBlank()) add("SUPABASE_PUBLISHABLE_KEY")
            }

    val isConfigured: Boolean get() = missing.isEmpty()

    val googleSignInAvailable: Boolean get() = googleWebClientId.isNotBlank()
}
