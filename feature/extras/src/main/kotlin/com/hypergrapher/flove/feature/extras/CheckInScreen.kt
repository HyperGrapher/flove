package com.hypergrapher.flove.feature.extras

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextAlign
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.hypergrapher.flove.core.designsystem.FloveBottomSheet
import com.hypergrapher.flove.core.designsystem.FloveButton
import com.hypergrapher.flove.core.designsystem.FloveButtonVariant
import com.hypergrapher.flove.core.designsystem.FloveChip
import com.hypergrapher.flove.core.designsystem.FloveIcons
import com.hypergrapher.flove.core.designsystem.FloveMotion
import com.hypergrapher.flove.core.designsystem.FloveTextArea
import com.hypergrapher.flove.core.designsystem.FloveTheme
import com.hypergrapher.flove.core.designsystem.Scene
import com.hypergrapher.flove.core.designsystem.SceneArt
import com.hypergrapher.flove.core.designsystem.cardIn
import com.hypergrapher.flove.core.designsystem.games.AnsweredFaces
import com.hypergrapher.flove.core.designsystem.games.ArtBackground
import com.hypergrapher.flove.core.designsystem.games.CheckInQuestionCard
import com.hypergrapher.flove.core.designsystem.games.GameReaction
import com.hypergrapher.flove.core.designsystem.games.KindNote
import com.hypergrapher.flove.core.designsystem.games.ParticleBurst
import com.hypergrapher.flove.core.designsystem.games.ParticleKind
import com.hypergrapher.flove.core.designsystem.games.ScaleHearts
import com.hypergrapher.flove.core.designsystem.games.SegmentProgress
import com.hypergrapher.flove.core.designsystem.games.WaitingOrbit
import com.hypergrapher.flove.core.designsystem.icon
import com.hypergrapher.flove.core.model.games.CheckIn
import com.hypergrapher.flove.core.model.games.CheckInCard
import com.hypergrapher.flove.core.model.games.CheckInQuestion
import com.hypergrapher.flove.core.model.games.CheckInValue
import com.hypergrapher.flove.core.ui.games.GameFrame
import com.hypergrapher.flove.core.ui.games.ThreadActions
import com.hypergrapher.flove.core.ui.games.dayText
import com.hypergrapher.flove.core.ui.games.faces
import com.hypergrapher.flove.core.ui.games.partner
import com.hypergrapher.flove.core.ui.games.promptAreaRes
import com.hypergrapher.flove.core.ui.games.weekdayText
import com.hypergrapher.flove.core.ui.games.wishText

/** The taps of the check-in. */
internal class CheckInActions(
    val onBack: () -> Unit = {},
    val onRetry: () -> Unit = {},
    val onStart: () -> Unit = {},
    val onAnswer: (String, CheckInValue?) -> Unit = { _, _ -> },
    val onWords: (String, String) -> Unit = { _, _ -> },
    val onFinish: () -> Unit = {},
    val onSee: () -> Unit = {},
    val onSeen: () -> Unit = {},
    val onReact: (CheckInCard, GameReaction) -> Unit = { _, _ -> },
    val onThread: (String) -> Unit = {},
    val onOneMoreWeek: () -> Unit = {},
    val onLearned: () -> Unit = {},
)

@Composable
internal fun CheckInRoute(
    checkInId: String?,
    cardId: String?,
    routes: ExtrasRoutes,
) {
    val viewModel =
        hiltViewModel<CheckInViewModel, CheckInViewModel.Factory>(key = "checkin-$checkInId") {
            it.create(checkInId, cardId)
        }
    val state by viewModel.state.collectAsStateWithLifecycle()
    WhileOnScreen(viewModel) { viewModel.whileOnScreen() }
    Box(Modifier.fillMaxSize()) {
        CheckInContent(
            state,
            CheckInActions(
                routes.onBack,
                viewModel::onRetry,
                viewModel::onStart,
                viewModel::onAnswer,
                viewModel::onWords,
                viewModel::onFinish,
                viewModel::onSee,
                viewModel::onSeen,
                viewModel::onReact,
                viewModel::onThread,
                viewModel::onOneMoreWeek,
                routes.onLearned,
            ),
        )
        val thread = state.thread
        val card = state.checkIn?.cards?.firstOrNull { it.id == thread?.cardId }
        if (thread != null && card != null) {
            FloveBottomSheet(viewModel::onCloseThread) {
                CheckInThreadSheet(
                    thread,
                    card,
                    state,
                    ThreadActions(viewModel::onMessage, viewModel::onSend, viewModel::loadThread),
                )
            }
        }
        ExtrasToast(state.notice, viewModel::onNoticeShown)
    }
}

