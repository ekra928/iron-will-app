package com.example.data.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.data.backup.JsonCodec
import com.example.data.backup.JsonValue
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

internal val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "iron_will_prefs")

data class UserSettings(
    val streakStartTimestampMillis: Long = 0L,
    val bestStreakMillis: Long = 0L,
    val totalRelapses: Int = 0,
    val selectedThemeId: String = "burgundy_night",
    val customQuote: String = "All The Pain, All The Gain",
    val badgeLabel: String = "Firm Believer",
    val badgeIconId: String = "flame",
    val activeGoalDays: Int = 30,
    val personalMilestoneTitle: String = "Forge Unbreakable Focus",
    val reminderEnabled: Boolean = false,
    val reminderHour: Int = 20,
    val reminderMinute: Int = 0,
    val goalNotifiedDays: Int = 0,
    val unlockedAchievementIds: Set<String> = emptySet(),
    val deviceLockEnabled: Boolean = false,
    val journalLockTimeoutMinutes: Int = 0,
    val reduceMotion: Boolean = false,
    val sosActions: List<String> = DEFAULT_SOS_ACTIONS
) {
    companion object {
        val DEFAULT_SOS_ACTIONS: List<String> = listOf(
            "Splash cold water",
            "Go for a walk",
            "Do 20 push-ups",
            "Call a friend",
            "Drink a glass of water",
            "Step outside"
        )
    }
}

data class JournalDraft(
    val title: String = "",
    val content: String = "",
    val category: String = "Note",
    val mood: String = "Focused"
) {
    val hasContent: Boolean
        get() = title.isNotBlank() || content.isNotBlank()
}

interface SettingsStore {
    val userSettings: Flow<UserSettings>
    suspend fun ensureInitialized(defaultNowMillis: Long = System.currentTimeMillis())
    suspend fun getSnapshot(): UserSettings
    suspend fun setStreakStartTimestamp(timestampMillis: Long)
    suspend fun recordReset(newStartTimestampMillis: Long, previousDurationMillis: Long)
    suspend fun updateBestStreakIfGreater(durationMillis: Long)
    suspend fun setTheme(themeId: String)
    suspend fun setCustomQuote(quote: String)
    suspend fun setBadge(label: String, iconId: String)
    suspend fun setActiveGoal(days: Int, milestoneTitle: String? = null)
    suspend fun setPersonalMilestoneTitle(title: String)
    suspend fun setReminder(enabled: Boolean, hour: Int, minute: Int)
    suspend fun markGoalNotified(days: Int)
    suspend fun addUnlockedAchievements(ids: Set<String>)
    suspend fun setDeviceLockEnabled(enabled: Boolean)
    suspend fun setJournalLockTimeoutMinutes(minutes: Int)
    suspend fun setReduceMotion(enabled: Boolean)
    suspend fun setSosActions(actions: List<String>)
    suspend fun restoreSettings(settings: UserSettings)
    suspend fun resetAll(nowMillis: Long = System.currentTimeMillis())
    suspend fun getJournalDraft(): JournalDraft? = null
    suspend fun saveJournalDraft(draft: JournalDraft) {}
    suspend fun clearJournalDraft() {}
}

class UserPreferencesRepository(private val context: Context) : SettingsStore {

    private object Keys {
        val STREAK_START_MILLIS = longPreferencesKey("streak_start_millis")
        val BEST_STREAK_MILLIS = longPreferencesKey("best_streak_millis")
        val TOTAL_RELAPSES = intPreferencesKey("total_relapses")
        val SELECTED_THEME_ID = stringPreferencesKey("selected_theme_id")
        val CUSTOM_QUOTE = stringPreferencesKey("custom_quote")
        val BADGE_LABEL = stringPreferencesKey("badge_label")
        val BADGE_ICON_ID = stringPreferencesKey("badge_icon_id")
        val ACTIVE_GOAL_DAYS = intPreferencesKey("active_goal_days")
        val PERSONAL_MILESTONE_TITLE = stringPreferencesKey("personal_milestone_title")
        val REMINDER_ENABLED = booleanPreferencesKey("reminder_enabled")
        val REMINDER_HOUR = intPreferencesKey("reminder_hour")
        val REMINDER_MINUTE = intPreferencesKey("reminder_minute")
        val GOAL_NOTIFIED_DAYS = intPreferencesKey("goal_notified_days")
        val UNLOCKED_ACHIEVEMENTS_CSV = stringPreferencesKey("unlocked_achievements_csv")
        val DEVICE_LOCK_ENABLED = booleanPreferencesKey("device_lock_enabled")
        val JOURNAL_LOCK_TIMEOUT_MIN = intPreferencesKey("journal_lock_timeout_min")
        val REDUCE_MOTION = booleanPreferencesKey("reduce_motion")
        val SOS_ACTIONS_JSON = stringPreferencesKey("sos_actions_json")
        val JOURNAL_DRAFT_TITLE = stringPreferencesKey("journal_draft_title")
        val JOURNAL_DRAFT_CONTENT = stringPreferencesKey("journal_draft_content")
        val JOURNAL_DRAFT_CATEGORY = stringPreferencesKey("journal_draft_category")
        val JOURNAL_DRAFT_MOOD = stringPreferencesKey("journal_draft_mood")
    }

