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
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.incomebalance.core.DateLabels
import com.incomebalance.core.Money
import com.incomebalance.core.Project
import com.incomebalance.core.ProjectStatus
import com.maxadvertising.padipata.data.AgencyRepository
import com.maxadvertising.padipata.data.AgencyState
import com.maxadvertising.padipata.data.ProjectNotifier
import com.maxadvertising.padipata.ui.*
import kotlinx.coroutines.launch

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
    var payProject by remember { mutableStateOf<Project?>(null) }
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
                // In-app copies of anything the background worker already announced.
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

    val tabs = listOf("සාරාංශය", "Projects", "ගෙවීම්")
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
                        alerts.take(3).forEach { claim ->
                            Text("• " + claim.description + " — " + Money.format(claim.amount), style = MaterialTheme.typography.bodyMedium, color = AgencyInk)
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
                    0 -> OverviewScreen(state, onRefresh = { scope.launch { repo.refresh() } }, onSeeProjects = { tab = 1 })
                    1 -> ProjectsScreen(state, onMarkPaid = { payProject = it })
                    else -> PaymentsScreen(state)
                }
            }
        }
    }

    val p = payProject
    if (p != null) {
        AlertDialog(
            onDismissRequest = { payProject = null },
            title = { Text("ගෙවීම කළාද?", fontWeight = FontWeight.Bold) },
            text = {
                Column {
                    Text(p.description, style = MaterialTheme.typography.titleMedium, color = AgencyInk)
                    Spacer(Modifier.height(4.dp))
                    Text(Money.format(p.amount), style = MaterialTheme.typography.headlineSmall, color = Purple)
                    Spacer(Modifier.height(10.dp))
                    Text("ඔබ ගෙවීම කළ බව සලකුණු කළ පසු, partner ගේ බැංකු SMS එකෙන් තහවුරු වන තෙක් ගෙවීම \"තහවුරු කරමින්\" ලෙස පෙනේ.", style = MaterialTheme.typography.bodyMedium, color = AgencyMuted)
                }
            },
            confirmButton = { Button(onClick = {
                val target = p
                payProject = null
                scope.launch {
                    val result = repo.markPaid(target.id)
                    if (result.isSuccess) snackbar.showSnackbar("ගෙවීම ලෙස සලකුණු කළා. Partner verify කිරීම බලාපොරොත්තුවෙන්.")
                    else snackbar.showSnackbar(result.exceptionOrNull()?.message ?: "Failed")
                }
            }) { Text("ඔව්, ගෙව්වා") } },
            dismissButton = { TextButton(onClick = { payProject = null }) { Text("අවලංගු") } }
        )
    }
}

