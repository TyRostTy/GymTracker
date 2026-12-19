package com.gymtracker.ui.workout

import android.content.Context
import androidx.compose.foundation.clickable
import androidx.compose.ui.platform.LocalContext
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
import com.gymtracker.data.templates.RoutineTemplate
import com.gymtracker.data.templates.RoutineTemplates

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RoutineTemplatesScreen(
    viewModel: WorkoutViewModel,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("routine_templates", Context.MODE_PRIVATE) }
    var hiddenIds by remember { mutableStateOf(prefs.getStringSet("hidden_ids", emptySet()) ?: emptySet()) }
    var showHidden by remember { mutableStateOf(false) }
    var added by remember { mutableStateOf<Pair<String, Int>?>(null) }

    fun setHidden(id: String, hide: Boolean) {
        val updated = if (hide) hiddenIds + id else hiddenIds - id
        hiddenIds = updated
        prefs.edit().putStringSet("hidden_ids", updated.toSet()).apply()
        if (updated.isEmpty()) showHidden = false
    }

    val visibleTemplates = RoutineTemplates.all.filter { showHidden || it.id !in hiddenIds }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Routine Templates", fontWeight = FontWeight.Bold) },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.Default.ArrowBack, "Back") } },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background)
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Text("Tap Add to copy a routine into your plans. Everything stays editable afterwards.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            items(visibleTemplates, key = { it.id }) { template ->
                TemplateCard(
                    template = template,
                    isHidden = template.id in hiddenIds,
                    onToggleHidden = { setHidden(template.id, template.id !in hiddenIds) },
                    onAdd = {
                        viewModel.addRoutineTemplate(template) { count -> added = template.title to count }
                    }
                )
            }
            if (hiddenIds.isNotEmpty()) {
                item {
                    TextButton(onClick = { showHidden = !showHidden }, modifier = Modifier.fillMaxWidth()) {
                        Text(if (showHidden) "Hide hidden templates again"
                             else "Show ${hiddenIds.size} hidden ${if (hiddenIds.size == 1) "template" else "templates"}")
                    }
                }
            }
            item { Spacer(Modifier.height(24.dp)) }
        }
    }

    added?.let { (title, count) ->
        AlertDialog(
            onDismissRequest = { added = null },
            title = { Text("Added to your plans") },
            text = {
                Text("$title was added as $count ${if (count == 1) "plan" else "plans"}. " +
                    "Open it from the Plans tab to change exercises, sets, reps or rest.")
            },
            confirmButton = { Button(onClick = { added = null; onBack() }) { Text("View Plans") } },
            dismissButton = { TextButton(onClick = { added = null }) { Text("Stay Here") } }
        )
    }
}

@Composable
private fun TemplateCard(
    template: RoutineTemplate,
    isHidden: Boolean,
    onToggleHidden: () -> Unit,
    onAdd: () -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.Top) {
                Text(template.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f))
                IconButton(onClick = onToggleHidden, modifier = Modifier.size(32.dp)) {
                    Icon(
                        if (isHidden) Icons.Default.Visibility else Icons.Default.VisibilityOff,
                        contentDescription = if (isHidden) "Unhide template" else "Hide template",
                        modifier = Modifier.size(20.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            if (isHidden) {
                Text("Hidden", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.error)
            }
            Spacer(Modifier.height(4.dp))
            Text("${template.level}  •  ${template.daysPerWeek}x per week",
                style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
            Text("Equipment: ${template.equipment}", style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(8.dp))
            Text(template.summary, style = MaterialTheme.typography.bodyMedium)
            Spacer(Modifier.height(4.dp))
            Text("Source: ${template.source}", style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)

            Row(
                modifier = Modifier.fillMaxWidth().clickable { expanded = !expanded }.padding(vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore, null,
                    modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(4.dp))
                Text(if (expanded) "Hide exercises" else "Preview exercises",
                    style = MaterialTheme.typography.labelMedium)
            }
            if (expanded) {
                template.workouts.forEach { workout ->
                    Text(workout.name, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelLarge,
                        modifier = Modifier.padding(top = 4.dp))
                    workout.exercises.forEach { ex ->
                        Text("• ${ex.name}  ${ex.sets} x ${ex.reps}", style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.padding(start = 8.dp, top = 2.dp))
                    }
                }
                Spacer(Modifier.height(8.dp))
            }

            Button(onClick = onAdd, modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.Default.Add, null)
                Spacer(Modifier.width(8.dp))
                Text(if (template.workouts.size > 1) "Add ${template.workouts.size} plans" else "Add to my plans")
            }
        }
    }
}
