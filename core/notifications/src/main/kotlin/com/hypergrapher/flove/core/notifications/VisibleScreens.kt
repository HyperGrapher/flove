package com.hypergrapher.flove.core.notifications

import com.hypergrapher.flove.core.model.OpenTarget
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

/**
 * The screen the user is looking at right now, published by the app's navigation. A push for the screen the user is
 * already on is not shown again (docs/design/09-notifications.md section 3).
 */
@Singleton
class VisibleScreens
    @Inject
    constructor() {
        private val visible = MutableStateFlow<OpenTarget?>(null)
        val current: StateFlow<OpenTarget?> = visible.asStateFlow()

        fun show(target: OpenTarget?) {
            visible.value = target
        }

        /** True when [open] is the screen on top and the app is in front. */
        fun suppresses(
            open: OpenTarget?,
            appInForeground: Boolean,
        ): Boolean = appInForeground && open != null && open.screen() == visible.value?.screen()

        /** One event's detail is the same screen whichever day of it is shown, and a round whichever card is meant. */
        private fun OpenTarget.screen(): OpenTarget =
            when (this) {
                is OpenTarget.Event -> copy(occurrence = null)
                is OpenTarget.Round -> copy(promptId = null)
                else -> this
            }
    }
