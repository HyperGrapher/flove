package com.hypergrapher.flove.feature.questions

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.hypergrapher.flove.core.common.Clock
import com.hypergrapher.flove.core.common.FloveError
import com.hypergrapher.flove.core.common.Outcome
import com.hypergrapher.flove.core.data.CoupleRepository
import com.hypergrapher.flove.core.data.ProfileRepository
import com.hypergrapher.flove.core.data.QuestionsRepository
import com.hypergrapher.flove.core.data.SignedUrls
import com.hypergrapher.flove.core.model.AvatarLink
import com.hypergrapher.flove.core.model.DailyItem
import com.hypergrapher.flove.core.model.DailySet
import com.hypergrapher.flove.core.model.Profile
import com.hypergrapher.flove.core.model.QuestionKind
import com.hypergrapher.flove.core.model.feed.CoupleDay
import com.hypergrapher.flove.core.model.feed.DayRule
import com.hypergrapher.flove.core.model.firstOpenPosition
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.temporal.ChronoField
import javax.inject.Inject

/** What the person typed or picked, per question item, until it is submitted. */
data class QuestionDrafts(
    val choices: Map<String, Int> = emptyMap(),
    val texts: Map<String, String> = emptyMap(),
) {
    /** A draft can be submitted when a choice is picked (choice kinds) or text is typed (write). */
    fun canSubmit(item: DailyItem): Boolean =
        if (item.kind == QuestionKind.Write) {
            texts[item.itemId].orEmpty().isNotBlank()
        } else {
            choices[item.itemId] != null
        }
}

data class QuestionsUiState(
    val set: DailySet? = null,
    val myName: String = "",
    val partnerName: String = "",
    val myAvatar: AvatarLink? = null,
    val partnerAvatar: AvatarLink? = null,
    /** When the next set comes: minutes after midnight in the couple's zone (review M17 L1). */
    val dayStartMinutes: Int = 0,
    val loading: Boolean = true,
    /** Why today's questions could not be loaded; null while they load or when they are there (review M19 L7). */
    val loadError: FloveError? = null,
    /** The card that is open for editing: the person's pick, else the first question not answered yet. */
    val expanded: Int? = null,
    val drafts: QuestionDrafts = QuestionDrafts(),
    val submitting: Set<String> = emptySet(),
    val errors: Map<String, FloveError> = emptyMap(),
) {
    val total: Int get() = set?.items?.size ?: 0
    val loadFailed: Boolean get() = loadError != null
    val myCount: Int get() = set?.items?.count { it.mine } ?: 0
    val partnerCount: Int get() = set?.items?.count { it.theirs } ?: 0
}

private data class Local(
    val loading: Boolean = true,
    val failed: FloveError? = null,
    val picked: Int? = null,
    val drafts: QuestionDrafts = QuestionDrafts(),
    val submitting: Set<String> = emptySet(),
    val errors: Map<String, FloveError> = emptyMap(),
)

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class QuestionsViewModel
    @Inject
    constructor(
        private val questions: QuestionsRepository,
        profiles: ProfileRepository,
        couples: CoupleRepository,
        private val signedUrls: SignedUrls,
        private val clock: Clock,
    ) : ViewModel() {
        private val local = MutableStateFlow(Local())

        // the page never waits for a photo: the initial stands in until its link is there
        private fun avatar(profile: Flow<Profile?>): Flow<AvatarLink?> =
            profile
                .map { it?.avatarPath }
                .distinctUntilChanged()
                .flatMapLatest { path -> flow { emit(signedUrls.link(path)) } }
                .onStart { emit(null) }

        private val people: Flow<QuestionsUiState> =
            combine(
                profiles.observeMe(),
                profiles.observePartner(),
                avatar(profiles.observeMe()),
                avatar(profiles.observePartner()),
            ) { me, partner, myAvatar, partnerAvatar ->
                QuestionsUiState(
                    myName = me?.displayName.orEmpty(),
                    partnerName = partner?.displayName.orEmpty(),
                    myAvatar = myAvatar,
                    partnerAvatar = partnerAvatar,
                )
            }

        val state: StateFlow<QuestionsUiState> =
            combine(
                questions.observeToday(),
                people,
                couples.observe(),
                local,
            ) { set, people, couple, local ->
                people.copy(
                    set = set,
                    dayStartMinutes = couple?.couple?.dayRule?.let(::nextSetMinutes) ?: 0,
                    loading = local.loading && set == null,
                    loadError = local.failed.takeIf { set == null },
                    expanded = local.picked ?: set?.items?.firstOpenPosition(),
                    drafts = local.drafts,
                    submitting = local.submitting,
                    errors = local.errors,
                )
            }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), QuestionsUiState())

        init {
            refresh()
            // When the couple day ends while the screen is open, the new set is fetched by itself.
            viewModelScope.launch { questions.keepFresh(clock) }
        }

        /** The header's time: while a day start waits, the next set does not come at the old or only at the new one. */
        private fun nextSetMinutes(rule: DayRule): Int {
            val next = CoupleDay.nextStart(clock.now(), rule)
            val zone = rule.pending?.takeIf { !next.isBefore(it.from) }?.zone ?: rule.zone
            return next.atZone(zone).get(ChronoField.MINUTE_OF_DAY)
        }

        fun refresh() {
            local.update { it.copy(loading = true, failed = null) }
            viewModelScope.launch {
                val result = questions.refreshToday()
                local.update { it.copy(loading = false, failed = (result as? Outcome.Failure)?.error) }
            }
        }

        fun onExpand(position: Int) = local.update { it.copy(picked = position) }

        fun onChoice(
            itemId: String,
            index: Int,
        ) = local.update { it.copy(drafts = it.drafts.copy(choices = it.drafts.choices + (itemId to index))) }

        fun onText(
            itemId: String,
            text: String,
        ) = local.update { it.copy(drafts = it.drafts.copy(texts = it.drafts.texts + (itemId to text))) }

        fun onSubmit(item: DailyItem) {
            val drafts = local.value.drafts
            if (!drafts.canSubmit(item) || item.itemId in local.value.submitting) return
            local.update { it.copy(submitting = it.submitting + item.itemId, errors = it.errors - item.itemId) }
            viewModelScope.launch {
                val choice = if (item.kind.isChoice) drafts.choices[item.itemId] else null
                val text = if (item.kind == QuestionKind.Write) drafts.texts[item.itemId]?.trim() else null
                val result = questions.submit(item, choice, text)
                local.update { current ->
                    when (result) {
                        // the next unanswered card opens by itself
                        is Outcome.Success -> {
                            current.copy(submitting = current.submitting - item.itemId, picked = null)
                        }

                        is Outcome.Failure -> {
                            current.copy(
                                submitting = current.submitting - item.itemId,
                                picked = item.position,
                                errors = current.errors + (item.itemId to result.error),
                            )
                        }
                    }
                }
            }
        }

        private companion object {
            const val STOP_TIMEOUT_MS = 5_000L
        }
    }
