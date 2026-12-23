package io.github.starfly7.clearrecorder.ui

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.starfly7.clearrecorder.audio.PlayerController
import io.github.starfly7.clearrecorder.audio.RecorderEngine
import io.github.starfly7.clearrecorder.audio.RecorderStatus
import io.github.starfly7.clearrecorder.data.Prefs
import io.github.starfly7.clearrecorder.data.RecordingsStore
import io.github.starfly7.clearrecorder.service.RecorderService

/** A microphone the user is being asked about, from MainActivity. */
data class MicPrompt(val key: String, val displayName: String)

@Composable
fun MainScreen(
    prefs: Prefs,
    onOpenRecordings: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenHelp: () -> Unit,
    onOpenAbout: () -> Unit,
    requestPermissionOnStart: Boolean
) {
    val context = LocalContext.current
    val store = remember { RecordingsStore(context) }
    val recorder by RecorderEngine.state.collectAsStateWithLifecycle()
    val player by PlayerController.state.collectAsStateWithLifecycle()

    var cloudMenuOpen by remember { mutableStateOf(false) }
    var cloudDialog by remember { mutableStateOf<String?>(null) }
    var savedMessage by remember { mutableStateOf<String?>(null) }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) startRecording(context)
    }

    fun recordTapped() {
        if (RecorderEngine.hasPermission(context)) {
            startRecording(context)
        } else {
            permissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    LaunchedEffect(requestPermissionOnStart) {
        if (requestPermissionOnStart && !RecorderEngine.hasPermission(context)) {
            permissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    val statusWord = when {
        recorder.status == RecorderStatus.RECORDING -> "Recording"
        recorder.status == RecorderStatus.PAUSED -> "Paused"
        player.isPlaying -> "Playing"
        else -> "Ready"
    }
    val busy = recorder.status != RecorderStatus.READY
    val buttonHeight = if (prefs.largeButtons) 76.dp else 58.dp
    val buttonTextSize = if (prefs.largeButtons) 19.sp else 16.sp

    @Composable
    fun RowButton(
        label: String,
        enabled: Boolean,
        modifier: Modifier = Modifier,
        onClick: () -> Unit
    ) {
        Button(
            onClick = onClick,
            enabled = enabled,
            modifier = modifier.height(buttonHeight)
        ) {
            Text(label, fontSize = buttonTextSize)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Status word, announced to screen readers when it changes.
        Text(
            text = statusWord,
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Bold,
            modifier = if (prefs.announcements) {
                Modifier.semantics { liveRegion = LiveRegionMode.Polite }
            } else {
                Modifier
            }
        )

        // Big timer.
        Text(
            text = formatElapsed(recorder.elapsedMs),
            fontSize = 56.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.semantics {
                contentDescription = "Elapsed time ${formatElapsed(recorder.elapsedMs)}"
            }
        )

        // What is being recorded, and with which microphone.
        Text(
            text = "${recorder.formatLabel.ifEmpty { RecorderEngine.formatLabel(context) }} • ${recorder.micLabel}",
            style = MaterialTheme.typography.bodyMedium
        )

        // Level meter while recording.
        if (busy) {
            LinearProgressIndicator(
                progress = { recorder.amplitude },
                modifier = Modifier
                    .fillMaxWidth()
                    .semantics { contentDescription = "Recording level" }
            )
        }

        if (recorder.hasPendingTake && !busy) {
            Text(
                text = "Unsaved take ready. Tap Save to keep it on this device.",
                style = MaterialTheme.typography.bodyLarge
            )
        }

        recorder.error?.let { error ->
            Text(
                text = error,
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodyMedium
            )
        }

        Spacer(Modifier.height(4.dp))

        // Row 1: Record, Pause, Stop.
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            RowButton(
                label = "Record",
                enabled = !busy,
                modifier = Modifier.weight(1f)
            ) { recordTapped() }
            RowButton(
                label = if (recorder.status == RecorderStatus.PAUSED) "Resume" else "Pause",
                enabled = busy,
                modifier = Modifier.weight(1f)
            ) {
                if (recorder.status == RecorderStatus.PAUSED) {
                    RecorderEngine.resume(context)
                } else {
                    RecorderEngine.pause(context)
                }
            }
            RowButton(
                label = "Stop",
                enabled = busy,
                modifier = Modifier.weight(1f)
            ) {
                RecorderEngine.stop(context)
                RecorderService.stop(context)
            }
        }

        // Row 2: Play Last, Recordings, Save, Cloud Drive.
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            RowButton(
                label = "Play Last",
                enabled = !busy,
                modifier = Modifier.weight(1f)
            ) {
                val pending = store.existingPendingFile(prefs)
                val last = pending ?: store.mostRecent()?.file
                if (last != null) PlayerController.toggle(last)
            }
            RowButton(
                label = "Recordings",
                enabled = true,
                modifier = Modifier.weight(1f)
            ) { onOpenRecordings() }
            RowButton(
                label = "Save",
                enabled = recorder.hasPendingTake && !busy,
                modifier = Modifier.weight(1f)
            ) {
                val saved = store.savePendingTake(prefs)
                RecorderEngine.refreshPending(context)
                savedMessage = if (saved != null) {
                    "Saved as ${saved.name}"
                } else {
                    "There is no take to save."
                }
            }
            Box(modifier = Modifier.weight(1f)) {
                RowButton(
                    label = "Cloud Drive",
                    enabled = true,
                    modifier = Modifier.fillMaxWidth()
                ) { cloudMenuOpen = true }
                DropdownMenu(
                    expanded = cloudMenuOpen,
                    onDismissRequest = { cloudMenuOpen = false }
                ) {
                    val services = listOf(
                        "gdrive" to "Google Drive",
                        "onedrive" to "OneDrive",
                        "dropbox" to "Dropbox",
                        "webdav" to "WebDAV / Custom Server"
                    )
                    services.forEach { (_, label) ->
                        DropdownMenuItem(
                            text = { Text(label) },
                            onClick = {
                                cloudMenuOpen = false
                                val hasAny = recorder.hasPendingTake ||
                                    store.mostRecent() != null
                                cloudDialog = if (!hasAny) {
                                    "There are no recordings yet. Record something " +
                                        "first, then send it to $label."
                                } else {
                                    "$label is not connected yet. Cloud accounts " +
                                        "cannot be connected in this version, so " +
                                        "nothing was sent."
                                }
                            }
                        )
                    }
                }
            }
        }

        // Row 3: Settings, Help, About.
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            RowButton(
                label = "Settings",
                enabled = true,
                modifier = Modifier.weight(1f)
            ) { onOpenSettings() }
            RowButton(
                label = "Help",
                enabled = true,
                modifier = Modifier.weight(1f)
            ) { onOpenHelp() }
            RowButton(
                label = "About",
                enabled = true,
                modifier = Modifier.weight(1f)
            ) { onOpenAbout() }
        }

        val playingPath = player.currentPath
        if (playingPath != null) {
            Text(
                text = "Playing: ${playingPath.substringAfterLast('/')} " +
                    "(${formatElapsed(player.positionMs)} of ${formatElapsed(player.durationMs)})",
                style = MaterialTheme.typography.bodyMedium
            )
        }
    }

    cloudDialog?.let { message ->
        AlertDialog(
            onDismissRequest = { cloudDialog = null },
            title = { Text("Cloud Drive") },
            text = { Text(message) },
            confirmButton = {
                TextButton(onClick = { cloudDialog = null }) { Text("OK") }
            }
        )
    }

    savedMessage?.let { message ->
        AlertDialog(
            onDismissRequest = { savedMessage = null },
            title = { Text("Save") },
            text = { Text(message) },
            confirmButton = {
                TextButton(onClick = { savedMessage = null }) { Text("OK") }
            }
        )
    }
}

private fun startRecording(context: android.content.Context) {
    if (RecorderEngine.start(context)) {
        RecorderService.promote(context)
    }
}
