package com.hypergrapher.flove.core.network

import com.hypergrapher.flove.core.model.CoupleSnapshot
import com.hypergrapher.flove.core.model.FeedEvent
import com.hypergrapher.flove.core.model.Profile
import com.hypergrapher.flove.core.model.ProfilePatch
import com.hypergrapher.flove.core.model.SessionState
import kotlinx.coroutines.flow.Flow
import java.time.Instant
import java.time.LocalDate

// Thin, mockable seams over the backend client. They throw; repositories wrap calls with runCatchingFlove.

interface AuthDataSource {
    /** Unknown while the stored session loads, then SignedOut or SignedIn. */
    val sessionState: Flow<SessionState>

    suspend fun signOut()
}

interface ProfileDataSource {
    suspend fun fetchProfile(userId: String): Profile?

    suspend fun updateProfile(
        userId: String,
        patch: ProfilePatch,
    ): Profile
}

interface CoupleDataSource {
    /** My active couple, or null while I am not paired. */
    suspend fun fetchMyCouple(userId: String): CoupleSnapshot?

    /** Server-side couple day (`couple_today`), never computed on the phone. */
    suspend fun coupleToday(coupleId: String): LocalDate

    suspend fun nextDayStart(coupleId: String): Instant
}

interface FeedDataSource {
    /** Newest events first. [before] pages backwards by `created_at`. */
    suspend fun fetchEvents(
        coupleId: String,
        limit: Int = FEED_PAGE_SIZE,
        before: Instant? = null,
    ): List<FeedEvent>

    companion object {
        const val FEED_PAGE_SIZE = 50
    }
}

/** A hint that something changed. Never the truth: repositories refetch (docs/design/01-architecture.md §4.1). */
sealed interface RealtimeSignal {
    data class FeedEventInserted(
        val type: String?,
    ) : RealtimeSignal

    data object CoupleChanged : RealtimeSignal
}

interface RealtimeDataSource {
    /**
     * Collecting opens the couple's channel and subscribes; cancelling the collection unsubscribes.
     * Throws if the connection drops, so the caller can reconnect with backoff.
     */
    fun coupleSignals(coupleId: String): Flow<RealtimeSignal>
}
