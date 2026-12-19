package com.gymtracker.ui.session

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.gymtracker.data.model.Exercise
import com.gymtracker.data.model.SessionSet
import com.gymtracker.ui.workout.WorkoutViewModel
import android.media.AudioManager
import android.media.ToneGenerator
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import android.Manifest
import android.app.Activity
import android.content.pm.PackageManager
import android.os.Build
import android.view.WindowManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.platform.LocalView
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.gymtracker.rest.RestTimerAlarm
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ActiveSessionScreen(
    sessionId: Long,
    viewModel: SessionViewModel,
    workoutVm: WorkoutViewModel,
    onBack: () -> Unit,
    onAddExercise: () -> Unit,
    onBackToHistory: () -> Unit = onBack
) {
    val sets by viewModel.getSetsForSession(sessionId).collectAsStateWithLifecycle(initialValue = emptyList())
    var showComplete by remember { mutableStateOf(false) }
    var showAbandon by remember { mutableStateOf(false) }
    var showDeleteWorkout by remember { mutableStateOf(false) }

    // A finished workout opened from History is edited, not "resumed": no abandon, no re-finish.
    var isEditingPast by remember { mutableStateOf(false) }
    LaunchedEffect(sessionId) { isEditingPast = viewModel.isSessionCompleted(sessionId) }
    var sessionNotes by remember { mutableStateOf("") }
    var alternativeFor by remember { mutableStateOf<SessionSet?>(null) }

    val context = LocalContext.current
    val view = LocalView.current
    val lifecycleOwner = LocalLifecycleOwner.current

    // Keep the screen on for the whole workout so the rest timer and logging never get interrupted.
    DisposableEffect(Unit) {
        val window = (view.context as? Activity)?.window
        window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        onDispose { window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) }
    }

    // Rest timer state. The countdown is driven by an end time (not a tick count), so it stays
    // accurate if the app is backgrounded; rememberSaveable keeps it across screen rotation.
    var restVisible by rememberSaveable { mutableStateOf(false) }
    var restSecondsLeft by rememberSaveable { mutableStateOf(45) }
    var restRunning by rememberSaveable { mutableStateOf(false) }
    var restDefault by rememberSaveable { mutableStateOf(45) }
    var restEndAt by rememberSaveable { mutableStateOf(0L) }
    var askedNotificationPermission by rememberSaveable { mutableStateOf(false) }

    val notificationPermission = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { /* the alert simply won't show if denied; the in-app beep still works */ }

    LaunchedEffect(restRunning, restEndAt) {
        while (restRunning) {
            val remainingMs = restEndAt - System.currentTimeMillis()
            if (remainingMs <= 0) {
                restSecondsLeft = 0
                restRunning = false
                // Only beep if we reached zero while looking at the screen (not hours later).
                if (-remainingMs < 2000) {
                    try {
                        val tone = ToneGenerator(AudioManager.STREAM_ALARM, 90)
                        tone.startTone(ToneGenerator.TONE_PROP_BEEP, 600)
                        delay(800)
                        tone.release()
                    } catch (_: Exception) {}
                }
                break
            }
            restSecondsLeft = ((remainingMs + 999) / 1000).toInt()
            delay(200)
        }
    }

    // If the app goes to the background while resting, schedule an alert for when rest ends.
    DisposableEffect(lifecycleOwner, restRunning, restEndAt) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_STOP ->
                    if (restRunning && restEndAt > System.currentTimeMillis()) RestTimerAlarm.schedule(context, restEndAt)
                Lifecycle.Event.ON_START -> RestTimerAlarm.cancel(context)
                else -> {}
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            RestTimerAlarm.cancel(context)
        }
    }

    val exerciseGroups = sets.groupBy { Pair(it.exerciseId, it.exerciseName) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(if (isEditingPast) "Edit Workout" else "Active Workout", fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    if (isEditingPast) {
                        IconButton(onClick = onBackToHistory) { Icon(Icons.Default.ArrowBack, "Back") }
                    } else {
                        IconButton(onClick = { showAbandon = true }) { Icon(Icons.Default.Close, "Abandon") }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
                actions = {
                    if (isEditingPast) {
                        IconButton(onClick = { showDeleteWorkout = true }) {
                            Icon(Icons.Default.Delete, "Delete workout", tint = MaterialTheme.colorScheme.error)
                        }
                        TextButton(onClick = onBackToHistory) {
                            Text("Done", color = MaterialTheme.colorScheme.primary)
                        }
                    } else {
                        TextButton(onClick = { showComplete = true }) {
                            Text("Finish", color = MaterialTheme.colorScheme.primary)
                        }
                    }
                }
            )
        },
        floatingActionButton = {
            FloatingActionButton(onClick = onAddExercise) { Icon(Icons.Default.Add, "Add Exercise") }
        }
    ) { padding ->
      Box(modifier = Modifier.fillMaxSize().padding(padding)) {
        if (exerciseGroups.isEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("No exercises logged yet", style = MaterialTheme.typography.titleMedium)
                    Text("Tap + to add an exercise", color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                exerciseGroups.forEach { (exerciseKey, exerciseSets) ->
                    val (exerciseId, exerciseName) = exerciseKey
                    item(key = exerciseKey) {
                        ExerciseSetGroup(
                            exerciseId = exerciseId,
                            exerciseName = exerciseName,
                            sets = exerciseSets.sortedBy { it.setNumber },
                            sessionId = sessionId,
                            sessionViewModel = viewModel,
                            onSetUpdate = { viewModel.updateSet(it) },
                            onAddSet = {
                                viewModel.addSetToSession(sessionId, exerciseId, exerciseName,
                                    exerciseSets.size + 1)
                            },
                            onDeleteSet = { viewModel.deleteSet(it) },
                            onSuggestAlternative = { set -> alternativeFor = set },
                            onSetCompleted = {
                                // Show the rest timer ready to go; the user starts it manually.
                                // (Not when correcting a finished workout from history.)
                                if (!isEditingPast) {
                                    restVisible = true
                                    if (!restRunning) restSecondsLeft = restDefault
                                }
                            }
                        )
                    }
                }
                item { Spacer(Modifier.height(140.dp)) }
            }
        }

        // Rest timer overlay
        AnimatedVisibility(
            visible = restVisible,
            modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 80.dp, start = 16.dp, end = 16.dp),
            enter = slideInVertically { it } + fadeIn(),
            exit = slideOutVertically { it } + fadeOut()
        ) {
            RestTimerCard(
                secondsLeft = restSecondsLeft,
                running = restRunning,
                defaultSeconds = restDefault,
                onDefaultChange = {
                    restDefault = it.coerceIn(5, 999)
                    if (!restRunning) restSecondsLeft = restDefault
                },
                onToggle = {
                    if (restRunning) {
                        restRunning = false
                    } else {
                        if (restSecondsLeft <= 0) restSecondsLeft = restDefault
                        restEndAt = System.currentTimeMillis() + restSecondsLeft * 1000L
                        restRunning = true
                        if (Build.VERSION.SDK_INT >= 33 && !askedNotificationPermission &&
                            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS)
                            != PackageManager.PERMISSION_GRANTED
                        ) {
                            askedNotificationPermission = true
                            notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
                        }
                    }
                },
                onClose = { restRunning = false; restVisible = false },
                onAdjust = { delta ->
                    val newSeconds = (restSecondsLeft + delta).coerceIn(0, 999)
                    restSecondsLeft = newSeconds
                    if (restRunning) restEndAt = System.currentTimeMillis() + newSeconds * 1000L
                }
            )
        }
      }
    }

    // Alternative suggestion dialog
    alternativeFor?.let { refSet ->
        var loadedAlts by remember { mutableStateOf<List<Exercise>?>(null) }
        LaunchedEffect(refSet.exerciseId) {
            val allExercises = workoutVm.allExercises.first()
            val ex = allExercises.firstOrNull { it.id == refSet.exerciseId }
                ?: Exercise(id = refSet.exerciseId, name = refSet.exerciseName,
                    category = "", equipmentType = "", muscleGroups = "")
            loadedAlts = workoutVm.getAlternativeExercises(ex)
        }
        AlertDialog(
            onDismissRequest = { alternativeFor = null },
            title = { Text("Alternatives for ${refSet.exerciseName}") },
            text = {
                when {
                    loadedAlts == null -> Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                    loadedAlts!!.isEmpty() -> Text("No similar exercises found.")
                    else -> LazyColumn {
                        items(loadedAlts!!) { alt ->
                            ListItem(
                                headlineContent = { Text(alt.name, fontWeight = FontWeight.Medium) },
                                supportingContent = {
                                    Column {
                                        Text("${alt.equipmentType} • ${alt.muscleGroups}",
                                            style = MaterialTheme.typography.bodySmall)
                                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                            if (alt.movementPattern.isNotBlank()) {
                                                Surface(color = MaterialTheme.colorScheme.primaryContainer,
                                                    shape = MaterialTheme.shapes.small) {
                                                    Text(alt.movementPattern,
                                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = MaterialTheme.colorScheme.onPrimaryContainer)
                                                }
                                            }
                                        }
                                    }
                                },
                                modifier = Modifier.clickable {
                                    // Swap in place so the exercise keeps its position in the workout.
                                    sets.filter { it.exerciseId == refSet.exerciseId }.forEach { s ->
                                        viewModel.updateSet(s.copy(exerciseId = alt.id, exerciseName = alt.name))
                                    }
                                    alternativeFor = null
                                }
                            )
                            HorizontalDivider(thickness = 0.5.dp, color = MaterialTheme.colorScheme.surfaceVariant)
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { alternativeFor = null }) { Text("Cancel") } }
        )
    }

    if (showComplete) {
        AlertDialog(
            onDismissRequest = { showComplete = false },
            title = { Text("Finish Workout") },
            text = {
                Column {
                    val completedCount = sets.count { it.isCompleted }
                    Text("Completed $completedCount / ${sets.size} sets across ${exerciseGroups.size} exercises.")
                    Spacer(Modifier.height(12.dp))
                    OutlinedTextField(value = sessionNotes, onValueChange = { sessionNotes = it },
                        label = { Text("Notes (optional)") }, modifier = Modifier.fillMaxWidth(), minLines = 2)
                }
            },
            confirmButton = {
                Button(onClick = { viewModel.completeSession(sessionId, sessionNotes, onBack) }) { Text("Save Workout") }
            },
            dismissButton = { TextButton(onClick = { showComplete = false }) { Text("Cancel") } }
        )
    }

    if (showDeleteWorkout) {
        AlertDialog(
            onDismissRequest = { showDeleteWorkout = false },
            title = { Text("Delete workout") },
            text = { Text("Permanently delete this workout and all its sets from your history? This can't be undone.") },
            confirmButton = {
                TextButton(
                    onClick = { showDeleteWorkout = false; viewModel.abandonSession(sessionId, onBackToHistory) },
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)
                ) { Text("Delete") }
            },
            dismissButton = { TextButton(onClick = { showDeleteWorkout = false }) { Text("Cancel") } }
        )
    }

    if (showAbandon) {
        AlertDialog(
            onDismissRequest = { showAbandon = false },
            title = { Text("Abandon Workout") },
            text = { Text("This will discard all logged sets. Continue?") },
            confirmButton = {
                TextButton(
                    onClick = { viewModel.abandonSession(sessionId, onBack) },
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)
                ) { Text("Discard") }
            },
            dismissButton = { TextButton(onClick = { showAbandon = false }) { Text("Keep Going") } }
        )
    }
}

