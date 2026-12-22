package com.hypergrapher.flove.shell

import androidx.compose.runtime.MutableIntState
import androidx.navigation3.runtime.NavKey

/**
 * Back stack logic of the five-tab shell, free of Android so it is unit tested on the JVM.
 *
 * Each tab keeps its own stack (whose first entry is the tab root). Rules (docs/plan/M00):
 * - selecting another tab switches to it and keeps its stack;
 * - selecting the active tab pops it to its root;
 * - Back pops the current stack; at a tab root other than Home it goes to Home; at Home it is not handled
 *   (the system closes the app).
 */
class TabNavigator(
    val tabs: List<NavKey>,
    private val stacks: List<MutableList<NavKey>>,
    private val currentIndex: MutableIntState,
) {
    init {
        require(tabs.isNotEmpty() && tabs.size == stacks.size) { "one stack per tab" }
    }

    val selectedIndex: Int get() = currentIndex.intValue

    val currentStack: List<NavKey> get() = stacks[selectedIndex]

    /**
     * What the single NavDisplay shows: the other tabs' stacks first, the selected tab's stack last (review M12).
     * Navigation 3 treats entries missing from the displayed list as popped and clears their view models, so the
     * hidden tabs must stay in the list; only the last stack is on screen.
     */
    val displayStack: List<NavKey>
        get() = stacks.filterIndexed { index, _ -> index != selectedIndex }.flatten() + stacks[selectedIndex]

    /**
     * The tab bar shows on tab roots only. Pushed screens (Tonight, Questions, Reveal, Premium, settings) hide it,
     * as docs/design/04-screens.md §1 says (review M09 H1).
     */
    val showsTabBar: Boolean get() = currentStack.size == 1

    /** True when Back should be handled by the app instead of closing it. */
    val canHandleBack: Boolean get() = currentStack.size > 1 || selectedIndex != HOME_INDEX

    fun select(index: Int) {
        if (index == selectedIndex) {
            popToRoot(index)
        } else {
            currentIndex.intValue = index
        }
    }

    fun push(key: NavKey) {
        // L23: a double tap must not stack the same screen twice
        if (stacks[selectedIndex].lastOrNull() == key) return
        stacks[selectedIndex].add(key)
    }

    /** The key takes the place of the screen on top: a round after its intro, or the next round after its results. */
    fun replaceTop(key: NavKey) {
        val stack = stacks[selectedIndex]
        if (stack.size > 1) stack.removeAt(stack.lastIndex)
        stack.add(key)
    }

    /** Returns true if Back was handled. */
    fun back(): Boolean {
        val stack = stacks[selectedIndex]
        return when {
            stack.size > 1 -> {
                stack.removeAt(stack.lastIndex)
                true
            }

            selectedIndex != HOME_INDEX -> {
                currentIndex.intValue = HOME_INDEX
                true
            }

            else -> {
                false
            }
        }
    }

    private fun popToRoot(index: Int) {
        val stack = stacks[index]
        while (stack.size > 1) stack.removeAt(stack.lastIndex)
    }

    private companion object {
        const val HOME_INDEX = 0
    }
}
