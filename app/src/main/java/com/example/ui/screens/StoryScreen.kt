package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Assessment
import androidx.compose.material.icons.rounded.AutoStories
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.FloatingActionButton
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
import androidx.compose.runtime.mutableIntStateOf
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.local.JournalEntryEntity
import com.example.data.local.StreakRecordEntity
import com.example.domain.DisciplineCatalog
import com.example.security.JournalCryptoManager
import com.example.ui.IronWillUiState
import com.example.ui.components.DeviceLockGate
import com.example.ui.components.GlassCard
import com.example.ui.theme.LocalAppPalette
import com.example.ui.theme.SuccessEmerald
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.util.ClipboardHelper

@Composable
fun StoryScreen(
    uiState: IronWillUiState,
    onAddJournalEntry: (title: String, content: String, category: String, mood: String) -> Unit,
    onUpdateJournalEntry: (JournalEntryEntity) -> Unit,
    onDeleteJournalEntry: (Long) -> Unit,
    onDeleteStreakRecord: (Long) -> Unit,
    onBiometricUnlocked: () -> Unit,
    onExternalPromptLaunched: () -> Unit = {},
    onLockNow: () -> Unit,
    onTouchSession: () -> Unit = {},
    onOpenCalendar: () -> Unit,
    onOpenReports: () -> Unit,
    onOpenMyWhy: () -> Unit,
    onShowMessage: (String) -> Unit,
    resumeTick: Int = 0,
    modifier: Modifier = Modifier
) {
    val palette = LocalAppPalette.current
    val context = LocalContext.current
    var selectedSection by rememberSaveable { mutableIntStateOf(0) } // 0 = Journal, 1 = Streak History
    var selectedCategoryFilter by rememberSaveable { mutableStateOf("All") }
    var showEditorDialog by rememberSaveable { mutableStateOf(false) }
    var editingEntryId by rememberSaveable { mutableStateOf<Long?>(null) }
    val editingEntry = remember(editingEntryId, uiState.journalEntries) {
        editingEntryId?.let { id -> uiState.journalEntries.firstOrNull { it.id == id } }
    }

    val categories = listOf("All", "Note", "Victory", "Urge Overcome", "Reflection")
    val filteredJournal = remember(uiState.journalEntries, selectedCategoryFilter) {
        if (selectedCategoryFilter == "All") {
            uiState.journalEntries
        } else {
            uiState.journalEntries.filter { it.category == selectedCategoryFilter }
        }
    }

    val journalLocked = uiState.settings.deviceLockEnabled && !uiState.isJournalUnlocked

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 600.dp)
                .padding(horizontal = 20.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 12.dp, bottom = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Your Story",
                        style = MaterialTheme.typography.headlineMedium,
                        color = TextPrimary
                    )
                    Text(
                        text = "Journal your thoughts, victories, and past streaks",
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextSecondary
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = onOpenCalendar,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("story_calendar_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.CalendarMonth,
                            contentDescription = "Open Calendar Heatmap",
                            tint = palette.secondaryAccent
                        )
                    }
                    IconButton(
                        onClick = onOpenReports,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("story_reports_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Assessment,
                            contentDescription = "Open Progress Reports",
                            tint = palette.secondaryAccent
                        )
                    }
                    if (uiState.settings.deviceLockEnabled && uiState.isJournalUnlocked) {
                        IconButton(
                            onClick = onLockNow,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("lock_journal_now_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Lock,
                                contentDescription = "Lock Private Journal",
                                tint = TextPrimary
                            )
                        }
                    }
                }
            }

            // Summary Stats
            GlassCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    StoryStat("Entries", "${uiState.journalEntries.size}", Modifier.weight(1f))
                    StoryStat("Past Streaks", "${uiState.streakHistory.size}", Modifier.weight(1f))
                    StoryStat(
                        "Best Streak",
                        DisciplineCatalog.formatDurationReadable(uiState.bestStreakMillis),
                        Modifier.weight(1.2f)
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Quick link to My Why reasons
            Surface(
                onClick = onOpenMyWhy,
                modifier = Modifier
                    .fillMaxWidth()
                    .minimumInteractiveComponentSize()
                    .testTag("story_my_why_button"),
                shape = RoundedCornerShape(14.dp),
                color = palette.surfaceCard,
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.10f))
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Favorite,
                            contentDescription = stringResource(R.string.my_why_story_button_cd),
                            tint = palette.secondaryAccent,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = "${stringResource(R.string.my_why_story_button)} (${uiState.myWhyReasons.size}/10)",
                            style = MaterialTheme.typography.labelLarge.copy(fontSize = 14.sp),
                            color = TextPrimary
                        )
                    }
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                        contentDescription = null,
                        tint = TextSecondary
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Section Switcher (Journal vs Streak History)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                SectionTabButton(
                    label = "Journal (${uiState.journalEntries.size})",
                    icon = Icons.Rounded.AutoStories,
                    selected = selectedSection == 0,
                    onClick = { selectedSection = 0 },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("story_tab_journal")
                )
                SectionTabButton(
                    label = "History (${uiState.streakHistory.size})",
                    icon = Icons.Rounded.History,
                    selected = selectedSection == 1,
                    onClick = { selectedSection = 1 },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("story_tab_history")
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            if (selectedSection == 0) {
                if (journalLocked) {
                    DeviceLockGate(
                        onDeviceUnlocked = onBiometricUnlocked,
                        onExternalPromptLaunched = onExternalPromptLaunched,
                        resumeTick = resumeTick,
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                    )
                } else {
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        items(categories) { category ->
                            FilterChip(
                                selected = selectedCategoryFilter == category,
                                onClick = {
                                    onTouchSession()
                                    selectedCategoryFilter = category
                                },
                                label = { Text(category) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = palette.primaryAccent.copy(alpha = 0.28f),
                                    selectedLabelColor = TextPrimary,
                                    containerColor = Color.White.copy(alpha = 0.06f),
                                    labelColor = TextSecondary
                                )
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(8.dp))

                    if (uiState.unrecoverableJournalCount > 0) {
                        GlassCard(elevated = true) {
                            Text(
                                text = "${uiState.unrecoverableJournalCount} encrypted journal entry/entries unavailable",
                                style = MaterialTheme.typography.titleSmall,
                                color = palette.secondaryAccent
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "The Android Keystore key for those entries is missing or corrupted, so they cannot be decrypted on this installation. Restore from a previously exported JSON backup in Settings to recover them.",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary
                            )
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                    }

                    if (filteredJournal.isEmpty()) {
                        EmptyStoryPlaceholder(
                            icon = Icons.Rounded.AutoStories,
                            title = "Your Journal Awaits",
                            message = "Tap the + button to capture daily reflections, urges defeated, or victories.",
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f)
                        )
                    } else {
                        LazyColumn(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f),
                            contentPadding = PaddingValues(bottom = 88.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            items(filteredJournal, key = { it.id }) { entry ->
                                JournalEntryCard(
                                    entry = entry,
                                    onCopy = {
                                        onTouchSession()
                                        val copyBody = buildString {
                                            append(entry.title)
                                            if (entry.content.isNotBlank()) {
                                                append("\n\n")
                                                append(entry.content)
                                            }
                                        }
                                        ClipboardHelper.copyText(
                                            context = context,
                                            label = "Journal Entry",
                                            text = copyBody,
                                            isSensitive = true
                                        )
                                        onShowMessage("Journal entry copied to clipboard.")
                                    },
                                    onEdit = {
                                        onTouchSession()
                                        editingEntryId = entry.id
                                        showEditorDialog = true
                                    },
                                    onDelete = {
                                        onTouchSession()
                                        onDeleteJournalEntry(entry.id)
                                    }
                                )
                            }
                        }
                    }
                }
            } else {
                if (uiState.streakHistory.isEmpty()) {
                    EmptyStoryPlaceholder(
                        icon = Icons.Rounded.History,
                        title = "No Past Streaks Yet",
                        message = "Whenever you reset your active streak, the completed run is archived here with your peak rank.",
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        contentPadding = PaddingValues(bottom = 88.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        items(uiState.streakHistory, key = { it.id }) { record ->
                            StreakRecordCard(
                                record = record,
                                onDelete = { onDeleteStreakRecord(record.id) }
                            )
                        }
                    }
                }
            }
        }

        if (selectedSection == 0 && !journalLocked) {
            FloatingActionButton(
                onClick = {
                    onTouchSession()
                    editingEntryId = null
                    showEditorDialog = true
                },
                containerColor = palette.primaryAccent,
                contentColor = Color.White,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(20.dp)
                    .testTag("add_journal_fab")
            ) {
                Icon(Icons.Rounded.Add, contentDescription = "Write Journal Entry")
            }
        }
    }

    if (showEditorDialog) {
        JournalEditorDialog(
            initialEntry = editingEntry,
            onDismiss = {
                showEditorDialog = false
                editingEntryId = null
            },
            onSave = { title, content, category, mood ->
                val existing = editingEntry
                if (existing == null) {
                    onAddJournalEntry(title, content, category, mood)
                } else {
                    onUpdateJournalEntry(
                        existing.copy(
                            title = title.trim().ifEmpty { "Daily Reflection" },
                            content = content.trim(),
                            category = category,
                            mood = mood
                        )
                    )
                }
                showEditorDialog = false
                editingEntryId = null
            }
        )
    }
}

