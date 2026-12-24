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
import com.hypergrapher.flove.core.model.location.LocationWish
import com.hypergrapher.flove.core.model.location.ShareMode
import com.hypergrapher.flove.core.model.location.SharedPosition
import com.hypergrapher.flove.core.model.location.wishing
import com.hypergrapher.flove.core.network.LocationDataSource
import com.hypergrapher.flove.core.network.PlaceDraft
import com.hypergrapher.flove.core.network.runCatchingFlove
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoMap
import dagger.multibindings.IntoSet
import dagger.multibindings.Multibinds
import dagger.multibindings.StringKey
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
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
import kotlinx.coroutines.withContext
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

    /** There is no couple any more, which is not the same as "not read yet" (review M20 M5). */
    suspend fun onGone() = onState(null)
}

/** Sends what waits as soon as the phone is online, also when the app is closed by then. */
fun interface LocationSendLater {
    fun whenOnline()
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
        private val sendLater: LocationSendLater = LocationSendLater { },
    ) : CoupleGoneHook {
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

        /** One wish on its way to the server at a time. */
        private val sending = Mutex()

        private fun me(): String? = (session.state.value as? SessionState.SignedIn)?.userId

        /**
         * Null until the first answer on this phone. Without premium nothing is active, whatever was cached: the
         * server has already deleted the positions.
         */
        val state: Flow<LocationState?> =
            combine(
                combine(dao.observeDocument(KEY), dao.observeDocument(WISH), ::Pair).distinctUntilChanged(),
                positions,
                premium.state.map { it.isPremium }.distinctUntilChanged(),
                couple.coupleId.distinctUntilChanged(),
            ) { (document, wish), where, isPremium, coupleId ->
                val cached = decode(document)
                if (cached == null || coupleId == null) return@combine null
                val shared = isPremium && cached.active && where.coupleId == coupleId
                cached
                    .copy(
                        active = cached.active && isPremium,
                        me = cached.me.copy(position = where.mine.takeIf { shared }),
                        partner = cached.partner.copy(position = where.partner.takeIf { shared }),
                    ).wishing(wishOf(wish, coupleId)?.kind)
            }.distinctUntilChanged()

        suspend fun refresh(): Outcome<Unit> {
            sendWaiting()
            return look()
        }

        private suspend fun look(): Outcome<Unit> = keep(looks = true) { source.state() }

        /** My yes or no. A no deletes my position on the server, and counts at once, also offline. */
        suspend fun setConsent(
            consented: Boolean,
            mode: ShareMode? = null,
        ): Outcome<Unit> {
            if (!consented) return wish(LocationWish.Kind.No)
            takeBack(LocationWish.Kind.No)
            return afterWaiting { keep { source.setConsent(true, mode) } }
        }

        /** A pause counts at once, also offline; the server hears of it as soon as it can. */
        suspend fun pause(paused: Boolean): Outcome<Unit> {
            if (paused) return wish(LocationWish.Kind.Pause)
            val unsent = takeBack(LocationWish.Kind.Pause)
            val result = keep { source.pause(false) }
            if (!unsent || result.error() != FloveError.Network) return result
            // the server never heard of the pause, so there is nothing to undo
            tell()
            return Outcome.Success(Unit)
        }

        /** "Remind Deniz". */
        suspend fun ask(): Outcome<Unit> = runCatchingFlove { source.ask() }.alsoRefresh()

        /** Tells where I am. False (nothing is shared any more) also refetches, so every screen knows. */
        suspend fun report(
            point: GeoPoint,
            accuracyM: Float,
            battery: Int?,
            expiresAt: Instant? = null,
        ): Outcome<Boolean> {
            if (waiting() != null) return Outcome.Success(false)
            val result = runCatchingFlove { source.report(point, accuracyM, battery, expiresAt) }
            if (result is Outcome.Success) {
                if (result.value) {
                    val mine = SharedPosition(point.lat, point.lng, accuracyM, battery, clock.now())
                    positions.value = positions.value.copy(mine = mine)
                } else {
                    refresh()
                }
            }
            if (result.error() == FloveError.NotPaired) onCoupleGone()
            return result
        }

        suspend fun startTrip(): Outcome<Instant> =
            afterWaiting { runCatchingFlove { source.startTrip() }.alsoRefresh() }

        /** Counts at once, also offline. */
        suspend fun stopTrip(): Outcome<Unit> = wish(LocationWish.Kind.StopTrip)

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
        ): Outcome<Boolean> {
            // what the phone noticed before a pause it could not send yet is nobody's news any more
            if (waiting()?.kind in QUIET) return Outcome.Success(false)
            return runCatchingFlove { source.reportPlaceEvent(placeId, arrived, at) }.alsoRefresh()
        }

        // --- What I stopped and the server does not know yet (H1) ---

        private fun wishOf(
            text: String?,
            coupleId: String,
        ): LocationWish? =
            text
                ?.let { runCatching { json.decodeFromString(LocationWish.serializer(), it) }.getOrNull() }
                ?.takeIf { it.couple == coupleId && it.user == me() }

        private suspend fun waiting(): LocationWish? {
            val text = dao.document(WISH) ?: return null
            return couple.coupleId.first()?.let { wishOf(text, it) }
        }

        /**
         * Keeps the wish, tells this phone, then the server. The caller may be a service that ends because of it, so
         * none of this stops half way.
         */
        private suspend fun wish(kind: LocationWish.Kind): Outcome<Unit> =
            withContext(NonCancellable) {
                val user = me() ?: return@withContext Outcome.Failure(FloveError.Unauthorized)
                val coupleId = couple.coupleId.first() ?: return@withContext Outcome.Failure(FloveError.NotPaired)
                val text = json.encodeToString(LocationWish.serializer(), LocationWish(kind, user, coupleId))
                sending.withLock {
                    dao.putIf({ me() == user }, GameDocumentEntity(WISH, text, clock.now().toEpochMilli()))
                }
                sendLater.whenOnline()
                tell()
                val sent = send()
                if (sent is Outcome.Failure && sent.error !in REFUSALS) Outcome.Success(Unit) else sent
            }

        /** True when nothing waits (any more). */
        suspend fun sendWaiting(): Boolean {
            send()
            return waiting() == null
        }

        private suspend fun send(): Outcome<Unit> {
            val sent =
                sending.withLock {
                    val kind = waiting()?.kind ?: return Outcome.Success(Unit)
                    val result =
                        runCatchingFlove {
                            when (kind) {
                                LocationWish.Kind.Pause -> source.pause(true)
                                LocationWish.Kind.No -> source.setConsent(false, null)
                                LocationWish.Kind.StopTrip -> source.stopTrip()
                            }
                        }.map { }
                    if (result is Outcome.Success) {
                        settle(kind)
                    } else if (result.error() in REFUSALS) {
                        dao.remove(WISH)
                    }
                    result
                }
            if (sent is Outcome.Success || sent.error() in REFUSALS) look()
            return sent
        }

        /** The server knows: what counted here becomes what it said last, so nothing in between shows the old state. */
        private suspend fun settle(kind: LocationWish.Kind) =
            writing.withLock {
                newest = order.incrementAndGet()
                decode(dao.document(KEY))?.let {
                    val text = json.encodeToString(LocationState.serializer(), it.wishing(kind))
                    dao.put(GameDocumentEntity(KEY, text, clock.now().toEpochMilli()))
                }
                dao.remove(WISH)
            }

        private suspend fun takeBack(kind: LocationWish.Kind): Boolean =
            sending.withLock {
                (waiting()?.kind == kind).also { if (it) dao.remove(WISH) }
            }

        /** A change comes after what waits, or not at all: the server must hear them in this order. */
        private suspend fun <T> afterWaiting(call: suspend () -> Outcome<T>): Outcome<T> =
            if (sendWaiting()) call() else Outcome.Failure(FloveError.Network)

        private suspend fun tell() {
            val now = current()
            listeners.get().forEach { it.onState(now) }
        }

        /** Unpaired, by me or by my partner: nothing of it stays, neither here nor in the system's lists (M5). */
        override suspend fun onCoupleGone() {
            writing.withLock {
                newest = order.incrementAndGet()
                dao.remove(KEY)
                dao.remove(WISH)
                positions.value = Positions()
            }
            listeners.get().forEach { it.onGone() }
        }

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
            if (fetched !is Outcome.Success) {
                if (fetched.error() == FloveError.NotPaired) onCoupleGone()
                return fetched as Outcome.Failure
            }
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
            tell()
            return Outcome.Success(Unit)
        }

        private fun decode(text: String?): LocationState? =
            text?.let { runCatching { json.decodeFromString(LocationState.serializer(), it) }.getOrNull() }

        private companion object {
            const val KEY = "location"
            const val WISH = "location-wish"
            const val LOOK_AGAIN_MS = 60_000L

            /** The other phone was faster; what I see is old. */
            val STALE =
                setOf(FloveError.NotFound, FloveError.Conflict, FloveError.PremiumRequired, FloveError.NotPaired)

            /** An answer, not an accident: trying again would not change it. */
            val REFUSALS = STALE + FloveError.Forbidden

            val QUIET = setOf(LocationWish.Kind.Pause, LocationWish.Kind.No)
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
    @IntoSet
    abstract fun coupleGone(impl: LocationRepository): CoupleGoneHook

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
