package com.hypergrapher.flove.feature.devtools

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.hypergrapher.flove.core.designsystem.AnswerOption
import com.hypergrapher.flove.core.designsystem.AvatarPair
import com.hypergrapher.flove.core.designsystem.AvatarSize
import com.hypergrapher.flove.core.designsystem.AvatarTone
import com.hypergrapher.flove.core.designsystem.CardFoot
import com.hypergrapher.flove.core.designsystem.DeckCard
import com.hypergrapher.flove.core.designsystem.FloveIcons
import com.hypergrapher.flove.core.designsystem.FloveTheme
import com.hypergrapher.flove.core.designsystem.LakeCard
import com.hypergrapher.flove.core.designsystem.LakeView
import com.hypergrapher.flove.core.designsystem.QuestionDeck
import com.hypergrapher.flove.core.designsystem.StepAvatar
import com.hypergrapher.flove.core.designsystem.ThumbTile
import com.hypergrapher.flove.core.designsystem.TonePill
import com.hypergrapher.flove.core.designsystem.cardClick
import com.hypergrapher.flove.core.designsystem.color
import com.hypergrapher.flove.core.designsystem.icon
import com.hypergrapher.flove.core.model.QuestionKind

/** The daily questions: tap the first hand to answer one card after the other and watch it turn. */
@Composable
internal fun QuestionsGallery() {
    val kinds = QuestionKind.entries
    var step by remember { mutableIntStateOf(1) }
    LakeCard(Modifier.fillMaxWidth()) {
        QuestionDeck(
            kinds.mapIndexed { i, kind -> DeckCard(kind, mine = i < step, theirs = i < 2) },
            Modifier.align(Alignment.Center).cardClick({ step = (step + 1) % (kinds.size + 1) }),
        )
    }
    LakeCard(Modifier.fillMaxWidth(), view = LakeView.Horizon) {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            StepAvatar("Ada", AvatarTone.Me, 2, kinds.size, "2 of 4", size = AvatarSize.Md)
            QuestionDeck(kinds.map { DeckCard(it, mine = true, theirs = true) })
            StepAvatar("Deniz", AvatarTone.Partner, kinds.size, kinds.size, "4 of 4", size = AvatarSize.Md)
        }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(FloveTheme.spacing.s2)) {
        TonePill("Guess", QuestionKind.Guess.icon, QuestionKind.Guess.color)
        TonePill("Pick one", QuestionKind.PickOne.icon, QuestionKind.PickOne.color)
        TonePill("Write", QuestionKind.Write.icon, QuestionKind.Write.color)
    }
    var choice by remember { mutableIntStateOf(1) }
    listOf("A quiet island", "A food trip through Tokyo").forEachIndexed { i, text ->
        AnswerOption(text, i, choice == i, QuestionKind.PickOne.color, { choice = i })
    }
    var thumb by remember { mutableIntStateOf(0) }
    Row(horizontalArrangement = Arrangement.spacedBy(FloveTheme.spacing.s3)) {
        ThumbTile("Yes", FloveIcons.ThumbsUp, thumb == 0, QuestionKind.YesNo.color, { thumb = 0 })
        ThumbTile("No", FloveIcons.ThumbsDown, thumb == 1, QuestionKind.YesNo.color, { thumb = 1 })
    }
    CardFoot {
        AvatarPair("Ada", "Deniz", size = AvatarSize.Xs)
        Text("Both of you", style = FloveTheme.type.small, color = FloveTheme.colors.text2)
    }
}
