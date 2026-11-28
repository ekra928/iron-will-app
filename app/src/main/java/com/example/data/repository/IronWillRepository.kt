package com.example.data.repository

import com.example.data.backup.BackupValidator
import com.example.data.local.DailyScoreDao
import com.example.data.local.DailyScoreEntity
import com.example.data.local.GoalDao
import com.example.data.local.GoalMilestoneEntity
import com.example.data.local.JournalDao
import com.example.data.local.JournalEntryEntity
import com.example.data.local.StreakRecordDao
import com.example.data.local.StreakRecordEntity
import com.example.data.preferences.SettingsStore
import com.example.data.preferences.UserSettings
import com.example.domain.DisciplineCatalog
import com.example.domain.ElapsedStreakTime
import com.example.security.JournalCryptoManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

class IronWillRepository(
    private val streakRecordDao: StreakRecordDao,
    private val journalDao: JournalDao,
    private val goalDao: GoalDao,
    private val dailyScoreDao: DailyScoreDao,
    private val preferences: SettingsStore,
    private val journalCrypto: JournalCryptoManager = JournalCryptoManager(),
    private val runInTransaction: suspend (suspend () -> Unit) -> Unit = { block -> block() }
) {
    val userSettings: Flow<UserSettings> = preferences.userSettings
    val streakHistory: Flow<List<StreakRecordEntity>> = streakRecordDao.getAllRecords()
    val journalEntries: Flow<List<JournalEntryEntity>> = journalDao.getAllEntries()
        .map { list -> list.map(::decryptEntry) }
    val goals: Flow<List<GoalMilestoneEntity>> = goalDao.getAllGoals()
    val dailyScores: Flow<List<DailyScoreEntity>> = dailyScoreDao.getAllScores()

    suspend fun initializeDefaults() {
        preferences.ensureInitialized()
        if (goalDao.getGoalCount() == 0) {
            seedDefaultGoals()
        }
        migratePlaintextJournalEntriesIfNeeded()
    }

    suspend fun migratePlaintextJournalEntriesIfNeeded() = withContext(Dispatchers.Default) {
        val existing = journalDao.getAllEntriesSnapshot()
        existing.forEach { entry ->
            if (!journalCrypto.isEncrypted(entry.title) || !journalCrypto.isEncrypted(entry.content)) {
                journalDao.updateEntry(encryptEntry(entry))
            }
        }
    }

    private suspend fun seedDefaultGoals() {
        val defaults = DisciplineCatalog.defaultGoalPresets.map { (days, title, desc) ->
            GoalMilestoneEntity(
                targetDays = days,
                title = title,
                description = desc,
                isCustom = false
            )
        }
        goalDao.insertGoals(defaults)
    }

    suspend fun upsertDailyScore(score: DailyScoreEntity) {
        dailyScoreDao.upsertScore(score)
    }

    suspend fun resetStreak(reasonNote: String) {
        val now = System.currentTimeMillis()
        val settings = preferences.getSnapshot()
        val elapsed = ElapsedStreakTime.fromTimestamps(settings.streakStartTimestampMillis, now)
        val peakLevel = DisciplineCatalog.currentLevelForDays(elapsed.days)

        streakRecordDao.insertRecord(
            StreakRecordEntity(
                startTimestampMillis = settings.streakStartTimestampMillis,
                endTimestampMillis = now,
                durationMillis = elapsed.totalMillis,
                peakLevelName = peakLevel.name,
                reasonNote = reasonNote.trim()
            )
        )
        preferences.recordReset(
            newStartTimestampMillis = now,
            previousDurationMillis = elapsed.totalMillis
        )
    }

    suspend fun updateStreakStartDate(newStartMillis: Long) {
        val clamped = newStartMillis.coerceAtMost(System.currentTimeMillis())
        preferences.setStreakStartTimestamp(clamped)
    }

    suspend fun updateBestStreakIfNeeded(currentElapsedMillis: Long) {
        preferences.updateBestStreakIfGreater(currentElapsedMillis)
    }

    suspend fun setTheme(themeId: String) = preferences.setTheme(themeId)
    suspend fun setCustomQuote(quote: String) = preferences.setCustomQuote(quote)
    suspend fun setBadge(label: String, iconId: String) = preferences.setBadge(label, iconId)
    suspend fun setActiveGoal(days: Int, milestoneTitle: String? = null) =
        preferences.setActiveGoal(days, milestoneTitle)
    suspend fun setPersonalMilestoneTitle(title: String) =
        preferences.setPersonalMilestoneTitle(title)
    suspend fun setReminder(enabled: Boolean, hour: Int, minute: Int) =
        preferences.setReminder(enabled, hour, minute)

    suspend fun setJournalLock(enabled: Boolean, encryptedPinPayload: String? = null) =
        preferences.setJournalLock(enabled, encryptedPinPayload)

    suspend fun setJournalBiometricEnabled(enabled: Boolean) =
        preferences.setJournalBiometricEnabled(enabled)

    suspend fun setJournalLockTimeoutMinutes(minutes: Int) =
        preferences.setJournalLockTimeoutMinutes(minutes)

    suspend fun addCustomGoal(targetDays: Int, title: String, description: String) {
        goalDao.insertGoal(
            GoalMilestoneEntity(
                targetDays = targetDays.coerceIn(1, 3650),
                title = title.trim().ifEmpty { "$targetDays-Day Challenge" },
                description = description.trim().ifEmpty { "Personal custom milestone target." },
                isCustom = true
            )
        )
    }

    suspend fun deleteGoal(goalId: Long) {
        goalDao.deleteGoalById(goalId)
    }

    suspend fun markGoalCompleted(goal: GoalMilestoneEntity) {
        if (!goal.isCompleted) {
            goalDao.updateGoal(
                goal.copy(
                    isCompleted = true,
                    completedAtMillis = System.currentTimeMillis()
                )
            )
        }
    }

    suspend fun addJournalEntry(
        title: String,
        content: String,
        category: String,
        mood: String,
        streakDays: Int
    ) {
        val plainEntry = JournalEntryEntity(
            title = title.trim().ifEmpty { "Daily Reflection" },
            content = content.trim(),
            category = category,
            mood = mood,
            streakDaysAtTime = streakDays
        )
        journalDao.insertEntry(encryptEntry(plainEntry))
    }

    suspend fun updateJournalEntry(entry: JournalEntryEntity) {
        journalDao.updateEntry(encryptEntry(entry))
    }

    suspend fun deleteJournalEntry(id: Long) {
        journalDao.deleteEntryById(id)
    }

    suspend fun deleteStreakRecord(id: Long) {
        streakRecordDao.deleteRecordById(id)
    }

    suspend fun markAchievementsUnlocked(ids: Set<String>) {
        preferences.addUnlockedAchievements(ids)
    }

    suspend fun markGoalNotified(days: Int) {
        preferences.markGoalNotified(days)
    }

    suspend fun resetAllData() {
        runInTransaction {
            streakRecordDao.deleteAllRecords()
            journalDao.deleteAllEntries()
            goalDao.deleteAllGoals()
            dailyScoreDao.deleteAllScores()
            seedDefaultGoals()
        }
        preferences.resetAll()
    }

    suspend fun exportBackupJson(): String {
        val settings = preferences.getSnapshot()
        val history = streakRecordDao.getAllRecordsSnapshot()
        val entries = journalDao.getAllEntriesSnapshot().map(::decryptEntry)
        val goalsList = goalDao.getAllGoalsSnapshot()
        val scoresList = dailyScoreDao.getAllScoresSnapshot()

        return BackupValidator.serializeBackup(
            settings = settings,
            streakHistory = history,
            journalEntries = entries,
            goals = goalsList,
            dailyScores = scoresList
        )
    }

    suspend fun importBackupJson(jsonString: String): Result<Unit> {
        return runCatching {
            val currentSettings = preferences.getSnapshot()
            // 1. Validate complete backup payload BEFORE touching any database or DataStore state
            val validated = BackupValidator.parseAndValidate(
                jsonString = jsonString,
                currentSettings = currentSettings
            )

            // 2. Encrypt journal entries before entering database transaction
            val encryptedEntries = validated.journalEntries.map(::encryptEntry)

            // 3. Apply all Room updates atomically inside a single transaction
            runInTransaction {
                streakRecordDao.deleteAllRecords()
                journalDao.deleteAllEntries()
                goalDao.deleteAllGoals()
                dailyScoreDao.deleteAllScores()

                validated.streakHistory.forEach { streakRecordDao.insertRecord(it) }
                encryptedEntries.forEach { journalDao.insertEntry(it) }

                if (validated.goals.isNotEmpty()) {
                    goalDao.insertGoals(validated.goals)
                } else {
                    seedDefaultGoals()
                }

                validated.dailyScores.forEach { dailyScoreDao.upsertScore(it) }
            }

            // 4. Commit preferences only after Room transaction succeeds
            preferences.restoreSettings(validated.settings)
        }
    }

    private fun encryptEntry(entry: JournalEntryEntity): JournalEntryEntity {
        return entry.copy(
            title = journalCrypto.encrypt(entry.title),
            content = journalCrypto.encrypt(entry.content)
        )
    }

    private fun decryptEntry(entry: JournalEntryEntity): JournalEntryEntity {
        return entry.copy(
            title = journalCrypto.decryptOrFallback(entry.title),
            content = journalCrypto.decryptOrFallback(entry.content, "")
        )
    }
}
