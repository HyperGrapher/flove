package com.hypergrapher.flove.feature.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.hypergrapher.flove.core.common.Clock
import com.hypergrapher.flove.core.common.FloveError
import com.hypergrapher.flove.core.common.Outcome
import com.hypergrapher.flove.core.data.CoupleRepository
import com.hypergrapher.flove.core.data.GamesLive
import com.hypergrapher.flove.core.data.MemoriesRepository
import com.hypergrapher.flove.core.data.PairingCelebration
import com.hypergrapher.flove.core.data.ProfileRepository
import com.hypergrapher.flove.core.data.QuestionsRepository
import com.hypergrapher.flove.core.data.RitualsRepository
import com.hypergrapher.flove.core.data.SignedUrls
import com.hypergrapher.flove.core.data.SpotifyAccountRepository
import com.hypergrapher.flove.core.data.StreakRepository
import com.hypergrapher.flove.core.model.AvatarLink
import com.hypergrapher.flove.core.model.HandCard
import com.hypergrapher.flove.core.model.TodayCardState
import com.hypergrapher.flove.core.model.feed.CoupleDay
import com.hypergrapher.flove.core.model.memories.OnThisDayMemory
import com.hypergrapher.flove.core.model.memories.smallPhotoPath
import com.hypergrapher.flove.core.model.millisUntil
import com.hypergrapher.flove.core.model.rituals.FeelingsState
import com.hypergrapher.flove.core.model.rituals.NudgeRefusal
import com.hypergrapher.flove.core.model.rituals.TonightState
import com.hypergrapher.flove.core.model.todayCardState
import com.hypergrapher.flove.core.notifications.PendingOpen
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import javax.inject.Inject

/** Home's "Today's questions" card; null while nothing was fetched yet. */
data class TodayCardUi(
    val state: TodayCardState,
    val myCount: Int,
    val partnerCount: Int,
    val total: Int,
    /** The questions as cards of the hand, in order. */
    val cards: List<HandCard> = emptyList(),
    /** Both answered and I have opened the answers on this phone. */
    val answersSeen: Boolean = false,
)

data class HomeUiState(
    val myName: String = "",
    val partnerName: String = "",
    val myAvatar: AvatarLink? = null,
    val partnerAvatar: AvatarLink? = null,
    val togetherSince: LocalDate? = null,
    val daysTogether: Long? = null,
    val today: TodayCardUi? = null,
    /** Tonight's state for the couple; null until the first fetch. */
    val tonight: TonightState? = null,
    /** Nudges I sent today (couple day), for the "Thinking of you" row. */
    val nudgesToday: Int = 0,
    /** What each of us shares right now (expired feelings are already gone). */
    val feelings: FeelingsState = FeelingsState(),
    /** The shared streak's current count for the hero's flame; null until the streak was fetched. */
    val streakCurrent: Int? = null,
    /** A memory from this day in an earlier year (M11); the card is absent when there is none. */
    val onThisDay: OnThisDayMemory? = null,
    /** The signed URL of its cover, once it is known. */
    val onThisDayPhoto: String? = null,
    /** My partner has Flove open right now (Home, Explore or a round, D-231). */
    val partnerHere: Boolean = false,
    /** They listen to something in Spotify and show it (M21F). */
    val partnerListening: Boolean = false,
    /** The hour on this phone, for the greeting and for what comes next. */
    val hour: Int = 12,
    /** Whether the evening of the couple's day runs ([eveningRuns]); null goes by the [hour] alone. */
    val evening: Boolean? = null,
)

/** What the hero needs to know of the time. */
private data class HourUi(
    val hour: Int,
    val evening: Boolean,
)

/** What "Ask how they are" came back as: asked, too soon after the last ask (once an hour), or failed. */
enum class AskFeedback { Asked, TooSoon, Failed }

