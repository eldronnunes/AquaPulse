package com.aquapulse.watertracker.ui.state

import android.app.Application
import android.content.Intent
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.aquapulse.watertracker.alarm.AlarmAlertActivity
import com.aquapulse.watertracker.alarm.AlarmNotificationHelper
import com.aquapulse.watertracker.alarm.AlarmScheduler
import com.aquapulse.watertracker.alarm.DataChangeNotifier
import com.aquapulse.watertracker.alarm.NextAlarmInfo
import com.aquapulse.watertracker.alarm.NotificationActionReceiver
import com.aquapulse.watertracker.data.HydrationCalculator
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
import com.aquapulse.watertracker.data.repository.HydrationRepository
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class HydrationUiState(
    val dailyGoalMl: Int = 2600,
    val unit: VolumeUnit = VolumeUnit.ML,
    val weightUnit: WeightUnit = WeightUnit.KG,
    val quickPresetsMl: List<Int> = listOf(150, 250, 350, 500),
    val darkModePref: String = "system",
    val bodyProfile: BodyProfile = BodyProfile(),
    val scienceResult: ScienceGoalResult = HydrationCalculator.calculateScientificHydration(BodyProfile()),
    val todayLogs: List<WaterLog> = emptyList(),
    val todayTotalMl: Int = 0,
    val recentSummaries: List<DailySummary> = emptyList(),
    val weightLogs: List<WeightLog> = emptyList(),
    val currentStreak: Int = 0,
    val bestStreak: Int = 0,
    val reminderSettings: ReminderSettings = ReminderSettings(),
    val alarms: List<HydrationAlarm> = emptyList(),
    val nextAlarm: NextAlarmInfo? = null,
    val canScheduleExactAlarms: Boolean = true,
    val lastAddedLogId: Long? = null
) {
    val progress: Float
        get() = if (dailyGoalMl <= 0) 0f else (todayTotalMl.toFloat() / dailyGoalMl.toFloat()).coerceAtLeast(0f)

    val remainingMl: Int
        get() = (dailyGoalMl - todayTotalMl).coerceAtLeast(0)

    val goalReached: Boolean
        get() = todayTotalMl >= dailyGoalMl && dailyGoalMl > 0

    val latestWeightKg: Float
        get() = weightLogs.firstOrNull()?.weightKg ?: bodyProfile.weightKg

    val weightDeltaKg: Float?
        get() = if (weightLogs.size >= 2) weightLogs.first().weightKg - weightLogs[1].weightKg else null
}

class HydrationViewModel(application: Application) : AndroidViewModel(application) {
    private val repo = HydrationRepository.getInstance(application)

    private val _uiState = MutableStateFlow(HydrationUiState())
    val uiState: StateFlow<HydrationUiState> = _uiState.asStateFlow()

    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val messages = _messages.asSharedFlow()

    init {
        repo.ensureAutoAlarmsPopulated()
        refreshAll()
        viewModelScope.launch {
            DataChangeNotifier.changes.collect {
                refreshAll()
            }
        }
    }

    fun refreshAll() {
        val ctx = getApplication<Application>()
        val todayLogs = repo.getTodayLogs()
        val todayTotal = todayLogs.sumOf { it.effectiveMl }
        val summaries = repo.getRecentDailySummaries(14)
        val (currentStreak, bestStreak) = HydrationCalculator.calculateStreaks(summaries)
        val settings = repo.getReminderSettings()
        val alarms = repo.getAllAlarms()
        val nextAlarm = AlarmScheduler.computeNextUpcomingAlarm(settings, alarms)
        val profile = repo.getBodyProfile()
        val science = HydrationCalculator.calculateScientificHydration(profile)
        val weightLogs = repo.getAllWeightLogs()

        _uiState.update {
            it.copy(
                dailyGoalMl = repo.getDailyGoalMl(),
                unit = repo.getUnit(),
                weightUnit = repo.getWeightUnit(),
                quickPresetsMl = repo.getQuickPresetsMl(),
                darkModePref = repo.getDarkModePref(),
                bodyProfile = profile,
                scienceResult = science,
                todayLogs = todayLogs,
                todayTotalMl = todayTotal,
                recentSummaries = summaries,
                weightLogs = weightLogs,
                currentStreak = currentStreak,
                bestStreak = bestStreak,
                reminderSettings = settings,
                alarms = alarms,
                nextAlarm = nextAlarm,
                canScheduleExactAlarms = AlarmScheduler.canScheduleExactAlarms(ctx)
            )
        }
    }

    // --- Water actions ---

