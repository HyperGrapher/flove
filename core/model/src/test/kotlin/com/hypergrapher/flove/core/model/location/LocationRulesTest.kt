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
    fun `together is 50 metres, or as far as the phones may be wrong`() {
        assertTrue(Together.holds(50.0, 5f, 5f))
        assertFalse(Together.holds(51.0, 5f, 5f))
        assertTrue(Together.holds(100.0, 60f, 60f))
        assertTrue(Together.holds(150.0, 2000f, 5f))
        assertFalse("never more than 150 m", Together.holds(151.0, 2000f, 2000f))
    }

    @Test
    fun `the background works for a trip and for always, and rests while my partner pauses`() {
        val always = LocationSide(consented = true, mode = ShareMode.Always)
        val partner = LocationSide(consented = true)
        val state = LocationState(active = true, me = always, partner = partner)

        fun task(
            state: LocationState?,
            allTheTime: Boolean = true,
        ) = BackgroundRules.task(state, now, allTheTime)
        assertEquals(BackgroundTask.Always, task(state))
        assertNull("Android has to allow it", task(state, allTheTime = false))
        val waits = state.copy(active = false, partner = partner.copy(paused = true))
        assertEquals(BackgroundTask.Wait, task(waits))
        assertNull(task(state.copy(active = false, me = always.copy(paused = true))))
        assertNull("premium ended", task(state.copy(active = false)))
        assertNull(task(state.copy(me = always.copy(mode = ShareMode.Live))))
        assertNull(task(null))

        val trip =
            always.copy(mode = ShareMode.OnMyWay, modeAfter = ShareMode.Always, tripUntil = now + Duration.ofHours(1))
        assertEquals(BackgroundTask.Trip, task(state.copy(me = trip)))
        assertEquals("a trip needs no more", BackgroundTask.Trip, task(state.copy(me = trip), allTheTime = false))
        assertEquals("time is up", BackgroundTask.Always, task(state.copy(me = trip.copy(tripUntil = now))))
        assertNull(task(state.copy(me = trip.copy(tripUntil = now, modeAfter = null))))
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
    fun `the open app reports in every mode but only on my way`() {
        val state = LocationState(active = true)
        assertTrue(LiveRules.reports(state, now))
        assertTrue(LiveRules.reports(state.copy(me = LocationSide(mode = ShareMode.Always)), now))
        assertFalse(LiveRules.reports(state.copy(active = false), now))
        assertFalse(LiveRules.reports(state.copy(me = LocationSide(mode = ShareMode.OnMyWay)), now))
        assertFalse(LiveRules.reports(null, now))
    }

    @Test
    fun `a position is read as a phone reports it, with decimals`() {
        val text = """{"lat":52.5,"lng":13.4,"accuracy_m":14.742,"updated_at":"2026-12-23T11:58:00Z"}"""
        val position = Json.decodeFromString<SharedPosition>(text)
        assertEquals(14.742f, position.accuracyM)
        assertFalse(position.rough)
    }

    @Test
    fun `the server's state is read, also with things this version does not know`() {
        val text =
            """{"active":true,"places_enabled":true,"asked":false,"new":1,
            "me":{"consented":true,"mode":"on_my_way","mode_after":"always","paused":false,"asked_at":null,"trip_started_at":null,
            "trip_until":"2026-12-23T13:00:00+00:00","position":null,"at_place":null},
            "partner":{"consented":true,"mode":"live","paused":false,"position":{"lat":52.5,"lng":13.4,
            "accuracy_m":1500,"battery":64,"updated_at":"2026-12-23T11:58:00.123456+00:00"},
            "at_place":{"id":"p","since":"2026-12-23T08:12:00+00:00"}},
            "places":[{"id":"p","name":"Work","icon":"rocket","lat":52.5,"lng":13.4,"radius_m":300,"active":true,
            "who":"partner"}]}"""
        val state = Json { ignoreUnknownKeys = true }.decodeFromString(LocationState.serializer(), text)
        assertTrue(state.me.onTrip(now))
        assertEquals(ShareMode.OnMyWay, state.me.modeAt(now))
        assertEquals(ShareMode.Always, state.me.modeAt(now + Duration.ofHours(2)))
        assertFalse(state.me.onTrip(now + Duration.ofHours(2)))
        assertTrue(state.partner.position!!.rough)
        assertEquals(PlaceIcon.Pin, state.places.single().picture)
        assertEquals(PlaceFor.Partner, state.places.single().who)
    }
}
