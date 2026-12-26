package com.selfattendance.pro.model

object AttendanceStatus {
    const val NONE = ""
    const val PRESENT = "PRESENT"
    const val ABSENT = "ABSENT"
    const val HALF_DAY = "HALF_DAY"
    const val HOLIDAY = "HOLIDAY"
    const val WEEK_OFF = "WEEK_OFF"
    const val PL = "PL"
    const val CL = "CL"
    const val SL = "SL"
    const val OL = "OL"

    fun displayName(status: String): String = when (status) {
        PRESENT -> "Present"
        ABSENT -> "Absent"
        HALF_DAY -> "Half Day"
        HOLIDAY -> "Holiday"
        WEEK_OFF -> "Weekly Off"
        PL -> "Privileged Leave (PL)"
        CL -> "Casual Leave (CL)"
        SL -> "Sick Leave (SL)"
        OL -> "Other Leave (OL)"
        else -> "Not Marked"
    }

    fun shortLabel(status: String): String = when (status) {
        PRESENT -> "PRESENT"
        ABSENT -> "ABSENT"
        HALF_DAY -> "HALF DAY"
        HOLIDAY -> "HOLIDAY"
        WEEK_OFF -> "WEEK OFF"
        PL -> "PL"
        CL -> "CL"
        SL -> "SL"
        OL -> "OL"
        else -> "NOT MARKED"
    }
}

object ShiftCode {
    const val NONE = ""
    const val MORNING = "M"
    const val AFTERNOON = "A"
    const val NIGHT = "N"
    const val GENERAL = "G"

    fun displayName(code: String): String = when (code) {
        MORNING -> "Morning (M)"
        AFTERNOON -> "Afternoon (A)"
        NIGHT -> "Night (N)"
        GENERAL -> "General (G)"
        else -> "None"
    }
}

data class Subject(
    val id: Long = 0,
    val name: String = "",
    val createdAt: Long = System.currentTimeMillis(),
    val perDaySalary: Double = 0.0,
    val otHourSalary: Double = 0.0
)

data class AttendanceRecord(
    val id: Long = 0,
    val subjectId: Long = 0,
    val date: String = "", // yyyy-MM-dd
    val status: String = AttendanceStatus.NONE,
    val otHours: Double = 0.0,
    val shift: String = ShiftCode.NONE,
    val note: String = ""
) {
    fun isEmpty(): Boolean =
        status.isEmpty() && otHours <= 0.0 && shift.isEmpty() && note.isBlank()
}

data class AttendanceStats(
    val present: Int = 0,
    val absent: Int = 0,
    val halfDays: Int = 0,
    val holidays: Int = 0,
    val weekOffs: Int = 0,
    val pl: Int = 0,
    val cl: Int = 0,
    val sl: Int = 0,
    val ol: Int = 0,
    val otHours: Double = 0.0,
    val otDays: Int = 0,
    val morningShifts: Int = 0,
    val afternoonShifts: Int = 0,
    val nightShifts: Int = 0,
    val generalShifts: Int = 0,
    val notesCount: Int = 0
) {
    val totalShifts: Int
        get() = morningShifts + afternoonShifts + nightShifts + generalShifts

    val totalLeaves: Int
        get() = pl + cl + sl + ol

    val percentage: Int
        get() {
            val denom = present + absent + halfDays
            if (denom <= 0) return 0
            val attended = present + (halfDays * 0.5)
            return kotlin.math.round((attended / denom.toDouble()) * 100.0).toInt()
        }

    fun calculateSalary(perDay: Double, otPerHour: Double): Double {
        return ((present + halfDays * 0.5) * perDay) + (otHours * otPerHour)
    }
}

data class BackupPayload(
    val app: String = "SelfAttendancePro",
    val version: Int = 1,
    val exportedAt: Long = System.currentTimeMillis(),
    val subjects: List<Subject> = emptyList(),
    val records: List<AttendanceRecord> = emptyList()
)
