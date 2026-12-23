package com.hypergrapher.flove.feature.settings

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import com.hypergrapher.flove.core.common.FloveError
import com.hypergrapher.flove.core.designsystem.FloveTheme
import com.hypergrapher.flove.core.designsystem.FloveTopBar
import com.hypergrapher.flove.core.designsystem.Scene
import com.hypergrapher.flove.core.designsystem.SceneArt
import com.hypergrapher.flove.core.designsystem.cardIn
import com.hypergrapher.flove.core.designsystem.isScrolledPastTopBarThreshold

/** The frame of every page here: a bar, a scrolling column and, when a page has one, its actions above the keyboard. */
@Composable
internal fun SettingsPage(
    title: String,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    actions: (@Composable ColumnScope.() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val spacing = FloveTheme.spacing
    val scroll = rememberScrollState()
    Column(modifier.fillMaxSize().background(FloveTheme.colors.bg).imePadding()) {
        FloveTopBar(title = title, onBack = onBack, scrolled = scroll.isScrolledPastTopBarThreshold())
        Column(
            Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(scroll)
                .padding(horizontal = spacing.screen)
                .then(if (actions == null) Modifier.navigationBarsPadding() else Modifier)
                .padding(bottom = spacing.s8),
            verticalArrangement = Arrangement.spacedBy(spacing.s3),
            content = content,
        )
        if (actions != null) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = spacing.screen, vertical = spacing.s3),
                verticalArrangement = Arrangement.spacedBy(spacing.s2),
                content = actions,
            )
        }
    }
}

/** The top of a page about one thing: its drawing, what it is, and a line about it. */
@Composable
internal fun PageIntro(
    scene: Scene,
    title: String,
    body: String,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier.fillMaxWidth().cardIn(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(FloveTheme.spacing.s2),
    ) {
        SceneArt(scene, size = FloveTheme.sizes.sceneEmpty)
        Text(title, style = FloveTheme.type.title, color = FloveTheme.colors.text, textAlign = TextAlign.Center)
        Text(body, style = FloveTheme.type.body, color = FloveTheme.colors.text2, textAlign = TextAlign.Center)
    }
}

@Composable
internal fun ErrorText(
    error: FloveError?,
    modifier: Modifier = Modifier,
    /** What a refusal means where it can happen; anywhere else it is just a failure. */
    @StringRes forbidden: Int = R.string.settings_error,
) {
    if (error == null) return
    Text(
        stringResource(if (error == FloveError.Forbidden) forbidden else errorText(error)),
        modifier.fillMaxWidth(),
        style = FloveTheme.type.small,
        color = FloveTheme.colors.error,
    )
}

private fun errorText(error: FloveError): Int =
    when (error) {
        FloveError.Network -> R.string.settings_error_network
        FloveError.InvalidCredentials -> R.string.delete_wrong_password
        FloveError.Unauthorized -> R.string.settings_error_signin
        FloveError.ReauthRequired -> R.string.delete_reauth_again
        FloveError.TooManyRequests -> R.string.settings_error_wait
        else -> R.string.settings_error
    }
