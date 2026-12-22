package com.hypergrapher.flove.feature.memories

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.v2.createComposeRule
import com.hypergrapher.flove.core.designsystem.FloveTheme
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
            MemoriesContent(state = state, onView = {}, onOpenMemory = {}, onAddMemory = {})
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
}

/** Photos decode in the background; this is how long the tests let them load. */
private const val SETTLE_MILLIS = 1500L
