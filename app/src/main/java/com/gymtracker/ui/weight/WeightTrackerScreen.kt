package com.gymtracker.ui.weight

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.gymtracker.data.model.WeightEntry
import com.gymtracker.data.model.bmi
import com.gymtracker.data.model.bmiCategory
import com.gymtracker.data.model.heightTotalInches
import com.gymtracker.ui.components.SimpleLineChart
import java.text.SimpleDateFormat
import java.util.*

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WeightTrackerScreen(viewModel: WeightViewModel) {
    val entries by viewModel.allEntries.collectAsStateWithLifecycle(initialValue = emptyList())
    val latestEntry by viewModel.latestEntry.collectAsStateWithLifecycle(initialValue = null)
    val profile by viewModel.profile.collectAsStateWithLifecycle(initialValue = null)
    val recentEntries by viewModel.recentEntries.collectAsStateWithLifecycle(initialValue = emptyList())

    var showAddDialog by remember { mutableStateOf(false) }
    var showGoalDialog by remember { mutableStateOf(false) }
    var entryToDelete by remember { mutableStateOf<WeightEntry?>(null) }

    val unit = profile?.weightUnit ?: "lbs"
    val goal = profile?.weightGoal ?: 0f
    val current = latestEntry?.weight ?: 0f
    val bmiValue = profile?.let { p -> latestEntry?.let { e -> p.bmi(e.weight) } }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Weight & BMI", fontWeight = FontWeight.Bold) },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
                actions = {
                    IconButton(onClick = { showGoalDialog = true }) { Icon(Icons.Default.Flag, "Set Goal") }
                }
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = { showAddDialog = true },
                icon = { Icon(Icons.Default.Add, null) },
                text = { Text("Log Weight") }
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Stats row
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    WeightStatCard(modifier = Modifier.weight(1f), label = "Current",
                        value = if (current > 0) "${"%.1f".format(current)} $unit" else "—",
                        icon = Icons.Default.MonitorWeight)
                    WeightStatCard(modifier = Modifier.weight(1f), label = "Goal",
                        value = if (goal > 0) "${"%.1f".format(goal)} $unit" else "Not set",
                        icon = Icons.Default.Flag, onClick = { showGoalDialog = true })
                    if (goal > 0 && current > 0) {
                        val diff = current - goal
                        WeightStatCard(modifier = Modifier.weight(1f),
                            label = if (diff > 0) "To lose" else "To gain",
                            value = "${"%.1f".format(Math.abs(diff))} $unit",
                            icon = if (diff > 0) Icons.Default.TrendingDown else Icons.Default.TrendingUp)
                    }
                }
            }

            // BMI Card
            if (bmiValue != null) {
                item {
                    BmiCard(bmi = bmiValue)
                }
            } else if (profile?.heightFeet == 0 && profile?.heightInches == 0) {
                item {
                    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
                        Row(modifier = Modifier.padding(16.dp).fillMaxWidth().clickable { showGoalDialog = true },
                            verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Height, null, tint = MaterialTheme.colorScheme.primary)
                            Spacer(Modifier.width(12.dp))
                            Column {
                                Text("Set your height to enable BMI", fontWeight = FontWeight.Medium)
                                Text("Tap to set height and weight goal", style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }

            // Chart
            if (recentEntries.size >= 2) {
                item {
                    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Text("60-Day Trend", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleSmall)
                            Spacer(Modifier.height(8.dp))
                            val chartData = recentEntries.reversed().map { Pair(it.date, it.weight) }
                            SimpleLineChart(data = chartData)
                            Spacer(Modifier.height(4.dp))
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text(SimpleDateFormat("MMM d", Locale.getDefault()).format(Date(recentEntries.last().date)),
                                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(SimpleDateFormat("MMM d", Locale.getDefault()).format(Date(recentEntries.first().date)),
                                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }

            if (entries.isNotEmpty()) {
                item { Text("History", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold) }
                items(entries, key = { it.id }) { entry ->
                    WeightEntryRow(entry = entry, unit = unit, onDelete = { entryToDelete = entry })
                }
            }

            item { Spacer(Modifier.height(80.dp)) }
        }
    }

    if (showAddDialog) {
        AddWeightDialog(unit = unit, onDismiss = { showAddDialog = false },
            onAdd = { w, n -> viewModel.addEntry(w, n); showAddDialog = false })
    }

    if (showGoalDialog) {
        SetGoalDialog(
            currentGoal = goal, currentUnit = unit,
            currentHeightFeet = profile?.heightFeet ?: 0,
            currentHeightInches = profile?.heightInches ?: 0,
            onDismiss = { showGoalDialog = false },
            onSave = { g, u, hFt, hIn ->
                viewModel.updateWeightGoalAndHeight(g, u, hFt, hIn)
                showGoalDialog = false
            }
        )
    }

    entryToDelete?.let { entry ->
        AlertDialog(
            onDismissRequest = { entryToDelete = null },
            title = { Text("Delete Entry") },
            text = { Text("Remove this weight entry?") },
            confirmButton = {
                TextButton(onClick = { viewModel.deleteEntry(entry); entryToDelete = null },
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)) { Text("Delete") }
            },
            dismissButton = { TextButton(onClick = { entryToDelete = null }) { Text("Cancel") } }
        )
    }
}

@Composable
private fun BmiCard(bmi: Float) {
    val category = bmi.bmiCategory()
    val color = when (category) {
        "Underweight" -> Color(0xFF2196F3)
        "Normal" -> Color(0xFF4CAF50)
        "Overweight" -> Color(0xFFFF9800)
        else -> Color(0xFFF44336)
    }
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text("BMI Calculator", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleSmall)
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                Column {
                    Text("${"%.1f".format(bmi)}", style = MaterialTheme.typography.displaySmall, fontWeight = FontWeight.Bold, color = color)
                    Text(category, fontWeight = FontWeight.Medium, color = color)
                }
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    BmiRange("Underweight", "< 18.5", Color(0xFF2196F3), bmi < 18.5f)
                    BmiRange("Normal", "18.5 – 24.9", Color(0xFF4CAF50), bmi in 18.5f..24.9f)
                    BmiRange("Overweight", "25 – 29.9", Color(0xFFFF9800), bmi in 25f..29.9f)
                    BmiRange("Obese", "≥ 30", Color(0xFFF44336), bmi >= 30f)
                }
            }
        }
    }
}

