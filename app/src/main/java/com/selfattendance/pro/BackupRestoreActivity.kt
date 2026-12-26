package com.selfattendance.pro

import android.app.AlertDialog
import android.net.Uri
import android.os.Bundle
import android.widget.Button
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.Toolbar
import com.selfattendance.pro.db.AttendanceDbHelper
import com.selfattendance.pro.util.Prefs
import com.selfattendance.pro.util.ReportGenerator
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class BackupRestoreActivity : AppCompatActivity() {

    private lateinit var db: AttendanceDbHelper
    private lateinit var prefs: Prefs
    private lateinit var tvStats: TextView

    private val createBackupLauncher =
        registerForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri: Uri? ->
            if (uri != null) writeBackupToUri(uri)
        }

    private val openBackupLauncher =
        registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
            if (uri != null) confirmRestoreFromUri(uri)
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_backup_restore)

        db = AttendanceDbHelper.getInstance(this)
        prefs = Prefs(this)

        val toolbar = findViewById<Toolbar>(R.id.toolbar_backup)
        setSupportActionBar(toolbar)
        toolbar.setNavigationOnClickListener { finish() }

        tvStats = findViewById(R.id.tv_backup_stats)

        findViewById<Button>(R.id.btn_export_backup).setOnClickListener {
            val stamp = SimpleDateFormat("yyyyMMdd_HHmm", Locale.US).format(Date())
            createBackupLauncher.launch("SelfAttendancePro_Backup_$stamp.json")
        }

        findViewById<Button>(R.id.btn_share_backup).setOnClickListener {
            try {
                val dir = File(cacheDir, "reports").apply { mkdirs() }
                val stamp = SimpleDateFormat("yyyyMMdd_HHmm", Locale.US).format(Date())
                val file = File(dir, "SelfAttendancePro_Backup_$stamp.json")
                file.writeText(db.exportToJson(), Charsets.UTF_8)
                markBackupNow()
                ReportGenerator.shareFile(this, file, "application/json", "Share Attendance Backup")
            } catch (e: Exception) {
                Toast.makeText(this, "Backup failed: ${e.message}", Toast.LENGTH_LONG).show()
            }
        }

        findViewById<Button>(R.id.btn_import_backup).setOnClickListener {
            openBackupLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
        }

        refreshStats()
    }

    private fun markBackupNow() {
        prefs.lastBackupTime = SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.US).format(Date())
        refreshStats()
    }

    private fun refreshStats() {
        val subCount = db.getAllSubjects().size
        val recCount = db.getTotalRecordsCount()
        tvStats.text =
            "Subjects : $subCount\n" +
                "Attendance Records : $recCount\n" +
                "Last Backup : ${prefs.lastBackupTime}"
    }

    private fun writeBackupToUri(uri: Uri) {
        try {
            val json = db.exportToJson()
            contentResolver.openOutputStream(uri)?.use { out ->
                out.write(json.toByteArray(Charsets.UTF_8))
            }
            markBackupNow()
            Toast.makeText(this, "Backup saved successfully!", Toast.LENGTH_LONG).show()
        } catch (e: Exception) {
            Toast.makeText(this, "Save failed: ${e.message}", Toast.LENGTH_LONG).show()
        }
    }

    private fun confirmRestoreFromUri(uri: Uri) {
        AlertDialog.Builder(this)
            .setTitle("Restore Attendance Data?")
            .setMessage("Choose whether to replace existing data or merge with your current records.")
            .setPositiveButton("Replace All") { _, _ -> performRestore(uri, replace = true) }
            .setNeutralButton("Merge") { _, _ -> performRestore(uri, replace = false) }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun performRestore(uri: Uri, replace: Boolean) {
        try {
            val json = contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                ?: throw IllegalStateException("Could not read file")
            val (subs, recs) = db.importFromJson(json, replaceExisting = replace)
            refreshStats()
            AttendanceWidgetProvider.refreshAllWidgets(this)
            Toast.makeText(this, "Restored $subs subjects & $recs records!", Toast.LENGTH_LONG).show()
        } catch (e: Exception) {
            Toast.makeText(this, "Restore failed: ${e.message}", Toast.LENGTH_LONG).show()
        }
    }
}
