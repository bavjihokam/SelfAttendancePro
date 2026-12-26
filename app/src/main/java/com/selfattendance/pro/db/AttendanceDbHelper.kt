package com.selfattendance.pro.db

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import com.google.gson.Gson
import com.selfattendance.pro.model.AttendanceRecord
import com.selfattendance.pro.model.AttendanceStats
import com.selfattendance.pro.model.AttendanceStatus
import com.selfattendance.pro.model.BackupPayload
import com.selfattendance.pro.model.ShiftCode
import com.selfattendance.pro.model.Subject

class AttendanceDbHelper(context: Context) :
    SQLiteOpenHelper(context.applicationContext, DB_NAME, null, DB_VERSION) {

    companion object {
        private const val DB_NAME = "self_attendance_pro.db"
        private const val DB_VERSION = 1

        private const val T_SUBJECTS = "subjects"
        private const val T_ATTENDANCE = "attendance"

        @Volatile
        private var instance: AttendanceDbHelper? = null

        fun getInstance(context: Context): AttendanceDbHelper {
            return instance ?: synchronized(this) {
                instance ?: AttendanceDbHelper(context).also { instance = it }
            }
        }
    }

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE $T_SUBJECTS (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                name TEXT NOT NULL COLLATE NOCASE UNIQUE,
                created_at INTEGER NOT NULL,
                per_day_salary REAL DEFAULT 0,
                ot_hour_salary REAL DEFAULT 0
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE $T_ATTENDANCE (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                subject_id INTEGER NOT NULL,
                date TEXT NOT NULL,
                status TEXT DEFAULT '',
                ot_hours REAL DEFAULT 0,
                shift TEXT DEFAULT '',
                note TEXT DEFAULT '',
                UNIQUE(subject_id, date) ON CONFLICT REPLACE,
                FOREIGN KEY(subject_id) REFERENCES $T_SUBJECTS(id) ON DELETE CASCADE
            )
            """.trimIndent()
        )
        db.execSQL("CREATE INDEX idx_att_sub_date ON $T_ATTENDANCE(subject_id, date)")
        db.execSQL("CREATE INDEX idx_att_date ON $T_ATTENDANCE(date)")
    }

    override fun onConfigure(db: SQLiteDatabase) {
        super.onConfigure(db)
        db.setForeignKeyConstraintsEnabled(true)
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit

    // --- Subjects ---

    fun addSubject(name: String): Long {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) return -1L
        val cv = ContentValues().apply {
            put("name", trimmed)
            put("created_at", System.currentTimeMillis())
            put("per_day_salary", 0.0)
            put("ot_hour_salary", 0.0)
        }
        return writableDatabase.insertWithOnConflict(T_SUBJECTS, null, cv, SQLiteDatabase.CONFLICT_IGNORE)
    }

    fun renameSubject(subjectId: Long, newName: String): Boolean {
        val trimmed = newName.trim()
        if (trimmed.isEmpty()) return false
        return try {
            val cv = ContentValues().apply { put("name", trimmed) }
            writableDatabase.update(T_SUBJECTS, cv, "id = ?", arrayOf(subjectId.toString())) > 0
        } catch (_: Exception) {
            false
        }
    }

    fun updateSalaryRates(subjectId: Long, perDay: Double, otHour: Double) {
        val cv = ContentValues().apply {
            put("per_day_salary", perDay)
            put("ot_hour_salary", otHour)
        }
        writableDatabase.update(T_SUBJECTS, cv, "id = ?", arrayOf(subjectId.toString()))
    }

    fun getSubject(subjectId: Long): Subject? {
        readableDatabase.rawQuery(
            "SELECT id, name, created_at, per_day_salary, ot_hour_salary FROM $T_SUBJECTS WHERE id = ?",
            arrayOf(subjectId.toString())
        ).use { c ->
            if (c.moveToFirst()) {
                return Subject(
                    id = c.getLong(0),
                    name = c.getString(1),
                    createdAt = c.getLong(2),
                    perDaySalary = c.getDouble(3),
                    otHourSalary = c.getDouble(4)
                )
            }
        }
        return null
    }

    fun getAllSubjects(sortByName: Boolean = false): List<Subject> {
        val orderBy = if (sortByName) "name COLLATE NOCASE ASC" else "created_at DESC"
        val list = mutableListOf<Subject>()
        readableDatabase.rawQuery(
            "SELECT id, name, created_at, per_day_salary, ot_hour_salary FROM $T_SUBJECTS ORDER BY $orderBy",
            null
        ).use { c ->
            while (c.moveToNext()) {
                list.add(
                    Subject(
                        id = c.getLong(0),
                        name = c.getString(1),
                        createdAt = c.getLong(2),
                        perDaySalary = c.getDouble(3),
                        otHourSalary = c.getDouble(4)
                    )
                )
            }
        }
        return list
    }

    fun resetSubject(subjectId: Long) {
        writableDatabase.delete(T_ATTENDANCE, "subject_id = ?", arrayOf(subjectId.toString()))
    }

    fun deleteSubject(subjectId: Long) {
        writableDatabase.delete(T_ATTENDANCE, "subject_id = ?", arrayOf(subjectId.toString()))
        writableDatabase.delete(T_SUBJECTS, "id = ?", arrayOf(subjectId.toString()))
    }

    fun resetAllSubjects() {
        writableDatabase.delete(T_ATTENDANCE, null, null)
    }

    fun deleteAllSubjects() {
        writableDatabase.delete(T_ATTENDANCE, null, null)
        writableDatabase.delete(T_SUBJECTS, null, null)
    }

    // --- Attendance Records ---

    fun getRecord(subjectId: Long, date: String): AttendanceRecord {
        readableDatabase.rawQuery(
            "SELECT id, subject_id, date, status, ot_hours, shift, note FROM $T_ATTENDANCE WHERE subject_id = ? AND date = ?",
            arrayOf(subjectId.toString(), date)
        ).use { c ->
            if (c.moveToFirst()) {
                return AttendanceRecord(
                    id = c.getLong(0),
                    subjectId = c.getLong(1),
                    date = c.getString(2),
                    status = c.getString(3) ?: "",
                    otHours = c.getDouble(4),
                    shift = c.getString(5) ?: "",
                    note = c.getString(6) ?: ""
                )
            }
        }
        return AttendanceRecord(subjectId = subjectId, date = date)
    }

    fun saveRecord(record: AttendanceRecord) {
        if (record.isEmpty()) {
            clearRecord(record.subjectId, record.date)
            return
        }
        val cv = ContentValues().apply {
            put("subject_id", record.subjectId)
            put("date", record.date)
            put("status", record.status)
            put("ot_hours", record.otHours)
            put("shift", record.shift)
            put("note", record.note)
        }
        writableDatabase.insertWithOnConflict(T_ATTENDANCE, null, cv, SQLiteDatabase.CONFLICT_REPLACE)
    }

    fun clearRecord(subjectId: Long, date: String) {
        writableDatabase.delete(
            T_ATTENDANCE,
            "subject_id = ? AND date = ?",
            arrayOf(subjectId.toString(), date)
        )
    }

    fun markStatus(subjectId: Long, date: String, status: String) {
        val current = getRecord(subjectId, date)
        saveRecord(current.copy(status = status))
    }

    fun markAllSubjectsForDate(date: String, status: String) {
        val subjects = getAllSubjects()
        val db = writableDatabase
        db.beginTransaction()
        try {
            for (s in subjects) {
                val existing = getRecord(s.id, date)
                saveRecord(existing.copy(status = status))
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    fun getRecordsForMonth(subjectId: Long, year: Int, month1to12: Int): Map<String, AttendanceRecord> {
        val prefix = String.format("%04d-%02d-", year, month1to12)
        val map = mutableMapOf<String, AttendanceRecord>()
        readableDatabase.rawQuery(
            "SELECT id, subject_id, date, status, ot_hours, shift, note FROM $T_ATTENDANCE WHERE subject_id = ? AND date LIKE ? ORDER BY date ASC",
            arrayOf(subjectId.toString(), "$prefix%")
        ).use { c ->
            while (c.moveToNext()) {
                val rec = AttendanceRecord(
                    id = c.getLong(0),
                    subjectId = c.getLong(1),
                    date = c.getString(2),
                    status = c.getString(3) ?: "",
                    otHours = c.getDouble(4),
                    shift = c.getString(5) ?: "",
                    note = c.getString(6) ?: ""
                )
                map[rec.date] = rec
            }
        }
        return map
    }

    fun getRecordsForRange(subjectId: Long, fromDate: String?, toDate: String?): List<AttendanceRecord> {
        val list = mutableListOf<AttendanceRecord>()
        val sql: String
        val args: Array<String>
        if (fromDate != null && toDate != null) {
            sql = "SELECT id, subject_id, date, status, ot_hours, shift, note FROM $T_ATTENDANCE WHERE subject_id = ? AND date >= ? AND date <= ? ORDER BY date ASC"
            args = arrayOf(subjectId.toString(), fromDate, toDate)
        } else {
            sql = "SELECT id, subject_id, date, status, ot_hours, shift, note FROM $T_ATTENDANCE WHERE subject_id = ? ORDER BY date ASC"
            args = arrayOf(subjectId.toString())
        }
        readableDatabase.rawQuery(sql, args).use { c ->
            while (c.moveToNext()) {
                list.add(
                    AttendanceRecord(
                        id = c.getLong(0),
                        subjectId = c.getLong(1),
                        date = c.getString(2),
                        status = c.getString(3) ?: "",
                        otHours = c.getDouble(4),
                        shift = c.getString(5) ?: "",
                        note = c.getString(6) ?: ""
                    )
                )
            }
        }
        return list
    }

    fun getRecordsByDate(date: String): Map<Long, AttendanceRecord> {
        val map = mutableMapOf<Long, AttendanceRecord>()
        readableDatabase.rawQuery(
            "SELECT id, subject_id, date, status, ot_hours, shift, note FROM $T_ATTENDANCE WHERE date = ?",
            arrayOf(date)
        ).use { c ->
            while (c.moveToNext()) {
                val rec = AttendanceRecord(
                    id = c.getLong(0),
                    subjectId = c.getLong(1),
                    date = c.getString(2),
                    status = c.getString(3) ?: "",
                    otHours = c.getDouble(4),
                    shift = c.getString(5) ?: "",
                    note = c.getString(6) ?: ""
                )
                map[rec.subjectId] = rec
            }
        }
        return map
    }

    fun getTotalRecordsCount(): Int {
        readableDatabase.rawQuery("SELECT COUNT(*) FROM $T_ATTENDANCE", null).use { c ->
            return if (c.moveToFirst()) c.getInt(0) else 0
        }
    }

    fun computeStats(records: Collection<AttendanceRecord>): AttendanceStats {
        var present = 0
        var absent = 0
        var halfDays = 0
        var holidays = 0
        var weekOffs = 0
        var pl = 0
        var cl = 0
        var sl = 0
        var ol = 0
        var otHours = 0.0
        var otDays = 0
        var m = 0
        var a = 0
        var n = 0
        var g = 0
        var notes = 0

        for (r in records) {
            when (r.status) {
                AttendanceStatus.PRESENT -> present++
                AttendanceStatus.ABSENT -> absent++
                AttendanceStatus.HALF_DAY -> halfDays++
                AttendanceStatus.HOLIDAY -> holidays++
                AttendanceStatus.WEEK_OFF -> weekOffs++
                AttendanceStatus.PL -> pl++
                AttendanceStatus.CL -> cl++
                AttendanceStatus.SL -> sl++
                AttendanceStatus.OL -> ol++
            }
            if (r.otHours > 0.0) {
                otHours += r.otHours
                otDays++
            }
            when (r.shift) {
                ShiftCode.MORNING -> m++
                ShiftCode.AFTERNOON -> a++
                ShiftCode.NIGHT -> n++
                ShiftCode.GENERAL -> g++
            }
            if (r.note.isNotBlank()) notes++
        }

        return AttendanceStats(
            present = present,
            absent = absent,
            halfDays = halfDays,
            holidays = holidays,
            weekOffs = weekOffs,
            pl = pl,
            cl = cl,
            sl = sl,
            ol = ol,
            otHours = otHours,
            otDays = otDays,
            morningShifts = m,
            afternoonShifts = a,
            nightShifts = n,
            generalShifts = g,
            notesCount = notes
        )
    }

    fun getOverallStats(subjectId: Long): AttendanceStats {
        return computeStats(getRecordsForRange(subjectId, null, null))
    }

    fun getMonthStats(subjectId: Long, year: Int, month1to12: Int): AttendanceStats {
        return computeStats(getRecordsForMonth(subjectId, year, month1to12).values)
    }

    fun getRangeStats(subjectId: Long, fromDate: String, toDate: String): AttendanceStats {
        return computeStats(getRecordsForRange(subjectId, fromDate, toDate))
    }

    // --- Backup & Restore (JSON) ---

    fun exportToJson(): String {
        val subjects = getAllSubjects(sortByName = false)
        val records = mutableListOf<AttendanceRecord>()
        readableDatabase.rawQuery(
            "SELECT id, subject_id, date, status, ot_hours, shift, note FROM $T_ATTENDANCE ORDER BY date ASC",
            null
        ).use { c ->
            while (c.moveToNext()) {
                records.add(
                    AttendanceRecord(
                        id = c.getLong(0),
                        subjectId = c.getLong(1),
                        date = c.getString(2),
                        status = c.getString(3) ?: "",
                        otHours = c.getDouble(4),
                        shift = c.getString(5) ?: "",
                        note = c.getString(6) ?: ""
                    )
                )
            }
        }
        return Gson().toJson(BackupPayload(subjects = subjects, records = records))
    }

    fun importFromJson(json: String, replaceExisting: Boolean = true): Pair<Int, Int> {
        val payload = Gson().fromJson(json, BackupPayload::class.java)
            ?: throw IllegalArgumentException("Invalid backup file")
        val db = writableDatabase
        val idMap = mutableMapOf<Long, Long>()
        var importedSubjects = 0
        var importedRecords = 0

        db.beginTransaction()
        try {
            if (replaceExisting) {
                db.delete(T_ATTENDANCE, null, null)
                db.delete(T_SUBJECTS, null, null)
            }
            for (s in payload.subjects) {
                val cv = ContentValues().apply {
                    put("name", s.name.trim())
                    put("created_at", s.createdAt)
                    put("per_day_salary", s.perDaySalary)
                    put("ot_hour_salary", s.otHourSalary)
                }
                var newId = db.insertWithOnConflict(T_SUBJECTS, null, cv, SQLiteDatabase.CONFLICT_IGNORE)
                if (newId == -1L) {
                    db.rawQuery(
                        "SELECT id FROM $T_SUBJECTS WHERE name = ? COLLATE NOCASE",
                        arrayOf(s.name.trim())
                    ).use { c ->
                        if (c.moveToFirst()) newId = c.getLong(0)
                    }
                } else {
                    importedSubjects++
                }
                if (newId > 0) idMap[s.id] = newId
            }

            for (r in payload.records) {
                val mappedSubId = idMap[r.subjectId] ?: continue
                val cv = ContentValues().apply {
                    put("subject_id", mappedSubId)
                    put("date", r.date)
                    put("status", r.status)
                    put("ot_hours", r.otHours)
                    put("shift", r.shift)
                    put("note", r.note)
                }
                db.insertWithOnConflict(T_ATTENDANCE, null, cv, SQLiteDatabase.CONFLICT_REPLACE)
                importedRecords++
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
        return Pair(importedSubjects, importedRecords)
    }
}
