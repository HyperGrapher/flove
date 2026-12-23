package com.hypergrapher.flove.core.ui.games

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.hypergrapher.flove.core.designsystem.FloveButton
import com.hypergrapher.flove.core.designsystem.FloveButtonVariant
import com.hypergrapher.flove.core.designsystem.FloveIconButton
import com.hypergrapher.flove.core.designsystem.FloveIcons
import com.hypergrapher.flove.core.designsystem.FloveTextField
import com.hypergrapher.flove.core.designsystem.FloveTheme
import com.hypergrapher.flove.core.designsystem.SkeletonBox
import com.hypergrapher.flove.core.designsystem.ThreadBubble
import com.hypergrapher.flove.core.designsystem.games.GameReaction
import com.hypergrapher.flove.core.model.ThreadMessage
import com.hypergrapher.flove.core.ui.R
import kotlin.collections.List

/** The name of a reaction, for its button. */
@Composable
@ReadOnlyComposable
fun reactionLabel(reaction: GameReaction): String =
    stringResource(
        when (reaction) {
            GameReaction.Love -> R.string.game_r_love
            GameReaction.Laugh -> R.string.game_r_laugh
            GameReaction.Wow -> R.string.game_r_wow
            GameReaction.Proud -> R.string.game_r_proud
        },
    )

/** The messages under a card; null while they load. */
data class ThreadUi(
    val messages: List<ThreadMessage>? = null,
    val failed: Boolean = false,
    val sending: Boolean = false,
    val sendFailed: Boolean = false,
    val draft: String = "",
)

class ThreadActions(
    val onMessage: (String) -> Unit = {},
    val onSend: () -> Unit = {},
    val onRetry: () -> Unit = {},
)

/** "Tell me more": what we wrote under a card and the field for more. The caller puts the card's quote above it. */
@Composable
fun ColumnScope.ThreadBody(
    thread: ThreadUi,
    partner: String,
    myId: String,
    actions: ThreadActions,
) {
    val c = FloveTheme.colors
    val scroll = rememberScrollState()
    LaunchedEffect(thread.messages?.size) { scroll.animateScrollTo(scroll.maxValue) }
    Column(
        Modifier
            .weight(1f, fill = false)
            .fillMaxWidth()
            .verticalScroll(scroll)
            .padding(vertical = FloveTheme.spacing.s4),
        verticalArrangement = Arrangement.spacedBy(FloveTheme.spacing.s2),
    ) {
        val messages = thread.messages
        when {
            messages == null && thread.failed -> {
                Text(stringResource(R.string.game_thread_failed), style = FloveTheme.type.small, color = c.text2)
                FloveButton(
                    stringResource(R.string.game_retry),
                    actions.onRetry,
                    variant = FloveButtonVariant.Tonal,
                )
            }

            messages == null -> {
                SkeletonBox(Modifier.fillMaxWidth().height(FloveTheme.spacing.s10))
            }

            messages.isEmpty() -> {
                Text(stringResource(R.string.game_thread_empty), style = FloveTheme.type.small, color = c.text2)
            }

            else -> {
                messages.forEach { ThreadBubble(it.body, mine = it.authorId == myId) }
            }
        }
    }
    if (thread.sendFailed) {
        Text(stringResource(R.string.game_thread_send_failed), style = FloveTheme.type.small, color = c.error)
    }
    Row(
        verticalAlignment = Alignment.Bottom,
        horizontalArrangement = Arrangement.spacedBy(FloveTheme.spacing.s2),
    ) {
        FloveTextField(
            thread.draft,
            actions.onMessage,
            stringResource(R.string.game_thread_field),
            Modifier.weight(1f),
            placeholder = stringResource(R.string.game_thread_hint, partner),
        )
        FloveIconButton(
            FloveIcons.Send,
            stringResource(R.string.game_thread_send),
            actions.onSend,
            filled = true,
            enabled = thread.draft.isNotBlank() && !thread.sending,
        )
    }
}
