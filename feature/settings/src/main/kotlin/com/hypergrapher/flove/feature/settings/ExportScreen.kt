package com.hypergrapher.flove.feature.settings

import android.text.format.Formatter
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.hypergrapher.flove.core.designsystem.FloveButton
import com.hypergrapher.flove.core.designsystem.FloveButtonSize
import com.hypergrapher.flove.core.designsystem.FloveButtonVariant
import com.hypergrapher.flove.core.designsystem.FloveCard
import com.hypergrapher.flove.core.designsystem.FloveIcons
import com.hypergrapher.flove.core.designsystem.FloveTheme
import com.hypergrapher.flove.core.designsystem.ListGroup
import com.hypergrapher.flove.core.designsystem.ListRow
import com.hypergrapher.flove.core.designsystem.Scene
import com.hypergrapher.flove.core.designsystem.cardIn

data class ExportActions(
    val onBack: () -> Unit = {},
    val onPrepare: () -> Unit = {},
    val onShare: () -> Unit = {},
    val onSave: () -> Unit = {},
)

@Composable
fun ExportScreen(
    onBack: () -> Unit,
    viewModel: ExportViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val save =
        rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(ExportFiles.TYPE), viewModel::saveTo)
    ExportContent(
        state,
        ExportActions(
            onBack = onBack,
            onPrepare = viewModel::prepare,
            onShare = { state.file?.let { context.startActivity(ExportFiles.shareIntent(context, it)) } },
            onSave = { state.file?.let { save.launch(it.name) } },
        ),
    )
}

@Composable
fun ExportContent(
    state: ExportUi,
    actions: ExportActions,
) {
    val file = state.file
    SettingsPage(
        title = stringResource(R.string.export_title),
        onBack = actions.onBack,
        actions = {
            ErrorText(state.error)
            if (file == null) {
                FloveButton(
                    stringResource(if (state.preparing) R.string.export_preparing else R.string.export_prepare),
                    actions.onPrepare,
                    Modifier.fillMaxWidth(),
                    size = FloveButtonSize.Large,
                    loading = state.preparing,
                )
            } else {
                FloveButton(
                    stringResource(R.string.export_save),
                    actions.onSave,
                    Modifier.fillMaxWidth(),
                    size = FloveButtonSize.Large,
                    leadingIcon = FloveIcons.Download,
                )
                FloveButton(
                    stringResource(R.string.export_share),
                    actions.onShare,
                    Modifier.fillMaxWidth(),
                    variant = FloveButtonVariant.Ghost,
                    leadingIcon = FloveIcons.Share2,
                )
            }
        },
    ) {
        PageIntro(
            Scene.Chest,
            stringResource(R.string.export_heading),
            stringResource(R.string.export_body),
        )
        AnimatedContent(file != null, label = "export") { ready ->
            if (ready) ReadyCard(state) else Contents(Modifier.cardIn(1))
        }
        Text(
            stringResource(R.string.export_private),
            style = FloveTheme.type.small,
            color = FloveTheme.colors.text3,
        )
    }
}

@Composable
private fun Contents(modifier: Modifier) {
    val c = FloveTheme.colors
    ListGroup(modifier) {
        ListRow(stringResource(R.string.export_has_words), icon = FloveIcons.MessageCircleHeart, tint = c.violet2)
        ListRow(stringResource(R.string.export_has_memories), icon = FloveIcons.Camera, tint = c.peach)
        ListRow(stringResource(R.string.export_has_letters), icon = FloveIcons.Mail, tint = c.rose)
        ListRow(
            stringResource(R.string.export_has_rest),
            icon = FloveIcons.CalendarHeart,
            tint = c.sky,
            divider = false,
        )
    }
}

@Composable
private fun ReadyCard(state: ExportUi) {
    val c = FloveTheme.colors
    val context = LocalContext.current
    FloveCard(
        Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite },
        accent = c.mint,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(FloveTheme.spacing.s3),
        ) {
            Icon(FloveIcons.FileText, null, Modifier.size(FloveTheme.spacing.s8), tint = c.mint)
            Column(Modifier.weight(1f)) {
                Text(state.file?.name.orEmpty(), style = FloveTheme.type.label, color = c.text)
                val size = Formatter.formatShortFileSize(context, state.sizeBytes)
                val note =
                    when (state.saved) {
                        true -> stringResource(R.string.export_saved)
                        false -> stringResource(R.string.export_save_failed)
                        null -> stringResource(R.string.export_ready, size)
                    }
                Text(
                    note,
                    style = FloveTheme.type.small,
                    color = if (state.saved == false) c.error else c.text2,
                )
            }
        }
    }
}
