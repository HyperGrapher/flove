package com.hypergrapher.flove.feature.letters

import android.net.Uri
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.hypergrapher.flove.core.common.Clock
import com.hypergrapher.flove.core.common.FloveError
import com.hypergrapher.flove.core.common.Outcome
import com.hypergrapher.flove.core.data.LetterDraft
import com.hypergrapher.flove.core.data.LettersRepository
import com.hypergrapher.flove.core.data.PremiumRepository
import com.hypergrapher.flove.core.data.ProfileRepository
import com.hypergrapher.flove.core.data.SealOutcome
import com.hypergrapher.flove.core.data.SignedUrls
import com.hypergrapher.flove.core.data.SongsRepository
import com.hypergrapher.flove.core.model.letters.LetterOccasion
import com.hypergrapher.flove.core.model.letters.LetterProblem
import com.hypergrapher.flove.core.model.letters.LetterRules
import com.hypergrapher.flove.core.model.music.ChosenSong
import com.hypergrapher.flove.core.model.music.SongChoice
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

/**
 * What went wrong, as the Writer words it (H2): the seal itself, the photo that could not be read, a time that is no
 * longer in the future, a photo the server says needs Premium, a draft that could not be saved or deleted.
 */
enum class WriterError { Seal, Photo, Date, Premium, Save, Delete }

/**
 * The Writer's form. [sealed] turns true when the letter is sealed and [closed] when it was saved, discarded or deleted
 * (the screen goes back). [limitReached] shows the "three letters are unopened" sheet. Problems are listed only after
 * the first try to seal ([showProblems]).
 */
data class WriterUiState(
    val loading: Boolean = true,
    val occasion: LetterOccasion? = null,
    val letterId: String? = null,
    val partnerName: String = "",
    val title: String = "",
    val body: String = "",
    val date: LocalDate? = null,
    /** The opening time, in minutes after midnight; a date letter defaults to [DEFAULT_TIME_MINUTES]. */
    val timeMinutes: Int? = null,
    val photoUri: Uri? = null,
    val photoUrl: String? = null,
    /** Sealed with the letter (M21C). */
    val song: SongChoice = SongChoice(),
    val premium: Boolean = false,
    val problems: Set<LetterProblem> = emptySet(),
    val showProblems: Boolean = false,
    val confirming: Boolean = false,
    val sealing: Boolean = false,
    /** A draft is being saved or deleted. */
    val saving: Boolean = false,
    val limitReached: Boolean = false,
    val error: WriterError? = null,
    val sealed: Boolean = false,
    val closed: Boolean = false,
    /** Back was pressed with something typed: "Keep this letter?" (M3). */
    val askKeep: Boolean = false,
    /** "Delete draft" was tapped and waits for its confirmation (M8). */
    val askDelete: Boolean = false,
    /** The draft or its text could not be read, so the form stays closed to edits until Retry works (L6). */
    val loadFailed: Boolean = false,
    /** Something was typed, picked or removed since the form opened. */
    val dirty: Boolean = false,
) {
    /** The moment a date letter opens, in the phone's zone; null until a date is picked. */
    val openAt: Instant?
        get() {
            val day = date ?: return null
            val minutes = timeMinutes ?: DEFAULT_TIME_MINUTES
            return day
                .atTime(LocalTime.of(minutes / MINUTES_PER_HOUR, minutes % MINUTES_PER_HOUR))
                .atZone(ZoneId.systemDefault())
                .toInstant()
        }

    /** A seal, save or delete is running: buttons wait. */
    val busy: Boolean get() = sealing || saving

    /** A draft that already exists on the server (it can be deleted). */
    val isDraft: Boolean get() = letterId != null

    /** The text is complete enough for the server to keep it as a draft ("Save as draft"). */
    val canSaveDraft: Boolean
        get() =
            LetterProblem.TitleEmpty !in problems &&
                LetterProblem.TitleTooLong !in problems &&
                LetterProblem.BodyEmpty !in problems &&
                LetterProblem.BodyTooLong !in problems

    private companion object {
        const val MINUTES_PER_HOUR = 60
    }
}

