package com.incomebalance.personal.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.incomebalance.core.DateLabels
import com.incomebalance.core.Money
import com.incomebalance.core.Payment
import com.incomebalance.core.Project
import com.incomebalance.personal.data.PersonalSnapshot

/**
 * Max Advertising income on its own page: the projects I billed and the owner's payments.
 * A payment only reaches the bank balance once I confirm it.
 */
@Composable
fun MaxScreen(
    snapshot: PersonalSnapshot,
    onAddProject: () -> Unit,
    onEditProject: (String) -> Unit,
    onDeleteProject: (String) -> Unit,
    onAddPayment: () -> Unit,
    onEditPayment: (String) -> Unit,
    onDeletePayment: (String) -> Unit,
    onVerifyPayment: (String) -> Unit
) {
    val awaiting = snapshot.awaitingPayments
    val received = snapshot.maxPayments
    val projectMonths = snapshot.projects.map { it.date.take(7) }.distinct().sortedDescending()

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Text("Max Advertising", style = MaterialTheme.typography.titleLarge, color = Ink)
            Text("මගේ Max Advertising ආදායම්", style = MaterialTheme.typography.labelSmall, color = Muted)
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                MetricTile("මුළු ඇණවුම්", Money.format(snapshot.billed), Amber, Modifier.weight(1f), dot = true)
                MetricTile("ගෙවා ඇති මුදල", Money.format(snapshot.paid), IncomeGreen, Modifier.weight(1f), dot = true)
                MetricTile("ගෙවිය යුතු මුදල", Money.format(snapshot.due), WarnAmber, Modifier.weight(1f), dot = true)
            }
        }

        // Both adds sit right at the top, so a new project or payment is never buried.
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = onAddProject, modifier = Modifier.weight(1f)) {
                    Text("+ Project", maxLines = 1)
                }
                Button(onClick = onAddPayment, modifier = Modifier.weight(1f)) {
                    Text("+ ගෙවීම", maxLines = 1)
                }
            }
        }

        // ---- Payments waiting for me ----
        if (awaiting.isNotEmpty()) {
            item {
                Text("තහවුරු කිරීමට ඇති ගෙවීම්", style = MaterialTheme.typography.titleMedium, color = Ink)
                Text(
                    "තහවුරු කළ පසු එම මුදල බැංකු ශේෂයට එකතු වේ.",
                    style = MaterialTheme.typography.labelSmall, color = Muted
                )
            }
            items(awaiting, key = { "aw_" + it.id }) { payment ->
                PaymentCard(
                    payment = payment,
                    onEdit = { onEditPayment(payment.id) },
                    onDelete = { onDeletePayment(payment.id) },
                    onVerify = { onVerifyPayment(payment.id) }
                )
            }
        }

        // ---- Received payments ----
        item(key = "pay_h") {
            Row(Modifier.fillMaxWidth().padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("ලැබුණු ගෙවීම්", style = MaterialTheme.typography.titleMedium, color = Ink, modifier = Modifier.weight(1f))
                Text(Money.format(snapshot.paid), style = MaterialTheme.typography.labelLarge, color = IncomeGreen)
            }
        }
        if (received.isEmpty()) {
            item {
                Text("තවම ලැබුණු ගෙවීම් නැත", style = MaterialTheme.typography.bodyMedium, color = Muted)
            }
        } else {
            items(received, key = { "p_" + it.id }) { payment ->
                PaymentCard(
                    payment = payment,
                    onEdit = { onEditPayment(payment.id) },
                    onDelete = { onDeletePayment(payment.id) },
                    onVerify = null
                )
            }
        }

        // ---- Projects ----
        item(key = "proj_h") {
            Row(Modifier.fillMaxWidth().padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Projects", style = MaterialTheme.typography.titleMedium, color = Ink, modifier = Modifier.weight(1f))
                Text(Money.format(snapshot.billed), style = MaterialTheme.typography.labelLarge, color = Amber)
            }
        }
        if (snapshot.projects.isEmpty()) {
            item {
                Surface(
                    onClick = onAddProject,
                    shape = RoundedCornerShape(16.dp),
                    color = Color.White,
                    border = BorderStroke(1.dp, CardBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(Modifier.padding(18.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("+", style = MaterialTheme.typography.headlineSmall, color = Teal)
                        Text("තවම projects නැත", fontWeight = FontWeight.SemiBold, color = Ink)
                        Text("ඔබ බාරගත් Max project එකක් එකතු කරන්න.", style = MaterialTheme.typography.labelSmall, color = Muted)
                    }
                }
            }
        } else {
            projectMonths.forEach { mk ->
                val projects = snapshot.projects.filter { it.date.take(7) == mk }.sortedByDescending { it.date }
                item(key = "h_$mk") {
                    Row(Modifier.fillMaxWidth().padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(DateLabels.monthLabel(mk), style = MaterialTheme.typography.labelLarge, color = Muted, modifier = Modifier.weight(1f))
                        Text(Money.format(projects.sumOf { it.amount }), style = MaterialTheme.typography.labelLarge, color = Muted)
                    }
                }
                items(projects, key = { it.id }) { project ->
                    ProjectCard(project, onEdit = { onEditProject(project.id) }, onDelete = { onDeleteProject(project.id) })
                }
            }
        }
        item {
            InfoNote("Projects සහ ගෙවීම් Max Advertising app එකට sync වේ. බැංකු ගනුදෙනු මෙහි නොයයි.")
            Spacer(Modifier.height(56.dp))
        }
    }
}

