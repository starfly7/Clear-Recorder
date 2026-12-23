package io.github.starfly7.clearrecorder.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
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
import io.github.starfly7.clearrecorder.R
import io.github.starfly7.clearrecorder.data.Prefs
import io.github.starfly7.clearrecorder.data.RecordingsStore

/**
 * Settings in six flat groups, exactly as designed: Recording, Files,
 * Cloud, Microphone, Accessibility & Interface, About. No nested screens.
 */
@Composable
fun SettingsScreen(prefs: Prefs, onBack: () -> Unit, onOpenAbout: () -> Unit) {
    val context = LocalContext.current
    val store = remember { RecordingsStore(context) }
    // Bumped after every change so the screen re-reads Prefs and redraws.
    var tick by remember { mutableStateOf(0) }
    fun changed() {
        tick++
    }
    var connectDialog by remember { mutableStateOf(false) }

    val formatEntries = context.resources.getStringArray(R.array.format_entries).toList()
    val formatValues = context.resources.getStringArray(R.array.format_values).toList()
    val bitrateEntries = context.resources.getStringArray(R.array.bitrate_entries).toList()
    val bitrateValues = context.resources.getStringArray(R.array.bitrate_values).toList()
    val cloudEntries = context.resources.getStringArray(R.array.cloud_entries).toList()
    val cloudValues = context.resources.getStringArray(R.array.cloud_values).toList()

    @Suppress("UNUSED_EXPRESSION")
    tick // read so recomposition tracks changes

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Button(onClick = onBack) { Text("Back") }
            Text(
                text = "Settings",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold
            )
        }

        // ---------- Group 1: Recording ----------
        GroupTitle("Recording")
        formatValues.forEachIndexed { index, value ->
            RadioRow(
                label = formatEntries[index],
                selected = prefs.format == value,
                onClick = {
                    prefs.format = value
                    changed()
                }
            )
        }
        if (prefs.format == "wav") {
            NoteText("Bitrate does not apply to WAV. WAV is uncompressed.")
        } else {
            bitrateValues.forEachIndexed { index, value ->
                RadioRow(
                    label = bitrateEntries[index],
                    selected = prefs.bitrate == value.toInt(),
                    onClick = {
                        prefs.bitrate = value.toInt()
                        changed()
                    }
                )
            }
        }
        RadioRow(
            label = "Mono (one channel, smaller files)",
            selected = !prefs.stereo,
            onClick = {
                prefs.stereo = false
                changed()
            }
        )
        RadioRow(
            label = "Stereo (two channels)",
            selected = prefs.stereo,
            onClick = {
                prefs.stereo = true
                changed()
            }
        )
        Text("Sample rate", style = MaterialTheme.typography.titleMedium)
        val sampleRates = listOf(
            0 to "Automatic",
            8000 to "8000 Hz",
            16000 to "16000 Hz",
            22050 to "22050 Hz",
            44100 to "44100 Hz",
            48000 to "48000 Hz"
        )
        sampleRates.forEach { (value, label) ->
            RadioRow(
                label = label,
                selected = prefs.sampleRate == value,
                onClick = {
                    prefs.sampleRate = value
                    changed()
                }
            )
        }
        SwitchRow(
            label = "Vibrate when recording starts and stops",
            checked = prefs.feedback,
            onCheckedChange = {
                prefs.feedback = it
                changed()
            }
        )

        // ---------- Group 2: Files ----------
        GroupTitle("Files")
        NoteText("Recordings folder: ${store.recordingsDir().absolutePath}")
        val namingOptions = listOf(
            "datetime" to "Date and time",
            "custom" to "A name you type in",
            "numbered" to "Numbered series"
        )
        namingOptions.forEach { (value, label) ->
            RadioRow(
                label = label,
                selected = prefs.namingMode == value,
                onClick = {
                    prefs.namingMode = value
                    changed()
                }
            )
        }
        if (prefs.namingMode == "custom") {
            var prefix by remember { mutableStateOf(prefs.customPrefix) }
            OutlinedTextField(
                value = prefix,
                onValueChange = {
                    prefix = it
                    prefs.customPrefix = it
                },
                label = { Text("Name prefix") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
        }
        SwitchRow(
            label = "Daily subfolders (one folder per day)",
            checked = prefs.dailySubfolders,
            onCheckedChange = {
                prefs.dailySubfolders = it
                changed()
            }
        )
        SwitchRow(
            label = "Ask before deleting a recording",
            checked = prefs.askBeforeDelete,
            onCheckedChange = {
                prefs.askBeforeDelete = it
                changed()
            }
        )

        // ---------- Group 3: Cloud ----------
        GroupTitle("Cloud")
        cloudValues.forEachIndexed { index, value ->
            RadioRow(
                label = cloudEntries[index],
                selected = prefs.cloudService == value,
                onClick = {
                    prefs.cloudService = value
                    changed()
                }
            )
        }
        if (prefs.cloudService != "none") {
            NoteText("Account: not connected.")
            Button(onClick = { connectDialog = true }) { Text("Connect account") }
        }
        if (prefs.cloudService == "webdav") {
            var url by remember { mutableStateOf(prefs.webdavUrl) }
            var username by remember { mutableStateOf(prefs.webdavUsername) }
            OutlinedTextField(
                value = url,
                onValueChange = {
                    url = it
                    prefs.webdavUrl = it
                },
                label = { Text("Server address") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = username,
                onValueChange = {
                    username = it
                    prefs.webdavUsername = it
                },
                label = { Text("User name") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
        }
        SwitchRow(
            label = "Send each recording to the cloud automatically",
            checked = prefs.cloudAutoSend,
            onCheckedChange = {
                prefs.cloudAutoSend = it
                changed()
            }
        )
        SwitchRow(
            label = "Wi-Fi only for automatic sending",
            checked = prefs.cloudWifiOnly,
            onCheckedChange = {
                prefs.cloudWifiOnly = it
                changed()
            }
        )

        // ---------- Group 4: Microphone ----------
        GroupTitle("Microphone")
        val remembered = prefs.rememberedMicNames()
        if (remembered.isEmpty()) {
            NoteText(
                "No remembered microphones. Plug one in and Clear Recorder " +
                    "will ask once whether to remember it."
            )
        } else {
            remembered.forEach { (key, name) ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = name + if (prefs.preferredMicKey == key) " (in use when connected)" else "",
                        style = MaterialTheme.typography.bodyLarge,
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(
                        onClick = {
                            prefs.forgetMic(key)
                            changed()
                        }
                    ) { Text("Remove") }
                }
            }
            Button(
                onClick = {
                    prefs.forgetAllMics()
                    changed()
                }
            ) { Text("Forget all remembered microphones") }
        }

        // ---------- Group 5: Accessibility & Interface ----------
        GroupTitle("Accessibility and Interface")
        SwitchRow(
            label = "Screen reader announcements (Recording, Paused, Stopped)",
            checked = prefs.announcements,
            onCheckedChange = {
                prefs.announcements = it
                changed()
            }
        )
        SwitchRow(
            label = "Large buttons on the main screen",
            checked = prefs.largeButtons,
            onCheckedChange = {
                prefs.largeButtons = it
                changed()
            }
        )
        val themeOptions = listOf(
            "system" to "Follow the phone",
            "light" to "Light",
            "dark" to "Dark"
        )
        themeOptions.forEach { (value, label) ->
            RadioRow(
                label = label,
                selected = prefs.themeMode == value,
                onClick = {
                    prefs.themeMode = value
                    changed()
                }
            )
        }
        SwitchRow(
            label = "Keep the screen on while the app is open",
            checked = prefs.keepScreenOn,
            onCheckedChange = {
                prefs.keepScreenOn = it
                changed()
            }
        )

        // ---------- Group 6: About ----------
        GroupTitle("About")
        NoteText("Clear Recorder, version 1.0.0")
        NoteText("Inspired by Amazing MP3 Recorder by StereoMatch.")
        Button(onClick = onOpenAbout) { Text("About Clear Recorder") }
    }

    if (connectDialog) {
        AlertDialog(
            onDismissRequest = { connectDialog = false },
            title = { Text("Connect account") },
            text = {
                Text(
                    "Cloud accounts cannot be connected yet in this version. " +
                        "Your choice of service is saved, and uploads will be " +
                        "added once sign-in is available."
                )
            },
            confirmButton = {
                TextButton(onClick = { connectDialog = false }) { Text("OK") }
            }
        )
    }
}

@Composable
private fun GroupTitle(title: String) {
    Text(
        text = title,
        style = MaterialTheme.typography.titleLarge,
        fontWeight = FontWeight.Bold,
        modifier = Modifier.padding(top = 16.dp, bottom = 4.dp)
    )
}

@Composable
private fun NoteText(text: String) {
    Text(text = text, style = MaterialTheme.typography.bodyMedium)
}

@Composable
private fun RadioRow(label: String, selected: Boolean, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        RadioButton(selected = selected, onClick = onClick)
        Text(
            text = label,
            style = MaterialTheme.typography.bodyLarge,
            modifier = Modifier.padding(start = 8.dp)
        )
    }
}

@Composable
private fun SwitchRow(label: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyLarge,
            modifier = Modifier.weight(1f)
        )
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
