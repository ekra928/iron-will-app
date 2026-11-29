package com.example

import android.app.AlarmManager
import android.content.Context
import android.content.Intent
import androidx.room.Room
import androidx.room.withTransaction
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.AppDatabase
import com.example.data.local.JournalEntryEntity
import com.example.data.preferences.UserPreferencesRepository
import com.example.data.repository.IronWillRepository
import com.example.notifications.BootCompletedReceiver
import com.example.notifications.NotificationHelper
import com.example.security.JournalCryptoManager
import com.example.security.JournalLockManager
import com.example.security.KeyStoreKeyProvider
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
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
}
