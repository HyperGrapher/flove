package com.hypergrapher.flove.feature.auth

/** One-off navigation requests from a view model to the flow. Signing in itself needs none: the session routes. */
sealed interface AuthEffect {
    data class ToVerify(
        val email: String,
        val recovery: Boolean,
    ) : AuthEffect
}
