package com.example.data.backup

import com.example.data.local.DailyScoreEntity
import com.example.data.local.GoalMilestoneEntity
import com.example.data.local.JournalEntryEntity
import com.example.data.local.MyWhyEntity
import com.example.data.local.StreakRecordEntity
import com.example.data.preferences.UserSettings
import com.example.domain.DisciplineCatalog
import com.example.domain.MyWhySelector
import java.time.LocalDate

data class ValidatedBackupData(
    val settings: UserSettings,
    val streakHistory: List<StreakRecordEntity>,
    val journalEntries: List<JournalEntryEntity>,
    val goals: List<GoalMilestoneEntity>,
    val dailyScores: List<DailyScoreEntity>,
    val myWhyReasons: List<MyWhyEntity> = emptyList()
)

object BackupValidator {

    private const val APP_TAG = "IronWillNoRelapse"
    private const val CURRENT_BACKUP_VERSION = 3
    private const val MAX_JSON_LENGTH = 10_000_000

    fun serializeBackup(
        settings: UserSettings,
        streakHistory: List<StreakRecordEntity>,
        journalEntries: List<JournalEntryEntity>,
        goals: List<GoalMilestoneEntity>,
        dailyScores: List<DailyScoreEntity>,
        myWhyReasons: List<MyWhyEntity> = emptyList(),
        exportedAtMillis: Long = System.currentTimeMillis()
    ): String {
        val root = JsonValue.Obj(
            linkedMapOf(
                "app" to JsonValue.Str(APP_TAG),
                "version" to JsonValue.Num(CURRENT_BACKUP_VERSION.toString()),
                "exportedAtMillis" to JsonValue.Num(exportedAtMillis.toString()),
                "settings" to JsonValue.Obj(
                    linkedMapOf(
                        "streakStartTimestampMillis" to JsonValue.Num(settings.streakStartTimestampMillis.toString()),
                        "bestStreakMillis" to JsonValue.Num(settings.bestStreakMillis.toString()),
                        "totalRelapses" to JsonValue.Num(settings.totalRelapses.toString()),
                        "selectedThemeId" to JsonValue.Str(settings.selectedThemeId),
                        "customQuote" to JsonValue.Str(settings.customQuote),
                        "badgeLabel" to JsonValue.Str(settings.badgeLabel),
                        "badgeIconId" to JsonValue.Str(settings.badgeIconId),
                        "activeGoalDays" to JsonValue.Num(settings.activeGoalDays.toString()),
                        "personalMilestoneTitle" to JsonValue.Str(settings.personalMilestoneTitle),
                        "reminderEnabled" to JsonValue.Bool(settings.reminderEnabled),
                        "reminderHour" to JsonValue.Num(settings.reminderHour.toString()),
                        "reminderMinute" to JsonValue.Num(settings.reminderMinute.toString()),
                        "goalNotifiedDays" to JsonValue.Num(settings.goalNotifiedDays.toString()),
                        "unlockedAchievements" to JsonValue.Arr(
                            settings.unlockedAchievementIds.map { JsonValue.Str(it) }
                        ),
                        "reduceMotion" to JsonValue.Bool(settings.reduceMotion),
                        "sosActions" to JsonValue.Arr(
                            settings.sosActions.map { JsonValue.Str(it) }
                        )
                    )
                ),
                "streakHistory" to JsonValue.Arr(
                    streakHistory.map { rec ->
                        JsonValue.Obj(
                            linkedMapOf(
                                "startTimestampMillis" to JsonValue.Num(rec.startTimestampMillis.toString()),
                                "endTimestampMillis" to JsonValue.Num(rec.endTimestampMillis.toString()),
                                "durationMillis" to JsonValue.Num(rec.durationMillis.toString()),
                                "peakLevelName" to JsonValue.Str(rec.peakLevelName),
                                "reasonNote" to JsonValue.Str(rec.reasonNote)
                            )
                        )
                    }
                ),
                "journalEntries" to JsonValue.Arr(
                    journalEntries.map { entry ->
                        JsonValue.Obj(
                            linkedMapOf(
                                "title" to JsonValue.Str(entry.title),
                                "content" to JsonValue.Str(entry.content),
                                "category" to JsonValue.Str(entry.category),
                                "mood" to JsonValue.Str(entry.mood),
                                "streakDaysAtTime" to JsonValue.Num(entry.streakDaysAtTime.toString()),
                                "createdAtMillis" to JsonValue.Num(entry.createdAtMillis.toString())
                            )
                        )
                    }
                ),
                "goals" to JsonValue.Arr(
                    goals.map { goal ->
                        JsonValue.Obj(
                            linkedMapOf(
                                "targetDays" to JsonValue.Num(goal.targetDays.toString()),
                                "title" to JsonValue.Str(goal.title),
                                "description" to JsonValue.Str(goal.description),
                                "isCustom" to JsonValue.Bool(goal.isCustom),
                                "isCompleted" to JsonValue.Bool(goal.isCompleted),
                                "completedAtMillis" to (goal.completedAtMillis?.let { JsonValue.Num(it.toString()) } ?: JsonValue.Null)
                            )
                        )
                    }
                ),
                "dailyScores" to JsonValue.Arr(
                    dailyScores.map { score ->
                        JsonValue.Obj(
                            linkedMapOf(
                                "dateIso" to JsonValue.Str(score.dateIso),
                                "score" to JsonValue.Num(score.score.toString()),
                                "streakPoints" to JsonValue.Num(score.streakPoints.toString()),
                                "journalPoints" to JsonValue.Num(score.journalPoints.toString()),
                                "goalPoints" to JsonValue.Num(score.goalPoints.toString()),
                                "updatedAtMillis" to JsonValue.Num(score.updatedAtMillis.toString())
                            )
                        )
                    }
                ),
                "myWhyReasons" to JsonValue.Arr(
                    myWhyReasons.map { reason ->
                        JsonValue.Obj(
                            linkedMapOf(
                                "text" to JsonValue.Str(reason.text),
                                "emoji" to JsonValue.Str(reason.emoji),
                                "sortOrder" to JsonValue.Num(reason.sortOrder.toString()),
                                "createdAtMillis" to JsonValue.Num(reason.createdAtMillis.toString())
                            )
                        )
                    }
                )
            )
        )
        return JsonCodec.serialize(root, indentSpaces = 2)
    }

