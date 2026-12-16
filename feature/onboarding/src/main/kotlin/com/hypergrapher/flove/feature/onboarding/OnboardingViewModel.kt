package com.hypergrapher.flove.feature.onboarding

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.hypergrapher.flove.core.common.Clock
import com.hypergrapher.flove.core.common.FloveError
import com.hypergrapher.flove.core.common.Outcome
import com.hypergrapher.flove.core.data.AvatarPrepareResult
import com.hypergrapher.flove.core.data.AvatarUploads
import com.hypergrapher.flove.core.data.ProfileRepository
import com.hypergrapher.flove.core.data.SignedUrls
import com.hypergrapher.flove.core.model.AvatarLink
import com.hypergrapher.flove.core.model.OnboardingSteps
import com.hypergrapher.flove.core.model.ProfilePatch
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import javax.inject.Inject

enum class NameProblem { Empty, TooLong }

/** Rules for the name step: 1 to 30 characters after trimming. */
object OnboardingRules {
    fun validateName(raw: String): NameProblem? {
        val name = raw.trim()
        return when {
            name.isEmpty() -> NameProblem.Empty
            name.length > OnboardingSteps.NAME_MAX_LENGTH -> NameProblem.TooLong
            else -> null
        }
    }

    /** Whole days from [start] to [today]; null when no date was chosen. A date in the future counts as 0. */
    fun daysTogether(
        start: LocalDate?,
        today: LocalDate,
    ): Long? = start?.let { ChronoUnit.DAYS.between(it, today).coerceAtLeast(0) }

    /** The step to show when the app is opened again: the saved one, but never past the last step shown here. */
    fun resumeStep(saved: Int): Int = saved.coerceIn(OnboardingSteps.NAME, OnboardingSteps.PAIR)
}

data class OnboardingUiState(
    val loaded: Boolean = false,
    val step: Int = OnboardingSteps.NAME,
    val name: String = "",
    val nameProblem: NameProblem? = null,
    /** The photo picked in this session, on the phone; the upload runs in the background. */
    val pickedPhoto: File? = null,
    /** The photo saved on the profile before, if any. */
    val savedAvatar: AvatarLink? = null,
    val photoUnreadable: Boolean = false,
    val startDate: LocalDate? = null,
    val today: LocalDate = LocalDate.now(),
    val saving: Boolean = false,
    val error: FloveError? = null,
) {
    val daysTogether: Long? get() = OnboardingRules.daysTogether(startDate, today)
}

@HiltViewModel
class OnboardingViewModel
    @Inject
    constructor(
        private val profiles: ProfileRepository,
        private val uploads: AvatarUploads,
        private val signedUrls: SignedUrls,
        private val clock: Clock,
    ) : ViewModel() {
        private val _state = MutableStateFlow(OnboardingUiState(today = today()))
        val state: StateFlow<OnboardingUiState> = _state

        init {
            viewModelScope.launch {
                val me = profiles.observeMe().filterNotNull().first()
                val avatar = signedUrls.link(me.avatarPath)
                _state.update {
                    it.copy(
                        loaded = true,
                        step = OnboardingRules.resumeStep(me.onboardingStep),
                        name = me.displayName,
                        savedAvatar = avatar,
                        startDate = me.togetherSince,
                    )
                }
            }
        }

        private fun today(): LocalDate = clock.now().atZone(ZoneId.systemDefault()).toLocalDate()

        fun onNameChange(value: String) {
            _state.update {
                it.copy(name = value.take(OnboardingSteps.NAME_MAX_LENGTH), nameProblem = null, error = null)
            }
        }

        fun onDateChosen(day: LocalDate?) {
            _state.update { it.copy(startDate = day, error = null) }
        }

        fun onPhotoPicked(uri: Uri?) {
            if (uri == null) return
            viewModelScope.launch {
                when (val result = uploads.prepareAndQueue(uri)) {
                    is AvatarPrepareResult.Queued -> {
                        _state.update { it.copy(pickedPhoto = result.file, photoUnreadable = false) }
                    }

                    AvatarPrepareResult.Unreadable -> {
                        _state.update { it.copy(photoUnreadable = true) }
                    }
                }
            }
        }

        /** Back only changes what is shown; what was saved stays saved. */
        fun onBack() {
            _state.update { it.copy(step = (it.step - 1).coerceAtLeast(OnboardingSteps.NAME), error = null) }
        }

        /** "Continue" and the skip buttons: save this step, then show the next one. */
        fun onContinue() {
            val current = _state.value
            if (current.saving) return
            if (current.step == OnboardingSteps.NAME) {
                val problem = OnboardingRules.validateName(current.name)
                if (problem != null) {
                    _state.update { it.copy(nameProblem = problem) }
                    return
                }
            }
            _state.update { it.copy(saving = true, error = null) }
            viewModelScope.launch {
                val failure = save(current)
                _state.update {
                    if (failure == null) {
                        it.copy(saving = false, step = (current.step + 1).coerceAtMost(OnboardingSteps.PAIR))
                    } else {
                        it.copy(saving = false, error = failure)
                    }
                }
            }
        }

        fun onSkipDate() {
            _state.update { it.copy(startDate = null) }
            onContinue()
        }

        private suspend fun save(current: OnboardingUiState): FloveError? {
            if (current.step == OnboardingSteps.NAME) {
                val saved = profiles.updateMe(ProfilePatch(displayName = current.name.trim()))
                if (saved is Outcome.Failure) return saved.error
            }
            if (current.step == OnboardingSteps.START_DATE && current.startDate != null) {
                val saved = profiles.setTogetherSince(current.startDate)
                if (saved is Outcome.Failure) return saved.error
            }
            val next = (current.step + 1).coerceAtMost(OnboardingSteps.PAIR)
            return (profiles.setOnboardingStep(next) as? Outcome.Failure)?.error
        }
    }
