package com.hypergrapher.flove.core.data

import com.hypergrapher.flove.core.common.Outcome
import com.hypergrapher.flove.core.common.map
import com.hypergrapher.flove.core.database.ProfileDao
import com.hypergrapher.flove.core.database.toEntity
import com.hypergrapher.flove.core.database.toModel
import com.hypergrapher.flove.core.model.Profile
import com.hypergrapher.flove.core.model.ProfilePatch
import com.hypergrapher.flove.core.model.SessionState
import com.hypergrapher.flove.core.network.ProfileDataSource
import com.hypergrapher.flove.core.network.runCatchingFlove
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

@OptIn(ExperimentalCoroutinesApi::class)
@Singleton
class ProfileRepository
    @Inject
    constructor(
        private val session: SessionRepository,
        private val coupleRepository: CoupleRepository,
        private val dao: ProfileDao,
        private val source: ProfileDataSource,
    ) {
        /** My profile from Room; null until the first refresh or while signed out. */
        fun observeMe(): Flow<Profile?> =
            session.state.flatMapLatest { state ->
                if (state is SessionState.SignedIn) dao.observe(state.userId).map { it?.toModel() } else flowOf(null)
            }

        /** My partner's profile from Room; null while unpaired or not yet fetched. */
        fun observePartner(): Flow<Profile?> =
            coupleRepository.observe().flatMapLatest { snapshot ->
                val partnerId = snapshot?.partnerId
                if (partnerId == null) flowOf(null) else dao.observe(partnerId).map { it?.toModel() }
            }

        /** Saves how far onboarding got. Room moves first (the screen follows it), the server only ever moves it forward. */
        suspend fun setOnboardingStep(step: Int): Outcome<Unit> {
            val userId =
                (session.state.value as? SessionState.SignedIn)?.userId
                    ?: return Outcome.Failure(com.hypergrapher.flove.core.common.FloveError.Unauthorized)
            val before = dao.observe(userId).first()
            val result = runCatchingFlove { source.setOnboardingStep(step) }
            if (result is Outcome.Success && before != null) {
                dao.upsert(before.copy(onboardingStep = result.value))
            }
            return result.map { }
        }

        /** The day my story started; null clears it. */
        suspend fun setTogetherSince(day: java.time.LocalDate?): Outcome<Unit> {
            val userId =
                (session.state.value as? SessionState.SignedIn)?.userId
                    ?: return Outcome.Failure(com.hypergrapher.flove.core.common.FloveError.Unauthorized)
            val before = dao.observe(userId).first()
            val result = runCatchingFlove { source.setTogetherSince(day) }
            if (result is Outcome.Success && before != null) dao.upsert(before.copy(togetherSince = day?.toString()))
            return result
        }

        suspend fun refreshMe(): Outcome<Profile?> {
            val userId = (session.state.value as? SessionState.SignedIn)?.userId ?: return Outcome.Success(null)
            return runCatchingFlove {
                source.fetchProfile(userId)?.also { dao.upsert(it.toEntity()) }
            }
        }

        suspend fun refreshPartner(partnerId: String): Outcome<Profile?> =
            runCatchingFlove { source.fetchProfile(partnerId)?.also { dao.upsert(it.toEntity()) } }

        /** Optimistic edit: Room changes first, the server confirms, and a failure restores the old row. */
        suspend fun updateMe(patch: ProfilePatch): Outcome<Profile> {
            val userId =
                (session.state.value as? SessionState.SignedIn)?.userId
                    ?: return Outcome.Failure(com.hypergrapher.flove.core.common.FloveError.Unauthorized)
            val before = dao.observe(userId).first()
            if (before != null) dao.upsert(before.toModel().applying(patch).toEntity())
            val result = runCatchingFlove { source.updateProfile(userId, patch) }
            when (result) {
                is Outcome.Success -> dao.upsert(result.value.toEntity())
                is Outcome.Failure -> if (before != null) dao.upsert(before)
            }
            return result
        }
    }

internal fun Profile.applying(patch: ProfilePatch) =
    copy(
        displayName = patch.displayName ?: displayName,
        avatarPath = patch.avatarPath ?: avatarPath,
        birthday = patch.birthday ?: birthday,
        locale = patch.locale ?: locale,
        timezone = patch.timezone ?: timezone,
        loveLanguage = patch.loveLanguage ?: loveLanguage,
        relationshipType = patch.relationshipType ?: relationshipType,
        livingSituation = patch.livingSituation ?: livingSituation,
        onboardingStep = patch.onboardingStep ?: onboardingStep,
    )
