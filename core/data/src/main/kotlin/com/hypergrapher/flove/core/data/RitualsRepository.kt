package com.hypergrapher.flove.core.data

import com.hypergrapher.flove.core.common.Clock
import com.hypergrapher.flove.core.common.FloveError
import com.hypergrapher.flove.core.common.Outcome
import com.hypergrapher.flove.core.database.MyDayRatingEntity
import com.hypergrapher.flove.core.database.RitualsDao
import com.hypergrapher.flove.core.database.toEntity
import com.hypergrapher.flove.core.model.SessionState
import com.hypergrapher.flove.core.model.millisUntil
import com.hypergrapher.flove.core.model.rituals.Appreciation
import com.hypergrapher.flove.core.model.rituals.FeelingsState
import com.hypergrapher.flove.core.model.rituals.NudgeResult
import com.hypergrapher.flove.core.model.rituals.TonightState
import com.hypergrapher.flove.core.network.RitualsDataSource
import com.hypergrapher.flove.core.network.runCatchingFlove
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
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

        private val feelingsState = MutableStateFlow<FeelingsState?>(null)

        /** What each of us shares as the server last said; null until the first refresh. Expiry: [activeFeelings]. */
        val feelings: StateFlow<FeelingsState?> = feelingsState.asStateFlow()

        /**
         * The feelings that are still active, as a flow that drops an expired feeling at its `expiresAt` without a
         * refresh or a restart (12 hours after sharing, or when the couple day ends).
         */
        @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
        fun activeFeelings(clock: Clock): Flow<FeelingsState> =
            feelingsState
                .flatMapLatest { raw ->
                    flow {
                        val state = raw ?: FeelingsState()
                        while (true) {
                            val now = clock.now()
                            emit(state.activeAt(now))
                            val next = state.nextExpiry(now) ?: break
                            delay(millisUntil(next, now) + EXPIRY_GRACE_MS)
                        }
                    }
                }.distinctUntilChanged()

        private val jarState = MutableStateFlow<List<Appreciation>?>(null)

        /** The Jar: the couple's appreciations, newest first (the first [JAR_LIMIT]); null until the first fetch. */
        val jar: StateFlow<List<Appreciation>?> = jarState.asStateFlow()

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

        /** Tonight opens right after Home refreshed: asks again only when the last refresh is a few seconds old. */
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
            refreshFeelings()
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
        ): Outcome<TonightState> {
            val userId = me() ?: return Outcome.Failure(FloveError.Unauthorized)
            val result = runCatchingFlove { source.rateDay(rating, line) }
            if (result is Outcome.Success) {
                tonightState.value = result.value
                result.value.myRating?.let { mine ->
                    val day = result.value.day.toString()
                    dao.upsert(listOf(MyDayRatingEntity(userId, day, mine.rating, mine.line, null)))
                }
            } else if ((result as? Outcome.Failure)?.error == FloveError.Conflict) {
                // review M09 L2: the partner rated meanwhile and today's ratings are set; show the real state
                refresh()
            }
            return result
        }

        /** Fetches what each of us shares (`feelings_state`). */
        suspend fun refreshFeelings(): Outcome<FeelingsState> {
            val user = me() ?: return Outcome.Failure(FloveError.Unauthorized)
            val result = runCatchingFlove { source.feelings() }
            if (result is Outcome.Success) {
                // for the home-screen widget, which reads the phone's storage (M18). Before the state: whoever sees the new
                // feeling can act on it at once, and a share that still writes would swallow a stop.
                runCatchingFlove { dao.keepFeelingIf({ me() == user }, user, result.value.partner?.toEntity(user)) }
                feelingsState.value = result.value
            }
            return result
        }

        /** Shares a feeling, any time of day; a new one replaces the old. The partner gets a push. */
        suspend fun shareFeeling(mood: String): Outcome<FeelingsState> {
            val result = runCatchingFlove { source.setMood(mood, null) }
            return if (result is Outcome.Success) {
                refreshFeelings()
            } else {
                Outcome.Failure(
                    (result as Outcome.Failure).error,
                )
            }
        }

        /** Stop sharing: the feeling ends at once, without a push. */
        suspend fun stopSharing(): Outcome<FeelingsState> {
            val result = runCatchingFlove { source.clearMood() }
            if (result is Outcome.Success) feelingsState.value = result.value
            return result
        }

        /** "Ask how they are": the partner gets a push; once an hour (`LIMIT_REACHED:ask_pace`). */
        suspend fun askFeeling(): Outcome<Unit> = runCatchingFlove { source.askFeeling() }

        suspend fun sendAppreciation(body: String): Outcome<Unit> = runCatchingFlove { source.sendAppreciation(body) }

        /** Hearts a note I received; the Jar is fetched again so the heart shows at once. */
        suspend fun heartAppreciation(id: String): Outcome<Boolean> {
            val result = runCatchingFlove { source.heartAppreciation(id) }
            if (result is Outcome.Success) refreshJar()
            return result
        }

        /** Fetches the Jar, newest first. */
        suspend fun refreshJar(): Outcome<List<Appreciation>> {
            if (me() == null) return Outcome.Failure(FloveError.Unauthorized)
            val result = runCatchingFlove { source.appreciations(JAR_LIMIT) }
            if (result is Outcome.Success) jarState.value = result.value
            return result
        }

        /** One tap: the partner feels it at once (a vibrating notification). */
        suspend fun sendNudge(): Outcome<NudgeResult> {
            val result = runCatchingFlove { source.sendNudge() }
            if (result is Outcome.Success) nudges.value = result.value.sentToday
            return result
        }

        /** Called by the sync dispatcher for the partner's mood, feeling, rating and ritual events. */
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
            feelingsState.value = null
            tonightState.value = null
            jarState.value = null
            nudges.value = 0
        }

        private companion object {
            /** Yesterday and today are the window "Needs you" covers. */
            const val RECENT_DAYS = 1L
            const val FRESH_NANOS = 5_000_000_000L
            const val EXPIRY_GRACE_MS = 500L
            const val JAR_LIMIT = 200
        }
    }

