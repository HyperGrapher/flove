package com.hypergrapher.flove.feature.games

import com.hypergrapher.flove.core.model.games.GameType
import com.hypergrapher.flove.core.model.games.GameValue
import com.hypergrapher.flove.core.model.games.RoundPrompt

/** What a round asks the app to open. */
data class RoundRoutes(
    val onClose: () -> Unit = {},
    /** Opens another round in place of this one. */
    val onRound: (roundId: String) -> Unit = {},
    val onHistory: (GameType?) -> Unit = {},
    val onPremium: () -> Unit = {},
    /** Plans a call with this title. */
    val onPlanCall: (title: String) -> Unit = {},
)

/** The taps inside a round. */
data class RoundActions(
    val onClose: () -> Unit = {},
    val onLeave: () -> Unit = {},
    val onRetry: () -> Unit = {},
    val onSheet: (RoundSheet) -> Unit = {},
    val onAnswer: (GameValue, goOn: Boolean) -> Unit = { _, _ -> },
    val onDraft: (promptId: String, String) -> Unit = { _, _ -> },
    val onShare: (promptId: String) -> Unit = {},
    val onNext: () -> Unit = {},
    val onPass: () -> Unit = {},
    val onBack: () -> Unit = {},
    val onFinish: () -> Unit = {},
    val onNudge: () -> Unit = {},
    val onFlip: (promptId: String) -> Unit = {},
    val onNextCard: () -> Unit = {},
    val onSkip: () -> Unit = {},
    val onReact: (promptId: String, String) -> Unit = { _, _ -> },
    val onThread: (promptId: String) -> Unit = {},
    val onKeepPrivate: (RoundPrompt, Boolean) -> Unit = { _, _ -> },
    val onPlayAgain: () -> Unit = {},
    val onHistory: () -> Unit = {},
    val onPlanCall: (String) -> Unit = {},
)
