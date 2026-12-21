package com.hypergrapher.flove.core.data

import com.hypergrapher.flove.core.common.Outcome
import com.hypergrapher.flove.core.model.FeedEvent
import com.hypergrapher.flove.core.model.feed.FeedTypes
import com.hypergrapher.flove.core.model.letters.Letter
import com.hypergrapher.flove.core.model.letters.LetterOccasion
import com.hypergrapher.flove.core.model.letters.LetterStatus
import com.hypergrapher.flove.core.model.letters.LetterTrigger
import com.hypergrapher.flove.core.testing.sampleDailySet
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.IOException
import java.time.Instant
import java.time.LocalDate

/** Review M08: the feed's shared state (H1, H2, M1, M2, M6, M8) and the unsent read marks. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
class FeedRepositoryTest {
    // the fixed clock is 2026-12-16 18:00 in Berlin, so the couple's today is the 16th
    private val today = LocalDate.of(2026, 12, 16)

    private fun event(
        id: String,
        type: String = FeedTypes.QUESTION_ANSWERED,
        actor: String? = "partner",
        subject: String? = "item1",
        day: LocalDate = today,
        silent: Boolean = false,
        at: Long = 1_000,
    ) = FeedEvent(
        id = id,
        coupleId = "couple1",
        actorId = actor,
        type = type,
        subjectType = subject?.let { "question" },
        subjectId = subject,
        day = day,
        payloadJson = """{"set_id":"set1","question_key":"key1"}""",
        silent = silent,
        createdAt = Instant.ofEpochSecond(at),
    )

    private suspend fun kotlinx.coroutines.test.TestScope.env(): DataTestEnv {
        val env = DataTestEnv(backgroundScope)
        env.coupleSource.snapshot = COUPLE
        env.couples.refresh()
        env.questions.refreshToday()
        return env
    }

    @Test
    fun h1SilentNewDayEventsNeverReachTheFeed() =
        runTest(UnconfinedTestDispatcher()) {
            val env = env()
            env.feedSource.events = listOf(event("n1", FeedTypes.NEW_DAY, actor = null, subject = null, silent = true))
            env.feed.refreshLatest("couple1")
            val snapshot =
                env.feed.feed
                    .filterNotNull()
                    .first()
            assertTrue(snapshot.items.isEmpty())
            env.close()
        }

    @Test
    fun h2PartnerAnswerNeedsYouUntilTheItemSaysMine() =
        runTest(UnconfinedTestDispatcher()) {
            val env = env()
            env.feedSource.events = listOf(event("a1"))
            env.feed.refreshLatest("couple1")
            assertTrue(
                env.feed.feed
                    .filterNotNull()
                    .first()
                    .items
                    .single()
                    .needsYou,
            )

            env.questionsSource.submitAnswer("set1", "q1", 1, null)
            env.questions.refreshToday()
            assertFalse(
                env.feed.feed
                    .filterNotNull()
                    .first { it.items.isNotEmpty() && !it.items.single().needsYou }
                    .items
                    .single()
                    .needsYou,
            )
            env.close()
        }

    @Test
    fun h2OldAnswersAndUnknownItemsAreNotNeedsYou() =
        runTest(UnconfinedTestDispatcher()) {
            val env = env()
            env.feedSource.events =
                listOf(
                    event("old", day = today.minusDays(2), at = 1_000),
                    event("unknown", subject = "item-gone", at = 2_000),
                )
            env.feed.refreshLatest("couple1")
            val items =
                env.feed.feed
                    .filterNotNull()
                    .first { it.items.size == 2 }
                    .items
            assertTrue(items.none { it.needsYou })
            env.close()
        }

    @Test
    fun h2MissingItemsOfYesterdayAreFetchedById() =
        runTest(UnconfinedTestDispatcher()) {
            val env = env()
            val yesterday = sampleDailySet(id = "set0", day = today.minusDays(1))
            env.questionsSource.olderSets +=
                yesterday.copy(items = yesterday.items.map { it.copy(itemId = "old-${it.itemId}") })
            env.feedSource.events = listOf(event("y1", subject = "old-item1", day = today.minusDays(1)))
            env.feed.refreshLatest("couple1")
            assertFalse(
                env.feed.feed
                    .filterNotNull()
                    .first()
                    .items
                    .single()
                    .needsYou,
            ) // unknown item
            env.feed.fetchMissingQuestionItems("couple1", today)
            assertTrue(
                env.feed.feed
                    .filterNotNull()
                    .first { it.items.single().needsYou }
                    .items
                    .single()
                    .needsYou,
            )
            env.close()
        }

    private fun letterEvent(
        id: String,
        letter: String,
    ) = event(id, type = FeedTypes.LETTER_DELIVERED, subject = letter).copy(subjectType = "letter")

    private fun letter(
        id: String,
        from: String,
        to: String,
        status: LetterStatus,
    ) = Letter(
        id = id,
        fromUser = from,
        toUser = to,
        title = "t$id",
        occasion = LetterOccasion.Anytime,
        trigger = LetterTrigger.Anytime,
        openAt = null,
        triggerMoods = emptyList(),
        status = status,
        sealedAt = Instant.ofEpochSecond(1_000),
        deliveredAt = Instant.ofEpochSecond(1_000),
        openedAt = null,
        createdAt = Instant.ofEpochSecond(1_000),
    )

    @Test
    fun m6DeliveredLetterRowsAreNotNeedsYouBeforeTheLetterListHasLoaded() =
        runTest(UnconfinedTestDispatcher()) {
            val env = env()
            env.feedSource.events = (1..3).map { letterEvent("e$it", "old$it").copy(day = today.minusDays(9)) }
            env.feed.refreshLatest("couple1")
            val items =
                env.feed.feed
                    .filterNotNull()
                    .first { it.items.size == 3 }
                    .items
            assertEquals(0, items.count { it.needsYou }) // empty Room: three old delivered rows give badge 0
            env.close()
        }

    @Test
    fun m6ADeliveredRowIsNeedsYouOnlyForALetterToMeThatIsNotOpened() =
        runTest(UnconfinedTestDispatcher()) {
            val env = env()
            env.lettersSource.letters +=
                listOf(
                    letter("toMe", from = "partner", to = ME.id, status = LetterStatus.Delivered),
                    letter("opened", from = "partner", to = ME.id, status = LetterStatus.Opened),
                    letter("mine", from = ME.id, to = "partner", status = LetterStatus.Delivered),
                )
            env.feedSource.events =
                listOf(letterEvent("e1", "toMe"), letterEvent("e2", "opened"), letterEvent("e3", "mine"))
            env.letters.refresh()
            env.feed.refreshLatest("couple1")
            val items =
                env.feed.feed
                    .filterNotNull()
                    .first { it.items.size == 3 }
                    .items
            assertEquals(listOf("toMe"), items.filter { it.needsYou }.map { it.event.subjectId })
            env.close()
        }

    @Test
    fun m6AFailedMarkIsSentAgainWithTheNextCall() =
        runTest(UnconfinedTestDispatcher()) {
            val env = env()
            env.feedSource.events = listOf(event("a1"), event("a2", at = 2_000))
            env.feed.refreshLatest("couple1")
            env.feedSource.error = IOException("offline")
            assertTrue(env.feed.markRead(listOf("a1")) is Outcome.Failure)
            assertTrue(env.feedSource.markedRead.isEmpty())

            env.feedSource.error = null
            assertTrue(env.feed.markRead(listOf("a2")) is Outcome.Success)
            assertEquals(setOf("a1", "a2"), env.feedSource.markedRead.toSet())
            // nothing is sent twice
            env.feed.markRead(emptyList())
            assertEquals(2, env.feedSource.markedRead.size)
            env.close()
        }

    @Test
    fun m6UnsentMarksGoInBatchesOfAtMost500() =
        runTest(UnconfinedTestDispatcher()) {
            val env = env()
            env.feedSource.events = (1..3).map { event("a$it", at = it.toLong()) }
            env.feed.refreshLatest("couple1")
            val ids = (1..1_200).map { "x$it" }
            env.feed.markRead(ids)
            assertEquals(listOf(500, 500, 200), env.feedSource.markReadBatches.map { it.size })
            env.close()
        }

    @Test
    fun m1ReadingASubjectReadsItsFeedRows() =
        runTest(UnconfinedTestDispatcher()) {
            val env = env()
            env.feedSource.events =
                listOf(
                    event("a1", at = 1_000),
                    event("m1", FeedTypes.THREAD_MESSAGE, at = 2_000),
                    event("other", subject = "item2", at = 3_000),
                )
            env.feed.refreshLatest("couple1")
            assertEquals(
                3,
                env.feed.feed
                    .filterNotNull()
                    .first { it.items.size == 3 }
                    .items
                    .count { it.unread },
            )

            env.feed.markSubjectRead("item1")
            val items =
                env.feed.feed
                    .filterNotNull()
                    .first { s -> s.items.count { it.unread } == 1 }
                    .items
            assertEquals(listOf("other"), items.filter { it.unread }.map { it.event.id })
            env.close()
        }

    @Test
    fun l7MarkAllReadCanBeUndoneBeforeTheServerIsTold() =
        runTest(UnconfinedTestDispatcher()) {
            val env = env()
            env.feedSource.events = listOf(event("a1"), event("a2", at = 2_000))
            env.feed.refreshLatest("couple1")
            val ids = env.feed.markAllReadLocally("couple1")
            assertEquals(setOf("a1", "a2"), ids.toSet())
            assertEquals(
                0,
                env.feed.feed
                    .filterNotNull()
                    .first { s ->
                        s.items.none { it.unread }
                    }.items
                    .count { it.unread },
            )
            env.feed.undoMarkRead(ids)
            assertEquals(
                2,
                env.feed.feed
                    .filterNotNull()
                    .first { s ->
                        s.items.all { it.unread }
                    }.items
                    .count { it.unread },
            )
            assertEquals(0, env.feedSource.markedAllRead)

            env.feed.markAllReadLocally("couple1")
            env.feed.commitMarkAll()
            assertEquals(1, env.feedSource.markedAllRead)
            env.close()
        }
}
