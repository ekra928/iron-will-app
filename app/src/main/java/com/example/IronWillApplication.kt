package com.example

import android.app.Application
import androidx.room.withTransaction
import com.example.data.local.AppDatabase
import com.example.data.preferences.UserPreferencesRepository
import com.example.data.repository.IronWillRepository
import com.example.notifications.NotificationHelper
import com.example.security.JournalCryptoManager

class IronWillApplication : Application() {

    val database: AppDatabase by lazy { AppDatabase.getInstance(this) }
    val preferencesRepository: UserPreferencesRepository by lazy { UserPreferencesRepository(this) }
    val journalCryptoManager: JournalCryptoManager by lazy { JournalCryptoManager() }
    val repository: IronWillRepository by lazy {
        IronWillRepository(
            streakRecordDao = database.streakRecordDao(),
            journalDao = database.journalDao(),
            goalDao = database.goalDao(),
            dailyScoreDao = database.dailyScoreDao(),
            myWhyDao = database.myWhyDao(),
            preferences = preferencesRepository,
            journalCrypto = journalCryptoManager,
            runInTransaction = { block -> database.withTransaction { block() } }
        )
    }

    override fun onCreate() {
        super.onCreate()
        NotificationHelper.createChannels(this)
    }
}
