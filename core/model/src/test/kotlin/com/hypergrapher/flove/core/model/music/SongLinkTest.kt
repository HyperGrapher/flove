package com.hypergrapher.flove.core.model.music

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The examples are the server's too (`music_test.ts`), so both read a link the same way. */
class SongLinkTest {
    @Test
    fun `every shared example reads as expected`() {
        val text = checkNotNull(javaClass.getResource("/song_links.json")).readText()
        val links =
            Json
                .parseToJsonElement(text)
                .jsonObject
                .getValue("links")
                .jsonArray
        assertTrue(links.isNotEmpty())
        links.map { it.jsonObject }.forEach { example ->
            val shared = example.getValue("text").jsonPrimitive.content
            val expected =
                example["expect"]?.takeIf { it != JsonNull }?.jsonObject?.let { expect ->
                    expect["short"]?.let { SongLink.Short(it.jsonPrimitive.content) }
                        ?: SongLink.Found(
                            SongRef(
                                checkNotNull(SongService.of(expect.getValue("service").jsonPrimitive.content)),
                                expect.getValue("id").jsonPrimitive.content,
                            ),
                        )
                }
            assertEquals(shared, expected, SongLink.read(shared))
        }
    }

    @Test
    fun `a song's own address reads back as the same song`() {
        listOf(SongRef(SongService.Spotify, "A".repeat(22)), SongRef(SongService.YouTube, "abc_DEF-123")).forEach {
            assertEquals(SongLink.Found(it), SongLink.read(it.url))
        }
    }
}
