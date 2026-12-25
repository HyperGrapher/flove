package com.hypergrapher.flove.feature.music

import androidx.navigation3.runtime.EntryProviderScope
import androidx.navigation3.runtime.NavKey
import com.hypergrapher.flove.core.model.music.SongPlace
import com.hypergrapher.flove.core.model.nav.CommonSongsKey
import com.hypergrapher.flove.core.model.nav.ListenKey
import com.hypergrapher.flove.core.model.nav.ListenQueueKey
import com.hypergrapher.flove.core.model.nav.MusicSettingsKey
import com.hypergrapher.flove.core.model.nav.ShareSongKey
import com.hypergrapher.flove.core.model.nav.SongKey
import com.hypergrapher.flove.core.model.nav.SongsKey
import com.hypergrapher.flove.core.model.nav.YourSpotifyKey

/** Our songs, one song, and the share sheet over whatever was open. */
fun EntryProviderScope<NavKey>.songEntries(
    onBack: () -> Unit,
    onOpenSong: (String) -> Unit,
    onAddSong: () -> Unit,
    onHum: () -> Unit,
    onSent: (SongPlace) -> Unit,
    onOpenAccount: () -> Unit,
    onOpenCommon: () -> Unit,
    onOpenQueue: () -> Unit,
) {
    entry<SongsKey> {
        OurSongsRoute(
            onBack = onBack,
            onOpenSong = onOpenSong,
            onAddSong = onAddSong,
            onHum = onHum,
            onOpenCommon = onOpenCommon,
        )
    }
    entry<ListenKey> { ListenRoute(onBack, onQueue = onOpenQueue) }
    entry<ListenQueueKey> { ListenQueueRoute(onBack) }
    entry<CommonSongsKey> { CommonSongsRoute(onBack) }
    entry<YourSpotifyKey> { YourSpotifyRoute(onBack) }
    entry<SongKey> { key -> SongRoute(songId = key.songId, onBack = onBack) }
    musicSettingsEntry(onBack, onOpenAccount)
    entry<ShareSongKey> { key ->
        ShareSongRoute(
            text = key.text,
            subject = key.subject,
            moment = key.moment,
            onBack = onBack,
            onSent = onSent,
        )
    }
}

/** Settings, Music. Also behind pairing, where the rest of the songs is not. */
fun EntryProviderScope<NavKey>.musicSettingsEntry(
    onBack: () -> Unit,
    onOpenAccount: () -> Unit = {},
) {
    entry<MusicSettingsKey> { MusicSettingsRoute(onBack, onOpenAccount) }
}
