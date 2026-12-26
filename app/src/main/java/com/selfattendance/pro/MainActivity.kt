package com.selfattendance.pro

import android.app.AlertDialog
import android.content.Intent
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.LayoutInflater
import android.view.Menu
import android.view.MenuItem
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.PopupMenu
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.Toolbar
import androidx.core.content.ContextCompat
import androidx.core.view.GravityCompat
import androidx.drawerlayout.widget.DrawerLayout
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.navigation.NavigationView
import com.selfattendance.pro.db.AttendanceDbHelper
import com.selfattendance.pro.model.AttendanceStatus
import com.selfattendance.pro.model.Subject
import com.selfattendance.pro.util.Prefs
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class MainActivity : AppCompatActivity() {

    private lateinit var drawerLayout: DrawerLayout
    private lateinit var navView: NavigationView
    private lateinit var toolbar: Toolbar
    private lateinit var searchInput: EditText
    private lateinit var recyclerView: RecyclerView
    private lateinit var emptyState: View
    private lateinit var btnEmptyAdd: Button

    private lateinit var db: AttendanceDbHelper
    private lateinit var prefs: Prefs

    private var allSubjects: List<Subject> = emptyList()
    private val adapter = SubjectAdapter()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        db = AttendanceDbHelper.getInstance(this)
        prefs = Prefs(this)

        drawerLayout = findViewById(R.id.drawer_layout)
        navView = findViewById(R.id.nav_view)
        toolbar = findViewById(R.id.toolbar)
        searchInput = findViewById(R.id.search_subject)
        recyclerView = findViewById(R.id.subject_list)
        emptyState = findViewById(R.id.empty_state)
        btnEmptyAdd = findViewById(R.id.btn_empty_add)

        setSupportActionBar(toolbar)
        toolbar.setNavigationOnClickListener {
            drawerLayout.openDrawer(GravityCompat.START)
        }

        recyclerView.layoutManager = LinearLayoutManager(this)
        recyclerView.adapter = adapter

        btnEmptyAdd.setOnClickListener { showAddSubjectDialog() }

        searchInput.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                applyFilter(s?.toString().orEmpty())
            }
            override fun afterTextChanged(s: Editable?) = Unit
        })

        navView.setNavigationItemSelectedListener { item ->
            drawerLayout.closeDrawer(GravityCompat.START)
            when (item.itemId) {
                R.id.nav_quick_att -> showQuickAttendanceDialog()
                R.id.nav_search_att -> startActivity(Intent(this, AttendanceByDateActivity::class.java))
                R.id.nav_backup_restore -> startActivity(Intent(this, BackupRestoreActivity::class.java))
                R.id.nav_reports -> startActivity(Intent(this, ReportsActivity::class.java))
                R.id.nav_settings -> startActivity(Intent(this, SettingsActivity::class.java))
                R.id.nav_about -> showAboutDialog()
            }
            true
        }

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                if (drawerLayout.isDrawerOpen(GravityCompat.START)) {
                    drawerLayout.closeDrawer(GravityCompat.START)
                } else {
                    isEnabled = false
                    onBackPressedDispatcher.onBackPressed()
                }
            }
        })
    }

    override fun onResume() {
        super.onResume()
        loadSubjects()
    }

    private fun todayDateStr(): String =
        SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())

    private fun loadSubjects() {
        allSubjects = db.getAllSubjects(sortByName = prefs.sortByName)
        applyFilter(searchInput.text?.toString().orEmpty())
        AttendanceWidgetProvider.refreshAllWidgets(this)
    }

    private fun applyFilter(query: String) {
        val q = query.trim().lowercase(Locale.getDefault())
        val filtered = if (q.isEmpty()) {
            allSubjects
        } else {
            allSubjects.filter { it.name.lowercase(Locale.getDefault()).contains(q) }
        }
        val items = filtered.map { sub ->
            val stats = db.getOverallStats(sub.id)
            SubjectUiItem(sub, stats.percentage)
        }
        adapter.submitList(items)
        emptyState.visibility = if (allSubjects.isEmpty()) View.VISIBLE else View.GONE
        recyclerView.visibility = if (allSubjects.isEmpty()) View.GONE else View.VISIBLE
    }

    override fun onCreateOptionsMenu(menu: Menu): Boolean {
        menuInflater.inflate(R.menu.main_toolbar_menu, menu)
        return true
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        return when (item.itemId) {
            R.id.action_add_subject -> {
                showAddSubjectDialog()
                true
            }
            R.id.action_present_all -> {
                confirmMarkAll(AttendanceStatus.PRESENT, "Set all Present Today?")
                true
            }
            R.id.action_absent_all -> {
                confirmMarkAll(AttendanceStatus.ABSENT, "Set all Absent Today?")
                true
            }
            R.id.action_sort_name -> {
                prefs.sortByName = true
                loadSubjects()
                Toast.makeText(this, "Sorted by name", Toast.LENGTH_SHORT).show()
                true
            }
            R.id.action_sort_time -> {
                prefs.sortByName = false
                loadSubjects()
                Toast.makeText(this, "Sorted by time added", Toast.LENGTH_SHORT).show()
                true
            }
            else -> super.onOptionsItemSelected(item)
        }
    }

    private fun confirmMarkAll(status: String, title: String) {
        if (allSubjects.isEmpty()) {
            Toast.makeText(this, "No subjects added yet", Toast.LENGTH_SHORT).show()
            return
        }
        AlertDialog.Builder(this)
            .setTitle(title)
            .setMessage("This will mark all ${allSubjects.size} subjects for today (${todayDateStr()}).")
            .setPositiveButton("Yes") { _, _ ->
                db.markAllSubjectsForDate(todayDateStr(), status)
                loadSubjects()
                Toast.makeText(this, "Updated all subjects", Toast.LENGTH_SHORT).show()
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun showAddSubjectDialog() {
        val input = EditText(this).apply {
            hint = "Science, Work place / Name etc."
            setPadding(48, 32, 48, 24)
            textSize = 17f
            isSingleLine = true
        }
        AlertDialog.Builder(this)
            .setTitle("Add Subject or Work")
            .setView(input)
            .setPositiveButton("Add") { _, _ ->
                val name = input.text.toString().trim()
                if (name.isEmpty()) {
                    Toast.makeText(this, "Please enter a name", Toast.LENGTH_SHORT).show()
                } else {
                    val id = db.addSubject(name)
                    if (id == -1L) {
                        Toast.makeText(this, "Subject already exists", Toast.LENGTH_SHORT).show()
                    } else {
                        loadSubjects()
                        Toast.makeText(this, "Added \"$name\"", Toast.LENGTH_SHORT).show()
                    }
                }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun showRenameDialog(subject: Subject) {
        val input = EditText(this).apply {
            setText(subject.name)
            setSelection(subject.name.length)
            setPadding(48, 32, 48, 24)
            textSize = 17f
            isSingleLine = true
        }
        AlertDialog.Builder(this)
            .setTitle("Rename Subject")
            .setView(input)
            .setPositiveButton("Save") { _, _ ->
                val newName = input.text.toString().trim()
                if (newName.isNotEmpty() && db.renameSubject(subject.id, newName)) {
                    loadSubjects()
                } else {
                    Toast.makeText(this, "Name invalid or already exists", Toast.LENGTH_SHORT).show()
                }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun showQuickAttendanceDialog() {
        if (allSubjects.isEmpty()) {
            Toast.makeText(this, "Add a subject first", Toast.LENGTH_SHORT).show()
            return
        }
        val today = todayDateStr()
        val displayToday = SimpleDateFormat("dd MMM yyyy", Locale.US).format(Date())
        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(36, 20, 36, 16)
        }

        fun rebuildRows() {
            container.removeAllViews()
            val recordsMap = db.getRecordsByDate(today)
            for (sub in allSubjects) {
                val rec = recordsMap[sub.id]
                val row = LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL
                    setPadding(0, 12, 0, 12)
                    gravity = android.view.Gravity.CENTER_VERTICAL
                }
                val tvName = TextView(this).apply {
                    text = sub.name
                    textSize = 16f
                    setTextColor(ContextCompat.getColor(this@MainActivity, R.color.text_primary))
                    layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                }
                row.addView(tvName)

                fun makeBtn(label: String, status: String, activeColorRes: Int): TextView {
                    val isActive = rec?.status == status
                    return TextView(this).apply {
                        text = label
                        textSize = 13f
                        setPadding(24, 14, 24, 14)
                        setTextColor(if (isActive) ContextCompat.getColor(this@MainActivity, R.color.white) else ContextCompat.getColor(this@MainActivity, R.color.text_primary))
                        setBackgroundColor(
                            ContextCompat.getColor(
                                this@MainActivity,
                                if (isActive) activeColorRes else R.color.selected_row_bg
                            )
                        )
                        val lp = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT)
                        lp.marginStart = 10
                        layoutParams = lp
                        setOnClickListener {
                            db.markStatus(sub.id, today, if (isActive) AttendanceStatus.NONE else status)
                            rebuildRows()
                            loadSubjects()
                        }
                    }
                }

                row.addView(makeBtn("P", AttendanceStatus.PRESENT, R.color.present))
                row.addView(makeBtn("A", AttendanceStatus.ABSENT, R.color.absent))
                row.addView(makeBtn("HD", AttendanceStatus.HALF_DAY, R.color.half_day))
                container.addView(row)
            }
        }
        rebuildRows()

        val scroll = android.widget.ScrollView(this).apply { addView(container) }
        AlertDialog.Builder(this)
            .setTitle("Quick Attendance — $displayToday")
            .setView(scroll)
            .setPositiveButton("Done", null)
            .show()
    }

    private fun showAboutDialog() {
        AlertDialog.Builder(this)
            .setTitle("Self Attendance Pro")
            .setMessage(
                "Version 1.0.0\n\n" +
                    "• 100% Free & Ad-Free\n" +
                    "• Offline SQLite Storage\n" +
                    "• Calendar Attendance, Overtime, Shifts, Leaves & Notes\n" +
                    "• Salary Calculator & Detailed Stats\n" +
                    "• Free PDF & Excel Reports\n" +
                    "• Free Local JSON Backup & Restore\n" +
                    "• Home Screen Widget & Daily Reminders"
            )
            .setPositiveButton("OK", null)
            .show()
    }

    private fun showSubjectPopupMenu(anchor: View, subject: Subject) {
        val popup = PopupMenu(this, anchor)
        popup.menuInflater.inflate(R.menu.subject_edit_menu, popup.menu)
        popup.setOnMenuItemClickListener { item ->
            when (item.itemId) {
                R.id.sub_present_today -> {
                    db.markStatus(subject.id, todayDateStr(), AttendanceStatus.PRESENT)
                    loadSubjects()
                    Toast.makeText(this, "Marked Present today", Toast.LENGTH_SHORT).show()
                    true
                }
                R.id.sub_absent_today -> {
                    db.markStatus(subject.id, todayDateStr(), AttendanceStatus.ABSENT)
                    loadSubjects()
                    Toast.makeText(this, "Marked Absent today", Toast.LENGTH_SHORT).show()
                    true
                }
                R.id.sub_rename -> {
                    showRenameDialog(subject)
                    true
                }
                R.id.sub_reset -> {
                    AlertDialog.Builder(this)
                        .setTitle("Reset ${subject.name}?")
                        .setMessage("All attendance records for this subject will be cleared.")
                        .setPositiveButton("Reset") { _, _ ->
                            db.resetSubject(subject.id)
                            loadSubjects()
                        }
                        .setNegativeButton("Cancel", null)
                        .show()
                    true
                }
                R.id.sub_delete -> {
                    AlertDialog.Builder(this)
                        .setTitle("Delete ${subject.name}?")
                        .setMessage("This will permanently delete the subject and all its attendance data.")
                        .setPositiveButton("Delete") { _, _ ->
                            db.deleteSubject(subject.id)
                            loadSubjects()
                        }
                        .setNegativeButton("Cancel", null)
                        .show()
                    true
                }
                else -> false
            }
        }
        popup.show()
    }

    private data class SubjectUiItem(val subject: Subject, val percentage: Int)

    private inner class SubjectAdapter : RecyclerView.Adapter<SubjectAdapter.VH>() {
        private var items: List<SubjectUiItem> = emptyList()

        fun submitList(newItems: List<SubjectUiItem>) {
            items = newItems
            notifyDataSetChanged()
        }

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
            val view = LayoutInflater.from(parent.context).inflate(R.layout.subject_row, parent, false)
            return VH(view)
        }

        override fun onBindViewHolder(holder: VH, position: Int) {
            val item = items[position]
            holder.tvName.text = item.subject.name
            holder.progressBar.progress = item.percentage
            holder.tvPercent.text = "${item.percentage}%"

            holder.itemView.setOnClickListener {
                val intent = Intent(this@MainActivity, CalendarActivity::class.java).apply {
                    putExtra(CalendarActivity.EXTRA_SUBJECT_ID, item.subject.id)
                }
                startActivity(intent)
            }
            holder.itemView.setOnLongClickListener { v ->
                showSubjectPopupMenu(v, item.subject)
                true
            }
        }

        override fun getItemCount(): Int = items.size

        inner class VH(view: View) : RecyclerView.ViewHolder(view) {
            val tvName: TextView = view.findViewById(R.id.subject_name)
            val progressBar: ProgressBar = view.findViewById(R.id.subject_row_progressbar)
            val tvPercent: TextView = view.findViewById(R.id.subject_row_progress_percent)
        }
    }
}