    fun parseAndValidate(
        jsonString: String,
        currentSettings: UserSettings,
        nowMillis: Long = System.currentTimeMillis()
    ): ValidatedBackupData {
        require(jsonString.isNotBlank()) { "Backup data is empty." }
        require(jsonString.length <= MAX_JSON_LENGTH) { "Backup file exceeds maximum supported size." }

        val root = JsonCodec.parseObject(jsonString)
        require(root.optString("app") == APP_TAG) {
            "Invalid backup format: unrecognized application header."
        }
        val version = root.optInt("version", -1)
        require(version in 1..CURRENT_BACKUP_VERSION) {
            "Unsupported backup version: $version."
        }

        val sObj = root.optObject("settings")
            ?: throw IllegalArgumentException("Backup is missing required settings section.")

        val rawStart = sObj.requireLong("streakStartTimestampMillis")
        require(rawStart > 0L) { "Invalid streak start timestamp in backup." }
        val streakStart = rawStart.coerceAtMost(nowMillis)

        val bestStreak = sObj.optLong("bestStreakMillis", 0L)
        require(bestStreak >= 0L) { "Invalid bestStreakMillis in backup." }

        val totalRelapses = sObj.optInt("totalRelapses", 0)
        require(totalRelapses >= 0) { "Invalid totalRelapses count in backup." }

        val activeGoalDays = sObj.optInt("activeGoalDays", 30)
        require(activeGoalDays in 1..3650) { "Invalid activeGoalDays in backup." }

        val reminderHour = sObj.optInt("reminderHour", 20)
        val reminderMinute = sObj.optInt("reminderMinute", 0)
        require(reminderHour in 0..23 && reminderMinute in 0..59) {
            "Invalid reminder time in backup."
        }

        val themeIdRaw = sObj.optString("selectedThemeId", "burgundy_night")
        val validThemeId = if (DisciplineCatalog.themes.any { it.id == themeIdRaw }) {
            themeIdRaw
        } else {
            "burgundy_night"
        }

        val badgeIconRaw = sObj.optString("badgeIconId", "flame")
        val validBadgeIcon = if (DisciplineCatalog.badgeIcons.any { it.id == badgeIconRaw }) {
            badgeIconRaw
        } else {
            "flame"
        }

        val unlockedArr = sObj.optArray("unlockedAchievements")
        val validAchievementIds = DisciplineCatalog.achievements.map { it.id }.toSet()
        val unlockedSet = buildSet {
            unlockedArr?.items?.forEach { item ->
                val id = (item as? JsonValue.Str)?.value
                if (id != null && id in validAchievementIds) add(id)
            }
        }

        val sosActionsArr = sObj.optArray("sosActions")
        val restoredSosActions = if (sosActionsArr != null) {
            sosActionsArr.items.mapIndexed { i, raw ->
                val item = raw as? JsonValue.Str
                    ?: throw IllegalArgumentException("sosActions[$i] is not a string.")
                item.value.trim().take(80)
            }.filter { it.isNotEmpty() }.take(30)
        } else {
            UserSettings.DEFAULT_SOS_ACTIONS
        }

        val restoredSettings = UserSettings(
            streakStartTimestampMillis = streakStart,
            bestStreakMillis = bestStreak,
            totalRelapses = totalRelapses,
            selectedThemeId = validThemeId,
            customQuote = sObj.optString("customQuote", "All The Pain, All The Gain")
                .take(120)
                .ifBlank { "All The Pain, All The Gain" },
            badgeLabel = sObj.optString("badgeLabel", "Firm Believer")
                .take(32)
                .ifBlank { "Firm Believer" },
            badgeIconId = validBadgeIcon,
            activeGoalDays = activeGoalDays,
            personalMilestoneTitle = sObj.optString("personalMilestoneTitle", "Forge Unbreakable Focus")
                .take(120)
                .ifBlank { "Forge Unbreakable Focus" },
            reminderEnabled = sObj.optBoolean("reminderEnabled", false),
            reminderHour = reminderHour,
            reminderMinute = reminderMinute,
            goalNotifiedDays = sObj.optInt("goalNotifiedDays", 0).coerceAtLeast(0),
            unlockedAchievementIds = unlockedSet,
            // Preserve local device lock preferences rather than overwriting from backup
            deviceLockEnabled = currentSettings.deviceLockEnabled,
            journalLockTimeoutMinutes = currentSettings.journalLockTimeoutMinutes,
            reduceMotion = sObj.optBoolean("reduceMotion", false),
            sosActions = restoredSosActions
        )

        val historyList = parseStreakHistory(root.optArray("streakHistory"))
        val journalList = parseJournalEntries(root.optArray("journalEntries"))
        val goalsList = parseGoals(root.optArray("goals"))
        val scoresList = parseDailyScores(root.optArray("dailyScores"))
        val myWhyList = parseMyWhyReasons(root.optArray("myWhyReasons"))

        return ValidatedBackupData(
            settings = restoredSettings,
            streakHistory = historyList,
            journalEntries = journalList,
            goals = goalsList,
            dailyScores = scoresList,
            myWhyReasons = myWhyList
        )
    }

