package com.selfattendance.pro

import android.app.AlertDialog
import android.app.DatePickerDialog
import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.text.InputType
import android.view.GestureDetector
import android.view.LayoutInflater
import android.view.Menu
import android.view.MenuItem
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.EditText
import android.widget.ImageButton
import android.widget.PopupMenu
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.Toolbar
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.textfield.TextInputEditText
import com.selfattendance.pro.db.AttendanceDbHelper
import com.selfattendance.pro.model.AttendanceRecord
import com.selfattendance.pro.model.AttendanceStats
import com.selfattendance.pro.model.AttendanceStatus
import com.selfattendance.pro.model.ShiftCode
import com.selfattendance.pro.model.Subject
import com.selfattendance.pro.util.Prefs
import com.selfattendance.pro.util.ReportGenerator
import java.text.DecimalFormat
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import kotlin.math.abs

class CalendarActivity : AppCompatActivity() {

    companion object {
        const val EXTRA_SUBJECT_ID = "subject_id"
        private const val PERIOD_MONTH = 0
        private const val PERIOD_ALL = 1
        private const val PERIOD_CUSTOM = 2
    }

    private lateinit var db: AttendanceDbHelper
    private lateinit var prefs: Prefs

    private var subjectId: Long = -1L
    private lateinit var subject: Subject

    private val displayedCal: Calendar = Calendar.getInstance().apply {
        set(Calendar.DAY_OF_MONTH, 1)
    }
    private val todayCal: Calendar = Calendar.getInstance()
    private val todayKey: String = formatDate(
        todayCal.get(Calendar.YEAR),
        todayCal.get(Calendar.MONTH) + 1,
        todayCal.get(Calendar.DAY_OF_MONTH)
    )

    private var summaryPeriodMode = PERIOD_MONTH
    private var customFromDate: String = todayKey
    private var customToDate: String = todayKey

    private lateinit var toolbar: Toolbar
    private lateinit var tvMonthYear: TextView
    private lateinit var btnPrev: Button
    private lateinit var btnNext: Button
    private lateinit var calendarGrid: RecyclerView
    private lateinit var tvSummaryTitle: TextView
    private lateinit var btnPeriodSelector: ImageButton
    private lateinit var tvPresent: TextView
    private lateinit var tvAbsent: TextView
    private lateinit var tvHalfDays: TextView
    private lateinit var tvOt: TextView
    private lateinit var tvPercentage: TextView
    private lateinit var btnMoreInfo: Button
    private lateinit var tipRow: View
    private lateinit var btnGotIt: TextView
    private lateinit var tvLockBanner: TextView

