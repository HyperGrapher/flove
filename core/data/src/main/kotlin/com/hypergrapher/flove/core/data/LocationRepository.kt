package com.hypergrapher.flove.core.data

import com.hypergrapher.flove.core.common.Clock
import com.hypergrapher.flove.core.common.FloveError
import com.hypergrapher.flove.core.common.Outcome
import com.hypergrapher.flove.core.common.map
import com.hypergrapher.flove.core.database.GameDocumentEntity
import com.hypergrapher.flove.core.database.GamesDao
import com.hypergrapher.flove.core.model.SessionState
import com.hypergrapher.flove.core.model.location.GeoPoint
import com.hypergrapher.flove.core.model.location.LocationState
import com.hypergrapher.flove.core.model.location.ShareMode
import com.hypergrapher.flove.core.model.location.SharedPosition
import com.hypergrapher.flove.core.network.LocationDataSource
import com.hypergrapher.flove.core.network.PlaceDraft
import com.hypergrapher.flove.core.network.runCatchingFlove
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoMap
import dagger.multibindings.Multibinds
import dagger.multibindings.StringKey
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.Json
import java.time.Instant
import java.util.concurrent.atomic.AtomicLong
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Told after every answer of the server about location, also when a push woke the app in the background: the phone's
 * geofences follow it (`core:location`).
 */
fun interface LocationListener {
    suspend fun onState(state: LocationState?)
}

/**
 * Who shares, where we are and our places (docs/design/06-location.md). Consent and places are cached in Room; where
 * somebody is stays in memory only, so no position outlives the app on a phone.
 */
