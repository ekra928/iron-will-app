package com.example.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.IronWillApplication
import com.example.data.local.DailyScoreEntity
import com.example.data.local.GoalMilestoneEntity
import com.example.data.local.JournalEntryEntity
import com.example.data.local.StreakRecordEntity
import com.example.data.preferences.UserSettings
import com.example.data.repository.ExportBackupResult
import com.example.data.repository.IronWillRepository
import com.example.domain.AchievementDef
import com.example.domain.AppThemePalette
import com.example.domain.DailyScoreBreakdown
import com.example.domain.DailyScoreCalculator
import com.example.domain.DisciplineCatalog
import com.example.domain.DisciplineLevel
import com.example.domain.ElapsedStreakTime
import com.example.notifications.NotificationHelper
import com.example.security.JournalLockManager
import com.example.widget.IronWillWidgetProvider
import java.time.LocalDate
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class IronWillUiState(
    val isReady: Boolean = false,
    val settings: UserSettings = UserSettings(),
    val elapsed: ElapsedStreakTime = ElapsedStreakTime(0L, 0L, 0L, 0L, 0L),
    val currentLevel: DisciplineLevel = DisciplineCatalog.levels.first(),
    val nextLevel: DisciplineLevel? = DisciplineCatalog.levels.getOrNull(1),
    val themePalette: AppThemePalette = DisciplineCatalog.themes.first(),
    val streakHistory: List<StreakRecordEntity> = emptyList(),
    val journalEntries: List<JournalEntryEntity> = emptyList(),
    val unrecoverableJournalCount: Int = 0,
    val goals: List<GoalMilestoneEntity> = emptyList(),
    val dailyScores: List<DailyScoreEntity> = emptyList(),
    val todayScore: DailyScoreBreakdown = DailyScoreBreakdown(
        dateIso = LocalDate.now().toString(),
        totalScore = 0,
        streakPoints = 0,
        journalPoints = 0,
        goalPoints = 0,
        message = DailyScoreCalculator.motivationalMessageForScore(0)
    ),
    val isJournalUnlocked: Boolean = true,
    val pinLockoutRemainingSeconds: Int = 0,
    val dailyQuote: String = DisciplineCatalog.dailyQuoteForToday(),
    val snackbarMessage: String? = null
) {
    val bestStreakMillis: Long
        get() = maxOf(settings.bestStreakMillis, elapsed.totalMillis)

    val goalProgressFraction: Float
        get() {
            val targetMillis = settings.activeGoalDays.coerceAtLeast(1) * 86_400_000.0
            return (elapsed.totalMillis.toDouble() / targetMillis).toFloat().coerceIn(0f, 1f)
        }

    val goalRemainingDays: Long
        get() {
            val targetMillis = settings.activeGoalDays.coerceAtLeast(1) * 86_400_000L
            val remaining = (targetMillis - elapsed.totalMillis).coerceAtLeast(0L)
            return (remaining + 86_399_999L) / 86_400_000L
        }

    val unlockedAchievements: Set<String>
        get() {
            val earned = settings.unlockedAchievementIds.toMutableSet()
            val bestHours = maxOf(elapsed.totalHours, settings.bestStreakMillis / (1000L * 60L * 60L))
            DisciplineCatalog.achievements.forEach { ach ->
                if (ach.requiredJournalCount > 0) {
                    if (journalEntries.size >= ach.requiredJournalCount) earned.add(ach.id)
                } else if (bestHours >= ach.requiredHours) {
                    earned.add(ach.id)
                }
            }
            return earned
        }
}

