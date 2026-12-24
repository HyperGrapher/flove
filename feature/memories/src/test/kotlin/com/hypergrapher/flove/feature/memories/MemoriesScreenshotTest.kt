package com.hypergrapher.flove.feature.memories

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.v2.createComposeRule
import com.hypergrapher.flove.core.designsystem.FloveTheme
import com.hypergrapher.flove.core.map.FloveMapState
import com.hypergrapher.flove.core.map.LocalMapSurface
import com.hypergrapher.flove.core.map.MapSketch
import com.hypergrapher.flove.core.model.location.GeoPoint
import com.hypergrapher.flove.core.model.memories.Memory
import com.hypergrapher.flove.core.model.memories.smallPhotoPath
import com.hypergrapher.flove.core.testing.FloveDevice
import com.hypergrapher.flove.core.testing.FloveLocale
import com.hypergrapher.flove.core.testing.captureScreen
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class MemoriesScreenshotTest {
    @get:Rule val photosRule = PaintedPhotos()

    @get:Rule val rule = createComposeRule()

    private fun state(
        memories: List<com.hypergrapher.flove.core.model.memories.Memory>?,
        view: MemoriesView = MemoriesView.Timeline,
        onThisDay: Boolean = true,
    ) = MemoriesUiState(
        memories = memories,
        onThisDay = if (onThisDay) MemoryFixtures.onThisDay else null,
        myId = "me",
        myName = "Burak",
        partnerId = "partner",
        partnerName = "Deniz",
        urls =
            buildMap {
                (
                    MemoryFixtures.timeline.flatMap { it.photos }.map { it.smallPath } +
                        smallPhotoPath(MemoryFixtures.onThisDay.coverPath.orEmpty())
                ).forEach { path -> put(path, MemoryFixtures.PHOTO) }
            },
        view = view,
    )

    private fun shoot(
        name: String,
        device: FloveDevice,
        locale: FloveLocale,
        state: MemoriesUiState,
    ) = rule.captureScreen(name, device, locale, settleMillis = SETTLE_MILLIS) {
        Box(Modifier.fillMaxSize().background(FloveTheme.colors.bg)) {
            MemoriesContent(state = state, onView = {}, onOpenMemory = {}, onAddMemory = {}, onOpenPremium = {})
        }
    }

    @Test fun timeline_modern_en() =
        shoot("Memories_Timeline", FloveDevice.Modern, FloveLocale.En, state(MemoryFixtures.timeline))

    @Test fun timeline_small_de() =
        shoot("Memories_Timeline", FloveDevice.Small, FloveLocale.De, state(MemoryFixtures.timeline))

    @Test fun grid_modern_en() =
        shoot("Memories_Grid", FloveDevice.Modern, FloveLocale.En, state(MemoryFixtures.timeline, MemoriesView.Grid))

    @Test fun grid_small_de() =
        shoot("Memories_Grid", FloveDevice.Small, FloveLocale.De, state(MemoryFixtures.timeline, MemoriesView.Grid))

    @Test fun empty_modern_en() =
        shoot("Memories_Empty", FloveDevice.Modern, FloveLocale.En, state(emptyList(), onThisDay = false))

    @Test fun empty_small_de() =
        shoot("Memories_Empty", FloveDevice.Small, FloveLocale.De, state(emptyList(), onThisDay = false))

    private fun map(
        name: String,
        device: FloveDevice,
        locale: FloveLocale,
        memories: List<Memory>,
        tap: Boolean = false,
    ) = rule.captureScreen(name, device, locale, settleMillis = SETTLE_MILLIS) {
        CompositionLocalProvider(
            LocalMapSurface provides { s, c, i, onTap, m ->
                MapSketch(s, c, i, m)
                if (tap) LaunchedEffect(c.photos.size) { if (c.photos.size > 1) onTap(c.photos.first().id) }
            },
        ) {
            Box(Modifier.fillMaxSize().background(FloveTheme.colors.bg)) {
                MemoriesContent(state(memories, MemoriesView.Places).copy(premium = true), {}, {}, {}, {})
            }
        }
    }

    @Test fun places_modern_en() =
        map("Memories_Places", FloveDevice.Modern, FloveLocale.En, MemoryFixtures.placed, tap = true)

    @Test fun places_small_de() =
        map(
            "Memories_Places",
            FloveDevice.Small,
            FloveLocale.De,
            MemoryFixtures.placed,
            tap = true,
        )

    @Test fun placesEmpty_small_de() =
        map(
            "Memories_PlacesEmpty",
            FloveDevice.Small,
            FloveLocale.De,
            MemoryFixtures.timeline,
        )

    @Test fun placesLocked_modern_en() = locked(FloveDevice.Modern, FloveLocale.En)

    @Test fun placesLocked_small_de() = locked(FloveDevice.Small, FloveLocale.De)

    private fun locked(
        device: FloveDevice,
        locale: FloveLocale,
    ) = shoot("Memories_PlacesLocked", device, locale, state(MemoryFixtures.placed, MemoriesView.Places))

    @Test fun spotPicker_modern_en() = picker(FloveDevice.Modern, FloveLocale.En)

    @Test fun spotPicker_small_de() = picker(FloveDevice.Small, FloveLocale.De)

    private fun picker(
        device: FloveDevice,
        locale: FloveLocale,
    ) = rule.captureScreen("Memories_SpotPicker", device, locale) {
        CompositionLocalProvider(LocalMapSurface provides { s, c, i, _, m -> MapSketch(s, c, i, m) }) {
            val start = remember { FloveMapState(GeoPoint(52.489, 13.395), FloveMapState.NEAR) }
            SpotPickerContent(start, locating = false, {}, {}, {})
        }
    }
}

/** Photos decode in the background; this is how long the tests let them load. */
private const val SETTLE_MILLIS = 1500L
