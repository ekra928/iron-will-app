package com.example.security

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.security.KeyStore
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

interface KeyStoreKeyProvider {
    fun getOrCreateKey(): SecretKey
}

object AndroidJournalKeyProvider : KeyStoreKeyProvider {
    private const val KEYSTORE_PROVIDER = "AndroidKeyStore"
    private const val KEY_ALIAS = "iron_will_journal_data_key"
    private const val KEY_SIZE_BITS = 256

    @Volatile
    private var cachedKey: SecretKey? = null
    private val keyLock = Any()

    override fun getOrCreateKey(): SecretKey {
        cachedKey?.let { return it }
        return synchronized(keyLock) {
            cachedKey?.let { return it }
            val keyStore = KeyStore.getInstance(KEYSTORE_PROVIDER).apply { load(null) }
            val existing = keyStore.getKey(KEY_ALIAS, null) as? SecretKey
            val resolved = existing ?: run {
                val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE_PROVIDER)
                val spec = KeyGenParameterSpec.Builder(
                    KEY_ALIAS,
                    KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
                )
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                    .setKeySize(KEY_SIZE_BITS)
                    .setRandomizedEncryptionRequired(true)
                    .build()
                generator.init(spec)
                generator.generateKey()
            }
            cachedKey = resolved
            resolved
        }
    }

    fun invalidateCache() {
        cachedKey = null
    }
}

sealed interface EncryptionResult {
    data class Success(val value: String) : EncryptionResult
    data class Failure(val error: Throwable) : EncryptionResult
}

sealed interface DecryptionResult {
    data class Success(val plaintext: String, val wasLegacyPlaintext: Boolean) : DecryptionResult
    data class Failure(val error: Throwable) : DecryptionResult
}

/**
 * Provides authenticated encryption (AES-256-GCM) backed by Android Keystore
 * for private journal entry titles and contents stored in Room.
 */
class JournalCryptoManager(
    private val keyProvider: KeyStoreKeyProvider = AndroidJournalKeyProvider
) {

    fun isEncrypted(value: String): Boolean = value.startsWith(ENVELOPE_PREFIX)

    fun encryptResult(plaintext: String): EncryptionResult {
        if (isEncrypted(plaintext)) return EncryptionResult.Success(plaintext)
        return runCatching {
            val cipher = Cipher.getInstance(AES_GCM_TRANSFORMATION)
            cipher.init(Cipher.ENCRYPT_MODE, keyProvider.getOrCreateKey())
            val iv = cipher.iv
            val ciphertext = cipher.doFinal(plaintext.toByteArray(Charsets.UTF_8))

            val ivB64 = Base64.getEncoder().encodeToString(iv)
            val cipherB64 = Base64.getEncoder().encodeToString(ciphertext)
            EncryptionResult.Success("$ENVELOPE_PREFIX$ivB64:$cipherB64")
        }.getOrElse { error ->
            if (keyProvider === AndroidJournalKeyProvider) {
                AndroidJournalKeyProvider.invalidateCache()
            }
            EncryptionResult.Failure(error)
        }
    }

    fun encrypt(plaintext: String): String {
        return when (val res = encryptResult(plaintext)) {
            is EncryptionResult.Success -> res.value
            is EncryptionResult.Failure -> throw res.error
        }
    }

    fun decrypt(storedValue: String): DecryptionResult {
        if (!isEncrypted(storedValue)) {
            return DecryptionResult.Success(storedValue, wasLegacyPlaintext = true)
        }
        return runCatching {
            val payload = storedValue.removePrefix(ENVELOPE_PREFIX)
            val parts = payload.split(":", limit = 2)
            require(parts.size == 2) { "Invalid encrypted journal envelope." }

            val iv = Base64.getDecoder().decode(parts[0])
            val ciphertext = Base64.getDecoder().decode(parts[1])
            require(iv.size == 12 && ciphertext.size >= 16) { "Corrupted ciphertext payload." }

            val cipher = Cipher.getInstance(AES_GCM_TRANSFORMATION)
            cipher.init(
                Cipher.DECRYPT_MODE,
                keyProvider.getOrCreateKey(),
                GCMParameterSpec(GCM_TAG_BITS, iv)
            )
            val plainBytes = cipher.doFinal(ciphertext)
            DecryptionResult.Success(String(plainBytes, Charsets.UTF_8), wasLegacyPlaintext = false)
        }.fold(
            onSuccess = { it },
            onFailure = { error ->
                if (keyProvider === AndroidJournalKeyProvider) {
                    AndroidJournalKeyProvider.invalidateCache()
                }
                DecryptionResult.Failure(error)
            }
        )
    }

    fun decryptOrFallback(storedValue: String, fallbackText: String = "[Encrypted entry unavailable]"): String {
        return when (val result = decrypt(storedValue)) {
            is DecryptionResult.Success -> result.plaintext
            is DecryptionResult.Failure -> fallbackText
        }
    }

    companion object {
        const val ENVELOPE_PREFIX = "ENC:v1:"
        const val UNRECOVERABLE_TITLE = "[Encrypted — Keystore Key Unavailable]"
        private const val AES_GCM_TRANSFORMATION = "AES/GCM/NoPadding"
        private const val GCM_TAG_BITS = 128
    }
}
