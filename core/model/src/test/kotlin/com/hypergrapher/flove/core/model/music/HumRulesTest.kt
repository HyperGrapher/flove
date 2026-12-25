package com.hypergrapher.flove.core.model.music

import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class HumRulesTest {
    @Test
    fun `the drawing has forty bars at most and its loudest one is full`() {
        assertEquals(40, HumRules.peaks(List(125) { it % 50 }).size)
        assertEquals(listOf(50, 100, 6), HumRules.peaks(listOf(20, 40, 0)))
        assertEquals(1, HumRules.peaks(emptyList()).size)
        assertTrue(HumRules.level(0) in 1..10)
        assertEquals(100, HumRules.level(40_000))
    }

    @Test
    fun `a round is read as the server writes it, and one without its recording has no sound`() {
        val text =
            """{"week":{"used":3,"limit":3,"next_monday":"2026-12-28"},"rounds":[{"id":"r","kind":"hum","sender":"a",
            "guesser":"b","status":"guessed","path":null,"duration_ms":6000,"peaks":[1,2],"has_hint":true,"hint":"x",
            "hint_opened_at":"2026-12-24T10:00:00.123456+00:00","title":"T","artist":null,"guess":"G","gave_up":false,
            "verdict":null,"saved":false,"sent_at":"2026-12-24T09:00:00+00:00","audio_deleted_at":"2027-01-24"}]}"""
        val list = Json { ignoreUnknownKeys = true }.decodeFromString<RoundList>(text)
        val round = list.rounds.single()
        assertNull(round.sound)
        assertTrue(round.hintUsed)
        assertEquals(RoundStage.Judge, round.stage("a"))
        assertTrue(list.week.full)
        assertFalse(list.week.copy(limit = null).full)
    }
}
