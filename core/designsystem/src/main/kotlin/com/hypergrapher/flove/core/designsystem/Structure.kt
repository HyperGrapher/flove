package com.hypergrapher.flove.core.designsystem

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** 40 dp (52 dp large, 30 dp compact) rounded tile tinted with an accent: 16% fill, 32% border. */
@Composable
fun IconTile(
    icon: ImageVector,
    modifier: Modifier = Modifier,
    tint: Color = FloveTheme.colors.violet2,
    large: Boolean = false,
    compact: Boolean = false,
    /** A tile of its own size (the letter card's envelope, 62 dp); null keeps the standard sizes. */
    size: Dp? = null,
) {
    val shape = RoundedCornerShape(if (compact) FloveTheme.radii.md else FloveTheme.radii.tile)
    val side =
        size ?: if (large) {
            52.dp
        } else if (compact) {
            30.dp
        } else {
            40.dp
        }
    Box(
        modifier =
            modifier
                .size(side)
                .clip(shape)
                .background(tint.copy(alpha = 0.16f))
                .border(1.dp, tint.copy(alpha = 0.32f), shape),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            icon,
            contentDescription = null,
            modifier =
                Modifier.size(
                    if (large) {
                        26.dp
                    } else if (compact) {
                        15.dp
                    } else {
                        20.dp
                    },
                ),
            tint = tint,
        )
    }
}

/** `section` title with an optional trailing action such as "See all" in `violet2`. */
@Composable
fun SectionHeader(
    title: String,
    modifier: Modifier = Modifier,
    actionText: String? = null,
    onAction: (() -> Unit)? = null,
) {
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(title, style = FloveTheme.type.section, color = FloveTheme.colors.text, modifier = Modifier.weight(1f))
        if (actionText != null && onAction != null) {
            Box(
                modifier =
                    Modifier
                        .defaultMinSize(minHeight = 48.dp)
                        .clickable(role = Role.Button, onClick = onAction)
                        .padding(start = FloveTheme.spacing.s3),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = actionText,
                    style = FloveTheme.type.small.copy(fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold),
                    color = FloveTheme.colors.violet2,
                )
            }
        }
    }
}

/** Rounded card holding [ListRow]s separated by dividers. */
@Composable
fun ListGroup(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    val shape = RoundedCornerShape(FloveTheme.radii.xl)
    Column(
        modifier =
            modifier
                .fillMaxWidth()
                .clip(shape)
                .background(FloveTheme.colors.card)
                .border(1.dp, FloveTheme.colors.line, shape),
        content = content,
    )
}

/** Settings-style row: 36 dp icon tile, label, optional subtitle, and a trailing value, chevron or control. */
@Composable
fun ListRow(
    title: String,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    subtitle: String? = null,
    danger: Boolean = false,
    divider: Boolean = true,
    /** The colour of the icon tile when the row is about one kind of thing; violet by default. */
    tint: Color? = null,
    onClick: (() -> Unit)? = null,
    /** What is set now, before the chevron. */
    value: String? = null,
    trailing: (@Composable RowScope.() -> Unit)? = null,
) {
    val c = FloveTheme.colors
    val accent = if (danger) c.error else tint ?: c.violet2
    Column(modifier) {
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 58.dp)
                    .then(if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier)
                    .padding(horizontal = FloveTheme.spacing.s4, vertical = FloveTheme.spacing.s2),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(FloveTheme.spacing.s3),
        ) {
            if (icon != null) {
                val shape = RoundedCornerShape(FloveTheme.radii.md)
                Box(
                    Modifier
                        .size(36.dp)
                        .clip(shape)
                        .background(accent.copy(alpha = 0.16f))
                        .border(1.dp, accent.copy(alpha = 0.3f), shape),
                    contentAlignment = Alignment.Center,
                ) { Icon(icon, null, Modifier.size(18.dp), tint = accent) }
            }
            Column(Modifier.weight(1f)) {
                Text(title, style = FloveTheme.type.label, color = if (danger) c.error else c.text)
                if (subtitle != null) Text(subtitle, style = FloveTheme.type.small, color = c.text2)
            }
            if (value != null) {
                Text(value, style = FloveTheme.type.small, color = c.text2, textAlign = TextAlign.End, maxLines = 2)
            }
            if (trailing != null) {
                trailing()
            } else if (onClick != null) {
                Icon(FloveIcons.ChevronRight, null, Modifier.size(20.dp), tint = c.text3)
            }
        }
        if (divider) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .padding(
                        start =
                            if (icon !=
                                null
                            ) {
                                64.dp
                            } else {
                                16.dp
                            },
                    ).height(1.dp)
                    .background(c.line),
            )
        }
    }
}

