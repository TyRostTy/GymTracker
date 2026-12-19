package com.gymtracker.ui.workout

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.foundation.clickable
import com.gymtracker.data.model.Exercise
import com.gymtracker.data.model.PlanExercise
import kotlinx.coroutines.flow.first

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlanDetailScreen(
    planId: Long,
    viewModel: WorkoutViewModel,
    onBack: () -> Unit,
    onAddExercise: () -> Unit,
    onStartSession: (Long) -> Unit
) {
    val exercises by viewModel.getExercisesForPlan(planId).collectAsStateWithLifecycle(initialValue = emptyList())
    val plans by viewModel.plans.collectAsStateWithLifecycle(initialValue = emptyList())
    val plan = plans.firstOrNull { it.id == planId }
    var exerciseToEdit by remember { mutableStateOf<PlanExercise?>(null) }
    var exerciseToDelete by remember { mutableStateOf<PlanExercise?>(null) }
    var exerciseToSwap by remember { mutableStateOf<PlanExercise?>(null) }
    var showEditPlan by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(plan?.name ?: "Plan", fontWeight = FontWeight.Bold) },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.Default.ArrowBack, "Back") } },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
                actions = {
                    IconButton(onClick = { showEditPlan = true }) { Icon(Icons.Default.Edit, "Edit plan") }
                    if (exercises.isNotEmpty()) {
                        IconButton(onClick = { plan?.let { onStartSession(planId) } }) {
                            Icon(Icons.Default.PlayArrow, "Start Workout", tint = MaterialTheme.colorScheme.primary)
                        }
                    }
                }
            )
        },
        floatingActionButton = {
            FloatingActionButton(onClick = onAddExercise) {
                Icon(Icons.Default.Add, "Add Exercise")
            }
        }
    ) { padding ->
        if (exercises.isEmpty()) {
            Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("No exercises yet", style = MaterialTheme.typography.titleMedium)
                    Text("Tap + to add exercises", color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize().padding(padding),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                item {
                    plan?.let {
                        Text("${it.daysPerWeek}x per week • ${exercises.size} exercises",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(Modifier.height(8.dp))
                    }
                }
                itemsIndexed(exercises, key = { _, pe -> pe.id }) { index, pe ->
                    ExerciseRow(
                        planExercise = pe,
                        canMoveUp = index > 0,
                        canMoveDown = index < exercises.size - 1,
                        onMoveUp = { viewModel.movePlanExercise(planId, pe.id, -1) },
                        onMoveDown = { viewModel.movePlanExercise(planId, pe.id, +1) },
                        onEdit = { exerciseToEdit = pe },
                        onSwap = { exerciseToSwap = pe },
                        onDelete = { exerciseToDelete = pe }
                    )
                }
                item {
                    Spacer(Modifier.height(80.dp))
                    if (exercises.isNotEmpty()) {
                        Button(
                            onClick = { onStartSession(planId) },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Default.PlayArrow, null)
                            Spacer(Modifier.width(8.dp))
                            Text("Start This Workout")
                        }
                    }
                }
            }
        }
    }

    exerciseToEdit?.let { pe ->
        EditPlanExerciseDialog(
            planExercise = pe,
            onDismiss = { exerciseToEdit = null },
            onSave = { updated -> viewModel.updatePlanExercise(updated); exerciseToEdit = null }
        )
    }

    exerciseToSwap?.let { pe ->
        SwapExerciseDialog(
            planExercise = pe,
            viewModel = viewModel,
            onDismiss = { exerciseToSwap = null },
            onPick = { alt ->
                viewModel.updatePlanExercise(pe.copy(exerciseId = alt.id, exerciseName = alt.name))
                exerciseToSwap = null
            }
        )
    }

    if (showEditPlan) {
        plan?.let { p ->
            EditPlanDialog(
                name = p.name, description = p.description, daysPerWeek = p.daysPerWeek,
                onDismiss = { showEditPlan = false },
                onSave = { name, desc, days ->
                    viewModel.updatePlan(p.copy(name = name, description = desc, daysPerWeek = days))
                    showEditPlan = false
                }
            )
        }
    }

    exerciseToDelete?.let { pe ->
        AlertDialog(
            onDismissRequest = { exerciseToDelete = null },
            title = { Text("Remove Exercise") },
            text = { Text("Remove ${pe.exerciseName} from this plan?") },
            confirmButton = {
                TextButton(onClick = { viewModel.deletePlanExercise(pe); exerciseToDelete = null },
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)) { Text("Remove") }
            },
            dismissButton = { TextButton(onClick = { exerciseToDelete = null }) { Text("Cancel") } }
        )
    }
}

