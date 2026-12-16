package com.hypergrapher.flove.feature.auth

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class NonceTest {
    @Test
    fun generatedNonceIs64HexCharactersAndDiffers() {
        val a = Nonce.generate()
        assertEquals(64, a.length)
        assertEquals(true, a.all { it in '0'..'9' || it in 'a'..'f' })
        assertNotEquals(a, Nonce.generate())
    }

    @Test
    fun sha256MatchesKnownVectors() {
        assertEquals("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad", Nonce.sha256Hex("abc"))
        assertEquals("e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855", Nonce.sha256Hex(""))
    }
}
