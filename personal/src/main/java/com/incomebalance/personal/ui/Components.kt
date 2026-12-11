package com.incomebalance.personal.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.incomebalance.core.DateLabels
import com.incomebalance.core.Money
import com.incomebalance.core.ProjectStatus
import com.incomebalance.personal.data.BankMessage
import com.incomebalance.personal.data.Txn
import android.graphics.Paint
import android.graphics.Typeface
import java.time.LocalDate
import kotlin.math.max

data class MonthBar(val label: String, val income: Double, val expense: Double)

@Composable
fun BalanceHero(balance: Double, income: Double, expense: Double, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(26.dp))
            .background(Brush.linearGradient(listOf(Color(0xFF115E59), Color(0xFF0F766E), Color(0xFF0D9488))))
            .padding(22.dp)
    ) {
        Column {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Surface(color = Color.White.copy(alpha = 0.13f), shape = RoundedCornerShape(8.dp)) {
                    Text("BANK", modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp), color = Color.White.copy(alpha = 0.9f), style = MaterialTheme.typography.labelSmall)
                }
                Spacer(Modifier.width(8.dp))
                Text("බැංකු ශේෂය", color = Color.White.copy(alpha = 0.75f), style = MaterialTheme.typography.bodyMedium)
            }
            Spacer(Modifier.height(10.dp))
            Text(Money.format(balance), color = Color.White, style = MaterialTheme.typography.displaySmall, maxLines = 1)
            Spacer(Modifier.height(20.dp))
            Row(Modifier.fillMaxWidth()) {
                Column(Modifier.weight(1f)) {
                    Text("මේ මාසයේ ආදායම", color = Color.White.copy(alpha = 0.65f), style = MaterialTheme.typography.labelSmall)
                    Spacer(Modifier.height(4.dp))
                    Text(Money.format(income), color = Color(0xFFA7F3D0), style = MaterialTheme.typography.titleMedium)
                }
                Box(Modifier.width(1.dp).height(34.dp).background(Color.White.copy(alpha = 0.18f)))
                Spacer(Modifier.width(16.dp))
                Column(Modifier.weight(1f)) {
                    Text("මේ මාසයේ වියදම", color = Color.White.copy(alpha = 0.65f), style = MaterialTheme.typography.labelSmall)
                    Spacer(Modifier.height(4.dp))
                    Text(Money.format(expense), color = Color(0xFFFECACA), style = MaterialTheme.typography.titleMedium)
                }
            }
        }
    }
}

@Composable
fun SectionHeader(title: String, action: String? = null, onAction: (() -> Unit)? = null) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(title, style = MaterialTheme.typography.titleMedium, color = Ink, modifier = Modifier.weight(1f))
        if (action != null) TextButton(onClick = { onAction?.invoke() }) { Text(action, color = Teal) }
    }
}

