package com.gymtracker.ui.workout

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
import com.gymtracker.data.model.PlanExercise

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

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(plan?.name ?: "Plan", fontWeight = FontWeight.Bold) },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.Default.ArrowBack, "Back") } },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
                actions = {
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
                items(exercises, key = { it.id }) { pe ->
                    ExerciseRow(
                        planExercise = pe,
                        onEdit = { exerciseToEdit = pe },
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
private fun ExerciseRow(planExercise: PlanExercise, onEdit: () -> Unit, onDelete: () -> Unit) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
    ) {
        Row(
            modifier = Modifier.padding(12.dp).fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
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
                IconButton(onClick = onEdit) { Icon(Icons.Default.Edit, "Edit", modifier = Modifier.size(20.dp)) }
                IconButton(onClick = onDelete) { Icon(Icons.Default.Close, "Remove", modifier = Modifier.size(20.dp), tint = MaterialTheme.colorScheme.error) }
            }
        }
    }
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