@Singleton
@Suppress("TooManyFunctions") // the calls of one server area
class LocationRepository
    @Inject
    constructor(
        private val source: LocationDataSource,
        private val dao: GamesDao,
        private val session: SessionRepository,
        private val couple: CurrentCouple,
        private val premium: PremiumRepository,
        private val clock: Clock,
        private val listeners: dagger.Lazy<Set<@JvmSuppressWildcards LocationListener>> = dagger.Lazy { emptySet() },
    ) {
        internal var backoff = Backoff()
        private val json = Json { ignoreUnknownKeys = true }

        private data class Positions(
            val coupleId: String? = null,
            val mine: SharedPosition? = null,
            val partner: SharedPosition? = null,
        )

        private val positions = MutableStateFlow(Positions())

        /** Answers can overtake each other; see [keep]. */
        private val order = AtomicLong()
        private val writing = Mutex()
        private var newest = 0L

        private fun me(): String? = (session.state.value as? SessionState.SignedIn)?.userId

        /**
         * Null until the first answer on this phone. Without premium nothing is active, whatever was cached: the
         * server has already deleted the positions.
         */
        val state: Flow<LocationState?> =
            combine(
                dao.observeDocument(KEY).distinctUntilChanged().map { decode(it) },
                positions,
                premium.state.map { it.isPremium }.distinctUntilChanged(),
                couple.coupleId.distinctUntilChanged(),
            ) { cached, where, isPremium, coupleId ->
                if (cached == null || coupleId == null) return@combine null
                val shared = isPremium && cached.active && where.coupleId == coupleId
                cached.copy(
                    active = cached.active && isPremium,
                    me = cached.me.copy(position = where.mine.takeIf { shared }),
                    partner = cached.partner.copy(position = where.partner.takeIf { shared }),
                )
            }.distinctUntilChanged()

        suspend fun refresh(): Outcome<Unit> = keep(looks = true) { source.state() }

        /** My yes or no. A no deletes my position on the server. */
        suspend fun setConsent(
            consented: Boolean,
            mode: ShareMode? = null,
        ): Outcome<Unit> = keep { source.setConsent(consented, mode) }

        suspend fun pause(paused: Boolean): Outcome<Unit> = keep { source.pause(paused) }

        /** "Remind Deniz". */
        suspend fun ask(): Outcome<Unit> = runCatchingFlove { source.ask() }.alsoRefresh()

        /** Tells where I am. False (nothing is shared any more) also refetches, so every screen knows. */
        suspend fun report(
            point: GeoPoint,
            accuracyM: Float,
            battery: Int?,
            expiresAt: Instant? = null,
        ): Outcome<Boolean> {
            val result = runCatchingFlove { source.report(point, accuracyM, battery, expiresAt) }
            if (result is Outcome.Success) {
                if (result.value) {
                    val mine = SharedPosition(point.lat, point.lng, accuracyM, battery, clock.now())
                    positions.value = positions.value.copy(mine = mine)
                } else {
                    refresh()
                }
            }
            return result
        }

        suspend fun startTrip(): Outcome<Instant> = runCatchingFlove { source.startTrip() }.alsoRefresh()

        suspend fun stopTrip(): Outcome<Unit> = runCatchingFlove { source.stopTrip() }.alsoRefresh()

        suspend fun savePlace(
            id: String?,
            place: PlaceDraft,
        ): Outcome<Unit> =
            runCatchingFlove {
                if (id == null) source.createPlace(place) else source.updatePlace(id, place)
            }.map { }.alsoRefresh()

        suspend fun deletePlace(id: String): Outcome<Unit> = runCatchingFlove { source.deletePlace(id) }.alsoRefresh()

        suspend fun reportPlaceEvent(
            placeId: String,
            arrived: Boolean,
            at: Instant,
        ): Outcome<Boolean> = runCatchingFlove { source.reportPlaceEvent(placeId, arrived, at) }.alsoRefresh()

        /**
         * Keeps everything fresh while the map is on screen: a realtime channel of its own, and a look once a minute,
         * because a position that ran out sends no signal.
         */
        suspend fun watch() =
            coroutineScope {
                launch {
                    while (true) {
                        refresh()
                        delay(LOOK_AGAIN_MS)
                    }
                }
                var attempt = 0
                while (true) {
                    val coupleId = couple.coupleId.first { it != null } ?: continue
                    try {
                        source.signals(coupleId).conflate().collect {
                            attempt = 0
                            refresh()
                            delay(BATCH_WINDOW_MS)
                        }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (
                        @Suppress("TooGenericExceptionCaught") _: Exception,
                    ) {
                        // the connection dropped: open it again below
                    }
                    delay(backoff.delayFor(attempt++))
                }
            }

        /** What the phone knew last, for work that runs without a screen. */
        suspend fun current(): LocationState? = state.first()

        private suspend fun <T> Outcome<T>.alsoRefresh(): Outcome<T> =
            also { if (it is Outcome.Success || it.error() in STALE) refresh() }

        private fun Outcome<*>.error(): FloveError? = (this as? Outcome.Failure)?.error

        @Suppress("ReturnCount") // each early return is one reason not to keep it
        private suspend fun keep(
            looks: Boolean = false,
            fetch: suspend () -> LocationState,
        ): Outcome<Unit> {
            val user = me() ?: return Outcome.Failure(FloveError.Unauthorized)
            val coupleId = couple.coupleId.first()
            // a look is as old as its question, a change as new as its answer
            val asked = order.incrementAndGet()
            val fetched = runCatchingFlove { fetch() }
            if (fetched !is Outcome.Success) return fetched as Outcome.Failure
            val turn = if (looks) asked else order.incrementAndGet()
            val state = fetched.value
            val bare = state.copy(me = state.me.copy(position = null), partner = state.partner.copy(position = null))
            val text = json.encodeToString(LocationState.serializer(), bare)
            writing.withLock {
                // something newer was faster: this answer must not bring back what was changed since
                if (turn < newest) return Outcome.Success(Unit)
                val kept = dao.putIf({ me() == user }, GameDocumentEntity(KEY, text, clock.now().toEpochMilli()))
                if (!kept) return Outcome.Failure(FloveError.Unauthorized)
                newest = turn
                positions.value = Positions(coupleId, state.me.position, state.partner.position)
            }
            listeners.get().forEach { it.onState(current()) }
            return Outcome.Success(Unit)
        }

        private fun decode(text: String?): LocationState? =
            text?.let { runCatching { json.decodeFromString(LocationState.serializer(), it) }.getOrNull() }

        private companion object {
            const val KEY = "location"
            const val LOOK_AGAIN_MS = 60_000L

            /** The other phone was faster; what I see is old. */
            val STALE = setOf(FloveError.NotFound, FloveError.Conflict, FloveError.PremiumRequired)
        }
    }

/** A consent, a pause or a place changed on the other phone, or somebody arrived. */
@Singleton
class LocationSyncAction
    @Inject
    constructor(
        private val location: LocationRepository,
    ) : SyncAction {
        override suspend fun refresh(coupleId: String) {
            location.refresh()
        }
    }

@Module
@InstallIn(SingletonComponent::class)
abstract class LocationSyncModule {
    @Multibinds
    abstract fun listeners(): Set<@JvmSuppressWildcards LocationListener>

    @Binds
    @IntoMap
    @StringKey("location_consent_changed")
    abstract fun consent(impl: LocationSyncAction): SyncAction

    @Binds
    @IntoMap
    @StringKey("location_changed")
    abstract fun changed(impl: LocationSyncAction): SyncAction

    @Binds
    @IntoMap
    @StringKey("place_arrive")
    abstract fun arrived(impl: LocationSyncAction): SyncAction

    @Binds
    @IntoMap
    @StringKey("place_leave")
    abstract fun left(impl: LocationSyncAction): SyncAction

    @Binds
    @IntoMap
    @StringKey("trip_started")
    abstract fun tripStarted(impl: LocationSyncAction): SyncAction

    @Binds
    @IntoMap
    @StringKey("trip_near")
    abstract fun tripNear(impl: LocationSyncAction): SyncAction

    @Binds
    @IntoMap
    @StringKey("trip_arrived")
    abstract fun tripArrived(impl: LocationSyncAction): SyncAction
}
