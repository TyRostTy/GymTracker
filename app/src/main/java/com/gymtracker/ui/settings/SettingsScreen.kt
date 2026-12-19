package com.gymtracker.ui.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.gymtracker.data.model.UserProfile
import com.gymtracker.data.repository.UserRepository
import kotlinx.coroutines.launch

class SettingsViewModel(private val repo: UserRepository) : ViewModel() {
    val profile = repo.profile

    fun save(profile: UserProfile) = viewModelScope.launch { repo.save(profile) }

    companion object {
        fun factory(repo: UserRepository) = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>) = SettingsViewModel(repo) as T
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    viewModel: SettingsViewModel,
    onNavigateToEquipment: () -> Unit,
    onNavigateToPreferences: () -> Unit,
    onBack: () -> Unit = {}
) {
    val profile by viewModel.profile.collectAsStateWithLifecycle(initialValue = null)
    var showEditProfile by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Settings", fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.Default.ArrowBack, "Back") }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background)
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState())
        ) {
            // Profile section
            SectionHeader("Profile")
            SettingsItem(
                icon = Icons.Default.Person,
                title = profile?.name?.ifBlank { "Set your name" } ?: "Set your name",
                subtitle = "Name displayed on home screen",
                onClick = { showEditProfile = true }
            )
            SettingsItem(
                icon = Icons.Default.MonitorWeight,
                title = "Weight Unit: ${profile?.weightUnit ?: "lbs"}",
                subtitle = "Tap to change between lbs and kg",
                onClick = {
                    profile?.let { p ->
                        viewModel.save(p.copy(weightUnit = if (p.weightUnit == "lbs") "kg" else "lbs"))
                    }
                }
            )

            HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp), color = MaterialTheme.colorScheme.surfaceVariant)
            SectionHeader("Gym Setup")
            SettingsItem(
                icon = Icons.Default.FitnessCenter,
                title = "My Equipment",
                subtitle = "Manage your home gym equipment",
                onClick = onNavigateToEquipment,
                showChevron = true
            )

            HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp), color = MaterialTheme.colorScheme.surfaceVariant)
            SectionHeader("Workout Preferences")
            SettingsItem(
                icon = Icons.Default.Timer,
                title = "Default Rest Time: ${profile?.preferredRestSeconds ?: 90}s",
                subtitle = "Rest timer default between sets",
                onClick = onNavigateToPreferences,
                showChevron = true
            )
            if ((profile?.preferenceNotes?.isNotBlank()) == true) {
                SettingsItem(
                    icon = Icons.Default.Notes,
                    title = "Workout Notes",
                    subtitle = profile!!.preferenceNotes,
                    onClick = onNavigateToPreferences,
                    showChevron = true
                )
            } else {
                SettingsItem(
                    icon = Icons.Default.Notes,
                    title = "Preferences & Notes",
                    subtitle = "Set workout preferences and notes",
                    onClick = onNavigateToPreferences,
                    showChevron = true
                )
            }

            HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp), color = MaterialTheme.colorScheme.surfaceVariant)
            SectionHeader("About")
            UpdateSection()

            Spacer(Modifier.height(16.dp))
            // App info
            Column(modifier = Modifier.padding(16.dp)) {
                Text("GymTracker", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text("Personal fitness tracker for your home gym", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }

    if (showEditProfile) {
        EditProfileDialog(
            currentName = profile?.name ?: "",
            onDismiss = { showEditProfile = false },
            onSave = { name ->
                profile?.let { viewModel.save(it.copy(name = name)) }
                showEditProfile = false
            }
        )
    }
}

@Composable
private fun SectionHeader(title: String) {
    Text(
        title,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
    )
}

@Composable
private fun SettingsItem(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    showChevron: Boolean = false
) {
    ListItem(
        leadingContent = { Icon(icon, null, tint = MaterialTheme.colorScheme.primary) },
        headlineContent = { Text(title, fontWeight = FontWeight.Medium) },
        supportingContent = { Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) },
        trailingContent = if (showChevron) ({ Icon(Icons.Default.ChevronRight, null) }) else null,
        modifier = Modifier.clickable(onClick = onClick)
    )
}

@Composable
private fun EditProfileDialog(currentName: String, onDismiss: () -> Unit, onSave: (String) -> Unit) {
    var name by remember { mutableStateOf(currentName) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Your Name") },
        text = {
            OutlinedTextField(value = name, onValueChange = { name = it },
                label = { Text("Name") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
        },
        confirmButton = { Button(onClick = { onSave(name.trim()) }) { Text("Save") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PreferencesScreen(viewModel: SettingsViewModel, onBack: () -> Unit) {
    val profile by viewModel.profile.collectAsStateWithLifecycle(initialValue = null)
    var restTime by remember(profile) { mutableStateOf(profile?.preferredRestSeconds?.toString() ?: "90") }
    var notes by remember(profile) { mutableStateOf(profile?.preferenceNotes ?: "") }
    var saved by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Workout Preferences", fontWeight = FontWeight.Bold) },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.Default.ArrowBack, "Back") } },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background)
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier.fillMaxSize().padding(padding).padding(16.dp).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Text("Rest Timer Default", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            Text("Default rest time shown between sets (you can always adjust per exercise in your plan).", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("60", "90", "120", "180", "240").forEach { t ->
                    FilterChip(selected = restTime == t, onClick = { restTime = t }, label = { Text("${t}s") })
                }
            }
            OutlinedTextField(
                value = restTime,
                onValueChange = { restTime = it },
                label = { Text("Custom (seconds)") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.fillMaxWidth(),
                singleLine = true
            )

            HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant)
            Text("Workout Notes & Preferences", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            Text("Note your workout preferences, focus areas, limitations, or anything else.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            OutlinedTextField(
                value = notes,
                onValueChange = { notes = it; saved = false },
                label = { Text("Notes") },
                placeholder = { Text("e.g. Focus on compound movements, avoid overhead press due to shoulder issue...") },
                modifier = Modifier.fillMaxWidth(),
                minLines = 5
            )

            Button(
                onClick = {
                    profile?.let { viewModel.save(it.copy(preferredRestSeconds = restTime.toIntOrNull() ?: 90, preferenceNotes = notes)) }
                    saved = true
                },
                modifier = Modifier.fillMaxWidth()
            ) { Text("Save Preferences") }

            if (saved) {
                Text("Saved!", color = MaterialTheme.colorScheme.primary, modifier = Modifier.align(Alignment.CenterHorizontally))
            }
        }
    }
}