class RitualsSyncAction
    @Inject
    constructor(
        private val rituals: RitualsRepository,
    ) : SyncAction {
        override suspend fun refresh(coupleId: String) = rituals.onSync()
    }

/** A day rating moves Tonight and the streak (the day can count now). */
class DayRatedSyncAction
    @Inject
    constructor(
        private val rituals: RitualsRepository,
        private val streak: StreakRepository,
    ) : SyncAction {
        override suspend fun refresh(coupleId: String) {
            rituals.onSync()
            streak.onSync()
        }

        // the streak is fetched once by StreakSyncAction.catchUp (review M10 M3)
        override suspend fun catchUp(coupleId: String) {
            rituals.onSync()
        }
    }

/** A note was sent or hearted: the Jar and the couple's counts are fetched again. */
class AppreciationSyncAction
    @Inject
    constructor(
        private val rituals: RitualsRepository,
        private val streak: StreakRepository,
    ) : SyncAction {
        override suspend fun refresh(coupleId: String) {
            rituals.refreshJar()
            streak.onSync()
        }

        override suspend fun catchUp(coupleId: String) {
            rituals.refreshJar()
        }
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
    @dagger.multibindings.StringKey("mood_cleared")
    abstract fun moodCleared(impl: RitualsSyncAction): SyncAction

    @dagger.Binds
    @dagger.multibindings.IntoMap
    @dagger.multibindings.StringKey("feeling_asked")
    abstract fun feelingAsked(impl: RitualsSyncAction): SyncAction

    @dagger.Binds
    @dagger.multibindings.IntoMap
    @dagger.multibindings.StringKey("day_rated")
    abstract fun dayRated(impl: DayRatedSyncAction): SyncAction

    @dagger.Binds
    @dagger.multibindings.IntoMap
    @dagger.multibindings.StringKey("appreciation_sent")
    abstract fun appreciationSent(impl: AppreciationSyncAction): SyncAction

    @dagger.Binds
    @dagger.multibindings.IntoMap
    @dagger.multibindings.StringKey("appreciation_hearted")
    abstract fun appreciationHearted(impl: AppreciationSyncAction): SyncAction

    @dagger.Binds
    @dagger.multibindings.IntoMap
    @dagger.multibindings.StringKey("ritual_completed")
    abstract fun ritualCompleted(impl: RitualsSyncAction): SyncAction
}
