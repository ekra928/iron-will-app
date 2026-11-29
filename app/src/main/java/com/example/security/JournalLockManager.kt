package com.example.security

import android.app.Activity
import android.app.KeyguardManager
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.hardware.biometrics.BiometricManager
import android.hardware.biometrics.BiometricPrompt
import android.os.Build
import android.os.CancellationSignal
import androidx.core.content.ContextCompat

/**
 * Handles optional app/journal protection using the device's own
 * biometrics or screen lock (BIOMETRIC_WEAK or DEVICE_CREDENTIAL).
 */
object JournalLockManager {

    fun isDeviceLockAvailable(context: Context): Boolean {
        val keyguardManager = context.getSystemService(KeyguardManager::class.java)
        val isDeviceSecure = keyguardManager?.isDeviceSecure == true

        return when {
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.R -> {
                val biometricManager = context.getSystemService(BiometricManager::class.java)
                val status = biometricManager?.canAuthenticate(
                    BiometricManager.Authenticators.BIOMETRIC_WEAK or
                        BiometricManager.Authenticators.DEVICE_CREDENTIAL
                )
                when (status) {
                    BiometricManager.BIOMETRIC_SUCCESS -> true
                    BiometricManager.BIOMETRIC_ERROR_NONE_ENROLLED -> false
                    else -> isDeviceSecure
                }
            }
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q -> {
                val biometricManager = context.getSystemService(BiometricManager::class.java)
                @Suppress("DEPRECATION")
                val biometricReady = biometricManager?.canAuthenticate() == BiometricManager.BIOMETRIC_SUCCESS
                isDeviceSecure || biometricReady
            }
            else -> isDeviceSecure
        }
    }

    fun showDeviceLockPrompt(
        context: Context,
        title: String,
        subtitle: String,
        onSuccess: () -> Unit,
        onCanceledOrUnavailable: (String?) -> Unit,
        onLaunchLegacyCredentialIntent: ((Intent) -> Unit)? = null
    ): CancellationSignal? {
        if (!isDeviceLockAvailable(context)) {
            onCanceledOrUnavailable("Set a screen lock or biometric in device settings first.")
            return null
        }

        val hostActivity = findActivity(context)
        if (hostActivity == null || hostActivity.isFinishing || hostActivity.isDestroyed) {
            onCanceledOrUnavailable("Unable to display device lock prompt right now.")
            return null
        }

        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            val keyguardManager = hostActivity.getSystemService(KeyguardManager::class.java)
            @Suppress("DEPRECATION")
            val intent = keyguardManager?.createConfirmDeviceCredentialIntent(title, subtitle)
            if (intent != null && onLaunchLegacyCredentialIntent != null) {
                onLaunchLegacyCredentialIntent(intent)
            } else {
                onCanceledOrUnavailable("Screen lock verification unavailable on this device.")
            }
            return null
        }

        val executor = ContextCompat.getMainExecutor(hostActivity)
        val cancellationSignal = CancellationSignal()

        return runCatching {
            val builder = BiometricPrompt.Builder(hostActivity)
                .setTitle(title)
                .setSubtitle(subtitle)

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                builder.setAllowedAuthenticators(
                    BiometricManager.Authenticators.BIOMETRIC_WEAK or
                        BiometricManager.Authenticators.DEVICE_CREDENTIAL
                )
            } else {
                @Suppress("DEPRECATION")
                builder.setDeviceCredentialAllowed(true)
            }

            builder.build().authenticate(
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
                            BiometricPrompt.BIOMETRIC_ERROR_CANCELED -> onCanceledOrUnavailable(null)
                            else -> onCanceledOrUnavailable(
                                errString?.toString() ?: "Device lock verification failed."
                            )
                        }
                    }

                    override fun onAuthenticationFailed() {
                        super.onAuthenticationFailed()
                        onCanceledOrUnavailable("Verification not recognized. Try again.")
                    }
                }
            )
            cancellationSignal
        }.getOrElse {
            cancellationSignal.cancel()
            onCanceledOrUnavailable("Unable to launch device lock verification.")
            null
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
