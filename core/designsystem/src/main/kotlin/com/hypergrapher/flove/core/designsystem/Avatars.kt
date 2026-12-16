package com.hypergrapher.flove.core.designsystem

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

enum class AvatarSize(
    val size: Dp,
    internal val text: TextUnit,
    internal val dot: Dp,
) {
    Xs(24.dp, 10.sp, 6.dp),
    Sm(32.dp, 13.sp, 8.dp),
    Md(40.dp, 16.sp, 10.dp),
    Lg(56.dp, 22.sp, 12.dp),
    Xl(76.dp, 30.sp, 14.dp),
}

enum class AvatarTone { Me, Partner }

/**
 * Round avatar with a 2 dp white-16% border. Without a photo it shows the initial on a violet gradient for
 * "me" and a rose gradient for the partner. [online] adds a mint dot.
 */
@Composable
fun Avatar(
    initial: String,
    modifier: Modifier = Modifier,
    size: AvatarSize = AvatarSize.Md,
    tone: AvatarTone = AvatarTone.Me,
    online: Boolean = false,
) {
    val c = FloveTheme.colors
    Box(modifier.size(size.size)) {
        Box(
            modifier =
                Modifier
                    .size(size.size)
                    .clip(CircleShape)
                    .background(if (tone == AvatarTone.Me) FloveBrushes.avatarMe else FloveBrushes.avatarPartner)
                    .border(2.dp, Color.White.copy(alpha = 0.16f), CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = initial.take(1).uppercase(),
                style = FloveTheme.type.label.copy(fontSize = size.text, fontWeight = FontWeight.ExtraBold),
                color = c.onAccent,
            )
        }
        if (online) {
            Box(
                Modifier
                    .size(size.dot)
                    .align(Alignment.BottomEnd)
                    .background(c.mint, CircleShape)
                    .border(2.dp, c.bg, CircleShape),
            )
        }
    }
}

/** Two overlapping avatars (me, partner). */
@Composable
fun AvatarPair(
    myInitial: String,
    partnerInitial: String,
    modifier: Modifier = Modifier,
    size: AvatarSize = AvatarSize.Md,
) {
    Row(modifier) {
        Avatar(myInitial, size = size, tone = AvatarTone.Me)
        Avatar(partnerInitial, modifier = Modifier.offset(x = -(size.size / 4)), size = size, tone = AvatarTone.Partner)
    }
}
