package com.hypergrapher.flove.core.designsystem

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

private const val SONG_PRESSED = 0.985f

/**
 * One song: its cover, who sent it when, title, artist and the service (mockup `.song`). [edge] is the stripe that says
 * whose it is: rose from the partner, violet from me. [bare] leaves the box away inside a card that is about this song.
 */
@Composable
fun SongRow(
    art: SongArt,
    title: String,
    modifier: Modifier = Modifier,
    artist: String? = null,
    source: String? = null,
    by: String? = null,
    face: (@Composable () -> Unit)? = null,
    edge: Color? = null,
    bare: Boolean = false,
    coverSize: Dp = 56.dp,
    onClick: (() -> Unit)? = null,
    end: (@Composable () -> Unit)? = null,
) {
    val c = FloveTheme.colors
    val shape = RoundedCornerShape(FloveTheme.radii.xl)
    val interaction = remember { MutableInteractionSource() }
    Row(
        modifier
            .fillMaxWidth()
            .then(if (onClick != null) Modifier.pressScale(interaction, SONG_PRESSED) else Modifier)
            .then(
                if (bare) {
                    Modifier
                } else {
                    Modifier
                        .clip(shape)
                        .background(Color.White.copy(alpha = 0.04f))
                        .border(1.dp, c.line, shape)
                        .then(if (edge != null) Modifier.lightEdge(edge) else Modifier)
                },
            ).then(
                if (onClick != null) {
                    Modifier.clickable(interaction, indication = null, role = Role.Button, onClick = onClick)
                } else {
                    Modifier
                },
            ).then(if (bare) Modifier else Modifier.padding(horizontal = 14.dp, vertical = 10.dp)),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(FloveTheme.spacing.s3),
    ) {
        SongCover(art, size = coverSize)
        Column(Modifier.weight(1f)) {
            if (by != null) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    face?.invoke()
                    Line(by, c.text2)
                }
            }
            Text(
                title,
                style = FloveTheme.type.label.copy(fontWeight = FontWeight.Bold),
                color = c.text,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (artist != null) {
                Text(
                    artist,
                    style = FloveTheme.type.small,
                    color = c.text2,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (source != null) Line(source, c.text3)
        }
        end?.invoke()
    }
}

@Composable
private fun Line(
    text: String,
    color: Color,
) = Text(text, style = FloveTheme.type.caption, color = color, maxLines = 1, overflow = TextOverflow.Ellipsis)
