package com.hypergrapher.flove.core.data

import com.hypergrapher.flove.core.model.SessionState
import com.hypergrapher.flove.core.network.RealtimeDataSource
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

/** The id of my active couple while paired, else null. */
interface CurrentCouple {
    val coupleId: Flow<String?>
}

/** What the realtime manager feeds: hints to refetch, and a catch-up after (re)connecting. */
interface SyncTarget {
    suspend fun dispatch(signal: com.hypergrapher.flove.core.network.RealtimeSignal)

    suspend fun catchUp()
}

private val DEFAULT_DELAYS_MS = listOf(1_000L, 2_000L, 5_000L, 10_000L, 30_000L)

/** Reconnect delays in milliseconds; the last one repeats. */
class Backoff(
    private val delaysMs: List<Long> = DEFAULT_DELAYS_MS,
) {
    fun delayFor(attempt: Int): Long = delaysMs[attempt.coerceIn(0, delaysMs.lastIndex)]
}

/**
 * Keeps one realtime channel for my couple, but only while signed in, paired and in the foreground
 * (docs/design/01-architecture.md §4.2). Everything it receives is only a hint: the dispatcher refetches.
 */
@Singleton
class RealtimeManager
    @Inject
    constructor(
        private val session: SessionRepository,
        private val currentCouple: CurrentCouple,
        private val foreground: ForegroundState,
        private val realtime: RealtimeDataSource,
        private val sync: SyncTarget,
        @ApplicationScope private val scope: CoroutineScope,
    ) {
        internal var backoff = Backoff()
        private var started = false

        /** Idempotent; called once when the app UI starts, not from `Application.onCreate`. */
        fun start() {
            if (started) return
            started = true
            scope.launch { run(wantedCoupleId()) }
        }

        /** The couple id while the channel should be open, else null. */
        internal fun wantedCoupleId(): Flow<String?> =
            combine(
                session.state,
                currentCouple.coupleId,
                foreground.isForeground,
                session.signingOut,
            ) { state, coupleId, inForeground, signingOut ->
                // H2: an explicit sign-out closes the channel before the session ends, so nothing writes old rows back.
                coupleId.takeIf { state is SessionState.SignedIn && inForeground && !signingOut }
            }.distinctUntilChanged()

        @OptIn(ExperimentalCoroutinesApi::class)
        internal suspend fun run(wanted: Flow<String?>) {
            wanted.collectLatest { coupleId ->
                if (coupleId != null) keepOpen(coupleId)
            }
        }

        private suspend fun keepOpen(coupleId: String) {
            var attempt = 0
            while (true) {
                try {
                    sync.catchUp()
                    realtime.coupleSignals(coupleId).collect { signal ->
                        attempt = 0
                        sync.dispatch(signal)
                    }
                    return
                } catch (e: CancellationException) {
                    throw e
                } catch (
                    @Suppress("TooGenericExceptionCaught") _: Exception,
                ) {
                    // any failure of the channel: reconnect with backoff
                    delay(backoff.delayFor(attempt++))
                }
            }
        }
    }
