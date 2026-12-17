package com.hypergrapher.flove.core.data

import com.hypergrapher.flove.core.model.SessionState
import com.hypergrapher.flove.core.network.RealtimeDataSource
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import javax.inject.Inject
import javax.inject.Singleton

/** The id of my active couple while paired, else null. */
interface CurrentCouple {
    val coupleId: Flow<String?>
}

/** What the realtime manager feeds: batches of hints to refetch, and a catch-up after (re)joining. */
interface SyncTarget {
    suspend fun dispatch(signals: List<com.hypergrapher.flove.core.network.RealtimeSignal>)

    /** One signal on its own (a push message, M07). */
    suspend fun dispatch(signal: com.hypergrapher.flove.core.network.RealtimeSignal) = dispatch(listOf(signal))

    suspend fun catchUp()
}

/** Signals that arrive within this window are handled as one batch. */
internal const val BATCH_WINDOW_MS = 300L

/**
 * Groups the items that arrive within [windowMs] of the first one into a list, so a burst of events (one answer emits
 * one or two, "Do everything" many) becomes one refresh (review M9). A silent period costs no delay.
 */
internal fun <T> Flow<T>.batched(windowMs: Long): Flow<List<T>> =
    channelFlow {
        val pending = Channel<T>(Channel.UNLIMITED)
        launch {
            try {
                collect { pending.send(it) }
            } finally {
                pending.close()
            }
        }
        for (first in pending) {
            val batch = mutableListOf(first)
            withTimeoutOrNull(windowMs) { for (next in pending) batch += next }
            send(batch)
        }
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
                    // Subscribed signals make the dispatcher catch up, now and after every silent rejoin (M7).
                    realtime.coupleSignals(coupleId).batched(BATCH_WINDOW_MS).collect { batch ->
                        attempt = 0
                        sync.dispatch(batch)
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
