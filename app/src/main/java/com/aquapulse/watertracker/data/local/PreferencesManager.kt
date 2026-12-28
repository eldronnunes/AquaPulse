package com.aquapulse.watertracker.data.local

import android.content.Context
import android.content.SharedPreferences
import com.aquapulse.watertracker.data.model.ActivityLevel
import com.aquapulse.watertracker.data.model.BiologicalSex
import com.aquapulse.watertracker.data.model.BodyProfile
import com.aquapulse.watertracker.data.model.ClimateLevel
import com.aquapulse.watertracker.data.model.ReminderSettings
import com.aquapulse.watertracker.data.model.VolumeUnit
import com.aquapulse.watertracker.data.model.WeightUnit

class PreferencesManager(context: Context) {
    private val prefs: SharedPreferences =
        context.getSharedPreferences("aquapulse_prefs", Context.MODE_PRIVATE)

    companion object {
        private const val KEY_DAILY_GOAL_ML = "daily_goal_ml"
        private const val KEY_UNIT = "volume_unit"
        private const val KEY_WEIGHT_UNIT = "weight_unit"
        private const val KEY_QUICK_PRESETS = "quick_presets_ml"
        private const val KEY_AUTO_SCHEDULE = "auto_schedule_enabled"
        private const val KEY_INTERVAL_ENABLED = "interval_enabled"
        private const val KEY_INTERVAL_MINUTES = "interval_minutes"
        private const val KEY_START_HOUR = "start_hour"
        private const val KEY_START_MINUTE = "start_minute"
        private const val KEY_END_HOUR = "end_hour"
        private const val KEY_END_MINUTE = "end_minute"
        private const val KEY_SOUND_ENABLED = "sound_enabled"
        private const val KEY_VIBRATION_ENABLED = "vibration_enabled"
        private const val KEY_SMART_SKIP = "smart_skip"
        private const val KEY_SMART_SKIP_WINDOW = "smart_skip_window_min"
        private const val KEY_DEFAULT_QUICK_ML = "default_quick_ml"
        private const val KEY_DARK_MODE = "dark_mode_override"

        private const val KEY_PROFILE_WEIGHT = "profile_weight_kg"
        private const val KEY_PROFILE_HEIGHT = "profile_height_cm"
        private const val KEY_PROFILE_AGE = "profile_age_years"
        private const val KEY_PROFILE_SEX = "profile_sex"
        private const val KEY_PROFILE_ACTIVITY = "profile_activity"
        private const val KEY_PROFILE_CLIMATE = "profile_climate"
        private const val KEY_AUTO_GOAL_FROM_WEIGHT = "auto_goal_from_weight"
    }

    var dailyGoalMl: Int
        get() = prefs.getInt(KEY_DAILY_GOAL_ML, 2600)
        set(value) = prefs.edit().putInt(KEY_DAILY_GOAL_ML, value.coerceIn(1000, 5000)).apply()

    var unit: VolumeUnit
        get() = runCatching {
            VolumeUnit.valueOf(prefs.getString(KEY_UNIT, VolumeUnit.ML.name) ?: VolumeUnit.ML.name)
        }.getOrDefault(VolumeUnit.ML)
        set(value) = prefs.edit().putString(KEY_UNIT, value.name).apply()

    var weightUnit: WeightUnit
        get() = runCatching {
            WeightUnit.valueOf(prefs.getString(KEY_WEIGHT_UNIT, WeightUnit.KG.name) ?: WeightUnit.KG.name)
        }.getOrDefault(WeightUnit.KG)
        set(value) = prefs.edit().putString(KEY_WEIGHT_UNIT, value.name).apply()

    var quickPresetsMl: List<Int>
        get() {
            val raw = prefs.getString(KEY_QUICK_PRESETS, "150,250,350,500") ?: "150,250,350,500"
            return raw.split(",").mapNotNull { it.trim().toIntOrNull() }.ifEmpty {
                listOf(150, 250, 350, 500)
            }
        }
        set(value) {
            val clean = value.filter { it in 50..2000 }.distinct().sorted().ifEmpty {
                listOf(150, 250, 350, 500)
            }
            prefs.edit().putString(KEY_QUICK_PRESETS, clean.joinToString(",")).apply()
        }

    var darkModePref: String
        get() = prefs.getString(KEY_DARK_MODE, "system") ?: "system"
        set(value) = prefs.edit().putString(KEY_DARK_MODE, value).apply()