/** True once the content has scrolled more than 8 dp; drives the glass state of [FloveTopBar]. */
@Composable
fun ScrollState.isScrolledPastTopBarThreshold(): Boolean {
    val threshold = with(LocalDensity.current) { 8.dp.toPx() }
    return value > threshold
}

/** Transparent over content; becomes glass with a bottom line once [scrolled]. */
@Composable
fun FloveTopBar(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    scrolled: Boolean = false,
    onBack: (() -> Unit)? = null,
    actions: @Composable RowScope.() -> Unit = {},
) {
    val c = FloveTheme.colors
    Box(modifier.fillMaxWidth()) {
        if (scrolled) {
            GlassSurface(Modifier.matchParentSize(), shape = RoundedCornerShape(0.dp)) {}
            Box(
                Modifier
                    .align(Alignment.BottomStart)
                    .fillMaxWidth()
                    .height(1.dp)
                    .background(c.line),
            )
        }
        Row(
            modifier =
                Modifier
                    .windowInsetsPadding(WindowInsets.statusBars)
                    .fillMaxWidth()
                    .height(56.dp)
                    .padding(horizontal = FloveTheme.spacing.s2),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (onBack != null) {
                FloveIconButton(FloveIcons.ChevronLeft, stringResource(R.string.cd_back), onBack)
            } else {
                Box(Modifier.size(FloveTheme.spacing.s3))
            }
            Column(Modifier.weight(1f)) {
                Text(title, style = FloveTheme.type.heading, color = c.text, maxLines = 1)
                if (subtitle != null) Text(subtitle, style = FloveTheme.type.caption, color = c.text2, maxLines = 1)
            }
            actions()
        }
    }
}

/** The sheet's look without the dialog window: `surface`, 28 dp top corners, 40 x 4 dp grab handle. */
@Composable
fun FloveSheetSurface(
    modifier: Modifier = Modifier,
    /** Soft light at the top edge, in the colour of what the sheet is about; null keeps it plain. */
    accent: Color? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val c = FloveTheme.colors
    Column(
        modifier =
            modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(topStart = FloveTheme.radii.x2l, topEnd = FloveTheme.radii.x2l))
                .background(c.surface)
                .sheetLight(accent)
                .padding(horizontal = FloveTheme.spacing.s5)
                .padding(bottom = FloveTheme.spacing.s6),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        SheetHandle()
        content()
    }
}

@Composable
private fun SheetHandle() {
    Box(
        Modifier
            .padding(vertical = FloveTheme.spacing.s3)
            .size(40.dp, 4.dp)
            .background(FloveTheme.colors.line2, CircleShape),
    )
}

/** Modal bottom sheet styled with tokens (Material 3 `ModalBottomSheet` underneath). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FloveBottomSheet(
    onDismiss: () -> Unit,
    /** Soft light at the top edge, in the colour of what the sheet is about; null keeps it plain. */
    accent: Color? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val c = FloveTheme.colors
    // Fully expanded as far as the content needs, so a send button is never hidden below a half-height sheet
    // (review M09 M6, S7 Edge).
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = androidx.compose.material3.rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = c.surface,
        scrimColor = c.scrim,
        shape = RoundedCornerShape(topStart = FloveTheme.radii.x2l, topEnd = FloveTheme.radii.x2l),
        dragHandle = {
            Box(Modifier.fillMaxWidth().sheetLight(accent), contentAlignment = Alignment.TopCenter) { SheetHandle() }
        },
    ) {
        Column(
            Modifier.padding(horizontal = FloveTheme.spacing.s5).padding(bottom = FloveTheme.spacing.s6),
            content = content,
        )
    }
}

