package com.hypergrapher.flove.feature.memories

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.v2.createComposeRule
import com.hypergrapher.flove.core.designsystem.FloveTheme
import com.hypergrapher.flove.core.model.memories.MemoryPhoto
import com.hypergrapher.flove.core.model.music.SongChoice
import com.hypergrapher.flove.core.testing.FloveDevice
import com.hypergrapher.flove.core.testing.FloveLocale
import com.hypergrapher.flove.core.testing.captureScreen
import com.hypergrapher.flove.core.testing.testSong
import com.hypergrapher.flove.core.ui.songs.LocalSongBook
import com.hypergrapher.flove.core.ui.songs.SongBook
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class MemoryEditorScreenshotTest {
    @get:Rule val photosRule = PaintedPhotos()

    @get:Rule val rule = createComposeRule()

    private val both = MemoryFixtures.both

    /** Ten photos: what a free account can hold, so the editor shows the limit. */
    private val tenPhotos: List<MemoryPhoto> =
        (0 until 10).map { index ->
            both.photos[index % both.photos.size].copy(
                id = "full-$index",
                path = "couple1/memories/${both.id}/full-$index.webp",
                position = index,
            )
        }

    private fun urls(photos: List<MemoryPhoto>) =
        photos
            .map { photo ->
                photo.path to
                    MemoryFixtures.PHOTO
            }.toMap()

    /** [scrollToEnd] frames what lies below the photo grid: the limit text and my side. */
    private fun shoot(
        name: String,
        device: FloveDevice,
        locale: FloveLocale,
        state: MemoryEditorState,
        scrollToEnd: Boolean = false,
    ) = rule.captureScreen(name, device, locale, scrollToEnd = scrollToEnd, settleMillis = SETTLE_MILLIS) {
        Box(Modifier.fillMaxSize().background(FloveTheme.colors.bg)) {
            MemoryEditorContent(state = state, actions = MemoryEditorActions())
        }
    }

    @Test fun newMemory_modern_en() =
        shoot("MemoryEditor_New", FloveDevice.Modern, FloveLocale.En, MemoryEditorState(date = MemoryFixtures.today))

    @Test fun titleMissing_small_de() =
        shoot(
            "MemoryEditor_TitleMissing",
            FloveDevice.Small,
            FloveLocale.De,
            MemoryEditorState(date = MemoryFixtures.today, titleMissing = true),
        )

    private fun withPhotos(
        photos: List<MemoryPhoto>,
        premium: Boolean = false,
    ) = MemoryEditorState(
        memoryId = both.id,
        title = both.title,
        date = both.happenedOn,
        place = both.placeName.orEmpty(),
        side = "The boat stopped and you jumped in first.",
        existing = photos,
        urls = urls(photos),
        premium = premium,
    )

    @Test fun withPhotos_modern_en() =
        shoot(
            "MemoryEditor_WithPhotos",
            FloveDevice.Modern,
            FloveLocale.En,
            withPhotos(both.photos),
            scrollToEnd = true,
        )

    @Test fun withPhotos_small_de() =
        shoot("MemoryEditor_WithPhotos", FloveDevice.Small, FloveLocale.De, withPhotos(both.photos), scrollToEnd = true)

    @Test fun atLimit_small_de() =
        shoot("MemoryEditor_AtLimit", FloveDevice.Small, FloveLocale.De, withPhotos(tenPhotos), scrollToEnd = true)

    private fun song(
        device: FloveDevice,
        locale: FloveLocale,
    ) = rule.captureScreen("MemoryEditor_Song", device, locale, settleMillis = SETTLE_MILLIS) {
        val kitchen = testSong("kitchen", "Blue Kitchen", "Otis Varga")
        CompositionLocalProvider(LocalSongBook provides SongBook(mapOf(kitchen.id to kitchen))) {
            Box(Modifier.fillMaxSize().background(FloveTheme.colors.bg)) {
                val state = withPhotos(both.photos).copy(song = SongChoice(was = kitchen.id))
                MemoryEditorContent(state = state, actions = MemoryEditorActions())
            }
        }
    }

    @Test fun song_modern_en() = song(FloveDevice.Modern, FloveLocale.En)

    @Test fun song_small_de() = song(FloveDevice.Small, FloveLocale.De)
}

private const val SETTLE_MILLIS = 1500L
