package com.hypergrapher.flove.core.data

import com.hypergrapher.flove.core.common.Clock
import com.hypergrapher.flove.core.common.FloveError
import com.hypergrapher.flove.core.common.Outcome
import com.hypergrapher.flove.core.database.QuestionsDao
import com.hypergrapher.flove.core.database.toEntity
import com.hypergrapher.flove.core.database.toModel
import com.hypergrapher.flove.core.datastore.UserPreferences
import com.hypergrapher.flove.core.model.Answer
import com.hypergrapher.flove.core.model.DailyItem
import com.hypergrapher.flove.core.model.DailySet
import com.hypergrapher.flove.core.model.SessionState
import com.hypergrapher.flove.core.model.ThreadMessage
import com.hypergrapher.flove.core.model.TodayCardState
import com.hypergrapher.flove.core.model.millisUntil
import com.hypergrapher.flove.core.model.todayCardState
import com.hypergrapher.flove.core.network.QuestionsDataSource
import com.hypergrapher.flove.core.network.runCatchingFlove
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

private const val ROLLOVER_GRACE_MS = 1_000L
private const val RETRY_START_MS = 5_000L
private const val RETRY_MAX_MS = 300_000L

/** How many past days one history request returns. */
const val HISTORY_PAGE = 14

/**
 * Today's questions, the answers the reveal rule lets me read, and the question threads. Room is what the screens
 * read; every change here goes to the server first or is rolled back (submit).
 */
