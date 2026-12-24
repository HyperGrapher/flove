@file:Suppress("MagicNumber")

package com.hypergrapher.flove.feature.location

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.junit4.v2.createComposeRule
import com.hypergrapher.flove.core.location.LocationAccess
import com.hypergrapher.flove.core.location.LocationPermission
import com.hypergrapher.flove.core.map.LocalMapSurface
import com.hypergrapher.flove.core.model.location.GeoPoint
import com.hypergrapher.flove.core.model.location.LocationSide
import com.hypergrapher.flove.core.model.location.LocationState
import com.hypergrapher.flove.core.model.location.ShareMode
import com.hypergrapher.flove.core.model.location.SharedPosition
import com.hypergrapher.flove.core.testing.film.FilmGames
import com.hypergrapher.flove.core.testing.film.FilmPass
import com.hypergrapher.flove.core.testing.film.FilmPhotos
import com.hypergrapher.flove.core.testing.film.film
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.Duration

/** The map page without its map: the black and the white pass tell the film what lies on top of it. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class MapFilm {
    @get:Rule(order = 0)
    val photos = FilmPhotos()

    @get:Rule(order = 1)
    val rule = createComposeRule()

    private val now = FilmGames.now
    private val here = GeoPoint(37.0350, 35.3000)
    private val there = GeoPoint(52.5560, 13.7700)

    private fun state(
        trip: Boolean,
        way: Float,
    ) = MapUiState(
        true,
        LocationState(
            active = true,
            me =
                LocationSide(
                    true,
                    mode = if (trip) ShareMode.OnMyWay else ShareMode.Always,
                    modeAfter = ShareMode.Always.takeIf { trip },
                    tripUntil = (now + Duration.ofMinutes(95)).takeIf { trip },
                    askedAt = now - Duration.ofHours(2),
                    position =
                        SharedPosition(
                            here.lat + (there.lat - here.lat) * way,
                            here.lng + (there.lng - here.lng) * way,
                            12,
                            81,
                            now,
                        ),
                ),
            partner =
                LocationSide(
                    true,
                    mode = ShareMode.Always,
                    position = SharedPosition(there.lat, there.lng, 15, 64, now - Duration.ofSeconds(20)),
                ),
        ),
        FilmGames.people,
        LocationPermission(LocationAccess.Precise, always = true),
        now,
    )

    @Test fun trip() =
        rule.film(
            "s24_map",
            content = {
                var trip by remember { mutableStateOf(false) }
                var way by remember { mutableStateOf(0f) }
                LaunchedEffect(trip) {
                    if (!trip) return@LaunchedEffect
                    val start = withFrameMillis { it }
                    while (way < 1f) {
                        withFrameMillis {
                            val t = ((it - start - 700) / 4_200f).coerceIn(0f, 1f)
                            way = t * t * (3 - 2 * t)
                        }
                    }
                }
                val ground = if (FilmPass.current == FilmPass.White) Color.White else Color.Black
                CompositionLocalProvider(
                    LocalMapSurface provides { _, _, _, _, m -> Box(m.fillMaxSize().background(ground)) },
                ) { MapScreenContent(state(trip, way), MapActions(onTrip = { trip = it })) }
            },
        ) {
            trackText("apart", "km")
            hold(1_600)
            tap(text("On my way"), press = 112)
            hold(6_400)
        }
}
