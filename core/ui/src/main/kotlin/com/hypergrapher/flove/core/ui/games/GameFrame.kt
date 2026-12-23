package com.hypergrapher.flove.core.ui.games

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import com.hypergrapher.flove.core.designsystem.FloveTheme
import com.hypergrapher.flove.core.designsystem.games.GameTopBar
import com.hypergrapher.flove.core.ui.R
import kotlin.math.min

/**
 * The frame of a full-screen page of Explore: the bar, what scrolls, and the footer that stays above the keyboard.
 * [centered] puts short content in the middle of a tall phone.
 */
@Composable
fun GameFrame(
    title: String,
    subtitle: String,
    onClose: () -> Unit,
    footer: (@Composable ColumnScope.() -> Unit)? = null,
    centered: Boolean = false,
    comfortLabel: String? = null,
    onComfort: () -> Unit = {},
    top: (@Composable ColumnScope.() -> Unit)? = null,
    scroll: ScrollState = rememberScrollState(),
    /** There is art behind the page, so its content fades out itself instead of going under the page colour. */
    overArt: Boolean = false,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        GameTopBar(title, subtitle, stringResource(R.string.game_cd_close), onClose, Modifier, comfortLabel, onComfort)
        top?.let { Column(Modifier.padding(vertical = FloveTheme.spacing.s2), content = it) }
        BoxWithConstraints(
            Modifier.weight(1f).fillMaxWidth().then(if (overArt) Modifier.fadeOutBelow() else Modifier),
        ) {
            val room = maxHeight
            Column(
                Modifier
                    .fillMaxWidth()
                    .verticalScroll(scroll)
                    .heightIn(min = room)
                    .padding(horizontal = FloveTheme.spacing.screen)
                    .padding(top = FloveTheme.spacing.s2, bottom = FloveTheme.spacing.s5),
                verticalArrangement =
                    Arrangement.spacedBy(
                        FloveTheme.spacing.s3,
                        if (centered) Alignment.CenterVertically else Alignment.Top,
                    ),
                content = content,
            )
            // what scrolls on goes under a short fade, not into a hard cut (review M14 L10)
            if (overArt) return@BoxWithConstraints
            Box(
                Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .height(FloveTheme.spacing.s5)
                    .background(Brush.verticalGradient(listOf(Color.Transparent, FloveTheme.colors.bg))),
            )
        }
        footer?.let {
            Column(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = FloveTheme.spacing.screen)
                    .padding(top = FloveTheme.spacing.s2, bottom = FloveTheme.spacing.s4),
                verticalArrangement = Arrangement.spacedBy(FloveTheme.spacing.s2),
                content = it,
            )
        }
    }
}

@Composable
private fun Modifier.fadeOutBelow(): Modifier {
    val fade = FloveTheme.spacing.s5
    return graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }.drawWithContent {
        drawContent()
        drawRect(
            Brush.verticalGradient(
                listOf(Color.Black, Color.Transparent),
                startY = size.height - fade.toPx(),
                endY = size.height,
            ),
            blendMode = BlendMode.DstIn,
        )
    }
}
