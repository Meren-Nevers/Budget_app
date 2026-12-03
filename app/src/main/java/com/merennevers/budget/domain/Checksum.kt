package com.merennevers.budget.domain

import java.security.MessageDigest
import java.util.Locale

object Checksum {

    fun sha256Hex(input: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(input.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }

    fun verify(input: String, expectedHex: String): Boolean =
        sha256Hex(input).equals(expectedHex.trim().lowercase(Locale.ROOT))
}
