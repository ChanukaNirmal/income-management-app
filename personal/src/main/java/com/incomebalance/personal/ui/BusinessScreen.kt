package com.incomebalance.personal.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.incomebalance.core.DateLabels
import com.incomebalance.core.Money
import com.incomebalance.core.Project
import com.incomebalance.core.ProjectStatus
import com.incomebalance.personal.data.OtherIncome
import com.incomebalance.core.isImported
import com.incomebalance.personal.data.ImportedTotals
import com.incomebalance.personal.data.PersonalSnapshot
import java.time.LocalDate

enum class BusinessMode { PROJECTS, INCOME }

@Composable
fun BusinessScreen(
    snapshot: PersonalSnapshot,
    mode: BusinessMode,
    onModeChange: (BusinessMode) -> Unit,
    onAddProject: () -> Unit,
    onAddIncome: () -> Unit,
    onVerifyProject: (String) -> Unit,
    onDeleteIncome: (String) -> Unit,
    importedTotals: ImportedTotals? = null
) {
    val due = snapshot.projects.filter { it.status == ProjectStatus.DUE }.sumOf { it.amount }
    val claimed = snapshot.projects.filter { it.status == ProjectStatus.CLAIMED }.sumOf { it.amount }
    // Imported past rows have no tracking status; "ලැබුණා" only counts real, verified projects.
    val verified = snapshot.projects.filter { it.status == ProjectStatus.VERIFIED && !it.isImported() }.sumOf { it.amount }
    val projectMonths = snapshot.projects.map { it.date.take(7) }.distinct().sortedDescending()
    val incomeMonths = snapshot.otherIncomes.map { it.date.take(7) }.distinct().sortedDescending()
    val thisMonth = LocalDate.now().toString().take(7)

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Text("ව්‍යාපාරික ආදායම්", style = MaterialTheme.typography.titleLarge, color = Ink)
            Text("Max Advertising projects සහ අනෙකුත් ආදායම්", style = MaterialTheme.typography.labelSmall, color = Muted)
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                FilterChip(selected = mode == BusinessMode.PROJECTS, onClick = { onModeChange(BusinessMode.PROJECTS) }, label = { Text("Max ඇණවුම්") })
                FilterChip(selected = mode == BusinessMode.INCOME, onClick = { onModeChange(BusinessMode.INCOME) }, label = { Text("වෙනත් ආදායම්") })
            }
        }

        if (mode == BusinessMode.PROJECTS) {
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    MetricTile("ගෙවීමට ඇත", Money.format(due), Color(0xFFB45309), Modifier.weight(1f))
                    MetricTile("තහවුරු කරමින්", Money.format(claimed), Teal, Modifier.weight(1f))
                    MetricTile("ලැබුණා", Money.format(verified), IncomeGreen, Modifier.weight(1f))
                }
            }
            if (snapshot.projects.isEmpty()) {
                item { EmptyState("තවම projects නැත", "ඔබ බාරගත් Max project එකක් date, description සහ price සමඟ එකතු කරන්න.", "＋") }
            } else {
                projectMonths.forEach { mk ->
                    val projects = snapshot.projects.filter { it.date.take(7) == mk }.sortedByDescending { it.date }
                    val total = projects.sumOf { it.amount }
                    item(key = "h_$mk") {
                        Row(Modifier.fillMaxWidth().padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(DateLabels.monthLabel(mk), style = MaterialTheme.typography.titleMedium, color = Ink, modifier = Modifier.weight(1f))
                            Text(Money.format(total), style = MaterialTheme.typography.labelLarge, color = Muted)
                        }
                    }
                    item(key = "th_$mk") {
                        Row(Modifier.fillMaxWidth().padding(top = 2.dp, bottom = 1.dp)) {
                            Text("දිනය", style = MaterialTheme.typography.labelSmall, color = Muted, modifier = Modifier.width(52.dp))
                            Text("විස්තරය", style = MaterialTheme.typography.labelSmall, color = Muted, modifier = Modifier.weight(1f))
                            Text("මිල", style = MaterialTheme.typography.labelSmall, color = Muted, modifier = Modifier.width(92.dp), textAlign = TextAlign.End)
                        }
                    }
                    items(projects, key = { it.id }) { project ->
                        ProjectCard(project, onVerify = { onVerifyProject(project.id) })
                    }
                }
            }
            item {
                OutlinedButton(onClick = onAddProject, modifier = Modifier.fillMaxWidth()) { Text("＋  Max project එකක් එකතු කරන්න") }
            }
            item {
                Text(
                    "මේ project විස්තර agency app එකට sync වේ. ඔබේ බැංකු ගනුදෙනු සහ ශේෂය කිසිවිටෙකත් එම app එකට නොයයි.",
                    style = MaterialTheme.typography.labelSmall, color = Color(0xFF94A3B8), modifier = Modifier.padding(vertical = 6.dp)
                )
            }
        } else {
            item {
                val monthTotal = snapshot.otherIncomes.filter { it.date.take(7) == thisMonth }.sumOf { it.amount }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    MetricTile("මේ මාසයේ", Money.format(monthTotal), Teal, Modifier.weight(1f))
                    MetricTile("සියල්ල", Money.format(snapshot.otherIncomes.sumOf { it.amount }), IncomeGreen, Modifier.weight(1f))
                }
                val totals = importedTotals
                if (totals != null) {
                    Spacer(Modifier.height(10.dp))
                    Surface(color = Color(0xFFFFFBEB), shape = RoundedCornerShape(16.dp), border = BorderStroke(1.dp, Color(0xFFFDE68A))) {
                        Column(Modifier.padding(14.dp)) {
                            Text("Spreadsheet එකෙන් එකතු කළ Max ආදායම්", style = MaterialTheme.typography.labelLarge, color = Color(0xFF92400E))
                            Spacer(Modifier.height(4.dp))
                            Text("project " + totals.count + " • ලැබිය යුතු මුදල " + Money.format(totals.income.toDouble()), style = MaterialTheme.typography.bodyMedium, color = Color(0xFF92400E))
                            Text("ලැබුණා " + Money.format(totals.paid.toDouble()) + " • ඉතිරි " + Money.format(totals.balance.toDouble()), style = MaterialTheme.typography.bodyMedium, color = Color(0xFF92400E))
                            Spacer(Modifier.height(3.dp))
                            Text("මේ පැරණි වාර්තා phone එකේ පමණක් ඇත; agency app එකට නොයයි.", style = MaterialTheme.typography.labelSmall, color = Color(0xFFB45309))
                        }
                    }
                }
            }
            if (snapshot.otherIncomes.isEmpty()) {
                item { EmptyState("තවම අනෙකුත් ආදායම් නැත", "Freelance, salary, bonus වැනි ආදායම් date සමඟ එකතු කරන්න.", "＋") }
            } else {
                incomeMonths.forEach { mk ->
                    val incomes = snapshot.otherIncomes.filter { it.date.take(7) == mk }.sortedByDescending { it.date }
                    item(key = "ih_$mk") {
                        Row(Modifier.fillMaxWidth().padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(DateLabels.monthLabel(mk), style = MaterialTheme.typography.titleMedium, color = Ink, modifier = Modifier.weight(1f))
                            Text(Money.format(incomes.sumOf { it.amount }), style = MaterialTheme.typography.labelLarge, color = IncomeGreen)
                        }
                    }
                    item(key = "ith_$mk") {
                        Row(Modifier.fillMaxWidth().padding(top = 2.dp, bottom = 1.dp)) {
                            Text("දිනය", style = MaterialTheme.typography.labelSmall, color = Muted, modifier = Modifier.width(52.dp))
                            Text("විස්තරය", style = MaterialTheme.typography.labelSmall, color = Muted, modifier = Modifier.weight(1f))
                            Text("මිල", style = MaterialTheme.typography.labelSmall, color = Muted, modifier = Modifier.width(92.dp), textAlign = TextAlign.End)
                        }
                    }
                    items(incomes, key = { it.id }) { item -> IncomeCard(item, onDeleteIncome) }
                }
            }
            item {
                OutlinedButton(onClick = onAddIncome, modifier = Modifier.fillMaxWidth()) { Text("＋  වෙනත් ආදායමක් එකතු කරන්න") }
            }
            item {
                Text("මේ ආදායම් සහ වියදම් පිළිබඳ කිසිදු තොරතුරක් agency app එකට නොයයි.", style = MaterialTheme.typography.labelSmall, color = Color(0xFF94A3B8), modifier = Modifier.padding(vertical = 6.dp))
            }
        }
    }
}

