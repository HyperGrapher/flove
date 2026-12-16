package com.hypergrapher.flove.feature.auth

import androidx.navigation3.runtime.NavKey
import kotlinx.serialization.Serializable

/** Destinations inside the sign-in flow. They are private to this feature, so they live here. */
@Serializable
data object WelcomeKey : NavKey

@Serializable
data object SignUpKey : NavKey

@Serializable
data object SignInKey : NavKey

@Serializable
data object ForgotPasswordKey : NavKey

/** [recovery] true = password reset code, false = sign-up confirmation code. */
@Serializable
data class VerifyCodeKey(
    val email: String,
    val recovery: Boolean,
) : NavKey

@Serializable
data object NewPasswordKey : NavKey