@Composable
private fun StoryStat(label: String, value: String, modifier: Modifier = Modifier) {
    Column(modifier = modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(text = value, style = MaterialTheme.typography.titleMedium, color = TextPrimary)
        Text(text = label, style = MaterialTheme.typography.labelSmall, color = TextSecondary)
    }
}

@Composable
private fun SectionTabButton(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalAppPalette.current
    Surface(
        onClick = onClick,
        modifier = modifier.minimumInteractiveComponentSize(),
        shape = RoundedCornerShape(14.dp),
        color = if (selected) palette.primaryAccent.copy(alpha = 0.28f) else palette.surfaceCard,
        border = BorderStroke(
            1.dp,
            if (selected) palette.primaryAccent else Color.White.copy(alpha = 0.10f)
        )
    ) {
        Row(
            modifier = Modifier.padding(vertical = 12.dp, horizontal = 12.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (selected) palette.secondaryAccent else TextSecondary,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = if (selected) TextPrimary else TextSecondary
            )
        }
    }
}

@Composable
private fun JournalEntryCard(
    entry: JournalEntryEntity,
    onCopy: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    val palette = LocalAppPalette.current
    val isUnrecoverable = entry.title == JournalCryptoManager.UNRECOVERABLE_TITLE
    GlassCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f)
            ) {
                Surface(
                    shape = RoundedCornerShape(50),
                    color = palette.primaryAccent.copy(alpha = 0.22f)
                ) {
                    Text(
                        text = if (isUnrecoverable) "Key Unavailable" else entry.category,
                        style = MaterialTheme.typography.labelSmall,
                        color = palette.secondaryAccent,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
                Surface(
                    shape = RoundedCornerShape(50),
                    color = Color.White.copy(alpha = 0.08f)
                ) {
                    Text(
                        text = "Day ${entry.streakDaysAtTime} • ${entry.mood}",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextSecondary,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }
            Row {
                if (!isUnrecoverable) {
                    IconButton(
                        onClick = onCopy,
                        modifier = Modifier.minimumInteractiveComponentSize()
                    ) {
                        Icon(Icons.Rounded.ContentCopy, contentDescription = "Copy entry", tint = TextSecondary, modifier = Modifier.size(18.dp))
                    }
                    IconButton(
                        onClick = onEdit,
                        modifier = Modifier.minimumInteractiveComponentSize()
                    ) {
                        Icon(Icons.Rounded.Edit, contentDescription = "Edit entry", tint = TextSecondary, modifier = Modifier.size(18.dp))
                    }
                }
                IconButton(
                    onClick = onDelete,
                    modifier = Modifier.minimumInteractiveComponentSize()
                ) {
                    Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete entry", tint = TextSecondary, modifier = Modifier.size(18.dp))
                }
            }
        }
        Spacer(modifier = Modifier.height(6.dp))
        SelectionContainer {
            Column {
                Text(
                    text = entry.title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = TextPrimary
                )
                if (entry.content.isNotBlank()) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = entry.content,
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextSecondary
                    )
                }
            }
        }
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = DisciplineCatalog.formatDateTime(entry.createdAtMillis),
            style = MaterialTheme.typography.labelSmall,
            color = TextSecondary.copy(alpha = 0.7f)
        )
    }
}