@Composable
private fun ProjectCard(project: Project, onVerify: () -> Unit) {
    Surface(color = Color.White, shape = RoundedCornerShape(16.dp), border = BorderStroke(1.dp, CardBorder)) {
        Column(Modifier.padding(13.dp)) {
            Row(verticalAlignment = Alignment.Top) {
                Text(DateLabels.shortDate(project.date), style = MaterialTheme.typography.labelSmall, color = Muted, modifier = Modifier.width(52.dp))
                Column(Modifier.weight(1f)) {
                    Text(project.description, style = MaterialTheme.typography.titleMedium, color = Ink, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Spacer(Modifier.height(4.dp))
                    StatusBadge(project.status)
                }
                Spacer(Modifier.width(5.dp))
                Text(Money.format(project.amount), style = MaterialTheme.typography.titleMedium, color = Ink, modifier = Modifier.width(92.dp), textAlign = TextAlign.End)
            }
            if (project.status == ProjectStatus.CLAIMED) {
                Spacer(Modifier.height(8.dp))
                Surface(color = Color(0xFFF0FDFA), shape = RoundedCornerShape(10.dp)) {
                    Row(Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("Agency ගෙවීම claim කර ඇත. බැංකු SMS එක පරීක්ෂා කර තහවුරු කරන්න.", style = MaterialTheme.typography.labelSmall, color = Teal, modifier = Modifier.weight(1f))
                        TextButton(onClick = onVerify) { Text("තහවුරු", color = IncomeGreen, fontWeight = FontWeight.Bold) }
                    }
                }
            }
            if (project.status == ProjectStatus.VERIFIED && !project.isImported()) {
                Spacer(Modifier.height(5.dp))
                Text("තහවුරු කළේ " + DateLabels.date(project.verifiedAt), style = MaterialTheme.typography.labelSmall, color = IncomeGreen)
            }
        }
    }
}

@Composable
private fun IncomeCard(item: OtherIncome, onDelete: (String) -> Unit) {
    Surface(color = Color.White, shape = RoundedCornerShape(16.dp), border = BorderStroke(1.dp, CardBorder)) {
        Row(Modifier.fillMaxWidth().padding(start = 13.dp, top = 10.dp, bottom = 10.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(DateLabels.shortDate(item.date), style = MaterialTheme.typography.labelSmall, color = Muted, modifier = Modifier.width(52.dp))
            Column(Modifier.weight(1f)) {
                Text(item.source, style = MaterialTheme.typography.titleMedium, color = Ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(item.description, style = MaterialTheme.typography.labelSmall, color = Muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Text(Money.format(item.amount), style = MaterialTheme.typography.titleMedium, color = IncomeGreen, modifier = Modifier.width(92.dp), textAlign = TextAlign.End)
            IconButton(onClick = { onDelete(item.id) }) {
                Icon(Icons.Filled.Delete, contentDescription = "Delete", tint = Color(0xFF94A3B8), modifier = Modifier.size(19.dp))
            }
        }
    }
}
