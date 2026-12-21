package com.hypergrapher.flove.feature.calendar

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.hypergrapher.flove.core.designsystem.Avatar
import com.hypergrapher.flove.core.designsystem.AvatarPair
import com.hypergrapher.flove.core.designsystem.AvatarSize
import com.hypergrapher.flove.core.designsystem.AvatarTone
import com.hypergrapher.flove.core.designsystem.FloveButton
import com.hypergrapher.flove.core.designsystem.FloveCard
import com.hypergrapher.flove.core.designsystem.FloveCardVariant
import com.hypergrapher.flove.core.designsystem.FloveDatePickerDialog
import com.hypergrapher.flove.core.designsystem.FloveIconButton
import com.hypergrapher.flove.core.designsystem.FloveIcons
import com.hypergrapher.flove.core.designsystem.FloveTheme
import com.hypergrapher.flove.core.designsystem.FloveTopBar
import com.hypergrapher.flove.core.designsystem.IconTile
import com.hypergrapher.flove.core.designsystem.SectionHeader
import com.hypergrapher.flove.core.model.ActivityType
import com.hypergrapher.flove.core.model.calendar.Attendance
import com.hypergrapher.flove.core.model.calendar.EventKind
import com.hypergrapher.flove.core.model.calendar.EventOccurrence
import com.hypergrapher.flove.core.model.calendar.NextTogether
import com.hypergrapher.flove.core.model.calendar.TogetherCountdown
import com.hypergrapher.flove.core.model.calendar.monthGrid
import com.hypergrapher.flove.core.model.calendar.weekStartFor
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth

/** What the calendar screen does. */
data class CalendarActions(
    val onBack: () -> Unit,
    val onAdd: () -> Unit,
    val onOpenEvent: (String) -> Unit,
    val onPreviousMonth: () -> Unit,
    val onNextMonth: () -> Unit,
    val onSelect: (LocalDate) -> Unit,
    val onSetBirthday: (LocalDate) -> Unit,
    val onRetry: () -> Unit,
)

/**
 * The shared calendar (docs/design/04-screens.md, mockups/15-calendar.html): the "Next time together" card, the month
 * grid with a dot per kind, the day list, the birthday prompt while mine is missing, and "Plan something".
 */
@Composable
fun CalendarRoute(
    onBack: () -> Unit,
    onAdd: () -> Unit,
    onOpenEvent: (String) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: CalendarViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    CalendarContent(
        state = state,
        clock = rememberClockStyle(),
        actions =
            CalendarActions(
                onBack = onBack,
                onAdd = onAdd,
                onOpenEvent = onOpenEvent,
                onPreviousMonth = viewModel::previousMonth,
                onNextMonth = viewModel::nextMonth,
                onSelect = viewModel::select,
                onSetBirthday = viewModel::setBirthday,
                onRetry = viewModel::retry,
            ),
        modifier = modifier,
    )
}

private const val WEEK_DAYS = 7L

/** The bottom action of the calendar: plan something. It sits above the navigation bar. */
@Composable
private fun PlanButton(onClick: () -> Unit) {
    FloveButton(
        text = stringResource(R.string.calendar_plan),
        onClick = onClick,
        leadingIcon = FloveIcons.CalendarPlus,
        modifier =
            Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = FloveTheme.spacing.screen, vertical = FloveTheme.spacing.s3),
    )
}

