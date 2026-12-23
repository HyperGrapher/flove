package com.hypergrapher.flove.core.model.games

import com.hypergrapher.flove.core.model.AvatarLink
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** The two of us as the game screens show us. */
data class GamePeople(
    val myId: String = "",
    val partnerId: String = "",
    val myName: String = "",
    val partnerName: String = "",
    val myAvatar: AvatarLink? = null,
    val partnerAvatar: AvatarLink? = null,
    val partnerZone: ZoneId? = null,
    /** The couple's day on this phone's clock; null until the couple is known. */
    val today: LocalDate? = null,
) {
    /** How far the partner's clock is ahead of mine, in minutes (negative: behind). Null when the zone is unknown. */
    fun minutesAhead(
        now: Instant,
        mine: ZoneId,
    ): Int? =
        partnerZone?.let {
            (it.rules.getOffset(now).totalSeconds - mine.rules.getOffset(now).totalSeconds) / SECONDS_PER_MINUTE
        }

    private companion object {
        const val SECONDS_PER_MINUTE = 60
    }
}
