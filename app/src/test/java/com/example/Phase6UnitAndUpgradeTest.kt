package com.example

import android.app.Application
import android.content.ContentValues
import android.database.sqlite.SQLiteDatabase
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.lifecycle.ViewModelStore
import androidx.room.Room
import androidx.room.withTransaction
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.AppDatabase
import com.example.data.local.MyWhyEntity
import com.example.data.preferences.SettingsStore
import com.example.data.preferences.UserPreferencesRepository
import com.example.data.preferences.UserSettings
import com.example.data.preferences.dataStore
import com.example.data.repository.IronWillRepository
import com.example.domain.BreathingPhase
import com.example.domain.MyWhySelector
import com.example.domain.SosBreathingCalculator
import com.example.security.JournalCryptoManager
import com.example.security.KeyStoreKeyProvider
import com.example.ui.IronWillViewModel
import java.io.File
import java.time.LocalDate
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class Phase6UnitAndUpgradeTest {

    private class InMemoryAesKeyProvider : KeyStoreKeyProvider {
        private val key: SecretKey = KeyGenerator.getInstance("AES").apply {
            init(256)
        }.generateKey()

        override fun getOrCreateKey(): SecretKey = key
    }

    private class InMemorySettingsStore(initial: UserSettings = UserSettings()) : SettingsStore {
        private val state = MutableStateFlow(initial)
        override val userSettings: Flow<UserSettings> = state
        override suspend fun getSnapshot(): UserSettings = state.value

        override suspend fun ensureInitialized(defaultNowMillis: Long) {
            if (state.value.streakStartTimestampMillis == 0L) {
                state.value = state.value.copy(streakStartTimestampMillis = defaultNowMillis)
            }
        }

        override suspend fun setStreakStartTimestamp(timestampMillis: Long) {
            state.value = state.value.copy(streakStartTimestampMillis = timestampMillis)
        }

        override suspend fun recordReset(newStartTimestampMillis: Long, previousDurationMillis: Long) {
            state.value = state.value.copy(
                streakStartTimestampMillis = newStartTimestampMillis,
                bestStreakMillis = maxOf(state.value.bestStreakMillis, previousDurationMillis),
                totalRelapses = state.value.totalRelapses + 1,
                goalNotifiedDays = 0
            )
        }

        override suspend fun updateBestStreakIfGreater(durationMillis: Long) {
            if (durationMillis > state.value.bestStreakMillis) {
                state.value = state.value.copy(bestStreakMillis = durationMillis)
            }
        }

        override suspend fun setTheme(themeId: String) {
            state.value = state.value.copy(selectedThemeId = themeId)
        }

        override suspend fun setCustomQuote(quote: String) {
            state.value = state.value.copy(customQuote = quote)
        }

        override suspend fun setBadge(label: String, iconId: String) {
            state.value = state.value.copy(badgeLabel = label, badgeIconId = iconId)
        }

        override suspend fun setActiveGoal(days: Int, milestoneTitle: String?) {
            state.value = state.value.copy(
                activeGoalDays = days,
                personalMilestoneTitle = milestoneTitle ?: state.value.personalMilestoneTitle
            )
        }

        override suspend fun setPersonalMilestoneTitle(title: String) {
            state.value = state.value.copy(personalMilestoneTitle = title)
        }

        override suspend fun setReminder(enabled: Boolean, hour: Int, minute: Int) {
            state.value = state.value.copy(reminderEnabled = enabled, reminderHour = hour, reminderMinute = minute)
        }

        override suspend fun markGoalNotified(days: Int) {
            state.value = state.value.copy(goalNotifiedDays = days)
        }

        override suspend fun addUnlockedAchievements(ids: Set<String>) {
            state.value = state.value.copy(unlockedAchievementIds = state.value.unlockedAchievementIds + ids)
        }

        override suspend fun setDeviceLockEnabled(enabled: Boolean) {
            state.value = state.value.copy(deviceLockEnabled = enabled)
        }

        override suspend fun setJournalLockTimeoutMinutes(minutes: Int) {
            state.value = state.value.copy(journalLockTimeoutMinutes = minutes)
        }

        override suspend fun setReduceMotion(enabled: Boolean) {
            state.value = state.value.copy(reduceMotion = enabled)
        }

        override suspend fun setSosActions(actions: List<String>) {
            state.value = state.value.copy(sosActions = actions)
        }

        override suspend fun restoreSettings(settings: UserSettings) {
            state.value = settings
        }

        override suspend fun resetAll(nowMillis: Long) {
            state.value = UserSettings(streakStartTimestampMillis = nowMillis)
        }
    }

    private lateinit var application: Application
    private val testDispatcher = UnconfinedTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
        application = ApplicationProvider.getApplicationContext()
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun upgradeFromLegacyPin_scrubsLegacyKeysAndOpensWithNoLockPromptByDefault() = runBlocking {
        val legacyLockEnabled = booleanPreferencesKey("journal_lock_enabled")
        val legacyPinCipher = stringPreferencesKey("journal_pin_encrypted")
        val legacyBio = booleanPreferencesKey("journal_biometric_enabled")
        val legacyFailed = intPreferencesKey("pin_failed_attempts")
        val legacyStage = intPreferencesKey("pin_lockout_stage")
        val legacyUntil = longPreferencesKey("pin_lockout_until_elapsed_millis")
        val legacySetAt = longPreferencesKey("pin_lockout_set_at_elapsed_millis")
        val legacyBoot = intPreferencesKey("pin_lockout_boot_count")

        // Seed legacy PIN + active lockout flags as if upgrading from an older version
        application.dataStore.edit { prefs ->
            prefs.clear()
            prefs[legacyLockEnabled] = true
            prefs[legacyPinCipher] = "salt:ciphertext"
            prefs[legacyBio] = true
            prefs[legacyFailed] = 5
            prefs[legacyStage] = 2
            prefs[legacyUntil] = 999_999L
            prefs[legacySetAt] = 500_000L
            prefs[legacyBoot] = 4
        }

        val db = Room.inMemoryDatabaseBuilder(application, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        val vmStore = ViewModelStore()
        try {
            val prefsRepo = UserPreferencesRepository(application)
            val repo = IronWillRepository(
                streakRecordDao = db.streakRecordDao(),
                journalDao = db.journalDao(),
                goalDao = db.goalDao(),
                dailyScoreDao = db.dailyScoreDao(),
                myWhyDao = db.myWhyDao(),
                preferences = prefsRepo,
                journalCrypto = JournalCryptoManager(InMemoryAesKeyProvider()),
                runInTransaction = { block -> db.withTransaction { block() } }
            )

            val vm = IronWillViewModel(application, repo)
            vmStore.put("test_vm", vm)
            val settled = withTimeout(10_000L) {
                vm.uiState.first { it.isReady }
            }

            // Legacy PIN keys must be scrubbed cleanly
            val rawPrefs = application.dataStore.data.first()
            assertFalse(rawPrefs.contains(legacyLockEnabled))
            assertFalse(rawPrefs.contains(legacyPinCipher))
            assertFalse(rawPrefs.contains(legacyBio))
            assertFalse(rawPrefs.contains(legacyFailed))
            assertFalse(rawPrefs.contains(legacyStage))
            assertFalse(rawPrefs.contains(legacyUntil))
            assertFalse(rawPrefs.contains(legacySetAt))
            assertFalse(rawPrefs.contains(legacyBoot))

            // App opens with Device Lock OFF and journal unlocked by default
            assertFalse(settled.settings.deviceLockEnabled)
            assertTrue(settled.isJournalUnlocked)
        } finally {
            vmStore.clear()
            db.close()
        }
    }

    @Test
    fun deviceLockSession_respectsTimeoutConfigChangeAndExternalFlows() = runBlocking {
        var elapsedNow = 10_000L
        val db = Room.inMemoryDatabaseBuilder(application, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        val vmStore = ViewModelStore()
        try {
            val settingsStore = InMemorySettingsStore(
                UserSettings(streakStartTimestampMillis = 1_700_000_000_000L)
            )
            val repo = IronWillRepository(
                streakRecordDao = db.streakRecordDao(),
                journalDao = db.journalDao(),
                goalDao = db.goalDao(),
                dailyScoreDao = db.dailyScoreDao(),
                myWhyDao = db.myWhyDao(),
                preferences = settingsStore,
                journalCrypto = JournalCryptoManager(InMemoryAesKeyProvider()),
                runInTransaction = { block -> db.withTransaction { block() } }
            )

            val vm = IronWillViewModel(application, repo, elapsedRealtimeProvider = { elapsedNow })
            vmStore.put("test_vm", vm)
            val collectJob = launch(testDispatcher) { vm.uiState.collect {} }
            val initial = withTimeout(10_000L) { vm.uiState.first { it.isReady } }

            assertFalse(initial.settings.deviceLockEnabled)
            assertTrue(initial.isJournalUnlocked)

            // Enabling Device Lock creates an active unlocked session
            vm.setDeviceLockEnabled(true)
            val lockedEnabledState = withTimeout(10_000L) {
                vm.uiState.first { it.settings.deviceLockEnabled }
            }
            assertTrue(lockedEnabledState.isJournalUnlocked)

            // Config change must NOT lock
            vm.onAppBackgrounded(isChangingConfig = true)
            vm.onAppForegrounded()
            assertTrue(vm.uiState.first().isJournalUnlocked)

            // External flow (SAF/system prompt) must NOT lock
            vm.markExternalFlowLaunched()
            vm.onAppBackgrounded(isChangingConfig = false)
            vm.onAppForegrounded()
            assertTrue(vm.uiState.first().isJournalUnlocked)

            // With timeout = 0 (Immediate), backgrounding locks immediately
            vm.onAppBackgrounded(isChangingConfig = false)
            withTimeout(10_000L) { vm.uiState.first { !it.isJournalUnlocked } }

            // Unlock again and set timeout = 5 minutes
            vm.markDeviceUnlocked()
            withTimeout(10_000L) { vm.uiState.first { it.isJournalUnlocked } }

            vm.setJournalLockTimeoutMinutes(5)
            withTimeout(10_000L) { vm.uiState.first { it.settings.journalLockTimeoutMinutes == 5 } }

            vm.onAppBackgrounded(isChangingConfig = false)
            elapsedNow += 2 * 60_000L
            vm.onAppForegrounded()
            assertTrue(vm.uiState.first().isJournalUnlocked)

            vm.onAppBackgrounded(isChangingConfig = false)
            elapsedNow += 5 * 60_000L
            vm.onAppForegrounded()
            val relocked = withTimeout(10_000L) { vm.uiState.first { !it.isJournalUnlocked } }
            assertFalse(relocked.isJournalUnlocked)

            collectJob.cancel()
        } finally {
            vmStore.clear()
            db.close()
        }
    }

    @Test
    fun sqliteMigration2To3_preservesExistingV2RowsAndEnablesMyWhyTable() {
        val dbFile = File(application.filesDir, "migration_2_3_test.db")
        if (dbFile.exists()) dbFile.delete()

        val callback = object : SupportSQLiteOpenHelper.Callback(2) {
            override fun onCreate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `streak_history` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `startTimestampMillis` INTEGER NOT NULL,
                        `endTimestampMillis` INTEGER NOT NULL,
                        `durationMillis` INTEGER NOT NULL,
                        `peakLevelName` TEXT NOT NULL,
                        `reasonNote` TEXT NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `journal_entries` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `title` TEXT NOT NULL,
                        `content` TEXT NOT NULL,
                        `category` TEXT NOT NULL,
                        `mood` TEXT NOT NULL,
                        `streakDaysAtTime` INTEGER NOT NULL,
                        `createdAtMillis` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `goal_milestones` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `targetDays` INTEGER NOT NULL,
                        `title` TEXT NOT NULL,
                        `description` TEXT NOT NULL,
                        `isCustom` INTEGER NOT NULL,
                        `isCompleted` INTEGER NOT NULL,
                        `completedAtMillis` INTEGER
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `daily_scores` (
                        `dateIso` TEXT NOT NULL,
                        `score` INTEGER NOT NULL,
                        `streakPoints` INTEGER NOT NULL,
                        `journalPoints` INTEGER NOT NULL,
                        `goalPoints` INTEGER NOT NULL,
                        `updatedAtMillis` INTEGER NOT NULL,
                        PRIMARY KEY(`dateIso`)
                    )
                    """.trimIndent()
                )
            }

            override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
        }

        val helper = FrameworkSQLiteOpenHelperFactory().create(
            SupportSQLiteOpenHelper.Configuration.builder(application)
                .name(dbFile.absolutePath)
                .callback(callback)
                .build()
        )
        try {
            val v2Db = helper.writableDatabase
            v2Db.insert(
                "streak_history",
                SQLiteDatabase.CONFLICT_REPLACE,
                ContentValues().apply {
                    put("startTimestampMillis", 1_700_000_000_000L)
                    put("endTimestampMillis", 1_700_200_000_000L)
                    put("durationMillis", 200_000_000L)
                    put("peakLevelName", "Beginner")
                    put("reasonNote", "Keep going")
                }
            )
            v2Db.insert(
                "daily_scores",
                SQLiteDatabase.CONFLICT_REPLACE,
                ContentValues().apply {
                    put("dateIso", "2026-01-15")
                    put("score", 78)
                    put("streakPoints", 40)
                    put("journalPoints", 25)
                    put("goalPoints", 13)
                    put("updatedAtMillis", 1_700_200_000_000L)
                }
            )

            // Execute actual Room MIGRATION_2_3
            AppDatabase.MIGRATION_2_3.migrate(v2Db)

            // Verify pre-existing v2 data survived untouched
            v2Db.query("SELECT peakLevelName FROM streak_history").use { cursor ->
                assertTrue(cursor.moveToFirst())
                assertEquals("Beginner", cursor.getString(0))
            }
            v2Db.query("SELECT score FROM daily_scores WHERE dateIso = '2026-01-15'").use { cursor ->
                assertTrue(cursor.moveToFirst())
                assertEquals(78, cursor.getInt(0))
            }

            // Verify my_why_reasons table exists and works
            v2Db.insert(
                "my_why_reasons",
                SQLiteDatabase.CONFLICT_REPLACE,
                ContentValues().apply {
                    put("text", "My health and clarity")
                    put("emoji", "🛡️")
                    put("sortOrder", 0)
                    put("createdAtMillis", 1_700_300_000_000L)
                }
            )
            v2Db.query("SELECT text, emoji FROM my_why_reasons").use { cursor ->
                assertTrue(cursor.moveToFirst())
                assertEquals("My health and clarity", cursor.getString(0))
                assertEquals("🛡️", cursor.getString(1))
            }
        } finally {
            helper.close()
            dbFile.delete()
        }
    }

    @Test
    fun myWhyCrud_enforcesTenReasonLimitAndReordersCleanly() = runTest {
        val db = Room.inMemoryDatabaseBuilder(application, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        try {
            val repo = IronWillRepository(
                streakRecordDao = db.streakRecordDao(),
                journalDao = db.journalDao(),
                goalDao = db.goalDao(),
                dailyScoreDao = db.dailyScoreDao(),
                myWhyDao = db.myWhyDao(),
                preferences = InMemorySettingsStore(),
                journalCrypto = JournalCryptoManager(InMemoryAesKeyProvider()),
                runInTransaction = { block -> db.withTransaction { block() } }
            )
            repo.initializeDefaults()

            for (i in 1..10) {
                val res = repo.addMyWhyReason("Reason $i", "🔥")
                assertTrue(res.isSuccess)
            }
            val eleventh = repo.addMyWhyReason("Reason 11", "🔥")
            assertTrue(eleventh.isFailure)

            val allTen = repo.myWhyReasons.first()
            assertEquals(10, allTen.size)
            assertEquals("Reason 1", allTen[0].text)
            assertEquals("Reason 2", allTen[1].text)

            // Move Reason 2 up -> becomes first
            repo.moveMyWhyReason(allTen[1].id, moveUp = true)
            val reordered = repo.myWhyReasons.first()
            assertEquals("Reason 2", reordered[0].text)
            assertEquals("Reason 1", reordered[1].text)

            // Update & Delete
            repo.updateMyWhyReason(reordered[0].copy(text = "Updated Reason 2"))
            assertEquals("Updated Reason 2", repo.myWhyReasons.first()[0].text)

            repo.deleteMyWhyReason(reordered[0].id)
            assertEquals(9, repo.myWhyReasons.first().size)
        } finally {
            db.close()
        }
    }

    @Test
    fun myWhySelector_returnsNullWhenEmptyAndDeterministicallyPicksExistingReason() {
        val date = LocalDate.of(2026, 6, 15)
        assertNull(MyWhySelector.selectDailyReason(emptyList(), date))

        val reasons = listOf(
            MyWhyEntity(1L, "Family", "❤️", sortOrder = 0, createdAtMillis = 100L),
            MyWhyEntity(2L, "Focus", "🧠", sortOrder = 1, createdAtMillis = 200L),
            MyWhyEntity(3L, "Energy", "⚡", sortOrder = 2, createdAtMillis = 300L)
        )

        val pickedFirst = MyWhySelector.selectDailyReason(reasons, date)
        val pickedAgain = MyWhySelector.selectDailyReason(reasons, date)
        assertNotNull(pickedFirst)
        assertEquals(pickedFirst, pickedAgain)
        assertTrue(pickedFirst in reasons)
    }

    @Test
    fun sosBreathingCalculator_cyclesInhaleHoldExhaleAndRespectsReduceMotion() {
        // 0ms -> Inhale (4s left)
        val atZero = SosBreathingCalculator.calculateStep(0L, reduceMotion = false)
        assertEquals(BreathingPhase.INHALE, atZero.phase)
        assertEquals(4, atZero.phaseSecondsRemaining)
        assertEquals(60, atZero.sessionSecondsRemaining)
        assertFalse(atZero.isFinished)

        // 4_000ms -> Hold (4s left)
        val atFourSec = SosBreathingCalculator.calculateStep(4_000L, reduceMotion = false)
        assertEquals(BreathingPhase.HOLD, atFourSec.phase)
        assertEquals(4, atFourSec.phaseSecondsRemaining)
        assertEquals(1.0f, atFourSec.targetRadiusFraction, 0.001f)

        // 8_000ms -> Exhale (6s left)
        val atEightSec = SosBreathingCalculator.calculateStep(8_000L, reduceMotion = false)
        assertEquals(BreathingPhase.EXHALE, atEightSec.phase)
        assertEquals(6, atEightSec.phaseSecondsRemaining)

        // Reduce motion locks circle fraction steady across phases
        val reducedInhale = SosBreathingCalculator.calculateStep(1_000L, reduceMotion = true)
        val reducedExhale = SosBreathingCalculator.calculateStep(12_000L, reduceMotion = true)
        assertEquals(reducedInhale.targetRadiusFraction, reducedExhale.targetRadiusFraction, 0.001f)

        // 60_000ms -> Finished
        val atEnd = SosBreathingCalculator.calculateStep(60_000L, reduceMotion = false)
        assertTrue(atEnd.isFinished)
        assertEquals(0, atEnd.sessionSecondsRemaining)
    }

    @Test
    fun sosActions_addEditDeletePersistInViewModel() = runBlocking {
        val db = Room.inMemoryDatabaseBuilder(application, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        val vmStore = ViewModelStore()
        try {
            val settingsStore = InMemorySettingsStore(
                UserSettings(streakStartTimestampMillis = 1_700_000_000_000L)
            )
            val repo = IronWillRepository(
                streakRecordDao = db.streakRecordDao(),
                journalDao = db.journalDao(),
                goalDao = db.goalDao(),
                dailyScoreDao = db.dailyScoreDao(),
                myWhyDao = db.myWhyDao(),
                preferences = settingsStore,
                journalCrypto = JournalCryptoManager(InMemoryAesKeyProvider()),
                runInTransaction = { block -> db.withTransaction { block() } }
            )
            val vm = IronWillViewModel(application, repo)
            vmStore.put("test_vm", vm)
            val collectJob = launch(testDispatcher) { vm.uiState.collect {} }
            val ready = withTimeout(10_000L) { vm.uiState.first { it.isReady } }
            assertEquals(UserSettings.DEFAULT_SOS_ACTIONS, ready.settings.sosActions)

            vm.addSosAction("Read 2 pages")
            val afterAdd = withTimeout(10_000L) {
                vm.uiState.first { "Read 2 pages" in it.settings.sosActions }
            }

            val addedIndex = afterAdd.settings.sosActions.indexOf("Read 2 pages")
            vm.updateSosAction(addedIndex, "Read 5 pages")
            val afterEdit = withTimeout(10_000L) {
                vm.uiState.first { it.settings.sosActions.getOrNull(addedIndex) == "Read 5 pages" }
            }
            assertEquals("Read 5 pages", afterEdit.settings.sosActions[addedIndex])

            vm.deleteSosAction(addedIndex)
            val afterDelete = withTimeout(10_000L) {
                vm.uiState.first { "Read 5 pages" !in it.settings.sosActions }
            }
            assertFalse("Read 5 pages" in afterDelete.settings.sosActions)

            collectJob.cancel()
        } finally {
            vmStore.clear()
            db.close()
        }
    }
}
