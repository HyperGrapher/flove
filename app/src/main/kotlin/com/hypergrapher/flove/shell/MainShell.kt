package com.hypergrapher.flove.shell

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.hypergrapher.flove.R
import com.hypergrapher.flove.core.designsystem.FloveIcons
import com.hypergrapher.flove.core.designsystem.FloveMotion
import com.hypergrapher.flove.core.designsystem.FloveTabBar
import com.hypergrapher.flove.core.designsystem.FloveTabBarDefaults
import com.hypergrapher.flove.core.designsystem.FloveTabItem
import com.hypergrapher.flove.core.designsystem.FloveTheme
import com.hypergrapher.flove.core.designsystem.LocalMiniPlayerSpace
import com.hypergrapher.flove.core.designsystem.MiniPlayerDefaults

/**
 * The shell: tab content full screen with the floating tab bar on top. Stateless, so screenshot tests
 * can render each tab without Navigation or Hilt.
 */
@Composable
fun MainShell(
    selectedIndex: Int,
    onTabSelected: (Int) -> Unit,
    feedBadgeCount: Int,
    modifier: Modifier = Modifier,
    showTabBar: Boolean = true,
    /** The song Flove started, right above the tab bar while there is one (M21B). */
    miniPlayer: (@Composable () -> Unit)? = null,
    content: @Composable () -> Unit,
) {
    val tabs =
        listOf(
            FloveTabItem(FloveIcons.House, stringResource(R.string.tab_home)),
            FloveTabItem(FloveIcons.Compass, stringResource(R.string.tab_explore)),
            FloveTabItem(FloveIcons.Activity, stringResource(R.string.tab_feed), badgeCount = feedBadgeCount),
            FloveTabItem(FloveIcons.Images, stringResource(R.string.tab_memories)),
            FloveTabItem(FloveIcons.HeartHandshake, stringResource(R.string.tab_us)),
        )
    Box(modifier = modifier.fillMaxSize().background(FloveTheme.colors.bg)) {
        val barShown = showTabBar && miniPlayer != null
        val space by animateDpAsState(
            if (barShown) MiniPlayerDefaults.Height + MiniPlayerDefaults.Gap else 0.dp,
            tween(FloveMotion.MEDIUM),
            label = "miniPlayerSpace",
        )
        // the bar slides away with what it showed last
        var lastPlayer by remember { mutableStateOf(miniPlayer) }
        if (miniPlayer != null) lastPlayer = miniPlayer
        CompositionLocalProvider(LocalMiniPlayerSpace provides space, content = content)
        AnimatedVisibility(
            visible = barShown,
            modifier =
                Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(horizontal = FloveTheme.spacing.s3)
                    .padding(
                        bottom =
                            FloveTabBarDefaults.Height + FloveTabBarDefaults.BottomOffset + MiniPlayerDefaults.Gap,
                    ),
            enter =
                slideInVertically(tween(FloveMotion.MEDIUM, easing = FloveMotion.standard)) { it } +
                    fadeIn(tween(FloveMotion.MEDIUM)),
            exit =
                slideOutVertically(tween(FloveMotion.MEDIUM, easing = FloveMotion.standard)) { it } +
                    fadeOut(tween(FloveMotion.MEDIUM)),
        ) { lastPlayer?.invoke() }
        AnimatedVisibility(
            visible = showTabBar,
            modifier = Modifier.align(Alignment.BottomCenter),
            enter =
                slideInVertically(tween(FloveMotion.MEDIUM, easing = FloveMotion.standard)) { it } +
                    fadeIn(tween(FloveMotion.MEDIUM)),
            exit =
                slideOutVertically(tween(FloveMotion.MEDIUM, easing = FloveMotion.standard)) { it } +
                    fadeOut(tween(FloveMotion.MEDIUM)),
        ) {
            FloveTabBar(
                items = tabs,
                selectedIndex = selectedIndex,
                onSelect = onTabSelected,
            )
        }
    }
}
