package com.example.ui.components

import android.os.CancellationSignal
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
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
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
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
import com.example.ui.PinCheckOutcome
import com.example.ui.theme.DangerCrimson
import com.example.ui.theme.LocalAppPalette
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun JournalLockGate(
    biometricEnabled: Boolean,
    onVerifyPinDetailed: suspend (String) -> PinCheckOutcome,
    onBiometricUnlocked: () -> Unit,
    onForgotPinEraseJournal: () -> Unit,
    modifier: Modifier = Modifier,
    pinLockoutRemainingSeconds: Int = 0,
    resumeTick: Int = 0
) {
    val palette = LocalAppPalette.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val biometricSupported = remember(context, resumeTick) {
        JournalLockManager.isBiometricAvailable(context)
    }

    var enteredPin by rememberSaveable { mutableStateOf("") }
    var errorMessage by rememberSaveable { mutableStateOf<String?>(null) }
    var hasAutoPromptedBiometric by rememberSaveable { mutableStateOf(false) }
    var showForgotPinDialog by rememberSaveable { mutableStateOf(false) }
    var isVerifying by remember { mutableStateOf(false) }
    var activeSignal by remember { mutableStateOf<CancellationSignal?>(null) }

    fun submitPin(pinToVerify: String) {
        if (isVerifying || pinLockoutRemainingSeconds > 0) return
        if (!JournalLockManager.isValidPinFormat(pinToVerify)) {
            errorMessage = "Enter a 4- or 6-digit PIN."
            return
        }
        isVerifying = true
        scope.launch {
            val outcome = onVerifyPinDetailed(pinToVerify)
            isVerifying = false
            when (outcome) {
                PinCheckOutcome.Unlocked -> {
                    enteredPin = ""
                    errorMessage = null
                }
                is PinCheckOutcome.WrongPin -> {
                    enteredPin = ""
                    errorMessage = if (outcome.attemptsRemaining > 0) {
                        "Incorrect PIN. ${outcome.attemptsRemaining} attempt(s) left before cooldown."
                    } else {
                        "Incorrect PIN."
                    }
                }
                is PinCheckOutcome.LockedOut -> {
                    enteredPin = ""
                    errorMessage = "Too many failed attempts. Try again in ${outcome.remainingSeconds}s."
                }
                PinCheckOutcome.KeystoreUnavailable -> {
                    enteredPin = ""
                    errorMessage = "Android Keystore key unavailable. Use Biometrics or 'Forgot PIN?' to reset lock."
                }
            }
        }
    }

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
                    text = "Enter your 4- or 6-digit PIN to access your Story",
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondary,
                    textAlign = TextAlign.Center
                )

                Spacer(modifier = Modifier.height(18.dp))

                // 6 PIN Dots (dots 5-6 subtly dimmed until used so 4-digit and 6-digit both feel natural)
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    for (i in 0 until 6) {
                        val filled = i < enteredPin.length
                        val inactiveAlpha = if (i < 4) 0.20f else 0.08f
                        Box(
                            modifier = Modifier
                                .size(14.dp)
                                .clip(CircleShape)
                                .background(
                                    if (filled) palette.primaryAccent else Color.White.copy(alpha = inactiveAlpha)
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
                                                if (enteredPin.length < 6 && !isVerifying && pinLockoutRemainingSeconds == 0) {
                                                    val nextPin = enteredPin + key
                                                    enteredPin = nextPin
                                                    errorMessage = null
                                                    if (nextPin.length == 6) {
                                                        submitPin(nextPin)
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

                Spacer(modifier = Modifier.height(12.dp))

                Button(
                    onClick = { submitPin(enteredPin) },
                    enabled = JournalLockManager.isValidPinFormat(enteredPin) && !isVerifying && pinLockoutRemainingSeconds == 0,
                    colors = ButtonDefaults.buttonColors(containerColor = palette.primaryAccent),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("pin_unlock_button")
                ) {
                    Text(
                        text = if (isVerifying) "Verifying..." else "Unlock Journal",
                        color = Color.White
                    )
                }

                Spacer(modifier = Modifier.height(4.dp))

                TextButton(
                    onClick = { showForgotPinDialog = true },
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("forgot_pin_button")
                ) {
                    Text(
                        text = "Forgot PIN?",
                        color = TextSecondary
                    )
                }
            }
        }
    }

    if (showForgotPinDialog) {
        ForgotPinEraseDialog(
            onDismiss = { showForgotPinDialog = false },
            onConfirmErase = {
                showForgotPinDialog = false
                onForgotPinEraseJournal()
            }
        )
    }
}

@Composable
private fun ForgotPinEraseDialog(
    onDismiss: () -> Unit,
    onConfirmErase: () -> Unit
) {
    val palette = LocalAppPalette.current
    val holdInteractionSource = remember { MutableInteractionSource() }
    val isHolding by holdInteractionSource.collectIsPressedAsState()
    var holdProgress by remember { mutableFloatStateOf(0f) }

    LaunchedEffect(isHolding) {
        if (isHolding) {
            for (step in 1..100) {
                delay(20L)
                holdProgress = step / 100f
            }
            onConfirmErase()
        } else {
            holdProgress = 0f
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = palette.surfaceCardElevated,
        titleContentColor = TextPrimary,
        textContentColor = TextSecondary,
        title = {
            Text(
                text = "Forgot Journal PIN?",
                style = MaterialTheme.typography.titleLarge
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "For your privacy, Iron Will cannot recover or bypass a forgotten PIN.\n\n" +
                        "Resetting the lock will permanently erase all encrypted journal entries in Story. " +
                        "Your current streak, streak history, goals, achievements, and settings will be preserved.",
                    style = MaterialTheme.typography.bodyMedium
                )
                if (holdProgress > 0f) {
                    LinearProgressIndicator(
                        progress = { holdProgress },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(RoundedCornerShape(50)),
                        color = DangerCrimson,
                        trackColor = Color.White.copy(alpha = 0.12f)
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { /* Requires 2-second press-and-hold */ },
                interactionSource = holdInteractionSource,
                colors = ButtonDefaults.buttonColors(containerColor = DangerCrimson),
                modifier = Modifier.testTag("forgot_pin_hold_button")
            ) {
                Text(
                    text = if (isHolding) "Keep Holding..." else "Hold 2s to Erase Journal & Unlock",
                    color = Color.White
                )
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
                    text = "Set a 4- or 6-digit PIN. It is hashed with PBKDF2 and protected by Android Keystore.",
                    style = MaterialTheme.typography.bodyMedium
                )
                OutlinedTextField(
                    value = pin,
                    onValueChange = {
                        if (it.length <= 6 && it.all { c -> c.isDigit() }) {
                            pin = it
                            errorMsg = null
                        }
                    },
                    label = { Text("4- or 6-Digit PIN") },
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = confirmPin,
                    onValueChange = {
                        if (it.length <= 6 && it.all { c -> c.isDigit() }) {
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
                        !JournalLockManager.isValidPinFormat(pin) -> errorMsg = "Enter a 4- or 6-digit PIN."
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
    onVerifyPinDetailed: suspend (String) -> PinCheckOutcome,
    onBiometricVerified: () -> Unit,
    onVerified: () -> Unit,
    onDismiss: () -> Unit,
    resumeTick: Int = 0
) {
    val palette = LocalAppPalette.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val biometricSupported = remember(context, resumeTick) {
        JournalLockManager.isBiometricAvailable(context)
    }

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
                        if (it.length <= 6 && it.all { c -> c.isDigit() }) {
                            pin = it
                            errorMsg = null
                        }
                    },
                    label = { Text("Current PIN (4 or 6 digits)") },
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
                    if (!JournalLockManager.isValidPinFormat(pin)) {
                        errorMsg = "Enter your 4- or 6-digit PIN."
                    } else if (!isVerifying && pinLockoutRemainingSeconds == 0) {
                        isVerifying = true
                        scope.launch {
                            val outcome = onVerifyPinDetailed(pin)
                            isVerifying = false
                            when (outcome) {
                                PinCheckOutcome.Unlocked -> onVerified()
                                is PinCheckOutcome.WrongPin -> {
                                    pin = ""
                                    errorMsg = if (outcome.attemptsRemaining > 0) {
                                        "Incorrect PIN (${outcome.attemptsRemaining} attempts left)."
                                    } else {
                                        "Incorrect PIN."
                                    }
                                }
                                is PinCheckOutcome.LockedOut -> {
                                    pin = ""
                                    errorMsg = "Too many failed attempts. Try again in ${outcome.remainingSeconds}s."
                                }
                                PinCheckOutcome.KeystoreUnavailable -> {
                                    pin = ""
                                    errorMsg = "Android Keystore key unavailable. Use Biometrics or reset lock in Story."
                                }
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

