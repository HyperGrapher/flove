package com.hypergrapher.flove.core.data

import com.hypergrapher.flove.core.common.FloveLog
import com.hypergrapher.flove.core.network.RealtimeSignal
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.Multibinds
import kotlinx.coroutines.flow.first
import javax.inject.Inject
import javax.inject.Singleton

/** Refreshes whatever one feed event type affects. Feature milestones contribute these into the map. */
fun interface SyncAction {
    suspend fun refresh(coupleId: String)

    /**
     * Called once per action after the realtime channel (re)joined and anything may have been missed. By default the
     * same as [refresh]; an action that only fetches what another action fetches anyway does less here (review M10 M3).
     */
    suspend fun catchUp(coupleId: String) = refresh(coupleId)
}

/**
 * An action whose whole job is to refetch the couple row (premium changes). The dispatcher refreshes the couple once
 * for a batch, however many of these and `CoupleChanged` signals it holds, and does not call [refresh] (review M9).
 */
interface CoupleSyncAction : SyncAction

/**
 * Maps change signals to the repositories that must refetch (docs/design/01-architecture.md §4.2).
 * The same dispatcher runs from realtime in the foreground and from an FCM data message in the background (M07).
 * Features add entries with `@Binds @IntoMap @StringKey("question_answered")`.
 *
 * Signals arrive in batches (a burst of events from one answer or from "Do everything"): each affected area is
 * refreshed once per batch, not once per signal.
 */
@Singleton
class SyncDispatcher
    @Inject
    constructor(
        private val actions: Map<String, @JvmSuppressWildcards SyncAction>,
        private val couples: CoupleRepository,
        private val feed: FeedRepository,
    ) : SyncTarget {
        override suspend fun dispatch(signals: List<RealtimeSignal>) {
            if (signals.isEmpty()) return
            if (signals.any { it == RealtimeSignal.Subscribed }) {
                // (re)joined: anything may have been missed, so everything is refetched, once
                catchUp()
                return
            }
            val types = signals.filterIsInstance<RealtimeSignal.FeedEventInserted>().map { it.type }
            val typed = types.filterNotNull().distinct().mapNotNull { actions[it] }
            val couplesChanged = RealtimeSignal.CoupleChanged in signals || typed.any { it is CoupleSyncAction }
            FloveLog.d("sync", "batch of ${signals.size}: ${types.joinToString { it ?: "unknown" }}")
            if (couplesChanged) couples.refresh()
            if (types.isNotEmpty()) {
                currentCoupleId()?.let { coupleId ->
                    feed.refreshLatest(coupleId)
                    typed.filterNot { it is CoupleSyncAction }.distinct().forEach { it.refresh(coupleId) }
                }
            }
        }

        /** After (re)joining the channel events may have been missed: refetch the basics and every sync action once. */
        override suspend fun catchUp() {
            FloveLog.d("sync", "catch up")
            couples.refresh()
            currentCoupleId()?.let { coupleId ->
                feed.refreshLatest(coupleId)
                actions.values
                    .filterNot { it is CoupleSyncAction }
                    .distinct()
                    .forEach { it.catchUp(coupleId) }
            }
        }

        private suspend fun currentCoupleId(): String? =
            couples
                .observe()
                .first()
                ?.couple
                ?.id
    }

@Module
@InstallIn(SingletonComponent::class)
abstract class SyncModule {
    @dagger.Binds
    abstract fun syncTarget(impl: SyncDispatcher): SyncTarget

    @dagger.Binds
    abstract fun currentCouple(impl: CoupleRepository): CurrentCouple

    @Multibinds
    abstract fun syncActions(): Map<String, @JvmSuppressWildcards SyncAction>
}
