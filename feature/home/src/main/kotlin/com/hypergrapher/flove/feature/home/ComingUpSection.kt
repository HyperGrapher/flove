package com.hypergrapher.flove.feature.home

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import com.hypergrapher.flove.core.designsystem.DateLeaf
import com.hypergrapher.flove.core.designsystem.FloveCard
import com.hypergrapher.flove.core.designsystem.FloveCardVariant
import com.hypergrapher.flove.core.designsystem.FloveIcons
import com.hypergrapher.flove.core.designsystem.FloveTheme
import com.hypergrapher.flove.core.designsystem.IconTile
import com.hypergrapher.flove.core.designsystem.ListGroup
import com.hypergrapher.flove.core.designsystem.LocalWindowClass
import com.hypergrapher.flove.core.designsystem.Scene
import com.hypergrapher.flove.core.designsystem.SceneArt
import com.hypergrapher.flove.core.designsystem.SectionHeader
import com.hypergrapher.flove.core.designsystem.color
import com.hypergrapher.flove.core.model.ActivityType
import com.hypergrapher.flove.core.model.calendar.EventKind
import com.hypergrapher.flove.core.model.calendar.EventOccurrence
import com.hypergrapher.flove.core.model.calendar.NextTogether
import com.hypergrapher.flove.core.model.calendar.TogetherCountdown
import com.hypergrapher.flove.core.ui.songs.LocalSongBook
import com.hypergrapher.flove.core.ui.songs.MomentSongRow
import com.hypergrapher.flove.feature.calendar.CoupleNames
import com.hypergrapher.flove.feature.calendar.attendanceLabel
import com.hypergrapher.flove.feature.calendar.clockTime
import com.hypergrapher.flove.feature.calendar.eventTitle
import com.hypergrapher.flove.feature.calendar.kindColor
import com.hypergrapher.flove.feature.calendar.kindIcon
import com.hypergrapher.flove.feature.calendar.rememberClockStyle
import com.hypergrapher.flove.feature.calendar.shortDate
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import com.hypergrapher.flove.core.ui.R as UiR

/** Where the section leads. */
data class ComingUpActions(
    val onOpenCalendar: () -> Unit = {},
    /** Opens one occurrence; the day is the one shown (H1). */
    val onOpenEvent: (eventId: String, day: LocalDate) -> Unit = { _, _ -> },
    val onPlan: () -> Unit = {},
)

/**
 * Home's "Coming up" (D-208): the next time together as the main card, birthdays and the anniversary in their own warm
 * style, and the next three events. With nothing ahead, one card that invites to plan something.
 */
@Composable
fun ComingUpSection(
    state: ComingUpUiState,
    partnerName: String,
    actions: ComingUpActions,
    modifier: Modifier = Modifier,
) {
    if (!state.loaded) return
    val board = state.board
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(FloveTheme.spacing.s3)) {
        SectionHeader(
            stringResource(R.string.home_coming_up),
            actionText = stringResource(R.string.home_coming_up_calendar),
            onAction = actions.onOpenCalendar,
        )
        if (board.isEmpty) NothingPlannedCard(actions.onPlan)
        board.main?.let { MainCard(it, state, actions) }
        board.occasions.forEach { OccasionCard(it, state, partnerName, actions) }
        if (board.events.isNotEmpty()) {
            ListGroup {
                board.events.forEachIndexed { index, occurrence ->
                    if (index > 0) HorizontalDivider(color = FloveTheme.colors.line)
                    UpcomingRow(occurrence, state, partnerName, actions)
                }
            }
        }
    }
}

