package com.incomebalance.personal.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.incomebalance.core.DateLabels
import com.incomebalance.core.Money
import com.incomebalance.core.Payment
import com.incomebalance.core.Project
import com.incomebalance.personal.data.BankMessage
import com.incomebalance.personal.data.PersonalSnapshot
import com.incomebalance.personal.data.SyncStatus
import java.time.LocalDate

@Composable
fun AddTransactionDialog(onDismiss: () -> Unit, onSave: (String, Double, String, String) -> Unit) {
    var income by rememberSaveable { mutableStateOf(false) }
    var amount by rememberSaveable { mutableStateOf("") }
    var description by rememberSaveable { mutableStateOf("") }
    var category by rememberSaveable { mutableStateOf("") }
    var error by rememberSaveable { mutableStateOf<String?>(null) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (income) "ආදායමක් එකතු කරන්න" else "වියදමක් එකතු කරන්න", fontWeight = FontWeight.Bold) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = income, onClick = { income = true }, label = { Text("ආදායම") })
                    FilterChip(selected = !income, onClick = { income = false }, label = { Text("වියදම") })
                }
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = amount,
                    onValueChange = { amount = it.filter { ch -> ch.isDigit() || ch == '.' || ch == ',' } },
                    label = { Text("මුදල (Rs.)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(value = description, onValueChange = { description = it }, label = { Text("විස්තරය") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(value = category, onValueChange = { category = it }, label = { Text("වර්ගය (optional)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                if (error != null) {
                    Spacer(Modifier.height(8.dp))
                    Text(error!!, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
                }
            }
        },
        confirmButton = {
            Button(onClick = {
                val value = amount.replace(",", "").toDoubleOrNull()
                if (value == null || value <= 0.0) error = "වලංගු මුදලක් ඇතුළත් කරන්න"
                else onSave(if (income) "INCOME" else "EXPENSE", value, description, category)
            }) { Text("සුරකින්න") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("අවලංගු") } }
    )
}

