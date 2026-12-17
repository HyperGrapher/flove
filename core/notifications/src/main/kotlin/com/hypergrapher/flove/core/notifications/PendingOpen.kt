package com.hypergrapher.flove.core.notifications

import com.hypergrapher.flove.core.model.OpenTarget
import javax.inject.Inject
import javax.inject.Singleton

/**
 * A tapped notification's target, kept until the app's navigation can act on it (the app may still be starting). The
 * target is consumed once, so a rotation or a later recomposition does not open it twice.
 */
@Singleton
class PendingOpen
    @Inject
    constructor() {
        private var target: OpenTarget? = null

        @Synchronized
        fun offer(link: String?) {
            target =
                link?.let {
                    com.hypergrapher.flove.core.model.OpenLinks
                        .parse(it)
                }
        }

        @Synchronized
        fun consume(): OpenTarget? = target.also { target = null }
    }
