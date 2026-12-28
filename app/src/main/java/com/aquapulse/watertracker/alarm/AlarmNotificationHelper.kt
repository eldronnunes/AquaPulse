package com.aquapulse.watertracker.alarm

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.aquapulse.watertracker.MainActivity
import com.aquapulse.watertracker.R
import com.aquapulse.watertracker.data.HydrationCalculator
import com.aquapulse.watertracker.data.repository.HydrationRepository

object AlarmNotificationHelper {
    const val CHANNEL_REMINDERS = "aquapulse_reminders"
    const val CHANNEL_ALARMS = "aquapulse_alarms"

    const val NOTIFICATION_ID_REMINDER = 4100
    const val NOTIFICATION_ID_ALARM = 4200

    fun createNotificationChannels(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

        val reminderChannel = NotificationChannel(
            CHANNEL_REMINDERS,
            context.getString(R.string.channel_reminders_name),
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = context.getString(R.string.channel_reminders_desc)
            enableVibration(true)
            vibrationPattern = longArrayOf(0, 220, 140, 220)
            setSound(
                RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION),
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_NOTIFICATION_EVENT)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()
            )
        }

        val alarmChannel = NotificationChannel(
            CHANNEL_ALARMS,
            context.getString(R.string.channel_alarms_name),
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = context.getString(R.string.channel_alarms_desc)
            enableVibration(true)
            vibrationPattern = longArrayOf(0, 500, 250, 500, 250, 500)
            lockscreenVisibility = NotificationCompat.VISIBILITY_PUBLIC
            setBypassDnd(false)
            setSound(
                RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM),
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ALARM)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()
            )
        }

        manager.createNotificationChannel(reminderChannel)
        manager.createNotificationChannel(alarmChannel)
    }

    fun showHydrationNotification(
        context: Context,
        title: String,
        suggestedMl: Int,
        isAlarm: Boolean,
        soundEnabled: Boolean,
        vibrationEnabled: Boolean,
        fullScreenAlarm: Boolean
    ) {
        createNotificationChannels(context)
        val repo = HydrationRepository.getInstance(context)
        val unit = repo.getUnit()
        val formattedMl = HydrationCalculator.formatVolume(suggestedMl, unit)
        val todayTotal = repo.getTodayLogs().sumOf { it.effectiveMl }
        val goal = repo.getDailyGoalMl()
        val remaining = (goal - todayTotal).coerceAtLeast(0)

        val body = if (remaining > 0) {
            "Drink $formattedMl now • ${HydrationCalculator.formatVolume(remaining, unit)} left today"
        } else {
            "Goal reached! Have $formattedMl to stay refreshed"
        }

        val notificationId = if (isAlarm) NOTIFICATION_ID_ALARM else NOTIFICATION_ID_REMINDER
        val channelId = if (isAlarm) CHANNEL_ALARMS else CHANNEL_REMINDERS

        val openAppIntent = PendingIntent.getActivity(
            context,
            notificationId,
            Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val logIntent = PendingIntent.getBroadcast(
            context,
            notificationId + 1,
            Intent(context, NotificationActionReceiver::class.java).apply {
                action = NotificationActionReceiver.ACTION_LOG_WATER
                putExtra(NotificationActionReceiver.EXTRA_NOTIFICATION_ID, notificationId)
                putExtra(NotificationActionReceiver.EXTRA_AMOUNT_ML, suggestedMl)
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val snoozeIntent = PendingIntent.getBroadcast(
            context,
            notificationId + 2,
            Intent(context, NotificationActionReceiver::class.java).apply {
                action = NotificationActionReceiver.ACTION_SNOOZE
                putExtra(NotificationActionReceiver.EXTRA_NOTIFICATION_ID, notificationId)
                putExtra(AlarmScheduler.EXTRA_ALARM_LABEL, title)
                putExtra(AlarmScheduler.EXTRA_SUGGESTED_ML, suggestedMl)
                putExtra(AlarmScheduler.EXTRA_FULL_SCREEN, fullScreenAlarm)
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val dismissIntent = PendingIntent.getBroadcast(
            context,
            notificationId + 3,
            Intent(context, NotificationActionReceiver::class.java).apply {
                action = NotificationActionReceiver.ACTION_DISMISS
                putExtra(NotificationActionReceiver.EXTRA_NOTIFICATION_ID, notificationId)
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val builder = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(R.drawable.ic_water_drop)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(if (isAlarm) NotificationCompat.CATEGORY_ALARM else NotificationCompat.CATEGORY_REMINDER)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setAutoCancel(true)
            .setContentIntent(openAppIntent)
            .addAction(R.drawable.ic_water_drop, "Log $formattedMl", logIntent)
            .addAction(0, "Snooze 10m", snoozeIntent)
            .addAction(0, "Dismiss", dismissIntent)

        if (!soundEnabled) {
            builder.setSilent(true)
        }
        if (!vibrationEnabled) {
            builder.setVibrate(longArrayOf(0))
        }

        if (fullScreenAlarm) {
            val fullScreenIntent = Intent(context, AlarmAlertActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                putExtra(AlarmScheduler.EXTRA_ALARM_LABEL, title)
                putExtra(AlarmScheduler.EXTRA_SUGGESTED_ML, suggestedMl)
                putExtra(NotificationActionReceiver.EXTRA_NOTIFICATION_ID, notificationId)
            }
            val fullScreenPi = PendingIntent.getActivity(
                context,
                notificationId + 10,
                fullScreenIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            builder.setFullScreenIntent(fullScreenPi, true)
        }

        try {
            NotificationManagerCompat.from(context).notify(notificationId, builder.build())
        } catch (_: SecurityException) {
            // POST_NOTIFICATIONS permission not granted on Android 13+
        }
    }

    fun cancelNotification(context: Context, notificationId: Int) {
        NotificationManagerCompat.from(context).cancel(notificationId)
    }
}
