package com.hypergrapher.flove.feature.explore

import android.content.Context
import android.text.format.DateFormat
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import com.hypergrapher.flove.core.designsystem.games.DeckLook
import com.hypergrapher.flove.core.designsystem.games.RoundLook
import com.hypergrapher.flove.core.model.games.ExploreRules
import com.hypergrapher.flove.core.model.games.GameDeck
import com.hypergrapher.flove.core.model.games.GamePeople
import com.hypergrapher.flove.core.model.games.GameType
import com.hypergrapher.flove.core.model.games.RoundCard
import com.hypergrapher.flove.core.model.games.RoundRules
import com.hypergrapher.flove.core.ui.games.depthRangeRes
import com.hypergrapher.flove.core.ui.games.depthRes
import com.hypergrapher.flove.core.ui.games.nameRes
import com.hypergrapher.flove.core.ui.games.resultLine
import com.hypergrapher.flove.core.ui.games.resultSub
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs
import com.hypergrapher.flove.core.ui.R as UiR

private const val MINUTES_PER_HOUR = 60

/** "08:41 for Deniz, 1 hour behind you"; null while the partner's zone is unknown. */
internal fun partnerTime(
    context: Context,
    people: GamePeople,
    partner: String,
    now: Instant,
    mine: ZoneId,
): String? {
    val zone = people.partnerZone
    val ahead = people.minutesAhead(now, mine)
    if (zone == null || ahead == null) return null
    val pattern = if (DateFormat.is24HourFormat(context)) "HH:mm" else "h:mm a"
    val time = DateTimeFormatter.ofPattern(pattern, Locale.getDefault()).format(now.atZone(zone))
    if (ahead == 0) return context.getString(R.string.explore_time_same, time)
    val hours = abs(ahead) / MINUTES_PER_HOUR
    val minutes = abs(ahead) % MINUTES_PER_HOUR
    val gap =
        if (minutes == 0) {
            context.resources.getQuantityString(R.plurals.explore_hours, hours, hours)
        } else {
            context.getString(R.string.explore_hours_minutes, hours, minutes)
        }
    return context.getString(
        if (ahead > 0) R.string.explore_time_ahead else R.string.explore_time_behind,
        time,
        partner,
        gap,
    )
}

/** "Dec 18" / "18. Dez." in the phone's language; the year is added when it is not this one. */
internal fun dayText(
    at: Instant,
    now: Instant,
    zone: ZoneId = ZoneId.systemDefault(),
): String {
    val locale = Locale.getDefault()
    val day = at.atZone(zone)
    val skeleton = if (day.year == now.atZone(zone).year) "MMMd" else "yMMMd"
    return DateTimeFormatter.ofPattern(DateFormat.getBestDateTimePattern(locale, skeleton), locale).format(day)
}

internal fun monthText(
    at: Instant,
    zone: ZoneId = ZoneId.systemDefault(),
): String {
    val locale = Locale.getDefault()
    return DateTimeFormatter.ofPattern("LLLL yyyy", locale).format(at.atZone(zone))
}

/** "1 January" in the phone's language. */
private fun uiDay(day: LocalDate): String {
    val locale = Locale.getDefault()
    return DateTimeFormatter.ofPattern(DateFormat.getBestDateTimePattern(locale, "MMMMd"), locale).format(day)
}

/** What is left in a deck, in words. */
@Composable
@ReadOnlyComposable
internal fun seenLine(
    deck: GameDeck,
    long: Boolean = false,
): String =
    when {
        deck.freeFrom != null -> {
            stringResource(R.string.explore_deck_next, uiDay(checkNotNull(deck.freeFrom)))
        }

        !deck.playable -> {
            deck.opensAt?.let { stringResource(R.string.explore_deck_opens_at, stringResource(depthRes(it))) }
                ?: stringResource(R.string.explore_deck_soon)
        }

        // every check-up asks about the same areas
        deck.checkUp -> {
            stringResource(R.string.explore_deck_check_up)
        }

        deck.fresh == 0 && deck.seen > 0 -> {
            stringResource(R.string.explore_deck_all_seen)
        }

        deck.seen == 0 -> {
            pluralStringResource(R.plurals.explore_deck_fresh, deck.fresh, deck.fresh)
        }

        long -> {
            stringResource(R.string.explore_deck_seen_fresh, deck.seen, deck.fresh)
        }

        else -> {
            stringResource(R.string.explore_deck_seen, deck.seen, deck.total)
        }
    }

@Composable
@ReadOnlyComposable
internal fun deckLook(
    deck: GameDeck,
    type: GameType,
    premium: Boolean,
    long: Boolean = false,
): DeckLook {
    val locked = !ExploreRules.canStart(deck, premium)
    val tier = stringResource(if (deck.premium) UiR.string.game_premium else UiR.string.game_free)
    val depth = stringResource(depthRangeRes(deck.minDepth, deck.maxDepth))
    return DeckLook(
        type = type,
        typeName = stringResource(type.nameRes),
        title = deck.title,
        description = deck.description,
        artKey = deck.art,
        seenFraction = if (deck.total == 0) 0f else deck.seen.toFloat() / deck.total,
        seenLabel = if (deck.openRound != null) stringResource(R.string.explore_deck_open) else seenLine(deck, long),
        depthLabel = if (long) depth else stringResource(R.string.explore_deck_meta, depth, tier),
        lockedLabel = if (locked) stringResource(UiR.string.game_premium) else null,
        newLabel = if (deck.newSinceLast > 0) stringResource(UiR.string.game_new) else null,
    )
}

/** A finished round as a row. */
@Composable
@ReadOnlyComposable
internal fun finishedLook(
    round: RoundCard,
    type: GameType,
    now: Instant,
    showType: Boolean = true,
): RoundLook {
    val day = dayText(round.completedAt ?: round.createdAt, now)
    return RoundLook(
        type = type,
        title = round.title,
        meta = if (showType) stringResource(R.string.explore_deck_meta, stringResource(type.nameRes), day) else day,
        result = resultLine(round),
        sub = resultSub(round),
        matched = round.summary?.let { RoundRules.strip(it) }.orEmpty(),
    )
}

/** Where a round in play stands: my turn, or how far the partner is. */
@Composable
@ReadOnlyComposable
internal fun statusLine(
    round: RoundCard,
    people: GamePeople,
): Pair<String?, String> =
    if (round.myTurn) {
        stringResource(R.string.explore_status_turn) to
            stringResource(R.string.explore_status_progress, round.myDone, round.size)
    } else {
        null to
            stringResource(
                R.string.explore_status_waiting,
                people.partnerName.ifBlank { stringResource(UiR.string.game_partner_fallback) },
                round.partnerDone,
                round.size,
            )
    }
