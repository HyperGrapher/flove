package com.hypergrapher.flove.core.testing

import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import com.hypergrapher.flove.core.designsystem.FloveTabBarDefaults
import org.junit.Assert.assertTrue

/**
 * Layout checks for what a screenshot cannot show (review M09 H3): a button or the last row of a page must never sit
 * under the floating tab bar. The bar carries [FloveTabBarDefaults.TEST_TAG]; a screen without a bar (pushed
 * screens) passes trivially.
 */
private const val SWIPES_TO_END = 12
private const val CONTAINER_SHARE = 0.8f

private fun ComposeContentTestRule.tabBarBounds(): Rect? =
    onAllNodesWithTag(FloveTabBarDefaults.TEST_TAG)
        .fetchSemanticsNodes()
        .firstOrNull()
        ?.boundsInRoot

/** Scrolls the page's first vertical scroll container to its end. */
fun ComposeContentTestRule.scrollPageToEnd() {
    val vertical = SemanticsMatcher.keyIsDefined(SemanticsProperties.VerticalScrollAxisRange)
    if (onAllNodes(vertical).fetchSemanticsNodes().isEmpty()) return
    repeat(SWIPES_TO_END) {
        onAllNodes(vertical).onFirst().performTouchInput { swipeUp() }
        waitForIdle()
    }
}

/** The node with [tag] ends above the tab bar (when there is one). */
fun ComposeContentTestRule.assertNotUnderTabBar(tag: String) {
    val target = onNodeWithTag(tag).fetchSemanticsNode().boundsInRoot
    val bar = tabBarBounds() ?: return
    assertTrue(
        "'$tag' (bottom ${target.bottom}) is under the tab bar (top ${bar.top})",
        target.bottom <= bar.top,
    )
}

/**
 * After scrolling to the end, the lowest visible content (text, buttons, images with semantics; not the scroll
 * container itself and not the bar) ends above the tab bar.
 */
fun ComposeContentTestRule.assertLastContentClearOfTabBar() {
    val bar = tabBarBounds() ?: return
    val root = onRoot(useUnmergedTree = true).fetchSemanticsNode()
    val height = root.boundsInRoot.height
    val found = mutableListOf<Pair<Float, SemanticsNode>>()

    fun isBar(node: SemanticsNode) = node.config.getOrNull(SemanticsProperties.TestTag) == FloveTabBarDefaults.TEST_TAG

    fun holdsBar(node: SemanticsNode): Boolean = isBar(node) || node.children.any(::holdsBar)

    // the bar, what is inside it and the wrappers around it (the show/hide animation) are not content
    fun inBar(node: SemanticsNode): Boolean = generateSequence(node) { it.parent }.any(::isBar) || holdsBar(node)

    fun visit(node: SemanticsNode) {
        val b = node.boundsInRoot
        if (shows(node, b, height) && !inBar(node)) found += b.bottom to node
        node.children.forEach(::visit)
    }
    visit(root)
    val lowest = found.maxByOrNull { it.first } ?: return
    assertTrue(
        "content reaches ${lowest.first} (${lowest.second.boundsInRoot}), under the tab bar (top ${bar.top})",
        lowest.first <= bar.top,
    )
}

/** A node that is content: it has size, starts on screen and is not a container that fills the page. */
private fun shows(
    node: SemanticsNode,
    bounds: Rect,
    pageHeight: Float,
): Boolean =
    bounds.height > 0f && bounds.top < pageHeight && bounds.height <= pageHeight * CONTAINER_SHARE &&
        node.layoutInfo.isPlaced
