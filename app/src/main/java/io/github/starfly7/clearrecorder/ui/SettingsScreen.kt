package io.github.starfly7.clearrecorder.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import io.github.starfly7.clearrecorder.R
import io.github.starfly7.clearrecorder.data.Prefs
import io.github.starfly7.clearrecorder.data.RecordingsStore
import io.github.starfly7.clearrecorder.service.PowerButtonService
import io.github.starfly7.clearrecorder.update.UpdateChecker
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Settings as a main list of tappable categories. Tapping a category
 * (Format, Bitrate, Channels, Sample rate, Files, Cloud, Microphone,
 * Accessibility and Interface, Other settings, About) opens its own
 * small sub-page holding just that category's settings, with a Back
 * button returning to the main list. "Other settings" holds the
 * toggles that fit nowhere else: vibrate on start/stop, start/stop
 * tones, Shake to Record, start recording when the app starts, and
 * power-button record.
 * "About" — the app name, version, StereoMatch credit, and donate
 * button — is the last category entry; it used to be a button on
 * the main screen and moved here in fixed7, at Dan's direction.
 *
 * Below the category entries, at the very bottom of the list, the
 * main list shows the current version and a "Check for updates"
 * button — never on the main screen. The check runs when that
 * button is tapped (the only other check is the one silent check
 * per cold launch, in MainActivity), and a download starts only
 * when the user taps "Install" on the update alert, so the choice
 * to update is always the user's.
 */
