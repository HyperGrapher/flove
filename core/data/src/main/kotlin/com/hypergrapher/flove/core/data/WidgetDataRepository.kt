package com.hypergrapher.flove.core.data

import com.hypergrapher.flove.core.common.Outcome
import com.hypergrapher.flove.core.database.CoupleDao
import com.hypergrapher.flove.core.database.ProfileDao
import com.hypergrapher.flove.core.database.QuestionsDao
import com.hypergrapher.flove.core.database.WidgetDao
import com.hypergrapher.flove.core.database.currentFor
import com.hypergrapher.flove.core.database.instantOfEpochMicros
import com.hypergrapher.flove.core.database.toModel
import com.hypergrapher.flove.core.database.toSnapshot
import com.hypergrapher.flove.core.datastore.UserPreferences
import com.hypergrapher.flove.core.model.CoupleSnapshot
import com.hypergrapher.flove.core.model.DailySet
import com.hypergrapher.flove.core.model.SessionState
import com.hypergrapher.flove.core.model.widget.WidgetFacts
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.Multibinds
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import javax.inject.Inject
import javax.inject.Singleton

/** What [WidgetDataRepository.refresh] came to. */
enum class WidgetRefresh { Done, SignedOut, Failed }

/** Draws the home-screen widgets again. The `widget` module binds one; `core` does not know what a widget is. */
fun interface WidgetUpdater {
    suspend fun update()
}

/** Hears that the first widget was placed or the last one removed. Push registration tells the server (M18). */
fun interface WidgetPlacementListener {
    fun onPlacementChanged()
}

@Module
@InstallIn(SingletonComponent::class)
abstract class WidgetUpdaterModule {
    @Multibinds
    abstract fun updaters(): Set<WidgetUpdater>

    @Multibinds
    abstract fun placementListeners(): Set<WidgetPlacementListener>
}

/** Keeps [UserPreferences.widgetsPlaced] and tells whoever listens when it changes (review M18 M1). */
@Singleton
class WidgetPlacement
    @Inject
    constructor(
        private val preferences: UserPreferences,
        private val listeners: Set<@JvmSuppressWildcards WidgetPlacementListener>,
    ) {
        private val lock = Mutex()

        suspend fun set(placed: Boolean) =
            lock.withLock {
                if (preferences.widgetsPlaced.first() == placed) return@withLock
                preferences.setWidgetsPlaced(placed)
                listeners.forEach { it.onPlacementChanged() }
            }
    }

/**
 * What the home-screen widgets show, read from Room alone (M18): a widget is drawn in a process that has just started,
 * possibly offline, so it neither waits for the session nor asks the server. Whose data it is says
 * [UserPreferences.cacheOwner]; after a sign-out the tables are empty, which reads as signed out.
 */
@Singleton
class WidgetDataRepository
    @Inject
    constructor(
        private val profiles: ProfileDao,
        private val couples: CoupleDao,
        private val questions: QuestionsDao,
        private val widgets: WidgetDao,
        private val preferences: UserPreferences,
        private val session: SessionRepository,
        private val coupleRepository: CoupleRepository,
        private val questionsRepository: QuestionsRepository,
        private val rituals: RitualsRepository,
        private val calendar: CalendarRepository,
    ) {
        @OptIn(ExperimentalCoroutinesApi::class)
        val facts: Flow<WidgetFacts> =
            preferences.cacheOwner
                .distinctUntilChanged()
                .flatMapLatest { owner -> if (owner == null) flowOf(WidgetFacts()) else factsOf(owner) }
                .distinctUntilChanged()

        @OptIn(ExperimentalCoroutinesApi::class)
        private fun factsOf(owner: String): Flow<WidgetFacts> =
            couples.observeAll().map { it.currentFor(owner)?.toSnapshot() }.flatMapLatest { snapshot ->
                combine(
                    profiles.observe(owner),
                    shared(owner, snapshot),
                ) { me, facts -> facts.copy(me = me?.toModel()) }
            }

        private fun shared(
            owner: String,
            snapshot: CoupleSnapshot?,
        ): Flow<WidgetFacts> {
            val partner = snapshot?.partnerId ?: return flowOf(WidgetFacts(couple = snapshot?.couple))
            return combine(
                profiles.observe(partner),
                widgets.observeFeeling(owner),
                widgets.observeLastNudge(partner),
                widgets.observeNext(owner),
                today(),
            ) { profile, feeling, nudge, next, set ->
                WidgetFacts(
                    partner = profile?.toModel(),
                    couple = snapshot.couple,
                    feeling = feeling?.toModel(),
                    nudgedAt = nudge?.let(::instantOfEpochMicros),
                    next = next?.toModel(),
                    questions = set,
                )
            }
        }

        @OptIn(ExperimentalCoroutinesApi::class)
        private fun today(): Flow<DailySet?> =
            questions.observeLatestSet().flatMapLatest { set ->
                if (set == null) flowOf(null) else questions.observeItems(set.id).map { set.toModel(it) }
            }

        /** Fetches what the widgets show. */
        suspend fun refresh(): WidgetRefresh =
            when (session.awaitSession()) {
                is SessionState.SignedIn -> fetch()
                SessionState.SignedOut -> WidgetRefresh.SignedOut
                SessionState.Unknown -> WidgetRefresh.Failed
            }

        private suspend fun fetch(): WidgetRefresh {
            // the couple says who the rest is about: when it could not be fetched, the run is tried again
            val couple = coupleRepository.refresh()
            val result = if (couple is Outcome.Failure) WidgetRefresh.Failed else WidgetRefresh.Done
            // without a partner the server would refuse the rest
            if (coupleRepository.observe().first() == null) return result
            questionsRepository.refreshToday()
            rituals.refreshFeelings()
            calendar.refresh()
            return result
        }
    }
