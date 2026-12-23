package com.hypergrapher.flove.feature.extras

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.hypergrapher.flove.core.common.FloveError
import com.hypergrapher.flove.core.designsystem.EmptyState
import com.hypergrapher.flove.core.designsystem.FloveButton
import com.hypergrapher.flove.core.designsystem.FloveTheme
import com.hypergrapher.flove.core.designsystem.FloveToastHost
import com.hypergrapher.flove.core.designsystem.Scene
import com.hypergrapher.flove.core.designsystem.SceneArt
import com.hypergrapher.flove.core.designsystem.SkeletonBox
import com.hypergrapher.flove.core.designsystem.rememberFloveToastState
import com.hypergrapher.flove.core.ui.games.GameFrame
import com.hypergrapher.flove.core.ui.R as UiR

/** What went wrong, or right, with the last tap. */
enum class ExtrasNotice { Offline, Failed, WeekOver, Questions, OnList }

internal fun FloveError.notice(): ExtrasNotice =
    when (this) {
        FloveError.Network -> ExtrasNotice.Offline
        FloveError.Expired -> ExtrasNotice.WeekOver
        else -> ExtrasNotice.Failed
    }

/** The content is English and names the other as `{partner}` (D-G13). */
internal fun String.named(partner: String): String = replace("{partner}", partner)

/** Runs [block] while the screen is on. */
@Composable
internal fun WhileOnScreen(
    key: Any,
    block: suspend () -> Unit,
) {
    val owner = LocalLifecycleOwner.current
    LaunchedEffect(key) { owner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) { block() } }
}

@Composable
internal fun BoxScope.ExtrasToast(
    notice: ExtrasNotice?,
    onShown: () -> Unit,
) {
    val toast = rememberFloveToastState()
    val text =
        when (notice) {
            ExtrasNotice.Offline -> stringResource(R.string.extras_n_offline)
            ExtrasNotice.Failed -> stringResource(R.string.extras_n_failed)
            ExtrasNotice.WeekOver -> stringResource(R.string.extras_n_week_over)
            ExtrasNotice.Questions -> stringResource(R.string.extras_n_questions)
            ExtrasNotice.OnList -> stringResource(R.string.extras_n_on_list)
            null -> ""
        }
    LaunchedEffect(notice) {
        if (notice != null) {
            toast.show(text)
            onShown()
        }
    }
    FloveToastHost(toast)
}

/** Nothing on this phone yet: the bones of a page, or the way to try again. */
@Composable
internal fun WithoutContent(
    title: String,
    failed: Boolean,
    onRetry: () -> Unit,
    onBack: () -> Unit,
) = GameFrame(title, "", onBack, centered = failed) {
    if (failed) {
        EmptyState(
            stringResource(R.string.extras_failed),
            stringResource(R.string.extras_failed_text),
            image = { SceneArt(Scene.Cloud, size = FloveTheme.sizes.sceneEmpty) },
            action = { FloveButton(stringResource(UiR.string.game_retry), onRetry) },
        )
    } else {
        SkeletonBox(Modifier.fillMaxWidth().height(FloveTheme.sizes.onThisDayHeight))
        repeat(2) { SkeletonBox(Modifier.fillMaxWidth().height(FloveTheme.sizes.letterEnvelope)) }
    }
}

@Composable
internal fun Headline(
    title: String,
    text: String,
    modifier: Modifier = Modifier,
) = Column(
    modifier.fillMaxWidth(),
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.spacedBy(FloveTheme.spacing.s2),
) {
    Text(
        title,
        Modifier.semantics { heading() },
        style = FloveTheme.type.gameTitle,
        color = FloveTheme.colors.text,
        textAlign = TextAlign.Center,
    )
    Text(text, style = FloveTheme.type.body, color = FloveTheme.colors.text2, textAlign = TextAlign.Center)
}