@Composable
fun ProjectDialog(project: Project?, onDismiss: () -> Unit, onSave: (String, String, Double) -> Unit) {
    var date by rememberSaveable(project?.id) { mutableStateOf(project?.date ?: DateLabels.today()) }
    var description by rememberSaveable(project?.id) { mutableStateOf(project?.description ?: "") }
    var amount by rememberSaveable(project?.id) { mutableStateOf(project?.amount?.let { Money.plain(it) } ?: "") }
    var error by rememberSaveable { mutableStateOf<String?>(null) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (project == null) "Max project එකක් එකතු කරන්න" else "Project එක වෙනස් කරන්න", fontWeight = FontWeight.Bold) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text("මේ project එක agency app එකට sync වේ. ඔබේ බැංකු ගනුදෙනු sync නොවේ.", style = MaterialTheme.typography.bodyMedium, color = Muted)
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(value = date, onValueChange = { date = it }, label = { Text("දිනය (YYYY-MM-DD)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(value = description, onValueChange = { description = it }, label = { Text("විස්තරය") }, modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = amount,
                    onValueChange = { amount = it.filter { ch -> ch.isDigit() || ch == '.' || ch == ',' } },
                    label = { Text("මිල (Rs.)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                if (error != null) {
                    Spacer(Modifier.height(8.dp))
                    Text(error!!, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
                }
            }
        },
        confirmButton = {
            Button(onClick = {
                val value = amount.replace(",", "").toDoubleOrNull()
                val parsed = runCatching { LocalDate.parse(date) }.getOrNull()
                if (parsed == null) error = "දිනය YYYY-MM-DD ලෙස ඇතුළත් කරන්න"
                else if (description.isBlank()) error = "විස්තරය ඇතුළත් කරන්න"
                else if (value == null || value <= 0.0) error = "වලංගු මිලක් ඇතුළත් කරන්න"
                else onSave(parsed.toString(), description.trim(), value)
            }) { Text("සුරකින්න") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("අවලංගු") } }
    )
}

@Composable
fun PaymentDialog(payment: Payment?, onDismiss: () -> Unit, onSave: (String, Double, String, Boolean) -> Unit) {
    var date by rememberSaveable(payment?.id) { mutableStateOf(payment?.date ?: DateLabels.today()) }
    var amount by rememberSaveable(payment?.id) { mutableStateOf(payment?.amount?.let { Money.plain(it) } ?: "") }
    var note by rememberSaveable(payment?.id) { mutableStateOf(payment?.note ?: "") }
    var verified by rememberSaveable(payment?.id) { mutableStateOf(payment?.verified ?: false) }
    var error by rememberSaveable { mutableStateOf<String?>(null) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (payment == null) "ලැබුණු ගෙවීමක් සටහන් කරන්න" else "ගෙවීම වෙනස් කරන්න", fontWeight = FontWeight.Bold) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text("ආයතනයේ අයිතිකරු මාසෙකට වරක් දෙන ගෙවීම් මෙහි සටහන් වේ. තහවුරු කළ ගෙවීම් ඉතිරි මුදලෙන් අඩු වේ.", style = MaterialTheme.typography.bodyMedium, color = Muted)
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(value = date, onValueChange = { date = it }, label = { Text("දිනය (YYYY-MM-DD)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = amount,
                    onValueChange = { amount = it.filter { ch -> ch.isDigit() || ch == '.' || ch == ',' } },
                    label = { Text("මුදල (Rs.)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(value = note, onValueChange = { note = it }, label = { Text("සටහන (optional)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(10.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = verified, onCheckedChange = { verified = it })
                    Text("බැංකු ගිණුමට ලැබී ඇත (තහවුරු)", style = MaterialTheme.typography.bodyMedium, color = Ink)
                }
                if (error != null) {
                    Spacer(Modifier.height(8.dp))
                    Text(error!!, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
                }
            }
        },
        confirmButton = {
            Button(onClick = {
                val value = amount.replace(",", "").toDoubleOrNull()
                val parsed = runCatching { LocalDate.parse(date) }.getOrNull()
                if (parsed == null) error = "දිනය YYYY-MM-DD ලෙස ඇතුළත් කරන්න"
                else if (value == null || value <= 0.0) error = "වලංගු මුදලක් ඇතුළත් කරන්න"
                else onSave(parsed.toString(), value, note.trim(), verified)
            }) { Text("සුරකින්න") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("අවලංගු") } }
    )
}

@Composable
fun AddIncomeDialog(onDismiss: () -> Unit, onSave: (String, String, String, Double) -> Unit) {
    var date by rememberSaveable { mutableStateOf(DateLabels.today()) }
    var source by rememberSaveable { mutableStateOf("") }
    var description by rememberSaveable { mutableStateOf("") }
    var amount by rememberSaveable { mutableStateOf("") }
    var error by rememberSaveable { mutableStateOf<String?>(null) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("වෙනත් ආදායමක් එකතු කරන්න", fontWeight = FontWeight.Bold) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text("මේ ආදායම් විස්තර agency app එකට නොයයි.", style = MaterialTheme.typography.bodyMedium, color = Muted)
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(value = date, onValueChange = { date = it }, label = { Text("දිනය (YYYY-MM-DD)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(value = source, onValueChange = { source = it }, label = { Text("ආදායම් මූලාශ්‍රය") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(value = description, onValueChange = { description = it }, label = { Text("විස්තරය") }, modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = amount,
                    onValueChange = { amount = it.filter { ch -> ch.isDigit() || ch == '.' || ch == ',' } },
                    label = { Text("මුදල (Rs.)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                if (error != null) {
                    Spacer(Modifier.height(8.dp))
                    Text(error!!, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
                }
            }
        },
        confirmButton = {
            Button(onClick = {
                val value = amount.replace(",", "").toDoubleOrNull()
                val parsed = runCatching { LocalDate.parse(date) }.getOrNull()
                if (parsed == null) error = "දිනය YYYY-MM-DD ලෙස ඇතුළත් කරන්න"
                else if (source.isBlank()) error = "මූලාශ්‍රය ඇතුළත් කරන්න"
                else if (value == null || value <= 0.0) error = "වලංගු මුදලක් ඇතුළත් කරන්න"
                else onSave(parsed.toString(), source.trim(), description.trim(), value)
            }) { Text("සුරකින්න") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("අවලංගු") } }
    )
}

@Composable
fun VerifyPaymentDialog(payment: Payment, message: BankMessage?, onDismiss: () -> Unit, onConfirm: (String?) -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("ලැබුණු ගෙවීම තහවුරු කරන්න", fontWeight = FontWeight.Bold) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text(payment.note.ifBlank { "Max Advertising ගෙවීම" }, style = MaterialTheme.typography.titleMedium, color = Ink)
                Spacer(Modifier.height(3.dp))
                Text(Money.format(payment.amount), style = MaterialTheme.typography.headlineSmall, color = Teal)
                Spacer(Modifier.height(5.dp))
                Text("අයිතිකරු සටහන් කළ දිනය " + DateLabels.shortDate(payment.date), style = MaterialTheme.typography.bodyMedium, color = Muted)
                Spacer(Modifier.height(14.dp))
                if (message != null) {
                    Text("ගැළපෙන බැංකු SMS එක", style = MaterialTheme.typography.labelLarge, color = IncomeGreen)
                    Spacer(Modifier.height(5.dp))
                    Surface(color = Color(0xFFECFDF5), shape = RoundedCornerShape(12.dp), border = BorderStroke(1.dp, Color(0xFFA7F3D0))) {
                        Column(Modifier.padding(12.dp)) {
                            Text(message.bank + " • " + DateLabels.date(message.receivedAt) + " " + DateLabels.time(message.receivedAt), style = MaterialTheme.typography.labelSmall, color = Muted)
                            Spacer(Modifier.height(4.dp))
                            Text(message.body, style = MaterialTheme.typography.bodyMedium, color = Ink)
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    Text("මේ SMS එක ඔබේ bank account එකට ලැබුණු බව පරීක්ෂා කර තහවුරු කරන්න. තහවුරු කළ පසු agency app එකේත් ගෙවීම ලැබුණු ලෙස යාවත්කාලීන වේ.", style = MaterialTheme.typography.bodyMedium, color = Muted)
                } else {
                    Surface(color = Color(0xFFFFFBEB), shape = RoundedCornerShape(12.dp), border = BorderStroke(1.dp, Color(0xFFFDE68A))) {
                        Column(Modifier.padding(12.dp)) {
                            Text("ගැළපෙන බැංකු SMS එකක් හමු නොවීය", fontWeight = FontWeight.SemiBold, color = Color(0xFF92400E))
                            Spacer(Modifier.height(4.dp))
                            Text("SMS එක ලැබී ඇත්නම්, Messages tab එකේ එය පෙනෙන්නට තිබිය යුතුයි. නැත්නම් manual තහවුරු කිරීමක් ලෙස සටහන් වේ.", style = MaterialTheme.typography.bodyMedium, color = Color(0xFF92400E))
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = { onConfirm(message?.id) }, colors = ButtonDefaults.buttonColors(containerColor = IncomeGreen)) {
                Text(if (message != null) "ගෙවීම ලැබුණා" else "SMS නැතුව තහවුරු")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("පසුව") } }
    )
}

@Composable
fun SettingsDialog(
    snapshot: PersonalSnapshot,
    sync: SyncStatus,
    hasSmsPermission: Boolean,
    onDismiss: () -> Unit,
    onSaveOpeningBalance: (Double) -> Unit,
    onRequestPermission: () -> Unit,
    onScanInbox: () -> Unit,
    onSync: () -> Unit
) {
    var balance by rememberSaveable { mutableStateOf(if (snapshot.initialBalance == 0.0) "" else snapshot.initialBalance.toString()) }
    Dialog(onDismissRequest = onDismiss) {
        Surface(shape = RoundedCornerShape(24.dp), color = Color.White) {
            Column(Modifier.fillMaxWidth().heightIn(max = 620.dp).verticalScroll(rememberScrollState()).padding(20.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("සැකසුම්", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f), color = Ink)
                    TextButton(onClick = onDismiss) { Text("වසන්න") }
                }
                Spacer(Modifier.height(8.dp))
                Text("ආරම්භක බැංකු ශේෂය", style = MaterialTheme.typography.labelLarge, color = Ink)
                Spacer(Modifier.height(6.dp))
                OutlinedTextField(
                    value = balance,
                    onValueChange = { balance = it.filter { ch -> ch.isDigit() || ch == '.' || ch == ',' } },
                    label = { Text("Rs.") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(6.dp))
                Button(onClick = { balance.replace(",", "").toDoubleOrNull()?.let(onSaveOpeningBalance) }, modifier = Modifier.fillMaxWidth()) {
                    Text("ශේෂය යාවත්කාලීන කරන්න")
                }
                Spacer(Modifier.height(18.dp))
                HorizontalDivider()
                Spacer(Modifier.height(14.dp))
                Text("බැංකු SMS", style = MaterialTheme.typography.labelLarge, color = Ink)
                Spacer(Modifier.height(4.dp))
                Text(
                    if (hasSmsPermission) "SMS කියවීමේ අවසරය ලබා දී ඇත. බැංකු SMS පමණක් උපකරණයේම කියවේ."
                    else "අලුත් බැංකු SMS ලබාගැනීමට SMS අවසරය අවශ්‍යයි. දත්ත cloud එකට නොයයි.",
                    style = MaterialTheme.typography.bodyMedium, color = Muted
                )
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (!hasSmsPermission) OutlinedButton(onClick = onRequestPermission) { Text("අවසර දෙන්න") }
                    OutlinedButton(onClick = onScanInbox, enabled = hasSmsPermission) { Text("SMS නැවත scan") }
                }
                Spacer(Modifier.height(18.dp))
                HorizontalDivider()
                Spacer(Modifier.height(14.dp))
                Text("Max sync", style = MaterialTheme.typography.labelLarge, color = Ink)
                Spacer(Modifier.height(4.dp))
                Text(
                    if (sync.syncing) "Sync වෙමින්..." else if (sync.error != null) "Sync දෝෂය: ${sync.error}" else "අවසන් sync: " + if (snapshot.lastSyncAt == 0L) "තවම නැත" else DateLabels.date(snapshot.lastSyncAt) + " " + DateLabels.time(snapshot.lastSyncAt),
                    style = MaterialTheme.typography.bodyMedium, color = if (sync.error != null) ExpenseRed else Muted
                )
                Spacer(Modifier.height(8.dp))
                OutlinedButton(onClick = onSync, enabled = !sync.syncing) { Text(if (sync.syncing) "Sync වෙමින්..." else "දැන් sync කරන්න") }
                Spacer(Modifier.height(18.dp))
                HorizontalDivider()
                Spacer(Modifier.height(14.dp))
                Text("Max Advertising ගිණුම", style = MaterialTheme.typography.labelLarge, color = Ink)
                Spacer(Modifier.height(4.dp))
                Text(
                    "මුළු ඇණවුම් " + Money.format(snapshot.billed) + " • ලැබුණා " + Money.format(snapshot.paid) + " • ඉතිරි " + Money.format(snapshot.due),
                    style = MaterialTheme.typography.bodyMedium, color = Muted
                )
                Spacer(Modifier.height(3.dp))
                Text("ඔබ තහවුරු කරන ගෙවීම් අනුව යාවත්කාලීන වේ. මේ ගණනය agency app එකේ ද පෙනේ.", style = MaterialTheme.typography.labelSmall, color = Color(0xFF94A3B8))
                Spacer(Modifier.height(18.dp))
                HorizontalDivider()
                Spacer(Modifier.height(14.dp))
                Text("පෞද්ගලිකත්වය", style = MaterialTheme.typography.labelLarge, color = Ink)
                Spacer(Modifier.height(5.dp))
                Text("ඔබේ බැංකු ගනුදෙනු, ශේෂය, වියදම් සහ වෙනත් ආදායම් සියල්ල මේ උපකරණයේ පමණක් ගබඩා වේ. Max Advertising app එකට යන්නේ project විස්තර සහ ගෙවීම් තත්ත්වය පමණි.", style = MaterialTheme.typography.bodyMedium, color = Muted)
                Spacer(Modifier.height(14.dp))
                Text("Workspace: " + "972f20ae".take(8) + "…   •   v1.0.0", style = MaterialTheme.typography.labelSmall, color = Color(0xFF94A3B8))
            }
        }
    }
}