    private val adapter = CalendarAdapter()
    private lateinit var gestureDetector: GestureDetector

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_calendar)

        db = AttendanceDbHelper.getInstance(this)
        prefs = Prefs(this)

        subjectId = intent.getLongExtra(EXTRA_SUBJECT_ID, -1L)
        val loaded = db.getSubject(subjectId)
        if (loaded == null) {
            Toast.makeText(this, "Subject not found", Toast.LENGTH_SHORT).show()
            finish()
            return
        }
        subject = loaded

        toolbar = findViewById(R.id.toolbar_cal)
        tvMonthYear = findViewById(R.id.tv_month_year)
        btnPrev = findViewById(R.id.btn_prev_month)
        btnNext = findViewById(R.id.btn_next_month)
        calendarGrid = findViewById(R.id.calendar_grid)
        tvSummaryTitle = findViewById(R.id.tv_summary_title)
        btnPeriodSelector = findViewById(R.id.btn_period_selector)
        tvPresent = findViewById(R.id.tv_present_count)
        tvAbsent = findViewById(R.id.tv_absent_count)
        tvHalfDays = findViewById(R.id.tv_half_day_count)
        tvOt = findViewById(R.id.tv_ot_count)
        tvPercentage = findViewById(R.id.tv_percentage)
        btnMoreInfo = findViewById(R.id.btn_more_info)
        tipRow = findViewById(R.id.tip_row)
        btnGotIt = findViewById(R.id.btn_got_it)
        tvLockBanner = findViewById(R.id.tv_lock_banner)

        toolbar.title = subject.name
        setSupportActionBar(toolbar)
        toolbar.setNavigationOnClickListener { finish() }

        calendarGrid.layoutManager = GridLayoutManager(this, 7)
        calendarGrid.adapter = adapter

        btnPrev.setOnClickListener { changeMonth(-1) }
        btnNext.setOnClickListener { changeMonth(1) }
        tvMonthYear.setOnClickListener { showMonthYearPicker() }

        btnPeriodSelector.setOnClickListener { v ->
            showPeriodPopup(v) { mode, from, to ->
                summaryPeriodMode = mode
                if (from != null && to != null) {
                    customFromDate = from
                    customToDate = to
                }
                updateSummaryCard()
            }
        }

        btnMoreInfo.setOnClickListener { showMoreInfoDialog() }

        if (prefs.swipeTipDismissed) {
            tipRow.visibility = View.GONE
        }
        btnGotIt.setOnClickListener {
            prefs.swipeTipDismissed = true
            tipRow.visibility = View.GONE
        }

        gestureDetector = GestureDetector(this, object : GestureDetector.SimpleOnGestureListener() {
            override fun onFling(
                e1: MotionEvent?,
                e2: MotionEvent,
                velocityX: Float,
                velocityY: Float
            ): Boolean {
                if (e1 == null) return false
                val diffX = e2.x - e1.x
                val diffY = e2.y - e1.y
                if (abs(diffX) > abs(diffY) && abs(diffX) > 100 && abs(velocityX) > 100) {
                    if (diffX > 0) changeMonth(-1) else changeMonth(1)
                    return true
                }
                return false
            }
        })

        val summaryCard = findViewById<View>(R.id.summary_card)
        summaryCard.setOnTouchListener { _, event ->
            gestureDetector.onTouchEvent(event)
            false
        }
        calendarGrid.addOnItemTouchListener(object : RecyclerView.SimpleOnItemTouchListener() {
            override fun onInterceptTouchEvent(rv: RecyclerView, e: MotionEvent): Boolean {
                gestureDetector.onTouchEvent(e)
                return false
            }
        })

        renderMonth()
    }

    override fun onResume() {
        super.onResume()
        db.getSubject(subjectId)?.let {
            subject = it
            toolbar.title = subject.name
        }
        tvLockBanner.visibility = if (prefs.lockAttendance) View.VISIBLE else View.GONE
        renderMonth()
    }

    override fun onCreateOptionsMenu(menu: Menu): Boolean {
        menuInflater.inflate(R.menu.calendar_toolbar_menu, menu)
        return true
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        return when (item.itemId) {
            R.id.action_search_att -> {
                startActivity(Intent(this, AttendanceByDateActivity::class.java))
                true
            }
            R.id.action_calc_salary -> {
                showSalaryCalculatorDialog()
                true
            }
            R.id.action_export_subject -> {
                val intent = Intent(this, ReportsActivity::class.java).apply {
                    putExtra(ReportsActivity.EXTRA_SUBJECT_ID, subjectId)
                }
                startActivity(intent)
                true
            }
            else -> super.onOptionsItemSelected(item)
        }
    }

    private fun changeMonth(delta: Int) {
        displayedCal.add(Calendar.MONTH, delta)
        renderMonth()
    }

    private fun showMonthYearPicker() {
        val months = arrayOf("JAN", "FEB", "MAR", "APR", "MAY", "JUN", "JUL", "AUG", "SEP", "OCT", "NOV", "DEC")
        val curYear = displayedCal.get(Calendar.YEAR)
        val curMonth = displayedCal.get(Calendar.MONTH)
        val years = ((curYear - 5)..(curYear + 5)).map { it.toString() }.toTypedArray()

        val layout = android.widget.LinearLayout(this).apply {
            orientation = android.widget.LinearLayout.HORIZONTAL
            gravity = android.view.Gravity.CENTER
            setPadding(32, 24, 32, 24)
        }
        val monthPicker = android.widget.NumberPicker(this).apply {
            minValue = 0
            maxValue = 11
            displayedValues = months
            value = curMonth
        }
        val yearPicker = android.widget.NumberPicker(this).apply {
            minValue = 0
            maxValue = years.size - 1
            displayedValues = years
            value = 5
        }
        layout.addView(monthPicker)
        layout.addView(yearPicker)

        AlertDialog.Builder(this)
            .setTitle("Select Month & Year")
            .setView(layout)
            .setPositiveButton("Go") { _, _ ->
                displayedCal.set(Calendar.YEAR, years[yearPicker.value].toInt())
                displayedCal.set(Calendar.MONTH, monthPicker.value)
                displayedCal.set(Calendar.DAY_OF_MONTH, 1)
                renderMonth()
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun renderMonth() {
        val year = displayedCal.get(Calendar.YEAR)
        val month1to12 = displayedCal.get(Calendar.MONTH) + 1
        val monthLabel = SimpleDateFormat("MMM yyyy", Locale.US).format(displayedCal.time).uppercase(Locale.US)
        tvMonthYear.text = monthLabel

        val firstDayOfWeek = displayedCal.get(Calendar.DAY_OF_WEEK) // 1=SUN..7=SAT
        val leadingBlanks = firstDayOfWeek - 1
        val daysInMonth = displayedCal.getActualMaximum(Calendar.DAY_OF_MONTH)
        val records = db.getRecordsForMonth(subjectId, year, month1to12)

        val cells = ArrayList<CalendarCell>(42)
        for (i in 0 until 42) {
            val dayNum = i - leadingBlanks + 1
            if (dayNum in 1..daysInMonth) {
                val dateKey = formatDate(year, month1to12, dayNum)
                cells.add(CalendarCell(dayNum, dateKey, records[dateKey]))
            } else {
                cells.add(CalendarCell(null, null, null))
            }
        }
        adapter.submitCells(cells)
        updateSummaryCard()
        AttendanceWidgetProvider.refreshAllWidgets(this)
    }

    private fun getStatsForMode(mode: Int, from: String, to: String): Pair<String, AttendanceStats> {
        val year = displayedCal.get(Calendar.YEAR)
        val month1to12 = displayedCal.get(Calendar.MONTH) + 1
        return when (mode) {
            PERIOD_ALL -> Pair("Attendance for all months", db.getOverallStats(subjectId))
            PERIOD_CUSTOM -> Pair("$from to $to", db.getRangeStats(subjectId, from, to))
            else -> Pair("Attendance for this month", db.getMonthStats(subjectId, year, month1to12))
        }
    }

    private fun updateSummaryCard() {
        val (title, stats) = getStatsForMode(summaryPeriodMode, customFromDate, customToDate)
        tvSummaryTitle.text = title
        tvPresent.text = "Present : ${stats.present}"
        tvAbsent.text = "Absent : ${stats.absent}"
        tvHalfDays.text = "Half Days : ${stats.halfDays}"
        tvOt.text = "OT : ${ReportGenerator.formatHours(stats.otHours)} hrs - ${stats.otDays} days"
        tvPercentage.text = "Percentage : ${stats.percentage}%"
    }

    private fun showPeriodPopup(anchor: View, onSelected: (Int, String?, String?) -> Unit) {
        val popup = PopupMenu(this, anchor)
        popup.menuInflater.inflate(R.menu.attendance_period_menu, popup.menu)
        popup.setOnMenuItemClickListener { item ->
            when (item.itemId) {
                R.id.period_this_month -> {
                    onSelected(PERIOD_MONTH, null, null)
                    true
                }
                R.id.period_all_months -> {
                    onSelected(PERIOD_ALL, null, null)
                    true
                }
                R.id.period_custom -> {
                    pickCustomDateRange { from, to ->
                        onSelected(PERIOD_CUSTOM, from, to)
                    }
                    true
                }
                else -> false
            }
        }
        popup.show()
    }

    private fun pickCustomDateRange(onPicked: (String, String) -> Unit) {
        val c = Calendar.getInstance()
        val dpFrom = DatePickerDialog(
            this,
            { _, y1, m1, d1 ->
                val from = formatDate(y1, m1 + 1, d1)
                val dpTo = DatePickerDialog(
                    this,
                    { _, y2, m2, d2 ->
                        val to = formatDate(y2, m2 + 1, d2)
                        if (to < from) onPicked(to, from) else onPicked(from, to)
                    },
                    y1, m1, d1
                )
                dpTo.setTitle("Select End Date")
                dpTo.show()
            },
            c.get(Calendar.YEAR), c.get(Calendar.MONTH), 1
        )
        dpFrom.setTitle("Select Start Date")
        dpFrom.show()
    }

    private fun showDayPopupMenu(anchor: View, dateKey: String) {
        if (prefs.lockAttendance) {
            Toast.makeText(this, "Attendance is locked in Settings", Toast.LENGTH_SHORT).show()
            showDayDetailsDialog(dateKey)
            return
        }
        val popup = PopupMenu(this, anchor)
        popup.menuInflater.inflate(R.menu.cal_day_menu, popup.menu)
        popup.setOnMenuItemClickListener { item ->
            val current = db.getRecord(subjectId, dateKey)
            when (item.itemId) {
                R.id.pop_present -> {
                    db.saveRecord(current.copy(status = AttendanceStatus.PRESENT))
                    renderMonth()
                    true
                }
                R.id.pop_absent -> {
                    db.saveRecord(current.copy(status = AttendanceStatus.ABSENT))
                    renderMonth()
                    true
                }
                R.id.pop_half_day -> {
                    db.saveRecord(current.copy(status = AttendanceStatus.HALF_DAY))
                    renderMonth()
                    true
                }
                R.id.pop_ot -> {
                    showOvertimeDialog(dateKey, current)
                    true
                }
                R.id.pop_shift_m -> {
                    db.saveRecord(current.copy(shift = ShiftCode.MORNING))
                    renderMonth()
                    true
                }
                R.id.pop_shift_a -> {
                    db.saveRecord(current.copy(shift = ShiftCode.AFTERNOON))
                    renderMonth()
                    true
                }
                R.id.pop_shift_n -> {
                    db.saveRecord(current.copy(shift = ShiftCode.NIGHT))
                    renderMonth()
                    true
                }
                R.id.pop_shift_g -> {
                    db.saveRecord(current.copy(shift = ShiftCode.GENERAL))
                    renderMonth()
                    true
                }
                R.id.pop_shift_clear -> {
                    db.saveRecord(current.copy(shift = ShiftCode.NONE))
                    renderMonth()
                    true
                }
                R.id.pop_holiday -> {
                    db.saveRecord(current.copy(status = AttendanceStatus.HOLIDAY))
                    renderMonth()
                    true
                }
                R.id.pop_week_off -> {
                    db.saveRecord(current.copy(status = AttendanceStatus.WEEK_OFF))
                    renderMonth()
                    true
                }
                R.id.pop_pl -> {
                    db.saveRecord(current.copy(status = AttendanceStatus.PL))
                    renderMonth()
                    true
                }
                R.id.pop_cl -> {
                    db.saveRecord(current.copy(status = AttendanceStatus.CL))
                    renderMonth()
                    true
                }
                R.id.pop_sl -> {
                    db.saveRecord(current.copy(status = AttendanceStatus.SL))
                    renderMonth()
                    true
                }
                R.id.pop_ol -> {
                    db.saveRecord(current.copy(status = AttendanceStatus.OL))
                    renderMonth()
                    true
                }
                R.id.pop_note -> {
                    showNoteDialog(dateKey, current)
                    true
                }
                R.id.pop_day_details -> {
                    showDayDetailsDialog(dateKey)
                    true
                }
                R.id.pop_clear -> {
                    db.clearRecord(subjectId, dateKey)
                    renderMonth()
                    true
                }
                else -> false
            }
        }
        popup.show()
    }

    private fun showOvertimeDialog(dateKey: String, current: AttendanceRecord) {
        val input = EditText(this).apply {
            hint = "Enter OverTime in Hours (e.g. 2 or 2.5)"
            inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL
            if (current.otHours > 0) setText(ReportGenerator.formatHours(current.otHours))
            setPadding(48, 32, 48, 24)
            textSize = 17f
        }
        AlertDialog.Builder(this)
            .setTitle("Add OverTime ($dateKey)")
            .setView(input)
            .setPositiveButton("Save") { _, _ ->
                val hrs = input.text.toString().trim().toDoubleOrNull() ?: 0.0
                val newStatus = if (current.status.isEmpty() && hrs > 0) AttendanceStatus.PRESENT else current.status
                db.saveRecord(current.copy(status = newStatus, otHours = hrs.coerceAtLeast(0.0)))
                renderMonth()
            }
            .setNeutralButton("Clear OT") { _, _ ->
                db.saveRecord(current.copy(otHours = 0.0))
                renderMonth()
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun showNoteDialog(dateKey: String, current: AttendanceRecord) {
        val input = EditText(this).apply {
            hint = "sick, bunk, extra duty, etc."
            setText(current.note)
            setPadding(48, 32, 48, 24)
            minLines = 3
            textSize = 16f
        }
        AlertDialog.Builder(this)
            .setTitle("Note ($dateKey)")
            .setView(input)
            .setPositiveButton("Save") { _, _ ->
                db.saveRecord(current.copy(note = input.text.toString().trim()))
                renderMonth()
            }
            .setNeutralButton("Clear") { _, _ ->
                db.saveRecord(current.copy(note = ""))
                renderMonth()
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun showDayDetailsDialog(dateKey: String) {
        val rec = db.getRecord(subjectId, dateKey)
        val view = LayoutInflater.from(this).inflate(R.layout.dialog_day_details, null)
        val dialog = AlertDialog.Builder(this).setView(view).create()
        dialog.window?.setBackgroundDrawableResource(android.R.color.transparent)

        view.findViewById<TextView>(R.id.tv_day_details_date).text = dateKey
        val details = buildString {
            append("Status : ${AttendanceStatus.displayName(rec.status)}\n")
            if (rec.otHours > 0) append("OverTime : ${ReportGenerator.formatHours(rec.otHours)} hrs\n")
            if (rec.shift.isNotEmpty()) append("Shift : ${ShiftCode.displayName(rec.shift)}\n")
            if (rec.note.isNotBlank()) append("Note : ${rec.note}")
        }.trim()
        view.findViewById<TextView>(R.id.tv_day_details_content).text = details
        view.findViewById<Button>(R.id.btn_day_details_ok).setOnClickListener { dialog.dismiss() }
        dialog.show()
    }

    private fun showMoreInfoDialog() {
        val (title, st) = getStatsForMode(summaryPeriodMode, customFromDate, customToDate)
        val view = LayoutInflater.from(this).inflate(R.layout.dialog_more_info, null)
        val dialog = AlertDialog.Builder(this).setView(view).create()
        dialog.window?.setBackgroundDrawableResource(android.R.color.transparent)

        view.findViewById<TextView>(R.id.tv_more_info_title).text = title
        val body = buildString {
            append("Present : ${st.present}\n")
            append("Absent : ${st.absent}\n")
            append("Half Days : ${st.halfDays}\n")
            append("OverTime : ${ReportGenerator.formatHours(st.otHours)} hrs (${st.otDays} days)\n")
            append("Percentage : ${st.percentage}%\n\n")
            append("Holidays : ${st.holidays}\n")
            append("Weekly Off : ${st.weekOffs}\n\n")
            append("Privileged Leave (PL) : ${st.pl}\n")
            append("Casual Leave (CL) : ${st.cl}\n")
            append("Sick Leave (SL) : ${st.sl}\n")
            append("Other Leave (OL) : ${st.ol}\n")
            append("Total Leaves : ${st.totalLeaves}\n\n")
            append("Morning Shifts (M) : ${st.morningShifts}\n")
            append("Afternoon Shifts (A) : ${st.afternoonShifts}\n")
            append("Night Shifts (N) : ${st.nightShifts}\n")
            append("General Shifts (G) : ${st.generalShifts}\n")
            append("Total Shifts : ${st.totalShifts}\n\n")
            append("Notes Logged : ${st.notesCount}")
        }
        view.findViewById<TextView>(R.id.tv_more_info_body).text = body
        view.findViewById<Button>(R.id.btn_more_info_close).setOnClickListener { dialog.dismiss() }
        dialog.show()
    }

    private fun showSalaryCalculatorDialog() {
        val view = LayoutInflater.from(this).inflate(R.layout.dialog_salary, null)
        val dialog = AlertDialog.Builder(this).setView(view).create()
        dialog.window?.setBackgroundDrawableResource(android.R.color.transparent)

        val tvPeriod = view.findViewById<TextView>(R.id.tv_sal_period_title)
        val btnPeriod = view.findViewById<ImageButton>(R.id.btn_sal_period)
        val tvResult = view.findViewById<TextView>(R.id.tv_sal_result)
        val etPerDay = view.findViewById<TextInputEditText>(R.id.et_per_day_sal)
        val etOtHour = view.findViewById<TextInputEditText>(R.id.et_ot_hour_sal)
        val btnCancel = view.findViewById<Button>(R.id.btn_sal_cancel)
        val btnCalc = view.findViewById<Button>(R.id.btn_sal_calculate)

        var salMode = summaryPeriodMode
        var salFrom = customFromDate
        var salTo = customToDate

        if (subject.perDaySalary > 0) etPerDay.setText(ReportGenerator.formatHours(subject.perDaySalary))
        if (subject.otHourSalary > 0) etOtHour.setText(ReportGenerator.formatHours(subject.otHourSalary))

        fun updateTitle() {
            tvPeriod.text = when (salMode) {
                PERIOD_ALL -> "Salary for all months"
                PERIOD_CUSTOM -> "Salary ($salFrom to $salTo)"
                else -> "Salary for this month"
            }
        }
        updateTitle()

        btnPeriod.setOnClickListener { v ->
            showPeriodPopup(v) { m, f, t ->
                salMode = m
                if (f != null && t != null) {
                    salFrom = f
                    salTo = t
                }
                updateTitle()
            }
        }

        btnCancel.setOnClickListener { dialog.dismiss() }
        btnCalc.setOnClickListener {
            val perDay = etPerDay.text?.toString()?.trim()?.toDoubleOrNull() ?: 0.0
            val otRate = etOtHour.text?.toString()?.trim()?.toDoubleOrNull() ?: 0.0
            db.updateSalaryRates(subjectId, perDay, otRate)
            subject = subject.copy(perDaySalary = perDay, otHourSalary = otRate)

            val (_, st) = getStatsForMode(salMode, salFrom, salTo)
            val total = st.calculateSalary(perDay, otRate)
            val moneyFmt = DecimalFormat("#,##0.00")
            val paidDays = st.present + st.halfDays * 0.5
            tvResult.visibility = View.VISIBLE
            tvResult.text = "Total Salary : ₹ ${moneyFmt.format(total)}\n" +
                "(${ReportGenerator.formatHours(paidDays)} days + ${ReportGenerator.formatHours(st.otHours)} OT hrs)"
        }
        dialog.show()
    }

    private fun formatDate(year: Int, month1to12: Int, day: Int): String =
        String.format(Locale.US, "%04d-%02d-%02d", year, month1to12, day)

    private data class CalendarCell(
        val day: Int?,
        val dateKey: String?,
        val record: AttendanceRecord?
    )

    private inner class CalendarAdapter : RecyclerView.Adapter<CalendarAdapter.VH>() {
        private var cells: List<CalendarCell> = emptyList()

        fun submitCells(list: List<CalendarCell>) {
            cells = list
            notifyDataSetChanged()
        }

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
            val view = LayoutInflater.from(parent.context).inflate(R.layout.calendar_cell, parent, false)
            return VH(view)
        }

        override fun onBindViewHolder(holder: VH, position: Int) {
            val cell = cells[position]
            val dp = resources.displayMetrics.density

            if (cell.day == null || cell.dateKey == null) {
                holder.tvDay.text = ""
                holder.tvInfo.text = ""
                holder.noteDot.visibility = View.GONE
                holder.inner.setBackgroundColor(Color.WHITE)
                holder.container.setBackgroundResource(R.drawable.calendar_cell_border)
                holder.container.setOnClickListener(null)
                holder.container.setOnLongClickListener(null)
                return
            }

            holder.tvDay.text = cell.day.toString()
            val rec = cell.record
            val fillColor = when (rec?.status) {
                AttendanceStatus.PRESENT -> ContextCompat.getColor(this@CalendarActivity, R.color.present)
                AttendanceStatus.ABSENT -> ContextCompat.getColor(this@CalendarActivity, R.color.absent)
                AttendanceStatus.HALF_DAY -> ContextCompat.getColor(this@CalendarActivity, R.color.half_day)
                AttendanceStatus.HOLIDAY -> ContextCompat.getColor(this@CalendarActivity, R.color.holiday)
                AttendanceStatus.WEEK_OFF -> ContextCompat.getColor(this@CalendarActivity, R.color.week_off)
                AttendanceStatus.PL, AttendanceStatus.CL, AttendanceStatus.SL, AttendanceStatus.OL ->
                    ContextCompat.getColor(this@CalendarActivity, R.color.leave_bg)
                else -> Color.WHITE
            }

            val isToday = cell.dateKey == todayKey
            if (isToday) {
                val bg = GradientDrawable().apply {
                    setColor(fillColor)
                    setStroke((2.5f * dp).toInt(), ContextCompat.getColor(this@CalendarActivity, R.color.blue))
                }
                holder.container.background = bg
                holder.inner.setBackgroundColor(Color.TRANSPARENT)
            } else {
                holder.container.setBackgroundResource(R.drawable.calendar_cell_border)
                holder.inner.setBackgroundColor(fillColor)
            }

            // Build info sub-label matching live screenshot ("OT" in yellow, plus shift/leave codes)
            val tags = mutableListOf<String>()
            if (rec != null) {
                if (rec.otHours > 0) tags.add("OT")
                if (rec.shift.isNotEmpty()) tags.add(rec.shift)
                when (rec.status) {
                    AttendanceStatus.HOLIDAY -> tags.add("H")
                    AttendanceStatus.WEEK_OFF -> tags.add("WO")
                    AttendanceStatus.PL, AttendanceStatus.CL, AttendanceStatus.SL, AttendanceStatus.OL -> tags.add(rec.status)
                }
            }
            holder.tvInfo.text = tags.joinToString("·")
            holder.tvInfo.setTextColor(
                if (fillColor == Color.WHITE) ContextCompat.getColor(this@CalendarActivity, R.color.overtime)
                else ContextCompat.getColor(this@CalendarActivity, R.color.ot_label_yellow)
            )
            holder.noteDot.visibility = if (rec != null && rec.note.isNotBlank()) View.VISIBLE else View.GONE

            holder.container.setOnClickListener { v -> showDayPopupMenu(v, cell.dateKey) }
            holder.container.setOnLongClickListener {
                showDayDetailsDialog(cell.dateKey)
                true
            }
        }

        override fun getItemCount(): Int = cells.size

        inner class VH(view: View) : RecyclerView.ViewHolder(view) {
            val container: View = view.findViewById(R.id.cell_container)
            val inner: View = view.findViewById(R.id.cell_inner)
            val tvDay: TextView = view.findViewById(R.id.cell_day_text)
            val tvInfo: TextView = view.findViewById(R.id.cell_info_text)
            val noteDot: View = view.findViewById(R.id.cell_note_dot)
        }
    }
}
