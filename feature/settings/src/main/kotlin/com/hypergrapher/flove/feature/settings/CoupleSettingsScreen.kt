package com.hypergrapher.flove.feature.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.hypergrapher.flove.core.designsystem.DayDial
import com.hypergrapher.flove.core.designsystem.FloveButton
import com.hypergrapher.flove.core.designsystem.FloveButtonVariant
import com.hypergrapher.flove.core.designsystem.FloveCard
import com.hypergrapher.flove.core.designsystem.FloveCardVariant
import com.hypergrapher.flove.core.designsystem.FloveDatePickerDialog
import com.hypergrapher.flove.core.designsystem.FloveIcons
import com.hypergrapher.flove.core.designsystem.FlovePill
import com.hypergrapher.flove.core.designsystem.FlovePillTone
import com.hypergrapher.flove.core.designsystem.FloveTheme
import com.hypergrapher.flove.core.designsystem.FloveTimeSheet
import com.hypergrapher.flove.core.designsystem.ListGroup
import com.hypergrapher.flove.core.designsystem.ListRow
import com.hypergrapher.flove.core.designsystem.cardIn
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

data class CoupleSettingsActions(
    val onBack: () -> Unit = {},
    val onTogetherSince: (LocalDate) -> Unit = {},
    val onDayStart: (Int) -> Unit = {},
    val onUsePhoneZone: () -> Unit = {},
)

private enum class Editing { Nothing, Date, Time }

@Composable
fun CoupleSettingsScreen(
    onBack: () -> Unit,
    viewModel: CoupleSettingsViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    CoupleSettingsContent(
        state,
        CoupleSettingsActions(onBack, viewModel::setTogetherSince, viewModel::setDayStart, viewModel::usePhoneZone),
    )
}

@Composable
fun CoupleSettingsContent(
    state: CoupleSettingsUi,
    actions: CoupleSettingsActions,
) {
    var editing by rememberSaveable { mutableStateOf(Editing.Nothing) }
    val date = remember { DateTimeFormatter.ofLocalizedDate(FormatStyle.LONG) }
    SettingsPage(stringResource(R.string.couple_title), actions.onBack) {
        Text(
            stringResource(R.string.couple_shared, state.partnerName),
            style = FloveTheme.type.body,
            color = FloveTheme.colors.text2,
        )
        ErrorText(state.error)
        // not loaded yet: the dial would open on a wrong time
        if (state.today == null) return@SettingsPage
        DayCard(state, Modifier.cardIn(0)) { editing = Editing.Time }
        ListGroup(Modifier.cardIn(1)) {
            ListRow(
                title = stringResource(R.string.settings_together),
                icon = FloveIcons.Heart,
                tint = FloveTheme.colors.rose,
                subtitle = state.togetherSince?.format(date) ?: stringResource(R.string.settings_not_set),
                onClick = { editing = Editing.Date },
            )
            ListRow(
                title = stringResource(R.string.couple_zone),
                icon = FloveIcons.Compass,
                tint = FloveTheme.colors.sky,
                subtitle = SettingsLogic.city(state.zone),
                divider = state.otherZone != null,
            )
            state.otherZone?.let { mine ->
                ListRow(
                    title = stringResource(R.string.couple_zone_use, SettingsLogic.city(mine)),
                    icon = FloveIcons.Smartphone,
                    subtitle = stringResource(R.string.couple_zone_use_hint),
                    divider = false,
                    onClick = actions.onUsePhoneZone,
                )
            }
        }
    }
    when (editing) {
        Editing.Nothing -> {
            Unit
        }

        Editing.Date -> {
            FloveDatePickerDialog(
                initial = state.togetherSince ?: state.today ?: LocalDate.now(),
                maxDate = state.today ?: LocalDate.now(),
                onPicked = {
                    editing = Editing.Nothing
                    actions.onTogetherSince(it)
                },
                onDismiss = { editing = Editing.Nothing },
            )
        }

        Editing.Time -> {
            FloveTimeSheet(
                initialMinutes = state.dayStart,
                confirmText = stringResource(R.string.settings_save),
                onConfirm = {
                    editing = Editing.Nothing
                    actions.onDayStart(it)
                },
                onDismiss = { editing = Editing.Nothing },
            )
        }
    }
}

/** The dial, when a change begins, and the way to change it. */
@Composable
private fun DayCard(
    state: CoupleSettingsUi,
    modifier: Modifier,
    onChange: () -> Unit,
) {
    FloveCard(modifier.fillMaxWidth(), variant = FloveCardVariant.Indigo, stars = true) {
        Column(
            Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(FloveTheme.spacing.s3),
        ) {
            DayDial(state.dayStart, state.now, litFrom = state.litFrom) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        stringResource(R.string.couple_day_starts),
                        style = FloveTheme.type.caption,
                        color = FloveTheme.colors.text2,
                    )
                    Text(
                        formatMinutes(state.dayStart),
                        style = FloveTheme.type.title,
                        color = FloveTheme.colors.text,
                    )
                }
            }
            state.from?.let { from ->
                FlovePill(
                    stringResource(R.string.couple_day_from, SettingsLogic.dayOf(from, state.zone)),
                    tone = FlovePillTone.Mint,
                    icon = FloveIcons.Check,
                )
            }
            Text(
                stringResource(R.string.couple_day_body),
                style = FloveTheme.type.small,
                color = FloveTheme.colors.text2,
                textAlign = TextAlign.Center,
            )
            if (state.lateStart) {
                Text(
                    stringResource(R.string.couple_day_too_late),
                    style = FloveTheme.type.small,
                    color = FloveTheme.colors.error,
                    textAlign = TextAlign.Center,
                )
            }
            FloveButton(
                stringResource(R.string.couple_day_change),
                onChange,
                Modifier.fillMaxWidth(),
                variant = FloveButtonVariant.Tonal,
                loading = state.saving,
            )
        }
    }
}
