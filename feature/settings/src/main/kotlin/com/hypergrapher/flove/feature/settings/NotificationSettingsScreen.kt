package com.hypergrapher.flove.feature.settings

import android.content.Context
import android.text.format.DateFormat
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.hypergrapher.flove.core.designsystem.FloveButton
import com.hypergrapher.flove.core.designsystem.FloveButtonVariant
import com.hypergrapher.flove.core.designsystem.FloveCard
import com.hypergrapher.flove.core.designsystem.FloveIcons
import com.hypergrapher.flove.core.designsystem.FloveSwitch
import com.hypergrapher.flove.core.designsystem.FloveTheme
import com.hypergrapher.flove.core.designsystem.FloveTimeSheet
import com.hypergrapher.flove.core.designsystem.FloveTopBar
import com.hypergrapher.flove.core.designsystem.ListGroup
import com.hypergrapher.flove.core.designsystem.ListRow
import com.hypergrapher.flove.core.designsystem.Scene
import com.hypergrapher.flove.core.designsystem.SceneArt
import com.hypergrapher.flove.core.designsystem.SectionHeader
import com.hypergrapher.flove.core.model.NotificationPrefs
import com.hypergrapher.flove.core.model.PushTypes
import com.hypergrapher.flove.core.model.rituals.RitualLimits
import com.hypergrapher.flove.core.notifications.NotificationPermissions
import java.util.Date
import java.util.TimeZone

private const val MINUTES_PER_HOUR = 60
private const val MILLIS_PER_MINUTE = 60_000L
private const val DEFAULT_QUIET_START = 22 * MINUTES_PER_HOUR
private const val DEFAULT_QUIET_END = 7 * MINUTES_PER_HOUR

/** What may ring, and when. */
@Composable
fun NotificationSettingsScreen(
    onBack: () -> Unit,
    viewModel: NotificationSettingsViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var allowed by remember { mutableStateOf(NotificationPermissions.allowed(context)) }
    // Coming back from the system settings page, the banner goes away once the user turned notifications on.
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { allowed = NotificationPermissions.allowed(context) }
    NotificationSettingsContent(
        state = state,
        allowed = allowed,
        onBack = onBack,
        onSetType = viewModel::setType,
        onSetQuietHours = viewModel::setQuietHours,
        onSetRitualReminder = viewModel::setRitualReminder,
    )
}

/** The settings page without its view model, so screenshot tests can show every state. */
@Composable
fun NotificationSettingsContent(
    state: NotificationSettingsUi,
    allowed: Boolean,
    onBack: () -> Unit,
    onSetType: (String, Boolean) -> Unit,
    onSetQuietHours: (Int?, Int?) -> Unit,
    onSetRitualReminder: (Int?) -> Unit,
) {
    val context = LocalContext.current
    var editingQuiet by remember { mutableStateOf<QuietEdit?>(null) }
    var editingRitual by remember { mutableStateOf(false) }

    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        FloveTopBar(title = stringResource(R.string.notif_settings_title), onBack = onBack)
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = FloveTheme.spacing.screen)
                .navigationBarsPadding()
                .padding(bottom = FloveTheme.spacing.s8),
            verticalArrangement = Arrangement.spacedBy(FloveTheme.spacing.s3),
        ) {
            if (!allowed) DeniedBanner(context)
            if (state.error) {
                Text(
                    stringResource(R.string.notif_settings_error),
                    style = FloveTheme.type.small,
                    color = FloveTheme.colors.error,
                )
            }
            TypeSwitches(state.prefs, state.loaded, onSetType)
            SectionHeader(stringResource(R.string.notif_settings_group_times))
            QuietHoursGroup(state.prefs, state.loaded, onSetQuietHours) { editingQuiet = it }
            RitualReminderGroup(
                minute = state.prefs.ritualReminder,
                loaded = state.loaded,
                onChange = onSetRitualReminder,
                onEdit = { editingRitual = true },
            )
        }
    }

    if (editingRitual) {
        TimeSheet(
            initialMinutes = state.prefs.ritualReminder ?: RitualLimits.DEFAULT_REMINDER_MINUTE,
            onConfirm = { chosen ->
                onSetRitualReminder(chosen)
                editingRitual = false
            },
            onDismiss = { editingRitual = false },
        )
    }

    editingQuiet?.let { edit ->
        val prefs = state.prefs
        val start = prefs.quietStart ?: DEFAULT_QUIET_START
        val end = prefs.quietEnd ?: DEFAULT_QUIET_END
        TimeSheet(
            initialMinutes = if (edit == QuietEdit.Start) start else end,
            onConfirm = { chosen ->
                onSetQuietHours(
                    if (edit == QuietEdit.Start) chosen else start,
                    if (edit == QuietEdit.End) chosen else end,
                )
                editingQuiet = null
            },
            onDismiss = { editingQuiet = null },
        )
    }
}