    private fun parseMyWhyReasons(array: JsonValue.Arr?): List<MyWhyEntity> {
        if (array == null) return emptyList()
        return buildList {
            array.items.forEachIndexed { i, raw ->
                if (size >= MyWhySelector.MAX_MY_WHY_REASONS) return@forEachIndexed
                val item = raw as? JsonValue.Obj
                    ?: throw IllegalArgumentException("myWhyReasons[$i] is not a JSON object.")
                val text = item.requireString("text").trim().take(160)
                require(text.isNotBlank()) { "Empty myWhyReasons entry at index $i." }
                val emoji = item.optString("emoji", "").trim().take(12)
                val sortOrder = item.optInt("sortOrder", i).coerceAtLeast(0)
                val createdAt = item.optLong("createdAtMillis", System.currentTimeMillis())
                require(createdAt > 0L) { "Invalid createdAtMillis in myWhyReasons[$i]." }
                add(
                    MyWhyEntity(
                        text = text,
                        emoji = emoji,
                        sortOrder = sortOrder,
                        createdAtMillis = createdAt
                    )
                )
            }
        }
    }

    private fun parseStreakHistory(array: JsonValue.Arr?): List<StreakRecordEntity> {
        if (array == null) return emptyList()
        return buildList {
            array.items.forEachIndexed { i, raw ->
                val item = raw as? JsonValue.Obj
                    ?: throw IllegalArgumentException("streakHistory[$i] is not a JSON object.")
                val start = item.requireLong("startTimestampMillis")
                val end = item.requireLong("endTimestampMillis")
                val duration = item.requireLong("durationMillis")
                require(start > 0L && end >= start && duration >= 0L) {
                    "Invalid streakHistory entry at index $i."
                }
                add(
                    StreakRecordEntity(
                        startTimestampMillis = start,
                        endTimestampMillis = end,
                        durationMillis = duration,
                        peakLevelName = item.optString("peakLevelName", "Initiate").take(60),
                        reasonNote = item.optString("reasonNote", "").take(1000)
                    )
                )
            }
        }
    }

