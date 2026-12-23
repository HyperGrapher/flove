package com.hypergrapher.flove.feature.settings

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.hypergrapher.flove.core.common.FloveError
import com.hypergrapher.flove.core.common.Outcome
import com.hypergrapher.flove.core.data.PairingRepository
import com.hypergrapher.flove.core.data.ProfileRepository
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
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class UnpairUi(
    /** Null until it is known: nothing can be confirmed before. */
    val partnerName: String? = null,
    val typed: String = "",
    val busy: Boolean = false,
    val error: FloveError? = null,
) {
    val confirmed: Boolean get() = partnerName != null && SettingsLogic.confirms(typed, partnerName)
}

/** Ends the couple for both. The app goes to Pairing by itself once the couple is gone from this phone. */
@HiltViewModel
class UnpairViewModel
    @Inject
    constructor(
        profiles: ProfileRepository,
        private val pairing: PairingRepository,
    ) : ViewModel() {
        private val _state = MutableStateFlow(UnpairUi())
        val state: StateFlow<UnpairUi> = _state

        init {
            viewModelScope.launch {
                // the name stays as it was when the page opened, so it can't change under the typing
                val name =
                    profiles
                        .observePartner()
                        .filterNotNull()
                        .first()
                        .displayName
                _state.update { it.copy(partnerName = name) }
            }
        }

        fun onType(value: String) = _state.update { it.copy(typed = value, error = null) }

        fun unpair() {
            val now = _state.value
            if (now.busy || !now.confirmed) return
            _state.update { it.copy(busy = true, error = null) }
            viewModelScope.launch {
                val result = pairing.unpair()
                _state.update { it.copy(busy = false, error = (result as? Outcome.Failure)?.error) }
            }
        }
    }

@Composable
fun UnpairScreen(
    onBack: () -> Unit,
    onExport: () -> Unit,
    viewModel: UnpairViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    UnpairContent(state, onBack, onExport, viewModel::onType, viewModel::unpair)
}

@Composable
fun UnpairContent(
    state: UnpairUi,
    onBack: () -> Unit,
    onExport: () -> Unit,
    onType: (String) -> Unit,
    onUnpair: () -> Unit,
) {
    val name = state.partnerName.orEmpty()
    // a name of spaces can't be typed: then it is the word (review M17 L8)
    val toType = name.ifBlank { stringResource(R.string.unpair_word) }
    SettingsPage(
        title = stringResource(R.string.unpair_title),
        onBack = onBack,
        actions = {
            ErrorText(state.error)
            FloveButton(
                stringResource(R.string.unpair_confirm),
                onUnpair,
                Modifier.fillMaxWidth(),
                variant = FloveButtonVariant.Danger,
                size = FloveButtonSize.Large,
                enabled = state.confirmed,
                loading = state.busy,
            )
        },
    ) {
        PageIntro(
            Scene.Parting,
            stringResource(R.string.unpair_heading, name),
            stringResource(R.string.unpair_body, name),
        )
        ListGroup(Modifier.cardIn(1)) {
            ListRow(stringResource(R.string.unpair_closed), icon = FloveIcons.Lock)
            ListRow(stringResource(R.string.unpair_fresh), icon = FloveIcons.HeartCrack)
            ListRow(stringResource(R.string.unpair_told, name), icon = FloveIcons.Bell, divider = false)
        }
        ExportOffer(onExport, Modifier.cardIn(2))
        FloveTextField(
            value = state.typed,
            onValueChange = onType,
            label = stringResource(R.string.unpair_type, toType),
            modifier = Modifier.fillMaxWidth(),
            placeholder = toType,
            keyboardOptions =
                KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Done),
        )
    }
}

/** Before something ends: take a copy along. */
@Composable
internal fun ExportOffer(
    onExport: () -> Unit,
    modifier: Modifier = Modifier,
) {
    ListGroup(modifier) {
        ListRow(
            title = stringResource(R.string.export_offer),
            icon = FloveIcons.Download,
            tint = FloveTheme.colors.sky,
            subtitle = stringResource(R.string.export_offer_body),
            divider = false,
            onClick = onExport,
        )
    }
}
