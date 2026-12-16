package com.hypergrapher.flove.core.data

import com.hypergrapher.flove.core.common.FloveError
import com.hypergrapher.flove.core.common.Outcome
import com.hypergrapher.flove.core.model.ProfilePatch
import com.hypergrapher.flove.core.model.SessionState
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.IOException

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class SessionRepositoryTest {
    @Test
    fun stateFollowsTheAuthSource() =
        runTest(UnconfinedTestDispatcher()) {
            val env = DataTestEnv(backgroundScope, signedIn = false)
            assertEquals(SessionState.SignedOut, env.session.state.value)
            env.auth.state.value = SessionState.Unknown
            assertEquals(SessionState.Unknown, env.session.state.value)
            env.auth.state.value = SessionState.SignedIn("me")
            assertEquals(SessionState.SignedIn("me"), env.session.state.value)
        }

    @Test
    fun signOutClearsLocalDataAndSignsOut() =
        runTest(UnconfinedTestDispatcher()) {
            val env = DataTestEnv(backgroundScope)
            env.couples.refresh()
            val result = env.session.signOut()
            assertTrue(result is Outcome.Success)
            assertEquals(1, env.cache.clearCalls)
            assertEquals(1, env.auth.signOutCalls)
            assertEquals(SessionState.SignedOut, env.session.state.first { it == SessionState.SignedOut })
            assertNull(env.couples.observe().first())
        }

    @Test
    fun signOutKeepsLocalDataClearedEvenWhenTheNetworkFails() =
        runTest(UnconfinedTestDispatcher()) {
            val env = DataTestEnv(backgroundScope)
            env.auth.signOutError = IOException("offline")
            val result = env.session.signOut()
            assertEquals(Outcome.Failure(FloveError.Network), result)
            assertEquals(1, env.cache.clearCalls)
        }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class CoupleRepositoryTest {
    @Test
    fun refreshStoresCoupleAndPartnerProfile() =
        runTest(UnconfinedTestDispatcher()) {
            val env = DataTestEnv(backgroundScope)
            env.coupleSource.snapshot = COUPLE
            val result = env.couples.refresh()
            assertEquals(Outcome.Success(COUPLE), result)
            assertEquals(COUPLE, env.couples.observe().first())
            assertEquals(PARTNER, env.profiles.observePartner().first())
        }

    @Test
    fun unpairedUserClearsTheCachedCouple() =
        runTest(UnconfinedTestDispatcher()) {
            val env = DataTestEnv(backgroundScope)
            env.coupleSource.snapshot = COUPLE
            env.couples.refresh()
            env.coupleSource.snapshot = null
            env.couples.refresh()
            assertNull(env.couples.observe().first())
            assertNull(env.profiles.observePartner().first())
        }

    @Test
    fun failuresAreMappedAndKeepTheCache() =
        runTest(UnconfinedTestDispatcher()) {
            val env = DataTestEnv(backgroundScope)
            env.coupleSource.snapshot = COUPLE
            env.couples.refresh()
            env.coupleSource.error = IOException("offline")
            assertEquals(Outcome.Failure(FloveError.Network), env.couples.refresh())
            assertEquals(COUPLE, env.couples.observe().first())
        }

    @Test
    fun refreshNeedsASession() =
        runTest(UnconfinedTestDispatcher()) {
            val env = DataTestEnv(backgroundScope, signedIn = false)
            assertEquals(Outcome.Failure(FloveError.Unauthorized), env.couples.refresh())
        }

    @Test
    fun dayComesFromTheServer() =
        runTest(UnconfinedTestDispatcher()) {
            val env = DataTestEnv(backgroundScope)
            assertEquals(Outcome.Success(env.coupleSource.today), env.couples.today("couple1"))
            assertEquals(Outcome.Success(env.coupleSource.nextStart), env.couples.nextDayStart("couple1"))
        }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ProfileRepositoryTest {
    @Test
    fun refreshStoresMyProfileAndObserveShowsIt() =
        runTest(UnconfinedTestDispatcher()) {
            val env = DataTestEnv(backgroundScope)
            assertNull(env.profiles.observeMe().first())
            env.profiles.refreshMe()
            assertEquals(ME, env.profiles.observeMe().first())
        }

    @Test
    fun observeMeIsNullWhenSignedOut() =
        runTest(UnconfinedTestDispatcher()) {
            val env = DataTestEnv(backgroundScope, signedIn = false)
            assertNull(env.profiles.observeMe().first())
        }

    @Test
    fun updateIsOptimisticAndConfirmedByTheServer() =
        runTest(UnconfinedTestDispatcher()) {
            val env = DataTestEnv(backgroundScope)
            env.profiles.refreshMe()
            val result = env.profiles.updateMe(ProfilePatch(displayName = "Ada L"))
            assertTrue(result is Outcome.Success)
            assertEquals(
                "Ada L",
                env.profiles
                    .observeMe()
                    .first()
                    ?.displayName,
            )
        }

    @Test
    fun failedUpdateRollsBack() =
        runTest(UnconfinedTestDispatcher()) {
            val env = DataTestEnv(backgroundScope)
            env.profiles.refreshMe()
            env.profileSource.error = IOException("offline")
            val result = env.profiles.updateMe(ProfilePatch(displayName = "Hacked"))
            assertEquals(Outcome.Failure(FloveError.Network), result)
            assertEquals(
                "Ada",
                env.profiles
                    .observeMe()
                    .first()
                    ?.displayName,
            )
        }
}
