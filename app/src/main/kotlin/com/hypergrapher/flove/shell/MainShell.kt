package com.hypergrapher.flove.shell

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.hypergrapher.flove.R
import com.hypergrapher.flove.core.designsystem.FloveIcons
import com.hypergrapher.flove.core.designsystem.FloveTabBar
import com.hypergrapher.flove.core.designsystem.FloveTabItem
import com.hypergrapher.flove.core.designsystem.FloveTheme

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
        content()
        FloveTabBar(
            items = tabs,
            selectedIndex = selectedIndex,
            onSelect = onTabSelected,
            modifier = Modifier.align(Alignment.BottomCenter),
        )
    }
}
