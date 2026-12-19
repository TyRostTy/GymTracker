package com.gymtracker.ui.equipment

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
import com.gymtracker.data.model.Equipment
import com.gymtracker.data.model.EquipmentCategory
import com.gymtracker.data.repository.EquipmentRepository
import kotlinx.coroutines.launch

class EquipmentViewModel(private val repo: EquipmentRepository) : ViewModel() {
    val allEquipment = repo.allEquipment

    fun add(name: String, category: String, notes: String) = viewModelScope.launch {
        repo.insert(Equipment(name = name, category = category, notes = notes))
    }

    fun delete(equipment: Equipment) = viewModelScope.launch { repo.delete(equipment) }

    companion object {
        fun factory(repo: EquipmentRepository) = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>) = EquipmentViewModel(repo) as T
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EquipmentScreen(viewModel: EquipmentViewModel, onBack: () -> Unit) {
    val equipment by viewModel.allEquipment.collectAsStateWithLifecycle(initialValue = emptyList())
    var showAdd by remember { mutableStateOf(false) }
    var toDelete by remember { mutableStateOf<Equipment?>(null) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("My Equipment", fontWeight = FontWeight.Bold) },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.Default.ArrowBack, "Back") } },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background)
            )
        },
        floatingActionButton = {
            FloatingActionButton(onClick = { showAdd = true }) { Icon(Icons.Default.Add, "Add Equipment") }
        }
    ) { padding ->
        if (equipment.isEmpty()) {
            Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(Icons.Default.FitnessCenter, null, modifier = Modifier.size(64.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.height(16.dp))
                    Text("No equipment added", style = MaterialTheme.typography.titleMedium)
                    Text("Add your home gym equipment", color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        } else {
            // Group by category
            val grouped = equipment.groupBy { it.category }
            LazyColumn(
                modifier = Modifier.fillMaxSize().padding(padding),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                grouped.forEach { (category, items) ->
                    item(key = "header_$category") {
                        Text(category, style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(top = 12.dp, bottom = 4.dp))
                    }
                    items(items, key = { it.id }) { eq ->
                        ListItem(
                            headlineContent = { Text(eq.name, fontWeight = FontWeight.Medium) },
                            supportingContent = if (eq.notes.isNotBlank()) ({ Text(eq.notes) }) else null,
                            trailingContent = {
                                IconButton(onClick = { toDelete = eq }) {
                                    Icon(Icons.Default.Delete, "Delete", modifier = Modifier.size(20.dp), tint = MaterialTheme.colorScheme.error)
                                }
                            }
                        )
                        HorizontalDivider(thickness = 0.5.dp, color = MaterialTheme.colorScheme.surfaceVariant)
                    }
                }
                item { Spacer(Modifier.height(80.dp)) }
            }
        }
    }

    if (showAdd) {
        AddEquipmentDialog(
            onDismiss = { showAdd = false },
            onAdd = { name, cat, notes -> viewModel.add(name, cat, notes); showAdd = false }
        )
    }

    toDelete?.let { eq ->
        AlertDialog(
            onDismissRequest = { toDelete = null },
            title = { Text("Remove Equipment") },
            text = { Text("Remove \"${eq.name}\" from your gym?") },
            confirmButton = {
                TextButton(onClick = { viewModel.delete(eq); toDelete = null },
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)) { Text("Remove") }
            },
            dismissButton = { TextButton(onClick = { toDelete = null }) { Text("Cancel") } }
        )
    }
}

@Composable
private fun AddEquipmentDialog(onDismiss: () -> Unit, onAdd: (String, String, String) -> Unit) {
    var name by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf(EquipmentCategory.DUMBBELL) }
    var notes by remember { mutableStateOf("") }
    var nameError by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add Equipment") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it; nameError = false },
                    label = { Text("Equipment Name *") },
                    isError = nameError,
                    placeholder = { Text("e.g. Adjustable Dumbbells") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )
                Text("Category", style = MaterialTheme.typography.labelMedium)
                androidx.compose.foundation.lazy.LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(EquipmentCategory.all) { cat ->
                        FilterChip(selected = selectedCategory == cat, onClick = { selectedCategory = cat },
                            label = { Text(cat, style = MaterialTheme.typography.bodySmall) })
                    }
                }
                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text("Notes (optional)") },
                    placeholder = { Text("e.g. 5-50 lbs, hex dumbbells") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )
            }
        },
        confirmButton = {
            Button(onClick = {
                if (name.isBlank()) { nameError = true; return@Button }
                onAdd(name.trim(), selectedCategory, notes.trim())
            }) { Text("Add") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}