private const val SHEET_LIGHT = 0.30f

/** Light that falls from the top edge of a sheet and is gone after a finger's height, so it never meets the text. */
private fun Modifier.sheetLight(accent: Color?): Modifier =
    if (accent == null) {
        this
    } else {
        drawBehind {
            val reach = SheetLightHeight.toPx()
            val glow = Glow(accent.copy(alpha = SHEET_LIGHT), 0.5f, 0f, 0.6f, 1f, end = 1f)
            drawRect(glow, size = Size(size.width, minOf(reach, size.height)))
        }
    }

private val SheetLightHeight = 28.dp

private const val TOAST_MILLIS = 3000L

/** Holds the message shown by [FloveToastHost]; call [show] from a coroutine. */
@Stable
class FloveToastState {
    var message: String? by mutableStateOf(null)
        private set

    suspend fun show(text: String) {
        message = text
        delay(TOAST_MILLIS)
        if (message == text) message = null
    }
}

@Composable
fun rememberFloveToastState(): FloveToastState = remember { FloveToastState() }

/** One host per screen: a `card2` message 104 dp above the bottom that disappears after 3 s. */
@Composable
fun BoxScope.FloveToastHost(
    state: FloveToastState,
    /** Light in the message, outside the games. */
    accent: Color? = null,
) {
    val c = FloveTheme.colors
    AnimatedVisibility(
        visible = state.message != null,
        modifier =
            Modifier
                .align(
                    Alignment.BottomCenter,
                ).navigationBarsPadding()
                .padding(bottom = 104.dp, start = FloveTheme.spacing.screen, end = FloveTheme.spacing.screen),
        enter = fadeIn() + slideInVertically { it / 2 },
        exit = fadeOut() + slideOutVertically { it / 2 },
    ) {
        val shape = RoundedCornerShape(FloveTheme.radii.lg)
        Text(
            text = state.message.orEmpty(),
            style = FloveTheme.type.small.copy(fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold),
            color = c.text,
            modifier =
                Modifier
                    .clip(shape)
                    .background(c.card2.copy(alpha = 0.96f))
                    .then(
                        if (accent != null) {
                            Modifier.background(Glow(accent.copy(alpha = 0.28f), 0f, 0f, 0.8f, 1.6f))
                        } else {
                            Modifier
                        },
                    ).border(1.dp, accent?.copy(alpha = 0.4f) ?: c.line2, shape)
                    .padding(horizontal = FloveTheme.spacing.s4, vertical = FloveTheme.spacing.s3),
        )
    }
}

/** Centered image slot, title, body and an optional button. */
@Composable
fun EmptyState(
    title: String,
    body: String,
    modifier: Modifier = Modifier,
    image: (@Composable () -> Unit)? = null,
    action: (@Composable () -> Unit)? = null,
) {
    Column(
        modifier =
            modifier.fillMaxWidth().padding(
                top = 48.dp,
                start = FloveTheme.spacing.s6,
                end = FloveTheme.spacing.s6,
            ),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(FloveTheme.spacing.s3),
    ) {
        image?.invoke()
        Text(title, style = FloveTheme.type.heading, color = FloveTheme.colors.text, textAlign = TextAlign.Center)
        Text(body, style = FloveTheme.type.body, color = FloveTheme.colors.text2, textAlign = TextAlign.Center)
        if (action != null) Box(Modifier.padding(top = FloveTheme.spacing.s2)) { action() }
    }
}

/** The mockups' dashed "IMG" box for art that is not generated yet. Must be gone by M21. */
@Composable
fun ImagePlaceholder(
    modifier: Modifier = Modifier,
    label: String = "IMG",
    /** The outline: a rounded box by default, a circle for round art (review M09 L5). */
    shape: androidx.compose.ui.graphics.Shape = RoundedCornerShape(FloveTheme.radii.lg),
) {
    Box(
        modifier = modifier.clip(shape).dashedBorder(shape, FloveTheme.colors.line2),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, style = FloveTheme.type.eyebrow, color = FloveTheme.colors.text3)
    }
}

