package com.hypergrapher.flove.feature.music

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.hypergrapher.flove.core.designsystem.FloveTheme
import com.hypergrapher.flove.core.designsystem.color
import com.hypergrapher.flove.core.model.ActivityType

private const val FILL = 0.16f
private const val LINE = 0.32f

/** Numbered steps, each with what to do and what happens. */
@Composable
internal fun SheetSteps(
    steps: List<Pair<String, String>>,
    modifier: Modifier = Modifier,
) {
    val c = FloveTheme.colors
    val green = ActivityType.Music.color
    val shape = RoundedCornerShape(FloveTheme.radii.md)
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(FloveTheme.spacing.s4)) {
        steps.forEachIndexed { i, (title, text) ->
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(FloveTheme.spacing.s4),
            ) {
                Box(
                    Modifier
                        .size(FloveTheme.spacing.s10)
                        .background(green.copy(alpha = FILL), shape)
                        .border(1.dp, green.copy(alpha = LINE), shape),
                    contentAlignment = Alignment.Center,
                ) {
                    Text("${i + 1}", style = FloveTheme.type.section, color = green)
                }
                Column(Modifier.weight(1f)) {
                    Text(title, style = FloveTheme.type.label.copy(fontWeight = FontWeight.ExtraBold), color = c.text)
                    Text(text, style = FloveTheme.type.small, color = c.text2)
                }
            }
        }
    }
}
