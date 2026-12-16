package com.incomebalance.personal.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Settings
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
import com.incomebalance.personal.advice.Advice
import com.incomebalance.personal.advice.Verdict
import com.incomebalance.personal.data.LedgerItem
import com.incomebalance.personal.data.PersonalSnapshot
import com.incomebalance.personal.data.SyncStatus
import java.time.LocalDate

/** Home shows the bank balance, what still needs confirming and this month's advice. */
@Composable
fun HomeScreen(
    snapshot: PersonalSnapshot,
    onOpenSettings: () -> Unit,
    advice: Advice,
    sync: SyncStatus,
    hasSmsPermission: Boolean,
    onRequestSms: () -> Unit,
    onGoMax: () -> Unit,
    onGoOther: () -> Unit,
    onConfirm: (String) -> Unit
) {
    val thisMonth = LocalDate.now().toString().take(7)
    val monthItems = snapshot.ofMonth(thisMonth)
    val income = monthItems.filter { it.confirmed && it.type == "INCOME" }.sumOf { it.amount }
    val expense = monthItems.filter { it.confirmed && it.type == "EXPENSE" }.sumOf { it.amount }
    val pending = snapshot.unconfirmed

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
                IconButton(onClick = onOpenSettings) {
                    Icon(Icons.Filled.Settings, contentDescription = "සැකසුම්", tint = Color(0xFF64748B))
                }
            }
        }
        item { BalanceHero(snapshot.bankBalance, income, expense, pending.sumOf { it.amount }) }

        if (!hasSmsPermission) {
            item {
                Surface(
                    color = WarnAmberSoft, shape = RoundedCornerShape(14.dp), border = BorderStroke(1.dp, WarnAmberBorder),
                    onClick = onRequestSms
                ) {
                    Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("SMS අවසරය දෙන්න", fontWeight = FontWeight.SemiBold, color = WarnAmber, style = MaterialTheme.typography.bodyMedium)
                            Text("බැංකු SMS එකක් ආ විට එය ආදායමක් හෝ වියදමක් ලෙස ස්වයංක්‍රීයව ඇතුළත් වේ", style = MaterialTheme.typography.labelSmall, color = WarnAmber)
                        }
                        Text("→", color = WarnAmber, fontSize = 18.sp)
                    }
                }
            }
        }
        if (sync.error != null) {
            item {
                Surface(color = ExpenseSoft, shape = RoundedCornerShape(12.dp)) {
                    Text("Sync: " + sync.error, modifier = Modifier.padding(10.dp), color = ExpenseRed, style = MaterialTheme.typography.labelSmall)
                }
            }
        }

        // ---- Today's advice, in Sinhala ----
        item { AdviceCard(advice, onGoOther) }

        // ---- Everything waiting for my confirmation ----
        if (pending.isNotEmpty()) {
            item {
                SectionHeader("තහවුරු කිරීමට ඇත (" + pending.size + ")", "සියල්ල තහවුරු", {
                    pending.forEach { onConfirm(it.id) }
                })
            }
            items(pending, key = { it.id }) { item ->
                LedgerRow(item, onEdit = { onGoOther() }, onDelete = { onGoOther() }, onConfirm = { onConfirm(item.id) })
            }
        }

        // ---- The two pages ----
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                ShortcutCard(
                    title = "Max Advertising",
                    value = Money.format(snapshot.due),
                    hint = "ඉතිරි මුදල",
                    tint = Amber,
                    onClick = onGoMax,
                    modifier = Modifier.weight(1f)
                )
                ShortcutCard(
                    title = "මගේ ආදායම් සහ වියදම්",
                    value = pending.count { it.group == "OTHER" }.toString() + "ක්",
                    hint = "තහවුරු කිරීමට ඇත",
                    tint = Teal,
                    onClick = onGoOther,
                    modifier = Modifier.weight(1f)
                )
            }
        }
        item {
            InfoNote("බැංකු ශේෂය = ආරම්භක ශේෂය + ආදායම් − වියදම්. බැංකු SMS එකක් ආ විට එය ස්වයංක්‍රීයව එකතු වේ.")
            Spacer(Modifier.height(56.dp))
        }
    }
}

@Composable
private fun AdviceCard(advice: Advice, onOpen: () -> Unit) {
    val accent = when (advice.verdict) {
        Verdict.GOOD -> IncomeGreen
        Verdict.WATCH -> WarnAmber
        Verdict.RISK -> ExpenseRed
    }
    val soft = when (advice.verdict) {
        Verdict.GOOD -> Color(0xFFECFDF5)
        Verdict.WATCH -> WarnAmberSoft
        Verdict.RISK -> Color(0xFFFFF1F2)
    }
    Surface(color = Color.White, shape = RoundedCornerShape(18.dp), border = BorderStroke(1.dp, CardBorder)) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.Info, null, tint = accent, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("මේ මාසෙ වියදම් කරන්න පුළුවන් මුදල", style = MaterialTheme.typography.titleMedium, color = Ink, modifier = Modifier.weight(1f))
            }
            Spacer(Modifier.height(10.dp))
            Text(Money.format(advice.suggestedSpend), style = MaterialTheme.typography.headlineSmall, color = accent)
            Text(
                "දිනකට " + Money.format(advice.perDay) + " පමණ • වියදම් කළා " + Money.format(advice.spentThisMonth),
                style = MaterialTheme.typography.labelSmall, color = Muted
            )
            Spacer(Modifier.height(10.dp))
            LinearProgressIndicator(
                progress = { advice.monthLeft.coerceIn(0f, 1f) },
                modifier = Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(3.dp)),
                color = accent,
                trackColor = Color(0xFFF1F5F9)
            )
            Spacer(Modifier.height(4.dp))
            Text("මාසයෙන් ඉතිරි වී ඇත්තේ " + (advice.monthLeft * 100).toInt() + "%", style = MaterialTheme.typography.labelSmall, color = Muted)
            Spacer(Modifier.height(12.dp))
            Surface(color = soft, shape = RoundedCornerShape(12.dp)) {
                Text(
                    advice.headline,
                    modifier = Modifier.padding(12.dp),
                    style = MaterialTheme.typography.bodyMedium,
                    color = accent
                )
            }
            Spacer(Modifier.height(6.dp))
            TextButton(onClick = onOpen, modifier = Modifier.align(Alignment.End)) { Text("සම්පූර්ණ උපදෙස් බලන්න", color = Teal) }
        }
    }
}

@Composable
private fun ShortcutCard(
    title: String,
    value: String,
    hint: String,
    tint: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        color = Color.White,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, CardBorder),
        onClick = onClick
    ) {
        Column(Modifier.padding(14.dp)) {
            Box(Modifier.size(30.dp).clip(CircleShape).background(tint.copy(alpha = 0.12f)), contentAlignment = Alignment.Center) {
                Icon(Icons.Filled.Check, null, tint = tint, modifier = Modifier.size(16.dp))
            }
            Spacer(Modifier.height(10.dp))
            Text(title, style = MaterialTheme.typography.labelLarge, color = Ink, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.height(4.dp))
            Text(value, style = MaterialTheme.typography.titleMedium, color = tint, maxLines = 1)
            Text(hint, style = MaterialTheme.typography.labelSmall, color = Muted, maxLines = 1)
        }
    }
}