/** The calendar without its view model. */
@Composable
fun CalendarContent(
    state: CalendarUiState,
    clock: ClockStyle,
    actions: CalendarActions,
    modifier: Modifier = Modifier,
) {
    val spacing = FloveTheme.spacing
    val colors = FloveTheme.colors
    var pickingBirthday by rememberSaveable { mutableStateOf(false) }
    Column(modifier.fillMaxSize().background(colors.bg)) {
        FloveTopBar(title = stringResource(R.string.calendar_title), onBack = actions.onBack) {
            FloveIconButton(
                icon = FloveIcons.Plus,
                contentDescription = stringResource(R.string.calendar_add),
                onClick = actions.onAdd,
            )
        }
        LazyColumn(
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(horizontal = spacing.screen, vertical = spacing.s3),
            verticalArrangement = Arrangement.spacedBy(spacing.s4),
        ) {
            state.next?.let { next ->
                item(
                    key = "together",
                ) { TogetherCard(next, state, clock, onClick = { actions.onOpenEvent(next.eventId) }) }
            }
            if (state.loaded && state.birthdayMissing) {
                item(key = "birthday") { BirthdayPrompt(onClick = { pickingBirthday = true }) }
            }
            item(key = "month") { MonthCard(state, clock, actions) }
            item(key = "day-heading") { SectionHeader(title = dayHeading(state.selected, clock.locale)) }
            when {
                state.failed -> {
                    item(key = "failed") { LoadFailed(onRetry = actions.onRetry) }
                }

                !state.loaded -> {
                    Unit
                }

                else -> {
                    val events = state.days[state.selected].orEmpty()
                    if (events.isEmpty()) {
                        item(key = "nothing") {
                            Text(
                                text = stringResource(R.string.calendar_nothing_on_day),
                                style = FloveTheme.type.body,
                                color = colors.text2,
                                modifier = Modifier.fillMaxWidth().padding(vertical = spacing.s4),
                                textAlign = TextAlign.Center,
                            )
                        }
                    } else {
                        items(events, key = { "${it.event.id}-${it.startsAt}" }) { occurrence ->
                            EventRow(occurrence, state, clock, onClick = { actions.onOpenEvent(occurrence.event.id) })
                        }
                    }
                }
            }
            item(key = "zone") {
                Text(
                    text = stringResource(R.string.calendar_timezone_note, state.zone.id),
                    style = FloveTheme.type.caption,
                    color = colors.text3,
                    modifier = Modifier.fillMaxWidth(),
                    textAlign = TextAlign.Center,
                )
            }
        }
        PlanButton(onClick = actions.onAdd)
    }
    if (pickingBirthday) {
        FloveDatePickerDialog(
            initial = state.today.minusYears(BIRTHDAY_GUESS_YEARS),
            maxDate = state.today,
            onPicked = { day ->
                pickingBirthday = false
                actions.onSetBirthday(day)
            },
            onDismiss = { pickingBirthday = false },
        )
    }
}

private const val BIRTHDAY_GUESS_YEARS = 25L

/** The "Next time together" card: the countdown in big figures, the title and when. */
@Composable
private fun TogetherCard(
    next: NextTogether,
    state: CalendarUiState,
    clock: ClockStyle,
    onClick: () -> Unit,
) {
    val spacing = FloveTheme.spacing
    val colors = FloveTheme.colors
    FloveCard(modifier = Modifier.fillMaxWidth(), variant = FloveCardVariant.Indigo, onClick = onClick) {
        Row(
            Modifier.fillMaxWidth().padding(spacing.s4),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.calendar_next_together),
                    style = FloveTheme.type.eyebrow,
                    color = kindColor(EventKind.Date),
                )
                Text(
                    text = next.title,
                    style = FloveTheme.type.heading,
                    color = colors.text,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = captionFor(next.startsAt, next.allDay, state, clock),
                    style = FloveTheme.type.small,
                    color = colors.text2,
                )
            }
            CountdownFigure(state.countdown)
        }
    }
}

/** The big figure of the countdown: "19" with "days" under it, or "Today!". */
@Composable
private fun CountdownFigure(countdown: TogetherCountdown?) {
    val colors = FloveTheme.colors
    when (countdown) {
        null -> {
            Unit
        }

        TogetherCountdown.Today -> {
            Text(
                text = stringResource(R.string.calendar_countdown_today),
                style = FloveTheme.type.numberSmall,
                color = colors.text,
            )
        }

        is TogetherCountdown.Days -> {
            Figure(
                countdown.days,
                pluralStringResource(R.plurals.calendar_unit_days, countdown.days.toInt(), countdown.days),
            )
        }

        is TogetherCountdown.Hours -> {
            Figure(
                countdown.hours,
                pluralStringResource(R.plurals.calendar_unit_hours, countdown.hours.toInt(), countdown.hours),
            )
        }

        is TogetherCountdown.Minutes -> {
            Figure(
                countdown.minutes,
                pluralStringResource(R.plurals.calendar_unit_minutes, countdown.minutes.toInt(), countdown.minutes),
            )
        }
    }
}

