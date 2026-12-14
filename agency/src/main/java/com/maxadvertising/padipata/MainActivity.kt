package com.maxadvertising.padipata

import android.Manifest
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.List
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.incomebalance.core.DateLabels
import com.incomebalance.core.Money
import com.incomebalance.core.Payment
import com.incomebalance.core.Project
import com.incomebalance.core.SOURCE_OWNER
import com.maxadvertising.padipata.data.AgencyRepository
import com.maxadvertising.padipata.data.AgencyState
import com.maxadvertising.padipata.data.ProjectNotifier
import com.maxadvertising.padipata.ui.*
import kotlinx.coroutines.launch
import java.time.LocalDate

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = android.graphics.Color.TRANSPARENT
        window.navigationBarColor = android.graphics.Color.WHITE
        androidx.core.view.WindowCompat.getInsetsController(window, window.decorView).isAppearanceLightStatusBars = true
        androidx.core.view.WindowCompat.getInsetsController(window, window.decorView).isAppearanceLightNavigationBars = true
        val repo = AgencyRepository.get(this)
        setContent { AgencyTheme { AgencyApp(repo) } }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AgencyApp(repo: AgencyRepository) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val state by repo.state.collectAsState()
    val snackbar = remember { SnackbarHostState() }
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var showPay by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<Payment?>(null) }
    var deleting by remember { mutableStateOf<Payment?>(null) }
    val alerts by repo.alerts.collectAsState()
    var notesEnabled by remember { mutableStateOf(ProjectNotifier.canPost(context)) }
    val notificationLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        notesEnabled = ProjectNotifier.canPost(context)
        if (granted) scope.launch { snackbar.showSnackbar("දැනුම්දීම් සක්‍රීය විය — අලුත් project එකක් එකතු වූ විට දැනුවත් කෙරේ") }
    }

    LaunchedEffect(Unit) {
        repo.refresh()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !ProjectNotifier.canPost(context)) {
            notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) scope.launch {
                repo.refresh()
                val fresh = repo.alerts.value
                if (fresh.isNotEmpty()) {
                    ProjectNotifier.notifyClaims(context, fresh)
                    repo.clearAlerts()
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val tabs = listOf("මුල් පිටුව", "projects", "ගෙවීම්")
    val icons = listOf(Icons.Filled.Home, Icons.Filled.List, Icons.Filled.Star)

    Scaffold(
        containerColor = AgencyBg,
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("කලුමල්ලිගෙ පඩිපත", style = MaterialTheme.typography.titleLarge, color = AgencyInk)
                        Text("MAX ADVERTISING • Sub-order ledger", style = MaterialTheme.typography.labelSmall, color = AgencyMuted)
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = AgencyBg),
                actions = {
                    if (state.loading) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp, color = Purple)
                    else IconButton(onClick = { scope.launch {
                        val r = repo.refresh()
                        if (r.isFailure) snackbar.showSnackbar(r.exceptionOrNull()?.message ?: "Sync failed")
                    } }) { Icon(Icons.Filled.Refresh, "Refresh", tint = AgencyMuted) }
                }
            )
        },
        bottomBar = {
            NavigationBar(containerColor = Color.White, tonalElevation = 0.dp) {
                tabs.forEachIndexed { i, label ->
                    NavigationBarItem(
                        selected = tab == i,
                        onClick = { tab = i },
                        icon = { Icon(icons[i], label, modifier = Modifier.size(21.dp)) },
                        label = { Text(label, fontSize = 10.sp) },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = Purple, selectedTextColor = Purple, indicatorColor = PurpleSoft,
                            unselectedIconColor = AgencyMuted, unselectedTextColor = AgencyMuted
                        )
                    )
                }
            }
        }
    ) { padding ->
        Column(Modifier.padding(padding).fillMaxSize()) {
            if (!notesEnabled) {
                Surface(
                    modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp),
                    shape = RoundedCornerShape(14.dp),
                    color = Color(0xFFFEF3C7),
                    border = BorderStroke(1.dp, Color(0xFFFDE68A))
                ) {
                    Column(Modifier.padding(14.dp)) {
                        Text("දැනුම්දීම් off කර ඇත", fontWeight = FontWeight.SemiBold, color = Color(0xFF92400E))
                        Spacer(Modifier.height(4.dp))
                        Text("අලුත් Max project එකක් පිළිබඳ දැනුවත් කිරීමට මෙය සක්‍රීය කරන්න.", style = MaterialTheme.typography.bodyMedium, color = Color(0xFF92400E))
                        Spacer(Modifier.height(8.dp))
                        Button(
                            onClick = {
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                else scope.launch { snackbar.showSnackbar("දැනුම්දීම් phone settings තුළ සක්‍රීය කරන්න") }
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFB45309))
                        ) { Text("දැනුම්දීම් සක්‍රීය කරන්න") }
                    }
                }
            }

            if (alerts.isNotEmpty()) {
                Surface(
                    modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp),
                    shape = RoundedCornerShape(14.dp),
                    color = PurpleSoft,
                    border = BorderStroke(1.dp, Purple.copy(alpha = 0.25f))
                ) {
                    Column(Modifier.padding(14.dp)) {
                        Text("අලුත් project " + alerts.size + "ක් එකතු විය", fontWeight = FontWeight.SemiBold, color = Purple)
                        Spacer(Modifier.height(6.dp))
                        alerts.take(3).forEach { alert ->
                            Text("• " + alert.description + " — " + Money.format(alert.amount), style = MaterialTheme.typography.bodyMedium, color = AgencyInk)
                        }
                        TextButton(
                            onClick = { repo.clearAlerts(); tab = 1 },
                            contentPadding = PaddingValues(0.dp)
                        ) { Text("Projects බලන්න", color = Purple, fontWeight = FontWeight.SemiBold) }
                    }
                }
            }
            Box(Modifier.weight(1f)) {
                when (tab) {
                    0 -> OverviewScreen(
                        state = state,
                        onRefresh = { scope.launch { repo.refresh() } },
                        onSeeProjects = { tab = 1 }
                    )
                    1 -> ProjectsScreen(state)
                    else -> PaymentsScreen(
                        state = state,
                        onRecordPayment = { showPay = true },
                        onEditPayment = { editing = it },
                        onDeletePayment = { deleting = it }
                    )
                }
            }
        }
    }

    if (showPay) {
        PayDialog(
            due = state.cloud.due,
            onDismiss = { showPay = false },
            onConfirm = { amount, note ->
                showPay = false
                scope.launch {
                    val result = repo.recordPayment(amount, note)
                    if (result.isSuccess) snackbar.showSnackbar("ගෙවීම සටහන් විය. Partner තහවුරු කළ පසු ගෙවිය යුතු මුදල යාවත්කාලීන වේ.")
                    else snackbar.showSnackbar(result.exceptionOrNull()?.message ?: "Failed")
                }
            }
        )
    }

    editing?.let { payment ->
        EditPaymentDialog(
            payment = payment,
            onDismiss = { editing = null },
            onSave = { amount, note ->
                editing = null
                scope.launch {
                    val res = repo.updatePayment(payment.id, amount, note)
                    if (res.isFailure) snackbar.showSnackbar(res.exceptionOrNull()?.message ?: "වෙනස් කිරීම අසාර්ථක විය")
                }
            }
        )
    }

    deleting?.let { payment ->
        DeletePaymentDialog(
            payment = payment,
            onDismiss = { deleting = null },
            onConfirm = {
                deleting = null
                scope.launch {
                    val res = repo.deletePayment(payment.id)
                    if (res.isFailure) snackbar.showSnackbar(res.exceptionOrNull()?.message ?: "ඉවත් කිරීම අසාර්ථක විය")
                }
            }
        )
    }
}

