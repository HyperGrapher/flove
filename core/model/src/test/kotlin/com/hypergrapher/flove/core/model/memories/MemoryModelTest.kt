package com.hypergrapher.flove.core.model.memories

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.Month

class MemoryModelTest {
    private val at = Instant.parse("2026-12-20T10:00:00Z")

    private fun memory(
        id: String,
        day: String,
        photos: List<MemoryPhoto> = emptyList(),
        cover: String? = null,
    ) = Memory(
        id = id,
        title = id,
        happenedOn = LocalDate.parse(day),
        placeName = null,
        createdBy = "me",
        coverPhotoId = cover,
        photos = photos,
        sides = emptyList(),
        createdAt = at,
        updatedAt = at,
    )

    private fun photo(
        id: String,
        position: Int,
        width: Int = 4,
        height: Int = 3,
    ) = MemoryPhoto(id, "m", "couple/memories/m/$id.webp", width, height, position)

    @Test
    fun coverIsTheChosenPhotoElseTheFirst() {
        val photos = listOf(photo("a", 0), photo("b", 1))
        assertEquals("b", memory("m", "2026-06-01", photos, cover = "b").cover?.id)
        assertEquals("a", memory("m", "2026-06-01", photos, cover = null).cover?.id)
        assertNull(memory("m", "2026-06-01").cover)
    }

    @Test
    fun aspectRatioIsWidthOverHeight() {
        assertEquals(4f / 3f, photo("a", 0).aspectRatio, 0.0001f)
        assertEquals(1f, photo("a", 0, width = 5, height = 0).aspectRatio, 0.0001f)
    }

    @Test
    fun monthsKeepTheNewestFirstOrderAndGroupSameMonths() {
        val months =
            MemoryGrouping.byMonth(
                listOf(
                    memory("c", "2026-12-02"),
                    memory("b", "2026-12-01"),
                    memory("a", "2026-03-14"),
                    memory("z", "2025-03-01"),
                ),
            )
        assertEquals(listOf(Month.DECEMBER, Month.MARCH, Month.MARCH), months.map { it.month })
        assertEquals(listOf("c", "b"), months[0].memories.map { it.id })
        assertEquals(2026, months[1].year)
        assertEquals(2025, months[2].year)
    }

    @Test
    fun photoLimitsAreTenFreeAndThirtyPremium() {
        assertEquals(10, MemoryLimits.photos(premium = false))
        assertEquals(30, MemoryLimits.photos(premium = true))
    }

    // M5: the small photo sits next to the full one.
    @Test
    fun theSmallPathIsTheFullPathWithASuffix() {
        assertEquals("c/memories/m/abc.webp".let { "c/memories/m/abc_s.webp" }, smallPhotoPath("c/memories/m/abc.webp"))
    }
}
