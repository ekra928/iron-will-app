package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.local.MyWhyEntity
import com.example.domain.ElapsedStreakTime
import com.example.ui.theme.DangerCrimson
import com.example.ui.theme.LocalAppPalette
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

@Composable
fun ResetStreakConfirmationDialog(
    elapsed: ElapsedStreakTime,
    myWhyReasons: List<MyWhyEntity>,
    onDismiss: () -> Unit,
    onConfirmReset: (String) -> Unit
) {
    val palette = LocalAppPalette.current
    var resetReasonNote by rememberSaveable { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = palette.surfaceCardElevated,
        titleContentColor = TextPrimary,
        textContentColor = TextSecondary,
        title = {
            Text(
                text = stringResource(R.string.reset_streak_title),
                style = MaterialTheme.typography.titleLarge
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = "Your current ${elapsed.days}d ${elapsed.hours}h streak will be saved to Story history, and the timer will restart from zero.",
                    style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.sp)
                )

                if (myWhyReasons.isNotEmpty()) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = palette.primaryAccent.copy(alpha = 0.14f),
                        border = BorderStroke(1.dp, palette.secondaryAccent.copy(alpha = 0.35f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = stringResource(R.string.reset_remember_why_header),
                                style = MaterialTheme.typography.labelLarge.copy(fontSize = 13.sp),
                                color = palette.secondaryAccent,
                                fontWeight = FontWeight.SemiBold
                            )
                            myWhyReasons.take(3).forEach { reason ->
                                Row(
                                    verticalAlignment = Alignment.Top,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    if (reason.emoji.isNotBlank()) {
                                        Text(
                                            text = reason.emoji,
                                            fontSize = 14.sp
                                        )
                                    }
                                    Text(
                                        text = reason.text,
                                        style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.sp),
                                        color = TextPrimary
                                    )
                                }
                            }
                        }
                    }
                }

                OutlinedTextField(
                    value = resetReasonNote,
                    onValueChange = { resetReasonNote = it },
                    label = { Text("Trigger / Reflection (optional)") },
                    placeholder = { Text("What happened? What will you do next time?") },
                    maxLines = 3,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val note = resetReasonNote
                    resetReasonNote = ""
                    onConfirmReset(note)
                },
                colors = ButtonDefaults.buttonColors(containerColor = DangerCrimson),
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("confirm_reset_button")
            ) {
                Text("Confirm Reset", color = Color.White, fontSize = 14.sp)
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.minimumInteractiveComponentSize()
            ) {
                Text("Stay Strong", color = TextPrimary, fontSize = 14.sp)
            }
        }
    )
}
