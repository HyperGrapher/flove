package com.hypergrapher.flove.feature.settings

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.hypergrapher.flove.core.data.Farewell
import com.hypergrapher.flove.core.designsystem.FloveButton
import com.hypergrapher.flove.core.designsystem.FloveButtonSize
import com.hypergrapher.flove.core.designsystem.FloveTheme
import com.hypergrapher.flove.core.designsystem.Scene
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject

@HiltViewModel
class FarewellViewModel
    @Inject
    constructor(
        private val farewell: Farewell,
    ) : ViewModel() {
        val pending = farewell.isPending

        fun close() = farewell.consume()
    }

/** Over everything after the account was deleted, until it is closed; then the welcome screen is there. */
@Composable
fun FarewellOverlay(
    viewModel: FarewellViewModel = hiltViewModel(),
    below: @Composable () -> Unit,
) {
    val pending by viewModel.pending.collectAsStateWithLifecycle()
    FarewellHost(pending, viewModel::close, below)
}

/** While the goodbye page shows, nothing below it can be touched or read out (review M17 L2). */
@Composable
internal fun FarewellHost(
    pending: Boolean,
    onClose: () -> Unit,
    below: @Composable () -> Unit,
) {
    Box(Modifier.fillMaxSize().then(if (pending) Modifier.clearAndSetSemantics {} else Modifier)) { below() }
    if (!pending) return
    BackHandler(onBack = onClose)
    FarewellContent(onClose)
}

@Composable
fun FarewellContent(onClose: () -> Unit) {
    val spacing = FloveTheme.spacing
    Column(
        Modifier
            .fillMaxSize()
            .background(FloveTheme.colors.bg)
            // taps stop here instead of reaching the screen below
            .pointerInput(Unit) {}
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(spacing.s5),
    ) {
        Column(
            Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.Center,
        ) {
            PageIntro(
                Scene.Balloon,
                stringResource(R.string.farewell_title),
                stringResource(R.string.farewell_body),
            )
        }
        FloveButton(
            stringResource(R.string.farewell_close),
            onClose,
            Modifier.fillMaxWidth(),
            size = FloveButtonSize.Large,
        )
    }
}
