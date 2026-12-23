package com.hypergrapher.flove.feature.extras

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.hypergrapher.flove.core.designsystem.EmptyState
import com.hypergrapher.flove.core.designsystem.FloveBottomSheet
import com.hypergrapher.flove.core.designsystem.FloveButton
import com.hypergrapher.flove.core.designsystem.FloveButtonVariant
import com.hypergrapher.flove.core.designsystem.FloveChip
import com.hypergrapher.flove.core.designsystem.FloveIconButton
import com.hypergrapher.flove.core.designsystem.FloveIcons
import com.hypergrapher.flove.core.designsystem.FloveTextField
import com.hypergrapher.flove.core.designsystem.FloveTheme
import com.hypergrapher.flove.core.designsystem.Scene
import com.hypergrapher.flove.core.designsystem.SceneArt
import com.hypergrapher.flove.core.designsystem.games.BucketHero
import com.hypergrapher.flove.core.designsystem.games.BucketRow
import com.hypergrapher.flove.core.designsystem.games.KindNote
import com.hypergrapher.flove.core.model.games.BucketFilter
import com.hypergrapher.flove.core.model.games.BucketItem
import com.hypergrapher.flove.core.model.games.GameType
import com.hypergrapher.flove.core.ui.games.GameFrame
import com.hypergrapher.flove.core.ui.games.dayText
import com.hypergrapher.flove.core.ui.games.nameRes
import com.hypergrapher.flove.core.ui.games.partner
import java.time.ZoneId

internal class BucketActions(
    val onBack: () -> Unit = {},
    val onRetry: () -> Unit = {},
    val onFilter: (BucketFilter) -> Unit = {},
    val onText: (String) -> Unit = {},
    val onAdd: () -> Unit = {},
    val onToggle: (BucketItem) -> Unit = {},
    val onAskDelete: (BucketItem?) -> Unit = {},
)

@Composable
internal fun BucketListRoute(
    routes: ExtrasRoutes,
    viewModel: BucketListViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    WhileOnScreen(viewModel) { viewModel.whileOnScreen() }
    Box(Modifier.fillMaxSize()) {
        BucketListContent(
            state,
            BucketActions(
                routes.onBack,
                viewModel::onRetry,
                viewModel::onFilter,
                viewModel::onText,
                viewModel::onAdd,
                viewModel::onToggle,
                viewModel::onAskDelete,
            ),
        )
        state.deleting?.let { item ->
            FloveBottomSheet({ viewModel.onAskDelete(null) }) {
                DeleteItemSheet(item, viewModel::onDelete) { viewModel.onAskDelete(null) }
            }
        }
        ExtrasToast(state.notice, viewModel::onNoticeShown)
    }
}

@Composable
internal fun BucketListContent(
    state: BucketUiState,
    actions: BucketActions,
    modifier: Modifier = Modifier,
) = Box(modifier.fillMaxSize().background(FloveTheme.colors.bg)) {
    val items = state.items
    if (items == null) {
        WithoutContent(stringResource(R.string.bucket_title), state.failed, actions.onRetry, actions.onBack)
        return@Box
    }
    GameFrame(
        stringResource(R.string.bucket_title),
        stringResource(R.string.bucket_subtitle),
        actions.onBack,
        footer = { AddField(state, actions) },
    ) {
        if (items.isEmpty()) {
            EmptyState(
                stringResource(R.string.bucket_empty),
                stringResource(R.string.bucket_empty_text),
                image = { SceneArt(Scene.Checklist, size = FloveTheme.sizes.sceneEmpty) },
            )
        } else {
            BucketHero(
                stringResource(R.string.bucket_so_far),
                stringResource(R.string.bucket_count, state.done, items.size),
                state.done,
                items.size,
                stringResource(R.string.bucket_percent, state.done * PERCENT / items.size),
            )
            Row(
                Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(FloveTheme.spacing.s2),
            ) {
                BucketFilter.entries.forEach {
                    FloveChip(stringResource(it.labelRes), state.filter == it, { actions.onFilter(it) })
                }
            }
            val shown = state.shown
            if (shown.isEmpty()) {
                Headline(
                    stringResource(
                        if (state.filter == BucketFilter.Done) R.string.bucket_none_done else R.string.bucket_all_done,
                    ),
                    "",
                    Modifier.padding(vertical = FloveTheme.spacing.s8),
                )
            }
            shown.forEach { item -> key(item.id) { Item(item, state, actions) } }
        }
        KindNote(AnnotatedString(stringResource(R.string.bucket_note)), FloveIcons.Sparkles)
    }
}

