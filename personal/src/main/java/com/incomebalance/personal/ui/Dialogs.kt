package com.incomebalance.personal.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.incomebalance.core.DateLabels
import com.incomebalance.core.Money
import com.incomebalance.core.Payment
import com.incomebalance.core.Project
import com.incomebalance.personal.data.BankMessage
import com.incomebalance.personal.data.LedgerItem
import com.incomebalance.personal.data.PersonalSnapshot
import com.incomebalance.personal.data.SyncStatus
import java.time.LocalDate

private fun parseAmount(raw: String): Double? = raw.replace(",", "").trim().toDoubleOrNull()?.takeIf { it > 0.0 }

private fun amountFilter(value: String) = value.filter { it.isDigit() || it == '.' || it == ',' }

@Composable
private fun AmountField(value: String, onChange: (String) -> Unit, label: String = "මුදල (Rs.)") {
    OutlinedTextField(
        value = value,
        onValueChange = { onChange(amountFilter(it)) },
        label = { Text(label) },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        singleLine = true,
        modifier = Modifier.fillMaxWidth()
    )
}

/**
 * One dialog for adding or editing an income or expense. Only the essentials are asked:
 * what it was, how much and when. The category defaults from the title.
 */
@Composable
fun EntryDialog(
    type: String,
    existing: LedgerItem?,
    onDismiss: () -> Unit,
    onSave: (date: String, title: String, category: String, note: String, amount: Double, confirmNow: Boolean) -> Unit
) {
    val income = type == "INCOME"
    var amount by rememberSaveable(existing?.id) { mutableStateOf(existing?.amount?.toString() ?: "") }
    var title by rememberSaveable(existing?.id) { mutableStateOf(existing?.title ?: "") }
    var date by rememberSaveable(existing?.id) { mutableStateOf(existing?.date ?: DateLabels.today()) }
    var showMore by rememberSaveable(existing?.id) { mutableStateOf(false) }
    var category by rememberSaveable(existing?.id) { mutableStateOf(existing?.category ?: "") }
    var note by rememberSaveable(existing?.id) { mutableStateOf(existing?.note ?: "") }
    var confirmNow by rememberSaveable(existing?.id) { mutableStateOf(existing == null) }
    var error by rememberSaveable(existing?.id) { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                (if (existing == null) "" else "සංස්කරණය • ") + (if (income) "ආදායමක්" else "වියදමක්"),
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                AmountField(amount, { amount = it })
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text(if (income) "ආදායම කුමක්ද?" else "වියදම කුමක්ද?") },
                    placeholder = { Text(if (income) "උදා: වෙනත් ගෙවීමක්" else "උදා: ඉන්ධන") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = date,
                    onValueChange = { date = it },
                    label = { Text("දිනය (YYYY-MM-DD)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                TextButton(onClick = { showMore = !showMore }) {
                    Text(if (showMore) "අමතර විස්තර සඟවන්න" else "අමතර විස්තර", color = Teal)
                }
                if (showMore) {
                    OutlinedTextField(
                        value = category,
                        onValueChange = { category = it },
                        label = { Text("වර්ගය (අවශ්‍ය නැත)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(10.dp))
                    OutlinedTextField(
                        value = note,
                        onValueChange = { note = it },
                        label = { Text("සටහන (අවශ්‍ය නැත)") },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                if (existing == null || !existing.confirmed) {
                    Spacer(Modifier.height(6.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Switch(checked = confirmNow, onCheckedChange = { confirmNow = it })
                        Spacer(Modifier.width(8.dp))
                        Text(
                            if (income) "ලැබුණා ලෙස දැන්ම තහවුරු කරන්න" else "ගෙව්වා ලෙස දැන්ම තහවුරු කරන්න",
                            style = MaterialTheme.typography.bodyMedium,
                            color = Muted
                        )
                    }
                    Text(
                        "තහවුරු කළ පසු පමණක් බැංකු ශේෂයට " + (if (income) "එකතු වේ" else "අඩු වේ") + ".",
                        style = MaterialTheme.typography.labelSmall,
                        color = WarnAmber
                    )
                }
                error?.let {
                    Spacer(Modifier.height(6.dp))
                    Text(it, color = ExpenseRed, style = MaterialTheme.typography.labelSmall)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val value = parseAmount(amount)
                    val parsed = runCatching { LocalDate.parse(date.trim()) }.getOrNull()
                    when {
                        parsed == null -> error = "දිනය YYYY-MM-DD ලෙස ඇතුළත් කරන්න"
                        value == null -> error = "වලංගු මුදලක් ඇතුළත් කරන්න"
                        else -> {
                            val defaultCategory = if (income) "ආදායම" else "වියදම"
                            onSave(
                                parsed.toString(),
                                title.trim().ifBlank { defaultCategory },
                                category.trim().ifBlank { defaultCategory },
                                note.trim(),
                                value,
                                if (existing == null || !existing.confirmed) confirmNow else true
                            )
                        }
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = if (income) IncomeGreen else ExpenseRed)
            ) { Text("සුරකින්න") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("අවලංගු") } }
    )
}

@Composable
fun ConfirmDeleteDialog(what: String, onDismiss: () -> Unit, onConfirm: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("ඉවත් කරන්නද?", fontWeight = FontWeight.Bold) },
        text = { Text(what + " ඉවත් කරනු ඇත. මෙය නැවත ලබාගත නොහැක.", style = MaterialTheme.typography.bodyMedium, color = Muted) },
        confirmButton = {
            Button(onClick = onConfirm, colors = ButtonDefaults.buttonColors(containerColor = ExpenseRed)) { Text("ඉවත් කරන්න") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("අවලංගු") } }
    )
}

@Composable
fun ProjectDialog(existing: Project?, onDismiss: () -> Unit, onSave: (date: String, description: String, amount: Double) -> Unit) {
    var amount by rememberSaveable { mutableStateOf(existing?.amount?.toString() ?: "") }
    var description by rememberSaveable { mutableStateOf(existing?.description ?: "") }
    var date by rememberSaveable { mutableStateOf(existing?.date ?: DateLabels.today()) }
    var error by rememberSaveable { mutableStateOf<String?>(null) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (existing == null) "Max project එකක්" else "Project සංස්කරණය", fontWeight = FontWeight.Bold) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                AmountField(amount, { amount = it }, "ගාස්තුව (Rs.)")
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = { Text("විස්තරය") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = date,
                    onValueChange = { date = it },
                    label = { Text("දිනය (YYYY-MM-DD)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                error?.let {
                    Spacer(Modifier.height(6.dp))
                    Text(it, color = ExpenseRed, style = MaterialTheme.typography.labelSmall)
                }
            }
        },
        confirmButton = {
            Button(onClick = {
                val value = parseAmount(amount)
                val parsed = runCatching { LocalDate.parse(date.trim()) }.getOrNull()
                when {
                    description.isBlank() -> error = "විස්තරය ඇතුළත් කරන්න"
                    parsed == null -> error = "දිනය YYYY-MM-DD ලෙස ඇතුළත් කරන්න"
                    value == null -> error = "වලංගු මුදලක් ඇතුළත් කරන්න"
                    else -> onSave(parsed.toString(), description.trim(), value)
                }
            }) { Text("සුරකින්න") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("අවලංගු") } }
    )
}

@Composable
fun PaymentDialog(existing: Payment?, onDismiss: () -> Unit, onSave: (date: String, amount: Double, note: String) -> Unit) {
    var amount by rememberSaveable { mutableStateOf(existing?.amount?.toString() ?: "") }
    var note by rememberSaveable { mutableStateOf(existing?.note ?: "") }
    var date by rememberSaveable { mutableStateOf(existing?.date ?: DateLabels.today()) }
    var error by rememberSaveable { mutableStateOf<String?>(null) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (existing == null) "Max ගෙවීමක්" else "ගෙවීම සංස්කරණය", fontWeight = FontWeight.Bold) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text(
                    "ගෙවීම තහවුරු කළ පසු පමණක් බැංකු ශේෂයට එකතු වේ.",
                    style = MaterialTheme.typography.labelSmall,
                    color = WarnAmber
                )
                Spacer(Modifier.height(10.dp))
                AmountField(amount, { amount = it }, "ලැබුණු මුදල (Rs.)")
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = date,
                    onValueChange = { date = it },
                    label = { Text("දිනය (YYYY-MM-DD)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it },
                    label = { Text("සටහන (අවශ්‍ය නැත)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                error?.let {
                    Spacer(Modifier.height(6.dp))
                    Text(it, color = ExpenseRed, style = MaterialTheme.typography.labelSmall)
                }
            }
        },
        confirmButton = {
            Button(onClick = {
                val value = parseAmount(amount)
                val parsed = runCatching { LocalDate.parse(date.trim()) }.getOrNull()
                when {
                    parsed == null -> error = "දිනය YYYY-MM-DD ලෙස ඇතුළත් කරන්න"
                    value == null -> error = "වලංගු මුදලක් ඇතුළත් කරන්න"
                    else -> onSave(parsed.toString(), value, note.trim())
                }
            }) { Text("සුරකින්න") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("අවලංගු") } }
    )
}
@Composable
fun VerifyPaymentDialog(payment: Payment, message: BankMessage?, onDismiss: () -> Unit, onConfirm: (String?) -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("ගෙවීම තහවුරු කරන්න", fontWeight = FontWeight.Bold) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text(payment.note.ifBlank { "Max Advertising ගෙවීම" }, style = MaterialTheme.typography.titleMedium, color = Ink)
                Spacer(Modifier.height(3.dp))
                Text(Money.format(payment.amount), style = MaterialTheme.typography.headlineSmall, color = IncomeGreen)
                Spacer(Modifier.height(4.dp))
                Text("සටහන් කළ දිනය " + DateLabels.shortDate(payment.date), style = MaterialTheme.typography.bodyMedium, color = Muted)
                Spacer(Modifier.height(14.dp))
                if (message != null) {
                    Text("ගැළපෙන බැංකු SMS එක", style = MaterialTheme.typography.labelLarge, color = IncomeGreen)
                    Spacer(Modifier.height(5.dp))
                    Surface(color = Color(0xFFECFDF5), shape = RoundedCornerShape(12.dp), border = BorderStroke(1.dp, Color(0xFFA7F3D0))) {
                        Column(Modifier.padding(12.dp)) {
                            Text(
                                message.bank + " • " + DateLabels.date(message.receivedAt) + " " + DateLabels.time(message.receivedAt),
                                style = MaterialTheme.typography.labelSmall, color = Muted
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(message.body, style = MaterialTheme.typography.bodyMedium, color = Ink)
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    Text(
                        "මේ මුදල බැංකුවට ලැබී ඇත්නම් තහවුරු කරන්න. තහවුරු කළ පසු එය බැංකු ශේෂයට එකතු වේ.",
                        style = MaterialTheme.typography.bodyMedium, color = Muted
                    )
                } else {
                    Surface(color = WarnAmberSoft, shape = RoundedCornerShape(12.dp), border = BorderStroke(1.dp, WarnAmberBorder)) {
                        Column(Modifier.padding(12.dp)) {
                            Text("ගැළපෙන බැංකු SMS එකක් හමු නොවීය", fontWeight = FontWeight.SemiBold, color = WarnAmber)
                            Spacer(Modifier.height(4.dp))
                            Text(
                                "SMS එක ලැබී ඇත්නම් \"වාර්තා → බැංකු SMS\" තුළ එය පෙනේ. නැත්නම් මුදල ලැබුණු බව ඔබම තහවුරු කරන්න.",
                                style = MaterialTheme.typography.bodyMedium, color = WarnAmber
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = { onConfirm(message?.id) }, colors = ButtonDefaults.buttonColors(containerColor = IncomeGreen)) {
                Text(if (message != null) "ලැබුණා" else "SMS නැතුව තහවුරු")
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
    autoSms: Boolean,
    canNotify: Boolean,
    onDismiss: () -> Unit,
    onSaveOpeningBalance: (Double) -> Unit,
    onToggleAutoSms: (Boolean) -> Unit,
    onUndoAutoSms: (String) -> Unit,
    onRequestNotification: () -> Unit,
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
                AmountField(balance, { balance = it }, "Rs.")
                Spacer(Modifier.height(6.dp))
                Button(
                    onClick = { balance.replace(",", "").toDoubleOrNull()?.let(onSaveOpeningBalance) },
                    modifier = Modifier.fillMaxWidth()
                ) { Text("ශේෂය යාවත්කාලීන කරන්න") }
                Spacer(Modifier.height(18.dp))
                HorizontalDivider()
                Spacer(Modifier.height(14.dp))
                Text("බැංකු SMS", style = MaterialTheme.typography.labelLarge, color = Ink)
                Spacer(Modifier.height(4.dp))
                Text(
                    if (hasSmsPermission) "බැංකු SMS කියවීමට අවසර දී ඇත."
                    else "බැංකු SMS ලබාගැනීමට අවසරය අවශ්‍යයි. දත්ත cloud එකට නොයයි.",
                    style = MaterialTheme.typography.bodyMedium, color = Muted
                )
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (!hasSmsPermission) OutlinedButton(onClick = onRequestPermission) { Text("අවසර දෙන්න") }
                    OutlinedButton(onClick = onScanInbox, enabled = hasSmsPermission) { Text("SMS පරීක්ෂා කරන්න") }
                }
                Spacer(Modifier.height(18.dp))
                HorizontalDivider()
                Spacer(Modifier.height(14.dp))
                Text("ස්වයංක්‍රීය SMS", style = MaterialTheme.typography.labelLarge, color = Ink)
                Spacer(Modifier.height(6.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Switch(checked = autoSms, onCheckedChange = onToggleAutoSms)
                    Spacer(Modifier.width(10.dp))
                    Text("sms කියවා ස්වයංක්‍රීයව ඇතුළත් කරන්න", style = MaterialTheme.typography.bodyMedium, color = Ink, modifier = Modifier.weight(1f))
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    "බැංකු SMS එකක් ආපු ගමන් එය කියවා, ආදායමක් නම් ආදායමටත් වියදමක් නම් වියදමටත් තහවුරු කිරීමක් නැතුව එකතු වේ.",
                    style = MaterialTheme.typography.labelSmall, color = Muted
                )
                if (!canNotify) {
                    Spacer(Modifier.height(8.dp))
                    OutlinedButton(onClick = onRequestNotification) { Text("දැනුම්දීම් අවසර දෙන්න") }
                }
                val recent = snapshot.messages.filter { it.parsedType != null }.take(6)
                if (recent.isNotEmpty()) {
                    Spacer(Modifier.height(12.dp))
                    Text("අලුතින් ඇතුළත් වූ ඒවා", style = MaterialTheme.typography.labelSmall, color = Muted)
                    recent.forEach { message ->
                        Row(Modifier.fillMaxWidth().padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                (if (message.parsedType == "INCOME") "+ " else "− ") +
                                    Money.format(message.amount ?: 0.0) + " • " + message.bank,
                                style = MaterialTheme.typography.bodySmall,
                                color = if (message.parsedType == "INCOME") IncomeGreen else ExpenseRed,
                                maxLines = 1,
                                modifier = Modifier.weight(1f)
                            )
                            TextButton(onClick = { onUndoAutoSms(message.id) }, contentPadding = PaddingValues(horizontal = 4.dp)) {
                                Text("ඉවත්", style = MaterialTheme.typography.labelSmall, color = Color(0xFF94A3B8))
                            }
                        }
                    }
                }
                Spacer(Modifier.height(18.dp))
                HorizontalDivider()
                Spacer(Modifier.height(14.dp))
                Text("Max sync", style = MaterialTheme.typography.labelLarge, color = Ink)
                Spacer(Modifier.height(4.dp))
                Text(
                    if (sync.syncing) "Sync වෙමින්..."
                    else if (sync.error != null) "Sync දෝෂය: " + sync.error
                    else "අවසන් sync: " + if (snapshot.lastSyncAt == 0L) "තවම නැත" else DateLabels.date(snapshot.lastSyncAt) + " " + DateLabels.time(snapshot.lastSyncAt),
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (sync.error != null) ExpenseRed else Muted
                )
                Spacer(Modifier.height(8.dp))
                OutlinedButton(onClick = onSync, enabled = !sync.syncing) {
                    Text(if (sync.syncing) "Sync වෙමින්..." else "දැන් sync කරන්න")
                }
                Spacer(Modifier.height(18.dp))
                HorizontalDivider()
                Spacer(Modifier.height(14.dp))
                Text("පෞද්ගලිකත්වය", style = MaterialTheme.typography.labelLarge, color = Ink)
                Spacer(Modifier.height(5.dp))
                Text(
                    "ඔබේ බැංකු SMS, ශේෂය, ආදායම් සහ වියදම් සියල්ල මේ උපකරණයේ පමණක් ගබඩා වේ. Max Advertising app එකට යන්නේ projects සහ ගෙවීම් තත්ත්වය පමණි.",
                    style = MaterialTheme.typography.bodyMedium, color = Muted
                )
                Spacer(Modifier.height(14.dp))
                Text("v1.1.0", style = MaterialTheme.typography.labelSmall, color = Color(0xFF94A3B8))
            }
        }
    }
}
