package com.example.ui

import android.app.Application
import android.os.SystemClock
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.IronWillApplication
import com.example.data.local.DailyScoreEntity
import com.example.data.local.GoalMilestoneEntity
import com.example.data.local.JournalEntryEntity
import com.example.data.local.MyWhyEntity
import com.example.data.local.StreakRecordEntity
import com.example.data.preferences.JournalDraft
import com.example.data.preferences.UserSettings
import com.example.data.repository.ExportBackupResult
import com.example.data.repository.ImportBackupSummary
import com.example.data.repository.IronWillRepository
import com.example.data.repository.JournalUpdateOutcome
import com.example.domain.AchievementDef
import com.example.domain.AppThemePalette
import com.example.domain.DailyScoreBreakdown
import com.example.domain.DailyScoreCalculator
import com.example.domain.DisciplineCatalog
import com.example.domain.DisciplineLevel
import com.example.domain.ElapsedStreakTime
import com.example.domain.MyWhySelector
import com.example.notifications.NotificationHelper
import com.example.widget.IronWillWidgetProvider
import java.time.LocalDate
import java.util.Locale
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class LiveTimerState(
    val elapsed: ElapsedStreakTime = ElapsedStreakTime(0L, 0L, 0L, 0L, 0L),
    val activeGoalDays: Int = 30,
    val goalProgressFraction: Float = 0f,
    val goalRemainingDays: Long = 30L,
    val bestStreakMillis: Long = 0L,
    val currentLevel: DisciplineLevel = DisciplineCatalog.levels.first(),
    val nextLevel: DisciplineLevel? = DisciplineCatalog.levels.getOrNull(1)
)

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
    val myWhyReasons: List<MyWhyEntity> = emptyList(),
    val dailyMyWhy: MyWhyEntity? = null,
    val todayScore: DailyScoreBreakdown = DailyScoreBreakdown(
        dateIso = LocalDate.now().toString(),
        totalScore = 0,
        streakPoints = 0,
        journalPoints = 0,
        goalPoints = 0,
        message = DailyScoreCalculator.motivationalMessageForScore(0)
    ),
    val isJournalUnlocked: Boolean = true,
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
    private val repository: IronWillRepository,
    private val elapsedRealtimeProvider: () -> Long = { SystemClock.elapsedRealtime() }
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
    private val backgroundedAtElapsedMillisFlow = MutableStateFlow(0L)
    @Volatile
    private var suppressNextBackgroundLock = false

    private val securitySessionFlow = combine(
        lastJournalUnlockMillisFlow,
        lastJournalActivityMillisFlow
    ) { unlockMillis, activityMillis ->
        SecuritySessionState(
            lastUnlockMillis = unlockMillis,
            lastActivityMillis = activityMillis
        )
    }

    private val secondaryDataFlow = combine(
        repository.goals,
        repository.dailyScores,
        repository.myWhyReasons,
        ::Triple
    )

    private val baseDataFlow = combine(
        repository.userSettings,
        repository.streakHistory,
        repository.journalProjection,
        secondaryDataFlow
    ) { settings, history, journalProjection, (goals, scores, myWhy) ->
        BaseDataBundle(
            settings = settings,
            history = history,
            journal = journalProjection.entries,
            unrecoverableJournalCount = journalProjection.unrecoverableCount,
            goals = goals,
            scores = scores,
            myWhy = myWhy
        )
    }

    private val timerConfigFlow = repository.userSettings
        .map { Triple(it.streakStartTimestampMillis, it.activeGoalDays, it.bestStreakMillis) }
        .distinctUntilChanged()

    val liveTimerState: StateFlow<LiveTimerState> = combine(
        timerConfigFlow,
        tickerFlow
    ) { (rawStartMillis, goalDays, storedBestMillis), nowMillis ->
        val startMillis = if (rawStartMillis > 0L) rawStartMillis else nowMillis
        val elapsed = ElapsedStreakTime.fromTimestamps(startMillis, nowMillis)
        val safeGoalDays = goalDays.coerceAtLeast(1)
        val targetMillis = safeGoalDays * 86_400_000.0
        val progressFraction = (elapsed.totalMillis.toDouble() / targetMillis).toFloat().coerceIn(0f, 1f)
        val remainingMillis = (safeGoalDays * 86_400_000L - elapsed.totalMillis).coerceAtLeast(0L)
        val remainingDays = (remainingMillis + 86_399_999L) / 86_400_000L
        LiveTimerState(
            elapsed = elapsed,
            activeGoalDays = safeGoalDays,
            goalProgressFraction = progressFraction,
            goalRemainingDays = remainingDays,
            bestStreakMillis = maxOf(storedBestMillis, elapsed.totalMillis),
            currentLevel = DisciplineCatalog.currentLevelForDays(elapsed.days),
            nextLevel = DisciplineCatalog.nextLevelForDays(elapsed.days)
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = LiveTimerState()
    )

    val uiState: StateFlow<IronWillUiState> = combine(
        baseDataFlow,
        snackbarMessageFlow,
        securitySessionFlow
    ) { data, snackbar, session ->
        val nowMillis = System.currentTimeMillis()
        val startMillis = if (data.settings.streakStartTimestampMillis > 0L) {
            data.settings.streakStartTimestampMillis
        } else {
            nowMillis
        }
        val elapsed = ElapsedStreakTime.fromTimestamps(startMillis, nowMillis)
        val currentLevel = DisciplineCatalog.currentLevelForDays(elapsed.days)
        val nextLevel = DisciplineCatalog.nextLevelForDays(elapsed.days)
        val palette = DisciplineCatalog.themeById(data.settings.selectedThemeId)
        val today = LocalDate.now()

        val todayBreakdown = DailyScoreCalculator.calculateForDate(
            date = today,
            streakStartMillis = startMillis,
            streakHistory = data.history,
            journalEntries = data.journal,
            goals = data.goals,
            activeGoalDays = data.settings.activeGoalDays,
            nowMillis = nowMillis
        )

        val lockActive = data.settings.deviceLockEnabled
        val unlocked = !lockActive || session.lastUnlockMillis > 0L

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

        val dailyMyWhy = MyWhySelector.selectDailyReason(data.myWhy, today)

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
            myWhyReasons = data.myWhy,
            dailyMyWhy = dailyMyWhy,
            todayScore = todayBreakdown,
            isJournalUnlocked = unlocked,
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
            runCatching {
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
        }
        observeMilestonesAndAchievements()
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    private fun observeMilestonesAndAchievements() {
        var lastPersistedScoreKey = ""
        val milestoneTicksFlow = liveTimerState
            .map { it.elapsed.totalHours to it.elapsed.days }
            .distinctUntilChanged()
        viewModelScope.launch {
            isAppForegroundFlow
                .flatMapLatest { inForeground ->
                    if (inForeground) {
                        combine(uiState, milestoneTicksFlow) { state, _ -> state }
                    } else {
                        emptyFlow()
                    }
                }
                .collect { state ->
                    if (!state.isReady) return@collect

                    runCatching {
                        val nowMillis = System.currentTimeMillis()
                        val startMillis = state.settings.streakStartTimestampMillis
                        val currentElapsed = ElapsedStreakTime.fromTimestamps(startMillis, nowMillis)
                        val todayBreakdown = DailyScoreCalculator.calculateForDate(
                            date = LocalDate.now(),
                            streakStartMillis = startMillis,
                            streakHistory = state.streakHistory,
                            journalEntries = state.journalEntries,
                            goals = state.goals,
                            activeGoalDays = state.settings.activeGoalDays,
                            nowMillis = nowMillis
                        )
                        val scoreKey = "${todayBreakdown.dateIso}:${todayBreakdown.totalScore}:${todayBreakdown.streakPoints}:${todayBreakdown.journalPoints}:${todayBreakdown.goalPoints}"
                        if (scoreKey != lastPersistedScoreKey) {
                            lastPersistedScoreKey = scoreKey
                            repository.upsertDailyScore(DailyScoreCalculator.toEntity(todayBreakdown))
                        }

                        if (currentElapsed.totalMillis > state.settings.bestStreakMillis + 60_000L) {
                            repository.updateBestStreakIfNeeded(currentElapsed.totalMillis)
                        }

                        val alreadyStored = state.settings.unlockedAchievementIds
                        val newlyUnlocked = mutableListOf<AchievementDef>()
                        val bestHours = maxOf(
                            currentElapsed.totalHours,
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

                        val goalDays = state.settings.activeGoalDays
                        if (goalDays > 0 && currentElapsed.days >= goalDays && state.settings.goalNotifiedDays < goalDays) {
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
            val startMillis = uiState.value.settings.streakStartTimestampMillis
            val currentDays = ElapsedStreakTime.fromTimestamps(startMillis, System.currentTimeMillis()).days.toInt()
            val result = repository.addJournalEntry(title, content, category, mood, currentDays)
            if (result.isSuccess) {
                repository.clearJournalDraft()
            }
            snackbarMessageFlow.value = result.fold(
                onSuccess = { "Story entry saved." },
                onFailure = { "Unable to encrypt journal entry using Android Keystore." }
            )
        }
    }

    suspend fun loadJournalDraft(): JournalDraft? = repository.loadJournalDraft()

    fun saveJournalDraft(title: String, content: String, category: String, mood: String) {
        viewModelScope.launch {
            repository.saveJournalDraft(
                JournalDraft(
                    title = title,
                    content = content,
                    category = category,
                    mood = mood
                )
            )
        }
    }

    fun clearJournalDraft() {
        viewModelScope.launch {
            repository.clearJournalDraft()
        }
    }

    fun updateJournalEntry(entry: JournalEntryEntity) {
        touchJournalSession()
        viewModelScope.launch {
            when (repository.updateJournalEntryDetailed(entry)) {
                JournalUpdateOutcome.Success ->
                    snackbarMessageFlow.value = "Story entry updated."
                JournalUpdateOutcome.UnrecoverableProtected ->
                    snackbarMessageFlow.value = "Cannot overwrite encrypted entry while its Keystore key is unavailable."
                is JournalUpdateOutcome.EncryptionFailed ->
                    snackbarMessageFlow.value = "Unable to encrypt updated entry using Android Keystore."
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

    // 6.0 DEVICE LOCK & REDUCE MOTION
    fun setDeviceLockEnabled(enabled: Boolean) {
        viewModelScope.launch {
            repository.setDeviceLockEnabled(enabled)
            if (enabled) {
                val now = System.currentTimeMillis()
                lastJournalUnlockMillisFlow.value = now
                lastJournalActivityMillisFlow.value = now
                snackbarMessageFlow.value = "Device lock enabled for Story journal."
            } else {
                lastJournalUnlockMillisFlow.value = 0L
                lastJournalActivityMillisFlow.value = 0L
                backgroundedAtElapsedMillisFlow.value = 0L
                snackbarMessageFlow.value = "Device lock disabled."
            }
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

    fun setReduceMotion(enabled: Boolean) {
        viewModelScope.launch {
            repository.setReduceMotion(enabled)
        }
    }

    fun markDeviceUnlocked() {
        val now = System.currentTimeMillis()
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

    fun markExternalFlowLaunched() {
        suppressNextBackgroundLock = true
    }

    fun onAppBackgrounded(isChangingConfig: Boolean = false) {
        if (isChangingConfig) return
        isAppForegroundFlow.value = false
        if (suppressNextBackgroundLock) return
        val s = uiState.value.settings
        if (!s.deviceLockEnabled) return
        backgroundedAtElapsedMillisFlow.value = elapsedRealtimeProvider()
        if (s.journalLockTimeoutMinutes == 0) {
            lastJournalUnlockMillisFlow.value = 0L
            lastJournalActivityMillisFlow.value = 0L
        }
    }

    fun onAppForegrounded() {
        isAppForegroundFlow.value = true
        if (suppressNextBackgroundLock) {
            suppressNextBackgroundLock = false
            backgroundedAtElapsedMillisFlow.value = 0L
            return
        }
        val bgAt = backgroundedAtElapsedMillisFlow.value
        backgroundedAtElapsedMillisFlow.value = 0L
        val s = uiState.value.settings
        if (!s.deviceLockEnabled || bgAt <= 0L) return
        val timeoutMillis = s.journalLockTimeoutMinutes * 60_000L
        if (timeoutMillis == 0L || (elapsedRealtimeProvider() - bgAt) >= timeoutMillis) {
            lastJournalUnlockMillisFlow.value = 0L
            lastJournalActivityMillisFlow.value = 0L
        }
    }

    // 6.1 SOS ALTERNATIVE ACTIONS
    fun addSosAction(action: String) {
        val cleaned = action.trim().take(80)
        if (cleaned.isBlank()) return
        viewModelScope.launch {
            val current = repository.userSettings.first().sosActions
            repository.setSosActions(current + cleaned)
        }
    }

    fun updateSosAction(index: Int, updatedText: String) {
        val cleaned = updatedText.trim().take(80)
        if (cleaned.isBlank()) return
        viewModelScope.launch {
            val current = repository.userSettings.first().sosActions.toMutableList()
            if (index in current.indices) {
                current[index] = cleaned
                repository.setSosActions(current)
            }
        }
    }

    fun deleteSosAction(index: Int) {
        viewModelScope.launch {
            val current = repository.userSettings.first().sosActions.toMutableList()
            if (index in current.indices) {
                current.removeAt(index)
                repository.setSosActions(current)
            }
        }
    }

    // 6.2 MY WHY CRUD & REORDER
    fun addMyWhyReason(text: String, emoji: String) {
        viewModelScope.launch {
            repository.addMyWhyReason(text, emoji)
                .onSuccess { snackbarMessageFlow.value = "Reason saved to My Why." }
                .onFailure { err -> snackbarMessageFlow.value = err.message ?: "Unable to save reason." }
        }
    }

    fun updateMyWhyReason(reason: MyWhyEntity) {
        viewModelScope.launch {
            repository.updateMyWhyReason(reason)
                .onSuccess { snackbarMessageFlow.value = "Reason updated." }
                .onFailure { err -> snackbarMessageFlow.value = err.message ?: "Unable to update reason." }
        }
    }

    fun deleteMyWhyReason(id: Long) {
        viewModelScope.launch {
            repository.deleteMyWhyReason(id)
            snackbarMessageFlow.value = "Reason removed."
        }
    }

    fun moveMyWhyReason(id: Long, moveUp: Boolean) {
        viewModelScope.launch {
            repository.moveMyWhyReason(id, moveUp)
        }
    }

    // BACKUP & RESET
    suspend fun exportBackupDetails(): ExportBackupResult = repository.exportBackupDetails()

    suspend fun prepareBackupPreview(json: String): Result<ImportBackupSummary> =
        repository.prepareBackupPreview(json)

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
                    "Restored ${summary.journalCount} journal entries, ${summary.streakCount} streaks, ${summary.goalCount} goals, and ${summary.myWhyCount} reasons. Local lock settings preserved."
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
            backgroundedAtElapsedMillisFlow.value = 0L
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
        val scores: List<DailyScoreEntity>,
        val myWhy: List<MyWhyEntity>
    )

    private data class SecuritySessionState(
        val lastUnlockMillis: Long,
        val lastActivityMillis: Long
    )

    companion object {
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
