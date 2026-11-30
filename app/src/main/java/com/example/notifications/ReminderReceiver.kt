package com.example.notifications

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.example.data.preferences.UserPreferencesRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val appContext = context.applicationContext
        NotificationHelper.showDailyReminder(appContext)
        val pendingResult = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                runCatching {
                    val settings = UserPreferencesRepository(appContext).getSnapshot()
                    if (settings.reminderEnabled) {
                        // Advance baseline slightly so firing slightly early/at exact minute schedules tomorrow.
                        NotificationHelper.scheduleDailyReminder(
                            context = appContext,
                            enabled = true,
                            hour = settings.reminderHour,
                            minute = settings.reminderMinute,
                            nowMillis = System.currentTimeMillis() + 60_000L
                        )
                    }
                }
            } finally {
                pendingResult?.finish()
            }
        }
    }
}
