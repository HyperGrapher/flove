package com.hypergrapher.flove.core.data

import com.hypergrapher.flove.core.common.Clock
import com.hypergrapher.flove.core.common.Outcome
import com.hypergrapher.flove.core.network.runCatchingFlove
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.plus
import java.time.Duration
import java.time.Instant
import javax.inject.Inject
import javax.inject.Singleton

/**
 * The server's time, as well as this phone can know it (docs/design/14-music.md 8). Two phones agree on a moment only
 * by asking the same clock.
 */
@Singleton
class ServerClock
    @Inject
    constructor(
        private val clock: Clock,
    ) {
        @Volatile private var ahead: Duration = Duration.ZERO

        fun now(): Instant = clock.now() + ahead

        /**
         * Asks a few times; the fastest answer counts, because the way there and back is known best then. Answers that
         * don't come leave everything as it was.
         */
        suspend fun measure(ask: suspend () -> Instant) {
            val answers =
                List(TIMES) {
                    val sent = clock.now()
                    when (val answer = runCatchingFlove { ask() }) {
                        is Outcome.Failure -> {
                            null
                        }

                        is Outcome.Success -> {
                            val way = Duration.between(sent, clock.now())
                            way to Duration.between(sent.plus(way.dividedBy(2)), answer.value)
                        }
                    }
                }
            answers.filterNotNull().minByOrNull { it.first }?.let { ahead = it.second }
        }

        private companion object {
            const val TIMES = 5
        }
    }