@Composable
internal fun CheckInContent(
    state: CheckInUiState,
    actions: CheckInActions,
    modifier: Modifier = Modifier,
) {
    AnimatedContent(
        state.page,
        modifier.fillMaxSize().background(FloveTheme.colors.bg),
        transitionSpec = { fadeIn(tween(FloveMotion.MEDIUM)) togetherWith fadeOut(tween(FloveMotion.MEDIUM / 2)) },
        label = "check-in",
    ) { page ->
        val checkIn = state.checkIn
        when {
            page == CheckInPage.Intro -> {
                IntroPage(state, actions)
            }

            page == CheckInPage.Loading || page == CheckInPage.Failed || checkIn == null -> {
                WithoutContent(
                    stringResource(R.string.checkin_title),
                    page == CheckInPage.Failed,
                    actions.onRetry,
                    actions.onBack,
                )
            }

            page == CheckInPage.Answer -> {
                AnswerPage(checkIn, state, actions)
            }

            page == CheckInPage.Reveal -> {
                RevealPage(checkIn, state, actions)
            }

            else -> {
                WaitPage(checkIn, state, page == CheckInPage.Opened, actions)
            }
        }
    }
}

@Composable
private fun weekLine(checkIn: CheckIn): String = stringResource(R.string.checkin_week, dayText(checkIn.monday))

/** The light of the week behind the quiet pages. */
@Composable
private fun CheckInLight() = ArtBackground("checkin", FloveTheme.colors.mint, Modifier.fillMaxSize())

@Composable
private fun IntroPage(
    state: CheckInUiState,
    actions: CheckInActions,
) {
    val partner = state.people.partner
    val answered = state.checkIn?.partnerDone == true
    CheckInLight()
    GameFrame(
        stringResource(R.string.checkin_title),
        state.checkIn?.let { weekLine(it) } ?: stringResource(R.string.checkin_minutes),
        actions.onBack,
        footer = {
            FloveButton(
                stringResource(R.string.checkin_start),
                actions.onStart,
                Modifier.fillMaxWidth(),
                loading = state.busy,
            )
        },
        centered = true,
        overArt = true,
    ) {
        SceneArt(
            Scene.Calendar,
            Modifier.align(Alignment.CenterHorizontally),
            size = FloveTheme.sizes.sceneEmpty,
        )
        Headline(stringResource(R.string.checkin_intro_title), stringResource(R.string.checkin_intro_text))
        if (answered) {
            Row(
                Modifier.align(Alignment.CenterHorizontally).padding(top = FloveTheme.spacing.s2),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(FloveTheme.spacing.s3),
            ) {
                AnsweredFaces(state.people.faces, mine = false, partner = true, description = "")
                Text(
                    state.checkIn.lateUntil?.let { stringResource(R.string.checkin_late, partner, weekdayText(it)) }
                        ?: stringResource(R.string.checkin_partner_first, partner),
                    style = FloveTheme.type.label,
                    color = FloveTheme.colors.mint,
                )
            }
        }
        if (state.experiment) {
            KindNote(AnnotatedString(stringResource(R.string.checkin_intro_experiment)), FloveIcons.FlaskConical)
        }
    }
}

@Composable
private fun AnswerPage(
    checkIn: CheckIn,
    state: CheckInUiState,
    actions: CheckInActions,
) {
    val cards = checkIn.cards
    val answered = cards.map { it.question.key in state.answers }
    val done = answered.count { it }
    GameFrame(
        stringResource(R.string.checkin_title),
        weekLine(checkIn),
        actions.onBack,
        footer = {
            FloveButton(
                stringResource(R.string.checkin_finish),
                actions.onFinish,
                Modifier.fillMaxWidth(),
                enabled = state.canFinish,
                loading = state.busy,
                leadingIcon = FloveIcons.Check,
            )
            Text(
                stringResource(
                    if (state.canFinish) R.string.checkin_finish_note else R.string.checkin_finish_missing,
                    state.people.partner,
                ),
                Modifier.fillMaxWidth(),
                style = FloveTheme.type.caption,
                color = FloveTheme.colors.text3,
                textAlign = TextAlign.Center,
            )
        },
        top = {
            SegmentProgress(
                answered,
                FloveTheme.colors.mint,
                stringResource(R.string.checkin_cd_progress, done, cards.size),
                Modifier.padding(horizontal = FloveTheme.spacing.screen),
            )
        },
    ) {
        cards.forEachIndexed { i, card ->
            QuestionInput(
                card,
                checkIn,
                state,
                actions,
                Modifier.cardIn(i).shownWhen(state.missing == card.question.key),
            )
        }
    }
}

/** Scrolls to this question when it is the one that still needs an answer. */
@Composable
private fun Modifier.shownWhen(wanted: Boolean): Modifier {
    val place = remember { BringIntoViewRequester() }
    LaunchedEffect(wanted) { if (wanted) place.bringIntoView() }
    return bringIntoViewRequester(place)
}

