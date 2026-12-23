package com.hypergrapher.flove.core.designsystem.widgets

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import com.hypergrapher.flove.core.designsystem.AvatarTone
import com.hypergrapher.flove.core.designsystem.Scene

/** A person on a widget: the photo when the phone has it, otherwise the initial. */
@Immutable
data class FacePerson(
    val initial: String,
    val tone: AvatarTone,
    val photo: ImageBitmap? = null,
)

/** One of today's questions as a small card: a dot per person, and a heart once both have answered. */
@Immutable
data class FaceCard(
    val mine: Boolean,
    val theirs: Boolean,
)

/** What the round heart on the feeling widget is doing. */
enum class HeartState { Ready, Sending, Sent, Failed }

/**
 * What a home-screen widget shows, with every text already resolved (M18). The drawing is in [WidgetInk]; the same
 * drawing fills the launcher's widget (as bitmaps) and the previews in the app.
 */
@Immutable
sealed interface WidgetFace {
    /** Everything the widget says, for a screen reader. */
    val spoken: String

    /** Days together, 2 x 2. */
    @Immutable
    data class Days(
        override val spoken: String,
        val cap: String,
        val number: String,
        val unit: String,
        val since: String,
        val me: FacePerson,
        val partner: FacePerson,
    ) : WidgetFace

    /** The next time together, 2 x 2: [big] is a number or a word ("Today"). */
    @Immutable
    data class Countdown(
        override val spoken: String,
        val cap: String,
        val big: String,
        val line: String,
        val detail: String? = null,
        val scene: Scene = Scene.Questions,
        /** The day is here: the art gets its light. */
        val today: Boolean = false,
    ) : WidgetFace {
        val isNumber: Boolean get() = big.none { it.isLetter() }
    }

    /** The partner's feeling and the heart, 4 x 1. */
    @Immutable
    data class Feeling(
        override val spoken: String,
        val cap: String,
        val title: String,
        /** The whole thing in one line, for a widget too low for three. */
        val short: String,
        val detail: String?,
        val partner: FacePerson,
        val icon: ImageVector?,
        val heart: HeartState = HeartState.Ready,
        /** A heart from the partner has just arrived. */
        val received: Boolean = false,
    ) : WidgetFace

    /** Today's questions, 4 x 1. */
    @Immutable
    data class Questions(
        override val spoken: String,
        val cap: String,
        val title: String,
        val detail: String?,
        val cards: List<FaceCard>,
        /** The partner is done and waits for me. */
        val waiting: Boolean = false,
    ) : WidgetFace

    /** Signed out, without a partner, or nothing to show yet: what to do about it. Any size. */
    @Immutable
    data class Invite(
        override val spoken: String,
        val title: String,
        val line: String,
        val scene: Scene,
    ) : WidgetFace
}
