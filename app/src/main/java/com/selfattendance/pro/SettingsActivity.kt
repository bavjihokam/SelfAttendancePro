package com.selfattendance.pro

import android.Manifest
import android.app.AlertDialog
import android.app.TimePickerDialog
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.widget.Button
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.SwitchCompat
import androidx.appcompat.widget.Toolbar
import androidx.core.content.ContextCompat
import com.selfattendance.pro.db.AttendanceDbHelper
import com.selfattendance.pro.util.Prefs
import java.util.Locale

class SettingsActivity : AppCompatActivity() {

    private lateinit var db: AttendanceDbHelper
    private lateinit var prefs: Prefs
    private lateinit var tvReminderTime: TextView
    private lateinit var switchReminder: SwitchCompat

    private val notifPermLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            if (granted) {
                prefs.reminderEnabled = true
                AttendanceReminderReceiver.scheduleDailyReminder(this)
                Toast.makeText(this, "Daily reminder enabled", Toast.LENGTH_SHORT).show()
            } else {
                prefs.reminderEnabled = false
                switchReminder.isChecked = false
                Toast.makeText(this, "Notification permission required for reminders", Toast.LENGTH_SHORT).show()
            }
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_settings)

        db = AttendanceDbHelper.getInstance(this)
        prefs = Prefs(this)

        val toolbar = findViewById<Toolbar>(R.id.toolbar_settings)
        setSupportActionBar(toolbar)
        toolbar.setNavigationOnClickListener { finish() }

        tvReminderTime = findViewById(R.id.tv_reminder_time)
        switchReminder = findViewById(R.id.switch_reminder)
        val btnChangeTime = findViewById<Button>(R.id.btn_change_reminder_time)
        val switchLock = findViewById<SwitchCompat>(R.id.switch_lock_att)
        val btnResetAll = findViewById<Button>(R.id.btn_reset_all)
        val btnDeleteAll = findViewById<Button>(R.id.btn_delete_all)

        updateReminderTimeText()
        switchReminder.isChecked = prefs.reminderEnabled
        switchLock.isChecked = prefs.lockAttendance

        switchReminder.setOnCheckedChangeListener { _, isChecked ->
            if (isChecked) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                    ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
                ) {
                    notifPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                } else {
                    prefs.reminderEnabled = true
                    AttendanceReminderReceiver.scheduleDailyReminder(this)
                    Toast.makeText(this, "Daily reminder scheduled", Toast.LENGTH_SHORT).show()
                }
            } else {
                prefs.reminderEnabled = false
                AttendanceReminderReceiver.cancelReminder(this)
                Toast.makeText(this, "Daily reminder disabled", Toast.LENGTH_SHORT).show()
            }
        }

        btnChangeTime.setOnClickListener {
            TimePickerDialog(
                this,
                { _, hour, minute ->
                    prefs.reminderHour = hour
                    prefs.reminderMinute = minute
                    updateReminderTimeText()
                    if (prefs.reminderEnabled) {
                        AttendanceReminderReceiver.scheduleDailyReminder(this)
                    }
                },
                prefs.reminderHour,
                prefs.reminderMinute,
                false
            ).show()
        }

        switchLock.setOnCheckedChangeListener { _, isChecked ->
            prefs.lockAttendance = isChecked
            Toast.makeText(
                this,
                if (isChecked) "Attendance locked" else "Attendance unlocked",
                Toast.LENGTH_SHORT
            ).show()
        }

        btnResetAll.setOnClickListener {
            AlertDialog.Builder(this)
                .setTitle("Reset all Subjects?")
                .setMessage("This will clear all attendance records while keeping your subject list.")
                .setPositiveButton("Reset") { _, _ ->
                    db.resetAllSubjects()
                    AttendanceWidgetProvider.refreshAllWidgets(this)
                    Toast.makeText(this, "All attendance records reset", Toast.LENGTH_SHORT).show()
                }
                .setNegativeButton("Cancel", null)
                .show()
        }

        btnDeleteAll.setOnClickListener {
            AlertDialog.Builder(this)
                .setTitle("Delete all Subjects?")
                .setMessage("This will permanently delete ALL subjects and attendance records.")
                .setPositiveButton("Delete All") { _, _ ->
                    db.deleteAllSubjects()
                    AttendanceWidgetProvider.refreshAllWidgets(this)
                    Toast.makeText(this, "All subjects deleted", Toast.LENGTH_SHORT).show()
                }
                .setNegativeButton("Cancel", null)
                .show()
        }
    }

    private fun updateReminderTimeText() {
        val h24 = prefs.reminderHour
        val min = prefs.reminderMinute
        val amPm = if (h24 >= 12) "PM" else "AM"
        val h12 = when {
            h24 == 0 -> 12
            h24 > 12 -> h24 - 12
            else -> h24
        }
        tvReminderTime.text = String.format(Locale.US, "Reminder time: %02d:%02d %s", h12, min, amPm)
    }
}
