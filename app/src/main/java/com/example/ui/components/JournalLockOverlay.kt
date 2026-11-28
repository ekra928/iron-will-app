package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Backspace
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import android.os.CancellationSignal
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.security.JournalLockManager
import com.example.ui.theme.DangerCrimson
import com.example.ui.theme.LocalAppPalette
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import kotlinx.coroutines.launch

@Composable
fun JournalLockGate(
    biometricEnabled: Boolean,
    onVerifyPin: suspend (String) -> Boolean,
    onBiometricUnlocked: () -> Unit,
    modifier: Modifier = Modifier,
    pinLockoutRemainingSeconds: Int = 0
) {
    val palette = LocalAppPalette.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val biometricSupported = remember(context) { JournalLockManager.isBiometricAvailable(context) }

    var enteredPin by rememberSaveable { mutableStateOf("") }
    var errorMessage by rememberSaveable { mutableStateOf<String?>(null) }
    var hasAutoPromptedBiometric by rememberSaveable { mutableStateOf(false) }
    var isVerifying by remember { mutableStateOf(false) }
    var activeSignal by remember { mutableStateOf<CancellationSignal?>(null) }

    fun launchBiometric() {
        if (biometricEnabled && biometricSupported && pinLockoutRemainingSeconds == 0) {
            activeSignal?.cancel()
            activeSignal = JournalLockManager.showBiometricPrompt(
                context = context,
                onSuccess = onBiometricUnlocked,
                onFallbackToPin = { /* stay on PIN screen */ },
                onError = { err -> errorMessage = err }
            )
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            activeSignal?.cancel()
            activeSignal = null
        }
    }

    LaunchedEffect(biometricEnabled, biometricSupported, pinLockoutRemainingSeconds) {
        if (biometricEnabled && biometricSupported && pinLockoutRemainingSeconds == 0 && !hasAutoPromptedBiometric) {
            hasAutoPromptedBiometric = true
            launchBiometric()
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 24.dp),
        contentAlignment = Alignment.Center
    ) {
        GlassCard(
            elevated = true,
            modifier = Modifier.widthIn(max = 420.dp)
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(
                    modifier = Modifier
                        .size(56.dp)
                        .clip(CircleShape)
                        .background(palette.primaryAccent.copy(alpha = 0.22f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Lock,
                        contentDescription = null,
                        tint = palette.secondaryAccent,
                        modifier = Modifier.size(28.dp)
                    )
                }

                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    text = "Private Journal Locked",
                    style = MaterialTheme.typography.titleLarge,
                    color = TextPrimary,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "Enter your 4-digit PIN to access your Story",
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondary,
                    textAlign = TextAlign.Center
                )

                Spacer(modifier = Modifier.height(18.dp))

                // 4 PIN Dots
                Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    for (i in 0 until 4) {
                        val filled = i < enteredPin.length
                        Box(
                            modifier = Modifier
                                .size(16.dp)
                                .clip(CircleShape)
                                .background(
                                    if (filled) palette.primaryAccent else Color.White.copy(alpha = 0.16f)
                                )
                        )
                    }
                }

                val displayedError = if (pinLockoutRemainingSeconds > 0) {
                    "Too many failed attempts. Try again in ${pinLockoutRemainingSeconds}s."
                } else {
                    errorMessage
                }
                if (displayedError != null) {
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = displayedError,
                        style = MaterialTheme.typography.bodyMedium,
                        color = DangerCrimson,
                        textAlign = TextAlign.Center
                    )
                }

                Spacer(modifier = Modifier.height(18.dp))

                // Numeric Keypad
                val rows = listOf(
                    listOf("1", "2", "3"),
                    listOf("4", "5", "6"),
                    listOf("7", "8", "9"),
                    listOf("BIO", "0", "DEL")
                )
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    rows.forEach { row ->
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            row.forEach { key ->
                                when (key) {
                                    "BIO" -> {
                                        if (biometricEnabled && biometricSupported) {
                                            PinKeyButton(
                                                onClick = { launchBiometric() },
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .testTag("journal_unlock_biometric")
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Rounded.Fingerprint,
                                                    contentDescription = "Unlock with Biometrics",
                                                    tint = palette.secondaryAccent
                                                )
                                            }
                                        } else {
                                            Spacer(modifier = Modifier.weight(1f))
                                        }
                                    }
                                    "DEL" -> {
                                        PinKeyButton(
                                            onClick = {
                                                if (enteredPin.isNotEmpty() && !isVerifying) {
                                                    enteredPin = enteredPin.dropLast(1)
                                                    errorMessage = null
                                                }
                                            },
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Icon(
                                                imageVector = Icons.AutoMirrored.Rounded.Backspace,
                                                contentDescription = "Backspace",
                                                tint = TextSecondary
                                            )
                                        }
                                    }
                                    else -> {
                                        PinKeyButton(
                                            onClick = {
                                                if (enteredPin.length < 4 && !isVerifying && pinLockoutRemainingSeconds == 0) {
                                                    val nextPin = enteredPin + key
                                                    enteredPin = nextPin
                                                    errorMessage = null
                                                    if (nextPin.length == 4) {
                                                        isVerifying = true
                                                        scope.launch {
                                                            val ok = onVerifyPin(nextPin)
                                                            isVerifying = false
                                                            if (!ok) {
                                                                enteredPin = ""
                                                                errorMessage = "Incorrect PIN. Try again."
                                                            }
                                                        }
                                                    }
                                                }
                                            },
                                            modifier = Modifier
                                                .weight(1f)
                                                .testTag("pin_key_$key")
                                        ) {
                                            Text(
                                                text = key,
                                                style = MaterialTheme.typography.titleLarge,
                                                fontWeight = FontWeight.SemiBold,
                                                color = TextPrimary
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PinKeyButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    Surface(
        onClick = onClick,
        modifier = modifier
            .height(54.dp)
            .minimumInteractiveComponentSize(),
        shape = RoundedCornerShape(14.dp),
        color = Color.White.copy(alpha = 0.08f),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.12f))
    ) {
        Box(contentAlignment = Alignment.Center) {
            content()
        }
    }
}

@Composable
fun SetJournalPinDialog(
    title: String,
    onDismiss: () -> Unit,
    onConfirmPin: (String) -> Unit
) {
    val palette = LocalAppPalette.current
    var pin by rememberSaveable { mutableStateOf("") }
    var confirmPin by rememberSaveable { mutableStateOf("") }
    var errorMsg by rememberSaveable { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = palette.surfaceCardElevated,
        titleContentColor = TextPrimary,
        textContentColor = TextSecondary,
        title = { Text(title, style = MaterialTheme.typography.titleLarge) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Set a 4-digit PIN. It is hashed with PBKDF2 and protected by Android Keystore.",
                    style = MaterialTheme.typography.bodyMedium
                )
                OutlinedTextField(
                    value = pin,
                    onValueChange = {
                        if (it.length <= 4 && it.all { c -> c.isDigit() }) {
                            pin = it
                            errorMsg = null
                        }
                    },
                    label = { Text("4-Digit PIN") },
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = confirmPin,
                    onValueChange = {
                        if (it.length <= 4 && it.all { c -> c.isDigit() }) {
                            confirmPin = it
                            errorMsg = null
                        }
                    },
                    label = { Text("Confirm PIN") },
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                    singleLine = true,
                    isError = errorMsg != null,
                    supportingText = errorMsg?.let { msg -> { Text(msg) } },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    when {
                        pin.length != 4 -> errorMsg = "Enter a 4-digit PIN."
                        pin != confirmPin -> errorMsg = "PINs do not match."
                        else -> onConfirmPin(pin)
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = palette.primaryAccent)
            ) {
                Text("Save PIN", color = Color.White)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = TextSecondary)
            }
        }
    )
}

@Composable
fun VerifyJournalPinDialog(
    title: String,
    message: String,
    biometricEnabled: Boolean,
    pinLockoutRemainingSeconds: Int,
    onVerifyPin: suspend (String) -> Boolean,
    onBiometricVerified: () -> Unit,
    onVerified: () -> Unit,
    onDismiss: () -> Unit
) {
    val palette = LocalAppPalette.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val biometricSupported = remember(context) { JournalLockManager.isBiometricAvailable(context) }

    var pin by rememberSaveable { mutableStateOf("") }
    var errorMsg by rememberSaveable { mutableStateOf<String?>(null) }
    var isVerifying by remember { mutableStateOf(false) }
    var activeSignal by remember { mutableStateOf<CancellationSignal?>(null) }

    DisposableEffect(Unit) {
        onDispose {
            activeSignal?.cancel()
            activeSignal = null
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = palette.surfaceCardElevated,
        titleContentColor = TextPrimary,
        textContentColor = TextSecondary,
        title = { Text(title, style = MaterialTheme.typography.titleLarge) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(text = message, style = MaterialTheme.typography.bodyMedium)
                val lockoutText = if (pinLockoutRemainingSeconds > 0) {
                    "Too many failed attempts. Try again in ${pinLockoutRemainingSeconds}s."
                } else {
                    errorMsg
                }
                OutlinedTextField(
                    value = pin,
                    onValueChange = {
                        if (it.length <= 4 && it.all { c -> c.isDigit() }) {
                            pin = it
                            errorMsg = null
                        }
                    },
                    label = { Text("Current 4-Digit PIN") },
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                    singleLine = true,
                    enabled = !isVerifying && pinLockoutRemainingSeconds == 0,
                    isError = lockoutText != null,
                    supportingText = lockoutText?.let { msg -> { Text(msg) } },
                    modifier = Modifier.fillMaxWidth()
                )
                if (biometricEnabled && biometricSupported && pinLockoutRemainingSeconds == 0) {
                    OutlinedButton(
                        onClick = {
                            activeSignal?.cancel()
                            activeSignal = JournalLockManager.showBiometricPrompt(
                                context = context,
                                title = title,
                                subtitle = message,
                                onSuccess = {
                                    onBiometricVerified()
                                    onVerified()
                                },
                                onFallbackToPin = { /* stay in dialog */ },
                                onError = { err -> errorMsg = err }
                            )
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Fingerprint,
                            contentDescription = null,
                            tint = palette.secondaryAccent
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Verify with Biometrics", color = TextPrimary)
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (pin.length != 4) {
                        errorMsg = "Enter your 4-digit PIN."
                    } else if (!isVerifying && pinLockoutRemainingSeconds == 0) {
                        isVerifying = true
                        scope.launch {
                            val ok = onVerifyPin(pin)
                            isVerifying = false
                            if (ok) {
                                onVerified()
                            } else {
                                pin = ""
                                errorMsg = "Incorrect PIN."
                            }
                        }
                    }
                },
                enabled = !isVerifying && pinLockoutRemainingSeconds == 0,
                colors = ButtonDefaults.buttonColors(containerColor = palette.primaryAccent)
            ) {
                Text("Verify", color = Color.White)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = TextSecondary)
            }
        }
    )
}
