package com.hypergrapher.flove.core.network

import com.hypergrapher.flove.core.model.location.GeoPoint
import com.hypergrapher.flove.core.model.location.LocationState
import com.hypergrapher.flove.core.model.location.PlaceFor
import com.hypergrapher.flove.core.model.location.PlaceIcon
import com.hypergrapher.flove.core.model.location.ShareMode
import io.github.jan.supabase.postgrest.postgrest
import io.github.jan.supabase.postgrest.query.filter.FilterOperator
import io.github.jan.supabase.postgrest.rpc
import io.github.jan.supabase.realtime.PostgresAction
import io.github.jan.supabase.realtime.RealtimeChannel
import io.github.jan.supabase.realtime.channel
import io.github.jan.supabase.realtime.postgresChangeFlow
import io.github.jan.supabase.realtime.realtime
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.time.Instant
import javax.inject.Inject
import kotlin.time.Duration.Companion.seconds

/** What the editor of a place sends. */
data class PlaceDraft(
    val name: String,
    val icon: PlaceIcon,
    val point: GeoPoint,
    val radiusM: Int,
    val who: PlaceFor,
    val active: Boolean = true,
)

/** Location and places (M20, docs/design/02-backend.md 4.11). Who may see what is decided on the server. */
@Suppress("TooManyFunctions") // one per server function
interface LocationDataSource {
    suspend fun state(): LocationState

    /** My yes or no; a no deletes my position. [mode] null keeps the mode. */
    suspend fun setConsent(
        consented: Boolean,
        mode: ShareMode?,
    ): LocationState

    /** Asks my partner once more; `LIMIT_REACHED:ask_pace` within 12 hours of the last time. */
    suspend fun ask()

    suspend fun pause(paused: Boolean): LocationState

    /** False when nothing is shared any more, so the phone stops. */
    suspend fun report(
        point: GeoPoint,
        accuracyM: Float,
        battery: Int?,
        expiresAt: Instant?,
    ): Boolean

    /** Starts a trip and returns when it ends at the latest. */
    suspend fun startTrip(): Instant

    suspend fun stopTrip()

    suspend fun createPlace(place: PlaceDraft): String

    suspend fun updatePlace(
        id: String,
        place: PlaceDraft,
    )

    suspend fun deletePlace(id: String)

    /** False when the server did not want it: a repeat, too old, or nothing is shared. */
    suspend fun reportPlaceEvent(
        placeId: String,
        arrived: Boolean,
        at: Instant,
    ): Boolean

    /**
     * Something changed in the couple's positions or consents. Collecting opens the channel, so only the map does it,
     * and only while it is on screen. Throws when the connection drops.
     */
    fun signals(coupleId: String): Flow<Unit>
}

private val locationJson = Json { ignoreUnknownKeys = true }
private val SUBSCRIBE_WITHIN = 15.seconds

@Suppress("TooManyFunctions") // one per server function
class SupabaseLocationDataSource
    @Inject
    constructor(
        private val supabase: FloveSupabase,
    ) : LocationDataSource {
        private val postgrest get() = checkNotNull(supabase.client) { "Backend not configured" }.postgrest

        private suspend fun call(
            function: String,
            args: JsonObjectBuilder.() -> Unit = {},
        ): String = postgrest.rpc(function, buildJsonObject(args)).data

        private fun state(text: String) = locationJson.decodeFromString(LocationState.serializer(), text)

        override suspend fun state(): LocationState = state(call("location_state"))

        override suspend fun setConsent(
            consented: Boolean,
            mode: ShareMode?,
        ): LocationState =
            state(
                call("set_location_consent") {
                    put("p_consented", consented)
                    if (mode != null) put("p_mode", mode.id)
                },
            )

        override suspend fun ask() {
            call("ask_location_consent")
        }

        override suspend fun pause(paused: Boolean): LocationState =
            state(call("pause_location") { put("p_paused", paused) })

        override suspend fun report(
            point: GeoPoint,
            accuracyM: Float,
            battery: Int?,
            expiresAt: Instant?,
        ): Boolean =
            call("report_location") {
                put("p_lat", point.lat)
                put("p_lng", point.lng)
                put("p_accuracy", accuracyM)
                if (battery != null) put("p_battery", battery)
                if (expiresAt != null) put("p_expires_at", expiresAt.toString())
            }.toBoolean()

        override suspend fun startTrip(): Instant = parseInstant(call("start_on_my_way").trim('"'))

        override suspend fun stopTrip() {
            call("stop_on_my_way")
        }

        private fun JsonObjectBuilder.place(place: PlaceDraft) {
            put("p_name", place.name)
            put("p_lat", place.point.lat)
            put("p_lng", place.point.lng)
            put("p_radius_m", place.radiusM)
            put("p_who", place.who.id)
            put("p_icon", place.icon.id)
        }

        override suspend fun createPlace(place: PlaceDraft): String = call("create_place") { place(place) }.trim('"')

        override suspend fun updatePlace(
            id: String,
            place: PlaceDraft,
        ) {
            call("update_place") {
                put("p_place", id)
                place(place)
                put("p_active", place.active)
            }
        }

        override suspend fun deletePlace(id: String) {
            call("delete_place") { put("p_place", id) }
        }

        override suspend fun reportPlaceEvent(
            placeId: String,
            arrived: Boolean,
            at: Instant,
        ): Boolean =
            call("report_place_event") {
                put("p_place", placeId)
                put("p_kind", if (arrived) "arrive" else "leave")
                put("p_at", at.toString())
            }.toBoolean()

        override fun signals(coupleId: String): Flow<Unit> {
            val client = supabase.client ?: return emptyFlow()
            return callbackFlow {
                val channel = client.channel("location-$coupleId")
                val changes =
                    listOf("live_locations", "location_consent").map { name ->
                        channel.postgresChangeFlow<PostgresAction>(schema = "public") {
                            table = name
                            filter("couple_id", FilterOperator.EQ, coupleId)
                        }
                    }
                val jobs =
                    changes.map { flow -> launch { flow.collect { trySend(Unit) } } } +
                        // joined, or joined again after a gap: something may have been missed
                        launch {
                            channel.status.collect { if (it == RealtimeChannel.Status.SUBSCRIBED) trySend(Unit) }
                        }
                try {
                    withTimeout(SUBSCRIBE_WITHIN) { channel.subscribe(blockUntilSubscribed = true) }
                } catch (e: TimeoutCancellationException) {
                    throw java.io.IOException("Realtime subscribe timed out", e)
                }
                try {
                    awaitClose()
                } finally {
                    jobs.forEach { it.cancel() }
                    withContext(NonCancellable) { runCatching { client.realtime.removeChannel(channel) } }
                }
            }
        }
    }
