package com.selfattendance.pro

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import com.selfattendance.pro.db.AttendanceDbHelper
import com.selfattendance.pro.model.AttendanceStatus
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class AttendanceWidgetProvider : AppWidgetProvider() {

    companion object {
        fun refreshAllWidgets(context: Context) {
            val manager = AppWidgetManager.getInstance(context)
            val ids = manager.getAppWidgetIds(ComponentName(context, AttendanceWidgetProvider::class.java))
            if (ids.isEmpty()) return
            for (id in ids) {
                updateWidget(context, manager, id)
            }
        }

        private fun updateWidget(context: Context, manager: AppWidgetManager, widgetId: Int) {
            val db = AttendanceDbHelper.getInstance(context)
            val subjects = db.getAllSubjects(sortByName = false)
            val todayKey = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
            val displayDate = SimpleDateFormat("EEE, dd MMM", Locale.US).format(Date())
            val records = db.getRecordsByDate(todayKey)

            val summary = if (subjects.isEmpty()) {
                "Tap to add your first subject"
            } else {
                subjects.take(4).joinToString("\n") { sub ->
                    val st = records[sub.id]?.status.orEmpty()
                    val tag = AttendanceStatus.shortLabel(st)
                    val pct = db.getOverallStats(sub.id).percentage
                    "• ${sub.name}: $tag ($pct%)"
                }
            }

            val views = RemoteViews(context.packageName, R.layout.widget_attendance)
            views.setTextViewText(R.id.widget_date, displayDate)
            views.setTextViewText(R.id.widget_count, "${subjects.size} subjects")
            views.setTextViewText(R.id.widget_summary, summary)

            val openIntent = Intent(context, MainActivity::class.java)
            val pi = PendingIntent.getActivity(
                context,
                0,
                openIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.widget_root, pi)
            manager.updateAppWidget(widgetId, views)
        }
    }

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        for (id in appWidgetIds) {
            updateWidget(context, appWidgetManager, id)
        }
    }
}