class IronWillViewModel(
    application: Application,
    private val repository: IronWillRepository
) : AndroidViewModel(application) {

    private val tickerFlow = flow {
        while (true) {
            emit(System.currentTimeMillis())
            delay(1000L)
        }
    }

    private val snackbarMessageFlow = MutableStateFlow<String?>(null)
    private val isAppForegroundFlow = MutableStateFlow(true)
    private val lastJournalUnlockMillisFlow = MutableStateFlow(0L)
    private val lastJournalActivityMillisFlow = MutableStateFlow(0L)
    private val backgroundedAtMillisFlow = MutableStateFlow(0L)
    private val failedPinAttemptsFlow = MutableStateFlow(0)
    private val pinLockoutUntilMillisFlow = MutableStateFlow(0L)

    private val securitySessionFlow = combine(
        lastJournalUnlockMillisFlow,
        lastJournalActivityMillisFlow,
        failedPinAttemptsFlow,
        pinLockoutUntilMillisFlow
    ) { unlockMillis, activityMillis, failedAttempts, lockoutUntil ->
        SecuritySessionState(
            lastUnlockMillis = unlockMillis,
            lastActivityMillis = activityMillis,
            failedPinAttempts = failedAttempts,
            lockoutUntilMillis = lockoutUntil
        )
    }

    private val primaryDataFlow = combine(
        repository.userSettings,
        repository.streakHistory,
        repository.journalEntries,
        repository.goals,
        repository.dailyScores
    ) { settings, history, journal, goals, scores ->
        BaseDataBundle(settings, history, journal, 0, goals, scores)
    }

    private val baseDataFlow = combine(
        primaryDataFlow,
        repository.unrecoverableJournalCount
    ) { bundle, unrecoverableCount ->
        bundle.copy(unrecoverableJournalCount = unrecoverableCount)
    }

    val uiState: StateFlow<IronWillUiState> = combine(
        baseDataFlow,
        tickerFlow,
        snackbarMessageFlow,
        securitySessionFlow
    ) { data, nowMillis, snackbar, session ->
        val startMillis = if (data.settings.streakStartTimestampMillis > 0L) {
            data.settings.streakStartTimestampMillis
        } else {
            nowMillis
        }
        val elapsed = ElapsedStreakTime.fromTimestamps(startMillis, nowMillis)
        val currentLevel = DisciplineCatalog.currentLevelForDays(elapsed.days)
        val nextLevel = DisciplineCatalog.nextLevelForDays(elapsed.days)
        val palette = DisciplineCatalog.themeById(data.settings.selectedThemeId)

        val todayBreakdown = DailyScoreCalculator.calculateForDate(
            date = LocalDate.now(),
            streakStartMillis = startMillis,
            streakHistory = data.history,
            journalEntries = data.journal,
            goals = data.goals,
            activeGoalDays = data.settings.activeGoalDays,
            nowMillis = nowMillis
        )

        val lockActive = data.settings.journalLockEnabled && data.settings.journalPinEncrypted.isNotBlank()
        val timeoutMillis = data.settings.journalLockTimeoutMinutes * 60_000L
        val lastActiveOrUnlock = maxOf(session.lastUnlockMillis, session.lastActivityMillis)
        val unlocked = if (!lockActive) {
            true
        } else if (session.lastUnlockMillis <= 0L) {
            false
        } else if (timeoutMillis == 0L) {
            true // Locked explicitly on background via onAppBackgrounded()
        } else {
            (nowMillis - lastActiveOrUnlock) <= timeoutMillis
        }

        val exposedJournalEntries = if (lockActive && !unlocked) {
            data.journal.map { entry ->
                entry.copy(
                    title = "Locked Journal Entry",
                    content = ""
                )
            }
        } else {
            data.journal
        }

        val lockoutRemainingSeconds = if (session.lockoutUntilMillis > nowMillis) {
            ((session.lockoutUntilMillis - nowMillis + 999L) / 1000L).toInt()
        } else {
            0
        }

        IronWillUiState(
            isReady = data.settings.streakStartTimestampMillis > 0L,
            settings = data.settings,
            elapsed = elapsed,
            currentLevel = currentLevel,
            nextLevel = nextLevel,
            themePalette = palette,
            streakHistory = data.history,
            journalEntries = exposedJournalEntries,
            unrecoverableJournalCount = data.unrecoverableJournalCount,
            goals = data.goals,
            dailyScores = data.scores,
            todayScore = todayBreakdown,
            isJournalUnlocked = unlocked,
            pinLockoutRemainingSeconds = lockoutRemainingSeconds,
            dailyQuote = DisciplineCatalog.dailyQuoteForToday(),
            snackbarMessage = snackbar
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = IronWillUiState()
    )

    init {
        viewModelScope.launch {
            repository.initializeDefaults()
            val settings = repository.userSettings.first()
            if (settings.reminderEnabled) {
                NotificationHelper.scheduleDailyReminder(
                    getApplication(),
                    true,
                    settings.reminderHour,
                    settings.reminderMinute
                )
            }
            IronWillWidgetProvider.updateAllWidgets(getApplication())
        }
        observeMilestonesAndAchievements()
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    private fun observeMilestonesAndAchievements() {
        var lastPersistedScoreKey = ""
        viewModelScope.launch {
            isAppForegroundFlow
                .flatMapLatest { inForeground ->
                    if (inForeground) uiState else emptyFlow()
                }
                .collect { state ->
                if (!state.isReady) return@collect

                // Persist today's deduplicated daily score whenever its breakdown changes
                val scoreKey = "${state.todayScore.dateIso}:${state.todayScore.totalScore}:${state.todayScore.streakPoints}:${state.todayScore.journalPoints}:${state.todayScore.goalPoints}"
                if (scoreKey != lastPersistedScoreKey) {
                    lastPersistedScoreKey = scoreKey
                    repository.upsertDailyScore(DailyScoreCalculator.toEntity(state.todayScore))
                }

                // Persist best streak milestone if beaten
                if (state.elapsed.totalMillis > state.settings.bestStreakMillis + 60_000L) {
                    repository.updateBestStreakIfNeeded(state.elapsed.totalMillis)
                }

                // Check newly unlocked achievements
                val alreadyStored = state.settings.unlockedAchievementIds
                val newlyUnlocked = mutableListOf<AchievementDef>()
                val bestHours = maxOf(
                    state.elapsed.totalHours,
                    state.settings.bestStreakMillis / (1000L * 60L * 60L)
                )

                DisciplineCatalog.achievements.forEach { ach ->
                    val met = if (ach.requiredJournalCount > 0) {
                        state.journalEntries.size >= ach.requiredJournalCount
                    } else {
                        bestHours >= ach.requiredHours
                    }
                    if (met && ach.id !in alreadyStored) {
                        newlyUnlocked.add(ach)
                    }
                }

                if (newlyUnlocked.isNotEmpty()) {
                    repository.markAchievementsUnlocked(newlyUnlocked.map { it.id }.toSet())
                    val first = newlyUnlocked.first()
                    NotificationHelper.showMilestoneNotification(
                        context = getApplication(),
                        title = "Achievement Unlocked: ${first.title}",
                        body = first.description,
                        notificationId = 5000 + (first.id.hashCode() and 0x7FFF)
                    )
                }

                // Check goal completion notification
                val goalDays = state.settings.activeGoalDays
                if (goalDays > 0 && state.elapsed.days >= goalDays && state.settings.goalNotifiedDays < goalDays) {
                    repository.markGoalNotified(goalDays)
                    state.goals.firstOrNull { it.targetDays == goalDays && !it.isCompleted }?.let { goal ->
                        repository.markGoalCompleted(goal)
                    }
                    NotificationHelper.showMilestoneNotification(
                        context = getApplication(),
                        title = "$goalDays-Day Goal Conquered!",
                        body = "You reached your milestone: ${state.settings.personalMilestoneTitle}. Keep climbing!",
                        notificationId = 6000 + goalDays
                    )
                }
            }
        }
    }

    fun resetStreak(reasonNote: String) {
        viewModelScope.launch {
            repository.resetStreak(reasonNote)
            IronWillWidgetProvider.updateAllWidgets(getApplication())
            snackbarMessageFlow.value = "Streak archived to Story history. Fresh start begun."
        }
    }

    fun updateStreakStartDate(newStartMillis: Long) {
        viewModelScope.launch {
            repository.updateStreakStartDate(newStartMillis)
            IronWillWidgetProvider.updateAllWidgets(getApplication())
            snackbarMessageFlow.value = "Streak start date updated."
        }
    }

    fun setTheme(themeId: String) {
        viewModelScope.launch {
            repository.setTheme(themeId)
        }
    }

    fun setCustomQuote(quote: String) {
        viewModelScope.launch {
            repository.setCustomQuote(quote)
            IronWillWidgetProvider.updateAllWidgets(getApplication())
            snackbarMessageFlow.value = "Motivational header updated."
        }
    }

    fun setBadge(label: String, iconId: String) {
        viewModelScope.launch {
            repository.setBadge(label, iconId)
            snackbarMessageFlow.value = "Motivation badge customized."
        }
    }

    fun setActiveGoal(days: Int, title: String? = null) {
        viewModelScope.launch {
            repository.setActiveGoal(days, title)
            IronWillWidgetProvider.updateAllWidgets(getApplication())
            snackbarMessageFlow.value = "Target goal set to $days days."
        }
    }

    fun setPersonalMilestoneTitle(title: String) {
        viewModelScope.launch {
            repository.setPersonalMilestoneTitle(title)
            snackbarMessageFlow.value = "Personal milestone updated."
        }
    }

    fun addCustomGoal(targetDays: Int, title: String, description: String) {
        viewModelScope.launch {
            repository.addCustomGoal(targetDays, title, description)
            repository.setActiveGoal(targetDays, title)
            IronWillWidgetProvider.updateAllWidgets(getApplication())
            snackbarMessageFlow.value = "Custom $targetDays-day goal created and activated."
        }
    }

    fun deleteGoal(goalId: Long) {
        viewModelScope.launch {
            repository.deleteGoal(goalId)
            snackbarMessageFlow.value = "Custom goal removed."
        }
    }

    fun addJournalEntry(title: String, content: String, category: String, mood: String) {
        touchJournalSession()
        viewModelScope.launch {
            val currentDays = uiState.value.elapsed.days.toInt()
            repository.addJournalEntry(title, content, category, mood, currentDays)
            snackbarMessageFlow.value = "Story entry saved."
        }
    }

    fun updateJournalEntry(entry: JournalEntryEntity) {
        touchJournalSession()
        viewModelScope.launch {
            val updated = repository.updateJournalEntry(entry)
            snackbarMessageFlow.value = if (updated) {
                "Story entry updated."
            } else {
                "Cannot overwrite encrypted entry while its Keystore key is unavailable."
            }
        }
    }

    fun deleteJournalEntry(id: Long) {
        touchJournalSession()
        viewModelScope.launch {
            repository.deleteJournalEntry(id)
            snackbarMessageFlow.value = "Entry deleted."
        }
    }

    fun deleteStreakRecord(id: Long) {
        viewModelScope.launch {
            repository.deleteStreakRecord(id)
            snackbarMessageFlow.value = "Streak record removed."
        }
    }

    fun setReminder(enabled: Boolean, hour: Int, minute: Int) {
        viewModelScope.launch {
            repository.setReminder(enabled, hour, minute)
            NotificationHelper.scheduleDailyReminder(getApplication(), enabled, hour, minute)
            snackbarMessageFlow.value = if (enabled) {
                String.format(Locale.getDefault(), "Daily reminder scheduled for %02d:%02d", hour, minute)
            } else {
                "Daily reminder disabled."
            }
        }
    }

    fun sendTestNotification() {
        NotificationHelper.showDailyReminder(getApplication())
        snackbarMessageFlow.value = "Motivational notification sent."
    }

    // JOURNAL LOCK CONTROLS
    fun enableJournalLockWithPin(pin: String) {
        viewModelScope.launch {
            val payload = withContext(Dispatchers.Default) {
                JournalLockManager.createEncryptedPinPayload(pin)
            }
            repository.setJournalLock(enabled = true, encryptedPinPayload = payload)
            val now = System.currentTimeMillis()
            lastJournalUnlockMillisFlow.value = now
            lastJournalActivityMillisFlow.value = now
            failedPinAttemptsFlow.value = 0
            pinLockoutUntilMillisFlow.value = 0L
            snackbarMessageFlow.value = "Private Journal Lock enabled."
        }
    }

    fun updateJournalPin(newPin: String) {
        viewModelScope.launch {
            val payload = withContext(Dispatchers.Default) {
                JournalLockManager.createEncryptedPinPayload(newPin)
            }
            repository.setJournalLock(enabled = true, encryptedPinPayload = payload)
            touchJournalSession()
            snackbarMessageFlow.value = "Journal PIN updated."
        }
    }

    fun disableJournalLock() {
        viewModelScope.launch {
            repository.setJournalLock(enabled = false, encryptedPinPayload = "")
            lastJournalUnlockMillisFlow.value = 0L
            lastJournalActivityMillisFlow.value = 0L
            failedPinAttemptsFlow.value = 0
            pinLockoutUntilMillisFlow.value = 0L
            snackbarMessageFlow.value = "Private Journal Lock disabled."
        }
    }

    fun setJournalBiometricEnabled(enabled: Boolean) {
        viewModelScope.launch {
            repository.setJournalBiometricEnabled(enabled)
        }
    }

    fun setJournalLockTimeoutMinutes(minutes: Int) {
        touchJournalSession()
        viewModelScope.launch {
            repository.setJournalLockTimeoutMinutes(minutes)
            snackbarMessageFlow.value = if (minutes == 0) {
                "Journal will lock immediately when leaving the app."
            } else {
                "Journal lock timeout set to $minutes min."
            }
        }
    }

    suspend fun verifyAndUnlockJournalPin(pin: String): Boolean {
        val now = System.currentTimeMillis()
        if (now < pinLockoutUntilMillisFlow.value) {
            return false
        }
        val payload = uiState.value.settings.journalPinEncrypted
        val valid = withContext(Dispatchers.Default) {
            JournalLockManager.verifyPin(pin, payload)
        }
        if (valid) {
            failedPinAttemptsFlow.value = 0
            pinLockoutUntilMillisFlow.value = 0L
            lastJournalUnlockMillisFlow.value = now
            lastJournalActivityMillisFlow.value = now
        } else {
            val attempts = failedPinAttemptsFlow.value + 1
            if (attempts >= MAX_PIN_ATTEMPTS) {
                failedPinAttemptsFlow.value = 0
                pinLockoutUntilMillisFlow.value = now + PIN_LOCKOUT_MILLIS
            } else {
                failedPinAttemptsFlow.value = attempts
            }
        }
        return valid
    }

    fun markJournalBiometricUnlocked() {
        val now = System.currentTimeMillis()
        failedPinAttemptsFlow.value = 0
        pinLockoutUntilMillisFlow.value = 0L
        lastJournalUnlockMillisFlow.value = now
        lastJournalActivityMillisFlow.value = now
    }

    fun touchJournalSession() {
        if (lastJournalUnlockMillisFlow.value > 0L) {
            lastJournalActivityMillisFlow.value = System.currentTimeMillis()
        }
    }

    fun lockJournalManually() {
        lastJournalUnlockMillisFlow.value = 0L
        lastJournalActivityMillisFlow.value = 0L
    }

    fun onAppBackgrounded(isChangingConfig: Boolean = false) {
        if (isChangingConfig) return
        isAppForegroundFlow.value = false
        val s = uiState.value.settings
        if (!s.journalLockEnabled) return
        backgroundedAtMillisFlow.value = System.currentTimeMillis()
        if (s.journalLockTimeoutMinutes == 0) {
            lastJournalUnlockMillisFlow.value = 0L
            lastJournalActivityMillisFlow.value = 0L
        }
    }

    fun onAppForegrounded() {
        isAppForegroundFlow.value = true
        val bgAt = backgroundedAtMillisFlow.value
        backgroundedAtMillisFlow.value = 0L
        val s = uiState.value.settings
        if (!s.journalLockEnabled || bgAt <= 0L) return
        val timeoutMillis = s.journalLockTimeoutMinutes * 60_000L
        if (timeoutMillis == 0L || (System.currentTimeMillis() - bgAt) >= timeoutMillis) {
            lastJournalUnlockMillisFlow.value = 0L
            lastJournalActivityMillisFlow.value = 0L
        }
    }

    suspend fun exportBackupDetails(): ExportBackupResult = repository.exportBackupDetails()

    fun importBackupJson(json: String) {
        viewModelScope.launch {
            val result = repository.importBackupJson(json)
            snackbarMessageFlow.value = result.fold(
                onSuccess = { summary ->
                    val restored = repository.userSettings.first()
                    NotificationHelper.scheduleDailyReminder(
                        getApplication(),
                        restored.reminderEnabled,
                        restored.reminderHour,
                        restored.reminderMinute
                    )
                    IronWillWidgetProvider.updateAllWidgets(getApplication())
                    "Restored ${summary.journalCount} journal entries, ${summary.streakCount} streaks, and ${summary.goalCount} goals. Local lock settings preserved."
                },
                onFailure = { error ->
                    val reason = error.message ?: "Invalid or corrupted backup data."
                    "Restore failed (existing data untouched): $reason"
                }
            )
        }
    }

    fun resetAllData() {
        viewModelScope.launch {
            NotificationHelper.scheduleDailyReminder(getApplication(), false, 20, 0)
            repository.resetAllData()
            lastJournalUnlockMillisFlow.value = 0L
            lastJournalActivityMillisFlow.value = 0L
            IronWillWidgetProvider.updateAllWidgets(getApplication())
            snackbarMessageFlow.value = "All app data has been reset."
        }
    }

    fun showMessage(message: String) {
        snackbarMessageFlow.value = message
    }

    fun clearSnackbar() {
        snackbarMessageFlow.value = null
    }

    private data class BaseDataBundle(
        val settings: UserSettings,
        val history: List<StreakRecordEntity>,
        val journal: List<JournalEntryEntity>,
        val unrecoverableJournalCount: Int,
        val goals: List<GoalMilestoneEntity>,
        val scores: List<DailyScoreEntity>
    )

    private data class SecuritySessionState(
        val lastUnlockMillis: Long,
        val lastActivityMillis: Long,
        val failedPinAttempts: Int,
        val lockoutUntilMillis: Long
    )

    companion object {
        private const val MAX_PIN_ATTEMPTS = 5
        private const val PIN_LOCKOUT_MILLIS = 30_000L

        fun provideFactory(application: IronWillApplication): ViewModelProvider.Factory {
            return object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : androidx.lifecycle.ViewModel> create(modelClass: Class<T>): T {
                    return IronWillViewModel(application, application.repository) as T
                }
            }
        }
    }
}
