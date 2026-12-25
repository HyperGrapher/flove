package com.hypergrapher.flove.feature.music

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.text.style.TextAlign
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.hypergrapher.flove.core.data.SpotifyAccountRepository
import com.hypergrapher.flove.core.designsystem.Avatar
import com.hypergrapher.flove.core.designsystem.AvatarSize
import com.hypergrapher.flove.core.designsystem.AvatarTone
import com.hypergrapher.flove.core.designsystem.CoverStack
import com.hypergrapher.flove.core.designsystem.FloveButton
import com.hypergrapher.flove.core.designsystem.FloveButtonVariant
import com.hypergrapher.flove.core.designsystem.FloveCard
import com.hypergrapher.flove.core.designsystem.FloveIcons
import com.hypergrapher.flove.core.designsystem.FloveTheme
import com.hypergrapher.flove.core.designsystem.FloveTopBar
import com.hypergrapher.flove.core.designsystem.SectionHeader
import com.hypergrapher.flove.core.designsystem.SongRow
import com.hypergrapher.flove.core.designsystem.SoundBars
import com.hypergrapher.flove.core.designsystem.cardIn
import com.hypergrapher.flove.core.designsystem.color
import com.hypergrapher.flove.core.designsystem.headerGlow
import com.hypergrapher.flove.core.designsystem.toAvatarImage
import com.hypergrapher.flove.core.model.music.CommonSongs
import com.hypergrapher.flove.core.model.music.CommonSpan
import com.hypergrapher.flove.core.model.music.FoundSong
import com.hypergrapher.flove.core.model.music.PlayableSong
import com.hypergrapher.flove.core.ui.songs.LocalSongPlayer
import com.hypergrapher.flove.core.ui.songs.PlaySongButton
import com.hypergrapher.flove.core.ui.songs.art
import com.hypergrapher.flove.core.ui.songs.canStart
import com.hypergrapher.flove.core.ui.songs.titleText
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

data class CommonSongsUi(
    val people: SongPeople = SongPeople(),
    /** Null until Spotify answered. */
    val songs: CommonSongs? = null,
    val asked: Boolean = false,
)

@HiltViewModel
class CommonSongsViewModel
    @Inject
    constructor(
        private val accounts: SpotifyAccountRepository,
        people: SongPeopleSource,
    ) : ViewModel() {
        private val asked = MutableStateFlow(false)

        val state: StateFlow<CommonSongsUi> =
            combine(people.people, accounts.common, asked, ::CommonSongsUi)
                .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), CommonSongsUi())

        fun onStart() {
            viewModelScope.launch {
                accounts.refresh()
                accounts.refreshCommon()
                asked.value = true
            }
        }

        private companion object {
            const val STOP_TIMEOUT_MS = 5_000L
        }
    }

@Composable
fun CommonSongsRoute(
    onBack: () -> Unit,
    viewModel: CommonSongsViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LifecycleEventEffect(Lifecycle.Event.ON_START) { viewModel.onStart() }
    CommonSongsContent(state, onBack)
}

/** Songs on both our lists at Spotify, and a few that only one of us knows (mockup `both-play`). */
@Composable
fun CommonSongsContent(
    state: CommonSongsUi,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val spacing = FloveTheme.spacing
    val c = FloveTheme.colors
    val list = rememberLazyListState()
    val scrolled by remember { derivedStateOf { list.canScrollBackward } }
    val songs = state.songs
    Column(
        modifier.fillMaxSize().background(c.bg).headerGlow(c.violet, c.rose) {
            if (list.firstVisibleItemIndex > 0) Int.MAX_VALUE else list.firstVisibleItemScrollOffset
        },
    ) {
        FloveTopBar(title = "", onBack = onBack, scrolled = scrolled)
        LazyColumn(
            Modifier.weight(1f).navigationBarsPadding(),
            state = list,
            contentPadding = PaddingValues(start = spacing.screen, end = spacing.screen, bottom = spacing.s6),
            verticalArrangement = Arrangement.spacedBy(spacing.s3),
        ) {
            item(key = "head") { CommonHead(state) }
            if (songs == null) return@LazyColumn
            itemsIndexed(songs.both, key = { _, row -> "both ${row.song.ref.id}" }) { i, row ->
                CommonRow(row.song, stringResource(row.span.text()), Modifier.cardIn(i))
            }
            item(key = "all") { PlayTheseAll(songs.both.map { it.song }) }
            if (songs.tips.isNotEmpty()) {
                item(key = "tips") {
                    SectionHeader(
                        stringResource(R.string.common_tips, state.people.partnerName),
                        Modifier.padding(top = spacing.s3),
                    )
                }
                itemsIndexed(songs.tips, key = { _, song -> "tip ${song.ref.id}" }) { i, song ->
                    CommonRow(
                        song,
                        stringResource(R.string.common_tip),
                        Modifier.cardIn(songs.both.size + i),
                        edge = c.rose,
                    )
                }
            }
        }
    }
}

