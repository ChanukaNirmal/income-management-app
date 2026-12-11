package com.incomebalance.personal.report

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import com.incomebalance.core.DateLabels
import com.incomebalance.core.Money
import com.incomebalance.personal.data.PersonalSnapshot
import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.min

object ReportPdf {
    private const val PAGE_W = 595
    private const val PAGE_H = 842
    private const val MARGIN = 40f

    fun generate(context: Context, snapshot: PersonalSnapshot, title: String, from: LocalDate?, to: LocalDate?): File {
        val dir = File(context.filesDir, "reports").apply { mkdirs() }
        val stamp = DateTimeFormatter.ofPattern("yyyyMMdd_HHmm", Locale.US).format(java.time.LocalDateTime.now())
        val file = File(dir, "Income_Report_$stamp.pdf")

        val document = PdfDocument()
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        var pageNumber = 1
        var page = document.startPage(PdfDocument.PageInfo.Builder(PAGE_W, PAGE_H, pageNumber).create())
        var canvas = page.canvas
        var y = 48f

        fun newPage() {
            document.finishPage(page)
            pageNumber++
            page = document.startPage(PdfDocument.PageInfo.Builder(PAGE_W, PAGE_H, pageNumber).create())
            canvas = page.canvas
            y = 52f
        }

        fun ensure(space: Float) { if (y + space > PAGE_H - 50) newPage() }

        fun text(value: String, size: Float, color: Int = Color.rgb(30, 41, 59), bold: Boolean = false, x: Float = MARGIN) {
            paint.textSize = size
            paint.color = color
            paint.typeface = if (bold) Typeface.create(Typeface.DEFAULT, Typeface.BOLD) else Typeface.DEFAULT
            canvas.drawText(value, x, y, paint)
        }

        fun line(x1: Float, y1: Float, x2: Float, y2: Float) {
            paint.color = Color.rgb(226, 232, 240)
            paint.strokeWidth = 0.7f
            canvas.drawLine(x1, y1, x2, y2, paint)
        }

        fun wrapped(value: String, size: Float, maxWidth: Float, bold: Boolean = false) {
            paint.textSize = size
            paint.color = Color.rgb(30, 41, 59)
            paint.typeface = if (bold) Typeface.create(Typeface.DEFAULT, Typeface.BOLD) else Typeface.DEFAULT
            val words = value.split(" ")
            var lineText = ""
            words.forEach { w ->
                val test = if (lineText.isEmpty()) w else "$lineText $w"
                if (paint.measureText(test) > maxWidth && lineText.isNotEmpty()) {
                    ensure(size + 7f)
                    canvas.drawText(lineText, MARGIN, y, paint)
                    y += size + 5f
                    lineText = w
                } else lineText = test
            }
            if (lineText.isNotEmpty()) {
                ensure(size + 7f)
                canvas.drawText(lineText, MARGIN, y, paint)
                y += size + 5f
            }
        }

        val dateFmt = DateTimeFormatter.ofPattern("dd MMM yyyy", Locale.ENGLISH)
        fun dateOf(ts: Long): LocalDate = Instant.ofEpochMilli(ts).atZone(ZoneId.systemDefault()).toLocalDate()
        fun inRange(d: LocalDate): Boolean = (from == null || !d.isBefore(from)) && (to == null || !d.isAfter(to))

        // Header band
        paint.color = Color.rgb(15, 118, 110)
        canvas.drawRect(0f, 0f, PAGE_W.toFloat(), 18f, paint)
        text("INCOME BALANCE", 10f, Color.rgb(15, 118, 110), bold = true)
        y += 26f
        text(title, 23f, Color.rgb(15, 23, 42), bold = true)
        y += 22f
        text("Personal finance & project income report  |  Generated " + dateFmt.format(LocalDate.now()), 9f, Color.rgb(100, 116, 139))
        y += 26f

        val txns = snapshot.transactions.filter { inRange(dateOf(it.occurredAt)) }
        val bankIncome = txns.filter { it.type == "INCOME" }.sumOf { it.amount }
        val bankExpense = txns.filter { it.type == "EXPENSE" }.sumOf { it.amount }
        val projects = snapshot.projects.filter { inRange(runCatching { LocalDate.parse(it.date) }.getOrDefault(LocalDate.MIN)) }
        val paidInRange = snapshot.payments
            .filter { it.verified && inRange(runCatching { LocalDate.parse(it.date) }.getOrDefault(LocalDate.MIN)) }
            .sumOf { it.amount }
        val otherIncome = snapshot.otherIncomes.filter { inRange(runCatching { LocalDate.parse(it.date) }.getOrDefault(LocalDate.MIN)) }.sumOf { it.amount }

        // Summary cards
        val cardW = (PAGE_W - MARGIN * 2 - 18f) / 2f
        val cardH = 64f
        fun card(x: Float, yy: Float, label: String, value: String, accent: Int) {
            paint.color = Color.rgb(248, 250, 252)
            canvas.drawRoundRect(x, yy, x + cardW, yy + cardH, 8f, 8f, paint)
            paint.color = accent
            canvas.drawRect(x, yy, x + 4f, yy + cardH, paint)
            paint.color = Color.rgb(100, 116, 139)
            paint.textSize = 9f
            paint.typeface = Typeface.DEFAULT
            canvas.drawText(label, x + 14f, yy + 21f, paint)
            paint.color = Color.rgb(15, 23, 42)
            paint.textSize = 16f
            paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            canvas.drawText(value, x + 14f, yy + 46f, paint)
        }

        card(MARGIN, y, "Bank credits", Money.format(bankIncome), Color.rgb(16, 185, 129))
        card(MARGIN + cardW + 18f, y, "Bank debits", Money.format(bankExpense), Color.rgb(239, 68, 68))
        y += cardH + 12f
        card(MARGIN, y, "Max projects billed", Money.format(projects.sumOf { it.amount }), Color.rgb(245, 158, 11))
        card(MARGIN + cardW + 18f, y, "Other income", Money.format(otherIncome), Color.rgb(59, 130, 246))
        y += cardH + 12f
        card(MARGIN, y, "Max payments received", Money.format(paidInRange), Color.rgb(16, 185, 129))
        card(MARGIN + cardW + 18f, y, "Still owed", Money.format(snapshot.due), Color.rgb(217, 119, 6))
        y += cardH + 28f

        // Monthly breakdown
        ensure(150f)
        text("Monthly bank cash flow", 14f, Color.rgb(15, 23, 42), bold = true)
        y += 16f
        line(MARGIN, y, PAGE_W - MARGIN, y)
        y += 18f
        paint.textSize = 9f; paint.color = Color.rgb(100, 116, 139); paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        canvas.drawText("MONTH", MARGIN, y, paint)
        canvas.drawText("INCOME", 220f, y, paint)
        canvas.drawText("EXPENSE", 340f, y, paint)
        canvas.drawText("NET", 470f, y, paint)
        y += 14f
        line(MARGIN, y, PAGE_W - MARGIN, y)
        y += 16f

        val months = (txns.map { dateOf(it.occurredAt).toString().take(7) } + projects.map { it.date.take(7) } + snapshot.otherIncomes.map { it.date.take(7) }).distinct().sortedDescending().take(8)
        val monthList = if (months.isEmpty()) listOf(LocalDate.now().toString().take(7)) else months
        monthList.forEach { mk ->
            ensure(22f)
            val mi = txns.filter { dateOf(it.occurredAt).toString().startsWith(mk) && it.type == "INCOME" }.sumOf { it.amount }
            val me = txns.filter { dateOf(it.occurredAt).toString().startsWith(mk) && it.type == "EXPENSE" }.sumOf { it.amount }
            paint.textSize = 9.5f; paint.typeface = Typeface.DEFAULT; paint.color = Color.rgb(51, 65, 85)
            canvas.drawText(DateLabels.monthLabel(mk), MARGIN, y, paint)
            canvas.drawText(Money.format(mi), 220f, y, paint)
            canvas.drawText(Money.format(me), 340f, y, paint)
            paint.color = if (mi - me >= 0) Color.rgb(16, 185, 129) else Color.rgb(239, 68, 68)
            canvas.drawText(Money.format(mi - me), 470f, y, paint)
            y += 17f
            line(MARGIN, y - 4f, PAGE_W - MARGIN, y - 4f)
        }
        y += 18f

        // Expense categories
        val expenseCats = txns.filter { it.type == "EXPENSE" }.groupBy { it.category.ifBlank { "Other" } }.mapValues { e -> e.value.sumOf { it.amount } }.toList().sortedByDescending { it.second }.take(8)
        if (expenseCats.isNotEmpty()) {
            ensure(120f)
            text("Expense categories", 14f, Color.rgb(15, 23, 42), bold = true)
            y += 16f
            expenseCats.forEach { (cat, amount) ->
                ensure(20f)
                paint.textSize = 9.5f; paint.typeface = Typeface.DEFAULT; paint.color = Color.rgb(51, 65, 85)
                canvas.drawText(cat.take(34), MARGIN, y, paint)
                paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                val v = Money.format(amount)
                canvas.drawText(v, PAGE_W - MARGIN - paint.measureText(v), y, paint)
                y += 16f
            }
            y += 16f
        }

        // Project table
        if (projects.isNotEmpty()) {
            ensure(80f)
            text("Max Advertising projects", 14f, Color.rgb(15, 23, 42), bold = true)
            y += 16f
            line(MARGIN, y, PAGE_W - MARGIN, y); y += 16f
            tableHeader(canvas, paint, y, "DATE", "DESCRIPTION", "AMOUNT", "SOURCE")
            y += 15f
            projects.sortedByDescending { it.date }.forEach { p ->
                ensure(24f)
                paint.typeface = Typeface.DEFAULT; paint.textSize = 9f; paint.color = Color.rgb(51, 65, 85)
                canvas.drawText(DateLabels.shortDate(p.date), MARGIN, y, paint)
                canvas.drawText(p.description.take(34), 120f, y, paint)
                val amt = Money.plain(p.amount)
                canvas.drawText(amt, 390f - paint.measureText(amt), y, paint)
                paint.color = if (p.imported) Color.rgb(100, 116, 139) else Color.rgb(15, 118, 110)
                canvas.drawText(if (p.imported) "IMPORT" else "NEW", 440f, y, paint)
                y += 16f
                line(MARGIN, y - 4f, PAGE_W - MARGIN, y - 4f)
            }
            y += 16f
        }

        // Other income table
        if (snapshot.otherIncomes.isNotEmpty()) {
            val others = snapshot.otherIncomes.filter { inRange(runCatching { LocalDate.parse(it.date) }.getOrDefault(LocalDate.MIN)) }
            if (others.isNotEmpty()) {
                ensure(80f)
                text("Other income", 14f, Color.rgb(15, 23, 42), bold = true)
                y += 16f
                line(MARGIN, y, PAGE_W - MARGIN, y); y += 16f
                tableHeader(canvas, paint, y, "DATE", "SOURCE", "AMOUNT", "DETAILS")
                y += 15f
                others.sortedByDescending { it.date }.forEach { o ->
                    ensure(24f)
                    paint.typeface = Typeface.DEFAULT; paint.textSize = 9f; paint.color = Color.rgb(51, 65, 85)
                    canvas.drawText(DateLabels.shortDate(o.date), MARGIN, y, paint)
                    canvas.drawText(o.source.take(24), 120f, y, paint)
                    val amt = Money.plain(o.amount)
                    canvas.drawText(amt, 390f - paint.measureText(amt), y, paint)
                    canvas.drawText(o.description.take(24), 440f, y, paint)
                    y += 16f
                    line(MARGIN, y - 4f, PAGE_W - MARGIN, y - 4f)
                }
            }
        }

        // Footer
        ensure(32f)
        y += 12f
        paint.textSize = 7.5f; paint.color = Color.rgb(148, 163, 184); paint.typeface = Typeface.DEFAULT
        canvas.drawText("Personal bank details and other income stay on this device. Only Max project/payment status is shared with the agency app.", MARGIN, y, paint)
        canvas.drawText("Generated locally by Income Balance  •  Page $pageNumber", MARGIN, PAGE_H - 24f, paint)

        document.finishPage(page)
        file.outputStream().use { document.writeTo(it) }
        document.close()
        return file
    }

    private fun tableHeader(canvas: Canvas, paint: Paint, y: Float, a: String, b: String, c: String, d: String) {
        paint.textSize = 8f; paint.color = Color.rgb(100, 116, 139); paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        canvas.drawText(a, MARGIN, y, paint)
        canvas.drawText(b, 120f, y, paint)
        canvas.drawText(c, 330f, y, paint)
        canvas.drawText(d, 440f, y, paint)
    }
}
