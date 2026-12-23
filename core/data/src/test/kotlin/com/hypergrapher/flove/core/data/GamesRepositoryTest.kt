package com.hypergrapher.flove.core.data

import com.hypergrapher.flove.core.common.FloveError
import com.hypergrapher.flove.core.common.Outcome
import com.hypergrapher.flove.core.model.FeedEvent
import com.hypergrapher.flove.core.model.OpenTarget
import com.hypergrapher.flove.core.model.feed.FeedTargets
import com.hypergrapher.flove.core.model.games.Experiment
import com.hypergrapher.flove.core.model.games.ExploreState
import com.hypergrapher.flove.core.model.games.GameRound
import com.hypergrapher.flove.core.model.games.GameValue
import com.hypergrapher.flove.core.model.games.GrowthWish
import com.hypergrapher.flove.core.model.games.LearnedSummary
import com.hypergrapher.flove.core.model.games.PendingTurn
import com.hypergrapher.flove.core.model.games.RoundBody
import com.hypergrapher.flove.core.model.games.RoundCard
import com.hypergrapher.flove.core.model.games.RoundPrompt
import com.hypergrapher.flove.core.model.games.RoundRules
import com.hypergrapher.flove.core.model.games.RoundStep
import com.hypergrapher.flove.core.network.CardFlip
import com.hypergrapher.flove.core.network.GamePlace
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.IOException
import java.time.Instant
import java.time.LocalDate

