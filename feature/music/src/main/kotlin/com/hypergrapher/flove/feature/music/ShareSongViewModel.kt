package com.hypergrapher.flove.feature.music

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.hypergrapher.flove.core.common.Clock
import com.hypergrapher.flove.core.common.FloveError
import com.hypergrapher.flove.core.common.Outcome
import com.hypergrapher.flove.core.data.CoupleRepository
import com.hypergrapher.flove.core.data.SongsRepository
import com.hypergrapher.flove.core.data.coupleToday
import com.hypergrapher.flove.core.model.music.MomentSource
import com.hypergrapher.flove.core.model.music.SongLink
import com.hypergrapher.flove.core.model.music.SongPlace
import com.hypergrapher.flove.core.model.music.SongRef
import com.hypergrapher.flove.core.model.music.SongRules
import com.hypergrapher.flove.core.model.music.Track
import com.hypergrapher.flove.core.network.SongDraft
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

/** Where the share sheet stands. */
enum class ShareStep {
    /** No song yet: how to share one from a music app, or a pasted link. */
    Pick,

    /** A short link hides its song; the server is asked. */
    Opening,

    /** Not one single song of Spotify or YouTube Music. */
    Bad,

    /** A song, with its name or without. */
    Song,
}

enum class ShareError { Offline, Limit, Failed }

data class ShareSongUi(
    val step: ShareStep = ShareStep.Pick,
    val people: SongPeople = SongPeople(),
    val ref: SongRef? = null,
    val track: Track? = null,
    /** The name and cover are being looked up; what I type meanwhile stays. */
    val looking: Boolean = false,
    val title: String = "",
    val artist: String = "",
    val note: String = "",
    val place: SongPlace = SongPlace.Today,
    val pickedToday: Boolean = false,
    val sending: Boolean = false,
    val error: ShareError? = null,
) {
    /** Nobody knows the song's name, so I type it. */
    val needsName: Boolean get() = track == null && !looking
    val canSend: Boolean get() = ref != null && !looking && !sending && (track != null || title.isNotBlank())
}