@Composable
private fun CommonHead(state: CommonSongsUi) {
    val c = FloveTheme.colors
    val count = state.songs?.both?.size
    Column(
        Modifier.fillMaxWidth().padding(bottom = FloveTheme.spacing.s3),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(FloveTheme.spacing.s1),
    ) {
        TwoFaces(state.people, AvatarSize.Xl)
        Text(
            when {
                count == null -> stringResource(R.string.common_title)
                count == 0 -> stringResource(R.string.common_none)
                else -> pluralStringResource(R.plurals.common_count, count, count)
            },
            Modifier.padding(top = FloveTheme.spacing.s3),
            style = FloveTheme.type.hero,
            color = c.text,
            textAlign = TextAlign.Center,
        )
        Text(
            stringResource(
                when {
                    count == null && state.asked -> R.string.common_failed
                    count == 0 -> R.string.common_none_text
                    else -> R.string.common_text
                },
            ),
            style = FloveTheme.type.small,
            color = c.text2,
            textAlign = TextAlign.Center,
        )
        if (count == null && !state.asked) SoundBars(Modifier.padding(top = FloveTheme.spacing.s5))
    }
}

/** Our faces, half over each other. */
@Composable
private fun TwoFaces(
    people: SongPeople,
    size: AvatarSize,
) = Row(horizontalArrangement = Arrangement.spacedBy(-FloveTheme.spacing.s3)) {
    Avatar(people.myName, size = size, tone = AvatarTone.Me, image = people.myAvatar.toAvatarImage())
    Avatar(people.partnerName, size = size, tone = AvatarTone.Partner, image = people.partnerAvatar.toAvatarImage())
}

@Composable
private fun CommonRow(
    song: FoundSong,
    line: String,
    modifier: Modifier = Modifier,
    edge: Color? = null,
) = SongRow(
    song.art,
    song.titleText(),
    modifier,
    artist = song.artist,
    source = line,
    edge = edge,
    end = { PlaySongButton(PlayableSong(song.ref, track = song.track)) },
)

@Composable
private fun PlayTheseAll(songs: List<FoundSong>) {
    val player = LocalSongPlayer.current
    val all = songs.map { PlayableSong(it.ref, track = it.track) }.filter { player.playback.canStart(it) }
    if (all.size < 2) return
    FloveButton(
        stringResource(R.string.songs_play_all),
        { player.actions.onPlayAll(all) },
        Modifier.fillMaxWidth(),
        variant = FloveButtonVariant.Tonal,
        leadingIcon = FloveIcons.Play,
        loading = player.starting != null,
    )
}

/** The way there, on top of Our songs. */
@Composable
internal fun CommonSongsCard(
    songs: CommonSongs,
    people: SongPeople,
    onOpen: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = FloveTheme.colors
    val count = songs.both.size
    FloveCard(modifier.fillMaxWidth(), accent = c.violet, onClick = onOpen) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(FloveTheme.spacing.s3),
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(FloveTheme.spacing.s1)) {
                TwoFaces(people, AvatarSize.Sm)
                Text(
                    if (count == 0) {
                        stringResource(R.string.common_tips, people.partnerName)
                    } else {
                        pluralStringResource(R.plurals.common_count, count, count)
                    },
                    style = FloveTheme.type.cardTitle,
                    color = c.text,
                )
                Text(stringResource(R.string.common_text), style = FloveTheme.type.small, color = c.text2)
            }
            CoverStack((songs.both.map { it.song } + songs.tips).take(CARD_COVERS).map { it.art })
        }
    }
}

private const val CARD_COVERS = 3

private fun CommonSpan.text(): Int =
    when (this) {
        CommonSpan.Year -> R.string.common_year
        CommonSpan.HalfYear -> R.string.common_half
        CommonSpan.Month -> R.string.common_month
        CommonSpan.Apart -> R.string.common_apart
    }
