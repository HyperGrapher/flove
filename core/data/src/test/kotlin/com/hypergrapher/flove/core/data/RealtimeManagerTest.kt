package com.hypergrapher.flove.core.data

import com.hypergrapher.flove.core.model.SessionState
import com.hypergrapher.flove.core.network.RealtimeSignal
import com.hypergrapher.flove.core.testing.FakeAuthDataSource
import com.hypergrapher.flove.core.testing.FakeRealtimeDataSource
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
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
    val signals = mutableListOf<RealtimeSignal>()
    var catchUps = 0

    override suspend fun dispatch(signal: RealtimeSignal) {
        signals += signal
    }

    override suspend fun catchUp() {
        catchUps++
    }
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
        val manager =
            RealtimeManager(
                session =
                    SessionRepository(
                        auth,
                        object : LocalCache {
                            override suspend fun clear() = Unit
                        },
                        com.hypergrapher.flove.core.testing
                            .FakeUserPreferences(),
                        scope.backgroundScope,
                    ),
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

            rig.fg.state.value = false
            assertEquals(0, rig.source.activeChannels)

            rig.fg.state.value = true
            assertEquals(1, rig.source.activeChannels)
            assertEquals(2, rig.sync.catchUps)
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
    fun signalsAreHandedToTheDispatcher() =
        runTest(UnconfinedTestDispatcher()) {
            val rig = Rig(this)
            rig.manager.start()
            rig.source.emit(RealtimeSignal.FeedEventInserted("question_answered"))
            rig.source.emit(RealtimeSignal.CoupleChanged)
            assertEquals(
                listOf(RealtimeSignal.FeedEventInserted("question_answered"), RealtimeSignal.CoupleChanged),
                rig.sync.signals,
            )
        }

    @Test
    fun backoffRepeatsTheLastDelay() {
        val b = Backoff(listOf(1, 2, 3))
        assertEquals(listOf(1L, 2L, 3L, 3L, 3L), (0..4).map(b::delayFor))
    }
}