@Composable
private fun BmiRange(label: String, range: String, color: Color, active: Boolean) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Box(modifier = Modifier.size(8.dp).then(
            if (active) Modifier.background(color, androidx.compose.foundation.shape.CircleShape)
            else Modifier.border(1.dp, color, androidx.compose.foundation.shape.CircleShape)
        ))
        Text("$label ($range)", style = MaterialTheme.typography.bodySmall,
            fontWeight = if (active) FontWeight.Bold else FontWeight.Normal,
            color = if (active) color else MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun WeightStatCard(modifier: Modifier = Modifier, label: String, value: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector, onClick: (() -> Unit)? = null) {
    Card(modifier = modifier.then(if (onClick != null) Modifier.clickable { onClick() } else Modifier),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
        Column(modifier = Modifier.padding(12.dp)) {
            Icon(icon, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
            Spacer(Modifier.height(4.dp))
            Text(value, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleSmall)
            Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun WeightEntryRow(entry: WeightEntry, unit: String, onDelete: () -> Unit) {
    val fmt = SimpleDateFormat("EEE, MMM d yyyy • h:mm a", Locale.getDefault())
    ListItem(
        headlineContent = { Text("${"%.1f".format(entry.weight)} $unit", fontWeight = FontWeight.Medium) },
        supportingContent = {
            Column {
                Text(fmt.format(Date(entry.date)), style = MaterialTheme.typography.bodySmall)
                if (entry.notes.isNotBlank()) Text(entry.notes, style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        },
        trailingContent = {
            IconButton(onClick = onDelete) { Icon(Icons.Default.Delete, "Delete",
                modifier = Modifier.size(20.dp), tint = MaterialTheme.colorScheme.error) }
        }
    )
    HorizontalDivider(thickness = 0.5.dp, color = MaterialTheme.colorScheme.surfaceVariant)
}

@Composable
private fun AddWeightDialog(unit: String, onDismiss: () -> Unit, onAdd: (Float, String) -> Unit) {
    var weight by remember { mutableStateOf("") }
    var notes by remember { mutableStateOf("") }
    var error by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Log Weight") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(value = weight, onValueChange = { weight = it; error = false },
                    label = { Text("Weight ($unit) *") }, isError = error,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth(), singleLine = true)
                OutlinedTextField(value = notes, onValueChange = { notes = it },
                    label = { Text("Notes (optional)") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
            }
        },
        confirmButton = {
            Button(onClick = {
                val w = weight.toFloatOrNull()
                if (w == null || w <= 0) { error = true; return@Button }
                onAdd(w, notes)
            }) { Text("Log") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
private fun SetGoalDialog(
    currentGoal: Float, currentUnit: String,
    currentHeightFeet: Int, currentHeightInches: Int,
    onDismiss: () -> Unit,
    onSave: (Float, String, Int, Int) -> Unit
) {
    var goal by remember { mutableStateOf(if (currentGoal > 0) currentGoal.toString() else "") }
    var unit by remember { mutableStateOf(currentUnit) }
    var feet by remember { mutableStateOf(if (currentHeightFeet > 0) currentHeightFeet.toString() else "") }
    var inches by remember { mutableStateOf(if (currentHeightInches > 0) currentHeightInches.toString() else "") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Weight Goal & Height") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("lbs", "kg").forEach { u ->
                        FilterChip(selected = unit == u, onClick = { unit = u }, label = { Text(u) })
                    }
                }
                OutlinedTextField(value = goal, onValueChange = { goal = it },
                    label = { Text("Goal Weight ($unit)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth(), singleLine = true)
                Text("Height", style = MaterialTheme.typography.labelLarge)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = feet, onValueChange = { feet = it },
                        label = { Text("Feet") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f), singleLine = true)
                    OutlinedTextField(value = inches, onValueChange = { inches = it },
                        label = { Text("Inches") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f), singleLine = true)
                }
            }
        },
        confirmButton = {
            Button(onClick = {
                onSave(goal.toFloatOrNull() ?: 0f, unit,
                    feet.toIntOrNull() ?: 0, inches.toIntOrNull() ?: 0)
            }) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