    // Legacy PIN preference keys silently scrubbed during upgrade so users are never locked out.
    private object LegacyPinKeys {
        val JOURNAL_LOCK_ENABLED = booleanPreferencesKey("journal_lock_enabled")
        val JOURNAL_PIN_ENCRYPTED = stringPreferencesKey("journal_pin_encrypted")
        val JOURNAL_BIOMETRIC_ENABLED = booleanPreferencesKey("journal_biometric_enabled")
        val PIN_FAILED_ATTEMPTS = intPreferencesKey("pin_failed_attempts")
        val PIN_LOCKOUT_STAGE = intPreferencesKey("pin_lockout_stage")
        val PIN_LOCKOUT_UNTIL_ELAPSED_MILLIS = longPreferencesKey("pin_lockout_until_elapsed_millis")
        val PIN_LOCKOUT_SET_AT_ELAPSED_MILLIS = longPreferencesKey("pin_lockout_set_at_elapsed_millis")
        val PIN_LOCKOUT_BOOT_COUNT = intPreferencesKey("pin_lockout_boot_count")

        val ALL = listOf(
            JOURNAL_LOCK_ENABLED,
            JOURNAL_PIN_ENCRYPTED,
            JOURNAL_BIOMETRIC_ENABLED,
            PIN_FAILED_ATTEMPTS,
            PIN_LOCKOUT_STAGE,
            PIN_LOCKOUT_UNTIL_ELAPSED_MILLIS,
            PIN_LOCKOUT_SET_AT_ELAPSED_MILLIS,
            PIN_LOCKOUT_BOOT_COUNT
        )
    }

    override val userSettings: Flow<UserSettings> = context.dataStore.data.map { prefs ->
        val unlockedRaw = prefs[Keys.UNLOCKED_ACHIEVEMENTS_CSV].orEmpty()
        val unlockedSet = unlockedRaw.split(",")
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .toSet()

        val sosActions = decodeSosActions(prefs[Keys.SOS_ACTIONS_JSON])

        UserSettings(
            streakStartTimestampMillis = prefs[Keys.STREAK_START_MILLIS] ?: 0L,
            bestStreakMillis = prefs[Keys.BEST_STREAK_MILLIS] ?: 0L,
            totalRelapses = prefs[Keys.TOTAL_RELAPSES] ?: 0,
            selectedThemeId = prefs[Keys.SELECTED_THEME_ID] ?: "burgundy_night",
            customQuote = prefs[Keys.CUSTOM_QUOTE] ?: "All The Pain, All The Gain",
            badgeLabel = prefs[Keys.BADGE_LABEL] ?: "Firm Believer",
            badgeIconId = prefs[Keys.BADGE_ICON_ID] ?: "flame",
            activeGoalDays = prefs[Keys.ACTIVE_GOAL_DAYS] ?: 30,
            personalMilestoneTitle = prefs[Keys.PERSONAL_MILESTONE_TITLE] ?: "Forge Unbreakable Focus",
            reminderEnabled = prefs[Keys.REMINDER_ENABLED] ?: false,
            reminderHour = prefs[Keys.REMINDER_HOUR] ?: 20,
            reminderMinute = prefs[Keys.REMINDER_MINUTE] ?: 0,
            goalNotifiedDays = prefs[Keys.GOAL_NOTIFIED_DAYS] ?: 0,
            unlockedAchievementIds = unlockedSet,
            deviceLockEnabled = prefs[Keys.DEVICE_LOCK_ENABLED] ?: false,
            journalLockTimeoutMinutes = prefs[Keys.JOURNAL_LOCK_TIMEOUT_MIN] ?: 0,
            reduceMotion = prefs[Keys.REDUCE_MOTION] ?: false,
            sosActions = sosActions
        )
    }

