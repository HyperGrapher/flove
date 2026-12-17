package com.hypergrapher.flove.core.model

import java.time.Instant

/** Length of an invite code; the alphabet leaves out 0 O 1 I L. */
const val INVITE_CODE_LENGTH = 6

private const val INVITE_ALPHABET = "ABCDEFGHJKMNPQRSTUVWXYZ23456789"

/** My open invite code and when it stops working. */
data class Invite(
    val code: String,
    val expiresAt: Instant,
)

/** Whose code it is, for the "Pair with Deniz?" confirmation. */
data class InvitePreview(
    val displayName: String,
    val avatarPath: String?,
)

/** Rules for what people type or tap into the code boxes. */
object InviteCodes {
    /** Uppercase, drop spaces, dashes and every character that can never be in a code (0 O 1 I L, symbols). */
    fun normalize(input: String): String =
        input
            .uppercase()
            .filter { it in INVITE_ALPHABET }
            .take(INVITE_CODE_LENGTH)

    fun isComplete(code: String): Boolean = code.length == INVITE_CODE_LENGTH && code.all { it in INVITE_ALPHABET }

    /** The `flove://invite/ABC234` link people share. */
    fun link(code: String): String = "flove://invite/$code"

    /** Reads a code out of an `flove://invite/{code}` link; null for anything else. */
    fun fromLink(
        scheme: String?,
        host: String?,
        path: String?,
    ): String? {
        if (scheme != "flove" || host != "invite") return null
        val code = normalize(path.orEmpty().trim('/'))
        return code.takeIf(::isComplete)
    }
}

/** A private avatar ready to load: the storage [path] (the stable cache key) and a signed [url] for now. */
data class AvatarLink(
    val path: String,
    val url: String,
)