@Composable
fun SettingsScreen(prefs: Prefs, onBack: () -> Unit) {
    val context = LocalContext.current
    val store = remember { RecordingsStore(context) }
    // Bumped after every change so the screen re-reads Prefs and redraws.
    var tick by remember { mutableStateOf(0) }
    fun changed() {
        tick++
    }
    var connectDialog by remember { mutableStateOf(false) }
    // Which category sub-page is open; null shows the main list.
    var page by remember { mutableStateOf<String?>(null) }

    // --- Update check state ---
    // The alert/download flow state is shared with the
    // once-per-launch check in MainActivity (see UpdateFlowState);
    // this screen keeps its own instance for the manual check.
    val scope = rememberCoroutineScope()
    val currentVersion = remember { UpdateChecker.installedVersion(context) }
    val updateFlow = remember { UpdateFlowState() }

    val formatEntries = context.resources.getStringArray(R.array.format_entries).toList()
    val formatValues = context.resources.getStringArray(R.array.format_values).toList()
    val bitrateEntries = context.resources.getStringArray(R.array.bitrate_entries).toList()
    val bitrateValues = context.resources.getStringArray(R.array.bitrate_values).toList()
    val cloudEntries = context.resources.getStringArray(R.array.cloud_entries).toList()
    val cloudValues = context.resources.getStringArray(R.array.cloud_values).toList()

    @Suppress("UNUSED_EXPRESSION")
    tick // read so recomposition tracks changes

    // The phone's Back gesture/button steps out of a sub-page first.
    BackHandler(enabled = page != null) { page = null }

    when (page) {
        null -> {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    // Comfort only: the theme's softer container tone
                    // instead of the near-white default surface, so the
                    // page does not glare in light mode. Layout unchanged.
                    .background(MaterialTheme.colorScheme.surfaceContainerLow)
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
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.semantics { heading() }
                    )
                }

                CategoryRow("Format") { page = "format" }
                CategoryRow("Bitrate") { page = "bitrate" }
                CategoryRow("Channels") { page = "channels" }
                CategoryRow("Sample rate") { page = "samplerate" }
                CategoryRow("Files") { page = "files" }
                CategoryRow("Cloud") { page = "cloud" }
                CategoryRow("Microphone") { page = "microphone" }
                CategoryRow("Accessibility and Interface") { page = "accessibility" }
                // The leftover toggles (vibrate, shake) live on
                // their own sub-page.
                CategoryRow("Other settings") { page = "other" }
                // The last category entry: About moved off the main
                // screen into Settings (fixed7, Dan's direction).
                // The update controls below it are the very bottom
                // of the list.
                CategoryRow("About") { page = "about" }

                // Updates: the current version, then a button that
                // checks GitHub for a newer release. This manual
                // check reports its result under the button; the
                // once-per-launch check (MainActivity) stays silent
                // unless an update actually exists.
                Text(
                    text = "Current version: $currentVersion",
                    style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier.padding(top = 16.dp)
                )
                Button(
                    onClick = {
                        updateFlow.busy = true
                        updateFlow.message = "Checking for updates..."
                        scope.launch {
                            try {
                                val latest = withContext(Dispatchers.IO) {
                                    UpdateChecker.fetchLatestRelease()
                                }
                                if (UpdateChecker.isNewer(latest.version, currentVersion)) {
                                    updateFlow.message = null
                                    updateFlow.availableRelease = latest
                                } else {
                                    updateFlow.message = "You're up to date."
                                }
                            } catch (e: Exception) {
                                updateFlow.message =
                                    "Couldn't check for updates. Please try again later."
                            } finally {
                                updateFlow.busy = false
                            }
                        }
                    },
                    enabled = !updateFlow.busy
                ) { Text("Check for updates") }
                val message = updateFlow.message
                if (message != null) {
                    Text(
                        text = message,
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.semantics {
                            liveRegion = LiveRegionMode.Polite
                        }
                    )
                }
            }
        }

        "format" -> SettingsSubPage(title = "Format", onBack = { page = null }) {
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
        }

        "bitrate" -> SettingsSubPage(title = "Bitrate", onBack = { page = null }) {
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
        }

        "channels" -> SettingsSubPage(title = "Channels", onBack = { page = null }) {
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
        }

        "samplerate" -> SettingsSubPage(title = "Sample rate", onBack = { page = null }) {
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
        }

        "files" -> SettingsSubPage(title = "Files", onBack = { page = null }) {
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
        }

        "cloud" -> SettingsSubPage(title = "Cloud", onBack = { page = null }) {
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
        }

        "microphone" -> SettingsSubPage(title = "Microphone", onBack = { page = null }) {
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
        }

        "accessibility" -> SettingsSubPage(
            title = "Accessibility and Interface",
            onBack = { page = null }
        ) {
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
        }

        "about" -> SettingsSubPage(title = "About", onBack = { page = null }) {
            // The full About content (name, version, StereoMatch
            // credit, donate button), reused as this sub-page's
            // body; the sub-page scaffold above supplies the Back
            // button, and Back returns to the Settings list.
            AboutContent()
        }

        "other" -> SettingsSubPage(title = "Other settings", onBack = { page = null }) {
            SwitchRow(
                label = "Vibrate when recording starts and stops",
                checked = prefs.feedback,
                onCheckedChange = {
                    prefs.feedback = it
                    changed()
                }
            )
            SwitchRow(
                label = "Play tones when recording starts and stops",
                checked = prefs.tones,
                onCheckedChange = {
                    prefs.tones = it
                    changed()
                }
            )
            NoteText(
                "When this is on, shake the phone to start recording and " +
                    "shake again to stop. Shake works while Clear Recorder " +
                    "is open on the screen."
            )
            SwitchRow(
                label = "Shake to record (shake to start, shake again to stop)",
                checked = prefs.shakeToRecord,
                onCheckedChange = {
                    prefs.shakeToRecord = it
                    changed()
                }
            )
            SwitchRow(
                label = "Start recording when the app starts",
                checked = prefs.recordOnLaunch,
                onCheckedChange = {
                    prefs.recordOnLaunch = it
                    changed()
                }
            )
            NoteText(
                "Press the power button three times to start recording, " +
                    "three times again to stop. Works with the phone locked."
            )
            SwitchRow(
                label = "Power button record",
                checked = prefs.powerButtonRecord,
                onCheckedChange = {
                    prefs.powerButtonRecord = it
                    // Start or stop the screen on/off watcher with
                    // the toggle; the app is in the foreground here,
                    // so starting the service is allowed.
                    if (it) {
                        PowerButtonService.start(context)
                    } else {
                        PowerButtonService.stop(context)
                    }
                    changed()
                }
            )
        }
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

    // The update alert itself (Install / Details / Dismiss, the
    // release-notes view, and the install-permission follow-up) is
    // shared with the once-per-launch check — see UpdateFlowDialogs.
    UpdateFlowDialogs(updateFlow)
}

/**
 * State for one run of the update alert flow, shared by the
 * Settings "Check for updates" button and the once-per-launch
 * check in MainActivity so both drive the exact same dialogs.
 * [message] and [busy] feed the Settings status line and button;
 * the launch instance never displays them on the main window —
 * its outcomes are the dialogs themselves and the system
 * installer prompt.
 */
class UpdateFlowState {
    /** A newer release waiting on the user's Install / Dismiss choice. */
    var availableRelease by mutableStateOf<UpdateChecker.ReleaseInfo?>(null)
    /**
     * True while the alert's Details step (the release notes) is
     * showing instead of the alert itself. The release stays set
     * underneath, so Back from Details returns to the same alert.
     */
    var showDetails by mutableStateOf(false)
    /** A downloaded update blocked until installs are allowed. */
    var installBlockedFile by mutableStateOf<File?>(null)
    var busy by mutableStateOf(false)
    var message by mutableStateOf<String?>(null)
}

