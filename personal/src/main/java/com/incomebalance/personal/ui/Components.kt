package com.incomebalance.personal.ui

import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.incomebalance.core.DateLabels
import com.incomebalance.core.Money
import com.incomebalance.personal.data.BankMessage
import com.incomebalance.personal.data.LedgerItem
import java.time.LocalDate
import kotlin.math.max

data class MonthBar(val label: String, val income: Double, val expense: Double)

/** The one number that matters: what is actually in the bank. */
@Composable
fun BalanceHero(
    balance: Double,
    income: Double,
    expense: Double,
    pending: Double,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(Brush.linearGradient(listOf(Color(0xFF115E59), Color(0xFF0F766E), Color(0xFF0D9488))))
            .padding(20.dp)
    ) {
        Column {
            Text("බැංකු ශේෂය", color = Color.White.copy(alpha = 0.75f), style = MaterialTheme.typography.bodyMedium)
            Spacer(Modifier.height(6.dp))
            Text(Money.format(balance), color = Color.White, style = MaterialTheme.typography.displaySmall, maxLines = 1)
            Spacer(Modifier.height(4.dp))
            Text("තහවුරු කළ ලැබීම් සහ වියදම් පමණක් ඇතුළත්", color = Color.White.copy(alpha = 0.6f), style = MaterialTheme.typography.labelSmall)
            Spacer(Modifier.height(16.dp))
            Row(Modifier.fillMaxWidth()) {
                Column(Modifier.weight(1f)) {
                    Text("මේ මාසයේ ලැබුණා", color = Color.White.copy(alpha = 0.65f), style = MaterialTheme.typography.labelSmall)
                    Spacer(Modifier.height(3.dp))
                    Text(Money.format(income), color = Color(0xFFA7F3D0), style = MaterialTheme.typography.titleMedium)
                }
                Column(Modifier.weight(1f)) {
                    Text("මේ මාසයේ වියදම", color = Color.White.copy(alpha = 0.65f), style = MaterialTheme.typography.labelSmall)
                    Spacer(Modifier.height(3.dp))
                    Text(Money.format(expense), color = Color(0xFFFECACA), style = MaterialTheme.typography.titleMedium)
                }
            }
            if (pending > 0.0) {
                Spacer(Modifier.height(12.dp))
                Surface(color = Color.White.copy(alpha = 0.14f), shape = RoundedCornerShape(10.dp)) {
                    Text(
                        "තහවුරු කිරීමට ඇත " + Money.format(pending),
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                        color = Color(0xFFFEF3C7),
                        style = MaterialTheme.typography.labelSmall
                    )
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
fun MetricTile(label: String, value: String, color: Color, modifier: Modifier = Modifier, dot: Boolean = false) {
    Surface(modifier = modifier, color = Color.White, shape = RoundedCornerShape(16.dp), border = BorderStroke(1.dp, CardBorder)) {
        Column(Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (dot) {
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
fun PillBadge(bg: Color, fg: Color, label: String) {
    Surface(color = bg, shape = RoundedCornerShape(7.dp)) {
        Text(label, modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp), color = fg, style = MaterialTheme.typography.labelSmall, maxLines = 1)
    }
}

/**
 * One income or expense row with edit, delete and (when still waiting) confirm buttons.
 * Confirming is the only thing that moves money in or out of the bank balance.
 */
@Composable
fun LedgerRow(
    item: LedgerItem,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onConfirm: () -> Unit
) {
    val income = item.type == "INCOME"
    Surface(color = Color.White, shape = RoundedCornerShape(14.dp), border = BorderStroke(1.dp, CardBorder)) {
        Column(Modifier.padding(start = 12.dp, top = 10.dp, end = 2.dp, bottom = if (item.confirmed) 8.dp else 2.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier.size(34.dp).clip(CircleShape).background(if (income) IncomeSoft else ExpenseSoft),
                    contentAlignment = Alignment.Center
                ) {
                    Text(if (income) "↓" else "↑", color = if (income) IncomeGreen else ExpenseRed, fontWeight = FontWeight.Bold, fontSize = 17.sp)
                }
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text(item.title, style = MaterialTheme.typography.titleMedium, color = Ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                        DateLabels.shortDate(item.date) + " • " + item.category,
                        style = MaterialTheme.typography.labelSmall, color = Muted, maxLines = 1, overflow = TextOverflow.Ellipsis
                    )
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        (if (income) "+ " else "− ") + Money.format(item.amount),
                        color = if (!item.confirmed) Muted else if (income) IncomeGreen else ExpenseRed,
                        style = MaterialTheme.typography.titleMedium, maxLines = 1
                    )
                    if (item.confirmed) Text("තහවුරු", style = MaterialTheme.typography.labelSmall, color = IncomeGreen)
                    else Text("තහවුරු නැත", style = MaterialTheme.typography.labelSmall, color = WarnAmber)
                }
                IconButton(onClick = onEdit) {
                    Icon(Icons.Filled.Edit, contentDescription = "සංස්කරණය", tint = Color(0xFF64748B), modifier = Modifier.size(18.dp))
                }
                IconButton(onClick = onDelete) {
                    Icon(Icons.Filled.Delete, contentDescription = "ඉවත් කරන්න", tint = Color(0xFF94A3B8), modifier = Modifier.size(18.dp))
                }
            }
            if (!item.confirmed) {
                Row(horizontalArrangement = Arrangement.End, modifier = Modifier.fillMaxWidth()) {
                    TextButton(onClick = onConfirm) {
                        Icon(Icons.Filled.Check, null, modifier = Modifier.size(16.dp), tint = IncomeGreen)
                        Spacer(Modifier.width(4.dp))
                        Text(if (income) "ලැබුණා තහවුරු කරන්න" else "ගෙව්වා තහවුරු කරන්න", color = IncomeGreen, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

@Composable
fun EmptyState(title: String, message: String, icon: String = "✦") {
    Column(Modifier.fillMaxWidth().padding(vertical = 36.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(54.dp).clip(CircleShape).background(TealSoft), contentAlignment = Alignment.Center) {
            Text(icon, color = Teal, fontSize = 22.sp)
        }
        Spacer(Modifier.height(12.dp))
        Text(title, style = MaterialTheme.typography.titleMedium, color = Ink)
        Spacer(Modifier.height(4.dp))
        Text(message, style = MaterialTheme.typography.bodyMedium, color = Muted)
    }
}

@Composable
fun InfoNote(text: String) {
    Text(text, style = MaterialTheme.typography.labelSmall, color = Color(0xFF94A3B8), modifier = Modifier.padding(vertical = 6.dp))
}

@Composable
fun MonthlyBarChart(data: List<MonthBar>, modifier: Modifier = Modifier) {
    val density = LocalDensity.current
    val labelPaint = remember { Paint(Paint.ANTI_ALIAS_FLAG).apply { typeface = Typeface.DEFAULT; textAlign = Paint.Align.CENTER } }
    val maxValue = max(1.0, data.maxOfOrNull { max(it.income, it.expense) } ?: 1.0)
    Column(modifier) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            LegendDot(IncomeGreen, "ආදායම")
            Spacer(Modifier.width(14.dp))
            LegendDot(Amber, "වියදම")
        }
        Spacer(Modifier.height(10.dp))
        Canvas(Modifier.fillMaxWidth().height(150.dp)) {
            val chartH = size.height - 26.dp.toPx()
            val chartW = size.width
            val slot = chartW / data.size.coerceAtLeast(1)
            val barW = (slot * 0.26f).coerceAtMost(18.dp.toPx())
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
                drawRoundRect(
                    IncomeGreen,
                    androidx.compose.ui.geometry.Offset(cx - barW - 1.dp.toPx(), chartH - ih),
                    androidx.compose.ui.geometry.Size(barW, ih),
                    androidx.compose.ui.geometry.CornerRadius(3.dp.toPx())
                )
                drawRoundRect(
                    Amber,
                    androidx.compose.ui.geometry.Offset(cx + 1.dp.toPx(), chartH - eh),
                    androidx.compose.ui.geometry.Size(barW, eh),
                    androidx.compose.ui.geometry.CornerRadius(3.dp.toPx())
                )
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

@Composable
fun BankBubble(message: BankMessage, modifier: Modifier = Modifier, onUndo: (() -> Unit)? = null) {
    val parsed = message.parsedType
    val income = parsed == "INCOME"
    Row(modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.Top) {
        Box(
            Modifier.size(32.dp).clip(CircleShape).background(Color(0xFFE2E8F0)),
            contentAlignment = Alignment.Center
        ) { Text(message.bank.take(1).uppercase(), color = Color(0xFF475569), fontWeight = FontWeight.Bold, fontSize = 13.sp) }
        Spacer(Modifier.width(8.dp))
        Column(Modifier.weight(1f)) {
            Text(
                message.bank + "  •  " + DateLabels.date(message.receivedAt) + " " + DateLabels.time(message.receivedAt),
                style = MaterialTheme.typography.labelSmall, color = Muted
            )
            Spacer(Modifier.height(4.dp))
            Surface(
                color = if (parsed == null) Color(0xFFF1F5F9) else if (income) Color(0xFFECFDF5) else Color(0xFFFFF1F2),
                shape = RoundedCornerShape(topStart = 4.dp, topEnd = 16.dp, bottomEnd = 16.dp, bottomStart = 16.dp),
                border = BorderStroke(1.dp, if (income) Color(0xFFA7F3D0) else if (parsed == null) CardBorder else Color(0xFFFECDD3))
            ) {
                Column(Modifier.padding(horizontal = 12.dp, vertical = 9.dp)) {
                    Text(message.body, style = MaterialTheme.typography.bodyMedium, color = Ink)
                    if (message.amount != null && parsed != null) {
                        Spacer(Modifier.height(8.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Surface(color = if (income) IncomeSoft else ExpenseSoft, shape = RoundedCornerShape(6.dp)) {
                                Text(
                                    (if (income) "+ " else "− ") + Money.format(message.amount),
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                                    color = if (income) IncomeGreen else ExpenseRed,
                                    style = MaterialTheme.typography.labelSmall
                                )
                            }
                            Spacer(Modifier.width(6.dp))
                            Text(
                                if (message.matchedPaymentId != null) "Max ගෙවීමක් ලෙස තහවුරු විය" else "ස්වයංක්‍රීයව ඇතුළත් විය",
                                style = MaterialTheme.typography.labelSmall, color = Teal
                            )
                        }
                    } else {
                        Spacer(Modifier.height(6.dp))
                        Text("ගනුදෙනුවක් ලෙස හඳුනාගැනීමට නොහැකි විය", style = MaterialTheme.typography.labelSmall, color = Muted)
                    }
                }
            }
        }
        if (onUndo != null && parsed != null) {
            IconButton(onClick = onUndo, modifier = Modifier.size(30.dp)) {
                Icon(Icons.Filled.Delete, contentDescription = "ඉවත් කරන්න", tint = Color(0xFF94A3B8), modifier = Modifier.size(15.dp))
            }
        }
    }
}

fun monthRange(count: Int): List<String> {
    val now = LocalDate.now()
    return (count - 1 downTo 0).map { now.minusMonths(it.toLong()).toString().take(7) }
}

