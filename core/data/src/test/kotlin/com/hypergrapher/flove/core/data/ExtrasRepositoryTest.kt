package com.hypergrapher.flove.core.data

import com.hypergrapher.flove.core.common.FloveError
import com.hypergrapher.flove.core.common.Outcome
import com.hypergrapher.flove.core.model.games.BucketItem
import com.hypergrapher.flove.core.model.games.CheckInValue
import com.hypergrapher.flove.core.model.games.DateIdea
import com.hypergrapher.flove.core.model.games.DateIdeas
import com.hypergrapher.flove.core.testing.ExtrasFixtures
import com.hypergrapher.flove.core.testing.GameFixtures
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.IOException

/** M16: the check-in's draft on the phone, the cached state and the bucket list's instant tick. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ExtrasRepositoryTest {
    private suspend fun TestScope.env(): DataTestEnv {
        val env = DataTestEnv(backgroundScope)
        env.coupleSource.snapshot = COUPLE
        env.couples.refresh()
        env.extrasSource.checkIn = ExtrasFixtures.plain
        env.extrasSource.current = ExtrasFixtures.empty.copy(bucket = ExtrasFixtures.bucket)
        env.extras.refresh()
        return env
    }

    @Test
    fun answersWaitOnThePhoneAndGoOutTogether() =
        runTest {
            val env = env()
            val id = (env.extras.startCheckIn() as Outcome.Success).value
            env.extras.answerCheckIn(id, "connected", CheckInValue(n = 4))
            env.extras.answerCheckIn(id, "moment", CheckInValue(text = "The call"))
            env.extras.answerCheckIn(id, "moment", null)
            assertEquals(listOf("start check-in"), env.extrasSource.calls.toList())

            env.extrasSource.error = IOException("offline")
            assertTrue(env.extras.finishCheckIn(id) is Outcome.Failure)
            assertEquals(
                4,
                env.extras
                    .draft(id)
                    .first()["connected"]
                    ?.n,
            )

            env.extrasSource.error = null
            assertTrue(env.extras.finishCheckIn(id) is Outcome.Success)
            assertEquals("answer connected,moment true", env.extrasSource.calls.last())
            assertTrue(
                env.extras
                    .draft(id)
                    .first()
                    .isEmpty(),
            )
            assertTrue(
                env.extras
                    .checkIn(id)
                    .first()!!
                    .mineDone,
            )
            env.close()
        }

    @Test
    fun aTickShowsAtOnceAndGoesBackWhenRefused() =
        runTest {
            val env = env()

            suspend fun item() =
                env.extras.state
                    .first()!!
                    .bucket
                    .first { it.id == "b2" }
            assertTrue(env.extras.setDone("b2", true) is Outcome.Success)
            assertTrue(item().done)
            env.extrasSource.error = IOException("offline")
            assertTrue(env.extras.setDone("b2", false) is Outcome.Failure)
            assertTrue(item().done)
            env.close()
        }

    @Test
    fun aWishIsAddedWithWhereItComesFrom() =
        runTest {
            val env = env()
            env.extras.addToBucket(" Ferry ", BucketItem.DATE_IDEA, "ferry")
            assertEquals("add Ferry date_idea ferry", env.extrasSource.calls.last())
            assertEquals(
                "Ferry",
                env.extras.state
                    .first()!!
                    .bucket
                    .first()
                    .title,
            )
            env.close()
        }

    @Test
    fun anotherAccountNeverSeesTheCache() =
        runTest {
            val env = env()
            env.session.signOut()
            env.extrasSource.current = ExtrasFixtures.full
            assertTrue(env.extras.refresh() is Outcome.Failure)
            assertNull(
                env.extras.state
                    .first()
                    ?.pauseWord,
            )
            env.close()
        }

    // review M16 H1
    @Test
    fun aWeekThatIsOverTakesItsDraftAlong() =
        runTest {
            val env = env()
            val id = (env.extras.startCheckIn() as Outcome.Success).value
            env.extras.answerCheckIn(id, "connected", CheckInValue(n = 4))
            env.extrasSource.finishError = IllegalStateException("FLOVE:EXPIRED")
            assertEquals(Outcome.Failure(FloveError.Expired), env.extras.finishCheckIn(id))
            assertTrue(
                env.extras
                    .draft(id)
                    .first()
                    .isEmpty(),
            )
            env.close()
        }

    // review M16 M1
    @Test
    fun onlyAnswersToItsOwnQuestionsAreSent() =
        runTest {
            val env = env()
            val id = (env.extras.startCheckIn() as Outcome.Success).value
            env.extras.answerCheckIn(id, "connected", CheckInValue(n = 4))
            env.extras.answerCheckIn(id, "experiment", CheckInValue(tried = CheckInValue.YES))
            env.extras.finishCheckIn(id)
            assertEquals("answer connected true", env.extrasSource.calls.last())
            env.close()
        }

    // review M16 M1
    @Test
    fun otherQuestionsAreFetchedAndTheDraftStays() =
        runTest {
            val env = env()
            val id = (env.extras.startCheckIn() as Outcome.Success).value
            env.extras.answerCheckIn(id, "connected", CheckInValue(n = 4))
            env.extrasSource.checkIn = ExtrasFixtures.fresh.copy(id = id)
            env.extrasSource.finishError = IllegalStateException("FLOVE:INVALID:unanswered")
            assertTrue(env.extras.finishCheckIn(id) is Outcome.Failure)
            assertEquals(
                ExtrasFixtures.fresh.cards.size,
                env.extras
                    .checkIn(id)
                    .first()
                    ?.cards
                    ?.size,
            )
            assertEquals(
                setOf("connected"),
                env.extras
                    .draft(id)
                    .first()
                    .keys,
            )
            env.close()
        }

    // review M16 M2
    @Test
    fun aVoteFetchesTheStateOnlyWhenItIsAMatch() =
        runTest {
            val env = env()
            env.extrasSource.ideas = DateIdeas(ExtrasFixtures.ideas)
            env.extrasSource.partnerYes += "i2"
            val before = env.extrasSource.stateReads
            env.extras.vote("i1", DateIdea.YES)
            env.extras.vote("i2", DateIdea.MAYBE)
            assertEquals(before, env.extrasSource.stateReads)
            env.extras.vote("i2", DateIdea.YES)
            assertEquals(before + 1, env.extrasSource.stateReads)
            env.close()
        }

    // review M16 M2
    @Test
    fun aMessageRefetchesOnlyTheCheckInOnTheScreen() =
        runTest {
            val env = env()
            val id = (env.extras.startCheckIn() as Outcome.Success).value
            val states = env.extrasSource.stateReads
            val reads = env.extrasSource.checkInReads
            env.extras.onThread()
            assertEquals(reads, env.extrasSource.checkInReads)
            env.extras.watchingCheckIn(id) { env.extras.onThread() }
            assertEquals(reads + 1, env.extrasSource.checkInReads)
            assertEquals(states, env.extrasSource.stateReads)
            env.close()
        }

    // review M16 L7
    @Test
    fun aDraftOfAnotherWeekGoes() =
        runTest {
            val env = env()
            val late = ExtrasFixtures.plain.copy(id = "late", partnerDoneAt = GameFixtures.now)
            env.extrasSource.current = env.extrasSource.current.copy(lateCheckin = late)
            listOf("old", "late").forEach { env.extras.answerCheckIn(it, "connected", CheckInValue(n = 4)) }
            env.extras.refresh()
            assertTrue(
                env.extras
                    .draft("old")
                    .first()
                    .isEmpty(),
            )
            assertEquals(
                1,
                env.extras
                    .draft("late")
                    .first()
                    .size,
            )
            env.close()
        }
}
