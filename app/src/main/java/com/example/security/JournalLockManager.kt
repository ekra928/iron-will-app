package com.example.security

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.PackageManager
import android.hardware.biometrics.BiometricManager
import android.hardware.biometrics.BiometricPrompt
import android.os.Build
import android.os.CancellationSignal
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import androidx.core.content.ContextCompat
import java.security.KeyStore
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec

object AndroidPinKeyProvider : KeyStoreKeyProvider {
    private const val KEYSTORE_PROVIDER = "AndroidKeyStore"
    private const val KEY_ALIAS = "iron_will_journal_pin_key"
    private const val KEY_LENGTH_BITS = 256

    override fun getOrCreateKey(): SecretKey {
        val keyStore = KeyStore.getInstance(KEYSTORE_PROVIDER).apply { load(null) }
        val existing = keyStore.getKey(KEY_ALIAS, null) as? SecretKey
        if (existing != null) return existing

        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE_PROVIDER)
        val spec = KeyGenParameterSpec.Builder(
            KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(KEY_LENGTH_BITS)
            .setRandomizedEncryptionRequired(true)
            .build()
        generator.init(spec)
        return generator.generateKey()
    }
}

object JournalLockManager {

    private const val AES_MODE = "AES/GCM/NoPadding"
    private const val PBKDF2_ALGO = "PBKDF2WithHmacSHA256"
    private const val PBKDF2_ITERATIONS = 120_000
    private const val KEY_LENGTH_BITS = 256
    private const val GCM_TAG_BITS = 128

