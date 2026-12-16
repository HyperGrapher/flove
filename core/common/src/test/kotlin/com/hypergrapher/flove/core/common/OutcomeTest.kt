package com.hypergrapher.flove.core.common

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class OutcomeTest {
    @Test
    fun mapTransformsSuccess() {
        assertEquals(Outcome.Success(4), Outcome.Success(2).map { it * 2 })
    }

    @Test
    fun mapKeepsFailure() {
        val failure: Outcome<Int> = Outcome.Failure(FloveError.Network)
        assertEquals(failure, failure.map { it * 2 })
        assertNull(failure.getOrNull())
    }
}