@Composable
private fun OverviewScreen(state: AgencyState, onRefresh: () -> Unit, onSeeProjects: () -> Unit) {
    val cloud = state.cloud
    val month = LocalDate.now().toString().take(7)
    val monthProjects = cloud.liveProjects.filter { it.date.take(7) == month }.sortedByDescending { it.date }
    val awaiting = cloud.livePayments.filterNot { it.verified }
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("ආයුබෝවන් 👋", style = MaterialTheme.typography.bodyMedium, color = AgencyMuted)
                    Text("Max Advertising ගිණුම", style = MaterialTheme.typography.titleLarge, color = AgencyInk)
                }
                Surface(color = PurpleSoft, shape = RoundedCornerShape(10.dp)) {
                    Text("OWNER", modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp), style = MaterialTheme.typography.labelSmall, color = Purple)
                }
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                MoneyCard(
                    label = "ගෙවා ඇති මුදල",
                    value = Money.format(cloud.paid),
                    caption = "partner තහවුරු කළ ගෙවීම්",
                    colors = listOf(PurpleDark, Purple),
                    modifier = Modifier.weight(1f)
                )
                MoneyCard(
                    label = "ගෙවිය යුතු මුදල",
                    value = Money.format(cloud.due),
                    caption = "තවත් ගෙවිය යුතුයි",
                    colors = listOf(Color(0xFFB45309), Color(0xFFF59E0B)),
                    modifier = Modifier.weight(1f)
                )
            }
        }
        if (awaiting.isNotEmpty()) {
            item {
                Surface(color = Color(0xFFFEF3C7), shape = RoundedCornerShape(14.dp), border = BorderStroke(1.dp, Color(0xFFFDE68A))) {
                    Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("තහවුරු කිරීම බලාපොරොත්තුවෙන් " + Money.format(cloud.awaiting), fontWeight = FontWeight.SemiBold, color = Color(0xFF92400E))
                            Text("Partner බැංකු SMS එකෙන් තහවුරු කළ පසු ගෙවිය යුතු මුදලෙන් අඩු වේ.", style = MaterialTheme.typography.labelSmall, color = Color(0xFF92400E))
                        }
                    }
                }
            }
        }
        if (state.error != null) {
            item {
                Surface(color = Color(0xFFFFF1F2), shape = RoundedCornerShape(12.dp), border = BorderStroke(1.dp, Color(0xFFFECDD3))) {
                    Text("Sync: ${state.error}", modifier = Modifier.padding(10.dp), color = AgencyRed, style = MaterialTheme.typography.labelSmall)
                }
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SmallMetric("මේ මාසයේ projects", monthProjects.size.toString(), Purple, Modifier.weight(1f))
                SmallMetric("සියලු projects", cloud.liveProjects.size.toString(), AgencyInk, Modifier.weight(1f))
                SmallMetric("මුළු ඇණවුම්", Money.format(cloud.billed), Gold, Modifier.weight(1f))
            }
        }

        item {
            Surface(color = Color(0xFFF5F3FF), shape = RoundedCornerShape(16.dp), border = BorderStroke(1.dp, Color(0xFFDDD6FE))) {
                Row(Modifier.padding(14.dp), verticalAlignment = Alignment.Top) {
                    Box(Modifier.size(30.dp).clip(CircleShape).background(PurpleSoft), contentAlignment = Alignment.Center) {
                        Text("i", color = Purple, fontWeight = FontWeight.Bold)
                    }
                    Spacer(Modifier.width(10.dp))
                    Column {
                        Text("ගණනය වන ආකාරය", style = MaterialTheme.typography.titleMedium, color = PurpleDark)
                        Text("Partner එක් එක් project එකට වෙන වෙනම ගෙවීමක් නොලබයි. ඔබ මාසෙකට වරක් දෙන ගෙවීම් මෙහි සටහන් කරන්න; partner එය තහවුරු කළ විට ගෙවා ඇති මුදල වැඩි වී ගෙවිය යුතු මුදල අඩු වේ.", style = MaterialTheme.typography.bodyMedium, color = AgencyMuted)
                    }
                }
            }
        }
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("මේ මාසයේ projects", style = MaterialTheme.typography.titleMedium, color = AgencyInk)
                    Text(DateLabels.monthLabel(month) + " • " + Money.format(monthProjects.sumOf { it.amount }), style = MaterialTheme.typography.labelSmall, color = AgencyMuted)
                }
                TextButton(onClick = onSeeProjects) { Text("සියල්ල") }
            }
        }
        if (monthProjects.isEmpty()) {
            item {
                Surface(color = Color.White, shape = RoundedCornerShape(18.dp), border = BorderStroke(1.dp, AgencyBorder), modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(26.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("මේ මාසයේ තවම projects නැත", style = MaterialTheme.typography.titleMedium, color = AgencyInk)
                        Spacer(Modifier.height(4.dp))
                        Text("Partner app එකෙන් project එකක් එකතු කළ පසු මෙහි පෙනේ.", style = MaterialTheme.typography.bodyMedium, color = AgencyMuted, textAlign = TextAlign.Center)
                        Spacer(Modifier.height(8.dp))
                        OutlinedButton(onClick = onRefresh) { Text("නැවත refresh") }
                    }
                }
            }
        } else {
            items(monthProjects, key = { "m_" + it.id }) { project -> MonthProjectRow(project) }
        }
    }
}

