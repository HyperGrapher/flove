package com.hypergrapher.flove.feature.memories

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MemorySpotTest {
    private fun ids(withinM: Double) =
        MemorySpot.group(MemoryFixtures.placed, withinM).map { spot -> spot.memories.map { it.id } }

    @Test
    fun memoriesCloseTogetherShareAPinNamedByTheNewest() {
        assertEquals(listOf(listOf("m1", "m4"), listOf("m2"), listOf("m3")), ids(100.0))
        assertEquals(1, ids(50_000.0).size)
    }

    @Test
    fun aPinOpensOnlyWhenItsMemoriesLieApart() {
        val near = MemorySpot.group(MemoryFixtures.placed, 100.0).first()
        assertFalse("13 m apart: zooming would not part them", near.spread)
        assertTrue(MemorySpot.group(MemoryFixtures.placed, 50_000.0).single().spread)
    }

    @Test
    fun memoriesWithoutASpotAreLeftOut() = assertEquals(0, MemorySpot.group(MemoryFixtures.timeline, 100.0).size)
}
