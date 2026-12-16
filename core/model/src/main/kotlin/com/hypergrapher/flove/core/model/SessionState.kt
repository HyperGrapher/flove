package com.hypergrapher.flove.core.model

/** Where the user is in the sign-in lifecycle (docs/design/01-architecture.md §5). */
sealed interface SessionState {
    /** Still reading the stored session; the splash stays on screen. */
    data object Unknown : SessionState

    data object SignedOut : SessionState

    data class SignedIn(
        val userId: String,
    ) : SessionState
}
