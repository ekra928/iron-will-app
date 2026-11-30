package com.example.notifications

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.domain.DisciplineCatalog
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId

object NotificationHelper {

    const val CHANNEL_REMINDERS = "iron_will_reminders"
    const val CHANNEL_MILESTONES = "iron_will_milestones"
    private const val REMINDER_REQUEST_CODE = 4001
    private const val DAILY_REMINDER_NOTIF_ID = 4100

    fun createChannels(context: Context) {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val reminderChannel = NotificationChannel(
            CHANNEL_REMINDERS,
            context.getString(R.string.notification_channel_reminders),
            NotificationManager.IMPORTANCE_DEFAULT
        ).apply {
            description = "Daily motivational check-in reminders."
        }

        val milestoneChannel = NotificationChannel(
            CHANNEL_MILESTONES,
            context.getString(R.string.notification_channel_milestones),
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "Notifications when you unlock achievements or reach goals."
        }

        manager.createNotificationChannel(reminderChannel)
        manager.createNotificationChannel(milestoneChannel)
    }

    fun hasNotificationPermission(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    fun showDailyReminder(context: Context) {
        if (!hasNotificationPermission(context)) return
        createChannels(context)

        val tapIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingTap = PendingIntent.getActivity(
            context,
            0,
            tapIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val quote = DisciplineCatalog.dailyQuoteForToday()
        val notification = NotificationCompat.Builder(context, CHANNEL_REMINDERS)
            .setSmallIcon(R.drawable.ic_notification_flame)
            .setContentTitle("Hold The Line • Iron Will")
            .setContentText(quote)
            .setStyle(NotificationCompat.BigTextStyle().bigText(quote))
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setContentIntent(pendingTap)
            .setAutoCancel(true)
            .build()

        try {
            NotificationManagerCompat.from(context).notify(DAILY_REMINDER_NOTIF_ID, notification)
        } catch (_: SecurityException) {
            // Ignored if notification permission was revoked concurrently
        }
    }

    fun showMilestoneNotification(
        context: Context,
        title: String,
        body: String,
        notificationId: Int
    ) {
        if (!hasNotificationPermission(context)) return
        createChannels(context)

        val tapIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingTap = PendingIntent.getActivity(
            context,
            notificationId,
            tapIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, CHANNEL_MILESTONES)
            .setSmallIcon(R.drawable.ic_notification_flame)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setContentIntent(pendingTap)
            .setAutoCancel(true)
            .build()

        try {
            NotificationManagerCompat.from(context).notify(notificationId, notification)
        } catch (_: SecurityException) {
            // Ignored if notification permission was revoked concurrently
        }
    }

    fun computeNextReminderTriggerMillis(
        hour: Int,
        minute: Int,
        nowMillis: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault()
    ): Long {
        val safeHour = hour.coerceIn(0, 23)
        val safeMinute = minute.coerceIn(0, 59)
        val nowZoned = Instant.ofEpochMilli(nowMillis).atZone(zoneId)
        val todayCandidate = LocalDateTime.of(
            nowZoned.toLocalDate(),
            java.time.LocalTime.of(safeHour, safeMinute)
        ).atZone(zoneId)
        val target = if (todayCandidate.toInstant().toEpochMilli() > nowMillis) {
            todayCandidate
        } else {
            LocalDateTime.of(
                nowZoned.toLocalDate().plusDays(1),
                java.time.LocalTime.of(safeHour, safeMinute)
            ).atZone(zoneId)
        }
        return target.toInstant().toEpochMilli()
    }

    fun scheduleDailyReminder(
        context: Context,
        enabled: Boolean,
        hour: Int,
        minute: Int,
        nowMillis: Long = System.currentTimeMillis()
    ) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val intent = Intent(context, ReminderReceiver::class.java)
        val pendingIntent = PendingIntent.getBroadcast(
            context,
            REMINDER_REQUEST_CODE,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        alarmManager.cancel(pendingIntent)

        if (!enabled) return

        val triggerAtMillis = computeNextReminderTriggerMillis(
            hour = hour,
            minute = minute,
            nowMillis = nowMillis,
            zoneId = ZoneId.systemDefault()
        )

        alarmManager.setAndAllowWhileIdle(
            AlarmManager.RTC_WAKEUP,
            triggerAtMillis,
            pendingIntent
        )
    }
}
