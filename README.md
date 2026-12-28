# AquaPulse — Minimal Water & Weight Tracker with Auto Alarms (Android)

A calm, minimal native Android app built with **Kotlin**, **Jetpack Compose**, and **Material 3**.

## Features
- **Today (Minimal Dashboard)**: Clean circular wave progress gauge, single-row quick-add presets + custom drink dialog, next alarm pill, compact 7-day bar strip, undo action, and hairline drink log.
- **Weight Tracker**: Log weight entries in `kg` or `lb`, see current weight, delta from previous log, BMI category, smooth trend line chart, and history.
- **Automatic Weight → Water Goal Sync**: Logging (or deleting) a weight entry automatically recalculates your daily water target and regenerates your daily alarm schedule.
- **Research-Based Hydration Goal Calculator**:
  - Uses **weight**, **height**, **age**, **biological sex**, **activity level**, and **climate** (`Cool < 20°C`, `Warm 20–29°C`, `Hot ≥ 30°C`).
  - Combines **Mifflin-St Jeor (1990)** resting energy expenditure, activity multiplier (TDEE), **NRC/NASEM (2004)** & **EFSA (2010)** energy-to-fluid guidelines (~1.25 mL/kcal total water, ~20% from food moisture → ~1.0 mL/kcal beverages), and **Du Bois (1916)** body surface area scaling for climate evaporative loss aligned with **Yamada et al., *Science* (2022)**.
  - Includes an expandable **"Why?"** math breakdown in Settings.
- **Automatic Daily Alarms**:
  - Automatically generates and distributes hydration alarms across your wake–sleep window so following them reaches your exact daily goal.
  - Regenerates automatically whenever your weight, body profile, daily goal, or active hours change (while keeping user-added custom alarms intact).
  - Supports notification actions (**Log water**, **Snooze 10m**, **Dismiss**), smart skip (if logged in the last 30 min), optional full-screen ringing alarm mode, boot rescheduling, and test alert/alarm buttons.

## Build & Test
```bash
./gradlew assembleDebug testDebugUnitTest
```
Output APK: `app/build/outputs/apk/debug/app-debug.apk`.