/** The next time together: the countdown large, then what and when. */
@Composable
private fun MainCard(
    next: NextTogether,
    state: ComingUpUiState,
    actions: ComingUpActions,
) {
    val spacing = FloveTheme.spacing
    val colors = FloveTheme.colors
    val clock = rememberClockStyle()
    val scene = if (LocalWindowClass.current.compact) FloveTheme.sizes.sceneSmall else FloveTheme.sizes.sceneCard
    val day = next.startsAt.atZone(state.zone).toLocalDate()
    val date = shortDate(next.startsAt, state.zone, clock.locale)
    val time =
        if (next.allDay) {
            stringResource(
                R.string.home_coming_up_all_day,
            )
        } else {
            clockTime(next.startsAt, state.zone, clock)
        }
    FloveCard(
        modifier = Modifier.fillMaxWidth(),
        accent = ActivityType.Calendar.color,
        edge = true,
        onClick = { actions.onOpenEvent(next.eventId, day) },
        scene = { SceneArt(Scene.Calendar, size = scene) },
    ) {
        Column(
            Modifier.padding(end = scene + spacing.s2).heightIn(min = scene),
            verticalArrangement = Arrangement.spacedBy(spacing.s1, Alignment.CenterVertically),
        ) {
            Text(
                text = stringResource(R.string.home_next_together).uppercase(clock.locale),
                style = FloveTheme.type.eyebrow,
                color = ActivityType.Calendar.color,
            )
            Text(text = countdownText(state.countdown), style = FloveTheme.type.number, color = colors.text)
            Text(
                text = next.title,
                style = FloveTheme.type.cardName,
                color = colors.text,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = stringResource(R.string.home_coming_up_meta, date, time),
                style = FloveTheme.type.small,
                color = colors.text2,
            )
        }
    }
}

/** A birthday or the anniversary: "Deniz's birthday in 24 days". */
@Composable
private fun OccasionCard(
    occurrence: EventOccurrence,
    state: ComingUpUiState,
    partnerName: String,
    actions: ComingUpActions,
) {
    val spacing = FloveTheme.spacing
    val colors = FloveTheme.colors
    val event = occurrence.event
    val clock = rememberClockStyle()
    val birthday = event.kind == EventKind.Birthday
    FloveCard(
        modifier = Modifier.fillMaxWidth(),
        variant = if (birthday) FloveCardVariant.Warm else FloveCardVariant.Rose,
        onClick = { actions.onOpenEvent(event.id, occurrence.day) },
    ) {
        Column {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(spacing.s3),
            ) {
                IconTile(icon = kindIcon(event.kind), tint = kindColor(event.kind), large = true)
                Column(Modifier.weight(1f)) {
                    Text(
                        text = occasionText(occurrence, state, partnerName),
                        style = FloveTheme.type.cardName,
                        color = colors.text,
                    )
                    Text(
                        text = shortDate(occurrence.startsAt, state.zone, clock.locale),
                        style = FloveTheme.type.caption,
                        color = colors.text2,
                    )
                }
            }
            val song = LocalSongBook.current.ourSong
            if (event.kind == EventKind.Anniversary && song != null) {
                HorizontalDivider(Modifier.padding(vertical = spacing.s3), color = colors.line)
                MomentSongRow(song, stringResource(UiR.string.song_ours))
            }
        }
    }
}

@Composable
private fun occasionText(
    occurrence: EventOccurrence,
    state: ComingUpUiState,
    partnerName: String,
): String {
    val event = occurrence.event
    val days = ChronoUnit.DAYS.between(state.today, occurrence.day).toInt()
    val months =
        ChronoUnit.MONTHS
            .between(state.today, occurrence.day)
            .toInt()
            .coerceAtLeast(2)
    val own = event.personId != null && event.personId == state.myId
    val who =
        when {
            event.kind != EventKind.Birthday -> OccasionTexts.Anniversary
            own -> OccasionTexts.OwnBirthday
            else -> OccasionTexts.Birthday
        }
    // The partner's name as the profile has it now (L5); the event's title is the fallback.
    val name = partnerName.ifBlank { event.title }
    return when {
        days <= 0 -> stringResource(who.today, name)
        days == 1 -> stringResource(who.tomorrow, name)
        days < DAYS_IN_TWO_MONTHS -> pluralStringResource(who.days, days, name, days)
        else -> pluralStringResource(who.months, months, name, months)
    }
}

