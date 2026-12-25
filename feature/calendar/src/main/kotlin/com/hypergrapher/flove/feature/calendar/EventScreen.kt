package com.hypergrapher.flove.feature.calendar

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.hypergrapher.flove.core.common.FloveError
import com.hypergrapher.flove.core.designsystem.Avatar
import com.hypergrapher.flove.core.designsystem.AvatarSize
import com.hypergrapher.flove.core.designsystem.AvatarTone
import com.hypergrapher.flove.core.designsystem.EmptyState
import com.hypergrapher.flove.core.designsystem.FloveBottomSheet
import com.hypergrapher.flove.core.designsystem.FloveButton
import com.hypergrapher.flove.core.designsystem.FloveButtonSize
import com.hypergrapher.flove.core.designsystem.FloveButtonVariant
import com.hypergrapher.flove.core.designsystem.FloveCard
import com.hypergrapher.flove.core.designsystem.FloveChip
import com.hypergrapher.flove.core.designsystem.FloveIconButton
import com.hypergrapher.flove.core.designsystem.FloveIcons
import com.hypergrapher.flove.core.designsystem.FlovePill
import com.hypergrapher.flove.core.designsystem.FlovePillTone
import com.hypergrapher.flove.core.designsystem.FloveTheme
import com.hypergrapher.flove.core.designsystem.FloveTopBar
import com.hypergrapher.flove.core.designsystem.IconTile
import com.hypergrapher.flove.core.designsystem.ListGroup
import com.hypergrapher.flove.core.designsystem.ListRow
import com.hypergrapher.flove.core.designsystem.Scene
import com.hypergrapher.flove.core.designsystem.SceneArt
import com.hypergrapher.flove.core.designsystem.SectionHeader
import com.hypergrapher.flove.core.designsystem.color
import com.hypergrapher.flove.core.model.ActivityType
import com.hypergrapher.flove.core.model.calendar.Attendance
import com.hypergrapher.flove.core.model.calendar.CalendarEvent
import com.hypergrapher.flove.core.model.calendar.EventAnswer
import com.hypergrapher.flove.core.model.calendar.EventKind
import com.hypergrapher.flove.core.model.calendar.EventSnapshot
import com.hypergrapher.flove.core.model.calendar.OccurrenceTimes
import com.hypergrapher.flove.core.model.calendar.Recurrence
import com.hypergrapher.flove.core.model.calendar.attendanceFor
import com.hypergrapher.flove.core.ui.songs.LocalSongBook
import com.hypergrapher.flove.core.ui.songs.MomentSongRow
import com.hypergrapher.flove.core.designsystem.R as DesignR
import com.hypergrapher.flove.core.ui.R as UiR

/** What the detail screen does. */
data class EventActions(
    val onBack: () -> Unit,
    val onEdit: () -> Unit,
    val onRespond: (EventAnswer) -> Unit,
    val onDelete: () -> Unit,
    val onHide: () -> Unit,
    val onRetry: () -> Unit,
)

/**
 * One event (docs/design/04-screens.md): its facts, the Yes / Maybe / No answers of the people in it, and for the
 * creator the edit and delete actions. An automatic event (a birthday, the anniversary) is only hidden.
 */
@Composable
fun EventRoute(
    eventId: String,
    occurrence: String?,
    onBack: () -> Unit,
    onEdit: (String) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: EventViewModel =
        hiltViewModel<EventViewModel, EventViewModel.Factory>(key = "$eventId/$occurrence") { factory ->
            factory.create(eventId, occurrence)
        },
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    var confirmingDelete by rememberSaveable { mutableStateOf(false) }
    var confirmingHide by rememberSaveable { mutableStateOf(false) }
    EventContent(
        state = state,
        clock = rememberClockStyle(),
        actions =
            EventActions(
                onBack = onBack,
                onEdit = { onEdit(eventId) },
                onRespond = viewModel::respond,
                onDelete = { confirmingDelete = true },
                onHide = { confirmingHide = true },
                onRetry = viewModel::retry,
            ),
        modifier = modifier,
    )
    if (confirmingDelete) {
        FloveBottomSheet(onDismiss = { confirmingDelete = false }) {
            ConfirmSheet(
                body = stringResource(R.string.calendar_event_delete_body),
                confirm = stringResource(R.string.calendar_event_delete_confirm),
                danger = true,
                onConfirm = {
                    confirmingDelete = false
                    viewModel.delete(onDone = onBack)
                },
                onKeep = { confirmingDelete = false },
            )
        }
    }
    if (confirmingHide) {
        FloveBottomSheet(onDismiss = { confirmingHide = false }) {
            ConfirmSheet(
                body = stringResource(R.string.calendar_event_hide_body),
                confirm = stringResource(R.string.calendar_event_hide),
                danger = false,
                onConfirm = {
                    confirmingHide = false
                    viewModel.hide(onDone = onBack)
                },
                onKeep = { confirmingHide = false },
            )
        }
    }
}

