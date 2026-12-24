@file:Suppress("MagicNumber")

package com.hypergrapher.flove.feature.explore

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.v2.createComposeRule
import com.hypergrapher.flove.core.designsystem.FloveTheme
import com.hypergrapher.flove.core.model.games.GameStory
import com.hypergrapher.flove.core.testing.GrowFixtures
import com.hypergrapher.flove.core.testing.film.FilmGames
import com.hypergrapher.flove.core.testing.film.FilmPhotos
import com.hypergrapher.flove.core.testing.film.film
import com.hypergrapher.flove.core.ui.games.ExperimentActions
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class LearnedFilm {
    @get:Rule(order = 0)
    val photos = FilmPhotos()

    @get:Rule(order = 1)
    val rule = createComposeRule()

    @Test fun learned() {
        val summary =
            GrowFixtures.learned.copy(
                story = GameStory(rounds = 24, learned = 61, reactions = 212, wishes = 9),
            )
        rule.film(
            "s15_learned",
            settleMillis = 32,
            content = {
                Box(Modifier.fillMaxSize().background(FloveTheme.colors.bg)) {
                    LearnedContent(
                        LearnedUiState(FilmGames.people, summary),
                        ExploreRoutes(),
                        ExperimentActions(),
                        {},
                        {},
                    )
                }
            },
        ) {
            hold(2_600)
            scroll(380f, 1_000)
            hold(500)
            scroll(380f, 1_000)
            hold(700)
        }
    }
}
