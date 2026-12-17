package com.hypergrapher.flove.core.data

import com.hypergrapher.flove.core.common.FloveError
import com.hypergrapher.flove.core.common.Outcome
import com.hypergrapher.flove.core.database.CoupleDao
import com.hypergrapher.flove.core.database.CoupleEntity
import com.hypergrapher.flove.core.database.ProfileDao
import com.hypergrapher.flove.core.database.currentFor
import com.hypergrapher.flove.core.database.toEntity
import com.hypergrapher.flove.core.database.toSnapshot
import com.hypergrapher.flove.core.model.CoupleSnapshot
import com.hypergrapher.flove.core.model.SessionState
import com.hypergrapher.flove.core.network.CoupleDataSource
import com.hypergrapher.flove.core.network.ProfileDataSource
import com.hypergrapher.flove.core.network.runCatchingFlove
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import java.time.Instant
import java.time.LocalDate
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class CoupleRepository
    @Inject
    constructor(
        private val session: SessionRepository,
        private val coupleDao: CoupleDao,
        private val profileDao: ProfileDao,
        private val coupleSource: CoupleDataSource,
        private val profileSource: ProfileDataSource,
    ) : CurrentCouple {
        private val current: Flow<CoupleEntity?> =
            combine(coupleDao.observeAll(), session.state) { rows, state ->
                if (state is SessionState.SignedIn) rows.currentFor(state.userId) else null
            }

        override val coupleId: Flow<String?> = current.map { it?.id }

        /** My active couple from Room; null while unpaired. */
        fun observe(): Flow<CoupleSnapshot?> = current.map { it?.toSnapshot() }

        /** Fetches my couple and my partner's profile; an unpaired user clears the cached couple. */
        suspend fun refresh(): Outcome<CoupleSnapshot?> {
            val userId =
                (session.state.value as? SessionState.SignedIn)?.userId
                    ?: return Outcome.Failure(FloveError.Unauthorized)
            return runCatchingFlove {
                val snapshot = coupleSource.fetchMyCouple(userId)
                if (snapshot == null) {
                    coupleDao.clear()
                } else {
                    snapshot.partnerId?.let { partner ->
                        profileSource.fetchProfile(partner)?.let { profileDao.upsert(it.toEntity()) }
                    }
                    coupleDao.replace(snapshot.toEntity())
                }
                snapshot
            }
        }

        suspend fun today(coupleId: String): Outcome<LocalDate> =
            runCatchingFlove { coupleSource.coupleToday(coupleId) }

        suspend fun nextDayStart(coupleId: String): Outcome<Instant> =
            runCatchingFlove { coupleSource.nextDayStart(coupleId) }
    }
