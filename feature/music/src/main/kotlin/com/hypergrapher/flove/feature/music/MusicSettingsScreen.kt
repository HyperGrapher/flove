package com.hypergrapher.flove.feature.music

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.hypergrapher.flove.core.designsystem.FloveButton
import com.hypergrapher.flove.core.designsystem.FloveButtonSize
import com.hypergrapher.flove.core.designsystem.FloveButtonVariant
import com.hypergrapher.flove.core.designsystem.FloveIcons
import com.hypergrapher.flove.core.designsystem.FloveSwitch
import com.hypergrapher.flove.core.designsystem.FloveTheme
import com.hypergrapher.flove.core.designsystem.FloveTopBar
import com.hypergrapher.flove.core.designsystem.ListGroup
import com.hypergrapher.flove.core.designsystem.ListRow
import com.hypergrapher.flove.core.designsystem.Turntable
import com.hypergrapher.flove.core.designsystem.color
import com.hypergrapher.flove.core.designsystem.headerGlow
import com.hypergrapher.flove.core.model.ActivityType
import com.hypergrapher.flove.core.model.music.Playback
import com.hypergrapher.flove.core.model.music.SongService
import com.hypergrapher.flove.core.model.music.SpotifyLink
import com.hypergrapher.flove.core.ui.songs.LocalSongPlayer
import com.hypergrapher.flove.core.ui.songs.SongApps
import com.hypergrapher.flove.core.ui.songs.SongPlayer
import com.hypergrapher.flove.core.ui.songs.label

/** Settings, Music: Spotify as the player (mockups `connect…`). */
@Composable
fun MusicSettingsRoute(
    onBack: () -> Unit,
    onOpenAccount: () -> Unit = {},
    viewModel: MusicSettingsViewModel = hiltViewModel(),
) {
    val partner by viewModel.sharesWith.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val moments by viewModel.moments.collectAsStateWithLifecycle()
    MusicSettingsContent(
        LocalSongPlayer.current,
        onBack,
        onGetSpotify = { SongApps.install(context, SongService.Spotify) },
        moments = moments,
        onMoments = viewModel::playWithMoments,
        partner = partner,
        onOpenAccount = onOpenAccount,
    )
}

@Composable
fun MusicSettingsContent(
    player: SongPlayer,
    onBack: () -> Unit,
    onGetSpotify: () -> Unit,
    modifier: Modifier = Modifier,
    animate: Boolean = true,
    moments: Boolean = false,
    onMoments: (Boolean) -> Unit = {},
    /** Who sees something of my Spotify account; null while there is nobody or the server has it switched off. */
    partner: String? = null,
    onOpenAccount: () -> Unit = {},
) {
    val c = FloveTheme.colors
    val spacing = FloveTheme.spacing
    val scroll = rememberScrollState()
    val green = ActivityType.Music.color
    val playback = player.playback
    Column(
        modifier.fillMaxSize().background(c.bg).headerGlow(green, c.violet) { scroll.value },
    ) {
        FloveTopBar(stringResource(R.string.music_settings_title), scrolled = scroll.value > 0, onBack = onBack)
        Column(
            Modifier
                .weight(1f)
                .verticalScroll(scroll)
                .padding(horizontal = spacing.screen)
                .navigationBarsPadding()
                .padding(bottom = spacing.s6),
            verticalArrangement = Arrangement.spacedBy(spacing.s3),
        ) {
            ConnectHero(playback, animate)
            ListGroup {
                if (playback.installed) {
                    ListRow(
                        stringResource(R.string.connect_title),
                        icon = FloveIcons.Music,
                        tint = green,
                        subtitle = stringResource(playback.line(player.connecting)),
                        divider = false,
                        trailing =
                            if (playback.configured) {
                                { FloveSwitch(playback.wanted || player.connecting, player.actions.onSwitch) }
                            } else {
                                {}
                            },
                    )
                } else {
                    ListRow(
                        SongService.Spotify.label(),
                        icon = FloveIcons.Music,
                        tint = green,
                        subtitle = stringResource(R.string.connect_missing),
                        divider = false,
                        trailing = {
                            FloveButton(
                                stringResource(R.string.connect_get),
                                onGetSpotify,
                                variant = FloveButtonVariant.Tonal,
                                size = FloveButtonSize.Small,
                            )
                        },
                    )
                }
            }
            playback.problem?.let {
                Text(stringResource(it.text()), style = FloveTheme.type.small, color = c.error)
            }
            if (playback.installed && playback.configured) SongsWithMoments(playback, moments, onMoments)
            if (partner != null) YourSpotifyRow(partner, onOpenAccount)
            ListGroup {
                ListRow(
                    SongService.YouTube.label(),
                    icon = FloveIcons.CirclePlay,
                    tint = c.error,
                    subtitle = stringResource(R.string.connect_youtube),
                    divider = false,
                )
            }
        }
    }
}

/** The way to the account, which is another thing than the player on this phone. */
@Composable
private fun YourSpotifyRow(
    partner: String,
    onOpen: () -> Unit,
) = ListGroup {
    ListRow(
        stringResource(R.string.account_title),
        icon = FloveIcons.Radio,
        tint = ActivityType.Music.color,
        subtitle = stringResource(R.string.account_row_text, partner),
        divider = false,
        onClick = onOpen,
    )
}

/** "Play songs with memories and letters"; it waits for Spotify Premium and a connection. */
@Composable
private fun SongsWithMoments(
    playback: Playback,
    on: Boolean,
    onChange: (Boolean) -> Unit,
) {
    val able = playback.wanted && playback.link != SpotifyLink.Connected(canPlay = false)
    ListGroup {
        ListRow(
            stringResource(R.string.music_moments_title),
            icon = FloveIcons.BookHeart,
            tint = ActivityType.Music.color,
            subtitle = stringResource(if (able) R.string.music_moments_text else R.string.music_moments_needs),
            divider = false,
            trailing = { FloveSwitch(on && able, onChange, enabled = able) },
        )
    }
}

@Composable
private fun ConnectHero(
    playback: Playback,
    animate: Boolean,
) {
    val (title, text) = playback.hero()
    val c = FloveTheme.colors
    Column(
        Modifier.fillMaxWidth().padding(bottom = FloveTheme.spacing.s2),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Turntable(size = FloveTheme.sizes.sceneEmpty, animate = animate && playback.wanted)
        Text(
            stringResource(title),
            Modifier.padding(top = FloveTheme.spacing.s2),
            style = FloveTheme.type.title,
            color = c.text,
            textAlign = TextAlign.Center,
        )
        Text(
            stringResource(text),
            Modifier.padding(top = FloveTheme.spacing.s1),
            style = FloveTheme.type.body,
            color = c.text2,
            textAlign = TextAlign.Center,
        )
    }
}

private fun Playback.hero(): Pair<Int, Int> =
    when {
        !installed -> R.string.connect_hero_off to R.string.connect_hero_missing_text
        !wanted -> R.string.connect_hero_off to R.string.connect_hero_off_text
        link == SpotifyLink.Connected(canPlay = false) -> R.string.connect_hero_free to R.string.connect_hero_free_text
        else -> R.string.connect_hero_on to R.string.connect_hero_on_text
    }

private fun Playback.line(connecting: Boolean): Int =
    when {
        !configured -> R.string.connect_not_configured
        connecting || (wanted && link == SpotifyLink.Connecting) -> R.string.connect_waiting
        canPlay -> R.string.connect_premium
        connected -> R.string.connect_free
        wanted -> R.string.connect_away
        else -> R.string.connect_installed
    }
