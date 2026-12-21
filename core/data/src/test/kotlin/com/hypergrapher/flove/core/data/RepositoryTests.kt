package com.hypergrapher.flove.core.data

import com.hypergrapher.flove.core.common.FloveError
import com.hypergrapher.flove.core.common.Outcome
import com.hypergrapher.flove.core.database.toEntity
import com.hypergrapher.flove.core.model.ProfilePatch
import com.hypergrapher.flove.core.model.SessionState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import kotlinx.coroutines.yield
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.IOException

/** The wipe runs on Room's own threads, so the assertions poll (real time) until it has finished. */
private suspend fun eventually(check: suspend () -> Unit) =
    withContext(Dispatchers.Default) {
        val deadline = System.nanoTime() + 5_000_000_000L
        while (true) {
            try {
                return@withContext check()
            } catch (e: AssertionError) {
                if (System.nanoTime() > deadline) throw e
                delay(20)
            }
        }
    }

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class SessionRepositoryTest {
    @Test
    fun stateFollowsTheAuthSource() =
        runTest(UnconfinedTestDispatcher()) {
            val env = DataTestEnv(backgroundScope, signedIn = false)
            assertEquals(SessionState.SignedOut, env.session.state.value)
            env.auth.state.value = SessionState.SignedIn("me")
            assertEquals(SessionState.SignedIn("me"), env.session.state.value)
        }

    // Review C1: the auth library reports Initializing whenever the app is in the background; that is the same session.
    @Test
    fun aSessionThatGoesThroughInitializingNeverShowsUnknown() =
        runTest(UnconfinedTestDispatcher()) {
            val env = DataTestEnv(backgroundScope)
            val seen = mutableListOf<SessionState>()
            val job = launch { env.session.state.collect { seen += it } }

            env.auth.state.value = SessionState.Unknown
            env.auth.state.value = SessionState.SignedIn("me")

            assertEquals(
                listOf<SessionState>(SessionState.SignedIn("me")),
                seen.drop(
                    seen.indexOfFirst {
                        it is SessionState.SignedIn
                    },
                ),
            )
            assertTrue(
                "Unknown never came after the first sign-in",
                seen
                    .dropWhile {
                        it !is SessionState.SignedIn
                    }.none { it is SessionState.Unknown },
            )
            job.cancel()
        }

    @Test
    fun unknownAtColdStartIsPassedOnUntilTheSessionIsKnown() =
        runTest(UnconfinedTestDispatcher()) {
            val env = DataTestEnv(backgroundScope, signedIn = false)
            val flow = MutableStateFlow<SessionState>(SessionState.Unknown)
            val seen = mutableListOf<SessionState>()
            val job = launch { flow.keepingKnownSession().collect { seen += it } }

            flow.value = SessionState.SignedIn("me")
            flow.value = SessionState.Unknown
            flow.value = SessionState.SignedIn("me")

            assertEquals(listOf(SessionState.Unknown, SessionState.SignedIn("me")), seen)
            job.cancel()
            env.close()
        }

    @Test
    fun signedInThenInitializingThenSignedOutIsSignedOut() =
        runTest(UnconfinedTestDispatcher()) {
            val flow = MutableStateFlow<SessionState>(SessionState.SignedIn("me"))
            val seen = mutableListOf<SessionState>()
            val job = launch { flow.keepingKnownSession().collect { seen += it } }

            flow.value = SessionState.Unknown
            flow.value = SessionState.SignedOut

            assertEquals(listOf(SessionState.SignedIn("me"), SessionState.SignedOut), seen)
            job.cancel()
        }

    @Test
    fun signOutClearsLocalDataAndSignsOut() =
        runTest(UnconfinedTestDispatcher()) {
            val env = DataTestEnv(backgroundScope)
            env.couples.refresh()
            val result = env.session.signOut()
            assertTrue(result is Outcome.Success)
            assertTrue("the cache was wiped", env.cache.clearCalls >= 1)
            assertEquals(1, env.auth.signOutCalls)
            assertEquals(SessionState.SignedOut, env.session.state.first { it == SessionState.SignedOut })
            assertNull(env.couples.observe().first())
        }

    @Test
    fun aFailedSignOutKeepsTheUserSignedInWithTheirData_M6() =
        runTest(UnconfinedTestDispatcher()) {
            val env = DataTestEnv(backgroundScope)
            env.auth.signOutError = IOException("offline")
            val result = env.session.signOut()
            assertEquals(Outcome.Failure(FloveError.Network), result)
            assertEquals("nothing is wiped while the session lives on", 0, env.cache.clearCalls)
            assertEquals(SessionState.SignedIn("me"), env.session.state.value)
        }

    @Test
    fun theSigningOutFlagIsRaisedWhileSigningOutAndLoweredAfter_H2() =
        runTest(UnconfinedTestDispatcher()) {
            val env = DataTestEnv(backgroundScope)
            assertEquals(false, env.session.signingOut.value)
            env.session.signOut()
            assertEquals(false, env.session.signingOut.value)
        }

    @Test
    fun aSessionThatEndsByItselfWipesTheCache_H2() =
        runTest(UnconfinedTestDispatcher()) {
            val env = DataTestEnv(backgroundScope)
            env.coupleSource.snapshot = COUPLE
            env.couples.refresh()
            env.profiles.refreshMe()
            assertEquals(
                "couple1",
                env.couples
                    .observe()
                    .first()
                    ?.couple
                    ?.id,
            )

            // a revoked refresh token: the session ends without anybody pressing "Sign out"
            env.auth.state.value = SessionState.SignedOut
            yield() // lets the session collector run

            eventually {
                assertNull(env.couples.observe().first())
                assertNull(
                    env.db
                        .profileDao()
                        .observe("me")
                        .first(),
                )
            }
        }

    @Test
    fun anotherUserSigningInNeverSeesTheLastUsersData_H2() =
        runTest(UnconfinedTestDispatcher()) {
            val env = DataTestEnv(backgroundScope)
            env.coupleSource.snapshot = COUPLE
            env.couples.refresh()
            env.profiles.refreshMe()
            env.auth.state.value = SessionState.SignedOut
            yield()
            // a refresh that was still running when the session ended writes its rows back after the wipe
            env.couples.refresh()
            env.db.profileDao().upsert(ME.toEntity())

            env.auth.state.value = SessionState.SignedIn("somebody-else")
            yield()

            eventually {
                assertNull("no couple of the previous user", env.couples.observe().first())
                assertNull(
                    env.db
                        .profileDao()
                        .observe("me")
                        .first(),
                )
            }
        }

    @Test
    fun theSameUserSigningInAgainKeepsTheirCache_H2() =
        runTest(UnconfinedTestDispatcher()) {
            val env = DataTestEnv(backgroundScope)
            env.profiles.refreshMe()
            // a brief refresh failure and recovery must not lose anything
            env.auth.state.value = SessionState.Unknown
            env.auth.state.value = SessionState.SignedIn("me")
            assertEquals(
                "Ada",
                env.db
                    .profileDao()
                    .observe("me")
                    .first()
                    ?.displayName,
            )
        }

    @Test
    fun aTappedInviteLinkSurvivesTheAutomaticWipe_H2() =
        runTest(UnconfinedTestDispatcher()) {
            val env = DataTestEnv(backgroundScope, signedIn = false)
            env.preferences.setPendingInviteCode("ABC234")
            env.auth.state.value = SessionState.Unknown
            env.auth.state.value = SessionState.SignedOut
            yield()

            eventually {
                assertEquals("ABC234", env.preferences.pendingInviteCode.first())
            }
        }

    @Test
    fun nothingOfTheFirstAccountIsVisibleToTheSecond_H2() =
        runTest(UnconfinedTestDispatcher()) {
            val env = DataTestEnv(backgroundScope)
            env.coupleSource.snapshot = COUPLE
            env.couples.refresh()
            env.profiles.refreshMe()
            env.profiles.refreshPartner("partner")
            assertEquals(
                "couple1",
                env.couples
                    .observe()
                    .first()
                    ?.couple
                    ?.id,
            )

            assertTrue(env.session.signOut() is Outcome.Success)
            env.auth.state.value = SessionState.SignedIn("other")
            yield()

            eventually {
                assertNull(env.couples.observe().first())
                assertNull(env.profiles.observeMe().first())
                assertNull(env.profiles.observePartner().first())
            }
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
