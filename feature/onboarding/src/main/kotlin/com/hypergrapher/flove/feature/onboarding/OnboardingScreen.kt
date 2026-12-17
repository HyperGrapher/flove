package com.hypergrapher.flove.feature.onboarding

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDefaults
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.hypergrapher.flove.core.designsystem.Avatar
import com.hypergrapher.flove.core.designsystem.AvatarImage
import com.hypergrapher.flove.core.designsystem.AvatarSize
import com.hypergrapher.flove.core.designsystem.FloveButton
import com.hypergrapher.flove.core.designsystem.FloveButtonSize
import com.hypergrapher.flove.core.designsystem.FloveButtonVariant
import com.hypergrapher.flove.core.designsystem.FloveCard
import com.hypergrapher.flove.core.designsystem.FloveCardVariant
import com.hypergrapher.flove.core.designsystem.FloveIcons
import com.hypergrapher.flove.core.designsystem.FloveTextField
import com.hypergrapher.flove.core.designsystem.FloveTheme
import com.hypergrapher.flove.core.designsystem.FloveTopBar
import com.hypergrapher.flove.core.designsystem.ProgressBar
import com.hypergrapher.flove.core.designsystem.toAvatarImage
import com.hypergrapher.flove.core.model.OnboardingSteps
import com.hypergrapher.flove.feature.pairing.PairingPane
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import com.hypergrapher.flove.core.designsystem.R as DesignR

private const val STEP_COUNT = 4

/** What the onboarding screens can do; tests pass nothing. */
data class OnboardingActions(
    val onNameChange: (String) -> Unit = {},
    val onPickPhoto: () -> Unit = {},
    val onDateChosen: (LocalDate?) -> Unit = {},
    val onSkipDate: () -> Unit = {},
    val onContinue: () -> Unit = {},
    val onBack: () -> Unit = {},
)

/** The frame of every step: back arrow, progress, step label, title and body, content and the pinned actions. */
@Composable
private fun StepFrame(
    step: Int,
    title: String,
    body: String,
    onBack: (() -> Unit)?,
    modifier: Modifier = Modifier,
    scrolls: Boolean = true,
    bottom: (@Composable ColumnScope.() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val spacing = FloveTheme.spacing
    val colors = FloveTheme.colors
    Column(
        modifier
            .fillMaxSize()
            .background(colors.bg)
            .statusBarsPadding()
            .imePadding(),
    ) {
        FloveTopBar(title = "", onBack = onBack)
        ProgressBar(
            progress = (step + 1) / STEP_COUNT.toFloat(),
            modifier = Modifier.padding(horizontal = spacing.screen),
        )
        Column(
            Modifier
                .weight(1f)
                .then(if (scrolls) Modifier.verticalScroll(rememberScrollState()) else Modifier)
                .padding(horizontal = spacing.screen)
                .padding(top = spacing.s4),
        ) {
            Text(
                stringResource(R.string.onboarding_step_of, step + 1, STEP_COUNT).uppercase(),
                style = FloveTheme.type.eyebrow,
                color = colors.violet2,
            )
            Text(
                title,
                style = FloveTheme.type.title,
                color = colors.text,
                modifier = Modifier.padding(top = spacing.s2),
            )
            Text(
                body,
                style = FloveTheme.type.body,
                color = colors.text2,
                modifier = Modifier.padding(top = spacing.s2),
            )
            content()
        }
        if (bottom != null) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = spacing.screen, vertical = spacing.s4),
                verticalArrangement = Arrangement.spacedBy(spacing.s2),
            ) {
                bottom()
            }
        }
    }
}

@Composable
private fun ErrorLine(state: OnboardingUiState) {
    if (state.error != null) {
        Text(
            stringResource(R.string.onboarding_saving_failed),
            style = FloveTheme.type.small,
            color = FloveTheme.colors.error,
            modifier = Modifier.padding(top = FloveTheme.spacing.s3),
        )
    }
}

@Composable
private fun ContinueButton(
    state: OnboardingUiState,
    onClick: () -> Unit,
) {
    FloveButton(
        stringResource(R.string.onboarding_continue),
        onClick,
        Modifier.fillMaxWidth(),
        size = FloveButtonSize.Large,
        loading = state.saving,
    )
}

