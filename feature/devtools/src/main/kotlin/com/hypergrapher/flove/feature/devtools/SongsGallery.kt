package com.hypergrapher.flove.feature.devtools

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import com.hypergrapher.flove.core.designsystem.Avatar
import com.hypergrapher.flove.core.designsystem.AvatarSize
import com.hypergrapher.flove.core.designsystem.AvatarTone
import com.hypergrapher.flove.core.designsystem.FloveIconButton
import com.hypergrapher.flove.core.designsystem.FloveIcons
import com.hypergrapher.flove.core.designsystem.FloveTheme
import com.hypergrapher.flove.core.designsystem.SongArt
import com.hypergrapher.flove.core.designsystem.SongCover
import com.hypergrapher.flove.core.designsystem.SongCoverDrawings
import com.hypergrapher.flove.core.designsystem.SongRow
import com.hypergrapher.flove.core.designsystem.SoundBars
import com.hypergrapher.flove.core.designsystem.Turntable

/** The drawn covers, the record player and a song row (M21A). */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SongsGallery() {
    val spacing = FloveTheme.spacing
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(spacing.s3),
        verticalArrangement = Arrangement.spacedBy(spacing.s3),
    ) {
        repeat(SongCoverDrawings) { SongCover(SongArt(seed = it), size = FloveTheme.sizes.sceneSmall) }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(spacing.s5), verticalAlignment = Alignment.CenterVertically) {
        Turntable()
        Turntable(size = FloveTheme.sizes.sceneSmall, animate = false)
        SoundBars()
    }
    SongRow(
        SongArt(seed = 1),
        "Slow Ferry",
        artist = "Mira Sol",
        source = "Spotify",
        by = "Deniz \u00b7 8:41 AM",
        face = { Avatar("D", size = AvatarSize.Xs, tone = AvatarTone.Partner) },
        edge = FloveTheme.colors.rose,
        onClick = {},
        end = { FloveIconButton(FloveIcons.ExternalLink, "Open Spotify", {}, filled = true) },
    )
    SongRow(
        SongArt(seed = 2),
        "Paper Lanterns",
        artist = "Lale and the Harbour",
        source = "YouTube Music",
        by = "You \u00b7 12:10 PM",
        face = { Avatar("A", size = AvatarSize.Xs) },
        edge = FloveTheme.colors.violet2,
    )
    SongRow(SongArt(seed = 0), "A song from Spotify", bare = true)
}
