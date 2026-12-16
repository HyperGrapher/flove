package com.hypergrapher.flove.feature.auth

const val MIN_PASSWORD_LENGTH = 8

enum class EmailProblem { Empty, Invalid }

enum class PasswordProblem { Empty, TooShort }

private val emailPattern = Regex("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$")

fun validateEmail(email: String): EmailProblem? {
    val trimmed = email.trim()
    return when {
        trimmed.isEmpty() -> EmailProblem.Empty
        !emailPattern.matches(trimmed) -> EmailProblem.Invalid
        else -> null
    }
}

/** [requireLength] is off for sign-in: an old, shorter password must still be accepted there. */
fun validatePassword(
    password: String,
    requireLength: Boolean = true,
): PasswordProblem? =
    when {
        password.isEmpty() -> PasswordProblem.Empty
        requireLength && password.length < MIN_PASSWORD_LENGTH -> PasswordProblem.TooShort
        else -> null
    }
