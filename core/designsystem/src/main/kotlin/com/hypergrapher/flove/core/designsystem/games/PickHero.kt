package com.hypergrapher.flove.core.designsystem.games

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.hypergrapher.flove.core.designsystem.FloveBrushes
import com.hypergrapher.flove.core.designsystem.FloveIcons
import com.hypergrapher.flove.core.designsystem.FloveTheme
import com.hypergrapher.flove.core.designsystem.Glow
import com.hypergrapher.flove.core.designsystem.cardClick
import com.hypergrapher.flove.core.designsystem.cardIn
import com.hypergrapher.flove.core.designsystem.floveGlow
import com.hypergrapher.flove.core.designsystem.glowSurface
import com.hypergrapher.flove.core.designsystem.mix
import com.hypergrapher.flove.core.model.games.GameType

/** One of the decks in [PickHero]: "Quick laugh · 3 min". */
data class PickOption(
    val key: String,
    val type: GameType,
    val label: String,
    val title: String,
    val meta: String,
)

/** Nothing is waiting: the hero offers one quick and one deeper deck to choose between. */
@Composable
fun PickHero(
    eyebrow: String,
    title: String,
    options: List<PickOption>,
    onPick: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = FloveTheme.colors
    val shape = RoundedCornerShape(28.dp)
    Box(
        modifier
            .fillMaxWidth()
            .floveGlow(c.violet, shape, alpha = 0.3f)
            .clip(shape)
            .border(1.dp, c.violetLine, shape),
    ) {
        ArtBackground("explore-move", c.rose, Modifier.matchParentSize(), ArtScrim.Bottom, ArtGlow.Hero)
        Column(Modifier.padding(18.dp)) {
            Text(eyebrow.uppercase(), style = FloveTheme.type.eyebrow, color = GameColors.amberText)
            Text(title, Modifier.padding(top = 8.dp), style = FloveTheme.type.prompt, color = c.text)
            Row(
                Modifier.padding(top = 14.dp).fillMaxWidth().height(IntrinsicSize.Max),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                options.forEachIndexed { i, option ->
                    PickTile(option, { onPick(option.key) }, Modifier.weight(1f).fillMaxHeight().cardIn(i + 1))
                }
            }
        }
    }
}

@Composable
private fun PickTile(
    option: PickOption,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = FloveTheme.colors
    val color = option.type.color
    val shape = RoundedCornerShape(FloveTheme.radii.xl)
    Column(
        modifier
            .cardClick(onClick)
            .glowSurface(
                shape,
                c.bg.copy(alpha = 0.62f),
                color.copy(alpha = 0.4f),
                Glow(color.copy(alpha = 0.26f), 0.5f, 0f, 1.1f, 0.7f),
            ).padding(12.dp)
            .semantics(mergeDescendants = true) {},
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Column {
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { TypeMark(option.type, size = 64.dp) }
            Text(
                option.label.uppercase(),
                Modifier.padding(top = 8.dp),
                style = FloveTheme.type.tiny,
                color = color.mix(0.8f, Color.White),
            )
            Text(option.title, Modifier.padding(top = 2.dp), style = FloveTheme.type.cardTitle, color = c.text)
        }
        Row(
            Modifier.fillMaxWidth().padding(top = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(option.meta, style = FloveTheme.type.caption, color = c.text2)
            Box(
                Modifier.size(30.dp).background(FloveBrushes.love, CircleShape),
                contentAlignment = Alignment.Center,
            ) { Icon(FloveIcons.Play, null, Modifier.size(14.dp), tint = c.onAccent) }
        }
    }
}
