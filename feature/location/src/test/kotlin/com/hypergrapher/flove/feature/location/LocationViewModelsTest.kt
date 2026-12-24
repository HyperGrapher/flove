package com.hypergrapher.flove.feature.location

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.hypergrapher.flove.core.location.DeviceFix
import com.hypergrapher.flove.core.location.LocationAccess
import com.hypergrapher.flove.core.location.LocationPermission
import com.hypergrapher.flove.core.model.PremiumSource
import com.hypergrapher.flove.core.model.SessionState
import com.hypergrapher.flove.core.model.location.GeoPoint
import com.hypergrapher.flove.core.model.location.LocationSide
import com.hypergrapher.flove.core.model.location.LocationState
import com.hypergrapher.flove.core.model.location.Place
import com.hypergrapher.flove.core.model.location.PlaceIcon
import com.hypergrapher.flove.core.model.location.ShareMode
import com.hypergrapher.flove.core.model.location.SharedPosition
import com.hypergrapher.flove.core.model.location.SharingState
import com.hypergrapher.flove.core.model.location.WatchedCircle
import com.hypergrapher.flove.core.testing.FakeDeviceLocation
import com.hypergrapher.flove.core.testing.FakeTripControl
import com.hypergrapher.flove.core.testing.FeatureEnv
import com.hypergrapher.flove.core.testing.MainDispatcherRule
import com.hypergrapher.flove.core.testing.TEST_COUPLE
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.Duration

