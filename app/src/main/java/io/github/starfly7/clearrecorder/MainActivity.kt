package io.github.starfly7.clearrecorder

import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.starfly7.clearrecorder.audio.RecorderEngine
import io.github.starfly7.clearrecorder.audio.RecorderStatus
import io.github.starfly7.clearrecorder.data.Prefs
import io.github.starfly7.clearrecorder.ui.AboutScreen
import io.github.starfly7.clearrecorder.ui.ClearRecorderTheme
import io.github.starfly7.clearrecorder.ui.HelpScreen
import io.github.starfly7.clearrecorder.ui.MainScreen
import io.github.starfly7.clearrecorder.ui.MicPrompt
import io.github.starfly7.clearrecorder.ui.RecordingsScreen
import io.github.starfly7.clearrecorder.ui.SettingsScreen

enum class Screen { MAIN, RECORDINGS, SETTINGS, HELP, ABOUT }

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        RecorderEngine.refreshPending(this)
        setContent {
            ClearRecorderApp(
                requestPermissionOnStart =
                    intent?.getBooleanExtra(EXTRA_REQUEST_PERMISSION, false) == true
            )
        }
    }

    companion object {
        const val EXTRA_REQUEST_PERMISSION = "request_permission"
    }
}

@Composable
private fun ClearRecorderApp(requestPermissionOnStart: Boolean) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val prefs = remember { Prefs(context) }
    var themeMode by remember { mutableStateOf(prefs.themeMode) }
    var screen by remember { mutableStateOf(Screen.MAIN) }
    var micPrompt by remember { mutableStateOf<MicPrompt?>(null) }
    // Devices we already asked about during this visit to the app.
    val askedThisSession = remember { mutableSetOf<String>() }

    val recorderState by RecorderEngine.state.collectAsStateWithLifecycle()

    // Keep-screen-on follows the setting while the app is open.
    val activity = context as? ComponentActivity
    LaunchedEffect(prefs.keepScreenOn) {
        if (prefs.keepScreenOn) {
            activity?.window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        } else {
            activity?.window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
    }

    // Watch for external microphones being plugged in.
    DisposableEffect(Unit) {
        val audioManager = context.getSystemService(AudioManager::class.java)
        val callback = object : AudioDeviceCallback() {
            override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>) {
                for (device in addedDevices) {
                    if (!RecorderEngine.isExternalMic(device)) continue
                    val key = RecorderEngine.deviceKey(device)
                    val name = RecorderEngine.deviceDisplayName(device)
                    when {
                        prefs.isRemembered(key) -> {
                            // A mic the user asked us to remember: prefer it,
                            // never ask about it again.
                            prefs.preferredMicKey = key
                        }
                        recorderState.status == RecorderStatus.READY &&
                            key !in askedThisSession -> {
                            askedThisSession += key
                            micPrompt = MicPrompt(key, name)
                        }
                        // While recording the question simply waits; the
                        // device is not in askedThisSession, so it can be
                        // asked about on a later plug-in.
                    }
                }
            }

            override fun onAudioDevicesRemoved(removedDevices: Array<out AudioDeviceInfo>) {
                for (device in removedDevices) {
                    if (prefs.preferredMicKey == RecorderEngine.deviceKey(device)) {
                        prefs.preferredMicKey = null
                    }
                }
            }
        }
        audioManager.registerAudioDeviceCallback(callback, null)
        onDispose { audioManager.unregisterAudioDeviceCallback(callback) }
    }

    ClearRecorderTheme(themeMode) {
        when (screen) {
            Screen.MAIN -> MainScreen(
                prefs = prefs,
                onOpenRecordings = { screen = Screen.RECORDINGS },
                onOpenSettings = { screen = Screen.SETTINGS },
                onOpenHelp = { screen = Screen.HELP },
                onOpenAbout = { screen = Screen.ABOUT },
                requestPermissionOnStart = requestPermissionOnStart
            )
            Screen.RECORDINGS -> RecordingsScreen(
                prefs = prefs,
                onBack = { screen = Screen.MAIN }
            )
            Screen.SETTINGS -> SettingsScreen(
                prefs = prefs,
                onBack = {
                    themeMode = prefs.themeMode
                    screen = Screen.MAIN
                },
                onOpenAbout = { screen = Screen.ABOUT }
            )
            Screen.HELP -> HelpScreen(onBack = { screen = Screen.MAIN })
            Screen.ABOUT -> AboutScreen(onBack = { screen = Screen.MAIN })
        }

        micPrompt?.let { prompt ->
            androidx.compose.material3.AlertDialog(
                onDismissRequest = { micPrompt = null },
                title = { androidx.compose.material3.Text("Remember this microphone?") },
                text = {
                    androidx.compose.material3.Text(
                        "You connected ${prompt.displayName}. If you remember it, " +
                            "Clear Recorder will use it automatically next time " +
                            "you plug it in, and will not ask again."
                    )
                },
                confirmButton = {
                    androidx.compose.material3.TextButton(
                        onClick = {
                            prefs.rememberMic(prompt.key, prompt.displayName)
                            micPrompt = null
                        }
                    ) { androidx.compose.material3.Text("Remember") }
                },
                dismissButton = {
                    androidx.compose.material3.TextButton(
                        onClick = { micPrompt = null }
                    ) { androidx.compose.material3.Text("Not now") }
                }
            )
        }
    }
}
