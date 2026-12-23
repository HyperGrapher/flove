package com.hypergrapher.flove.core.ui

import androidx.compose.runtime.Composable

/**
 * A piece of developer UI that only exists in dev builds (the gallery, the Test partner screen). `feature:devtools`
 * contributes one to a Hilt multibinding when the module is in the build (debug, or `FLOVE_DEV_TOOLS=true` in CI);
 * the app draws every entry's [Overlay] on top of its screens. A build without the module has an empty set.
 */
interface DevToolsEntry {
    /** Drawn over the whole app (a small button, and the screen it opens). Must draw nothing when not allowed. */
    @Composable
    fun Overlay()

    /** Opens the screen from Settings ("Developer"). */
    fun open()
}
