package com.incomebalance.personal

import android.Manifest
import android.content.pm.PackageManager
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PersonalApp(repo: PersonalRepository) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val revision by repo.revision.collectAsState()
    val sync by repo.sync.collectAsState()
    val snapshot = remember(revision) { repo.snapshot() }
    val snackbar = remember { SnackbarHostState() }
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var businessMode by rememberSaveable { mutableStateOf(BusinessMode.PROJECTS) }
    var showAddTxn by remember { mutableStateOf(false) }
    var showAddProject by remember { mutableStateOf(false) }
    var editingProjectId by remember { mutableStateOf<String?>(null) }
    var showAddPayment by remember { mutableStateOf(false) }
    var editingPaymentId by remember { mutableStateOf<String?>(null) }
    var showAddIncome by remember { mutableStateOf(false) }
    var showSettings by remember { mutableStateOf(false) }
    var selectedPaymentId by remember { mutableStateOf<String?>(null) }
    var pendingDelete by remember { mutableStateOf<String?>(null) }
    var confirmDelete by remember { mutableStateOf<String?>(null) }
    var permissionRefresh by remember { mutableIntStateOf(0) }

    val smsPermissions = arrayOf(Manifest.permission.RECEIVE_SMS, Manifest.permission.READ_SMS)
    fun hasSms(): Boolean = smsPermissions.all { ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED }
    val hasSmsPermission = remember(permissionRefresh) { hasSms() }

    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
        permissionRefresh++
        if (result.values.all { it }) Toast.makeText(context, "SMS අවසරය ලබා දී ඇත", Toast.LENGTH_SHORT).show()
        else Toast.makeText(context, "SMS අවසරය ලබා දී නැත. Settings වලින් පසුව දෙන්න.", Toast.LENGTH_LONG).show()
    }

    LaunchedEffect(snapshot.setupComplete) {
        if (snapshot.setupComplete) repo.syncCloud()
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, snapshot.setupComplete) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME && snapshot.setupComplete) scope.launch { repo.syncCloud() }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    fun requestSms() { permissionLauncher.launch(smsPermissions) }
    fun syncNow() { scope.launch {
        val result = repo.syncCloud()
        if (result.isFailure) snackbar.showSnackbar(result.exceptionOrNull()?.message ?: "Sync failed")
    } }

    if (!snapshot.setupComplete) {
        SetupScreen { balance -> repo.completeSetup(balance) }
        return
    }

    val tabs = listOf("මුල් පිටුව", "SMS", "ව්‍යාපාර", "වාර්තා")
    val icons = listOf(Icons.Filled.Home, Icons.Filled.Email, Icons.Filled.List, Icons.Filled.Star)

    Scaffold(
        containerColor = AppBg,
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("මගේ ඉපැයීම්", style = MaterialTheme.typography.titleLarge, color = Ink)
                        Text(tabs[tab] + " • Income Balance", style = MaterialTheme.typography.labelSmall, color = Muted)
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = AppBg),
                actions = {
                    IconButton(onClick = { syncNow() }, enabled = !sync.syncing) {
                        if (sync.syncing) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp, color = Teal)
                        else Icon(Icons.Filled.Refresh, contentDescription = "Sync", tint = Muted)
                    }
                    IconButton(onClick = { showSettings = true }) {
                        Icon(Icons.Filled.Settings, contentDescription = "Settings", tint = Muted)
                    }
                }
            )
        },
        bottomBar = {
            NavigationBar(containerColor = Color.White, tonalElevation = 0.dp) {
                tabs.forEachIndexed { i, label ->
                    NavigationBarItem(
                        selected = tab == i,
                        onClick = { tab = i },
                        icon = { Icon(icons[i], contentDescription = label, modifier = Modifier.size(21.dp)) },
                        label = { Text(label, fontSize = 10.sp) },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = Teal, selectedTextColor = Teal, indicatorColor = TealSoft,
                            unselectedIconColor = Muted, unselectedTextColor = Muted
                        )
                    )
                }
            }
        },
        floatingActionButton = {
            when (tab) {
                0, 1 -> FloatingActionButton(onClick = { showAddTxn = true }, containerColor = Teal) {
                    Icon(Icons.Filled.Add, contentDescription = "Add transaction", tint = Color.White)
                }
                2 -> FloatingActionButton(
                    onClick = {
                        if (businessMode == BusinessMode.INCOME) showAddIncome = true
                        else showAddPayment = true
                    },
                    containerColor = Teal
                ) { Icon(Icons.Filled.Add, contentDescription = "Add", tint = Color.White) }
            }
        }
    ) { padding ->
        Box(Modifier.padding(padding).fillMaxSize()) {
            when (tab) {
                0 -> HomeScreen(
                    snapshot = snapshot,
                    sync = sync,
                    hasSmsPermission = hasSmsPermission,
                    onOpenMessages = { tab = 1 },
                    onOpenBusiness = { tab = 2; businessMode = BusinessMode.PROJECTS },
                    onRequestSms = { requestSms() },
                    onVerifyPayment = { selectedPaymentId = it }
                )
                1 -> MessagesScreen(snapshot, hasSmsPermission, onRequestSms = { requestSms() })
                2 -> BusinessScreen(
                    snapshot = snapshot,
                    mode = businessMode,
                    onModeChange = { businessMode = it },
                    onAddProject = { showAddProject = true },
                    onEditProject = { editingProjectId = it },
                    onDeleteProject = { id ->
                        pendingDelete = id
                        confirmDelete = "project"
                    },
                    onAddPayment = { showAddPayment = true },
                    onEditPayment = { editingPaymentId = it },
                    onDeletePayment = { id ->
                        pendingDelete = id
                        confirmDelete = "ගෙවීම"
                    },
                    onVerifyPayment = { selectedPaymentId = it },
                    onAddIncome = { showAddIncome = true },
                    onDeleteIncome = { id ->
                        repo.deleteOtherIncome(id)
                        Toast.makeText(context, "ආදායම ඉවත් කරන ලදී", Toast.LENGTH_SHORT).show()
                    }
                )
                else -> ReportsScreen(snapshot)
            }
        }
    }

    if (showAddTxn) {
        AddTransactionDialog(
            onDismiss = { showAddTxn = false },
            onSave = { type, amount, description, category ->
                repo.addManualTransaction(type, amount, description, category)
                showAddTxn = false
                Toast.makeText(context, "ගනුදෙනුව සුරකින ලදී", Toast.LENGTH_SHORT).show()
            }
        )
    }
    if (showAddProject) {
        ProjectDialog(
            project = null,
            onDismiss = { showAddProject = false },
            onSave = { date, description, amount ->
                showAddProject = false
                scope.launch {
                    repo.addProject(date, description, amount)
                    val result = repo.syncCloud()
                    if (result.isFailure) snackbar.showSnackbar("Project saved locally. Cloud sync pending.")
                    else snackbar.showSnackbar("Project saved and synced to Max app")
                }
            }
        )
    }
    val editingProject = snapshot.projects.firstOrNull { it.id == editingProjectId }
    if (editingProject != null) {
        ProjectDialog(
            project = editingProject,
            onDismiss = { editingProjectId = null },
            onSave = { date, description, amount ->
                editingProjectId = null
                scope.launch {
                    repo.updateProject(editingProject.id, date, description, amount)
                    val result = repo.syncCloud()
                    if (result.isFailure) snackbar.showSnackbar("වෙනස්කම් save විය. Cloud sync පසුව සිදුවේ.")
                    else snackbar.showSnackbar("වෙනස්කම් save වී Max app එකට යාවත්කාලීන විය")
                }
            }
        )
    }
    val pendingDeleteId = pendingDelete
    if (pendingDeleteId != null) {
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text("මේ " + (confirmDelete ?: "") + " ඉවත් කරන්නද?") },
            text = { Text("ඉවත් කළ පසු Max app එකෙනුත් ඉවත් වේ. මේ දත්ත නැවත ලබාගත නොහැක.", style = MaterialTheme.typography.bodyMedium) },
            confirmButton = {
                Button(onClick = {
                    pendingDelete = null
                    scope.launch {
                        if (confirmDelete == "ගෙවීම") repo.deletePayment(pendingDeleteId) else repo.deleteProject(pendingDeleteId)
                        val result = repo.syncCloud()
                        if (result.isFailure) snackbar.showSnackbar("Local වශයෙන් ඉවත් විය")
                        else snackbar.showSnackbar("ඉවත් කරන ලදී")
                    }
                }) { Text("ඉවත් කරන්න") }
            },
            dismissButton = { TextButton(onClick = { pendingDelete = null }) { Text("අවලංගු") } }
        )
    }
    val editingPayment = snapshot.payments.firstOrNull { it.id == editingPaymentId }
    if (showAddPayment || editingPayment != null) {
        PaymentDialog(
            payment = editingPayment,
            onDismiss = { showAddPayment = false; editingPaymentId = null },
            onSave = { date, amount, note, verified ->
                showAddPayment = false
                editingPaymentId = null
                scope.launch {
                    if (editingPayment != null) {
                        repo.updatePayment(editingPayment.id, date, amount, note)
                        if (verified && !editingPayment.verified) repo.verifyPayment(editingPayment.id, null, allowWithoutSms = true)
                    } else {
                        val payment = repo.addPayment(date, amount, note, verified = false)
                        if (verified) repo.verifyPayment(payment.id, null, allowWithoutSms = true)
                    }
                    val result = repo.syncCloud()
                    if (result.isFailure) snackbar.showSnackbar("ගෙවීම save විය. Cloud sync පසුව සිදුවේ.")
                    else snackbar.showSnackbar("ගෙවීම save වී Max app එකට යාවත්කාලීන විය")
                }
            }
        )
    }
    if (showAddIncome) {
        AddIncomeDialog(
            onDismiss = { showAddIncome = false },
            onSave = { date, source, description, amount ->
                repo.addOtherIncome(date, source, description, amount)
                showAddIncome = false
                Toast.makeText(context, "ආදායම සුරකින ලදී", Toast.LENGTH_SHORT).show()
            }
        )
    }
    if (showSettings) {
        SettingsDialog(
            snapshot = snapshot,
            sync = sync,
            hasSmsPermission = hasSmsPermission,
            onDismiss = { showSettings = false },
            onSaveOpeningBalance = {
                repo.updateOpeningBalance(it)
                Toast.makeText(context, "ආරම්භක ශේෂය යාවත්කාලීන විය", Toast.LENGTH_SHORT).show()
            },
            onRequestPermission = { requestSms() },
            onScanInbox = {
                scope.launch {
                    val count = withContext(Dispatchers.IO) { repo.scanInbox() }
                    Toast.makeText(context, "SMS $count ක් scan කරන ලදී", Toast.LENGTH_SHORT).show()
                }
            },
            onSync = { syncNow() }
        )
    }
    val selectedPayment = snapshot.payments.firstOrNull { it.id == selectedPaymentId }
    if (selectedPayment != null) {
        val matched = remember(selectedPayment.id, revision) { repo.matchingMessage(selectedPayment) }
        VerifyPaymentDialog(
            payment = selectedPayment,
            message = matched,
            onDismiss = { selectedPaymentId = null },
            onConfirm = { smsId ->
                selectedPaymentId = null
                scope.launch {
                    val result = repo.verifyPayment(selectedPayment.id, smsId, allowWithoutSms = smsId == null)
                    if (result.isSuccess) {
                        Toast.makeText(context, "ගෙවීම තහවුරු විය — agency app එකේ ගෙවිය යුතු මුදල යාවත්කාලීන විය", Toast.LENGTH_LONG).show()
                    } else {
                        Toast.makeText(context, result.exceptionOrNull()?.message ?: "තහවුරු කිරීම අසාර්ථක විය", Toast.LENGTH_LONG).show()
                    }
                }
            }
        )
    }
}
