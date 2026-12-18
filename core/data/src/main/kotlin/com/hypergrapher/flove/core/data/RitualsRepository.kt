package com.hypergrapher.flove.core.data

import com.hypergrapher.flove.core.common.FloveError
import com.hypergrapher.flove.core.common.Outcome
import com.hypergrapher.flove.core.database.MyDayRatingEntity
import com.hypergrapher.flove.core.database.RitualsDao
import com.hypergrapher.flove.core.model.SessionState
import com.hypergrapher.flove.core.model.rituals.NudgeResult
import com.hypergrapher.flove.core.model.rituals.TonightState
import com.hypergrapher.flove.core.network.RitualsDataSource
import com.hypergrapher.flove.core.network.runCatchingFlove
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import java.time.LocalDate
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Tonight's ritual for the signed-in couple (docs/design/02-backend.md §4.5). The server holds the truth and applies
 * the reveal rule; the phone keeps the latest state for Home and Tonight, and its own ratings of the last days for
 * "Needs you".
 */
@Singleton
class RitualsRepository
    @Inject
    constructor(
        private val source: RitualsDataSource,
        private val dao: RitualsDao,
        private val session: SessionRepository,
        @ApplicationScope scope: CoroutineScope,
    ) {
        private val tonightState = MutableStateFlow<TonightState?>(null)

        /** Tonight's state for the couple's today; null until the first refresh and after sign-out. */
        val tonight: StateFlow<TonightState?> = tonightState.asStateFlow()

        private val nudges = MutableStateFlow(0)

        /** Nudges I have sent today (couple day), for the "Thinking of you" row. */
        val nudgesToday: StateFlow<Int> = nudges.asStateFlow()

        init {
            scope.launch {
                session.state
                    .map { it is SessionState.SignedIn }
                    .distinctUntilChanged()
                    .collect { signedIn -> if (!signedIn) clear() }
            }
        }

        private var lastRefreshNanos = 0L

        /** Tonight opens right after Home refreshed: asks again only when the last refresh is older than a few seconds. */
        suspend fun refreshUnlessFresh() {
            val age = System.nanoTime() - lastRefreshNanos
            if (lastRefreshNanos == 0L || age > FRESH_NANOS) refresh()
        }

        /** The couple days I have rated on this phone, for [userId]. */
        fun observeMyRatedDays(userId: String): Flow<Set<LocalDate>> =
            dao.observeAll(userId).map { rows -> rows.mapTo(mutableSetOf()) { LocalDate.parse(it.day) } }

        /** Fetches Tonight's state, then my ratings of yesterday and today and today's nudge count. */
        suspend fun refresh(): Outcome<TonightState> {
            lastRefreshNanos = System.nanoTime()
            val userId = me() ?: return Outcome.Failure(FloveError.Unauthorized)
            return when (val result = runCatchingFlove { source.tonight() }) {
                is Outcome.Failure -> {
                    result
                }

                is Outcome.Success -> {
                    tonightState.value = result.value
                    keepRecentRatings(userId, result.value.day)
                    val count = runCatchingFlove { source.nudgesSentToday(userId, result.value.day) }
                    if (count is Outcome.Success) nudges.value = count.value
                    result
                }
            }
        }

        /** Rates the couple day (locked once the partner rated). Returns the new state. */
        suspend fun rate(
            rating: Int,
            line: String?,
            mood: String?,
        ): Outcome<TonightState> {
            val userId = me() ?: return Outcome.Failure(FloveError.Unauthorized)
            val result = runCatchingFlove { source.rateDay(rating, line, mood) }
            if (result is Outcome.Success) {
                tonightState.value = result.value
                result.value.myRating?.let { mine ->
                    val day = result.value.day.toString()
                    dao.upsert(listOf(MyDayRatingEntity(userId, day, mine.rating, mine.line, mine.mood)))
                }
            } else if ((result as? Outcome.Failure)?.error == FloveError.Conflict) {
                // review M09 L2: the partner rated meanwhile and today's ratings are set; show the real state
                refresh()
            }
            return result
        }

        /** A mood on its own. The partner sees it on Home through the `mood_set` event. */
        suspend fun setMood(
            mood: String,
            note: String?,
        ): Outcome<Unit> {
            val result = runCatchingFlove { source.setMood(mood, note) }
            if (result is Outcome.Success) refresh()
            return result
        }

        suspend fun sendAppreciation(body: String): Outcome<Unit> = runCatchingFlove { source.sendAppreciation(body) }

        suspend fun heartAppreciation(id: String): Outcome<Boolean> = runCatchingFlove { source.heartAppreciation(id) }

        /** One tap: the partner feels it at once (a vibrating notification). */
        suspend fun sendNudge(): Outcome<NudgeResult> {
            val result = runCatchingFlove { source.sendNudge() }
            if (result is Outcome.Success) nudges.value = result.value.sentToday
            return result
        }

        /** Called by the sync dispatcher for the partner's `mood_set`, `day_rated` and `ritual_completed` events. */
        suspend fun onSync() {
            refresh()
        }

        private suspend fun keepRecentRatings(
            userId: String,
            today: LocalDate,
        ) {
            val from = today.minusDays(RECENT_DAYS)
            val result = runCatchingFlove { source.myRatings(userId, from) }
            if (result is Outcome.Success) {
                dao.upsert(
                    result.value.map {
                        MyDayRatingEntity(userId, it.day.toString(), it.rating, it.line, it.mood)
                    },
                )
                dao.pruneBefore(userId, from.toString())
            }
        }

        private fun me(): String? = (session.state.value as? SessionState.SignedIn)?.userId

        private fun clear() {
            tonightState.value = null
            nudges.value = 0
        }

        private companion object {
            /** Yesterday and today are the window "Needs you" covers. */
            const val RECENT_DAYS = 1L
            const val FRESH_NANOS = 5_000_000_000L
        }
    }

class RitualsSyncAction
    @Inject
    constructor(
        private val rituals: RitualsRepository,
    ) : SyncAction {
        override suspend fun refresh(coupleId: String) = rituals.onSync()
    }

@dagger.Module
@dagger.hilt.InstallIn(dagger.hilt.components.SingletonComponent::class)
abstract class RitualsSyncModule {
    @dagger.Binds
    @dagger.multibindings.IntoMap
    @dagger.multibindings.StringKey("mood_set")
    abstract fun moodSet(impl: RitualsSyncAction): SyncAction

    @dagger.Binds
    @dagger.multibindings.IntoMap
    @dagger.multibindings.StringKey("day_rated")
    abstract fun dayRated(impl: RitualsSyncAction): SyncAction

    @dagger.Binds
    @dagger.multibindings.IntoMap
    @dagger.multibindings.StringKey("ritual_completed")
    abstract fun ritualCompleted(impl: RitualsSyncAction): SyncAction
}