/** The event detail without its view model. */
@Composable
fun EventContent(
    state: EventUiState,
    clock: ClockStyle,
    actions: EventActions,
    modifier: Modifier = Modifier,
) {
    val spacing = FloveTheme.spacing
    val colors = FloveTheme.colors
    val event = state.event
    val canEdit =
        event != null && event.event.createdBy != null && event.event.createdBy == state.myId && !event.event.auto
    Column(modifier.fillMaxSize().background(colors.bg)) {
        FloveTopBar(
            title = event?.let { eventTitle(it.event, state.names) } ?: stringResource(R.string.calendar_event_title),
            onBack = actions.onBack,
        ) {
            if (canEdit) {
                FloveIconButton(
                    icon = FloveIcons.PenLine,
                    contentDescription = stringResource(R.string.calendar_event_edit),
                    onClick = actions.onEdit,
                )
            }
        }
        when {
            state.notFound -> {
                EmptyState(
                    title = stringResource(R.string.calendar_not_found),
                    body = "",
                    image = { SceneArt(Scene.Calendar, size = FloveTheme.sizes.sceneEmpty) },
                    modifier = Modifier.fillMaxSize().padding(spacing.screen),
                )
            }

            // review M19 L1
            state.failed && event == null -> {
                EmptyState(
                    title = stringResource(R.string.calendar_load_failed),
                    body = stringResource(DesignR.string.error_generic),
                    image = { SceneArt(Scene.Cloud, size = FloveTheme.sizes.sceneEmpty) },
                    modifier = Modifier.verticalScroll(rememberScrollState()).padding(spacing.screen),
                    action = { FloveButton(stringResource(R.string.calendar_retry), onClick = actions.onRetry) },
                )
            }

            event == null -> {
                Unit
            }

            else -> {
                DetailList(
                    event = event,
                    state = state,
                    clock = clock,
                    actions = actions,
                    canEdit = canEdit,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

/** The scrolling parts of the detail: the hero, the facts, the notes, the answers and the actions. */
@Composable
private fun DetailList(
    event: EventSnapshot,
    state: EventUiState,
    clock: ClockStyle,
    actions: EventActions,
    canEdit: Boolean,
    modifier: Modifier,
) {
    val spacing = FloveTheme.spacing
    val colors = FloveTheme.colors
    val ourSong = LocalSongBook.current.ourSong
    LazyColumn(
        modifier = modifier,
        contentPadding =
            androidx.compose.foundation.layout.PaddingValues(
                horizontal = spacing.screen,
                vertical = spacing.s3,
            ),
        verticalArrangement = Arrangement.spacedBy(spacing.s4),
    ) {
        item(key = "hero") { Hero(event, state, clock) }
        item(key = "facts") { Facts(event, state) }
        if (event.event.kind == EventKind.Anniversary && ourSong != null) {
            item(key = "song") {
                FloveCard(Modifier.fillMaxWidth(), accent = ActivityType.Music.color) {
                    MomentSongRow(ourSong, stringResource(UiR.string.song_ours))
                }
            }
        }
        val notes = event.event.notes
        if (!notes.isNullOrBlank()) {
            item(key = "notes") {
                Column(verticalArrangement = Arrangement.spacedBy(spacing.s2)) {
                    SectionHeader(title = stringResource(R.string.calendar_event_notes))
                    FloveCard(modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = notes,
                            style = FloveTheme.type.reading,
                            color = colors.text,
                            modifier = Modifier.padding(spacing.s4),
                        )
                    }
                }
            }
        }
        item(key = "answers") { Answers(event.event, state, actions) }
        state.actionFailed?.let { error ->
            item(key = "failed") {
                Text(
                    text = stringResource(errorMessage(error)),
                    style = FloveTheme.type.small,
                    color = colors.error,
                    modifier = Modifier.fillMaxWidth(),
                    textAlign = TextAlign.Center,
                )
            }
        }
        if (event.event.auto) {
            item(key = "hide") { HideAction(event.event, actions) }
        } else if (canEdit) {
            item(key = "delete") {
                ListGroup {
                    ListRow(
                        title = stringResource(R.string.calendar_event_delete),
                        icon = FloveIcons.Trash2,
                        danger = true,
                        divider = false,
                        onClick = actions.onDelete,
                    )
                }
            }
        }
    }
}

/** The kind, the title, when it is, and the pills for the kind and "We'll be together". */
@Composable
private fun Hero(
    snapshot: EventSnapshot,
    state: EventUiState,
    clock: ClockStyle,
) {
    val spacing = FloveTheme.spacing
    val colors = FloveTheme.colors
    val event = snapshot.event
    Column(verticalArrangement = Arrangement.spacedBy(spacing.s3)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(spacing.s3)) {
            IconTile(icon = kindIcon(event.kind), tint = kindColor(event.kind), large = true)
            Column(Modifier.weight(1f)) {
                Text(
                    text = eventTitle(event, state.names),
                    style = FloveTheme.type.title,
                    color = colors.text,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = whenLine(snapshot, state, clock),
                    style = FloveTheme.type.small,
                    color = colors.text2,
                )
                repeatLine(snapshot, state, clock)?.let {
                    Text(text = it, style = FloveTheme.type.small, color = colors.text2)
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(spacing.s2)) {
            FlovePill(text = kindLabel(event.kind), tone = FlovePillTone.Neutral)
            if (event.together) {
                FlovePill(
                    text = stringResource(R.string.calendar_together_label),
                    tone = FlovePillTone.Rose,
                    icon = FloveIcons.Heart,
                )
            }
        }
    }
}

/** "Every week · since 3 Oct" for a repeating event, so the first date stays visible (H1). */
@Composable
private fun repeatLine(
    snapshot: EventSnapshot,
    state: EventUiState,
    clock: ClockStyle,
): String? {
    val recurrence = snapshot.event.recurrence
    val text =
        when (recurrence) {
            Recurrence.None -> return null
            Recurrence.Weekly -> R.string.calendar_since_weekly
            Recurrence.Monthly -> R.string.calendar_since_monthly
            Recurrence.Yearly -> R.string.calendar_since_yearly
        }
    val since = snapshot.startsAt.atZone(state.zone).toLocalDate()
    return stringResource(text, sinceDate(since, recurrence == Recurrence.Yearly, clock.locale))
}

/** When the occurrence shown is: the date, the start and the end (or "All day"), in the couple's time zone. */
@Composable
private fun whenLine(
    snapshot: EventSnapshot,
    state: EventUiState,
    clock: ClockStyle,
): String {
    val times = state.times ?: OccurrenceTimes(snapshot.startsAt, snapshot.endsAt)
    val date = shortDate(times.startsAt, state.zone, clock.locale)
    val end = times.endsAt
    val time =
        when {
            snapshot.event.allDay -> stringResource(R.string.calendar_all_day)
            end != null -> "${clockTime(times.startsAt, state.zone, clock)} – ${clockTime(end, state.zone, clock)}"
            else -> clockTime(times.startsAt, state.zone, clock)
        }
    return "$date · $time"
}

/** Repeats, reminders and who is in it. */
@Composable
private fun Facts(
    snapshot: EventSnapshot,
    state: EventUiState,
) {
    val event = snapshot.event
    val attendance: Attendance? = state.myId?.let { event.attendanceFor(it) }
    ListGroup {
        ListRow(
            title = recurrenceLabel(event.recurrence),
            subtitle = stringResource(R.string.calendar_event_repeats),
            icon = FloveIcons.Calendar,
        )
        if (event.reminders.isNotEmpty()) {
            ListRow(
                title = event.reminders.map { reminderLabel(it) }.joinToString(", "),
                subtitle = stringResource(R.string.calendar_event_reminders),
                icon = FloveIcons.BellRing,
            )
        }
        if (attendance != null) {
            ListRow(
                title = attendanceLabel(attendance, event.together, state.partnerName),
                subtitle = stringResource(R.string.calendar_event_who),
                icon = FloveIcons.Heart,
                divider = false,
            )
        }
    }
}

/**
 * The answers: the partner's answer for the creator, and my own Yes / Maybe / No for the one who is asked. Waiting
 * is shown as "Waiting" until the answer comes.
 */
@Composable
private fun Answers(
    event: CalendarEvent,
    state: EventUiState,
    actions: EventActions,
) {
    val me = state.myId ?: return
    val createdByMe = event.createdBy == me
    val partnerAttends = event.attendanceFor(me).partner
    val askedMe = event.asksMeToAnswer(me)
    val shown = askedMe || (createdByMe && partnerAttends)
    if (event.auto || !shown) return
    val spacing = FloveTheme.spacing
    val colors = FloveTheme.colors
    Column(verticalArrangement = Arrangement.spacedBy(spacing.s2)) {
        SectionHeader(title = stringResource(R.string.calendar_answers))
        FloveCard(modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(spacing.s4), verticalArrangement = Arrangement.spacedBy(spacing.s3)) {
                if (createdByMe && partnerAttends) {
                    AnswerLine(
                        name = state.partnerName,
                        initial = state.partnerInitial,
                        tone = AvatarTone.Partner,
                        answer = event.partnerResponse,
                    )
                }
                if (askedMe) {
                    AnswerLine(
                        name = stringResource(R.string.calendar_answer_you),
                        initial = state.myInitial,
                        tone = AvatarTone.Me,
                        answer = event.myResponse,
                    )
                    Text(
                        text = stringResource(R.string.calendar_answer_question),
                        style = FloveTheme.type.small,
                        color = colors.text2,
                    )
                    Row(
                        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(spacing.s2),
                    ) {
                        for (answer in EventAnswer.entries) {
                            FloveChip(
                                text = answerLabel(answer),
                                selected = event.myResponse == answer,
                                onClick = { actions.onRespond(answer) },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AnswerLine(
    name: String,
    initial: String,
    tone: AvatarTone,
    answer: EventAnswer?,
) {
    val spacing = FloveTheme.spacing
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(spacing.s3)) {
        Avatar(initial = initial, size = AvatarSize.Sm, tone = tone)
        Text(text = name, style = FloveTheme.type.body, color = FloveTheme.colors.text, modifier = Modifier.weight(1f))
        Text(
            text = answer?.let { answerLabel(it) } ?: stringResource(R.string.calendar_answer_waiting),
            style = FloveTheme.type.label,
            color = if (answer == null) FloveTheme.colors.text3 else FloveTheme.colors.text,
        )
    }
}

@Composable
private fun HideAction(
    event: CalendarEvent,
    actions: EventActions,
) {
    if (event.hidden) {
        Text(
            text = stringResource(R.string.calendar_event_hidden),
            style = FloveTheme.type.small,
            color = FloveTheme.colors.text3,
            modifier = Modifier.fillMaxWidth(),
            textAlign = TextAlign.Center,
        )
    } else {
        ListGroup {
            ListRow(
                title = stringResource(R.string.calendar_event_hide),
                icon = FloveIcons.EyeOff,
                divider = false,
                onClick = actions.onHide,
            )
        }
    }
}

@Composable
private fun ConfirmSheet(
    body: String,
    confirm: String,
    danger: Boolean,
    onConfirm: () -> Unit,
    onKeep: () -> Unit,
) {
    val spacing = FloveTheme.spacing
    Column(
        Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = spacing.screen, vertical = spacing.s4),
        verticalArrangement = Arrangement.spacedBy(spacing.s3),
    ) {
        Text(text = body, style = FloveTheme.type.body, color = FloveTheme.colors.text2)
        FloveButton(
            text = confirm,
            onClick = onConfirm,
            variant = if (danger) FloveButtonVariant.Danger else FloveButtonVariant.Primary,
            size = FloveButtonSize.Large,
            modifier = Modifier.fillMaxWidth(),
        )
        FloveButton(
            text = stringResource(R.string.calendar_event_keep),
            onClick = onKeep,
            variant = FloveButtonVariant.Ghost,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

private fun errorMessage(error: FloveError): Int =
    when (error) {
        FloveError.Network -> DesignR.string.error_network
        else -> DesignR.string.error_generic
    }

fun kindIcon(kind: EventKind): ImageVector =
    when (kind) {
        EventKind.Birthday -> FloveIcons.Cake
        EventKind.Anniversary -> FloveIcons.Heart
        EventKind.Trip -> FloveIcons.MapPin
        EventKind.Plan -> FloveIcons.CalendarHeart
        EventKind.Date -> FloveIcons.Sparkles
        EventKind.Other -> FloveIcons.Calendar
    }

@Composable
fun answerLabel(answer: EventAnswer): String =
    stringResource(
        when (answer) {
            EventAnswer.Yes -> R.string.calendar_answer_yes
            EventAnswer.Maybe -> R.string.calendar_answer_maybe
            EventAnswer.No -> R.string.calendar_answer_no
        },
    )
