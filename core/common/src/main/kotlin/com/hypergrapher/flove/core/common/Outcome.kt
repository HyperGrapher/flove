package com.hypergrapher.flove.core.common

/** Result of an operation that can fail in a way the UI must show (docs/design/01-architecture.md §6). */
sealed interface Outcome<out T> {
    data class Success<out T>(
        val value: T,
    ) : Outcome<T>

    data class Failure(
        val error: FloveError,
    ) : Outcome<Nothing>
}

inline fun <T, R> Outcome<T>.map(transform: (T) -> R): Outcome<R> =
    when (this) {
        is Outcome.Success -> Outcome.Success(transform(value))
        is Outcome.Failure -> this
    }

inline fun <T, R> Outcome<T>.flatMap(transform: (T) -> Outcome<R>): Outcome<R> =
    when (this) {
        is Outcome.Success -> transform(value)
        is Outcome.Failure -> this
    }

fun <T> Outcome<T>.getOrNull(): T? = (this as? Outcome.Success)?.value

/** Every error the user can see. Each one gets a string in English and German when it is first shown. */
sealed interface FloveError {
    data object Network : FloveError

    data object Unauthorized : FloveError

    data object NotPaired : FloveError

    data object PremiumRequired : FloveError

    data class LimitReached(
        val kind: String,
    ) : FloveError

    data class Validation(
        val field: String,
    ) : FloveError

    data object Conflict : FloveError

    data object NotFound : FloveError

    data object Forbidden : FloveError

    /** Wrong password or unknown email: one error for both, so accounts cannot be discovered. */
    data object InvalidCredentials : FloveError

    data object EmailNotConfirmed : FloveError

    data object EmailInUse : FloveError

    data object WeakPassword : FloveError

    /** The 6-digit code is wrong or has expired. */
    data object CodeInvalid : FloveError

    data object TooManyRequests : FloveError

    /** No such invite code. */
    data object InviteInvalid : FloveError

    data object InviteExpired : FloveError

    data object InviteUsed : FloveError

    /** The person typed their own code. */
    data object OwnInvite : FloveError

    data object AlreadyPaired : FloveError

    /** My partner already answered, so my answer is locked (M05). */
    data object AlreadyAnswered : FloveError

    /** The set is older than yesterday and closed (M05). */
    data object Expired : FloveError

    /** Deleting the account needs a sign-in from the last few minutes (M17). */
    data object ReauthRequired : FloveError

    data object Unknown : FloveError
}
