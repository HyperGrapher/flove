package com.hypergrapher.flove.core.network

import com.hypergrapher.flove.core.common.FloveError
import com.hypergrapher.flove.core.common.Outcome
import io.github.jan.supabase.auth.exception.AuthErrorCode
import io.github.jan.supabase.auth.exception.AuthRestException
import io.github.jan.supabase.auth.exception.AuthWeakPasswordException
import io.github.jan.supabase.exceptions.HttpRequestException
import io.github.jan.supabase.exceptions.RestException
import kotlinx.coroutines.CancellationException
import java.io.IOException

private const val HTTP_UNAUTHORIZED = 401
private const val HTTP_FORBIDDEN = 403
private const val HTTP_TOO_MANY_REQUESTS = 429

private val floveCode = Regex("FLOVE:([A-Z_]+)(?::([A-Za-z0-9_.-]+))?")

/** Reads the stable `FLOVE:CODE[:detail]` from a server message (docs/design/02-backend.md §2). */
@Suppress("CyclomaticComplexMethod") // one branch per server error code
fun floveErrorFromMessage(message: String?): FloveError? {
    val match = message?.let(floveCode::find) ?: return null
    val code = match.groupValues[1]
    val detail = match.groupValues[2]
    return when (code) {
        "NOT_PAIRED", "NOT_MEMBER" -> FloveError.NotPaired
        "PREMIUM_REQUIRED" -> FloveError.PremiumRequired
        "LIMIT_REACHED", "LIMIT" -> FloveError.LimitReached(detail)
        "INVALID" -> FloveError.Validation(detail)
        "DECK_EMPTY" -> FloveError.Validation("deck_empty")
        "CONFLICT" -> FloveError.Conflict
        "NOT_FOUND" -> FloveError.NotFound
        "FORBIDDEN" -> FloveError.Forbidden
        "UNAUTHORIZED" -> FloveError.Unauthorized
        "EMAIL_IN_USE" -> FloveError.EmailInUse
        "INVALID_CREDENTIALS" -> FloveError.InvalidCredentials
        "EMAIL_NOT_CONFIRMED" -> FloveError.EmailNotConfirmed
        "WEAK_PASSWORD" -> FloveError.WeakPassword
        "CODE_INVALID" -> FloveError.CodeInvalid
        "TOO_MANY_REQUESTS", "TOO_MANY_ATTEMPTS" -> FloveError.TooManyRequests
        "INVITE_INVALID" -> FloveError.InviteInvalid
        "INVITE_EXPIRED" -> FloveError.InviteExpired
        "INVITE_USED" -> FloveError.InviteUsed
        "OWN_INVITE" -> FloveError.OwnInvite
        "ALREADY_PAIRED" -> FloveError.AlreadyPaired
        "ALREADY_ANSWERED" -> FloveError.AlreadyAnswered
        "EXPIRED" -> FloveError.Expired
        "REAUTH_REQUIRED" -> FloveError.ReauthRequired
        else -> FloveError.Unknown
    }
}

/** Maps the server's auth error code (not the message text) to what the user sees. */
internal fun authError(
    code: AuthErrorCode,
    status: Int,
): FloveError =
    when (code) {
        AuthErrorCode.InvalidCredentials -> FloveError.InvalidCredentials
        AuthErrorCode.EmailNotConfirmed -> FloveError.EmailNotConfirmed
        AuthErrorCode.EmailExists, AuthErrorCode.UserAlreadyExists -> FloveError.EmailInUse
        AuthErrorCode.WeakPassword -> FloveError.WeakPassword
        AuthErrorCode.OtpExpired -> FloveError.CodeInvalid
        AuthErrorCode.OverRequestRateLimit, AuthErrorCode.OverEmailSendRateLimit -> FloveError.TooManyRequests
        else -> if (status == HTTP_TOO_MANY_REQUESTS) FloveError.TooManyRequests else FloveError.Unauthorized
    }

/** Turns anything thrown by the backend client into the error the UI shows. */
fun Throwable.toFloveError(): FloveError {
    if (this is CancellationException) throw this
    floveErrorFromMessage(message)?.let { return it }
    return when (this) {
        is AuthRestException -> {
            FloveError.Unauthorized
        }

        is RestException -> {
            if (statusCode == HTTP_UNAUTHORIZED ||
                statusCode == HTTP_FORBIDDEN
            ) {
                FloveError.Unauthorized
            } else {
                FloveError.Unknown
            }
        }

        is HttpRequestException, is IOException -> {
            FloveError.Network
        }

        else -> {
            cause?.takeIf { it !== this }?.toFloveError() ?: FloveError.Unknown
        }
    }
}

/**
 * App-wide reactions to server errors. When the server says "not paired" (the partner ended the couple, review M4) the
 * app refreshes its couple, which sends it back to the pairing screen. The app registers the listener at start.
 */
object FloveErrorEvents {
    @Volatile
    var onNotPaired: (() -> Unit)? = null
}

/**
 * Requests made right after the app came back from the background must wait until the stored session is loaded again,
 * or they go out without a sign-in and fail (review C1, D-171). Set once by the Supabase module.
 */
object FloveSessionGate {
    @Volatile
    var awaitReady: (suspend () -> Unit)? = null
}

/** Runs [block] and wraps the result: success, or a [FloveError] failure. Cancellation is never swallowed. */
@Suppress("TooGenericExceptionCaught") // every backend failure must become a FloveError
suspend inline fun <T> runCatchingFlove(block: () -> T): Outcome<T> =
    try {
        FloveSessionGate.awaitReady?.invoke()
        Outcome.Success(block())
    } catch (e: CancellationException) {
        throw e
    } catch (e: Throwable) {
        e.toFloveError().let { error ->
            if (error == FloveError.NotPaired) FloveErrorEvents.onNotPaired?.invoke()
            Outcome.Failure(error)
        }
    }
