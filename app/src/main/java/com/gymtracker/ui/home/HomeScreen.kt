package com.gymtracker.ui.home

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.gymtracker.data.model.WorkoutPlan
import com.gymtracker.ui.components.StatCard
import java.text.SimpleDateFormat
import java.util.*

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    viewModel: HomeViewModel,
    onNavigateToSession: (Long) -> Unit,
    onNavigateToPlans: () -> Unit,
    onNavigateToWeight: () -> Unit,
    onNavigateToSettings: () -> Unit = {},
    onNavigateToAnalytics: () -> Unit = {},
    onNavigateToHistory: () -> Unit = {}
) {
    val profile by viewModel.profile.collectAsStateWithLifecycle(initialValue = null)
    val latestWeight by viewModel.latestWeight.collectAsStateWithLifecycle(initialValue = null)
    val recentSessions by viewModel.recentSessions.collectAsStateWithLifecycle(initialValue = emptyList())
    val activeSession by viewModel.activeSession.collectAsStateWithLifecycle(initialValue = null)
    val plans by viewModel.plans.collectAsStateWithLifecycle(initialValue = emptyList())
    var showPlanPicker by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        if (profile?.name?.isNotBlank() == true) "Hey, ${profile!!.name}!" else "GymTracker",
                        fontWeight = FontWeight.Bold
                    )
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                ),
                actions = {
                    IconButton(onClick = onNavigateToHistory) {
                        Icon(Icons.Default.History, "Workout history")
                    }
                    IconButton(onClick = onNavigateToSettings) {
                        Icon(Icons.Default.Settings, "Settings")
                    }
                }
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Active session banner
            activeSession?.let { session ->
                item {
                    Card(
                        modifier = Modifier.fillMaxWidth().clickable { onNavigateToSession(session.id) },
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
                    ) {
                        Row(
                            modifier = Modifier.padding(16.dp).fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text("Active Workout", style = MaterialTheme.typography.labelMedium)
                                Text(session.planName.ifBlank { "Quick Workout" }, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            }
                            Icon(Icons.Default.PlayArrow, contentDescription = null)
                        }
                    }
                }
            }

            // Quick stats row
            item {
                Text("Overview", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(8.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    StatCard(
                        modifier = Modifier.weight(1f),
                        label = "Current Weight",
                        value = latestWeight?.let { "${it.weight} lbs" } ?: "—",
                        icon = Icons.Default.MonitorWeight,
                        onClick = onNavigateToWeight
                    )
                    StatCard(
                        modifier = Modifier.weight(1f),
                        label = "Weight Goal",
                        value = profile?.weightGoal?.let { if (it > 0) "${it} lbs" else "—" } ?: "—",
                        icon = Icons.Default.Flag,
                        onClick = onNavigateToWeight
                    )
                }
            }

            // Analytics shortcut
            item {
                OutlinedButton(onClick = onNavigateToAnalytics, modifier = Modifier.fillMaxWidth()) {
                    Icon(Icons.Default.BarChart, null)
                    Spacer(Modifier.width(8.dp))
                    Text("View Analytics & Progress")
                }
            }

            // Start workout
            item {
                Text("Start Workout", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Button(
                        onClick = { showPlanPicker = true },
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Default.FitnessCenter, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text("From Plan")
                    }
                    OutlinedButton(
                        onClick = { viewModel.startQuickSession(onNavigateToSession) },
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Default.Add, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text("Quick")
                    }
                }
            }

            // Recent sessions
            if (recentSessions.isNotEmpty()) {
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Recent Workouts", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        TextButton(onClick = onNavigateToHistory) { Text("See all") }
                    }
                }
                items(recentSessions.take(3)) { session ->
                    val fmt = SimpleDateFormat("EEE, MMM d", Locale.getDefault())
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                    ) {
                        Row(
                            modifier = Modifier.padding(16.dp).fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text(session.planName.ifBlank { "Quick Workout" }, fontWeight = FontWeight.Medium)
                                Text(fmt.format(Date(session.date)), style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            if (session.isCompleted) {
                                Icon(Icons.Default.CheckCircle, contentDescription = "Completed",
                                    tint = MaterialTheme.colorScheme.primary)
                            }
                        }
                    }
                }
            }
        }
    }

    if (showPlanPicker) {
        AlertDialog(
            onDismissRequest = { showPlanPicker = false },
            title = { Text("Choose a Plan") },
            text = {
                if (plans.isEmpty()) {
                    Text("No plans yet. Create one in the Plans tab.")
                } else {
                    LazyColumn {
                        items(plans) { plan ->
                            ListItem(
                                headlineContent = { Text(plan.name) },
                                supportingContent = { Text("${plan.daysPerWeek}x/week") },
                                modifier = Modifier.clickable {
                                    showPlanPicker = false
                                    viewModel.startSession(plan, onNavigateToSession)
                                }
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showPlanPicker = false }) { Text("Cancel") }
            }
        )
    }
}
