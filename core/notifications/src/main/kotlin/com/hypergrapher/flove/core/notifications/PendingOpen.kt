package com.hypergrapher.flove.core.notifications

import com.hypergrapher.flove.core.model.OpenLinks
import com.hypergrapher.flove.core.model.OpenTarget
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

/**
 * A tapped notification's target, kept until the app's navigation can act on it (the app may still be starting, or
 * be on the sign-in screen). [consume] clears it, so it opens once.
 */
@Singleton
class PendingOpen
    @Inject
    constructor() {
        private val pending = MutableStateFlow<OpenTarget?>(null)
        val target: StateFlow<OpenTarget?> = pending.asStateFlow()

        /** Takes a `flove://open/...` link; anything else is ignored. */
        fun offer(link: String?) {
            OpenLinks.parse(link)?.let { pending.value = it }
        }

        fun consume() {
            pending.value = null
        }

        private val feelingSheet = MutableStateFlow(false)

        /** True while Home should open the feeling sheet (a "how are you feeling?" push or feed row was tapped). */
        val feelingSheetRequested: StateFlow<Boolean> = feelingSheet.asStateFlow()

        fun requestFeelingSheet() {
            feelingSheet.value = true
        }

        fun consumeFeelingSheet() {
            feelingSheet.value = false
        }
    }
