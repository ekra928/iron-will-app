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
import com.example.domain.DailyScoreCalculator
import com.example.domain.DisciplineCatalog
import com.example.domain.ElapsedStreakTime
import com.example.security.DecryptionResult
import com.example.security.EncryptionResult
import com.example.security.JournalCryptoManager
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

data class ExportBackupResult(
    val json: String,
    val exportedJournalCount: Int,
    val unrecoverableJournalCount: Int
)

data class ImportBackupSummary(
    val streakCount: Int,
    val journalCount: Int,
    val goalCount: Int,
    val dailyScoreCount: Int
)

data class JournalProjection(
    val entries: List<JournalEntryEntity>,
    val unrecoverableCount: Int
)

sealed interface JournalUpdateOutcome {
    data object Success : JournalUpdateOutcome
    data object UnrecoverableProtected : JournalUpdateOutcome
    data class EncryptionFailed(val error: Throwable) : JournalUpdateOutcome
}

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
    private val rawJournalEntries: Flow<List<JournalEntryEntity>> = journalDao.getAllEntries()
    val journalProjection: Flow<JournalProjection> = rawJournalEntries
        .map { list ->
            var unrecoverable = 0
            val mapped = list.map { entry ->
                val titleRes = journalCrypto.decrypt(entry.title)
                val contentRes = journalCrypto.decrypt(entry.content)
                if (titleRes is DecryptionResult.Success && contentRes is DecryptionResult.Success) {
                    entry.copy(
                        title = titleRes.plaintext,
                        content = contentRes.plaintext
                    )
                } else {
                    unrecoverable++
                    entry.copy(
                        title = JournalCryptoManager.UNRECOVERABLE_TITLE,
                        content = UNRECOVERABLE_MESSAGE
                    )
                }
            }
            JournalProjection(entries = mapped, unrecoverableCount = unrecoverable)
        }
        .flowOn(Dispatchers.Default)
    val journalEntries: Flow<List<JournalEntryEntity>> = journalProjection.map { it.entries }
    val unrecoverableJournalCount: Flow<Int> = journalProjection.map { it.unrecoverableCount }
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
                encryptEntryResult(entry).onSuccess { encrypted ->
                    journalDao.updateEntry(encrypted)
                }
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

    suspend fun updateStreakStartDate(newStartMillis: Long) = withContext(Dispatchers.Default) {
        val now = System.currentTimeMillis()
        val clamped = newStartMillis.coerceIn(1L, now)
        preferences.setStreakStartTimestamp(clamped)

        val settings = preferences.getSnapshot()
        val history = streakRecordDao.getAllRecordsSnapshot()
        val journalSnapshot = journalDao.getAllEntriesSnapshot()
        val goalsSnapshot = goalDao.getAllGoalsSnapshot()
        val existingScores = dailyScoreDao.getAllScoresSnapshot()
        val today = LocalDate.now(ZoneId.systemDefault())

        runInTransaction {
            dailyScoreDao.deleteAllScores()
            existingScores.forEach { existing ->
                val date = runCatching { LocalDate.parse(existing.dateIso) }.getOrNull() ?: return@forEach
                if (!date.isAfter(today)) {
                    val recalculated = DailyScoreCalculator.calculateForDate(
                        date = date,
                        streakStartMillis = clamped,
                        streakHistory = history,
                        journalEntries = journalSnapshot,
                        goals = goalsSnapshot,
                        activeGoalDays = settings.activeGoalDays,
                        nowMillis = now
                    )
                    dailyScoreDao.upsertScore(DailyScoreCalculator.toEntity(recalculated, now))
                }
            }
        }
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

    suspend fun setPinLockoutState(
        failedAttempts: Int,
        lockoutStage: Int,
        lockoutUntilElapsedMillis: Long,
        lockoutSetAtElapsedMillis: Long,
        lockoutBootCount: Int
    ) = preferences.setPinLockoutState(
        failedAttempts = failedAttempts,
        lockoutStage = lockoutStage,
        lockoutUntilElapsedMillis = lockoutUntilElapsedMillis,
        lockoutSetAtElapsedMillis = lockoutSetAtElapsedMillis,
        lockoutBootCount = lockoutBootCount
    )

    suspend fun clearPinLockoutState() = preferences.clearPinLockoutState()

    suspend fun resetForgottenJournalLock() {
        runInTransaction {
            journalDao.deleteAllEntries()
        }
        preferences.setJournalLock(enabled = false, encryptedPinPayload = "")
        preferences.clearPinLockoutState()
    }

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
    ): Result<Unit> = withContext(Dispatchers.Default) {
        val plainEntry = JournalEntryEntity(
            title = title.trim().ifEmpty { "Daily Reflection" },
            content = content.trim(),
            category = category,
            mood = mood,
            streakDaysAtTime = streakDays
        )
        encryptEntryResult(plainEntry).map { encrypted ->
            journalDao.insertEntry(encrypted)
        }
    }

    suspend fun updateJournalEntryDetailed(entry: JournalEntryEntity): JournalUpdateOutcome =
        withContext(Dispatchers.Default) {
            val existingStored = journalDao.getAllEntriesSnapshot().firstOrNull { it.id == entry.id }
            if (existingStored != null && isEntryUnrecoverable(existingStored)) {
                return@withContext JournalUpdateOutcome.UnrecoverableProtected
            }
            if (entry.title == JournalCryptoManager.UNRECOVERABLE_TITLE) {
                return@withContext JournalUpdateOutcome.UnrecoverableProtected
            }
            encryptEntryResult(entry).fold(
                onSuccess = { encrypted ->
                    journalDao.updateEntry(encrypted)
                    JournalUpdateOutcome.Success
                },
                onFailure = { error ->
                    JournalUpdateOutcome.EncryptionFailed(error)
                }
            )
        }

    suspend fun updateJournalEntry(entry: JournalEntryEntity): Boolean {
        return updateJournalEntryDetailed(entry) == JournalUpdateOutcome.Success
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

    suspend fun exportBackupJson(): String = exportBackupDetails().json

    suspend fun exportBackupDetails(): ExportBackupResult = withContext(Dispatchers.Default) {
        val settings = preferences.getSnapshot()
        val history = streakRecordDao.getAllRecordsSnapshot()
        val rawEntries = journalDao.getAllEntriesSnapshot()
        val portableEntries = mutableListOf<JournalEntryEntity>()
        var unrecoverableCount = 0

        rawEntries.forEach { entry ->
            val titleResult = journalCrypto.decrypt(entry.title)
            val contentResult = journalCrypto.decrypt(entry.content)
            if (titleResult is DecryptionResult.Success && contentResult is DecryptionResult.Success) {
                portableEntries.add(
                    entry.copy(
                        title = titleResult.plaintext,
                        content = contentResult.plaintext
                    )
                )
            } else {
                unrecoverableCount++
            }
        }

        val goalsList = goalDao.getAllGoalsSnapshot()
        val scoresList = dailyScoreDao.getAllScoresSnapshot()

        val json = BackupValidator.serializeBackup(
            settings = settings,
            streakHistory = history,
            journalEntries = portableEntries,
            goals = goalsList,
            dailyScores = scoresList
        )
        ExportBackupResult(
            json = json,
            exportedJournalCount = portableEntries.size,
            unrecoverableJournalCount = unrecoverableCount
        )
    }

    suspend fun prepareBackupPreview(jsonString: String): Result<ImportBackupSummary> =
        withContext(Dispatchers.Default) {
            runCatching {
                val currentSettings = preferences.getSnapshot()
                val validated = BackupValidator.parseAndValidate(
                    jsonString = jsonString,
                    currentSettings = currentSettings
                )
                validated.journalEntries.forEach { entry ->
                    resolveImportedJournalField(entry.title)
                    resolveImportedJournalField(entry.content)
                }
                ImportBackupSummary(
                    streakCount = validated.streakHistory.size,
                    journalCount = validated.journalEntries.size,
                    goalCount = validated.goals.size,
                    dailyScoreCount = validated.dailyScores.size
                )
            }
        }

    suspend fun importBackupJson(jsonString: String): Result<ImportBackupSummary> =
        withContext(Dispatchers.Default) {
            runCatching {
                val currentSettings = preferences.getSnapshot()
                // 1. Validate complete backup payload BEFORE touching any database or DataStore state
                val validated = BackupValidator.parseAndValidate(
                    jsonString = jsonString,
                    currentSettings = currentSettings
                )

                // 2. Reject backups containing foreign encrypted journal envelopes that cannot be decrypted
                val normalizedEntries = validated.journalEntries.map { entry ->
                    val resolvedTitle = resolveImportedJournalField(entry.title)
                    val resolvedContent = resolveImportedJournalField(entry.content)
                    entry.copy(title = resolvedTitle, content = resolvedContent)
                }

                // 3. Encrypt journal entries using this device's Keystore key before database transaction
                val encryptedEntries = normalizedEntries.map { entry ->
                    encryptEntryResult(entry).getOrThrow()
                }

                // 4. Apply all Room updates atomically inside a single transaction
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

                // 5. Commit preferences only after Room transaction succeeds
                preferences.restoreSettings(validated.settings)

                ImportBackupSummary(
                    streakCount = validated.streakHistory.size,
                    journalCount = encryptedEntries.size,
                    goalCount = validated.goals.size,
                    dailyScoreCount = validated.dailyScores.size
                )
            }
        }

    private fun resolveImportedJournalField(value: String): String {
        if (!journalCrypto.isEncrypted(value)) return value
        return when (val result = journalCrypto.decrypt(value)) {
            is DecryptionResult.Success -> result.plaintext
            is DecryptionResult.Failure -> throw IllegalArgumentException(
                "Backup contains encrypted journal entries bound to a different Android Keystore key that cannot be decrypted."
            )
        }
    }

    private fun isEntryUnrecoverable(entry: JournalEntryEntity): Boolean {
        val titleOk = journalCrypto.decrypt(entry.title) is DecryptionResult.Success
        val contentOk = journalCrypto.decrypt(entry.content) is DecryptionResult.Success
        return !titleOk || !contentOk
    }

    private fun encryptEntryResult(entry: JournalEntryEntity): Result<JournalEntryEntity> {
        val encryptedTitle = when (val res = journalCrypto.encryptResult(entry.title)) {
            is EncryptionResult.Success -> res.value
            is EncryptionResult.Failure -> return Result.failure(res.error)
        }
        val encryptedContent = when (val res = journalCrypto.encryptResult(entry.content)) {
            is EncryptionResult.Success -> res.value
            is EncryptionResult.Failure -> return Result.failure(res.error)
        }
        return Result.success(
            entry.copy(
                title = encryptedTitle,
                content = encryptedContent
            )
        )
    }

    companion object {
        private const val UNRECOVERABLE_MESSAGE =
            "This entry cannot be decrypted because the Android Keystore key for the original installation is missing or corrupted. Restore from a previously exported JSON backup to recover."
    }
}
