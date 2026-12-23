package com.hypergrapher.flove.core.model.location

import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Duration
import java.time.Instant
import java.util.Locale

class LocationRulesTest {
    private val now = Instant.parse("2026-12-23T12:00:00Z")
    private val gate = GeoPoint(52.5163, 13.3777)
    private val tower = GeoPoint(52.5208, 13.4094)

    private fun side(
        yes: Boolean,
        paused: Boolean = false,
    ) = LocationSide(consented = yes, paused = paused)

    @Test
    fun `sharing needs a yes from both`() {
        assertEquals(SharingState.Off, SharingState.of(side(false), side(false)))
        assertEquals(SharingState.OnlyMe, SharingState.of(side(true), side(false)))
        assertEquals(SharingState.OnlyPartner, SharingState.of(side(false), side(true)))
        assertEquals(SharingState.Both, SharingState.of(side(true), side(true)))
    }

    @Test
    fun `a pause keeps the lock open, and mine comes first`() {
        assertEquals(SharingState.PausedByMe, SharingState.of(side(true, paused = true), side(true)))
        assertEquals(SharingState.PausedByPartner, SharingState.of(side(true), side(true, paused = true)))
        assertEquals(SharingState.PausedByMe, SharingState.of(side(true, paused = true), side(true, paused = true)))
        assertTrue(SharingState.PausedByPartner.bothSaidYes)
        assertFalse(SharingState.OnlyMe.bothSaidYes)
        // somebody who paused and then took the yes back only shows as off
        assertEquals(SharingState.OnlyPartner, SharingState.of(side(false, paused = true), side(true)))
    }

    @Test
    fun `distance along the ground`() {
        assertEquals(2200.0, GeoMath.metres(gate, tower), 50.0)
        assertEquals(0.0, GeoMath.metres(gate, gate), 0.001)
    }

    @Test
    fun `the ring of a place is closed and has its radius`() {
        val ring = GeoMath.ring(gate, 200)
        assertEquals(ring.first(), ring.last())
        ring.forEach { assertEquals(200.0, GeoMath.metres(gate, it), 1.0) }
    }

    @Test
    fun `distances read the way people say them`() {
        fun en(m: Double) = DistanceText.of(m, Locale.ENGLISH)
        assertEquals("0 m", en(3.0))
        assertEquals("80 m", en(83.0))
        assertEquals("990 m", en(994.0))
        assertEquals("1.0 km", en(996.0))
        assertEquals("2.4 km", en(2449.0))
        assertEquals("10 km", en(9960.0))
        assertEquals("120 km", en(120_400.0))
        assertEquals("1,204 km", en(1_204_000.0))
        assertEquals("2,4 km", DistanceText.of(2400.0, Locale.GERMAN))
        assertEquals("1.204 km", DistanceText.of(1_204_000.0, Locale.GERMAN))
    }

    @Test
    fun `a trip ends when I am there, when time is up or when sharing stops`() {
        val until = now + Duration.ofHours(1)
        val near = GeoPoint(tower.lat + 0.001, tower.lng)
        assertNull(TripRules.end(now, until, gate, tower, sharing = true))
        assertNull(TripRules.end(now, until, gate, null, sharing = true))
        assertNull(TripRules.end(now, until, null, tower, sharing = true))
        assertEquals(TripRules.End.Arrived, TripRules.end(now, until, near, tower, sharing = true))
        assertEquals(TripRules.End.TimeUp, TripRules.end(until, until, gate, tower, sharing = true))
        assertEquals(TripRules.End.NotSharing, TripRules.end(now, until, near, tower, sharing = false))
    }

    private fun place(
        id: String,
        who: PlaceFor = PlaceFor.Both,
        active: Boolean = true,
        radius: Int = 200,
        name: String = "Home",
    ) = Place(id, name, "home", gate.lat, gate.lng, radius, active, who)

    @Test
    fun `this phone watches the places that are about me`() {
        val places =
            listOf(place("a"), place("b", PlaceFor.Me), place("c", PlaceFor.Partner), place("d", active = false))
        val state = LocationState(active = true, places = places)
        assertEquals(listOf("a", "b"), GeofenceRules.wanted(state).map { it.id })
        assertTrue(GeofenceRules.wanted(state.copy(active = false)).isEmpty())
        assertTrue(GeofenceRules.wanted(state.copy(placesEnabled = false)).isEmpty())
        assertTrue(GeofenceRules.wanted(null).isEmpty())
    }

    @Test
    fun `only what changed is registered again`() {
        val a = place("a")
        val known = mapOf("a" to GeofenceRules.signature(a), "gone" to "x")
        val same = GeofenceRules.diff(known, listOf(a.copy(name = "Our home")))
        assertTrue(same.add.isEmpty())
        assertEquals(listOf("gone"), same.remove)
        val bigger = GeofenceRules.diff(known - "gone", listOf(a.copy(radiusM = 400), place("b")))
        assertEquals(listOf("a", "b"), bigger.add.map { it.id })
        assertTrue(bigger.remove.isEmpty())
        assertTrue(GeofenceRules.diff(mapOf("a" to GeofenceRules.signature(a)), listOf(a)).nothing)
    }

    @Test
    fun `the open app reports only in live mode while we both share`() {
        val state = LocationState(active = true)
        assertTrue(LiveRules.reports(state))
        assertFalse(LiveRules.reports(state.copy(active = false)))
        assertFalse(LiveRules.reports(state.copy(me = LocationSide(mode = ShareMode.OnMyWay))))
        assertFalse(LiveRules.reports(null))
    }

    @Test
    fun `the server's state is read, also with things this version does not know`() {
        val text =
            """{"active":true,"places_enabled":true,"asked":false,"new":1,
            "me":{"consented":true,"mode":"on_my_way","paused":false,"asked_at":null,"trip_started_at":null,
            "trip_until":"2026-12-23T13:00:00+00:00","position":null,"at_place":null},
            "partner":{"consented":true,"mode":"live","paused":false,"position":{"lat":52.5,"lng":13.4,
            "accuracy_m":1500,"battery":64,"updated_at":"2026-12-23T11:58:00.123456+00:00"},
            "at_place":{"id":"p","since":"2026-12-23T08:12:00+00:00"}},
            "places":[{"id":"p","name":"Work","icon":"rocket","lat":52.5,"lng":13.4,"radius_m":300,"active":true,
            "who":"partner"}]}"""
        val state = Json { ignoreUnknownKeys = true }.decodeFromString(LocationState.serializer(), text)
        assertTrue(state.me.onTrip(now))
        assertFalse(state.me.onTrip(now + Duration.ofHours(2)))
        assertTrue(state.partner.position!!.rough)
        assertEquals(PlaceIcon.Pin, state.places.single().picture)
        assertEquals(PlaceFor.Partner, state.places.single().who)
    }
}
