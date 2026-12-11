package com.gyan.r2pro

import com.gyan.r2pro.data.PinHasher
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PinHasherTest {

    @Test
    fun hashIsDeterministicForSamePinAndSalt() {
        assertEquals(PinHasher.hash("2468", "salt-a"), PinHasher.hash("2468", "salt-a"))
    }

    @Test
    fun verifyAcceptsCorrectPinAndRejectsIncorrectPin() {
        val salt = "0123456789abcdef0123456789abcdef"
        val hash = PinHasher.hash("135790", salt)

        assertTrue(PinHasher.verify("135790", salt, hash))
        assertFalse(PinHasher.verify("135791", salt, hash))
        assertFalse(PinHasher.verify("", salt, hash))
    }

    @Test
    fun differentSaltProducesDifferentHash() {
        assertNotEquals(PinHasher.hash("2468", "salt-a"), PinHasher.hash("2468", "salt-b"))
    }

    @Test
    fun newSaltIs32HexCharacters() {
        val salt = PinHasher.newSalt()

        assertEquals(32, salt.length)
        assertTrue(salt.all { it in '0'..'9' || it in 'a'..'f' })
        assertNotEquals(salt, PinHasher.newSalt())
    }
}
