package com.incomebalance.personal.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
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
import com.incomebalance.core.Payment
import com.incomebalance.core.Project
import com.incomebalance.personal.data.OtherIncome
import com.incomebalance.personal.data.PersonalSnapshot
import java.time.LocalDate

enum class BusinessMode { PROJECTS, INCOME }

@Composable
fun BusinessScreen(
    snapshot: PersonalSnapshot,
    mode: BusinessMode,
    onModeChange: (BusinessMode) -> Unit,
    onAddProject: () -> Unit,
    onEditProject: (String) -> Unit,
    onDeleteProject: (String) -> Unit,
    onAddPayment: () -> Unit,
    onEditPayment: (String) -> Unit,
    onDeletePayment: (String) -> Unit,
    onVerifyPayment: (String) -> Unit,
    onAddIncome: () -> Unit,
    onDeleteIncome: (String) -> Unit
) {
    val projectMonths = snapshot.projects.map { it.date.take(7) }.distinct().sortedDescending()
    val incomeMonths = snapshot.otherIncomes.map { it.date.take(7) }.distinct().sortedDescending()
    val thisMonth = LocalDate.now().toString().take(7)
    val awaiting = snapshot.awaitingPayments

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Text("ව්‍යාපාරික ආදායම්", style = MaterialTheme.typography.titleLarge, color = Ink)
            Text("Max Advertising projects, ලැබුණු මුදල් සහ අනෙකුත් ආදායම්", style = MaterialTheme.typography.labelSmall, color = Muted)
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                FilterChip(selected = mode == BusinessMode.PROJECTS, onClick = { onModeChange(BusinessMode.PROJECTS) }, label = { Text("Max ඇණවුම්") })
                FilterChip(selected = mode == BusinessMode.INCOME, onClick = { onModeChange(BusinessMode.INCOME) }, label = { Text("වෙනත් ආදායම්") })
            }
        }

        if (mode == BusinessMode.PROJECTS) {
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    MetricTile("මුළු ඇණවුම්", Money.format(snapshot.billed), Amber, Modifier.weight(1f))
                    MetricTile("ලැබුණා", Money.format(snapshot.paid), IncomeGreen, Modifier.weight(1f))
                    MetricTile("ඉතිරි", Money.format(snapshot.due), Color(0xFFB45309), Modifier.weight(1f))
                }
                Spacer(Modifier.height(8.dp))
                Text("ලැබෙන්නේ එක project එකකට වෙන වෙනම නොව, ආයතනයේ අයිතිකරු දෙන ගෙවීම් වලිනි. ඔහු ගෙවීමක් සටහන් කළ පසු ඔබ තහවුරු කළ විට ලැබුණා සහ ඉතිරි යාවත්කාලීන වේ.", style = MaterialTheme.typography.labelSmall, color = Muted)
            }
            if (awaiting.isNotEmpty()) {
                item {
                    Surface(color = Color(0xFFFFFBEB), shape = RoundedCornerShape(16.dp), border = BorderStroke(1.dp, Color(0xFFFDE68A))) {
                        Column(Modifier.padding(14.dp)) {
                            Text("තහවුරු කිරීමට ඇති ගෙවීම් " + awaiting.size, fontWeight = FontWeight.SemiBold, color = Color(0xFF92400E))
                            Spacer(Modifier.height(4.dp))
                            Text("අයිතිකරු ගෙවීමක් සටහන් කර ඇත. බැංකු SMS එක බලා තහවුරු කරන්න.", style = MaterialTheme.typography.labelSmall, color = Color(0xFF92400E))
                        }
                    }
                }
                items(awaiting, key = { "aw_" + it.id }) { payment ->
                    AwaitingPaymentCard(payment, onVerify = { onVerifyPayment(payment.id) })
                }
            }

            item(key = "pay_h") {
                Row(Modifier.fillMaxWidth().padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("ලැබුණු ගෙවීම්", style = MaterialTheme.typography.titleMedium, color = Ink, modifier = Modifier.weight(1f))
                    Text(Money.format(snapshot.paid), style = MaterialTheme.typography.labelLarge, color = IncomeGreen)
                }
            }
            if (snapshot.payments.isEmpty()) {
                item { Text("තවම ගෙවීම් සටහන් නැත", style = MaterialTheme.typography.bodyMedium, color = Muted) }
            } else {
                items(snapshot.payments, key = { it.id }) { payment ->
                    PaymentCard(payment, onEdit = { onEditPayment(payment.id) }, onDelete = { onDeletePayment(payment.id) })
                }
            }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = onAddPayment, modifier = Modifier.weight(1f)) { Text("ගෙවීමක් එකතු කරන්න") }
                    OutlinedButton(onClick = onAddProject, modifier = Modifier.weight(1f)) { Text("project එකතු කරන්න") }
                }
            }
            item {
                Text("මේ විස්තර agency app එකට sync වේ. බැංකු ගනුදෙනු, ශේෂය සහ වියදම් කිසිවිටෙකත් එහි නොයයි.", style = MaterialTheme.typography.labelSmall, color = Color(0xFF94A3B8), modifier = Modifier.padding(vertical = 6.dp))
            }
            if (snapshot.projects.isEmpty()) {
                item { EmptyState("තවම projects නැත", "ඔබ බාරගත් Max project එකක් date, description සහ price සමඟ එකතු කරන්න.", "+") }
            }

            projectMonths.forEach { mk ->
                val projects = snapshot.projects.filter { it.date.take(7) == mk }.sortedByDescending { it.date }
                item(key = "h_$mk") {
                    Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(DateLabels.monthLabel(mk), style = MaterialTheme.typography.titleMedium, color = Ink, modifier = Modifier.weight(1f))
                        Text(Money.format(projects.sumOf { it.amount }), style = MaterialTheme.typography.labelLarge, color = Muted)
                    }
                }
                item(key = "th_$mk") {
                    Row(Modifier.fillMaxWidth().padding(top = 2.dp, bottom = 1.dp)) {
                        Text("දිනය", style = MaterialTheme.typography.labelSmall, color = Muted, modifier = Modifier.width(52.dp))
                        Text("විස්තරය", style = MaterialTheme.typography.labelSmall, color = Muted, modifier = Modifier.weight(1f))
                        Text("මිල", style = MaterialTheme.typography.labelSmall, color = Muted, modifier = Modifier.width(104.dp), textAlign = TextAlign.End)
                    }
                }
                items(projects, key = { it.id }) { project ->
                    ProjectCard(project = project, onEdit = { onEditProject(project.id) }, onDelete = { onDeleteProject(project.id) })
                }
            }
        } else {
            item {
                val monthTotal = snapshot.otherIncomes.filter { it.date.take(7) == thisMonth }.sumOf { it.amount }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    MetricTile("මේ මාසයේ", Money.format(monthTotal), Teal, Modifier.weight(1f))
                    MetricTile("සියල්ල", Money.format(snapshot.otherIncomes.sumOf { it.amount }), IncomeGreen, Modifier.weight(1f))
                }
            }

            if (snapshot.otherIncomes.isEmpty()) {
                item { EmptyState("තවම අනෙකුත් ආදායම් නැත", "Freelance, salary, bonus වැනි ආදායම් date සමඟ එකතු කරන්න.", "+") }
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
                OutlinedButton(onClick = onAddIncome, modifier = Modifier.fillMaxWidth()) { Text("වෙනත් ආදායමක් එකතු කරන්න") }
            }
            item {
                Text("මේ ආදායම් සහ වියදම් පිළිබඳ කිසිදු තොරතුරක් agency app එකට නොයයි.", style = MaterialTheme.typography.labelSmall, color = Color(0xFF94A3B8), modifier = Modifier.padding(vertical = 6.dp))
            }
        }
    }
}

