package com.hypergrapher.flove.feature.calendar

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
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
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.hypergrapher.flove.core.common.FloveError
import com.hypergrapher.flove.core.designsystem.EmptyState
import com.hypergrapher.flove.core.designsystem.FloveBottomSheet
import com.hypergrapher.flove.core.designsystem.FloveButton
import com.hypergrapher.flove.core.designsystem.FloveButtonVariant
import com.hypergrapher.flove.core.designsystem.FloveChip
import com.hypergrapher.flove.core.designsystem.FloveDatePickerDialog
import com.hypergrapher.flove.core.designsystem.FloveSwitch
import com.hypergrapher.flove.core.designsystem.FloveTextArea
import com.hypergrapher.flove.core.designsystem.FloveTextField
import com.hypergrapher.flove.core.designsystem.FloveTheme
import com.hypergrapher.flove.core.designsystem.FloveTimeSheet
import com.hypergrapher.flove.core.designsystem.FloveTopBar
import com.hypergrapher.flove.core.designsystem.ListGroup
import com.hypergrapher.flove.core.designsystem.ListRow
import com.hypergrapher.flove.core.designsystem.OptionRow
import com.hypergrapher.flove.core.designsystem.Scene
import com.hypergrapher.flove.core.designsystem.SceneArt
import com.hypergrapher.flove.core.designsystem.SectionHeader
import com.hypergrapher.flove.core.model.calendar.Attendees
import com.hypergrapher.flove.core.model.calendar.DraftProblem
import com.hypergrapher.flove.core.model.calendar.EVENT_NOTES_MAX
import com.hypergrapher.flove.core.model.calendar.EVENT_REMINDERS_MAX
import com.hypergrapher.flove.core.model.calendar.EVENT_TITLE_MAX
import com.hypergrapher.flove.core.model.calendar.EventKind
import com.hypergrapher.flove.core.model.calendar.PICKABLE_EVENT_KINDS
import com.hypergrapher.flove.core.model.calendar.Recurrence
import com.hypergrapher.flove.core.model.calendar.reminderOffsets
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import com.hypergrapher.flove.core.designsystem.R as DesignR

/** What the editor does. Each change goes to the view model at once; [onSave] checks and saves. */
data class EditorActions(
    val onBack: () -> Unit,
    val onTitle: (String) -> Unit,
    val onNotes: (String) -> Unit,
    val onAllDay: (Boolean) -> Unit,
    val onDay: (LocalDate) -> Unit,
    val onStartMinutes: (Int) -> Unit,
    val onEndEnabled: (Boolean) -> Unit,
    val onEndDay: (LocalDate) -> Unit,
    val onEndMinutes: (Int) -> Unit,
    val onKind: (EventKind) -> Unit,
    val onTogether: (Boolean) -> Unit,
    val onWho: (Attendees) -> Unit,
    val onRecurrence: (Recurrence) -> Unit,
    val onReminder: (Int) -> Unit,
    val onSave: () -> Unit,
    val onKeepEditing: () -> Unit = {},
    val onDiscard: () -> Unit = {},
)

/** Which picker is open. */
private enum class Picker { None, Day, Start, EndDay, End }

/**
 * The event editor (docs/design/04-screens.md): title and notes, all day or a start and an optional end, the kind,
 * "We'll be together", who is in it, the repeat and the reminders (several). Times are shown in the couple's time zone,
 * with the phone's 24 h setting.
 */
@Composable
fun EventEditorRoute(
    eventId: String?,
    presetKind: String?,
    presetTogether: Boolean,
    presetNotes: String?,
    presetTitle: String?,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: EventEditorViewModel =
        hiltViewModel<EventEditorViewModel, EventEditorViewModel.Factory>(
            key = "editor-$eventId-$presetKind-$presetTogether",
        ) { factory ->
            factory.create(eventId, presetKind, presetTogether, presetNotes, presetTitle)
        },
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val back = { viewModel.onBack(leave = onBack) }
    // Back with changes asks before it throws them away (M4); while saving it waits.
    BackHandler(enabled = state.dirty || state.saving, onBack = back)
    EventEditorContent(
        state = state,
        clock = rememberClockStyle(),
        actions =
            EditorActions(
                onBack = back,
                onTitle = viewModel::setTitle,
                onNotes = viewModel::setNotes,
                onAllDay = viewModel::setAllDay,
                onDay = viewModel::setDay,
                onStartMinutes = viewModel::setStartMinutes,
                onEndEnabled = viewModel::setEndEnabled,
                onEndDay = viewModel::setEndDay,
                onEndMinutes = viewModel::setEndMinutes,
                onKind = viewModel::setKind,
                onTogether = viewModel::setTogether,
                onWho = viewModel::setWho,
                onRecurrence = viewModel::setRecurrence,
                onReminder = viewModel::toggleReminder,
                onSave = { viewModel.save(onDone = onBack) },
                onKeepEditing = viewModel::keepEditing,
                onDiscard = onBack,
            ),
        modifier = modifier,
    )
}

