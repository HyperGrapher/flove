package com.hypergrapher.flove.core.map

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.hypergrapher.flove.core.model.location.GeoMath
import com.hypergrapher.flove.core.model.location.GeoPoint
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** M20: the bundled map style and the sums behind the map. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class MapStyleTest {
    private val text =
        ApplicationProvider
            .getApplicationContext<Context>()
            .resources
            .openRawResource(R.raw.map_style_dark)
            .bufferedReader()
            .readText()
    private val style: JsonElement = Json.parseToJsonElement(text)

    @Test
    fun theStyleAsksOnlyTheMapServerWeChose() {
        val hosts = Regex("https?://([^/\"]+)").findAll(text).map { it.groupValues[1] }.toSet()
        // openmaptiles.org and openstreetmap.org are only links in the credits
        assertEquals(setOf("tiles.openfreemap.org"), hosts - CREDITS)
    }

    @Test
    fun everyLayerHasItsSource() {
        val sources =
            style.jsonObject
                .getValue("sources")
                .jsonObject.keys
        val layers = style.jsonObject.getValue("layers").jsonArray
        assertTrue(layers.size > 10)
        layers.mapNotNull { it.jsonObject["source"]?.jsonPrimitive?.content }.forEach {
            assertTrue(it, it in sources)
        }
    }

    @Test
    fun theZoomForAWidthShowsThatWidth() {
        val zoom = MapScale.zoomFor(1000.0, 100.0, LAT)
        assertEquals(10.0, MapScale.metresPerDp(LAT, zoom), 0.01)
        assertTrue(MapScale.metresPerDp(LAT, zoom + 1) < 10.0)
    }

    @Test
    fun theTrailRunsFromMeToMyPartnerInEvenDots() {
        val a = GeoPoint(52.48, 13.38)
        val b = GeoPoint(52.52, 13.42)
        val steps = Trail.dots(a, b, 300.0).zipWithNext { x, y -> GeoMath.metres(x, y) }
        assertTrue(steps.size > 5)
        assertTrue("even", steps.max() - steps.min() < steps.average())
        assertTrue("never longer than the way", steps.sum() < GeoMath.metres(a, b) * 1.3)
    }

    private companion object {
        const val LAT = 52.5
        val CREDITS = setOf("openmaptiles.org", "www.openmaptiles.org", "www.openstreetmap.org", "openfreemap.org")
    }
}
