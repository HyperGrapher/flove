package com.hypergrapher.flove.feature.rituals

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.hypergrapher.flove.core.common.FloveError
import com.hypergrapher.flove.core.common.Outcome
import com.hypergrapher.flove.core.data.ProfileRepository
import com.hypergrapher.flove.core.data.RitualsRepository
import com.hypergrapher.flove.core.designsystem.FloveBottomSheet
import com.hypergrapher.flove.core.designsystem.FloveButton
import com.hypergrapher.flove.core.designsystem.FloveButtonVariant
import com.hypergrapher.flove.core.designsystem.FloveTextArea
import com.hypergrapher.flove.core.designsystem.FloveTheme
import com.hypergrapher.flove.core.model.rituals.RitualLimits
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

/** Where a send ended: sent, the free limit reached (`LIMIT_REACHED:appreciations`), or something else went wrong. */
enum class AppreciationResult { Sent, LimitReached, Failed }

data class AppreciationUi(
    val partnerName: String = "",
    val sending: Boolean = false,
    val result: AppreciationResult? = null,
)

@HiltViewModel
class AppreciationViewModel
    @Inject
    constructor(
        private val rituals: RitualsRepository,
        profiles: ProfileRepository,
    ) : ViewModel() {
        private val busy = MutableStateFlow(false)
        private val result = MutableStateFlow<AppreciationResult?>(null)

        val state: StateFlow<AppreciationUi> =
            combine(profiles.observePartner(), busy, result) { partner, sending, outcome ->
                AppreciationUi(partner?.displayName.orEmpty(), sending, outcome)
            }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), AppreciationUi())

        /** Sends [body]; [onResult] runs with where the send ended. The result is also kept for the sheet to show. */
        fun send(
            body: String,
            onResult: (AppreciationResult) -> Unit = {},
        ) {
            val text = body.trim()
            if (text.isEmpty() || busy.value) return
            viewModelScope.launch {
                busy.value = true
                result.value = null
                val outcome = rituals.sendAppreciation(text)
                busy.value = false
                val ended = resultOf(outcome)
                result.value = ended
                onResult(ended)
            }
        }

        /** Forgets the last result, so a sheet opened again starts clean. */
        fun reset() {
            result.value = null
        }

        private fun resultOf(outcome: Outcome<Unit>): AppreciationResult =
            when (outcome) {
                is Outcome.Success -> {
                    AppreciationResult.Sent
                }

                is Outcome.Failure -> {
                    if (outcome.error == FloveError.LimitReached("appreciations")) {
                        AppreciationResult.LimitReached
                    } else {
                        AppreciationResult.Failed
                    }
                }
            }

        private companion object {
            const val STOP_TIMEOUT_MS = 5_000L
        }
    }

/**
 * The appreciation composer (docs/design/04-screens.md, M09 §3): up to 280 characters, and a limit sheet when the free
 * five for today are used up. [onSent] runs once the partner has it; the sheet then closes.
 */
@Composable
fun AppreciationSheet(
    onDismiss: () -> Unit,
    onSent: () -> Unit,
    onOpenPremium: () -> Unit,
    viewModel: AppreciationViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    var text by rememberSaveable { mutableStateOf("") }
    DisposableEffect(Unit) { onDispose { viewModel.reset() } }
    AppreciationSheetContent(
        state = state,
        text = text,
        onText = { text = it },
        onSend = { viewModel.send(text) { ended -> if (ended == AppreciationResult.Sent) onSent() } },
        onDismiss = onDismiss,
        onOpenPremium = onOpenPremium,
    )
}

/** The sheet without its view model, for screenshot tests (review M09 M6): the composer, or the limit sheet. */
@Composable
fun AppreciationSheetContent(
    state: AppreciationUi,
    text: String,
    onText: (String) -> Unit,
    onSend: () -> Unit,
    onDismiss: () -> Unit,
    onOpenPremium: () -> Unit,
) {
    when (state.result) {
        AppreciationResult.LimitReached -> {
            LimitSheet(onDismiss = onDismiss, onOpenPremium = onOpenPremium)
        }

        else -> {
            ComposerSheet(state = state, text = text, onText = onText, onSend = onSend, onDismiss = onDismiss)
        }
    }
}

@Composable
private fun ComposerSheet(
    state: AppreciationUi,
    text: String,
    onText: (String) -> Unit,
    onSend: () -> Unit,
    onDismiss: () -> Unit,
) {
    val spacing = FloveTheme.spacing
    val c = FloveTheme.colors
    FloveBottomSheet(onDismiss = onDismiss, accent = FloveTheme.colors.rose) {
        Column(
            Modifier.fillMaxWidth().padding(horizontal = spacing.screen).padding(bottom = spacing.s6),
            verticalArrangement = Arrangement.spacedBy(spacing.s3),
        ) {
            Text(stringResource(R.string.appreciation_title), style = FloveTheme.type.heading, color = c.text)
            Text(
                stringResource(R.string.appreciation_hint, state.partnerName),
                style = FloveTheme.type.small,
                color = c.text2,
            )
            FloveTextArea(
                value = text,
                onValueChange = onText,
                label = stringResource(R.string.appreciation_field),
                maxLength = RitualLimits.APPRECIATION_MAX,
                modifier = Modifier.fillMaxWidth(),
            )
            if (state.result == AppreciationResult.Failed) {
                Text(
                    stringResource(R.string.appreciation_error),
                    style = FloveTheme.type.small,
                    color = c.error,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            FloveButton(
                text = stringResource(R.string.appreciation_send),
                onClick = onSend,
                variant = FloveButtonVariant.Violet,
                enabled = text.isNotBlank(),
                loading = state.sending,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
private fun LimitSheet(
    onDismiss: () -> Unit,
    onOpenPremium: () -> Unit,
) {
    val spacing = FloveTheme.spacing
    val c = FloveTheme.colors
    FloveBottomSheet(onDismiss = onDismiss, accent = FloveTheme.colors.rose) {
        Column(
            Modifier.fillMaxWidth().padding(horizontal = spacing.screen).padding(bottom = spacing.s6),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(spacing.s3),
        ) {
            Text(
                stringResource(R.string.appreciation_limit_title),
                style = FloveTheme.type.heading,
                color = c.text,
                textAlign = TextAlign.Center,
            )
            Text(
                stringResource(R.string.appreciation_limit_body),
                style = FloveTheme.type.small,
                color = c.text2,
                textAlign = TextAlign.Center,
            )
            FloveButton(
                text = stringResource(R.string.appreciation_limit_premium),
                onClick = onOpenPremium,
                variant = FloveButtonVariant.Premium,
                modifier = Modifier.fillMaxWidth(),
            )
            FloveButton(
                text = stringResource(R.string.appreciation_limit_later),
                onClick = onDismiss,
                variant = FloveButtonVariant.Ghost,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}
