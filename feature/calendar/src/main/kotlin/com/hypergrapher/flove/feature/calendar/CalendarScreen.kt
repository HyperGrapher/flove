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
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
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
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.hypergrapher.flove.core.designsystem.Avatar
import com.hypergrapher.flove.core.designsystem.AvatarPair
import com.hypergrapher.flove.core.designsystem.AvatarSize
import com.hypergrapher.flove.core.designsystem.AvatarTone
import com.hypergrapher.flove.core.designsystem.EmptyState
import com.hypergrapher.flove.core.designsystem.FloveButton
import com.hypergrapher.flove.core.designsystem.FloveCard
import com.hypergrapher.flove.core.designsystem.FloveCardVariant
import com.hypergrapher.flove.core.designsystem.FloveDatePickerDialog
import com.hypergrapher.flove.core.designsystem.FloveIconButton
import com.hypergrapher.flove.core.designsystem.FloveIcons
import com.hypergrapher.flove.core.designsystem.FloveTheme
import com.hypergrapher.flove.core.designsystem.FloveTopBar
import com.hypergrapher.flove.core.designsystem.GradientText
import com.hypergrapher.flove.core.designsystem.IconTile
import com.hypergrapher.flove.core.designsystem.Scene
import com.hypergrapher.flove.core.designsystem.SceneArt
import com.hypergrapher.flove.core.designsystem.SectionHeader
import com.hypergrapher.flove.core.model.ActivityType
import com.hypergrapher.flove.core.model.calendar.Attendance
import com.hypergrapher.flove.core.model.calendar.CalendarEvent
import com.hypergrapher.flove.core.model.calendar.EventKind
import com.hypergrapher.flove.core.model.calendar.EventOccurrence
import com.hypergrapher.flove.core.model.calendar.NextTogether
import com.hypergrapher.flove.core.model.calendar.TogetherCountdown
import com.hypergrapher.flove.core.model.calendar.monthGrid
import com.hypergrapher.flove.core.model.calendar.weekStartFor
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import com.hypergrapher.flove.core.designsystem.R as DesignR

/** What the calendar screen does. */
data class CalendarActions(
    val onBack: () -> Unit,
    val onAdd: () -> Unit,
    /** An event and the day of the occurrence meant (H1). */
    val onOpenEvent: (String, LocalDate) -> Unit,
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
    onOpenEvent: (String, LocalDate) -> Unit,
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
            verticalArrangement = Arrangement.spacedBy(spacing.s3),
        ) {
            state.next?.let { next ->
                item(
                    key = "together",
                ) {
                    val day = next.startsAt.atZone(state.zone).toLocalDate()
                    TogetherCard(next, state, clock, onClick = { actions.onOpenEvent(next.eventId, day) })
                }
            }
            if (state.loaded && state.birthdayMissing) {
                item(key = "birthday") {
                    BirthdayPrompt(failed = state.birthdayFailed, onClick = { pickingBirthday = true })
                }
            }
            item(key = "month") { MonthCard(state, clock, actions) }
            item(key = "day-heading") { SectionHeader(title = dayHeading(state.selected, clock.locale)) }
            dayEvents(state, clock, actions)
            comingUpEvents(state, clock, actions)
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

/** The selected day's events, or why there are none to show. */
private fun LazyListScope.dayEvents(
    state: CalendarUiState,
    clock: ClockStyle,
    actions: CalendarActions,
) {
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
                        color = FloveTheme.colors.text2,
                        modifier = Modifier.fillMaxWidth().padding(vertical = FloveTheme.spacing.s4),
                        textAlign = TextAlign.Center,
                    )
                }
            } else {
                items(events, key = { "${it.event.id}-${it.startsAt}" }) { occurrence ->
                    EventRow(occurrence, state, clock, onClick = actions.open(occurrence))
                }
            }
        }
    }
}