/** Minutes after midnight a date letter opens at when no time is picked: 20:00. */
const val DEFAULT_TIME_MINUTES = 20 * 60

/** The error a failed seal or save shows (H2, L4); a limit is not an error but its own sheet. */
internal fun writerErrorOf(error: FloveError): WriterError =
    when {
        error is FloveError.Validation && error.field == "open_at" -> WriterError.Date
        error is FloveError.PremiumRequired -> WriterError.Premium
        else -> WriterError.Seal
    }

/** True when the server says the free limit of unopened letters is reached. */
internal fun isSealedLimit(error: FloveError): Boolean =
    error is FloveError.LimitReached && error.kind == SEALED_LETTERS_LIMIT

private const val SEALED_LETTERS_LIMIT = "sealed_letters"

// One screen's intents (edit, seal, keep, delete, restore); splitting them would only move the shared form state.
@Suppress("TooManyFunctions")
@HiltViewModel(assistedFactory = LetterWriterViewModel.Factory::class)
class LetterWriterViewModel
    @AssistedInject
    constructor(
        @Assisted("occasion") private val occasionKey: String?,
        @Assisted("letterId") private val letterId: String?,
        private val saved: SavedStateHandle,
        private val letters: LettersRepository,
        premium: PremiumRepository,
        profiles: ProfileRepository,
        private val signed: SignedUrls,
        private val songs: SongsRepository,
        private val clock: Clock,
    ) : ViewModel() {
        @AssistedFactory
        interface Factory {
            fun create(
                @Assisted("occasion") occasionKey: String?,
                @Assisted("letterId") letterId: String?,
            ): LetterWriterViewModel
        }

        // What the form needs besides its fields. A photo is picked once; its encoded copy lives in app storage, so a
        // restart of the process (C1) still has it. [keptPhotoPath] is a photo that is already on the draft.
        private var photoBytes: ByteArray? = null
        private var photoFile: String? = saved[KEY_PHOTO_FILE]
        private var keptPhotoPath: String? = saved[KEY_KEPT]
        private var originalPhotoPath: String? = saved[KEY_ORIGINAL]

        // True when this form was rebuilt from the saved state: the typed text and the photo choices are then kept.
        private val restored: Boolean = saved.contains(KEY_DIRTY)

        private val form = MutableStateFlow(restoredForm())

        private val people = profiles.observePartner()

        val state: StateFlow<WriterUiState> =
            combine(form, premium.state, people) { current, prem, partner ->
                val withPeople =
                    current.copy(
                        premium = prem.isPremium,
                        partnerName = partner?.displayName.orEmpty(),
                    )
                withPeople.copy(problems = problemsOf(withPeople))
            }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), WriterUiState())

        init {
            viewModelScope.launch { load() }
        }

        /** The form as the saved state left it (empty on a fresh start). */
        private fun restoredForm(): WriterUiState {
            val day: Long? = saved[KEY_DATE]
            val file = photoFile?.let(::File)?.takeIf { it.isFile }
            if (photoFile != null && file == null) photoFile = null
            return WriterUiState(
                letterId = saved[KEY_ID] ?: letterId,
                title = saved[KEY_TITLE] ?: "",
                body = saved[KEY_BODY] ?: "",
                date = day?.let(LocalDate::ofEpochDay),
                timeMinutes = saved[KEY_TIME],
                photoUri = file?.let(Uri::fromFile),
                song = SongChoice.restore(saved[KEY_SONG]) ?: SongChoice(),
                dirty = saved[KEY_DIRTY] ?: false,
            )
        }

        /**
         * A new letter starts from its occasion; a draft is read back: its title, time, text and photo. What was typed
         * before the app was stopped wins over what the server has (it is [WriterUiState.dirty]).
         */
        private suspend fun load() {
            val id = form.value.letterId
            val draft = id?.let { findDraft(it) }
            val text = id?.let { (letters.body(it) as? Outcome.Success)?.value }
            if (id != null && (draft == null || text == null)) {
                form.update { it.copy(loading = false, loadFailed = true, occasion = occasionOf(draft?.occasion)) }
                return
            }
            if (!restored) {
                originalPhotoPath = text?.photoPath
                keptPhotoPath = text?.photoPath
            }
            photoFile?.let { photoBytes = letters.readStashedPhoto(it) }
            if (photoFile != null && photoBytes == null) photoFile = null
            val url = keptPhotoPath?.let { signed.letterPhoto(it) }
            val zone = ZoneId.systemDefault()
            val openAt = draft?.openAt
            form.update { current ->
                val base = current.copy(loading = false, loadFailed = false, occasion = occasionOf(draft?.occasion))
                if (current.dirty) {
                    base.copy(photoUrl = url, photoUri = photoFile?.let { Uri.fromFile(File(it)) })
                } else {
                    base.copy(
                        title = draft?.title.orEmpty(),
                        body = text?.body.orEmpty(),
                        date = openAt?.atZone(zone)?.toLocalDate(),
                        timeMinutes = openAt?.atZone(zone)?.let { it.hour * MINUTES_PER_HOUR + it.minute },
                        photoUrl = url,
                        song = SongChoice(was = text?.songId),
                    )
                }
            }
        }

        /** The draft from Room; when Room does not have it yet, the list is fetched once. */
        private suspend fun findDraft(id: String) =
            letters.letters.first().firstOrNull { it.id == id }
                ?: run {
                    letters.refresh()
                    letters.letters.first().firstOrNull { it.id == id }
                }

        private fun occasionOf(fromDraft: LetterOccasion?): LetterOccasion =
            fromDraft ?: LetterOccasion.fromKey(occasionKey) ?: LetterOccasion.Anytime

        /** Retry after the draft could not be read (L6). */
        fun onRetryLoad() {
            form.update { it.copy(loading = true, loadFailed = false) }
            viewModelScope.launch { load() }
        }

        fun onTitle(text: String) = edit { copy(title = text) }

        fun onBody(text: String) = edit { copy(body = text) }

        fun onDate(day: LocalDate) = edit { copy(date = day) }

        fun onTime(minutes: Int) = edit { copy(timeMinutes = minutes) }

        /** Seals a song with the letter; null takes it out. */
        fun onSong(song: ChosenSong?) =
            edit {
                val choice = this.song
                copy(song = if (song == null) choice.remove() else choice.choose(song))
            }

        /** Reads a picked photo into the form and into app storage; the upload happens when the letter is sealed. */
        fun onPickPhoto(uri: Uri) {
            if (form.value.loading) return
            viewModelScope.launch {
                val bytes = letters.encodePhoto(uri)
                if (bytes == null) {
                    form.update { it.copy(error = WriterError.Photo) }
                    return@launch
                }
                val path = letters.stashPhoto(bytes)
                photoFile?.let { letters.discardStashedPhoto(it) }
                photoBytes = bytes
                photoFile = path
                keptPhotoPath = null
                edit { copy(photoUri = Uri.fromFile(File(path)), photoUrl = null) }
            }
        }

        fun onRemovePhoto() {
            if (form.value.loading) return
            photoFile?.let { path -> viewModelScope.launch { letters.discardStashedPhoto(path) } }
            photoBytes = null
            photoFile = null
            keptPhotoPath = null
            edit { copy(photoUri = null, photoUrl = null) }
        }

        /** The Seal button: shows what is missing, or asks for the confirmation. */
        fun onSealTap() {
            val current = form.value
            if (current.busy || current.loadFailed) return
            val problems = problemsOf(current.copy(premium = state.value.premium))
            form.update { if (problems.isNotEmpty()) it.copy(showProblems = true) else it.copy(confirming = true) }
        }

        fun onConfirmDismiss() {
            form.update { it.copy(confirming = false) }
        }

        fun onLimitDismiss() {
            form.update { it.copy(limitReached = false) }
        }

        /**
         * The confirmation's "Seal it": uploads the photo, saves the draft and seals it. A second tap while this runs
         * does nothing (M2): the flag is set before anything else happens.
         */
        fun onSealConfirm() {
            val start = form.value
            if (start.busy || start.loadFailed) return
            if (!form.compareAndSet(start, start.copy(confirming = false, sealing = true, error = null))) return
            viewModelScope.launch {
                val outcome = letters.seal(draftOf(start))
                remember(outcome)
                val failure = (outcome.result as? Outcome.Failure)?.error
                form.update {
                    it.copy(
                        sealing = false,
                        letterId = outcome.letterId ?: it.letterId,
                        sealed = failure == null,
                        limitReached = failure != null && isSealedLimit(failure),
                        error = failure?.takeUnless(::isSealedLimit)?.let(::writerErrorOf),
                    )
                }
                if (failure == null) {
                    forgetPhoto()
                    forgetState()
                } else {
                    persist()
                }
            }
        }

        /** What a seal or save left on the server is kept in the form, so a retry updates that draft (H3). */
        private fun remember(outcome: SealOutcome) {
            if (photoBytes != null && outcome.photoPath != keptPhotoPath) {
                // the upload worked: it is never repeated, whatever happens to the draft after it
                keptPhotoPath = outcome.photoPath
                photoBytes = null
            }
            if (outcome.saved) originalPhotoPath = outcome.photoPath
            outcome.letterId?.let { saved[KEY_ID] = it }
            // the song is in Our songs from now on, although only for me until the letter opens
            if (outcome.saved && form.value.song.pick != null) viewModelScope.launch { songs.refresh() }
        }

        /** Back: leaves at once when nothing was typed, otherwise asks "Keep this letter?" (M3). */
        fun onBackTap() {
            val current = form.value
            when {
                current.busy -> {
                    Unit
                }

                !current.dirty ||
                    (
                        current.title.isBlank() && current.body.isBlank() && current.photoUri == null &&
                            current.song.chosen == null
                    ) -> {
                    form.update { it.copy(closed = true) }
                    forgetState()
                }

                else -> {
                    form.update { it.copy(askKeep = true) }
                }
            }
        }

        fun onKeepDismiss() {
            form.update { it.copy(askKeep = false) }
        }

        /** "Discard": the typed text is dropped (a draft on the server stays as it was). */
        fun onDiscard() {
            form.update { it.copy(askKeep = false, closed = true) }
            forgetPhoto()
            forgetState()
        }

        /** "Save as draft": the text goes to the server as a draft; the Writer closes. */
        fun onSaveDraft() {
            val start = form.value
            if (start.busy || !start.copy(problems = problemsOf(start)).canSaveDraft) return
            if (!form.compareAndSet(start, start.copy(askKeep = false, saving = true, error = null))) return
            viewModelScope.launch {
                val outcome = letters.save(draftOf(start, forDraft = true))
                remember(outcome)
                val failure = (outcome.result as? Outcome.Failure)?.error
                form.update {
                    it.copy(
                        saving = false,
                        letterId = outcome.letterId ?: it.letterId,
                        closed = failure == null,
                        error = failure?.let { WriterError.Save },
                    )
                }
                if (failure == null) {
                    forgetPhoto()
                    forgetState()
                } else {
                    persist()
                }
            }
        }

        fun onDeleteTap() {
            if (form.value.isDraft && !form.value.busy) form.update { it.copy(askDelete = true) }
        }

        fun onDeleteDismiss() {
            form.update { it.copy(askDelete = false) }
        }

        /** "Delete": the draft, its text and its photo are removed (M8). */
        fun onDeleteConfirm() {
            val start = form.value
            val id = start.letterId ?: return
            if (start.busy) return
            if (!form.compareAndSet(start, start.copy(askDelete = false, saving = true, error = null))) return
            viewModelScope.launch {
                val result = letters.deleteDraft(id)
                form.update {
                    it.copy(
                        saving = false,
                        closed = result is Outcome.Success,
                        error = if (result is Outcome.Failure) WriterError.Delete else null,
                    )
                }
                if (result is Outcome.Success) {
                    forgetPhoto()
                    forgetState()
                }
            }
        }

        private fun draftOf(
            current: WriterUiState,
            forDraft: Boolean = false,
        ): LetterDraft {
            val occasion = current.occasion ?: LetterOccasion.Anytime
            return LetterDraft(
                letterId = current.letterId,
                occasion = occasion,
                title = current.title.trim(),
                body = current.body.trim(),
                openAt = if (occasion.needsDate) openAtOf(current, forDraft) else null,
                newPhoto = photoBytes,
                keptPhotoPath = keptPhotoPath,
                originalPhotoPath = originalPhotoPath,
                song = current.song.pick,
            )
        }

        /**
         * A date letter needs a time in the future, also as a draft. A draft that has none yet gets tomorrow at the
         * default time, which the Writer shows when it is opened again.
         */
        private fun openAtOf(
            current: WriterUiState,
            forDraft: Boolean,
        ): Instant? {
            val picked = current.openAt
            if (!forDraft || (picked != null && picked.isAfter(clock.now()))) return picked
            val zone = ZoneId.systemDefault()
            val tomorrow =
                clock
                    .now()
                    .atZone(zone)
                    .toLocalDate()
                    .plusDays(1)
            return tomorrow.atTime(LocalTime.of(DEFAULT_TIME_MINUTES / MINUTES_PER_HOUR, 0)).atZone(zone).toInstant()
        }

        /** Changes the form and keeps it. Nothing changes while the draft is still being read. */
        private fun edit(change: WriterUiState.() -> WriterUiState) {
            if (form.value.loading) return
            form.update { change(it).copy(error = null, dirty = true) }
            persist()
        }

        /** Writes the form into the saved state, so the process can die and the letter is still there (C1, M3). */
        private fun persist() {
            val current = form.value
            saved[KEY_TITLE] = current.title
            saved[KEY_BODY] = current.body
            saved[KEY_DATE] = current.date?.toEpochDay()
            saved[KEY_TIME] = current.timeMinutes
            saved[KEY_DIRTY] = current.dirty
            saved[KEY_PHOTO_FILE] = photoFile
            saved[KEY_KEPT] = keptPhotoPath
            saved[KEY_ORIGINAL] = originalPhotoPath
            saved[KEY_ID] = current.letterId
            saved[KEY_SONG] = current.song.keep()
        }

        private fun forgetState() {
            listOf(
                KEY_TITLE,
                KEY_BODY,
                KEY_DATE,
                KEY_TIME,
                KEY_DIRTY,
                KEY_PHOTO_FILE,
                KEY_KEPT,
                KEY_ORIGINAL,
                KEY_ID,
                KEY_SONG,
            ).forEach { saved.remove<Any>(it) }
        }

        private fun forgetPhoto() {
            photoFile?.let { path -> viewModelScope.launch { letters.discardStashedPhoto(path) } }
        }

        private fun problemsOf(current: WriterUiState): Set<LetterProblem> =
            LetterRules.problems(
                title = current.title,
                body = current.body,
                occasion = current.occasion ?: LetterOccasion.Anytime,
                openAt = current.openAt,
                now = clock.now(),
                hasPhoto = photoBytes != null || keptPhotoPath != null,
                premium = current.premium,
            )

        private companion object {
            const val STOP_TIMEOUT_MILLIS = 5_000L
            const val MINUTES_PER_HOUR = 60
            const val KEY_TITLE = "title"
            const val KEY_BODY = "body"
            const val KEY_DATE = "date"
            const val KEY_TIME = "time"
            const val KEY_DIRTY = "dirty"
            const val KEY_PHOTO_FILE = "photoFile"
            const val KEY_KEPT = "keptPhoto"
            const val KEY_ORIGINAL = "originalPhoto"
            const val KEY_ID = "letterId"
            const val KEY_SONG = "song"
        }
    }
