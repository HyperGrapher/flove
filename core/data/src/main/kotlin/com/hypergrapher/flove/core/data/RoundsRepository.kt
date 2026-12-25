package com.hypergrapher.flove.core.data

import com.hypergrapher.flove.core.common.Clock
import com.hypergrapher.flove.core.common.FloveError
import com.hypergrapher.flove.core.common.Outcome
import com.hypergrapher.flove.core.database.GameDocumentEntity
import com.hypergrapher.flove.core.database.GamesDao
import com.hypergrapher.flove.core.model.SessionState
import com.hypergrapher.flove.core.model.music.ClipDraft
import com.hypergrapher.flove.core.model.music.GuessRound
import com.hypergrapher.flove.core.model.music.RoundList
import com.hypergrapher.flove.core.model.music.RoundVerdict
import com.hypergrapher.flove.core.model.music.SongClip
import com.hypergrapher.flove.core.network.RoundsDataSource
import com.hypergrapher.flove.core.network.StorageDataSource
import com.hypergrapher.flove.core.network.runCatchingFlove
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoMap
import dagger.multibindings.StringKey
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.Json
import javax.inject.Inject
import javax.inject.Singleton

/** What the feed needs to know of the rounds. */
data class RoundsFeedInfo(
    /** Rounds that wait for me. */
    val mine: Set<String> = emptySet(),
    /** Every round; null while the phone doesn't have the whole list. */
    val all: Set<String>? = null,
) {
    /** Both kinds of round in one; the whole list only when both are known. */
    operator fun plus(other: RoundsFeedInfo) =
        RoundsFeedInfo(mine + other.mine, all?.let { mine -> other.all?.let { mine + it } })
}

/** `round_list` answers with the newest rounds only; a full page may not be all of them. */
private const val WHOLE_LIST = 200

/**
 * The guessing rounds (docs/design/14-music.md 6). The last list stands in Room as one document, so the pages open at
 * once. The titles in it are those the server showed me. Titles and guesses are never logged.
 */
@Singleton
@Suppress("TooManyFunctions") // one per button of a round
class RoundsRepository
    @Inject
    constructor(
        private val source: RoundsDataSource,
        private val storage: StorageDataSource,
        private val dao: GamesDao,
        private val session: SessionRepository,
        private val games: GamesRepository,
        private val songs: SongsRepository,
        private val clock: Clock,
    ) {
        private val json = Json { ignoreUnknownKeys = true }
        private val lock = Mutex()

        /** Null until the first fetch on this phone. */
        val list: Flow<RoundList?> = dao.observeDocument(KEY).distinctUntilChanged().map(::read)

        val feedInfo: Flow<RoundsFeedInfo> =
            combine(list, session.state) { list, state ->
                val me = (state as? SessionState.SignedIn)?.userId
                if (list == null || me == null) {
                    RoundsFeedInfo()
                } else {
                    RoundsFeedInfo(
                        mine = list.rounds.filter { it.waitsFor(me) }.mapTo(mutableSetOf()) { it.id },
                        all = list.rounds.takeIf { it.size < WHOLE_LIST }?.mapTo(mutableSetOf()) { it.id },
                    )
                }
            }.distinctUntilChanged()

        private fun me(): String? = (session.state.value as? SessionState.SignedIn)?.userId

        private fun read(text: String?): RoundList? =
            text?.let { runCatching { json.decodeFromString(RoundList.serializer(), it) }.getOrNull() }

        suspend fun refresh(): Outcome<Unit> {
            games.dropOtherCouplesCache()
            val user = me() ?: return Outcome.Failure(FloveError.Unauthorized)
            return lock.withLock {
                when (val fetched = runCatchingFlove { source.list() }) {
                    is Outcome.Failure -> fetched
                    is Outcome.Success -> keep(user, fetched.value)
                }
            }
        }

        private suspend fun keep(
            user: String,
            list: RoundList,
        ): Outcome<Unit> {
            val text = json.encodeToString(RoundList.serializer(), list)
            val kept = dao.putIf({ me() == user }, GameDocumentEntity(KEY, text, clock.now().toEpochMilli()))
            return if (kept) Outcome.Success(Unit) else Outcome.Failure(FloveError.Unauthorized)
        }

        /** Shows the server's answer to a guess at once; the list follows. */
        private suspend fun replace(round: GuessRound) =
            lock.withLock {
                val user = me()
                val list = read(dao.document(KEY))
                if (user != null && list != null) {
                    keep(user, list.copy(rounds = list.rounds.map { if (it.id == round.id) round else it }))
                }
            }

        /** A clip of a real song (M21E). */
        suspend fun sendClip(draft: ClipDraft): Outcome<Unit> = write { source.sendClip(draft) }

        /** What Spotify needs for one play; asked for each time, and never kept. */
        suspend fun clip(id: String): Outcome<SongClip> = runCatchingFlove { source.playClip(id) }

        suspend fun moreSeconds(id: String): Outcome<Unit> = write { source.moreSeconds(id) }

        /** The hint, once; the sender sees that it was used. */
        suspend fun openHint(id: String): Outcome<String?> = write { source.openHint(id) }

        /** The only guess of a round; null is "I have no idea". */
        suspend fun guess(
            id: String,
            guess: String?,
        ): Outcome<GuessRound> =
            runCatchingFlove { source.guess(id, guess) }.also {
                if (it is Outcome.Success) replace(it.value)
                // somebody guessed already on my other phone, or the round is gone
                if (it is Outcome.Failure && it.error != FloveError.Network) refresh()
            }

        suspend fun judge(
            id: String,
            verdict: RoundVerdict,
        ): Outcome<Unit> = write { source.judge(id, verdict) }

        /** Into Our songs. Answers with the song's id. */
        suspend fun save(id: String): Outcome<String> =
            write { source.save(id) }.also { if (it is Outcome.Success) songs.refresh() }

        /** Takes my round back, and my voice with it. The nightly clean-up deletes the file when this call can't. */
        suspend fun delete(id: String): Outcome<Unit> {
            val path =
                when (val deleted = write { source.delete(id) }) {
                    is Outcome.Failure -> return deleted
                    is Outcome.Success -> deleted.value
                }
            if (path != null) runCatchingFlove { storage.deleteHums(listOf(path)) }
            songs.refresh()
            return Outcome.Success(Unit)
        }

        private suspend fun <T> write(call: suspend () -> T): Outcome<T> =
            runCatchingFlove { call() }.also {
                if (it !is Outcome.Failure || it.error != FloveError.Network) refresh()
            }

        private companion object {
            const val KEY = "guess-rounds"
        }
    }

@Singleton
class RoundsSyncAction
    @Inject
    constructor(
        private val rounds: RoundsRepository,
    ) : SyncAction {
        override suspend fun refresh(coupleId: String) {
            rounds.refresh()
        }
    }

@Module
@InstallIn(SingletonComponent::class)
abstract class RoundsSyncModule {
    @Binds
    @IntoMap
    @StringKey("round_sent")
    abstract fun sent(impl: RoundsSyncAction): SyncAction

    @Binds
    @IntoMap
    @StringKey("round_guessed")
    abstract fun guessed(impl: RoundsSyncAction): SyncAction

    @Binds
    @IntoMap
    @StringKey("round_judged")
    abstract fun judged(impl: RoundsSyncAction): SyncAction
}
