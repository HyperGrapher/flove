package com.hypergrapher.flove.shell

import androidx.compose.runtime.mutableIntStateOf
import androidx.navigation3.runtime.NavKey
import com.hypergrapher.flove.core.model.nav.ExploreKey
import com.hypergrapher.flove.core.model.nav.HomeKey
import com.hypergrapher.flove.core.model.nav.TopLevelKeys
import kotlinx.serialization.Serializable
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TabNavigatorTest {
    @Serializable
    private data class Detail(
        val id: Int,
    ) : NavKey

    private fun navigator() =
        TabNavigator(
            tabs = TopLevelKeys,
            stacks = TopLevelKeys.map { mutableListOf(it) },
            currentIndex = mutableIntStateOf(0),
        )

    @Test
    fun startsOnHomeAndBackIsNotHandled() {
        val nav = navigator()
        assertEquals(listOf<NavKey>(HomeKey), nav.currentStack)
        assertFalse(nav.canHandleBack)
        assertFalse(nav.back())
    }

    @Test
    fun backFromAnotherTabRootGoesToHome() {
        val nav = navigator()
        nav.select(1)
        assertEquals(listOf<NavKey>(ExploreKey), nav.currentStack)
        assertTrue(nav.canHandleBack)
        assertTrue(nav.back())
        assertEquals(0, nav.selectedIndex)
        assertFalse(nav.back())
    }

    @Test
    fun selectingTheActiveTabPopsToItsRoot() {
        val nav = navigator()
        nav.push(Detail(1))
        nav.push(Detail(2))
        nav.select(0)
        assertEquals(listOf<NavKey>(HomeKey), nav.currentStack)
    }

    @Test
    fun tabsKeepTheirStackWhenSwitching() {
        val nav = navigator()
        nav.select(1)
        nav.push(Detail(7))
        nav.select(0)
        nav.select(1)
        assertEquals(listOf(ExploreKey, Detail(7)), nav.currentStack)
    }

    @Test
    fun backPopsDetailBeforeLeavingTheTab() {
        val nav = navigator()
        nav.select(2)
        nav.push(Detail(1))
        assertTrue(nav.back())
        assertEquals(2, nav.selectedIndex)
        assertTrue(nav.back())
        assertEquals(0, nav.selectedIndex)
    }

    @Test
    fun hiddenTabsStayInTheDisplayedStackAndTheSelectedOneIsLast_M12() {
        val nav = navigator()
        nav.push(Detail(1))
        nav.select(1)
        assertEquals(ExploreKey, nav.displayStack.last())
        assertTrue(HomeKey in nav.displayStack)
        assertTrue(Detail(1) in nav.displayStack)
    }

    @Test
    fun aDoubleTapDoesNotPushTheSameScreenTwice_L23() {
        val nav = navigator()
        nav.push(Detail(1))
        nav.push(Detail(1))
        assertEquals(2, nav.currentStack.size)
    }

    // review M09 H1/H3: the tab bar shows on tab roots only
    @Test
    fun theTabBarShowsOnRootsAndHidesOnPushedScreens() {
        val nav = navigator()
        assertTrue(nav.showsTabBar)
        nav.push(Detail(1))
        assertFalse(nav.showsTabBar)
        nav.push(Detail(2))
        assertFalse(nav.showsTabBar)
        assertTrue(nav.back())
        assertFalse(nav.showsTabBar)
        assertTrue(nav.back())
        assertTrue(nav.showsTabBar)
    }

    @Test
    fun reSelectingTheActiveTabBringsTheTabBarBack() {
        val nav = navigator()
        nav.push(Detail(1))
        assertFalse(nav.showsTabBar)
        nav.select(0)
        assertTrue(nav.showsTabBar)
    }

    @Test
    fun anotherTabHasItsOwnBarState() {
        val nav = navigator()
        nav.push(Detail(1))
        nav.select(1)
        assertTrue(nav.showsTabBar)
        nav.select(0)
        assertFalse(nav.showsTabBar)
    }
}
