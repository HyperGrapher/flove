package com.hypergrapher.flove.core.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AppLanguagesTest {
    @Test
    fun likeThePhoneMeansItsFirstLanguageThatFloveSpeaks() {
        assertEquals("de", AppLanguage.spoken(listOf("tr", "de", "en")))
        assertEquals("en", AppLanguage.spoken(listOf("en", "de")))
        assertEquals("en", AppLanguage.spoken(listOf("tr", "fr")))
        assertEquals("en", AppLanguage.spoken(emptyList()))
    }

    @Test
    fun anUnknownChoiceIsLikeThePhone() {
        assertEquals(AppLanguage.German, AppLanguage.of("de"))
        assertEquals(AppLanguage.System, AppLanguage.of(null))
        assertEquals(AppLanguage.System, AppLanguage.of("tr"))
    }

    @Test
    fun aBrokenGoogleTokenBelongsToNobody() {
        assertNull(GoogleTokens.subject("nonsense"))
        assertNull(GoogleTokens.subject("a.!!!.c"))
        assertNull(GoogleTokens.subject("a.e30.c"))
    }
}
