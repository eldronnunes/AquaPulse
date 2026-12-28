package com.aquapulse.watertracker.alarm

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.widget.Toast
import com.aquapulse.watertracker.data.HydrationCalculator
import com.aquapulse.watertracker.data.model.DrinkType
import com.aquapulse.watertracker.data.repository.HydrationRepository

class NotificationActionReceiver : BroadcastReceiver() {
    companion object {
        const val ACTION_LOG_WATER = "com.aquapulse.watertracker.ACTION_LOG_WATER"
        const val ACTION_SNOOZE = "com.aquapulse.watertracker.ACTION_SNOOZE"
        const val ACTION_DISMISS = "com.aquapulse.watertracker.ACTION_DISMISS"
        const val EXTRA_NOTIFICATION_ID = "extra_notification_id"
        const val EXTRA_AMOUNT_ML = "extra_amount_ml"
    }

    override fun onReceive(context: Context, intent: Intent) {
        val notificationId = intent.getIntExtra(
            EXTRA_NOTIFICATION_ID,
            AlarmNotificationHelper.NOTIFICATION_ID_REMINDER
        )
        AlarmSoundPlayer.stop()
        AlarmNotificationHelper.cancelNotification(context, notificationId)

        when (intent.action) {
            ACTION_LOG_WATER -> {
                val repo = HydrationRepository.getInstance(context)
                val amountMl = intent.getIntExtra(EXTRA_AMOUNT_ML, 250)
                repo.logWater(amountMl = amountMl, drinkType = DrinkType.WATER, note = "From reminder")
                DataChangeNotifier.notifyChanged()
                val formatted = HydrationCalculator.formatVolume(amountMl, repo.getUnit())
                Toast.makeText(context, "Logged $formatted • Stay hydrated!", Toast.LENGTH_SHORT).show()
            }
            ACTION_SNOOZE -> {
                val label = intent.getStringExtra(AlarmScheduler.EXTRA_ALARM_LABEL) ?: "Time to hydrate"
                val suggestedMl = intent.getIntExtra(AlarmScheduler.EXTRA_SUGGESTED_ML, 250)
                val fullScreen = intent.getBooleanExtra(AlarmScheduler.EXTRA_FULL_SCREEN, false)
                AlarmScheduler.scheduleSnooze(
                    context = context,
                    minutes = 10,
                    label = label,
                    suggestedMl = suggestedMl,
                    fullScreen = fullScreen
                )
                Toast.makeText(context, "Snoozed for 10 minutes", Toast.LENGTH_SHORT).show()
            }
            ACTION_DISMISS -> {
                // Notification already canceled
            }
        }
    }
}
