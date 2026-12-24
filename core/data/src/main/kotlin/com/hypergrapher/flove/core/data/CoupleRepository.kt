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
import com.hypergrapher.flove.core.network.CoupleSettingsPatch
import com.hypergrapher.flove.core.network.MyCouple
import com.hypergrapher.flove.core.network.ProfileDataSource
import com.hypergrapher.flove.core.network.runCatchingFlove
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.time.Instant
import java.time.LocalDate
import javax.inject.Inject
import javax.inject.Singleton

/** Told when my couple is over (or another one) on this phone, whoever ended it; what is outside Room goes then. */
fun interface CoupleGoneHook {
    suspend fun onCoupleGone()
}

@Singleton
class CoupleRepository
    @Inject
    constructor(
        private val session: SessionRepository,
        private val coupleDao: CoupleDao,
        private val profileDao: ProfileDao,
        private val coupleSource: CoupleDataSource,
        private val profileSource: ProfileDataSource,
        private val gone: dagger.Lazy<Set<@JvmSuppressWildcards CoupleGoneHook>> = dagger.Lazy { emptySet() },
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
            return runCatchingFlove { store(userId, coupleSource.fetchMyCouple()) }
        }

        /** Changes what either of us may change for both (M17); Room has the new couple when this returns. */
        suspend fun updateSettings(patch: CoupleSettingsPatch): Outcome<CoupleSnapshot?> {
            val userId =
                (session.state.value as? SessionState.SignedIn)?.userId
                    ?: return Outcome.Failure(FloveError.Unauthorized)
            return runCatchingFlove { store(userId, coupleSource.updateSettings(patch)) }
        }

        private suspend fun store(
            userId: String,
            mine: MyCouple?,
        ): CoupleSnapshot? {
            val snapshot = mine?.snapshot
            val cachedId =
                coupleDao
                    .observeAll()
                    .first()
                    .currentFor(userId)
                    ?.id
            // M8: another couple (or none any more) means the old couple's data must not stay on the phone
            val over = cachedId != null && cachedId != snapshot?.couple?.id
            if (over) coupleDao.clearCoupleScoped(userId)
            if (snapshot == null) {
                coupleDao.clear()
            } else {
                val partner =
                    mine.partner
                        ?: snapshot.partnerId?.let { profileSource.fetchProfile(it) }
                partner?.let { profileDao.upsert(it.toEntity()) }
                coupleDao.replace(snapshot.toEntity())
            }
            if (over) gone.get().forEach { it.onCoupleGone() }
            return snapshot
        }

        suspend fun today(coupleId: String): Outcome<LocalDate> =
            runCatchingFlove { coupleSource.coupleToday(coupleId) }

        suspend fun nextDayStart(coupleId: String): Outcome<Instant> =
            runCatchingFlove { coupleSource.nextDayStart(coupleId) }
    }
