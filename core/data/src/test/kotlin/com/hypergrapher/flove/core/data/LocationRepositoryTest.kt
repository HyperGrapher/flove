package com.hypergrapher.flove.core.data

import com.hypergrapher.flove.core.common.Outcome
import com.hypergrapher.flove.core.database.GameDocumentEntity
import com.hypergrapher.flove.core.model.PremiumSource
import com.hypergrapher.flove.core.model.SessionState
import com.hypergrapher.flove.core.model.location.GeoPoint
import com.hypergrapher.flove.core.model.location.LocationSide
import com.hypergrapher.flove.core.model.location.LocationState
import com.hypergrapher.flove.core.model.location.LocationWish
import com.hypergrapher.flove.core.model.location.ShareMode
import com.hypergrapher.flove.core.model.location.SharedPosition
import com.hypergrapher.flove.core.model.location.SharingState
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** M20: consent, positions that only live in memory, and the channel that is open only while the map is. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class LocationRepositoryTest {
    private val here = GeoPoint(52.5, 13.4)
    private val both =
        LocationState(
            active = true,
            me = LocationSide(consented = true),
            partner = LocationSide(consented = true, position = SharedPosition(52.52, 13.41, 12.6f, 64)),
        )

    private suspend fun TestScope.env(state: LocationState = both): DataTestEnv {
        val env = DataTestEnv(backgroundScope)
        env.session.state.first { it is SessionState.SignedIn }
        env.coupleSource.snapshot = COUPLE.copy(couple = COUPLE.couple!!.copy(premiumSource = PremiumSource.Test))
        env.couples.refresh()
        env.locationSource.current = state
        env.location.refresh()
        return env
    }

    @Test
    fun aPositionIsNeverWrittenToThePhone() =
        runTest {
            val env = env()
            assertEquals(
                64,
                env.location
                    .current()!!
                    .partner.position!!
                    .battery,
            )
            val written = env.db.gamesDao().document("location")!!
            assertFalse(written, written.contains("52.52"))
            env.close()
        }

    @Test
    fun aSlowOldAnswerDoesNotBringBackWhatIChanged() =
        runTest {
            val env = env(both.copy(me = both.me.copy(mode = ShareMode.Always)))
            val held = CompletableDeferred<Unit>()
            env.locationSource.holdState = held
            val look = launch { env.location.refresh() }
            env.locationSource.looking.first { it }
            env.location.setConsent(true, ShareMode.Live)
            held.complete(Unit)
            look.join()
            assertEquals(
                ShareMode.Live,
                env.location
                    .current()!!
                    .me.mode,
            )
            env.locationSource.holdState = null
            env.location.refresh()
            assertEquals(
                "later answers count again",
                ShareMode.Live,
                env.location
                    .current()!!
                    .me.mode,
            )
            env.close()
        }

    @Test
    fun withoutPremiumNothingIsShared() =
        runTest {
            val env = env()
            env.coupleSource.snapshot = COUPLE
            env.couples.refresh()
            val state = env.location.state.first()!!
            assertFalse(state.active)
            assertNull(state.partner.position)
            // the yes stays, so sharing goes on when premium is back
            assertEquals(SharingState.Both, state.sharing)
            env.close()
        }

    @Test
    fun aPauseHidesMe() =
        runTest {
            val env = env()
            assertEquals(Outcome.Success(true), env.location.report(here, 8f, 50))
            assertNotNull(
                env.location
                    .current()!!
                    .me.position,
            )
            env.location.pause(true)
            assertEquals(SharingState.PausedByMe, env.location.current()!!.sharing)
            assertNull(
                env.location
                    .current()!!
                    .me.position,
            )
            assertEquals(Outcome.Success(false), env.location.report(here, 8f, 50))
            env.close()
        }

    @Test
    fun aReportNobodyMaySeeRefetches() =
        runTest {
            val env = env()
            env.locationSource.current = both.copy(active = false, partner = LocationSide())
            env.location.report(here, 8f, null)
            assertEquals(SharingState.OnlyMe, env.location.current()!!.sharing)
            env.close()
        }

    @Test
    fun theChannelIsOpenOnlyWhileTheMapIs() =
        runTest {
            val env = env()
            val map = backgroundScope.launch { env.location.watch() }
            env.locationSource.signal.subscriptionCount
                .first { it == 1 }
            assertEquals(1, env.locationSource.listening)
            env.locationSource.current = both.copy(partner = both.partner.copy(paused = true, position = null))
            env.locationSource.signal.emit(Unit)
            assertEquals(
                SharingState.PausedByPartner,
                env.location.state
                    .first { it!!.partner.paused }!!
                    .sharing,
            )
            map.cancel()
            runCurrent()
            assertEquals(0, env.locationSource.listening)
            env.close()
        }

    @Test
    fun aTripStartsAndStops() =
        runTest {
            val env = env()
            env.location.setConsent(true, ShareMode.Always)
            val until = (env.location.startTrip() as Outcome.Success).value
            assertEquals(
                until,
                env.location
                    .current()!!
                    .me.tripUntil,
            )
            val me = env.location.current()!!.me
            assertEquals("the trip switches my mode", ShareMode.OnMyWay to ShareMode.Always, me.mode to me.modeAfter)
            env.location.stopTrip()
            assertEquals(
                ShareMode.Always,
                env.location
                    .current()!!
                    .me.mode,
            )
            assertNull(
                env.location
                    .current()!!
                    .me.tripUntil,
            )
            assertTrue(
                env.locationSource.calls.containsAll(listOf("consent true always", "start trip", "stop trip")),
            )
            env.close()
        }

    private suspend fun DataTestEnv.now() = location.current()!!

    @Test
    fun aPauseWithoutAConnectionCountsAtOnceAndIsSentLater() =
        runTest {
            // H1
            val env = env(both.copy(me = both.me.copy(mode = ShareMode.Always)))
            env.location.report(here, 8f, 50)
            val told = mutableListOf<LocationState?>()
            env.locationListeners += LocationListener { told += it }
            env.locationSource.error = java.io.IOException("offline")
            assertEquals(Outcome.Success(Unit), env.location.pause(true))
            assertEquals(SharingState.PausedByMe, env.now().sharing)
            assertEquals(LocationWish.Kind.Pause, env.now().waiting)
            assertNull(env.now().me.position)
            assertEquals("the phone hears it at once", SharingState.PausedByMe, told.first()!!.sharing)
            assertEquals("and a job sends it", 1, env.wishRetries)

            // back online, but not sent yet: no position leaves the phone, and no answer brings the old state back
            env.locationSource.error = null
            env.locationSource.calls.clear()
            assertEquals(Outcome.Success(false), env.location.report(here, 8f, 50))
            assertEquals(Outcome.Success(false), env.location.reportPlaceEvent("home", true, env.clock.now()))
            assertTrue(env.locationSource.calls.toString(), env.locationSource.calls.isEmpty())
            assertEquals(SharingState.PausedByMe, env.now().sharing)

            assertTrue(env.location.sendWaiting())
            assertEquals(listOf("pause true"), env.locationSource.calls.toList())
            assertNull(env.now().waiting)
            assertEquals(SharingState.PausedByMe, env.now().sharing)
            env.close()
        }

    @Test
    fun aTripAndTheYesStopWithoutAConnectionToo() =
        runTest {
            // H1
            val env = env(both.copy(me = both.me.copy(mode = ShareMode.Always)))
            env.location.startTrip()
            env.locationSource.error = java.io.IOException("offline")
            env.location.stopTrip()
            assertNull(env.now().me.tripUntil)
            assertEquals("back to what I chose", ShareMode.Always, env.now().me.mode)
            assertTrue("we still share", env.now().active)
            env.location.setConsent(false)
            assertFalse(env.now().me.consented)
            assertEquals("the later wish replaces the earlier", LocationWish.Kind.No, env.now().waiting)
            env.locationSource.error = null
            env.location.refresh()
            assertTrue("consent false -" in env.locationSource.calls)
            assertFalse(env.now().me.consented)
            assertNull(env.now().waiting)
            env.close()
        }

    @Test
    fun goingOnTakesBackAPauseNobodyHeardOf() =
        runTest {
            // H1
            val env = env()
            env.locationSource.error = java.io.IOException("offline")
            env.location.pause(true)
            assertEquals(Outcome.Success(Unit), env.location.pause(false))
            assertEquals(SharingState.Both, env.now().sharing)
            assertNull(env.now().waiting)
            env.locationSource.error = null
            env.locationSource.calls.clear()
            env.location.refresh()
            assertFalse("pause true" in env.locationSource.calls)
            env.close()
        }

    @Test
    fun aNewTripComesAfterTheStopThatWaits() =
        runTest {
            // H1: the stop sent late would end the new trip
            val env = env()
            env.location.startTrip()
            env.locationSource.error = java.io.IOException("offline")
            env.location.stopTrip()
            env.locationSource.error = null
            env.locationSource.calls.clear()
            env.location.startTrip()
            assertEquals(listOf("stop trip", "start trip"), env.locationSource.calls.toList())
            assertNotNull(env.now().me.tripUntil)
            env.close()
        }

    @Test
    fun aRefusalEndsTheWish() =
        runTest {
            // H1
            val env = env()
            env.locationSource.error = IllegalStateException("FLOVE:FORBIDDEN")
            assertTrue(env.location.pause(true) is Outcome.Failure)
            assertNull(env.db.gamesDao().document("location-wish"))
            assertNull(env.now().waiting)
            env.close()
        }

    @Test
    fun aWishOfAnotherCoupleIsNotShownOrSent() =
        runTest {
            // H1
            val env = env()
            val other = """{"kind":"pause","user":"me","couple":"before"}"""
            env.db.gamesDao().put(GameDocumentEntity("location-wish", other, 0))
            assertNull(env.now().waiting)
            assertTrue(env.location.sendWaiting())
            assertFalse("pause true" in env.locationSource.calls)
            env.close()
        }

    @Test
    fun anUnpairLeavesNothingOnThisPhone() =
        runTest {
            // M5
            val env = env()
            var gone = 0
            env.locationListeners +=
                object : LocationListener {
                    override suspend fun onState(state: LocationState?) = Unit

                    override suspend fun onGone() {
                        gone++
                    }
                }
            env.location.report(here, 8f, 50)
            env.locationSource.error = java.io.IOException("offline")
            env.location.pause(true)
            env.coupleSource.snapshot = null
            env.couples.refresh()
            assertEquals(1, gone)
            assertNull(env.db.gamesDao().document("location"))
            assertNull(env.db.gamesDao().document("location-wish"))
            assertNull(env.location.current())
            env.close()
        }

    @Test
    fun anAnswerThatWeAreNoCoupleEndsItToo() =
        runTest {
            // M5
            val env = env()
            env.locationSource.error = IllegalStateException("FLOVE:NOT_PAIRED")
            env.location.report(here, 8f, 50)
            assertNull(env.db.gamesDao().document("location"))
            env.close()
        }
}
