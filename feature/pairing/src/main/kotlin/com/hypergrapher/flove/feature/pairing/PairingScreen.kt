package com.hypergrapher.flove.feature.pairing

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import com.hypergrapher.flove.core.designsystem.Avatar
import com.hypergrapher.flove.core.designsystem.AvatarSize
import com.hypergrapher.flove.core.designsystem.AvatarTone
import com.hypergrapher.flove.core.designsystem.CodeField
import com.hypergrapher.flove.core.designsystem.CodeTiles
import com.hypergrapher.flove.core.designsystem.FloveBottomSheet
import com.hypergrapher.flove.core.designsystem.FloveButton
import com.hypergrapher.flove.core.designsystem.FloveButtonSize
import com.hypergrapher.flove.core.designsystem.FloveButtonVariant
import com.hypergrapher.flove.core.designsystem.FloveIconButton
import com.hypergrapher.flove.core.designsystem.FloveIcons
import com.hypergrapher.flove.core.designsystem.FloveTheme
import com.hypergrapher.flove.core.designsystem.FloveToastHost
import com.hypergrapher.flove.core.designsystem.FloveTopBar
import com.hypergrapher.flove.core.designsystem.LocalWindowClass
import com.hypergrapher.flove.core.designsystem.Scene
import com.hypergrapher.flove.core.designsystem.SceneArt
import com.hypergrapher.flove.core.designsystem.rememberFloveToastState
import com.hypergrapher.flove.core.designsystem.toAvatarImage
import com.hypergrapher.flove.core.model.InviteCodes
import kotlinx.coroutines.launch

/** Everything the pairing content can ask for; the screen wires it to the view model, tests to nothing. */
data class PairingActions(
    val onCodeChange: (String) -> Unit = {},
    val onCopy: () -> Unit = {},
    val onShare: () -> Unit = {},
    val onRetryInvite: () -> Unit = {},
    val onAccept: () -> Unit = {},
    val onDismissPreview: () -> Unit = {},
)

/**
 * The pairing screen's body (mockup 03-pairing): my code in big tiles with copy and share, then the entry for my
 * partner's code. It is shown in onboarding step 4 and as the home of an unpaired user.
 */
@Suppress("LongMethod") // one screen, many states
@Composable
fun PairingContent(
    state: PairingUiState,
    actions: PairingActions,
    modifier: Modifier = Modifier,
    waiting: Boolean = true,
) {
    val spacing = FloveTheme.spacing
    val colors = FloveTheme.colors
    Column(
        modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        // smaller on compact screens, so both ways to share the code stay in view
        val compact = LocalWindowClass.current.compact
        SceneArt(Scene.Hearts, size = if (compact) FloveTheme.sizes.sceneSmall else FloveTheme.sizes.sceneEmpty)
        Text(
            stringResource(R.string.pairing_your_code),
            style = FloveTheme.type.title,
            color = colors.text,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = spacing.s4),
        )
        when (val invite = state.invite) {
            InviteUi.Loading -> {
                Text(stringResource(R.string.pairing_code_loading), style = FloveTheme.type.small, color = colors.text2)
                CodeTiles("", Modifier.padding(top = spacing.s4))
            }

            is InviteUi.Failed -> {
                Text(
                    stringResource(R.string.pairing_code_failed) + " " + stringResource(invite.error.pairingMessage()),
                    style = FloveTheme.type.small,
                    color = colors.error,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(top = spacing.s2),
                )
                FloveButton(
                    stringResource(com.hypergrapher.flove.core.designsystem.R.string.action_retry),
                    actions.onRetryInvite,
                    Modifier.padding(top = spacing.s4),
                    variant = FloveButtonVariant.Tonal,
                )
            }

            is InviteUi.Ready -> {
                Text(
                    stringResource(R.string.pairing_valid_hours, invite.hoursLeft),
                    style = FloveTheme.type.small,
                    color = colors.text2,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(top = spacing.s1),
                )
                CodeTiles(invite.code, Modifier.padding(top = spacing.s4))
                val buttons: @Composable () -> Unit = {
                    FloveButton(
                        stringResource(R.string.pairing_copy),
                        actions.onCopy,
                        variant = FloveButtonVariant.Tonal,
                        leadingIcon = FloveIcons.Copy,
                    )
                    FloveButton(
                        stringResource(R.string.pairing_send_link),
                        actions.onShare,
                        leadingIcon = FloveIcons.Share2,
                    )
                }
                // Two buttons side by side fit on normal phones; on small screens (and in German) they stack.
                if (LocalWindowClass.current.compact) {
                    Column(
                        Modifier.padding(top = spacing.s4),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(spacing.s2),
                    ) { buttons() }
                } else {
                    Row(
                        Modifier.padding(top = spacing.s4),
                        horizontalArrangement = Arrangement.spacedBy(spacing.s2),
                    ) { buttons() }
                }
                if (waiting) {
                    Text(
                        stringResource(R.string.pairing_waiting),
                        style = FloveTheme.type.caption,
                        color = colors.text3,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(top = spacing.s3),
                    )
                }
            }
        }

        Text(
            stringResource(R.string.pairing_or),
            style = FloveTheme.type.eyebrow,
            color = colors.text3,
            modifier = Modifier.padding(vertical = spacing.s5),
        )
        Text(stringResource(R.string.pairing_have_code), style = FloveTheme.type.section, color = colors.text)
        CodeField(
            value = state.entered,
            onValueChange = actions.onCodeChange,
            modifier = Modifier.padding(top = spacing.s3),
            error = state.entryError != null,
            enabled = !state.accepting,
        )
        val hint =
            when {
                state.entryError != null -> stringResource(state.entryError.pairingMessage()) to colors.error
                state.lookingUp -> stringResource(R.string.pairing_looking_up) to colors.text2
                else -> null
            }
        if (hint != null) {
            Text(
                hint.first,
                style = FloveTheme.type.small,
                color = hint.second,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(top = spacing.s3),
            )
        }
        Text(
            stringResource(R.string.pairing_unpair_note),
            style = FloveTheme.type.caption,
            color = colors.text3,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = spacing.s5),
        )
    }
}