@Composable
private fun Figure(
    number: Long,
    unit: String,
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(text = number.toString(), style = FloveTheme.type.number, color = FloveTheme.colors.text)
        Text(text = unit, style = FloveTheme.type.caption, color = FloveTheme.colors.text2)
    }
}

@Composable
private fun captionFor(
    startsAt: Instant,
    allDay: Boolean,
    state: CalendarUiState,
    clock: ClockStyle,
): String {
    val date = shortDate(startsAt, state.zone, clock.locale)
    val time = if (allDay) stringResource(R.string.calendar_all_day) else clockTime(startsAt, state.zone, clock)
    return "$date · $time"
}

@Composable
private fun BirthdayPrompt(onClick: () -> Unit) {
    val spacing = FloveTheme.spacing
    val colors = FloveTheme.colors
    FloveCard(modifier = Modifier.fillMaxWidth(), variant = FloveCardVariant.Warm, onClick = onClick) {
        Row(
            Modifier.fillMaxWidth().padding(spacing.s4),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(spacing.s3),
        ) {
            IconTile(icon = FloveIcons.Cake, tint = colors.amber)
            Column(Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.calendar_birthday_prompt_title),
                    style = FloveTheme.type.heading,
                    color = colors.text,
                )
                Text(
                    text = stringResource(R.string.calendar_birthday_prompt_body),
                    style = FloveTheme.type.small,
                    color = colors.text2,
                )
            }
            Text(
                text = stringResource(R.string.calendar_birthday_prompt_action),
                style = FloveTheme.type.label,
                color = colors.roseText,
            )
        }
    }
}

/** The month card: the header with the month and its arrows, the weekday row and the grid of days. */
@Composable
private fun MonthCard(
    state: CalendarUiState,
    clock: ClockStyle,
    actions: CalendarActions,
) {
    val spacing = FloveTheme.spacing
    val colors = FloveTheme.colors
    val weekStart = remember(clock.locale) { weekStartFor(clock.locale) }
    val weeks = remember(state.month, weekStart) { monthGrid(state.month, weekStart) }
    FloveCard(modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.fillMaxWidth().padding(spacing.s3)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                FloveIconButton(
                    icon = FloveIcons.ChevronLeft,
                    contentDescription = stringResource(R.string.calendar_previous_month),
                    onClick = actions.onPreviousMonth,
                )
                Text(
                    text = monthTitle(state.month, clock.locale),
                    style = FloveTheme.type.heading,
                    color = colors.text,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f),
                )
                FloveIconButton(
                    icon = FloveIcons.ChevronRight,
                    contentDescription = stringResource(R.string.calendar_next_month),
                    onClick = actions.onNextMonth,
                )
            }
            Row(Modifier.fillMaxWidth().padding(vertical = spacing.s1)) {
                for (offset in 0L until WEEK_DAYS) {
                    Text(
                        text = weekdayLabel(weekStart.plus(offset), clock.locale),
                        style = FloveTheme.type.caption,
                        color = colors.text3,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
            weeks.forEach { week ->
                Row(Modifier.fillMaxWidth()) {
                    week.forEach { day -> DayCell(day, state, actions) }
                }
            }
        }
    }
}