private enum class QuietEdit { Start, End }

@Composable
private fun TypeSwitches(
    prefs: NotificationPrefs,
    loaded: Boolean,
    onChange: (String, Boolean) -> Unit,
) {
    PushGroup.entries.forEach { group ->
        SectionHeader(stringResource(group.title))
        ListGroup {
            group.types.forEachIndexed { index, type ->
                ListRow(
                    title = stringResource(typeLabel(type)),
                    icon = typeLook(type).icon,
                    tint = typeLook(type).color,
                    divider = index < group.types.lastIndex,
                    trailing = {
                        FloveSwitch(
                            checked = prefs.isOn(type),
                            onCheckedChange = { onChange(type, it) },
                            enabled = loaded,
                        )
                    },
                )
            }
        }
    }
}

@Composable
private fun QuietHoursGroup(
    prefs: NotificationPrefs,
    loaded: Boolean,
    onChange: (Int?, Int?) -> Unit,
    onEdit: (QuietEdit) -> Unit,
) {
    ListGroup {
        ListRow(
            title = stringResource(R.string.notif_settings_quiet_title),
            icon = FloveIcons.Moon,
            tint = FloveTheme.colors.indigo,
            subtitle = stringResource(R.string.notif_settings_quiet_hint),
            divider = prefs.quietHoursOn,
            trailing = {
                FloveSwitch(
                    checked = prefs.quietHoursOn,
                    onCheckedChange = { on ->
                        if (on) onChange(DEFAULT_QUIET_START, DEFAULT_QUIET_END) else onChange(null, null)
                    },
                    enabled = loaded,
                )
            },
        )
        if (prefs.quietHoursOn) {
            ListRow(
                title = stringResource(R.string.notif_settings_quiet_from),
                subtitle = formatMinutes(prefs.quietStart ?: DEFAULT_QUIET_START),
                divider = true,
                onClick = { onEdit(QuietEdit.Start) },
            )
            ListRow(
                title = stringResource(R.string.notif_settings_quiet_until),
                subtitle = formatMinutes(prefs.quietEnd ?: DEFAULT_QUIET_END),
                divider = false,
                onClick = { onEdit(QuietEdit.End) },
            )
        }
    }
}

/** The ritual reminder: a switch, and a time once it is on (default 21:00, design 09-notifications §6). */
@Composable
private fun RitualReminderGroup(
    minute: Int?,
    loaded: Boolean,
    onChange: (Int?) -> Unit,
    onEdit: () -> Unit,
) {
    ListGroup {
        ListRow(
            title = stringResource(R.string.notif_settings_ritual),
            icon = FloveIcons.Bell,
            tint = FloveTheme.colors.amber,
            subtitle = stringResource(R.string.notif_settings_ritual_hint),
            divider = minute != null,
            trailing = {
                FloveSwitch(
                    checked = minute != null,
                    onCheckedChange = { on -> onChange(if (on) RitualLimits.DEFAULT_REMINDER_MINUTE else null) },
                    enabled = loaded,
                )
            },
        )
        if (minute != null) {
            ListRow(
                title = stringResource(R.string.notif_settings_ritual_time),
                subtitle = formatMinutes(minute),
                divider = false,
                onClick = onEdit,
            )
        }
    }
}

@Composable
private fun DeniedBanner(context: Context) {
    FloveCard(Modifier.fillMaxWidth(), accent = FloveTheme.colors.amber) {
        Column(verticalArrangement = Arrangement.spacedBy(FloveTheme.spacing.s4)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(FloveTheme.spacing.s3),
            ) {
                SceneArt(Scene.Bell, size = FloveTheme.sizes.sceneSmall, animate = false)
                Text(
                    stringResource(R.string.notif_settings_denied),
                    Modifier.weight(1f),
                    style = FloveTheme.type.small,
                    color = FloveTheme.colors.text,
                )
            }
            FloveButton(
                text = stringResource(R.string.notif_settings_open),
                onClick = { context.startActivity(NotificationPermissions.settingsIntent(context)) },
                modifier = Modifier.fillMaxWidth(),
                variant = FloveButtonVariant.Tonal,
            )
        }
    }
}