@Composable
private fun MonthProjectRow(project: Project) {
    Surface(color = Color.White, shape = RoundedCornerShape(16.dp), border = BorderStroke(1.dp, AgencyBorder)) {
        Row(Modifier.padding(13.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(34.dp).clip(CircleShape).background(PurpleSoft), contentAlignment = Alignment.Center) {
                Text("₨", color = Purple, fontWeight = FontWeight.Bold)
            }
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(project.description, style = MaterialTheme.typography.bodyLarge, color = AgencyInk, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(DateLabels.shortDate(project.date), style = MaterialTheme.typography.labelSmall, color = AgencyMuted)
            }
            Text(Money.format(project.amount), style = MaterialTheme.typography.labelLarge, color = AgencyInk)
        }
    }
}

@Composable
private fun ProjectsScreen(state: AgencyState) {
    val projects = state.cloud.liveProjects
    val months = projects.map { it.date.take(7) }.distinct().sortedDescending()
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(9.dp)
    ) {
        item {
            Text("සියලු Max projects", style = MaterialTheme.typography.titleLarge, color = AgencyInk)
            Text("මාස අනුව • මුළු ඇණවුම් " + Money.format(state.cloud.billed), style = MaterialTheme.typography.labelSmall, color = AgencyMuted)
        }
        if (projects.isEmpty()) {
            item {
                Surface(color = Color.White, shape = RoundedCornerShape(18.dp), border = BorderStroke(1.dp, AgencyBorder), modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(30.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("තවම project නැත", style = MaterialTheme.typography.titleMedium, color = AgencyInk)
                        Text("Partner app එකෙන් එකතු කළ projects මෙහි දිස්වේ.", style = MaterialTheme.typography.bodyMedium, color = AgencyMuted)
                    }
                }
            }
        } else {
            months.forEach { mk ->
                val list = projects.filter { it.date.take(7) == mk }.sortedByDescending { it.date }
                item(key = "m_$mk") {
                    Row(Modifier.fillMaxWidth().padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(DateLabels.monthLabel(mk), style = MaterialTheme.typography.titleMedium, color = AgencyInk, modifier = Modifier.weight(1f))
                        Text(Money.format(list.sumOf { it.amount }), style = MaterialTheme.typography.labelLarge, color = AgencyMuted)
                    }
                }
                items(list, key = { it.id }) { project -> MonthProjectRow(project) }
            }
        }
    }
}