/** What a nudge came back as, for the toast and the haptic (the server's `LIMIT_REACHED` kinds). */
enum class NudgeFeedback { Sent, TooSoon, DailyLimit, Failed }

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
@Suppress("LongParameterList") // Home shows something of everything
class HomeViewModel
    @Inject
    constructor(
        profiles: ProfileRepository,
        private val couples: CoupleRepository,
        private val celebration: PairingCelebration,
        private val signedUrls: SignedUrls,
        private val questions: QuestionsRepository,
        private val clock: Clock,
        private val rituals: RitualsRepository,
        private val pendingOpen: PendingOpen,
        private val streak: StreakRepository,
        private val memories: MemoriesRepository,
        private val live: GamesLive,
        accounts: SpotifyAccountRepository,
    ) : ViewModel() {
        /** Avatar links change when a path changes; the signed URL is looked up (and cached) per path. */
        private fun avatars(path: kotlinx.coroutines.flow.Flow<String?>) =
            path.distinctUntilChanged().flatMapLatest { p -> flow { emit(signedUrls.link(p)) } }

        private val base =
            combine(
                profiles.observeMe(),
                profiles.observePartner(),
                couples.observe(),
                avatars(profiles.observeMe().map { it?.avatarPath }),
                avatars(profiles.observePartner().map { it?.avatarPath }),
            ) { me, partner, couple, myAvatar, partnerAvatar ->
                HomeUiState(
                    myName = me?.displayName.orEmpty(),
                    partnerName = partner?.displayName.orEmpty(),
                    myAvatar = myAvatar,
                    partnerAvatar = partnerAvatar,
                    togetherSince = couple?.couple?.togetherSince,
                    // review M10 L3: the couple day (as the Us tab counts it); the rollover refresh below re-reads it
                    daysTogether = couple?.couple?.let { daysTogether(it, clock.now()) },
                )
            }

        private val onThisDayCard: Flow<Pair<OnThisDayMemory?, String?>> =
            memories.onThisDay
                .map { it.firstOrNull() }
                .distinctUntilChanged()
                .map { memory -> memory to memory?.coverPath?.let { signedUrls.memoryPhoto(smallPhotoPath(it)) } }

        private val withStreak =
            combine(
                base,
                streak.streak,
                onThisDayCard,
                live.partnerHere,
                accounts.partnerNow.map { it?.shows(clock.now()) == true }.distinctUntilChanged(),
            ) { head, streakState, (memory, photo), here, listening ->
                head.copy(
                    streakCurrent = streakState?.current,
                    onThisDay = memory,
                    onThisDayPhoto = photo,
                    partnerHere = here,
                    partnerListening = listening,
                )
            }

        /** Today's set, and whether I have opened its answers. */
        private val todaysSet =
            combine(questions.observeToday(), questions.openedAnswers) { set, opened ->
                set to (set != null && set.id == opened)
            }

        /**
         * Review design polish L2: the time, now and then at every full hour and when the couple's day starts, so a
         * Home that stays open greets and suggests for the hour it is.
         */
        private val hours: Flow<HourUi> =
            couples
                .observe()
                .map { it?.couple?.dayRule }
                .distinctUntilChanged()
                .flatMapLatest { rule ->
                    flow {
                        while (true) {
                            val now = clock.now()
                            val local = now.atZone(ZoneId.systemDefault())
                            emit(HourUi(local.hour, eveningRuns(now, local.zone, rule)))
                            val hour = local.truncatedTo(ChronoUnit.HOURS).plusHours(1).toInstant()
                            val next = rule?.let { minOf(hour, CoupleDay.nextStart(now, it)) } ?: hour
                            delay(millisUntil(next, now) + ROLLOVER_GRACE_MS)
                            // a clock that did not move with the delay (a fixed test clock) would spin forever
                            if (clock.now() == now) break
                        }
                    }
                }.distinctUntilChanged()

        private val content =
            combine(
                withStreak,
                todaysSet,
                rituals.tonight,
                rituals.nudgesToday,
                rituals.activeFeelings(clock),
            ) { base, (set, seen), tonight, nudges, feelings ->
                base.copy(
                    today =
                        set?.let {
                            TodayCardUi(
                                it.todayCardState(),
                                it.items.count { item ->
                                    item.mine
                                },
                                it.items.count { item -> item.theirs },
                                it.items.size,
                                it.items.map { item -> HandCard(item.kind, item.mine, item.theirs) },
                                answersSeen = seen,
                            )
                        },
                    tonight = tonight,
                    nudgesToday = nudges,
                    feelings = feelings,
                )
            }

        val state: StateFlow<HomeUiState> =
            combine(content, hours) { ui, time -> ui.copy(hour = time.hour, evening = time.evening) }
                .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), HomeUiState())

        private val feedback = MutableSharedFlow<NudgeFeedback>(extraBufferCapacity = 1)

        /** One item per nudge attempt: the toast and the haptic react to it. */
        val nudgeFeedback: SharedFlow<NudgeFeedback> = feedback.asSharedFlow()

        /** True when a tap on a push or a feed row asked Home to open the feeling sheet. */
        val feelingSheetRequested: StateFlow<Boolean> = pendingOpen.feelingSheetRequested

        fun consumeFeelingSheetRequest() = pendingOpen.consumeFeelingSheet()

        private val askResult = MutableSharedFlow<AskFeedback>(extraBufferCapacity = 1)

        /** One item per "Ask how they are": the toast reacts to it. */
        val askFeedback: SharedFlow<AskFeedback> = askResult.asSharedFlow()

        /** Runs while Home is on screen: my partner sees that I am here, and I see them. */
        suspend fun whileOnScreen(): Nothing = live.stayOnHome()

        /** "Ask how they are": the partner is asked to share a feeling; once an hour. It is not the nudge. */
        fun askFeeling() {
            viewModelScope.launch {
                askResult.emit(
                    when (val result = rituals.askFeeling()) {
                        is Outcome.Success -> {
                            AskFeedback.Asked
                        }

                        is Outcome.Failure -> {
                            if (result.error ==
                                FloveError.LimitReached("ask_pace")
                            ) {
                                AskFeedback.TooSoon
                            } else {
                                AskFeedback.Failed
                            }
                        }
                    },
                )
            }
        }

        /** One tap: the partner's phone buzzes ("is thinking of you"). */
        fun sendNudge() {
            viewModelScope.launch {
                feedback.emit(
                    when (val result = rituals.sendNudge()) {
                        is Outcome.Success -> NudgeFeedback.Sent
                        is Outcome.Failure -> nudgeFailure(result.error)
                    },
                )
            }
        }

        private fun nudgeFailure(error: FloveError): NudgeFeedback =
            when ((error as? FloveError.LimitReached)?.kind?.let(NudgeRefusal::fromKind)) {
                NudgeRefusal.TooSoon -> NudgeFeedback.TooSoon
                NudgeRefusal.DailyLimit -> NudgeFeedback.DailyLimit
                null -> NudgeFeedback.Failed
            }

        private val _burst = MutableStateFlow(0)

        /** Counts up each time we just paired, so the hearts burst once. */
        val burst: StateFlow<Int> = _burst

        init {
            viewModelScope.launch {
                questions.refreshToday()
                questions.keepFresh(clock)
            }
            viewModelScope.launch { keepRitualsFresh() }
            viewModelScope.launch {
                celebration.isPending.collect { pending ->
                    if (pending) {
                        _burst.update { it + 1 }
                        celebration.consume()
                    }
                }
            }
            // a milestone arriving while Home is open bursts the hearts now (the first value is the old one)
            viewModelScope.launch {
                streak.milestoneArrivals.drop(1).collect { celebrateNewMilestone() }
            }
        }

        /** Review M09 M3: Home came to the foreground, so Tonight and the streak are fetched again. */
        fun onStart() {
            viewModelScope.launch {
                memories.refreshOnThisDay()
                rituals.refresh()
                streak.refresh()
                celebrateNewMilestone()
            }
        }

        /** The hearts burst once for each streak milestone this phone has not celebrated yet (M10). */
        private suspend fun celebrateNewMilestone() {
            if (streak.takeMilestoneCelebration()) _burst.update { it + 1 }
        }

        /** Refreshes Tonight when the couple's day changes, so "You both rated" is not shown for yesterday. */
        private suspend fun keepRitualsFresh() {
            couples
                .observe()
                .map { it?.couple?.dayRule }
                .distinctUntilChanged()
                .collectLatest { rule ->
                    if (rule != null) {
                        while (true) {
                            val now = clock.now()
                            val next = CoupleDay.nextStart(now, rule)
                            delay(millisUntil(next, now).coerceAtLeast(MIN_ROLLOVER_WAIT_MS) + ROLLOVER_GRACE_MS)
                            rituals.refresh()
                            // A clock that did not move with the delay (a fixed test clock) would make this loop spin
                            // forever on virtual time and hang the tests; the day has not changed then, so stop.
                            if (clock.now().isBefore(next)) return@collectLatest
                        }
                    }
                }
        }

        private fun daysTogether(
            couple: com.hypergrapher.flove.core.model.Couple,
            now: java.time.Instant,
        ): Long? {
            val since = couple.togetherSince ?: return null
            val today = CoupleDay.today(now, couple.dayRule)
            return ChronoUnit.DAYS.between(since, today).coerceAtLeast(0)
        }

        private companion object {
            const val MIN_ROLLOVER_WAIT_MS = 1_000L
            const val ROLLOVER_GRACE_MS = 1_000L
            const val STOP_TIMEOUT_MS = 5_000L
        }
    }