@Composable
private fun Item(
    item: BucketItem,
    state: BucketUiState,
    actions: BucketActions,
) = BucketRow(
    item.title,
    itemNote(item, state),
    item.done,
    { actions.onToggle(item) },
    stringResource(R.string.bucket_cd_tick),
    source =
        when (item.source) {
            BucketItem.WISH_LIST -> stringResource(GameType.WishList.nameRes)
            BucketItem.SAME_PAGE -> stringResource(GameType.SamePage.nameRes)
            BucketItem.DATE_IDEA -> stringResource(R.string.dates_title)
            else -> null
        },
    deleteLabel = stringResource(R.string.bucket_cd_delete, item.title),
    onDelete = { actions.onAskDelete(item) }.takeIf { item.createdBy == state.people.myId },
)

@Composable
private fun itemNote(
    item: BucketItem,
    state: BucketUiState,
): String {
    val at = item.doneAt ?: item.createdAt
    val day = dayText(at.atZone(ZoneId.systemDefault()).toLocalDate(), "MMMd")
    val who = if (item.done) item.doneBy else item.createdBy
    return when {
        item.done && who == state.people.myId -> stringResource(R.string.bucket_done_you, day)
        item.done -> stringResource(R.string.bucket_done_by, state.people.partner, day)
        who == state.people.myId -> stringResource(R.string.bucket_added_you, day)
        else -> stringResource(R.string.bucket_added_by, state.people.partner, day)
    }
}

@Composable
private fun AddField(
    state: BucketUiState,
    actions: BucketActions,
) = Row(
    verticalAlignment = Alignment.Bottom,
    horizontalArrangement = Arrangement.spacedBy(FloveTheme.spacing.s2),
) {
    FloveTextField(
        state.text,
        actions.onText,
        stringResource(R.string.bucket_field),
        Modifier.weight(1f),
        placeholder = stringResource(R.string.bucket_hint),
        keyboardOptions =
            KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
        keyboardActions = KeyboardActions(onDone = { actions.onAdd() }),
    )
    FloveIconButton(
        FloveIcons.Plus,
        stringResource(R.string.bucket_add),
        actions.onAdd,
        filled = true,
        enabled = state.text.isNotBlank() && !state.adding,
    )
}

@Composable
internal fun ColumnScope.DeleteItemSheet(
    item: BucketItem,
    onDelete: () -> Unit,
    onKeep: () -> Unit,
) {
    Text(
        stringResource(R.string.bucket_delete_title),
        Modifier.fillMaxWidth().semantics { heading() },
        style = FloveTheme.type.heading,
        color = FloveTheme.colors.text,
    )
    Text(
        stringResource(R.string.bucket_delete_text, item.title),
        Modifier.fillMaxWidth().padding(top = FloveTheme.spacing.s2, bottom = FloveTheme.spacing.s5),
        style = FloveTheme.type.body,
        color = FloveTheme.colors.text2,
    )
    FloveButton(
        stringResource(R.string.bucket_delete),
        onDelete,
        Modifier.fillMaxWidth(),
        variant = FloveButtonVariant.Danger,
        leadingIcon = FloveIcons.Trash2,
    )
    FloveButton(
        stringResource(R.string.bucket_keep),
        onKeep,
        Modifier.fillMaxWidth().padding(top = FloveTheme.spacing.s2),
        variant = FloveButtonVariant.Ghost,
    )
}

private val BucketFilter.labelRes: Int
    get() =
        when (this) {
            BucketFilter.All -> R.string.bucket_f_all
            BucketFilter.ToDo -> R.string.bucket_f_todo
            BucketFilter.Done -> R.string.bucket_f_done
        }

private const val PERCENT = 100
