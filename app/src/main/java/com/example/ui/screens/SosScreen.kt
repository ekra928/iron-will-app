package com.example.ui.screens

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SelfImprovement
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.domain.BreathingPhase
import com.example.domain.SosBreathingCalculator
import com.example.ui.IronWillUiState
import com.example.ui.components.GlassCard
import com.example.ui.components.ResetStreakConfirmationDialog
import com.example.ui.theme.DangerCrimson
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalAppPalette
import com.example.ui.theme.OutfitFontFamily
import com.example.ui.theme.SuccessEmerald
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import java.util.Locale
import kotlinx.coroutines.delay

@Composable
fun SosScreen(
    uiState: IronWillUiState,
    onClose: () -> Unit,
    onResetStreak: (String) -> Unit,
    onAddAction: (String) -> Unit,
    onUpdateAction: (Int, String) -> Unit,
    onDeleteAction: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalAppPalette.current
    val reduceMotion = uiState.settings.reduceMotion

    // a) 60s guided breathing state
    var breathingElapsedMs by rememberSaveable { mutableLongStateOf(0L) }
    var breathingRunning by rememberSaveable { mutableStateOf(true) }

    // b) My Why single-item index
    var whyIndex by rememberSaveable { mutableIntStateOf(0) }
    val reasons = uiState.myWhyReasons
    val clampedWhyIndex = if (reasons.isEmpty()) 0 else whyIndex.coerceIn(0, reasons.lastIndex)

    // c) Editable alternative actions dialog state
    var showAddActionDialog by rememberSaveable { mutableStateOf(false) }
    var editingActionIndex by rememberSaveable { mutableStateOf<Int?>(null) }

    // d) 10-minute Urge Surfing timer (600 seconds)
    val totalSurfSeconds = 600
    var surfRemainingSeconds by rememberSaveable { mutableIntStateOf(totalSurfSeconds) }
    var surfRunning by rememberSaveable { mutableStateOf(false) }

    // e) Reset flow confirmation
    var showResetConfirm by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(breathingRunning, breathingElapsedMs >= SosBreathingCalculator.SESSION_DURATION_MILLIS) {
        if (!breathingRunning) return@LaunchedEffect
        var lastTick = System.currentTimeMillis()
        while (breathingRunning && breathingElapsedMs < SosBreathingCalculator.SESSION_DURATION_MILLIS) {
            delay(50L)
            val now = System.currentTimeMillis()
            val delta = (now - lastTick).coerceAtLeast(0L)
            lastTick = now
            breathingElapsedMs = (breathingElapsedMs + delta).coerceAtMost(SosBreathingCalculator.SESSION_DURATION_MILLIS)
            if (breathingElapsedMs >= SosBreathingCalculator.SESSION_DURATION_MILLIS) {
                breathingRunning = false
            }
        }
    }

    LaunchedEffect(surfRunning) {
        if (!surfRunning) return@LaunchedEffect
        while (surfRunning && surfRemainingSeconds > 0) {
            delay(1000L)
            surfRemainingSeconds = (surfRemainingSeconds - 1).coerceAtLeast(0)
            if (surfRemainingSeconds == 0) {
                surfRunning = false
            }
        }
    }

    val breathingStep = remember(breathingElapsedMs, reduceMotion) {
        SosBreathingCalculator.calculateStep(breathingElapsedMs, reduceMotion)
    }

    val circleFraction = if (reduceMotion) {
        0.78f
    } else {
        val animated by animateFloatAsState(
            targetValue = breathingStep.targetRadiusFraction,
            animationSpec = tween(durationMillis = 120),
            label = "breathing_circle_radius"
        )
        animated
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Header Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 600.dp)
                .padding(top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.sos_title),
                    style = MaterialTheme.typography.headlineMedium,
                    color = TextPrimary
                )
                Text(
                    text = stringResource(R.string.sos_subtitle),
                    style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.sp),
                    color = TextSecondary
                )
            }
            IconButton(
                onClick = onClose,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("sos_close_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = stringResource(R.string.sos_close_cd),
                    tint = TextPrimary
                )
            }
        }

        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 600.dp)
                .weight(1f),
            contentPadding = PaddingValues(vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // a) 60-second Guided Breathing (4s inhale / 4s hold / 6s exhale)
            item {
                GlassCard(elevated = true) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.sos_breathing_title),
                                style = MaterialTheme.typography.titleMedium,
                                color = TextPrimary
                            )
                            Text(
                                text = stringResource(R.string.sos_breathing_cadence),
                                style = MaterialTheme.typography.bodyMedium.copy(fontSize = 12.sp),
                                color = palette.secondaryAccent
                            )
                        }
                        Text(
                            text = String.format(
                                Locale.getDefault(),
                                "00:%02d",
                                breathingStep.sessionSecondsRemaining
                            ),
                            fontFamily = JetBrainsMonoFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 18.sp,
                            color = TextPrimary
                        )
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(172.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Canvas(modifier = Modifier.size(164.dp)) {
                            val maxRadius = size.minDimension / 2f
                            drawCircle(
                                color = palette.primaryAccent.copy(alpha = 0.14f),
                                radius = maxRadius
                            )
                            drawCircle(
                                brush = Brush.radialGradient(
                                    colors = listOf(
                                        palette.secondaryAccent.copy(alpha = 0.45f),
                                        palette.primaryAccent.copy(alpha = 0.30f)
                                    )
                                ),
                                radius = maxRadius * circleFraction
                            )
                        }
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            val phaseText = when {
                                breathingStep.isFinished -> stringResource(R.string.sos_phase_complete)
                                breathingStep.phase == BreathingPhase.INHALE -> stringResource(R.string.sos_phase_inhale)
                                breathingStep.phase == BreathingPhase.HOLD -> stringResource(R.string.sos_phase_hold)
                                else -> stringResource(R.string.sos_phase_exhale)
                            }
                            Text(
                                text = phaseText,
                                fontFamily = OutfitFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 22.sp,
                                color = TextPrimary
                            )
                            if (!breathingStep.isFinished) {
                                Text(
                                    text = "${breathingStep.phaseSecondsRemaining}s",
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 16.sp,
                                    color = palette.secondaryAccent
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                if (breathingStep.isFinished) {
                                    breathingElapsedMs = 0L
                                    breathingRunning = true
                                } else {
                                    breathingRunning = !breathingRunning
                                }
                            },
                            modifier = Modifier
                                .weight(1f)
                                .minimumInteractiveComponentSize()
                                .testTag("sos_breathing_toggle"),
                            border = BorderStroke(1.dp, palette.secondaryAccent.copy(alpha = 0.45f))
                        ) {
                            Icon(
                                imageVector = if (breathingRunning) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                contentDescription = null,
                                tint = palette.secondaryAccent
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = if (breathingRunning) {
                                    stringResource(R.string.sos_breathing_pause)
                                } else {
                                    stringResource(R.string.sos_breathing_resume)
                                },
                                fontSize = 14.sp,
                                color = TextPrimary
                            )
                        }

                        TextButton(
                            onClick = {
                                breathingElapsedMs = 0L
                                breathingRunning = true
                            },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("sos_breathing_restart")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Refresh,
                                contentDescription = null,
                                tint = TextSecondary,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = stringResource(R.string.sos_breathing_restart),
                                fontSize = 13.sp,
                                color = TextSecondary
                            )
                        }
                    }
                }
            }

            // b) My Why reasons (one at a time, only if any exist)
            if (reasons.isNotEmpty()) {
                item {
                    val activeReason = reasons[clampedWhyIndex]
                    GlassCard {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = stringResource(R.string.sos_why_title),
                                style = MaterialTheme.typography.titleMedium,
                                color = palette.secondaryAccent
                            )
                            if (reasons.size > 1) {
                                Text(
                                    text = stringResource(R.string.sos_why_index, clampedWhyIndex + 1, reasons.size),
                                    style = MaterialTheme.typography.bodyMedium.copy(fontSize = 12.sp),
                                    color = TextSecondary
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(10.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            if (reasons.size > 1) {
                                IconButton(
                                    onClick = {
                                        whyIndex = if (clampedWhyIndex == 0) reasons.lastIndex else clampedWhyIndex - 1
                                    },
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("sos_why_prev")
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowLeft,
                                        contentDescription = stringResource(R.string.sos_why_prev_cd),
                                        tint = TextPrimary
                                    )
                                }
                            }

                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(vertical = 4.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                if (activeReason.emoji.isNotBlank()) {
                                    Text(
                                        text = activeReason.emoji,
                                        fontSize = 26.sp,
                                        textAlign = TextAlign.Center
                                    )
                                    Spacer(modifier = Modifier.height(4.dp))
                                }
                                Text(
                                    text = activeReason.text,
                                    style = MaterialTheme.typography.bodyLarge.copy(fontSize = 15.sp),
                                    color = TextPrimary,
                                    textAlign = TextAlign.Center
                                )
                            }

                            if (reasons.size > 1) {
                                IconButton(
                                    onClick = {
                                        whyIndex = (clampedWhyIndex + 1) % reasons.size
                                    },
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("sos_why_next")
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                                        contentDescription = stringResource(R.string.sos_why_next_cd),
                                        tint = TextPrimary
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // c) Short editable list of alternative actions
            item {
                GlassCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.sos_actions_title),
                                style = MaterialTheme.typography.titleMedium,
                                color = TextPrimary
                            )
                            Text(
                                text = stringResource(R.string.sos_actions_subtitle),
                                style = MaterialTheme.typography.bodyMedium.copy(fontSize = 12.sp),
                                color = TextSecondary
                            )
                        }
                        TextButton(
                            onClick = { showAddActionDialog = true },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("sos_add_action_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Add,
                                contentDescription = null,
                                tint = palette.secondaryAccent,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = stringResource(R.string.sos_actions_add),
                                fontSize = 13.sp,
                                color = palette.secondaryAccent
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    val actions = uiState.settings.sosActions
                    if (actions.isEmpty()) {
                        Text(
                            text = stringResource(R.string.sos_actions_empty),
                            style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.sp),
                            color = TextSecondary
                        )
                    } else {
                        actions.forEachIndexed { idx, action ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "• $action",
                                    style = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.sp),
                                    color = TextPrimary,
                                    modifier = Modifier.weight(1f)
                                )
                                IconButton(
                                    onClick = { editingActionIndex = idx },
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("sos_edit_action_$idx")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Edit,
                                        contentDescription = stringResource(R.string.sos_actions_edit_cd),
                                        tint = TextSecondary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                                IconButton(
                                    onClick = { onDeleteAction(idx) },
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("sos_delete_action_$idx")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.DeleteOutline,
                                        contentDescription = stringResource(R.string.sos_actions_delete_cd),
                                        tint = TextSecondary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                            if (idx < actions.lastIndex) {
                                HorizontalDivider(color = Color.White.copy(alpha = 0.08f))
                            }
                        }
                    }
                }
            }

            // d) 10-minute Urge Surfing timer
            item {
                val minutesLeft = surfRemainingSeconds / 60
                val secondsLeft = surfRemainingSeconds % 60
                val surfProgress = 1f - (surfRemainingSeconds.toFloat() / totalSurfSeconds.toFloat())

                GlassCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.SelfImprovement,
                                contentDescription = null,
                                tint = palette.secondaryAccent
                            )
                            Text(
                                text = stringResource(R.string.sos_timer_title),
                                style = MaterialTheme.typography.titleMedium,
                                color = TextPrimary
                            )
                        }
                        Text(
                            text = String.format(Locale.getDefault(), "%02d:%02d", minutesLeft, secondsLeft),
                            fontFamily = JetBrainsMonoFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 20.sp,
                            color = if (surfRemainingSeconds == 0) SuccessEmerald else palette.secondaryAccent
                        )
                    }

                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = if (surfRemainingSeconds == 0) {
                            stringResource(R.string.sos_timer_finished)
                        } else {
                            stringResource(R.string.sos_timer_gentle_message)
                        },
                        style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.sp),
                        color = TextSecondary
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    LinearProgressIndicator(
                        progress = { surfProgress.coerceIn(0f, 1f) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(8.dp)
                            .clip(RoundedCornerShape(50)),
                        color = if (surfRemainingSeconds == 0) SuccessEmerald else palette.primaryAccent,
                        trackColor = Color.White.copy(alpha = 0.12f)
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Button(
                            onClick = {
                                if (surfRemainingSeconds == 0) {
                                    surfRemainingSeconds = totalSurfSeconds
                                    surfRunning = true
                                } else {
                                    surfRunning = !surfRunning
                                }
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = palette.primaryAccent),
                            modifier = Modifier
                                .weight(1f)
                                .minimumInteractiveComponentSize()
                                .testTag("sos_urge_timer_toggle")
                        ) {
                            Text(
                                text = if (surfRunning) {
                                    stringResource(R.string.sos_timer_pause)
                                } else {
                                    stringResource(R.string.sos_timer_start)
                                },
                                fontSize = 14.sp,
                                color = Color.White
                            )
                        }
                        TextButton(
                            onClick = {
                                surfRunning = false
                                surfRemainingSeconds = totalSurfSeconds
                            },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("sos_urge_timer_reset")
                        ) {
                            Text(
                                text = stringResource(R.string.sos_timer_reset),
                                fontSize = 13.sp,
                                color = TextSecondary
                            )
                        }
                    }
                }
            }
        }

        // e) Bottom Exit Actions ("I'm okay now" / "I slipped")
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 600.dp)
                .padding(vertical = 12.dp),
            color = Color.Transparent
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                OutlinedButton(
                    onClick = { showResetConfirm = true },
                    border = BorderStroke(1.dp, DangerCrimson.copy(alpha = 0.55f)),
                    modifier = Modifier
                        .weight(1f)
                        .minimumInteractiveComponentSize()
                        .testTag("sos_slipped_button")
                ) {
                    Text(
                        text = stringResource(R.string.sos_slipped),
                        fontSize = 14.sp,
                        color = DangerCrimson
                    )
                }

                Button(
                    onClick = onClose,
                    colors = ButtonDefaults.buttonColors(containerColor = SuccessEmerald),
                    modifier = Modifier
                        .weight(1.3f)
                        .minimumInteractiveComponentSize()
                        .testTag("sos_okay_button")
                ) {
                    Text(
                        text = stringResource(R.string.sos_okay_now),
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Color(0xFF06281E)
                    )
                }
            }
        }
    }

    if (showAddActionDialog) {
        SosActionEditDialog(
            title = stringResource(R.string.sos_actions_add_title),
            initialText = "",
            onDismiss = { showAddActionDialog = false },
            onSave = { text ->
                onAddAction(text)
                showAddActionDialog = false
            }
        )
    }

    editingActionIndex?.let { index ->
        val existingText = uiState.settings.sosActions.getOrNull(index)
        if (existingText != null) {
            SosActionEditDialog(
                title = stringResource(R.string.sos_actions_edit_title),
                initialText = existingText,
                onDismiss = { editingActionIndex = null },
                onSave = { text ->
                    onUpdateAction(index, text)
                    editingActionIndex = null
                }
            )
        } else {
            editingActionIndex = null
        }
    }

    if (showResetConfirm) {
        ResetStreakConfirmationDialog(
            elapsed = uiState.elapsed,
            myWhyReasons = uiState.myWhyReasons,
            onDismiss = { showResetConfirm = false },
            onConfirmReset = { note ->
                onResetStreak(note)
                showResetConfirm = false
                onClose()
            }
        )
    }
}

@Composable
private fun SosActionEditDialog(
    title: String,
    initialText: String,
    onDismiss: () -> Unit,
    onSave: (String) -> Unit
) {
    val palette = LocalAppPalette.current
    var text by rememberSaveable { mutableStateOf(initialText) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = palette.surfaceCardElevated,
        titleContentColor = TextPrimary,
        textContentColor = TextSecondary,
        title = { Text(title, style = MaterialTheme.typography.titleLarge) },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { if (it.length <= 80) text = it },
                label = { Text(stringResource(R.string.sos_actions_field_label)) },
                placeholder = { Text(stringResource(R.string.sos_actions_field_hint)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
        },
        confirmButton = {
            Button(
                onClick = { onSave(text) },
                enabled = text.trim().isNotEmpty(),
                colors = ButtonDefaults.buttonColors(containerColor = palette.primaryAccent),
                modifier = Modifier.minimumInteractiveComponentSize()
            ) {
                Text("Save", color = Color.White, fontSize = 14.sp)
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.minimumInteractiveComponentSize()
            ) {
                Text("Cancel", color = TextSecondary, fontSize = 14.sp)
            }
        }
    )
}
