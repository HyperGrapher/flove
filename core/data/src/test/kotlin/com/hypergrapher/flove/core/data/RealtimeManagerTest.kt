package com.hypergrapher.flove.core.data

import com.hypergrapher.flove.core.model.SessionState
import com.hypergrapher.flove.core.network.RealtimeSignal
import com.hypergrapher.flove.core.testing.FakeAuthDataSource
import com.hypergrapher.flove.core.testing.FakeRealtimeDataSource
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.IOException

private class FakeCurrentCouple(
    initial: String? = "couple1",
) : CurrentCouple {
    val id = MutableStateFlow(initial)
    override val coupleId: Flow<String?> = id
}

private class RecordingSync : SyncTarget {
    val batches = mutableListOf<List<RealtimeSignal>>()
    val signals: List<RealtimeSignal> get() = batches.flatten()

    /** How often the channel was (re)joined; each one makes the dispatcher catch up. */
    val joins: Int get() = signals.count { it == RealtimeSignal.Subscribed }

    override suspend fun dispatch(signals: List<RealtimeSignal>) {
        batches += signals
    }

    override suspend fun catchUp() = Unit
}

/** Pure fakes, virtual time: the open/close rules do not depend on Room or the network. */
class RealtimeManagerTest {
    private class Rig(
        scope: TestScope,
        signedIn: Boolean = true,
        paired: Boolean = true,
        foreground: Boolean = true,
    ) {
        val auth = FakeAuthDataSource(if (signedIn) SessionState.SignedIn("me") else SessionState.SignedOut)
        val couple = FakeCurrentCouple(if (paired) "couple1" else null)
        val fg = FakeForeground(foreground)
        val source = FakeRealtimeDataSource()
        val sync = RecordingSync()
        val session =
            SessionRepository(
                auth,
                object : LocalCache {
                    override suspend fun clear() = Unit
                },
                com.hypergrapher.flove.core.testing
                    .FakeUserPreferences(),
                scope.backgroundScope,
            )
        val manager =
            RealtimeManager(
                session = session,
                currentCouple = couple,
                foreground = fg,
                realtime = source,
                sync = sync,
                scope = scope.backgroundScope,
            )
    }

    @Test
    fun staysClosedWhenSignedOut() =
        runTest(UnconfinedTestDispatcher()) {
            val rig = Rig(this, signedIn = false)
            rig.manager.start()
            assertEquals(0, rig.source.activeChannels)
            assertEquals(0, rig.source.openedFor.size)
        }

    @Test
    fun staysClosedInTheBackground() =
        runTest(UnconfinedTestDispatcher()) {
            val rig = Rig(this, foreground = false)
            rig.manager.start()
            assertEquals(0, rig.source.openedFor.size)
        }

    @Test
    fun staysClosedWhileUnpaired() =
        runTest(UnconfinedTestDispatcher()) {
            val rig = Rig(this, paired = false)
            rig.manager.start()
            assertEquals(0, rig.source.openedFor.size)
        }

    @Test
    fun opensWhenSignedInPairedAndInForeground_closesInBackground_reopensOnReturn() =
        runTest(UnconfinedTestDispatcher()) {
            val rig = Rig(this)
            rig.manager.start()
            assertEquals(1, rig.source.activeChannels)
            assertEquals(listOf("couple1"), rig.source.openedFor)
            advanceTimeBy(BATCH_WINDOW_MS + 1)

            rig.fg.state.value = false
            assertEquals(0, rig.source.activeChannels)

            rig.fg.state.value = true
            assertEquals(1, rig.source.activeChannels)
            advanceTimeBy(BATCH_WINDOW_MS + 1)
            assertEquals("every (re)join catches up", 2, rig.sync.joins)
        }

    @Test
    fun closesOnSignOutAndWhenUnpaired() =
        runTest(UnconfinedTestDispatcher()) {
            val rig = Rig(this)
            rig.manager.start()
            rig.couple.id.value = null
            assertEquals(0, rig.source.activeChannels)
            rig.couple.id.value = "couple1"
            assertEquals(1, rig.source.activeChannels)
            rig.auth.state.value = SessionState.SignedOut
            assertEquals(0, rig.source.activeChannels)
        }

    @Test
    fun startIsIdempotent() =
        runTest(UnconfinedTestDispatcher()) {
            val rig = Rig(this)
            rig.manager.start()
            rig.manager.start()
            assertEquals(1, rig.source.activeChannels)
            assertEquals(1, rig.source.openedFor.size)
        }

    @Test
    fun reconnectsWithBackoffAfterAFailure() =
        runTest(UnconfinedTestDispatcher()) {
            val rig = Rig(this)
            rig.manager.backoff = Backoff(listOf(1_000))
            rig.source.failNextOpen = IOException("socket closed")
            rig.manager.start()
            assertEquals(0, rig.source.activeChannels)
            advanceTimeBy(1_100)
            assertEquals(1, rig.source.activeChannels)
            assertEquals(2, rig.source.openedFor.size)
        }

    @Test
    fun aBurstOfSignalsIsHandedOverAsOneBatch_M9() =
        runTest(UnconfinedTestDispatcher()) {
            val rig = Rig(this)
            rig.manager.start()
            rig.source.emit(RealtimeSignal.FeedEventInserted("question_answered"))
            rig.source.emit(RealtimeSignal.CoupleChanged)
            advanceTimeBy(BATCH_WINDOW_MS + 1)
            assertEquals(
                listOf(
                    listOf(
                        RealtimeSignal.Subscribed,
                        RealtimeSignal.FeedEventInserted("question_answered"),
                        RealtimeSignal.CoupleChanged,
                    ),
                ),
                rig.sync.batches,
            )
        }

    @Test
    fun aSilentRejoinMakesTheAppCatchUp_M7() =
        runTest(UnconfinedTestDispatcher()) {
            val rig = Rig(this)
            rig.manager.start()
            advanceTimeBy(BATCH_WINDOW_MS + 1)
            assertEquals(1, rig.sync.joins)
            // supabase-kt rejoins by itself after a dropped connection and reports SUBSCRIBED again
            rig.source.emit(RealtimeSignal.Subscribed)
            advanceTimeBy(BATCH_WINDOW_MS + 1)
            assertEquals(2, rig.sync.joins)
        }

    @Test
    fun batchingGroupsASlowBurstAndKeepsQuietSignalsApart() =
        runTest {
            val batches =
                flow {
                    emit(1)
                    emit(2)
                    delay(1_000)
                    emit(3)
                }.batched(300).toList()
            assertEquals(listOf(listOf(1, 2), listOf(3)), batches)
        }

    @Test
    fun anExplicitSignOutClosesTheChannelFirst_H2() =
        runTest(UnconfinedTestDispatcher()) {
            val rig = Rig(this)
            rig.manager.start()
            assertEquals(1, rig.source.activeChannels)
            rig.session.signOut()
            assertEquals(0, rig.source.activeChannels)
        }

    @Test
    fun backoffRepeatsTheLastDelay() {
        val b = Backoff(listOf(1, 2, 3))
        assertEquals(listOf(1L, 2L, 3L, 3L, 3L), (0..4).map(b::delayFor))
    }
}
