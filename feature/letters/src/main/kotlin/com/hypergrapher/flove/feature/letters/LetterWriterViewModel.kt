package com.hypergrapher.flove.feature.letters

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.hypergrapher.flove.core.common.Clock
import com.hypergrapher.flove.core.common.FloveError
import com.hypergrapher.flove.core.common.Outcome
import com.hypergrapher.flove.core.data.LetterDraft
import com.hypergrapher.flove.core.data.LettersRepository
import com.hypergrapher.flove.core.data.PremiumRepository
import com.hypergrapher.flove.core.data.ProfileRepository
import com.hypergrapher.flove.core.data.SignedUrls
import com.hypergrapher.flove.core.model.letters.LetterOccasion
import com.hypergrapher.flove.core.model.letters.LetterProblem
import com.hypergrapher.flove.core.model.letters.LetterRules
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
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

/** Where a failed seal went wrong: the sealing itself, or the photo that could not be read. */
enum class WriterError { Seal, Photo }

/**
 * The Writer's form. [sealed] turns true when the letter is sealed (the screen goes back). [limitReached] shows the
 * "three letters are waiting" sheet. Problems are listed only after the first try to seal ([showProblems]).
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
    val premium: Boolean = false,
    val problems: Set<LetterProblem> = emptySet(),
    val showProblems: Boolean = false,
    val confirming: Boolean = false,
    val sealing: Boolean = false,
    val limitReached: Boolean = false,
    val error: WriterError? = null,
    val sealed: Boolean = false,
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

    private companion object {
        const val MINUTES_PER_HOUR = 60
    }
}

/** Minutes after midnight a date letter opens at when no time is picked: 20:00. */
const val DEFAULT_TIME_MINUTES = 20 * 60

@HiltViewModel(assistedFactory = LetterWriterViewModel.Factory::class)
class LetterWriterViewModel
    @AssistedInject
    constructor(
        @Assisted("occasion") private val occasionKey: String?,
        @Assisted("letterId") private val letterId: String?,
        private val letters: LettersRepository,
        premium: PremiumRepository,
        profiles: ProfileRepository,
        private val signed: SignedUrls,
        private val clock: Clock,
    ) : ViewModel() {
        @AssistedFactory
        interface Factory {
            fun create(
                @Assisted("occasion") occasionKey: String?,
                @Assisted("letterId") letterId: String?,
            ): LetterWriterViewModel
        }

        private val form = MutableStateFlow(WriterUiState(letterId = letterId))
        private var photoBytes: ByteArray? = null
        private var keptPhotoPath: String? = null

        private val people = profiles.observePartner()

        val state: StateFlow<WriterUiState> =
            combine(form, premium.state, people) { current, prem, partner ->
                val withPeople =
                    current.copy(
                        premium = prem.isPremium,
                        partnerName = partner?.displayName.orEmpty(),
                    )
                withPeople.copy(
                    problems = problemsOf(withPeople),
                )
            }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), WriterUiState())

        init {
            viewModelScope.launch { load() }
        }

        /** A new letter starts from its occasion; a draft is read back: its title, time, text and photo. */
        private suspend fun load() {
            val draft = letterId?.let { id -> letters.letters.first().firstOrNull { it.id == id } }
            val occasion = draft?.occasion ?: LetterOccasion.fromKey(occasionKey) ?: LetterOccasion.Anytime
            val openAt = draft?.openAt
            val zone = ZoneId.systemDefault()
            val body =
                if (letterId != null) {
                    letters.body(letterId).let { (it as? Outcome.Success)?.value }
                } else {
                    null
                }
            keptPhotoPath = body?.photoPath
            val url = keptPhotoPath?.let { signed.letterPhoto(it) }
            form.value =
                form.value.copy(
                    loading = false,
                    occasion = occasion,
                    title = draft?.title.orEmpty(),
                    body = body?.body.orEmpty(),
                    date = openAt?.atZone(zone)?.toLocalDate(),
                    timeMinutes = openAt?.atZone(zone)?.let { it.hour * MINUTES_PER_HOUR + it.minute },
                    photoUrl = url,
                )
        }

        fun onTitle(text: String) = edit { copy(title = text) }

        fun onBody(text: String) = edit { copy(body = text) }

        fun onDate(day: LocalDate) = edit { copy(date = day) }

        fun onTime(minutes: Int) = edit { copy(timeMinutes = minutes) }

        /** Reads a picked photo into the form; the upload happens when the letter is sealed. */
        fun onPickPhoto(uri: Uri) {
            viewModelScope.launch {
                val bytes = letters.encodePhoto(uri)
                if (bytes == null) {
                    form.value = form.value.copy(error = WriterError.Photo)
                    return@launch
                }
                photoBytes = bytes
                keptPhotoPath = null
                form.value = form.value.copy(photoUri = uri, photoUrl = null, error = null)
            }
        }

        fun onRemovePhoto() {
            photoBytes = null
            keptPhotoPath = null
            form.value = form.value.copy(photoUri = null, photoUrl = null)
        }

        /** The Seal button: shows what is missing, or asks for the confirmation. */
        fun onSealTap() {
            val current = state.value
            if (current.problems.isNotEmpty()) {
                form.value = current.copy(showProblems = true)
            } else {
                form.value = current.copy(confirming = true)
            }
        }

        fun onConfirmDismiss() {
            form.value = form.value.copy(confirming = false)
        }

        fun onLimitDismiss() {
            form.value = form.value.copy(limitReached = false)
        }

        /** The confirmation's "Seal it": uploads the photo, saves the draft and seals it. */
        fun onSealConfirm() {
            val current = state.value
            if (current.sealing) return
            form.value = current.copy(confirming = false, sealing = true, error = null)
            viewModelScope.launch {
                val occasion = current.occasion ?: LetterOccasion.Anytime
                val result =
                    letters.seal(
                        LetterDraft(
                            letterId = current.letterId,
                            occasion = occasion,
                            title = current.title.trim(),
                            body = current.body.trim(),
                            openAt = if (occasion.needsDate) current.openAt else null,
                            newPhoto = photoBytes,
                            keptPhotoPath = keptPhotoPath,
                        ),
                    )
                form.value =
                    when (result) {
                        is Outcome.Success -> {
                            form.value.copy(sealing = false, sealed = true, letterId = result.value)
                        }

                        is Outcome.Failure -> {
                            val limit = result.error is FloveError.LimitReached
                            form.value.copy(
                                sealing = false,
                                limitReached = limit,
                                error = if (limit) null else WriterError.Seal,
                            )
                        }
                    }
            }
        }

        private fun edit(change: WriterUiState.() -> WriterUiState) {
            form.value = change(form.value).copy(error = null)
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
        }
    }
