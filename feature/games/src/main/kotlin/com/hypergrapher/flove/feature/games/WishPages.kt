package com.hypergrapher.flove.feature.games

import androidx.compose.animation.core.animateIntAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import com.hypergrapher.flove.core.designsystem.FloveButton
import com.hypergrapher.flove.core.designsystem.FloveButtonSize
import com.hypergrapher.flove.core.designsystem.FloveButtonVariant
import com.hypergrapher.flove.core.designsystem.FloveIcons
import com.hypergrapher.flove.core.designsystem.FloveTheme
import com.hypergrapher.flove.core.designsystem.games.Consent
import com.hypergrapher.flove.core.designsystem.games.ConsentSwiper
import com.hypergrapher.flove.core.designsystem.games.KindNote
import com.hypergrapher.flove.core.designsystem.games.ParticleBurst
import com.hypergrapher.flove.core.designsystem.games.ParticleKind
import com.hypergrapher.flove.core.designsystem.games.ResultHeading
import com.hypergrapher.flove.core.designsystem.games.SharedWish
import com.hypergrapher.flove.core.designsystem.games.TypeMark
import com.hypergrapher.flove.core.designsystem.games.color
import com.hypergrapher.flove.core.designsystem.games.icon
import com.hypergrapher.flove.core.designsystem.optionIcon
import com.hypergrapher.flove.core.designsystem.rememberAnimationsEnabled
import com.hypergrapher.flove.core.model.games.BucketItem
import com.hypergrapher.flove.core.model.games.BucketRules
import com.hypergrapher.flove.core.model.games.BucketWish
import com.hypergrapher.flove.core.model.games.GameRound
import com.hypergrapher.flove.core.model.games.GameType
import com.hypergrapher.flove.core.model.games.GameValue
import com.hypergrapher.flove.core.model.games.RoundPrompt
import com.hypergrapher.flove.core.model.games.RoundRules
import com.hypergrapher.flove.core.ui.games.WishActions
import com.hypergrapher.flove.core.ui.games.faces
import com.hypergrapher.flove.core.ui.games.labelRes
import com.hypergrapher.flove.core.ui.games.partner
import com.hypergrapher.flove.core.ui.games.promptAreaRes

/** One wish to swipe or tap. The line under it stays on every card: only shared yeses are ever shown. */
@Composable
internal fun WishInput(
    prompt: RoundPrompt,
    mine: GameValue?,
    state: RoundUiState,
    actions: RoundActions,
) {
    val prompts = state.round?.prompts.orEmpty()
    ConsentSwiper(
        prompt.body.self,
        promptAreaRes(prompt.area)?.let { stringResource(it) }.orEmpty(),
        optionIcon(prompt.body.icon),
        Consent.fromKey(mine?.consent),
        { actions.onAnswer(GameValue(consent = it.key), true) },
        { stringResource(it.labelRes) },
        GameType.WishList.color,
        enterKey = prompt.id,
        more = prompt.id != prompts.lastOrNull()?.id,
    )
    OnlyShared()
}

@Composable
private fun OnlyShared() {
    KindNote(AnnotatedString(stringResource(R.string.round_wish_only)), FloveIcons.Lock)
}

/** What we both said yes to, all at once. It never says how many were not shared. */
@Composable
internal fun SharedWishesPage(
    round: GameRound,
    state: RoundUiState,
    actions: RoundActions,
) {
    val shared = RoundRules.named(round)
    val animate = rememberAnimationsEnabled()
    RoundFrame(
        round.card.title,
        stringResource(R.string.round_sub_shared),
        actions,
        footer = {
            FloveButton(stringResource(R.string.round_see_results), actions.onNextCard, Modifier.fillMaxWidth())
        },
        centered = true,
    ) {
        if (shared.isEmpty()) {
            TypeMark(GameType.WishList, Modifier.align(Alignment.CenterHorizontally), FloveTheme.sizes.letterEnvelope)
            Centered(stringResource(R.string.round_wish_none), FloveTheme.type.gameTitle, FloveTheme.colors.text)
            Centered(stringResource(R.string.round_wish_none_text), FloveTheme.type.body, FloveTheme.colors.text2)
            return@RoundFrame
        }
        // the number counts up while the wishes fly in, once: not again after a rotation (L7, L8)
        var celebrated by rememberSaveable { mutableStateOf(false) }
        val first = remember { !celebrated }
        var counting by remember { mutableStateOf(!first || !animate) }
        val counted by animateIntAsState(
            if (counting) shared.size else 0,
            tween(if (first && animate) shared.size * WISH_APART else 0),
            label = "shared",
        )
        LaunchedEffect(Unit) {
            counting = true
            celebrated = true
        }
        Centered(
            pluralStringResource(R.plurals.round_wish_title, shared.size, counted),
            FloveTheme.type.gameTitle,
            FloveTheme.colors.text,
        )
        Column(verticalArrangement = Arrangement.spacedBy(FloveTheme.spacing.s3)) {
            shared.forEachIndexed { i, wish ->
                // one burst per shared yes, each as its card lands
                var burst by remember { mutableIntStateOf(0) }
                LaunchedEffect(Unit) { if (first) burst = 1 }
                Box {
                    WishRow(wish, state, i * WISH_STEPS)
                    ParticleBurst(
                        ParticleKind.Hearts,
                        burst,
                        Modifier.matchParentSize(),
                        startDelayMillis = WISHES_LANDED + i * WISH_APART,
                    )
                }
            }
        }
        OnlyShared()
    }
}

private const val WISHES_LANDED = 500L

/** Shared wishes arrive 250 ms apart: four of the card stagger. */
private const val WISH_APART = 250
private const val WISH_STEPS = 4

@Composable
internal fun Centered(
    text: String,
    style: TextStyle,
    color: Color,
) = Text(text, Modifier.fillMaxWidth(), style = style, color = color, textAlign = TextAlign.Center)

@Composable
private fun WishRow(
    wish: RoundPrompt,
    state: RoundUiState,
    index: Int,
    actions: (@Composable () -> Unit)? = null,
) = SharedWish(
    wish.body.self,
    optionIcon(wish.body.icon),
    state.people.faces,
    GameType.WishList.color,
    index = index,
    note = promptAreaRes(wish.area)?.let { stringResource(it) },
    actions = actions,
)

/** Each shared wish with the button that makes it happen. */
@Composable
internal fun WishSections(
    round: GameRound,
    state: RoundUiState,
    actions: RoundActions,
    modifier: Modifier,
) {
    val shared = RoundRules.named(round)
    if (shared.isEmpty()) return
    Section(modifier) {
        ResultHeading(
            FloveIcons.Heart,
            stringResource(R.string.round_sec_wishes),
            FloveTheme.colors.rose,
            note = stringResource(R.string.round_sec_wishes_note),
            count = shared.size,
        )
        shared.forEachIndexed { i, wish ->
            WishRow(wish, state, i) {
                WantActions(BucketWish(wish.body.self, BucketItem.WISH_LIST, wish.key), state, actions)
            }
        }
    }
}

/** "Plan it" and the bucket list for something we both want. */
@Composable
internal fun WantActions(
    wish: BucketWish,
    state: RoundUiState,
    actions: RoundActions,
) = WishActions(
    BucketRules.wishState(state.extras, wish),
    { actions.onPlanWish(wish.title) },
    { actions.onBucket(wish) },
)