@Composable
private fun PaymentsScreen(
    state: AgencyState,
    onRecordPayment: () -> Unit,
    onEditPayment: (Payment) -> Unit,
    onDeletePayment: (Payment) -> Unit
) {
    val cloud = state.cloud
    val payments = cloud.livePayments.sortedByDescending { it.date }
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(9.dp)
    ) {
        item {
            Text("ගෙවීම්", style = MaterialTheme.typography.titleLarge, color = AgencyInk)
            Text("ඔබ දුන් ගෙවීම් සහ ඒවා තහවුරු වූ තත්ත්වය", style = MaterialTheme.typography.labelSmall, color = AgencyMuted)
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SmallMetric("ගෙවා ඇති මුදල", Money.format(cloud.paid), AgencyGreen, Modifier.weight(1f))
                SmallMetric("ගෙවිය යුතු මුදල", Money.format(cloud.due), Gold, Modifier.weight(1f))
            }
            Spacer(Modifier.height(10.dp))
            Button(onClick = onRecordPayment, modifier = Modifier.fillMaxWidth().height(46.dp), colors = ButtonDefaults.buttonColors(containerColor = Purple)) {
                Text(if (cloud.due > 0.0) "ගෙවීමක් සටහන් කරන්න (" + Money.format(cloud.due) + ")" else "ගෙවීමක් සටහන් කරන්න")
            }
        }
        if (payments.isEmpty()) {
            item {
                Surface(color = Color.White, shape = RoundedCornerShape(18.dp), border = BorderStroke(1.dp, AgencyBorder), modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(30.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("තවම ගෙවීම් නැත", style = MaterialTheme.typography.titleMedium, color = AgencyInk)
                        Text("ඔබ ගෙවීමක් සටහන් කළ විට එය මෙහි දිස්වේ. Partner තහවුරු කළ පසු ගෙවිය යුතු මුදලෙන් අඩු වේ.", style = MaterialTheme.typography.bodyMedium, color = AgencyMuted, textAlign = TextAlign.Center)
                    }
                }
            }
        } else {
items(payments, key = { it.id }) { payment ->
                PaymentRow(payment, onEdit = { onEditPayment(payment) }, onDelete = { onDeletePayment(payment) })
            }
        }
        item {
            Text("මේ app එකේ partner ගේ පෞද්ගලික බැංකු දත්ත නොමැත.", style = MaterialTheme.typography.labelSmall, color = Color(0xFF9CA3AF), modifier = Modifier.padding(vertical = 8.dp))
        }
    }
}

