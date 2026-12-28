package com.aquapulse.watertracker.data.repository

import android.content.Context
import com.aquapulse.watertracker.data.HydrationCalculator
import com.aquapulse.watertracker.data.local.PreferencesManager
import com.aquapulse.watertracker.data.local.WaterDatabaseHelper
import com.aquapulse.watertracker.data.model.BodyProfile
import com.aquapulse.watertracker.data.model.DailySummary
import com.aquapulse.watertracker.data.model.DrinkType
import com.aquapulse.watertracker.data.model.HydrationAlarm
import com.aquapulse.watertracker.data.model.ReminderSettings
import com.aquapulse.watertracker.data.model.ScienceGoalResult
import com.aquapulse.watertracker.data.model.VolumeUnit
import com.aquapulse.watertracker.data.model.WaterLog
import com.aquapulse.watertracker.data.model.WeightLog
import com.aquapulse.watertracker.data.model.WeightUnit
import java.util.Calendar

data class WeightUpdateResult(
    val log: WeightLog,
    val newGoalMl: Int,
    val goalUpdated: Boolean
)

class HydrationRepository private constructor(context: Context) {

    private val db = WaterDatabaseHelper(context.applicationContext)
    private val prefs = PreferencesManager(context.applicationContext)

    companion object {
        @Volatile
        private var instance: HydrationRepository? = null

        fun getInstance(context: Context): HydrationRepository {
            return instance ?: synchronized(this) {
                instance ?: HydrationRepository(context).also { instance = it }
            }
        }
    }

    fun getDailyGoalMl(): Int = prefs.dailyGoalMl
    fun setDailyGoalMl(goalMl: Int) {
        prefs.dailyGoalMl = goalMl
    }

    fun getUnit(): VolumeUnit = prefs.unit
    fun setUnit(unit: VolumeUnit) {
        prefs.unit = unit
    }

    fun getWeightUnit(): WeightUnit = prefs.weightUnit
    fun setWeightUnit(unit: WeightUnit) {
        prefs.weightUnit = unit
    }

    fun getQuickPresetsMl(): List<Int> = prefs.quickPresetsMl
    fun setQuickPresetsMl(presets: List<Int>) {
        prefs.quickPresetsMl = presets
    }

    fun getDarkModePref(): String = prefs.darkModePref
    fun setDarkModePref(pref: String) {
        prefs.darkModePref = pref
    }

    fun getBodyProfile(): BodyProfile = prefs.getBodyProfile()

    fun saveBodyProfile(profile: BodyProfile, recalculateGoal: Boolean = true): ScienceGoalResult {
        prefs.saveBodyProfile(profile)
        val result = HydrationCalculator.calculateScientificHydration(profile)
        if (recalculateGoal) {
            prefs.dailyGoalMl = result.dailyDrinkGoalMl
        }
        return result
    }

    fun getScienceBreakdown(): ScienceGoalResult {
        return HydrationCalculator.calculateScientificHydration(prefs.getBodyProfile())
    }

    fun getReminderSettings(): ReminderSettings = prefs.getReminderSettings()
    fun saveReminderSettings(settings: ReminderSettings) {
        prefs.saveReminderSettings(settings)
    }

    // --- Water logs ---

    fun logWater(
        amountMl: Int,
        drinkType: DrinkType = DrinkType.WATER,
        note: String = "",
        timestampMillis: Long = System.currentTimeMillis()
    ): WaterLog {
        val dateKey = WaterDatabaseHelper.dateKeyFor(timestampMillis)
        val log = WaterLog(
            amountMl = amountMl,
            drinkType = drinkType,
            timestampMillis = timestampMillis,
            dateKey = dateKey,
            note = note
        )
        val id = db.insertLog(log)
        return log.copy(id = id)
    }

    fun deleteLog(id: Long): Boolean = db.deleteLog(id)

    fun clearTodayLogs() {
        db.clearLogsForDate(WaterDatabaseHelper.todayKey())
    }

    fun clearAllLogs() {
        db.clearAllLogs()
    }

    fun getTodayLogs(): List<WaterLog> = db.getLogsForDate(WaterDatabaseHelper.todayKey())

    fun getLogsForDate(dateKey: String): List<WaterLog> = db.getLogsForDate(dateKey)

    fun getLatestLogTimestamp(): Long? = db.getLatestLogTimestamp()

