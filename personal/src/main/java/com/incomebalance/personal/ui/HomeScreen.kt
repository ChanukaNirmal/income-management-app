package com.incomebalance.personal.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.incomebalance.core.DateLabels
import com.incomebalance.core.Money
import com.incomebalance.personal.data.PersonalSnapshot
import com.incomebalance.personal.data.SyncStatus
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

private fun monthKeyOf(timestamp: Long): String =
    Instant.ofEpochMilli(timestamp).atZone(ZoneId.systemDefault()).toLocalDate().toString().take(7)

@Composable
fun HomeScreen(
    snapshot: PersonalSnapshot,
    sync: SyncStatus,
    hasSmsPermission: Boolean,
    onOpenMessages: () -> Unit,
    onOpenBusiness: () -> Unit,
    onRequestSms: () -> Unit,
    onVerifyPayment: (String) -> Unit
) {
    val thisMonth = LocalDate.now().toString().take(7)
    val monthly = snapshot.transactions.filter { monthKeyOf(it.occurredAt) == thisMonth }
    val income = monthly.filter { it.type == "INCOME" }.sumOf { it.amount }
    val expense = monthly.filter { it.type == "EXPENSE" }.sumOf { it.amount }
    val pending = snapshot.awaitingPayments
    val bars = monthRange(6).map { mk ->
        val t = snapshot.transactions.filter { monthKeyOf(it.occurredAt) == mk }
        MonthBar(
            label = mk.substring(5).trimStart('0'),
            income = t.filter { it.type == "INCOME" }.sumOf { it.amount },
            expense = t.filter { it.type == "EXPENSE" }.sumOf { it.amount }
        )
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("ආයුබෝවන් 👋", style = MaterialTheme.typography.bodyMedium, color = Muted)
                    Text(DateLabels.monthLabel(thisMonth), style = MaterialTheme.typography.titleLarge, color = Ink)
                }
                Surface(color = TealSoft, shape = RoundedCornerShape(10.dp)) {
                    Text("LKR", modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp), style = MaterialTheme.typography.labelSmall, color = Teal)
                }
            }
        }
        item { BalanceHero(snapshot.bankBalance, income, expense) }
        if (!hasSmsPermission) {
            item {
                Surface(
                    color = Color(0xFFFFFBEB), shape = RoundedCornerShape(16.dp), border = BorderStroke(1.dp, Color(0xFFFDE68A)),
                    modifier = Modifier.fillMaxWidth().clickable { onRequestSms() }
                ) {
                    Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(34.dp).clip(CircleShape).background(Color(0xFFFEF3C7)), contentAlignment = Alignment.Center) {
                            Icon(Icons.Filled.Email, null, tint = Color(0xFFB45309), modifier = Modifier.size(18.dp))
                        }
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            Text("බැංකු SMS කියවීමට අවසර දෙන්න", fontWeight = FontWeight.SemiBold, color = Color(0xFF92400E), style = MaterialTheme.typography.bodyMedium)
                            Text("SMS වලින් ගනුදෙනු ස්වයංක්‍රීයව සටහන් වේ. දත්ත phone එකේම රැඳේ.", style = MaterialTheme.typography.labelSmall, color = Color(0xFF92400E))
                        }
                        Text("→", color = Color(0xFF92400E), fontSize = 18.sp)
                    }
                }
            }
        }
        if (sync.error != null) {
            item {
                Surface(color = Color(0xFFFFF1F2), shape = RoundedCornerShape(12.dp), border = BorderStroke(1.dp, Color(0xFFFECDD3))) {
                    Text("Cloud sync: ${sync.error}", modifier = Modifier.padding(10.dp), color = ExpenseRed, style = MaterialTheme.typography.labelSmall)
                }
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                MetricTile("Max ලැබුණා", Money.format(snapshot.paid), IncomeGreen, Modifier.weight(1f))
                MetricTile("Max ඉතිරි", Money.format(snapshot.due), Color(0xFFB45309), Modifier.weight(1f))
            }
        }
        if (pending.isNotEmpty()) {
            item {
                Surface(color = Color(0xFFECFDF5), shape = RoundedCornerShape(18.dp), border = BorderStroke(1.dp, Color(0xFFA7F3D0))) {
                    Column(Modifier.padding(14.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("තහවුරු කිරීම අවශ්‍ය ගෙවීම්", style = MaterialTheme.typography.titleMedium, color = Color(0xFF065F46), modifier = Modifier.weight(1f))
                            Text("${pending.size}", style = MaterialTheme.typography.titleMedium, color = Color(0xFF047857))
                        }
                        Spacer(Modifier.height(8.dp))
                        pending.take(2).forEach { p ->
                            Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text(p.note.ifBlank { "අයිතිකරු ගෙවීම" }, style = MaterialTheme.typography.bodyMedium, color = Ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(Money.format(p.amount), style = MaterialTheme.typography.labelSmall, color = Muted)
                                }
                                TextButton(onClick = { onVerifyPayment(p.id) }) { Text("තහවුරු කරන්න") }
                            }
                        }
                        if (pending.size > 2) TextButton(onClick = onOpenBusiness) { Text("සියල්ල බලන්න") }
                    }
                }
            }
        }
        item {
            Surface(color = Color.White, shape = RoundedCornerShape(18.dp), border = BorderStroke(1.dp, CardBorder)) {
                Column(Modifier.padding(14.dp)) {
                    SectionHeader("ආදායම් / වියදම් ප්‍රවණතා", "සියල්ල", onOpenMessages)
                    MonthlyBarChart(bars, Modifier.fillMaxWidth())
                }
            }
        }
        item {
            Row(Modifier.fillMaxWidth().padding(top = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("නවතම ගනුදෙනු", style = MaterialTheme.typography.titleMedium, color = Ink, modifier = Modifier.weight(1f))
                TextButton(onClick = onOpenMessages) { Text("සියල්ල") }
            }
        }
        if (snapshot.transactions.isEmpty()) {
            item { EmptyState("තවම ගනුදෙනු නැත", "බැංකු SMS එකක් ආ විට හෝ manual ගනුදෙනුවක් එකතු කළ විට මෙහි පෙනේ.") }
        } else {
            item {
                Surface(color = Color.White, shape = RoundedCornerShape(18.dp), border = BorderStroke(1.dp, CardBorder)) {
                    Column(Modifier.padding(horizontal = 14.dp, vertical = 4.dp)) {
                        snapshot.transactions.take(5).forEachIndexed { i, txn ->
                            TransactionRow(txn)
                            if (i < minOf(4, snapshot.transactions.size - 1)) HorizontalDivider(color = CardBorder)
                        }
                    }
                }
            }
        }
        item {
            Text(
                "බැංකු ශේෂය = ආරම්භක ශේෂය + ලැබීම් − ගෙවීම්. Max ගෙවීම් මාසිකව ලැබෙන නිසා ඒවා වෙනම පෙන්වයි.",
                style = MaterialTheme.typography.labelSmall, color = Color(0xFF94A3B8), modifier = Modifier.padding(vertical = 8.dp)
            )
        }
    }
}
