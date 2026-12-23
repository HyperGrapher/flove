package com.hypergrapher.flove.feature.extras

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.hypergrapher.flove.core.common.Outcome
import com.hypergrapher.flove.core.data.ExtrasRepository
import com.hypergrapher.flove.core.data.GamePeopleSource
import com.hypergrapher.flove.core.model.games.BucketFilter
import com.hypergrapher.flove.core.model.games.BucketItem
import com.hypergrapher.flove.core.model.games.BucketRules
import com.hypergrapher.flove.core.model.games.GamePeople
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject
import kotlin.collections.List

data class BucketUiState(
    val people: GamePeople = GamePeople(),
    /** Null until the list was fetched once on this phone. */
    val items: List<BucketItem>? = null,
    val filter: BucketFilter = BucketFilter.All,
    val text: String = "",
    val adding: Boolean = false,
    val failed: Boolean = false,
    /** The item I am about to delete. */
    val deleting: BucketItem? = null,
    val notice: ExtrasNotice? = null,
) {
    val done: Int get() = items.orEmpty().count { it.done }
    val shown: List<BucketItem> get() = BucketRules.list(items.orEmpty(), filter)
}

/** Our bucket list (docs/design/13-explore-games.md §9): both of us add and tick, only the author deletes. */
@HiltViewModel
class BucketListViewModel
    @Inject
    constructor(
        private val saved: SavedStateHandle,
        private val extras: ExtrasRepository,
        people: GamePeopleSource,
    ) : ViewModel() {
        private val local = MutableStateFlow(BucketUiState(text = saved[TEXT] ?: ""))

        val state: StateFlow<BucketUiState> =
            combine(local, people.people, extras.state) { l, who, stored ->
                l.copy(people = who, items = stored?.bucket, failed = l.failed && stored == null)
            }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), BucketUiState())

        suspend fun whileOnScreen() = onRetry()

        fun onRetry() {
            viewModelScope.launch {
                local.update { it.copy(failed = false) }
                val result = extras.refresh()
                local.update { it.copy(failed = result is Outcome.Failure) }
            }
        }

        fun onFilter(filter: BucketFilter) = local.update { it.copy(filter = filter) }

        fun onText(text: String) {
            val line = text.replace('\n', ' ').take(BucketRules.TITLE_MAX)
            saved[TEXT] = line
            local.update { it.copy(text = line) }
        }

        fun onAdd() {
            val title = local.value.text.trim()
            if (title.isEmpty() || local.value.adding) return
            local.update { it.copy(adding = true) }
            viewModelScope.launch {
                val result = extras.addToBucket(title)
                if (result is Outcome.Success) {
                    onText("")
                    // a new item is something to do; it must not vanish behind the filter
                    if (local.value.filter == BucketFilter.Done) onFilter(BucketFilter.All)
                }
                local.update { it.copy(adding = false, notice = (result as? Outcome.Failure)?.error?.notice()) }
            }
        }

        fun onToggle(item: BucketItem) = change { extras.setDone(item.id, !item.done) }

        fun onAskDelete(item: BucketItem?) = local.update { it.copy(deleting = item) }

        fun onDelete() {
            val item = local.value.deleting ?: return
            onAskDelete(null)
            change { extras.deleteFromBucket(item.id) }
        }

        private fun change(call: suspend () -> Outcome<Unit>) {
            viewModelScope.launch {
                (call() as? Outcome.Failure)?.let { f -> local.update { it.copy(notice = f.error.notice()) } }
            }
        }

        fun onNoticeShown() = local.update { it.copy(notice = null) }

        private companion object {
            const val STOP_TIMEOUT_MILLIS = 5_000L
            const val TEXT = "text"
        }
    }
