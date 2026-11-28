package com.example.ui.screens

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.AccessTime
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.rounded.FormatQuote
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.PrivacyTip
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.Upload
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.repository.ExportBackupResult
import com.example.domain.DisciplineCatalog
import com.example.notifications.NotificationHelper
import com.example.security.JournalLockManager
import com.example.ui.IronWillUiState
import com.example.ui.components.GlassCard
import com.example.ui.components.SetJournalPinDialog
import com.example.ui.components.VerifyJournalPinDialog
import com.example.ui.theme.DangerCrimson
import com.example.ui.theme.LocalAppPalette
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.util.ClipboardHelper
import java.io.IOException
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private enum class PendingSensitiveAction {
    DISABLE_LOCK,
    CHANGE_PIN,
    EXPORT_BACKUP,
    COPY_BACKUP,
    RESET_ALL
}

private enum class PartialExportTarget {
    FILE,
    CLIPBOARD
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    uiState: IronWillUiState,
    onSelectTheme: (String) -> Unit,
    onUpdateQuote: (String) -> Unit,
    onCustomizeBadge: (String, String) -> Unit,
    onUpdateStartDate: (Long) -> Unit,
    onSetReminder: (Boolean, Int, Int) -> Unit,
    onSendTestNotification: () -> Unit,
    onEnableJournalLock: (String) -> Unit,
    onUpdateJournalPin: (String) -> Unit,
    onDisableJournalLock: () -> Unit,
    onSetJournalBiometric: (Boolean) -> Unit,
    onSetJournalLockTimeout: (Int) -> Unit,
    onExportBackup: suspend () -> ExportBackupResult,
    onImportBackup: (String) -> Unit,
    onResetAllData: () -> Unit,
    onVerifyPin: suspend (String) -> Boolean,
    onBiometricUnlocked: () -> Unit,
    onShowMessage: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalAppPalette.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val biometricSupported = remember(context) { JournalLockManager.isBiometricAvailable(context) }

