package com.example.ui.components

import android.app.Activity
import android.os.CancellationSignal
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.security.JournalLockManager
import com.example.ui.theme.DangerCrimson
import com.example.ui.theme.LocalAppPalette
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

@Composable
fun DeviceLockGate(
    onDeviceUnlocked: () -> Unit,
    onExternalPromptLaunched: () -> Unit = {},
    modifier: Modifier = Modifier,
    resumeTick: Int = 0
) {
    val palette = LocalAppPalette.current
    val context = LocalContext.current
    val deviceLockAvailable = remember(context, resumeTick) {
        JournalLockManager.isDeviceLockAvailable(context)
    }

    var errorMessage by rememberSaveable { mutableStateOf<String?>(null) }
    var hasAutoPrompted by rememberSaveable { mutableStateOf(false) }
    var activeSignal by remember { mutableStateOf<CancellationSignal?>(null) }

    val legacyCredentialLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            errorMessage = null
            onDeviceUnlocked()
        } else {
            errorMessage = context.getString(R.string.device_lock_unavailable_error)
        }
    }

    fun triggerPrompt() {
        activeSignal?.cancel()
        onExternalPromptLaunched()
        activeSignal = JournalLockManager.showDeviceLockPrompt(
            context = context,
            title = context.getString(R.string.device_lock_prompt_title),
            subtitle = context.getString(R.string.device_lock_prompt_subtitle),
            onSuccess = {
                errorMessage = null
                onDeviceUnlocked()
            },
            onCanceledOrUnavailable = { err ->
                errorMessage = err
            },
            onLaunchLegacyCredentialIntent = { intent ->
                legacyCredentialLauncher.launch(intent)
            }
        )
    }

    DisposableEffect(Unit) {
        onDispose {
            activeSignal?.cancel()
            activeSignal = null
        }
    }

    LaunchedEffect(deviceLockAvailable) {
        if (deviceLockAvailable && !hasAutoPrompted) {
            hasAutoPrompted = true
            triggerPrompt()
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .padding(16.dp),
        contentAlignment = Alignment.Center
    ) {
        GlassCard(
            elevated = true,
            modifier = Modifier.widthIn(max = 420.dp)
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Surface(
                    shape = CircleShape,
                    color = palette.primaryAccent.copy(alpha = 0.20f),
                    modifier = Modifier.size(60.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.Lock,
                            contentDescription = null,
                            tint = palette.secondaryAccent,
                            modifier = Modifier.size(30.dp)
                        )
                    }
                }

                Text(
                    text = stringResource(R.string.device_lock_gate_title),
                    style = MaterialTheme.typography.titleLarge,
                    color = TextPrimary,
                    textAlign = TextAlign.Center
                )
                Text(
                    text = if (deviceLockAvailable) {
                        stringResource(R.string.device_lock_gate_subtitle)
                    } else {
                        stringResource(R.string.device_lock_subtitle_unavailable)
                    },
                    style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.sp),
                    color = TextSecondary,
                    textAlign = TextAlign.Center
                )

                errorMessage?.let { err ->
                    Text(
                        text = err,
                        style = MaterialTheme.typography.bodyMedium.copy(fontSize = 12.sp),
                        color = DangerCrimson,
                        textAlign = TextAlign.Center
                    )
                }

                Spacer(modifier = Modifier.height(4.dp))

                Button(
                    onClick = { triggerPrompt() },
                    enabled = deviceLockAvailable,
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = palette.primaryAccent),
                    modifier = Modifier
                        .fillMaxWidth()
                        .minimumInteractiveComponentSize()
                        .testTag("unlock_journal_device_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.VerifiedUser,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.device_lock_unlock_button),
                        color = Color.White,
                        style = MaterialTheme.typography.labelLarge
                    )
                }
            }
        }
    }
}
