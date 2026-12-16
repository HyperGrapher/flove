package com.hypergrapher.flove.feature.auth

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ValidationTest {
    @Test
    fun emails() {
        assertEquals(EmailProblem.Empty, validateEmail("  "))
        assertEquals(EmailProblem.Invalid, validateEmail("ada"))
        assertEquals(EmailProblem.Invalid, validateEmail("ada@"))
        assertEquals(EmailProblem.Invalid, validateEmail("a da@example.com"))
        assertNull(validateEmail(" ada@example.com "))
    }

    @Test
    fun passwords() {
        assertEquals(PasswordProblem.Empty, validatePassword(""))
        assertEquals(PasswordProblem.TooShort, validatePassword("1234567"))
        assertNull(validatePassword("12345678"))
        // Signing in must not reject an old, shorter password on the client.
        assertNull(validatePassword("1234", requireLength = false))
        assertEquals(PasswordProblem.Empty, validatePassword("", requireLength = false))
    }

    @Test
    fun countdownFormat() {
        assertEquals("0:45", formatCountdown(45))
        assertEquals("0:05", formatCountdown(5))
        assertEquals("1:00", formatCountdown(60))
    }
}