@Composable
fun NameStep(
    state: OnboardingUiState,
    actions: OnboardingActions,
    modifier: Modifier = Modifier,
) {
    StepFrame(
        step = OnboardingSteps.NAME,
        title = stringResource(R.string.onboarding_name_title),
        body = stringResource(R.string.onboarding_name_body),
        onBack = null,
        modifier = modifier,
        bottom = { ContinueButton(state, actions.onContinue) },
    ) {
        val problem =
            when (state.nameProblem) {
                NameProblem.Empty -> stringResource(R.string.onboarding_name_empty)
                NameProblem.TooLong -> stringResource(R.string.onboarding_name_long, OnboardingSteps.NAME_MAX_LENGTH)
                null -> null
            }
        FloveTextField(
            value = state.name,
            onValueChange = actions.onNameChange,
            label = stringResource(R.string.onboarding_name_label),
            modifier = Modifier.fillMaxWidth().padding(top = FloveTheme.spacing.s6),
            placeholder = stringResource(R.string.onboarding_name_placeholder),
            error = problem,
            keyboardOptions =
                KeyboardOptions(
                    capitalization = KeyboardCapitalization.Words,
                    imeAction = ImeAction.Done,
                ),
            keyboardActions = KeyboardActions(onDone = { actions.onContinue() }),
        )
        ErrorLine(state)
    }
}

@Composable
fun PhotoStep(
    state: OnboardingUiState,
    actions: OnboardingActions,
    modifier: Modifier = Modifier,
) {
    val spacing = FloveTheme.spacing
    val image: AvatarImage? =
        state.pickedPhoto?.let { AvatarImage(it, it.name) } ?: state.savedAvatar.toAvatarImage()
    val hasPhoto = image != null
    StepFrame(
        step = OnboardingSteps.PHOTO,
        title = stringResource(R.string.onboarding_photo_title),
        body = stringResource(R.string.onboarding_photo_body),
        onBack = actions.onBack,
        modifier = modifier,
        bottom = {
            ContinueButton(state, actions.onContinue)
            if (!hasPhoto) {
                FloveButton(
                    stringResource(R.string.onboarding_photo_skip),
                    actions.onContinue,
                    Modifier.fillMaxWidth(),
                    variant = FloveButtonVariant.Ghost,
                )
            }
        },
    ) {
        Column(Modifier.fillMaxWidth().padding(top = spacing.s6), horizontalAlignment = Alignment.CenterHorizontally) {
            Box(contentAlignment = Alignment.BottomEnd) {
                Avatar(initial = state.name, size = AvatarSize.Xxl, image = image)
                Box(
                    Modifier
                        .size(FloveTheme.spacing.s10)
                        .clip(CircleShape)
                        .background(FloveTheme.colors.rose),
                    contentAlignment = Alignment.Center,
                ) {
                    androidx.compose.material3.Icon(
                        if (hasPhoto) FloveIcons.Camera else FloveIcons.Plus,
                        contentDescription = stringResource(R.string.onboarding_photo_cd),
                        tint = FloveTheme.colors.onAccent,
                        modifier = Modifier.size(FloveTheme.spacing.s6),
                    )
                }
            }
            FloveButton(
                stringResource(if (hasPhoto) R.string.onboarding_photo_change else R.string.onboarding_photo_choose),
                actions.onPickPhoto,
                Modifier.padding(top = spacing.s5),
                variant = FloveButtonVariant.Tonal,
                size = FloveButtonSize.Small,
                leadingIcon = FloveIcons.Image,
            )
            val note =
                when {
                    state.photoUnreadable -> {
                        stringResource(R.string.onboarding_photo_unreadable) to
                            FloveTheme.colors.error
                    }

                    state.pickedPhoto != null -> {
                        stringResource(R.string.onboarding_photo_uploading) to
                            FloveTheme.colors.text3
                    }

                    else -> {
                        null
                    }
                }
            if (note != null) {
                Text(
                    note.first,
                    style = FloveTheme.type.small,
                    color = note.second,
                    modifier = Modifier.padding(top = spacing.s3),
                )
            }
        }
        ErrorLine(state)
    }
}

private fun LocalDate.toPickerMillis(): Long = atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()

private fun Long.toPickedDate(): LocalDate = Instant.ofEpochMilli(this).atZone(ZoneOffset.UTC).toLocalDate()

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun StartDatePicker(
    initial: LocalDate?,
    today: LocalDate,
    onPicked: (LocalDate) -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = FloveTheme.colors
    val pastOnly =
        remember(today) {
            object : SelectableDates {
                override fun isSelectableDate(utcTimeMillis: Long) = utcTimeMillis <= today.toPickerMillis()

                override fun isSelectableYear(year: Int) = year <= today.year
            }
        }
    val pickerState =
        rememberDatePickerState(
            initialSelectedDateMillis = (initial ?: today).toPickerMillis(),
            selectableDates = pastOnly,
        )
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(
                onClick = { pickerState.selectedDateMillis?.let { onPicked(it.toPickedDate()) } },
                enabled = pickerState.selectedDateMillis != null,
            ) { Text(stringResource(R.string.onboarding_date_ok), color = colors.rose) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(DesignR.string.action_cancel), color = colors.text2)
            }
        },
        colors = DatePickerDefaults.colors(containerColor = colors.surface),
    ) {
        DatePicker(state = pickerState, colors = DatePickerDefaults.colors(containerColor = colors.surface))
    }
}

