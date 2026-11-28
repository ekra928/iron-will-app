package com.example.data.repository

import com.example.data.local.DailyScoreDao
import com.example.data.local.DailyScoreEntity
import com.example.data.local.GoalDao
import com.example.data.local.GoalMilestoneEntity
import com.example.data.local.JournalDao
import com.example.data.local.JournalEntryEntity
import com.example.data.local.StreakRecordDao
import com.example.data.local.StreakRecordEntity
import com.example.data.preferences.UserPreferencesRepository
import com.example.data.preferences.UserSettings
import com.example.domain.DisciplineCatalog
import com.example.domain.ElapsedStreakTime
import kotlinx.coroutines.flow.Flow
import org.json.JSONArray
import org.json.JSONObject

class IronWillRepository(
    private val streakRecordDao: StreakRecordDao,
    private val journalDao: JournalDao,
    private val goalDao: GoalDao,
    private val dailyScoreDao: DailyScoreDao,
    private val preferences: UserPreferencesRepository
) {
    val userSettings: Flow<UserSettings> = preferences.userSettings
    val streakHistory: Flow<List<StreakRecordEntity>> = streakRecordDao.getAllRecords()
    val journalEntries: Flow<List<JournalEntryEntity>> = journalDao.getAllEntries()
    val goals: Flow<List<GoalMilestoneEntity>> = goalDao.getAllGoals()
    val dailyScores: Flow<List<DailyScoreEntity>> = dailyScoreDao.getAllScores()

    suspend fun initializeDefaults() {
        preferences.ensureInitialized()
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
        journalDao.insertEntry(
            JournalEntryEntity(
                title = title.trim().ifEmpty { "Daily Reflection" },
                content = content.trim(),
                category = category,
                mood = mood,
                streakDaysAtTime = streakDays
            )
        )
    }

    suspend fun updateJournalEntry(entry: JournalEntryEntity) {
        journalDao.updateEntry(entry)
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
        streakRecordDao.deleteAllRecords()
        journalDao.deleteAllEntries()
        goalDao.deleteAllGoals()
        dailyScoreDao.deleteAllScores()
        preferences.resetAll()
        initializeDefaults()
    }

    suspend fun exportBackupJson(): String {
        val settings = preferences.getSnapshot()
        val history = streakRecordDao.getAllRecordsSnapshot()
        val entries = journalDao.getAllEntriesSnapshot()
        val goalsList = goalDao.getAllGoalsSnapshot()
        val scoresList = dailyScoreDao.getAllScoresSnapshot()

        val root = JSONObject().apply {
            put("app", "IronWillNoRelapse")
            put("version", 2)
            put("exportedAtMillis", System.currentTimeMillis())

            put("settings", JSONObject().apply {
                put("streakStartTimestampMillis", settings.streakStartTimestampMillis)
                put("bestStreakMillis", settings.bestStreakMillis)
                put("totalRelapses", settings.totalRelapses)
                put("selectedThemeId", settings.selectedThemeId)
                put("customQuote", settings.customQuote)
                put("badgeLabel", settings.badgeLabel)
                put("badgeIconId", settings.badgeIconId)
                put("activeGoalDays", settings.activeGoalDays)
                put("personalMilestoneTitle", settings.personalMilestoneTitle)
                put("reminderEnabled", settings.reminderEnabled)
                put("reminderHour", settings.reminderHour)
                put("reminderMinute", settings.reminderMinute)
                put("goalNotifiedDays", settings.goalNotifiedDays)
                put("unlockedAchievements", JSONArray(settings.unlockedAchievementIds.toList()))
            })

            put("streakHistory", JSONArray().apply {
                history.forEach { rec ->
                    put(JSONObject().apply {
                        put("startTimestampMillis", rec.startTimestampMillis)
                        put("endTimestampMillis", rec.endTimestampMillis)
                        put("durationMillis", rec.durationMillis)
                        put("peakLevelName", rec.peakLevelName)
                        put("reasonNote", rec.reasonNote)
                    })
                }
            })

            put("journalEntries", JSONArray().apply {
                entries.forEach { entry ->
                    put(JSONObject().apply {
                        put("title", entry.title)
                        put("content", entry.content)
                        put("category", entry.category)
                        put("mood", entry.mood)
                        put("streakDaysAtTime", entry.streakDaysAtTime)
                        put("createdAtMillis", entry.createdAtMillis)
                    })
                }
            })

            put("goals", JSONArray().apply {
                goalsList.forEach { goal ->
                    put(JSONObject().apply {
                        put("targetDays", goal.targetDays)
                        put("title", goal.title)
                        put("description", goal.description)
                        put("isCustom", goal.isCustom)
                        put("isCompleted", goal.isCompleted)
                        put("completedAtMillis", goal.completedAtMillis ?: JSONObject.NULL)
                    })
                }
            })

            put("dailyScores", JSONArray().apply {
                scoresList.forEach { score ->
                    put(JSONObject().apply {
                        put("dateIso", score.dateIso)
                        put("score", score.score)
                        put("streakPoints", score.streakPoints)
                        put("journalPoints", score.journalPoints)
                        put("goalPoints", score.goalPoints)
                        put("updatedAtMillis", score.updatedAtMillis)
                    })
                }
            })
        }
        return root.toString(2)
    }

    suspend fun importBackupJson(jsonString: String): Result<Unit> {
        return runCatching {
            val root = JSONObject(jsonString)
            require(root.optString("app") == "IronWillNoRelapse") {
                "Invalid backup file format."
            }

            val sObj = root.getJSONObject("settings")
            val unlockedArr = sObj.optJSONArray("unlockedAchievements")
            val unlockedSet = buildSet {
                if (unlockedArr != null) {
                    for (i in 0 until unlockedArr.length()) {
                        val id = unlockedArr.optString(i)
                        if (id.isNotBlank()) add(id)
                    }
                }
            }
            val currentSettings = preferences.getSnapshot()
            val restoredSettings = UserSettings(
                streakStartTimestampMillis = sObj.optLong("streakStartTimestampMillis", System.currentTimeMillis()),
                bestStreakMillis = sObj.optLong("bestStreakMillis", 0L),
                totalRelapses = sObj.optInt("totalRelapses", 0),
                selectedThemeId = sObj.optString("selectedThemeId", "burgundy_night"),
                customQuote = sObj.optString("customQuote", "All The Pain, All The Gain"),
                badgeLabel = sObj.optString("badgeLabel", "Firm Believer"),
                badgeIconId = sObj.optString("badgeIconId", "flame"),
                activeGoalDays = sObj.optInt("activeGoalDays", 30),
                personalMilestoneTitle = sObj.optString("personalMilestoneTitle", "Forge Unbreakable Focus"),
                reminderEnabled = sObj.optBoolean("reminderEnabled", false),
                reminderHour = sObj.optInt("reminderHour", 20),
                reminderMinute = sObj.optInt("reminderMinute", 0),
                goalNotifiedDays = sObj.optInt("goalNotifiedDays", 0),
                unlockedAchievementIds = unlockedSet,
                journalLockEnabled = currentSettings.journalLockEnabled,
                journalPinEncrypted = currentSettings.journalPinEncrypted,
                journalBiometricEnabled = currentSettings.journalBiometricEnabled,
                journalLockTimeoutMinutes = currentSettings.journalLockTimeoutMinutes
            )

            streakRecordDao.deleteAllRecords()
            journalDao.deleteAllEntries()
            goalDao.deleteAllGoals()
            dailyScoreDao.deleteAllScores()

            val historyArr = root.optJSONArray("streakHistory")
            if (historyArr != null) {
                for (i in 0 until historyArr.length()) {
                    val item = historyArr.getJSONObject(i)
                    streakRecordDao.insertRecord(
                        StreakRecordEntity(
                            startTimestampMillis = item.getLong("startTimestampMillis"),
                            endTimestampMillis = item.getLong("endTimestampMillis"),
                            durationMillis = item.getLong("durationMillis"),
                            peakLevelName = item.optString("peakLevelName", "Initiate"),
                            reasonNote = item.optString("reasonNote", "")
                        )
                    )
                }
            }

            val journalArr = root.optJSONArray("journalEntries")
            if (journalArr != null) {
                for (i in 0 until journalArr.length()) {
                    val item = journalArr.getJSONObject(i)
                    journalDao.insertEntry(
                        JournalEntryEntity(
                            title = item.getString("title"),
                            content = item.getString("content"),
                            category = item.optString("category", "Note"),
                            mood = item.optString("mood", "Focused"),
                            streakDaysAtTime = item.optInt("streakDaysAtTime", 0),
                            createdAtMillis = item.optLong("createdAtMillis", System.currentTimeMillis())
                        )
                    )
                }
            }

            val goalsArr = root.optJSONArray("goals")
            if (goalsArr != null && goalsArr.length() > 0) {
                val list = mutableListOf<GoalMilestoneEntity>()
                for (i in 0 until goalsArr.length()) {
                    val item = goalsArr.getJSONObject(i)
                    val completedAt = if (item.isNull("completedAtMillis")) null else item.optLong("completedAtMillis")
                    list.add(
                        GoalMilestoneEntity(
                            targetDays = item.getInt("targetDays"),
                            title = item.getString("title"),
                            description = item.optString("description", ""),
                            isCustom = item.optBoolean("isCustom", false),
                            isCompleted = item.optBoolean("isCompleted", false),
                            completedAtMillis = completedAt
                        )
                    )
                }
                goalDao.insertGoals(list)
            } else {
                initializeDefaults()
            }

            val scoresArr = root.optJSONArray("dailyScores")
            if (scoresArr != null) {
                for (i in 0 until scoresArr.length()) {
                    val item = scoresArr.getJSONObject(i)
                    dailyScoreDao.upsertScore(
                        DailyScoreEntity(
                            dateIso = item.getString("dateIso"),
                            score = item.optInt("score", 0),
                            streakPoints = item.optInt("streakPoints", 0),
                            journalPoints = item.optInt("journalPoints", 0),
                            goalPoints = item.optInt("goalPoints", 0),
                            updatedAtMillis = item.optLong("updatedAtMillis", System.currentTimeMillis())
                        )
                    )
                }
            }

            preferences.restoreSettings(restoredSettings)
        }
    }
}