/**
 * The update alert and everything that follows from it. The alert
 * offers three actions: Install (download, then hand off to the
 * system installer), Details (the release notes, with a Back
 * button that returns to this same alert), and Dismiss. If the
 * download lands but installs are not allowed from this app, a
 * second dialog explains and offers the system settings page.
 */
@Composable
fun UpdateFlowDialogs(state: UpdateFlowState) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    // A newer release exists. The user chooses: Install starts the
    // download; Details shows what changed first; Dismiss (or
    // dismissing the alert) does nothing further.
    val release = state.availableRelease
    if (release != null && !state.showDetails) {
        AlertDialog(
            onDismissRequest = {
                state.showDetails = false
                state.availableRelease = null
            },
            title = { Text("Update available") },
            text = { Text("Version ${release.version} is available.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        state.availableRelease = null
                        state.busy = true
                        state.message = "Downloading..."
                        scope.launch {
                            try {
                                val file = withContext(Dispatchers.IO) {
                                    UpdateChecker.downloadApk(context, release) { percent ->
                                        if (percent in 0..99) {
                                            state.message = "Downloading... $percent%"
                                        }
                                    }
                                }
                                state.message = "Download complete."
                                if (UpdateChecker.canInstallPackages(context)) {
                                    try {
                                        UpdateChecker.openInstaller(context, file)
                                    } catch (e: Exception) {
                                        state.message =
                                            "Download complete, but the installer " +
                                                "could not be opened."
                                    }
                                } else {
                                    state.installBlockedFile = file
                                }
                            } catch (e: Exception) {
                                state.message =
                                    "Couldn't download the update. Please try again later."
                            } finally {
                                state.busy = false
                            }
                        }
                    }
                ) { Text("Install") }
            },
            dismissButton = {
                Row {
                    TextButton(onClick = { state.showDetails = true }) {
                        Text("Details")
                    }
                    TextButton(
                        onClick = {
                            state.showDetails = false
                            state.availableRelease = null
                        }
                    ) { Text("Dismiss") }
                }
            }
        )
    }

    // Details step: what changed in this update — the release notes
    // from the same GitHub response the check already fetched, as
    // one plain-text block a screen reader can read straight
    // through. Back (the button, or the system Back/scrim) returns
    // to the update alert; the release stays set, so Install and
    // Dismiss are still waiting there.
    if (release != null && state.showDetails) {
        Dialog(onDismissRequest = { state.showDetails = false }) {
            Surface(
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.surface
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Button(onClick = { state.showDetails = false }) {
                            Text("Back")
                        }
                        Text(
                            text = "What's new in version ${release.version}",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.semantics { heading() }
                        )
                    }
                    Text(
                        text = release.notes.ifBlank {
                            "No details were provided for this update."
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier
                            .padding(top = 12.dp)
                            .heightIn(max = 400.dp)
                            .verticalScroll(rememberScrollState())
                    )
                }
            }
        }
    }

    // The update downloaded, but Android has not given Clear Recorder
    // permission to install apps. Explain in plain language and offer
    // the system settings page where the user can allow it.
    if (state.installBlockedFile != null) {
        AlertDialog(
            onDismissRequest = { state.installBlockedFile = null },
            title = { Text("Permission needed to install") },
            text = {
                Text(
                    "The update is downloaded, but Android has not given Clear " +
                        "Recorder permission to install apps. Open Settings and " +
                        "turn on \"Allow from this source\", then come back and " +
                        "tap Check for updates again to install it."
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        state.installBlockedFile = null
                        try {
                            UpdateChecker.openInstallPermissionSettings(context)
                        } catch (e: Exception) {
                            state.message =
                                "Couldn't open Settings. Installs from Clear " +
                                    "Recorder can be allowed under Android " +
                                    "Settings, in Apps."
                        }
                    }
                ) { Text("Open Settings") }
            },
            dismissButton = {
                TextButton(onClick = { state.installBlockedFile = null }) {
                    Text("Not now")
                }
            }
        )
    }
}

/** Scaffold for one category sub-page: Back button plus a heading title. */
@Composable
private fun SettingsSubPage(
    title: String,
    onBack: () -> Unit,
    content: @Composable ColumnScope.() -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.surfaceContainerLow)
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
                text = title,
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.semantics { heading() }
            )
        }
        content()
    }
}

/** One tappable category entry on the main Settings list. */
@Composable
private fun CategoryRow(label: String, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(role = Role.Button, onClick = onClick)
            .padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold
        )
    }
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
