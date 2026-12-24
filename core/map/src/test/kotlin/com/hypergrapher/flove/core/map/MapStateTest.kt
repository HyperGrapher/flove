package com.hypergrapher.flove.core.map

import com.hypergrapher.flove.core.model.location.GeoPoint
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** What the map remembers about who moved it, and what it draws again. */
class MapStateTest {
    private val here = GeoPoint(52.5, 13.4)

    @Test
    fun aPickerKnowsItsSpotWhileTheMapStillFliesThere() {
        // M6
        val map = FloveMapState()
        assertFalse(map.byFinger)
        map.moveTo(here)
        map.centre = GeoPoint(51.0, 12.0)
        assertEquals(here, map.spot)
        assertFalse(map.byFinger)
        map.grab()
        assertEquals("a finger took over", GeoPoint(51.0, 12.0), map.spot)
        assertTrue(map.byFinger)
        map.moveTo(here)
        assertFalse(map.byFinger)
    }

    @Test
    fun whatDidNotChangeIsNotDrawnAgain() {
        // L9
        val drawn = DrawnOnce()
        val circles = listOf(here)
        assertTrue(drawn.isNew("circles", circles))
        assertTrue(drawn.isNew("faces", here))
        assertFalse(drawn.isNew("circles", listOf(here.copy())))
        assertTrue(drawn.isNew("faces", GeoPoint(52.6, 13.4)))
        assertTrue(drawn.isNew("ripple", null))
        assertFalse(drawn.isNew("ripple", null))
    }
}
