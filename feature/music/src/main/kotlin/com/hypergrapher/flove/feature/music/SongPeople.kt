package com.hypergrapher.flove.feature.music

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.hypergrapher.flove.core.data.ProfileRepository
import com.hypergrapher.flove.core.data.SignedUrls
import com.hypergrapher.flove.core.designsystem.Avatar
import com.hypergrapher.flove.core.designsystem.AvatarSize
import com.hypergrapher.flove.core.designsystem.AvatarTone
import com.hypergrapher.flove.core.designsystem.toAvatarImage
import com.hypergrapher.flove.core.model.AvatarLink
import com.hypergrapher.flove.core.model.feed.CoupleDay
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import java.time.ZoneId
import javax.inject.Inject

/** The two of us, as the song screens name and show us. */
@Immutable
data class SongPeople(
    val myId: String? = null,
    val myName: String = "",
    val partnerName: String = "",
    val myAvatar: AvatarLink? = null,
    val partnerAvatar: AvatarLink? = null,
    /** Where my partner is, for "8:41 for you, 6:41 for Deniz". */
    val partnerZone: ZoneId? = null,
)

class SongPeopleSource
    @Inject
    constructor(
        profiles: ProfileRepository,
        private val signedUrls: SignedUrls,
    ) {
        @OptIn(ExperimentalCoroutinesApi::class)
        private fun avatar(path: Flow<String?>): Flow<AvatarLink?> =
            path.distinctUntilChanged().flatMapLatest { flow { emit(signedUrls.link(it)) } }

        val people: Flow<SongPeople> =
            combine(
                profiles.observeMe(),
                profiles.observePartner(),
                avatar(profiles.observeMe().map { it?.avatarPath }),
                avatar(profiles.observePartner().map { it?.avatarPath }),
            ) { me, partner, mine, theirs ->
                SongPeople(
                    myId = me?.id,
                    myName = me?.displayName.orEmpty(),
                    partnerName = partner?.displayName.orEmpty(),
                    myAvatar = mine,
                    partnerAvatar = theirs,
                    partnerZone = partner?.let { CoupleDay.zoneOf(it.timezone) },
                )
            }
    }

/** The small face of whoever sent a song. */
@Composable
internal fun SongFace(
    people: SongPeople,
    mine: Boolean,
    modifier: Modifier = Modifier,
) {
    val name = if (mine) people.myName else people.partnerName
    Avatar(
        name.take(1),
        modifier,
        size = AvatarSize.Xs,
        tone = if (mine) AvatarTone.Me else AvatarTone.Partner,
        image = (if (mine) people.myAvatar else people.partnerAvatar).toAvatarImage(),
    )
}

/** "Deniz · 8:41 AM" or "You · today". */
@Composable
internal fun byLine(
    people: SongPeople,
    mine: Boolean,
    at: String,
): String = stringResource(R.string.songs_by, if (mine) stringResource(R.string.songs_you) else people.partnerName, at)