/** The editor without its view model. */
@Composable
fun EventEditorContent(
    state: EventEditorUiState,
    clock: ClockStyle,
    actions: EditorActions,
    modifier: Modifier = Modifier,
) {
    val spacing = FloveTheme.spacing
    val colors = FloveTheme.colors
    var picker by rememberSaveable { mutableStateOf(Picker.None) }
    Column(modifier.fillMaxSize().background(colors.bg).imePadding()) {
        FloveTopBar(
            title = stringResource(if (state.editing) R.string.calendar_editor_edit else R.string.calendar_editor_new),
            onBack = actions.onBack,
        )
        val form = state.form
        when {
            state.notFound -> {
                EmptyState(
                    title = stringResource(R.string.calendar_not_found),
                    body = "",
                    image = { SceneArt(Scene.Calendar, size = FloveTheme.sizes.sceneEmpty) },
                    modifier = Modifier.fillMaxSize().padding(spacing.screen),
                )
            }

            form == null -> {
                Unit
            }

            else -> {
                val problems = form.toDraft().problems()
                Column(
                    Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = spacing.screen, vertical = spacing.s3),
                    verticalArrangement = Arrangement.spacedBy(spacing.s4),
                ) {
                    EditorFields(form, state, clock, actions, problems, onPick = { picker = it })
                    EditorChoices(form, state, actions, problems)
                }
                // Above the button, where the navigation bar and the keyboard do not cover it (M5, M9).
                state.saveFailed?.let { error ->
                    Text(
                        text = stringResource(errorMessage(error)),
                        style = FloveTheme.type.small,
                        color = colors.error,
                        modifier = Modifier.fillMaxWidth().padding(horizontal = spacing.screen),
                        textAlign = TextAlign.Center,
                    )
                }
                FloveButton(
                    text = stringResource(R.string.calendar_save),
                    onClick = actions.onSave,
                    enabled = !state.saving,
                    loading = state.saving,
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .navigationBarsPadding()
                            .padding(horizontal = spacing.screen, vertical = spacing.s3),
                )
                PickerDialogs(form.startsAt, form.endsAt, state, picker, actions, onClose = { picker = Picker.None })
            }
        }
    }
    if (state.askDiscard) {
        FloveBottomSheet(onDismiss = actions.onKeepEditing) { DiscardContent(actions) }
    }
}

/** Back with changes: throw the event away or keep editing (M4). */
@Composable
internal fun ColumnScope.DiscardContent(actions: EditorActions) {
    val spacing = FloveTheme.spacing
    Text(
        text = stringResource(R.string.calendar_discard_title),
        style = FloveTheme.type.heading,
        color = FloveTheme.colors.text,
    )
    FloveButton(
        text = stringResource(R.string.calendar_discard),
        onClick = actions.onDiscard,
        variant = FloveButtonVariant.Danger,
        modifier = Modifier.fillMaxWidth().padding(top = spacing.s5),
    )
    FloveButton(
        text = stringResource(R.string.calendar_keep_editing),
        onClick = actions.onKeepEditing,
        variant = FloveButtonVariant.Ghost,
        modifier = Modifier.fillMaxWidth().padding(top = spacing.s2),
    )
}

