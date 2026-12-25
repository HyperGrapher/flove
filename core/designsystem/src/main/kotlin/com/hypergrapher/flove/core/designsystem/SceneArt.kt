package com.hypergrapher.flove.core.designsystem

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.hypergrapher.flove.core.model.QuestionKind

/** The small scenes of the app: what a card or an empty page is about, as a picture. */
enum class Scene {
    /** Two question cards, one with a heart. Daily questions. */
    Questions,

    /** A crescent with a heart and stars. Tonight. */
    Moon,

    /** A glass jar with hearts in it. Appreciations. */
    Jar,

    /** A sealed envelope. Letters. */
    Envelope,

    /** The same envelope with its letter rising out. */
    EnvelopeOpen,

    /** A stack of instant photos. Memories. */
    Photos,

    /** A calendar leaf with a heart. */
    Calendar,

    /** Two hearts that hold on to each other. Pairing. */
    Hearts,

    /** The streak's flame. */
    Flame,

    /** A bell. Notifications. */
    Bell,

    /** Two speech bubbles. The feed. */
    Bubbles,

    /** A cloud that lost its line. No connection. */
    Cloud,

    /** A cup that warmth rises from. What fills your cup. */
    Cup,

    /** A picnic under a string of lights. Date ideas. */
    Picnic,

    /** A list that ticks itself off. The bucket list. */
    Checklist,

    /** A heart in a lifebuoy on calm water. The repair guide. */
    Lifebuoy,

    /** An open box that pages and hearts rise from. Taking your data along. */
    Chest,

    /** Two hearts on one thread that goes slack. Unpairing. */
    Parting,

    /** A heart balloon on its way up. Goodbye. */
    Balloon,

    /** A target with a heart in the middle. Guess what your partner would say. */
    Guess,

    /** Two doors of light, one chosen. Pick one. */
    PickOne,

    /** A yes and a no on a seesaw. */
    YesNo,

    /** A page and a pen that writes. */
    Write,

    /** A crown with a heart for a gem. Premium. */
    Crown,

    /** Two map pins leaning together, joined by a dotted heart. Location and places (M20). */
    Pins,

    /** A speech bubble that hums. Hum it (M21D). */
    Hum,

    /** A turning record with a question on its label. Guess the song (M21E). */
    Record,

    /** A cover above two faces, and a light that goes from one to the other. Who sent it? (M21E). */
    WhoSent,
}

/** The scene of a daily question's kind. */
val QuestionKind.scene: Scene
    get() =
        when (this) {
            QuestionKind.Guess -> Scene.Guess
            QuestionKind.PickOne -> Scene.PickOne
            QuestionKind.YesNo -> Scene.YesNo
            QuestionKind.Write -> Scene.Write
        }

internal const val SCENE_UNIT = 100f

/** Half a breath: every scene looks right in the middle of its movement, so that is how it stands still. */
private const val REST = 0.25f

/**
 * A [scene] drawn on one Canvas in a 100-unit square, in the manner of the games' `TypeMark`: dark glass with a lit
 * outline and one or two colours. It breathes slowly while it is on screen and stands still off screen, with [animate]
 * off and with the system's "remove animations". [fill] is how full the jar is, 0 to 1. Decorative: the text beside it
 * says what it is.
 */
@Composable
fun SceneArt(
    scene: Scene,
    modifier: Modifier = Modifier,
    size: Dp = 96.dp,
    animate: Boolean = true,
    fill: Float = 1f,
    phase: Float? = null,
) {
    var visible by remember { mutableStateOf(false) }
    val enabled = rememberAnimationsEnabled()
    val loop =
        rememberLoop(FloveMotion.SCENE, running = animate && visible && enabled && phase == null, rest = REST)
    val colors = FloveTheme.colors
    val ink = remember(colors) { SceneInk(colors) }
    Canvas(modifier.size(size).onVisible { visible = it }) {
        val at = phase ?: loop.floatValue
        val unit = this.size.minDimension / SCENE_UNIT
        scale(unit, unit, pivot = Offset.Zero) {
            drawScene(ink, scene, at, fill)
        }
    }
}

/** One moment of a scene, [at] 0 to 1, in the 100-unit square at the origin. */
internal fun DrawScope.drawScene(
    ink: SceneInk,
    scene: Scene,
    at: Float,
    fill: Float = 1f,
) = with(ink) {
    when (scene) {
        Scene.Questions -> questions(at)
        Scene.Moon -> moon(at)
        Scene.Jar -> jar(at, fill)
        Scene.Envelope -> envelope(at)
        Scene.EnvelopeOpen -> envelopeOpen(at)
        Scene.Photos -> photos(at)
        else -> moreScenes(scene, at)
    }
}
