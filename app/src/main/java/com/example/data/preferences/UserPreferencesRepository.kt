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
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "iron_will_prefs")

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
    val journalLockEnabled: Boolean = false,
    val journalPinEncrypted: String = "",
    val journalBiometricEnabled: Boolean = true,
    val journalLockTimeoutMinutes: Int = 0,
    val pinFailedAttempts: Int = 0,
    val pinLockoutStage: Int = 0,
    val pinLockoutUntilElapsedMillis: Long = 0L,
    val pinLockoutSetAtElapsedMillis: Long = 0L,
    val pinLockoutBootCount: Int = -1
)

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
    suspend fun setJournalLock(enabled: Boolean, encryptedPinPayload: String? = null)
    suspend fun setJournalBiometricEnabled(enabled: Boolean)
    suspend fun setJournalLockTimeoutMinutes(minutes: Int)
    suspend fun setPinLockoutState(
        failedAttempts: Int,
        lockoutStage: Int,
        lockoutUntilElapsedMillis: Long,
        lockoutSetAtElapsedMillis: Long,
        lockoutBootCount: Int
    )
    suspend fun clearPinLockoutState()
    suspend fun restoreSettings(settings: UserSettings)
    suspend fun resetAll(nowMillis: Long = System.currentTimeMillis())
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
        val JOURNAL_LOCK_ENABLED = booleanPreferencesKey("journal_lock_enabled")
        val JOURNAL_PIN_ENCRYPTED = stringPreferencesKey("journal_pin_encrypted")
        val JOURNAL_BIOMETRIC_ENABLED = booleanPreferencesKey("journal_biometric_enabled")
        val JOURNAL_LOCK_TIMEOUT_MIN = intPreferencesKey("journal_lock_timeout_min")
        val PIN_FAILED_ATTEMPTS = intPreferencesKey("pin_failed_attempts")
        val PIN_LOCKOUT_STAGE = intPreferencesKey("pin_lockout_stage")
        val PIN_LOCKOUT_UNTIL_ELAPSED_MILLIS = longPreferencesKey("pin_lockout_until_elapsed_millis")
        val PIN_LOCKOUT_SET_AT_ELAPSED_MILLIS = longPreferencesKey("pin_lockout_set_at_elapsed_millis")
        val PIN_LOCKOUT_BOOT_COUNT = intPreferencesKey("pin_lockout_boot_count")
    }

    override val userSettings: Flow<UserSettings> = context.dataStore.data.map { prefs ->
        val unlockedRaw = prefs[Keys.UNLOCKED_ACHIEVEMENTS_CSV].orEmpty()
        val unlockedSet = unlockedRaw.split(",")
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .toSet()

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
            journalLockEnabled = prefs[Keys.JOURNAL_LOCK_ENABLED] ?: false,
            journalPinEncrypted = prefs[Keys.JOURNAL_PIN_ENCRYPTED] ?: "",
            journalBiometricEnabled = prefs[Keys.JOURNAL_BIOMETRIC_ENABLED] ?: true,
            journalLockTimeoutMinutes = prefs[Keys.JOURNAL_LOCK_TIMEOUT_MIN] ?: 0,
            pinFailedAttempts = prefs[Keys.PIN_FAILED_ATTEMPTS] ?: 0,
            pinLockoutStage = prefs[Keys.PIN_LOCKOUT_STAGE] ?: 0,
            pinLockoutUntilElapsedMillis = prefs[Keys.PIN_LOCKOUT_UNTIL_ELAPSED_MILLIS] ?: 0L,
            pinLockoutSetAtElapsedMillis = prefs[Keys.PIN_LOCKOUT_SET_AT_ELAPSED_MILLIS] ?: 0L,
            pinLockoutBootCount = prefs[Keys.PIN_LOCKOUT_BOOT_COUNT] ?: -1
        )
    }

    override suspend fun ensureInitialized(defaultNowMillis: Long) {
        context.dataStore.edit { prefs ->
            if (!prefs.contains(Keys.STREAK_START_MILLIS)) {
                prefs[Keys.STREAK_START_MILLIS] = defaultNowMillis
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

    override suspend fun setJournalLock(enabled: Boolean, encryptedPinPayload: String?) {
        context.dataStore.edit { prefs ->
            prefs[Keys.JOURNAL_LOCK_ENABLED] = enabled
            if (encryptedPinPayload != null) {
                prefs[Keys.JOURNAL_PIN_ENCRYPTED] = encryptedPinPayload
            }
            if (!enabled) {
                prefs[Keys.PIN_FAILED_ATTEMPTS] = 0
                prefs[Keys.PIN_LOCKOUT_STAGE] = 0
                prefs[Keys.PIN_LOCKOUT_UNTIL_ELAPSED_MILLIS] = 0L
                prefs[Keys.PIN_LOCKOUT_SET_AT_ELAPSED_MILLIS] = 0L
                prefs[Keys.PIN_LOCKOUT_BOOT_COUNT] = -1
            }
        }
    }

    override suspend fun setJournalBiometricEnabled(enabled: Boolean) {
        context.dataStore.edit { it[Keys.JOURNAL_BIOMETRIC_ENABLED] = enabled }
    }

    override suspend fun setJournalLockTimeoutMinutes(minutes: Int) {
        context.dataStore.edit { it[Keys.JOURNAL_LOCK_TIMEOUT_MIN] = minutes.coerceAtLeast(0) }
    }

    override suspend fun setPinLockoutState(
        failedAttempts: Int,
        lockoutStage: Int,
        lockoutUntilElapsedMillis: Long,
        lockoutSetAtElapsedMillis: Long,
        lockoutBootCount: Int
    ) {
        context.dataStore.edit { prefs ->
            prefs[Keys.PIN_FAILED_ATTEMPTS] = failedAttempts.coerceAtLeast(0)
            prefs[Keys.PIN_LOCKOUT_STAGE] = lockoutStage.coerceAtLeast(0)
            prefs[Keys.PIN_LOCKOUT_UNTIL_ELAPSED_MILLIS] = lockoutUntilElapsedMillis.coerceAtLeast(0L)
            prefs[Keys.PIN_LOCKOUT_SET_AT_ELAPSED_MILLIS] = lockoutSetAtElapsedMillis.coerceAtLeast(0L)
            prefs[Keys.PIN_LOCKOUT_BOOT_COUNT] = lockoutBootCount
        }
    }

    override suspend fun clearPinLockoutState() {
        setPinLockoutState(
            failedAttempts = 0,
            lockoutStage = 0,
            lockoutUntilElapsedMillis = 0L,
            lockoutSetAtElapsedMillis = 0L,
            lockoutBootCount = -1
        )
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
        }
    }

    override suspend fun resetAll(nowMillis: Long) {
        context.dataStore.edit { prefs ->
            prefs.clear()
            prefs[Keys.STREAK_START_MILLIS] = nowMillis
        }
    }
}