    override suspend fun ensureInitialized(defaultNowMillis: Long) {
        context.dataStore.edit { prefs ->
            if (!prefs.contains(Keys.STREAK_START_MILLIS)) {
                prefs[Keys.STREAK_START_MILLIS] = defaultNowMillis
            }
            LegacyPinKeys.ALL.forEach { legacyKey ->
                if (prefs.contains(legacyKey)) {
                    prefs.remove(legacyKey)
                }
            }
        }
    }

    override suspend fun getSnapshot(): UserSettings = userSettings.first()

    override suspend fun setStreakStartTimestamp(timestampMillis: Long) {
        context.dataStore.edit { prefs ->
            prefs[Keys.STREAK_START_MILLIS] = timestampMillis
            prefs[Keys.GOAL_NOTIFIED_DAYS] = 0
        }
    }

    override suspend fun recordReset(newStartTimestampMillis: Long, previousDurationMillis: Long) {
        context.dataStore.edit { prefs ->
            val currentBest = prefs[Keys.BEST_STREAK_MILLIS] ?: 0L
            if (previousDurationMillis > currentBest) {
                prefs[Keys.BEST_STREAK_MILLIS] = previousDurationMillis
            }
            prefs[Keys.TOTAL_RELAPSES] = (prefs[Keys.TOTAL_RELAPSES] ?: 0) + 1
            prefs[Keys.STREAK_START_MILLIS] = newStartTimestampMillis
            prefs[Keys.GOAL_NOTIFIED_DAYS] = 0
        }
    }

    override suspend fun updateBestStreakIfGreater(durationMillis: Long) {
        context.dataStore.edit { prefs ->
            val currentBest = prefs[Keys.BEST_STREAK_MILLIS] ?: 0L
            if (durationMillis > currentBest) {
                prefs[Keys.BEST_STREAK_MILLIS] = durationMillis
            }
        }
    }

    override suspend fun setTheme(themeId: String) {
        context.dataStore.edit { it[Keys.SELECTED_THEME_ID] = themeId }
    }

    override suspend fun setCustomQuote(quote: String) {
        context.dataStore.edit {
            it[Keys.CUSTOM_QUOTE] = quote.ifBlank { "All The Pain, All The Gain" }
        }
    }

    override suspend fun setBadge(label: String, iconId: String) {
        context.dataStore.edit {
            it[Keys.BADGE_LABEL] = label.ifBlank { "Firm Believer" }
            it[Keys.BADGE_ICON_ID] = iconId
        }
    }

    override suspend fun setActiveGoal(days: Int, milestoneTitle: String?) {
        context.dataStore.edit { prefs ->
            prefs[Keys.ACTIVE_GOAL_DAYS] = days.coerceAtLeast(1)
            if (milestoneTitle != null) {
                prefs[Keys.PERSONAL_MILESTONE_TITLE] = milestoneTitle.ifBlank { "Forge Unbreakable Focus" }
            }
            prefs[Keys.GOAL_NOTIFIED_DAYS] = 0
        }
    }

    override suspend fun setPersonalMilestoneTitle(title: String) {
        context.dataStore.edit {
            it[Keys.PERSONAL_MILESTONE_TITLE] = title.ifBlank { "Forge Unbreakable Focus" }
        }
    }

    override suspend fun setReminder(enabled: Boolean, hour: Int, minute: Int) {
        context.dataStore.edit { prefs ->
            prefs[Keys.REMINDER_ENABLED] = enabled
            prefs[Keys.REMINDER_HOUR] = hour.coerceIn(0, 23)
            prefs[Keys.REMINDER_MINUTE] = minute.coerceIn(0, 59)
        }
    }

    override suspend fun markGoalNotified(days: Int) {
        context.dataStore.edit { it[Keys.GOAL_NOTIFIED_DAYS] = days }
    }

    override suspend fun addUnlockedAchievements(ids: Set<String>) {
        if (ids.isEmpty()) return
        context.dataStore.edit { prefs ->
            val existing = prefs[Keys.UNLOCKED_ACHIEVEMENTS_CSV]
                .orEmpty()
                .split(",")
                .map { it.trim() }
                .filter { it.isNotEmpty() }
                .toMutableSet()
            existing.addAll(ids)
            prefs[Keys.UNLOCKED_ACHIEVEMENTS_CSV] = existing.joinToString(",")
        }
    }

    override suspend fun setDeviceLockEnabled(enabled: Boolean) {
        context.dataStore.edit { it[Keys.DEVICE_LOCK_ENABLED] = enabled }
    }

    override suspend fun setJournalLockTimeoutMinutes(minutes: Int) {
        context.dataStore.edit { it[Keys.JOURNAL_LOCK_TIMEOUT_MIN] = minutes.coerceAtLeast(0) }
    }