@Composable
private fun StreakRecordCard(
    record: StreakRecordEntity,
    onDelete: () -> Unit
) {
    GlassCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = DisciplineCatalog.formatDurationReadable(record.durationMillis),
                    style = MaterialTheme.typography.titleLarge,
                    color = SuccessEmerald
                )
                Text(
                    text = "Peak Rank: ${record.peakLevelName}",
                    style = MaterialTheme.typography.labelLarge,
                    color = TextPrimary
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "${DisciplineCatalog.formatDateShort(record.startTimestampMillis)} -> ${DisciplineCatalog.formatDateShort(record.endTimestampMillis)}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondary
                )
                if (record.reasonNote.isNotBlank()) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "Note: ${record.reasonNote}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextPrimary.copy(alpha = 0.9f)
                    )
                }
            }
            IconButton(
                onClick = onDelete,
                modifier = Modifier.minimumInteractiveComponentSize()
            ) {
                Icon(
                    imageVector = Icons.Rounded.DeleteOutline,
                    contentDescription = "Delete streak record",
                    tint = TextSecondary
                )
            }
        }
    }
}

@Composable
private fun EmptyStoryPlaceholder(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    message: String,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier.padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = TextSecondary.copy(alpha = 0.55f),
            modifier = Modifier.size(56.dp)
        )
        Spacer(modifier = Modifier.height(12.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge,
            color = TextPrimary,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = message,
            style = MaterialTheme.typography.bodyMedium,
            color = TextSecondary,
            textAlign = TextAlign.Center
        )
    }
}

