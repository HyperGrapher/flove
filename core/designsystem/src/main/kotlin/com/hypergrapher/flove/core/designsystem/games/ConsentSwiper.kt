package com.hypergrapher.flove.core.designsystem.games

import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.hypergrapher.flove.core.designsystem.FloveIcons
import com.hypergrapher.flove.core.designsystem.FloveTheme
import com.hypergrapher.flove.core.designsystem.Glow
import com.hypergrapher.flove.core.designsystem.LocalWindowClass
import com.hypergrapher.flove.core.designsystem.cardIn
import com.hypergrapher.flove.core.designsystem.glowSurface
import com.hypergrapher.flove.core.designsystem.over
import com.hypergrapher.flove.core.designsystem.pressScale
import com.hypergrapher.flove.core.designsystem.rememberAnimationsEnabled
import com.hypergrapher.flove.core.designsystem.style
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.min

// Wish List: one small wish at a time, and in the end only those we both said yes to.

/** What a wish can get. [key] is what the server stores. */
enum class Consent(
    val key: String,
    val icon: ImageVector,
) {
    No("no", FloveIcons.X),
    Maybe("maybe", FloveIcons.MessageCircleQuestion),
    Yes("yes", FloveIcons.Heart),
    ;

    val color: Color
        @Composable @ReadOnlyComposable
        get() =
            when (this) {
                No -> FloveTheme.colors.text2
                Maybe -> FloveTheme.colors.amber
                Yes -> FloveTheme.colors.mint
            }

    companion object {
        fun fromKey(key: String?): Consent? = entries.firstOrNull { it.key == key }

        /** Right is yes, left is not for me, up is maybe; a short move is nothing. [far] is the shortest swipe. */
        fun ofSwipe(
            x: Float,
            y: Float,
            far: Float,
        ): Consent? =
            when {
                -y > far && -y > abs(x) -> Maybe
                x > far -> Yes
                x < -far -> No
                else -> null
            }
    }
}

private const val FLY_MILLIS = 260
private const val TILT = 14f

/**
 * A wish on a card that can be swiped, or answered with the three buttons under it (mockup `.swipe`). The buttons and
 * the swipe do the same, so nobody has to swipe. The answer shows on the card while it moves.
 */
@Composable
fun ConsentSwiper(
    text: String,
    area: String,
    icon: ImageVector,
    selected: Consent?,
    onSelect: (Consent) -> Unit,
    label: @Composable (Consent) -> String,
    color: Color,
    modifier: Modifier = Modifier,
    enterKey: Any = Unit,
    /** More wishes follow: the next card peeks out behind this one. */
    more: Boolean = true,
) = SwipeDeck(selected, onSelect, label, color, modifier, enterKey, more) { move, stamp ->
    WishCard(text, area, icon, color, move, stamp)
}

