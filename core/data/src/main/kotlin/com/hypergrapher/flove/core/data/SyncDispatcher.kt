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
}

/**
 * Maps a change signal to the repositories that must refetch (docs/design/01-architecture.md §4.2).
 * The same dispatcher runs from realtime in the foreground and from an FCM data message in the background (M07).
 * Features add entries with `@Binds @IntoMap @StringKey("question_answered")`; the map is empty for now.
 */
@Singleton
class SyncDispatcher
    @Inject
    constructor(
        private val actions: Map<String, @JvmSuppressWildcards SyncAction>,
        private val couples: CoupleRepository,
        private val feed: FeedRepository,
    ) : SyncTarget {
        override suspend fun dispatch(signal: RealtimeSignal) {
            when (signal) {
                RealtimeSignal.CoupleChanged -> {
                    FloveLog.d("sync", "couple changed")
                    couples.refresh()
                }

                is RealtimeSignal.FeedEventInserted -> {
                    FloveLog.d("sync", "event ${signal.type ?: "unknown"}")
                    currentCoupleId()?.let { coupleId ->
                        feed.refreshLatest(coupleId)
                        signal.type?.let { actions[it] }?.refresh(coupleId)
                    }
                }
            }
        }

        /** After (re)connecting, events may have been missed: refetch the basics once. */
        override suspend fun catchUp() {
            FloveLog.d("sync", "catch up")
            couples.refresh()
            currentCoupleId()?.let { feed.refreshLatest(it) }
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
