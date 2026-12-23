package com.hypergrapher.flove.feature.settings

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.hypergrapher.flove.core.designsystem.Avatar
import com.hypergrapher.flove.core.designsystem.AvatarImage
import com.hypergrapher.flove.core.designsystem.AvatarSize
import com.hypergrapher.flove.core.designsystem.FloveButton
import com.hypergrapher.flove.core.designsystem.FloveButtonSize
import com.hypergrapher.flove.core.designsystem.FloveButtonVariant
import com.hypergrapher.flove.core.designsystem.FloveDatePickerDialog
import com.hypergrapher.flove.core.designsystem.FloveIcons
import com.hypergrapher.flove.core.designsystem.FloveTextField
import com.hypergrapher.flove.core.designsystem.FloveTheme
import com.hypergrapher.flove.core.designsystem.ListGroup
import com.hypergrapher.flove.core.designsystem.ListRow
import com.hypergrapher.flove.core.designsystem.cardIn
import com.hypergrapher.flove.core.designsystem.toAvatarImage
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

data class ProfileEditActions(
    val onBack: () -> Unit = {},
    val onName: (String) -> Unit = {},
    val onBirthday: (LocalDate?) -> Unit = {},
    val onPickPhoto: () -> Unit = {},
    val onSave: () -> Unit = {},
)

@Composable
fun ProfileEditScreen(
    onBack: () -> Unit,
    viewModel: ProfileEditViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia(), viewModel::onPhoto)
    LaunchedEffect(state.done) { if (state.done) onBack() }
    ProfileEditContent(
        state,
        ProfileEditActions(
            onBack = onBack,
            onName = viewModel::onName,
            onBirthday = viewModel::onBirthday,
            onPickPhoto = {
                picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
            },
            onSave = viewModel::save,
        ),
    )
}

@Composable
fun ProfileEditContent(
    state: ProfileEditUi,
    actions: ProfileEditActions,
) {
    val spacing = FloveTheme.spacing
    var picking by rememberSaveable { mutableStateOf(false) }
    SettingsPage(
        title = stringResource(R.string.profile_title),
        onBack = actions.onBack,
        actions = {
            ErrorText(state.error)
            FloveButton(
                stringResource(R.string.settings_save),
                actions.onSave,
                Modifier.fillMaxWidth(),
                size = FloveButtonSize.Large,
                loading = state.saving,
                enabled = state.loaded,
            )
        },
    ) {
        PhotoBlock(state, actions.onPickPhoto)
        FloveTextField(
            value = state.name,
            onValueChange = actions.onName,
            label = stringResource(R.string.profile_name),
            modifier = Modifier.fillMaxWidth().padding(top = spacing.s3),
            error = if (state.nameEmpty) stringResource(R.string.profile_name_empty) else null,
            keyboardOptions =
                KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { actions.onSave() }),
        )
        BirthdayGroup(state.birthday, onPick = { picking = true }, onClear = { actions.onBirthday(null) })
        if (state.email.isNotEmpty()) {
            Text(
                stringResource(R.string.profile_email, state.email),
                style = FloveTheme.type.small,
                color = FloveTheme.colors.text3,
            )
        }
    }
    if (picking) {
        FloveDatePickerDialog(
            initial = state.birthday ?: LocalDate.now().minusYears(DEFAULT_AGE),
            maxDate = LocalDate.now(),
            onPicked = {
                actions.onBirthday(it)
                picking = false
            },
            onDismiss = { picking = false },
        )
    }
}

@Composable
private fun PhotoBlock(
    state: ProfileEditUi,
    onPick: () -> Unit,
) {
    Column(
        Modifier.fillMaxWidth().cardIn(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(FloveTheme.spacing.s3),
    ) {
        Avatar(
            state.name,
            size = AvatarSize.Xxl,
            image = state.pickedPhoto?.let { AvatarImage(it, it.name) } ?: state.savedAvatar.toAvatarImage(),
        )
        FloveButton(
            stringResource(R.string.profile_photo),
            onPick,
            variant = FloveButtonVariant.Tonal,
            size = FloveButtonSize.Small,
            leadingIcon = FloveIcons.Camera,
        )
        val note =
            when {
                state.photoUnreadable -> R.string.profile_photo_unreadable
                state.pickedPhoto != null -> R.string.profile_photo_uploading
                else -> null
            }
        if (note != null) {
            Text(
                stringResource(note),
                style = FloveTheme.type.small,
                color = if (state.photoUnreadable) FloveTheme.colors.error else FloveTheme.colors.text2,
            )
        }
    }
}

@Composable
private fun BirthdayGroup(
    birthday: LocalDate?,
    onPick: () -> Unit,
    onClear: () -> Unit,
) {
    val date = remember { DateTimeFormatter.ofLocalizedDate(FormatStyle.LONG) }
    ListGroup {
        ListRow(
            title = stringResource(R.string.profile_birthday),
            icon = FloveIcons.Cake,
            tint = FloveTheme.colors.peach,
            subtitle = birthday?.format(date) ?: stringResource(R.string.profile_birthday_hint),
            divider = birthday != null,
            onClick = onPick,
        )
        if (birthday != null) {
            ListRow(
                title = stringResource(R.string.profile_birthday_clear),
                icon = FloveIcons.X,
                divider = false,
                onClick = onClear,
                trailing = {},
            )
        }
    }
}

private const val DEFAULT_AGE = 25L
