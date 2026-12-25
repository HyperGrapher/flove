package com.hypergrapher.flove.core.data

import com.hypergrapher.flove.core.model.FeedEvent
import com.hypergrapher.flove.core.network.RealtimeSignal
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.Instant
import java.time.LocalDate

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class SyncDispatcherTest {
    private suspend fun DataTestEnv.paired() {
        coupleSource.snapshot = COUPLE
        couples.refresh()
    }

    @Test
    fun aFeedSignalRefetchesTheFeedAndRunsTheTypeAction() =
        runTest(UnconfinedTestDispatcher()) {
            val env = DataTestEnv(backgroundScope)
            env.paired()
            env.feedSource.events =
                listOf(
                    FeedEvent(
                        "e1",
                        "couple1",
                        "partner",
                        "question_answered",
                        null,
                        null,
                        LocalDate.of(2026, 12, 16),
                        "{}",
                        false,
                        Instant.ofEpochSecond(10),
                    ),
                )
            var ran = 0
            val dispatcher = SyncDispatcher(mapOf("question_answered" to SyncAction { ran++ }), env.couples, env.feed)
            dispatcher.dispatch(RealtimeSignal.FeedEventInserted("question_answered"))
            dispatcher.dispatch(RealtimeSignal.FeedEventInserted("unknown_type"))
            assertEquals(1, ran)
            assertEquals(2, env.feedSource.fetchCalls)
            assertEquals(
                1,
                env.feed
                    .observeRecent("couple1")
                    .first()
                    .size,
            )
            env.close()
        }

    @Test
    fun aCoupleSignalRefreshesTheCouple() =
        runTest(UnconfinedTestDispatcher()) {
            val env = DataTestEnv(backgroundScope)
            env.paired()
            val before = env.coupleSource.fetchCalls
            env.dispatcher.dispatch(RealtimeSignal.CoupleChanged)
            assertEquals(before + 1, env.coupleSource.fetchCalls)
            env.close()
        }

    @Test
    fun catchUpRefreshesCoupleAndFeed() =
        runTest(UnconfinedTestDispatcher()) {
            val env = DataTestEnv(backgroundScope)
            env.paired()
            env.dispatcher.catchUp()
            assertEquals(1, env.feedSource.fetchCalls)
        }

    // M13 follow-up: the partner's "Just me" event has no other way onto a phone that was away
    @Test
    fun theCatchUpBringsInAJustMeEventRow() =
        runTest(UnconfinedTestDispatcher()) {
            val env = DataTestEnv(backgroundScope)
            env.paired()
            val old = feedEvent("old", "question_answered", "{}", 10)
            val added = feedEvent("e2", "event_created", """{"title":"Dentist","just_me":true}""", 20)

            // cold start with an empty cache
            env.feedSource.events = listOf(old)
            env.dispatcher.dispatch(RealtimeSignal.Subscribed)
            // back from the background: the channel rejoins, and the new row is there
            env.feedSource.events = listOf(added, old)
            env.dispatcher.dispatch(RealtimeSignal.Subscribed)

            assertEquals(
                listOf("e2", "old"),
                env.feed
                    .observeRecent("couple1")
                    .first()
                    .map { it.id },
            )
            env.close()
        }

    private fun feedEvent(
        id: String,
        type: String,
        payload: String,
        at: Long,
    ) = FeedEvent(
        id,
        "couple1",
        "partner",
        type,
        null,
        null,
        LocalDate.of(2026, 12, 16),
        payload,
        false,
        Instant.ofEpochSecond(at),
    )

    @Test
    fun premiumChangedRefetchesTheCoupleSoBothPhonesAgree() =
        runTest(UnconfinedTestDispatcher()) {
            val env = DataTestEnv(backgroundScope)
            env.paired()
            val premium = PremiumSyncAction(env.couples)
            val dispatcher = SyncDispatcher(mapOf("premium_changed" to premium), env.couples, env.feed)
            env.coupleSource.snapshot =
                COUPLE.copy(
                    couple = COUPLE.couple.copy(premiumSource = com.hypergrapher.flove.core.model.PremiumSource.Test),
                )
            dispatcher.dispatch(RealtimeSignal.FeedEventInserted("premium_changed"))
            val state =
                PremiumRepository(
                    env.couples,
                    com.hypergrapher.flove.core.testing
                        .FakePremiumDataSource(),
                    devPartnerFor(env),
                    env.clock,
                ).state
                    .first()
            assertEquals(true, state.isPremium)
            env.close()
        }

    private fun devPartnerFor(env: DataTestEnv) =
        DevPartnerRepository(
            env.session,
            env.couples,
            env.profiles,
            com.hypergrapher.flove.core.testing
                .FakeDevPartnerDataSource(),
            com.hypergrapher.flove.core.testing
                .FakeStorageDataSource(),
            com.hypergrapher.flove.core.testing.FakeTune,
        )
}
