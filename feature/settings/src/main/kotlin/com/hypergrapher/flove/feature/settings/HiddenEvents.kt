package com.hypergrapher.flove.feature.settings

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.hypergrapher.flove.core.common.FloveError
import com.hypergrapher.flove.core.common.Outcome
import com.hypergrapher.flove.core.data.CalendarRepository
import com.hypergrapher.flove.core.designsystem.EmptyState
import com.hypergrapher.flove.core.designsystem.FloveButton
import com.hypergrapher.flove.core.designsystem.FloveButtonSize
import com.hypergrapher.flove.core.designsystem.FloveButtonVariant
import com.hypergrapher.flove.core.designsystem.FloveIcons
import com.hypergrapher.flove.core.designsystem.FloveTheme
import com.hypergrapher.flove.core.designsystem.ListGroup
import com.hypergrapher.flove.core.designsystem.ListRow
import com.hypergrapher.flove.core.designsystem.Scene
import com.hypergrapher.flove.core.designsystem.SceneArt
import com.hypergrapher.flove.core.designsystem.SkeletonBox
import com.hypergrapher.flove.core.model.calendar.EventKind
import com.hypergrapher.flove.core.model.calendar.HiddenEvent
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import javax.inject.Inject

data class HiddenEventsUi(
    /** Null until the server answered. */
    val events: List<HiddenEvent>? = null,
    val busy: String? = null,
    val error: FloveError? = null,
)

/** Birthdays and the anniversary that one of us took off the calendar. Either of us can bring them back. */
@HiltViewModel
class HiddenEventsViewModel
    @Inject
    constructor(
        private val calendar: CalendarRepository,
    ) : ViewModel() {
        private val _state = MutableStateFlow(HiddenEventsUi())
        val state: StateFlow<HiddenEventsUi> = _state

        init {
            load()
        }

        fun load() {
            viewModelScope.launch { reload() }
        }

        fun show(id: String) {
            if (_state.value.busy != null) return
            _state.update { it.copy(busy = id, error = null) }
            viewModelScope.launch {
                val shown = calendar.setHidden(id, false)
                if (shown is Outcome.Success) reload()
                _state.update { it.copy(busy = null, error = (shown as? Outcome.Failure)?.error ?: it.error) }
            }
        }

        private suspend fun reload() {
            val result = calendar.hiddenEvents()
            _state.update {
                when (result) {
                    is Outcome.Success -> it.copy(events = result.value, error = null)
                    is Outcome.Failure -> it.copy(error = result.error)
                }
            }
        }
    }

@Composable
fun HiddenEventsScreen(
    onBack: () -> Unit,
    viewModel: HiddenEventsViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    HiddenEventsContent(state, onBack, viewModel::show, viewModel::load)
}

@Composable
fun HiddenEventsContent(
    state: HiddenEventsUi,
    onBack: () -> Unit,
    onShow: (String) -> Unit,
    onRetry: () -> Unit,
) {
    val date = remember { DateTimeFormatter.ofLocalizedDate(FormatStyle.LONG) }
    SettingsPage(stringResource(R.string.hidden_title), onBack) {
        ErrorText(state.error)
        val events = state.events
        when {
            events == null && state.error == null -> {
                SkeletonBox(Modifier.fillMaxWidth())
            }

            events == null -> {
                FloveButton(stringResource(R.string.settings_retry), onRetry, variant = FloveButtonVariant.Tonal)
            }

            events.isEmpty() -> {
                EmptyState(
                    title = stringResource(R.string.hidden_empty),
                    body = stringResource(R.string.hidden_empty_body),
                    image = { SceneArt(Scene.Calendar, size = FloveTheme.sizes.sceneEmpty) },
                )
            }

            else -> {
                Text(
                    stringResource(R.string.hidden_body),
                    style = FloveTheme.type.body,
                    color = FloveTheme.colors.text2,
                )
                ListGroup {
                    events.forEachIndexed { index, event ->
                        val birthday = event.kind == EventKind.Birthday
                        ListRow(
                            title =
                                if (birthday) {
                                    stringResource(R.string.hidden_birthday, event.title)
                                } else {
                                    stringResource(R.string.hidden_anniversary)
                                },
                            icon = if (birthday) FloveIcons.Cake else FloveIcons.Heart,
                            tint = if (birthday) FloveTheme.colors.peach else FloveTheme.colors.rose,
                            subtitle = event.day.format(date),
                            divider = index < events.lastIndex,
                            trailing = {
                                FloveButton(
                                    stringResource(R.string.hidden_show),
                                    { onShow(event.id) },
                                    size = FloveButtonSize.Small,
                                    variant = FloveButtonVariant.Tonal,
                                    loading = state.busy == event.id,
                                )
                            },
                        )
                    }
                }
            }
        }
    }
}
