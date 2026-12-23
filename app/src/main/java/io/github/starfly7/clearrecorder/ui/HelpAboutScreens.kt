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

/** The About screen: name, version, the StereoMatch credit, the donate button. */
@Composable
fun AboutScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        ScreenHeader("About", onBack)

        Text(
            text = "Clear Recorder",
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Bold
        )
        Text(text = "Version 1.0.0", style = MaterialTheme.typography.bodyLarge)
        Text(
            text = "A clean, simple voice recorder, made for everyone, with " +
                "accessibility for Android screen readers from the ground up.",
            style = MaterialTheme.typography.bodyLarge
        )
        Text(
            text = "Inspired by Amazing MP3 Recorder by StereoMatch.",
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
