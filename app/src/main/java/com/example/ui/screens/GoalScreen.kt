package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.GoalMilestoneEntity
import com.example.ui.IronWillUiState
import com.example.ui.components.GlassCard
import com.example.ui.components.ScrollTopFadeScrim
import com.example.ui.theme.LocalAppPalette
import com.example.ui.theme.OutfitFontFamily
import com.example.ui.theme.SuccessEmerald
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

@Composable
fun GoalScreen(
    uiState: IronWillUiState,
    onSelectGoal: (Int, String) -> Unit,
    onUpdateMilestoneTitle: (String) -> Unit,
    onAddCustomGoal: (Int, String, String) -> Unit,
    onDeleteCustomGoal: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalAppPalette.current
    var showAddGoalDialog by rememberSaveable { mutableStateOf(false) }
    var showEditMilestoneDialog by rememberSaveable { mutableStateOf(false) }

    val pct = (uiState.goalProgressFraction * 100f).toInt().coerceIn(0, 100)
    val isGoalReached = uiState.elapsed.days >= uiState.settings.activeGoalDays

    Column(
        modifier = modifier
            .fillMaxSize()
            .statusBarsPadding()
            .padding(horizontal = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 600.dp)
                .padding(top = 12.dp, bottom = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(end = 12.dp)
            ) {
                Text(
                    text = "Target Goals",
                    style = MaterialTheme.typography.headlineMedium,
                    color = TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "Set your horizon and conquer milestones",
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            FilledTonalButton(
                onClick = { showAddGoalDialog = true },
                colors = ButtonDefaults.filledTonalButtonColors(
                    containerColor = palette.primaryAccent.copy(alpha = 0.25f),
                    contentColor = TextPrimary
                ),
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("add_custom_goal_button")
            ) {
                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("Custom", maxLines = 1, softWrap = false)
            }
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 600.dp)
                .weight(1f)
        ) {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(top = 8.dp, bottom = 88.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // ACTIVE GOAL HERO CARD
                item {
                    GlassCard(elevated = true) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.weight(1f)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(46.dp)
                                        .clip(CircleShape)
                                        .background(palette.primaryAccent.copy(alpha = 0.22f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = if (isGoalReached) Icons.Rounded.CheckCircle else Icons.Rounded.Flag,
                                        contentDescription = null,
                                        tint = if (isGoalReached) SuccessEmerald else palette.primaryAccent
                                    )
                                }
                                Spacer(modifier = Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = if (isGoalReached) "MILESTONE CONQUERED" else "ACTIVE MILESTONE",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (isGoalReached) SuccessEmerald else palette.secondaryAccent
                                    )
                                    Text(
                                        text = uiState.settings.personalMilestoneTitle,
                                        style = MaterialTheme.typography.titleLarge,
                                        color = TextPrimary,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        IconButton(
                            onClick = { showEditMilestoneDialog = true },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("edit_milestone_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Edit,
                                contentDescription = "Edit personal milestone",
                                tint = TextSecondary
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.Bottom
                    ) {
                        Column {
                            Text(
                                text = "$pct%",
                                fontFamily = OutfitFontFamily,
                                fontWeight = FontWeight.Bold,
                                style = MaterialTheme.typography.displayMedium,
                                color = TextPrimary
                            )
                            Text(
                                text = "${uiState.elapsed.days} of ${uiState.settings.activeGoalDays} days completed",
                                style = MaterialTheme.typography.bodyMedium,
                                color = TextSecondary
                            )
                        }
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = Color.White.copy(alpha = 0.08f)
                        ) {
                            Text(
                                text = if (isGoalReached) "Completed!" else "${uiState.goalRemainingDays}d remaining",
                                style = MaterialTheme.typography.labelLarge,
                                color = if (isGoalReached) SuccessEmerald else palette.secondaryAccent,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    LinearProgressIndicator(
                        progress = { uiState.goalProgressFraction },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(10.dp)
                            .clip(RoundedCornerShape(50)),
                        color = if (isGoalReached) SuccessEmerald else palette.primaryAccent,
                        trackColor = Color.White.copy(alpha = 0.12f)
                    )
                }
            }

            item {
                Text(
                    text = "Select Target Duration",
                    style = MaterialTheme.typography.titleMedium,
                    color = TextPrimary,
                    modifier = Modifier.padding(top = 6.dp)
                )
            }

            items(uiState.goals, key = { it.id }) { goal ->
                GoalItemCard(
                    goal = goal,
                    currentDays = uiState.elapsed.days,
                    isActive = goal.targetDays == uiState.settings.activeGoalDays,
                    onClick = { onSelectGoal(goal.targetDays, goal.title) },
                    onDelete = if (goal.isCustom) {
                        { onDeleteCustomGoal(goal.id) }
                    } else {
                        null
                    }
                )
            }
        }
        ScrollTopFadeScrim(modifier = Modifier.align(Alignment.TopCenter))
    }
    }

    if (showAddGoalDialog) {
        AddCustomGoalDialog(
            onDismiss = { showAddGoalDialog = false },
            onSave = { days, title, desc ->
                onAddCustomGoal(days, title, desc)
                showAddGoalDialog = false
            }
        )
    }

    if (showEditMilestoneDialog) {
        EditMilestoneTitleDialog(
            initialTitle = uiState.settings.personalMilestoneTitle,
            onDismiss = { showEditMilestoneDialog = false },
            onSave = { title ->
                onUpdateMilestoneTitle(title)
                showEditMilestoneDialog = false
            }
        )
    }
}

@Composable
private fun GoalItemCard(
    goal: GoalMilestoneEntity,
    currentDays: Long,
    isActive: Boolean,
    onClick: () -> Unit,
    onDelete: (() -> Unit)?
) {
    val palette = LocalAppPalette.current
    val reached = currentDays >= goal.targetDays || goal.isCompleted
    val itemProgress = (currentDays.toFloat() / goal.targetDays.coerceAtLeast(1).toFloat()).coerceIn(0f, 1f)

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onClick)
            .testTag("goal_card_${goal.targetDays}"),
        shape = RoundedCornerShape(18.dp),
        color = if (isActive) palette.surfaceCardElevated else palette.surfaceCard,
        border = BorderStroke(
            width = if (isActive) 1.5.dp else 1.dp,
            color = when {
                isActive -> palette.primaryAccent
                reached -> SuccessEmerald.copy(alpha = 0.5f)
                else -> Color.White.copy(alpha = 0.08f)
            }
        )
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = if (isActive) {
                            palette.primaryAccent.copy(alpha = 0.25f)
                        } else {
                            Color.White.copy(alpha = 0.08f)
                        }
                    ) {
                        Text(
                            text = "${goal.targetDays}d",
                            style = MaterialTheme.typography.titleMedium,
                            color = if (isActive) palette.secondaryAccent else TextPrimary,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = goal.title,
                                style = MaterialTheme.typography.titleMedium,
                                color = TextPrimary,
                                modifier = Modifier.weight(1f, fill = false),
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (reached) {
                                Icon(
                                    imageVector = Icons.Rounded.CheckCircle,
                                    contentDescription = "Unlocked",
                                    tint = SuccessEmerald,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                        Text(
                            text = goal.description,
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextSecondary
                        )
                    }
                }
                if (onDelete != null) {
                    IconButton(
                        onClick = onDelete,
                        modifier = Modifier.minimumInteractiveComponentSize()
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.DeleteOutline,
                            contentDescription = "Delete custom goal",
                            tint = TextSecondary
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))
            LinearProgressIndicator(
                progress = { itemProgress },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(RoundedCornerShape(50)),
                color = if (reached) SuccessEmerald else palette.primaryAccent,
                trackColor = Color.White.copy(alpha = 0.08f)
            )
        }
    }
}

@Composable
private fun AddCustomGoalDialog(
    onDismiss: () -> Unit,
    onSave: (Int, String, String) -> Unit
) {
    val palette = LocalAppPalette.current
    var daysText by rememberSaveable { mutableStateOf("45") }
    var title by rememberSaveable { mutableStateOf("") }
    var description by rememberSaveable { mutableStateOf("") }
    var errorMsg by rememberSaveable { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = palette.surfaceCardElevated,
        titleContentColor = TextPrimary,
        textContentColor = TextSecondary,
        title = { Text("Create Custom Goal", style = MaterialTheme.typography.titleLarge) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = daysText,
                    onValueChange = {
                        daysText = it.filter { c -> c.isDigit() }
                        errorMsg = null
                    },
                    label = { Text("Target Days (1 - 3650)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    isError = errorMsg != null,
                    supportingText = errorMsg?.let { msg -> { Text(msg) } },
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Milestone Name") },
                    placeholder = { Text("e.g. 45-Day Iron Focus") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = { Text("Why this goal matters") },
                    maxLines = 2,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val days = daysText.toIntOrNull()
                    if (days == null || days < 1 || days > 3650) {
                        errorMsg = "Enter a number between 1 and 3650"
                    } else {
                        onSave(days, title, description)
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = palette.primaryAccent)
            ) {
                Text("Activate Goal", color = Color.White)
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
private fun EditMilestoneTitleDialog(
    initialTitle: String,
    onDismiss: () -> Unit,
    onSave: (String) -> Unit
) {
    val palette = LocalAppPalette.current
    var title by rememberSaveable { mutableStateOf(initialTitle) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = palette.surfaceCardElevated,
        titleContentColor = TextPrimary,
        title = { Text("Personal Milestone", style = MaterialTheme.typography.titleLarge) },
        text = {
            OutlinedTextField(
                value = title,
                onValueChange = { title = it },
                label = { Text("Milestone Purpose") },
                placeholder = { Text("e.g. Reclaim Mental Clarity") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
        },
        confirmButton = {
            Button(
                onClick = { onSave(title) },
                colors = ButtonDefaults.buttonColors(containerColor = palette.primaryAccent)
            ) {
                Text("Save", color = Color.White)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = TextSecondary)
            }
        }
    )
}
