package com.hypergrapher.flove.core.designsystem

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle

/**
 * The top of the Us tab (14-us.html `.head`): both avatars, the two names with a gradient "&", and a line under them.
 * A rose glow sits at the top centre and a violet one at the right, behind everything.
 */
@Composable
fun CoupleHeader(
    myName: String,
    partnerName: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    myImage: AvatarImage? = null,
    partnerImage: AvatarImage? = null,
) {
    val c = FloveTheme.colors
    val names =
        buildAnnotatedString {
            append(myName)
            withStyle(SpanStyle(brush = FloveBrushes.love)) { append(" & ") }
            append(partnerName)
        }
    Column(
        modifier
            .fillMaxWidth()
            .glow(c.rose.copy(alpha = ROSE_GLOW_ALPHA), Offset(0.5f, 0f), GLOW_RADIUS_FRACTION)
            .glow(c.violet.copy(alpha = VIOLET_GLOW_ALPHA), Offset(0.9f, 0.3f), GLOW_RADIUS_FRACTION)
            .padding(horizontal = FloveTheme.spacing.screen, vertical = FloveTheme.spacing.s6),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(FloveTheme.spacing.s3),
    ) {
        AvatarPair(
            myInitial = myName.take(1),
            partnerInitial = partnerName.take(1),
            size = AvatarSize.Xl,
            myImage = myImage,
            partnerImage = partnerImage,
        )
        Text(names, style = FloveTheme.type.title, color = c.text, textAlign = TextAlign.Center)
        if (subtitle != null) {
            Text(subtitle, style = FloveTheme.type.small, color = c.text2, textAlign = TextAlign.Center)
        }
    }
}

/** A soft radial glow centred at [centreFraction] of the box (x and y from 0 to 1), [radiusFraction] of its width. */
private fun Modifier.glow(
    color: Color,
    centreFraction: Offset,
    radiusFraction: Float,
): Modifier =
    drawBehind {
        drawRect(
            brush =
                Brush.radialGradient(
                    colors = listOf(color, Color.Transparent),
                    center = Offset(size.width * centreFraction.x, size.height * centreFraction.y),
                    radius = size.width * radiusFraction,
                ),
        )
    }

private const val ROSE_GLOW_ALPHA = 0.28f
private const val VIOLET_GLOW_ALPHA = 0.25f
private const val GLOW_RADIUS_FRACTION = 0.7f