    override suspend fun setReduceMotion(enabled: Boolean) {
        context.dataStore.edit { it[Keys.REDUCE_MOTION] = enabled }
    }

    override suspend fun setSosActions(actions: List<String>) {
        val cleaned = actions.map { it.trim().take(80) }.filter { it.isNotEmpty() }.take(30)
        context.dataStore.edit { prefs ->
            prefs[Keys.SOS_ACTIONS_JSON] = encodeSosActions(cleaned)
        }
    }

    override suspend fun restoreSettings(settings: UserSettings) {
        context.dataStore.edit { prefs ->
            prefs[Keys.STREAK_START_MILLIS] = settings.streakStartTimestampMillis
            prefs[Keys.BEST_STREAK_MILLIS] = settings.bestStreakMillis
            prefs[Keys.TOTAL_RELAPSES] = settings.totalRelapses
            prefs[Keys.SELECTED_THEME_ID] = settings.selectedThemeId
            prefs[Keys.CUSTOM_QUOTE] = settings.customQuote
            prefs[Keys.BADGE_LABEL] = settings.badgeLabel
            prefs[Keys.BADGE_ICON_ID] = settings.badgeIconId
            prefs[Keys.ACTIVE_GOAL_DAYS] = settings.activeGoalDays
            prefs[Keys.PERSONAL_MILESTONE_TITLE] = settings.personalMilestoneTitle
            prefs[Keys.REMINDER_ENABLED] = settings.reminderEnabled
            prefs[Keys.REMINDER_HOUR] = settings.reminderHour
            prefs[Keys.REMINDER_MINUTE] = settings.reminderMinute
            prefs[Keys.GOAL_NOTIFIED_DAYS] = settings.goalNotifiedDays
            prefs[Keys.UNLOCKED_ACHIEVEMENTS_CSV] = settings.unlockedAchievementIds.joinToString(",")
            prefs[Keys.REDUCE_MOTION] = settings.reduceMotion
            prefs[Keys.SOS_ACTIONS_JSON] = encodeSosActions(settings.sosActions)
        }
    }

    override suspend fun resetAll(nowMillis: Long) {
        context.dataStore.edit { prefs ->
            prefs.clear()
            prefs[Keys.STREAK_START_MILLIS] = nowMillis
        }
    }

    override suspend fun getJournalDraft(): JournalDraft? {
        val prefs = context.dataStore.data.first()
        val title = prefs[Keys.JOURNAL_DRAFT_TITLE]
        val content = prefs[Keys.JOURNAL_DRAFT_CONTENT]
        val category = prefs[Keys.JOURNAL_DRAFT_CATEGORY]
        val mood = prefs[Keys.JOURNAL_DRAFT_MOOD]
        if (title == null && content == null) return null
        return JournalDraft(
            title = title.orEmpty(),
            content = content.orEmpty(),
            category = category ?: "Note",
            mood = mood ?: "Focused"
        )
    }

    override suspend fun saveJournalDraft(draft: JournalDraft) {
        context.dataStore.edit { prefs ->
            prefs[Keys.JOURNAL_DRAFT_TITLE] = draft.title
            prefs[Keys.JOURNAL_DRAFT_CONTENT] = draft.content
            prefs[Keys.JOURNAL_DRAFT_CATEGORY] = draft.category
            prefs[Keys.JOURNAL_DRAFT_MOOD] = draft.mood
        }
    }

    override suspend fun clearJournalDraft() {
        context.dataStore.edit { prefs ->
            prefs.remove(Keys.JOURNAL_DRAFT_TITLE)
            prefs.remove(Keys.JOURNAL_DRAFT_CONTENT)
            prefs.remove(Keys.JOURNAL_DRAFT_CATEGORY)
            prefs.remove(Keys.JOURNAL_DRAFT_MOOD)
        }
    }

    private fun encodeSosActions(actions: List<String>): String {
        val arr = JsonValue.Arr(actions.map { JsonValue.Str(it) })
        val obj = JsonValue.Obj(linkedMapOf("items" to arr))
        return JsonCodec.serialize(obj, indentSpaces = 0)
    }

    private fun decodeSosActions(raw: String?): List<String> {
        if (raw == null) return UserSettings.DEFAULT_SOS_ACTIONS
        return runCatching {
            val obj = JsonCodec.parseObject(raw)
            val arr = obj.entries["items"] as? JsonValue.Arr ?: return UserSettings.DEFAULT_SOS_ACTIONS
            arr.items.mapNotNull { (it as? JsonValue.Str)?.value?.trim()?.takeIf { s -> s.isNotEmpty() } }
        }.getOrElse { UserSettings.DEFAULT_SOS_ACTIONS }
    }
}