@Singleton
class QuestionsRepository
    @Inject
    constructor(
        private val dao: QuestionsDao,
        private val source: QuestionsDataSource,
        private val session: SessionRepository,
        private val preferences: UserPreferences,
    ) {
        private val _changes =
            MutableSharedFlow<Unit>(extraBufferCapacity = 1, onBufferOverflow = BufferOverflow.DROP_OLDEST)

        /** Fires after every sync-driven refresh, so an open Reveal screen can refetch its answers and thread. */
        val changes: SharedFlow<Unit> = _changes

        @OptIn(ExperimentalCoroutinesApi::class)
        fun observeToday(): Flow<DailySet?> =
            dao.observeLatestSet().flatMapLatest { set ->
                if (set == null) flowOf(null) else dao.observeItems(set.id).map { set.toModel(it) }
            }

        fun observeItem(itemId: String): Flow<DailyItem?> = dao.observeItem(itemId).map { it?.toModel() }

        fun observeAnswers(
            setId: String,
            questionId: String,
        ): Flow<List<Answer>> = dao.observeAnswers(setId, questionId).map { rows -> rows.map { it.toModel() } }

        fun observeThread(itemId: String): Flow<List<ThreadMessage>> =
            dao.observeThread(itemId).map { rows -> rows.map { it.toModel() } }

        /** Fetches today's set (created by the server on first call) and stores it. */
        suspend fun refreshToday(): Outcome<DailySet> =
            runCatchingFlove {
                val set = source.todaySet()
                dao.replaceSet(set.toEntity(), set.items.map { it.toEntity() })
                set
            }

        /**
         * Makes sure a daily item is on this phone (review M08 H3): the feed and notifications can point at a question
         * from a day the phone never loaded. `NotFound` means the server has no such item for my couple.
         */
        suspend fun ensureItem(itemId: String): Outcome<Unit> {
            if (dao.hasItem(itemId)) return Outcome.Success(Unit)
            return runCatchingFlove {
                val set = source.setOfItem(itemId)
                dao.replaceSet(set.toEntity(), set.items.map { it.toEntity() })
            }
        }

        suspend fun refreshAnswers(
            setId: String,
            questionId: String,
        ): Outcome<Unit> =
            runCatchingFlove {
                dao.upsertAnswers(source.answers(setId, questionId).map { it.toEntity() })
            }

        suspend fun refreshThread(itemId: String): Outcome<Unit> =
            runCatchingFlove {
                dao.upsertMessages(source.thread(itemId).map { it.toEntity() })
            }

        /**
         * Optimistic: the card shows "answered" at once. When the server refuses, the local change is undone and the
         * error returned, so the card goes back to editing with the message.
         */
        suspend fun submit(
            item: DailyItem,
            choice: Int?,
            text: String?,
        ): Outcome<Unit> {
            val userId =
                (session.state.value as? SessionState.SignedIn)?.userId
                    ?: return Outcome.Failure(FloveError.Unauthorized)
            val mine = Answer(item.setId, item.questionId, userId, choice, text)
            dao.setMine(item.setId, item.questionId, true)
            dao.upsertAnswers(listOf(mine.toEntity()))
            val result = runCatchingFlove { source.submitAnswer(item.setId, item.questionId, choice, text) }
            if (result is Outcome.Failure) {
                dao.setMine(item.setId, item.questionId, false)
                dao.deleteAnswer(mine.toEntity().id)
                return result
            }
            // the server knows whether my partner answered already; this also corrects the flags
            refreshToday()
            return Outcome.Success(Unit)
        }

        suspend fun post(
            itemId: String,
            body: String,
        ): Outcome<Unit> {
            val userId =
                (session.state.value as? SessionState.SignedIn)?.userId
                    ?: return Outcome.Failure(FloveError.Unauthorized)
            return runCatchingFlove {
                dao.upsertMessages(listOf(source.postMessage(itemId, userId, body).toEntity()))
            }
        }

        /** The set whose answers I opened last (review design polish L3). */
        val openedAnswers: Flow<String?> = preferences.openedAnswersSet

        /**
         * A reveal of a question of [setId] is on screen. It counts once both answered all of today's set: a reveal
         * opened before that leaves answers that are still to come.
         */
        suspend fun markAnswersOpened(setId: String) {
            val today = observeToday().first() ?: return
            if (today.id == setId && today.todayCardState() == TodayCardState.SeeAnswers) {
                preferences.setOpenedAnswersSet(setId)
            }
        }

        /** True once per question: the first time a match is shown the hearts burst; the answer is remembered. */
        suspend fun claimCelebration(itemId: String): Boolean {
            if (itemId in preferences.celebratedReveals.first()) return false
            preferences.markRevealCelebrated(itemId)
            return true
        }

        suspend fun markRead(itemId: String): Outcome<Unit> = runCatchingFlove { source.markRead(itemId) }

        /** Past days with both answers, newest first. Premium only: a free couple gets `PremiumRequired`. */
        suspend fun history(
            beforeDay: java.time.LocalDate? = null,
            maxDays: Int = HISTORY_PAGE,
        ): Outcome<List<com.hypergrapher.flove.core.model.HistoryDay>> =
            runCatchingFlove { source.history(beforeDay, maxDays) }

        /**
         * Runs while a screen shows today's questions: when the couple day ends the new set is fetched by itself.
         * Never returns, so call it from a view model scope.
         */
        suspend fun keepFresh(clock: Clock) {
            observeToday()
                .map { it?.nextDayStart }
                .distinctUntilChanged()
                .collectLatest { next ->
                    if (next != null) {
                        delay(millisUntil(next, clock.now()) + ROLLOVER_GRACE_MS)
                        refreshWithRetry()
                    }
                }
        }

        /** M13: a failed refresh at the rollover is retried with a growing pause instead of being forgotten. */
        private suspend fun refreshWithRetry() {
            var pause = RETRY_START_MS
            while (refreshToday() is Outcome.Failure) {
                delay(pause)
                pause = (pause * 2).coerceAtMost(RETRY_MAX_MS)
            }
        }

        /**
         * M13: `delay` stops while the phone sleeps, so the app asks again whenever it comes to the foreground:
         * if the cached set belongs to a day that has ended, the new one is fetched (with retries).
         */
        suspend fun refreshIfDayEnded(clock: Clock) {
            val next = observeToday().first()?.nextDayStart ?: return
            if (!next.isAfter(clock.now())) refreshWithRetry()
        }

        /** The sync action for question events: a new answer or message may have arrived. */
        suspend fun onSync() {
            refreshToday()
            _changes.tryEmit(Unit)
        }
    }

class QuestionsSyncAction
    @Inject
    constructor(
        private val questions: QuestionsRepository,
        private val streak: StreakRepository,
    ) : SyncAction {
        override suspend fun refresh(coupleId: String) {
            questions.onSync()
            streak.onSync()
        }

        override suspend fun catchUp(coupleId: String) {
            questions.onSync()
        }
    }

@dagger.Module
@dagger.hilt.InstallIn(dagger.hilt.components.SingletonComponent::class)
abstract class QuestionsSyncModule {
    @dagger.Binds
    @dagger.multibindings.IntoMap
    @dagger.multibindings.StringKey("question_answered")
    abstract fun answered(impl: QuestionsSyncAction): SyncAction

    @dagger.Binds
    @dagger.multibindings.IntoMap
    @dagger.multibindings.StringKey("questions_completed")
    abstract fun completed(impl: QuestionsSyncAction): SyncAction
}
