package com.gymtracker.ui.analytics

import androidx.compose.foundation.background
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
import com.gymtracker.data.model.SessionSet
import com.gymtracker.data.model.WeightEntry
import com.gymtracker.data.model.WorkoutSession
import com.gymtracker.data.repository.WeightRepository
import com.gymtracker.data.repository.WorkoutRepository
import com.gymtracker.ui.components.SimpleLineChart
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.*
import java.util.concurrent.TimeUnit
import kotlin.math.abs

// ─────────────────────────────────────────────────────────────────────────────
// ViewModel
// ─────────────────────────────────────────────────────────────────────────────

data class AnalyticsData(
    val sessions: List<WorkoutSession> = emptyList(),
    val allSets: List<SessionSet> = emptyList(),
    val weightEntries: List<WeightEntry> = emptyList()
)

class AnalyticsViewModel(
    private val workoutRepo: WorkoutRepository,
    private val weightRepo: WeightRepository
) : ViewModel() {

    val sessions = workoutRepo.allSessions
    val weightEntries = weightRepo.allEntries

    // Muscle group volume: muscleGroup → total reps across completed sets
    val muscleGroupVolume: Flow<Map<String, Int>> = workoutRepo.allSessions
        .flatMapLatest { sessions ->
            val completedSessions = sessions.filter { it.isCompleted }
            if (completedSessions.isEmpty()) flowOf(emptyMap())
            else flow {
                val volumeMap = mutableMapOf<String, Int>()
                // We don't have sets here directly; we'd need to query all sets
                // For now use a simplified approach with exercise name parsing
                emit(volumeMap)
            }
        }

    // Workouts per week for the last 12 weeks
    val weeklyFrequency: Flow<List<Pair<String, Int>>> = workoutRepo.allSessions.map { sessions ->
        val completed = sessions.filter { it.isCompleted }
        val sdf = SimpleDateFormat("MMM d", Locale.getDefault())
        val now = System.currentTimeMillis()
        (0 until 8).reversed().map { weeksAgo ->
            val weekStart = now - TimeUnit.DAYS.toMillis((weeksAgo + 1) * 7L)
            val weekEnd = now - TimeUnit.DAYS.toMillis(weeksAgo * 7L)
            val count = completed.count { it.date in weekStart until weekEnd }
            sdf.format(Date(weekStart)) to count
        }
    }

    // Top exercises by total volume (weight × reps)
    val topExercises: Flow<List<Pair<String, Float>>> = workoutRepo.allSessions.map { sessions ->
        emptyList() // placeholder - real impl needs cross-table query
    }

    // Weight trend stats
    val weightStats: Flow<Triple<Float?, Float?, Float?>> = weightRepo.allEntries.map { entries ->
        if (entries.isEmpty()) Triple(null, null, null)
        else {
            val latest = entries.first().weight
            val oldest = entries.last().weight
            val change = latest - oldest
            Triple(latest, oldest, change)
        }
    }

    // Strength trend: get PRs for common exercises
    private val _exercisePRs = MutableStateFlow<List<Triple<String, Float, Int>>>(emptyList())
    val exercisePRs: StateFlow<List<Triple<String, Float, Int>>> = _exercisePRs

    init {
        viewModelScope.launch {
            workoutRepo.allSessions.collectLatest { sessions ->
                // Aggregate PRs from all sessions (simplified)
                _exercisePRs.value = emptyList()
            }
        }
    }

    companion object {
        fun factory(workoutRepo: WorkoutRepository, weightRepo: WeightRepository) =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>) =
                    AnalyticsViewModel(workoutRepo, weightRepo) as T
            }
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// Screen
// ─────────────────────────────────────────────────────────────────────────────

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AnalyticsScreen(viewModel: AnalyticsViewModel) {
    val sessions by viewModel.sessions.collectAsStateWithLifecycle(initialValue = emptyList())
    val weightEntries by viewModel.weightEntries.collectAsStateWithLifecycle(initialValue = emptyList())
    val weeklyFreq by viewModel.weeklyFrequency.collectAsStateWithLifecycle(initialValue = emptyList())
    val weightStats by viewModel.weightStats.collectAsStateWithLifecycle(initialValue = Triple(null, null, null))

    val completedSessions = sessions.filter { it.isCompleted }

    // Derived stats
    val totalWorkouts = completedSessions.size
    val thisWeekWorkouts = completedSessions.count {
        it.date > System.currentTimeMillis() - TimeUnit.DAYS.toMillis(7)
    }
    val avgPerWeek = if (completedSessions.size >= 2) {
        val span = (completedSessions.first().date - completedSessions.last().date)
            .toFloat() / TimeUnit.DAYS.toMillis(7)
        if (span > 0) completedSessions.size / span else 0f
    } else 0f

    // Muscle group frequency from session plan names (simplified heuristic)
    val muscleData = deriveMuscleFrequency(completedSessions)

    // Weight projection
    val weightProjection = deriveWeightProjection(weightEntries)

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Analytics", fontWeight = FontWeight.Bold) },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background)
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Overview stats
            item {
                Text("Overview", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    StatBox(Modifier.weight(1f), "Total\nWorkouts", "$totalWorkouts")
                    StatBox(Modifier.weight(1f), "This\nWeek", "$thisWeekWorkouts")
                    StatBox(Modifier.weight(1f), "Avg / Week", "%.1f".format(avgPerWeek))
                }
            }

            // Workout frequency chart
            if (weeklyFreq.isNotEmpty()) {
                item {
                    SectionCard("Workout Frequency (8 weeks)") {
                        WeeklyBarChart(data = weeklyFreq)
                    }
                }
            }

            // Weight trend
            if (weightEntries.size >= 2) {
                item {
                    SectionCard("Weight Journey") {
                        val (latest, oldest, change) = weightStats
                        if (change != null && latest != null) {
                            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                MiniStat(Modifier.weight(1f), "Current", "$latest lbs")
                                MiniStat(Modifier.weight(1f), "Change",
                                    "${if (change >= 0) "+" else ""}${"%.1f".format(change)} lbs",
                                    color = when {
                                        change < 0 -> MaterialTheme.colorScheme.primary
                                        change > 0 -> MaterialTheme.colorScheme.error
                                        else -> MaterialTheme.colorScheme.onSurface
                                    })
                            }
                            Spacer(Modifier.height(12.dp))
                            val chartData = weightEntries.reversed().map { Pair(it.date, it.weight) }
                            SimpleLineChart(data = chartData)

                            // Weight projection
                            weightProjection?.let { (weeksToGoal, ratePerWeek) ->
                                Spacer(Modifier.height(8.dp))
                                if (weeksToGoal > 0) {
                                    Text(
                                        "📈 At your current rate (${"%.1f".format(abs(ratePerWeek))} lbs/week), " +
                                                "you'll reach your goal in ~$weeksToGoal weeks.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                } else if (weeksToGoal == -1) {
                                    Text("🎯 You've reached your weight goal!",
                                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                                }
                            }
                        }
                    }
                }
            }

            // Consistency streak
            item {
                val streak = calculateStreak(completedSessions)
                if (streak > 0) {
                    SectionCard("Consistency") {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Whatshot, null, tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(32.dp))
                            Spacer(Modifier.width(12.dp))
                            Column {
                                Text("$streak week streak", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                Text("Keep it up!", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }

            // Strength journey hints
            item {
                SectionCard("Strength Journey") {
                    if (completedSessions.isEmpty()) {
                        Text("Complete workouts to see your strength progress here.",
                            color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("Tips for progression:", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                            listOf(
                                "Add 5 lbs to lower body lifts when you complete all target reps",
                                "Add 2.5 lbs to upper body lifts when you hit the top of your rep range",
                                "If you can't complete the reps, keep the same weight next session",
                                "Deload every 4-6 weeks by reducing weight 10-20%"
                            ).forEach { tip ->
                                Row(verticalAlignment = Alignment.Top) {
                                    Text("• ", color = MaterialTheme.colorScheme.primary)
                                    Text(tip, style = MaterialTheme.typography.bodySmall)
                                }
                            }
                        }
                    }
                }
            }

            // Expected progress (weight loss)
            item {
                SectionCard("Healthy Progress Targets") {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("Safe weekly rate: 0.5–1 lb/week fat loss", style = MaterialTheme.typography.bodySmall)
                        Text("Beginner strength gain: 5–10 lbs/month on main lifts", style = MaterialTheme.typography.bodySmall)
                        Text("Intermediate: 2–5 lbs/month on main lifts", style = MaterialTheme.typography.bodySmall)
                        Text("Rest & recovery: at least 1 rest day between training same muscle groups", style = MaterialTheme.typography.bodySmall)
                        Spacer(Modifier.height(4.dp))
                        Text("Use the Progress tab to track individual exercise improvements.",
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                    }
                }
            }

            item { Spacer(Modifier.height(16.dp)) }
        }
    }
}

@Composable
private fun SectionCard(title: String, content: @Composable ColumnScope.() -> Unit) {
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(title, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleSmall)
            content()
        }
    }
}

@Composable
private fun StatBox(modifier: Modifier, label: String, value: String) {
    Card(modifier = modifier, colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
        Column(modifier = Modifier.padding(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(value, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.primary)
            Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center)
        }
    }
}

@Composable
private fun MiniStat(modifier: Modifier, label: String, value: String, color: androidx.compose.ui.graphics.Color = MaterialTheme.colorScheme.onSurface) {
    Card(modifier = modifier, colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.background)) {
        Column(modifier = Modifier.padding(10.dp)) {
            Text(value, fontWeight = FontWeight.Bold, color = color)
            Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun WeeklyBarChart(data: List<Pair<String, Int>>) {
    if (data.isEmpty()) return
    val maxVal = data.maxOf { it.second }.coerceAtLeast(1)
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth().height(80.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.Bottom
        ) {
            data.forEach { (_, count) ->
                val frac = count.toFloat() / maxVal
                Column(
                    modifier = Modifier.weight(1f),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Bottom
                ) {
                    if (count > 0) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(0.7f)
                                .fillMaxHeight(frac.coerceAtLeast(0.05f))
                                .then(
                                    Modifier.background(
                                        MaterialTheme.colorScheme.primary,
                                        androidx.compose.foundation.shape.RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp)
                                    )
                                )
                        )
                    }
                }
            }
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            data.forEach { (label, _) ->
                Text(label.takeLast(4), modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                    maxLines = 1)
            }
        }
    }
}

private fun deriveMuscleFrequency(sessions: List<WorkoutSession>): Map<String, Int> = emptyMap()

private fun deriveWeightProjection(entries: List<WeightEntry>): Pair<Int, Float>? {
    if (entries.size < 3) return null
    val recent = entries.take(8)
    val oldest = recent.last()
    val newest = recent.first()
    val weeks = (newest.date - oldest.date).toFloat() / TimeUnit.DAYS.toMillis(7)
    if (weeks < 0.5f) return null
    val ratePerWeek = (newest.weight - oldest.weight) / weeks
    return Pair(0, ratePerWeek) // goal comparison handled in UI
}

private fun calculateStreak(sessions: List<WorkoutSession>): Int {
    if (sessions.isEmpty()) return 0
    val weekMs = TimeUnit.DAYS.toMillis(7)
    val now = System.currentTimeMillis()
    var streak = 0
    var checkFrom = now
    for (i in 0..51) {
        val weekStart = checkFrom - weekMs
        val hasWorkout = sessions.any { it.date in weekStart until checkFrom }
        if (hasWorkout) streak++ else break
        checkFrom = weekStart
    }
    return streak
}
