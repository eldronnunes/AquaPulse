package com.aquapulse.watertracker.data

import com.aquapulse.watertracker.data.model.ActivityLevel
import com.aquapulse.watertracker.data.model.BodyProfile
import com.aquapulse.watertracker.data.model.DailySummary
import com.aquapulse.watertracker.data.model.HydrationAlarm
import com.aquapulse.watertracker.data.model.ReminderSettings
import com.aquapulse.watertracker.data.model.ScienceGoalResult
import com.aquapulse.watertracker.data.model.VolumeUnit
import com.aquapulse.watertracker.data.model.WeightUnit
import java.util.Calendar
import java.util.Locale
import kotlin.math.pow
import kotlin.math.roundToInt

/**
 * Pure Kotlin helper functions for unit conversion, research-based hydration calculation,
 * BMI, streaks, automatic daily alarm generation, and next-alarm scheduling.
 */
object HydrationCalculator {
    private const val ML_PER_FL_OZ = 29.5735
    private const val LB_PER_KG = 2.20462

    fun mlToOz(ml: Int): Double = ml / ML_PER_FL_OZ
    fun ozToMl(oz: Double): Int = (oz * ML_PER_FL_OZ).roundToInt()

    fun kgToLb(kg: Float): Double = kg * LB_PER_KG
    fun lbToKg(lb: Double): Float = (lb / LB_PER_KG).toFloat()

    fun formatVolume(ml: Int, unit: VolumeUnit, includeUnit: Boolean = true): String {
        return when (unit) {
            VolumeUnit.ML -> if (includeUnit) "$ml ml" else "$ml"
            VolumeUnit.OZ -> {
                val oz = mlToOz(ml)
                val formatted = if (oz >= 10.0 || oz == oz.roundToInt().toDouble()) {
                    oz.roundToInt().toString()
                } else {
                    String.format(Locale.US, "%.1f", oz)
                }
                if (includeUnit) "$formatted oz" else formatted
            }
        }
    }

    fun formatWeight(weightKg: Float, unit: WeightUnit, includeUnit: Boolean = true): String {
        val value = if (unit == WeightUnit.KG) weightKg.toDouble() else kgToLb(weightKg)
        val formatted = String.format(Locale.US, "%.1f", value)
        return if (includeUnit) "$formatted ${unit.label}" else formatted
    }

    fun formatHeight(heightCm: Int): String = "$heightCm cm"

    fun formatTime(hour: Int, minute: Int): String {
        val amPm = if (hour < 12) "AM" else "PM"
        val hour12 = when {
            hour == 0 -> 12
            hour > 12 -> hour - 12
            else -> hour
        }
        return String.format(Locale.US, "%d:%02d %s", hour12, minute, amPm)
    }

    fun formatMinutesRemaining(targetMillis: Long, nowMillis: Long): String {
        val diffMinutes = ((targetMillis - nowMillis).coerceAtLeast(0L) + 59_999L) / 60_000L
        val hours = diffMinutes / 60
        val minutes = diffMinutes % 60
        return when {
            diffMinutes <= 1 -> "in 1m"
            hours == 0L -> "in ${minutes}m"
            minutes == 0L -> "in ${hours}h"
            else -> "in ${hours}h ${minutes}m"
        }
    }

    fun calculateBmi(weightKg: Float, heightCm: Int): Pair<Double, String> {
        val hMeters = (heightCm.coerceIn(100, 250)) / 100.0
        val bmi = weightKg.coerceIn(25f, 300f) / (hMeters * hMeters)
        val category = when {
            bmi < 18.5 -> "Underweight"
            bmi < 25.0 -> "Healthy"
            bmi < 30.0 -> "Overweight"
            else -> "Obese"
        }
        return bmi to category
    }

