package com.example

import android.app.Application
import com.example.data.local.AppDatabase
import com.example.data.preferences.UserPreferencesRepository
import com.example.data.repository.IronWillRepository
import com.example.notifications.NotificationHelper

class IronWillApplication : Application() {

    val database: AppDatabase by lazy { AppDatabase.getInstance(this) }
    val preferencesRepository: UserPreferencesRepository by lazy { UserPreferencesRepository(this) }
    val repository: IronWillRepository by lazy {
        IronWillRepository(
            streakRecordDao = database.streakRecordDao(),
            journalDao = database.journalDao(),
            goalDao = database.goalDao(),
            dailyScoreDao = database.dailyScoreDao(),
            preferences = preferencesRepository
        )
    }

    override fun onCreate() {
        super.onCreate()
        NotificationHelper.createChannels(this)
    }
}