@Composable
private fun TimeSheet(
    initialMinutes: Int,
    onConfirm: (Int) -> Unit,
    onDismiss: () -> Unit,
) = FloveTimeSheet(
    initialMinutes = initialMinutes,
    confirmText = stringResource(R.string.notif_settings_done),
    onConfirm = onConfirm,
    onDismiss = onDismiss,
)

@Suppress("CyclomaticComplexMethod") // a table: one line per type
private fun typeLabel(type: String): Int =
    when (type) {
        PushTypes.QUESTION_ANSWERED -> R.string.notif_settings_type_question_answered
        PushTypes.QUESTIONS_COMPLETED -> R.string.notif_settings_type_questions_completed
        PushTypes.THREAD_MESSAGE -> R.string.notif_settings_type_thread_message
        PushTypes.NEW_DAY -> R.string.notif_settings_type_new_day
        PushTypes.PAIRED -> R.string.notif_settings_type_paired
        PushTypes.MOOD_SET -> R.string.notif_settings_type_mood_set
        PushTypes.DAY_RATED -> R.string.notif_settings_type_day_rated
        PushTypes.APPRECIATION_SENT -> R.string.notif_settings_type_appreciation_sent
        PushTypes.NUDGE_SENT -> R.string.notif_settings_type_nudge_sent
        PushTypes.FEELING_ASKED -> R.string.notif_settings_type_feeling_asked
        PushTypes.STREAK_MILESTONE -> R.string.notif_settings_type_streak_milestone
        PushTypes.MEMORY_CREATED -> R.string.notif_settings_type_memory_created
        PushTypes.MEMORY_SIDE_ADDED -> R.string.notif_settings_type_memory_side_added
        PushTypes.MEMORY_SIDE_ASKED -> R.string.notif_settings_type_memory_side_asked
        PushTypes.LETTER_SEALED -> R.string.notif_settings_type_letter_sealed
        PushTypes.LETTER_DELIVERED -> R.string.notif_settings_type_letter_delivered
        PushTypes.SONG_SHARED -> R.string.notif_settings_type_song_shared
        PushTypes.OUR_SONG_SET -> R.string.notif_settings_type_our_song_set
        PushTypes.GAME_TURN -> R.string.notif_settings_type_game_turn
        PushTypes.GAME_FINISHED -> R.string.notif_settings_type_game_finished
        PushTypes.GAME_NUDGE -> R.string.notif_settings_type_game_nudge
        PushTypes.CHECKIN_DONE -> R.string.notif_settings_type_checkin_done
        PushTypes.DATE_IDEA_MATCH -> R.string.notif_settings_type_date_idea_match
        PushTypes.ROUND_SENT -> R.string.notif_settings_type_round_sent
        PushTypes.ROUND_GUESSED -> R.string.notif_settings_type_round_guessed
        PushTypes.ROUND_JUDGED -> R.string.notif_settings_type_round_judged
        PushTypes.LISTEN_INVITE -> R.string.notif_settings_type_listen_invite
        PushTypes.LISTEN_JOINED -> R.string.notif_settings_type_listen_joined
        PushTypes.WHO_STARTED -> R.string.notif_settings_type_who_started
        PushTypes.WHO_ANSWERED -> R.string.notif_settings_type_who_answered
        PushTypes.LOCATION_CONSENT_CHANGED -> R.string.notif_settings_type_location_consent
        PushTypes.PLACE_ARRIVE -> R.string.notif_settings_type_place_arrive
        PushTypes.PLACE_LEAVE -> R.string.notif_settings_type_place_leave
        PushTypes.TRIP_STARTED -> R.string.notif_settings_type_trip_started
        PushTypes.TRIP_NEAR -> R.string.notif_settings_type_trip_near
        PushTypes.TRIP_ARRIVED -> R.string.notif_settings_type_trip_arrived
        else -> R.string.notif_settings_type_premium_changed
    }

/** A time of day in the phone's own 12 or 24 hour setting (review M07 L5). */
@Composable
internal fun formatMinutes(minutes: Int): String {
    val context = LocalContext.current
    return remember(context, minutes) { clockText(context, minutes) }
}

private fun clockText(
    context: Context,
    minutes: Int,
): String =
    DateFormat
        .getTimeFormat(context)
        .apply { timeZone = TimeZone.getTimeZone("UTC") }
        .format(Date(minutes * MILLIS_PER_MINUTE))
