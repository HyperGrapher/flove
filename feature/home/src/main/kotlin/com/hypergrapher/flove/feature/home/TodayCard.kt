package com.hypergrapher.flove.feature.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.hypergrapher.flove.core.designsystem.CardAsset
import com.hypergrapher.flove.core.designsystem.Dot
import com.hypergrapher.flove.core.designsystem.DotTone
import com.hypergrapher.flove.core.designsystem.FloveButton
import com.hypergrapher.flove.core.designsystem.FloveButtonSize
import com.hypergrapher.flove.core.designsystem.FloveButtonVariant
import com.hypergrapher.flove.core.designsystem.FloveCard
import com.hypergrapher.flove.core.designsystem.FloveTheme
import com.hypergrapher.flove.core.model.TodayCardState

/** Home's "Today's questions" card: progress dots for both of you, and one button that follows the state. */
@Composable
internal fun TodayCard(
    today: TodayCardUi?,
    partnerName: String,
    onOpen: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val spacing = FloveTheme.spacing
    val colors = FloveTheme.colors
    FloveCard(modifier.fillMaxWidth(), onClick = onOpen, asset = { CardAsset(index = 1) }) {
        Column(
            Modifier.padding(end = spacing.s10 + spacing.s10),
            verticalArrangement = Arrangement.spacedBy(spacing.s3),
        ) {
            Text(stringResource(R.string.today_card_title), style = FloveTheme.type.section, color = colors.text)
            if (today == null) {
                Text(stringResource(R.string.today_card_loading), style = FloveTheme.type.small, color = colors.text2)
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(spacing.s2)) {
                    DotRow(stringResource(R.string.today_card_you), today.myCount, today.total)
                    DotRow(partnerName, today.partnerCount, today.total)
                }
                val (label, variant) = cardAction(today.state, partnerName)
                FloveButton(label, onOpen, variant = variant, size = FloveButtonSize.Small)
            }
        }
    }
}

@Composable
private fun cardAction(
    state: TodayCardState,
    partnerName: String,
): Pair<String, FloveButtonVariant> =
    when (state) {
        TodayCardState.Start -> {
            stringResource(R.string.today_card_start) to FloveButtonVariant.Primary
        }

        is TodayCardState.Continue -> {
            stringResource(R.string.today_card_continue, state.answered, state.total) to
                FloveButtonVariant.Primary
        }

        TodayCardState.SeeAnswers -> {
            stringResource(R.string.today_card_see_answers) to FloveButtonVariant.Tonal
        }

        TodayCardState.WaitingForPartner -> {
            stringResource(R.string.today_card_waiting, partnerName) to
                FloveButtonVariant.Ghost
        }
    }

@Composable
private fun DotRow(
    name: String,
    done: Int,
    total: Int,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(FloveTheme.spacing.s1),
    ) {
        repeat(total) { index -> Dot(tone = if (index < done) DotTone.Mint else DotTone.Dim) }
        Text(
            name,
            style = FloveTheme.type.caption,
            color = FloveTheme.colors.text2,
            modifier = Modifier.padding(start = FloveTheme.spacing.s2),
        )
    }
}
