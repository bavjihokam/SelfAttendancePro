package com.selfattendance.pro.util

import android.content.Context
import android.content.SharedPreferences

class Prefs(context: Context) {
    private val sp: SharedPreferences =
        context.applicationContext.getSharedPreferences("self_attendance_pro_prefs", Context.MODE_PRIVATE)

    var sortByName: Boolean
        get() = sp.getBoolean("sort_by_name", false)
        set(value) = sp.edit().putBoolean("sort_by_name", value).apply()

    var swipeTipDismissed: Boolean
        get() = sp.getBoolean("swipe_tip_dismissed", false)
        set(value) = sp.edit().putBoolean("swipe_tip_dismissed", value).apply()

    var lockAttendance: Boolean
        get() = sp.getBoolean("lock_attendance", false)
        set(value) = sp.edit().putBoolean("lock_attendance", value).apply()

    var reminderEnabled: Boolean
        get() = sp.getBoolean("reminder_enabled", false)
        set(value) = sp.edit().putBoolean("reminder_enabled", value).apply()

    var reminderHour: Int
        get() = sp.getInt("reminder_hour", 21)
        set(value) = sp.edit().putInt("reminder_hour", value).apply()

    var reminderMinute: Int
        get() = sp.getInt("reminder_minute", 0)
        set(value) = sp.edit().putInt("reminder_minute", value).apply()

    var lastBackupTime: String
        get() = sp.getString("last_backup_time", "Never") ?: "Never"
        set(value) = sp.edit().putString("last_backup_time", value).apply()
}