    fun addWater(amountMl: Int, drinkType: DrinkType = DrinkType.WATER, note: String = "") {
        val wasGoalReached = _uiState.value.goalReached
        val saved = repo.logWater(amountMl = amountMl, drinkType = drinkType, note = note)
        refreshAll()
        _uiState.update { it.copy(lastAddedLogId = saved.id) }

        val formatted = HydrationCalculator.formatVolume(amountMl, _uiState.value.unit)
        if (!wasGoalReached && _uiState.value.goalReached) {
            _messages.tryEmit("+$formatted · Daily goal reached")
        } else {
            _messages.tryEmit("+$formatted logged")
        }
    }

    fun undoLastAdded() {
        val id = _uiState.value.lastAddedLogId ?: return
        if (repo.deleteLog(id)) {
            _uiState.update { it.copy(lastAddedLogId = null) }
            refreshAll()
            _messages.tryEmit("Removed last entry")
        }
    }

    fun deleteLog(id: Long) {
        if (repo.deleteLog(id)) {
            if (_uiState.value.lastAddedLogId == id) {
                _uiState.update { it.copy(lastAddedLogId = null) }
            }
            refreshAll()
            _messages.tryEmit("Entry deleted")
        }
    }

    // --- Weight & scientific goal sync ---

    fun logWeight(weightKg: Float, note: String = "") {
        val ctx = getApplication<Application>()
        val result = repo.logWeight(weightKg = weightKg, note = note)
        if (result.goalUpdated && repo.getReminderSettings().autoScheduleEnabled) {
            AlarmScheduler.syncAutoAlarmsAndReschedule(ctx)
        }
        refreshAll()

        val wText = HydrationCalculator.formatWeight(weightKg, _uiState.value.weightUnit)
        val gText = HydrationCalculator.formatVolume(result.newGoalMl, _uiState.value.unit)
        if (result.goalUpdated) {
            _messages.tryEmit("$wText logged · Goal updated to $gText")
        } else {
            _messages.tryEmit("$wText logged")
        }
    }

    fun deleteWeightLog(id: Long) {
        val ctx = getApplication<Application>()
        val (deleted, _) = repo.deleteWeightLog(id)
        if (deleted) {
            if (repo.getReminderSettings().autoScheduleEnabled) {
                AlarmScheduler.syncAutoAlarmsAndReschedule(ctx)
            }
            refreshAll()
            _messages.tryEmit("Weight entry deleted")
        }
    }

    fun updateBodyProfile(profile: BodyProfile, recalculateGoal: Boolean = true) {
        val ctx = getApplication<Application>()
        val result = repo.saveBodyProfile(profile, recalculateGoal = recalculateGoal)
        if (recalculateGoal && repo.getReminderSettings().autoScheduleEnabled) {
            AlarmScheduler.syncAutoAlarmsAndReschedule(ctx)
        }
        refreshAll()
        if (recalculateGoal) {
            val gText = HydrationCalculator.formatVolume(result.dailyDrinkGoalMl, _uiState.value.unit)
            val autoCount = _uiState.value.alarms.count { it.isAutoGenerated }
            val msg = if (_uiState.value.reminderSettings.autoScheduleEnabled && autoCount > 0) {
                "Goal $gText · $autoCount alarms updated"
            } else {
                "Water goal updated · $gText"
            }
            _messages.tryEmit(msg)
        }
    }

    fun updateDailyGoal(goalMl: Int) {
        val ctx = getApplication<Application>()
        repo.setDailyGoalMl(goalMl)
        if (repo.getReminderSettings().autoScheduleEnabled) {
            AlarmScheduler.syncAutoAlarmsAndReschedule(ctx)
        }
        refreshAll()
        val gText = HydrationCalculator.formatVolume(goalMl, _uiState.value.unit)
        val autoCount = _uiState.value.alarms.count { it.isAutoGenerated }
        if (_uiState.value.reminderSettings.autoScheduleEnabled && autoCount > 0) {
            _messages.tryEmit("Goal $gText · $autoCount alarms updated")
        }
    }

    fun updateUnit(unit: VolumeUnit) {
        repo.setUnit(unit)
        refreshAll()
    }

    fun updateWeightUnit(unit: WeightUnit) {
        repo.setWeightUnit(unit)
        refreshAll()
    }

    fun updateQuickPresets(presets: List<Int>) {
        repo.setQuickPresetsMl(presets)
        refreshAll()
    }

    fun updateDarkModePref(pref: String) {
        repo.setDarkModePref(pref)
        refreshAll()
    }

    // --- Alarms ---