@Composable
private fun OverviewScreen(state: AgencyState, onRefresh: () -> Unit, onSeeProjects: () -> Unit) {
    val projects = state.cloud.projects
    val due = projects.filter { it.status == ProjectStatus.DUE }.sumOf { it.amount }
    val claimed = projects.filter { it.status == ProjectStatus.CLAIMED }.sumOf { it.amount }
    val paid = projects.filter { it.status == ProjectStatus.VERIFIED }.sumOf { it.amount }
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("ආයුබෝවන් 👋", style = MaterialTheme.typography.bodyMedium, color = AgencyMuted)
                    Text("Max Advertising ගෙවීම්", style = MaterialTheme.typography.titleLarge, color = AgencyInk)
                }
                Surface(color = PurpleSoft, shape = RoundedCornerShape(10.dp)) {
                    Text("OWNER", modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp), style = MaterialTheme.typography.labelSmall, color = Purple)
                }
            }
        }
        item {
            Box(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(26.dp))
                    .background(Brush.linearGradient(listOf(PurpleDark, Purple, Color(0xFF7C3AED))))
                    .padding(22.dp)
            ) {
                Column {
                    Text("ගෙවිය යුතු මුළු මුදල", color = Color.White.copy(alpha = 0.72f), style = MaterialTheme.typography.bodyMedium)
                    Spacer(Modifier.height(8.dp))
                    Text(Money.format(due), color = Color.White, style = MaterialTheme.typography.displaySmall)
                    Spacer(Modifier.height(16.dp))
                    Row {
                        Column(Modifier.weight(1f)) {
                            Text("තහවුරු කරමින්", color = Color.White.copy(alpha = 0.65f), style = MaterialTheme.typography.labelSmall)
                            Text(Money.format(claimed), color = Color(0xFFFDE68A), style = MaterialTheme.typography.titleMedium)
                        }
                        Column(Modifier.weight(1f)) {
                            Text("ගෙවා අවසන්", color = Color.White.copy(alpha = 0.65f), style = MaterialTheme.typography.labelSmall)
                            Text(Money.format(paid), color = Color(0xFFA7F3D0), style = MaterialTheme.typography.titleMedium)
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
                SmallMetric("Projects", projects.size.toString(), Purple, Modifier.weight(1f))
                SmallMetric("ගෙවීමට", projects.count { it.status == ProjectStatus.DUE }.toString(), Gold, Modifier.weight(1f))
                SmallMetric("ලැබුණා", projects.count { it.status == ProjectStatus.VERIFIED }.toString(), AgencyGreen, Modifier.weight(1f))
            }
        }
        item {
            Surface(color = Color(0xFFF5F3FF), shape = RoundedCornerShape(16.dp), border = BorderStroke(1.dp, Color(0xFFDDD6FE))) {
                Row(Modifier.padding(14.dp), verticalAlignment = Alignment.Top) {
                    Box(Modifier.size(30.dp).clip(CircleShape).background(PurpleSoft), contentAlignment = Alignment.Center) { Text("i", color = Purple, fontWeight = FontWeight.Bold) }
                    Spacer(Modifier.width(10.dp))
                    Column {
                        Text("ගෙවීම් තහවුරු වන ආකාරය", style = MaterialTheme.typography.titleMedium, color = PurpleDark)
                        Text("Partner ඔබේ ගෙවීම බැංකු SMS එකෙන් තහවුරු කළ පසු මෙහි \"ලැබුණා\" ලෙස යාවත්කාලීන වේ. ඔබට partner ගේ පෞද්ගලික මූල්‍ය තොරතුරු නොපෙනේ.", style = MaterialTheme.typography.bodyMedium, color = AgencyMuted)
                    }
                }
            }
        }
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("නවතම ක්‍රියාකාරකම්", style = MaterialTheme.typography.titleMedium, color = AgencyInk, modifier = Modifier.weight(1f))
                TextButton(onClick = onSeeProjects) { Text("Projects") }
            }
        }
        if (projects.isEmpty()) {
            item {
                Surface(color = Color.White, shape = RoundedCornerShape(18.dp), border = BorderStroke(1.dp, AgencyBorder), modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(28.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("තවම projects නැත", style = MaterialTheme.typography.titleMedium, color = AgencyInk)
                        Spacer(Modifier.height(4.dp))
                        Text("Partner app එකෙන් project එකක් එකතු කළ පසු මෙහි පෙනේ.", style = MaterialTheme.typography.bodyMedium, color = AgencyMuted)
                        Spacer(Modifier.height(8.dp))
                        OutlinedButton(onClick = onRefresh) { Text("නැවත refresh") }
                    }
                }
            }
        } else {
            item {
                Surface(color = Color.White, shape = RoundedCornerShape(18.dp), border = BorderStroke(1.dp, AgencyBorder)) {
                    Column(Modifier.padding(horizontal = 14.dp, vertical = 4.dp)) {
                        projects.sortedByDescending { it.updatedAt }.take(5).forEachIndexed { i, project ->
                            ActivityRow(project)
                            if (i < minOf(4, projects.size - 1)) HorizontalDivider(color = AgencyBorder)
                        }
                    }
                }
            }
        }
        item {
            Text(
                "ඔබට පෙනෙන්නේ Max Advertising sub-orders සහ ගෙවීම් තත්ත්වය පමණි. Partner ගේ පෞද්ගලික බැංකු හෝ ආදායම් දත්ත මේ app එකට නොලැබේ.",
                style = MaterialTheme.typography.labelSmall, color = Color(0xFF9CA3AF), modifier = Modifier.padding(vertical = 8.dp)
            )
        }
    }
}

