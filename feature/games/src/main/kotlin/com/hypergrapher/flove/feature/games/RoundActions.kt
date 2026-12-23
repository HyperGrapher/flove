package com.hypergrapher.flove.feature.games

import com.hypergrapher.flove.core.model.games.BucketWish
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
    /** Plans something of ours, a shared wish for example. */
    val onPlan: (title: String) -> Unit = {},
    /** The calm guide, from the kind note of a hard check-up. */
    val onRepairGuide: () -> Unit = {},
)

/** The taps inside a round. */
data class RoundActions(
    val onClose: () -> Unit = {},
    val onLeave: () -> Unit = {},
    val onRetry: () -> Unit = {},
    val onSheet: (RoundSheet) -> Unit = {},
    val onAnswer: (GameValue, goOn: Boolean) -> Unit = { _, _ -> },
    /** One of the top three: the first tap picks it, another takes it back. */
    val onRank: (promptId: String, key: String) -> Unit = { _, _ -> },
    val onRate: (promptId: String, Int) -> Unit = { _, _ -> },
    val onPassRest: () -> Unit = {},
    val onStage: () -> Unit = {},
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
    val onPlanWish: (String) -> Unit = {},
    val onBucket: (BucketWish) -> Unit = {},
    val onRepairGuide: () -> Unit = {},
    val onPremium: () -> Unit = {},
    val onPauseWord: (String) -> Unit = {},
)
