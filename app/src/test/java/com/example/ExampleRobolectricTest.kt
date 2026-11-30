package com.example

import android.app.AlarmManager
import android.app.Application
import android.content.Context
import android.content.Intent
import androidx.lifecycle.ViewModelStore
import androidx.room.Room
import androidx.room.withTransaction
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.AppDatabase
import com.example.data.local.JournalEntryEntity
import com.example.data.preferences.UserPreferencesRepository
import com.example.data.repository.IronWillRepository
import com.example.notifications.BootCompletedReceiver
import com.example.notifications.NotificationHelper
import com.example.notifications.ReminderReceiver
import com.example.security.JournalCryptoManager
import com.example.security.JournalLockManager
import com.example.security.KeyStoreKeyProvider
import com.example.ui.IronWillViewModel
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

    @Test
    fun `read app name string from context`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val appName = context.getString(R.string.app_name)
        assertEquals("Iron Will", appName)
    }

    @Test
    fun `notification helper schedules and cancels daily reminder alarm`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val shadowAlarm = shadowOf(alarmManager)

        NotificationHelper.scheduleDailyReminder(context, enabled = true, hour = 21, minute = 30)
        assertNotNull(shadowAlarm.peekNextScheduledAlarm())

        NotificationHelper.scheduleDailyReminder(context, enabled = false, hour = 21, minute = 30)
        assertNull(shadowAlarm.peekNextScheduledAlarm())
    }

    @Test
    fun `boot and timezone receiver restores scheduled reminder from datastore`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val prefs = UserPreferencesRepository(context)
        prefs.setReminder(enabled = true, hour = 7, minute = 45)

        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val shadowAlarm = shadowOf(alarmManager)
        NotificationHelper.scheduleDailyReminder(context, enabled = false, hour = 7, minute = 45)
        assertNull(shadowAlarm.peekNextScheduledAlarm())

        val receiver = BootCompletedReceiver()
        receiver.onReceive(context, Intent(Intent.ACTION_TIMEZONE_CHANGED))
        val deadline = System.currentTimeMillis() + 3000L
        while (shadowAlarm.peekNextScheduledAlarm() == null && System.currentTimeMillis() < deadline) {
            Thread.sleep(50L)
        }
        assertNotNull(shadowAlarm.peekNextScheduledAlarm())
    }

    @Test
    fun `device lock reports available by default on sdk 36 and fails cleanly on non-activity context`() {
        val appContext = ApplicationProvider.getApplicationContext<Context>()
        assertTrue(JournalLockManager.isDeviceLockAvailable(appContext))

        var errorReported: String? = null
        val signal = JournalLockManager.showDeviceLockPrompt(
            context = appContext,
            title = "Unlock",
            subtitle = "Test",
            onSuccess = {},
            onCanceledOrUnavailable = { errorReported = it }
        )
        assertNull(signal)
        assertNotNull(errorReported)
    }

    @Test
    fun `room in-memory database executes transactional backup restore and preserves existing rows on invalid payload`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        try {
            val prefs = UserPreferencesRepository(context)
            val key = KeyGenerator.getInstance("AES").apply { init(256) }.generateKey()
            val crypto = JournalCryptoManager(object : KeyStoreKeyProvider {
                override fun getOrCreateKey(): SecretKey = key
            })
            val repo = IronWillRepository(
                streakRecordDao = db.streakRecordDao(),
                journalDao = db.journalDao(),
                goalDao = db.goalDao(),
                dailyScoreDao = db.dailyScoreDao(),
                myWhyDao = db.myWhyDao(),
                preferences = prefs,
                journalCrypto = crypto,
                runInTransaction = { block -> db.withTransaction { block() } }
            )
            repo.initializeDefaults()
            repo.addJournalEntry("SQLite Entry", "Stored in real Room table", "Victory", "Focused", 3)

            val raw: List<JournalEntryEntity> = db.journalDao().getAllEntriesSnapshot()
            assertEquals(1, raw.size)
            assertTrue(crypto.isEncrypted(raw.single().title))
            assertEquals("SQLite Entry", repo.journalEntries.first().single().title)

            val badImport = repo.importBackupJson("""{"app":"WrongApp"}""")
            assertTrue(badImport.isFailure)
            assertEquals("SQLite Entry", repo.journalEntries.first().single().title)
        } finally {
            db.close()
        }
    }

    @Test
    fun `reminder receiver reschedules next daily alarm when reminder is enabled`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val prefs = UserPreferencesRepository(context)
        prefs.setReminder(enabled = true, hour = 20, minute = 15)

        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val shadowAlarm = shadowOf(alarmManager)
        NotificationHelper.scheduleDailyReminder(context, enabled = false, hour = 20, minute = 15)
        assertNull(shadowAlarm.peekNextScheduledAlarm())

        ReminderReceiver().onReceive(context, Intent(context, ReminderReceiver::class.java))
        val deadline = System.currentTimeMillis() + 3000L
        while (shadowAlarm.peekNextScheduledAlarm() == null && System.currentTimeMillis() < deadline) {
            Thread.sleep(50L)
        }
        assertNotNull(shadowAlarm.peekNextScheduledAlarm())
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun `viewmodel exposes isolated liveTimerState and saves encrypted journal drafts`() = runBlocking {
        val dispatcher = UnconfinedTestDispatcher()
        Dispatchers.setMain(dispatcher)
        val app = ApplicationProvider.getApplicationContext<Application>()
        val db = Room.inMemoryDatabaseBuilder(app, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        val vmStore = ViewModelStore()
        try {
            val prefs = UserPreferencesRepository(app)
            val key = KeyGenerator.getInstance("AES").apply { init(256) }.generateKey()
            val crypto = JournalCryptoManager(object : KeyStoreKeyProvider {
                override fun getOrCreateKey(): SecretKey = key
            })
            val repo = IronWillRepository(
                streakRecordDao = db.streakRecordDao(),
                journalDao = db.journalDao(),
                goalDao = db.goalDao(),
                dailyScoreDao = db.dailyScoreDao(),
                myWhyDao = db.myWhyDao(),
                preferences = prefs,
                journalCrypto = crypto,
                runInTransaction = { block -> db.withTransaction { block() } }
            )
            val vm = IronWillViewModel(app, repo)
            vmStore.put("test_vm", vm)
            val uiJob = launch(dispatcher) { vm.uiState.collect {} }
            val timerJob = launch(dispatcher) { vm.liveTimerState.collect {} }

            withTimeout(10_000L) { vm.uiState.first { it.isReady } }
            val live = withTimeout(10_000L) { vm.liveTimerState.first() }
            assertEquals(30, live.activeGoalDays)

            vm.saveJournalDraft("Draft Headline", "Secret reflection body", "Reflection", "Calm")
            val loaded = withTimeout(10_000L) {
                var draft = vm.loadJournalDraft()
                while (draft == null) {
                    kotlinx.coroutines.delay(25L)
                    draft = vm.loadJournalDraft()
                }
                draft
            }
            assertEquals("Draft Headline", loaded.title)
            assertEquals("Secret reflection body", loaded.content)
            assertEquals("Reflection", loaded.category)
            assertEquals("Calm", loaded.mood)

            // Verify raw DataStore draft is AES-encrypted, not plaintext
            val rawStored = prefs.getJournalDraft()
            assertNotNull(rawStored)
            assertTrue(crypto.isEncrypted(rawStored!!.title))
            assertTrue(crypto.isEncrypted(rawStored.content))

            vm.clearJournalDraft()
            var cleared = vm.loadJournalDraft()
            val deadline = System.currentTimeMillis() + 3000L
            while (cleared != null && System.currentTimeMillis() < deadline) {
                kotlinx.coroutines.delay(25L)
                cleared = vm.loadJournalDraft()
            }
            assertNull(cleared)

            uiJob.cancel()
            timerJob.cancel()
        } finally {
            vmStore.clear()
            db.close()
            Dispatchers.resetMain()
        }
    }
}
