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
import com.hypergrapher.flove.core.designsystem.AvatarTone
import com.hypergrapher.flove.core.designsystem.Dot
import com.hypergrapher.flove.core.designsystem.DotTone
import com.hypergrapher.flove.core.designsystem.FaceSteps
import com.hypergrapher.flove.core.designsystem.FloveButton
import com.hypergrapher.flove.core.designsystem.FloveButtonSize
import com.hypergrapher.flove.core.designsystem.FloveButtonVariant
import com.hypergrapher.flove.core.designsystem.FloveCard
import com.hypergrapher.flove.core.designsystem.FloveCardVariant
import com.hypergrapher.flove.core.designsystem.FloveTheme
import com.hypergrapher.flove.core.designsystem.LocalWindowClass
import com.hypergrapher.flove.core.designsystem.Scene
import com.hypergrapher.flove.core.designsystem.SceneArt
import com.hypergrapher.flove.core.designsystem.toAvatarImage
import com.hypergrapher.flove.core.model.TodayCardState

/** Home's "Today's questions" card: how far each of us is, and one button that follows the state. */
@Composable
internal fun TodayCard(
    state: HomeUiState,
    onOpen: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val spacing = FloveTheme.spacing
    val colors = FloveTheme.colors
    val today = state.today
    val scene = if (LocalWindowClass.current.compact) FloveTheme.sizes.sceneSmall else FloveTheme.sizes.sceneCard
    FloveCard(
        modifier.fillMaxWidth(),
        variant = FloveCardVariant.Violet,
        onClick = onOpen,
        art = "home-today",
        scene = { SceneArt(Scene.Questions, size = scene) },
    ) {
        Column(
            Modifier.padding(end = scene + spacing.s2),
            verticalArrangement = Arrangement.spacedBy(spacing.s3),
        ) {
            Text(stringResource(R.string.today_card_title), style = FloveTheme.type.cardTitle, color = colors.text)
            if (today == null) {
                Text(stringResource(R.string.today_card_loading), style = FloveTheme.type.small, color = colors.text2)
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(spacing.s2)) {
                    FaceSteps(
                        stringResource(R.string.today_card_you),
                        AvatarTone.Me,
                        today.myCount,
                        today.total,
                        initial = state.myName,
                        image = state.myAvatar.toAvatarImage(),
                    )
                    FaceSteps(
                        state.partnerName,
                        AvatarTone.Partner,
                        today.partnerCount,
                        today.total,
                        image = state.partnerAvatar.toAvatarImage(),
                    )
                }
                val (label, variant) = cardAction(today.state, state.partnerName)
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
                FloveButtonVariant.Tonal
        }
    }
