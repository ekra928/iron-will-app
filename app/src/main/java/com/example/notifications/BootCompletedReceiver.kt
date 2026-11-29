package com.example.notifications

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.example.data.preferences.UserPreferencesRepository
import com.example.widget.IronWillWidgetProvider
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class BootCompletedReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        if (action !in SUPPORTED_ACTIONS) {
            return
        }
        val appContext = context.applicationContext
        val pendingResult = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                runCatching {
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
                    IronWillWidgetProvider.updateAllWidgetsNow(appContext)
                }
            } finally {
                pendingResult?.finish()
            }
        }
    }

    companion object {
        private val SUPPORTED_ACTIONS = setOf(
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_MY_PACKAGE_REPLACED,
            Intent.ACTION_TIMEZONE_CHANGED,
            Intent.ACTION_TIME_CHANGED
        )
    }
}
