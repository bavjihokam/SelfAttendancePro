package com.selfattendance.pro

import android.app.DatePickerDialog
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.PopupMenu
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.Toolbar
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.selfattendance.pro.db.AttendanceDbHelper
import com.selfattendance.pro.model.AttendanceRecord
import com.selfattendance.pro.model.AttendanceStatus
import com.selfattendance.pro.model.Subject
import com.selfattendance.pro.util.ReportGenerator
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

class AttendanceByDateActivity : AppCompatActivity() {

    private lateinit var db: AttendanceDbHelper
    private val selectedCal: Calendar = Calendar.getInstance()

    private lateinit var tvSelectedDate: TextView
    private lateinit var tvPresent: TextView
    private lateinit var tvAbsent: TextView
    private lateinit var tvHalf: TextView
    private lateinit var recyclerView: RecyclerView

    private val adapter = DateSubjectAdapter()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_attendance_by_date)

        db = AttendanceDbHelper.getInstance(this)

        val toolbar = findViewById<Toolbar>(R.id.toolbar_date)
        setSupportActionBar(toolbar)
        toolbar.setNavigationOnClickListener { finish() }

        tvSelectedDate = findViewById(R.id.tv_selected_date)
        tvPresent = findViewById(R.id.tv_date_present)
        tvAbsent = findViewById(R.id.tv_date_absent)
        tvHalf = findViewById(R.id.tv_date_half)
        recyclerView = findViewById(R.id.rv_date_subjects)

        recyclerView.layoutManager = LinearLayoutManager(this)
        recyclerView.adapter = adapter

        findViewById<View>(R.id.btn_pick_date).setOnClickListener {
            DatePickerDialog(
                this,
                { _, y, m, d ->
                    selectedCal.set(y, m, d)
                    loadDateData()
                },
                selectedCal.get(Calendar.YEAR),
                selectedCal.get(Calendar.MONTH),
                selectedCal.get(Calendar.DAY_OF_MONTH)
            ).show()
        }

        loadDateData()
    }

    private fun selectedDateKey(): String =
        SimpleDateFormat("yyyy-MM-dd", Locale.US).format(selectedCal.time)

    private fun loadDateData() {
        val display = SimpleDateFormat("EEE, dd MMM yyyy", Locale.US).format(selectedCal.time)
        tvSelectedDate.text = display

        val dateKey = selectedDateKey()
        val subjects = db.getAllSubjects(sortByName = true)
        val records = db.getRecordsByDate(dateKey)

        var p = 0
        var a = 0
        var hd = 0
        val rows = subjects.map { sub ->
            val rec = records[sub.id]
            when (rec?.status) {
                AttendanceStatus.PRESENT -> p++
                AttendanceStatus.ABSENT -> a++
                AttendanceStatus.HALF_DAY -> hd++
            }
            DateRow(sub, rec)
        }
        tvPresent.text = "Present : $p"
        tvAbsent.text = "Absent : $a"
        tvHalf.text = "Half : $hd"
        adapter.submitList(rows)
    }

    private data class DateRow(val subject: Subject, val record: AttendanceRecord?)

    private inner class DateSubjectAdapter : RecyclerView.Adapter<DateSubjectAdapter.VH>() {
        private var rows: List<DateRow> = emptyList()

        fun submitList(list: List<DateRow>) {
            rows = list
            notifyDataSetChanged()
        }

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
            val view = LayoutInflater.from(parent.context).inflate(R.layout.date_subject_row, parent, false)
            return VH(view)
        }

        override fun onBindViewHolder(holder: VH, position: Int) {
            val row = rows[position]
            holder.tvName.text = row.subject.name
            val status = row.record?.status.orEmpty()
            holder.tvStatus.text = AttendanceStatus.shortLabel(status)
            val colorRes = when (status) {
                AttendanceStatus.PRESENT -> R.color.present
                AttendanceStatus.ABSENT -> R.color.absent
                AttendanceStatus.HALF_DAY -> R.color.half_day
                AttendanceStatus.HOLIDAY -> R.color.holiday
                AttendanceStatus.WEEK_OFF -> R.color.week_off
                AttendanceStatus.PL, AttendanceStatus.CL, AttendanceStatus.SL, AttendanceStatus.OL -> R.color.leave_bg
                else -> R.color.widget_chip_neutral
            }
            holder.tvStatus.setBackgroundColor(ContextCompat.getColor(this@AttendanceByDateActivity, colorRes))

            val extraParts = mutableListOf<String>()
            if ((row.record?.otHours ?: 0.0) > 0) extraParts.add("OT: ${ReportGenerator.formatHours(row.record!!.otHours)} hrs")
            if (!row.record?.shift.isNullOrEmpty()) extraParts.add("Shift: ${row.record!!.shift}")
            if (!row.record?.note.isNullOrBlank()) extraParts.add("Note: ${row.record!!.note}")
            if (extraParts.isEmpty()) {
                holder.tvExtra.visibility = View.GONE
            } else {
                holder.tvExtra.visibility = View.VISIBLE
                holder.tvExtra.text = extraParts.joinToString("  •  ")
            }

            holder.itemView.setOnClickListener { v ->
                val popup = PopupMenu(this@AttendanceByDateActivity, v)
                popup.menu.add(0, 1, 0, "Present")
                popup.menu.add(0, 2, 1, "Absent")
                popup.menu.add(0, 3, 2, "Half Day")
                popup.menu.add(0, 4, 3, "Holiday")
                popup.menu.add(0, 5, 4, "Weekly Off")
                popup.menu.add(0, 6, 5, "Clear")
                popup.setOnMenuItemClickListener { item ->
                    val dateKey = selectedDateKey()
                    when (item.itemId) {
                        1 -> db.markStatus(row.subject.id, dateKey, AttendanceStatus.PRESENT)
                        2 -> db.markStatus(row.subject.id, dateKey, AttendanceStatus.ABSENT)
                        3 -> db.markStatus(row.subject.id, dateKey, AttendanceStatus.HALF_DAY)
                        4 -> db.markStatus(row.subject.id, dateKey, AttendanceStatus.HOLIDAY)
                        5 -> db.markStatus(row.subject.id, dateKey, AttendanceStatus.WEEK_OFF)
                        6 -> db.clearRecord(row.subject.id, dateKey)
                    }
                    loadDateData()
                    AttendanceWidgetProvider.refreshAllWidgets(this@AttendanceByDateActivity)
                    true
                }
                popup.show()
            }
        }

        override fun getItemCount(): Int = rows.size

        inner class VH(view: View) : RecyclerView.ViewHolder(view) {
            val tvName: TextView = view.findViewById(R.id.tv_date_sub_name)
            val tvExtra: TextView = view.findViewById(R.id.tv_date_sub_extra)
            val tvStatus: TextView = view.findViewById(R.id.tv_date_sub_status)
        }
    }
}