@Composable
private fun JournalEditorDialog(
    initialEntry: JournalEntryEntity?,
    onDismiss: () -> Unit,
    onSave: (title: String, content: String, category: String, mood: String) -> Unit
) {
    val palette = LocalAppPalette.current
    var title by rememberSaveable { mutableStateOf(initialEntry?.title ?: "") }
    var content by rememberSaveable { mutableStateOf(initialEntry?.content ?: "") }
    var category by rememberSaveable { mutableStateOf(initialEntry?.category ?: "Note") }
    var mood by rememberSaveable { mutableStateOf(initialEntry?.mood ?: "Focused") }

    val categoryOptions = listOf("Note", "Victory", "Urge Overcome", "Reflection")
    val moodOptions = listOf("Focused", "Resilient", "Calm", "Tested", "Grateful")

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = palette.surfaceCardElevated,
        titleContentColor = TextPrimary,
        textContentColor = TextSecondary,
        title = {
            Text(
                text = if (initialEntry == null) "New Story Entry" else "Edit Story Entry",
                style = MaterialTheme.typography.titleLarge
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Headline") },
                    placeholder = { Text("e.g. Stayed calm under pressure") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = content,
                    onValueChange = { content = it },
                    label = { Text("Thoughts & Reflections") },
                    placeholder = { Text("Write what helped you stay strong today...") },
                    minLines = 3,
                    maxLines = 5,
                    modifier = Modifier.fillMaxWidth()
                )
                Text("Category", style = MaterialTheme.typography.labelLarge, color = TextPrimary)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(categoryOptions) { cat ->
                        FilterChip(
                            selected = category == cat,
                            onClick = { category = cat },
                            label = { Text(cat) }
                        )
                    }
                }
                Text("Mindset", style = MaterialTheme.typography.labelLarge, color = TextPrimary)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(moodOptions) { m ->
                        FilterChip(
                            selected = mood == m,
                            onClick = { mood = m },
                            label = { Text(m) }
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(title, content, category, mood) },
                enabled = title.isNotBlank() || content.isNotBlank(),
                colors = ButtonDefaults.buttonColors(containerColor = palette.primaryAccent),
                modifier = Modifier.testTag("save_journal_button")
            ) {
                Text("Save Entry", color = Color.White)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = TextSecondary)
            }
        }
    )
}
