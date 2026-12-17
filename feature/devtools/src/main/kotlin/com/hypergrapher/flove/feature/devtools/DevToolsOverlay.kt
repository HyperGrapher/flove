package com.hypergrapher.flove.feature.devtools

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.hypergrapher.flove.core.designsystem.FloveTheme
import com.hypergrapher.flove.core.ui.DevToolsEntry
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoSet
import javax.inject.Inject

private const val BUTTON_ALPHA = 0.7f

/** The dev-only "Dev" button (testers only) over every screen, and the Test partner screen it opens. */
class DevToolsOverlayEntry
    @Inject
    constructor() : DevToolsEntry {
        @Composable
        override fun Overlay() {
            val viewModel = hiltViewModel<TestPartnerViewModel>()
            val state by viewModel.state.collectAsStateWithLifecycle()
            var open by rememberSaveable { mutableStateOf(false) }
            if (!state.isTester) return
            val c = FloveTheme.colors
            val label = stringResource(R.string.dev_button_cd)
            Box(Modifier.fillMaxSize()) {
                Text(
                    stringResource(R.string.dev_button),
                    style = FloveTheme.type.small,
                    color = c.onAccent,
                    modifier =
                        Modifier
                            .align(Alignment.TopEnd)
                            .statusBarsPadding()
                            .padding(end = FloveTheme.spacing.s2, top = FloveTheme.spacing.s1)
                            .alpha(BUTTON_ALPHA)
                            .clip(CircleShape)
                            .background(c.violet2)
                            .semantics { contentDescription = label }
                            .clickable {
                                viewModel.refresh()
                                open = true
                            }.padding(horizontal = FloveTheme.spacing.s3, vertical = FloveTheme.spacing.s1),
                )
            }
            if (open) {
                Dialog(
                    onDismissRequest = { open = false },
                    properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
                ) {
                    Box(Modifier.fillMaxSize().background(c.bg)) {
                        TestPartnerContent(
                            state = state,
                            actions =
                                TestPartnerActions(
                                    onCreate = viewModel::create,
                                    onAct = viewModel::act,
                                    onDoEverything = viewModel::doEverything,
                                    onAskRemove = viewModel::askRemove,
                                    onConfirmRemove = viewModel::remove,
                                    onCancelRemove = viewModel::cancelRemove,
                                    onClose = {
                                        viewModel.dismissMessage()
                                        open = false
                                    },
                                ),
                        )
                    }
                }
            }
        }
    }

@Module
@InstallIn(SingletonComponent::class)
abstract class DevToolsBindingsModule {
    @Binds
    @IntoSet
    abstract fun overlay(entry: DevToolsOverlayEntry): DevToolsEntry
}
