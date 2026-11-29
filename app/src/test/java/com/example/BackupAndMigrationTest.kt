package com.example

import android.content.ContentValues
import android.database.Cursor
import android.os.CancellationSignal
import android.util.Pair
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteQuery
import androidx.sqlite.db.SupportSQLiteStatement
import com.example.data.local.AppDatabase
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
import com.example.data.preferences.SettingsStore
import com.example.data.preferences.UserSettings
import com.example.data.repository.IronWillRepository
import com.example.security.JournalCryptoManager
import com.example.security.KeyStoreKeyProvider
import java.util.Locale
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BackupAndMigrationTest {

    private class InMemoryAesKeyProvider : KeyStoreKeyProvider {
        private val key: SecretKey = KeyGenerator.getInstance("AES").apply {
            init(256)
        }.generateKey()

        override fun getOrCreateKey(): SecretKey = key
    }

    private class FakeSettingsStore(initial: UserSettings = UserSettings()) : SettingsStore {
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

        override suspend fun updateBestStreakIfGreater(durationMillis: Long) {
            if (durationMillis > state.value.bestStreakMillis) {
                state.value = state.value.copy(bestStreakMillis = durationMillis)
            }
        }

        override suspend fun recordReset(newStartTimestampMillis: Long, previousDurationMillis: Long) {
            state.value = state.value.copy(
                streakStartTimestampMillis = newStartTimestampMillis,
                bestStreakMillis = maxOf(state.value.bestStreakMillis, previousDurationMillis),
                totalRelapses = state.value.totalRelapses + 1,
                goalNotifiedDays = 0
            )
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

        override suspend fun addUnlockedAchievements(ids: Set<String>) {
            state.value = state.value.copy(unlockedAchievementIds = state.value.unlockedAchievementIds + ids)
        }

        override suspend fun markGoalNotified(days: Int) {
            state.value = state.value.copy(goalNotifiedDays = days)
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

    private class FakeStreakDao(initial: List<StreakRecordEntity> = emptyList()) : StreakRecordDao {
        val items = MutableStateFlow(initial)
        override fun getAllRecords(): Flow<List<StreakRecordEntity>> = items
        override suspend fun getAllRecordsSnapshot(): List<StreakRecordEntity> = items.value
        override suspend fun insertRecord(record: StreakRecordEntity) {
            val nextId = if (record.id == 0L) (items.value.maxOfOrNull { it.id } ?: 0L) + 1L else record.id
            items.value = items.value + record.copy(id = nextId)
        }
        override suspend fun deleteRecordById(id: Long) {
            items.value = items.value.filterNot { it.id == id }
        }
        override suspend fun deleteAllRecords() {
            items.value = emptyList()
        }
    }

    private class FakeJournalDao(initial: List<JournalEntryEntity> = emptyList()) : JournalDao {
        val items = MutableStateFlow(initial)
        override fun getAllEntries(): Flow<List<JournalEntryEntity>> = items
        override suspend fun getAllEntriesSnapshot(): List<JournalEntryEntity> = items.value
        override suspend fun insertEntry(entry: JournalEntryEntity) {
            val nextId = if (entry.id == 0L) (items.value.maxOfOrNull { it.id } ?: 0L) + 1L else entry.id
            items.value = items.value + entry.copy(id = nextId)
        }
        override suspend fun updateEntry(entry: JournalEntryEntity) {
            items.value = items.value.map { if (it.id == entry.id) entry else it }
        }
        override suspend fun deleteEntryById(id: Long) {
            items.value = items.value.filterNot { it.id == id }
        }
        override suspend fun deleteAllEntries() {
            items.value = emptyList()
        }
    }

    private class FakeGoalDao(
        initial: List<GoalMilestoneEntity> = emptyList(),
        var failOnInsertAll: Boolean = false
    ) : GoalDao {
        val items = MutableStateFlow(initial)
        override fun getAllGoals(): Flow<List<GoalMilestoneEntity>> = items
        override suspend fun getAllGoalsSnapshot(): List<GoalMilestoneEntity> = items.value
        override suspend fun getGoalCount(): Int = items.value.size
        override suspend fun insertGoal(goal: GoalMilestoneEntity) {
            val nextId = if (goal.id == 0L) (items.value.maxOfOrNull { it.id } ?: 0L) + 1L else goal.id
            items.value = items.value + goal.copy(id = nextId)
        }
        override suspend fun insertGoals(goals: List<GoalMilestoneEntity>) {
            if (failOnInsertAll) error("Simulated SQLite constraint failure")
            goals.forEach { insertGoal(it) }
        }
        override suspend fun updateGoal(goal: GoalMilestoneEntity) {
            items.value = items.value.map { if (it.id == goal.id) goal else it }
        }
        override suspend fun deleteGoalById(id: Long) {
            items.value = items.value.filterNot { it.id == id }
        }
        override suspend fun deleteAllGoals() {
            items.value = emptyList()
        }
    }

    private class FakeDailyScoreDao(initial: List<DailyScoreEntity> = emptyList()) : DailyScoreDao {
        val items = MutableStateFlow(initial)
        override fun getAllScores(): Flow<List<DailyScoreEntity>> = items
        override suspend fun getAllScoresSnapshot(): List<DailyScoreEntity> = items.value
        override suspend fun upsertScore(score: DailyScoreEntity) {
            items.value = items.value.filterNot { it.dateIso == score.dateIso } + score
        }
        override suspend fun deleteAllScores() {
            items.value = emptyList()
        }
    }

    private class FakeMyWhyDao(initial: List<MyWhyEntity> = emptyList()) : MyWhyDao {
        val items = MutableStateFlow(initial)
        override fun getAllReasons(): Flow<List<MyWhyEntity>> = items
        override suspend fun getAllReasonsSnapshot(): List<MyWhyEntity> = items.value
        override suspend fun getReasonCount(): Int = items.value.size
        override suspend fun insertReason(reason: MyWhyEntity) {
            val nextId = if (reason.id == 0L) (items.value.maxOfOrNull { it.id } ?: 0L) + 1L else reason.id
            items.value = items.value + reason.copy(id = nextId)
        }
        override suspend fun insertReasons(reasons: List<MyWhyEntity>) {
            reasons.forEach { insertReason(it) }
        }
        override suspend fun updateReason(reason: MyWhyEntity) {
            items.value = items.value.map { if (it.id == reason.id) reason else it }
        }
        override suspend fun updateReasons(reasons: List<MyWhyEntity>) {
            val byId = reasons.associateBy { it.id }
            items.value = items.value.map { byId[it.id] ?: it }.sortedWith(compareBy({ it.sortOrder }, { it.id }))
        }
        override suspend fun deleteReasonById(id: Long) {
            items.value = items.value.filterNot { it.id == id }
        }
        override suspend fun deleteAllReasons() {
            items.value = emptyList()
        }
    }

    private fun buildTransactionalRepository(
        settingsStore: FakeSettingsStore,
        streakDao: FakeStreakDao,
        journalDao: FakeJournalDao,
        goalDao: FakeGoalDao,
        scoreDao: FakeDailyScoreDao,
        crypto: JournalCryptoManager,
        myWhyDao: FakeMyWhyDao = FakeMyWhyDao()
    ): IronWillRepository {
        return IronWillRepository(
            streakRecordDao = streakDao,
            journalDao = journalDao,
            goalDao = goalDao,
            dailyScoreDao = scoreDao,
            myWhyDao = myWhyDao,
            preferences = settingsStore,
            journalCrypto = crypto,
            runInTransaction = { block ->
                val savedStreaks = streakDao.items.value
                val savedJournals = journalDao.items.value
                val savedGoals = goalDao.items.value
                val savedScores = scoreDao.items.value
                val savedReasons = myWhyDao.items.value
                try {
                    block()
                } catch (t: Throwable) {
                    streakDao.items.value = savedStreaks
                    journalDao.items.value = savedJournals
                    goalDao.items.value = savedGoals
                    scoreDao.items.value = savedScores
                    myWhyDao.items.value = savedReasons
                    throw t
                }
            }
        )
    }

    @Test
    fun repository_encryptsJournalAtRestAndMigratesLegacyPlaintext() = runTest {
        val crypto = JournalCryptoManager(InMemoryAesKeyProvider())
        val legacyEntry = JournalEntryEntity(
            id = 1L,
            title = "Plaintext Legacy Title",
            content = "Plaintext Legacy Content",
            category = "Note",
            mood = "Calm",
            streakDaysAtTime = 4,
            createdAtMillis = 1_700_100_000_000L
        )
        val settingsStore = FakeSettingsStore()
        val streakDao = FakeStreakDao()
        val journalDao = FakeJournalDao(listOf(legacyEntry))
        val goalDao = FakeGoalDao()
        val scoreDao = FakeDailyScoreDao()

        val repo = buildTransactionalRepository(settingsStore, streakDao, journalDao, goalDao, scoreDao, crypto)
        repo.initializeDefaults()

        // Raw DAO row is encrypted
        val rawStored = journalDao.getAllEntriesSnapshot().single()
        assertTrue(crypto.isEncrypted(rawStored.title))
        assertTrue(crypto.isEncrypted(rawStored.content))
        assertFalse(rawStored.content.contains("Legacy"))

        // Repository flow emits decrypted plaintext
        val decrypted = repo.journalEntries.first().single()
        assertEquals("Plaintext Legacy Title", decrypted.title)
        assertEquals("Plaintext Legacy Content", decrypted.content)
    }

    @Test
    fun backupExportImport_roundTripsCleanlyAndPreservesLocalSecurityLock() = runTest {
        val cryptoA = JournalCryptoManager(InMemoryAesKeyProvider())
        val sourceSettings = FakeSettingsStore(
            UserSettings(
                streakStartTimestampMillis = 1_700_000_000_000L,
                bestStreakMillis = 864_000_000L,
                totalRelapses = 2,
                selectedThemeId = "royal_amethyst",
                customQuote = "Rise Above",
                badgeLabel = "Titan",
                badgeIconId = "crown",
                activeGoalDays = 90,
                personalMilestoneTitle = "90 Days",
                reminderEnabled = true,
                reminderHour = 21,
                reminderMinute = 15,
                unlockedAchievementIds = setOf("first_hour", "day_1")
            )
        )
        val repoA = buildTransactionalRepository(
            FakeSettingsStore(
                sourceSettings.getSnapshot().copy(
                    reduceMotion = true,
                    sosActions = listOf("Cold shower", "Sprint stairs")
                )
            ),
            FakeStreakDao(
                listOf(
                    StreakRecordEntity(1L, 1_699_000_000_000L, 1_699_500_000_000L, 500_000_000L, "Beginner", "Late night")
                )
            ),
            FakeJournalDao(
                listOf(
                    JournalEntryEntity(
                        id = 1L,
                        title = cryptoA.encrypt("Day 5 Focus"),
                        content = cryptoA.encrypt("Avoided triggers all evening."),
                        category = "Victory",
                        mood = "Resilient",
                        streakDaysAtTime = 5,
                        createdAtMillis = 1_700_050_000_000L
                    )
                )
            ),
            FakeGoalDao(
                listOf(
                    GoalMilestoneEntity(1L, 90, "90-Day Iron Reboot", "Deep focus", isCustom = false, isCompleted = false)
                )
            ),
            FakeDailyScoreDao(
                listOf(
                    DailyScoreEntity("2025-01-15", 85, 45, 25, 15, 1_700_060_000_000L)
                )
            ),
            cryptoA,
            FakeMyWhyDao(
                listOf(
                    MyWhyEntity(1L, "Clear mind for my family", "🛡️", sortOrder = 0, createdAtMillis = 1_700_010_000_000L)
                )
            )
        )

        val exportedJson = repoA.exportBackupJson()
        assertTrue(exportedJson.contains("Day 5 Focus"))
        assertTrue(exportedJson.contains("Clear mind for my family"))

        // Import into a second device/repository with its own Keystore key and existing Device Lock
        val cryptoB = JournalCryptoManager(InMemoryAesKeyProvider())
        val targetSettings = FakeSettingsStore(
            UserSettings(
                streakStartTimestampMillis = 1_700_500_000_000L,
                deviceLockEnabled = true,
                journalLockTimeoutMinutes = 5
            )
        )
        val targetJournalDao = FakeJournalDao()
        val repoB = buildTransactionalRepository(
            targetSettings,
            FakeStreakDao(),
            targetJournalDao,
            FakeGoalDao(),
            FakeDailyScoreDao(),
            cryptoB
        )

        val importResult = repoB.importBackupJson(exportedJson)
        assertTrue(importResult.isSuccess)
        assertEquals(1, importResult.getOrThrow().myWhyCount)

        val restoredSettings = repoB.userSettings.first()
        assertEquals("royal_amethyst", restoredSettings.selectedThemeId)
        assertEquals(90, restoredSettings.activeGoalDays)
        assertTrue(restoredSettings.deviceLockEnabled)
        assertEquals(5, restoredSettings.journalLockTimeoutMinutes)
        assertTrue(restoredSettings.reduceMotion)
        assertEquals(listOf("Cold shower", "Sprint stairs"), restoredSettings.sosActions)

        // Imported journal must be re-encrypted at rest and readable through repository flow
        assertTrue(cryptoB.isEncrypted(targetJournalDao.getAllEntriesSnapshot().single().content))
        val restoredJournal = repoB.journalEntries.first().single()
        assertEquals("Day 5 Focus", restoredJournal.title)
        assertEquals("Avoided triggers all evening.", restoredJournal.content)
        assertEquals(85, repoB.dailyScores.first().single().score)
        val restoredMyWhy = repoB.myWhyReasons.first().single()
        assertEquals("Clear mind for my family", restoredMyWhy.text)
        assertEquals("🛡️", restoredMyWhy.emoji)
    }

    @Test
    fun backupImport_preservesExistingDataOnValidationErrorOrTransactionFailure() = runTest {
        val crypto = JournalCryptoManager(InMemoryAesKeyProvider())
        val existingSettings = UserSettings(
            streakStartTimestampMillis = 1_700_000_000_000L,
            customQuote = "Keep Existing Quote"
        )
        val existingStreaks = listOf(StreakRecordEntity(1L, 1_698_000_000_000L, 1_698_500_000_000L, 500_000_000L, "Initiate"))
        val existingJournal = listOf(
            JournalEntryEntity(1L, crypto.encrypt("Existing Entry"), crypto.encrypt("Must not vanish"), "Note", "Focused", 3, 1_700_010_000_000L)
        )
        val existingGoals = listOf(GoalMilestoneEntity(1L, 7, "7-Day Reset", "Desc"))
        val existingScores = listOf(DailyScoreEntity("2025-01-10", 70, 30, 25, 15, 1_700_010_000_000L))

        val settingsStore = FakeSettingsStore(existingSettings)
        val streakDao = FakeStreakDao(existingStreaks)
        val journalDao = FakeJournalDao(existingJournal)
        val goalDao = FakeGoalDao(existingGoals)
        val scoreDao = FakeDailyScoreDao(existingScores)
        val repo = buildTransactionalRepository(settingsStore, streakDao, journalDao, goalDao, scoreDao, crypto)

        // Case 1: Invalid JSON / wrong app tag / invalid daily score bounds
        val invalidPayloads = listOf(
            "",
            "{not valid json",
            """{"app":"OtherApp","version":2,"settings":{"streakStartTimestampMillis":1700000000000}}""",
            """{"app":"IronWillNoRelapse","version":99,"settings":{"streakStartTimestampMillis":1700000000000}}""",
            """{"app":"IronWillNoRelapse","version":2,"settings":{"streakStartTimestampMillis":1700000000000},"dailyScores":[{"dateIso":"not-a-date","score":50}]}"""
        )

        invalidPayloads.forEach { badJson ->
            val res = repo.importBackupJson(badJson)
            assertTrue("Expected failure for invalid backup payload", res.isFailure)
            assertEquals("Keep Existing Quote", repo.userSettings.first().customQuote)
            assertEquals(1, repo.streakHistory.first().size)
            assertEquals("Existing Entry", repo.journalEntries.first().single().title)
            assertEquals(1, repo.goals.first().size)
            assertEquals(1, repo.dailyScores.first().size)
        }

        // Case 2: Valid JSON, but DB throws mid-transaction -> rollback must restore all tables & settings
        val validJson = repo.exportBackupJson()
        goalDao.failOnInsertAll = true
        val txFailure = repo.importBackupJson(validJson)
        assertTrue(txFailure.isFailure)
        assertEquals("Keep Existing Quote", repo.userSettings.first().customQuote)
        assertEquals(1, repo.streakHistory.first().size)
        assertEquals("Existing Entry", repo.journalEntries.first().single().title)
        assertEquals(1, repo.goals.first().size)
        assertEquals(1, repo.dailyScores.first().size)
    }

    @Test
    fun roomMigration1To2_createsDailyScoresTableWithoutTouchingExistingTables() {
        val executedSql = mutableListOf<String>()
        val recordingDb = object : SupportSQLiteDatabase {
            override var version: Int = 1
            override val maximumSize: Long = 0L
            override var pageSize: Long = 4096L
            override val isReadOnly: Boolean = false
            override val isOpen: Boolean = true
            override val path: String? = null
            override val isWriteAheadLoggingEnabled: Boolean = false
            override val isDatabaseIntegrityOk: Boolean = true
            override val attachedDbs: List<Pair<String, String>>? = null
            override fun setMaximumSize(numBytes: Long): Long = numBytes
            override fun needUpgrade(newVersion: Int): Boolean = newVersion > 1
            override fun setLocale(locale: Locale) {}
            override fun setMaxSqlCacheSize(cacheSize: Int) {}
            override fun setForeignKeyConstraintsEnabled(enabled: Boolean) {}
            override fun enableWriteAheadLogging(): Boolean = false
            override fun disableWriteAheadLogging() {}
            override fun beginTransaction() {}
            override fun beginTransactionNonExclusive() {}
            override fun beginTransactionWithListener(transactionListener: android.database.sqlite.SQLiteTransactionListener) {}
            override fun beginTransactionWithListenerNonExclusive(transactionListener: android.database.sqlite.SQLiteTransactionListener) {}
            override fun endTransaction() {}
            override fun setTransactionSuccessful() {}
            override fun inTransaction(): Boolean = false
            override val isDbLockedByCurrentThread: Boolean = false
            override fun yieldIfContendedSafely(): Boolean = false
            override fun yieldIfContendedSafely(sleepAfterYieldDelayMillis: Long): Boolean = false
            override fun compileStatement(sql: String): SupportSQLiteStatement = throw UnsupportedOperationException()
            override fun query(query: String): Cursor = throw UnsupportedOperationException()
            override fun query(query: String, bindArgs: Array<out Any?>): Cursor = throw UnsupportedOperationException()
            override fun query(query: SupportSQLiteQuery): Cursor = throw UnsupportedOperationException()
            override fun query(query: SupportSQLiteQuery, cancellationSignal: CancellationSignal?): Cursor =
                throw UnsupportedOperationException()
            override fun insert(table: String, conflictAlgorithm: Int, values: ContentValues): Long = 0L
            override fun delete(table: String, whereClause: String?, whereArgs: Array<out Any?>?): Int = 0
            override fun update(
                table: String,
                conflictAlgorithm: Int,
                values: ContentValues,
                whereClause: String?,
                whereArgs: Array<out Any?>?
            ): Int = 0
            override fun execSQL(sql: String) {
                executedSql.add(sql)
            }
            override fun execSQL(sql: String, bindArgs: Array<out Any?>) {
                executedSql.add(sql)
            }
            override fun close() {}
        }

        AppDatabase.MIGRATION_1_2.migrate(recordingDb)
        // Verify idempotency on second run
        AppDatabase.MIGRATION_1_2.migrate(recordingDb)

        assertEquals(1, AppDatabase.MIGRATION_1_2.startVersion)
        assertEquals(2, AppDatabase.MIGRATION_1_2.endVersion)
        assertEquals(2, executedSql.size)

        val ddl = executedSql.first()
        assertTrue(ddl.contains("CREATE TABLE IF NOT EXISTS `daily_scores`"))
        assertTrue(ddl.contains("`dateIso` TEXT NOT NULL"))
        assertTrue(ddl.contains("`score` INTEGER NOT NULL"))
        assertTrue(ddl.contains("`streakPoints` INTEGER NOT NULL"))
        assertTrue(ddl.contains("`journalPoints` INTEGER NOT NULL"))
        assertTrue(ddl.contains("`goalPoints` INTEGER NOT NULL"))
        assertTrue(ddl.contains("`updatedAtMillis` INTEGER NOT NULL"))
        assertTrue(ddl.contains("PRIMARY KEY(`dateIso`)"))
        assertFalse(ddl.uppercase(Locale.US).contains("DROP TABLE"))
    }

    @Test
    fun backupExport_omitsUnrecoverableEntriesNonDestructivelyAndTracksCount() = runTest {
        val currentCrypto = JournalCryptoManager(InMemoryAesKeyProvider())
        val lostKeyCrypto = JournalCryptoManager(InMemoryAesKeyProvider())

        val readableEntry = JournalEntryEntity(
            id = 1L,
            title = currentCrypto.encrypt("Readable Entry"),
            content = currentCrypto.encrypt("Still intact with current key"),
            category = "Victory",
            mood = "Focused",
            streakDaysAtTime = 10,
            createdAtMillis = 1_700_010_000_000L
        )
        val unrecoverableEntry = JournalEntryEntity(
            id = 2L,
            title = lostKeyCrypto.encrypt("Lost Key Entry"),
            content = lostKeyCrypto.encrypt("Bound to wiped Keystore"),
            category = "Note",
            mood = "Tested",
            streakDaysAtTime = 2,
            createdAtMillis = 1_700_005_000_000L
        )

        val journalDao = FakeJournalDao(listOf(readableEntry, unrecoverableEntry))
        val repo = buildTransactionalRepository(
            FakeSettingsStore(UserSettings(streakStartTimestampMillis = 1_700_000_000_000L)),
            FakeStreakDao(),
            journalDao,
            FakeGoalDao(),
            FakeDailyScoreDao(),
            currentCrypto
        )

        assertEquals(1, repo.unrecoverableJournalCount.first())
        val displayedEntries = repo.journalEntries.first()
        assertEquals(2, displayedEntries.size)
        assertEquals("[Encrypted — Keystore Key Unavailable]", displayedEntries[1].title)

        // Original raw encrypted row in Room stays untouched (never discarded)
        assertEquals(unrecoverableEntry.title, journalDao.getAllEntriesSnapshot()[1].title)

        val exportDetails = repo.exportBackupDetails()
        assertEquals(1, exportDetails.exportedJournalCount)
        assertEquals(1, exportDetails.unrecoverableJournalCount)
        assertTrue(exportDetails.json.contains("Readable Entry"))
        assertFalse(exportDetails.json.contains("Keystore Key Unavailable"))

        // Attempting to update an unrecoverable entry must NOT overwrite stored ciphertext
        val overwriteAttempt = repo.updateJournalEntry(displayedEntries[1].copy(title = "Overwritten", content = "Lost"))
        assertFalse(overwriteAttempt)
        assertEquals(unrecoverableEntry.title, journalDao.getAllEntriesSnapshot()[1].title)
    }

    @Test
    fun backupImport_rejectsForeignEncryptedJournalPayloadAndPreservesExistingData() = runTest {
        val deviceCrypto = JournalCryptoManager(InMemoryAesKeyProvider())
        val foreignCrypto = JournalCryptoManager(InMemoryAesKeyProvider())

        val existingEntry = JournalEntryEntity(
            id = 1L,
            title = deviceCrypto.encrypt("Local Safe Entry"),
            content = deviceCrypto.encrypt("Should stay untouched"),
            category = "Note",
            mood = "Calm",
            streakDaysAtTime = 6,
            createdAtMillis = 1_700_010_000_000L
        )
        val repo = buildTransactionalRepository(
            FakeSettingsStore(UserSettings(streakStartTimestampMillis = 1_700_000_000_000L, customQuote = "Hold Fast")),
            FakeStreakDao(),
            FakeJournalDao(listOf(existingEntry)),
            FakeGoalDao(),
            FakeDailyScoreDao(),
            deviceCrypto
        )

        val foreignCipher = foreignCrypto.encrypt("Secret from old install")
        val foreignPayloadJson = """
            {
              "app": "IronWillNoRelapse",
              "version": 2,
              "settings": { "streakStartTimestampMillis": 1700000000000 },
              "journalEntries": [
                {
                  "title": "$foreignCipher",
                  "content": "Plain body",
                  "category": "Note",
                  "mood": "Focused",
                  "streakDaysAtTime": 1,
                  "createdAtMillis": 1700000000000
                }
              ]
            }
        """.trimIndent()

        val result = repo.importBackupJson(foreignPayloadJson)
        assertTrue(result.isFailure)
        assertTrue(result.exceptionOrNull()?.message?.contains("Keystore", ignoreCase = true) == true)
        assertEquals("Hold Fast", repo.userSettings.first().customQuote)
        assertEquals("Local Safe Entry", repo.journalEntries.first().single().title)
    }

    @Test
    fun backupValidator_handlesWholeScientificNumbersRejectsFractionsAndReturnsSummary() = runTest {
        val crypto = JournalCryptoManager(InMemoryAesKeyProvider())
        val repo = buildTransactionalRepository(
            FakeSettingsStore(UserSettings(streakStartTimestampMillis = 1_700_000_000_000L)),
            FakeStreakDao(),
            FakeJournalDao(),
            FakeGoalDao(),
            FakeDailyScoreDao(),
            crypto
        )

        val scientificJson = """
            {
              "app": "IronWillNoRelapse",
              "version": 2,
              "settings": {
                "streakStartTimestampMillis": 1.7E12,
                "activeGoalDays": 30
              },
              "streakHistory": [
                {
                  "startTimestampMillis": 1699000000000,
                  "endTimestampMillis": 1699500000000,
                  "durationMillis": 500000000,
                  "peakLevelName": "Initiate",
                  "reasonNote": "Reset"
                }
              ],
              "journalEntries": [
                {
                  "title": "Restored Note",
                  "content": "Valid body",
                  "category": "Note",
                  "mood": "Focused",
                  "streakDaysAtTime": 2,
                  "createdAtMillis": 1.7E12
                }
              ],
              "goals": [
                {
                  "targetDays": 30,
                  "title": "30-Day Habit Forge",
                  "description": "Stay steady",
                  "isCustom": false,
                  "isCompleted": false,
                  "completedAtMillis": null
                }
              ],
              "dailyScores": []
            }
        """.trimIndent()

        val ok = repo.importBackupJson(scientificJson)
        assertTrue(ok.isSuccess)
        val summary = ok.getOrThrow()
        assertEquals(1, summary.streakCount)
        assertEquals(1, summary.journalCount)
        assertEquals(1, summary.goalCount)
        assertEquals(0, summary.dailyScoreCount)
        assertEquals(1_700_000_000_000L, repo.userSettings.first().streakStartTimestampMillis)

        val fractionalJson = """
            {
              "app": "IronWillNoRelapse",
              "version": 2,
              "settings": {
                "streakStartTimestampMillis": 1700000000000,
                "activeGoalDays": 30.5
              }
            }
        """.trimIndent()
        val bad = repo.importBackupJson(fractionalJson)
        assertTrue(bad.isFailure)
        assertEquals("Restored Note", repo.journalEntries.first().single().title)
    }

    @Test
    fun roomMigration2To3_createsMyWhyTableWithoutDroppingExistingTables() {
        val executedSql = mutableListOf<String>()
        val recordingDb = object : SupportSQLiteDatabase {
            override var version: Int = 2
            override val maximumSize: Long = 0L
            override var pageSize: Long = 4096L
            override val isReadOnly: Boolean = false
            override val isOpen: Boolean = true
            override val path: String? = null
            override val isWriteAheadLoggingEnabled: Boolean = false
            override val isDatabaseIntegrityOk: Boolean = true
            override val attachedDbs: List<Pair<String, String>>? = null
            override fun setMaximumSize(numBytes: Long): Long = numBytes
            override fun needUpgrade(newVersion: Int): Boolean = newVersion > 2
            override fun setLocale(locale: Locale) {}
            override fun setMaxSqlCacheSize(cacheSize: Int) {}
            override fun setForeignKeyConstraintsEnabled(enabled: Boolean) {}
            override fun enableWriteAheadLogging(): Boolean = false
            override fun disableWriteAheadLogging() {}
            override fun beginTransaction() {}
            override fun beginTransactionNonExclusive() {}
            override fun beginTransactionWithListener(transactionListener: android.database.sqlite.SQLiteTransactionListener) {}
            override fun beginTransactionWithListenerNonExclusive(transactionListener: android.database.sqlite.SQLiteTransactionListener) {}
            override fun endTransaction() {}
            override fun setTransactionSuccessful() {}
            override fun inTransaction(): Boolean = false
            override val isDbLockedByCurrentThread: Boolean = false
            override fun yieldIfContendedSafely(): Boolean = false
            override fun yieldIfContendedSafely(sleepAfterYieldDelayMillis: Long): Boolean = false
            override fun compileStatement(sql: String): SupportSQLiteStatement = throw UnsupportedOperationException()
            override fun query(query: String): Cursor = throw UnsupportedOperationException()
            override fun query(query: String, bindArgs: Array<out Any?>): Cursor = throw UnsupportedOperationException()
            override fun query(query: SupportSQLiteQuery): Cursor = throw UnsupportedOperationException()
            override fun query(query: SupportSQLiteQuery, cancellationSignal: CancellationSignal?): Cursor =
                throw UnsupportedOperationException()
            override fun insert(table: String, conflictAlgorithm: Int, values: ContentValues): Long = 0L
            override fun delete(table: String, whereClause: String?, whereArgs: Array<out Any?>?): Int = 0
            override fun update(
                table: String,
                conflictAlgorithm: Int,
                values: ContentValues,
                whereClause: String?,
                whereArgs: Array<out Any?>?
            ): Int = 0
            override fun execSQL(sql: String) {
                executedSql.add(sql)
            }
            override fun execSQL(sql: String, bindArgs: Array<out Any?>) {
                executedSql.add(sql)
            }
            override fun close() {}
        }

        AppDatabase.MIGRATION_2_3.migrate(recordingDb)
        AppDatabase.MIGRATION_2_3.migrate(recordingDb)

        assertEquals(2, AppDatabase.MIGRATION_2_3.startVersion)
        assertEquals(3, AppDatabase.MIGRATION_2_3.endVersion)
        assertEquals(2, executedSql.size)

        val ddl = executedSql.first()
        assertTrue(ddl.contains("CREATE TABLE IF NOT EXISTS `my_why_reasons`"))
        assertTrue(ddl.contains("`text` TEXT NOT NULL"))
        assertTrue(ddl.contains("`emoji` TEXT NOT NULL"))
        assertTrue(ddl.contains("`sortOrder` INTEGER NOT NULL"))
        assertTrue(ddl.contains("`createdAtMillis` INTEGER NOT NULL"))
        assertFalse(ddl.uppercase(Locale.US).contains("DROP TABLE"))
    }

    @Test
    fun backupImport_acceptsLegacyV1AndV2PayloadsCleanly() = runTest {
        val crypto = JournalCryptoManager(InMemoryAesKeyProvider())
        val repo = buildTransactionalRepository(
            FakeSettingsStore(UserSettings(streakStartTimestampMillis = 1_700_000_000_000L)),
            FakeStreakDao(),
            FakeJournalDao(),
            FakeGoalDao(),
            FakeDailyScoreDao(),
            crypto
        )

        val legacyV1Json = """
            {
              "app": "IronWillNoRelapse",
              "version": 1,
              "settings": {
                "streakStartTimestampMillis": 1699000000000,
                "bestStreakMillis": 86400000,
                "customQuote": "Legacy Quote"
              },
              "journalEntries": [
                {
                  "title": "Old V1 Note",
                  "content": "Imported from v1 backup",
                  "category": "Note",
                  "mood": "Calm",
                  "streakDaysAtTime": 1,
                  "createdAtMillis": 1699050000000
                }
              ]
            }
        """.trimIndent()

        val v1Result = repo.importBackupJson(legacyV1Json)
        assertTrue(v1Result.isSuccess)
        assertEquals(0, v1Result.getOrThrow().myWhyCount)
        assertEquals("Legacy Quote", repo.userSettings.first().customQuote)
        assertEquals(UserSettings.DEFAULT_SOS_ACTIONS, repo.userSettings.first().sosActions)
        assertFalse(repo.userSettings.first().reduceMotion)
        assertTrue(repo.myWhyReasons.first().isEmpty())
        assertEquals("Old V1 Note", repo.journalEntries.first().single().title)
    }

    @Test
    fun prepareBackupPreview_validatesAndRejectsWithoutMutatingExistingState() = runTest {
        val crypto = JournalCryptoManager(InMemoryAesKeyProvider())
        val foreignCrypto = JournalCryptoManager(InMemoryAesKeyProvider())
        val repo = buildTransactionalRepository(
            FakeSettingsStore(UserSettings(streakStartTimestampMillis = 1_700_000_000_000L, customQuote = "Untouched")),
            FakeStreakDao(),
            FakeJournalDao(listOf(JournalEntryEntity(1L, crypto.encrypt("Original"), crypto.encrypt("Body"), "Note", "Calm", 2, 1_700_000_000_000L))),
            FakeGoalDao(),
            FakeDailyScoreDao(),
            crypto
        )

        val validBackup = """
            {
              "app": "IronWillNoRelapse",
              "version": 2,
              "settings": { "streakStartTimestampMillis": 1700000000000 },
              "streakHistory": [
                { "startTimestampMillis": 1699000000000, "endTimestampMillis": 1699100000000, "durationMillis": 100000000, "peakLevelName": "Initiate" }
              ],
              "journalEntries": [
                { "title": "Preview A", "content": "Body A", "category": "Note", "mood": "Calm", "streakDaysAtTime": 1, "createdAtMillis": 1700000000000 },
                { "title": "Preview B", "content": "Body B", "category": "Victory", "mood": "Strong", "streakDaysAtTime": 2, "createdAtMillis": 1700005000000 }
              ],
              "goals": [],
              "dailyScores": []
            }
        """.trimIndent()

        val previewOk = repo.prepareBackupPreview(validBackup)
        assertTrue(previewOk.isSuccess)
        assertEquals(1, previewOk.getOrThrow().streakCount)
        assertEquals(2, previewOk.getOrThrow().journalCount)
        // Must NOT have mutated existing repository state
        assertEquals("Original", repo.journalEntries.first().single().title)
        assertEquals("Untouched", repo.userSettings.first().customQuote)

        val foreignCipher = foreignCrypto.encrypt("Cannot read")
        val badForeign = validBackup.replace("Preview A", foreignCipher)
        assertTrue(repo.prepareBackupPreview(badForeign).isFailure)
        assertTrue(repo.prepareBackupPreview("{broken").isFailure)
    }

    @Test
    fun updateStreakStartDate_clampsFutureDatesAndRecalculatesStoredDailyScores() = runTest {
        val zone = java.time.ZoneId.systemDefault()
        val today = java.time.LocalDate.now(zone)
        val threeDaysAgo = today.minusDays(3)
        val crypto = JournalCryptoManager(InMemoryAesKeyProvider())

        val scoreDao = FakeDailyScoreDao(
            listOf(
                DailyScoreEntity(
                    dateIso = threeDaysAgo.toString(),
                    score = 99,
                    streakPoints = 50,
                    journalPoints = 25,
                    goalPoints = 24,
                    updatedAtMillis = 1_700_000_000_000L
                )
            )
        )
        val repo = buildTransactionalRepository(
            FakeSettingsStore(UserSettings(streakStartTimestampMillis = 1_700_000_000_000L, activeGoalDays = 30)),
            FakeStreakDao(),
            FakeJournalDao(),
            FakeGoalDao(),
            scoreDao,
            crypto
        )

        // Future date must be clamped to <= System.currentTimeMillis()
        val futureMillis = System.currentTimeMillis() + 86_400_000L * 10
        repo.updateStreakStartDate(futureMillis)
        assertTrue(repo.userSettings.first().streakStartTimestampMillis <= System.currentTimeMillis())

        // With streak start now (today), threeDaysAgo had no active streak/journal -> recalculated score drops to 0
        val recalculated = scoreDao.getAllScoresSnapshot().single()
        assertEquals(threeDaysAgo.toString(), recalculated.dateIso)
        assertEquals(0, recalculated.score)
        assertEquals(0, recalculated.streakPoints)
    }
}
