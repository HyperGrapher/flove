package com.hypergrapher.flove.core.network

import com.hypergrapher.flove.core.common.FloveError
import com.hypergrapher.flove.core.common.Outcome
import io.github.jan.supabase.auth.exception.AuthRestException
import io.github.jan.supabase.exceptions.HttpRequestException
import io.github.jan.supabase.exceptions.RestException
import kotlinx.coroutines.CancellationException
import java.io.IOException

private const val HTTP_UNAUTHORIZED = 401
private const val HTTP_FORBIDDEN = 403

private val floveCode = Regex("FLOVE:([A-Z_]+)(?::([A-Za-z0-9_.-]+))?")

/** Reads the stable `FLOVE:CODE[:detail]` from a server message (docs/design/02-backend.md §2). */
fun floveErrorFromMessage(message: String?): FloveError? {
    val match = message?.let(floveCode::find) ?: return null
    val code = match.groupValues[1]
    val detail = match.groupValues[2]
    return when (code) {
        "NOT_PAIRED", "NOT_MEMBER" -> FloveError.NotPaired
        "PREMIUM_REQUIRED" -> FloveError.PremiumRequired
        "LIMIT_REACHED" -> FloveError.LimitReached(detail)
        "INVALID" -> FloveError.Validation(detail)
        "CONFLICT" -> FloveError.Conflict
        "NOT_FOUND" -> FloveError.NotFound
        "FORBIDDEN" -> FloveError.Forbidden
        else -> FloveError.Unknown
    }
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

/** Runs [block] and wraps the result: success, or a [FloveError] failure. Cancellation is never swallowed. */
@Suppress("TooGenericExceptionCaught") // every backend failure must become a FloveError
suspend inline fun <T> runCatchingFlove(block: () -> T): Outcome<T> =
    try {
        Outcome.Success(block())
    } catch (e: CancellationException) {
        throw e
    } catch (e: Throwable) {
        Outcome.Failure(e.toFloveError())
    }