/** M20: consent, the map and the place editor. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
@OptIn(ExperimentalCoroutinesApi::class)
class LocationViewModelsTest {
    @get:Rule val main = MainDispatcherRule()

    private val context: Context = ApplicationProvider.getApplicationContext()
    private val device = FakeDeviceLocation()
    private val home = Place("home", "Home", "home", 52.5, 13.4, 200, active = true)
    private val both =
        LocationState(
            active = true,
            me = LocationSide(consented = true, position = SharedPosition(52.5, 13.4, 9.6f, 80)),
            partner = LocationSide(consented = true, position = SharedPosition(52.52, 13.41, 12.6f, 64)),
            places = listOf(home),
        )

    private suspend fun TestScope.env(state: LocationState): FeatureEnv {
        val env = FeatureEnv(context, backgroundScope)
        env.session.state.first { it is SessionState.SignedIn }
        env.coupleSource.snapshot =
            TEST_COUPLE.copy(couple = TEST_COUPLE.couple!!.copy(premiumSource = PremiumSource.Test))
        env.couples.refresh()
        env.locationSource.current = state
        return env
    }

    private fun TestScope.consent(env: FeatureEnv): LocationViewModel {
        val vm = LocationViewModel(env.location, device, env.clock, env.premium, env.gamePeople)
        backgroundScope.launch { vm.state.collect {} }
        return vm
    }

    @Test
    fun myYesWaitsForMyPartner() =
        runTest {
            val env = env(LocationState())
            val vm = consent(env)
            vm.state.first { it.loaded && it.premium }
            vm.sayYes()
            assertEquals(
                SharingState.OnlyMe,
                vm.state
                    .first { it.location.me.consented }
                    .location.sharing,
            )
            vm.remind()
            assertEquals(LocationNote.Asked, vm.note.first())
            env.close()
        }

    @Test
    fun alwaysIsOnlyChosenWhenThePhoneMayDoIt() =
        runTest {
            val env = env(both)
            val vm = consent(env)
            vm.state.first { it.location.active }
            device.permission.value = LocationPermission(LocationAccess.Precise, always = false)
            vm.onAlwaysAnswer()
            assertEquals(LocationNote.NeedsAllTheTime, vm.note.first())
            assertTrue(env.locationSource.calls.isEmpty())

            device.permission.value = LocationPermission(LocationAccess.Precise, always = true)
            vm.onAlwaysAnswer()
            val chosen = vm.state.first { it.location.me.mode == ShareMode.Always }
            assertEquals("my partner's choice is theirs", ShareMode.Live, chosen.location.partner.mode)
            assertFalse(chosen.alwaysAsleep)
            // taken away again in the phone's settings
            device.permission.value = LocationPermission(LocationAccess.Precise, always = false)
            vm.state.first { it.alwaysAsleep }
            env.close()
        }

    @Test
    fun aTripShowsAsMyModeUntilItEnds() =
        runTest {
            val env = env(both.copy(me = both.me.copy(mode = ShareMode.Always)))
            val vm = consent(env)
            vm.state.first { it.location.active }
            env.locationSource.tripUntil = env.clock.now() + Duration.ofHours(8)
            env.location.startTrip()
            vm.state.first { it.location.me.modeAt(it.now) == ShareMode.OnMyWay }
            vm.pause(true)
            val paused = vm.state.first { it.location.me.paused }
            assertEquals("a pause ends the trip", null, paused.location.me.tripUntil)
            assertEquals(ShareMode.Always, paused.location.me.mode)
            env.close()
        }

    @Test
    fun theTripButtonRestsWhileWeAreTogether() =
        runTest {
            val env = env(both.copy(me = both.me.copy(mode = ShareMode.OnMyWay, position = null)))
            val vm =
                MapViewModel(
                    env.location,
                    env.rituals,
                    device,
                    FakeTripControl(env.location),
                    env.clock,
                    env.gamePeople,
                )
            backgroundScope.launch { vm.state.collect {} }
            backgroundScope.launch { vm.watch() }
            vm.state.first { it.location.active }
            assertFalse("nobody knows yet", vm.state.value.together)
            // this phone knows where it is, also while nothing of mine is shared
            while (device.open.isEmpty()) runCurrent()
            device.readings.emit(DeviceFix(GeoPoint(52.5201, 13.41), 9f))
            vm.state.first { it.together }
            device.readings.emit(DeviceFix(GeoPoint(52.5230, 13.41), 9f))
            assertEquals(333.0, vm.state.first { !it.together }.apartM!!, 5.0)
            assertTrue("looking is not telling", env.locationSource.calls.none { it.startsWith("report") })
            env.close()
        }

    @Test
    fun aPhoneThatMayNotLookIsSaid() =
        runTest {
            device.permission.value = LocationPermission(LocationAccess.None)
            val env = env(both)
            val vm = consent(env)
            val state = vm.state.first { it.location.active }
            assertTrue(state.blind)
            assertFalse("my own places need nothing from this phone", state.placesAsleep)
            env.locationSource.current = both.copy(watch = listOf(WatchedCircle("w", 52.4, 13.3)))
            env.location.refresh()
            vm.state.first { it.placesAsleep }
            env.close()
        }

    @Test
    fun theMapKnowsHowFarApartWeAreAndRunsATrip() =
        runTest {
            val env = env(both)
            val trip = FakeTripControl(env.location)
            val vm = MapViewModel(env.location, env.rituals, device, trip, env.clock, env.gamePeople)
            backgroundScope.launch { vm.state.collect {} }
            env.location.refresh()
            // my own place came from the server too
            val apart = vm.state.first { it.location.active }.apartM
            assertEquals(2_300.0, apart!!, 50.0)
            vm.startTrip()
            trip.running.first { it }
            vm.stopTrip()
            trip.running.first { !it }
            assertEquals(listOf("start trip", "stop trip"), env.locationSource.calls)
            env.close()
        }

    @Test
    fun aNewPlaceStartsWhereIStandAndTakesItsPicturesName() =
        runTest {
            val env = env(both.copy(places = emptyList()))
            env.location.refresh()
            val spot = GeoPoint(52.51, 13.45)
            device.here = DeviceFix(spot, 8f)
            val vm = PlaceEditorViewModel(null, env.location, device, env.gamePeople)
            vm.state.first { it.jumpTo == spot }

            vm.save(spot) {}
            assertTrue("a place needs a name", vm.state.value.nameMissing)
            val names = mapOf(PlaceIcon.Home to "Home", PlaceIcon.Work to "Work")
            vm.setIcon(PlaceIcon.Work, names)
            assertEquals("Work", vm.state.value.name)
            vm.setName("The lab")
            vm.setIcon(PlaceIcon.Home, names)
            assertEquals("a typed name stays", "The lab", vm.state.value.name)

            val done = CompletableDeferred<Unit>()
            vm.save(spot) { done.complete(Unit) }
            done.await()
            assertEquals(
                spot,
                env.locationSource.current.places
                    .single()
                    .point,
            )
            env.close()
        }

    @Test
    fun aPlaceIsFilledInAndCanGo() =
        runTest {
            val env = env(both)
            env.location.refresh()
            val vm = PlaceEditorViewModel("home", env.location, device, env.gamePeople)
            assertEquals("Home", vm.state.first { it.loaded }.name)
            val done = CompletableDeferred<Unit>()
            vm.delete { done.complete(Unit) }
            done.await()
            assertTrue(
                env.locationSource.current.places
                    .isEmpty(),
            )
            env.close()
        }
}