    /**
     * Research-grounded daily hydration estimate combining:
     * 1. Mifflin-St Jeor (1990) resting energy expenditure from weight, height, age, and sex
     * 2. Activity multiplier -> total daily energy expenditure (TDEE)
     * 3. NRC / NASEM (2004) & EFSA (2010) energy-water guideline (~1.25 mL total water per kcal,
     *    with ~20% supplied by food moisture -> ~1.00 mL/kcal as drinking fluids)
     * 4. Du Bois (1916) body surface area scaling for ambient climate evaporative loss
     *    consistent with Yamada et al., Science (2022)
     */
    fun calculateScientificHydration(profile: BodyProfile): ScienceGoalResult {
        val w = profile.weightKg.coerceIn(30f, 250f).toDouble()
        val h = profile.heightCm.coerceIn(120, 230).toDouble()
        val age = profile.ageYears.coerceIn(14, 100).toDouble()

        val bmr = (10.0 * w) + (6.25 * h) - (5.0 * age) + profile.sex.mifflinOffset
        val tdee = (bmr * profile.activityLevel.multiplier).coerceAtLeast(1200.0)

        // Du Bois BSA (m^2), average adult reference ~1.80 m^2
        val bsa = 0.007184 * w.pow(0.425) * h.pow(0.725)
        val climateBonusMl = (profile.climate.baseBonusMl * (bsa / 1.80)).roundToInt()

        // Total water ≈ 1.25 mL/kcal + climate evaporative loss; beverages ≈ 80% of baseline + 100% climate loss
        val baselineDrinkMl = tdee * 1.0
        val rawDrinkGoal = baselineDrinkMl + climateBonusMl
        val drinkGoalMl = (((rawDrinkGoal + 25.0) / 50.0).toInt() * 50).coerceIn(1200, 5000)

        // Food moisture represents ~20% of baseline total water (baselineDrink / 0.8 * 0.2 = baselineDrink * 0.25)
        val foodMoistureMl = (((baselineDrinkMl * 0.25) + 25.0) / 50.0).toInt() * 50
        val totalWaterMl = drinkGoalMl + foodMoistureMl
        val (bmi, bmiCategory) = calculateBmi(profile.weightKg, profile.heightCm)

        return ScienceGoalResult(
            dailyDrinkGoalMl = drinkGoalMl,
            totalWaterMl = totalWaterMl,
            foodMoistureMl = foodMoistureMl,
            bmrKcal = bmr.roundToInt(),
            tdeeKcal = tdee.roundToInt(),
            bsaSqM = bsa,
            climateBonusMl = climateBonusMl,
            bmi = bmi,
            bmiCategory = bmiCategory
        )
    }

    /**
     * Convenience wrapper using default average adult height/age/sex/climate.
     */
    fun calculateRecommendedGoalMl(weightKg: Int, activityLevel: ActivityLevel): Int {
        return calculateScientificHydration(
            BodyProfile(weightKg = weightKg.toFloat(), activityLevel = activityLevel)
        ).dailyDrinkGoalMl
    }

    /**
     * Generates evenly distributed daily hydration alarms across the user's active hours
     * so that (enabled custom alarms + auto-generated alarms) match [goalMl] exactly.
     */
    fun generateDailyAlarms(
        goalMl: Int,
        settings: ReminderSettings,
        existingCustomAlarms: List<HydrationAlarm> = emptyList()
    ): List<HydrationAlarm> {
        val enabledCustom = existingCustomAlarms.filter { !it.isAutoGenerated && it.enabled }
        val customTotalMl = enabledCustom.sumOf { it.suggestedMl }
        val remainingGoalMl = (goalMl - customTotalMl).coerceAtLeast(0)
        if (remainingGoalMl == 0) return emptyList()

        val startTotalMin = settings.startHour * 60 + settings.startMinute
        var endTotalMin = settings.endHour * 60 + settings.endMinute
        if (endTotalMin <= startTotalMin + 120) {
            endTotalMin = startTotalMin + 12 * 60 // Fallback 12h span if window too narrow
        }
        val spanMinutes = endTotalMin - startTotalMin

        // Target ~275-300 ml per serving; avoid spamming tiny reminders when custom alarms cover most of the goal
        val minCount = when {
            remainingGoalMl <= 350 -> 1
            remainingGoalMl <= 700 -> 2
            remainingGoalMl <= 1050 -> 3
            else -> 4
        }
        val maxBySpacing = (spanMinutes / 55).coerceAtLeast(minCount)
        val idealCount = (remainingGoalMl / 300.0).roundToInt().coerceIn(minCount, 12)
        val count = idealCount.coerceAtMost(maxBySpacing + 1).coerceIn(minCount, 12)

        val stepMin = if (count > 1) spanMinutes.toDouble() / (count - 1) else 0.0
        val customMinutes = enabledCustom.map { it.hour * 60 + it.minute }

        // Evenly distribute volume in 10 ml units, spreading any remainder smoothly from morning onward
        val totalTens = (remainingGoalMl + 5) / 10
        val exactRemainderMl = remainingGoalMl - (totalTens * 10)
        val baseTens = totalTens / count
        val extraTensCount = totalTens % count

        val chosenMinutes = mutableListOf<Int>()
        return (0 until count).map { index ->
            val rawMin = if (count == 1) {
                startTotalMin + spanMinutes / 2
            } else {
                (startTotalMin + index * stepMin).roundToInt()
            }
            val roundedMin = (((rawMin + 2) / 5) * 5).coerceIn(startTotalMin, endTotalMin)
            val resolvedMin = avoidTimeCollisions(
                candidate = roundedMin,
                startMin = startTotalMin,
                endMin = endTotalMin,
                avoidMinutes = customMinutes + chosenMinutes
            ) % (24 * 60)
            chosenMinutes.add(resolvedMin)

            val hour = resolvedMin / 60
            val minute = resolvedMin % 60
            val tensForThis = baseTens + if (index < extraTensCount) 1 else 0
            val suggestedMl = (tensForThis * 10) + if (index == count - 1) exactRemainderMl else 0

            HydrationAlarm(
                id = 0L,
                hour = hour,
                minute = minute,
                label = contextualLabelForTime(hour, index, count),
                suggestedMl = suggestedMl.coerceIn(50, 1000),
                enabled = true,
                fullScreenAlarm = false,
                daysMask = HydrationAlarm.ALL_DAYS_MASK,
                isAutoGenerated = true
            )
        }.sortedBy { it.hour * 60 + it.minute }
    }

