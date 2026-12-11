package com.incomebalance.personal.ui

import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import com.incomebalance.core.DateLabels
import com.incomebalance.core.Money
import com.incomebalance.personal.data.PersonalSnapshot
import com.incomebalance.personal.report.ReportPdf
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

enum class ReportPeriod(val label: String) {
    MONTH("මේ මාසය"),
    YEAR("මේ අවුරුද්ද"),
    ALL("සියල්ල")
}

@Composable
fun ReportsScreen(snapshot: PersonalSnapshot) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var period by rememberSaveable { mutableStateOf(ReportPeriod.MONTH) }
    var pendingFile by remember { mutableStateOf<File?>(null) }
    val today = LocalDate.now()
    val range = when (period) {
        ReportPeriod.MONTH -> today.withDayOfMonth(1) to today.withDayOfMonth(today.lengthOfMonth())
        ReportPeriod.YEAR -> today.withDayOfYear(1) to today.withDayOfYear(today.lengthOfYear())
        ReportPeriod.ALL -> null to null
    }
    val from = range.first
    val to = range.second
    fun dateOf(ts: Long): LocalDate = Instant.ofEpochMilli(ts).atZone(ZoneId.systemDefault()).toLocalDate()
    fun inRange(d: LocalDate): Boolean = (from == null || !d.isBefore(from)) && (to == null || !d.isAfter(to))

    val txns = snapshot.transactions.filter { inRange(dateOf(it.occurredAt)) }
    val bankIncome = txns.filter { it.type == "INCOME" }.sumOf { it.amount }
    val bankExpense = txns.filter { it.type == "EXPENSE" }.sumOf { it.amount }
    val projects = snapshot.projects.filter { inRange(runCatching { LocalDate.parse(it.date) }.getOrDefault(LocalDate.MIN)) }
    val paidInRange = snapshot.payments.filter { it.verified && inRange(runCatching { LocalDate.parse(it.date) }.getOrDefault(LocalDate.MIN)) }.sumOf { it.amount }
    val otherIncome = snapshot.otherIncomes.filter { inRange(runCatching { LocalDate.parse(it.date) }.getOrDefault(LocalDate.MIN)) }.sumOf { it.amount }
    val cats = txns.filter { it.type == "EXPENSE" }.groupBy { it.category.ifBlank { "වෙනත්" } }.mapValues { e -> e.value.sumOf { it.amount } }.toList().sortedByDescending { it.second }.take(6)
    val maxCat = cats.maxOfOrNull { it.second } ?: 1.0
    val bars = monthRange(6).map { mk ->
        val t = snapshot.transactions.filter { dateOf(it.occurredAt).toString().take(7) == mk }
        MonthBar(mk.substring(5).trimStart('0'), t.filter { it.type == "INCOME" }.sumOf { it.amount }, t.filter { it.type == "EXPENSE" }.sumOf { it.amount })
    }
    val periodLabel = when (period) {
        ReportPeriod.MONTH -> DateLabels.monthLabel(today.toString().take(7))
        ReportPeriod.YEAR -> today.year.toString()
        ReportPeriod.ALL -> "සියලු කාලය"
    }

    val saveLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/pdf")) { uri ->
        val file = pendingFile
        if (uri != null && file != null) {
            scope.launch(Dispatchers.IO) {
                runCatching { context.contentResolver.openOutputStream(uri)?.use { out -> file.inputStream().use { it.copyTo(out) } } }
                withContext(Dispatchers.Main) { Toast.makeText(context, "PDF සුරකින ලදී", Toast.LENGTH_SHORT).show() }
            }
        }
        pendingFile = null
    }

    fun generate(share: Boolean) {
        scope.launch(Dispatchers.IO) {
            val file = ReportPdf.generate(context, snapshot, "Financial report • $periodLabel", from, to)
            withContext(Dispatchers.Main) {
                if (share) sharePdf(context, file)
                else { pendingFile = file; saveLauncher.launch(file.name) }
            }
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Text("වාර්තා සහ විශ්ලේෂණ", style = MaterialTheme.typography.titleLarge, color = Ink)
            Text("ආදායම්, වියදම් සහ project ආදායම් එකට බලන්න", style = MaterialTheme.typography.labelSmall, color = Muted)
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                ReportPeriod.entries.forEach { p ->
                    FilterChip(selected = period == p, onClick = { period = p }, label = { Text(p.label) })
                }
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                MetricTile("බැංකු ආදායම", Money.format(bankIncome), IncomeGreen, Modifier.weight(1f))
                MetricTile("බැංකු වියදම", Money.format(bankExpense), ExpenseRed, Modifier.weight(1f))
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                MetricTile("Max ලැබුණා", Money.format(paidInRange), Amber, Modifier.weight(1f))
                MetricTile("වෙනත් ආදායම", Money.format(otherIncome), Color(0xFF2563EB), Modifier.weight(1f))
            }
        }
        item {
            Surface(color = Color.White, shape = RoundedCornerShape(18.dp), border = BorderStroke(1.dp, CardBorder)) {
                Column(Modifier.padding(14.dp)) {
                    Text("මාස 6ක බැංකු ප්‍රවණතාව", style = MaterialTheme.typography.titleMedium, color = Ink)
                    Spacer(Modifier.height(4.dp))
                    MonthlyBarChart(bars, Modifier.fillMaxWidth())
                }
            }
        }
        item {
            Surface(color = Color.White, shape = RoundedCornerShape(18.dp), border = BorderStroke(1.dp, CardBorder)) {
                Column(Modifier.padding(14.dp)) {
                    Text("වියදම් වර්ග", style = MaterialTheme.typography.titleMedium, color = Ink)
                    Spacer(Modifier.height(8.dp))
                    if (cats.isEmpty()) {
                        Text("මේ කාලයට වියදම් නැත", style = MaterialTheme.typography.bodyMedium, color = Muted)
                    } else {
                        cats.forEach { (name, value) ->
                            Column(Modifier.padding(vertical = 5.dp)) {
                                Row {
                                    Text(name, style = MaterialTheme.typography.bodyMedium, color = Ink, modifier = Modifier.weight(1f))
                                    Text(Money.format(value), style = MaterialTheme.typography.labelLarge, color = Muted)
                                }
                                Spacer(Modifier.height(4.dp))
                                LinearProgressIndicator(
                                    progress = { (value / maxCat).toFloat() },
                                    modifier = Modifier.fillMaxWidth().height(5.dp),
                                    color = Amber,
                                    trackColor = Color(0xFFF1F5F9)
                                )
                            }
                        }
                    }
                }
            }
        }
        item {
            Surface(color = Color(0xFFF0FDFA), shape = RoundedCornerShape(16.dp), border = BorderStroke(1.dp, Color(0xFF99F6E4))) {
                Column(Modifier.padding(14.dp)) {
                    Text("PDF වාර්තාව", style = MaterialTheme.typography.titleMedium, color = Teal)
                    Text("$periodLabel • බැංකු ගනුදෙනු, Max projects, වෙනත් ආදායම් සහ වියදම් වර්ග", style = MaterialTheme.typography.bodyMedium, color = Color(0xFF115E59))
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = { generate(false) }, modifier = Modifier.weight(1f)) {
                            Text("PDF සුරකින්න")
                        }
                        OutlinedButton(onClick = { generate(true) }, modifier = Modifier.weight(1f)) {
                            Icon(Icons.Filled.Share, null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Share")
                        }
                    }
                }
            }
        }
        item {
            Text(
                "PDF එකේ ඔබේ පෞද්ගලික බැංකු ගනුදෙනු ඇතුළත් වේ. එය අවශ්‍ය පුද්ගලයාට පමණක් share කරන්න.",
                style = MaterialTheme.typography.labelSmall, color = Color(0xFF94A3B8), modifier = Modifier.padding(bottom = 8.dp)
            )
        }
    }
}

private fun sharePdf(context: Context, file: File) {
    val uri = FileProvider.getUriForFile(context, context.packageName + ".files", file)
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "application/pdf"
        putExtra(Intent.EXTRA_STREAM, uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    context.startActivity(Intent.createChooser(intent, "PDF share"))
}
