package com.gymtracker.ui.progress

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
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.gymtracker.data.model.Exercise
import com.gymtracker.data.model.SessionSet
import com.gymtracker.data.repository.ExerciseRepository
import com.gymtracker.data.repository.WorkoutRepository
import com.gymtracker.ui.components.SimpleLineChart
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.*

class ProgressViewModel(
    private val workoutRepo: WorkoutRepository,
    private val exerciseRepo: ExerciseRepository
) : ViewModel() {
    val exercises = exerciseRepo.allExercises

    private val _selectedExercise = MutableStateFlow<Exercise?>(null)
    val selectedExercise: StateFlow<Exercise?> = _selectedExercise

    private val _exerciseSets = MutableStateFlow<List<SessionSet>>(emptyList())
    val exerciseSets: StateFlow<List<SessionSet>> = _exerciseSets

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery

    val filteredExercises: Flow<List<Exercise>> = _searchQuery
        .debounce(300)
        .flatMapLatest { q -> if (q.isBlank()) exerciseRepo.allExercises else exerciseRepo.search(q) }

    fun selectExercise(exercise: Exercise) {
        _selectedExercise.value = exercise
        viewModelScope.launch {
            workoutRepo.getSetsForExercise(exercise.id)
                .filter { it.isNotEmpty() }
                .collect { sets -> _exerciseSets.value = sets.filter { it.isCompleted } }
        }
    }

    fun setSearch(q: String) { _searchQuery.value = q }
    fun clearSelection() { _selectedExercise.value = null; _exerciseSets.value = emptyList() }

    companion object {
        fun factory(workoutRepo: WorkoutRepository, exerciseRepo: ExerciseRepository) =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>) =
                    ProgressViewModel(workoutRepo, exerciseRepo) as T
            }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProgressScreen(viewModel: ProgressViewModel) {
    val selectedExercise by viewModel.selectedExercise.collectAsStateWithLifecycle()
    val sets by viewModel.exerciseSets.collectAsStateWithLifecycle()
    val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
    val filteredExercises by viewModel.filteredExercises.collectAsStateWithLifecycle(initialValue = emptyList())

    if (selectedExercise != null) {
        ExerciseProgressDetail(
            exercise = selectedExercise!!,
            sets = sets,
            onBack = { viewModel.clearSelection() }
        )
    } else {
        Scaffold(
            topBar = {
                TopAppBar(
                    title = { Text("Progress", fontWeight = FontWeight.Bold) },
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background)
                )
            }
        ) { padding ->
            Column(modifier = Modifier.fillMaxSize().padding(padding)) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = viewModel::setSearch,
                    modifier = Modifier.fillMaxWidth().padding(16.dp),
                    placeholder = { Text("Search exercises...") },
                    leadingIcon = { Icon(Icons.Default.Search, null) },
                    trailingIcon = if (searchQuery.isNotEmpty()) ({
                        IconButton(onClick = { viewModel.setSearch("") }) { Icon(Icons.Default.Clear, null) }
                    }) else null,
                    singleLine = true
                )
                LazyColumn(contentPadding = PaddingValues(horizontal = 16.dp)) {
                    items(filteredExercises, key = { it.id }) { exercise ->
                        ListItem(
                            headlineContent = { Text(exercise.name, fontWeight = FontWeight.Medium) },
                            supportingContent = { Text("${exercise.equipmentType} • ${exercise.muscleGroups}",
                                style = MaterialTheme.typography.bodySmall) },
                            trailingContent = { Icon(Icons.Default.ChevronRight, null) },
                            modifier = Modifier.clickable { viewModel.selectExercise(exercise) }
                        )
                        HorizontalDivider(thickness = 0.5.dp, color = MaterialTheme.colorScheme.surfaceVariant)
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ExerciseProgressDetail(
    exercise: Exercise,
    sets: List<SessionSet>,
    onBack: () -> Unit
) {
    // Best set (highest weight × reps)
    val pr = sets.maxByOrNull { it.weight * it.reps }
    // Group by date for chart: max weight per session date
    val dateFmt = SimpleDateFormat("MMM d", Locale.getDefault())
    val chartData = sets
        .groupBy {
            val cal = Calendar.getInstance().apply { timeInMillis = it.timestamp }
            cal.set(Calendar.HOUR_OF_DAY, 0); cal.set(Calendar.MINUTE, 0); cal.set(Calendar.SECOND, 0)
            cal.timeInMillis
        }
        .map { (date, dateSets) -> Pair(date, dateSets.maxOf { it.weight }) }
        .sortedBy { it.first }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(exercise.name, fontWeight = FontWeight.Bold) },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.Default.ArrowBack, "Back") } },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background)
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item {
                Text(exercise.muscleGroups, style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }

            if (sets.isEmpty()) {
                item {
                    Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(Icons.Default.BarChart, null, modifier = Modifier.size(48.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                            Spacer(Modifier.height(8.dp))
                            Text("No data yet for this exercise", color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            } else {
                pr?.let { best ->
                    item {
                        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)) {
                            Row(modifier = Modifier.padding(16.dp).fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.EmojiEvents, null, tint = MaterialTheme.colorScheme.primary)
                                Spacer(Modifier.width(12.dp))
                                Column {
                                    Text("Personal Best", style = MaterialTheme.typography.labelMedium)
                                    Text(
                                        if (best.weight > 0) "${best.weight} lbs × ${best.reps} reps"
                                        else "${best.reps} reps",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                    }
                }

                // Stat row
                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Card(modifier = Modifier.weight(1f), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Text("Total Sets", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text("${sets.size}", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            }
                        }
                        Card(modifier = Modifier.weight(1f), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Text("Max Weight", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text("${sets.maxOfOrNull { it.weight } ?: 0} lbs", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            }
                        }
                        Card(modifier = Modifier.weight(1f), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Text("Max Reps", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text("${sets.maxOfOrNull { it.reps } ?: 0}", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }

                if (chartData.size >= 2) {
                    item {
                        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
                            Column(modifier = Modifier.padding(16.dp)) {
                                Text("Max Weight Over Time", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleSmall)
                                Spacer(Modifier.height(8.dp))
                                SimpleLineChart(data = chartData)
                                Spacer(Modifier.height(4.dp))
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text(dateFmt.format(Date(chartData.first().first)), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Text(dateFmt.format(Date(chartData.last().first)), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                    }
                }

                item { Text("Recent Sets", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleSmall) }
                items(sets.take(20)) { set ->
                    ListItem(
                        headlineContent = {
                            Text(if (set.weight > 0) "${set.weight} lbs × ${set.reps} reps" else "${set.reps} reps")
                        },
                        supportingContent = {
                            Text(SimpleDateFormat("MMM d, yyyy", Locale.getDefault()).format(Date(set.timestamp)),
                                style = MaterialTheme.typography.bodySmall)
                        }
                    )
                    HorizontalDivider(thickness = 0.5.dp, color = MaterialTheme.colorScheme.surfaceVariant)
                }
            }
        }
    }
}
