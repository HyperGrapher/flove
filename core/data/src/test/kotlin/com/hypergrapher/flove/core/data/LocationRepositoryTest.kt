package com.hypergrapher.flove.core.data

import com.hypergrapher.flove.core.common.Outcome
import com.hypergrapher.flove.core.model.PremiumSource
import com.hypergrapher.flove.core.model.SessionState
import com.hypergrapher.flove.core.model.location.GeoPoint
import com.hypergrapher.flove.core.model.location.LocationSide
import com.hypergrapher.flove.core.model.location.LocationState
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
}
