package com.hypergrapher.flove.feature.home

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.hypergrapher.flove.core.designsystem.FloveButton
import com.hypergrapher.flove.core.designsystem.FloveButtonVariant
import com.hypergrapher.flove.core.designsystem.FloveCard
import com.hypergrapher.flove.core.designsystem.FloveTheme

/** The short ask after pairing (docs/design/09-notifications.md section 5): says why, then asks once. */
@Composable
fun NotificationPromptCard(
    partnerName: String,
    onAllow: () -> Unit,
    onLater: () -> Unit,
    modifier: Modifier = Modifier,
    deniedForGood: Boolean = false,
) {
    val spacing = FloveTheme.spacing
    FloveCard(modifier.fillMaxWidth()) {
        Column(
            Modifier.padding(spacing.s4),
            verticalArrangement =
                androidx.compose.foundation.layout.Arrangement
                    .spacedBy(spacing.s2),
        ) {
            Text(
                stringResource(R.string.home_notif_prompt_title, partnerName),
                style = FloveTheme.type.label,
                color = FloveTheme.colors.text,
            )
            Text(
                stringResource(R.string.home_notif_prompt_body),
                style = FloveTheme.type.small,
                color = FloveTheme.colors.text2,
            )
            FloveButton(
                text =
                    stringResource(
                        if (deniedForGood) R.string.home_notif_prompt_open_settings else R.string.home_notif_prompt_allow,
                    ),
                onClick = onAllow,
                modifier = Modifier.fillMaxWidth(),
            )
            FloveButton(
                text = stringResource(R.string.home_notif_prompt_later),
                onClick = onLater,
                modifier = Modifier.fillMaxWidth(),
                variant = FloveButtonVariant.Ghost,
            )
        }
    }
}
