package com.aquapulse.watertracker.data.local

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import com.aquapulse.watertracker.data.model.DrinkType
import com.aquapulse.watertracker.data.model.HydrationAlarm
import com.aquapulse.watertracker.data.model.WaterLog
import com.aquapulse.watertracker.data.model.WeightLog
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class WaterDatabaseHelper(context: Context) :
    SQLiteOpenHelper(context, DATABASE_NAME, null, DATABASE_VERSION) {

    companion object {
        private const val DATABASE_NAME = "aquapulse.db"
        private const val DATABASE_VERSION = 2

        private const val TABLE_LOGS = "water_logs"
        private const val COL_LOG_ID = "id"
        private const val COL_LOG_AMOUNT = "amount_ml"
        private const val COL_LOG_TYPE = "drink_type"
        private const val COL_LOG_TIMESTAMP = "timestamp_ms"
        private const val COL_LOG_DATE = "date_key"
        private const val COL_LOG_NOTE = "note"

        private const val TABLE_WEIGHT = "weight_logs"
        private const val COL_WEIGHT_ID = "id"
        private const val COL_WEIGHT_KG = "weight_kg"
        private const val COL_WEIGHT_TIMESTAMP = "timestamp_ms"
        private const val COL_WEIGHT_DATE = "date_key"
        private const val COL_WEIGHT_NOTE = "note"

        private const val TABLE_ALARMS = "hydration_alarms"
        private const val COL_ALARM_ID = "id"
        private const val COL_ALARM_HOUR = "hour"
        private const val COL_ALARM_MINUTE = "minute"
        private const val COL_ALARM_LABEL = "label"
        private const val COL_ALARM_ML = "suggested_ml"
        private const val COL_ALARM_ENABLED = "enabled"
        private const val COL_ALARM_FULL_SCREEN = "full_screen"
        private const val COL_ALARM_DAYS = "days_mask"
        private const val COL_ALARM_IS_AUTO = "is_auto"

        fun todayKey(): String = dateKeyFor(System.currentTimeMillis())

        fun dateKeyFor(epochMillis: Long): String {
            return SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(epochMillis))
        }
    }

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE $TABLE_LOGS (
                $COL_LOG_ID INTEGER PRIMARY KEY AUTOINCREMENT,
                $COL_LOG_AMOUNT INTEGER NOT NULL,
                $COL_LOG_TYPE TEXT NOT NULL,
                $COL_LOG_TIMESTAMP INTEGER NOT NULL,
                $COL_LOG_DATE TEXT NOT NULL,
                $COL_LOG_NOTE TEXT NOT NULL DEFAULT ''
            )
            """.trimIndent()
        )
        db.execSQL("CREATE INDEX idx_logs_date ON $TABLE_LOGS($COL_LOG_DATE)")
        db.execSQL("CREATE INDEX idx_logs_ts ON $TABLE_LOGS($COL_LOG_TIMESTAMP)")

        createWeightTable(db)

        db.execSQL(
            """
            CREATE TABLE $TABLE_ALARMS (
                $COL_ALARM_ID INTEGER PRIMARY KEY AUTOINCREMENT,
                $COL_ALARM_HOUR INTEGER NOT NULL,
                $COL_ALARM_MINUTE INTEGER NOT NULL,
                $COL_ALARM_LABEL TEXT NOT NULL,
                $COL_ALARM_ML INTEGER NOT NULL DEFAULT 250,
                $COL_ALARM_ENABLED INTEGER NOT NULL DEFAULT 1,
                $COL_ALARM_FULL_SCREEN INTEGER NOT NULL DEFAULT 0,
                $COL_ALARM_DAYS INTEGER NOT NULL DEFAULT ${HydrationAlarm.ALL_DAYS_MASK},
                $COL_ALARM_IS_AUTO INTEGER NOT NULL DEFAULT 0
            )
            """.trimIndent()
        )
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        if (oldVersion < 2) {
            createWeightTable(db)
            runCatching {
                db.execSQL(
                    "ALTER TABLE $TABLE_ALARMS ADD COLUMN $COL_ALARM_IS_AUTO INTEGER NOT NULL DEFAULT 0"
                )
            }
        }
    }

    private fun createWeightTable(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS $TABLE_WEIGHT (
                $COL_WEIGHT_ID INTEGER PRIMARY KEY AUTOINCREMENT,
                $COL_WEIGHT_KG REAL NOT NULL,
                $COL_WEIGHT_TIMESTAMP INTEGER NOT NULL,
                $COL_WEIGHT_DATE TEXT NOT NULL,
                $COL_WEIGHT_NOTE TEXT NOT NULL DEFAULT ''
            )
            """.trimIndent()
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_weight_ts ON $TABLE_WEIGHT($COL_WEIGHT_TIMESTAMP)")
    }

    // --- Water logs ---

    fun insertLog(log: WaterLog): Long {
        val values = ContentValues().apply {
            put(COL_LOG_AMOUNT, log.amountMl)
            put(COL_LOG_TYPE, log.drinkType.name)
            put(COL_LOG_TIMESTAMP, log.timestampMillis)
            put(COL_LOG_DATE, log.dateKey)
            put(COL_LOG_NOTE, log.note)
        }
        return writableDatabase.insert(TABLE_LOGS, null, values)
    }

    fun deleteLog(id: Long): Boolean {
        return writableDatabase.delete(TABLE_LOGS, "$COL_LOG_ID = ?", arrayOf(id.toString())) > 0
    }

    fun clearLogsForDate(dateKey: String) {
        writableDatabase.delete(TABLE_LOGS, "$COL_LOG_DATE = ?", arrayOf(dateKey))
    }

    fun clearAllLogs() {
        writableDatabase.delete(TABLE_LOGS, null, null)
    }

    fun getLogsForDate(dateKey: String): List<WaterLog> {
        val results = mutableListOf<WaterLog>()
        readableDatabase.query(
            TABLE_LOGS,
            null,
            "$COL_LOG_DATE = ?",
            arrayOf(dateKey),
            null,
            null,
            "$COL_LOG_TIMESTAMP DESC"
        ).use { cursor ->
            while (cursor.moveToNext()) {
                results.add(cursorToLog(cursor))
            }
        }
        return results
    }

    fun getAllLogs(): List<WaterLog> {
        val results = mutableListOf<WaterLog>()
        readableDatabase.query(
            TABLE_LOGS,
            null,
            null,
            null,
            null,
            null,
            "$COL_LOG_TIMESTAMP DESC"
        ).use { cursor ->
            while (cursor.moveToNext()) {
                results.add(cursorToLog(cursor))
            }
        }
        return results
    }

    fun getLatestLogTimestamp(): Long? {
        readableDatabase.query(
            TABLE_LOGS,
            arrayOf(COL_LOG_TIMESTAMP),
            null,
            null,
            null,
            null,
            "$COL_LOG_TIMESTAMP DESC",
            "1"
        ).use { cursor ->
            return if (cursor.moveToFirst()) cursor.getLong(0) else null
        }
    }

    // --- Weight logs ---

    fun insertWeightLog(log: WeightLog): Long {
        val values = ContentValues().apply {
            put(COL_WEIGHT_KG, log.weightKg)
            put(COL_WEIGHT_TIMESTAMP, log.timestampMillis)
            put(COL_WEIGHT_DATE, log.dateKey)
            put(COL_WEIGHT_NOTE, log.note)
        }
        return writableDatabase.insert(TABLE_WEIGHT, null, values)
    }

    fun deleteWeightLog(id: Long): Boolean {
        return writableDatabase.delete(TABLE_WEIGHT, "$COL_WEIGHT_ID = ?", arrayOf(id.toString())) > 0
    }

    fun clearAllWeightLogs() {
        writableDatabase.delete(TABLE_WEIGHT, null, null)
    }

    fun getAllWeightLogs(): List<WeightLog> {
        val results = mutableListOf<WeightLog>()
        readableDatabase.query(
            TABLE_WEIGHT,
            null,
            null,
            null,
            null,
            null,
            "$COL_WEIGHT_TIMESTAMP DESC"
        ).use { cursor ->
            while (cursor.moveToNext()) {
                results.add(cursorToWeightLog(cursor))
            }
        }
        return results
    }

    fun getLatestWeightLog(): WeightLog? {
        readableDatabase.query(
            TABLE_WEIGHT,
            null,
            null,
            null,
            null,
            null,
            "$COL_WEIGHT_TIMESTAMP DESC",
            "1"
        ).use { cursor ->
            return if (cursor.moveToFirst()) cursorToWeightLog(cursor) else null
        }
    }

    // --- Alarms ---

    fun insertAlarm(alarm: HydrationAlarm): Long {
        return writableDatabase.insert(TABLE_ALARMS, null, alarmToValues(alarm))
    }

    fun updateAlarm(alarm: HydrationAlarm): Boolean {
        val rows = writableDatabase.update(
            TABLE_ALARMS,
            alarmToValues(alarm),
            "$COL_ALARM_ID = ?",
            arrayOf(alarm.id.toString())
        )
        return rows > 0
    }

    fun deleteAlarm(id: Long): Boolean {
        return writableDatabase.delete(TABLE_ALARMS, "$COL_ALARM_ID = ?", arrayOf(id.toString())) > 0
    }

    fun deleteAutoAlarms(): List<Long> {
        val ids = mutableListOf<Long>()
        readableDatabase.query(
            TABLE_ALARMS,
            arrayOf(COL_ALARM_ID),
            "$COL_ALARM_IS_AUTO = 1",
            null,
            null,
            null,
            null
        ).use { cursor ->
            while (cursor.moveToNext()) {
                ids.add(cursor.getLong(0))
            }
        }
        writableDatabase.delete(TABLE_ALARMS, "$COL_ALARM_IS_AUTO = 1", null)
        return ids
    }

    fun replaceAutoAlarms(newAutoAlarms: List<HydrationAlarm>): Pair<List<Long>, List<HydrationAlarm>> {
        val removedIds = mutableListOf<Long>()
        val inserted = mutableListOf<HydrationAlarm>()
        val db = writableDatabase
        db.beginTransaction()
        try {
            db.query(
                TABLE_ALARMS,
                arrayOf(COL_ALARM_ID),
                "$COL_ALARM_IS_AUTO = 1",
                null,
                null,
                null,
                null
            ).use { cursor ->
                while (cursor.moveToNext()) {
                    removedIds.add(cursor.getLong(0))
                }
            }
            db.delete(TABLE_ALARMS, "$COL_ALARM_IS_AUTO = 1", null)
            newAutoAlarms.forEach { alarm ->
                val clean = alarm.copy(isAutoGenerated = true)
                val id = db.insert(TABLE_ALARMS, null, alarmToValues(clean))
                inserted.add(clean.copy(id = id))
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
        return removedIds to inserted
    }

    fun getAlarmById(id: Long): HydrationAlarm? {
        readableDatabase.query(
            TABLE_ALARMS,
            null,
            "$COL_ALARM_ID = ?",
            arrayOf(id.toString()),
            null,
            null,
            null
        ).use { cursor ->
            return if (cursor.moveToFirst()) cursorToAlarm(cursor) else null
        }
    }

    fun getAllAlarms(): List<HydrationAlarm> {
        val results = mutableListOf<HydrationAlarm>()
        readableDatabase.query(
            TABLE_ALARMS,
            null,
            null,
            null,
            null,
            null,
            "$COL_ALARM_HOUR ASC, $COL_ALARM_MINUTE ASC"
        ).use { cursor ->
            while (cursor.moveToNext()) {
                results.add(cursorToAlarm(cursor))
            }
        }
        return results
    }

    private fun alarmToValues(alarm: HydrationAlarm): ContentValues {
        return ContentValues().apply {
            put(COL_ALARM_HOUR, alarm.hour)
            put(COL_ALARM_MINUTE, alarm.minute)
            put(COL_ALARM_LABEL, alarm.label)
            put(COL_ALARM_ML, alarm.suggestedMl)
            put(COL_ALARM_ENABLED, if (alarm.enabled) 1 else 0)
            put(COL_ALARM_FULL_SCREEN, if (alarm.fullScreenAlarm) 1 else 0)
            put(COL_ALARM_DAYS, alarm.daysMask)
            put(COL_ALARM_IS_AUTO, if (alarm.isAutoGenerated) 1 else 0)
        }
    }

    private fun cursorToLog(cursor: Cursor): WaterLog {
        val typeName = cursor.getString(cursor.getColumnIndexOrThrow(COL_LOG_TYPE))
        val type = runCatching { DrinkType.valueOf(typeName) }.getOrDefault(DrinkType.WATER)
        return WaterLog(
            id = cursor.getLong(cursor.getColumnIndexOrThrow(COL_LOG_ID)),
            amountMl = cursor.getInt(cursor.getColumnIndexOrThrow(COL_LOG_AMOUNT)),
            drinkType = type,
            timestampMillis = cursor.getLong(cursor.getColumnIndexOrThrow(COL_LOG_TIMESTAMP)),
            dateKey = cursor.getString(cursor.getColumnIndexOrThrow(COL_LOG_DATE)),
            note = cursor.getString(cursor.getColumnIndexOrThrow(COL_LOG_NOTE))
        )
    }

    private fun cursorToWeightLog(cursor: Cursor): WeightLog {
        return WeightLog(
            id = cursor.getLong(cursor.getColumnIndexOrThrow(COL_WEIGHT_ID)),
            weightKg = cursor.getFloat(cursor.getColumnIndexOrThrow(COL_WEIGHT_KG)),
            timestampMillis = cursor.getLong(cursor.getColumnIndexOrThrow(COL_WEIGHT_TIMESTAMP)),
            dateKey = cursor.getString(cursor.getColumnIndexOrThrow(COL_WEIGHT_DATE)),
            note = cursor.getString(cursor.getColumnIndexOrThrow(COL_WEIGHT_NOTE))
        )
    }

    private fun cursorToAlarm(cursor: Cursor): HydrationAlarm {
        val autoIdx = cursor.getColumnIndex(COL_ALARM_IS_AUTO)
        val isAuto = if (autoIdx >= 0) cursor.getInt(autoIdx) == 1 else false
        return HydrationAlarm(
            id = cursor.getLong(cursor.getColumnIndexOrThrow(COL_ALARM_ID)),
            hour = cursor.getInt(cursor.getColumnIndexOrThrow(COL_ALARM_HOUR)),
            minute = cursor.getInt(cursor.getColumnIndexOrThrow(COL_ALARM_MINUTE)),
            label = cursor.getString(cursor.getColumnIndexOrThrow(COL_ALARM_LABEL)),
            suggestedMl = cursor.getInt(cursor.getColumnIndexOrThrow(COL_ALARM_ML)),
            enabled = cursor.getInt(cursor.getColumnIndexOrThrow(COL_ALARM_ENABLED)) == 1,
            fullScreenAlarm = cursor.getInt(cursor.getColumnIndexOrThrow(COL_ALARM_FULL_SCREEN)) == 1,
            daysMask = cursor.getInt(cursor.getColumnIndexOrThrow(COL_ALARM_DAYS)),
            isAutoGenerated = isAuto
        )
    }
}