@Composable
fun MetricTile(label: String, value: String, color: Color, modifier: Modifier = Modifier, icon: String? = null) {
    Surface(modifier = modifier, color = Color.White, shape = RoundedCornerShape(16.dp), border = androidx.compose.foundation.BorderStroke(1.dp, CardBorder)) {
        Column(Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (icon != null) {
                    Box(Modifier.size(7.dp).clip(CircleShape).background(color))
                    Spacer(Modifier.width(6.dp))
                }
                Text(label, color = Muted, style = MaterialTheme.typography.labelSmall, maxLines = 1)
            }
            Spacer(Modifier.height(7.dp))
            Text(value, color = color, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
fun StatusBadge(status: ProjectStatus) {
    val (bg, fg, label) = when (status) {
        ProjectStatus.DUE -> Triple(Color(0xFFF1F5F9), Color(0xFF475569), "ගෙවීමට ඇත")
        ProjectStatus.CLAIMED -> Triple(Color(0xFFFEF3C7), Color(0xFFB45309), "තහවුරු කරමින්")
        ProjectStatus.VERIFIED -> Triple(Color(0xFFD1FAE5), Color(0xFF047857), "ලැබුණා")
    }
    Surface(color = bg, shape = RoundedCornerShape(7.dp)) {
        Text(label, modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp), color = fg, style = MaterialTheme.typography.labelSmall, maxLines = 1)
    }
}

@Composable
fun TransactionRow(txn: Txn, modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth().padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        val income = txn.type == "INCOME"
        Box(
            Modifier.size(40.dp).clip(CircleShape)
                .background(if (income) Color(0xFFD1FAE5) else Color(0xFFFEE2E2)),
            contentAlignment = Alignment.Center
        ) {
            Text(if (income) "↓" else "↑", color = if (income) IncomeGreen else ExpenseRed, fontWeight = FontWeight.Bold, fontSize = 20.sp)
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(txn.description, style = MaterialTheme.typography.bodyLarge, color = Ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                DateLabels.date(txn.occurredAt) + " • " + if (txn.source == "SMS") "බැංකු SMS" else if (txn.source == "MANUAL") "Manual" else "Project",
                style = MaterialTheme.typography.labelSmall, color = Muted
            )
        }
        Text(
            (if (income) "+ " else "- ") + Money.format(txn.amount),
            color = if (income) IncomeGreen else ExpenseRed,
            style = MaterialTheme.typography.titleMedium,
            maxLines = 1
        )
    }
}

@Composable
fun BankBubble(message: BankMessage, modifier: Modifier = Modifier) {
    val parsed = message.parsedType
    val income = parsed == "INCOME"
    Row(modifier.fillMaxWidth().padding(vertical = 7.dp), verticalAlignment = Alignment.Top) {
        Box(
            Modifier.size(34.dp).clip(CircleShape).background(Color(0xFFE2E8F0)),
            contentAlignment = Alignment.Center
        ) { Text(message.bank.take(1).uppercase(), color = Color(0xFF475569), fontWeight = FontWeight.Bold, fontSize = 14.sp) }
        Spacer(Modifier.width(8.dp))
        Column(Modifier.weight(1f)) {
            Text(message.bank + "  •  " + DateLabels.date(message.receivedAt) + " " + DateLabels.time(message.receivedAt), style = MaterialTheme.typography.labelSmall, color = Muted)
            Spacer(Modifier.height(4.dp))
            Surface(
                color = if (parsed == null) Color(0xFFF1F5F9) else if (income) Color(0xFFECFDF5) else Color(0xFFFFF1F2),
                shape = RoundedCornerShape(topStart = 4.dp, topEnd = 16.dp, bottomEnd = 16.dp, bottomStart = 16.dp),
                border = androidx.compose.foundation.BorderStroke(1.dp, if (income) Color(0xFFA7F3D0) else if (parsed == null) CardBorder else Color(0xFFFECDD3))
            ) {
                Column(Modifier.padding(horizontal = 13.dp, vertical = 10.dp)) {
                    Text(message.body, style = MaterialTheme.typography.bodyMedium, color = Ink)
                    if (message.amount != null && parsed != null) {
                        Spacer(Modifier.height(8.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Surface(color = if (income) Color(0xFFD1FAE5) else Color(0xFFFEE2E2), shape = RoundedCornerShape(6.dp)) {
                                Text(
                                    (if (income) "+ " else "- ") + Money.format(message.amount),
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                                    color = if (income) IncomeGreen else ExpenseRed,
                                    style = MaterialTheme.typography.labelSmall
                                )
                            }
                            if (message.matchedPaymentId != null) {
                                Spacer(Modifier.width(6.dp))
                                Text("Max payment එකට match විය", style = MaterialTheme.typography.labelSmall, color = Teal)
                            }
                        }
                    } else {
                        Spacer(Modifier.height(6.dp))
                        Text("මෙය ගනුදෙනුවක් ලෙස හඳුනාගැනීමට නොහැකි විය", style = MaterialTheme.typography.labelSmall, color = Muted)
                    }
                }
            }
        }
    }
}

@Composable
fun EmptyState(title: String, message: String, icon: String = "✦") {
    Column(Modifier.fillMaxWidth().padding(vertical = 44.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(58.dp).clip(CircleShape).background(TealSoft), contentAlignment = Alignment.Center) {
            Text(icon, color = Teal, fontSize = 24.sp)
        }
        Spacer(Modifier.height(12.dp))
        Text(title, style = MaterialTheme.typography.titleMedium, color = Ink)
        Spacer(Modifier.height(4.dp))
        Text(message, style = MaterialTheme.typography.bodyMedium, color = Muted)
    }
}

@Composable
fun MonthlyBarChart(data: List<MonthBar>, modifier: Modifier = Modifier) {
    val density = LocalDensity.current
    val labelPaint = remember { Paint(Paint.ANTI_ALIAS_FLAG).apply { typeface = Typeface.DEFAULT; textAlign = Paint.Align.CENTER } }
    val valuePaint = remember { Paint(Paint.ANTI_ALIAS_FLAG).apply { typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD); textAlign = Paint.Align.CENTER } }
    val maxValue = max(1.0, data.maxOfOrNull { max(it.income, it.expense) } ?: 1.0)
    Column(modifier) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            LegendDot(Color(0xFF0F766E), "ආදායම")
            Spacer(Modifier.width(14.dp))
            LegendDot(Color(0xFFF59E0B), "වියදම")
        }
        Spacer(Modifier.height(10.dp))
        Canvas(Modifier.fillMaxWidth().height(170.dp)) {
            val chartH = size.height - 26.dp.toPx()
            val chartW = size.width
            val slot = chartW / data.size.coerceAtLeast(1)
            val barW = (slot * 0.26f).coerceAtMost(18.dp.toPx())
            val grid = Paint().apply { color = android.graphics.Color.rgb(226, 232, 240); strokeWidth = 1f }
            for (g in 0..3) {
                val gy = chartH * g / 3f
                drawLine(Color(0xFFE8EEEC), androidx.compose.ui.geometry.Offset(0f, gy), androidx.compose.ui.geometry.Offset(chartW, gy), strokeWidth = 1f)
            }
            labelPaint.textSize = with(density) { 9.sp.toPx() }
            labelPaint.color = android.graphics.Color.rgb(100, 116, 139)
            data.forEachIndexed { i, d ->
                val cx = slot * i + slot / 2f
                val ih = (d.income / maxValue * chartH).toFloat().coerceIn(2f, chartH)
                val eh = (d.expense / maxValue * chartH).toFloat().coerceIn(2f, chartH)
                drawRoundRect(Color(0xFF0F766E), androidx.compose.ui.geometry.Offset(cx - barW - 1.dp.toPx(), chartH - ih), androidx.compose.ui.geometry.Size(barW, ih), androidx.compose.ui.geometry.CornerRadius(3.dp.toPx()))
                drawRoundRect(Color(0xFFF59E0B), androidx.compose.ui.geometry.Offset(cx + 1.dp.toPx(), chartH - eh), androidx.compose.ui.geometry.Size(barW, eh), androidx.compose.ui.geometry.CornerRadius(3.dp.toPx()))
                drawContext.canvas.nativeCanvas.drawText(d.label, cx, chartH + 17.dp.toPx(), labelPaint)
            }
        }
    }
}

@Composable
private fun LegendDot(color: Color, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(7.dp).clip(CircleShape).background(color))
        Spacer(Modifier.width(5.dp))
        Text(label, style = MaterialTheme.typography.labelSmall, color = Muted)
    }
}

fun monthRange(count: Int): List<String> {
    val now = LocalDate.now()
    return (count - 1 downTo 0).map { now.minusMonths(it.toLong()).toString().take(7) }
}
