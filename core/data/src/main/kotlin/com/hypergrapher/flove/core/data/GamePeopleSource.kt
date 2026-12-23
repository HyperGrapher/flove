package com.hypergrapher.flove.core.data

import com.hypergrapher.flove.core.common.Clock
import com.hypergrapher.flove.core.model.games.GamePeople
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import java.time.LocalDate
import java.time.ZoneId
import javax.inject.Inject

/** Both of us with our photos, for the game screens. */
class GamePeopleSource
    @Inject
    constructor(
        profiles: ProfileRepository,
        private val signedUrls: SignedUrls,
        couples: CoupleRepository,
        clock: Clock,
    ) {
        /** The names first, the photos once their links are there. */
        @OptIn(ExperimentalCoroutinesApi::class)
        private fun avatars(path: Flow<String?>) =
            path.distinctUntilChanged().flatMapLatest { p ->
                flow {
                    emit(null)
                    if (p != null) emit(signedUrls.link(p))
                }
            }

        private val faces: Flow<GamePeople> =
            combine(
                profiles.observeMe(),
                profiles.observePartner(),
                avatars(profiles.observeMe().map { it?.avatarPath }),
                avatars(profiles.observePartner().map { it?.avatarPath }),
            ) { me, partner, mine, theirs ->
                GamePeople(
                    myId = me?.id.orEmpty(),
                    partnerId = partner?.id.orEmpty(),
                    myName = me?.displayName.orEmpty(),
                    partnerName = partner?.displayName.orEmpty(),
                    myAvatar = mine,
                    partnerAvatar = theirs,
                    partnerZone = partner?.timezone?.let { runCatching { ZoneId.of(it) }.getOrNull() },
                )
            }

        /** With today counted here, so an experiment's week moves on offline and past the day start (review M15 L1). */
        val people: Flow<GamePeople> =
            combine(
                faces,
                couples.coupleToday(clock).map<LocalDate, LocalDate?> { it }.onStart { emit(null) },
            ) { p, day ->
                p.copy(today = day)
            }
    }