@Composable
private fun ExerciseRow(
    planExercise: PlanExercise,
    canMoveUp: Boolean, canMoveDown: Boolean,
    onMoveUp: () -> Unit, onMoveDown: () -> Unit,
    onEdit: () -> Unit, onSwap: () -> Unit, onDelete: () -> Unit
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
    ) {
        Row(
            modifier = Modifier.padding(start = 4.dp, top = 12.dp, end = 12.dp, bottom = 12.dp).fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                IconButton(onClick = onMoveUp, enabled = canMoveUp, modifier = Modifier.size(32.dp)) {
                    Icon(Icons.Default.KeyboardArrowUp, "Move up", modifier = Modifier.size(22.dp))
                }
                IconButton(onClick = onMoveDown, enabled = canMoveDown, modifier = Modifier.size(32.dp)) {
                    Icon(Icons.Default.KeyboardArrowDown, "Move down", modifier = Modifier.size(22.dp))
                }
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(planExercise.exerciseName, fontWeight = FontWeight.Medium)
                Text(
                    "${planExercise.targetSets} sets × ${planExercise.targetReps} reps" +
                            if (planExercise.targetWeight > 0) " @ ${planExercise.targetWeight} lbs" else "",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (planExercise.restSeconds > 0) {
                    Text("Rest: ${planExercise.restSeconds}s", style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary)
                }
            }
            Row {
                IconButton(onClick = onSwap) {
                    Icon(Icons.Default.SwapHoriz, "Swap exercise", modifier = Modifier.size(20.dp),
                        tint = MaterialTheme.colorScheme.primary)
                }
                IconButton(onClick = onEdit) { Icon(Icons.Default.Edit, "Edit", modifier = Modifier.size(20.dp)) }
                IconButton(onClick = onDelete) { Icon(Icons.Default.Close, "Remove", modifier = Modifier.size(20.dp), tint = MaterialTheme.colorScheme.error) }
            }
        }
    }
}

@Composable
private fun SwapExerciseDialog(
    planExercise: PlanExercise,
    viewModel: WorkoutViewModel,
    onDismiss: () -> Unit,
    onPick: (Exercise) -> Unit
) {
    var alternatives by remember { mutableStateOf<List<Exercise>?>(null) }
    LaunchedEffect(planExercise.exerciseId) {
        val all = viewModel.allExercises.first()
        val current = all.firstOrNull { it.id == planExercise.exerciseId }
        alternatives = if (current == null) emptyList() else viewModel.getAlternativeExercises(current)
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Swap ${planExercise.exerciseName}") },
        text = {
            val alts = alternatives
            when {
                alts == null -> Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
                alts.isEmpty() -> Text("No similar exercises found.")
                else -> Column {
                    Text("Sets, reps and rest stay the same.", style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.height(8.dp))
                    LazyColumn(modifier = Modifier.heightIn(max = 360.dp)) {
                        items(alts, key = { it.id }) { alt ->
                            ListItem(
                                headlineContent = { Text(alt.name, fontWeight = FontWeight.Medium) },
                                supportingContent = {
                                    Text("${alt.equipmentType} • ${alt.muscleGroups}",
                                        style = MaterialTheme.typography.bodySmall)
                                },
                                modifier = Modifier.clickable { onPick(alt) }
                            )
                            HorizontalDivider(thickness = 0.5.dp)
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
private fun EditPlanDialog(
    name: String, description: String, daysPerWeek: Int,
    onDismiss: () -> Unit, onSave: (String, String, Int) -> Unit
) {
    var n by remember { mutableStateOf(name) }
    var d by remember { mutableStateOf(description) }
    var days by remember { mutableStateOf(daysPerWeek.toString()) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Edit Plan") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(value = n, onValueChange = { n = it }, label = { Text("Plan name") },
                    modifier = Modifier.fillMaxWidth(), singleLine = true)
                OutlinedTextField(value = d, onValueChange = { d = it }, label = { Text("Description") },
                    modifier = Modifier.fillMaxWidth(), minLines = 2)
                OutlinedTextField(value = days, onValueChange = { days = it }, label = { Text("Days per week") },
                    keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
                        keyboardType = androidx.compose.ui.text.input.KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth(), singleLine = true)
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onSave(n.trim(), d.trim(), (days.toIntOrNull() ?: daysPerWeek).coerceIn(1, 7)) },
                enabled = n.isNotBlank()
            ) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
private fun EditPlanExerciseDialog(
    planExercise: PlanExercise,
    onDismiss: () -> Unit,
    onSave: (PlanExercise) -> Unit
) {
    var sets by remember { mutableStateOf(planExercise.targetSets.toString()) }
    var reps by remember { mutableStateOf(planExercise.targetReps) }
    var weight by remember { mutableStateOf(if (planExercise.targetWeight > 0) planExercise.targetWeight.toString() else "") }
    var rest by remember { mutableStateOf(planExercise.restSeconds.toString()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(planExercise.exerciseName) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(value = sets, onValueChange = { sets = it }, label = { Text("Sets") },
                    keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth(), singleLine = true)
                OutlinedTextField(value = reps, onValueChange = { reps = it }, label = { Text("Reps (e.g. 8-12 or AMRAP)") },
                    modifier = Modifier.fillMaxWidth(), singleLine = true)
                OutlinedTextField(value = weight, onValueChange = { weight = it }, label = { Text("Weight (lbs, 0 = bodyweight)") },
                    keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth(), singleLine = true)
                OutlinedTextField(value = rest, onValueChange = { rest = it }, label = { Text("Rest (seconds)") },
                    keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth(), singleLine = true)
            }
        },
        confirmButton = {
            TextButton(onClick = {
                onSave(planExercise.copy(
                    targetSets = sets.toIntOrNull() ?: planExercise.targetSets,
                    targetReps = reps.ifBlank { planExercise.targetReps },
                    targetWeight = weight.toFloatOrNull() ?: planExercise.targetWeight,
                    restSeconds = rest.toIntOrNull() ?: planExercise.restSeconds
                ))
            }) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}
