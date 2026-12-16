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
import com.hypergrapher.flove.core.designsystem.FloveCard
import com.hypergrapher.flove.core.designsystem.FloveIcons
import com.hypergrapher.flove.core.designsystem.FloveTheme
import com.hypergrapher.flove.core.designsystem.IconTile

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
            image = { IconTile(icon = FloveIcons.Settings) },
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

/** Temporary until M03 adds sign-in. */
@Composable
fun SignInSoonScreen(modifier: Modifier = Modifier) {
    val spacing = FloveTheme.spacing
    Column(
        modifier =
            modifier
                .fillMaxSize()
                .background(FloveTheme.colors.bg)
                .statusBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = spacing.s5, vertical = spacing.s8),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(spacing.s2),
    ) {
        Text(
            text = stringResource(R.string.sign_in_soon_title),
            style = FloveTheme.type.title,
            color = FloveTheme.colors.text,
            textAlign = TextAlign.Center,
        )
        Text(
            text = stringResource(R.string.sign_in_soon_body),
            style = FloveTheme.type.body,
            color = FloveTheme.colors.text2,
            textAlign = TextAlign.Center,
        )
    }
}
