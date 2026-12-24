@file:Suppress("MagicNumber")

package com.hypergrapher.flove.feature.games

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.v2.createComposeRule
import com.hypergrapher.flove.core.designsystem.FloveTheme
import com.hypergrapher.flove.core.model.games.GameAnswer
import com.hypergrapher.flove.core.model.games.GameRound
import com.hypergrapher.flove.core.model.games.RoundPrompt
import com.hypergrapher.flove.core.testing.GameFixtures
import com.hypergrapher.flove.core.testing.film.FilmGames
import com.hypergrapher.flove.core.testing.film.FilmPhotos
import com.hypergrapher.flove.core.testing.film.FilmScript
import com.hypergrapher.flove.core.testing.film.film
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

private const val PICK_SHOWN = 420L

/** A round that answers like the app does, without a server behind it. */
@Composable
private fun Playable(
    start: GameRound,
    from: RoundPlace,
) {
    var round by remember { mutableStateOf(start) }
    var place by remember { mutableStateOf(from) }
    val scope = rememberCoroutineScope()

    fun change(
        id: String,
        to: (RoundPrompt) -> RoundPrompt,
    ) {
        round = round.copy(body = round.body.copy(prompts = round.prompts.map { if (it.id == id) to(it) else it }))
    }
    Box(Modifier.fillMaxSize().background(FloveTheme.colors.bg)) {
        RoundContent(
            RoundUiState(
                round,
                RoundPages.page(round, place),
                FilmGames.people,
                GameFixtures.playing,
                seen = place.seen,
            ),
            RoundActions(
                onAnswer = { value, goOn ->
                    val page = RoundPages.page(round, place) as RoundPage.Play
                    change(round.prompts[page.index].id) { it.copy(mine = it.mine + (page.role to GameAnswer(value))) }
                    if (goOn) {
                        scope.launch {
                            delay(PICK_SHOWN)
                            place = RoundPages.afterAnswer(round, place, false)
                        }
                    }
                },
                onNext = { place = RoundPages.afterAnswer(round, place, false) },
                onFinish = {
                    round = round.copy(card = round.card.copy(myFinishedAt = FilmGames.now, myDone = round.card.size))
                },
                onFlip = { place = place.copy(seen = place.seen + it) },
                onNextCard = { place = RoundPages.nextReveal(round, place) },
                onReact = { id, key -> change(id) { it.copy(myReaction = key) } },
            ),
        )
    }
}

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
abstract class GamesTakes {
    @get:Rule(order = 0)
    val photos = FilmPhotos()

    @get:Rule(order = 1)
    val rule = createComposeRule()

    protected fun take(
        name: String,
        round: GameRound,
        place: RoundPlace,
        settle: Long = 1_500,
        script: FilmScript.() -> Unit,
    ) = rule.film(name, settleMillis = settle, content = { Playable(round, place) }, script = script)
}

class GamesFilmA : GamesTakes() {
    @Test fun guess() =
        take("s06_guess", FilmGames.inPlay(FilmGames.knowMe, 1), RoundPlace(index = 1, role = "guess")) {
            trackText("prompt", "a kitchen appliance")
            trackText("tile", "The blender")
            trackText("next", "Next")
            wait(700)
            tap(text("The blender"), y = 0.45f, press = 112)
            wait(900)
            tap(text("Next"))
            wait(700)
        }

    @Test fun flip() =
        take("s13_flip", FilmGames.knowMe, RoundPlace(revealAt = 1, revealing = true, seen = setOf("k1"))) {
            trackText("card", "a kitchen appliance")
            trackText("verdict", "Now you know")
            trackText("answer", "The coffee machine")
            wait(600)
            tap(text("a kitchen appliance"), press = 112)
            wait(3_600)
        }
}
