package com.hypergrapher.flove.feature.settings

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.autofill.ContentType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.hypergrapher.flove.core.designsystem.FloveButton
import com.hypergrapher.flove.core.designsystem.FloveButtonSize
import com.hypergrapher.flove.core.designsystem.FloveButtonVariant
import com.hypergrapher.flove.core.designsystem.FloveIcons
import com.hypergrapher.flove.core.designsystem.FloveTextField
import com.hypergrapher.flove.core.designsystem.FloveTheme
import com.hypergrapher.flove.core.designsystem.ListGroup
import com.hypergrapher.flove.core.designsystem.ListRow
import com.hypergrapher.flove.core.designsystem.Scene
import com.hypergrapher.flove.core.designsystem.cardIn
import kotlinx.coroutines.launch

data class DeleteActions(
    val onBack: () -> Unit = {},
    val onExport: () -> Unit = {},
    val onContinue: () -> Unit = {},
    val onReload: () -> Unit = {},
    val onPassword: (String) -> Unit = {},
    val onProvePassword: () -> Unit = {},
    val onProveGoogle: () -> Unit = {},
    val onDelete: () -> Unit = {},
)

@Composable
fun DeleteAccountScreen(
    onBack: () -> Unit,
    onExport: () -> Unit,
    viewModel: DeleteAccountViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    BackHandler(enabled = state.step != DeleteStep.Explain) { viewModel.back() }
    DeleteAccountContent(
        state,
        DeleteActions(
            onBack = { if (!viewModel.back()) onBack() },
            onExport = onExport,
            onContinue = viewModel::toProof,
            onReload = viewModel::loadAccount,
            onPassword = viewModel::onPassword,
            onProvePassword = viewModel::provePassword,
            onProveGoogle = { scope.launch { viewModel.proveGoogle(context) } },
            onDelete = viewModel::delete,
        ),
    )
}

@Composable
fun DeleteAccountContent(
    state: DeleteUi,
    actions: DeleteActions,
) {
    SettingsPage(
        title = stringResource(R.string.delete_title),
        onBack = actions.onBack,
        actions = {
            ErrorText(state.error, forbidden = R.string.delete_other_google)
            StepActions(state, actions)
        },
    ) {
        AnimatedContent(state.step, label = "delete") { step ->
            Column(verticalArrangement = Arrangement.spacedBy(FloveTheme.spacing.s3)) {
                when (step) {
                    DeleteStep.Explain -> Explain(state.paired, actions.onExport)
                    DeleteStep.Prove -> Prove(state, actions)
                    DeleteStep.Confirm -> LastQuestion()
                }
            }
        }
    }
}

@Composable
private fun ColumnScope.StepActions(
    state: DeleteUi,
    actions: DeleteActions,
) {
    val wide = Modifier.fillMaxWidth()
    when (state.step) {
        DeleteStep.Explain -> {
            FloveButton(
                stringResource(R.string.delete_continue),
                actions.onContinue,
                wide,
                variant = FloveButtonVariant.Danger,
                size = FloveButtonSize.Large,
            )
        }

        DeleteStep.Prove -> {
            ProveActions(state, actions)
        }

        DeleteStep.Confirm -> {
            FloveButton(
                stringResource(R.string.delete_forever),
                actions.onDelete,
                wide,
                variant = FloveButtonVariant.Danger,
                size = FloveButtonSize.Large,
                loading = state.busy,
            )
            FloveButton(
                stringResource(R.string.delete_keep),
                actions.onBack,
                wide,
                variant = FloveButtonVariant.Ghost,
                enabled = !state.busy,
            )
        }
    }
}

@Composable
private fun ProveActions(
    state: DeleteUi,
    actions: DeleteActions,
) {
    val wide = Modifier.fillMaxWidth()
    if (state.googleFailed) {
        Text(
            stringResource(R.string.delete_google_failed),
            style = FloveTheme.type.small,
            color = FloveTheme.colors.error,
        )
    }
    if (!state.accountLoaded) {
        FloveButton(
            stringResource(R.string.settings_retry),
            actions.onReload,
            wide,
            variant = FloveButtonVariant.Tonal,
            loading = state.busy,
        )
        return
    }
    if (state.hasPassword) {
        FloveButton(
            stringResource(R.string.delete_continue),
            actions.onProvePassword,
            wide,
            size = FloveButtonSize.Large,
            enabled = state.password.isNotEmpty() && !state.googleBusy,
            loading = state.busy,
        )
    }
    if (state.hasGoogle) {
        FloveButton(
            stringResource(R.string.delete_google),
            actions.onProveGoogle,
            wide,
            variant = if (state.hasPassword) FloveButtonVariant.Ghost else FloveButtonVariant.Light,
            enabled = !state.busy,
            loading = state.googleBusy,
        )
    }
}

@Composable
private fun Explain(
    paired: Boolean,
    onExport: () -> Unit,
) {
    PageIntro(Scene.Balloon, stringResource(R.string.delete_heading), stringResource(R.string.delete_body))
    ListGroup(Modifier.cardIn(1)) {
        ListRow(stringResource(R.string.delete_goes_account), icon = FloveIcons.UserMinus)
        ListRow(stringResource(R.string.delete_goes_yours), icon = FloveIcons.Trash2, divider = paired)
        if (paired) {
            ListRow(stringResource(R.string.delete_goes_couple), icon = FloveIcons.HeartCrack, divider = false)
        }
    }
    ExportOffer(onExport, Modifier.cardIn(2))
}

@Composable
private fun Prove(
    state: DeleteUi,
    actions: DeleteActions,
) {
    PageIntro(
        Scene.Envelope,
        stringResource(R.string.delete_prove_heading),
        if (state.accountLoaded) stringResource(R.string.delete_prove_body, state.email) else "",
    )
    if (state.hasPassword) {
        FloveTextField(
            value = state.password,
            onValueChange = actions.onPassword,
            label = stringResource(R.string.delete_password),
            modifier = Modifier.fillMaxWidth(),
            password = true,
            contentType = ContentType.Password,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { actions.onProvePassword() }),
        )
    }
}

@Composable
private fun LastQuestion() =
    PageIntro(Scene.Balloon, stringResource(R.string.delete_last_heading), stringResource(R.string.delete_last_body))
