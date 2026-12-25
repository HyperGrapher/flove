package com.hypergrapher.flove.core.designsystem

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Immutable
data class FloveTabItem(
    val icon: ImageVector,
    val label: String,
    /** Shown as a rose badge when above zero (the Feed tab's "Needs you" count). */
    val badgeCount: Int = 0,
)

object FloveTabBarDefaults {
    val Height: Dp = 68.dp
    val SideInset: Dp = 12.dp
    val BottomOffset: Dp = 18.dp
    internal val MinLabelSize = 8.sp
    private val Radius: Dp = 26.dp
    private val IconSize: Dp = 22.dp
    private val IndicatorWidth: Dp = 44.dp
    private val IndicatorHeight: Dp = 28.dp
    private val ContentGap: Dp = 16.dp

    internal val Shape = RoundedCornerShape(Radius)
    internal val Icon = IconSize
    internal val Indicator = IndicatorWidth to IndicatorHeight

    /** Test tag of the bar: layout checks look for it to see what it covers (review M09 H3). */
    const val TEST_TAG = "flove_tab_bar"

    private val ActionGap: Dp = 16.dp
    private val ActionSize: Dp = 56.dp

    /**
     * Bottom padding of a floating action button that sits above the bar: the bar, the gap, and the system navigation
     * bar the bar itself stands on (review M11 H4: without the inset the button covered the bar with three-button
     * navigation).
     */
    val floatingActionBottomPadding: Dp
        @Composable
        get() =
            Height + BottomOffset + ActionGap + LocalMiniPlayerSpace.current +
                WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    /** Bottom padding of a list that has such a button: the last item scrolls clear of it (review M11 L6). */
    val contentBottomPaddingWithAction: Dp
        @Composable
        get() = floatingActionBottomPadding + ActionSize + ContentGap

    /** Bottom padding every tab screen adds so content can scroll clear of the floating bar. */
    val contentBottomPadding: Dp
        @Composable
        get() =
            Height + BottomOffset + ContentGap + LocalMiniPlayerSpace.current +
                WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
}

/**
 * The floating bottom tab bar (docs/design/03-design-system.md §5). Content scrolls under it.
 * M01 adds the glass effect on API 31+; M00 uses the translucent surface that API 26 to 30 keep.
 */
@Composable
fun FloveTabBar(
    items: List<FloveTabItem>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = FloveTheme.colors
    Box(
        modifier =
            modifier
                .testTag(FloveTabBarDefaults.TEST_TAG)
                .fillMaxWidth()
                .padding(bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding())
                .padding(horizontal = FloveTabBarDefaults.SideInset)
                .padding(bottom = FloveTabBarDefaults.BottomOffset),
    ) {
        Surface(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .height(FloveTabBarDefaults.Height)
                    .shadow(elevation = 24.dp, shape = FloveTabBarDefaults.Shape, clip = false),
            shape = FloveTabBarDefaults.Shape,
            color = colors.surface.copy(alpha = 0.86f),
            border = BorderStroke(1.dp, colors.line2),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                items.forEachIndexed { index, item ->
                    TabButton(
                        item = item,
                        selected = index == selectedIndex,
                        onClick = { onSelect(index) },
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }
}

private const val TAB_LIFT = 0.08f
private const val TAB_LIGHT = 0.30f
private const val TAB_OPEN_FROM = 0.4f

/** The lit pill behind the selected icon, [on] from closed (0) to open (1), with soft light around it. */
private fun DrawScope.tabLight(
    on: Float,
    colors: FloveColors,
) {
    val shown = on.coerceIn(0f, 1f)
    if (shown == 0f) return
    val halo = size.width * 0.75f
    drawCircle(
        Brush.radialGradient(listOf(colors.rose.copy(alpha = TAB_LIGHT * shown), Color.Transparent), center, halo),
        halo,
    )
    val width = size.width * (TAB_OPEN_FROM + (1f - TAB_OPEN_FROM) * on)
    val left = (size.width - width) / 2
    val round = CornerRadius(size.height / 2)
    drawRoundRect(colors.roseSoft, Offset(left, 0f), Size(width, size.height), round, alpha = shown)
    drawRoundRect(
        colors.roseLine,
        Offset(left, 0f),
        Size(width, size.height),
        round,
        style = Stroke(1.dp.toPx()),
        alpha = shown,
    )
}

@Composable
private fun TabButton(
    item: FloveTabItem,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = FloveTheme.colors
    val animate = rememberAnimationsEnabled()
    // the pill opens from the middle and the icon rises a little: Explore's spring, not a jump
    val on by animateFloatAsState(
        targetValue = if (selected) 1f else 0f,
        animationSpec = tween(if (animate) FloveMotion.SLOW else 0, easing = FloveMotion.spring),
        label = "tab",
    )
    Column(
        modifier =
            modifier
                .height(FloveTabBarDefaults.Height)
                .selectable(selected = selected, role = Role.Tab, onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        val (indicatorWidth, indicatorHeight) = FloveTabBarDefaults.Indicator
        Box(
            modifier =
                Modifier
                    .size(indicatorWidth, indicatorHeight)
                    .drawBehind { tabLight(on, colors) },
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = item.icon,
                contentDescription = null,
                modifier =
                    Modifier.size(FloveTabBarDefaults.Icon).graphicsLayer {
                        val grow = 1f + TAB_LIFT * on
                        scaleX = grow
                        scaleY = grow
                    },
                tint = if (selected) colors.roseIcon else colors.text3,
            )
            if (item.badgeCount > 0) {
                FloveBadge(
                    count = item.badgeCount,
                    modifier = Modifier.align(Alignment.TopEnd).offset(x = 14.dp, y = (-6).dp),
                )
            }
        }
        // Long labels (German "Erinnerungen") shrink to fit one line instead of being cut off.
        BasicText(
            text = item.label,
            modifier = Modifier.padding(top = 2.dp, start = 2.dp, end = 2.dp),
            style =
                FloveTheme.type.tabLabel.copy(
                    color = if (selected) colors.text else colors.text3,
                    textAlign = TextAlign.Center,
                ),
            maxLines = 1,
            autoSize =
                TextAutoSize.StepBased(
                    minFontSize = FloveTabBarDefaults.MinLabelSize,
                    maxFontSize = FloveTheme.type.tabLabel.fontSize,
                    stepSize = 0.25.sp,
                ),
        )
    }
}