/** One day of the grid: the number (selected in rose, today outlined) and a dot for each kind of event that day. */
@Composable
private fun RowScope.DayCell(
    day: LocalDate?,
    state: CalendarUiState,
    actions: CalendarActions,
) {
    val colors = FloveTheme.colors
    val sizes = FloveTheme.sizes
    val spacing = FloveTheme.spacing
    val selected = day != null && day == state.selected
    val today = day != null && day == state.today
    val inMonth = day != null && YearMonth.from(day) == state.month
    val kinds =
        day
            ?.let { state.days[it] }
            .orEmpty()
            .map { it.event.kind }
            .distinct()
            .take(MAX_DOTS)
    Column(
        modifier =
            Modifier.weight(1f).then(
                if (day !=
                    null
                ) {
                    Modifier.clickable { actions.onSelect(day) }
                } else {
                    Modifier
                },
            ),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier =
                Modifier
                    .size(sizes.calendarDay)
                    .clip(CircleShape)
                    .then(if (selected) Modifier.background(colors.rose) else Modifier)
                    .then(if (today && !selected) Modifier.border(1.dp, colors.violet, CircleShape) else Modifier),
            contentAlignment = Alignment.Center,
        ) {
            if (day != null) {
                Text(
                    text = day.dayOfMonth.toString(),
                    style = FloveTheme.type.small,
                    color =
                        when {
                            selected -> colors.onAccent
                            inMonth -> colors.text
                            else -> colors.text3
                        },
                )
            }
        }
        Row(
            modifier = Modifier.height(sizes.calendarDot),
            horizontalArrangement = Arrangement.spacedBy(spacing.s1),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            kinds.forEach { kind ->
                Box(Modifier.size(sizes.calendarDot).clip(CircleShape).background(kindColor(kind)))
            }
        }
        Spacer(Modifier.height(spacing.s1))
    }
}

private const val MAX_DOTS = 3

/** One event of the selected day: its time, a bar in its kind's colour, the title and kind, and who is in it. */
@Composable
private fun EventRow(
    occurrence: EventOccurrence,
    state: CalendarUiState,
    clock: ClockStyle,
    onClick: () -> Unit,
) {
    val spacing = FloveTheme.spacing
    val colors = FloveTheme.colors
    val sizes = FloveTheme.sizes
    val event = occurrence.event
    val attendance = state.myId?.let { event.attendanceFor(it) }
    val time =
        if (event.allDay) {
            stringResource(
                R.string.calendar_all_day,
            )
        } else {
            clockTime(occurrence.startsAt, state.zone, clock)
        }
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .height(IntrinsicSize.Min)
                .clip(RoundedCornerShape(FloveTheme.radii.md))
                .clickable(onClick = onClick),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = time,
            style = FloveTheme.type.small,
            color = colors.text2,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.width(sizes.calendarWhen),
        )
        Box(
            Modifier
                .width(sizes.calendarBar)
                .fillMaxHeight()
                .clip(CircleShape)
                .background(kindColor(event.kind)),
        )
        Spacer(Modifier.width(spacing.s3))
        Column(Modifier.weight(1f).padding(vertical = spacing.s2)) {
            Text(
                text = eventTitle(event),
                style = FloveTheme.type.heading,
                color = colors.text,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(text = kindLabel(event.kind), style = FloveTheme.type.small, color = colors.text2)
        }
        AttendeeAvatars(attendance, state)
    }
}

/** The people in an event as avatars: both of us as a pair, otherwise the one who is in it. */
@Composable
private fun AttendeeAvatars(
    attendance: Attendance?,
    state: CalendarUiState,
) {
    when {
        attendance == null -> {
            Unit
        }

        attendance.me && attendance.partner -> {
            AvatarPair(myInitial = state.myInitial, partnerInitial = state.partnerInitial, size = AvatarSize.Xs)
        }

        attendance.partner -> {
            Avatar(initial = state.partnerInitial, size = AvatarSize.Xs, tone = AvatarTone.Partner)
        }

        else -> {
            Avatar(initial = state.myInitial, size = AvatarSize.Xs, tone = AvatarTone.Me)
        }
    }
}

@Composable
private fun LoadFailed(onRetry: () -> Unit) {
    val spacing = FloveTheme.spacing
    Column(
        Modifier.fillMaxWidth().padding(vertical = spacing.s4),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(spacing.s3),
    ) {
        Text(
            text = stringResource(R.string.calendar_load_failed),
            style = FloveTheme.type.body,
            color = FloveTheme.colors.text2,
            textAlign = TextAlign.Center,
        )
        FloveButton(text = stringResource(R.string.calendar_retry), onClick = onRetry)
    }
}
