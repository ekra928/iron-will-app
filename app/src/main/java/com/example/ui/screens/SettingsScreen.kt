package com.example.ui.screens

import android.Manifest
import android.app.Activity
import android.os.Build
import android.os.CancellationSignal
import android.text.format.DateFormat
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.AccessTime
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.FormatQuote
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.PrivacyTip
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Upload
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.repository.ExportBackupResult
import com.example.data.repository.ImportBackupSummary
import com.example.domain.DisciplineCatalog
import com.example.notifications.NotificationHelper
import com.example.security.JournalLockManager
import com.example.ui.IronWillUiState
import com.example.ui.components.GlassCard
import com.example.ui.components.ScrollTopFadeScrim
import com.example.ui.theme.DangerCrimson
import com.example.ui.theme.LocalAppPalette
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import java.io.IOException
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset
import kotlin.math.min
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private enum class PendingDevicePromptAction {
    ENABLE_LOCK,
    DISABLE_LOCK,
    EXPORT_BACKUP
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    uiState: IronWillUiState,
    onSelectTheme: (String) -> Unit,
    onUpdateQuote: (String) -> Unit,
    onCustomizeBadge: (String, String) -> Unit,
    onUpdateStartDate: (Long) -> Unit,
    onSetReminder: (Boolean, Int, Int) -> Unit,
    onSendTestNotification: () -> Unit,
    onSetDeviceLockEnabled: (Boolean) -> Unit,
    onSetJournalLockTimeout: (Int) -> Unit,
    onSetReduceMotion: (Boolean) -> Unit,
    onExportBackup: suspend () -> ExportBackupResult,
    onPrepareBackupPreview: suspend (String) -> Result<ImportBackupSummary>,
    onImportBackup: (String) -> Unit,
    onResetAllData: () -> Unit,
    onDeviceUnlocked: () -> Unit,
    onExternalPickerLaunched: () -> Unit = {},
    onShowMessage: (String) -> Unit,
    resumeTick: Int = 0,
    modifier: Modifier = Modifier
) {
    val palette = LocalAppPalette.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val deviceLockAvailable = remember(context, resumeTick) {
        JournalLockManager.isDeviceLockAvailable(context)
    }

    var showQuoteDialog by rememberSaveable { mutableStateOf(false) }
    var showBadgeDialog by rememberSaveable { mutableStateOf(false) }
    var showStartDatePicker by rememberSaveable { mutableStateOf(false) }
    var pendingSelectedDateMillis by rememberSaveable { mutableStateOf<Long?>(null) }
    var showStartTimePicker by rememberSaveable { mutableStateOf(false) }
    var pendingStartTimestampConfirm by rememberSaveable { mutableStateOf<Long?>(null) }
    var showReminderTimePicker by rememberSaveable { mutableStateOf(false) }
    var showResetAllDialog by rememberSaveable { mutableStateOf(false) }
    var pendingRestorePreview by remember { mutableStateOf<Pair<String, ImportBackupSummary>?>(null) }
    var showRecoveryGuideDialog by rememberSaveable { mutableStateOf(false) }
    var showPrivacyDialog by rememberSaveable { mutableStateOf(false) }
    var showAboutDialog by rememberSaveable { mutableStateOf(false) }
    var showPartialExportWarning by rememberSaveable { mutableStateOf(false) }
    var pendingPromptAction by remember { mutableStateOf<PendingDevicePromptAction?>(null) }
    var activePromptSignal by remember { mutableStateOf<CancellationSignal?>(null) }

    var themeExpanded by rememberSaveable { mutableStateOf(true) }
    var personalizationExpanded by rememberSaveable { mutableStateOf(true) }
    var remindersExpanded by rememberSaveable { mutableStateOf(true) }
    var securityExpanded by rememberSaveable { mutableStateOf(true) }
    var backupExpanded by rememberSaveable { mutableStateOf(true) }
    var infoExpanded by rememberSaveable { mutableStateOf(false) }
    var dangerZoneExpanded by rememberSaveable { mutableStateOf(false) }

    DisposableEffect(Unit) {
        onDispose {
            activePromptSignal?.cancel()
            activePromptSignal = null
        }
    }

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
                            "Backup exported (${result.exportedJournalCount} readable entries saved as plain-text JSON; ${result.unrecoverableJournalCount} unreadable entries omitted). Store this file securely."
                        )
                    } else {
                        onShowMessage(
                            "Backup exported (${result.exportedJournalCount} journal entries saved as readable plain-text JSON). Store this file securely."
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
                    if (json.isBlank()) {
                        onShowMessage("Restore failed (existing data untouched): Selected backup file is empty.")
                    } else {
                        onPrepareBackupPreview(json)
                            .onSuccess { summary ->
                                pendingRestorePreview = json to summary
                            }
                            .onFailure { err ->
                                onShowMessage(
                                    "Restore failed (existing data untouched): ${err.localizedMessage ?: "Invalid backup file."}"
                                )
                            }
                    }
                }.onFailure { err ->
                    onShowMessage(
                        "Restore failed (existing data untouched): ${err.localizedMessage ?: "Failed to read backup file."}"
                    )
                }
            }
        }
    }

    fun handleVerifiedPromptAction(action: PendingDevicePromptAction?) {
        when (action) {
            PendingDevicePromptAction.ENABLE_LOCK -> onSetDeviceLockEnabled(true)
            PendingDevicePromptAction.DISABLE_LOCK -> onSetDeviceLockEnabled(false)
            PendingDevicePromptAction.EXPORT_BACKUP -> {
                onDeviceUnlocked()
                if (uiState.unrecoverableJournalCount > 0) {
                    showPartialExportWarning = true
                } else {
                    onExternalPickerLaunched()
                    exportLauncher.launch("iron_will_backup.json")
                }
            }
            null -> Unit
        }
    }

    val legacyCredentialLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val action = pendingPromptAction
        pendingPromptAction = null
        if (result.resultCode == Activity.RESULT_OK) {
            handleVerifiedPromptAction(action)
        } else {
            onShowMessage(context.getString(R.string.device_lock_unavailable_error))
        }
    }

    fun launchDeviceVerification(action: PendingDevicePromptAction, subtitle: String) {
        pendingPromptAction = action
        activePromptSignal?.cancel()
        onExternalPickerLaunched()
        activePromptSignal = JournalLockManager.showDeviceLockPrompt(
            context = context,
            title = context.getString(R.string.device_lock_prompt_title),
            subtitle = subtitle,
            onSuccess = {
                val resolvedAction = pendingPromptAction
                pendingPromptAction = null
                handleVerifiedPromptAction(resolvedAction)
            },
            onCanceledOrUnavailable = { err ->
                pendingPromptAction = null
                if (!err.isNullOrBlank()) {
                    onShowMessage(err)
                }
            },
            onLaunchLegacyCredentialIntent = { intent ->
                legacyCredentialLauncher.launch(intent)
            }
        )
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .statusBarsPadding()
            .padding(horizontal = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 600.dp)
                .padding(top = 12.dp, bottom = 8.dp)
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
                // 1. THEME SELECTION
                item {
                    CollapsibleSettingsCard(
                        title = "App Theme",
                        subtitle = "Choose your night-sky atmospheric palette",
                        expanded = themeExpanded,
                        reduceMotion = uiState.settings.reduceMotion,
                        onToggle = { themeExpanded = !themeExpanded },
                        headerTestTag = "settings_section_theme"
                    ) {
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
                                            color = TextPrimary,
                                            maxLines = 1,
                                            softWrap = false
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // 2. PERSONALIZATION
                item {
                    CollapsibleSettingsCard(
                        title = "Personalization",
                        subtitle = "Quote, badge, start date & motion preferences",
                        expanded = personalizationExpanded,
                        reduceMotion = uiState.settings.reduceMotion,
                        onToggle = { personalizationExpanded = !personalizationExpanded },
                        headerTestTag = "settings_section_personalization"
                    ) {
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
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(end = 12.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Tune,
                                    contentDescription = null,
                                    tint = palette.secondaryAccent
                                )
                                Spacer(modifier = Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = stringResource(R.string.reduce_motion_title),
                                        style = MaterialTheme.typography.titleMedium,
                                        color = TextPrimary
                                    )
                                    Text(
                                        text = stringResource(R.string.reduce_motion_subtitle),
                                        style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.sp),
                                        color = TextSecondary
                                    )
                                }
                            }
                            Switch(
                                checked = uiState.settings.reduceMotion,
                                onCheckedChange = { onSetReduceMotion(it) },
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = Color.White,
                                    checkedTrackColor = palette.primaryAccent
                                ),
                                modifier = Modifier.testTag("settings_reduce_motion_switch")
                            )
                        }
                    }
                }

                // 3. NOTIFICATIONS & REMINDERS
                item {
                    val formattedReminderTime = remember(
                        uiState.settings.reminderHour,
                        uiState.settings.reminderMinute,
                        context
                    ) {
                        val todayAtTime = LocalDate.now()
                            .atTime(uiState.settings.reminderHour.coerceIn(0, 23), uiState.settings.reminderMinute.coerceIn(0, 59))
                            .atZone(ZoneId.systemDefault())
                            .toInstant()
                            .toEpochMilli()
                        val timeStr = DateFormat.getTimeFormat(context).format(java.util.Date(todayAtTime))
                        "$timeStr daily"
                    }

                    CollapsibleSettingsCard(
                        title = "Reminders & Notifications",
                        subtitle = if (uiState.settings.reminderEnabled) formattedReminderTime else "Daily reminders off",
                        expanded = remindersExpanded,
                        reduceMotion = uiState.settings.reduceMotion,
                        onToggle = { remindersExpanded = !remindersExpanded },
                        headerTestTag = "settings_section_reminders"
                    ) {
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
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(end = 12.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.NotificationsActive,
                                    contentDescription = null,
                                    tint = palette.secondaryAccent
                                )
                                Spacer(modifier = Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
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
                                            onExternalPickerLaunched()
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
                            subtitle = if (uiState.settings.reminderEnabled) {
                                formattedReminderTime
                            } else {
                                "$formattedReminderTime (turn on reminder to edit)"
                            },
                            enabled = uiState.settings.reminderEnabled,
                            onClick = { showReminderTimePicker = true },
                            testTag = "settings_reminder_time_row"
                        )

                        TextButton(
                            onClick = {
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                                    !NotificationHelper.hasNotificationPermission(context)
                                ) {
                                    onExternalPickerLaunched()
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

                // 3B. DEVICE LOCK & PRIVACY
                item {
                    CollapsibleSettingsCard(
                        title = stringResource(R.string.device_lock_section_title),
                        subtitle = if (deviceLockAvailable && uiState.settings.deviceLockEnabled) {
                            "Screen lock protection active"
                        } else {
                            "Protect your Story journal with device authentication"
                        },
                        expanded = securityExpanded,
                        reduceMotion = uiState.settings.reduceMotion,
                        onToggle = { securityExpanded = !securityExpanded },
                        headerTestTag = "settings_section_security"
                    ) {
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
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(end = 12.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Lock,
                                    contentDescription = null,
                                    tint = palette.secondaryAccent
                                )
                                Spacer(modifier = Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = stringResource(R.string.device_lock_title),
                                        style = MaterialTheme.typography.titleMedium,
                                        color = TextPrimary
                                    )
                                    Text(
                                        text = if (deviceLockAvailable) {
                                            stringResource(R.string.device_lock_subtitle_enabled)
                                        } else {
                                            stringResource(R.string.device_lock_subtitle_unavailable)
                                        },
                                        style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.sp),
                                        color = TextSecondary
                                    )
                                }
                            }
                            Switch(
                                checked = deviceLockAvailable && uiState.settings.deviceLockEnabled,
                                enabled = deviceLockAvailable,
                                onCheckedChange = { wantEnable ->
                                    val action = if (wantEnable) {
                                        PendingDevicePromptAction.ENABLE_LOCK
                                    } else {
                                        PendingDevicePromptAction.DISABLE_LOCK
                                    }
                                    val subtitle = if (wantEnable) {
                                        context.getString(R.string.device_lock_toggle_enable_subtitle)
                                    } else {
                                        context.getString(R.string.device_lock_toggle_disable_subtitle)
                                    }
                                    launchDeviceVerification(action, subtitle)
                                },
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = Color.White,
                                    checkedTrackColor = palette.primaryAccent
                                ),
                                modifier = Modifier.testTag("settings_device_lock_switch")
                            )
                        }

                        if (uiState.settings.deviceLockEnabled) {
                            Spacer(modifier = Modifier.height(10.dp))
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Rounded.Timer,
                                    contentDescription = null,
                                    tint = palette.secondaryAccent,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = stringResource(R.string.device_lock_auto_timeout_title),
                                    style = MaterialTheme.typography.titleMedium,
                                    color = TextPrimary
                                )
                            }
                            Spacer(modifier = Modifier.height(8.dp))
                            val timeoutOptions = listOf(0 to "Immediate", 1 to "1 min", 5 to "5 min", 15 to "15 min")
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                timeoutOptions.forEach { (minutes, label) ->
                                    val selected = uiState.settings.journalLockTimeoutMinutes == minutes
                                    FilterChip(
                                        selected = selected,
                                        onClick = { onSetJournalLockTimeout(minutes) },
                                        label = {
                                            Text(
                                                text = label,
                                                fontSize = 13.sp,
                                                maxLines = 1,
                                                softWrap = false
                                            )
                                        },
                                        modifier = Modifier
                                            .minimumInteractiveComponentSize()
                                            .testTag("timeout_chip_$minutes"),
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
                    CollapsibleSettingsCard(
                        title = "Backup & Data Management",
                        subtitle = "Export portable JSON backups & restore anytime",
                        expanded = backupExpanded,
                        reduceMotion = uiState.settings.reduceMotion,
                        onToggle = { backupExpanded = !backupExpanded },
                        headerTestTag = "settings_section_backup"
                    ) {
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Export a JSON backup before uninstalling, clearing app data, or switching devices. Android Keystore encryption keys are permanently erased when the app is uninstalled.",
                            style = MaterialTheme.typography.bodyMedium.copy(fontSize = 12.sp),
                            color = TextSecondary
                        )
                        if (uiState.unrecoverableJournalCount > 0) {
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = "${uiState.unrecoverableJournalCount} encrypted journal entry/entries cannot be decrypted (Keystore key missing). Restore from a saved JSON backup to recover them.",
                                style = MaterialTheme.typography.bodyMedium.copy(fontSize = 12.sp),
                                color = DangerCrimson
                            )
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        SettingsActionRow(
                            icon = Icons.Rounded.Upload,
                            title = "Export Progress Backup",
                            subtitle = "Save streak, journal, goals, My Why & settings as portable JSON",
                            onClick = {
                                if (uiState.settings.deviceLockEnabled && !uiState.isJournalUnlocked) {
                                    launchDeviceVerification(
                                        PendingDevicePromptAction.EXPORT_BACKUP,
                                        context.getString(R.string.device_lock_prompt_subtitle)
                                    )
                                } else if (uiState.unrecoverableJournalCount > 0) {
                                    showPartialExportWarning = true
                                } else {
                                    onExternalPickerLaunched()
                                    exportLauncher.launch("iron_will_backup.json")
                                }
                            },
                            testTag = "settings_export_row"
                        )
                        SettingsActionRow(
                            icon = Icons.Rounded.Download,
                            title = "Restore From Backup",
                            subtitle = "Import and validate an Iron Will JSON backup",
                            onClick = {
                                onExternalPickerLaunched()
                                importLauncher.launch(arrayOf("application/json", "*/*"))
                            },
                            testTag = "settings_restore_row"
                        )
                        SettingsActionRow(
                            icon = Icons.Rounded.Key,
                            title = "Journal Recovery & Encryption Guide",
                            subtitle = "Understand Keystore security and pre-uninstall backups",
                            onClick = { showRecoveryGuideDialog = true },
                            testTag = "settings_recovery_guide_row"
                        )
                    }
                }

                // 5. PRIVACY & ABOUT
                item {
                    CollapsibleSettingsCard(
                        title = "Information",
                        subtitle = "Offline privacy & version details",
                        expanded = infoExpanded,
                        reduceMotion = uiState.settings.reduceMotion,
                        onToggle = { infoExpanded = !infoExpanded },
                        headerTestTag = "settings_section_info"
                    ) {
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

                // 6. DANGER ZONE (SEPARATE FROM BACKUP)
                item {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(22.dp),
                        color = palette.surfaceCard,
                        border = BorderStroke(1.dp, DangerCrimson.copy(alpha = 0.42f)),
                        tonalElevation = 2.dp
                    ) {
                        Column(modifier = Modifier.padding(18.dp)) {
                            SectionHeaderRow(
                                title = stringResource(R.string.settings_danger_zone_title),
                                subtitle = stringResource(R.string.settings_danger_zone_subtitle),
                                titleColor = DangerCrimson,
                                expanded = dangerZoneExpanded,
                                onToggle = { dangerZoneExpanded = !dangerZoneExpanded },
                                testTag = "settings_section_danger_zone"
                            )
                            AnimatedVisibility(
                                visible = dangerZoneExpanded,
                                enter = if (uiState.settings.reduceMotion) EnterTransition.None else fadeIn() + expandVertically(),
                                exit = if (uiState.settings.reduceMotion) ExitTransition.None else fadeOut() + shrinkVertically()
                            ) {
                                Column {
                                    Spacer(modifier = Modifier.height(8.dp))
                                    SettingsActionRow(
                                        icon = Icons.Rounded.DeleteForever,
                                        title = "Reset All Data",
                                        subtitle = "Erase streak history, encrypted journal entries & settings",
                                        tint = DangerCrimson,
                                        onClick = { showResetAllDialog = true },
                                        testTag = "settings_reset_all_row"
                                    )
                                }
                            }
                        }
                    }
                }
            }
            ScrollTopFadeScrim(modifier = Modifier.align(Alignment.TopCenter))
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
        val todayLocal = remember { LocalDate.now() }
        val todayUtcEndMillis = remember(todayLocal) {
            todayLocal.atTime(23, 59, 59, 999_000_000)
                .atZone(ZoneOffset.UTC)
                .toInstant()
                .toEpochMilli()
        }
        val datePickerState = rememberDatePickerState(
            initialSelectedDateMillis = min(uiState.settings.streakStartTimestampMillis, todayUtcEndMillis),
            yearRange = 2000..todayLocal.year,
            selectableDates = object : SelectableDates {
                override fun isSelectableDate(utcTimeMillis: Long): Boolean {
                    return utcTimeMillis <= todayUtcEndMillis
                }

                override fun isSelectableYear(year: Int): Boolean {
                    return year <= todayLocal.year
                }
            }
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
        val is24Hour = DateFormat.is24HourFormat(context)
        val timePickerState = rememberTimePickerState(
            initialHour = currentZoned.hour,
            initialMinute = currentZoned.minute,
            is24Hour = is24Hour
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
                        val nowMillis = System.currentTimeMillis()
                        val clampedMillis = if (epochMillis > nowMillis) {
                            onShowMessage("Future start time adjusted to the current time.")
                            nowMillis
                        } else {
                            epochMillis
                        }
                        showStartTimePicker = false
                        pendingStartTimestampConfirm = clampedMillis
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

    pendingStartTimestampConfirm?.let { targetMillis ->
        AlertDialog(
            onDismissRequest = { pendingStartTimestampConfirm = null },
            containerColor = palette.surfaceCardElevated,
            titleContentColor = TextPrimary,
            textContentColor = TextSecondary,
            title = { Text("Confirm Start Date Change?") },
            text = {
                Text(
                    "Set streak start to ${DisciplineCatalog.formatDateTime(targetMillis)}?\n\n" +
                        "Your active streak duration, daily discipline scores, and unlocked milestones will be recalculated."
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onUpdateStartDate(targetMillis)
                        pendingStartTimestampConfirm = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = palette.primaryAccent)
                ) {
                    Text("Confirm Change", color = Color.White)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingStartTimestampConfirm = null }) {
                    Text("Cancel", color = TextSecondary)
                }
            }
        )
    }

    // REMINDER TIME PICKER
    if (showReminderTimePicker) {
        val is24Hour = DateFormat.is24HourFormat(context)
        val reminderTimeState = rememberTimePickerState(
            initialHour = uiState.settings.reminderHour,
            initialMinute = uiState.settings.reminderMinute,
            is24Hour = is24Hour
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

    // CONFIRM RESTORE BACKUP DIALOG
    pendingRestorePreview?.let { (json, summary) ->
        AlertDialog(
            onDismissRequest = { pendingRestorePreview = null },
            containerColor = palette.surfaceCardElevated,
            titleContentColor = TextPrimary,
            textContentColor = TextSecondary,
            title = { Text("Restore Backup?") },
            text = {
                Text(
                    "Backup verified and ready to restore:\n\n" +
                        "• Streak records: ${summary.streakCount}\n" +
                        "• Journal entries: ${summary.journalCount}\n" +
                        "• Goals: ${summary.goalCount}\n" +
                        "• Daily scores: ${summary.dailyScoreCount}\n" +
                        "• My Why reasons: ${summary.myWhyCount}\n\n" +
                        "Restoring replaces your current streak history, journal entries, goals, My Why reasons, scores, and preferences. Your local Device Lock settings remain preserved."
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        pendingRestorePreview = null
                        onImportBackup(json)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = palette.primaryAccent)
                ) {
                    Text("Restore Backup", color = Color.White)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingRestorePreview = null }) {
                    Text("Cancel", color = TextSecondary)
                }
            }
        )
    }

    // RESET ALL CONFIRMATION (2-SECOND HOLD TO CONFIRM)
    if (showResetAllDialog) {
        val holdInteractionSource = remember { MutableInteractionSource() }
        val isHolding by holdInteractionSource.collectIsPressedAsState()
        var holdProgress by remember { mutableFloatStateOf(0f) }

        LaunchedEffect(isHolding) {
            if (!isHolding) {
                holdProgress = 0f
                return@LaunchedEffect
            }
            val start = System.currentTimeMillis()
            val durationMs = 2000L
            while (isHolding) {
                val elapsed = System.currentTimeMillis() - start
                val fraction = (elapsed.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
                holdProgress = fraction
                if (fraction >= 1f) {
                    onResetAllData()
                    showResetAllDialog = false
                    break
                }
                delay(25L)
            }
        }

        AlertDialog(
            onDismissRequest = { showResetAllDialog = false },
            containerColor = palette.surfaceCardElevated,
            titleContentColor = TextPrimary,
            textContentColor = TextSecondary,
            title = { Text("Erase All Data?") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        text = "This permanently deletes all streak history, encrypted journal entries, My Why reasons, custom goals, and resets your timer to now. Without a previously exported JSON backup, deleted journal entries cannot be recovered.",
                        style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.sp)
                    )
                    Text(
                        text = stringResource(R.string.reset_all_hold_instruction),
                        style = MaterialTheme.typography.labelLarge.copy(fontSize = 13.sp),
                        color = DangerCrimson
                    )
                    LinearProgressIndicator(
                        progress = { holdProgress },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(8.dp)
                            .clip(RoundedCornerShape(50)),
                        color = DangerCrimson,
                        trackColor = Color.White.copy(alpha = 0.14f)
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {},
                    interactionSource = holdInteractionSource,
                    colors = ButtonDefaults.buttonColors(containerColor = DangerCrimson),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("confirm_reset_all_hold_button")
                ) {
                    val percent = (holdProgress * 100f).toInt().coerceIn(0, 100)
                    Text(
                        text = if (isHolding && holdProgress > 0f) {
                            stringResource(R.string.reset_all_holding_progress, percent)
                        } else {
                            stringResource(R.string.reset_all_hold_button)
                        },
                        color = Color.White,
                        fontSize = 14.sp
                    )
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showResetAllDialog = false },
                    modifier = Modifier.minimumInteractiveComponentSize()
                ) {
                    Text("Cancel", color = TextPrimary, fontSize = 14.sp)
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
                    "Iron Will – No Relapse operates 100% offline. Private Journal entries are encrypted at rest with AES-256-GCM via Android Keystore, optional journal access can be gated by your phone's native screen lock or biometrics, and Android cloud auto-backup is disabled (allowBackup=false).\n\nBecause your Keystore key never leaves this device, uninstalling or clearing app data permanently destroys access unless you first export a JSON backup."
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

    if (showPartialExportWarning) {
        AlertDialog(
            onDismissRequest = { showPartialExportWarning = false },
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
                        showPartialExportWarning = false
                        onExternalPickerLaunched()
                        exportLauncher.launch("iron_will_backup.json")
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = palette.primaryAccent)
                ) {
                    Text("Export Anyway", color = Color.White)
                }
            },
            dismissButton = {
                TextButton(onClick = { showPartialExportWarning = false }) {
                    Text("Cancel", color = TextSecondary)
                }
            }
        )
    }
}

