package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.local.MyWhyEntity
import com.example.domain.MyWhySelector
import com.example.ui.IronWillUiState
import com.example.ui.components.GlassCard
import com.example.ui.theme.LocalAppPalette
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

@Composable
fun MyWhyScreen(
    uiState: IronWillUiState,
    onBack: () -> Unit,
    onAddReason: (text: String, emoji: String) -> Unit,
    onUpdateReason: (MyWhyEntity) -> Unit,
    onDeleteReason: (Long) -> Unit,
    onMoveReason: (Long, Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalAppPalette.current
    val reasons = uiState.myWhyReasons
    val canAddMore = reasons.size < MyWhySelector.MAX_MY_WHY_REASONS

    var showEditorDialog by rememberSaveable { mutableStateOf(false) }
    var editingReasonId by rememberSaveable { mutableStateOf<Long?>(null) }
    val editingReason = remember(editingReasonId, reasons) {
        editingReasonId?.let { id -> reasons.firstOrNull { it.id == id } }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 600.dp)
                .padding(top = 8.dp, bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = onBack,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("my_why_back_button")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = stringResource(R.string.my_why_back_cd),
                    tint = TextPrimary
                )
            }
            Spacer(modifier = Modifier.width(4.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.my_why_title),
                    style = MaterialTheme.typography.headlineMedium,
                    color = TextPrimary
                )
                Text(
                    text = stringResource(R.string.my_why_subtitle),
                    style = MaterialTheme.typography.bodyMedium.copy(fontSize = 12.sp),
                    color = TextSecondary
                )
            }
            Surface(
                shape = RoundedCornerShape(50),
                color = palette.primaryAccent.copy(alpha = 0.20f)
            ) {
                Text(
                    text = stringResource(R.string.my_why_count_label, reasons.size),
                    style = MaterialTheme.typography.labelLarge.copy(fontSize = 12.sp),
                    color = palette.secondaryAccent,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                )
            }
        }

        if (reasons.isEmpty()) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .widthIn(max = 600.dp)
                    .padding(24.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Icon(
                    imageVector = Icons.Rounded.Favorite,
                    contentDescription = null,
                    tint = palette.secondaryAccent.copy(alpha = 0.7f),
                    modifier = Modifier.size(52.dp)
                )
                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    text = stringResource(R.string.my_why_empty_title),
                    style = MaterialTheme.typography.titleLarge,
                    color = TextPrimary,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = stringResource(R.string.my_why_empty_message),
                    style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.sp),
                    color = TextSecondary,
                    textAlign = TextAlign.Center
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 600.dp)
                    .weight(1f),
                contentPadding = PaddingValues(bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                itemsIndexed(reasons, key = { _, item -> item.id }) { index, reason ->
                    GlassCard {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (reason.emoji.isNotBlank()) {
                                Text(
                                    text = reason.emoji,
                                    fontSize = 24.sp,
                                    modifier = Modifier.padding(end = 10.dp)
                                )
                            }
                            Text(
                                text = reason.text,
                                style = MaterialTheme.typography.bodyLarge.copy(fontSize = 15.sp),
                                fontWeight = FontWeight.Medium,
                                color = TextPrimary,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            IconButton(
                                onClick = { onMoveReason(reason.id, true) },
                                enabled = index > 0,
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("my_why_move_up_${reason.id}")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.KeyboardArrowUp,
                                    contentDescription = stringResource(R.string.my_why_move_up_cd),
                                    tint = if (index > 0) TextPrimary else TextSecondary.copy(alpha = 0.35f)
                                )
                            }
                            IconButton(
                                onClick = { onMoveReason(reason.id, false) },
                                enabled = index < reasons.lastIndex,
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("my_why_move_down_${reason.id}")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.KeyboardArrowDown,
                                    contentDescription = stringResource(R.string.my_why_move_down_cd),
                                    tint = if (index < reasons.lastIndex) TextPrimary else TextSecondary.copy(alpha = 0.35f)
                                )
                            }
                            IconButton(
                                onClick = {
                                    editingReasonId = reason.id
                                    showEditorDialog = true
                                },
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("my_why_edit_${reason.id}")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Edit,
                                    contentDescription = stringResource(R.string.my_why_edit_cd),
                                    tint = TextSecondary
                                )
                            }
                            IconButton(
                                onClick = { onDeleteReason(reason.id) },
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("my_why_delete_${reason.id}")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.DeleteOutline,
                                    contentDescription = stringResource(R.string.my_why_delete_cd),
                                    tint = TextSecondary
                                )
                            }
                        }
                    }
                }
            }
        }

        Button(
            onClick = {
                editingReasonId = null
                showEditorDialog = true
            },
            enabled = canAddMore,
            colors = ButtonDefaults.buttonColors(containerColor = palette.primaryAccent),
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 600.dp)
                .padding(vertical = 12.dp)
                .minimumInteractiveComponentSize()
                .testTag("my_why_add_button")
        ) {
            Icon(
                imageVector = Icons.Rounded.Add,
                contentDescription = null,
                tint = Color.White
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = if (canAddMore) {
                    stringResource(R.string.my_why_add_reason)
                } else {
                    stringResource(R.string.my_why_limit_reached)
                },
                color = Color.White,
                fontSize = 14.sp
            )
        }
    }

    if (showEditorDialog) {
        MyWhyEditorDialog(
            initialReason = editingReason,
            onDismiss = {
                showEditorDialog = false
                editingReasonId = null
            },
            onSave = { text, emoji ->
                val existing = editingReason
                if (existing == null) {
                    onAddReason(text, emoji)
                } else {
                    onUpdateReason(existing.copy(text = text, emoji = emoji))
                }
                showEditorDialog = false
                editingReasonId = null
            }
        )
    }
}

