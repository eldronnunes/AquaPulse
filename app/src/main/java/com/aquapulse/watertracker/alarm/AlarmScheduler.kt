package com.aquapulse.watertracker.alarm

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import com.aquapulse.watertracker.MainActivity
import com.aquapulse.watertracker.data.HydrationCalculator
import com.aquapulse.watertracker.data.model.HydrationAlarm
import com.aquapulse.watertracker.data.model.ReminderSettings
import com.aquapulse.watertracker.data.repository.HydrationRepository

data class NextAlarmInfo(
    val triggerMillis: Long,
    val label: String,
    val suggestedMl: Int,
    val isCustomAlarm: Boolean
)

object AlarmScheduler {
    const val ACTION_INTERVAL_ALARM = "com.aquapulse.watertracker.ACTION_INTERVAL_ALARM"
    const val ACTION_CUSTOM_ALARM = "com.aquapulse.watertracker.ACTION_CUSTOM_ALARM"
    const val ACTION_SNOOZE_ALARM = "com.aquapulse.watertracker.ACTION_SNOOZE_ALARM"

    const val EXTRA_ALARM_ID = "extra_alarm_id"
    const val EXTRA_ALARM_LABEL = "extra_alarm_label"
    const val EXTRA_SUGGESTED_ML = "extra_suggested_ml"
    const val EXTRA_FULL_SCREEN = "extra_full_screen"
    const val EXTRA_IS_CUSTOM = "extra_is_custom"
    const val EXTRA_IS_AUTO = "extra_is_auto"
    const val EXTRA_IS_TEST = "extra_is_test"

    private const val REQUEST_INTERVAL = 10_001
    private const val REQUEST_SNOOZE = 10_002
    private const val REQUEST_CUSTOM_BASE = 20_000