/** The "Pair with Deniz?" confirmation; the sheet window wraps this in [PairPreviewSheet]. */
@Composable
fun PairPreviewContent(
    preview: PreviewUi,
    accepting: Boolean,
    onAccept: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val spacing = FloveTheme.spacing
    Column(modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Avatar(
            initial = preview.displayName,
            size = AvatarSize.Xl,
            tone = AvatarTone.Partner,
            image = preview.avatar.toAvatarImage(),
        )
        Text(
            stringResource(R.string.pairing_sheet_title, preview.displayName),
            style = FloveTheme.type.title,
            color = FloveTheme.colors.text,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = spacing.s4),
        )
        Text(
            stringResource(R.string.pairing_sheet_body),
            style = FloveTheme.type.body,
            color = FloveTheme.colors.text2,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = spacing.s2),
        )
        FloveButton(
            stringResource(R.string.pairing_sheet_confirm),
            onAccept,
            Modifier.fillMaxWidth().padding(top = spacing.s5),
            size = FloveButtonSize.Large,
            loading = accepting,
        )
        FloveButton(
            stringResource(R.string.pairing_sheet_cancel),
            onDismiss,
            Modifier.fillMaxWidth().padding(top = spacing.s2),
            variant = FloveButtonVariant.Ghost,
            enabled = !accepting,
        )
    }
}

@Composable
private fun PairPreviewSheet(
    preview: PreviewUi,
    accepting: Boolean,
    onAccept: () -> Unit,
    onDismiss: () -> Unit,
) {
    FloveBottomSheet(onDismiss = onDismiss, accent = FloveTheme.colors.rose) {
        PairPreviewContent(preview, accepting, onAccept, onDismiss)
    }
}

/**
 * Pairing with view model, sharing, clipboard and the partner watch, without any top bar: the host (onboarding step
 * 4, or [PairingRoute]) provides the frame. [Modifier] is applied to the scrolling column.
 */
@Composable
fun PairingPane(
    modifier: Modifier = Modifier,
    viewModel: PairingViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val toast = rememberFloveToastState()
    val copiedText = stringResource(R.string.pairing_copied)
    val shareText = (state.invite as? InviteUi.Ready)?.let { stringResource(R.string.pairing_share_text, it.code) }
    val chooserTitle = stringResource(R.string.pairing_share_chooser)

    // While this screen is visible: listen for my partner accepting my code (realtime, plus a poll every 10 s).
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(viewModel, lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) { viewModel.watchForPartner() }
    }

    Box(modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
            PairingContent(
                state = state,
                actions =
                    PairingActions(
                        onCodeChange = viewModel::onCodeChange,
                        onCopy = {
                            (state.invite as? InviteUi.Ready)?.let { copyCode(context, it.code) }
                            scope.launch { toast.show(copiedText) }
                        },
                        onShare = {
                            val ready = state.invite as? InviteUi.Ready
                            if (ready != null &&
                                shareText != null
                            ) {
                                shareInvite(context, chooserTitle, shareText, ready.code)
                            }
                        },
                        onRetryInvite = viewModel::loadInvite,
                    ),
            )
        }
        FloveToastHost(toast, accent = FloveTheme.colors.violet2)
    }
    state.preview?.let { preview ->
        PairPreviewSheet(preview, state.accepting, onAccept = viewModel::accept, onDismiss = viewModel::dismissPreview)
    }
}

private fun copyCode(
    context: Context,
    code: String,
) {
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    clipboard.setPrimaryClip(ClipData.newPlainText("Flove", code))
}

private fun shareInvite(
    context: Context,
    chooserTitle: String,
    text: String,
    code: String,
) {
    val send =
        Intent(Intent.ACTION_SEND)
            .setType("text/plain")
            .putExtra(Intent.EXTRA_TEXT, text + "\n" + InviteCodes.link(code))
    context.startActivity(Intent.createChooser(send, chooserTitle).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
}

/** Pairing as a screen of its own: where a signed-in person without a partner lands (for example after unpairing). */
@Composable
fun PairingRoute(
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: PairingViewModel = hiltViewModel(),
) {
    val spacing = FloveTheme.spacing
    Column(
        modifier
            .fillMaxSize()
            .background(FloveTheme.colors.bg)
            .statusBarsPadding()
            .imePadding(),
    ) {
        FloveTopBar(
            title = stringResource(R.string.pairing_title),
            actions = {
                FloveIconButton(
                    FloveIcons.Settings,
                    stringResource(R.string.pairing_settings),
                    onOpenSettings,
                )
            },
        )
        PairingPane(Modifier.weight(1f).padding(horizontal = spacing.screen), viewModel)
        Box(
            Modifier.fillMaxWidth().navigationBarsPadding().padding(vertical = spacing.s2),
            contentAlignment = Alignment.Center,
        ) {
            FloveButton(
                stringResource(R.string.pairing_sign_out),
                viewModel::signOut,
                variant = FloveButtonVariant.Ghost,
            )
        }
        Box(Modifier.height(0.dp))
    }
}
