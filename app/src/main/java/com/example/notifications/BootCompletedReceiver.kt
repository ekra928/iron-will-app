package com.example.notifications

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.example.data.preferences.UserPreferencesRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class BootCompletedReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        if (intent?.action != Intent.ACTION_BOOT_COMPLETED) return
        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val prefs = UserPreferencesRepository(context.applicationContext)
                val settings = prefs.getSnapshot()
                if (settings.reminderEnabled) {
                    NotificationHelper.scheduleDailyReminder(
                        context = context.applicationContext,
                        enabled = true,
                        hour = settings.reminderHour,
                        minute = settings.reminderMinute
                    )
                }
            } finally {
                pendingResult.finish()
            }
        }
    }
}