/** Loading placeholder that gently pulses its opacity (no shimmer). */
@Composable
fun SkeletonBox(
    modifier: Modifier = Modifier,
    shape: androidx.compose.ui.graphics.Shape = RoundedCornerShape(FloveTheme.radii.md),
) {
    val animate = rememberAnimationsEnabled()
    val transition =
        androidx.compose.animation.core
            .rememberInfiniteTransition(label = "skeleton")
    val pulse by transition.animateFloat(
        initialValue = 0.5f,
        targetValue = if (animate) 1f else 0.5f,
        animationSpec =
            androidx.compose.animation.core.infiniteRepeatable(
                androidx.compose.animation.core
                    .tween(900),
                androidx.compose.animation.core.RepeatMode.Reverse,
            ),
        label = "skeletonPulse",
    )
    Box(modifier.clip(shape).background(FloveTheme.colors.card2).alpha(pulse))
}

/** "Today" / "Yesterday" style divider: a line, a caption, a line. */
@Composable
fun DateDivider(
    text: String,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(FloveTheme.spacing.s3),
    ) {
        Box(Modifier.weight(1f).height(1.dp).background(FloveTheme.colors.line))
        Text(text, style = FloveTheme.type.caption, color = FloveTheme.colors.text3)
        Box(Modifier.weight(1f).height(1.dp).background(FloveTheme.colors.line))
    }
}

/**
 * Day header of a timeline: a bold [label], a quieter [secondary] date and a line that runs to the right edge
 * (the feed's day groups, docs/mockups/08-feed.html).
 */
@Composable
fun DayDivider(
    label: String,
    modifier: Modifier = Modifier,
    secondary: String? = null,
) {
    Row(
        modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(FloveTheme.spacing.s3),
    ) {
        Text(
            label,
            style = FloveTheme.type.label.copy(fontWeight = androidx.compose.ui.text.font.FontWeight.ExtraBold),
            color = FloveTheme.colors.text,
            maxLines = 1,
        )
        if (secondary !=
            null
        ) {
            Text(secondary, style = FloveTheme.type.caption, color = FloveTheme.colors.text3, maxLines = 1)
        }
        Box(Modifier.weight(1f).height(1.dp).background(FloveTheme.colors.line))
    }
}

/**
 * Dashed violet strip for hidden content ("Answer to see theirs"): the feed shows that something is there without
 * spoiling it (docs/design/05-feed.md §2).
 */
private const val DASH_HALF = 8f

@Composable
fun LockedStrip(
    text: String,
    modifier: Modifier = Modifier,
    icon: androidx.compose.ui.graphics.vector.ImageVector = FloveIcons.Lock,
) {
    val c = FloveTheme.colors
    val radius = FloveTheme.radii.md
    val dash = PathEffect.dashPathEffect(floatArrayOf(DASH_HALF, DASH_HALF))
    Row(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(radius))
            .background(c.violetSoft)
            .drawBehind {
                drawRoundRect(
                    color = c.violetLine,
                    cornerRadius =
                        androidx.compose.ui.geometry
                            .CornerRadius(radius.toPx()),
                    style = Stroke(1.dp.toPx(), pathEffect = dash),
                )
            }.padding(horizontal = FloveTheme.spacing.s3, vertical = FloveTheme.spacing.s2),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(FloveTheme.spacing.s2),
    ) {
        Icon(icon, null, Modifier.size(16.dp), tint = c.violetText)
        Text(text, style = FloveTheme.type.small, color = c.violetText)
    }
}

/** Text painted with a gradient brush (`grad-text` in the mockups). */
@Composable
fun GradientText(
    text: String,
    modifier: Modifier = Modifier,
    style: TextStyle = FloveTheme.type.title,
    brush: androidx.compose.ui.graphics.Brush = FloveBrushes.love,
) {
    Text(text, modifier = modifier, style = style.copy(brush = brush))
}