@Composable
private fun PaymentCard(payment: Payment, onEdit: () -> Unit, onDelete: () -> Unit, onVerify: (() -> Unit)?) {
    Surface(
        color = Color.White,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, if (payment.verified) CardBorder else WarnAmberBorder)
    ) {
        Column(Modifier.padding(start = 12.dp, top = 10.dp, end = 2.dp, bottom = if (onVerify == null) 8.dp else 2.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(34.dp).clip(RoundedCornerShape(10.dp)).background(if (payment.verified) IncomeSoft else WarnAmberSoft), contentAlignment = Alignment.Center) {
                    Icon(
                        Icons.Filled.Check,
                        contentDescription = null,
                        tint = if (payment.verified) IncomeGreen else WarnAmber,
                        modifier = Modifier.size(17.dp)
                    )
                }
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        payment.note.ifBlank { "Max Advertising ගෙවීම" },
                        style = MaterialTheme.typography.titleMedium, color = Ink, maxLines = 1, overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        DateLabels.shortDate(payment.date) + " • " + if (payment.verified) "තහවුරු කළා" else "තහවුරු කිරීමට ඇත",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (payment.verified) IncomeGreen else WarnAmber
                    )
                }
                Text(
                    "+ " + Money.format(payment.amount),
                    style = MaterialTheme.typography.titleMedium,
                    color = if (payment.verified) IncomeGreen else Muted
                )
                IconButton(onClick = onEdit) {
                    Icon(Icons.Filled.Edit, contentDescription = "සංස්කරණය", tint = Color(0xFF64748B), modifier = Modifier.size(18.dp))
                }
                IconButton(onClick = onDelete) {
                    Icon(Icons.Filled.Delete, contentDescription = "ඉවත් කරන්න", tint = Color(0xFF94A3B8), modifier = Modifier.size(18.dp))
                }
            }
            if (onVerify != null) {
                Row(horizontalArrangement = Arrangement.End, modifier = Modifier.fillMaxWidth()) {
                    TextButton(onClick = onVerify) {
                        Text("ලැබුණා තහවුරු කරන්න", color = IncomeGreen, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

@Composable
private fun ProjectCard(project: Project, onEdit: () -> Unit, onDelete: () -> Unit) {
    Surface(color = Color.White, shape = RoundedCornerShape(14.dp), border = BorderStroke(1.dp, CardBorder)) {
        Row(
            Modifier.fillMaxWidth().padding(start = 12.dp, top = 10.dp, bottom = 10.dp, end = 2.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(DateLabels.shortDate(project.date), style = MaterialTheme.typography.labelSmall, color = Muted, modifier = Modifier.width(52.dp))
            Column(Modifier.weight(1f)) {
                Text(project.description, style = MaterialTheme.typography.titleMedium, color = Ink, maxLines = 2, overflow = TextOverflow.Ellipsis)
                if (project.imported) Text("පැරණි වාර්තාව", style = MaterialTheme.typography.labelSmall, color = Muted)
            }
            Text(Money.format(project.amount), style = MaterialTheme.typography.titleMedium, color = Ink, maxLines = 1)
            IconButton(onClick = onEdit) {
                Icon(Icons.Filled.Edit, contentDescription = "සංස්කරණය", tint = Color(0xFF64748B), modifier = Modifier.size(18.dp))
            }
            IconButton(onClick = onDelete) {
                Icon(Icons.Filled.Delete, contentDescription = "ඉවත් කරන්න", tint = Color(0xFF94A3B8), modifier = Modifier.size(18.dp))
            }
        }
    }
}
