package com.hypergrapher.flove.feature.memories

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.v2.createComposeRule
import com.hypergrapher.flove.core.data.MemoryUploadProgress
import com.hypergrapher.flove.core.designsystem.FloveTheme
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
import java.util.Locale

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class MemoryDetailScreenshotTest {
    @get:Rule val photosRule = PaintedPhotos()

    @get:Rule val rule = createComposeRule()

    private fun state(
        memory: com.hypergrapher.flove.core.model.memories.Memory,
        uploading: MemoryUploadProgress? = null,
    ) = MemoryDetailState(
        memory = memory,
        myId = "me",
        myName = "Burak",
        partnerId = "partner",
        partnerName = "Deniz",
        urls = memory.photos.flatMap { listOf(it.path, it.smallPath) }.associateWith { MemoryFixtures.PHOTO },
        uploading = uploading,
    )

    private fun shoot(
        name: String,
        device: FloveDevice,
        locale: FloveLocale,
        state: MemoryDetailState,
        book: SongBook = SongBook(),
    ) = rule.captureScreen(name, device, locale, settleMillis = SETTLE_MILLIS) {
        CompositionLocalProvider(LocalSongBook provides book) {
            Box(Modifier.fillMaxSize().background(FloveTheme.colors.bg)) {
                MemoryDetailContent(
                    state = state,
                    locale = if (locale == FloveLocale.De) Locale.GERMANY else Locale.US,
                    onBack = {},
                    onMore = {},
                    onOpenPhoto = {},
                    onWriteSide = {},
                    onAskPartner = {},
                )
            }
        }
    }

    @Test fun bothSides_modern_en() =
        shoot("MemoryDetail_BothSides", FloveDevice.Modern, FloveLocale.En, state(MemoryFixtures.both))

    @Test fun bothSides_small_de() =
        shoot("MemoryDetail_BothSides", FloveDevice.Small, FloveLocale.De, state(MemoryFixtures.both))

    @Test fun mySideMissing_modern_en() =
        shoot(
            "MemoryDetail_MySideMissing",
            FloveDevice.Modern,
            FloveLocale.En,
            state(MemoryFixtures.partnerWrote, MemoryUploadProgress(done = 2, total = 3)),
        )

    @Test fun mySideMissing_small_de() =
        shoot("MemoryDetail_MySideMissing", FloveDevice.Small, FloveLocale.De, state(MemoryFixtures.partnerWrote))

    @Test fun partnerSideMissing_small_en() =
        shoot("MemoryDetail_PartnerSideMissing", FloveDevice.Small, FloveLocale.En, state(MemoryFixtures.mineOnly))

    private val kitchen = testSong("kitchen", "Blue Kitchen", "Otis Varga")
    private val book = SongBook(mapOf(kitchen.id to kitchen))
    private val withSong = state(MemoryFixtures.both.copy(songId = kitchen.id))

    @Test fun song_modern_en() = shoot("MemoryDetail_Song", FloveDevice.Modern, FloveLocale.En, withSong, book)

    @Test fun song_small_de() = shoot("MemoryDetail_Song", FloveDevice.Small, FloveLocale.De, withSong, book)
}

/** Photos decode in the background; this is how long the tests let them load. */
private const val SETTLE_MILLIS = 1500L
