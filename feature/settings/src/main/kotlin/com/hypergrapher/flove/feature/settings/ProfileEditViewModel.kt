package com.hypergrapher.flove.feature.settings

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.hypergrapher.flove.core.common.FloveError
import com.hypergrapher.flove.core.common.Outcome
import com.hypergrapher.flove.core.common.getOrNull
import com.hypergrapher.flove.core.data.AccountRepository
import com.hypergrapher.flove.core.data.AvatarPhotos
import com.hypergrapher.flove.core.data.AvatarPrepareResult
import com.hypergrapher.flove.core.data.CalendarRepository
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
import javax.inject.Inject

data class ProfileEditUi(
    val loaded: Boolean = false,
    val name: String = "",
    val nameEmpty: Boolean = false,
    val birthday: LocalDate? = null,
    val email: String = "",
    val savedAvatar: AvatarLink? = null,
    /** Picked now: it uploads on its own, Save does not wait for it. */
    val pickedPhoto: File? = null,
    val photoUnreadable: Boolean = false,
    val saving: Boolean = false,
    val done: Boolean = false,
    val error: FloveError? = null,
)

@HiltViewModel
class ProfileEditViewModel
    @Inject
    constructor(
        private val profiles: ProfileRepository,
        private val calendar: CalendarRepository,
        private val photos: AvatarPhotos,
        private val signedUrls: SignedUrls,
        private val account: AccountRepository,
    ) : ViewModel() {
        private val _state = MutableStateFlow(ProfileEditUi())
        val state: StateFlow<ProfileEditUi> = _state

        private var savedName = ""
        private var savedBirthday: LocalDate? = null

        init {
            viewModelScope.launch {
                val me = profiles.observeMe().filterNotNull().first()
                savedName = me.displayName
                savedBirthday = me.birthday
                _state.update { it.copy(loaded = true, name = me.displayName, birthday = me.birthday) }
                val avatar = signedUrls.link(me.avatarPath)
                val email =
                    account
                        .info()
                        .getOrNull()
                        ?.email
                        .orEmpty()
                _state.update { it.copy(savedAvatar = avatar, email = email) }
            }
        }

        fun onName(value: String) =
            _state.update {
                it.copy(
                    name = value.take(OnboardingSteps.NAME_MAX_LENGTH),
                    nameEmpty = false,
                    error = null,
                )
            }

        fun onBirthday(day: LocalDate?) = _state.update { it.copy(birthday = day, error = null) }

        fun onPhoto(uri: Uri?) {
            if (uri == null) return
            viewModelScope.launch {
                val result = photos.prepareAndQueue(uri)
                _state.update {
                    when (result) {
                        is AvatarPrepareResult.Queued -> it.copy(pickedPhoto = result.file, photoUnreadable = false)
                        AvatarPrepareResult.Unreadable -> it.copy(photoUnreadable = true)
                    }
                }
            }
        }

        fun save() {
            val now = _state.value
            val name = now.name.trim()
            if (now.saving || !now.loaded) return
            if (name.isEmpty()) {
                _state.update { it.copy(nameEmpty = true) }
                return
            }
            _state.update { it.copy(saving = true, error = null) }
            viewModelScope.launch {
                val error = saveName(name) ?: saveBirthday(now.birthday)
                _state.update { it.copy(saving = false, done = error == null, error = error) }
            }
        }

        private suspend fun saveName(name: String): FloveError? {
            if (name == savedName) return null
            val result = profiles.updateMe(ProfilePatch(displayName = name))
            if (result is Outcome.Success) savedName = name
            return (result as? Outcome.Failure)?.error
        }

        private suspend fun saveBirthday(day: LocalDate?): FloveError? {
            if (day == savedBirthday) return null
            val result = calendar.setBirthday(day)
            if (result is Outcome.Success) savedBirthday = day
            return (result as? Outcome.Failure)?.error
        }
    }
