package com.hypergrapher.flove.core.designsystem

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import com.hypergrapher.flove.core.model.QuestionKind

/** Kind tones of the daily questions (04-screens.md): Guess violet, Pick one rose, Yes/No sky, Write pink. */
val QuestionKind.color: Color
    get() =
        when (this) {
            QuestionKind.Guess -> Color(0xFFA78BFA)
            QuestionKind.PickOne -> Color(0xFFE8457A)
            QuestionKind.YesNo -> Color(0xFF60A5FA)
            QuestionKind.Write -> Color(0xFFE879F9)
        }

val QuestionKind.icon: ImageVector
    get() =
        when (this) {
            QuestionKind.Guess -> FloveIcons.Target
            QuestionKind.PickOne -> FloveIcons.Gift
            QuestionKind.YesNo -> FloveIcons.ArrowLeftRight
            QuestionKind.Write -> FloveIcons.PenLine
        }