    fun updateReminderSettings(settings: ReminderSettings, regenerateSchedule: Boolean = false) {
        val ctx = getApplication<Application>()
        val previous = repo.getReminderSettings()
        repo.saveReminderSettings(settings)
        val shouldRegen = regenerateSchedule ||
            settings.autoScheduleEnabled != previous.autoScheduleEnabled ||
            settings.startHour != previous.startHour ||
            settings.startMinute != previous.startMinute ||
            settings.endHour != previous.endHour ||
            settings.endMinute != previous.endMinute

        if (shouldRegen) {
            AlarmScheduler.syncAutoAlarmsAndReschedule(ctx)
        } else {
            AlarmScheduler.scheduleNextInterval(ctx, settings)
        }
        refreshAll()
    }

    fun regenerateTodayAlarms() {
        val ctx = getApplication<Application>()
        AlarmScheduler.syncAutoAlarmsAndReschedule(ctx)
        refreshAll()
        val count = _uiState.value.alarms.count { it.isAutoGenerated }
        val goalText = HydrationCalculator.formatVolume(_uiState.value.dailyGoalMl, _uiState.value.unit)
        _messages.tryEmit("Scheduled $count reminders for $goalText")
    }

    fun addOrUpdateAlarm(alarm: HydrationAlarm) {
        val ctx = getApplication<Application>()
        // Editing an auto alarm converts it into a preserved custom alarm
        val toSave = if (alarm.id != 0L && alarm.isAutoGenerated) {
            alarm.copy(isAutoGenerated = false)
        } else {
            alarm
        }
        val saved = if (toSave.id == 0L) {
            repo.addAlarm(toSave)
        } else {
            repo.updateAlarm(toSave)
            toSave
        }
        if (saved.enabled) {
            AlarmScheduler.scheduleCustomAlarm(ctx, saved)
        } else {
            AlarmScheduler.cancelCustomAlarm(ctx, saved.id)
        }
        if (!saved.isAutoGenerated && repo.getReminderSettings().autoScheduleEnabled) {
            AlarmScheduler.syncAutoAlarmsAndReschedule(ctx)
        }
        refreshAll()
        val timeText = HydrationCalculator.formatTime(saved.hour, saved.minute)
        _messages.tryEmit(if (saved.enabled) "Alarm set for $timeText" else "Alarm saved")
    }

    fun toggleAlarm(alarm: HydrationAlarm, enabled: Boolean) {
        val ctx = getApplication<Application>()
        val updated = alarm.copy(enabled = enabled)
        repo.updateAlarm(updated)
        if (enabled) {
            AlarmScheduler.scheduleCustomAlarm(ctx, updated)
        } else {
            AlarmScheduler.cancelCustomAlarm(ctx, updated.id)
        }
        if (!alarm.isAutoGenerated && repo.getReminderSettings().autoScheduleEnabled) {
            AlarmScheduler.syncAutoAlarmsAndReschedule(ctx)
        }
        refreshAll()
    }

    fun deleteAlarm(alarm: HydrationAlarm) {
        val ctx = getApplication<Application>()
        AlarmScheduler.cancelCustomAlarm(ctx, alarm.id)
        repo.deleteAlarm(alarm.id)
        if (!alarm.isAutoGenerated && repo.getReminderSettings().autoScheduleEnabled) {
            AlarmScheduler.syncAutoAlarmsAndReschedule(ctx)
        }
        refreshAll()
        _messages.tryEmit("Alarm removed")
    }

    fun triggerTestNotification() {
        val ctx = getApplication<Application>()
        val settings = _uiState.value.reminderSettings
        AlarmNotificationHelper.showHydrationNotification(
            context = ctx,
            title = "Hydration check",
            suggestedMl = settings.defaultQuickMl,
            isAlarm = true,
            soundEnabled = settings.soundEnabled,
            vibrationEnabled = settings.vibrationEnabled,
            fullScreenAlarm = false
        )
        _messages.tryEmit("Test reminder sent")
    }

    fun triggerTestFullAlarm() {
        val ctx = getApplication<Application>()
        val settings = _uiState.value.reminderSettings
        val intent = Intent(ctx, AlarmAlertActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
            putExtra(AlarmScheduler.EXTRA_ALARM_LABEL, "Time to drink water")
            putExtra(AlarmScheduler.EXTRA_SUGGESTED_ML, settings.defaultQuickMl)
            putExtra(
                NotificationActionReceiver.EXTRA_NOTIFICATION_ID,
                AlarmNotificationHelper.NOTIFICATION_ID_ALARM
            )
        }
        ctx.startActivity(intent)
    }

    fun clearTodayLogs() {
        repo.clearTodayLogs()
        refreshAll()
        _messages.tryEmit("Today's drinks cleared")
    }

    fun clearAllLogs() {
        repo.clearAllLogs()
        repo.clearAllWeightLogs()
        refreshAll()
        _messages.tryEmit("History cleared")
    }
}
