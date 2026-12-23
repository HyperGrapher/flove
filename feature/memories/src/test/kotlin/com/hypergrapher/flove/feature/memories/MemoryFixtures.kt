package com.hypergrapher.flove.feature.memories

import com.hypergrapher.flove.core.model.location.GeoPoint
import com.hypergrapher.flove.core.model.memories.Memory
import com.hypergrapher.flove.core.model.memories.MemoryPhoto
import com.hypergrapher.flove.core.model.memories.MemorySide
import com.hypergrapher.flove.core.model.memories.OnThisDayMemory
import java.time.Instant
import java.time.LocalDate

/** Memories for the screenshot tests: the same couple, "me" and "partner", with photos from the design-system art. */
internal object MemoryFixtures {
    val today: LocalDate = LocalDate.of(2026, 12, 20)
    private val stamp: Instant = Instant.parse("2026-12-19T20:00:00Z")

    /** Stands in for a signed photo URL: the bundled art, loaded through its resource URI. */
    const val PHOTO =
        "android.resource://com.hypergrapher.flove.core.designsystem/drawable/home_hero_bg"

    private fun photos(
        memoryId: String,
        count: Int,
    ): List<MemoryPhoto> =
        (0 until count).map { position ->
            MemoryPhoto(
                id = "$memoryId-p$position",
                memoryId = memoryId,
                path = "couple1/memories/$memoryId/$position.webp",
                width = 1200,
                height = 900,
                position = position,
            )
        }

    private fun memory(
        id: String,
        title: String,
        day: LocalDate,
        place: String?,
        photoCount: Int,
        sides: List<Pair<String, String>>,
    ): Memory {
        val photos = photos(id, photoCount)
        return Memory(
            id = id,
            title = title,
            happenedOn = day,
            placeName = place,
            createdBy = "partner",
            coverPhotoId = photos.firstOrNull()?.id,
            photos = photos,
            sides = sides.map { (user, body) -> MemorySide(id, user, body, stamp) },
            createdAt = stamp,
            updatedAt = stamp,
        )
    }

    val both =
        memory(
            id = "m1",
            title = "Rooftop dinner, finally",
            day = LocalDate.of(2026, 12, 6),
            place = "Karaköy",
            photoCount = 5,
            sides =
                listOf(
                    "me" to
                        "The lights over the water and how cold the bread was. " +
                        "You laughed at my face when the waiter brought the wine.",
                    "partner" to "The moment the boat stopped and you jumped in before anyone else.",
                ),
        )
    val partnerWrote =
        memory(
            id = "m2",
            title = "First trip to Kaş",
            day = LocalDate.of(2026, 12, 1),
            place = "Kaş",
            photoCount = 3,
            sides = listOf("partner" to "The moment the boat stopped and you jumped in before anyone else."),
        )
    val mineOnly =
        memory(
            id = "m3",
            title = "Anniversary weekend",
            day = LocalDate.of(2026, 11, 14),
            place = null,
            photoCount = 6,
            sides = listOf("me" to "Slow breakfast, then the long walk back along the canal."),
        )
    val noPhotos =
        memory(
            id = "m4",
            title = "The day the bike broke",
            day = LocalDate.of(2026, 11, 2),
            place = "Home",
            photoCount = 0,
            sides = emptyList(),
        )

    val timeline: List<Memory> = listOf(both, partnerWrote, mineOnly, noPhotos)

    /** The same memories, three of them on the map; two at nearly the same spot. */
    val placed: List<Memory> =
        listOf(
            both.copy(position = GeoPoint(52.4890, 13.3950)),
            partnerWrote.copy(position = GeoPoint(52.5200, 13.4100)),
            mineOnly.copy(position = GeoPoint(52.5003, 13.4301)),
            noPhotos.copy(position = GeoPoint(52.4891, 13.3951)),
        )

    val onThisDay =
        OnThisDayMemory(
            id = "m5",
            title = "Our first snow walk",
            happenedOn = LocalDate.of(2025, 12, 16),
            placeName = "Belgrad Forest",
            coverPath = "couple1/memories/m5/0.webp",
            yearsAgo = 1,
        )
}
