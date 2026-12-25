package com.hypergrapher.flove.core.designsystem

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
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
 * Rose light falls from the top left and violet from the top right, under the status bar;
 * both are gone at the bottom edge.
 */
@Composable
fun CoupleHeader(
    myName: String,
    partnerName: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    myImage: AvatarImage? = null,
    partnerImage: AvatarImage? = null,
    /** Something small under the names, such as our song. */
    below: (@Composable () -> Unit)? = null,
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
            .background(Glow(c.rose.copy(alpha = ROSE_GLOW_ALPHA), 0.3f, 0f, 0.9f, 1f, end = 1f))
            .background(Glow(c.violet.copy(alpha = VIOLET_GLOW_ALPHA), 0.8f, 0f, 0.9f, 0.95f, end = 1f))
            .statusBarsPadding()
            // the settings cog has the first row to itself, so it never sits on an avatar
            .padding(horizontal = FloveTheme.spacing.screen)
            .padding(top = FloveTheme.spacing.s8 + FloveTheme.spacing.s5, bottom = FloveTheme.spacing.s6),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(FloveTheme.spacing.s3),
    ) {
        JoinedFaces(
            my = HeroPerson(myName, myImage),
            partner = HeroPerson(partnerName, partnerImage),
            modifier = Modifier.cardIn(0),
        )
        Text(names, Modifier.cardIn(1), style = FloveTheme.type.gameTitle, color = c.text, textAlign = TextAlign.Center)
        if (subtitle != null) {
            Text(
                subtitle,
                Modifier.cardIn(2),
                style = FloveTheme.type.small,
                color = c.text2,
                textAlign = TextAlign.Center,
            )
        }
        below?.let { Box(Modifier.cardIn(BELOW)) { it() } }
    }
}

private const val BELOW = 3
private const val ROSE_GLOW_ALPHA = 0.28f
private const val VIOLET_GLOW_ALPHA = 0.25f
