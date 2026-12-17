package com.hypergrapher.flove.core.data

import com.hypergrapher.flove.core.common.FloveError
import com.hypergrapher.flove.core.common.Outcome
import com.hypergrapher.flove.core.common.getOrNull
import com.hypergrapher.flove.core.datastore.UserPreferences
import com.hypergrapher.flove.core.model.Invite
import com.hypergrapher.flove.core.model.InviteCodes
import com.hypergrapher.flove.core.model.InvitePreview
import com.hypergrapher.flove.core.model.SessionState
import com.hypergrapher.flove.core.network.PairingDataSource
import com.hypergrapher.flove.core.network.RealtimeDataSource
import com.hypergrapher.flove.core.network.runCatchingFlove
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.merge
import javax.inject.Inject
import javax.inject.Singleton

/** How often the pairing screen asks the server while waiting, in case realtime misses the partner's accept. */
const val PAIRING_POLL_MS = 10_000L

/** "Just paired": Home plays a small celebration once, then clears this. */
@Singleton
class PairingCelebration
    @Inject
    constructor() {
        private val pending = MutableStateFlow(false)
        val isPending: StateFlow<Boolean> = pending

        fun mark() {
            pending.value = true
        }

        fun consume() {
            pending.value = false
        }
    }

/** Invite codes, pairing with a partner, and the code a tapped link left for later. */
@Singleton
class PairingRepository
    @Inject
    constructor(
        private val session: SessionRepository,
        private val couples: CoupleRepository,
        private val profiles: ProfileRepository,
        private val source: PairingDataSource,
        private val realtime: RealtimeDataSource,
        private val preferences: UserPreferences,
        private val celebration: PairingCelebration,
    ) {
        /** The code from a tapped invite link that has not been used yet. */
        val pendingInviteCode: Flow<String?> = preferences.pendingInviteCode

        suspend fun rememberInviteCode(code: String) = preferences.setPendingInviteCode(InviteCodes.normalize(code))

        suspend fun forgetInviteCode() = preferences.setPendingInviteCode(null)

        /** My open code, or a new one when there is none (or it ran out). */
        suspend fun myInvite(): Outcome<Invite> {
            val userId =
                (session.state.value as? SessionState.SignedIn)?.userId
                    ?: return Outcome.Failure(FloveError.Unauthorized)
            return runCatchingFlove { source.currentInvite(userId) ?: source.createInvite() }
        }

        suspend fun preview(code: String): Outcome<InvitePreview> = runCatchingFlove { source.previewInvite(code) }

        /** Pairs us. On success my couple and my partner's profile are fetched, so the app can move on. */
        suspend fun accept(code: String): Outcome<Unit> {
            val result = runCatchingFlove { source.acceptInvite(code) }
            if (result is Outcome.Success) {
                celebration.mark()
                profiles.refreshMe()
                couples.refresh()
                forgetInviteCode()
            }
            return result
        }

        /**
         * Completes (once) when my partner has accepted my code: a realtime hint or the poll finds my couple.
         * Cancel the collection to stop listening and polling.
         */
        fun awaitPartner(): Flow<Unit> =
            flow {
                val userId =
                    (session.state.value as? SessionState.SignedIn)?.userId ?: return@flow
                val hints =
                    merge(
                        realtime.partnerJoined(userId).catch { },
                        flow {
                            while (true) {
                                delay(PAIRING_POLL_MS)
                                emit(Unit)
                            }
                        },
                    )
                hints.first { couples.refresh().getOrNull() != null }
                profiles.refreshMe()
                celebration.mark()
                emit(Unit)
            }.map { }

        suspend fun unpair(): Outcome<Unit> {
            val result = runCatchingFlove { source.unpair() }
            if (result is Outcome.Success) couples.refresh()
            return result
        }
    }
