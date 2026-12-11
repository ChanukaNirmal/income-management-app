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
import com.incomebalance.core.ProjectStatus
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
    var showAddIncome by remember { mutableStateOf(false) }
    var showSettings by remember { mutableStateOf(false) }
    var selectedProjectId by remember { mutableStateOf<String?>(null) }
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
                    onClick = { if (businessMode == BusinessMode.PROJECTS) showAddProject = true else showAddIncome = true },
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
                    onVerifyProject = { selectedProjectId = it }
                )
                1 -> MessagesScreen(snapshot, hasSmsPermission, onRequestSms = { requestSms() })
                2 -> BusinessScreen(
                    snapshot = snapshot,
                    mode = businessMode,
                    onModeChange = { businessMode = it },
                    onAddProject = { showAddProject = true },
                    onAddIncome = { showAddIncome = true },
                    onVerifyProject = { selectedProjectId = it },
                    onDeleteIncome = { id ->
                        repo.deleteOtherIncome(id)
                        Toast.makeText(context, "ආදායම ඉවත් කරන ලදී", Toast.LENGTH_SHORT).show()
                    },
                    importedTotals = remember(revision) { repo.importedTotals() }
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
        AddProjectDialog(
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
            importedSummary = remember(revision) { repo.importedTotals() },
            onSync = { syncNow() }
        )
    }
    val selectedProject = snapshot.projects.firstOrNull { it.id == selectedProjectId }
    if (selectedProject != null && selectedProject.status == ProjectStatus.CLAIMED) {
        val matched = remember(selectedProject.id, revision) { repo.matchingMessage(selectedProject) }
        VerifyPaymentDialog(
            project = selectedProject,
            message = matched,
            onDismiss = { selectedProjectId = null },
            onConfirm = { smsId ->
                selectedProjectId = null
                scope.launch {
                    val result = repo.verifyProject(selectedProject.id, smsId, allowWithoutSms = smsId == null)
                    if (result.isSuccess) {
                        Toast.makeText(context, "ගෙවීම තහවුරු විය — agency app එකට sync විය", Toast.LENGTH_LONG).show()
                    } else {
                        Toast.makeText(context, "Local verify විය. Cloud sync පසුව සිදුවේ.", Toast.LENGTH_LONG).show()
                        repo.syncCloud()
                    }
                }
            }
        )
    }
}
