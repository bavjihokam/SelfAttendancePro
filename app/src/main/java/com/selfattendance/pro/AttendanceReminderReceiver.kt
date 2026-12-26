package com.selfattendance.pro

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import com.selfattendance.pro.util.Prefs
import java.util.Calendar

class AttendanceReminderReceiver : BroadcastReceiver() {

    companion object {
        private const val CHANNEL_ID = "self_attendance_reminder"
        private const val NOTIF_ID = 1001
        private const val ACTION_REMINDER = "com.selfattendance.pro.ACTION_DAILY_REMINDER"

        fun scheduleDailyReminder(context: Context) {
            val prefs = Prefs(context)
            if (!prefs.reminderEnabled) return
            val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
            val intent = Intent(context, AttendanceReminderReceiver::class.java).apply {
                action = ACTION_REMINDER
            }
            val pending = PendingIntent.getBroadcast(
                context,
                NOTIF_ID,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            val cal = Calendar.getInstance().apply {
                set(Calendar.HOUR_OF_DAY, prefs.reminderHour)
                set(Calendar.MINUTE, prefs.reminderMinute)
                set(Calendar.SECOND, 0)
                if (timeInMillis <= System.currentTimeMillis()) {
                    add(Calendar.DAY_OF_YEAR, 1)
                }
            }
            alarmManager.setInexactRepeating(
                AlarmManager.RTC_WAKEUP,
                cal.timeInMillis,
                AlarmManager.INTERVAL_DAY,
                pending
            )
        }

        fun cancelReminder(context: Context) {
            val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
            val intent = Intent(context, AttendanceReminderReceiver::class.java).apply {
                action = ACTION_REMINDER
            }
            val pending = PendingIntent.getBroadcast(
                context,
                NOTIF_ID,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            alarmManager.cancel(pending)
        }
    }

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == Intent.ACTION_BOOT_COMPLETED) {
            scheduleDailyReminder(context)
            return
        }
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val ch = NotificationChannel(
                CHANNEL_ID,
                "Attendance Reminders",
                NotificationManager.IMPORTANCE_DEFAULT
            )
            nm.createNotificationChannel(ch)
        }
        val openIntent = Intent(context, MainActivity::class.java)
        val contentPi = PendingIntent.getActivity(
            context,
            0,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notif = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_calendar_drawer)
            .setContentTitle("Self Attendance Pro")
            .setContentText("Don't forget to mark your attendance today!")
            .setAutoCancel(true)
            .setContentIntent(contentPi)
            .build()
        nm.notify(NOTIF_ID, notif)
    }
}
