package com.hypergrapher.flove.core.location

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.hypergrapher.flove.core.model.PremiumSource
import com.hypergrapher.flove.core.model.SessionState
import com.hypergrapher.flove.core.model.location.GeoPoint
import com.hypergrapher.flove.core.model.location.LocationSide
import com.hypergrapher.flove.core.model.location.LocationState
import com.hypergrapher.flove.core.model.location.Place
import com.hypergrapher.flove.core.model.location.PlaceFor
import com.hypergrapher.flove.core.model.location.ShareMode
import com.hypergrapher.flove.core.model.location.SharedPosition
import com.hypergrapher.flove.core.model.location.TripRules
import com.hypergrapher.flove.core.testing.FakeDeviceLocation
import com.hypergrapher.flove.core.testing.FakeTripControl
import com.hypergrapher.flove.core.testing.FeatureEnv
import com.hypergrapher.flove.core.testing.TEST_COUPLE
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.Duration

/** M20: when this phone reads its position, when a trip ends, and which circles the system watches. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
@OptIn(ExperimentalCoroutinesApi::class)
class DeviceRulesTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val here = GeoPoint(52.5, 13.4)
    private val home = Place("home", "Home", "home", 52.5, 13.4, 200, active = true, who = PlaceFor.Both)
    private val both =
        LocationState(
            active = true,
            me = LocationSide(consented = true),
            partner = LocationSide(consented = true, position = SharedPosition(52.52, 13.41, 12, 64)),
        )
    private val device = FakeDeviceLocation()

    private suspend fun TestScope.env(state: LocationState = both): FeatureEnv {
        val env = FeatureEnv(context, backgroundScope)
        env.session.state.first { it is SessionState.SignedIn }
        env.coupleSource.snapshot =
            TEST_COUPLE.copy(couple = TEST_COUPLE.couple!!.copy(premiumSource = PremiumSource.Test))
        env.couples.refresh()
        env.locationSource.current = state
        env.location.refresh()
        return env
    }

    /** Room answers on its own threads, so this waits in real time. */
    private suspend fun TestScope.until(
        what: String,
        met: () -> Boolean,
    ) {
        repeat(WAITS) {
            runCurrent()
            if (met()) return
            withContext(Dispatchers.IO) { Thread.sleep(WAIT_MS) }
        }
        throw AssertionError("never: $what")
    }

    private fun FeatureEnv.reports() = locationSource.calls.count { it.startsWith("report") }

    @Test
    fun theLiveReporterReadsOnlyWhileFloveIsInFrontAndWeBothShare() =
        runTest {
            val env = env()
            val trip = FakeTripControl(env.location)
            val live = LiveReporter(device, env.location, env.foreground, trip, env.clock, backgroundScope)
            backgroundScope.launch { live.run() }
            env.foreground.isForeground.value = true
            until("reads in front") { device.open.size == 1 }
            assertFalse("live sharing is not exact all the time", device.open.single().exact)
            device.readings.emit(DeviceFix(here, 9f))
            until("reported") { env.reports() == 1 }
            device.readings.emit(DeviceFix(GeoPoint(52.5001, 13.4), 9f))
            runCurrent()
            assertEquals("11 m within the minute are not worth a report", 1, env.reports())

            trip.running.value = true
            until("the trip takes over") { device.open.isEmpty() }
            trip.running.value = false
            until("back to live") { device.open.size == 1 }
            env.foreground.isForeground.value = false
            until("closed") { device.open.isEmpty() }
            env.foreground.isForeground.value = true
            until("open again") { device.open.size == 1 }
            env.location.pause(true)
            until("paused") { device.open.isEmpty() }
            env.close()
        }

    @Test
    fun onMyWayOnlyNeverReadsWithoutATrip() =
        runTest {
            val env = env(both.copy(me = both.me.copy(mode = ShareMode.OnMyWay)))
            val trip = FakeTripControl(env.location)
            env.foreground.isForeground.value = true
            backgroundScope.launch {
                LiveReporter(device, env.location, env.foreground, trip, env.clock, backgroundScope).run()
            }
            repeat(3) {
                runCurrent()
                withContext(Dispatchers.IO) { Thread.sleep(WAIT_MS) }
            }
            assertTrue(device.open.isEmpty())
            env.close()
        }

    @Test
    fun openingFloveGoesOnWithATripThatLostItsService() =
        runTest {
            val env = env()
            val until = env.clock.now() + Duration.ofMinutes(40)
            env.locationSource.current =
                both.copy(me = both.me.copy(tripStartedAt = env.clock.now(), tripUntil = until))
            val trip = FakeTripControl(env.location)
            val live = LiveReporter(device, env.location, env.foreground, trip, env.clock, backgroundScope)
            backgroundScope.launch { live.resumeTrips() }
            env.foreground.isForeground.value = true
            until("resumed") { trip.resumed == listOf(until) }
            env.close()
        }

    private suspend fun TestScope.trip(
        env: FeatureEnv,
        lasts: Duration = Duration.ofHours(2),
        during: suspend () -> Unit,
    ): TripRules.End {
        val until = env.clock.now() + lasts
        env.locationSource.tripUntil = until
        env.location.startTrip()
        env.location.refresh()
        // in real time: virtual time runs ahead while the database answers, and the timer would always win
        val end = async(Dispatchers.Default) { TripRun(device, env.location, env.clock).follow(until) }
        until("follows") { device.open.isNotEmpty() || end.isCompleted }
        during()
        return end.await().also {
            assertEquals("the server knows", "stop trip", env.locationSource.calls.last())
            assertTrue("nothing reads any more", device.open.isEmpty())
        }
    }

    @Test
    fun aTripEndsWhenIReachMyPartner() =
        runTest {
            val env = env()
            val end =
                trip(env) {
                    device.readings.emit(DeviceFix(here, 9f))
                    until("told") { env.reports() == 1 }
                    device.readings.emit(DeviceFix(GeoPoint(52.5195, 13.41), 9f))
                }
            assertEquals(TripRules.End.Arrived, end)
            env.close()
        }

    @Test
    fun aTripEndsWhenItsTimeIsUp() =
        runTest {
            val env = env()
            assertEquals(TripRules.End.TimeUp, trip(env, Duration.ofMillis(300)) {})
            env.close()
        }

    @Test
    fun aTripEndsWhenOneOfUsStopsSharing() =
        runTest {
            val env = env()
            val end =
                trip(env) {
                    env.locationSource.current = both.copy(active = false)
                    device.readings.emit(DeviceFix(here, 9f))
                }
            assertEquals(TripRules.End.NotSharing, end)
            env.close()
        }

    private class FakeGeofences : Geofences {
        val circles = mutableMapOf<String, String>()
        var added = 0

        override fun registered() = circles.toMap()

        override suspend fun add(places: List<Place>): Boolean {
            added += places.size
            places.forEach { circles[it.id] = "${it.lat},${it.lng},${it.radiusM}" }
            return true
        }

        override suspend fun remove(ids: List<String>) = ids.forEach { circles.remove(it) }

        override fun forget() = circles.clear()
    }

    @Test
    fun theSystemWatchesOurPlacesOnlyWhileWeBothShare() =
        runTest {
            val fences = FakeGeofences()
            val watch = PlacesWatch(fences, device)
            val partners = home.copy(id = "work", who = PlaceFor.Partner)
            val state = both.copy(places = listOf(home, partners))
            watch.onState(state)
            assertEquals("a place about my partner is not mine to watch", setOf("home"), fences.circles.keys)
            watch.onState(state.copy(places = listOf(home.copy(name = "Our flat"))))
            assertEquals("a new name leaves the circle alone", 1, fences.added)
            watch.onState(state.copy(active = false))
            assertTrue(fences.circles.isEmpty())

            watch.onState(state)
            watch.onUserGone()
            assertTrue("signed out", fences.circles.isEmpty())
        }

    @Test
    fun withoutAllTheTimeNoPlaceIsWatched() =
        runTest {
            val fences = FakeGeofences()
            device.permission.value = LocationPermission(LocationAccess.Precise, always = false)
            PlacesWatch(fences, device).onState(both.copy(places = listOf(home)))
            assertTrue(fences.circles.isEmpty())
        }

    @Test
    fun paceLetsAReadingThroughEveryMinuteOrAfterSomeWay() {
        var now = 1_000_000L
        val pace = Pace(60_000, 100f) { now }
        assertTrue(pace.due(here))
        now += 10_000
        assertFalse(pace.due(here))
        assertTrue("222 m", pace.due(GeoPoint(52.502, 13.4)))
        now += 59_000
        assertTrue(pace.due(GeoPoint(52.502, 13.4)))
    }

    private companion object {
        const val WAITS = 100
        const val WAIT_MS = 30L
    }
}
