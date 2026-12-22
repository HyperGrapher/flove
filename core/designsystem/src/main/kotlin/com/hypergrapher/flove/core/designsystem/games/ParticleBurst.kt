package com.hypergrapher.flove.core.designsystem.games

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.unit.dp
import com.hypergrapher.flove.core.designsystem.over
import com.hypergrapher.flove.core.designsystem.rememberAnimationsEnabled
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/** The three celebrations of docs/design/13-explore-games.md §11; [count] is the most a slow phone should draw. */
enum class ParticleKind(
    internal val count: Int,
    internal val duration: Int,
    internal val colors: List<Color>,
) {
    /** A match, a shared yes. */
    Hearts(26, GameMotion.HEARTS, listOf(Color(0xFFE8457A), Color(0xFFFF9BBE), Color(0xFFC04BC0), Color(0xFF8B5CF6))),

    /** A miss: "Now you know". */
    Stars(13, GameMotion.STARS, listOf(Color(0xFFA78BFA), Color(0xFFD6C8FF), Color(0xFF8B5CF6))),

    /** The results. */
    Confetti(
        34,
        GameMotion.CONFETTI,
        listOf(Color(0xFFE8457A), Color(0xFF8B5CF6), Color(0xFFFBBF24), Color(0xFF34D399), Color(0xFFF472B6)),
    ),
}

private class Particle(
    val color: Color,
    val angle: Double,
    val distance: Float,
    val size: Float,
    val turn: Float,
    val delay: Float,
)

/**
 * A one-off burst over its whole area, from [origin] (fractions of the area), each time [trigger] grows. One Canvas,
 * nothing composed or drawn outside the burst, and nothing at all with "remove animations". [frame] pins one moment
 * for the gallery and tests.
 */
@Composable
fun ParticleBurst(
    kind: ParticleKind,
    trigger: Int,
    modifier: Modifier = Modifier,
    origin: Offset = Offset(0.5f, 0.45f),
    startDelayMillis: Long = 0,
    frame: Float? = null,
) {
    val progress = remember { Animatable(1f) }
    val enabled = rememberAnimationsEnabled()
    LaunchedEffect(trigger, kind) {
        if (enabled && trigger > 0 && frame == null) {
            delay(startDelayMillis)
            progress.snapTo(0f)
            progress.animateTo(1f, tween(kind.duration, easing = LinearEasing))
        }
    }
    val particles = remember(kind, trigger) { particles(kind, Random(trigger * SEED + kind.ordinal)) }
    val shapes = remember { MarkShapes() }
    Canvas(modifier.fillMaxSize()) {
        val at = frame ?: progress.value
        if (at >= 1f) return@Canvas
        particles.forEach { particle ->
            val t = ((at - particle.delay) / (1f - particle.delay)).coerceIn(0f, 1f)
            if (t <= 0f) return@forEach
            val eased = GameMotion.particle.transform(t)
            val far = particle.distance.dp.toPx() * eased
            // Confetti falls a little at the end; hearts and stars keep rising.
            val fall = if (kind == ParticleKind.Confetti) FALL.dp.toPx() * t * t else -RISE.dp.toPx() * eased
            val x = size.width * origin.x + (cos(particle.angle) * far).toFloat()
            val y = size.height * origin.y + (sin(particle.angle) * far).toFloat() + fall
            val alpha = if (t < FADE_FROM) 1f else 1f - (t - FADE_FROM) / (1f - FADE_FROM)
            val grow = (0.4f + 0.6f * eased) * particle.size * density
            translate(x, y) {
                rotate(particle.turn * eased, Offset.Zero) {
                    when (kind) {
                        ParticleKind.Hearts -> {
                            scale(grow, grow, Offset.Zero) {
                                translate(-8f, -7f) { drawPath(shapes.heart, particle.color, alpha) }
                            }
                        }

                        ParticleKind.Stars -> {
                            scale(grow, grow, Offset.Zero) {
                                translate(-10f, -10f) { drawPath(shapes.star, particle.color, alpha) }
                            }
                        }

                        ParticleKind.Confetti -> {
                            // A thin side while it turns makes the piece flutter.
                            val flutter = 0.35f + 0.65f * kotlin.math.abs(cos(t * PI * 3 + particle.angle)).toFloat()
                            val w = 9f * grow
                            val h = 6f * grow * flutter
                            drawRoundRect(
                                particle.color,
                                Offset(-w / 2, -h / 2),
                                Size(w, h),
                                CornerRadius(2f * grow),
                                alpha = alpha,
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun particles(
    kind: ParticleKind,
    random: Random,
): List<Particle> =
    List(kind.count) { i ->
        Particle(
            color = kind.colors[i % kind.colors.size],
            angle = 2 * PI * (i + random.nextDouble()) / kind.count,
            distance = 60f + random.nextFloat() * if (kind == ParticleKind.Confetti) 150f else 110f,
            size = 0.6f + random.nextFloat() * 0.8f,
            turn = (random.nextFloat() - 0.5f) * if (kind == ParticleKind.Confetti) 720f else 90f,
            delay = random.nextFloat() * 0.12f,
        )
    }

private const val SEED = 31
private const val FALL = 90
private const val RISE = 24
private const val FADE_FROM = 0.7f
