package com.hypergrapher.flove.core.designsystem.games

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.hypergrapher.flove.core.designsystem.AvatarSize
import com.hypergrapher.flove.core.designsystem.FloveIcons
import com.hypergrapher.flove.core.designsystem.FloveTheme

/** Me or my partner, as two large faces (mockup `who`): the chosen one gets a ring in [color], the other steps back. */
@Composable
fun FacePicker(
    faces: CoupleFaces,
    meLabel: String,
    partnerLabel: String,
    /** [WHO_ME], [WHO_PARTNER] or nobody yet. */
    selected: String?,
    onSelect: (String) -> Unit,
    color: Color,
    modifier: Modifier = Modifier,
) = Row(modifier.selectableGroup(), horizontalArrangement = Arrangement.spacedBy(FloveTheme.spacing.s6)) {
    listOf(WHO_ME to meLabel, WHO_PARTNER to partnerLabel).forEach { (key, label) ->
        val chosen by springTo(if (selected == key) 1f else 0f, "face")
        val back by animateFloatAsState(if (selected != null && selected != key) 1f else 0f, label = "faceBack")
        Column(
            Modifier.option(selected == key, enabled = true) { onSelect(key) },
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(FloveTheme.spacing.s4),
        ) {
            Box(
                Modifier
                    .drawBehind {
                        // the ring closes in from outside
                        val r = size.minDimension / 2 + (14.dp - 9.dp * chosen).toPx()
                        val alpha = chosen.coerceIn(0f, 1f)
                        drawCircle(color.copy(alpha = 0.2f * alpha), r + 5.dp.toPx())
                        drawCircle(color.copy(alpha = alpha), r, style = Stroke(3.dp.toPx()))
                    }.graphicsLayer {
                        alpha = 1f - 0.5f * back
                        scaleX = 1f - 0.05f * back
                        scaleY = scaleX
                    },
            ) {
                if (key == WHO_ME) MyFace(faces, AvatarSize.Xl) else PartnerFace(faces, AvatarSize.Xl)
            }
            Text(
                label,
                style = FloveTheme.type.small,
                color = if (back > 0.5f) FloveTheme.colors.text2 else FloveTheme.colors.text,
            )
        }
    }
}

/** A small face that was right (a check that pops in) or wasn't (it steps back). [spoken] says it in words. */
@Composable
fun FaceResult(
    faces: CoupleFaces,
    mine: Boolean,
    right: Boolean,
    spoken: String,
    modifier: Modifier = Modifier,
) {
    val c = FloveTheme.colors
    val pop by animateFloatAsState(
        if (right) 1f else 0f,
        spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessLow),
        label = "right",
    )
    Box(modifier.padding(end = 3.dp).semantics { contentDescription = spoken }) {
        Box(Modifier.graphicsLayer { alpha = if (right) 1f else 0.4f }) {
            if (mine) MyFace(faces, AvatarSize.Sm) else PartnerFace(faces, AvatarSize.Sm)
        }
        if (right) {
            Box(
                Modifier
                    .align(Alignment.BottomEnd)
                    .offset(x = 4.dp, y = 3.dp)
                    .graphicsLayer {
                        scaleX = pop
                        scaleY = pop
                    }.size(16.dp)
                    .background(c.mint, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(FloveIcons.Check, null, Modifier.size(11.dp), tint = c.bg)
            }
        }
    }
}
