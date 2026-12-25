package io.github.starfly7.clearrecorder.ui

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

/** Short, plain-language help. A handful of sections, nothing more. */
@Composable
fun HelpScreen(onBack: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        ScreenHeader("Help", onBack)

        HelpSection(
            "Recording",
            "Tap Record to start. Pause pauses and resumes. Stop ends the take. " +
                "A finished take is not kept yet: tap Save, next to the Cloud Drive " +
                "button, to save it onto this device. If you record again without " +
                "saving, the unsaved take is replaced."
        )
        HelpSection(
            "Shake to record",
            "In Settings you can turn on Shake to record. With it on, shake " +
                "the phone to start recording, and shake again to stop. It is " +
                "off until you turn it on."
        )
        HelpSection(
            "The Cloud Drive button",
            "The Cloud Drive button on the main screen holds the cloud services: " +
                "Google Drive, OneDrive, Dropbox, and WebDAV. Pick one to send your " +
                "most recent recording there. In this version cloud accounts cannot " +
                "be connected yet, so the button explains that instead of sending."
        )
        HelpSection(
            "Your recordings",
            "The Recordings button opens everything saved on this phone, newest " +
                "first. Tap a recording to hear it. Tick the box beside recordings " +
                "to rename, share, send to the cloud, or delete them."
        )
        HelpSection(
            "Microphones",
            "Plug in an external microphone and Clear Recorder asks once whether " +
                "to remember it. Remembered microphones are used automatically " +
                "whenever they are plugged in, and the question is never asked " +
                "about them again. Manage them under Settings, then Microphone."
        )
        HelpSection(
            "Screen readers",
            "Clear Recorder is made for everyone, including people who use " +
                "Android screen readers such as SandFly, Talk Forward, and " +
                "TalkBack. Every button is labeled, the buttons run left to right " +
                "in rows, and the app announces Recording, Paused, and Stopped " +
                "when announcements are turned on in Settings."
        )
        HelpSection(
            "If the app crashes",
            "If Clear Recorder ever crashes, it saves a crash log that you " +
                "can send to the developer. In the phone's file manager, look " +
                "under Android, then data, then io.github.starfly7.clearrecorder, " +
                "then files — the same place the Recordings folder lives. The " +
                "newest log is named crash-log.txt."
        )
        HelpSection(
            "Formats",
            "WAV is uncompressed and always exactly what it says. OGG recordings " +
                "use the Opus codec in an OGG file. Android phones have no MP3 " +
                "encoder built in, so the MP3 choice records high-quality AAC in " +
                "an M4A file instead, and the file is honestly named .m4a."
        )
    }
}

@Composable
private fun HelpSection(title: String, body: String) {
    Text(
        text = title,
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.Bold
    )
    Text(text = body, style = MaterialTheme.typography.bodyLarge)
}

/**
 * The About content: name, version, the StereoMatch credit, the
 * donate button. Since fixed7 this is not a screen of its own — it
 * is the body of the "About" sub-page at the bottom of the Settings
 * list, and the Settings sub-page scaffold supplies the Back header
 * and the scrolling.
 *
 * Two heading sections sit under the description, in an order Dan
 * set in fixed7 that stays in every future version: "What's new"
 * first, then the "Special thanks" heading for StereoMatch.
 * StereoMatch is credited as the inspiration for Clear Recorder
 * and thanked for it — inspiration and thanks, never endorsement
 * and never copied work.
 */
@Composable
fun AboutContent() {
    val context = LocalContext.current
    Text(
        text = "Clear Recorder",
        style = MaterialTheme.typography.headlineMedium,
        fontWeight = FontWeight.Bold
    )
    Text(text = "Version 1.0.1", style = MaterialTheme.typography.bodyLarge)
    Text(
        text = "A clean, simple voice recorder, made for everyone, with " +
            "accessibility for Android screen readers from the ground up.",
        style = MaterialTheme.typography.bodyLarge
    )
    Text(
        text = "What's new",
        style = MaterialTheme.typography.titleLarge,
        fontWeight = FontWeight.Bold,
        modifier = Modifier.semantics { heading() }
    )
    Text(
        text = "Shake to record, with the toggle in Other settings.",
        style = MaterialTheme.typography.bodyLarge
    )
    Text(
        text = "Start recording when the app starts.",
        style = MaterialTheme.typography.bodyLarge
    )
    Text(
        text = "Check for updates, at the bottom of Settings.",
        style = MaterialTheme.typography.bodyLarge
    )
    Text(
        text = "Fixed: Back in Settings returns to the main screen " +
            "instead of closing the app.",
        style = MaterialTheme.typography.bodyLarge
    )
    Text(
        text = "Press the power button three times to start or stop " +
            "recording, even when the phone is locked.",
        style = MaterialTheme.typography.bodyLarge
    )
    Text(
        text = "Special thanks",
        style = MaterialTheme.typography.titleLarge,
        fontWeight = FontWeight.Bold,
        modifier = Modifier.semantics { heading() }
    )
    Text(
        text = "Clear Recorder was inspired by Amazing MP3 Recorder " +
            "by StereoMatch. Thank you, StereoMatch.",
        style = MaterialTheme.typography.bodyLarge
    )
    Button(
        onClick = {
            val intent = Intent(
                Intent.ACTION_VIEW,
                Uri.parse("https://github.com/sponsors/starfly7")
            )
            context.startActivity(intent)
        },
        modifier = Modifier.fillMaxWidth()
    ) {
        Text("If you would like, a cup of coffee would go a long way")
    }
    Text(
        text = "The donate button opens the developer's GitHub Sponsors page.",
        style = MaterialTheme.typography.bodyMedium
    )
}

@Composable
private fun ScreenHeader(title: String, onBack: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Button(onClick = onBack) { Text("Back") }
        Text(
            text = title,
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold
        )
    }
}