    fun getBodyProfile(): BodyProfile {
        val sex = runCatching {
            BiologicalSex.valueOf(prefs.getString(KEY_PROFILE_SEX, BiologicalSex.MALE.name) ?: BiologicalSex.MALE.name)
        }.getOrDefault(BiologicalSex.MALE)
        val activity = runCatching {
            ActivityLevel.valueOf(prefs.getString(KEY_PROFILE_ACTIVITY, ActivityLevel.MODERATE.name) ?: ActivityLevel.MODERATE.name)
        }.getOrDefault(ActivityLevel.MODERATE)
        val climate = runCatching {
            ClimateLevel.valueOf(prefs.getString(KEY_PROFILE_CLIMATE, ClimateLevel.WARM.name) ?: ClimateLevel.WARM.name)
        }.getOrDefault(ClimateLevel.WARM)

        return BodyProfile(
            weightKg = prefs.getFloat(KEY_PROFILE_WEIGHT, 70f).coerceIn(30f, 250f),
            heightCm = prefs.getInt(KEY_PROFILE_HEIGHT, 172).coerceIn(120, 230),
            ageYears = prefs.getInt(KEY_PROFILE_AGE, 28).coerceIn(14, 100),
            sex = sex,
            activityLevel = activity,
            climate = climate,
            autoUpdateGoalFromWeight = prefs.getBoolean(KEY_AUTO_GOAL_FROM_WEIGHT, true)
        )
    }

    fun saveBodyProfile(profile: BodyProfile) {
        prefs.edit()
            .putFloat(KEY_PROFILE_WEIGHT, profile.weightKg.coerceIn(30f, 250f))
            .putInt(KEY_PROFILE_HEIGHT, profile.heightCm.coerceIn(120, 230))
            .putInt(KEY_PROFILE_AGE, profile.ageYears.coerceIn(14, 100))
            .putString(KEY_PROFILE_SEX, profile.sex.name)
            .putString(KEY_PROFILE_ACTIVITY, profile.activityLevel.name)
            .putString(KEY_PROFILE_CLIMATE, profile.climate.name)
            .putBoolean(KEY_AUTO_GOAL_FROM_WEIGHT, profile.autoUpdateGoalFromWeight)
            .apply()
    }

    fun getReminderSettings(): ReminderSettings {
        return ReminderSettings(
            autoScheduleEnabled = prefs.getBoolean(KEY_AUTO_SCHEDULE, true),
            intervalEnabled = prefs.getBoolean(KEY_INTERVAL_ENABLED, false),
            intervalMinutes = prefs.getInt(KEY_INTERVAL_MINUTES, 90),
            startHour = prefs.getInt(KEY_START_HOUR, 7),
            startMinute = prefs.getInt(KEY_START_MINUTE, 30),
            endHour = prefs.getInt(KEY_END_HOUR, 21),
            endMinute = prefs.getInt(KEY_END_MINUTE, 30),
            soundEnabled = prefs.getBoolean(KEY_SOUND_ENABLED, true),
            vibrationEnabled = prefs.getBoolean(KEY_VIBRATION_ENABLED, true),
            smartSkipEnabled = prefs.getBoolean(KEY_SMART_SKIP, true),
            smartSkipWindowMinutes = prefs.getInt(KEY_SMART_SKIP_WINDOW, 30),
            defaultQuickMl = prefs.getInt(KEY_DEFAULT_QUICK_ML, 250)
        )
    }

    fun saveReminderSettings(settings: ReminderSettings) {
        prefs.edit()
            .putBoolean(KEY_AUTO_SCHEDULE, settings.autoScheduleEnabled)
            .putBoolean(KEY_INTERVAL_ENABLED, settings.intervalEnabled)
            .putInt(KEY_INTERVAL_MINUTES, settings.intervalMinutes)
            .putInt(KEY_START_HOUR, settings.startHour)
            .putInt(KEY_START_MINUTE, settings.startMinute)
            .putInt(KEY_END_HOUR, settings.endHour)
            .putInt(KEY_END_MINUTE, settings.endMinute)
            .putBoolean(KEY_SOUND_ENABLED, settings.soundEnabled)
            .putBoolean(KEY_VIBRATION_ENABLED, settings.vibrationEnabled)
            .putBoolean(KEY_SMART_SKIP, settings.smartSkipEnabled)
            .putInt(KEY_SMART_SKIP_WINDOW, settings.smartSkipWindowMinutes)
            .putInt(KEY_DEFAULT_QUICK_ML, settings.defaultQuickMl)
            .apply()
    }
}