/** M14: the answer queue (order, offline, refusals), the cached state, presence and the feed's game rules. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
class GamesRepositoryTest {
    private val x = GameValue(option = "x")
    private val y = GameValue(option = "y")

    private fun round(
        id: String = "r",
        type: String = "this_or_that",
    ) = GameRound(
        RoundCard(id, type, "tiny-debates", "Tiny Debates", size = 2),
        RoundBody(listOf(RoundPrompt("p1"), RoundPrompt("p2"))),
    )

    private suspend fun TestScope.env(): DataTestEnv {
        val env = DataTestEnv(backgroundScope)
        env.coupleSource.snapshot = COUPLE
        env.couples.refresh()
        env.gamesSource.rounds["r"] = round()
        env.games.refreshRound("r")
        return env
    }

    /** The couple comes from Room, which answers on its own threads. */
    private suspend fun until(condition: () -> Boolean) =
        withContext(Dispatchers.Default) { withTimeout(5_000) { while (!condition()) delay(5) } }

    private suspend fun DataTestEnv.shown() = checkNotNull(games.observeRound("r").first())

    @Test
    fun offlineAnswersShowAtOnceAndGoOutInOrderLater() =
        runTest(UnconfinedTestDispatcher()) {
            val env = env()
            env.gamesSource.error = IOException("offline")
            env.games.answer("r", "p1", "self", x)
            env.games.answer("r", "p1", "self", y)
            env.games.pass("r", "p2")
            env.games.finish("r")
            assertEquals(RoundStep.Waiting, RoundRules.step(env.shown()))
            assertEquals(
                y,
                env
                    .shown()
                    .prompts[0]
                    .mine["self"]
                    ?.value,
            )
            assertTrue(env.gamesSource.calls.isEmpty())
            assertTrue("another try is planned", env.gameRetries > 0)

            env.gamesSource.error = null
            env.games.sendQueue()
            assertEquals(
                listOf("answer p1 self x", "answer p1 self y", "pass p2", "finish r"),
                env.gamesSource.calls,
            )
            assertNull(env.db.gamesDao().nextInQueue())
            assertEquals(RoundStep.Waiting, RoundRules.step(env.shown()))
        }

    @Test
    fun aRoundFetchedBeforeAnAnswerDoesNotTakeItAway() =
        runTest(UnconfinedTestDispatcher()) {
            val env = env()
            val arrives = CompletableDeferred<Unit>()
            env.gamesSource.onItsWay = arrives
            val fetch = launch { env.games.refreshRound("r") }
            until { env.gamesSource.roundReads > 1 }
            val answer = launch { env.games.answer("r", "p1", "self", x) }
            // time enough for the answer to go out, if nothing holds it back
            withContext(Dispatchers.Default) { delay(300) }
            env.gamesSource.onItsWay = null
            arrives.complete(Unit)
            fetch.join()
            answer.join()
            assertEquals(
                x,
                env
                    .shown()
                    .prompts[0]
                    .mine["self"]
                    ?.value,
            )
        }

    @Test
    fun aSentAnswerStaysOnTheRoundWithoutFetchingItAgain() =
        runTest(UnconfinedTestDispatcher()) {
            val env = env()
            env.gamesSource.rounds.clear() // a fetch would fail
            env.games.answer("r", "p1", "self", x)
            assertEquals(
                x,
                env
                    .shown()
                    .prompts[0]
                    .mine["self"]
                    ?.value,
            )
            assertEquals(1, env.shown().card.myDone)
        }

    @Test
    fun aRefusedAnswerIsDroppedAndTheServersRoundShown() =
        runTest(UnconfinedTestDispatcher()) {
            val env = env()
            env.gamesSource.refuse = "answer p1"
            env.games.answer("r", "p1", "self", x)
            env.games.answer("r", "p2", "self", y)
            assertEquals(listOf("answer p2 self y"), env.gamesSource.calls)
            assertTrue(
                env
                    .shown()
                    .prompts[0]
                    .mine
                    .isEmpty(),
            )
        }

    // review M14 H1
    @Test
    fun aRefusedAnswerIsToldToTheScreenUntilShown() =
        runTest(UnconfinedTestDispatcher()) {
            val env = env()
            env.gamesSource.refuse = "answer p1"
            env.games.answer("r", "p1", "self", x)
            val refused =
                env.games.refused.value
                    .single()
            assertEquals(
                RefusedTurn("r", PendingTurn.Action.Answer, "p1", FloveError.Validation("locked")),
                refused,
            )
            env.games.refusalShown(refused)
            assertTrue(
                env.games.refused.value
                    .isEmpty(),
            )
        }

    // review M14 H1
    @Test
    fun aFailingRowOfOneRoundDoesNotHoldAnother() =
        runTest(UnconfinedTestDispatcher()) {
            val env = env()
            env.gamesSource.rounds["s"] = round("s")
            env.games.refreshRound("s")
            env.gamesSource.error = IOException("offline")
            env.games.answer("r", "p1", "self", x)
            env.games.answer("s", "p2", "self", y)
            env.gamesSource.error = null
            env.gamesSource.refuse = "answer p1"
            env.gamesSource.refusal = IllegalStateException("boom")
            env.games.sendQueue()
            assertEquals(listOf("answer p2 self y"), env.gamesSource.calls)
            assertEquals(
                "r",
                env.db
                    .gamesDao()
                    .nextInQueue()
                    ?.roundId,
            )
        }

    // review M14 L7
    @Test
    fun oldRoundsLeaveTheCacheAndAnotherCouplesCacheGoes() =
        runTest(UnconfinedTestDispatcher()) {
            val env = env()
            env.gamesSource.rounds["s"] = round("s")
            env.games.refreshRound("s")
            env.gamesSource.state = ExploreState(open = listOf(round("s").card))
            env.clock.current = env.clock.current.plus(java.time.Duration.ofDays(31))
            env.games.refreshExplore()
            assertNull(
                env.games
                    .observeRound("r")
                    .first(),
            )
            assertTrue(env.games.observeRound("s").first() != null)

            env.gamesSource.error = IOException("offline")
            env.games.answer("s", "p1", "self", x)
            env.coupleSource.snapshot = COUPLE.copy(couple = COUPLE.couple.copy(id = "couple2"))
            env.couples.refresh()
            env.games.refreshExplore()
            assertNull(env.db.gamesDao().nextInQueue())
            assertNull(
                env.games
                    .observeRound("s")
                    .first(),
            )
        }

    @Test
    fun aServerErrorIsTriedFiveTimesAndThenLetGo() =
        runTest(UnconfinedTestDispatcher()) {
            val env = env()
            env.gamesSource.error = IllegalStateException("boom")
            env.games.answer("r", "p1", "self", x)
            repeat(4) { env.games.sendQueue() }
            assertEquals(
                5,
                env.db
                    .gamesDao()
                    .nextInQueue()
                    ?.attempts,
            )
            env.games.sendQueue()
            assertNull(env.db.gamesDao().nextInQueue())
        }

    @Test
    fun deepTalkIsFetchedAfterEachAnswerBecauseTheCardMayOpen() =
        runTest(UnconfinedTestDispatcher()) {
            val env = env()
            env.gamesSource.rounds["r"] = round(type = "deep_talk")
            env.games.refreshRound("r")
            env.gamesSource.rounds["r"] =
                round(type = "deep_talk").let { it.copy(body = RoundBody(it.prompts.map { p -> p.copy(open = true) })) }
            env.games.answer("r", "p1", "self", GameValue(text = "hi"))
            assertTrue(env.shown().prompts[0].open)
        }

    @Test
    fun exploreOpensFromTheCacheAndASignalRefreshesTheRoundOnScreen() =
        runTest(UnconfinedTestDispatcher()) {
            val env = env()
            env.gamesSource.state = ExploreState(comfort = 3)
            env.games.refreshExplore()
            env.gamesSource.error = IOException("offline")
            assertTrue(env.games.refreshExplore() is Outcome.Failure)
            assertEquals(
                3,
                env.games.explore
                    .first()
                    ?.comfort,
            )

            env.gamesSource.error = null
            val onScreen = kotlinx.coroutines.CompletableDeferred<Unit>()
            val watching =
                launch {
                    env.games.watching("r") {
                        onScreen.complete(Unit)
                        kotlinx.coroutines.awaitCancellation()
                    }
                }
            onScreen.await()
            env.gamesSource.rounds["r"] = round().let { it.copy(card = it.card.copy(partnerDone = 2)) }
            env.games.refresh()
            assertEquals(2, env.shown().card.partnerDone)
            watching.cancel()
        }

    @Test
    fun theRoomIsOpenOnlyWhileAGameScreenIsOnAndShowsThePartner() =
        runTest(UnconfinedTestDispatcher()) {
            val env = env()
            assertEquals(0, env.gamesRoom.open)
            val explore = launch { env.gamesLive.stay() }
            until { env.gamesRoom.open == 1 }
            env.gamesRoom.places.value = listOf(GamePlace(ME.id, "explore"))
            assertNull(env.gamesLive.partner.value)
            env.gamesRoom.places.value += GamePlace(PARTNER.id, "round", "r")
            until { env.gamesLive.partner.value == PartnerPlace("r") }
            val round = launch { env.gamesLive.stay("r") }
            until {
                env.gamesRoom.shown
                    .last()
                    .roundId == "r"
            }
            round.cancel()
            until {
                env.gamesRoom.shown
                    .last()
                    .roundId == null
            }
            explore.cancel()
            assertEquals("a screen change does not leave the room", 1, env.gamesRoom.open)
            advanceTimeBy(4_000)
            until { env.gamesRoom.open == 0 && env.gamesLive.partner.value == null }
        }

    @Test
    fun aPartnerOnHomeIsHereButNotReadyToPlay() =
        runTest(UnconfinedTestDispatcher()) {
            val env = env()
            val home = launch { env.gamesLive.stayOnHome() }
            until { env.gamesRoom.open == 1 }
            assertEquals(
                GamePlace.HOME,
                env.gamesRoom.shown
                    .last()
                    .screen,
            )
            env.gamesRoom.places.value = listOf(GamePlace(ME.id, "home"), GamePlace(PARTNER.id, "home"))
            until { env.gamesLive.partnerHere.value }
            assertNull(env.gamesLive.partner.value)
            env.gamesRoom.places.value = listOf(GamePlace(ME.id, "home"))
            until { !env.gamesLive.partnerHere.value }
            home.cancel()
        }

    @Test
    fun aFlipFetchesTheRoundBeforeTheCardTurns() =
        runTest(UnconfinedTestDispatcher()) {
            val env = env()
            launch { env.gamesLive.stay("r") }.also { stay ->
                until { env.gamesRoom.open == 1 }
                val flips = mutableListOf<CardFlip>()
                val listening = launch { env.gamesLive.flips.collect { flips += it } }
                env.gamesSource.rounds["r"] = round().let { it.copy(card = it.card.copy(partnerDone = 1)) }
                env.gamesRoom.partnerFlips.emit(CardFlip("r", "p1"))
                until { flips.isNotEmpty() }
                assertEquals(listOf(CardFlip("r", "p1")), flips)
                assertEquals(1, env.shown().card.partnerDone)
                env.gamesLive.flip("r", "p2")
                until { env.gamesRoom.sent == listOf(CardFlip("r", "p2")) }
                listening.cancel()
                stay.cancel()
            }
        }

    @Test
    fun aGameRowNeedsMeWhileItIsMyTurnAndLeadsToItsRound() =
        runTest(UnconfinedTestDispatcher()) {
            val env = env()

            fun event(
                id: String,
                type: String,
                subject: String,
                subjectType: String = "game",
            ) = FeedEvent(
                id = id,
                coupleId = "couple1",
                actorId = PARTNER.id,
                type = type,
                subjectType = subjectType,
                subjectId = subject,
                day = LocalDate.of(2026, 12, 16),
                payloadJson = """{"round_id":"r","title":"Tiny Debates"}""",
                silent = false,
                createdAt = Instant.parse("2026-12-16T10:00:00Z"),
            )
            env.feedSource.events = listOf(event("e1", "game_turn", "r"), event("e2", "game_finished", "done"))
            env.gamesSource.state =
                ExploreState(open = listOf(round().card), reveal = listOf(round("done").card.copy(status = "complete")))
            env.games.refreshExplore()
            env.feed.refreshLatest("couple1")
            val items = checkNotNull(env.feed.feed.first { it != null && it.items.size == 2 }).items
            assertTrue(items.all { it.needsYou && it.title == "Tiny Debates" })

            env.gamesSource.state = ExploreState()
            env.games.refreshExplore()
            assertTrue(
                checkNotNull(
                    env.feed.feed.first { s ->
                        s?.items?.none { it.needsYou } == true
                    },
                ).items.isNotEmpty(),
            )
            assertEquals(OpenTarget.Round("r"), FeedTargets.of(event("e1", "game_turn", "r")))
            assertEquals(OpenTarget.Round("r", "p1"), FeedTargets.of(event("e3", "thread_message", "p1")))
        }

    @Test
    fun aCheckUpsWishGoesOutBeforeTheTurnIsFinished() =
        runTest(UnconfinedTestDispatcher()) {
            val env = env()
            env.gamesSource.error = IOException("offline")
            env.games.setGrowth("r", GrowthWish("hd_heard", "talked more"))
            env.games.finish("r")
            assertEquals(
                "talked more",
                env
                    .shown()
                    .body.growth
                    ?.mine
                    ?.wish,
            )
            env.gamesSource.error = null
            env.games.sendQueue()
            assertEquals(listOf("growth r hd_heard talked more", "finish r"), env.gamesSource.calls)
        }

    @Test
    fun answeringTheExperimentUpdatesWhatWeHaveLearned() =
        runTest(UnconfinedTestDispatcher()) {
            val env = env()
            val day = LocalDate.of(2026, 12, 22)
            val experiment = Experiment("e", "r", "walked", startsOn = day, endsOn = day.plusDays(6))
            env.gamesSource.learned = LearnedSummary(experiment = experiment)
            env.games.refreshLearned()
            env.games.setExperimentStatus(experiment, Experiment.STATUS_TRIED)
            assertEquals(
                true,
                env.games.learned
                    .first()
                    ?.experiment
                    ?.tried,
            )
        }
}
