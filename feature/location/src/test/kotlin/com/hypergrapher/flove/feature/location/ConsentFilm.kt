@file:Suppress("MagicNumber")

package com.hypergrapher.flove.feature.location

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.v2.createComposeRule
import com.hypergrapher.flove.core.designsystem.FloveTheme
import com.hypergrapher.flove.core.location.LocationAccess
import com.hypergrapher.flove.core.location.LocationPermission
import com.hypergrapher.flove.core.model.location.LocationSide
import com.hypergrapher.flove.core.model.location.LocationState
import com.hypergrapher.flove.core.testing.film.FilmGames
import com.hypergrapher.flove.core.testing.film.FilmPhotos
import com.hypergrapher.flove.core.testing.film.film
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The second yes that turns location on. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class ConsentFilm {
    @get:Rule(order = 0)
    val photos = FilmPhotos()

    @get:Rule(order = 1)
    val rule = createComposeRule()

    @Test fun consent() =
        rule.film(
            "loc_consent",
            content = {
                var both by remember { mutableStateOf(false) }
                Box(Modifier.fillMaxSize().background(FloveTheme.colors.bg)) {
                    LocationContent(
                        LocationUiState(
                            loaded = true,
                            premium = true,
                            location =
                                LocationState(
                                    active = both,
                                    asked = !both,
                                    me = LocationSide(both, askedAt = FilmGames.now.takeIf { both }),
                                    partner = LocationSide(true),
                                ),
                            people = FilmGames.people,
                            permission = LocationPermission(LocationAccess.Precise, always = true),
                            now = FilmGames.now,
                        ),
                        LocationActions(onYes = { both = true }),
                    )
                }
            },
        ) {
            trackText("title", "would like to share")
            trackText("yes", "Yes, share too")
            trackText("both", "You both said yes")
            hold(1_000)
            tap(text("Yes, share too"), press = 112)
            hold(3_200)
        }
}