    private fun parseJournalEntries(array: JsonValue.Arr?): List<JournalEntryEntity> {
        if (array == null) return emptyList()
        return buildList {
            array.items.forEachIndexed { i, raw ->
                val item = raw as? JsonValue.Obj
                    ?: throw IllegalArgumentException("journalEntries[$i] is not a JSON object.")
                val title = item.requireString("title").take(200)
                val content = item.requireString("content").take(10_000)
                require(title.isNotBlank() || content.isNotBlank()) {
                    "Empty journal entry at index $i."
                }
                val streakDays = item.optInt("streakDaysAtTime", 0)
                require(streakDays >= 0) { "Invalid streakDaysAtTime at index $i." }
                val createdAt = item.optLong("createdAtMillis", System.currentTimeMillis())
                require(createdAt > 0L) { "Invalid createdAtMillis at index $i." }
                add(
                    JournalEntryEntity(
                        title = title.ifBlank { "Daily Reflection" },
                        content = content,
                        category = item.optString("category", "Note").take(40),
                        mood = item.optString("mood", "Focused").take(40),
                        streakDaysAtTime = streakDays,
                        createdAtMillis = createdAt
                    )
                )
            }
        }
    }

    private fun parseGoals(array: JsonValue.Arr?): List<GoalMilestoneEntity> {
        if (array == null) return emptyList()
        return buildList {
            array.items.forEachIndexed { i, raw ->
                val item = raw as? JsonValue.Obj
                    ?: throw IllegalArgumentException("goals[$i] is not a JSON object.")
                val targetDays = item.requireInt("targetDays")
                val title = item.requireString("title").trim().take(120)
                require(targetDays in 1..3650 && title.isNotBlank()) {
                    "Invalid goal entry at index $i."
                }
                val completedAt = when (val v = item.entries["completedAtMillis"]) {
                    null, JsonValue.Null -> null
                    is JsonValue.Num -> parseExactLong(v.raw, "completedAtMillis").takeIf { it > 0L }
                    else -> throw IllegalArgumentException("Invalid completedAtMillis at goal index $i.")
                }
                add(
                    GoalMilestoneEntity(
                        targetDays = targetDays,
                        title = title,
                        description = item.optString("description", "").take(300),
                        isCustom = item.optBoolean("isCustom", false),
                        isCompleted = item.optBoolean("isCompleted", false),
                        completedAtMillis = completedAt
                    )
                )
            }
        }
    }

