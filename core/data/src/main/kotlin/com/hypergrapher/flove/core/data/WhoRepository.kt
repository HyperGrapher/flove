package com.hypergrapher.flove.core.data

import com.hypergrapher.flove.core.common.Clock
import com.hypergrapher.flove.core.common.FloveError
import com.hypergrapher.flove.core.common.Outcome
import com.hypergrapher.flove.core.database.GameDocumentEntity
import com.hypergrapher.flove.core.database.GamesDao
import com.hypergrapher.flove.core.model.SessionState
import com.hypergrapher.flove.core.model.music.WhoAnswer
import com.hypergrapher.flove.core.model.music.WhoList
import com.hypergrapher.flove.core.network.RoundsDataSource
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
import kotlinx.serialization.json.Json
import javax.inject.Inject
import javax.inject.Singleton

private const val WHOLE_WHO_LIST = 20

/** "Who sent it?" (docs/design/14-music.md 6.2). The last list stands in Room as one document, like the rounds. */
@Singleton
class WhoRepository
    @Inject
    constructor(
        private val source: RoundsDataSource,
        private val dao: GamesDao,
        private val session: SessionRepository,
        private val games: GamesRepository,
        private val clock: Clock,
    ) {
        private val json = Json { ignoreUnknownKeys = true }

        /** Null until the first fetch on this phone. */
        val list: Flow<WhoList?> =
            dao.observeDocument(KEY).distinctUntilChanged().map { text ->
                text?.let { runCatching { json.decodeFromString(WhoList.serializer(), it) }.getOrNull() }
            }

        val feedInfo: Flow<RoundsFeedInfo> =
            combine(list, session.state) { list, _ ->
                val me = me()
                if (list == null || me == null) {
                    RoundsFeedInfo()
                } else {
                    RoundsFeedInfo(
                        mine = list.rounds.filter { it.waitsFor(me) }.mapTo(mutableSetOf()) { it.id },
                        all = list.rounds.takeIf { it.size < WHOLE_WHO_LIST }?.mapTo(mutableSetOf()) { it.id },
                    )
                }
            }.distinctUntilChanged()

        private fun me(): String? = (session.state.value as? SessionState.SignedIn)?.userId

        suspend fun refresh(): Outcome<Unit> {
            games.dropOtherCouplesCache()
            val user = me() ?: return Outcome.Failure(FloveError.Unauthorized)
            return when (val fetched = runCatchingFlove { source.whoList() }) {
                is Outcome.Failure -> {
                    fetched
                }

                is Outcome.Success -> {
                    val text = json.encodeToString(WhoList.serializer(), fetched.value)
                    val kept = dao.putIf({ me() == user }, GameDocumentEntity(KEY, text, clock.now().toEpochMilli()))
                    if (kept) Outcome.Success(Unit) else Outcome.Failure(FloveError.Unauthorized)
                }
            }
        }

        /** The round that waits for me, or a new one. Answers with its id. */
        suspend fun start(): Outcome<String> = write { source.startWho() }

        suspend fun answer(
            id: String,
            answers: Map<String, WhoAnswer>,
        ): Outcome<Unit> = write { source.answerWho(id, answers) }

        private suspend fun <T> write(call: suspend () -> T): Outcome<T> =
            runCatchingFlove { call() }.also {
                if (it !is Outcome.Failure || it.error != FloveError.Network) refresh()
            }

        private companion object {
            const val KEY = "who-rounds"
        }
    }

@Singleton
class WhoSyncAction
    @Inject
    constructor(
        private val who: WhoRepository,
    ) : SyncAction {
        override suspend fun refresh(coupleId: String) {
            who.refresh()
        }
    }

@Module
@InstallIn(SingletonComponent::class)
abstract class WhoSyncModule {
    @Binds
    @IntoMap
    @StringKey("who_started")
    abstract fun started(impl: WhoSyncAction): SyncAction

    @Binds
    @IntoMap
    @StringKey("who_answered")
    abstract fun answered(impl: WhoSyncAction): SyncAction
}
