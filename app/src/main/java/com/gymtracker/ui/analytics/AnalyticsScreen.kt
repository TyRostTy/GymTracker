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
import com.gymtracker.data.repository.ExerciseRepository
import com.gymtracker.data.repository.WeightRepository
import kotlinx.coroutines.ExperimentalCoroutinesApi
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

data class PersonalRecord(val exerciseName: String, val weight: Float, val reps: Int)

class AnalyticsViewModel(
    private val workoutRepo: WorkoutRepository,
    private val weightRepo: WeightRepository,
    private val exerciseRepo: ExerciseRepository
) : ViewModel() {

    val sessions = workoutRepo.allSessions
    val weightEntries = weightRepo.allEntries

    // Completed sets per muscle group over the last 30 days, most-trained first.
    @OptIn(ExperimentalCoroutinesApi::class)
    val muscleSets: Flow<List<Pair<String, Int>>> = workoutRepo.allSessions
        .flatMapLatest {
            val since = System.currentTimeMillis() - TimeUnit.DAYS.toMillis(30)
            combine(workoutRepo.getCompletedSetsSince(since), exerciseRepo.allExercises) { sets, exercises ->
                val muscles = exercises.associate { it.id to it.muscleGroups }
                val counts = mutableMapOf<String, Int>()
                sets.forEach { set ->
                    muscles[set.exerciseId]?.split(",")?.map { it.trim() }?.filter { it.isNotEmpty() }
                        ?.forEach { m -> counts[m] = (counts[m] ?: 0) + 1 }
                }
                counts.entries.sortedByDescending { it.value }.map { it.key to it.value }
            }
        }

    // Heaviest completed set per exercise (ties go to more reps), top 5 by weight.
    val personalRecords: Flow<List<PersonalRecord>> = workoutRepo.allCompletedSets.map { sets ->
        sets.filter { it.weight > 0f }
            .groupBy { it.exerciseName }
            .map { (name, group) ->
                val best = group.maxWithOrNull(compareBy({ it.weight }, { it.reps }))!!
                PersonalRecord(name, best.weight, best.reps)
            }
            .sortedByDescending { it.weight }
            .take(5)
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

    companion object {
        fun factory(workoutRepo: WorkoutRepository, weightRepo: WeightRepository, exerciseRepo: ExerciseRepository) =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>) =
                    AnalyticsViewModel(workoutRepo, weightRepo, exerciseRepo) as T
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
    val muscleSets by viewModel.muscleSets.collectAsStateWithLifecycle(initialValue = emptyList())
    val personalRecords by viewModel.personalRecords.collectAsStateWithLifecycle(initialValue = emptyList())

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
                        val (latest, _, change) = weightStats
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

            // Sets per muscle group (last 30 days)
            if (muscleSets.isNotEmpty()) {
                item {
                    SectionCard("Sets per Muscle Group (30 days)") {
                        val maxSets = muscleSets.maxOf { it.second }.coerceAtLeast(1)
                        muscleSets.take(10).forEach { (muscle, count) ->
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(muscle, style = MaterialTheme.typography.bodySmall,
                                    modifier = Modifier.width(96.dp), maxLines = 1)
                                Box(modifier = Modifier.weight(1f).height(10.dp)) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth(count.toFloat() / maxSets)
                                            .fillMaxHeight()
                                            .background(
                                                MaterialTheme.colorScheme.primary,
                                                androidx.compose.foundation.shape.RoundedCornerShape(5.dp)
                                            )
                                    )
                                }
                                Text("$count", style = MaterialTheme.typography.labelMedium,
                                    modifier = Modifier.width(36.dp),
                                    textAlign = androidx.compose.ui.text.style.TextAlign.End)
                            }
                        }
                    }
                }
            }

            // Personal records
            if (personalRecords.isNotEmpty()) {
                item {
                    SectionCard("Personal Records") {
                        personalRecords.forEach { pr ->
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text(pr.exerciseName, style = MaterialTheme.typography.bodyMedium,
                                    modifier = Modifier.weight(1f), maxLines = 1)
                                Text("${pr.weight} lbs x ${pr.reps}", fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary,
                                    style = MaterialTheme.typography.bodyMedium)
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
                Text(label, modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                    maxLines = 1)
            }
        }
    }
}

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
