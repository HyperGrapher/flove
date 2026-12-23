package com.hypergrapher.flove.core.designsystem.games

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.hypergrapher.flove.core.designsystem.AvatarSize
import com.hypergrapher.flove.core.designsystem.FloveIcons
import com.hypergrapher.flove.core.designsystem.FloveTheme
import com.hypergrapher.flove.core.designsystem.Glow
import com.hypergrapher.flove.core.designsystem.HeartFilled
import com.hypergrapher.flove.core.designsystem.cardIn
import com.hypergrapher.flove.core.designsystem.glowSurface
import com.hypergrapher.flove.core.designsystem.style

// The weekly check-in side by side (mockup `m16-check-in.html`).

/** How both of us rated something, heart by heart: mine violet-framed on the left, the partner's on the right. */
@Composable
fun HeartsSideBySide(
    mine: Int?,
    partner: Int?,
    myName: String,
    partnerName: String,
    faces: CoupleFaces,
    modifier: Modifier = Modifier,
    description: (name: String, value: Int?) -> String,
) = Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
    val half = Modifier.weight(1f)
    HeartsBox(mine, myName, FloveTheme.colors.violet2, description(myName, mine), half) { MyFace(faces, AvatarSize.Xs) }
    HeartsBox(partner, partnerName, FloveTheme.colors.rose, description(partnerName, partner), half) {
        PartnerFace(faces, AvatarSize.Xs)
    }
}

@Composable
private fun HeartsBox(
    value: Int?,
    name: String,
    color: Color,
    description: String,
    modifier: Modifier,
    face: @Composable () -> Unit,
) = Column(
    modifier
        .background(color.copy(alpha = 0.09f), RoundedCornerShape(16.dp))
        .border(1.dp, color.copy(alpha = 0.28f), RoundedCornerShape(16.dp))
        .clearAndSetSemantics { contentDescription = description }
        .padding(12.dp),
    verticalArrangement = Arrangement.spacedBy(8.dp),
) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        face()
        Text(name, style = FloveTheme.type.pill, color = FloveTheme.colors.text, maxLines = 1)
    }
    Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
        for (step in 1..5) {
            val on = value != null && step <= value
            // the hearts come one after the other, so the eye counts them
            Icon(
                if (on) FloveIcons.HeartFilled else FloveIcons.Heart,
                null,
                Modifier.size(17.dp).then(if (on) Modifier.cardIn(step + 2) else Modifier),
                tint = if (on) FloveTheme.colors.rose else FloveTheme.colors.text3.copy(alpha = 0.6f),
            )
        }
    }
}

/** What both of us wrote, one under the other so long answers stay readable. A missing one says so in [none]. */
@Composable
fun WordsSideBySide(
    mine: String?,
    partner: String?,
    myName: String,
    partnerName: String,
    none: String,
    modifier: Modifier = Modifier,
) = Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
    AnswerBubble(mine ?: none, myName, mine = true)
    AnswerBubble(partner ?: none, partnerName, mine = false, index = 1)
}

/** One question of the check-in: its card while answering and, with both answers in it, side by side. */
@Composable
fun CheckInQuestionCard(
    eyebrow: String,
    question: String,
    modifier: Modifier = Modifier,
    color: Color = FloveTheme.colors.mint,
    icon: ImageVector? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val c = FloveTheme.colors
    Column(
        modifier
            .fillMaxWidth()
            .glowSurface(
                RoundedCornerShape(FloveTheme.radii.cardLarge),
                c.card,
                color.copy(alpha = 0.3f),
                Glow(color.copy(alpha = 0.18f), 1f, 0f, 1.1f, 0.8f),
            ).padding(FloveTheme.spacing.s4),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (icon != null) Icon(icon, null, Modifier.size(15.dp), tint = color)
            Text(eyebrow.uppercase(), style = FloveTheme.type.eyebrow, color = color)
        }
        Text(question, Modifier.semantics { heading() }, style = FloveTheme.type.option, color = c.text)
        content()
    }
}