/** The swipe itself, for a wish and a date idea alike; [card] draws the card with the movement it is given. */
@Composable
internal fun SwipeDeck(
    selected: Consent?,
    onSelect: (Consent) -> Unit,
    label: @Composable (Consent) -> String,
    color: Color,
    modifier: Modifier = Modifier,
    enterKey: Any = Unit,
    more: Boolean = true,
    icons: (Consent) -> ImageVector = Consent::icon,
    card: @Composable (move: Modifier, stamp: (@Composable () -> Unit)?) -> Unit,
) {
    val density = LocalDensity.current
    val far = with(density) { 88.dp.toPx() }
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current
    val animate = rememberAnimationsEnabled()
    // The finger writes the position at once; only flying out and snapping back are animated (M3).
    var position by remember(enterKey) { mutableStateOf(Offset.Zero) }
    var moving by remember(enterKey) { mutableStateOf<Job?>(null) }
    var leaving by remember(enterKey) { mutableStateOf<Consent?>(null) }
    val choose by rememberUpdatedState(onSelect)
    var yeses by remember { mutableIntStateOf(0) }

    suspend fun glideTo(
        target: Offset,
        spec: AnimationSpec<Offset> = spring(),
    ) = animate(Offset.VectorConverter, position, target, animationSpec = spec) { value, _ -> position = value }

    fun snapBack() {
        moving = scope.launch { glideTo(Offset.Zero) }
    }

    fun leave(consent: Consent) {
        if (leaving != null) return
        leaving = consent
        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
        if (consent == Consent.Yes) yeses++
        moving?.cancel()
        moving =
            scope.launch {
                val out =
                    when (consent) {
                        Consent.No -> Offset(-far * 5, far)
                        Consent.Maybe -> Offset(0f, -far * 5)
                        Consent.Yes -> Offset(far * 5, far)
                    }
                if (animate) glideTo(out, tween(FLY_MILLIS))
                choose(consent)
            }
    }
    // recomposes only when the stamp changes, not on every frame of a drag
    val pulled by remember(enterKey, far) {
        derivedStateOf { Consent.ofSwipe(position.x, position.y, far / 2) ?: leaving }
    }
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Box(Modifier.fillMaxWidth()) {
            if (more) NextWish(color, Modifier.matchParentSize())
            card(
                Modifier
                    .cardIn(0, enterKey)
                    .graphicsLayer {
                        translationX = position.x
                        translationY = position.y
                        rotationZ = TILT * (position.x / (far * 4)).coerceIn(-1f, 1f)
                    }.pointerInput(enterKey) {
                        detectDragGestures(
                            onDragStart = { moving?.cancel() },
                            onDragEnd = {
                                val consent = Consent.ofSwipe(position.x, position.y, far)
                                if (consent != null) leave(consent) else snapBack()
                            },
                            onDragCancel = { snapBack() },
                        ) { change, by ->
                            change.consume()
                            // sideways and up move the card; down is only a little give
                            val to = position + by
                            if (leaving == null) position = to.copy(y = to.y.coerceAtMost(far / 4))
                        }
                    },
                pulled?.let { { Stamp(label(it), it.color) } },
            )
            ParticleBurst(ParticleKind.Hearts, yeses, Modifier.matchParentSize())
        }
        Row(Modifier.fillMaxWidth().height(IntrinsicSize.Max), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Consent.entries.forEach {
                ConsentButton(
                    it,
                    icons(it),
                    label(it),
                    (leaving ?: selected) == it,
                    { leave(it) },
                    Modifier.weight(1f).fillMaxHeight(),
                )
            }
        }
    }
}

@Composable
private fun NextWish(
    color: Color,
    modifier: Modifier,
) {
    val c = FloveTheme.colors
    val shape = RoundedCornerShape(FloveTheme.radii.x2l)
    Box(
        modifier
            .graphicsLayer {
                scaleX = 0.94f
                translationY = 10.dp.toPx()
            }.background(color.copy(alpha = 0.10f).over(c.card), shape)
            .border(1.dp, color.copy(alpha = 0.3f), shape),
    )
}