@Composable
private fun MyWhyEditorDialog(
    initialReason: MyWhyEntity?,
    onDismiss: () -> Unit,
    onSave: (text: String, emoji: String) -> Unit
) {
    val palette = LocalAppPalette.current
    var text by rememberSaveable { mutableStateOf(initialReason?.text ?: "") }
    var emoji by rememberSaveable { mutableStateOf(initialReason?.emoji ?: "") }
    val presetEmojis = listOf("", "🛡️", "🔥", "💪", "🧠", "❤️", "🌅", "🏆", "🌱")

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = palette.surfaceCardElevated,
        titleContentColor = TextPrimary,
        textContentColor = TextSecondary,
        title = {
            Text(
                text = if (initialReason == null) {
                    stringResource(R.string.my_why_add_reason)
                } else {
                    stringResource(R.string.my_why_edit_reason)
                },
                style = MaterialTheme.typography.titleLarge
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = stringResource(R.string.my_why_emoji_label),
                    style = MaterialTheme.typography.labelLarge.copy(fontSize = 13.sp),
                    color = TextPrimary
                )
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(presetEmojis) { candidate ->
                        val selected = emoji == candidate
                        Surface(
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { emoji = candidate },
                            shape = RoundedCornerShape(12.dp),
                            color = if (selected) palette.primaryAccent.copy(alpha = 0.28f) else Color.White.copy(alpha = 0.06f),
                            border = BorderStroke(
                                1.dp,
                                if (selected) palette.primaryAccent else Color.White.copy(alpha = 0.14f)
                            )
                        ) {
                            Text(
                                text = candidate.ifBlank { "None" },
                                fontSize = if (candidate.isBlank()) 13.sp else 18.sp,
                                color = TextPrimary,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = text,
                    onValueChange = { if (it.length <= 160) text = it },
                    label = { Text(stringResource(R.string.my_why_text_label)) },
                    placeholder = { Text(stringResource(R.string.my_why_text_hint)) },
                    minLines = 2,
                    maxLines = 4,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("my_why_text_input")
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(text, emoji) },
                enabled = text.trim().isNotEmpty(),
                colors = ButtonDefaults.buttonColors(containerColor = palette.primaryAccent),
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("my_why_save_button")
            ) {
                Text(stringResource(R.string.my_why_save), color = Color.White, fontSize = 14.sp)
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