@HiltViewModel
class ShareSongViewModel
    @Inject
    constructor(
        private val songs: SongsRepository,
        couples: CoupleRepository,
        people: SongPeopleSource,
        clock: Clock,
    ) : ViewModel() {
        private data class Form(
            val step: ShareStep = ShareStep.Pick,
            val ref: SongRef? = null,
            val track: Track? = null,
            val looking: Boolean = false,
            val title: String = "",
            val artist: String = "",
            val note: String = "",
            /** What I chose; null leaves it to the day. */
            val place: SongPlace? = null,
            val sending: Boolean = false,
            val error: ShareError? = null,
        ) {
            val hasName: Boolean get() = track != null || title.isNotBlank()
        }

        private val form = MutableStateFlow(Form())
        private var started = false
        private var lookUp: Job? = null
        private var text = ""
        private var subject: String? = null

        val state: StateFlow<ShareSongUi> =
            combine(form, songs.songs, couples.coupleToday(clock), people.people) { f, all, today, who ->
                val picked = who.myId?.let { SongRules.pickOf(all, it, today) } != null
                ShareSongUi(
                    step = f.step,
                    people = who,
                    ref = f.ref,
                    track = f.track,
                    looking = f.looking,
                    title = f.title,
                    artist = f.artist,
                    note = f.note,
                    place = f.place ?: SongRules.defaultPlace(picked),
                    pickedToday = picked,
                    sending = f.sending,
                    error = f.error,
                )
            }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), ShareSongUi())

        /** Opens the sheet once with what was shared; without [text] it starts with picking a song. */
        fun start(
            text: String?,
            subject: String?,
            moment: Boolean,
        ) {
            if (started) return
            started = true
            if (moment) form.update { it.copy(place = SongPlace.Moment) }
            viewModelScope.launch { songs.refresh() }
            if (text != null) open(text, subject)
        }

        /** A shared or pasted text. The song shows at once when the phone can read its id; the name follows. */
        fun open(
            text: String,
            subject: String? = null,
        ) {
            this.text = text
            this.subject = subject
            when (val link = SongLink.read(text)) {
                null -> {
                    lookUp?.cancel()
                    form.update { it.copy(step = ShareStep.Bad, looking = false, error = null) }
                }

                is SongLink.Found -> {
                    form.update {
                        it.copy(step = ShareStep.Song, ref = link.ref, track = null, looking = true, error = null)
                    }
                    lookUp()
                }

                is SongLink.Short -> {
                    form.update { it.copy(step = ShareStep.Opening, ref = null, looking = true, error = null) }
                    lookUp()
                }
            }
        }

        fun retryOpening() = open(text, subject)

        private fun lookUp() {
            lookUp?.cancel()
            lookUp =
                viewModelScope.launch {
                    when (val answer = songs.resolve(text)) {
                        is Outcome.Success -> {
                            form.update {
                                it
                                    .copy(
                                        step = ShareStep.Song,
                                        ref = answer.value.ref,
                                        track = answer.value.track,
                                        looking = false,
                                    ).named(subject)
                            }
                        }

                        is Outcome.Failure -> {
                            form.update { it.afterFailure(answer.error) }
                        }
                    }
                }
        }

        private fun Form.afterFailure(error: FloveError): Form =
            when {
                error is FloveError.Validation -> copy(step = ShareStep.Bad, looking = false)

                // the phone knows the song, only its name is missing: own words do
                ref != null -> copy(looking = false).named(subject)

                error == FloveError.Network -> copy(looking = false, error = ShareError.Offline)

                else -> copy(looking = false, error = ShareError.Failed)
            }

        /** Some music apps send the song's name beside the link: the field starts with it when nobody else knows it. */
        private fun Form.named(subject: String?): Form {
            val name = subject?.trim().orEmpty()
            val usable = name.isNotEmpty() && name.length <= SongRules.TITLE_MAX && "://" !in name
            return if (track == null && title.isEmpty() && usable) copy(title = name) else this
        }

        fun setTitle(value: String) = form.update { it.copy(title = value.take(SongRules.TITLE_MAX)) }

        fun setArtist(value: String) = form.update { it.copy(artist = value.take(SongRules.TITLE_MAX)) }

        fun setNote(value: String) = form.update { it.copy(note = value.take(SongRules.NOTE_MAX)) }

        fun setPlace(value: SongPlace) = form.update { it.copy(place = value) }

        /** Sends the song where I said; everything typed stays when it fails. */
        fun send(onSent: (SongPlace) -> Unit) {
            val place = state.value.place
            // the form itself, not the state that follows it: the last typed letter counts
            val now = form.value
            val ref = now.ref ?: return
            if (now.looking || now.sending || !now.hasName) return
            form.update { it.copy(sending = true, error = null) }
            viewModelScope.launch {
                val draft =
                    SongDraft(
                        ref = ref,
                        title = now.title.words().takeIf { now.track == null },
                        artist = now.artist.words().takeIf { now.track?.artist == null },
                        note = now.note.words(),
                    )
                val result =
                    when (now.place ?: place) {
                        SongPlace.Today -> songs.share(draft, today = true)
                        SongPlace.OnlyOurs -> songs.share(draft, today = false)
                        SongPlace.Moment -> songs.setMoment(draft, MomentSource.Picked)
                    }
                val error = (result as? Outcome.Failure)?.error
                form.update { it.copy(sending = false, error = error?.let(::shareError)) }
                if (error == null) onSent(now.place ?: place)
            }
        }

        private fun String.words(): String? = trim().takeIf { it.isNotEmpty() }

        private companion object {
            const val STOP_TIMEOUT_MS = 5_000L
        }
    }

internal fun shareError(error: FloveError): ShareError =
    when (error) {
        FloveError.Network -> ShareError.Offline
        is FloveError.LimitReached -> ShareError.Limit
        else -> ShareError.Failed
    }
