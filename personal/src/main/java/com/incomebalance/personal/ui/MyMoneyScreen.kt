package com.incomebalance.personal.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.incomebalance.core.DateLabels
import com.incomebalance.core.Money
import com.incomebalance.personal.data.LedgerItem
import com.incomebalance.personal.data.PersonalSnapshot
import java.time.LocalDate

private enum class MoneyFilter(val label: String) { ALL("සියල්ල"), INCOME("ආදායම්"), EXPENSE("වියදම්") }

/**
 * My other incomes and my expenses, side by side. Every row can be edited, deleted and, once the
 * money really moved, confirmed. Only confirmed rows reach the bank balance.
 */
@Composable
fun MyMoneyScreen(
    snapshot: PersonalSnapshot,
    onAdd: (String) -> Unit,
    onEdit: (String) -> Unit,
    onDelete: (String) -> Unit,
    onConfirm: (String) -> Unit
) {
    var filter by rememberSaveable { mutableStateOf(MoneyFilter.ALL.name) }
    val thisMonth = LocalDate.now().toString().take(7)
    val monthItems = snapshot.ofMonth(thisMonth)
    val rows = remember(snapshot.ledger, filter) {
        val all = snapshot.ledger.sortedByDescending { it.date }
        when (filter) {
            MoneyFilter.INCOME.name -> all.filter { it.type == "INCOME" }
            MoneyFilter.EXPENSE.name -> all.filter { it.type == "EXPENSE" }
            else -> all
        }
    }
    val months = rows.map { it.date.take(7) }.distinct().sortedDescending()

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Text("මගේ අනෙකුත් ආදායම් සහ වියදම්", style = MaterialTheme.typography.titleLarge, color = Ink)
            Text("එකතු කරන්න, වෙනස් කරන්න, ඉවත් කරන්න සහ තහවුරු කරන්න", style = MaterialTheme.typography.labelSmall, color = Muted)
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                MetricTile(
                    "මේ මාසයේ ලැබුණා",
                    Money.format(monthItems.filter { it.type == "INCOME" && it.confirmed }.sumOf { it.amount }),
                    IncomeGreen, Modifier.weight(1f), dot = true
                )
                MetricTile(
                    "මේ මාසයේ වියදම",
                    Money.format(monthItems.filter { it.type == "EXPENSE" && it.confirmed }.sumOf { it.amount }),
                    ExpenseRed, Modifier.weight(1f), dot = true
                )
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                MoneyFilter.entries.forEach { f ->
                    FilterChip(
                        selected = filter == f.name,
                        onClick = { filter = f.name },
                        label = { Text(f.label) }
                    )
                }
            }
        }
        val pendingCount = snapshot.unconfirmed.count { it.group == "OTHER" }
        if (pendingCount > 0) {
            item {
                Surface(color = WarnAmberSoft, shape = RoundedCornerShape(13.dp), border = BorderStroke(1.dp, WarnAmberBorder)) {
                    Text(
                        pendingCount.toString() + " ක් තහවුරු කිරීමට ඇත. තහවුරු කළ පසු පමණක් බැංකු ශේෂයට එකතු වේ හෝ අඩු වේ.",
                        modifier = Modifier.padding(12.dp),
                        style = MaterialTheme.typography.bodyMedium,
                        color = WarnAmber
                    )
                }
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { onAdd("INCOME") }, modifier = Modifier.weight(1f)) { Text("ආදායමක්") }
                Button(
                    onClick = { onAdd("EXPENSE") },
                    modifier = Modifier.weight(1f),
                    colors = ButtonDefaults.buttonColors(containerColor = ExpenseRed)
                ) { Text("වියදමක්") }
            }
        }

        if (rows.isEmpty()) {
            item {
                EmptyState(
                    "තවම ඇතුළත් කිරීම් නැත",
                    "ආදායමක් හෝ වියදමක් එකතු කරන්න. තහවුරු කළ පසු එය බැංකු ශේෂයට එකතු වේ.",
                    "+"
                )
            }
        } else {
            months.forEach { mk ->
                val monthRows = rows.filter { it.date.take(7) == mk }
                item(key = "mh_$mk") {
                    Row(Modifier.fillMaxWidth().padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(DateLabels.monthLabel(mk), style = MaterialTheme.typography.labelLarge, color = Ink, modifier = Modifier.weight(1f))
                        val mi = monthRows.filter { it.type == "INCOME" }.sumOf { it.amount }
                        val me = monthRows.filter { it.type == "EXPENSE" }.sumOf { it.amount }
                        Text("+" + Money.format(mi) + "  −" + Money.format(me), style = MaterialTheme.typography.labelSmall, color = Muted)
                    }
                }
                items(monthRows, key = { it.id }) { item ->
                    LedgerRow(
                        item = item,
                        onEdit = { onEdit(item.id) },
                        onDelete = { onDelete(item.id) },
                        onConfirm = { onConfirm(item.id) }
                    )
                }
            }
        }
        item { InfoNote("මේ ආදායම් සහ වියදම් කිසිවක් Max Advertising app එකට නොයයි.") }
    }
}