    var showQuoteDialog by rememberSaveable { mutableStateOf(false) }
    var showBadgeDialog by rememberSaveable { mutableStateOf(false) }
    var showStartDatePicker by rememberSaveable { mutableStateOf(false) }
    var pendingSelectedDateMillis by rememberSaveable { mutableStateOf<Long?>(null) }
    var showStartTimePicker by rememberSaveable { mutableStateOf(false) }
    var showReminderTimePicker by rememberSaveable { mutableStateOf(false) }
    var showSetupPinDialog by rememberSaveable { mutableStateOf(false) }
    var showChangePinDialog by rememberSaveable { mutableStateOf(false) }
    var showResetAllDialog by rememberSaveable { mutableStateOf(false) }
    var showPasteBackupDialog by rememberSaveable { mutableStateOf(false) }
    var pasteBackupInput by rememberSaveable { mutableStateOf("") }
    var showRecoveryGuideDialog by rememberSaveable { mutableStateOf(false) }
    var showPrivacyDialog by rememberSaveable { mutableStateOf(false) }
    var showAboutDialog by rememberSaveable { mutableStateOf(false) }
    var pendingSensitiveAction by rememberSaveable { mutableStateOf<PendingSensitiveAction?>(null) }
    var pendingPartialExportTarget by rememberSaveable { mutableStateOf<PartialExportTarget?>(null) }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            onSetReminder(true, uiState.settings.reminderHour, uiState.settings.reminderMinute)
        } else {
            onShowMessage("Notification permission denied. Enable it in system settings for daily reminders.")
        }
    }

    val exportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) {
            scope.launch {
                runCatching {
                    val exportResult = onExportBackup()
                    withContext(Dispatchers.IO) {
                        val outStream = context.contentResolver.openOutputStream(uri)
                            ?: throw IOException("Unable to open selected file for writing.")
                        outStream.use { out ->
                            out.write(exportResult.json.toByteArray(Charsets.UTF_8))
                            out.flush()
                        }
                    }
                    exportResult
                }.onSuccess { result ->
                    if (result.unrecoverableJournalCount > 0) {
                        onShowMessage(
                            "Backup exported (${result.exportedJournalCount} entries saved; ${result.unrecoverableJournalCount} unreadable entries omitted)."
                        )
                    } else {
                        onShowMessage(
                            "Backup exported (${result.exportedJournalCount} journal entries saved). Store this file securely."
                        )
                    }
                }.onFailure { err ->
                    onShowMessage("Failed to export backup: ${err.localizedMessage ?: "Write error"}")
                }
            }
        }
    }

    val importLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                runCatching {
                    withContext(Dispatchers.IO) {
                        val inStream = context.contentResolver.openInputStream(uri)
                            ?: throw IOException("Unable to open selected backup file.")
                        inStream.bufferedReader(Charsets.UTF_8).use { reader ->
                            val maxChars = 10_000_001
                            val sb = StringBuilder()
                            val buffer = CharArray(8192)
                            while (true) {
                                val read = reader.read(buffer)
                                if (read == -1) break
                                if (sb.length + read > maxChars) {
                                    throw IllegalArgumentException("Backup file exceeds maximum supported 10 MB limit.")
                                }
                                sb.appendRange(buffer, 0, read)
                            }
                            sb.toString()
                        }
                    }
                }.onSuccess { json ->
                    if (json.isNotBlank()) {
                        onImportBackup(json)
                    } else {
                        onShowMessage("Restore failed (existing data untouched): Selected backup file is empty.")
                    }
                }.onFailure { err ->
                    onShowMessage(
                        "Restore failed (existing data untouched): ${err.localizedMessage ?: "Failed to read backup file."}"
                    )
                }
            }
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 600.dp)
                .padding(top = 12.dp, bottom = 12.dp)
        ) {
            Text(
                text = "Settings",
                style = MaterialTheme.typography.headlineMedium,
                color = TextPrimary
            )
            Text(
                text = "Personalize your discipline sanctuary",
                style = MaterialTheme.typography.bodyMedium,
                color = TextSecondary
            )
        }

        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 600.dp)
                .weight(1f),
            contentPadding = PaddingValues(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // 1. THEME SELECTION
            item {
                GlassCard {
                    Text(
                        text = "App Theme",
                        style = MaterialTheme.typography.titleMedium,
                        color = TextPrimary
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Choose your night-sky atmospheric palette",
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextSecondary
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        items(DisciplineCatalog.themes, key = { it.id }) { theme ->
                            val isSelected = theme.id == uiState.settings.selectedThemeId
                            Surface(
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .clip(RoundedCornerShape(16.dp))
                                    .clickable { onSelectTheme(theme.id) }
                                    .testTag("theme_option_${theme.id}"),
                                shape = RoundedCornerShape(16.dp),
                                color = Color.White.copy(alpha = if (isSelected) 0.14f else 0.05f),
                                border = BorderStroke(
                                    width = if (isSelected) 2.dp else 1.dp,
                                    color = if (isSelected) theme.primaryAccent else Color.White.copy(alpha = 0.10f)
                                )
                            ) {
                                Column(
                                    modifier = Modifier.padding(12.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(42.dp)
                                            .clip(CircleShape)
                                            .background(
                                                Brush.linearGradient(
                                                    listOf(theme.skyTop, theme.primaryAccent)
                                                )
                                            )
                                            .border(1.5.dp, Color.White.copy(alpha = 0.35f), CircleShape)
                                    )
                                    Spacer(modifier = Modifier.height(6.dp))
                                    Text(
                                        text = theme.name,
                                        style = MaterialTheme.typography.labelLarge,
                                        color = TextPrimary
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // 2. PERSONALIZATION
            item {
                GlassCard {
                    Text(
                        text = "Personalization",
                        style = MaterialTheme.typography.titleMedium,
                        color = TextPrimary
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    SettingsActionRow(
                        icon = Icons.Rounded.FormatQuote,
                        title = "Motivational Header Quote",
                        subtitle = uiState.settings.customQuote,
                        onClick = { showQuoteDialog = true },
                        testTag = "settings_quote_row"
                    )
                    SettingsActionRow(
                        icon = Icons.Rounded.Verified,
                        title = "Customize Motivation Badge",
                        subtitle = uiState.settings.badgeLabel,
                        onClick = { showBadgeDialog = true },
                        testTag = "settings_badge_row"
                    )
                    SettingsActionRow(
                        icon = Icons.Rounded.CalendarMonth,
                        title = "Change Streak Start Date",
                        subtitle = DisciplineCatalog.formatDateTime(uiState.settings.streakStartTimestampMillis),
                        onClick = { showStartDatePicker = true },
                        testTag = "settings_start_date_row"
                    )
                }
            }

            // 3. NOTIFICATIONS & REMINDERS
            item {
                GlassCard {
                    Text(
                        text = "Reminders & Notifications",
                        style = MaterialTheme.typography.titleMedium,
                        color = TextPrimary
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.NotificationsActive,
                                contentDescription = null,
                                tint = palette.secondaryAccent
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Column {
                                Text(
                                    text = "Daily Check-In Reminder",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = TextPrimary
                                )
                                Text(
                                    text = "Stay grounded with a daily motivational prompt",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = TextSecondary
                                )
                            }
                        }
                        Switch(
                            checked = uiState.settings.reminderEnabled,
                            onCheckedChange = { wantEnabled ->
                                if (wantEnabled) {
                                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                                        !NotificationHelper.hasNotificationPermission(context)
                                    ) {
                                        notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                    } else {
                                        onSetReminder(
                                            true,
                                            uiState.settings.reminderHour,
                                            uiState.settings.reminderMinute
                                        )
                                    }
                                } else {
                                    onSetReminder(
                                        false,
                                        uiState.settings.reminderHour,
                                        uiState.settings.reminderMinute
                                    )
                                }
                            },
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = Color.White,
                                checkedTrackColor = palette.primaryAccent
                            ),
                            modifier = Modifier.testTag("settings_reminder_switch")
                        )
                    }

                    SettingsActionRow(
                        icon = Icons.Rounded.AccessTime,
                        title = "Reminder Time",
                        subtitle = String.format(
                            Locale.getDefault(),
                            "%02d:%02d daily",
                            uiState.settings.reminderHour,
                            uiState.settings.reminderMinute
                        ),
                        onClick = { showReminderTimePicker = true },
                        testTag = "settings_reminder_time_row"
                    )

                    TextButton(
                        onClick = {
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                                !NotificationHelper.hasNotificationPermission(context)
                            ) {
                                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                            } else {
                                onSendTestNotification()
                            }
                        },
                        modifier = Modifier.minimumInteractiveComponentSize()
                    ) {
                        Text("Send Test Notification", color = palette.secondaryAccent)
                    }
                }
            }

            // 3B. PRIVATE JOURNAL LOCK
            item {
                GlassCard {
                    Text(
                        text = "Private Journal Lock",
                        style = MaterialTheme.typography.titleMedium,
                        color = TextPrimary
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Lock,
                                contentDescription = null,
                                tint = palette.secondaryAccent
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Column {
                                Text(
                                    text = "Lock Journal Entries",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = TextPrimary
                                )
                                Text(
                                    text = "Protect private Story entries with a PIN & biometrics",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = TextSecondary
                                )
                            }
                        }
                        Switch(
                            checked = uiState.settings.journalLockEnabled,
                            onCheckedChange = { wantEnable ->
                                if (wantEnable) {
                                    showSetupPinDialog = true
                                } else {
                                    pendingSensitiveAction = PendingSensitiveAction.DISABLE_LOCK
                                }
                            },
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = Color.White,
                                checkedTrackColor = palette.primaryAccent
                            ),
                            modifier = Modifier.testTag("settings_journal_lock_switch")
                        )
                    }

                    if (uiState.settings.journalLockEnabled) {
                        Spacer(modifier = Modifier.height(6.dp))
                        SettingsActionRow(
                            icon = Icons.Rounded.Key,
                            title = "Change Journal PIN",
                            subtitle = "Protected via Android Keystore",
                            onClick = { pendingSensitiveAction = PendingSensitiveAction.CHANGE_PIN },
                            testTag = "settings_change_pin_row"
                        )

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Fingerprint,
                                    contentDescription = null,
                                    tint = palette.secondaryAccent
                                )
                                Spacer(modifier = Modifier.width(12.dp))
                                Column {
                                    Text(
                                        text = "Biometric Unlock",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = TextPrimary
                                    )
                                    Text(
                                        text = if (biometricSupported) {
                                            "Use fingerprint or face unlock when available"
                                        } else {
                                            "Biometric hardware unavailable — PIN fallback active"
                                        },
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = TextSecondary
                                    )
                                }
                            }
                            Switch(
                                checked = biometricSupported && uiState.settings.journalBiometricEnabled,
                                enabled = biometricSupported,
                                onCheckedChange = { onSetJournalBiometric(it) },
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = Color.White,
                                    checkedTrackColor = palette.primaryAccent
                                ),
                                modifier = Modifier.testTag("settings_journal_biometric_switch")
                            )
                        }

                        Spacer(modifier = Modifier.height(6.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Rounded.Timer,
                                contentDescription = null,
                                tint = palette.secondaryAccent,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Auto-Lock Timeout",
                                style = MaterialTheme.typography.titleMedium,
                                color = TextPrimary
                            )
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        val timeoutOptions = listOf(0 to "Immediate", 1 to "1 min", 5 to "5 min", 15 to "15 min")
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(timeoutOptions) { (minutes, label) ->
                                val selected = uiState.settings.journalLockTimeoutMinutes == minutes
                                FilterChip(
                                    selected = selected,
                                    onClick = { onSetJournalLockTimeout(minutes) },
                                    label = { Text(label) },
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
                }
            }

            // 4. BACKUP & DATA
            item {
                GlassCard {
                    Text(
                        text = "Backup & Data Management",
                        style = MaterialTheme.typography.titleMedium,
                        color = TextPrimary
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Export a JSON backup before uninstalling, clearing app data, or switching devices. Android Keystore encryption keys are permanently erased when the app is uninstalled.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                    if (uiState.unrecoverableJournalCount > 0) {
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "${uiState.unrecoverableJournalCount} encrypted journal entry/entries cannot be decrypted (Keystore key missing). Restore from a saved JSON backup to recover them.",
                            style = MaterialTheme.typography.bodySmall,
                            color = DangerCrimson
                        )
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    SettingsActionRow(
                        icon = Icons.Rounded.Upload,
                        title = "Export Progress Backup",
                        subtitle = "Save streak, journal, goals & settings as portable JSON",
                        onClick = {
                            if (uiState.settings.journalLockEnabled && !uiState.isJournalUnlocked) {
                                pendingSensitiveAction = PendingSensitiveAction.EXPORT_BACKUP
                            } else if (uiState.unrecoverableJournalCount > 0) {
                                pendingPartialExportTarget = PartialExportTarget.FILE
                            } else {
                                exportLauncher.launch("iron_will_backup.json")
                            }
                        },
                        testTag = "settings_export_row"
                    )
                    SettingsActionRow(
                        icon = Icons.Rounded.Download,
                        title = "Restore From Backup",
                        subtitle = "Import and validate an Iron Will JSON backup",
                        onClick = { importLauncher.launch(arrayOf("application/json", "*/*")) },
                        testTag = "settings_restore_row"
                    )
                    SettingsActionRow(
                        icon = Icons.Rounded.ContentCopy,
                        title = "Copy Backup JSON",
                        subtitle = "Copy portable backup JSON directly to clipboard",
                        onClick = {
                            if (uiState.settings.journalLockEnabled && !uiState.isJournalUnlocked) {
                                pendingSensitiveAction = PendingSensitiveAction.COPY_BACKUP
                            } else if (uiState.unrecoverableJournalCount > 0) {
                                pendingPartialExportTarget = PartialExportTarget.CLIPBOARD
                            } else {
                                scope.launch {
                                    runCatching { onExportBackup() }
                                        .onSuccess { result ->
                                            ClipboardHelper.copyText(context, "Iron Will Backup", result.json)
                                            onShowMessage("Backup JSON copied (${result.exportedJournalCount} journal entries).")
                                        }
                                        .onFailure { err ->
                                            onShowMessage("Failed to copy backup: ${err.localizedMessage ?: "Export error"}")
                                        }
                                }
                            }
                        },
                        testTag = "settings_copy_backup_row"
                    )
                    SettingsActionRow(
                        icon = Icons.Rounded.ContentPaste,
                        title = "Paste Backup JSON",
                        subtitle = "Restore progress by pasting backup text",
                        onClick = {
                            pasteBackupInput = ClipboardHelper.pasteText(context).orEmpty()
                            showPasteBackupDialog = true
                        },
                        testTag = "settings_paste_backup_row"
                    )
                    SettingsActionRow(
                        icon = Icons.Rounded.Key,
                        title = "Journal Recovery & Encryption Guide",
                        subtitle = "Understand Keystore security and pre-uninstall backups",
                        onClick = { showRecoveryGuideDialog = true },
                        testTag = "settings_recovery_guide_row"
                    )
                    SettingsActionRow(
                        icon = Icons.Rounded.DeleteForever,
                        title = "Reset All Data",
                        subtitle = "Erase streak history, encrypted journal entries & settings",
                        tint = DangerCrimson,
                        onClick = {
                            if (uiState.settings.journalLockEnabled && !uiState.isJournalUnlocked) {
                                pendingSensitiveAction = PendingSensitiveAction.RESET_ALL
                            } else {
                                showResetAllDialog = true
                            }
                        },
                        testTag = "settings_reset_all_row"
                    )
                }
            }

            // 5. PRIVACY & ABOUT
            item {
                GlassCard {
                    Text(
                        text = "Information",
                        style = MaterialTheme.typography.titleMedium,
                        color = TextPrimary
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    SettingsActionRow(
                        icon = Icons.Rounded.PrivacyTip,
                        title = "Privacy Information",
                        subtitle = "100% offline • Stored strictly on your device",
                        onClick = { showPrivacyDialog = true },
                        testTag = "settings_privacy_row"
                    )
                    SettingsActionRow(
                        icon = Icons.Rounded.Info,
                        title = "About Iron Will – No Relapse",
                        subtitle = "Version 1.0.0 • Build unbreakable self-discipline",
                        onClick = { showAboutDialog = true },
                        testTag = "settings_about_row"
                    )
                }
            }
        }
    }

    // QUOTE DIALOG
    if (showQuoteDialog) {
        var quoteInput by rememberSaveable { mutableStateOf(uiState.settings.customQuote) }
        AlertDialog(
            onDismissRequest = { showQuoteDialog = false },
            containerColor = palette.surfaceCardElevated,
            titleContentColor = TextPrimary,
            title = { Text("Motivational Header Quote") },
            text = {
                OutlinedTextField(
                    value = quoteInput,
                    onValueChange = { if (it.length <= 60) quoteInput = it },
                    label = { Text("Top Banner Title") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onUpdateQuote(quoteInput.trim())
                        showQuoteDialog = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = palette.primaryAccent)
                ) {
                    Text("Save", color = Color.White)
                }
            },
            dismissButton = {
                TextButton(onClick = { showQuoteDialog = false }) {
                    Text("Cancel", color = TextSecondary)
                }
            }
        )
    }

    // BADGE DIALOG
    if (showBadgeDialog) {
        BadgeCustomizationDialog(
            currentLabel = uiState.settings.badgeLabel,
            currentIconId = uiState.settings.badgeIconId,
            onDismiss = { showBadgeDialog = false },
            onSave = { label, iconId ->
                onCustomizeBadge(label, iconId)
                showBadgeDialog = false
            }
        )
    }

    // STREAK START DATE PICKER
    if (showStartDatePicker) {
        val datePickerState = rememberDatePickerState(
            initialSelectedDateMillis = uiState.settings.streakStartTimestampMillis
        )
        DatePickerDialog(
            onDismissRequest = { showStartDatePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        pendingSelectedDateMillis = datePickerState.selectedDateMillis
                            ?: uiState.settings.streakStartTimestampMillis
                        showStartDatePicker = false
                        showStartTimePicker = true
                    }
                ) {
                    Text("Next", color = palette.primaryAccent)
                }
            },
            dismissButton = {
                TextButton(onClick = { showStartDatePicker = false }) {
                    Text("Cancel", color = TextSecondary)
                }
            }
        ) {
            DatePicker(state = datePickerState)
        }
    }

    // STREAK START TIME PICKER
    if (showStartTimePicker) {
        val currentZoned = Instant.ofEpochMilli(uiState.settings.streakStartTimestampMillis)
            .atZone(ZoneId.systemDefault())
        val timePickerState = rememberTimePickerState(
            initialHour = currentZoned.hour,
            initialMinute = currentZoned.minute
        )
        AlertDialog(
            onDismissRequest = { showStartTimePicker = false },
            containerColor = palette.surfaceCardElevated,
            titleContentColor = TextPrimary,
            title = { Text("Select Start Time") },
            text = { TimePicker(state = timePickerState) },
            confirmButton = {
                Button(
                    onClick = {
                        val utcDate: LocalDate = Instant
                            .ofEpochMilli(pendingSelectedDateMillis ?: System.currentTimeMillis())
                            .atZone(ZoneOffset.UTC)
                            .toLocalDate()
                        val localDateTime = utcDate.atTime(
                            LocalTime.of(timePickerState.hour, timePickerState.minute)
                        )
                        val epochMillis = localDateTime
                            .atZone(ZoneId.systemDefault())
                            .toInstant()
                            .toEpochMilli()
                        onUpdateStartDate(epochMillis)
                        showStartTimePicker = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = palette.primaryAccent)
                ) {
                    Text("Apply", color = Color.White)
                }
            },
            dismissButton = {
                TextButton(onClick = { showStartTimePicker = false }) {
                    Text("Cancel", color = TextSecondary)
                }
            }
        )
    }

    // REMINDER TIME PICKER
    if (showReminderTimePicker) {
        val reminderTimeState = rememberTimePickerState(
            initialHour = uiState.settings.reminderHour,
            initialMinute = uiState.settings.reminderMinute
        )
        AlertDialog(
            onDismissRequest = { showReminderTimePicker = false },
            containerColor = palette.surfaceCardElevated,
            titleContentColor = TextPrimary,
            title = { Text("Daily Reminder Time") },
            text = { TimePicker(state = reminderTimeState) },
            confirmButton = {
                Button(
                    onClick = {
                        onSetReminder(
                            uiState.settings.reminderEnabled,
                            reminderTimeState.hour,
                            reminderTimeState.minute
                        )
                        showReminderTimePicker = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = palette.primaryAccent)
                ) {
                    Text("Save Time", color = Color.White)
                }
            },
            dismissButton = {
                TextButton(onClick = { showReminderTimePicker = false }) {
                    Text("Cancel", color = TextSecondary)
                }
            }
        )
    }

    // PASTE BACKUP DIALOG
    if (showPasteBackupDialog) {
        AlertDialog(
            onDismissRequest = { showPasteBackupDialog = false },
            containerColor = palette.surfaceCardElevated,
            titleContentColor = TextPrimary,
            textContentColor = TextSecondary,
            title = { Text("Paste Backup JSON") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Paste your previously copied Iron Will JSON backup below to restore your streak, journal, and goals.",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    OutlinedTextField(
                        value = pasteBackupInput,
                        onValueChange = { pasteBackupInput = it },
                        label = { Text("Backup JSON") },
                        minLines = 4,
                        maxLines = 8,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (pasteBackupInput.isNotBlank()) {
                            onImportBackup(pasteBackupInput)
                            showPasteBackupDialog = false
                        } else {
                            onShowMessage("Paste valid backup JSON first.")
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = palette.primaryAccent)
                ) {
                    Text("Restore", color = Color.White)
                }
            },
            dismissButton = {
                TextButton(onClick = { showPasteBackupDialog = false }) {
                    Text("Cancel", color = TextSecondary)
                }
            }
        )
    }

    // RESET ALL CONFIRMATION
    if (showResetAllDialog) {
        AlertDialog(
            onDismissRequest = { showResetAllDialog = false },
            containerColor = palette.surfaceCardElevated,
            titleContentColor = TextPrimary,
            textContentColor = TextSecondary,
            title = { Text("Erase All Data?") },
            text = {
                Text("This permanently deletes all streak history, encrypted journal entries, custom goals, and resets your timer to now. Without a previously exported JSON backup, deleted journal entries cannot be recovered. Consider exporting a JSON backup first.")
            },
            confirmButton = {
                Button(
                    onClick = {
                        onResetAllData()
                        showResetAllDialog = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = DangerCrimson)
                ) {
                    Text("Erase Everything", color = Color.White)
                }
            },
            dismissButton = {
                TextButton(onClick = { showResetAllDialog = false }) {
                    Text("Cancel", color = TextPrimary)
                }
            }
        )
    }

    // RECOVERY GUIDE DIALOG
    if (showRecoveryGuideDialog) {
        AlertDialog(
            onDismissRequest = { showRecoveryGuideDialog = false },
            containerColor = palette.surfaceCardElevated,
            titleContentColor = TextPrimary,
            textContentColor = TextSecondary,
            title = { Text("Journal Encryption & Recovery") },
            text = {
                Text(
                    "• On-Device Encryption: Every Private Journal entry is encrypted in local Room storage using AES-256-GCM backed by Android Keystore.\n\n" +
                        "• Uninstall / Clear Data Warning: Android Keystore keys stay bound to this installation on this device. Uninstalling the app, clearing app storage, or wiping your phone permanently destroys the Keystore key—encrypted entries cannot be recovered afterward without a prior JSON export.\n\n" +
                        "• Safe Recovery Workflow: Use 'Export Progress Backup' regularly and before uninstalling or switching devices. Store exported JSON files in a secure location (such as an encrypted vault), as exported backups are portable across devices."
                )
            },
            confirmButton = {
                TextButton(onClick = { showRecoveryGuideDialog = false }) {
                    Text("Understood", color = palette.primaryAccent)
                }
            }
        )
    }

    // PRIVACY DIALOG
    if (showPrivacyDialog) {
        AlertDialog(
            onDismissRequest = { showPrivacyDialog = false },
            containerColor = palette.surfaceCardElevated,
            titleContentColor = TextPrimary,
            textContentColor = TextSecondary,
            title = { Text("Privacy First") },
            text = {
                Text(
                    "Iron Will – No Relapse operates 100% offline. Private Journal entries are encrypted at rest with AES-256-GCM via Android Keystore, PINs are salted with PBKDF2, and Android cloud auto-backup is disabled (allowBackup=false).\n\nBecause your Keystore key never leaves this device, uninstalling or clearing app data permanently destroys access unless you first export a JSON backup."
                )
            },
            confirmButton = {
                TextButton(onClick = { showPrivacyDialog = false }) {
                    Text("Got It", color = palette.primaryAccent)
                }
            }
        )
    }

    // ABOUT DIALOG
    if (showAboutDialog) {
        AlertDialog(
            onDismissRequest = { showAboutDialog = false },
            containerColor = palette.surfaceCardElevated,
            titleContentColor = TextPrimary,
            textContentColor = TextSecondary,
            title = { Text("Iron Will – No Relapse") },
            text = {
                Text(
                    "Version 1.0.0\nPackage: com.ironwill.norelapse\n\nBuilt to help you track discipline streaks, overcome urges, reflect in a private journal, and rise through the ranks of self-mastery."
                )
            },
            confirmButton = {
                TextButton(onClick = { showAboutDialog = false }) {
                    Text("Close", color = palette.primaryAccent)
                }
            }
        )
    }

    if (showSetupPinDialog) {
        SetJournalPinDialog(
            title = "Set Journal PIN",
            onDismiss = { showSetupPinDialog = false },
            onConfirmPin = { pin ->
                onEnableJournalLock(pin)
                showSetupPinDialog = false
            }
        )
    }

    if (showChangePinDialog) {
        SetJournalPinDialog(
            title = "Change Journal PIN",
            onDismiss = { showChangePinDialog = false },
            onConfirmPin = { pin ->
                onUpdateJournalPin(pin)
                showChangePinDialog = false
            }
        )
    }

    pendingSensitiveAction?.let { action ->
        val (dialogTitle, dialogMessage) = when (action) {
            PendingSensitiveAction.DISABLE_LOCK ->
                "Verify Identity" to "Enter your current PIN to disable Private Journal Lock."
            PendingSensitiveAction.CHANGE_PIN ->
                "Verify Identity" to "Enter your current PIN before choosing a new PIN."
            PendingSensitiveAction.EXPORT_BACKUP, PendingSensitiveAction.COPY_BACKUP ->
                "Unlock Protected Backup" to "Your private journal is locked. Verify your PIN to export journal entries."
            PendingSensitiveAction.RESET_ALL ->
                "Verify Identity" to "Verify your PIN before erasing protected app data."
        }
        VerifyJournalPinDialog(
            title = dialogTitle,
            message = dialogMessage,
            biometricEnabled = uiState.settings.journalBiometricEnabled,
            pinLockoutRemainingSeconds = uiState.pinLockoutRemainingSeconds,
            onVerifyPin = onVerifyPin,
            onBiometricVerified = onBiometricUnlocked,
            onVerified = {
                pendingSensitiveAction = null
                when (action) {
                    PendingSensitiveAction.DISABLE_LOCK -> onDisableJournalLock()
                    PendingSensitiveAction.CHANGE_PIN -> showChangePinDialog = true
                    PendingSensitiveAction.EXPORT_BACKUP -> {
                        if (uiState.unrecoverableJournalCount > 0) {
                            pendingPartialExportTarget = PartialExportTarget.FILE
                        } else {
                            exportLauncher.launch("iron_will_backup.json")
                        }
                    }
                    PendingSensitiveAction.COPY_BACKUP -> {
                        if (uiState.unrecoverableJournalCount > 0) {
                            pendingPartialExportTarget = PartialExportTarget.CLIPBOARD
                        } else {
                            scope.launch {
                                runCatching { onExportBackup() }
                                    .onSuccess { result ->
                                        ClipboardHelper.copyText(context, "Iron Will Backup", result.json)
                                        onShowMessage("Backup JSON copied (${result.exportedJournalCount} journal entries).")
                                    }
                                    .onFailure { err ->
                                        onShowMessage("Failed to copy backup: ${err.localizedMessage ?: "Export error"}")
                                    }
                            }
                        }
                    }
                    PendingSensitiveAction.RESET_ALL -> showResetAllDialog = true
                }
            },
            onDismiss = { pendingSensitiveAction = null }
        )
    }

    pendingPartialExportTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { pendingPartialExportTarget = null },
            containerColor = palette.surfaceCardElevated,
            titleContentColor = TextPrimary,
            textContentColor = TextSecondary,
            title = { Text("Partial Journal Backup Warning") },
            text = {
                Text(
                    "${uiState.unrecoverableJournalCount} journal entry/entries cannot be decrypted because their Android Keystore key is unavailable on this installation.\n\n" +
                        "Continuing will omit those unreadable entries from the exported JSON while preserving your streak history, goals, settings, and all readable journal entries. Existing encrypted entries on this device will not be deleted."
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        pendingPartialExportTarget = null
                        when (target) {
                            PartialExportTarget.FILE -> exportLauncher.launch("iron_will_backup.json")
                            PartialExportTarget.CLIPBOARD -> {
                                scope.launch {
                                    runCatching { onExportBackup() }
                                        .onSuccess { result ->
                                            ClipboardHelper.copyText(context, "Iron Will Backup", result.json)
                                            onShowMessage(
                                                "Copied JSON (${result.exportedJournalCount} entries; ${result.unrecoverableJournalCount} unreadable entries omitted)."
                                            )
                                        }
                                        .onFailure { err ->
                                            onShowMessage("Failed to copy backup: ${err.localizedMessage ?: "Export error"}")
                                        }
                                }
                            }
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = palette.primaryAccent)
                ) {
                    Text("Export Anyway", color = Color.White)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingPartialExportTarget = null }) {
                    Text("Cancel", color = TextSecondary)
                }
            }
        )
    }
}

@Composable
private fun SettingsActionRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    testTag: String,
    tint: Color = LocalAppPalette.current.secondaryAccent
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 10.dp, horizontal = 4.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(22.dp)
        )
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = if (tint == DangerCrimson) DangerCrimson else TextPrimary
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = TextSecondary
            )
        }
        Icon(
            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
            contentDescription = null,
            tint = TextSecondary
        )
    }
}