@Composable
private fun PaymentRow(payment: Payment, onEdit: () -> Unit, onDelete: () -> Unit) {
    Surface(color = Color.White, shape = RoundedCornerShape(16.dp), border = BorderStroke(1.dp, AgencyBorder)) {
        Row(Modifier.padding(13.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(payment.note.ifBlank { "Max Advertising ගෙවීම" }, style = MaterialTheme.typography.titleMedium, color = AgencyInk, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    DateLabels.shortDate(payment.date) + if (payment.createdBy == SOURCE_OWNER) " • ඔබ සටහන් කළා" else " • partner සටහන් කළා",
                    style = MaterialTheme.typography.labelSmall, color = AgencyMuted
                )
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(Money.format(payment.amount), style = MaterialTheme.typography.titleMedium, color = AgencyInk)
                Spacer(Modifier.height(4.dp))
                StatusPill(payment.verified)
                Spacer(Modifier.height(2.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                    IconButton(onClick = onEdit, modifier = Modifier.size(30.dp)) {
                        Icon(Icons.Filled.Edit, "Edit", tint = Purple, modifier = Modifier.size(16.dp))
                    }
                    IconButton(onClick = onDelete, modifier = Modifier.size(30.dp)) {
                        Icon(Icons.Filled.Delete, "Delete", tint = Color(0xFFB91C1C), modifier = Modifier.size(16.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun StatusPill(verified: Boolean) {
    val bg = if (verified) Color(0xFFD1FAE5) else Color(0xFFEDE9FE)
    val fg = if (verified) AgencyGreen else Purple
    val label = if (verified) "ලැබුණා" else "තහවුරු කරන්න"
    Surface(color = bg, shape = RoundedCornerShape(7.dp)) {
        Text(label, modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp), color = fg, style = MaterialTheme.typography.labelSmall)
    }
}

@Composable
private fun MoneyCard(label: String, value: String, caption: String, colors: List<Color>, modifier: Modifier = Modifier) {
    Box(
        modifier.clip(RoundedCornerShape(22.dp))
            .background(Brush.linearGradient(colors))
            .padding(16.dp)
    ) {
        Column {
            Text(label, color = Color.White.copy(alpha = 0.78f), style = MaterialTheme.typography.labelLarge)
            Spacer(Modifier.height(6.dp))
            Text(value, color = Color.White, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(6.dp))
            Text(caption, color = Color.White.copy(alpha = 0.7f), style = MaterialTheme.typography.labelSmall)
        }
    }
}

@Composable
private fun SmallMetric(label: String, value: String, color: Color, modifier: Modifier = Modifier) {
    Surface(modifier = modifier, color = Color.White, shape = RoundedCornerShape(15.dp), border = BorderStroke(1.dp, AgencyBorder)) {
        Column(Modifier.padding(12.dp)) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = AgencyMuted)
            Spacer(Modifier.height(5.dp))
            Text(value, style = MaterialTheme.typography.titleMedium, color = color)
        }
    }
}

@Composable
private fun PayDialog(due: Double, onDismiss: () -> Unit, onConfirm: (Double, String) -> Unit) {
    var amount by rememberSaveable { mutableStateOf(if (due > 0.0) Money.plain(due) else "") }
    var note by rememberSaveable { mutableStateOf("") }
    var error by rememberSaveable { mutableStateOf<String?>(null) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("ගෙවීමක් සටහන් කරන්න", fontWeight = FontWeight.Bold) },
        text = {
            Column {
                Text("ගෙවිය යුතු මුදල " + Money.format(due), style = MaterialTheme.typography.bodyMedium, color = AgencyMuted)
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
                OutlinedTextField(value = note, onValueChange = { note = it }, label = { Text("සටහන (optional)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(8.dp))
                Text("Partner බැංකු SMS එකෙන් තහවුරු කළ පසු ගෙවා ඇති මුදල සහ ගෙවිය යුතු මුදල යාවත්කාලීන වේ.", style = MaterialTheme.typography.labelSmall, color = AgencyMuted)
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
                else onConfirm(value, note.trim())
            }, colors = ButtonDefaults.buttonColors(containerColor = Purple)) { Text("සටහන් කරන්න") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("අවලංගු") } }
    )
}

@Composable
private fun EditPaymentDialog(payment: Payment, onDismiss: () -> Unit, onSave: (Double, String) -> Unit) {
    var amount by rememberSaveable { mutableStateOf(Money.plain(payment.amount)) }
    var note by rememberSaveable { mutableStateOf(payment.note) }
    var error by rememberSaveable { mutableStateOf<String?>(null) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("ගෙවීම වෙනස් කරන්න", fontWeight = FontWeight.Bold) },
        text = {
            Column {
                OutlinedTextField(
                    value = amount,
                    onValueChange = { amount = it.filter { ch -> ch.isDigit() || ch == '.' || ch == ',' } },
                    label = { Text("මුදල (Rs.)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(value = note, onValueChange = { note = it }, label = { Text("සටහන") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(8.dp))
                Text("තහවුරු කළ ගෙවීමක මුදල වෙනස් කළොත් partner නැවත තහවුරු කරන තුරු ගෙවිය යුතු මුදලට එකතු වේ.", style = MaterialTheme.typography.labelSmall, color = AgencyMuted)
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
                else onSave(value, note.trim())
            }, colors = ButtonDefaults.buttonColors(containerColor = Purple)) { Text("සුරකින්න") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("අවලංගු") } }
    )
}

@Composable
private fun DeletePaymentDialog(payment: Payment, onDismiss: () -> Unit, onConfirm: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("ගෙවීම ඉවත් කරන්නද?", fontWeight = FontWeight.Bold) },
        text = {
            Text(
                Money.format(payment.amount) + " ගෙවීම ඉවත් කළොත් partner app එකෙත් ඉවත් වේ.",
                style = MaterialTheme.typography.bodyMedium
            )
        },
        confirmButton = {
            Button(onClick = onConfirm, colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFB91C1C))) { Text("ඉවත් කරන්න") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("අවලංගු") } }
    )
}