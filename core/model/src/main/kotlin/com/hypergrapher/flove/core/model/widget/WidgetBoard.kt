package com.hypergrapher.flove.core.model.widget

import com.hypergrapher.flove.core.model.Couple
import com.hypergrapher.flove.core.model.DailySet
import com.hypergrapher.flove.core.model.Profile
import com.hypergrapher.flove.core.model.calendar.NextTogether
import com.hypergrapher.flove.core.model.calendar.TogetherCountdown
import com.hypergrapher.flove.core.model.calendar.TogetherCountdowns
import com.hypergrapher.flove.core.model.feed.CoupleDay
import com.hypergrapher.flove.core.model.rituals.Feeling
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit

/** What the phone has stored for the home-screen widgets (M18): plain facts, not yet read against the clock. */
data class WidgetFacts(
    val me: Profile? = null,
    val partner: Profile? = null,
    val couple: Couple? = null,
    /** The last feeling my partner shared; it may have expired. */
    val feeling: Feeling? = null,
    /** The last time my partner tapped the heart. */
    val nudgedAt: Instant? = null,
    val next: NextTogether? = null,
    val questions: DailySet? = null,
)

data class WidgetPerson(
    val name: String,
    val avatarPath: String?,
)

/** The next time together on the widget. It counts days; the day itself says when, so it can never be stale (D-307). */
data class WidgetNext(
    val eventId: String,
    val title: String,
    val countdown: Countdown,
    val day: LocalDate,
    /** Null for an all-day event. */
    val startsAt: Instant?,
    val zone: ZoneId,
) {
    sealed interface Countdown {
        data object Today : Countdown

        data object Tomorrow : Countdown

        data class Days(
            val days: Long,
        ) : Countdown
    }
}

/** Where the two of us are with today's questions. */
sealed interface WidgetQuestions {
    /** One dot per question on the widget's cards. */
    data class Card(
        val mine: Boolean,
        val theirs: Boolean,
    )

    val cards: List<Card>

    /** A new day has begun and nobody has answered, or the phone has yet to fetch its questions. */
    data class New(
        override val cards: List<Card>,
    ) : WidgetQuestions

    /** I still have [left] to answer. */
    data class Open(
        val left: Int,
        val started: Boolean,
        override val cards: List<Card>,
    ) : WidgetQuestions

    /** My partner has answered something I have not; I have [left] to go: "Deniz is waiting for you". */
    data class PartnerWaits(
        val left: Int,
        override val cards: List<Card>,
    ) : WidgetQuestions

    /** I am done, my partner has [left]. */
    data class WaitingForPartner(
        val left: Int,
        override val cards: List<Card>,
    ) : WidgetQuestions

    data class AllOpen(
        override val cards: List<Card>,
    ) : WidgetQuestions
}

/** What the four widgets show at one moment. */
sealed interface WidgetBoard {
    data object SignedOut : WidgetBoard

    data object NotPaired : WidgetBoard

    data class Together(
        val me: WidgetPerson,
        val partner: WidgetPerson,
        /** Null without a start date. */
        val days: Long?,
        val since: LocalDate?,
        val next: WidgetNext?,
        val feeling: Feeling?,
        /** My partner's last heart, while it is fresh ([NUDGE_FRESH]). */
        val nudgedAt: Instant?,
        val questions: WidgetQuestions,
        val premium: Boolean,
    ) : WidgetBoard

    companion object {
        /** How long "is thinking of you" stays on the widget. */
        val NUDGE_FRESH: Duration = Duration.ofHours(3)
    }
}

object WidgetRules {
    private const val DAILY_QUESTIONS = 4

    fun board(
        facts: WidgetFacts,
        now: Instant,
    ): WidgetBoard {
        val me = facts.me ?: return WidgetBoard.SignedOut
        val couple = facts.couple?.takeIf { it.active } ?: return WidgetBoard.NotPaired
        val today = CoupleDay.today(now, couple.dayRule)
        return WidgetBoard.Together(
            me = me.person(),
            partner = facts.partner?.person() ?: WidgetPerson("", null),
            days = couple.togetherSince?.let { ChronoUnit.DAYS.between(it, today).coerceAtLeast(0) },
            since = couple.togetherSince,
            next = facts.next?.let { next(it, couple.dayRule.zone, now) },
            feeling = facts.feeling?.takeIf { it.activeAt(now) },
            nudgedAt = facts.nudgedAt?.takeIf { now.isBefore(it.plus(WidgetBoard.NUDGE_FRESH)) },
            questions = questions(facts.questions?.takeIf { it.nextDayStart.isAfter(now) }),
            premium = couple.isPremium(now),
        )
    }

    /**
     * The next moment at which [board] reads differently although nothing arrived: a new day, a feeling or a heart that
     * fades, a date that has begun, premium that ends. Null when nothing is due (signed out).
     */
    fun nextChange(
        facts: WidgetFacts,
        now: Instant,
    ): Instant? {
        val couple = facts.couple?.takeIf { facts.me != null && it.active } ?: return null
        val zone = couple.dayRule.zone
        return listOfNotNull(
            CoupleDay.nextStart(now, couple.dayRule),
            // the countdown turns at midnight, which is not when the couple's day starts
            facts.next?.let {
                now
                    .atZone(zone)
                    .toLocalDate()
                    .plusDays(1)
                    .atStartOfDay(zone)
                    .toInstant()
            },
            facts.next?.overAt(zone),
            facts.feeling?.expiresAt,
            facts.nudgedAt?.plus(WidgetBoard.NUDGE_FRESH),
            facts.questions?.nextDayStart,
            couple.premiumUntil,
        ).filter { it.isAfter(now) }.minOrNull()
    }

    private fun Profile.person() = WidgetPerson(displayName, avatarPath)

    private fun next(
        event: NextTogether,
        zone: ZoneId,
        now: Instant,
    ): WidgetNext? {
        if (event.isOver(now, zone)) return null
        val countdown =
            when (val left = TogetherCountdowns.of(event.startsAt, now, zone, event.allDay)) {
                is TogetherCountdown.Days -> WidgetNext.Countdown.Days(left.days)
                TogetherCountdown.Tomorrow -> WidgetNext.Countdown.Tomorrow
                else -> WidgetNext.Countdown.Today
            }
        return WidgetNext(
            eventId = event.eventId,
            title = event.title,
            countdown = countdown,
            day = event.startsAt.atZone(zone).toLocalDate(),
            startsAt = event.startsAt.takeUnless { event.allDay },
            zone = zone,
        )
    }

    private fun questions(set: DailySet?): WidgetQuestions {
        val cards =
            set
                ?.items
                ?.sortedBy { it.position }
                ?.map { WidgetQuestions.Card(it.mine, it.theirs) }
                .orEmpty()
        if (cards.isEmpty()) {
            return WidgetQuestions.New(List(DAILY_QUESTIONS) { WidgetQuestions.Card(mine = false, theirs = false) })
        }
        val myLeft = cards.count { !it.mine }
        val theirLeft = cards.count { !it.theirs }
        return when {
            myLeft == 0 && theirLeft == 0 -> WidgetQuestions.AllOpen(cards)
            myLeft == 0 -> WidgetQuestions.WaitingForPartner(theirLeft, cards)
            cards.any { it.theirs && !it.mine } -> WidgetQuestions.PartnerWaits(myLeft, cards)
            myLeft == cards.size && theirLeft == cards.size -> WidgetQuestions.New(cards)
            else -> WidgetQuestions.Open(myLeft, started = myLeft < cards.size, cards)
        }
    }
}