    private fun parseDailyScores(array: JsonValue.Arr?): List<DailyScoreEntity> {
        if (array == null) return emptyList()
        return buildList {
            array.items.forEachIndexed { i, raw ->
                val item = raw as? JsonValue.Obj
                    ?: throw IllegalArgumentException("dailyScores[$i] is not a JSON object.")
                val dateIso = item.requireString("dateIso")
                LocalDate.parse(dateIso)
                val score = item.optInt("score", 0)
                val streakPoints = item.optInt("streakPoints", 0)
                val journalPoints = item.optInt("journalPoints", 0)
                val goalPoints = item.optInt("goalPoints", 0)
                require(score in 0..100 && streakPoints in 0..50 && journalPoints in 0..25 && goalPoints in 0..25) {
                    "Daily score values out of bounds at index $i."
                }
                add(
                    DailyScoreEntity(
                        dateIso = dateIso,
                        score = score,
                        streakPoints = streakPoints,
                        journalPoints = journalPoints,
                        goalPoints = goalPoints,
                        updatedAtMillis = item.optLong("updatedAtMillis", System.currentTimeMillis())
                    )
                )
            }
        }
    }

    private fun JsonValue.Obj.optObject(key: String): JsonValue.Obj? {
        return when (val v = entries[key]) {
            null, JsonValue.Null -> null
            is JsonValue.Obj -> v
            else -> throw IllegalArgumentException("Expected object for '$key'.")
        }
    }

    private fun JsonValue.Obj.optArray(key: String): JsonValue.Arr? {
        return when (val v = entries[key]) {
            null, JsonValue.Null -> null
            is JsonValue.Arr -> v
            else -> throw IllegalArgumentException("Expected array for '$key'.")
        }
    }

    private fun JsonValue.Obj.optString(key: String, default: String = ""): String {
        return when (val v = entries[key]) {
            null, JsonValue.Null -> default
            is JsonValue.Str -> v.value
            else -> default
        }
    }

    private fun JsonValue.Obj.requireString(key: String): String {
        val v = entries[key] as? JsonValue.Str
            ?: throw IllegalArgumentException("Missing or non-string field '$key'.")
        return v.value
    }

    private fun JsonValue.Obj.optInt(key: String, default: Int): Int {
        return when (val v = entries[key]) {
            null, JsonValue.Null -> default
            is JsonValue.Num -> parseExactInt(v.raw, key)
            else -> throw IllegalArgumentException("Expected integer for '$key'.")
        }
    }

    private fun JsonValue.Obj.requireInt(key: String): Int {
        val v = entries[key] as? JsonValue.Num
            ?: throw IllegalArgumentException("Missing or non-numeric field '$key'.")
        return parseExactInt(v.raw, key)
    }

    private fun JsonValue.Obj.optLong(key: String, default: Long): Long {
        return when (val v = entries[key]) {
            null, JsonValue.Null -> default
            is JsonValue.Num -> parseExactLong(v.raw, key)
            else -> throw IllegalArgumentException("Expected integer for '$key'.")
        }
    }

    private fun JsonValue.Obj.requireLong(key: String): Long {
        val v = entries[key] as? JsonValue.Num
            ?: throw IllegalArgumentException("Missing or non-numeric field '$key'.")
        return parseExactLong(v.raw, key)
    }

    private fun JsonValue.Obj.optBoolean(key: String, default: Boolean): Boolean {
        return when (val v = entries[key]) {
            null, JsonValue.Null -> default
            is JsonValue.Bool -> v.value
            else -> throw IllegalArgumentException("Expected boolean for '$key'.")
        }
    }

    private fun parseExactInt(raw: String, key: String): Int {
        raw.toIntOrNull()?.let { return it }
        return try {
            java.math.BigDecimal(raw).intValueExact()
        } catch (_: RuntimeException) {
            throw IllegalArgumentException("Invalid integer for '$key'.")
        }
    }

    private fun parseExactLong(raw: String, key: String): Long {
        raw.toLongOrNull()?.let { return it }
        return try {
            java.math.BigDecimal(raw).longValueExact()
        } catch (_: RuntimeException) {
            throw IllegalArgumentException("Invalid long integer for '$key'.")
        }
    }
}