/** The next few events after today, under today's. */
private fun LazyListScope.comingUpEvents(
    state: CalendarUiState,
    clock: ClockStyle,
    actions: CalendarActions,
) {
    if (state.comingUp.isNotEmpty()) {
        item(key = "coming-heading") { SectionHeader(title = stringResource(R.string.calendar_coming_up)) }
        items(state.comingUp, key = { "coming-${it.event.id}-${it.startsAt}" }) { occurrence ->
            EventRow(occurrence, state, clock, onClick = actions.open(occurrence), showDate = true)
        }
    }
}

private const val BIRTHDAY_GUESS_YEARS = 25L
private const val PAST_BAR_ALPHA = 0.4f

private fun CalendarActions.open(occurrence: EventOccurrence): () -> Unit =
    { onOpenEvent(occurrence.event.id, occurrence.day) }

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
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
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
    when (countdown) {
        null -> {
            Unit
        }

        TogetherCountdown.Today -> {
            GradientText(
                text = stringResource(R.string.calendar_countdown_today),
                style = FloveTheme.type.numberSmall,
            )
        }

        TogetherCountdown.Tomorrow -> {
            GradientText(
                text = stringResource(R.string.calendar_countdown_tomorrow),
                style = FloveTheme.type.numberSmall,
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
        GradientText(text = number.toString(), style = FloveTheme.type.number)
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
private fun BirthdayPrompt(
    failed: Boolean,
    onClick: () -> Unit,
) {
    val spacing = FloveTheme.spacing
    val colors = FloveTheme.colors
    FloveCard(modifier = Modifier.fillMaxWidth(), variant = FloveCardVariant.Warm, onClick = onClick) {
        Row(
            Modifier.fillMaxWidth(),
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
                if (failed) {
                    Text(
                        text = stringResource(R.string.calendar_birthday_failed),
                        style = FloveTheme.type.small,
                        color = colors.error,
                    )
                }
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
    val weeks = remember(state.month, weekStart) { gridDays(state.month, weekStart) }
    FloveCard(modifier = Modifier.fillMaxWidth()) {
        // The card pads its content already; more would push the day list off a small screen (L9).
        Column(Modifier.fillMaxWidth()) {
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
                    week.forEach { day -> DayCell(day, state, clock, actions) }
                }
            }
        }
    }
}

/** The month's weeks with the days of the neighbouring months filled in (shown greyed, as the mockup does). */
private fun gridDays(
    month: YearMonth,
    weekStart: DayOfWeek,
): List<List<LocalDate>> {
    val weeks = monthGrid(month, weekStart)
    val first = weeks.first()
    val start = month.atDay(1).minusDays(first.indexOfFirst { it != null }.toLong())
    return List(weeks.size) { week -> List(first.size) { start.plusDays((week * first.size + it).toLong()) } }
}

/**
 * One day of the grid: the number (selected in rose, today outlined) and inside the circle a dot for each colour of
 * event that day (L15). It is read out with its date and the number of events (L12).
 */
@Composable
private fun RowScope.DayCell(
    day: LocalDate,
    state: CalendarUiState,
    clock: ClockStyle,
    actions: CalendarActions,
) {
    val colors = FloveTheme.colors
    val sizes = FloveTheme.sizes
    val spacing = FloveTheme.spacing
    val selected = day == state.selected
    val today = day == state.today
    val inMonth = YearMonth.from(day) == state.month
    val events = state.days[day].orEmpty()
    val dots = events.map { kindColor(it.event.kind) }.distinct().take(MAX_DOTS)
    val spoken = spokenDay(day, clock.locale)
    val description =
        if (events.isEmpty()) {
            spoken
        } else {
            pluralStringResource(R.plurals.calendar_day_events, events.size, spoken, events.size)
        }
    Box(
        modifier =
            Modifier
                .weight(1f)
                .clickable { actions.onSelect(day) }
                .clearAndSetSemantics {
                    contentDescription = description
                    this.selected = selected
                    onClick {
                        actions.onSelect(day)
                        true
                    }
                },
        contentAlignment = Alignment.Center,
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
            Row(
                modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = spacing.s1),
                horizontalArrangement = Arrangement.spacedBy(spacing.s1),
            ) {
                dots.forEach { colour ->
                    Box(
                        Modifier
                            .size(sizes.calendarDot)
                            .clip(CircleShape)
                            .background(if (selected) colors.onAccent else colour),
                    )
                }
            }
        }
    }
}

private const val MAX_DOTS = 3

/**
 * One event: its time (or, in "Coming up", its date), a bar in its kind's colour, the title and a caption, and who is
 * in it (a cake for a birthday).
 */
@Composable
private fun EventRow(
    occurrence: EventOccurrence,
    state: CalendarUiState,
    clock: ClockStyle,
    onClick: () -> Unit,
    showDate: Boolean = false,
) {
    val spacing = FloveTheme.spacing
    val colors = FloveTheme.colors
    val sizes = FloveTheme.sizes
    val event = occurrence.event
    val attendance = state.myId?.let { event.attendanceFor(it) }
    // A past event reads dimmed (D-209).
    val past = occurrence.isOver(state.now, state.zone)
    val titleColor = if (past) colors.text3 else colors.text
    val detailColor = if (past) colors.text3 else colors.text2
    val barColor = kindColor(event.kind)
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
            text = if (showDate) columnDate(occurrence.day, clock.locale) else time,
            style = FloveTheme.type.small,
            color = detailColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.width(sizes.calendarWhen),
        )
        Box(
            Modifier
                .width(sizes.calendarBar)
                .fillMaxHeight()
                .clip(CircleShape)
                .background(if (past) barColor.copy(alpha = PAST_BAR_ALPHA) else barColor),
        )
        Spacer(Modifier.width(spacing.s3))
        Column(Modifier.weight(1f).padding(vertical = spacing.s2)) {
            Text(
                text = eventTitle(event, state.names),
                style = FloveTheme.type.heading,
                color = titleColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = rowCaption(event, state, time.takeIf { showDate }),
                style = FloveTheme.type.small,
                color = detailColor,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (event.kind == EventKind.Birthday) {
            Icon(imageVector = FloveIcons.Cake, contentDescription = null, tint = colors.amber)
        } else {
            AttendeeAvatars(attendance, state)
        }
    }
}

/**
 * The line under a title (mockup `15-calendar.html`): "Date night · Reminder: 2 hours before", "Added automatically ·
 * Every year" for a birthday or the anniversary, "Added by Deniz" for the partner's event; [time] leads it in "Coming
 * up", where the column shows the date.
 */
@Composable
private fun rowCaption(
    event: CalendarEvent,
    state: CalendarUiState,
    time: String?,
): String {
    val parts = mutableListOf<String>()
    time?.let { parts += it }
    when {
        event.auto -> {
            parts += stringResource(R.string.calendar_row_automatic)
            parts += stringResource(R.string.calendar_row_every_year)
        }

        event.createdBy != null && event.createdBy != state.myId -> {
            parts += stringResource(R.string.calendar_row_added_by, state.partnerName)
        }

        else -> {
            parts += kindLabel(event.kind)
            event.reminders.minOrNull()?.let {
                parts += stringResource(R.string.calendar_row_reminder, reminderLabel(it))
            }
        }
    }
    return parts.joinToString(" · ")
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

/** Review M19 L1: the drawn cloud, one line and one action, as on the other pages. */
@Composable
private fun LoadFailed(onRetry: () -> Unit) {
    EmptyState(
        title = stringResource(R.string.calendar_load_failed),
        body = stringResource(DesignR.string.error_generic),
        image = { SceneArt(Scene.Cloud, size = FloveTheme.sizes.sceneEmpty) },
        action = { FloveButton(text = stringResource(R.string.calendar_retry), onClick = onRetry) },
    )
}
