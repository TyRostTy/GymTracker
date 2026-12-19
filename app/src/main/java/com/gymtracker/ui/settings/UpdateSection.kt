package com.gymtracker.ui.settings

import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.gymtracker.update.AppUpdater
import kotlinx.coroutines.launch

private sealed class UpdateState {
    object Idle : UpdateState()
    object Checking : UpdateState()
    object UpToDate : UpdateState()
    data class Available(val info: AppUpdater.UpdateInfo) : UpdateState()
    data class Downloading(val progress: Float) : UpdateState()
    data class Ready(val apk: java.io.File) : UpdateState()
    data class Failed(val message: String) : UpdateState()
}

@Composable
fun UpdateSection() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var state by remember { mutableStateOf<UpdateState>(UpdateState.Idle) }
    val installed = remember { AppUpdater.installedVersion(context) }

    Card(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.SystemUpdate, null, tint = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.width(12.dp))
                Column {
                    Text("App Updates", fontWeight = FontWeight.Bold)
                    Text("Installed version $installed", style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }

            when (val s = state) {
                is UpdateState.Idle -> {}
                is UpdateState.Checking -> Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                    Spacer(Modifier.width(8.dp))
                    Text("Checking...", style = MaterialTheme.typography.bodyMedium)
                }
                is UpdateState.UpToDate -> Text("You're on the latest version.",
                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary)
                is UpdateState.Available -> {
                    Text("Version ${s.info.version} is available.", fontWeight = FontWeight.Medium)
                    if (s.info.notes.isNotBlank()) {
                        Text(s.info.notes.take(300), style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                is UpdateState.Downloading -> {
                    Text("Downloading update...", style = MaterialTheme.typography.bodyMedium)
                    if (s.progress >= 0f) LinearProgressIndicator(progress = { s.progress }, modifier = Modifier.fillMaxWidth())
                    else LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                }
                is UpdateState.Ready -> Text("Download complete.", style = MaterialTheme.typography.bodyMedium)
                is UpdateState.Failed -> Text(s.message, style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error)
            }

            when (val s = state) {
                is UpdateState.Available -> Button(
                    onClick = {
                        if (!AppUpdater.canInstall(context)) {
                            // First time only: let the user allow installs, then they tap Update again.
                            AppUpdater.openInstallPermissionSettings(context)
                            return@Button
                        }
                        scope.launch {
                            state = UpdateState.Downloading(0f)
                            try {
                                val apk = AppUpdater.download(context, s.info) { p -> state = UpdateState.Downloading(p) }
                                state = UpdateState.Ready(apk)
                                AppUpdater.install(context, apk)
                            } catch (e: Exception) {
                                state = UpdateState.Failed("Download failed. Check your connection and try again.")
                            }
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                ) { Text("Download & Install ${s.info.version}") }

                is UpdateState.Ready -> Button(
                    onClick = { AppUpdater.install(context, s.apk) },
                    modifier = Modifier.fillMaxWidth()
                ) { Text("Install") }

                is UpdateState.Checking, is UpdateState.Downloading -> {}

                else -> OutlinedButton(
                    onClick = {
                        scope.launch {
                            state = UpdateState.Checking
                            state = when (val r = AppUpdater.check(context)) {
                                is AppUpdater.CheckResult.Available -> UpdateState.Available(r.info)
                                is AppUpdater.CheckResult.UpToDate -> UpdateState.UpToDate
                                is AppUpdater.CheckResult.Error -> UpdateState.Failed(r.message)
                            }
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                ) { Text("Check for updates") }
            }
        }
    }
}
