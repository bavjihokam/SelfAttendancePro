package com.selfattendance.pro.util

import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import androidx.core.content.FileProvider
import com.selfattendance.pro.db.AttendanceDbHelper
import com.selfattendance.pro.model.AttendanceStats
import com.selfattendance.pro.model.AttendanceStatus
import com.selfattendance.pro.model.Subject
import java.io.File
import java.io.FileOutputStream
import java.text.DecimalFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object ReportGenerator {

    private val numFmt = DecimalFormat("0.##")

    fun formatHours(hours: Double): String = numFmt.format(hours)

    fun generatePdf(
        context: Context,
        db: AttendanceDbHelper,
        subjects: List<Subject>,
        periodLabel: String,
        fromDate: String?,
        toDate: String?
    ): File {
        val dir = File(context.cacheDir, "reports").apply { mkdirs() }
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        val file = File(dir, "SelfAttendance_Report_$stamp.pdf")

        val doc = PdfDocument()
        val pageWidth = 595
        val pageHeight = 842
        var pageNum = 1
        var page = doc.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNum).create())
        var canvas = page.canvas

        val titlePaint = Paint().apply {
            color = Color.parseColor("#252827")
            textSize = 18f
            typeface = Typeface.create(Typeface.SERIF, Typeface.BOLD)
            isAntiAlias = true
        }
        val subTitlePaint = Paint().apply {
            color = Color.parseColor("#555555")
            textSize = 11f
            isAntiAlias = true
        }
        val headerBgPaint = Paint().apply {
            color = Color.parseColor("#252827")
        }
        val headerTextPaint = Paint().apply {
            color = Color.WHITE
            textSize = 11f
            typeface = Typeface.DEFAULT_BOLD
            isAntiAlias = true
        }
        val bodyPaint = Paint().apply {
            color = Color.BLACK
            textSize = 10.5f
            isAntiAlias = true
        }
        val boldPaint = Paint().apply {
            color = Color.BLACK
            textSize = 11f
            typeface = Typeface.DEFAULT_BOLD
            isAntiAlias = true
        }
        val linePaint = Paint().apply {
            color = Color.parseColor("#CCCCCC")
            strokeWidth = 0.8f
        }

        var y = 46f
        canvas.drawText("Self Attendance Pro — Attendance Report", 36f, y, titlePaint)
        y += 18f
        canvas.drawText(
            "Period: $periodLabel   |   Generated: ${SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.US).format(Date())}",
            36f, y, subTitlePaint
        )
        y += 22f

        fun ensureSpace(needed: Float) {
            if (y + needed > pageHeight - 40) {
                doc.finishPage(page)
                pageNum++
                page = doc.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNum).create())
                canvas = page.canvas
                y = 44f
            }
        }

        // Summary table header
        canvas.drawRect(36f, y, pageWidth - 36f, y + 22f, headerBgPaint)
        canvas.drawText("Subject / Work", 42f, y + 15f, headerTextPaint)
        canvas.drawText("P", 240f, y + 15f, headerTextPaint)
        canvas.drawText("A", 275f, y + 15f, headerTextPaint)
        canvas.drawText("HD", 310f, y + 15f, headerTextPaint)
        canvas.drawText("OT (hrs)", 350f, y + 15f, headerTextPaint)
        canvas.drawText("Leaves", 420f, y + 15f, headerTextPaint)
        canvas.drawText("%", 510f, y + 15f, headerTextPaint)
        y += 22f

        for (subject in subjects) {
            val recs = db.getRecordsForRange(subject.id, fromDate, toDate)
            val stats: AttendanceStats = db.computeStats(recs)
            ensureSpace(22f)
            canvas.drawText(subject.name.take(28), 42f, y + 15f, bodyPaint)
            canvas.drawText(stats.present.toString(), 240f, y + 15f, bodyPaint)
            canvas.drawText(stats.absent.toString(), 275f, y + 15f, bodyPaint)
            canvas.drawText(stats.halfDays.toString(), 310f, y + 15f, bodyPaint)
            canvas.drawText("${formatHours(stats.otHours)} (${stats.otDays}d)", 350f, y + 15f, bodyPaint)
            canvas.drawText((stats.totalLeaves + stats.holidays + stats.weekOffs).toString(), 420f, y + 15f, bodyPaint)
            canvas.drawText("${stats.percentage}%", 510f, y + 15f, boldPaint)
            y += 20f
            canvas.drawLine(36f, y, pageWidth - 36f, y, linePaint)
        }

        // Detailed day-by-day logs
        for (subject in subjects) {
            val recs = db.getRecordsForRange(subject.id, fromDate, toDate)
            if (recs.isEmpty()) continue
            ensureSpace(44f)
            y += 18f
            canvas.drawText("Detailed Log: ${subject.name}", 36f, y, boldPaint)
            y += 12f
            canvas.drawRect(36f, y, pageWidth - 36f, y + 20f, headerBgPaint)
            canvas.drawText("Date", 42f, y + 14f, headerTextPaint)
            canvas.drawText("Status", 135f, y + 14f, headerTextPaint)
            canvas.drawText("OT Hrs", 250f, y + 14f, headerTextPaint)
            canvas.drawText("Shift", 315f, y + 14f, headerTextPaint)
            canvas.drawText("Note", 375f, y + 14f, headerTextPaint)
            y += 20f

            for (r in recs) {
                ensureSpace(18f)
                canvas.drawText(r.date, 42f, y + 13f, bodyPaint)
                canvas.drawText(AttendanceStatus.displayName(r.status), 135f, y + 13f, bodyPaint)
                canvas.drawText(if (r.otHours > 0) formatHours(r.otHours) else "-", 250f, y + 13f, bodyPaint)
                canvas.drawText(if (r.shift.isNotEmpty()) r.shift else "-", 315f, y + 13f, bodyPaint)
                canvas.drawText(r.note.take(30), 375f, y + 13f, bodyPaint)
                y += 17f
                canvas.drawLine(36f, y, pageWidth - 36f, y, linePaint)
            }
        }

        doc.finishPage(page)
        FileOutputStream(file).use { doc.writeTo(it) }
        doc.close()
        return file
    }

    fun generateExcel(
        context: Context,
        db: AttendanceDbHelper,
        subjects: List<Subject>,
        periodLabel: String,
        fromDate: String?,
        toDate: String?
    ): File {
        val dir = File(context.cacheDir, "reports").apply { mkdirs() }
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        val file = File(dir, "SelfAttendance_Report_$stamp.xls")

        fun esc(s: String): String =
            s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")

        val sb = StringBuilder()
        sb.append(
            """
            <html xmlns:x="urn:schemas-microsoft-com:office:excel">
            <head><meta charset="UTF-8"><style>
            table { border-collapse: collapse; width: 100%; font-family: Arial, sans-serif; }
            th { background-color: #252827; color: #FFFFFF; padding: 6px; border: 1px solid #444; }
            td { padding: 5px; border: 1px solid #CCCCCC; }
            </style></head><body>
            <h2>Self Attendance Pro — Report (${esc(periodLabel)})</h2>
            <h3>Summary</h3>
            <table>
            <tr><th>Subject</th><th>Present</th><th>Absent</th><th>Half Days</th><th>OT Hours</th><th>OT Days</th><th>Holidays</th><th>Week Off</th><th>Leaves</th><th>Percentage</th></tr>
            """.trimIndent()
        )
        for (subject in subjects) {
            val recs = db.getRecordsForRange(subject.id, fromDate, toDate)
            val st = db.computeStats(recs)
            sb.append(
                "<tr><td>${esc(subject.name)}</td><td>${st.present}</td><td>${st.absent}</td>" +
                    "<td>${st.halfDays}</td><td>${formatHours(st.otHours)}</td><td>${st.otDays}</td>" +
                    "<td>${st.holidays}</td><td>${st.weekOffs}</td><td>${st.totalLeaves}</td>" +
                    "<td><b>${st.percentage}%</b></td></tr>"
            )
        }
        sb.append("</table><br/><h3>Detailed Attendance Log</h3><table>")
        sb.append("<tr><th>Subject</th><th>Date</th><th>Status</th><th>OT Hours</th><th>Shift</th><th>Note</th></tr>")
        for (subject in subjects) {
            val recs = db.getRecordsForRange(subject.id, fromDate, toDate)
            for (r in recs) {
                sb.append(
                    "<tr><td>${esc(subject.name)}</td><td>${esc(r.date)}</td>" +
                        "<td>${esc(AttendanceStatus.displayName(r.status))}</td>" +
                        "<td>${if (r.otHours > 0) formatHours(r.otHours) else "0"}</td>" +
                        "<td>${esc(r.shift)}</td><td>${esc(r.note)}</td></tr>"
                )
            }
        }
        sb.append("</table></body></html>")

        file.writeText(sb.toString(), Charsets.UTF_8)
        return file
    }

    fun shareFile(context: Context, file: File, mimeType: String, chooserTitle: String) {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, chooserTitle))
    }
}
