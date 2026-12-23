package com.hypergrapher.flove.widget

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.hypergrapher.flove.core.designsystem.FloveButton
import com.hypergrapher.flove.core.designsystem.FloveButtonVariant
import com.hypergrapher.flove.core.designsystem.FloveIcons
import com.hypergrapher.flove.core.designsystem.FloveMotion
import com.hypergrapher.flove.core.designsystem.FloveTheme
import com.hypergrapher.flove.core.designsystem.FloveTopBar
import com.hypergrapher.flove.core.designsystem.cardIn
import com.hypergrapher.flove.core.designsystem.isScrolledPastTopBarThreshold
import com.hypergrapher.flove.core.designsystem.rememberAnimationsEnabled
import com.hypergrapher.flove.core.designsystem.widgets.WidgetFaceView
import com.hypergrapher.flove.core.designsystem.widgets.WidgetStage
import com.hypergrapher.flove.core.designsystem.widgets.WidgetSwatch
import com.hypergrapher.flove.core.model.widget.WidgetBoard
import com.hypergrapher.flove.core.model.widget.WidgetStyle

private const val STILL = 0.94f
private val HAIRLINE = 1.dp
private val THICK = 2.dp

/**
 * The style of one placed widget: the widget itself on a wallpaper, and the three styles under it. A locked style can
 * be looked at like any other; what it takes to use it is said where the button is.
 */
@Composable
fun StylePicker(
    kind: WidgetKind,
    board: WidgetBoard.Together,
    initial: WidgetStyle,
    onUse: (WidgetStyle) -> Unit,
    onPremium: () -> Unit,
    onClose: () -> Unit,
) {
    var picked by rememberSaveable { mutableStateOf(initial) }
    val spacing = FloveTheme.spacing
    val scroll = rememberScrollState()
    val locked = picked.premium && !board.premium
    Column(Modifier.fillMaxSize().background(FloveTheme.colors.bg)) {
        FloveTopBar(
            stringResource(R.string.widget_style_title),
            subtitle = stringResource(kind.title),
            onBack = onClose,
            scrolled = scroll.isScrolledPastTopBarThreshold(),
        )
        Column(
            Modifier.weight(1f).verticalScroll(scroll).padding(horizontal = spacing.screen),
            verticalArrangement = Arrangement.spacedBy(spacing.s5),
        ) {
            WidgetStage(Modifier.cardIn(0)) { Preview(kind, board, picked) }
            Row(
                Modifier.fillMaxWidth().selectableGroup().cardIn(1),
                horizontalArrangement = Arrangement.spacedBy(spacing.s3),
            ) {
                WidgetStyle.entries.forEach { style ->
                    StyleTile(style, style == picked, style.premium && !board.premium, Modifier.weight(1f)) {
                        picked = style
                    }
                }
            }
            Text(
                stringResource(picked.text),
                Modifier.fillMaxWidth(),
                style = FloveTheme.type.body,
                color = FloveTheme.colors.text2,
                textAlign = TextAlign.Center,
            )
        }
        Column(
            Modifier.fillMaxWidth().navigationBarsPadding().padding(spacing.screen, spacing.s3),
            verticalArrangement = Arrangement.spacedBy(spacing.s3),
        ) {
            if (locked) {
                Text(
                    stringResource(
                        if (picked ==
                            initial
                        ) {
                            R.string.widget_style_kept
                        } else {
                            R.string.widget_style_locked_body
                        },
                    ),
                    Modifier.fillMaxWidth(),
                    style = FloveTheme.type.small,
                    color = FloveTheme.colors.text2,
                    textAlign = TextAlign.Center,
                )
                FloveButton(
                    stringResource(R.string.widget_style_premium),
                    onPremium,
                    Modifier.fillMaxWidth(),
                    variant = FloveButtonVariant.Premium,
                    leadingIcon = FloveIcons.Crown,
                )
            } else {
                FloveButton(stringResource(R.string.widget_style_save), { onUse(picked) }, Modifier.fillMaxWidth())
            }
        }
    }
}

/** The widget as it will be, changing its coat when another style is picked. */
@Composable
private fun Preview(
    kind: WidgetKind,
    board: WidgetBoard.Together,
    style: WidgetStyle,
) {
    val animate = rememberAnimationsEnabled()
    AnimatedContent(
        style,
        transitionSpec = {
            val time = if (animate) FloveMotion.SLOW else 0
            (fadeIn(tween(time)) + scaleIn(tween(time, easing = FloveMotion.spring), STILL)) togetherWith
                fadeOut(tween(time))
        },
        label = "style",
    ) { shown -> KindPreview(kind, board, shown, Modifier.padding(FloveTheme.spacing.s6)) }
}

/** One widget in its preview size, narrower where the screen is. */
@Composable
internal fun KindPreview(
    kind: WidgetKind,
    board: WidgetBoard,
    style: WidgetStyle,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val face = remember(context, kind, board) { WidgetFaces(context).face(kind, board) }
    WidgetFaceView(
        face,
        style,
        modifier.widthIn(max = kind.preview.width).fillMaxWidth().height(kind.preview.height),
    )
}

@Composable
private fun StyleTile(
    style: WidgetStyle,
    selected: Boolean,
    locked: Boolean,
    modifier: Modifier,
    onClick: () -> Unit,
) {
    val c = FloveTheme.colors
    val shape = RoundedCornerShape(FloveTheme.radii.xl)
    val line by animateColorAsState(if (selected) c.rose else c.line, tween(FloveMotion.MEDIUM), label = "line")
    val fill by animateColorAsState(if (selected) c.roseSoft else c.card, tween(FloveMotion.MEDIUM), label = "fill")
    val name = stringResource(style.title)
    val lock = stringResource(R.string.widget_style_locked)
    Column(
        modifier
            .clip(shape)
            .background(fill)
            .border(if (selected) THICK else HAIRLINE, line, shape)
            .selectable(selected, role = Role.RadioButton, onClick = onClick)
            .semantics { if (locked) contentDescription = "$name. $lock" }
            .padding(vertical = FloveTheme.spacing.s4, horizontal = FloveTheme.spacing.s2),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(FloveTheme.spacing.s2),
    ) {
        Box {
            WidgetSwatch(style)
            if (locked) {
                Box(
                    Modifier
                        .align(Alignment.BottomEnd)
                        .size(FloveTheme.spacing.s6)
                        .background(c.bg, CircleShape)
                        .border(HAIRLINE, c.amber, CircleShape),
                    contentAlignment = Alignment.Center,
                ) { Icon(FloveIcons.Lock, null, Modifier.size(FloveTheme.spacing.s3), tint = c.amber) }
            }
        }
        Text(name, style = FloveTheme.type.label, color = c.text, maxLines = 1)
    }
}

internal val WidgetStyle.title: Int
    get() =
        when (this) {
            WidgetStyle.Love -> R.string.widget_style_love
            WidgetStyle.Glass -> R.string.widget_style_glass
            WidgetStyle.Warm -> R.string.widget_style_warm
        }

private val WidgetStyle.text: Int
    get() =
        when (this) {
            WidgetStyle.Love -> R.string.widget_style_love_text
            WidgetStyle.Glass -> R.string.widget_style_glass_text
            WidgetStyle.Warm -> R.string.widget_style_warm_text
        }
