package com.hypergrapher.flove.core.model

import com.hypergrapher.flove.core.model.feed.CoupleDay
import com.hypergrapher.flove.core.model.feed.DayRule
import com.hypergrapher.flove.core.model.feed.PendingDayRule
import java.time.Instant
import java.time.LocalDate

enum class PremiumSource { None, Test, Play }

/** The shared couple row. [dayStart] is minutes after midnight in [timezone] (docs/design/01-architecture.md §4.4). */
data class Couple(
    val id: String,
    val timezone: String,
    val dayStart: Int,
    val togetherSince: LocalDate?,
    val active: Boolean,
    val premiumSource: PremiumSource,
    val premiumUntil: Instant?,
    /** A new day start or time zone that waits for the next day (D-254). */
    val pending: PendingDayRule? = null,
    /** "Our song", one of Our songs. */
    val ourSongId: String? = null,
) {
    val dayRule: DayRule get() = DayRule(CoupleDay.zoneOf(timezone), dayStart, pending)

    /** Same rule as the server's `is_premium`; the server stays the authority. */
    fun isPremium(now: Instant): Boolean =
        premiumSource == PremiumSource.Test ||
            (premiumSource == PremiumSource.Play && premiumUntil != null && premiumUntil.isAfter(now))
}

/** My couple and who my partner is (null while the partner row is not readable). */
data class CoupleSnapshot(
    val couple: Couple,
    val partnerId: String?,
)

/** What the app knows about premium for my couple, from the couple row (the server decides; see 07-premium.md). */
data class PremiumState(
    val isPremium: Boolean,
    val source: PremiumSource,
    val until: Instant?,
) {
    companion object {
        val Free = PremiumState(isPremium = false, source = PremiumSource.None, until = null)
    }
}

fun Couple.premiumState(now: Instant): PremiumState = PremiumState(isPremium(now), premiumSource, premiumUntil)
