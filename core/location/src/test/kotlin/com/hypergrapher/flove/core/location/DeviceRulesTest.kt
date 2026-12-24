package com.hypergrapher.flove.core.location

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.work.ListenableWorker
import androidx.work.WorkerFactory
import androidx.work.WorkerParameters
import androidx.work.testing.TestListenableWorkerBuilder
import androidx.work.testing.WorkManagerTestInitHelper
import com.hypergrapher.flove.core.model.PremiumSource
import com.hypergrapher.flove.core.model.SessionState
import com.hypergrapher.flove.core.model.location.BackgroundTask
import com.hypergrapher.flove.core.model.location.GeoPoint
import com.hypergrapher.flove.core.model.location.LocationSide
import com.hypergrapher.flove.core.model.location.LocationState
import com.hypergrapher.flove.core.model.location.Place
import com.hypergrapher.flove.core.model.location.ShareMode
import com.hypergrapher.flove.core.model.location.SharedPosition
import com.hypergrapher.flove.core.model.location.WatchedCircle
import com.hypergrapher.flove.core.testing.FakeDeviceLocation
import com.hypergrapher.flove.core.testing.FakeTripControl
import com.hypergrapher.flove.core.testing.FeatureEnv
import com.hypergrapher.flove.core.testing.TEST_COUPLE
import com.hypergrapher.flove.core.testing.TestClock
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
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
import java.util.concurrent.CopyOnWriteArrayList