@Composable
private fun ExerciseSetGroup(
    exerciseId: Long,
    exerciseName: String,
    sets: List<SessionSet>,
    sessionViewModel: SessionViewModel,
    onSetUpdate: (SessionSet) -> Unit,
    onAddSet: () -> Unit,
    onDeleteSet: (SessionSet) -> Unit,
    onSuggestAlternative: (SessionSet) -> Unit,
    onSetCompleted: () -> Unit,
    sessionId: Long
) {
    var suggestion by remember { mutableStateOf<SuggestedSet?>(null) }
    var lastTime by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(exerciseId) {
        suggestion = sessionViewModel.getSuggestedWeight(exerciseId)
        lastTime = sessionViewModel.getLastPerformance(exerciseId, sessionId)
    }

    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically) {
                Text(exerciseName, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleSmall,
                    modifier = Modifier.weight(1f))
                Row {
                    IconButton(onClick = { onSuggestAlternative(sets.first()) }, modifier = Modifier.size(36.dp)) {
                        Icon(Icons.Default.SwapHoriz, "Suggest Alternative",
                            modifier = Modifier.size(18.dp), tint = MaterialTheme.colorScheme.primary)
                    }
                    TextButton(onClick = onAddSet, contentPadding = PaddingValues(horizontal = 8.dp)) {
                        Text("+ Set", style = MaterialTheme.typography.labelMedium)
                    }
                }
            }

            lastTime?.let { text ->
                Text("Last time: $text", style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(4.dp))
            }

            suggestion?.let { s ->
                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f),
                    shape = MaterialTheme.shapes.small
                ) {
                    Row(modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Lightbulb, null, modifier = Modifier.size(14.dp),
                            tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(6.dp))
                        val weightPart = if (s.weight > 0f) "${s.weight}lbs × " else ""
                        Text("Suggested: $weightPart${s.reps} reps — ${s.note}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer)
                    }
                }
                Spacer(Modifier.height(6.dp))
            }

            Row(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                Text("Set", modifier = Modifier.width(30.dp), style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text("lbs", modifier = Modifier.weight(1f), style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text("Reps", modifier = Modifier.weight(1.7f), style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.width(68.dp))
            }

            sets.forEach { set ->
                SetRow(set = set, onUpdate = { updated ->
                    onSetUpdate(updated)
                    if (updated.isCompleted && !set.isCompleted) onSetCompleted()
                }, onDelete = { onDeleteSet(set) })
            }
        }
    }
}

