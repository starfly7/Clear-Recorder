package io.github.starfly7.clearrecorder.ui

import android.content.Intent
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.starfly7.clearrecorder.audio.PlayerController
import io.github.starfly7.clearrecorder.data.Prefs
import io.github.starfly7.clearrecorder.data.RecordingItem
import io.github.starfly7.clearrecorder.data.RecordingsStore
import java.io.File

@Composable
fun RecordingsScreen(prefs: Prefs, onBack: () -> Unit) {
    val context = LocalContext.current
    val store = remember { RecordingsStore(context) }
    var recordings by remember { mutableStateOf(store.listRecordings()) }
    var search by remember { mutableStateOf("") }
    var selected by remember { mutableStateOf<Set<String>>(emptySet()) }
    var renameTarget by remember { mutableStateOf<RecordingItem?>(null) }
    var deletePending by remember { mutableStateOf(false) }
    var cloudMessage by remember { mutableStateOf<String?>(null) }

    val player by PlayerController.state.collectAsStateWithLifecycle()

    val visible = recordings.filter {
        search.isBlank() || it.name.contains(search, ignoreCase = true)
    }

    fun refresh() {
        recordings = store.listRecordings()
        selected = selected.intersect(recordings.map { it.file.absolutePath }.toSet())
    }

    fun deleteSelected() {
        recordings.filter { it.file.absolutePath in selected }.forEach {
            if (player.currentPath == it.file.absolutePath) PlayerController.stop()
            it.file.delete()
        }
        selected = emptySet()
        refresh()
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Button(onClick = onBack) { Text("Back") }
            Text(
                text = "Recordings",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold
            )
        }

        OutlinedTextField(
            value = search,
            onValueChange = { search = it },
            label = { Text("Search recordings") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )

        // Playback row for whatever is playing now.
        if (player.currentPath != null) {
            val playingItem = recordings.firstOrNull {
                it.file.absolutePath == player.currentPath
            }
            Text(
                text = "Now playing: ${playingItem?.name ?: "Last take"} — " +
                    "${formatElapsed(player.positionMs)} of ${formatElapsed(player.durationMs)}",
                style = MaterialTheme.typography.bodyMedium
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = {
                        if (player.isPlaying) PlayerController.pause()
                        else PlayerController.resume()
                    },
                    modifier = Modifier.weight(1f)
                ) { Text(if (player.isPlaying) "Pause" else "Play") }
                Button(
                    onClick = { PlayerController.seekBy(-10_000) },
                    modifier = Modifier.weight(1f)
                ) { Text("Back 10 seconds") }
                Button(
                    onClick = { PlayerController.seekBy(10_000) },
                    modifier = Modifier.weight(1f)
                ) { Text("Forward 10 seconds") }
                Button(
                    onClick = { PlayerController.stop() },
                    modifier = Modifier.weight(1f)
                ) { Text("Stop") }
            }
        }

        // Actions for the current selection.
        if (selected.isNotEmpty()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = {
                        recordings.firstOrNull {
                            it.file.absolutePath in selected
                        }?.let { renameTarget = it }
                    },
                    enabled = selected.size == 1,
                    modifier = Modifier.weight(1f)
                ) { Text("Rename") }
                Button(
                    onClick = {
                        val item = recordings.firstOrNull {
                            it.file.absolutePath in selected
                        } ?: return@Button
                        shareRecording(context, item.file)
                    },
                    enabled = selected.size == 1,
                    modifier = Modifier.weight(1f)
                ) { Text("Share") }
                Button(
                    onClick = {
                        cloudMessage = "Cloud accounts are not connected yet, " +
                            "so nothing was sent."
                    },
                    modifier = Modifier.weight(1f)
                ) { Text("Send to Cloud") }
                Button(
                    onClick = {
                        if (prefs.askBeforeDelete) deletePending = true
                        else deleteSelected()
                    },
                    modifier = Modifier.weight(1f)
                ) { Text("Delete") }
            }
        }

        if (visible.isEmpty()) {
            Text(
                text = if (recordings.isEmpty()) {
                    "No recordings yet. Your saved recordings will appear here."
                } else {
                    "No recordings match your search."
                },
                style = MaterialTheme.typography.bodyLarge
            )
        }

        LazyColumn(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            items(visible, key = { it.file.absolutePath }) { item ->
                val path = item.file.absolutePath
                val isCurrent = player.currentPath == path
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { PlayerController.toggle(item.file) }
                        .padding(vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Checkbox(
                        checked = path in selected,
                        onCheckedChange = { checked ->
                            selected = if (checked) selected + path else selected - path
                        }
                    )
                    Column(modifier = Modifier.padding(start = 8.dp)) {
                        Text(
                            text = item.name + if (isCurrent) " (playing)" else "",
                            style = MaterialTheme.typography.bodyLarge,
                            fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Normal
                        )
                        Text(
                            text = "${formatDate(item.modifiedAt)} • " +
                                "${formatDuration(item.durationMs)} • ${formatSize(item.sizeBytes)}",
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                }
            }
        }
    }

    renameTarget?.let { item ->
        var newName by remember(item.file.absolutePath) {
            mutableStateOf(item.name)
        }
        AlertDialog(
            onDismissRequest = { renameTarget = null },
            title = { Text("Rename recording") },
            text = {
                OutlinedTextField(
                    value = newName,
                    onValueChange = { newName = it },
                    label = { Text("Name") },
                    singleLine = true
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val cleaned = newName.trim()
                            .replace(Regex("[\\\\/:*?\"<>|]"), "-")
                        if (cleaned.isNotEmpty()) {
                            val target = File(
                                item.file.parentFile,
                                "$cleaned.${item.file.extension}"
                            )
                            if (!target.exists()) {
                                if (player.currentPath == item.file.absolutePath) {
                                    PlayerController.stop()
                                }
                                item.file.renameTo(target)
                            }
                        }
                        renameTarget = null
                        refresh()
                    }
                ) { Text("Rename") }
            },
            dismissButton = {
                TextButton(onClick = { renameTarget = null }) { Text("Cancel") }
            }
        )
    }

    if (deletePending) {
        AlertDialog(
            onDismissRequest = { deletePending = false },
            title = { Text("Delete recordings?") },
            text = {
                Text(
                    "Delete ${selected.size} recording(s)? This cannot be undone."
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        deletePending = false
                        deleteSelected()
                    }
                ) { Text("Delete") }
            },
            dismissButton = {
                TextButton(onClick = { deletePending = false }) { Text("Cancel") }
            }
        )
    }

    cloudMessage?.let { message ->
        AlertDialog(
            onDismissRequest = { cloudMessage = null },
            title = { Text("Send to Cloud") },
            text = { Text(message) },
            confirmButton = {
                TextButton(onClick = { cloudMessage = null }) { Text("OK") }
            }
        )
    }
}

private fun shareRecording(context: android.content.Context, file: File) {
    val uri = FileProvider.getUriForFile(
        context,
        "${context.packageName}.fileprovider",
        file
    )
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "audio/*"
        putExtra(Intent.EXTRA_STREAM, uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    context.startActivity(Intent.createChooser(intent, "Share recording"))
}
