package com.hypergrapher.flove.feature.memories

import androidx.compose.ui.test.junit4.v2.createComposeRule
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
class MemoryPhotosScreenshotTest {
    @get:Rule val photosRule = PaintedPhotos()

    @get:Rule val rule = createComposeRule()

    private val photos = MemoryFixtures.both.photos

    private fun shoot(
        name: String,
        device: FloveDevice,
        locale: FloveLocale,
    ) = rule.captureScreen(name, device, locale, settleMillis = SETTLE_MILLIS) {
        MemoryPhotosContent(
            photos = photos,
            urls = photos.map { photo -> photo.path to MemoryFixtures.PHOTO }.toMap(),
            startIndex = 1,
            onBack = {},
        )
    }

    @Test fun viewer_modern_en() = shoot("MemoryPhotos_Viewer", FloveDevice.Modern, FloveLocale.En)

    @Test fun viewer_small_de() = shoot("MemoryPhotos_Viewer", FloveDevice.Small, FloveLocale.De)
}

private const val SETTLE_MILLIS = 1500L
