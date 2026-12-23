package com.hypergrapher.flove.core.data

import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoMap
import dagger.multibindings.StringKey
import javax.inject.Inject
import javax.inject.Singleton

/**
 * A thread message can belong to a daily question, a letter, a game card or a check-in answer, and the signal does not
 * say which (review M14 H2). Questions and letters refetch as before; games and the check-in
 * refetch only what is on a screen (review M16 M2).
 */
@Singleton
class ThreadSyncAction
    @Inject
    constructor(
        private val questions: QuestionsRepository,
        private val games: GamesRepository,
        private val extras: ExtrasRepository,
    ) : SyncAction {
        override suspend fun refresh(coupleId: String) {
            questions.onSync()
            games.refresh()
            extras.onThread()
        }

        /** After (re)joining, the question and game actions run anyway (review M10 M3). */
        override suspend fun catchUp(coupleId: String) = Unit
    }

@Module
@InstallIn(SingletonComponent::class)
abstract class ThreadSyncModule {
    @Binds
    @IntoMap
    @StringKey("thread_message")
    abstract fun thread(impl: ThreadSyncAction): SyncAction
}