    private fun avoidTimeCollisions(
        candidate: Int,
        startMin: Int,
        endMin: Int,
        avoidMinutes: List<Int>,
        minGapMinutes: Int = 25
    ): Int {
        fun isClear(timeMin: Int): Boolean =
            avoidMinutes.all { kotlin.math.abs(it - timeMin) >= minGapMinutes }

        if (isClear(candidate)) return candidate
        for (offset in listOf(30, -30, 45, -45, 60, -60)) {
            val shifted = candidate + offset
            if (shifted in startMin..endMin && isClear(shifted)) {
                return shifted
            }
        }
        return candidate
    }

    private fun contextualLabelForTime(hour: Int, index: Int, total: Int): String {
        return when {
            index == 0 -> "Morning start"
            index == total - 1 -> "Evening glass"
            hour < 11 -> "Mid-morning sip"
            hour in 11..13 -> "Midday hydration"
            hour in 14..16 -> "Afternoon refresh"
            hour in 17..19 -> "Early evening"
            else -> "Evening sip"
        }
    }

    /**
     * Computes current and best consecutive streak of days meeting the daily goal.
     * [orderedSummaries] must be ordered from oldest to newest ending with today.
     */
    fun calculateStreaks(orderedSummaries: List<DailySummary>): Pair<Int, Int> {
        if (orderedSummaries.isEmpty()) return 0 to 0

        var best = 0
        var run = 0
        for (summary in orderedSummaries) {
            if (summary.goalMet) {
                run++
                if (run > best) best = run
            } else {
                run = 0
            }
        }

        var current = 0
        var idx = orderedSummaries.lastIndex
        if (idx >= 0 && !orderedSummaries[idx].goalMet) {
            idx--
        }
        while (idx >= 0 && orderedSummaries[idx].goalMet) {
            current++
            idx--
        }
        return current to best
    }

    fun computeNextIntervalTriggerMillis(
        settings: ReminderSettings,
        nowMillis: Long
    ): Long? {
        if (!settings.intervalEnabled) return null
        val intervalMin = settings.intervalMinutes.coerceAtLeast(15)
        val intervalMs = intervalMin * 60_000L

        val nowCal = Calendar.getInstance().apply { timeInMillis = nowMillis }
        val startCal = (nowCal.clone() as Calendar).apply {
            set(Calendar.HOUR_OF_DAY, settings.startHour)
            set(Calendar.MINUTE, settings.startMinute)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val endCal = (nowCal.clone() as Calendar).apply {
            set(Calendar.HOUR_OF_DAY, settings.endHour)
            set(Calendar.MINUTE, settings.endMinute)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }

        if (!endCal.after(startCal)) {
            endCal.add(Calendar.DAY_OF_YEAR, 1)
        }

        val startMs = startCal.timeInMillis
        val endMs = endCal.timeInMillis

        if (nowMillis < startMs) return startMs

        val elapsed = nowMillis - startMs
        val nextStep = (elapsed / intervalMs) + 1
        val candidate = startMs + nextStep * intervalMs

        return if (candidate <= endMs) {
            candidate
        } else {
            startCal.add(Calendar.DAY_OF_YEAR, 1)
            startCal.timeInMillis
        }
    }

    fun computeNextCustomAlarmMillis(
        alarm: HydrationAlarm,
        nowMillis: Long
    ): Long? {
        if (!alarm.enabled || alarm.daysMask == 0) return null

        val base = Calendar.getInstance().apply { timeInMillis = nowMillis }
        for (dayOffset in 0..7) {
            val candidate = (base.clone() as Calendar).apply {
                add(Calendar.DAY_OF_YEAR, dayOffset)
                set(Calendar.HOUR_OF_DAY, alarm.hour)
                set(Calendar.MINUTE, alarm.minute)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }
            if (candidate.timeInMillis > nowMillis &&
                alarm.isEnabledForDay(candidate.get(Calendar.DAY_OF_WEEK))
            ) {
                return candidate.timeInMillis
            }
        }
        return null
    }
}