/** One of the next three events: the date as a small calendar leaf, then the title, the time and who is in it. */
@Composable
private fun UpcomingRow(
    occurrence: EventOccurrence,
    state: ComingUpUiState,
    partnerName: String,
    actions: ComingUpActions,
) {
    val spacing = FloveTheme.spacing
    val colors = FloveTheme.colors
    val event = occurrence.event
    val clock = rememberClockStyle()
    val me = state.myId.orEmpty()
    val time =
        if (event.allDay) {
            stringResource(R.string.home_coming_up_all_day)
        } else {
            clockTime(occurrence.startsAt, state.zone, clock)
        }
    val who = attendanceLabel(event.attendanceFor(me), event.together, partnerName)
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(role = Role.Button) { actions.onOpenEvent(event.id, occurrence.day) }
            .heightIn(min = spacing.s8)
            .padding(horizontal = spacing.s4, vertical = spacing.s3),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(spacing.s3),
    ) {
        DateLeaf(
            day = occurrence.day.dayOfMonth.toString(),
            month = occurrence.day.format(DateTimeFormatter.ofPattern("MMM", clock.locale)),
            color = kindColor(event.kind),
        )
        Column(Modifier.weight(1f)) {
            Text(
                text = eventTitle(event, CoupleNames(state.myId, "", partnerName)),
                style = FloveTheme.type.label,
                color = colors.text,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = stringResource(R.string.home_coming_up_meta, time, who),
                style = FloveTheme.type.caption,
                color = colors.text2,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Icon(FloveIcons.ChevronRight, contentDescription = null, tint = colors.text3)
    }
}

@Composable
private fun NothingPlannedCard(onPlan: () -> Unit) {
    val spacing = FloveTheme.spacing
    val colors = FloveTheme.colors
    FloveCard(modifier = Modifier.fillMaxWidth(), accent = ActivityType.Calendar.color, onClick = onPlan) {
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(spacing.s3),
        ) {
            SceneArt(Scene.Calendar, size = FloveTheme.sizes.sceneSmall)
            Column(Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.home_coming_up_empty_title),
                    style = FloveTheme.type.section,
                    color = colors.text,
                )
                Text(
                    text = stringResource(R.string.home_coming_up_empty_body),
                    style = FloveTheme.type.small,
                    color = colors.text2,
                )
            }
            Icon(FloveIcons.ChevronRight, contentDescription = null, tint = colors.text3)
        }
    }
}

/** The countdown in the short form the card uses: "15 min", "3 h", "2 d" or "Today!". */
@Composable
private fun countdownText(countdown: TogetherCountdown?): String =
    when (countdown) {
        null, TogetherCountdown.Today -> stringResource(R.string.home_countdown_today)
        TogetherCountdown.Tomorrow -> stringResource(R.string.home_countdown_tomorrow)
        is TogetherCountdown.Days -> stringResource(R.string.home_countdown_days, countdown.days)
        is TogetherCountdown.Hours -> stringResource(R.string.home_countdown_hours, countdown.hours)
        is TogetherCountdown.Minutes -> stringResource(R.string.home_countdown_minutes, countdown.minutes)
    }

/** The texts of one occasion by how far off it is. */
private enum class OccasionTexts(
    val today: Int,
    val tomorrow: Int,
    val days: Int,
    val months: Int,
) {
    Birthday(
        R.string.home_birthday_today,
        R.string.home_birthday_tomorrow,
        R.plurals.home_birthday_days,
        R.plurals.home_birthday_months,
    ),
    OwnBirthday(
        R.string.home_own_birthday_today,
        R.string.home_own_birthday_tomorrow,
        R.plurals.home_own_birthday_days,
        R.plurals.home_own_birthday_months,
    ),
    Anniversary(
        R.string.home_anniversary_today,
        R.string.home_anniversary_tomorrow,
        R.plurals.home_anniversary_days,
        R.plurals.home_anniversary_months,
    ),
}

private const val DAYS_IN_TWO_MONTHS = 60