    fun canScheduleExactAlarms(context: Context): Boolean {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            alarmManager.canScheduleExactAlarms()
        } else {
            true
        }
    }

    fun rescheduleAll(context: Context) {
        val repo = HydrationRepository.getInstance(context)
        repo.ensureAutoAlarmsPopulated()
        scheduleNextInterval(context, repo.getReminderSettings())
        repo.getAllAlarms().forEach { alarm ->
            if (alarm.enabled) {
                scheduleCustomAlarm(context, alarm)
            } else {
                cancelCustomAlarm(context, alarm.id)
            }
        }
    }

    fun syncAutoAlarmsAndReschedule(context: Context) {
        val repo = HydrationRepository.getInstance(context)
        val (removedIds, _) = repo.regenerateAutoAlarms()
        removedIds.forEach { cancelCustomAlarm(context, it) }
        scheduleNextInterval(context, repo.getReminderSettings())
        repo.getAllAlarms().forEach { alarm ->
            if (alarm.enabled) {
                scheduleCustomAlarm(context, alarm)
            } else {
                cancelCustomAlarm(context, alarm.id)
            }
        }
    }

    fun scheduleNextInterval(
        context: Context,
        settings: ReminderSettings,
        nowMillis: Long = System.currentTimeMillis()
    ): Long? {
        cancelInterval(context)
        if (!settings.intervalEnabled) return null

        val triggerAt = HydrationCalculator.computeNextIntervalTriggerMillis(settings, nowMillis)
            ?: return null

        val intent = Intent(context, WaterAlarmReceiver::class.java).apply {
            action = ACTION_INTERVAL_ALARM
            putExtra(EXTRA_ALARM_LABEL, "Time to hydrate")
            putExtra(EXTRA_SUGGESTED_ML, settings.defaultQuickMl)
            putExtra(EXTRA_FULL_SCREEN, false)
            putExtra(EXTRA_IS_CUSTOM, false)
        }
        val pi = PendingIntent.getBroadcast(
            context,
            REQUEST_INTERVAL,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        scheduleExactOrFallback(context, triggerAt, pi, useAlarmClock = false)
        return triggerAt
    }

    fun cancelInterval(context: Context) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val intent = Intent(context, WaterAlarmReceiver::class.java).apply {
            action = ACTION_INTERVAL_ALARM
        }
        val pi = PendingIntent.getBroadcast(
            context,
            REQUEST_INTERVAL,
            intent,
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        )
        if (pi != null) {
            alarmManager.cancel(pi)
            pi.cancel()
        }
    }

    fun scheduleCustomAlarm(
        context: Context,
        alarm: HydrationAlarm,
        nowMillis: Long = System.currentTimeMillis()
    ): Long? {
        cancelCustomAlarm(context, alarm.id)
        if (!alarm.enabled) return null

        val triggerAt = HydrationCalculator.computeNextCustomAlarmMillis(alarm, nowMillis)
            ?: return null

        val intent = Intent(context, WaterAlarmReceiver::class.java).apply {
            action = ACTION_CUSTOM_ALARM
            putExtra(EXTRA_ALARM_ID, alarm.id)
            putExtra(EXTRA_ALARM_LABEL, alarm.label.ifBlank { "Hydration Alarm" })
            putExtra(EXTRA_SUGGESTED_ML, alarm.suggestedMl)
            putExtra(EXTRA_FULL_SCREEN, alarm.fullScreenAlarm)
            putExtra(EXTRA_IS_CUSTOM, !alarm.isAutoGenerated)
            putExtra(EXTRA_IS_AUTO, alarm.isAutoGenerated)
        }
        val pi = PendingIntent.getBroadcast(
            context,
            REQUEST_CUSTOM_BASE + alarm.id.toInt(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        scheduleExactOrFallback(context, triggerAt, pi, useAlarmClock = alarm.fullScreenAlarm)
        return triggerAt
    }

    fun cancelCustomAlarm(context: Context, alarmId: Long) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val intent = Intent(context, WaterAlarmReceiver::class.java).apply {
            action = ACTION_CUSTOM_ALARM
        }
        val pi = PendingIntent.getBroadcast(
            context,
            REQUEST_CUSTOM_BASE + alarmId.toInt(),
            intent,
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        )
        if (pi != null) {
            alarmManager.cancel(pi)
            pi.cancel()
        }
    }

    fun scheduleSnooze(
        context: Context,
        minutes: Int = 10,
        label: String = "Snoozed water reminder",
        suggestedMl: Int = 250,
        fullScreen: Boolean = false
    ) {
        val triggerAt = System.currentTimeMillis() + minutes * 60_000L
        val intent = Intent(context, WaterAlarmReceiver::class.java).apply {
            action = ACTION_SNOOZE_ALARM
            putExtra(EXTRA_ALARM_LABEL, label)
            putExtra(EXTRA_SUGGESTED_ML, suggestedMl)
            putExtra(EXTRA_FULL_SCREEN, fullScreen)
            putExtra(EXTRA_IS_CUSTOM, fullScreen)
        }
        val pi = PendingIntent.getBroadcast(
            context,
            REQUEST_SNOOZE,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        scheduleExactOrFallback(context, triggerAt, pi, useAlarmClock = fullScreen)
    }

    fun computeNextUpcomingAlarm(
        settings: ReminderSettings,
        alarms: List<HydrationAlarm>,
        nowMillis: Long = System.currentTimeMillis()
    ): NextAlarmInfo? {
        val candidates = mutableListOf<NextAlarmInfo>()
        HydrationCalculator.computeNextIntervalTriggerMillis(settings, nowMillis)?.let { ts ->
            candidates.add(
                NextAlarmInfo(
                    triggerMillis = ts,
                    label = "Interval reminder (every ${settings.intervalMinutes} min)",
                    suggestedMl = settings.defaultQuickMl,
                    isCustomAlarm = false
                )
            )
        }
        alarms.filter { it.enabled }.forEach { alarm ->
            HydrationCalculator.computeNextCustomAlarmMillis(alarm, nowMillis)?.let { ts ->
                candidates.add(
                    NextAlarmInfo(
                        triggerMillis = ts,
                        label = alarm.label.ifBlank { "Water Alarm" },
                        suggestedMl = alarm.suggestedMl,
                        isCustomAlarm = true
                    )
                )
            }
        }
        return candidates.minByOrNull { it.triggerMillis }
    }

    private fun scheduleExactOrFallback(
        context: Context,
        triggerAtMillis: Long,
        operation: PendingIntent,
        useAlarmClock: Boolean
    ) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val canExact = canScheduleExactAlarms(context)

        try {
            if (canExact && useAlarmClock) {
                val showIntent = PendingIntent.getActivity(
                    context,
                    0,
                    Intent(context, MainActivity::class.java),
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
                val info = AlarmManager.AlarmClockInfo(triggerAtMillis, showIntent)
                alarmManager.setAlarmClock(info, operation)
            } else if (canExact) {
                alarmManager.setExactAndAllowWhileIdle(
                    AlarmManager.RTC_WAKEUP,
                    triggerAtMillis,
                    operation
                )
            } else {
                alarmManager.setAndAllowWhileIdle(
                    AlarmManager.RTC_WAKEUP,
                    triggerAtMillis,
                    operation
                )
            }
        } catch (_: SecurityException) {
            alarmManager.setAndAllowWhileIdle(
                AlarmManager.RTC_WAKEUP,
                triggerAtMillis,
                operation
            )
        }
    }
}
