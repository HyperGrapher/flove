package com.hypergrapher.flove.core.data

import com.hypergrapher.flove.core.common.FloveError
import com.hypergrapher.flove.core.common.Outcome
import com.hypergrapher.flove.core.model.SessionState
import com.hypergrapher.flove.core.model.music.ListenSession
import com.hypergrapher.flove.core.model.music.ListenState
import com.hypergrapher.flove.core.model.music.PlayableSong
import com.hypergrapher.flove.core.network.ListenAction
import com.hypergrapher.flove.core.network.ListenDataSource
import com.hypergrapher.flove.core.network.ListenRoomDataSource
import com.hypergrapher.flove.core.network.ListenSignal
import com.hypergrapher.flove.core.network.runCatchingFlove
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoMap
import dagger.multibindings.StringKey
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.Duration
import javax.inject.Inject
import javax.inject.Singleton

/**
 * The session of both of us (docs/design/14-music.md 8): the invitation, who is there, the list, and the room in which
 * the two phones say "read again" and send hearts. What Spotify has to do about it is [InStep].
 */
@Singleton
@Suppress("TooManyFunctions") // one per thing a person can do
class ListenTogether
    @Inject
    constructor(
        private val source: ListenDataSource,
        private val rooms: ListenRoomDataSource,
        private val time: ServerClock,
        private val session: SessionRepository,
        private val currentCouple: CurrentCouple,
        foreground: ForegroundState,
        @ApplicationScope private val scope: CoroutineScope,
    ) {
        internal var backoff = Backoff()

        private data class Known(
            val session: ListenSession? = null,
            val me: String? = null,
        )

        private val known = MutableStateFlow(Known())
        private val pages = MutableStateFlow(0)
        private val offlineState = MutableStateFlow(false)
        private val outgoing = MutableSharedFlow<ListenSignal>(extraBufferCapacity = BUFFER)
        private val heartsIn = MutableSharedFlow<Unit>(extraBufferCapacity = BUFFER)

        /** The last session, also when it is over; null before the first one and after signing out. */
        val state: StateFlow<ListenSession?> =
            combine(known, session.state) { known, signedIn ->
                known.session?.takeIf { known.me != null && known.me == signedIn.user() }
            }.stateIn(scope, SharingStarted.Eagerly, null)

        /** My last change didn't get through. */
        val offline: StateFlow<Boolean> = offlineState.asStateFlow()

        /** Hearts of my partner, as they fly in. */
        val hearts: SharedFlow<Unit> = heartsIn.asSharedFlow()

        /** My phone takes part: both said yes, and I have been on the page. */
        val listening: StateFlow<Boolean> =
            combine(state, session.state) { now, signedIn -> now != null && now.joined && signedIn.user() in now.here }
                .stateIn(scope, SharingStarted.Eagerly, false)

        /** The invitation that waits for my answer, until it runs out: a feed row is "needs you" that long. */
        @OptIn(ExperimentalCoroutinesApi::class)
        val asksMe: Flow<String?> =
            state
                .flatMapLatest { now ->
                    flow {
                        val asks = now != null && now.invites(me, time.now())
                        emit(now?.id?.takeIf { asks })
                        if (now != null && asks) {
                            delay(Duration.between(time.now(), now.createdAt + ListenSession.INVITATION).toMillis())
                            emit(null)
                        }
                    }
                }.distinctUntilChanged()

        init {
            // an invitation may have come while Flove was closed
            scope.launch {
                combine(currentCouple.coupleId, foreground.isForeground) { couple, front -> couple != null && front }
                    .distinctUntilChanged()
                    .collectLatest { on -> if (on) refresh() }
            }
            @OptIn(ExperimentalCoroutinesApi::class)
            scope.launch {
                combine(
                    currentCouple.coupleId,
                    foreground.isForeground,
                    pages.map { it > 0 }.distinctUntilChanged(),
                    listening,
                ) { couple, inFront, onPage, taking -> couple.takeIf { inFront && (onPage || taking) } }
                    .distinctUntilChanged()
                    .collectLatest { couple -> if (couple != null) stayInRoom(couple) }
            }
            scope.launch {
                combine(foreground.isForeground, listening) { front, on -> on && !front }
                    .distinctUntilChanged()
                    .collectLatest { away ->
                        if (away) {
                            delay(AWAY_MS)
                            leave()
                        }
                    }
            }
        }

        private fun SessionState.user(): String? = (this as? SessionState.SignedIn)?.userId

        val me: String? get() = session.state.value.user()

        /** The page is open while this runs. */
        suspend fun stay(): Nothing {
            pages.update { it + 1 }
            try {
                awaitCancellation()
            } finally {
                pages.update { it - 1 }
            }
        }

        private suspend fun stayInRoom(couple: String): Unit =
            coroutineScope {
                launch {
                    while (true) {
                        refresh(here = true)
                        delay(HERE_MS)
                    }
                }
                var attempt = 0
                while (true) {
                    try {
                        rooms.room(couple, outgoing).collect { signal ->
                            attempt = 0
                            when (signal) {
                                ListenSignal.Heart -> {
                                    heartsIn.tryEmit(Unit)
                                }

                                ListenSignal.Again -> {
                                    refresh(here = true)
                                }

                                ListenSignal.Open -> {
                                    // a new connection may be a new network with another way to the server
                                    launch { time.measure(source::serverTime) }
                                    refresh(here = true)
                                }
                            }
                        }
                        return@coroutineScope
                    } catch (e: CancellationException) {
                        throw e
                    } catch (
                        @Suppress("TooGenericExceptionCaught") _: Exception,
                    ) {
                        // the look every 30 seconds keeps us together until the room opens again
                        delay(backoff.delayFor(attempt++))
                    }
                }
            }

        suspend fun refresh(here: Boolean = false) {
            val user = me ?: return
            val answer = runCatchingFlove { source.session(here) }
            offlineState.value = answer is Outcome.Failure
            if (answer is Outcome.Success) keep(user, answer.value)
        }

        private fun keep(
            user: String,
            answer: ListenSession?,
        ) = known.update { old ->
            val before = old.session.takeIf { old.me == user }
            Known(if (answer == null) null else before?.orNewer(answer) ?: answer, user)
        }

        /** An invitation. Said while my partner's waits, it is my yes; while we listen, [song] plays now. */
        suspend fun invite(
            song: PlayableSong,
            positionMs: Long = 0,
        ): Outcome<Unit> = tell { source.invite(song, positionMs) }

        suspend fun join(): Outcome<Unit> = tell { source.join() }

        /** Pause and play move at once here; my partner follows. */
        suspend fun play(positionMs: Long? = null): Outcome<Unit> = steer(ListenAction.Play, positionMs)

        suspend fun pause(positionMs: Long? = null): Outcome<Unit> = steer(ListenAction.Pause, positionMs)

        suspend fun seekTo(positionMs: Long): Outcome<Unit> = steer(ListenAction.Seek, positionMs)

        private suspend fun steer(
            action: ListenAction,
            positionMs: Long?,
        ): Outcome<Unit> {
            val now = time.now()
            val at = positionMs ?: state.value?.positionAt(now)
            known.update { old ->
                val session = old.session?.takeIf { it.state == ListenState.On } ?: return@update old
                val playing = if (action == ListenAction.Seek) session.playing else action == ListenAction.Play
                old.copy(session = session.copy(playing = playing, positionMs = at ?: 0, changedAt = now))
            }
            return tell { source.set(action, at) }
        }

        /** [seq]: the state I saw, so both of us pressing Next at once is one song further. */
        suspend fun next(seq: Int? = state.value?.seq): Outcome<Unit> =
            tell { source.set(ListenAction.Next, seq = seq) }

        suspend fun ready(seq: Int): Outcome<Unit> = tell { source.set(ListenAction.Ready, seq = seq) }

        suspend fun startAnyway(): Outcome<Unit> = tell { source.set(ListenAction.Start) }

        suspend fun add(song: PlayableSong): Outcome<Unit> = tell { source.queue(song) }

        suspend fun fill(): Outcome<Unit> = tell { source.fill() }

        suspend fun drop(id: String): Outcome<Unit> = tell { source.drop(id) }

        /** I go, I take my invitation back, or I say "Not now". My partner's music plays on. */
        suspend fun leave(): Outcome<Unit> {
            if (state.value?.state.let { it == null || it == ListenState.Over }) return Outcome.Success(Unit)
            return tell { source.leave() }
        }

        suspend fun keepSongs(): Outcome<Int> = runCatchingFlove { source.keep() }

        fun sendHeart() {
            outgoing.tryEmit(ListenSignal.Heart)
        }

        private suspend fun tell(call: suspend () -> ListenSession?): Outcome<Unit> {
            val user = me ?: return Outcome.Failure(FloveError.Unauthorized)
            return when (val answer = runCatchingFlove { call() }) {
                is Outcome.Success -> {
                    offlineState.value = false
                    keep(user, answer.value)
                    outgoing.tryEmit(ListenSignal.Again)
                    Outcome.Success(Unit)
                }

                is Outcome.Failure -> {
                    offlineState.value = answer.error == FloveError.Network
                    // it ended meanwhile, or my partner was faster
                    if (answer.error != FloveError.Network) refresh()
                    answer
                }
            }
        }

        private companion object {
            const val BUFFER = 8
            const val HERE_MS = 30_000L
            const val AWAY_MS = 60_000L
        }
    }

@Singleton
class ListenSyncAction
    @Inject
    constructor(
        private val together: ListenTogether,
    ) : SyncAction {
        override suspend fun refresh(coupleId: String) = together.refresh()
    }

@Module
@InstallIn(SingletonComponent::class)
abstract class ListenSyncModule {
    @Binds
    @IntoMap
    @StringKey("listen_invite")
    abstract fun invited(impl: ListenSyncAction): SyncAction

    @Binds
    @IntoMap
    @StringKey("listen_joined")
    abstract fun joined(impl: ListenSyncAction): SyncAction

    @Binds
    @IntoMap
    @StringKey("listen_changed")
    abstract fun changed(impl: ListenSyncAction): SyncAction
}