@Composable
private fun RestTimerCard(
    secondsLeft: Int, running: Boolean, defaultSeconds: Int,
    onDefaultChange: (Int) -> Unit, onToggle: () -> Unit, onClose: () -> Unit, onAdjust: (Int) -> Unit
) {
    var showSettings by remember { mutableStateOf(false) }
    val done = secondsLeft == 0 && !running

    Card(
        colors = CardDefaults.cardColors(
            containerColor = when {
                done -> MaterialTheme.colorScheme.primaryContainer
                secondsLeft <= 5 -> MaterialTheme.colorScheme.errorContainer
                else -> MaterialTheme.colorScheme.surfaceVariant
            }
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 6.dp)
    ) {
        Row(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween) {
            Column {
                Text(if (done) "Rest Complete!" else "Rest Timer",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(if (done) "Ready!" else "${secondsLeft}s",
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                if (!done) {
                    OutlinedButton(onClick = { onAdjust(-15) },
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                        modifier = Modifier.height(32.dp)) { Text("-15s", style = MaterialTheme.typography.labelSmall) }
                    OutlinedButton(onClick = { onAdjust(15) },
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                        modifier = Modifier.height(32.dp)) { Text("+15s", style = MaterialTheme.typography.labelSmall) }
                }
                IconButton(onClick = { showSettings = !showSettings }, modifier = Modifier.size(32.dp)) {
                    Icon(Icons.Default.Settings, "Settings", modifier = Modifier.size(16.dp))
                }
                Button(onClick = onToggle,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                    modifier = Modifier.height(32.dp)) {
                    Text(if (running) "STOP" else "START", style = MaterialTheme.typography.labelMedium)
                }
                IconButton(onClick = onClose, modifier = Modifier.size(32.dp)) {
                    Icon(Icons.Default.Close, "Close timer", modifier = Modifier.size(16.dp))
                }
            }
        }
        if (secondsLeft > 0) {
            LinearProgressIndicator(
                progress = { (secondsLeft.toFloat() / defaultSeconds.coerceAtLeast(1)).coerceIn(0f, 1f) },
                modifier = Modifier.fillMaxWidth(),
                color = if (secondsLeft <= 5) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
            )
        }
        if (showSettings) {
            var defText by remember { mutableStateOf(defaultSeconds.toString()) }
            Row(modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp).fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Default rest:", style = MaterialTheme.typography.labelMedium, modifier = Modifier.weight(1f))
                OutlinedTextField(value = defText, onValueChange = { defText = it },
                    modifier = Modifier.width(80.dp), singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    textStyle = MaterialTheme.typography.bodyMedium)
                Text("s", style = MaterialTheme.typography.bodyMedium)
                TextButton(onClick = {
                    defText.toIntOrNull()?.let { onDefaultChange(it) }
                    showSettings = false
                }) { Text("Set") }
            }
        }
    }
}

@Composable
private fun SetRow(set: SessionSet, onUpdate: (SessionSet) -> Unit, onDelete: () -> Unit) {
    var weight by remember(set.id) { mutableStateOf(if (set.weight > 0) set.weight.toString() else "") }
    var reps by remember(set.id) { mutableStateOf(if (set.reps > 0) set.reps.toString() else "") }

    Row(modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
        Text("${set.setNumber}", modifier = Modifier.width(30.dp),
            color = if (set.isCompleted) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            fontWeight = if (set.isCompleted) FontWeight.Bold else FontWeight.Normal,
            style = MaterialTheme.typography.bodyMedium)
        OutlinedTextField(value = weight, onValueChange = {
                weight = it
                // Save as you type so nothing is lost if you leave without tapping the stopwatch.
                onUpdate(set.copy(weight = it.toFloatOrNull() ?: 0f, reps = reps.toIntOrNull() ?: 0))
            },
            modifier = Modifier.weight(1f).padding(end = 4.dp),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            placeholder = { Text("0", style = MaterialTheme.typography.bodySmall) },
            singleLine = true, textStyle = MaterialTheme.typography.bodyMedium)
        Row(modifier = Modifier.weight(1.7f).padding(end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = {
                val newReps = ((reps.toIntOrNull() ?: 0) - 1).coerceAtLeast(0)
                reps = if (newReps > 0) newReps.toString() else ""
                onUpdate(set.copy(weight = weight.toFloatOrNull() ?: set.weight, reps = newReps))
            }, modifier = Modifier.size(28.dp)) {
                Icon(Icons.Default.Remove, "Minus 1 rep", modifier = Modifier.size(16.dp),
                    tint = MaterialTheme.colorScheme.primary)
            }
            OutlinedTextField(value = reps, onValueChange = {
                    reps = it
                    onUpdate(set.copy(weight = weight.toFloatOrNull() ?: 0f, reps = it.toIntOrNull() ?: 0))
                },
                modifier = Modifier.weight(1f),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                placeholder = { Text("0", style = MaterialTheme.typography.bodySmall) },
                singleLine = true, textStyle = MaterialTheme.typography.bodyMedium)
            IconButton(onClick = {
                val newReps = (reps.toIntOrNull() ?: 0) + 1
                reps = newReps.toString()
                onUpdate(set.copy(weight = weight.toFloatOrNull() ?: set.weight, reps = newReps))
            }, modifier = Modifier.size(28.dp)) {
                Icon(Icons.Default.Add, "Plus 1 rep", modifier = Modifier.size(16.dp),
                    tint = MaterialTheme.colorScheme.primary)
            }
        }
        IconButton(onClick = {
            onUpdate(set.copy(
                weight = weight.toFloatOrNull() ?: set.weight,
                reps = reps.toIntOrNull() ?: set.reps,
                isCompleted = !set.isCompleted
            ))
        }, modifier = Modifier.size(36.dp)) {
            Icon(
                if (set.isCompleted) Icons.Filled.Timer else Icons.Outlined.Timer,
                contentDescription = if (set.isCompleted) "Set done" else "Mark set done",
                tint = if (set.isCompleted) MaterialTheme.colorScheme.primary
                       else MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        IconButton(onClick = onDelete, modifier = Modifier.size(32.dp)) {
            Icon(Icons.Default.Close, "Delete", modifier = Modifier.size(16.dp),
                tint = MaterialTheme.colorScheme.error)
        }
    }
}