    fun isBiometricAvailable(context: Context): Boolean {
        return when {
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.R -> {
                val manager = context.getSystemService(BiometricManager::class.java) ?: return false
                manager.canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_WEAK) ==
                    BiometricManager.BIOMETRIC_SUCCESS
            }
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q -> {
                val manager = context.getSystemService(BiometricManager::class.java) ?: return false
                @Suppress("DEPRECATION")
                manager.canAuthenticate() == BiometricManager.BIOMETRIC_SUCCESS
            }
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.P -> {
                if (!context.packageManager.hasSystemFeature(PackageManager.FEATURE_FINGERPRINT)) {
                    return false
                }
                @Suppress("DEPRECATION")
                val fingerprintManager = context.getSystemService(
                    android.hardware.fingerprint.FingerprintManager::class.java
                ) ?: return false
                runCatching {
                    @Suppress("DEPRECATION")
                    fingerprintManager.isHardwareDetected && fingerprintManager.hasEnrolledFingerprints()
                }.getOrDefault(false)
            }
            else -> false
        }
    }

    fun showBiometricPrompt(
        context: Context,
        title: String = "Unlock Private Journal",
        subtitle: String = "Verify your identity to view your Story entries",
        onSuccess: () -> Unit,
        onFallbackToPin: () -> Unit,
        onError: (String) -> Unit
    ): CancellationSignal? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P || !isBiometricAvailable(context)) {
            onFallbackToPin()
            return null
        }

        val hostActivity = findActivity(context)
        if (hostActivity == null || hostActivity.isFinishing || hostActivity.isDestroyed) {
            onFallbackToPin()
            return null
        }

        val executor = ContextCompat.getMainExecutor(hostActivity)
        val cancellationSignal = CancellationSignal()

        return runCatching {
            val prompt = BiometricPrompt.Builder(hostActivity)
                .setTitle(title)
                .setSubtitle(subtitle)
                .setNegativeButton("Use PIN", executor) { _, _ ->
                    onFallbackToPin()
                }
                .build()

            prompt.authenticate(
                cancellationSignal,
                executor,
                object : BiometricPrompt.AuthenticationCallback() {
                    override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult?) {
                        super.onAuthenticationSucceeded(result)
                        onSuccess()
                    }

                    override fun onAuthenticationError(errorCode: Int, errString: CharSequence?) {
                        super.onAuthenticationError(errorCode, errString)
                        when (errorCode) {
                            BiometricPrompt.BIOMETRIC_ERROR_USER_CANCELED,
                            BiometricPrompt.BIOMETRIC_ERROR_CANCELED,
                            BiometricPrompt.BIOMETRIC_ERROR_NO_BIOMETRICS,
                            BiometricPrompt.BIOMETRIC_ERROR_HW_UNAVAILABLE,
                            BiometricPrompt.BIOMETRIC_ERROR_HW_NOT_PRESENT -> onFallbackToPin()
                            BiometricPrompt.BIOMETRIC_ERROR_LOCKOUT,
                            BiometricPrompt.BIOMETRIC_ERROR_LOCKOUT_PERMANENT -> {
                                onError("Biometrics temporarily locked. Use your 4-digit PIN.")
                                onFallbackToPin()
                            }
                            else -> onError(errString?.toString() ?: "Biometric authentication failed. Use your PIN.")
                        }
                    }

                    override fun onAuthenticationFailed() {
                        super.onAuthenticationFailed()
                        onError("Biometric not recognized. Try again or use PIN.")
                    }
                }
            )
            cancellationSignal
        }.getOrElse {
            cancellationSignal.cancel()
            onError("Biometric prompt unavailable on this device. Use your 4-digit PIN.")
            onFallbackToPin()
            null
        }
    }

    /**
     * Derives a salted PBKDF2 hash of the PIN and encrypts (salt + hash) using an
     * Android Keystore AES-256-GCM key. Never stores the PIN in plain text.
     */
    fun createEncryptedPinPayload(
        pin: String,
        keyProvider: KeyStoreKeyProvider = AndroidPinKeyProvider
    ): String {
        require(pin.length == 4 && pin.all { it.isDigit() }) { "PIN must be exactly 4 digits." }
        val salt = ByteArray(16).also { SecureRandom().nextBytes(it) }
        val hash = pbkdf2(pin, salt)
        val combined = ByteArray(salt.size + hash.size)
        System.arraycopy(salt, 0, combined, 0, salt.size)
        System.arraycopy(hash, 0, combined, salt.size, hash.size)

        val cipher = Cipher.getInstance(AES_MODE)
        cipher.init(Cipher.ENCRYPT_MODE, keyProvider.getOrCreateKey())
        val iv = cipher.iv
        val ciphertext = cipher.doFinal(combined)

        val ivB64 = Base64.getEncoder().encodeToString(iv)
        val cipherB64 = Base64.getEncoder().encodeToString(ciphertext)
        return "$ivB64:$cipherB64"
    }

    fun verifyPin(
        pin: String,
        encryptedPayload: String,
        keyProvider: KeyStoreKeyProvider = AndroidPinKeyProvider
    ): Boolean {
        if (pin.length != 4 || !pin.all { it.isDigit() }) return false
        if (encryptedPayload.isBlank() || !encryptedPayload.contains(":")) return false
        return runCatching {
            val parts = encryptedPayload.split(":", limit = 2)
            val iv = Base64.getDecoder().decode(parts[0])
            val ciphertext = Base64.getDecoder().decode(parts[1])
            if (iv.size != 12 || ciphertext.size <= 16) return false

            val cipher = Cipher.getInstance(AES_MODE)
            cipher.init(
                Cipher.DECRYPT_MODE,
                keyProvider.getOrCreateKey(),
                GCMParameterSpec(GCM_TAG_BITS, iv)
            )
            val combined = cipher.doFinal(ciphertext)
            if (combined.size <= 16) return false

            val salt = combined.copyOfRange(0, 16)
            val expectedHash = combined.copyOfRange(16, combined.size)
            val actualHash = pbkdf2(pin, salt)
            MessageDigest.isEqual(expectedHash, actualHash)
        }.getOrDefault(false)
    }

    private fun pbkdf2(pin: String, salt: ByteArray): ByteArray {
        val spec = PBEKeySpec(pin.toCharArray(), salt, PBKDF2_ITERATIONS, KEY_LENGTH_BITS)
        return try {
            SecretKeyFactory.getInstance(PBKDF2_ALGO).generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
        }
    }

    private fun findActivity(context: Context): Activity? {
        var current: Context? = context
        while (current is ContextWrapper) {
            if (current is Activity) return current
            current = current.baseContext
        }
        return null
    }
}
