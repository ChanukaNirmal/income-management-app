package com.incomebalance.personal

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.List
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.incomebalance.core.Money
import com.incomebalance.personal.advice.Advisor
import com.incomebalance.personal.data.PersonalRepository
import com.incomebalance.personal.ui.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = android.graphics.Color.TRANSPARENT
        window.navigationBarColor = android.graphics.Color.WHITE
        androidx.core.view.WindowCompat.getInsetsController(window, window.decorView).isAppearanceLightStatusBars = true
        androidx.core.view.WindowCompat.getInsetsController(window, window.decorView).isAppearanceLightNavigationBars = true
        val repo = PersonalRepository.get(this)
        setContent {
            IncomeTheme { PersonalApp(repo) }
        }
    }
}

private enum class Page(val label: String) {
    HOME("මුල් පිටුව"),
    MAX("Max"),
    MONEY("මගේ ගණුදෙනු"),
    ADVICE("උපදෙස්"),
    REPORTS("වාර්තා")
}

/** Which dialog is open right now. Keeping this in one place keeps the screens simple. */
private sealed interface Sheet {
    data object NewIncome : Sheet
    data object NewExpense : Sheet
    data class Entry(val id: String) : Sheet
    data object Project : Sheet
    data class EditProject(val id: String) : Sheet
    data object Payment : Sheet
    data class EditPayment(val id: String) : Sheet
    data class VerifyPayment(val id: String) : Sheet
    data class Delete(val kind: String, val id: String) : Sheet
    data object Settings : Sheet
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PersonalApp(repo: PersonalRepository) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val revision by repo.revision.collectAsState()
    val sync by repo.sync.collectAsState()
    val snapshot = remember(revision) { repo.snapshot() }
    val advice = remember(revision) { Advisor.advise(snapshot) }
    val snackbar = remember { SnackbarHostState() }
    var page by rememberSaveable { mutableStateOf(Page.HOME.name) }
    var sheet by remember { mutableStateOf<Sheet?>(null) }
    var permissionRefresh by remember { mutableIntStateOf(0) }

    val smsPermissions = arrayOf(Manifest.permission.RECEIVE_SMS, Manifest.permission.READ_SMS)
    fun hasSms(): Boolean = smsPermissions.all {
        ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED
    }
    // permissionRefresh forces re-evaluation after the user answers the permission dialog.
    val smsGranted = remember(permissionRefresh) { hasSms() }
    val canNotify = remember(permissionRefresh) { SmsNotifier.canPost(context) }
    val notificationLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { permissionRefresh++ }

    fun toast(message: String) {
        scope.launch { snackbar.showSnackbar(message) }
    }