/** The fields of the editor in the mockup's order: title, notes, when, kind, together, who, repeat and reminders. */
@Composable
private fun EditorFields(
    form: EditorForm,
    state: EventEditorUiState,
    clock: ClockStyle,
    actions: EditorActions,
    problems: Set<DraftProblem>,
    onPick: (Picker) -> Unit,
) {
    val spacing = FloveTheme.spacing
    val colors = FloveTheme.colors
    FloveTextField(
        value = form.title,
        onValueChange = actions.onTitle,
        label = stringResource(R.string.calendar_field_title),
        placeholder = stringResource(R.string.calendar_field_title_hint),
        error = titleError(problems, state.showProblems),
    )
    FloveTextArea(
        value = form.notes,
        onValueChange = actions.onNotes,
        label = stringResource(R.string.calendar_field_notes),
        maxLength = EVENT_NOTES_MAX,
        error =
            if (DraftProblem.NotesTooLong in problems) {
                stringResource(R.string.calendar_error_notes_long, EVENT_NOTES_MAX)
            } else {
                null
            },
    )
    WhenSection(form, state, clock, actions, onPick = onPick)
    if (DraftProblem.EndNotAfterStart in problems) {
        Text(
            text = stringResource(R.string.calendar_error_end),
            style = FloveTheme.type.small,
            color = colors.error,
        )
    }
    Column(verticalArrangement = Arrangement.spacedBy(spacing.s2)) {
        SectionHeader(title = stringResource(R.string.calendar_section_kind))
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(spacing.s2),
        ) {
            PICKABLE_EVENT_KINDS.forEach { kind ->
                FloveChip(
                    text = kindLabel(kind),
                    selected = form.kind == kind,
                    onClick = { actions.onKind(kind) },
                )
            }
        }
    }
    ListGroup {
        ListRow(
            title = stringResource(R.string.calendar_together_label),
            subtitle = stringResource(R.string.calendar_together_hint),
            onClick = { actions.onTogether(!form.together) },
            trailing = { FloveSwitch(checked = form.together, onCheckedChange = actions.onTogether) },
            divider = false,
        )
    }
}

