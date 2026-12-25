package com.hypergrapher.flove.core.testing

import androidx.compose.runtime.key
import com.hypergrapher.flove.core.common.Clock
import com.hypergrapher.flove.core.model.music.ListenSession
import com.hypergrapher.flove.core.model.music.ListenSong
import com.hypergrapher.flove.core.model.music.ListenState
import com.hypergrapher.flove.core.model.music.PlayableSong
import com.hypergrapher.flove.core.model.music.SongCard
import com.hypergrapher.flove.core.network.ListenAction
import com.hypergrapher.flove.core.network.ListenDataSource
import com.hypergrapher.flove.core.network.ListenRoomDataSource
import com.hypergrapher.flove.core.network.ListenSignal
import java.time.Duration
import java.time.Instant
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch

/** The server of "Listen together", as far as one phone sees it: [change] is what my partner's phone does. */
class FakeListenDataSource(
    private val me: String,
    private val clock: Clock = FixedClock,
    /** How far the server's clock is ahead of the phone's. */
    var ahead: Duration = Duration.ZERO,
) : ListenDataSource {
    var session: ListenSession? = null
    var error: Exception? = null
    val asked = mutableListOf<String>()
    var kept = 0

    /** Every look with an open page. */
    var looks = 0

    fun now(): Instant = clock.now() + ahead

    fun change(what: (ListenSession) -> ListenSession) {
        session = session?.let { what(it).copy(seq = it.seq + 1) }
    }

    private fun told(
        word: String,
        what: (ListenSession) -> ListenSession = { it },
    ): ListenSession {
        error?.let { throw it }
        asked += word
        change(what)
        return checkNotNull(session)
    }

    override suspend fun serverTime(): Instant {
        error?.let { throw it }
        return now()
    }

    override suspend fun session(here: Boolean): ListenSession? {
        error?.let { throw it }
        if (here) {
            looks++
            session = session?.let { if (it.joined || it.startedBy == me) it.copy(here = it.here + me) else it }
        }
        return session
    }

    override suspend fun invite(
        song: PlayableSong,
        positionMs: Long,
    ): ListenSession {
        val old = session
        val next = listenSong(song, me)
        if (old != null && old.state == ListenState.On) return told("song") { it.startSong(next) }
        if (old != null && old.state == ListenState.Invited && old.startedBy != me) return join()
        error?.let { throw it }
        asked += "invite"
        return ListenSession(
            "session-${asked.size}",
            ListenState.Invited,
            me,
            now(),
            next,
            positionMs = positionMs,
            changedAt = now(),
            played = 1,
            here = setOf(me),
        ).also { session = it }
    }

    private fun ListenSession.startSong(next: ListenSong) =
        copy(song = next, positionMs = 0, playing = true, changedAt = now().plusSeconds(1), played = played + 1)

    override suspend fun join(): ListenSession =
        told("join") { it.copy(state = ListenState.Waiting, here = it.here + me) }

    override suspend fun set(
        action: ListenAction,
        positionMs: Long?,
        seq: Int?,
    ): ListenSession {
        error?.let { throw it }
        val old = checkNotNull(session)
        if (seq != null && seq != old.seq) return old
        return told(listOfNotNull(action.key, positionMs).joinToString(" ")) {
            val at = positionMs ?: it.positionAt(now())
            when (action) {
                ListenAction.Play -> {
                    it.copy(playing = true, positionMs = at, changedAt = now())
                }

                ListenAction.Pause -> {
                    it.copy(playing = false, positionMs = at, changedAt = now())
                }

                ListenAction.Seek -> {
                    it.copy(positionMs = at, changedAt = now())
                }

                ListenAction.Next -> {
                    val next = it.queue.firstOrNull()
                    if (next == null) {
                        it.copy(playing = false, positionMs = 0, changedAt = now())
                    } else {
                        it.startSong(next).copy(queue = it.queue.drop(1))
                    }
                }

                ListenAction.Ready, ListenAction.Start -> {
                    it.copy(
                        state = ListenState.On,
                        playing = true,
                        beganAt = now(),
                        changedAt = now().plusSeconds(1),
                    )
                }
            }
        }
    }

    override suspend fun queue(song: PlayableSong): ListenSession =
        told("queue") { it.copy(queue = it.queue + listenSong(song, me)) }

    override suspend fun fill(): ListenSession = told("fill")

    override suspend fun drop(id: String): ListenSession =
        told("drop") { it.copy(queue = it.queue.filterNot { song -> song.id == id }) }

    override suspend fun leave(): ListenSession =
        told("leave") { it.copy(state = ListenState.Over, endedAt = now(), endedBy = me) }

    override suspend fun keep(): Int {
        error?.let { throw it }
        return kept
    }
}

/** A row of the list; its id is the song's. */
fun listenSong(
    song: PlayableSong,
    addedBy: String,
) = ListenSong(
    id = "row-${song.ref.id}",
    addedBy = addedBy,
    card =
        SongCard(
            service = song.ref.service.key,
            externalId = song.ref.id,
            name = song.title,
            by = song.artist,
            coverUrl = song.track?.coverUrl,
            spotifyId = song.spotifyRef?.id,
        ),
    durationMs = song.track?.durationMs,
)

class FakeListenRoomDataSource : ListenRoomDataSource {
    /** What my partner's phone says. */
    val incoming = MutableSharedFlow<ListenSignal>(extraBufferCapacity = 8)
    val sent = mutableListOf<ListenSignal>()
    var open = 0
        private set

    override fun room(
        coupleId: String,
        outgoing: Flow<ListenSignal>,
    ): Flow<ListenSignal> =
        channelFlow {
            launch(start = CoroutineStart.UNDISPATCHED) { outgoing.collect { sent += it } }
            launch(start = CoroutineStart.UNDISPATCHED) { incoming.collect { send(it) } }
            open++
            send(ListenSignal.Open)
            try {
                awaitCancellation()
            } finally {
                open--
            }
        }
}