/** M20: when this phone reads its position, when a trip ends, and which circles the system watches. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
@OptIn(ExperimentalCoroutinesApi::class)
class DeviceRulesTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val here = GeoPoint(52.5, 13.4)
    private val home = WatchedCircle("home", 52.5, 13.4, 200)
    private val both =
        LocationState(
            active = true,
            me = LocationSide(consented = true),
            partner = LocationSide(consented = true, position = SharedPosition(52.52, 13.41, 12.6f, 64)),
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
    fun openingFloveStartsTheServiceThatIsNeededAndMissing() =
        runTest {
            val env = env()
            val trip = FakeTripControl(env.location)
            val live = LiveReporter(device, env.location, env.foreground, trip, env.clock, backgroundScope)
            env.foreground.isForeground.value = false
            backgroundScope.launch { live.keepUp() }
            env.location.startTrip()
            repeat(3) {
                runCurrent()
                withContext(Dispatchers.IO) { Thread.sleep(WAIT_MS) }
            }
            assertEquals("not from the background", 0, trip.resumed)
            env.foreground.isForeground.value = true
            until("goes on with the trip") { trip.resumed == 1 }
            trip.running.value = false
            until("again after the system ended it") { trip.resumed == 2 }
            // choosing always ends the trip; the service that is asked for finds out by itself
            env.location.setConsent(true, ShareMode.Always)
            trip.running.value = false
            until("always needs it too") { trip.resumed == 3 }
            env.close()
        }

    /** Runs the service's work until it returns, and collects what the notification would have said. */
    private suspend fun TestScope.follow(
        env: FeatureEnv,
        during: suspend (MutableList<SharingStep>) -> Unit,
    ) {
        val steps = CopyOnWriteArrayList<SharingStep>()
        // in real time: virtual time runs ahead while the database answers, and a timer would always win
        val work = async(Dispatchers.Default) { SharingRun(device, env.location, env.clock).follow { steps += it } }
        until("follows") { steps.isNotEmpty() || work.isCompleted }
        during(steps)
        work.await()
        assertTrue("nothing reads any more", device.open.isEmpty())
    }

    @Test
    fun aTripIsExactAndGoesBackToAlwaysWhenWeAreTogether() =
        runTest {
            val env = env(both.copy(me = both.me.copy(mode = ShareMode.Always)))
            env.locationSource.tripUntil = env.clock.now() + Duration.ofHours(8)
            env.location.startTrip()
            follow(env) { steps ->
                until("reads") { device.open.size == 1 }
                assertTrue(device.open.single().exact)
                device.readings.emit(DeviceFix(here, 9f))
                until("told") { env.reports() == 1 }
                // the server says that we are together as soon as it hears this one
                env.locationSource.endTrip()
                device.readings.emit(DeviceFix(GeoPoint(52.5198, 13.41), 9f))
                until("always again") { steps.last().task == BackgroundTask.Always }
                until("reads less") { device.open.singleOrNull()?.exact == false }
                assertEquals(listOf(BackgroundTask.Trip, BackgroundTask.Always), steps.map { it.task })
                assertFalse("nobody had to stop it", "stop trip" in env.locationSource.calls)
                env.location.pause(true)
            }
            env.close()
        }

    @Test
    fun besideMyPartnerEveryReadingIsTold() =
        runTest {
            val env = env()
            env.locationSource.tripUntil = env.clock.now() + Duration.ofHours(8)
            env.location.startTrip()
            follow(env) {
                until("reads") { device.open.size == 1 }
                val beside = GeoPoint(52.5198, 13.41)
                device.readings.emit(DeviceFix(beside, 9f))
                until("told") { env.reports() == 1 }
                device.readings.emit(DeviceFix(beside, 9f))
                until("told again within the minute") { env.reports() == 2 }
                env.location.stopTrip()
            }
            env.close()
        }

    @Test
    fun aTripEndsWhenItsTimeIsUp() =
        runTest {
            val env = env()
            env.locationSource.tripUntil = env.clock.now() + Duration.ofMillis(300)
            env.location.startTrip()
            follow(env) { until("ended") { "stop trip" in env.locationSource.calls } }
            env.close()
        }

    @Test
    fun alwaysWaitsWhileMyPartnerPausesAndEndsWithTheirNo() =
        runTest {
            val env = env(both.copy(me = both.me.copy(mode = ShareMode.Always)))
            follow(env) { steps ->
                until("reads") { device.open.size == 1 }
                val paused = both.partner.copy(paused = true, position = null)
                env.locationSource.current = env.locationSource.current.copy(active = false, partner = paused)
                env.location.refresh()
                until("waits") { steps.last().task == BackgroundTask.Wait && device.open.isEmpty() }
                env.locationSource.current = env.locationSource.current.copy(active = true, partner = both.partner)
                env.location.refresh()
                until("goes on") { steps.last().task == BackgroundTask.Always && device.open.size == 1 }
                env.locationSource.current =
                    env.locationSource.current.copy(active = false, partner = LocationSide(consented = false))
                env.location.refresh()
            }
            env.close()
        }

    @Test
    fun switchingFromAlwaysToLiveEndsTheWork() =
        runTest {
            val env = env(both.copy(me = both.me.copy(mode = ShareMode.Always)))
            follow(env) { steps ->
                until("reads") { steps.last().task == BackgroundTask.Always && device.open.size == 1 }
                env.location.setConsent(true, ShareMode.Live)
            }
            until("nothing is read in the background") { device.open.isEmpty() }
            env.close()
        }

    /** A service that starts while I switch away finds nothing to do and is gone at once, not after its timeout. */
    @Test
    fun aStartThatComesTooLateEndsAtOnce() =
        runTest {
            val env = env(both)
            val began = System.nanoTime()
            follow(env) { steps -> assertTrue("no work", steps.none { it.task != null }) }
            assertTrue("did not wait", Duration.ofNanos(System.nanoTime() - began) < Duration.ofSeconds(8))
            env.close()
        }

    @Test
    fun choosingLiveEndsTheServiceButAnUnfinishedStartDoesNot() =
        runTest {
            WorkManagerTestInitHelper.initializeTestWorkManager(context)
            val env = env()
            val control = FakeTripControl(env.location)
            val watch = SharingWatch(context, device, env.clock) { control }
            val always = both.copy(me = both.me.copy(mode = ShareMode.Always))
            control.resume()
            watch.onState(always)
            watch.onState(always.copy(active = false))
            watch.onState(null)
            assertTrue("premium may just not be read yet", control.running.value)
            watch.onState(both)
            assertFalse("while we're both on", control.running.value)

            control.resume()
            watch.onUserGone()
            assertFalse("signed out", control.running.value)
            env.close()
        }

    private fun watchJob(
        env: FeatureEnv,
        control: TripControl,
    ): SharingWatchWorker {
        val create =
            object : WorkerFactory() {
                override fun createWorker(
                    appContext: Context,
                    workerClassName: String,
                    workerParameters: WorkerParameters,
                ) = SharingWatchWorker(
                    appContext,
                    workerParameters,
                    env.location,
                    env.session,
                    device,
                    control,
                    env.clock,
                )
            }
        return TestListenableWorkerBuilder<SharingWatchWorker>(context).setWorkerFactory(create).build()
    }

    @Test
    fun theWatchStartsTheServiceOrTellsOnceItself() =
        runTest {
            val env = env(both.copy(me = both.me.copy(mode = ShareMode.Always)))
            device.here = DeviceFix(here, 9f)
            val control = FakeTripControl(env.location)
            watchJob(env, control).doWork()
            assertEquals("the service is back", 1, control.resumed)
            assertEquals(0, env.reports())

            // Android refused to start it
            val refused =
                object : TripControl by control {
                    override val running = MutableStateFlow(false)

                    override fun resume() = Unit
                }
            watchJob(env, refused).doWork()
            assertEquals("told by the job", 1, env.reports())

            env.location.setConsent(true, ShareMode.Live)
            watchJob(env, refused).doWork()
            assertEquals("nothing to do in the background", 1, env.reports())
            env.close()
        }

    private class FakeGeofences : Geofences {
        val circles = mutableMapOf<String, String>()
        var added = 0

        override fun registered() = circles.toMap()

        override suspend fun add(places: List<WatchedCircle>): Boolean {
            added += places.size
            places.forEach { circles[it.id] = "${it.lat},${it.lng},${it.radiusM}" }
            return true
        }

        override suspend fun remove(ids: List<String>) = ids.forEach { circles.remove(it) }

        override fun forget() = circles.clear()

        val within = mutableSetOf<String>()

        override fun inside(): Set<String> = within.toSet()

        override fun setInside(
            id: String,
            inside: Boolean,
        ) {
            if (inside) within += id else within -= id
        }
    }

    private val told = mutableListOf<String>()

    private fun placesWatch(fences: Geofences) =
        PlacesWatch(fences, device, { id, arrived, _ -> told += "$id $arrived" }, TestClock())

    @Test
    fun theSystemWatchesOurPlacesOnlyWhileWeBothShare() =
        runTest {
            val fences = FakeGeofences()
            val watch = placesWatch(fences)
            val mine = Place("work", "Work", "work", 52.5, 13.4)
            val state = both.copy(places = listOf(mine), watch = listOf(home))
            watch.onState(state)
            assertEquals("my own places are about my partner", setOf("home"), fences.circles.keys)
            watch.onState(state)
            assertEquals("the same circle is left alone", 1, fences.added)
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
            placesWatch(fences).onState(both.copy(watch = listOf(home)))
            assertTrue(fences.circles.isEmpty())
        }

    @Test
    fun aDepartureNobodyNoticedIsToldWhenTheCirclesAreSetUpAgain() =
        runTest {
            // M2: the phone restarted, or location was off, while I went away
            val fences = FakeGeofences()
            val watch = placesWatch(fences)
            val state = both.copy(watch = listOf(home))
            fences.setInside(home.id, true)
            device.here = DeviceFix(GeoPoint(home.lat, home.lng), 9f)
            assertTrue(watch.setUpAgain(state))
            assertTrue("still there", told.isEmpty())
            device.here = DeviceFix(GeoPoint(home.lat + 0.003, home.lng), 400f)
            watch.setUpAgain(state)
            assertTrue("334 m away, give or take 400", told.isEmpty())
            device.here = DeviceFix(GeoPoint(home.lat + 0.1, home.lng), 9f)
            watch.setUpAgain(state)
            watch.setUpAgain(state)
            assertEquals("once", listOf("${home.id} false"), told)
        }

    @Test
    fun circlesTheSystemDoesNotTakeYetAreTriedAgain() =
        runTest {
            // M3
            val fences = FakeGeofences()
            val state = both.copy(watch = listOf(home))
            val off =
                object : Geofences by fences {
                    override suspend fun add(places: List<WatchedCircle>) = false
                }
            assertFalse(placesWatch(off).setUpAgain(state))
            assertTrue(placesWatch(fences).setUpAgain(state))
            assertEquals(setOf(home.id), fences.circles.keys)
        }

    @Test
    fun anUnpairLeavesNoCircleAndNoService() =
        runTest {
            // M5
            WorkManagerTestInitHelper.initializeTestWorkManager(context)
            val env = env()
            val fences = FakeGeofences()
            val control = FakeTripControl(env.location)
            env.locationListeners += placesWatch(fences)
            env.locationListeners += SharingWatch(context, device, env.clock) { control }
            env.locationSource.current = both.copy(watch = listOf(home))
            env.location.refresh()
            assertEquals(1, fences.circles.size)
            control.resume()
            env.coupleSource.snapshot = null
            env.couples.refresh()
            assertTrue(fences.circles.isEmpty())
            assertFalse(control.running.value)
            env.close()
        }

    @Test
    fun aPauseWithoutAConnectionEndsTheService() =
        runTest {
            // H1
            val env = env(both.copy(me = both.me.copy(mode = ShareMode.Always)))
            var steps = 0
            val run = backgroundScope.launch { follow(env) { steps++ } }
            until("shares") { steps > 0 }
            env.locationSource.error = java.io.IOException("offline")
            env.location.pause(true)
            until("ends") { run.isCompleted }
            env.close()
        }

    @Test
    fun theProcessorStaysOnOnlyWhileAReadingIsHandled() =
        runTest {
            // M4
            val lock =
                context
                    .getSystemService(android.os.PowerManager::class.java)
                    .newWakeLock(android.os.PowerManager.PARTIAL_WAKE_LOCK, "test")
            kotlinx.coroutines.flow.flowOf(1, 2).keepingAwake(lock).collect {
                assertTrue(lock.isHeld)
            }
            assertFalse(lock.isHeld)
        }

    @Test
    fun aWaitingServiceStillHearsThatThePartnerWentOn() =
        runTest {
            // L11: the push was lost
            val always = both.copy(me = both.me.copy(mode = ShareMode.Always))
            val env = env(always.copy(active = false, partner = both.partner.copy(paused = true)))
            val control = FakeTripControl(env.location)
            control.resume()
            env.locationSource.current = always
            watchJob(env, control).doWork()
            assertTrue(env.location.current()!!.active)
            env.close()
        }

    @Test
    fun aJobThatDoesNotKnowTheSessionYetComesBack() =
        runTest {
            // L10
            val env = FeatureEnv(context, backgroundScope)
            env.auth.state.value = SessionState.Unknown
            val result = watchJob(env, FakeTripControl(env.location)).doWork()
            assertEquals(ListenableWorker.Result.retry(), result)
            env.close()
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