/** Who is in it, how often it repeats and when to remind. */
@Composable
private fun EditorChoices(
    form: EditorForm,
    state: EventEditorUiState,
    actions: EditorActions,
    problems: Set<DraftProblem>,
) {
    val spacing = FloveTheme.spacing
    val colors = FloveTheme.colors
    // Together is both of us, so there is nobody to choose.
    if (!form.together) {
        Column(verticalArrangement = Arrangement.spacedBy(spacing.s2)) {
            SectionHeader(title = stringResource(R.string.calendar_section_who))
            WhoOption(Attendees.Me, form.who, stringResource(R.string.calendar_who_me), actions.onWho)
            WhoOption(
                Attendees.Partner,
                form.who,
                stringResource(R.string.calendar_who_partner, state.partnerName),
                actions.onWho,
            )
        }
    }
    Column(verticalArrangement = Arrangement.spacedBy(spacing.s2)) {
        SectionHeader(title = stringResource(R.string.calendar_section_repeat))
        // Chips, not a segmented control: four equal segments cut the German words off on a small phone.
        Recurrence.entries.chunked(CHIP_COLUMNS).forEach { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(spacing.s2)) {
                row.forEach { recurrence ->
                    FloveChip(
                        text = recurrenceLabel(recurrence),
                        selected = recurrence == form.recurrence,
                        onClick = { actions.onRecurrence(recurrence) },
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }
    Column(verticalArrangement = Arrangement.spacedBy(spacing.s2)) {
        SectionHeader(title = stringResource(R.string.calendar_section_reminders))
        // The all-day choices are longer, so each takes a line.
        val columns = if (form.allDay) 1 else CHIP_COLUMNS
        reminderOffsets(form.allDay).chunked(columns).forEach { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(spacing.s2)) {
                row.forEach { minutes ->
                    FloveChip(
                        text = reminderLabel(minutes),
                        selected = minutes in form.reminders,
                        onClick = { actions.onReminder(minutes) },
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
        if (DraftProblem.Reminders in problems) {
            Text(
                text = stringResource(R.string.calendar_error_reminders, EVENT_REMINDERS_MAX),
                style = FloveTheme.type.small,
                color = colors.error,
            )
        }
    }
    Text(
        text = stringResource(R.string.calendar_timezone_note, state.zone.id),
        style = FloveTheme.type.caption,
        color = colors.text3,
        modifier = Modifier.fillMaxWidth(),
        textAlign = TextAlign.Center,
    )
}

/** The date, the start time and the end: the rows of the "When" group. */
@Composable
private fun WhenSection(
    form: EditorForm,
    state: EventEditorUiState,
    clock: ClockStyle,
    actions: EditorActions,
    onPick: (Picker) -> Unit,
) {
    val spacing = FloveTheme.spacing
    val zone = state.zone
    Column(verticalArrangement = Arrangement.spacedBy(spacing.s2)) {
        SectionHeader(title = stringResource(R.string.calendar_section_when))
        ListGroup {
            ListRow(
                title = stringResource(R.string.calendar_all_day),
                onClick = { actions.onAllDay(!form.allDay) },
                trailing = { FloveSwitch(checked = form.allDay, onCheckedChange = actions.onAllDay) },
            )
            ListRow(
                title = stringResource(R.string.calendar_date),
                onClick = { onPick(Picker.Day) },
                subtitle =
                    if (state.editing && form.recurrence != Recurrence.None) {
                        stringResource(R.string.calendar_date_repeats)
                    } else {
                        null
                    },
                trailing = {
                    Text(
                        text = shortDate(form.startsAt, zone, clock.locale),
                        style = FloveTheme.type.label,
                        color = FloveTheme.colors.text,
                    )
                },
            )
            if (!form.allDay) {
                ListRow(
                    title = stringResource(R.string.calendar_starts_at),
                    onClick = { onPick(Picker.Start) },
                    trailing = {
                        Text(
                            text = clockTime(form.startsAt, zone, clock),
                            style = FloveTheme.type.label,
                            color = FloveTheme.colors.text,
                        )
                    },
                )
                EndRows(form, state.zone, clock, actions, onPick)
            }
        }
    }
}

/** The rows of the end: "add an end", or its date, its time and the way to remove it. */
@Composable
private fun EndRows(
    form: EditorForm,
    zone: ZoneId,
    clock: ClockStyle,
    actions: EditorActions,
    onPick: (Picker) -> Unit,
) {
    val end = form.endsAt
    if (end == null) {
        ListRow(
            title = stringResource(R.string.calendar_end_add),
            onClick = { actions.onEndEnabled(true) },
            divider = false,
        )
    } else {
        ListRow(
            title = stringResource(R.string.calendar_ends_date),
            onClick = { onPick(Picker.EndDay) },
            trailing = {
                Text(
                    text = shortDate(end, zone, clock.locale),
                    style = FloveTheme.type.label,
                    color = FloveTheme.colors.text,
                )
            },
        )
        ListRow(
            title = stringResource(R.string.calendar_ends_time),
            onClick = { onPick(Picker.End) },
            trailing = {
                Text(
                    text = clockTime(end, zone, clock),
                    style = FloveTheme.type.label,
                    color = FloveTheme.colors.text,
                )
            },
        )
        ListRow(
            title = stringResource(R.string.calendar_end_remove),
            danger = true,
            onClick = { actions.onEndEnabled(false) },
            divider = false,
        )
    }
}

/** The pickers: the date dialog and the time sheet for the start, and for the end when it is set. */
@Composable
private fun PickerDialogs(
    startsAt: Instant,
    endsAt: Instant?,
    state: EventEditorUiState,
    picker: Picker,
    actions: EditorActions,
    onClose: () -> Unit,
) {
    val zone = state.zone
    when (picker) {
        Picker.None -> {
            Unit
        }

        Picker.Day -> {
            FloveDatePickerDialog(
                initial = startsAt.atZone(zone).toLocalDate(),
                onPicked = {
                    actions.onDay(it)
                    onClose()
                },
                onDismiss = onClose,
            )
        }

        Picker.EndDay -> {
            FloveDatePickerDialog(
                initial = (endsAt ?: startsAt).atZone(zone).toLocalDate(),
                onPicked = {
                    actions.onEndDay(it)
                    onClose()
                },
                onDismiss = onClose,
            )
        }

        Picker.Start -> {
            FloveTimeSheet(
                initialMinutes = minutesOfDay(startsAt, zone),
                confirmText = stringResource(R.string.calendar_set),
                onConfirm = {
                    actions.onStartMinutes(it)
                    onClose()
                },
                onDismiss = onClose,
            )
        }

        Picker.End -> {
            FloveTimeSheet(
                initialMinutes = minutesOfDay(endsAt ?: startsAt, zone),
                confirmText = stringResource(R.string.calendar_set),
                onConfirm = {
                    actions.onEndMinutes(it)
                    onClose()
                },
                onDismiss = onClose,
            )
        }
    }
}

@Composable
private fun WhoOption(
    value: Attendees,
    selected: Attendees,
    text: String,
    onSelect: (Attendees) -> Unit,
) {
    OptionRow(text = text, selected = value == selected, onClick = { onSelect(value) })
}

/** The title's problem, once the form has been saved once for a missing title (too long shows at once). */
@Composable
private fun titleError(
    problems: Set<DraftProblem>,
    showProblems: Boolean,
): String? =
    when {
        DraftProblem.TitleTooLong in problems -> stringResource(R.string.calendar_error_title_long, EVENT_TITLE_MAX)
        DraftProblem.TitleMissing in problems && showProblems -> stringResource(R.string.calendar_error_title_missing)
        else -> null
    }

private fun errorMessage(error: FloveError): Int =
    when (error) {
        FloveError.Network -> DesignR.string.error_network
        else -> DesignR.string.error_generic
    }

private const val CHIP_COLUMNS = 2