@Composable
private fun QuestionInput(
    card: CheckInCard,
    checkIn: CheckIn,
    state: CheckInUiState,
    actions: CheckInActions,
    modifier: Modifier,
) {
    val q = card.question
    val partner = state.people.partner
    val value = state.answers[q.key]
    if (q.kind == CheckInQuestion.EXPERIMENT) return ExperimentInput(q, checkIn, value, actions, modifier)
    CheckInQuestionCard(
        promptAreaRes(q.area)?.let { stringResource(it) }.orEmpty(),
        q.self.named(partner),
        modifier,
    ) {
        if (q.kind == CheckInQuestion.HEARTS) {
            val res = LocalResources.current
            ScaleHearts(
                value?.n,
                { actions.onAnswer(q.key, CheckInValue(n = it)) },
                q.low.orEmpty(),
                q.high.orEmpty(),
                { res.getString(R.string.extras_cd_hearts, it, HEARTS) },
            )
        } else {
            // typing must not wait for the round trip through Room, so the field keeps its own text
            var text by rememberSaveable(card.id) { mutableStateOf(value?.text.orEmpty()) }
            FloveTextArea(
                text,
                {
                    text = it
                    actions.onWords(q.key, it)
                },
                stringResource(R.string.checkin_words_label),
                placeholder = q.hint.orEmpty().named(partner),
                maxLength = WORDS_MAX,
            )
        }
    }
}

@Composable
private fun ExperimentInput(
    question: CheckInQuestion,
    checkIn: CheckIn,
    value: CheckInValue?,
    actions: CheckInActions,
    modifier: Modifier,
) = CheckInQuestionCard(
    stringResource(R.string.checkin_experiment),
    question.self,
    modifier,
    color = FloveTheme.colors.violet2,
    icon = FloveIcons.FlaskConical,
) {
    checkIn.experiment?.let {
        Text(wishText(it.title), style = FloveTheme.type.body, color = FloveTheme.colors.text2)
    }
    FlowRow(
        Modifier.padding(top = FloveTheme.spacing.s2),
        horizontalArrangement = Arrangement.spacedBy(FloveTheme.spacing.s2),
        verticalArrangement = Arrangement.spacedBy(FloveTheme.spacing.s2),
    ) {
        listOf(
            CheckInValue.YES to R.string.checkin_tried_yes,
            CheckInValue.NOT_YET to R.string.checkin_tried_not_yet,
            CheckInValue.CHANGE to R.string.checkin_tried_change,
        ).forEach { (key, label) ->
            FloveChip(
                stringResource(label),
                value?.tried == key,
                { actions.onAnswer(question.key, CheckInValue(tried = key)) },
            )
        }
    }
}

/** My part is done: it waits for the other, or it can be opened. */
@Composable
private fun WaitPage(
    checkIn: CheckIn,
    state: CheckInUiState,
    opened: Boolean,
    actions: CheckInActions,
) {
    val partner = state.people.partner
    var burst by rememberSaveable { mutableIntStateOf(0) }
    LaunchedEffect(opened) { if (opened) burst = 1 }
    Box {
        CheckInLight()
        GameFrame(
            stringResource(R.string.checkin_title),
            weekLine(checkIn),
            actions.onBack,
            footer = {
                if (opened) {
                    FloveButton(
                        stringResource(R.string.checkin_see),
                        actions.onSee,
                        Modifier.fillMaxWidth(),
                        leadingIcon = FloveIcons.Eye,
                    )
                } else {
                    FloveButton(
                        stringResource(R.string.checkin_back),
                        actions.onBack,
                        Modifier.fillMaxWidth(),
                        variant = FloveButtonVariant.Tonal,
                    )
                }
            },
            centered = true,
            overArt = true,
        ) {
            WaitingOrbit(
                FloveTheme.colors.mint,
                state.people.faces,
                Modifier.align(Alignment.CenterHorizontally),
            ) { SceneArt(Scene.Calendar, size = FloveTheme.sizes.sceneCard) }
            Headline(
                stringResource(if (opened) R.string.checkin_both_title else R.string.checkin_wait_title),
                checkIn.lateUntil?.takeIf { !opened }?.let {
                    stringResource(R.string.checkin_wait_late, partner, weekdayText(it))
                } ?: stringResource(if (opened) R.string.checkin_both_text else R.string.checkin_wait_text, partner),
            )
            if (!opened) {
                KindNote(AnnotatedString(stringResource(R.string.checkin_wait_note)), FloveIcons.Bell)
            }
        }
        ParticleBurst(ParticleKind.Hearts, burst, Modifier.matchParentSize())
    }
}

private const val HEARTS = 5
private const val WORDS_MAX = 500
