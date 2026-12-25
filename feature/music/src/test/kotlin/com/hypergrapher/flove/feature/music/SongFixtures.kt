package com.hypergrapher.flove.feature.music

import com.hypergrapher.flove.core.data.HeardSong
import com.hypergrapher.flove.core.data.SpotifySignal
import com.hypergrapher.flove.core.model.music.HumSound
import com.hypergrapher.flove.core.model.music.MomentSong
import com.hypergrapher.flove.core.model.music.Song
import com.hypergrapher.flove.core.model.music.SongReaction
import com.hypergrapher.flove.core.model.music.SongRef
import com.hypergrapher.flove.core.model.music.SongService
import com.hypergrapher.flove.core.model.music.Track
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** The invented songs of the mockups. [drawing] is the drawn cover their id leads to. */
internal enum class Tune(
    val title: String,
    val artist: String,
    val service: SongService,
    private val drawing: Int,
) {
    Ferry("Slow Ferry", "Mira Sol", SongService.Spotify, 1),
    Lanterns("Paper Lanterns", "Lale and the Harbour", SongService.YouTube, 2),
    Sunday("Second Sunday", "Northlight", SongService.Spotify, 3),
    Kitchen("Blue Kitchen", "Otis Varga", SongService.YouTube, 4),
    Bus("Night Bus Home", "Northlight", SongService.Spotify, 5),
    Tides("Three Tides", "Kaya Lind", SongService.Spotify, 6),
    Orange("Orange Season", "Kaya Lind", SongService.Spotify, 7),
    Harvest("Late Harvest", "Otis Varga", SongService.Spotify, 0),
    ;

    val ref: SongRef
        get() {
            val length = if (service == SongService.Spotify) 22 else 11
            return ('a'..'z')
                .map { SongRef(service, name.padEnd(length - 1, '0') + it) }
                .first { it.seed % DRAWINGS == drawing }
        }
    val track: Track get() = Track(title, artist)

    private companion object {
        const val DRAWINGS = 8
    }
}

internal object SongFixtures {
    const val ME = "me"
    const val PARTNER = "partner"
    val now: Instant = Instant.parse("2026-12-24T15:10:00Z")
    val today: LocalDate = LocalDate.of(2026, 12, 24)
    val people = SongPeople(ME, "Ada", "Deniz", partnerZone = ZoneId.of("America/New_York"))

    fun song(
        tune: Tune,
        by: String,
        at: String,
        note: String? = null,
        day: LocalDate? = null,
        reaction: SongReaction? = null,
        named: Boolean = true,
    ) = Song(
        id = tune.name,
        sharedBy = by,
        ref = tune.ref,
        note = note,
        day = day,
        createdAt = Instant.parse(at),
        track = tune.track.takeIf { named },
        reactions = if (reaction == null) emptyMap() else mapOf((if (by == ME) PARTNER else ME) to reaction),
    )

    val ferry =
        song(
            Tune.Ferry,
            PARTNER,
            "2026-12-24T08:41:00Z",
            "This was playing when I thought of you.",
            today,
            SongReaction.Love,
        )
    val lanterns = song(Tune.Lanterns, ME, "2026-12-24T12:10:00Z", day = today, reaction = SongReaction.Fire)
    val all =
        listOf(
            lanterns,
            ferry,
            song(Tune.Kitchen, PARTNER, "2026-12-21T19:00:00Z"),
            song(Tune.Bus, ME, "2026-12-14T21:00:00Z"),
            song(Tune.Sunday, PARTNER, "2026-11-29T10:00:00Z", reaction = SongReaction.Feels),
            song(Tune.Orange, ME, "2026-11-12T10:00:00Z", named = false),
            song(Tune.Tides, PARTNER, "2026-11-02T10:00:00Z"),
        )

    /** Kept from a round of Hum it. */
    val hum =
        Song(
            id = "hummed",
            sharedBy = PARTNER,
            ref = SongRef(SongService.Hum, "0f8fad5b-d9cb-469f-a165-70867728950e"),
            ownTitle = "Second Sunday",
            ownArtist = "Northlight",
            createdAt = Instant.parse("2026-12-23T20:10:00Z"),
            hum =
                HumSound(
                    "c/hums/r.m4a",
                    9_100,
                    listOf(18, 46, 52, 30, 14, 48, 66, 58, 20, 74, 100, 92, 44, 62, 26, 34),
                ),
        )

    fun moment(
        tune: Tune,
        by: String,
        at: String,
        note: String? = null,
    ) = MomentSong(by, tune.ref, note = note, setAt = Instant.parse(at), track = tune.track)

    fun spotify(playing: Boolean) =
        SpotifySignal(
            installed = true,
            heard = true,
            song =
                HeardSong(
                    Tune.Harvest.ref,
                    Tune.Harvest.title,
                    Tune.Harvest.artist,
                    lengthMs = 230_000,
                    startedAt = now.minusSeconds(if (playing) 60 else 2_400),
                    going = playing,
                ),
        )
}
