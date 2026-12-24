package com.hypergrapher.flove.core.location

import android.Manifest.permission.ACCESS_BACKGROUND_LOCATION
import android.Manifest.permission.ACCESS_FINE_LOCATION
import android.app.Application
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** Android ends the app when a location service is started that may not run, so it must not be started (D-325). */
@RunWith(RobolectricTestRunner::class)
class SharingServiceTest {
    private val app = ApplicationProvider.getApplicationContext<Application>()

    private fun grant(vararg names: String) = shadowOf(app).grantPermissions(*names)

    @Test
    fun `without the permission nothing is started`() {
        SharingService.start(app)
        assertNull(shadowOf(app).nextStartedService)
    }

    @Test
    @Config(sdk = [34])
    fun `android 14 starts it from the background only with all the time`() {
        grant(ACCESS_FINE_LOCATION)
        assertFalse(SharingService.allowed(app, visible = false))
        grant(ACCESS_BACKGROUND_LOCATION)
        assertTrue(SharingService.allowed(app, visible = false))
    }

    @Test
    @Config(sdk = [34])
    fun `android 14 starts it from the open app`() {
        grant(ACCESS_FINE_LOCATION)
        assertTrue(SharingService.allowed(app, visible = true))
    }

    @Test
    @Config(sdk = [26])
    fun `android 8 starts it from the background too`() {
        grant(ACCESS_FINE_LOCATION)
        SharingService.start(app)
        assertEquals(SharingService::class.java.name, shadowOf(app).nextStartedService.component?.className)
    }
}