    val smsLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
        permissionRefresh++
        if (result.values.all { it }) {
            scope.launch(Dispatchers.IO) {
                val imported = repo.scanInbox()
                withContext(Dispatchers.Main) {
                    toast(
                        when {
                            imported.isEmpty() -> "අලුත් බැංකු SMS නැත"
                            repo.autoSmsEnabled() -> "බැංකු SMS " + imported.size + "ක් ඇතුළත් විය"
                            else -> "බැංකු SMS " + imported.size + "ක් හමු විය"
                        }
                    )
                }
            }
        }
    }

    // A new bank SMS arrives while the app is open: it is filed as an income or expense at once.
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                permissionRefresh++
                if (hasSms()) scope.launch(Dispatchers.IO) {
                    // Only the newest messages: older ones were handled when they arrived.
                    val imported = repo.scanInbox(days = 1)
                    if (imported.isNotEmpty()) withContext(Dispatchers.Main) {
                        // Announce the newest one, since the app may have been closed when it arrived.
                        SmsNotifier.notifyEntry(context, imported.first())
                        toast(
                            if (repo.autoSmsEnabled()) imported.size.toString() + "ක් ස්වයංක්‍රීයව ඇතුළත් විය"
                            else "බැංකු SMS " + imported.size + "ක් හමු විය"
                        )
                    }
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // The permission is asked once; without it no bank SMS can be read or announced.
    LaunchedEffect(snapshot.setupComplete) {
        if (!snapshot.setupComplete) return@LaunchedEffect
        if (!hasSms()) smsLauncher.launch(smsPermissions)
        else if (!SmsNotifier.canPost(context) && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    // Rebuild the books once, then hand the same figures to the agency app.
    LaunchedEffect(snapshot.setupComplete) {
        if (!snapshot.setupComplete) return@LaunchedEffect
        if (repo.applyBaseline()) {
            repo.importPastProjects()
        }
        // Old SMS belong to the balance I already confirmed: they are kept as a log, not as entries.
        if (repo.seedSmsBaseline()) {
            scope.launch(Dispatchers.IO) {
                repo.scanInbox(days = 365)
                repo.clearSmsEntries()
            }
        }
        if (!repo.baselinePublished()) repo.publishBaseline()
        repo.syncCloud()
    }

    if (!snapshot.setupComplete) {
        SetupScreen(onStart = { repo.completeSetup(it) })
        return
    }

    fun confirmEntry(id: String) {
        val item = snapshot.ledger.firstOrNull { it.id == id }
        repo.confirmEntry(id)
        if (item != null) {
            toast(
                (if (item.type == "INCOME") "ලැබීම තහවුරු විය: +" else "වියදම තහවුරු විය: −") + Money.format(item.amount)
            )
        }
    }

    Scaffold(
        containerColor = AppBg,
        snackbarHost = { SnackbarHost(snackbar) },
        floatingActionButton = {
            when (Page.valueOf(page)) {
                Page.HOME -> ExtendedFloatingActionButton(
                    onClick = { page = Page.MONEY.name; sheet = Sheet.NewIncome },
                    containerColor = Teal,
                    contentColor = Color.White,
                    icon = { Icon(Icons.Filled.Add, contentDescription = null) },
                    text = { Text("එකතු කරන්න", fontWeight = FontWeight.SemiBold) }
                )
                Page.MONEY -> ExtendedFloatingActionButton(
                    onClick = { sheet = Sheet.NewExpense },
                    containerColor = Teal,
                    contentColor = Color.White,
                    icon = { Icon(Icons.Filled.Add, contentDescription = null) },
                    text = { Text("වියදමක් එකතු කරන්න", fontWeight = FontWeight.SemiBold) }
                )
                else -> Unit
            }
        },
        bottomBar = {
            Surface(color = Color.White, shadowElevation = 12.dp, border = BorderStroke(1.dp, CardBorder)) {
                Row(
                    Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 4.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    Page.entries.forEach { p ->
                        val selected = page == p.name
                        val icon = when (p) {
                            Page.HOME -> Icons.Filled.Home
                            Page.MAX -> Icons.Filled.Star
                            Page.MONEY -> Icons.Filled.List
                            Page.ADVICE -> Icons.Filled.Email
                            Page.REPORTS -> Icons.Filled.Refresh
                        }
                        val tint = if (selected) Teal else Color(0xFF94A3B8)
                        Column(
                            Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { page = p.name }
                                .padding(vertical = 6.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Icon(icon, contentDescription = p.label, tint = tint, modifier = Modifier.size(22.dp))
                            Spacer(Modifier.height(3.dp))
                            Text(
                                p.label,
                                style = MaterialTheme.typography.labelSmall,
                                color = tint,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        },
    ) { inner ->
        Box(Modifier.padding(inner)) {
            when (Page.valueOf(page)) {
                Page.HOME -> HomeScreen(
                    snapshot = snapshot,
                    onOpenSettings = { sheet = Sheet.Settings },
                    advice = advice,
                    sync = sync,
                    hasSmsPermission = smsGranted,
                    onRequestSms = { smsLauncher.launch(smsPermissions) },
                    onGoMax = { page = Page.MAX.name },
                    onGoOther = { page = Page.MONEY.name },
                    onConfirm = { confirmEntry(it) }
                )
                Page.MAX -> MaxScreen(
                    snapshot = snapshot,
                    onAddProject = { sheet = Sheet.Project },
                    onEditProject = { sheet = Sheet.EditProject(it) },
                    onDeleteProject = { sheet = Sheet.Delete("project", it) },
                    onAddPayment = { sheet = Sheet.Payment },
                    onEditPayment = { sheet = Sheet.EditPayment(it) },
                    onDeletePayment = { sheet = Sheet.Delete("payment", it) },
                    onVerifyPayment = { sheet = Sheet.VerifyPayment(it) }
                )
                Page.MONEY -> MyMoneyScreen(
                    snapshot = snapshot,
                    onAdd = { type -> sheet = if (type == "INCOME") Sheet.NewIncome else Sheet.NewExpense },
                    onEdit = { sheet = Sheet.Entry(it) },
                    onDelete = { sheet = Sheet.Delete("entry", it) },
                    onConfirm = { confirmEntry(it) }
                )
                Page.ADVICE -> AdviceScreen(snapshot, advice, onGoOther = { page = Page.MONEY.name })
                Page.REPORTS -> ReportsScreen(snapshot)
            }
        }
    }

    // ============================================================ dialogs
    when (val s = sheet) {
        Sheet.NewIncome, Sheet.NewExpense -> {
            val type = if (s == Sheet.NewIncome) "INCOME" else "EXPENSE"
            EntryDialog(
                type = type,
                existing = null,
                onDismiss = { sheet = null },
                onSave = { date, title, category, note, amount, confirmNow ->
                    repo.addEntry(type, date, title, category, note, amount, confirmNow)
                    toast(if (confirmNow) "එකතු විය සහ තහවුරු විය" else "එකතු විය. තහවුරු කිරීමෙන් පසු ශේෂයට එකතු වේ")
                    sheet = null
                }
            )
        }
        is Sheet.Entry -> {
            val existing = snapshot.ledger.firstOrNull { it.id == s.id }
            if (existing == null) sheet = null else EntryDialog(
                type = existing.type,
                existing = existing,
                onDismiss = { sheet = null },
                onSave = { date, title, category, note, amount, confirmNow ->
                    repo.updateEntry(existing.id, date, title, category, note, amount)
                    if (confirmNow && !existing.confirmed) repo.confirmEntry(existing.id)
                    toast("යාවත්කාලීන විය")
                    sheet = null
                }
            )
        }
        Sheet.Project -> ProjectDialog(
            existing = null,
            onDismiss = { sheet = null },
            onSave = { date, description, amount ->
                repo.addProject(date, description, amount)
                toast("Max project එකතු විය")
                sheet = null
            }
        )
        is Sheet.EditProject -> {
            val existing = snapshot.projects.firstOrNull { it.id == s.id }
            if (existing == null) sheet = null else ProjectDialog(
                existing = existing,
                onDismiss = { sheet = null },
                onSave = { date, description, amount ->
                    repo.updateProject(existing.id, date, description, amount)
                    toast("යාවත්කාලීන විය")
                    sheet = null
                }
            )
        }
        Sheet.Payment -> PaymentDialog(
            existing = null,
            onDismiss = { sheet = null },
            onSave = { date, amount, note ->
                repo.addPayment(date, amount, note)
                toast("ගෙවීම එකතු විය. තහවුරු කළ පසු ශේෂයට එකතු වේ")
                sheet = null
            }
        )
        is Sheet.EditPayment -> {
            val existing = snapshot.payments.firstOrNull { it.id == s.id }
            if (existing == null) sheet = null else PaymentDialog(
                existing = existing,
                onDismiss = { sheet = null },
                onSave = { date, amount, note ->
                    repo.updatePayment(existing.id, date, amount, note)
                    toast("යාවත්කාලීන විය")
                    sheet = null
                }
            )
        }
        is Sheet.VerifyPayment -> {
            val payment = snapshot.payments.firstOrNull { it.id == s.id }
            if (payment == null) sheet = null else {
                val message = repo.matchingMessage(payment)
                VerifyPaymentDialog(
                    payment = payment,
                    message = message,
                    onDismiss = { sheet = null },
                    onConfirm = { smsId ->
                        sheet = null
                        scope.launch {
                            val result = repo.verifyPayment(payment.id, smsId, allowWithoutSms = smsId == null)
                            toast(
                                if (result.isSuccess) "ලැබුණා තහවුරු විය. බැංකු ශේෂයට එකතු විය"
                                else "තහවුරු කළ නොහැක: " + (result.exceptionOrNull()?.message ?: "")
                            )
                        }
                    }
                )
            }
        }
        is Sheet.Delete -> {
            val label = when (s.kind) {
                "project" -> snapshot.projects.firstOrNull { it.id == s.id }?.description ?: "project"
                "payment" -> "Max ගෙවීමක්"
                "entry" -> snapshot.ledger.firstOrNull { it.id == s.id }?.title ?: "ගණුදෙනුවක්"
                else -> "ගණුදෙනුවක්"
            }
            ConfirmDeleteDialog(
                what = label,
                onDismiss = { sheet = null },
                onConfirm = {
                    when (s.kind) {
                        "project" -> repo.deleteProject(s.id)
                        "payment" -> repo.deletePayment(s.id)
                        else -> repo.deleteEntry(s.id)
                    }
                    toast("ඉවත් කරන ලදී")
                    sheet = null
                }
            )
        }
        Sheet.Settings -> SettingsDialog(
            snapshot = snapshot,
            sync = sync,
            hasSmsPermission = smsGranted,
            autoSms = repo.autoSmsEnabled(),
            canNotify = canNotify,
            onDismiss = { sheet = null },
            onSaveOpeningBalance = { repo.updateOpeningBalance(it); toast("ආරම්භක ශේෂය යාවත්කාලීන විය") },
            onToggleAutoSms = { enabled ->
                repo.setAutoSms(enabled)
                when {
                    enabled && !smsGranted -> smsLauncher.launch(smsPermissions)
                    enabled && !canNotify && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU ->
                        notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    else -> toast(if (enabled) "ස්වයංක්‍රීය SMS ඇතුළත් කිරීම සක්‍රීය විය" else "ස්වයංක්‍රීය SMS ඇතුළත් කිරීම off විය")
                }
            },
            onRequestNotification = {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                else toast("දැනුම්දීම් phone settings තුළ සක්‍රීය කරන්න")
            },
            onUndoAutoSms = { smsId ->
                repo.removeAutoSms(smsId)
                toast("ඉවත් කරන ලදී")
            },
            onRequestPermission = { smsLauncher.launch(smsPermissions) },
            onScanInbox = {
                if (!repo.autoSmsEnabled()) repo.setAutoSms(true)
                scope.launch(Dispatchers.IO) {
                    val imported = repo.scanInbox()
                    withContext(Dispatchers.Main) {
                        toast(
                            if (imported.isNotEmpty()) "SMS " + imported.size + "ක් කියවා ඇතුළත් විය"
                            else "අලුත් බැංකු SMS නැත"
                        )
                    }
                }
            },
            onSync = { scope.launch { repo.syncCloud() } }
        )
        null -> Unit
    }
}