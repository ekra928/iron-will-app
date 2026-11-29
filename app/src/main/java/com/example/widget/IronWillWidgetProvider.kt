package com.example.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import com.example.MainActivity
import com.example.R
import com.example.data.preferences.UserPreferencesRepository
import com.example.domain.DisciplineCatalog
import com.example.domain.ElapsedStreakTime
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class IronWillWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        val pendingResult = goAsync()
        widgetScope.launch {
            try {
                runCatching {
                    val prefs = UserPreferencesRepository(context.applicationContext)
                    val settings = prefs.getSnapshot()
                    for (appWidgetId in appWidgetIds) {
                        val views = buildRemoteViews(context, settings)
                        appWidgetManager.updateAppWidget(appWidgetId, views)
                    }
                }
            } finally {
                pendingResult?.finish()
            }
        }
    }

    companion object {
        private val widgetScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

        fun updateAllWidgets(context: Context) {
            widgetScope.launch {
                runCatching { updateAllWidgetsNow(context) }
            }
        }

        suspend fun updateAllWidgetsNow(context: Context) {
            val appContext = context.applicationContext
            val manager = AppWidgetManager.getInstance(appContext)
            val component = ComponentName(appContext, IronWillWidgetProvider::class.java)
            val ids = manager.getAppWidgetIds(component)
            if (ids.isEmpty()) return

            val settings = UserPreferencesRepository(appContext).getSnapshot()
            val views = buildRemoteViews(appContext, settings)
            ids.forEach { id ->
                manager.updateAppWidget(id, views)
            }
        }

        private fun buildRemoteViews(
            context: Context,
            settings: com.example.data.preferences.UserSettings
        ): RemoteViews {
            val now = System.currentTimeMillis()
            val start = if (settings.streakStartTimestampMillis > 0L) {
                settings.streakStartTimestampMillis
            } else {
                now
            }
            val elapsed = ElapsedStreakTime.fromTimestamps(start, now)
            val level = DisciplineCatalog.currentLevelForDays(elapsed.days)
            val goalDays = settings.activeGoalDays.coerceAtLeast(1)
            val pct = ((elapsed.totalMillis.toDouble() / (goalDays * 86_400_000.0)) * 100.0)
                .toInt()
                .coerceIn(0, 100)

            val launchIntent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
            val pendingIntent = PendingIntent.getActivity(
                context,
                1001,
                launchIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            val dayWord = if (elapsed.days == 1L) "Day" else "Days"
            val quoteText = settings.customQuote.ifBlank { DisciplineCatalog.dailyQuoteForToday() }

            return RemoteViews(context.packageName, R.layout.widget_iron_will).apply {
                setOnClickPendingIntent(R.id.widget_root, pendingIntent)
                setTextViewText(R.id.widget_streak_days, "${elapsed.days} $dayWord")
                setTextViewText(R.id.widget_level, level.name)
                setTextViewText(R.id.widget_goal_text, "Goal ${goalDays}d • $pct%")
                setProgressBar(R.id.widget_goal_progress, 100, pct, false)
                setTextViewText(R.id.widget_quote, quoteText)
            }
        }
    }
}
