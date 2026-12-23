package com.hypergrapher.flove.feature.settings

import android.net.Uri
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.hypergrapher.flove.core.common.Clock
import com.hypergrapher.flove.core.common.FloveError
import com.hypergrapher.flove.core.common.Outcome
import com.hypergrapher.flove.core.data.AccountRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File
import java.io.IOException
import java.time.ZoneId
import javax.inject.Inject

data class ExportUi(
    val preparing: Boolean = false,
    val file: File? = null,
    val sizeBytes: Long = 0,
    /** True once it was saved, false when saving failed. */
    val saved: Boolean? = null,
    val error: FloveError? = null,
)

@HiltViewModel
class ExportViewModel
    @Inject
    constructor(
        private val account: AccountRepository,
        private val files: ExportFiles,
        private val clock: Clock,
    ) : ViewModel() {
        private val _state = MutableStateFlow(ExportUi())
        val state: StateFlow<ExportUi> = _state

        fun prepare() {
            if (_state.value.preparing) return
            _state.value = ExportUi(preparing = true)
            viewModelScope.launch {
                _state.value =
                    when (val result = account.export()) {
                        is Outcome.Failure -> {
                            ExportUi(error = result.error)
                        }

                        is Outcome.Success -> {
                            val name = SettingsLogic.exportName(clock.now(), ZoneId.systemDefault())
                            val size = result.value.size.toLong()
                            try {
                                ExportUi(file = files.write(name, result.value), sizeBytes = size)
                            } catch (e: IOException) {
                                // a full phone (review M17 L7)
                                Log.w(TAG, "could not write the export", e)
                                ExportUi(error = FloveError.Unknown)
                            }
                        }
                    }
            }
        }

        private companion object {
            const val TAG = "ExportViewModel"
        }

        fun saveTo(target: Uri?) {
            val file = _state.value.file
            if (target == null || file == null) return
            viewModelScope.launch {
                val saved = files.copyTo(file, target)
                _state.update { it.copy(saved = saved) }
            }
        }
    }