    fun getRecentDailySummaries(days: Int = 30): List<DailySummary> {
        val goal = getDailyGoalMl()
        val logsByDate = db.getAllLogs().groupBy { it.dateKey }
        val cal = Calendar.getInstance()
        val result = mutableListOf<DailySummary>()

        for (i in (days - 1) downTo 0) {
            val dayCal = (cal.clone() as Calendar).apply {
                add(Calendar.DAY_OF_YEAR, -i)
            }
            val key = WaterDatabaseHelper.dateKeyFor(dayCal.timeInMillis)
            val logs = logsByDate[key].orEmpty()
            val total = logs.sumOf { it.effectiveMl }
            result.add(
                DailySummary(
                    dateKey = key,
                    totalMl = total,
                    goalMl = goal,
                    entryCount = logs.size
                )
            )
        }
        return result
    }

    // --- Weight logs & automatic water goal sync ---

    fun getAllWeightLogs(): List<WeightLog> = db.getAllWeightLogs()

    fun logWeight(
        weightKg: Float,
        note: String = "",
        timestampMillis: Long = System.currentTimeMillis()
    ): WeightUpdateResult {
        val dateKey = WaterDatabaseHelper.dateKeyFor(timestampMillis)
        val log = WeightLog(
            weightKg = weightKg,
            timestampMillis = timestampMillis,
            dateKey = dateKey,
            note = note
        )
        val id = db.insertWeightLog(log)
        val saved = log.copy(id = id)

        val currentGoal = getDailyGoalMl()
        val profile = getBodyProfile()
        val updatedProfile = profile.copy(weightKg = weightKg)
        prefs.saveBodyProfile(updatedProfile)

        var newGoal = currentGoal
        var changed = false
        if (profile.autoUpdateGoalFromWeight) {
            val science = HydrationCalculator.calculateScientificHydration(updatedProfile)
            newGoal = science.dailyDrinkGoalMl
            prefs.dailyGoalMl = newGoal
            changed = (newGoal != currentGoal)
        }
        return WeightUpdateResult(log = saved, newGoalMl = newGoal, goalUpdated = changed)
    }

    fun deleteWeightLog(id: Long): Pair<Boolean, Int> {
        val deleted = db.deleteWeightLog(id)
        if (!deleted) return false to getDailyGoalMl()

        val profile = getBodyProfile()
        val latest = db.getLatestWeightLog()
        if (latest != null) {
            val updated = profile.copy(weightKg = latest.weightKg)
            prefs.saveBodyProfile(updated)
            if (profile.autoUpdateGoalFromWeight) {
                val science = HydrationCalculator.calculateScientificHydration(updated)
                prefs.dailyGoalMl = science.dailyDrinkGoalMl
                return true to science.dailyDrinkGoalMl
            }
        }
        return true to getDailyGoalMl()
    }

    fun clearAllWeightLogs() {
        db.clearAllWeightLogs()
    }

    // --- Alarms & auto-schedule generation ---

    fun getAllAlarms(): List<HydrationAlarm> = db.getAllAlarms()

    fun getAlarmById(id: Long): HydrationAlarm? = db.getAlarmById(id)

    fun addAlarm(alarm: HydrationAlarm): HydrationAlarm {
        val id = db.insertAlarm(alarm)
        return alarm.copy(id = id)
    }

    fun updateAlarm(alarm: HydrationAlarm) {
        db.updateAlarm(alarm)
    }

    fun deleteAlarm(id: Long) {
        db.deleteAlarm(id)
    }

    /**
     * Replaces auto-generated alarms with a fresh schedule distributed throughout the day
     * to match the current daily goal and active hours. User-added custom alarms are preserved.
     * Returns (removedAlarmIds, newlyInsertedAlarms).
     */
    fun regenerateAutoAlarms(): Pair<List<Long>, List<HydrationAlarm>> {
        val settings = getReminderSettings()
        if (!settings.autoScheduleEnabled) {
            return db.deleteAutoAlarms() to emptyList()
        }
        val customAlarms = db.getAllAlarms().filter { !it.isAutoGenerated }
        val generated = HydrationCalculator.generateDailyAlarms(
            goalMl = getDailyGoalMl(),
            settings = settings,
            existingCustomAlarms = customAlarms
        )
        return db.replaceAutoAlarms(generated)
    }

    fun ensureAutoAlarmsPopulated() {
        val settings = getReminderSettings()
        if (!settings.autoScheduleEnabled) return
        val hasAuto = db.getAllAlarms().any { it.isAutoGenerated }
        if (!hasAuto) {
            regenerateAutoAlarms()
        }
    }
}
