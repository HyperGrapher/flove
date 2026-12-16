package com.hypergrapher.flove.feature.auth

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.hypergrapher.flove.core.designsystem.FloveTheme
import com.hypergrapher.flove.core.designsystem.FloveTopBar

/**
 * Shared frame of the form screens: back arrow, scrolling content, and one action area pinned at the
 * bottom that rides above the keyboard (docs/design/04-screens.md section 2).
 */
@Composable
fun AuthScaffold(
    title: String,
    body: String?,
    onBack: (() -> Unit)?,
    modifier: Modifier = Modifier,
    bottom: @Composable ColumnScope.() -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    val spacing = FloveTheme.spacing
    Column(
        modifier
            .fillMaxSize()
            .background(FloveTheme.colors.bg)
            .statusBarsPadding()
            .imePadding(),
    ) {
        FloveTopBar(title = "", onBack = onBack)
        Column(
            Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = spacing.screen),
            verticalArrangement = Arrangement.spacedBy(spacing.s4),
        ) {
            Text(text = title, style = FloveTheme.type.title, color = FloveTheme.colors.text)
            if (body != null) Text(text = body, style = FloveTheme.type.body, color = FloveTheme.colors.text2)
            content()
        }
        Column(
            Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = spacing.screen, vertical = spacing.s4),
            verticalArrangement = Arrangement.spacedBy(spacing.s2),
        ) {
            bottom()
        }
    }
}
