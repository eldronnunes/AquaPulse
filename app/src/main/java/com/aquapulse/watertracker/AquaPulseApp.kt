package com.aquapulse.watertracker

import android.app.Application
import com.aquapulse.watertracker.alarm.AlarmNotificationHelper
import com.aquapulse.watertracker.alarm.AlarmScheduler

class AquaPulseApp : Application() {
    override fun onCreate() {
        super.onCreate()
        AlarmNotificationHelper.createNotificationChannels(this)
        AlarmScheduler.rescheduleAll(this)
    }
}
