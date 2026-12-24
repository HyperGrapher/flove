@file:Suppress("MagicNumber")

package com.hypergrapher.flove.feature.extras

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.junit4.v2.createComposeRule
import com.hypergrapher.flove.core.designsystem.FloveTheme
import com.hypergrapher.flove.core.designsystem.games.Consent
import com.hypergrapher.flove.core.model.games.DateIdeas
import com.hypergrapher.flove.core.testing.ExtrasFixtures
import com.hypergrapher.flove.core.testing.film.FilmGames
import com.hypergrapher.flove.core.testing.film.FilmPhotos
import com.hypergrapher.flove.core.testing.film.film
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Two votes on date ideas; the second is one the partner wants too. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class DatesFilm {
    @get:Rule(order = 0)
    val photos = FilmPhotos()

    @get:Rule(order = 1)
    val rule = createComposeRule()

    @Composable
    private fun Page() {
        val ideas = ExtrasFixtures.ideas
        var state by remember {
            mutableStateOf(
                DateIdeasUiState(
                    FilmGames.people,
                    DateIdeas(listOf(ideas[2], ideas[0], ideas[1], ideas[3]), apart = true, premium = true),
                    matches = ideas.takeLast(2),
                    extras = ExtrasFixtures.full,
                ),
            )
        }
        Box(Modifier.fillMaxSize().background(FloveTheme.colors.bg)) {
            DateIdeasContent(
                state,
                DateIdeasActions(
                    onVote = { vote ->
                        val top = state.top
                        val deck = state.deck
                        if (top != null && deck != null) {
                            val rest = state.copy(deck = deck.copy(ideas = deck.ideas.drop(1)))
                            state =
                                if (vote == Consent.Yes) {
                                    rest.copy(match = top, matches = listOf(top) + rest.matches)
                                } else {
                                    rest
                                }
                        }
                    },
                ),
            )
        }
    }

    @Test fun dates() =
        rule.film("e_dates", content = { Page() }) {
            trackText("idea1", "A museum tour online")
            trackText("idea2", "Movie night in sync")
            trackText("private", "Only what you both say yes to")
            trackText("match", "It's a match")
            hold(800)
            val first = placeOf(text("A museum tour online"), 0.8f)
            drag(first, first + Offset(-860f, 60f), 300) { it * it * (3 - 2 * it) }
            hold(1_400)
            val second = placeOf(text("Movie night in sync"), 0.2f)
            drag(second, second + Offset(860f, 60f), 340) { it * it * (3 - 2 * it) }
            hold(3_600)
        }
}
