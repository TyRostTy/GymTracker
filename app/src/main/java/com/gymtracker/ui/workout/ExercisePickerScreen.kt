package com.gymtracker.ui.workout

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.gymtracker.data.model.*

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExercisePickerScreen(
    planId: Long,
    viewModel: WorkoutViewModel,
    onBack: () -> Unit
) {
    val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
    val exercises by viewModel.filteredExercises.collectAsStateWithLifecycle(initialValue = emptyList())
    var equipFilter by remember { mutableStateOf("All") }
    var patternFilter by remember { mutableStateOf("All") }
    var categoryFilter by remember { mutableStateOf("All") }
    var selectedExercise by remember { mutableStateOf<Exercise?>(null) }
    var showAddCustom by remember { mutableStateOf(false) }

    val displayed = exercises.filter { ex ->
        (equipFilter == "All" || ex.equipmentType == equipFilter) &&
        (patternFilter == "All" || ex.movementPattern == patternFilter) &&
        (categoryFilter == "All" || ex.movementCategory == categoryFilter)
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Add Exercise", fontWeight = FontWeight.Bold) },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.Default.ArrowBack, "Back") } },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
                actions = {
                    IconButton(onClick = { showAddCustom = true }) { Icon(Icons.Default.AddCircle, "Custom") }
                }
            )
        }
    ) { padding ->
        Column(modifier = Modifier.fillMaxSize().padding(padding)) {
            OutlinedTextField(
                value = searchQuery, onValueChange = viewModel::setSearchQuery,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                placeholder = { Text("Search exercises or muscles...") },
                leadingIcon = { Icon(Icons.Default.Search, null) },
                trailingIcon = if (searchQuery.isNotEmpty()) ({
                    IconButton(onClick = { viewModel.setSearchQuery("") }) { Icon(Icons.Default.Clear, null) }
                }) else null,
                singleLine = true
            )

            // Filter rows
            Column(modifier = Modifier.padding(horizontal = 12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                // Equipment filter
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    item { FilterChipItem("All", equipFilter) { equipFilter = "All" } }
                    items(listOf(EquipmentType.BODYWEIGHT, EquipmentType.BARBELL, EquipmentType.DUMBBELL,
                        EquipmentType.KETTLEBELL, EquipmentType.CABLE, EquipmentType.MACHINE, EquipmentType.BAND)) { eq ->
                        FilterChipItem(eq, equipFilter) { equipFilter = eq }
                    }
                }
                // Movement pattern filter
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    item { FilterChipItem("All", patternFilter) { patternFilter = "All" } }
                    items(MovementPattern.all) { p ->
                        FilterChipItem(p, patternFilter) { patternFilter = p }
                    }
                }
                // Compound/Isolated filter
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    item { FilterChipItem("All", categoryFilter) { categoryFilter = "All" } }
                    items(MovementCategory.all) { c ->
                        FilterChipItem(c, categoryFilter) { categoryFilter = c }
                    }
                }
            }

            Spacer(Modifier.height(4.dp))
            Text("${displayed.size} exercises", style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp))

            LazyColumn {
                items(displayed, key = { it.id }) { exercise ->
                    ListItem(
                        headlineContent = { Text(exercise.name, fontWeight = FontWeight.Medium) },
                        supportingContent = {
                            Column {
                                Text("${exercise.equipmentType} • ${exercise.muscleGroups}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                    if (exercise.movementPattern.isNotBlank()) {
                                        ExerciseTag(exercise.movementPattern)
                                    }
                                    if (exercise.movementCategory.isNotBlank()) {
                                        ExerciseTag(exercise.movementCategory)
                                    }
                                }
                            }
                        },
                        trailingContent = { Icon(Icons.Default.Add, "Add", tint = MaterialTheme.colorScheme.primary) },
                        modifier = Modifier.clickable { selectedExercise = exercise }
                    )
                    HorizontalDivider(thickness = 0.5.dp, color = MaterialTheme.colorScheme.surfaceVariant)
                }
            }
        }
    }

    selectedExercise?.let { exercise ->
        AddExerciseToPlanDialog(exercise = exercise,
            onDismiss = { selectedExercise = null },
            onAdd = { sets, reps, weight, rest ->
                viewModel.addExerciseToPlan(planId, exercise, sets, reps, weight, rest, exercises.size)
                selectedExercise = null
            })
    }

    if (showAddCustom) {
        AddCustomExerciseDialog(
            onDismiss = { showAddCustom = false },
            onAdd = { name, cat, equip, muscles, pattern, mvCat ->
                viewModel.addCustomExercise(name, cat, equip, muscles, pattern, mvCat)
                showAddCustom = false
            }
        )
    }
}