@Composable
private fun ProjectsScreen(state: AgencyState, onMarkPaid: (Project) -> Unit) {
    val projects = state.cloud.projects
    val months = projects.map { it.date.take(7) }.distinct().sortedDescending()
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(9.dp)
    ) {
        item {
            Text("Max projects", style = MaterialTheme.typography.titleLarge, color = AgencyInk)
            Text("Date, description, price සහ ගෙවීම් තත්ත්වය", style = MaterialTheme.typography.labelSmall, color = AgencyMuted)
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
                    Row(Modifier.fillMaxWidth().padding(top = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(DateLabels.monthLabel(mk), style = MaterialTheme.typography.titleMedium, color = AgencyInk, modifier = Modifier.weight(1f))
                        Text(Money.format(list.sumOf { it.amount }), style = MaterialTheme.typography.labelLarge, color = AgencyMuted)
                    }
                }
                items(list, key = { it.id }) { project -> AgencyProjectCard(project, onMarkPaid) }
            }
        }
    }
}

@Composable
private fun AgencyProjectCard(project: Project, onMarkPaid: (Project) -> Unit) {
    Surface(color = Color.White, shape = RoundedCornerShape(16.dp), border = BorderStroke(1.dp, AgencyBorder)) {
        Column(Modifier.padding(13.dp)) {
            Row(verticalAlignment = Alignment.Top) {
                Column(Modifier.weight(1f)) {
                    Text(project.description, style = MaterialTheme.typography.titleMedium, color = AgencyInk, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Spacer(Modifier.height(3.dp))
                    Text(DateLabels.shortDate(project.date), style = MaterialTheme.typography.labelSmall, color = AgencyMuted)
                }
                Spacer(Modifier.width(8.dp))
                Column(horizontalAlignment = Alignment.End) {
                    Text(Money.format(project.amount), style = MaterialTheme.typography.titleMedium, color = AgencyInk)
                    Spacer(Modifier.height(4.dp))
                    AgencyStatus(project.status)
                }
            }
            when (project.status) {
                ProjectStatus.DUE -> {
                    Spacer(Modifier.height(10.dp))
                    Button(onClick = { onMarkPaid(project) }, modifier = Modifier.fillMaxWidth().height(42.dp), colors = ButtonDefaults.buttonColors(containerColor = Purple)) {
                        Text("ගෙව්වා — ගෙවීම සලකුණු කරන්න")
                    }
                }
                ProjectStatus.CLAIMED -> {
                    Spacer(Modifier.height(7.dp))
                    Text("Partner බැංකු SMS එකෙන් තහවුරු කිරීම බලාපොරොත්තුවෙන්…", style = MaterialTheme.typography.labelSmall, color = Color(0xFFB45309))
                }
                ProjectStatus.VERIFIED -> {
                    Spacer(Modifier.height(7.dp))
                    Text("ගෙවීම තහවුරු විය • " + DateLabels.date(project.verifiedAt), style = MaterialTheme.typography.labelSmall, color = AgencyGreen)
                }
            }
        }
    }
}

@Composable
private fun PaymentsScreen(state: AgencyState) {
    val payments = state.cloud.projects.filter { it.status != ProjectStatus.DUE }.sortedByDescending { it.updatedAt }
    val claimed = payments.filter { it.status == ProjectStatus.CLAIMED }.sumOf { it.amount }
    val verified = payments.filter { it.status == ProjectStatus.VERIFIED }.sumOf { it.amount }
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(9.dp)
    ) {
        item {
            Text("ගෙවීම්", style = MaterialTheme.typography.titleLarge, color = AgencyInk)
            Text("ඔබ ගෙවූ සහ තහවුරු වූ මුදල්", style = MaterialTheme.typography.labelSmall, color = AgencyMuted)
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SmallMetric("තහවුරු කරමින්", Money.format(claimed), Gold, Modifier.weight(1f))
                SmallMetric("ගෙවා අවසන්", Money.format(verified), AgencyGreen, Modifier.weight(1f))
            }
        }
        if (payments.isEmpty()) {
            item {
                Surface(color = Color.White, shape = RoundedCornerShape(18.dp), border = BorderStroke(1.dp, AgencyBorder), modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(30.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("තවම ගෙවීම් නැත", style = MaterialTheme.typography.titleMedium, color = AgencyInk)
                        Text("Project එකක් සඳහා \"ගෙව්වා\" ඔබන විට එය මෙහි සටහන් වේ.", style = MaterialTheme.typography.bodyMedium, color = AgencyMuted)
                    }
                }
            }
        } else {
            items(payments, key = { it.id }) { p ->
                Surface(color = Color.White, shape = RoundedCornerShape(16.dp), border = BorderStroke(1.dp, AgencyBorder)) {
                    Row(Modifier.padding(13.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(p.description, style = MaterialTheme.typography.titleMedium, color = AgencyInk, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(
                                "Claim: " + DateLabels.date(p.claimedAt) + if (p.status == ProjectStatus.VERIFIED) " • Verified: " + DateLabels.date(p.verifiedAt) else "",
                                style = MaterialTheme.typography.labelSmall, color = AgencyMuted
                            )
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text(Money.format(p.amount), style = MaterialTheme.typography.titleMedium, color = AgencyInk)
                            Spacer(Modifier.height(4.dp))
                            AgencyStatus(p.status)
                        }
                    }
                }
            }
        }
        item {
            Text("මේ app එකේ partner ගේ පෞද්ගලික බැංකු දත්ත නොමැත.", style = MaterialTheme.typography.labelSmall, color = Color(0xFF9CA3AF), modifier = Modifier.padding(vertical = 8.dp))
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
private fun AgencyStatus(status: ProjectStatus) {
    val (bg, fg, label) = when (status) {
        ProjectStatus.DUE -> Triple(Color(0xFFFEF3C7), Color(0xFF92400E), "ගෙවීමට ඇත")
        ProjectStatus.CLAIMED -> Triple(Color(0xFFEDE9FE), Purple, "තහවුරු කරමින්")
        ProjectStatus.VERIFIED -> Triple(Color(0xFFD1FAE5), AgencyGreen, "ලැබුණා")
    }
    Surface(color = bg, shape = RoundedCornerShape(7.dp)) {
        Text(label, modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp), color = fg, style = MaterialTheme.typography.labelSmall)
    }
}

@Composable
private fun ActivityRow(project: Project) {
    Row(Modifier.fillMaxWidth().padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(36.dp).clip(CircleShape).background(PurpleSoft), contentAlignment = Alignment.Center) {
            Text(if (project.status == ProjectStatus.VERIFIED) "✓" else "₨", color = Purple, fontWeight = FontWeight.Bold)
        }
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(project.description, style = MaterialTheme.typography.bodyLarge, color = AgencyInk, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(DateLabels.shortDate(project.date) + " • " + (when (project.status) {
                ProjectStatus.DUE -> "ගෙවීමට ඇත"
                ProjectStatus.CLAIMED -> "තහවුරු කරමින්"
                ProjectStatus.VERIFIED -> "ගෙවා අවසන්"
            }), style = MaterialTheme.typography.labelSmall, color = AgencyMuted)
        }
        Text(Money.format(project.amount), style = MaterialTheme.typography.labelLarge, color = AgencyInk)
    }
}
