package com.example

import com.example.security.DecryptionResult
import com.example.security.EncryptionResult
import com.example.security.JournalCryptoManager
import com.example.security.KeyStoreKeyProvider
import java.util.Base64
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class JournalSecurityTest {

    private class InMemoryAesKeyProvider : KeyStoreKeyProvider {
        private val key: SecretKey = KeyGenerator.getInstance("AES").apply {
            init(256)
        }.generateKey()

        override fun getOrCreateKey(): SecretKey = key
    }

    private class FailingKeyProvider : KeyStoreKeyProvider {
        override fun getOrCreateKey(): SecretKey {
            throw IllegalStateException("Keystore temporarily unavailable")
        }
    }

    @Test
    fun journalCrypto_encryptsWithUniqueIvAndDecryptsAccurately() {
        val crypto = JournalCryptoManager(InMemoryAesKeyProvider())
        val original = "Day 14 Victory — Stayed calm under pressure.\nZero urges claimed me."

        val encryptedA = crypto.encrypt(original)
        val encryptedB = crypto.encrypt(original)

        assertTrue(crypto.isEncrypted(encryptedA))
        assertTrue(crypto.isEncrypted(encryptedB))
        assertNotEquals(encryptedA, encryptedB)
        assertFalse(encryptedA.contains("Victory"))
        assertFalse(encryptedA.contains("pressure"))

        val decryptedA = crypto.decrypt(encryptedA)
        val decryptedB = crypto.decrypt(encryptedB)
        assertTrue(decryptedA is DecryptionResult.Success)
        assertTrue(decryptedB is DecryptionResult.Success)
        assertEquals(original, (decryptedA as DecryptionResult.Success).plaintext)
        assertFalse(decryptedA.wasLegacyPlaintext)
        assertEquals(original, (decryptedB as DecryptionResult.Success).plaintext)
    }

    @Test
    fun journalCrypto_supportsLegacyPlaintextAndHandlesEmptyStrings() {
        val crypto = JournalCryptoManager(InMemoryAesKeyProvider())

        val legacyResult = crypto.decrypt("Legacy unencrypted journal entry")
        assertTrue(legacyResult is DecryptionResult.Success)
        legacyResult as DecryptionResult.Success
        assertTrue(legacyResult.wasLegacyPlaintext)
        assertEquals("Legacy unencrypted journal entry", legacyResult.plaintext)

        val encryptedEmpty = crypto.encrypt("")
        assertEquals("", crypto.decryptOrFallback(encryptedEmpty))
    }

    @Test
    fun journalCrypto_rejectsTamperedCiphertextAndWrongKey() {
        val keyProviderA = InMemoryAesKeyProvider()
        val keyProviderB = InMemoryAesKeyProvider()
        val cryptoA = JournalCryptoManager(keyProviderA)
        val cryptoB = JournalCryptoManager(keyProviderB)

        val encrypted = cryptoA.encrypt("Private reflection")
        val parts = encrypted.split(":")
        assertEquals(4, parts.size)

        val tamperedBytes = Base64.getDecoder().decode(parts[3]).apply {
            this[0] = (this[0].toInt() xor 0xFF).toByte()
        }
        val tamperedPayload = "${parts[0]}:${parts[1]}:${parts[2]}:${Base64.getEncoder().encodeToString(tamperedBytes)}"

        assertTrue(cryptoA.decrypt(tamperedPayload) is DecryptionResult.Failure)
        assertTrue(cryptoB.decrypt(encrypted) is DecryptionResult.Failure)
        assertEquals("Fallback", cryptoA.decryptOrFallback(tamperedPayload, "Fallback"))
    }

    @Test
    fun journalCrypto_encryptResultReportsFailureWithoutThrowingWhenKeystoreFails() {
        val failingCrypto = JournalCryptoManager(FailingKeyProvider())
        val result = failingCrypto.encryptResult("Sensitive reflection")
        assertTrue(result is EncryptionResult.Failure)
    }
}
