package com.merennevers.budget.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ChecksumTest {

    @Test
    fun `sha256 of empty string matches known vector`() {
        assertEquals(
            "e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855",
            Checksum.sha256Hex(""),
        )
    }

    @Test
    fun `sha256 of abc matches known vector`() {
        assertEquals(
            "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad",
            Checksum.sha256Hex("abc"),
        )
    }

    @Test
    fun `verify accepts matching checksum and rejects tampered payload`() {
        val payload = """{"a":1,"b":[1,2,3]}"""
        val checksum = Checksum.sha256Hex(payload)
        assertTrue(Checksum.verify(payload, checksum))
        assertFalse(Checksum.verify(payload + " ", checksum))
        assertFalse(Checksum.verify("""{"a":2}""", checksum))
    }
}
