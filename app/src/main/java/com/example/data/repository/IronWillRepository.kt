package com.example.data.repository

import com.example.data.backup.BackupValidator
import com.example.data.local.DailyScoreDao
import com.example.data.local.DailyScoreEntity
import com.example.data.local.GoalDao
import com.example.data.local.GoalMilestoneEntity
import com.example.data.local.JournalDao
import com.example.data.local.JournalEntryEntity
import com.example.data.local.MyWhyDao
import com.example.data.local.MyWhyEntity
import com.example.data.local.StreakRecordDao
import com.example.data.local.StreakRecordEntity
import com.example.data.preferences.JournalDraft
import com.example.data.preferences.SettingsStore
import com.example.data.preferences.UserSettings
import com.example.domain.DailyScoreCalculator
import com.example.domain.DisciplineCatalog
import com.example.domain.ElapsedStreakTime
import com.example.domain.MyWhySelector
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
    val dailyScoreCount: Int,
    val myWhyCount: Int = 0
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
    private val myWhyDao: MyWhyDao,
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
    val myWhyReasons: Flow<List<MyWhyEntity>> = myWhyDao.getAllReasons()

    suspend fun initializeDefaults() {
        val now = System.currentTimeMillis()
        preferences.ensureInitialized(now)
        seedDefaultGoals()
        migratePlaintextJournalEntriesIfNeeded()
    }

    private suspend fun migratePlaintextJournalEntriesIfNeeded() = withContext(Dispatchers.Default) {
        val existing = journalDao.getAllEntriesSnapshot()
        existing.forEach { entry ->
            val needsEncryption = !journalCrypto.isEncrypted(entry.title) || !journalCrypto.isEncrypted(entry.content)
            if (needsEncryption) {
                val encryptedResult = encryptEntryResult(entry)
                if (encryptedResult.isSuccess) {
                    journalDao.updateEntry(encryptedResult.getOrThrow())
                }
            }
        }
    }

    private suspend fun seedDefaultGoals() {
        if (goalDao.getGoalCount() == 0) {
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
    }

    suspend fun upsertDailyScore(score: DailyScoreEntity) {
        dailyScoreDao.upsertScore(score)
    }

    suspend fun resetStreak(reasonNote: String) {
        val settings = preferences.getSnapshot()
        val now = System.currentTimeMillis()
        val start = if (settings.streakStartTimestampMillis > 0L) settings.streakStartTimestampMillis else now
        val elapsed = ElapsedStreakTime.fromTimestamps(start, now)
        val peak = DisciplineCatalog.currentLevelForDays(elapsed.days)

        streakRecordDao.insertRecord(
            StreakRecordEntity(
                startTimestampMillis = start,
                endTimestampMillis = now,
                durationMillis = elapsed.totalMillis,
                peakLevelName = peak.name,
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

    suspend fun setDeviceLockEnabled(enabled: Boolean) =
        preferences.setDeviceLockEnabled(enabled)

    suspend fun setJournalLockTimeoutMinutes(minutes: Int) =
        preferences.setJournalLockTimeoutMinutes(minutes)

    suspend fun setReduceMotion(enabled: Boolean) =
        preferences.setReduceMotion(enabled)

    suspend fun setSosActions(actions: List<String>) =
        preferences.setSosActions(actions)

    suspend fun addMyWhyReason(text: String, emoji: String): Result<Unit> {
        val cleanedText = text.trim().take(160)
        if (cleanedText.isBlank()) {
            return Result.failure(IllegalArgumentException("Reason cannot be blank."))
        }
        val cleanedEmoji = emoji.trim().take(12)
        val existing = myWhyDao.getAllReasonsSnapshot()
        if (existing.size >= MyWhySelector.MAX_MY_WHY_REASONS) {
            return Result.failure(
                IllegalStateException("Maximum of ${MyWhySelector.MAX_MY_WHY_REASONS} reasons allowed.")
            )
        }
        val nextSortOrder = (existing.maxOfOrNull { it.sortOrder } ?: -1) + 1
        myWhyDao.insertReason(
            MyWhyEntity(
                text = cleanedText,
                emoji = cleanedEmoji,
                sortOrder = nextSortOrder
            )
        )
        return Result.success(Unit)
    }

    suspend fun updateMyWhyReason(reason: MyWhyEntity): Result<Unit> {
        val cleanedText = reason.text.trim().take(160)
        if (cleanedText.isBlank()) {
            return Result.failure(IllegalArgumentException("Reason cannot be blank."))
        }
        myWhyDao.updateReason(
            reason.copy(
                text = cleanedText,
                emoji = reason.emoji.trim().take(12)
            )
        )
        return Result.success(Unit)
    }

    suspend fun deleteMyWhyReason(id: Long) {
        myWhyDao.deleteReasonById(id)
    }

    suspend fun moveMyWhyReason(id: Long, moveUp: Boolean) {
        runInTransaction {
            val ordered = myWhyDao.getAllReasonsSnapshot()
                .mapIndexed { idx, item -> item.copy(sortOrder = idx) }
                .toMutableList()
            val index = ordered.indexOfFirst { it.id == id }
            if (index == -1) return@runInTransaction
            val targetIndex = if (moveUp) index - 1 else index + 1
            if (targetIndex !in ordered.indices) return@runInTransaction
            val item = ordered.removeAt(index)
            ordered.add(targetIndex, item)
            val reindexed = ordered.mapIndexed { idx, reason -> reason.copy(sortOrder = idx) }
            myWhyDao.updateReasons(reindexed)
        }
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

    suspend fun loadJournalDraft(): JournalDraft? = withContext(Dispatchers.Default) {
        val stored = preferences.getJournalDraft() ?: return@withContext null
        val decodedTitle = if (stored.title.isEmpty()) {
            ""
        } else {
            when (val res = journalCrypto.decrypt(stored.title)) {
                is DecryptionResult.Success -> res.plaintext
                is DecryptionResult.Failure -> return@withContext null
            }
        }
        val decodedContent = if (stored.content.isEmpty()) {
            ""
        } else {
            when (val res = journalCrypto.decrypt(stored.content)) {
                is DecryptionResult.Success -> res.plaintext
                is DecryptionResult.Failure -> return@withContext null
            }
        }
        JournalDraft(
            title = decodedTitle,
            content = decodedContent,
            category = stored.category,
            mood = stored.mood
        ).takeIf { it.hasContent }
    }

    suspend fun saveJournalDraft(draft: JournalDraft) = withContext(Dispatchers.Default) {
        if (!draft.hasContent) {
            preferences.clearJournalDraft()
            return@withContext
        }
        val encTitle = if (draft.title.isEmpty()) {
            ""
        } else {
            when (val res = journalCrypto.encryptResult(draft.title)) {
                is EncryptionResult.Success -> res.value
                is EncryptionResult.Failure -> return@withContext
            }
        }
        val encContent = if (draft.content.isEmpty()) {
            ""
        } else {
            when (val res = journalCrypto.encryptResult(draft.content)) {
                is EncryptionResult.Success -> res.value
                is EncryptionResult.Failure -> return@withContext
            }
        }
        preferences.saveJournalDraft(
            draft.copy(title = encTitle, content = encContent)
        )
    }

    suspend fun clearJournalDraft() {
        preferences.clearJournalDraft()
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
            myWhyDao.deleteAllReasons()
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
        val myWhyList = myWhyDao.getAllReasonsSnapshot()

        val json = BackupValidator.serializeBackup(
            settings = settings,
            streakHistory = history,
            journalEntries = portableEntries,
            goals = goalsList,
            dailyScores = scoresList,
            myWhyReasons = myWhyList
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
                    dailyScoreCount = validated.dailyScores.size,
                    myWhyCount = validated.myWhyReasons.size
                )
            }
        }

    suspend fun importBackupJson(jsonString: String): Result<ImportBackupSummary> =
        withContext(Dispatchers.Default) {
            runCatching {
                val currentSettings = preferences.getSnapshot()
                val validated = BackupValidator.parseAndValidate(
                    jsonString = jsonString,
                    currentSettings = currentSettings
                )

                val normalizedEntries = validated.journalEntries.map { entry ->
                    val resolvedTitle = resolveImportedJournalField(entry.title)
                    val resolvedContent = resolveImportedJournalField(entry.content)
                    entry.copy(title = resolvedTitle, content = resolvedContent)
                }

                val encryptedEntries = normalizedEntries.map { entry ->
                    encryptEntryResult(entry).getOrThrow()
                }

                runInTransaction {
                    streakRecordDao.deleteAllRecords()
                    journalDao.deleteAllEntries()
                    goalDao.deleteAllGoals()
                    dailyScoreDao.deleteAllScores()
                    myWhyDao.deleteAllReasons()

                    validated.streakHistory.forEach { streakRecordDao.insertRecord(it) }
                    encryptedEntries.forEach { journalDao.insertEntry(it) }

                    if (validated.goals.isNotEmpty()) {
                        goalDao.insertGoals(validated.goals)
                    } else {
                        seedDefaultGoals()
                    }

                    validated.dailyScores.forEach { dailyScoreDao.upsertScore(it) }
                    if (validated.myWhyReasons.isNotEmpty()) {
                        myWhyDao.insertReasons(validated.myWhyReasons)
                    }
                }

                preferences.restoreSettings(validated.settings)

                ImportBackupSummary(
                    streakCount = validated.streakHistory.size,
                    journalCount = encryptedEntries.size,
                    goalCount = validated.goals.size,
                    dailyScoreCount = validated.dailyScores.size,
                    myWhyCount = validated.myWhyReasons.size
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