@Composable
private fun ProjectCard(project: Project, onEdit: () -> Unit, onDelete: () -> Unit) {
    Surface(color = Color.White, shape = RoundedCornerShape(16.dp), border = BorderStroke(1.dp, CardBorder)) {
        Row(
            Modifier.fillMaxWidth().padding(start = 13.dp, top = 10.dp, bottom = 10.dp, end = 2.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(DateLabels.shortDate(project.date), style = MaterialTheme.typography.labelSmall, color = Muted, modifier = Modifier.width(52.dp))
            Column(Modifier.weight(1f)) {
                Text(project.description, style = MaterialTheme.typography.titleMedium, color = Ink, maxLines = 2, overflow = TextOverflow.Ellipsis)
                if (project.imported) {
                    Text("පැරණි වාර්තාව", style = MaterialTheme.typography.labelSmall, color = Muted)
                }
            }
            Text(Money.format(project.amount), style = MaterialTheme.typography.titleMedium, color = Ink, modifier = Modifier.width(92.dp), textAlign = TextAlign.End)
            IconButton(onClick = onEdit) {
                Icon(Icons.Filled.Edit, contentDescription = "Edit", tint = Color(0xFF64748B), modifier = Modifier.size(18.dp))
            }
            IconButton(onClick = onDelete) {
                Icon(Icons.Filled.Delete, contentDescription = "Delete", tint = Color(0xFF94A3B8), modifier = Modifier.size(18.dp))
            }
        }
    }
}

@Composable
private fun AwaitingPaymentCard(payment: Payment, onVerify: () -> Unit) {
    Surface(color = Color.White, shape = RoundedCornerShape(16.dp), border = BorderStroke(1.dp, Color(0xFFFDE68A))) {
        Column(Modifier.padding(13.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(DateLabels.shortDate(payment.date), style = MaterialTheme.typography.labelSmall, color = Muted, modifier = Modifier.width(52.dp))
                Column(Modifier.weight(1f)) {
                    Text(payment.note.ifBlank { "අයිතිකරු ගෙවීම" }, style = MaterialTheme.typography.titleMedium, color = Ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text("අයිතිකරු සටහන් කළ ගෙවීමක්", style = MaterialTheme.typography.labelSmall, color = Color(0xFF92400E))
                }
                Text(Money.format(payment.amount), style = MaterialTheme.typography.titleMedium, color = Ink)
            }
            Spacer(Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.End, modifier = Modifier.fillMaxWidth()) {
                TextButton(onClick = onVerify) { Text("බැංකු SMS එකෙන් තහවුරු කරන්න", color = IncomeGreen, fontWeight = FontWeight.Bold) }
            }
        }
    }
}

@Composable
private fun PaymentCard(payment: Payment, onEdit: () -> Unit, onDelete: () -> Unit) {
    Surface(color = Color.White, shape = RoundedCornerShape(16.dp), border = BorderStroke(1.dp, CardBorder)) {
        Row(
            Modifier.fillMaxWidth().padding(start = 13.dp, top = 10.dp, bottom = 10.dp, end = 2.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(DateLabels.shortDate(payment.date), style = MaterialTheme.typography.labelSmall, color = Muted, modifier = Modifier.width(52.dp))
            Column(Modifier.weight(1f)) {
                Text(payment.note.ifBlank { "Max Advertising ගෙවීම" }, style = MaterialTheme.typography.titleMedium, color = Ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(if (payment.verified) "තහවුරු කළා" else "තහවුරු කිරීමට ඇත", style = MaterialTheme.typography.labelSmall, color = if (payment.verified) IncomeGreen else Color(0xFF92400E))
            }
            Text(Money.format(payment.amount), style = MaterialTheme.typography.titleMedium, color = if (payment.verified) IncomeGreen else Muted, modifier = Modifier.width(92.dp), textAlign = TextAlign.End)
            IconButton(onClick = onEdit) {
                Icon(Icons.Filled.Edit, contentDescription = "Edit", tint = Color(0xFF64748B), modifier = Modifier.size(18.dp))
            }
            IconButton(onClick = onDelete) {
                Icon(Icons.Filled.Delete, contentDescription = "Delete", tint = Color(0xFF94A3B8), modifier = Modifier.size(18.dp))
            }
        }
    }
}

@Composable
private fun IncomeCard(item: OtherIncome, onDelete: (String) -> Unit) {
    Surface(color = Color.White, shape = RoundedCornerShape(16.dp), border = BorderStroke(1.dp, CardBorder)) {
        Row(
            Modifier.fillMaxWidth().padding(start = 13.dp, top = 10.dp, bottom = 10.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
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
