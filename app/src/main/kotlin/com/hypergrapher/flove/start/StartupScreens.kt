package com.hypergrapher.flove.start

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import com.hypergrapher.flove.R
import com.hypergrapher.flove.core.designsystem.EmptyState
import com.hypergrapher.flove.core.designsystem.FloveButton
import com.hypergrapher.flove.core.designsystem.FloveButtonVariant
import com.hypergrapher.flove.core.designsystem.FloveCard
import com.hypergrapher.flove.core.designsystem.FloveTheme
import com.hypergrapher.flove.core.designsystem.Scene
import com.hypergrapher.flove.core.designsystem.SceneArt

/** Shown when the build has no Supabase keys. Lists the missing value names, never any values. */
@Composable
fun BackendNotConfiguredScreen(
    missing: List<String>,
    modifier: Modifier = Modifier,
) {
    val spacing = FloveTheme.spacing
    Column(
        modifier =
            modifier
                .fillMaxSize()
                .background(FloveTheme.colors.bg)
                .statusBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = spacing.s5, vertical = spacing.s6),
        verticalArrangement = Arrangement.spacedBy(spacing.s4),
    ) {
        EmptyState(
            title = stringResource(R.string.backend_not_configured_title),
            body = stringResource(R.string.backend_not_configured_body),
            image = { SceneArt(Scene.Cloud, size = FloveTheme.sizes.sceneEmpty) },
        )
        FloveCard(modifier = Modifier.fillMaxWidth()) {
            Column(verticalArrangement = Arrangement.spacedBy(spacing.s1)) {
                Text(
                    text = stringResource(R.string.backend_not_configured_missing),
                    style = FloveTheme.type.label,
                    color = FloveTheme.colors.text2,
                )
                missing.forEach { name ->
                    Text(text = name, style = FloveTheme.type.body, color = FloveTheme.colors.text)
                }
            }
        }
    }
}

/** Signed in but nothing is known about this person yet, and the server cannot be reached. */
@Composable
fun LoadFailedScreen(
    onRetry: () -> Unit,
    onSignOut: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val spacing = FloveTheme.spacing
    Column(
        modifier =
            modifier
                .fillMaxSize()
                .background(FloveTheme.colors.bg)
                .statusBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = spacing.s5, vertical = spacing.s6),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(spacing.s3),
    ) {
        EmptyState(
            title = stringResource(R.string.load_failed_title),
            body = stringResource(R.string.load_failed_body),
            image = { SceneArt(Scene.Cloud, size = FloveTheme.sizes.sceneEmpty) },
            action = { FloveButton(stringResource(R.string.load_failed_retry), onRetry) },
        )
        FloveButton(stringResource(R.string.load_failed_sign_out), onSignOut, variant = FloveButtonVariant.Ghost)
    }
}