@Composable
private fun WishCard(
    text: String,
    area: String,
    icon: ImageVector,
    color: Color,
    modifier: Modifier,
    stamp: (@Composable () -> Unit)?,
) {
    val c = FloveTheme.colors
    val compact = LocalWindowClass.current.compact
    Box(
        modifier
            .fillMaxWidth()
            .heightIn(min = if (compact) 230.dp else 300.dp)
            .glowSurface(
                RoundedCornerShape(FloveTheme.radii.x2l),
                c.card,
                color.copy(alpha = 0.42f),
                Glow(color.copy(alpha = 0.30f), 0.2f, 0f, 1.1f, 0.8f),
            ),
    ) {
        // the wish's picture again, large and faint
        Icon(
            icon,
            null,
            Modifier.align(Alignment.CenterEnd).offset(x = 34.dp, y = (-24).dp).size(190.dp).graphicsLayer {
                rotationZ = -12f
            },
            tint = color.copy(alpha = 0.06f),
        )
        Box(
            Modifier
                .padding(20.dp)
                .size(56.dp)
                .background(color.copy(alpha = 0.16f), RoundedCornerShape(18.dp))
                .border(1.dp, color.copy(alpha = 0.35f), RoundedCornerShape(18.dp)),
            contentAlignment = Alignment.Center,
        ) { Icon(icon, null, Modifier.size(26.dp), tint = color) }
        Column(
            Modifier.align(Alignment.BottomStart).padding(20.dp).padding(top = 76.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(text, Modifier.semantics { heading() }, style = FloveTheme.type.title, color = c.text)
            Text(area, style = FloveTheme.type.small, color = c.text2)
        }
        if (stamp != null) Box(Modifier.align(Alignment.TopEnd).padding(24.dp)) { stamp() }
    }
}

@Composable
private fun Stamp(
    text: String,
    color: Color,
) = Text(
    text.uppercase(),
    Modifier
        .graphicsLayer { rotationZ = 8f }
        .background(FloveTheme.colors.card.copy(alpha = 0.85f), RoundedCornerShape(10.dp))
        .border(2.dp, color, RoundedCornerShape(10.dp))
        .padding(horizontal = 12.dp, vertical = 6.dp),
    style = FloveTheme.type.eyebrow,
    color = color,
)

@Composable
private fun ConsentButton(
    consent: Consent,
    icon: ImageVector,
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier,
) {
    val c = FloveTheme.colors
    val shape = RoundedCornerShape(18.dp)
    val interaction = remember { MutableInteractionSource() }
    val color = consent.color
    Column(
        modifier
            .pressScale(interaction)
            .clip(shape)
            .background(color.copy(alpha = if (selected) 0.24f else 0.09f).over(c.card))
            .border(if (selected) 1.5.dp else 1.dp, color.copy(alpha = if (selected) 0.9f else 0.32f), shape)
            .clickable(interaction, null, role = Role.Button, onClick = onClick)
            .semantics { this.selected = selected }
            .heightIn(min = 64.dp)
            .padding(horizontal = 6.dp, vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterVertically),
    ) {
        Icon(icon, null, Modifier.size(20.dp), tint = color)
        Text(label, style = FloveTheme.type.pill, color = c.text, textAlign = TextAlign.Center)
    }
}

/** A wish we both said yes to, with both of us on it (mockup `.wishrow`). [actions] is what to do with it. */
@Composable
fun SharedWish(
    text: String,
    icon: ImageVector,
    faces: CoupleFaces,
    color: Color,
    modifier: Modifier = Modifier,
    index: Int = 0,
    note: String? = null,
    /** Whose it is when only one of us said it; both of us otherwise. */
    face: (@Composable () -> Unit)? = null,
    actions: (@Composable () -> Unit)? = null,
) {
    val c = FloveTheme.colors
    Column(
        modifier
            .cardIn(index)
            .fillMaxWidth()
            .glowSurface(
                RoundedCornerShape(FloveTheme.radii.xl),
                c.card,
                color.copy(alpha = 0.36f),
                Glow(color.copy(alpha = 0.18f), 0f, 0f, 1f, 1f),
            ).padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            IconTile(icon, color)
            Column(Modifier.weight(1f)) {
                Text(text, style = FloveTheme.type.label, color = c.text)
                if (note != null) Text(note, style = FloveTheme.type.caption, color = c.text2)
            }
            if (face != null) face() else BothFaces(faces)
        }
        actions?.invoke()
    }
}

/** A small rounded tile in the accent colour with an icon in it. */
@Composable
internal fun IconTile(
    icon: ImageVector,
    color: Color,
    modifier: Modifier = Modifier,
) = Box(
    modifier.size(40.dp).background(color.copy(alpha = 0.15f), RoundedCornerShape(13.dp)),
    contentAlignment = Alignment.Center,
) { Icon(icon, null, Modifier.size(20.dp), tint = color) }
