package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.local.JournalEntryEntity
import com.example.data.preferences.JournalDraft
import com.example.ui.theme.LocalAppPalette
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import kotlinx.coroutines.delay

private const val MAX_TITLE_CHARS = 120
private const val MAX_BODY_CHARS = 5000

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun JournalEditorScreen(
    entryId: Long?,
    initialEntry: JournalEntryEntity?,
    onLoadDraft: suspend () -> JournalDraft?,
    onSaveDraft: (title: String, content: String, category: String, mood: String) -> Unit,
    onClearDraft: () -> Unit,
    onSave: (title: String, content: String, category: String, mood: String) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalAppPalette.current
    val isNewEntry = entryId == null

    var title by rememberSaveable(entryId) { mutableStateOf(initialEntry?.title ?: "") }
    var content by rememberSaveable(entryId) { mutableStateOf(initialEntry?.content ?: "") }
    var category by rememberSaveable(entryId) { mutableStateOf(initialEntry?.category ?: "Note") }
    var mood by rememberSaveable(entryId) { mutableStateOf(initialEntry?.mood ?: "Focused") }
    var draftLoaded by rememberSaveable(entryId) { mutableStateOf(!isNewEntry) }
    var syncedExistingEntry by remember(entryId) { mutableStateOf(initialEntry != null) }

    // If initialEntry arrives after initial composition (e.g. Flow emission), populate once.
    LaunchedEffect(initialEntry) {
        if (!isNewEntry && !syncedExistingEntry && initialEntry != null) {
            title = initialEntry.title
            content = initialEntry.content
            category = initialEntry.category
            mood = initialEntry.mood
            syncedExistingEntry = true
        }
    }

    // Load encrypted private draft when creating a new entry
    LaunchedEffect(entryId) {
        if (isNewEntry && !draftLoaded) {
            val savedDraft = onLoadDraft()
            if (savedDraft != null && title.isEmpty() && content.isEmpty()) {
                title = savedDraft.title
                content = savedDraft.content
                category = savedDraft.category
                mood = savedDraft.mood
            }
            draftLoaded = true
        }
    }

    // Auto-save new entry draft on edit
    LaunchedEffect(title, content, category, mood, draftLoaded) {
        if (isNewEntry && draftLoaded) {
            delay(350L)
            if (title.isNotBlank() || content.isNotBlank()) {
                onSaveDraft(title, content, category, mood)
            } else {
                onClearDraft()
            }
        }
    }

    fun handleBack() {
        if (isNewEntry) {
            if (title.isNotBlank() || content.isNotBlank()) {
                onSaveDraft(title, content, category, mood)
            } else {
                onClearDraft()
            }
        }
        onBack()
    }

    BackHandler(onBack = ::handleBack)

    val categoryOptions = listOf("Note", "Victory", "Urge Overcome", "Reflection")
    val moodOptions = listOf("Focused", "Resilient", "Calm", "Tested", "Grateful")
    val canSave = title.isNotBlank() || content.isNotBlank()

    Column(
        modifier = modifier
            .fillMaxSize()
            .navigationBarsPadding()
            .imePadding()
            .padding(horizontal = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 600.dp)
        ) {
            // Top bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    IconButton(
                        onClick = ::handleBack,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("journal_editor_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = stringResource(R.string.my_why_back_cd),
                            tint = TextPrimary
                        )
                    }
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = stringResource(
                            if (isNewEntry) R.string.journal_editor_new_title else R.string.journal_editor_edit_title
                        ),
                        style = MaterialTheme.typography.titleLarge,
                        color = TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (isNewEntry && canSave) {
                        TextButton(
                            onClick = {
                                title = ""
                                content = ""
                                onClearDraft()
                            },
                            modifier = Modifier.minimumInteractiveComponentSize()
                        ) {
                            Text(
                                text = stringResource(R.string.journal_editor_discard_draft),
                                color = TextSecondary,
                                fontSize = 13.sp,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }

                    Button(
                        onClick = { onSave(title, content, category, mood) },
                        enabled = canSave,
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = palette.primaryAccent),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("save_journal_button")
                    ) {
                        Text(
                            text = "Save",
                            color = Color.White,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }

            // Scrollable Editor Body
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { if (it.length <= MAX_TITLE_CHARS) title = it },
                    label = { Text("Headline") },
                    placeholder = { Text("e.g. Stayed calm under pressure") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("journal_editor_title_input")
                )

                OutlinedTextField(
                    value = content,
                    onValueChange = { if (it.length <= MAX_BODY_CHARS) content = it },
                    label = { Text("Thoughts & Reflections") },
                    placeholder = { Text("Write freely. Everything stays encrypted on your device...") },
                    minLines = 8,
                    maxLines = 18,
                    supportingText = {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = if (isNewEntry && canSave) {
                                    stringResource(R.string.journal_editor_draft_saved)
                                } else {
                                    ""
                                },
                                color = TextMuted,
                                fontSize = 12.sp
                            )
                            Text(
                                text = stringResource(
                                    R.string.journal_editor_char_count,
                                    content.length,
                                    MAX_BODY_CHARS
                                ),
                                color = TextMuted,
                                fontSize = 12.sp
                            )
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("journal_editor_body_input")
                )

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Category",
                        style = MaterialTheme.typography.labelLarge,
                        color = TextPrimary
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        categoryOptions.forEach { cat ->
                            FilterChip(
                                selected = category == cat,
                                onClick = { category = cat },
                                label = {
                                    Text(
                                        text = cat,
                                        maxLines = 1,
                                        softWrap = false,
                                        fontSize = 13.sp
                                    )
                                },
                                modifier = Modifier.minimumInteractiveComponentSize(),
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = palette.primaryAccent.copy(alpha = 0.28f),
                                    selectedLabelColor = TextPrimary,
                                    containerColor = Color.White.copy(alpha = 0.06f),
                                    labelColor = TextSecondary
                                )
                            )
                        }
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Mindset",
                        style = MaterialTheme.typography.labelLarge,
                        color = TextPrimary
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        moodOptions.forEach { m ->
                            FilterChip(
                                selected = mood == m,
                                onClick = { mood = m },
                                label = {
                                    Text(
                                        text = m,
                                        maxLines = 1,
                                        softWrap = false,
                                        fontSize = 13.sp
                                    )
                                },
                                modifier = Modifier.minimumInteractiveComponentSize(),
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = palette.primaryAccent.copy(alpha = 0.28f),
                                    selectedLabelColor = TextPrimary,
                                    containerColor = Color.White.copy(alpha = 0.06f),
                                    labelColor = TextSecondary
                                )
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }
}
