package com.hypergrapher.flove.core.data

import com.hypergrapher.flove.core.model.SessionState
import com.hypergrapher.flove.core.network.CardFlip
import com.hypergrapher.flove.core.network.GamePlace
import com.hypergrapher.flove.core.network.GamesRoomDataSource
import com.hypergrapher.flove.core.network.GamesRoomEvent
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

/** Where my partner is right now: in a round, or on Home or Explore. */
data class PartnerPlace(
    val roundId: String?,
)

/**
 * Who has Home, Explore or a round open right now, and the cards that open for both at once
 * (docs/design/13-explore-games.md
 * §8). The room is only open while one of those is on (and the app in front); it is never needed to play.
 */
@Singleton
class GamesLive
    @Inject
    constructor(
        private val rooms: GamesRoomDataSource,
        private val games: GamesRepository,
        private val session: SessionRepository,
        currentCouple: CurrentCouple,
        foreground: ForegroundState,
        @ApplicationScope scope: CoroutineScope,
    ) {
        internal var backoff = Backoff()

        /** The game screens I am on, the newest last (Explore stays under a round on top of it). */
        private val screens = MutableStateFlow<List<Place>>(emptyList())
        private val partnerState = MutableStateFlow<PartnerPlace?>(null)
        private val outgoing = MutableSharedFlow<CardFlip>(extraBufferCapacity = BUFFER)
        private val incoming = MutableSharedFlow<CardFlip>(extraBufferCapacity = BUFFER)

        private val hereState = MutableStateFlow(false)

        /** Null while my partner has no game screen open; being on Home is not an invitation to play. */
        val partner: StateFlow<PartnerPlace?> = partnerState.asStateFlow()

        /** My partner has Flove open: Home, Explore or a round. */
        val partnerHere: StateFlow<Boolean> = hereState.asStateFlow()

        /** Cards the partner's phone just turned; the round is fetched before this is sent on. */
        val flips: SharedFlow<CardFlip> = incoming.asSharedFlow()

        private class Place(
            val screen: String,
            val roundId: String?,
        )

        init {
            @OptIn(ExperimentalCoroutinesApi::class)
            scope.launch {
                combine(
                    currentCouple.coupleId,
                    session.state,
                    foreground.isForeground,
                    screens.map { it.isNotEmpty() }.distinctUntilChanged().lingering(),
                ) { couple, state, inFront, playing ->
                    val user = (state as? SessionState.SignedIn)?.userId
                    val open = inFront && playing
                    if (couple != null && user != null && open) couple to user else null
                }.distinctUntilChanged()
                    .flatMapLatest { key -> key?.let { (couple, user) -> room(couple, user) } ?: flowOf(emptyList()) }
                    .collect { places ->
                        val games = places.filter { it.screen != GamePlace.HOME }
                        // two places while a screen changes: a round says more than Explore
                        val place = games.firstOrNull { it.roundId != null } ?: games.firstOrNull()
                        partnerState.value = place?.let { PartnerPlace(it.roundId) }
                        hereState.value = places.isNotEmpty()
                    }
            }
        }

        /** Moving from one game screen to the next must not leave the room in between. */
        @OptIn(ExperimentalCoroutinesApi::class)
        private fun Flow<Boolean>.lingering(): Flow<Boolean> =
            flatMapLatest { on ->
                flow {
                    if (!on) delay(LINGER_MS)
                    emit(on)
                }
            }.distinctUntilChanged()

        /** Shows me on a game screen while it runs; call it from the screen and cancel it when the screen goes. */
        suspend fun stay(roundId: String? = null): Nothing =
            stay(Place(if (roundId == null) GamePlace.EXPLORE else GamePlace.ROUND, roundId))

        /** Home is a place too (D-231): both see that the other one has Flove open. */
        suspend fun stayOnHome(): Nothing = stay(Place(GamePlace.HOME, null))

        private suspend fun stay(place: Place): Nothing {
            screens.update { it + place }
            try {
                kotlinx.coroutines.awaitCancellation()
            } finally {
                screens.update { it - place }
            }
        }

        fun flip(
            roundId: String,
            promptId: String,
        ) {
            outgoing.tryEmit(CardFlip(roundId, promptId))
        }

        private fun room(
            coupleId: String,
            me: String,
        ): Flow<List<GamePlace>> =
            flow {
                val here = screens.map { it.lastOrNull() }.filterNotNull().map { GamePlace(me, it.screen, it.roundId) }
                var attempt = 0
                while (true) {
                    try {
                        rooms.room(coupleId, here.distinctUntilChanged(), outgoing).collect { event ->
                            attempt = 0
                            when (event) {
                                is GamesRoomEvent.Present -> {
                                    emit(event.places.filter { it.user != me })
                                }

                                is GamesRoomEvent.Flip -> {
                                    games.refreshRound(event.flip.roundId)
                                    incoming.emit(event.flip)
                                }
                            }
                        }
                        return@flow
                    } catch (e: CancellationException) {
                        throw e
                    } catch (
                        @Suppress("TooGenericExceptionCaught") _: Exception,
                    ) {
                        // presence is a nicety: nobody is shown until the room opens again
                        emit(emptyList())
                        delay(backoff.delayFor(attempt++))
                    }
                }
            }

        private companion object {
            const val BUFFER = 8
            const val LINGER_MS = 3_000L
        }
    }
