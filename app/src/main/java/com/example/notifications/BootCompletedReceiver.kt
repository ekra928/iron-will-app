package com.example.notifications

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.example.data.preferences.UserPreferencesRepository
import com.example.widget.IronWillWidgetProvider
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class BootCompletedReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action
        if (action != Intent.ACTION_BOOT_COMPLETED && action != Intent.ACTION_MY_PACKAGE_REPLACED) {
            return
        }
        val appContext = context.applicationContext
        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                NotificationHelper.createChannels(appContext)
                val prefs = UserPreferencesRepository(appContext)
                val settings = prefs.getSnapshot()
                if (settings.reminderEnabled) {
                    NotificationHelper.scheduleDailyReminder(
                        context = appContext,
                        enabled = true,
                        hour = settings.reminderHour,
                        minute = settings.reminderMinute
                    )
                }
                IronWillWidgetProvider.updateAllWidgets(appContext)
            } finally {
                pendingResult.finish()
            }
        }
    }
}
