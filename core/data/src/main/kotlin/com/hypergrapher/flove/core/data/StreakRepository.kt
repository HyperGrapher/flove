package com.hypergrapher.flove.core.data

import com.hypergrapher.flove.core.common.FloveError
import com.hypergrapher.flove.core.common.Outcome
import com.hypergrapher.flove.core.database.FeedEventDao
import com.hypergrapher.flove.core.datastore.UserPreferences
import com.hypergrapher.flove.core.model.SessionState
import com.hypergrapher.flove.core.model.feed.FeedTypes
import com.hypergrapher.flove.core.model.streak.CoupleStats
import com.hypergrapher.flove.core.model.streak.StreakState
import com.hypergrapher.flove.core.network.StreakDataSource
import com.hypergrapher.flove.core.network.runCatchingFlove
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoMap
import dagger.multibindings.StringKey
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import javax.inject.Inject
import javax.inject.Singleton

/**
 * The shared streak and the couple's counts (docs/design/02-backend.md §4.6). The server settles the streak; the phone
 * keeps the latest answer for Home's hero, the Us tab and the Jar's counts.
 */
@Singleton
class StreakRepository
    @Inject
    constructor(
        private val source: StreakDataSource,
        private val session: SessionRepository,
        private val couples: CoupleRepository,
        private val feedEvents: FeedEventDao,
        private val preferences: UserPreferences,
        @ApplicationScope scope: CoroutineScope,
    ) {
        private val streakState = MutableStateFlow<StreakState?>(null)

        /** The streak as the server last said; null until the first refresh and after sign-out. */
        val streak: StateFlow<StreakState?> = streakState.asStateFlow()

        private val statsState = MutableStateFlow<CoupleStats?>(null)

        /** What the two of us did together, as counts; null until the first refresh. */
        val stats: StateFlow<CoupleStats?> = statsState.asStateFlow()

        init {
            scope.launch {
                session.state
                    .map { it is SessionState.SignedIn }
                    .distinctUntilChanged()
                    .collect { signedIn -> if (!signedIn) clear() }
            }
        }

        private val refreshLock = Mutex()

        @Volatile
        private var refreshAgain = false

        /**
         * Fetches the streak, then the counts. The streak is the result; a failed count keeps the last one. Review
         * M10 M3: a call that arrives while one runs does not start a second fetch beside it; it asks the running
         * one to fetch once more when it is done, so a burst of events costs at most two fetches.
         */
        suspend fun refresh(): Outcome<StreakState> {
            if (me() == null) return Outcome.Failure(FloveError.Unauthorized)
            if (!refreshLock.tryLock()) {
                refreshAgain = true
                return streakState.value?.let { Outcome.Success(it) } ?: Outcome.Failure(FloveError.Network)
            }
            try {
                var result: Outcome<StreakState>
                do {
                    refreshAgain = false
                    result = runCatchingFlove { source.state() }
                    if (result is Outcome.Success) streakState.value = result.value
                    val counts = runCatchingFlove { source.stats() }
                    if (counts is Outcome.Success) statsState.value = counts.value
                } while (refreshAgain)
                return result
            } finally {
                refreshLock.unlock()
            }
        }

        private val milestoneSignal = MutableStateFlow(0)

        /** Counts up each time a milestone arrives while the app runs, so Home can celebrate it right away. */
        val milestoneArrivals: StateFlow<Int> = milestoneSignal.asStateFlow()

        /** Called by the sync actions for the streak's own events and for the answers and ratings that move it. */
        suspend fun onSync() {
            refresh()
        }

        /** A streak milestone arrived: Home is told (see [milestoneArrivals]) and the streak is fetched again. */
        suspend fun onMilestone() {
            milestoneSignal.update { it + 1 }
            refresh()
        }

        /**
         * True once for each new streak milestone: compares the newest milestone event in the feed with the one the
         * heart burst last played for, and remembers it. A milestone this phone has never celebrated plays once.
         */
        suspend fun takeMilestoneCelebration(): Boolean =
            celebrationLock.withLock {
                takeCelebration()
            }

        private val celebrationLock = Mutex()

        private suspend fun takeCelebration(): Boolean {
            val coupleId =
                couples
                    .observe()
                    .first()
                    ?.couple
                    ?.id ?: return false
            val latest =
                feedEvents
                    .observeRecent(coupleId, RECENT_EVENTS)
                    .first()
                    .firstOrNull { it.type == FeedTypes.STREAK_MILESTONE }
                    ?.id ?: return false
            val celebrated = preferences.celebratedStreakEvent.first()
            return (celebrated != latest).also { if (it) preferences.setCelebratedStreakEvent(latest) }
        }

        private fun me(): String? = (session.state.value as? SessionState.SignedIn)?.userId

        private fun clear() {
            streakState.value = null
            statsState.value = null
        }

        private companion object {
            /** The feed events the phone keeps at the top: a milestone is always among the newest. */
            const val RECENT_EVENTS = 50
        }
    }

/** A freeze was used: the streak is fetched again. It is also the one place that fetches it after a reconnect. */
class StreakSyncAction
    @Inject
    constructor(
        private val streak: StreakRepository,
    ) : SyncAction {
        override suspend fun refresh(coupleId: String) = streak.onSync()
    }

/** A milestone arrived: Home may celebrate it, and the streak is fetched again. */
class StreakMilestoneSyncAction
    @Inject
    constructor(
        private val streak: StreakRepository,
    ) : SyncAction {
        override suspend fun refresh(coupleId: String) = streak.onMilestone()

        // After a reconnect the streak is fetched by StreakSyncAction.catchUp and Home asks the feed for a milestone it
        // has not played yet, so this action neither fetches nor counts as an arrival (review M10 M3).
        override suspend fun catchUp(coupleId: String) = Unit
    }

@Module
@InstallIn(SingletonComponent::class)
abstract class StreakSyncModule {
    @Binds
    @IntoMap
    @StringKey("streak_milestone")
    abstract fun milestone(impl: StreakMilestoneSyncAction): SyncAction

    @Binds
    @IntoMap
    @StringKey("streak_freeze_used")
    abstract fun freezeUsed(impl: StreakSyncAction): SyncAction
}
