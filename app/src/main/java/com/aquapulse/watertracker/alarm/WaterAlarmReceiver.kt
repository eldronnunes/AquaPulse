package com.aquapulse.watertracker.alarm

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.aquapulse.watertracker.data.repository.HydrationRepository

class WaterAlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val repo = HydrationRepository.getInstance(context)
        val settings = repo.getReminderSettings()

        val label = intent.getStringExtra(AlarmScheduler.EXTRA_ALARM_LABEL) ?: "Time to hydrate"
        val suggestedMl = intent.getIntExtra(AlarmScheduler.EXTRA_SUGGESTED_ML, settings.defaultQuickMl)
        val fullScreen = intent.getBooleanExtra(AlarmScheduler.EXTRA_FULL_SCREEN, false)
        val isCustom = intent.getBooleanExtra(AlarmScheduler.EXTRA_IS_CUSTOM, false)
        val isAuto = intent.getBooleanExtra(AlarmScheduler.EXTRA_IS_AUTO, false)
        val isTest = intent.getBooleanExtra(AlarmScheduler.EXTRA_IS_TEST, false)
        val alarmId = intent.getLongExtra(AlarmScheduler.EXTRA_ALARM_ID, -1L)

        val action = intent.action
        val now = System.currentTimeMillis()
        val todayTotal = repo.getTodayLogs().sumOf { it.effectiveMl }
        val dailyGoal = repo.getDailyGoalMl()
        val remainingMl = (dailyGoal - todayTotal).coerceAtLeast(0)

        var shouldSkip = false
        if (!isTest && (isAuto || action == AlarmScheduler.ACTION_INTERVAL_ALARM)) {
            // Skip gentle auto reminders once today's water target goal is met
            if (isAuto && dailyGoal > 0 && remainingMl == 0) {
                shouldSkip = true
            }
            // Smart skip if the user already drank recently
            if (!shouldSkip && settings.smartSkipEnabled) {
                val latestTs = repo.getLatestLogTimestamp()
                if (latestTs != null) {
                    val windowMs = settings.smartSkipWindowMinutes * 60_000L
                    if (now - latestTs in 0..windowMs) {
                        shouldSkip = true
                    }
                }
            }
        }

        val effectiveSuggestedMl = if (!isTest && isAuto && remainingMl in 1 until suggestedMl) {
            remainingMl
        } else {
            suggestedMl
        }

        if (!shouldSkip) {
            AlarmNotificationHelper.showHydrationNotification(
                context = context,
                title = label,
                suggestedMl = effectiveSuggestedMl,
                isAlarm = isCustom || fullScreen,
                soundEnabled = settings.soundEnabled,
                vibrationEnabled = settings.vibrationEnabled,
                fullScreenAlarm = fullScreen
            )
        }

        // Always reschedule the next occurrence
        if (!isTest) {
            when (action) {
                AlarmScheduler.ACTION_INTERVAL_ALARM -> {
                    AlarmScheduler.scheduleNextInterval(context, settings, now + 1000L)
                }
                AlarmScheduler.ACTION_CUSTOM_ALARM -> {
                    if (alarmId > 0) {
                        repo.getAlarmById(alarmId)?.let { alarm ->
                            if (alarm.enabled) {
                                AlarmScheduler.scheduleCustomAlarm(context, alarm, now + 1000L)
                            }
                        }
                    }
                }
            }
        }
    }
}