@Composable
private fun FilterChipItem(label: String, selected: String, onClick: () -> Unit) {
    FilterChip(selected = selected == label, onClick = onClick,
        label = { Text(label, style = MaterialTheme.typography.bodySmall) })
}

@Composable
private fun ExerciseTag(text: String) {
    Surface(
        color = MaterialTheme.colorScheme.primaryContainer,
        shape = MaterialTheme.shapes.small
    ) {
        Text(text, modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onPrimaryContainer)
    }
}

@Composable
private fun AddExerciseToPlanDialog(exercise: Exercise, onDismiss: () -> Unit,
    onAdd: (Int, String, Float, Int) -> Unit) {
    var sets by remember { mutableStateOf("3") }
    var reps by remember { mutableStateOf("8-12") }
    var weight by remember { mutableStateOf("") }
    var rest by remember { mutableStateOf("90") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(exercise.name) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (exercise.movementPattern.isNotBlank()) ExerciseTag(exercise.movementPattern)
                    if (exercise.movementCategory.isNotBlank()) ExerciseTag(exercise.movementCategory)
                }
                Text(exercise.muscleGroups, style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                OutlinedTextField(value = sets, onValueChange = { sets = it }, label = { Text("Sets") },
                    keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth(), singleLine = true)
                OutlinedTextField(value = reps, onValueChange = { reps = it }, label = { Text("Reps (e.g. 8-12, AMRAP)") },
                    modifier = Modifier.fillMaxWidth(), singleLine = true)
                OutlinedTextField(value = weight, onValueChange = { weight = it }, label = { Text("Starting Weight (0 = bodyweight)") },
                    keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth(), singleLine = true)
                OutlinedTextField(value = rest, onValueChange = { rest = it }, label = { Text("Rest (seconds)") },
                    keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth(), singleLine = true)
            }
        },
        confirmButton = {
            Button(onClick = {
                onAdd(sets.toIntOrNull() ?: 3, reps.ifBlank { "8-12" },
                    weight.toFloatOrNull() ?: 0f, rest.toIntOrNull() ?: 90)
            }) { Text("Add to Plan") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
private fun AddCustomExerciseDialog(onDismiss: () -> Unit,
    onAdd: (String, String, String, String, String, String) -> Unit) {
    var name by remember { mutableStateOf("") }
    var selectedEquip by remember { mutableStateOf(EquipmentType.BODYWEIGHT) }
    var muscles by remember { mutableStateOf("") }
    var selectedPattern by remember { mutableStateOf(MovementPattern.PUSH) }
    var selectedMvCat by remember { mutableStateOf(MovementCategory.COMPOUND) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Custom Exercise") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(value = name, onValueChange = { name = it },
                    label = { Text("Exercise Name *") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                OutlinedTextField(value = muscles, onValueChange = { muscles = it },
                    label = { Text("Muscle Groups") }, placeholder = { Text("e.g. Chest, Triceps") },
                    modifier = Modifier.fillMaxWidth(), singleLine = true)
                Text("Equipment", style = MaterialTheme.typography.labelMedium)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(listOf(EquipmentType.BODYWEIGHT, EquipmentType.BARBELL, EquipmentType.DUMBBELL,
                        EquipmentType.KETTLEBELL, EquipmentType.CABLE, EquipmentType.MACHINE, EquipmentType.BAND)) { eq ->
                        FilterChip(selected = selectedEquip == eq, onClick = { selectedEquip = eq },
                            label = { Text(eq, style = MaterialTheme.typography.bodySmall) })
                    }
                }
                Text("Movement Pattern", style = MaterialTheme.typography.labelMedium)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(MovementPattern.all) { p ->
                        FilterChip(selected = selectedPattern == p, onClick = { selectedPattern = p },
                            label = { Text(p, style = MaterialTheme.typography.bodySmall) })
                    }
                }
                Text("Type", style = MaterialTheme.typography.labelMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    MovementCategory.all.forEach { c ->
                        FilterChip(selected = selectedMvCat == c, onClick = { selectedMvCat = c },
                            label = { Text(c) })
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = {
                if (name.isNotBlank()) onAdd(name.trim(), ExerciseCategory.STRENGTH,
                    selectedEquip, muscles.ifBlank { "General" }, selectedPattern, selectedMvCat)
            }) { Text("Add") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}
