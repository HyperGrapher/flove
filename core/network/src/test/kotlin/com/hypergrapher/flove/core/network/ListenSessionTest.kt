package com.hypergrapher.flove.core.network

import com.hypergrapher.flove.core.model.music.ListenState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.Instant

/** What the server answers about "Listen together". */
class ListenSessionTest {
    @Test
    fun aRunningSession() {
        val session =
            listenSession(
                """
                {"id": "s1", "state": "on", "started_by": "a", "created_at": "2026-12-24T22:00:00.123456+00:00",
                 "song": {"id": "q1", "added_by": "a", "service": "youtube", "external_id": "abcdefghijk",
                   "title": "Paper Lanterns", "artist": "Lale", "spotify_id": "4cOdK2wGLETKBW3PvgPWqT",
                   "duration_ms": 200000, "new_field": 1},
                 "queue": [{"id": "q2", "added_by": "b", "service": "spotify", "external_id": "4cOdK2wGLETKBW3PvgPWqT"}],
                 "position_ms": 1000, "playing": true, "changed_at": "2026-12-24T22:01:00+00:00", "seq": 4,
                 "here": ["a", "b"], "can_play": ["a"], "played": 2, "began_at": "2026-12-24T22:00:30+00:00"}
                """,
            )!!
        assertEquals(ListenState.On, session.state)
        assertEquals(
            "4cOdK2wGLETKBW3PvgPWqT",
            session.song.playable.spotifyRef
                ?.id,
        )
        assertEquals(31_000, session.positionAt(Instant.parse("2026-12-24T22:01:30Z")))
        assertEquals(200_000, session.positionAt(Instant.parse("2026-12-24T23:00:00Z")))
        assertEquals("b", session.queue.single().addedBy)
        assertEquals(setOf("a"), session.canPlay)
    }

    @Test
    fun beforeTheFirstInvitation() = assertNull(listenSession("null"))
}
