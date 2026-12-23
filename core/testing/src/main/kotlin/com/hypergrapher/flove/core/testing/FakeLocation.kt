package com.hypergrapher.flove.core.testing

import com.hypergrapher.flove.core.model.location.GeoPoint
import com.hypergrapher.flove.core.model.location.LocationState
import com.hypergrapher.flove.core.model.location.Place
import com.hypergrapher.flove.core.model.location.ShareMode
import com.hypergrapher.flove.core.model.location.SharedPosition
import com.hypergrapher.flove.core.network.LocationDataSource
import com.hypergrapher.flove.core.network.PlaceDraft
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.onCompletion
import kotlinx.coroutines.flow.onStart
import java.time.Duration
import java.time.Instant
import java.util.concurrent.CopyOnWriteArrayList

/** The location functions on an in-memory [current] state; the server's rules are only sketched. */
@Suppress("TooManyFunctions") // one per server function
class FakeLocationDataSource : LocationDataSource {
    var current = LocationState()
    val calls: MutableList<String> = CopyOnWriteArrayList()

    /** Every call fails with this until it is cleared. */
    var error: Throwable? = null
    var tripUntil: Instant = Instant.parse("2026-12-20T12:00:00Z")
    val signal = MutableSharedFlow<Unit>(extraBufferCapacity = 8)

    /** How many maps listen right now. */
    var listening = 0
    private var counter = 0

    private fun record(call: String) {
        error?.let { throw it }
        calls += call
    }

    private fun settled(next: LocationState): LocationState {
        val both = next.me.consented && next.partner.consented && !next.me.paused && !next.partner.paused
        current = next.copy(active = both)
        if (!both) current = current.copy(me = current.me.copy(position = null, tripUntil = null))
        return current
    }

    override suspend fun state(): LocationState {
        error?.let { throw it }
        return current
    }

    override suspend fun setConsent(
        consented: Boolean,
        mode: ShareMode?,
    ): LocationState {
        record("consent $consented ${mode?.id ?: "-"}")
        val me = current.me.copy(consented = consented, mode = mode ?: current.me.mode, paused = false)
        return settled(current.copy(asked = false, me = me))
    }

    override suspend fun ask() = record("ask")

    override suspend fun pause(paused: Boolean): LocationState {
        record("pause $paused")
        return settled(current.copy(me = current.me.copy(paused = paused)))
    }

    override suspend fun report(
        point: GeoPoint,
        accuracyM: Float,
        battery: Int?,
        expiresAt: Instant?,
    ): Boolean {
        record("report ${point.lat},${point.lng}")
        if (current.active) {
            val position = SharedPosition(point.lat, point.lng, accuracyM.toInt(), battery)
            current = current.copy(me = current.me.copy(position = position))
        }
        return current.active
    }

    override suspend fun startTrip(): Instant {
        record("start trip")
        val started = tripUntil - Duration.ofHours(2)
        current = current.copy(me = current.me.copy(tripStartedAt = started, tripUntil = tripUntil))
        return tripUntil
    }

    override suspend fun stopTrip() {
        record("stop trip")
        current = current.copy(me = current.me.copy(tripStartedAt = null, tripUntil = null))
    }

    private fun PlaceDraft.toPlace(id: String) = Place(id, name, icon.id, point.lat, point.lng, radiusM, active, who)

    override suspend fun createPlace(place: PlaceDraft): String {
        record("create place ${place.name}")
        val id = "place-${++counter}"
        current = current.copy(places = current.places + place.toPlace(id))
        return id
    }

    override suspend fun updatePlace(
        id: String,
        place: PlaceDraft,
    ) {
        record("update place ${place.name} ${place.active}")
        current = current.copy(places = current.places.map { if (it.id == id) place.toPlace(id) else it })
    }

    override suspend fun deletePlace(id: String) {
        record("delete place $id")
        current = current.copy(places = current.places.filterNot { it.id == id })
    }

    override suspend fun reportPlaceEvent(
        placeId: String,
        arrived: Boolean,
        at: Instant,
    ): Boolean {
        record("${if (arrived) "arrive" else "leave"} $placeId")
        return current.active
    }

    override fun signals(coupleId: String): Flow<Unit> = signal.onStart { listening++ }.onCompletion { listening-- }
}
