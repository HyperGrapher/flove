package com.hypergrapher.flove.core.premium

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import com.hypergrapher.flove.core.designsystem.FloveButton
import com.hypergrapher.flove.core.designsystem.FloveButtonSize
import com.hypergrapher.flove.core.designsystem.FloveButtonVariant
import com.hypergrapher.flove.core.designsystem.FloveCard
import com.hypergrapher.flove.core.designsystem.FloveIcons
import com.hypergrapher.flove.core.designsystem.FlovePill
import com.hypergrapher.flove.core.designsystem.FlovePillTone
import com.hypergrapher.flove.core.designsystem.FloveTheme
import com.hypergrapher.flove.core.model.PremiumState

/**
 * Shows [content] for premium couples; everybody else sees a small locked teaser that opens the Premium screen with
 * [feature] highlighted. Premium things are shown, not hidden (docs/design/07-premium.md 4). The server enforces the
 * rule either way; this only decides what to draw.
 */
@Composable
fun PremiumGate(
    state: PremiumState,
    feature: PremiumFeature,
    onOpenPremium: (PremiumFeature) -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    if (state.isPremium) {
        content()
    } else {
        PremiumTeaser(feature = feature, onOpenPremium = { onOpenPremium(feature) }, modifier = modifier)
    }
}

/** The locked card: "Premium" pill, what the feature is, and one button to the Premium screen. */
@Composable
fun PremiumTeaser(
    feature: PremiumFeature,
    onOpenPremium: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val spacing = FloveTheme.spacing
    FloveCard(modifier.fillMaxWidth()) {
        Column(
            Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(spacing.s3),
        ) {
            FlovePill(
                text = stringResource(R.string.premium_pill),
                tone = FlovePillTone.Premium,
                icon = FloveIcons.Crown,
            )
            Text(
                stringResource(feature.title),
                style = FloveTheme.type.heading,
                color = FloveTheme.colors.text,
                textAlign = TextAlign.Center,
            )
            Text(
                stringResource(feature.body),
                style = FloveTheme.type.body,
                color = FloveTheme.colors.text2,
                textAlign = TextAlign.Center,
            )
            FloveButton(
                text = stringResource(R.string.premium_see),
                onClick = onOpenPremium,
                variant = FloveButtonVariant.Premium,
                size = FloveButtonSize.Small,
            )
        }
    }
}
