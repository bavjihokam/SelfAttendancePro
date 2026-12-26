package com.selfattendance.pro

import android.app.DatePickerDialog
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.PopupMenu
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.Toolbar
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.selfattendance.pro.db.AttendanceDbHelper
import com.selfattendance.pro.model.AttendanceStats
import com.selfattendance.pro.model.Subject
import com.selfattendance.pro.util.ReportGenerator
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

class ReportsActivity : AppCompatActivity() {

    companion object {
        const val EXTRA_SUBJECT_ID = "subject_id"
        private const val MODE_THIS_MONTH = 0
        private const val MODE_ALL = 1
        private const val MODE_CUSTOM = 2
    }

    private lateinit var db: AttendanceDbHelper
    private var filterSubjectId: Long = -1L

    private var periodMode = MODE_THIS_MONTH
    private var customFrom: String? = null
    private var customTo: String? = null

    private lateinit var tvPeriod: TextView
    private lateinit var recyclerView: RecyclerView
    private val adapter = ReportAdapter()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_reports)

        db = AttendanceDbHelper.getInstance(this)
        filterSubjectId = intent.getLongExtra(EXTRA_SUBJECT_ID, -1L)

        val toolbar = findViewById<Toolbar>(R.id.toolbar_reports)
        setSupportActionBar(toolbar)
        toolbar.setNavigationOnClickListener { finish() }

        tvPeriod = findViewById(R.id.tv_report_period)
        recyclerView = findViewById(R.id.rv_reports)
        recyclerView.layoutManager = LinearLayoutManager(this)
        recyclerView.adapter = adapter

        findViewById<Button>(R.id.btn_report_period).setOnClickListener { v ->
            val popup = PopupMenu(this, v)
            popup.menuInflater.inflate(R.menu.attendance_period_menu, popup.menu)
            popup.setOnMenuItemClickListener { item ->
                when (item.itemId) {
                    R.id.period_this_month -> {
                        periodMode = MODE_THIS_MONTH
                        loadReports()
                        true
                    }
                    R.id.period_all_months -> {
                        periodMode = MODE_ALL
                        loadReports()
                        true
                    }
                    R.id.period_custom -> {
                        pickRange()
                        true
                    }
                    else -> false
                }
            }
            popup.show()
        }

        findViewById<Button>(R.id.btn_export_pdf).setOnClickListener { exportReport(isPdf = true) }
        findViewById<Button>(R.id.btn_export_excel).setOnClickListener { exportReport(isPdf = false) }

        loadReports()
    }

    private fun currentRange(): Triple<String, String?, String?> {
        val cal = Calendar.getInstance()
        return when (periodMode) {
            MODE_ALL -> Triple("All Months", null, null)
            MODE_CUSTOM -> Triple("${customFrom ?: ""} to ${customTo ?: ""}", customFrom, customTo)
            else -> {
                val y = cal.get(Calendar.YEAR)
                val m = cal.get(Calendar.MONTH) + 1
                val lastDay = cal.getActualMaximum(Calendar.DAY_OF_MONTH)
                val label = SimpleDateFormat("MMM yyyy", Locale.US).format(cal.time)
                Triple(
                    label,
                    String.format(Locale.US, "%04d-%02d-01", y, m),
                    String.format(Locale.US, "%04d-%02d-%02d", y, m, lastDay)
                )
            }
        }
    }

    private fun targetSubjects(): List<Subject> {
        return if (filterSubjectId > 0) {
            listOfNotNull(db.getSubject(filterSubjectId))
        } else {
            db.getAllSubjects(sortByName = true)
        }
    }

    private fun loadReports() {
        val (label, from, to) = currentRange()
        tvPeriod.text = "Period: $label"
        val items = targetSubjects().map { sub ->
            val recs = db.getRecordsForRange(sub.id, from, to)
            ReportItem(sub, db.computeStats(recs))
        }
        adapter.submit(items)
    }

    private fun pickRange() {
        val cal = Calendar.getInstance()
        DatePickerDialog(
            this,
            { _, y1, m1, d1 ->
                val f = String.format(Locale.US, "%04d-%02d-%02d", y1, m1 + 1, d1)
                DatePickerDialog(
                    this,
                    { _, y2, m2, d2 ->
                        val t = String.format(Locale.US, "%04d-%02d-%02d", y2, m2 + 1, d2)
                        customFrom = if (t < f) t else f
                        customTo = if (t < f) f else t
                        periodMode = MODE_CUSTOM
                        loadReports()
                    },
                    y1, m1, d1
                ).show()
            },
            cal.get(Calendar.YEAR), cal.get(Calendar.MONTH), 1
        ).show()
    }

    private fun exportReport(isPdf: Boolean) {
        val subjects = targetSubjects()
        if (subjects.isEmpty()) {
            Toast.makeText(this, "No subjects to export", Toast.LENGTH_SHORT).show()
            return
        }
        val (label, from, to) = currentRange()
        try {
            if (isPdf) {
                val file = ReportGenerator.generatePdf(this, db, subjects, label, from, to)
                ReportGenerator.shareFile(this, file, "application/pdf", "Share PDF Report")
            } else {
                val file = ReportGenerator.generateExcel(this, db, subjects, label, from, to)
                ReportGenerator.shareFile(this, file, "application/vnd.ms-excel", "Share Excel Report")
            }
        } catch (e: Exception) {
            Toast.makeText(this, "Export failed: ${e.message}", Toast.LENGTH_LONG).show()
        }
    }

    private data class ReportItem(val subject: Subject, val stats: AttendanceStats)

    private inner class ReportAdapter : RecyclerView.Adapter<ReportAdapter.VH>() {
        private var items: List<ReportItem> = emptyList()

        fun submit(list: List<ReportItem>) {
            items = list
            notifyDataSetChanged()
        }

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
            val view = LayoutInflater.from(parent.context).inflate(R.layout.report_subject_row, parent, false)
            return VH(view)
        }

        override fun onBindViewHolder(holder: VH, position: Int) {
            val item = items[position]
            val st = item.stats
            holder.tvName.text = item.subject.name
            holder.tvPct.text = "${st.percentage}%"
            holder.tvStats.text =
                "Present: ${st.present}   |   Absent: ${st.absent}   |   Half Days: ${st.halfDays}\n" +
                    "OT: ${ReportGenerator.formatHours(st.otHours)} hrs (${st.otDays} days)   |   " +
                    "Holidays: ${st.holidays}   |   Leaves: ${st.totalLeaves}"
        }

        override fun getItemCount(): Int = items.size

        inner class VH(view: View) : RecyclerView.ViewHolder(view) {
            val tvName: TextView = view.findViewById(R.id.tv_rep_sub_name)
            val tvPct: TextView = view.findViewById(R.id.tv_rep_sub_pct)
            val tvStats: TextView = view.findViewById(R.id.tv_rep_sub_stats)
        }
    }
}
