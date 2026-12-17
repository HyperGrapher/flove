package com.hypergrapher.flove.feature.home

import android.content.Context
import android.text.format.DateFormat
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation3.runtime.EntryProviderScope
import androidx.navigation3.runtime.NavKey
import com.hypergrapher.flove.core.designsystem.FloveBottomSheet
import com.hypergrapher.flove.core.designsystem.FloveButton
import com.hypergrapher.flove.core.designsystem.FloveButtonVariant
import com.hypergrapher.flove.core.designsystem.FloveCard
import com.hypergrapher.flove.core.designsystem.FloveSwitch
import com.hypergrapher.flove.core.designsystem.FloveTheme
import com.hypergrapher.flove.core.designsystem.FloveTopBar
import com.hypergrapher.flove.core.designsystem.ListGroup
import com.hypergrapher.flove.core.designsystem.ListRow
import com.hypergrapher.flove.core.model.PushTypes
import com.hypergrapher.flove.core.model.nav.NotificationSettingsKey
import com.hypergrapher.flove.core.notifications.NotificationPermissions

private const val DEFAULT_QUIET_START = 22 * 60
private const val DEFAULT_QUIET_END = 7 * 60

/** Temporary notification settings, reached from the Home menu (Settings arrives in M16). */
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
    val spacing = FloveTheme.spacing
    val prefs = state.prefs
    var editingQuiet by remember { mutableStateOf<QuietEdit?>(null) }

    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        FloveTopBar(title = stringResource(R.string.notif_settings_title), onBack = onBack)
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = spacing.screen)
                .padding(bottom = spacing.s8),
            verticalArrangement = Arrangement.spacedBy(spacing.s3),
        ) {
            if (!allowed) {
                DeniedBanner(context)
            }
            if (state.error) {
                Text(
                    stringResource(R.string.notif_settings_error),
                    style = FloveTheme.type.small,
                    color = FloveTheme.colors.error,
                )
            }
            ListGroup {
                PushTypes.switchable.forEachIndexed { index, type ->
                    ListRow(
                        title = stringResource(typeLabel(type)),
                        divider = index < PushTypes.switchable.lastIndex,
                        trailing = {
                            FloveSwitch(
                                checked = prefs.isOn(type),
                                onCheckedChange = { viewModel.setType(type, it) },
                                enabled = state.loaded,
                            )
                        },
                    )
                }
            }
            ListGroup {
                ListRow(
                    title = stringResource(R.string.notif_settings_quiet_title),
                    subtitle = stringResource(R.string.notif_settings_quiet_hint),
                    divider = prefs.quietHoursOn,
                    trailing = {
                        FloveSwitch(
                            checked = prefs.quietHoursOn,
                            onCheckedChange = { on ->
                                viewModel.setQuietHours(
                                    if (on) DEFAULT_QUIET_START else null,
                                    if (on) DEFAULT_QUIET_END else null,
                                )
                            },
                            enabled = state.loaded,
                        )
                    },
                )
                if (prefs.quietHoursOn) {
                    ListRow(
                        title = stringResource(R.string.notif_settings_quiet_from),
                        subtitle = formatMinutes(prefs.quietStart ?: DEFAULT_QUIET_START),
                        divider = true,
                        onClick = { editingQuiet = QuietEdit.Start },
                    )
                    ListRow(
                        title = stringResource(R.string.notif_settings_quiet_until),
                        subtitle = formatMinutes(prefs.quietEnd ?: DEFAULT_QUIET_END),
                        divider = false,
                        onClick = { editingQuiet = QuietEdit.End },
                    )
                }
            }
            ListGroup {
                ListRow(
                    title = stringResource(R.string.notif_settings_ritual),
                    subtitle = stringResource(R.string.notif_settings_coming_soon),
                    divider = false,
                )
            }
        }
    }

    editingQuiet?.let { edit ->
        val minutes =
            if (edit ==
                QuietEdit.Start
            ) {
                prefs.quietStart ?: DEFAULT_QUIET_START
            } else {
                prefs.quietEnd ?: DEFAULT_QUIET_END
            }
        TimeSheet(
            initialMinutes = minutes,
            onConfirm = { chosen ->
                val start = if (edit == QuietEdit.Start) chosen else prefs.quietStart ?: DEFAULT_QUIET_START
                val end = if (edit == QuietEdit.End) chosen else prefs.quietEnd ?: DEFAULT_QUIET_END
                viewModel.setQuietHours(start, end)
                editingQuiet = null
            },
            onDismiss = { editingQuiet = null },
        )
    }
}

private enum class QuietEdit { Start, End }

@Composable
private fun DeniedBanner(context: Context) {
    FloveCard(Modifier.fillMaxWidth()) {
        Column(
            Modifier.padding(FloveTheme.spacing.s4),
            verticalArrangement = Arrangement.spacedBy(FloveTheme.spacing.s2),
        ) {
            Text(
                stringResource(R.string.notif_settings_denied),
                style = FloveTheme.type.small,
                color = FloveTheme.colors.text2,
            )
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
) {
    val context = LocalContext.current
    val state =
        rememberTimePickerState(
            initialHour = initialMinutes / 60,
            initialMinute = initialMinutes % 60,
            is24Hour = DateFormat.is24HourFormat(context),
        )
    FloveBottomSheet(onDismiss = onDismiss) {
        TimePicker(state = state, modifier = Modifier.align(Alignment.CenterHorizontally))
        FloveButton(
            text = stringResource(R.string.notif_settings_done),
            onClick = { onConfirm(state.hour * 60 + state.minute) },
            modifier = Modifier.fillMaxWidth().padding(top = FloveTheme.spacing.s4),
        )
    }
}

private fun typeLabel(type: String): Int =
    when (type) {
        PushTypes.QUESTION_ANSWERED -> R.string.notif_settings_type_question_answered
        PushTypes.QUESTIONS_COMPLETED -> R.string.notif_settings_type_questions_completed
        PushTypes.THREAD_MESSAGE -> R.string.notif_settings_type_thread_message
        PushTypes.NEW_DAY -> R.string.notif_settings_type_new_day
        PushTypes.PAIRED -> R.string.notif_settings_type_paired
        else -> R.string.notif_settings_type_premium_changed
    }

private fun formatMinutes(minutes: Int): String = "%02d:%02d".format(minutes / 60, minutes % 60)

/** Registers the settings screen with the app's Navigation 3 host. */
fun EntryProviderScope<NavKey>.notificationSettingsEntry(onBack: () -> Unit) {
    entry<NotificationSettingsKey> { NotificationSettingsScreen(onBack = onBack) }
}