@Composable
private fun CollapsibleSettingsCard(
    title: String,
    subtitle: String,
    expanded: Boolean,
    reduceMotion: Boolean,
    onToggle: () -> Unit,
    headerTestTag: String,
    content: @Composable ColumnScope.() -> Unit
) {
    GlassCard {
        SectionHeaderRow(
            title = title,
            subtitle = subtitle,
            titleColor = TextPrimary,
            expanded = expanded,
            onToggle = onToggle,
            testTag = headerTestTag
        )
        AnimatedVisibility(
            visible = expanded,
            enter = if (reduceMotion) EnterTransition.None else fadeIn() + expandVertically(),
            exit = if (reduceMotion) ExitTransition.None else fadeOut() + shrinkVertically()
        ) {
            Column(content = content)
        }
    }
}

@Composable
private fun SectionHeaderRow(
    title: String,
    subtitle: String,
    titleColor: Color,
    expanded: Boolean,
    onToggle: () -> Unit,
    testTag: String
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onToggle)
            .padding(vertical = 4.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(end = 8.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = titleColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium.copy(fontSize = 12.sp),
                color = TextSecondary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
        Icon(
            imageVector = if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
            contentDescription = if (expanded) "Collapse $title" else "Expand $title",
            tint = TextSecondary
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
    enabled: Boolean = true,
    tint: Color = LocalAppPalette.current.secondaryAccent
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(12.dp))
            .clickable(enabled = enabled, onClick = onClick)
            .alpha(if (enabled) 1f else 0.45f)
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
                color = if (tint == DangerCrimson) DangerCrimson else TextPrimary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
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