@Composable
fun DateStep(
    state: OnboardingUiState,
    actions: OnboardingActions,
    modifier: Modifier = Modifier,
    pickerOpen: Boolean = false,
) {
    val spacing = FloveTheme.spacing
    var showPicker by rememberSaveable { mutableStateOf(pickerOpen) }
    val formatter = remember { DateTimeFormatter.ofLocalizedDate(FormatStyle.LONG) }
    StepFrame(
        step = OnboardingSteps.START_DATE,
        title = stringResource(R.string.onboarding_date_title),
        body = stringResource(R.string.onboarding_date_body),
        onBack = actions.onBack,
        modifier = modifier,
        bottom = {
            ContinueButton(state, actions.onContinue)
            if (state.startDate == null) {
                FloveButton(
                    stringResource(R.string.onboarding_date_skip),
                    actions.onSkipDate,
                    Modifier.fillMaxWidth(),
                    variant = FloveButtonVariant.Ghost,
                )
            }
        },
    ) {
        FloveCard(Modifier.fillMaxWidth().padding(top = spacing.s6), onClick = { showPicker = true }) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(spacing.s3),
            ) {
                androidx.compose.material3.Icon(
                    FloveIcons.Calendar,
                    contentDescription = null,
                    tint = FloveTheme.colors.violet2,
                    modifier = Modifier.size(FloveTheme.spacing.s6),
                )
                Text(
                    state.startDate?.format(formatter) ?: stringResource(R.string.onboarding_date_pick),
                    style = FloveTheme.type.label,
                    color = if (state.startDate == null) FloveTheme.colors.text3 else FloveTheme.colors.text,
                )
            }
        }
        val days = state.daysTogether
        if (days != null) {
            FloveCard(Modifier.fillMaxWidth().padding(top = spacing.s4), variant = FloveCardVariant.Flat) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(spacing.s3),
                ) {
                    androidx.compose.material3.Icon(
                        FloveIcons.Heart,
                        contentDescription = null,
                        tint = FloveTheme.colors.rose,
                        modifier = Modifier.size(FloveTheme.spacing.s6),
                    )
                    Text(
                        if (days == 0L) {
                            stringResource(R.string.onboarding_date_today)
                        } else {
                            pluralStringResource(R.plurals.onboarding_days_together, days.toInt(), days.toInt())
                        },
                        style = FloveTheme.type.small,
                        color = FloveTheme.colors.text,
                    )
                }
            }
        }
        ErrorLine(state)
    }
    if (showPicker) {
        StartDatePicker(
            initial = state.startDate,
            today = state.today,
            onPicked = {
                actions.onDateChosen(it)
                showPicker = false
            },
            onDismiss = { showPicker = false },
        )
    }
}

/** The last step is the pairing screen's body under the step header (nothing is pinned: pairing moves on by itself). */
@Composable
fun PairStep(
    actions: OnboardingActions,
    modifier: Modifier = Modifier,
    pane: @Composable (Modifier) -> Unit = { PairingPane(it) },
) {
    StepFrame(
        step = OnboardingSteps.PAIR,
        title = stringResource(R.string.onboarding_pair_title),
        body = stringResource(R.string.onboarding_pair_body),
        onBack = actions.onBack,
        modifier = modifier,
        scrolls = false,
    ) {
        pane(Modifier.weight(1f).padding(top = FloveTheme.spacing.s4))
    }
}

/** Onboarding: four steps; the first three save as you go and the fourth is the pairing screen. */
@Composable
fun OnboardingRoute(
    modifier: Modifier = Modifier,
    viewModel: OnboardingViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia(), viewModel::onPhotoPicked)
    val actions =
        OnboardingActions(
            onNameChange = viewModel::onNameChange,
            onPickPhoto = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
            onDateChosen = viewModel::onDateChosen,
            onSkipDate = viewModel::onSkipDate,
            onContinue = viewModel::onContinue,
            onBack = viewModel::onBack,
        )
    if (!state.loaded) {
        Box(modifier.fillMaxSize().background(FloveTheme.colors.bg))
        return
    }
    when (state.step) {
        OnboardingSteps.NAME -> NameStep(state, actions, modifier)
        OnboardingSteps.PHOTO -> PhotoStep(state, actions, modifier)
        OnboardingSteps.START_DATE -> DateStep(state, actions, modifier)
        else -> PairStep(actions, modifier)
    }
}
