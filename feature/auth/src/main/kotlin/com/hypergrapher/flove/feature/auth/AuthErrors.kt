package com.hypergrapher.flove.feature.auth

import androidx.annotation.StringRes
import com.hypergrapher.flove.core.common.FloveError
import com.hypergrapher.flove.core.designsystem.R as DesignR

/** The friendly text for an error on an auth screen (English and German in the resources). */
@StringRes
fun FloveError.authMessage(): Int =
    when (this) {
        FloveError.InvalidCredentials -> R.string.auth_error_invalid_credentials
        FloveError.EmailInUse -> R.string.auth_error_email_in_use
        FloveError.WeakPassword -> R.string.auth_error_weak_password
        FloveError.CodeInvalid -> R.string.auth_error_code_invalid
        FloveError.TooManyRequests -> R.string.auth_error_too_many
        FloveError.Network -> DesignR.string.error_network
        else -> DesignR.string.error_generic
    }

@StringRes
fun EmailProblem.message(): Int =
    when (this) {
        EmailProblem.Empty -> R.string.auth_field_email_empty
        EmailProblem.Invalid -> R.string.auth_field_email_invalid
    }

@StringRes
fun PasswordProblem.message(): Int =
    when (this) {
        PasswordProblem.Empty -> R.string.auth_field_password_empty
        PasswordProblem.TooShort -> R.string.auth_field_password_short
    }
