package io.github.starfly7.clearrecorder

import android.Manifest
import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorManager
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.starfly7.clearrecorder.audio.RecorderEngine
import io.github.starfly7.clearrecorder.audio.RecorderStatus
import io.github.starfly7.clearrecorder.data.Prefs
import io.github.starfly7.clearrecorder.service.PowerButtonService
import io.github.starfly7.clearrecorder.service.RecorderService
import io.github.starfly7.clearrecorder.ui.ClearRecorderTheme
import io.github.starfly7.clearrecorder.ui.HelpScreen
import io.github.starfly7.clearrecorder.ui.MainScreen
import io.github.starfly7.clearrecorder.ui.MicPrompt
import io.github.starfly7.clearrecorder.ui.RecordingsScreen
import io.github.starfly7.clearrecorder.ui.SettingsScreen
import io.github.starfly7.clearrecorder.ui.UpdateFlowDialogs
import io.github.starfly7.clearrecorder.ui.UpdateFlowState
import io.github.starfly7.clearrecorder.update.UpdateChecker
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

enum class Screen { MAIN, RECORDINGS, SETTINGS, HELP }

/**
 * Once-per-process guard for record-on-launch. It lives outside the
 * activity and the composition, so it survives activity recreation
 * within the same process and only resets when the process dies —
 * i.e. on a genuinely fresh app launch.
 */
private var autoRecordAttempted = false

/**
 * Once-per-process guard for the launch update check, with the
 * same lifetime as [autoRecordAttempted]: the check runs at most
 * once per cold launch, so a dismissed update alert never comes
 * back while the app is in use.
 */
private var launchUpdateCheckDone = false

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        RecorderEngine.refreshPending(this)
        // Power-button record (1.0.1): while its Other-settings
        // toggle is on, keep the screen on/off watcher running.
        // Launch is one of the two moments the app is certainly in
        // the foreground and may start a service (the other is the
        // toggle itself); the service checks the toggle again and
        // stops itself if it has been turned off.
        if (Prefs(this).powerButtonRecord) {
            PowerButtonService.start(this)
        }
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

    // ---- Shake to record (1.0.1) ----
    // Mirrors the Settings toggle; refreshed when Settings is closed.
    var shakeEnabled by remember { mutableStateOf(prefs.shakeToRecord) }
    // The first-launch pop-up shows until it has been dismissed once.
    var showShakeIntro by remember { mutableStateOf(!prefs.shakeIntroShown) }
    // Arm the pop-up only after the main UI has composed once, so the
    // dialog never races the very first frame of the app.
    var shakeIntroArmed by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { shakeIntroArmed = true }

    // Leaving a full screen for the main window. This is the one
    // shared path used by the on-screen Back buttons and by the
    // system Back handler below, so both always do exactly the same
    // thing — including picking up theme and shake changes made in
    // Settings.
    fun backToMain() {
        themeMode = prefs.themeMode
        shakeEnabled = prefs.shakeToRecord
        screen = Screen.MAIN
    }

    // System Back (button or gesture) on any full screen — Settings,
    // Recordings, Help — returns to the main window instead of
    // closing the app. Navigation here is plain state in this one
    // activity, so without this handler the system Back fell through
    // to the activity default and finished it: the bug a user reported
    // on 1.0.0 ("back in Settings closes the app"). Inside Settings,
    // the sub-page BackHandler registers later (deeper in the
    // composition), so it wins while a sub-page is open and steps back
    // to the Settings list first; this handler only sees Back at a
    // screen's top level. Back on the main window itself is untouched
    // and exits the app as normal.
    BackHandler(enabled = screen != Screen.MAIN) { backToMain() }

    // ---- Record on launch (1.0.1) ----
    // If the user turned on "Start recording when the app starts" in
    // Other settings, and the microphone permission is already
    // granted, begin recording once as the main window comes up,
    // through the exact path the Record button uses — so the vibrate
    // toggle and the tones pre-delay apply unchanged. The
    // process-level guard makes it fire at most once per launch: not
    // again when returning from a sub-page, not on rotation (the
    // activity handles config changes itself, and the guard survives
    // recreation anyway), and not after the user stops the recording
    // and stays in the app. Without permission, or if a recording is
    // already running, the app simply opens normally; any failure is
    // swallowed so auto-start can never stop the app from opening.
    LaunchedEffect(Unit) {
        if (!autoRecordAttempted) {
            autoRecordAttempted = true
            try {
                if (prefs.recordOnLaunch &&
                    RecorderEngine.state.value.status == RecorderStatus.READY &&
                    RecorderEngine.hasPermission(context)
                ) {
                    val appContext = context.applicationContext
                    if (RecorderEngine.start(appContext)) {
                        RecorderService.promote(appContext)
                    }
                }
            } catch (e: Exception) {
                // The app opens normally; the Record button still works.
            }
        }
    }

    // ---- Update check on launch (1.0.1) ----
    // Once per cold launch, quietly ask GitHub whether a newer
    // Clear Recorder release exists. The process-level guard makes
    // it fire exactly once: not on rotation or activity recreation,
    // not when returning from a sub-page, and never a second time
    // while the app is being used — so if the user dismisses the
    // alert, it is gone for that launch and does not nag. Only a
    // newer version speaks up, through the same update alert the
    // Settings check uses (UpdateFlowDialogs, below); an
    // up-to-date result and any failure (no network, GitHub
    // unreachable) stay completely silent here — messages belong
    // to the manual check in Settings. Nothing downloads on its
    // own: the download still starts only when the user taps
    // Install on the alert. The check runs in its own effect and
    // touches only its own dialog state, so it cannot interfere
    // with record-on-launch above; if a recording is starting at
    // the same moment, the alert is just a standard dialog over
    // the main window.
    val launchUpdateFlow = remember { UpdateFlowState() }
    LaunchedEffect(Unit) {
        if (!launchUpdateCheckDone) {
            launchUpdateCheckDone = true
            try {
                val latest = withContext(Dispatchers.IO) {
                    UpdateChecker.fetchLatestRelease()
                }
                if (UpdateChecker.isNewer(
                        latest.version,
                        UpdateChecker.installedVersion(context)
                    )
                ) {
                    launchUpdateFlow.availableRelease = latest
                }
            } catch (e: Exception) {
                // Silent on launch by design; the manual check in
                // Settings is the one that reports failures.
            }
        }
    }

    val shakePermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        try {
            val appContext = context.applicationContext
            if (granted && RecorderEngine.start(appContext)) {
                RecorderService.promote(appContext)
            }
        } catch (e: Exception) {
            // Starting after a shake must never crash the app.
        }
    }

    // One shake toggles recording, exactly like the Record and Stop
    // buttons: the engine fires the same vibration feedback, and the
    // foreground service is promoted/stopped the same way. Reads the
    // engine's live state directly so the sensor callback never sees a
    // stale snapshot.
    fun onShakeDetected() {
        // A sensor callback must never crash the app: if toggling the
        // recorder fails for any reason, the on-screen buttons still
        // work, so a failure here is swallowed quietly.
        try {
            val appContext = context.applicationContext
            when (RecorderEngine.state.value.status) {
                RecorderStatus.READY -> {
                    if (RecorderEngine.hasPermission(context)) {
                        if (RecorderEngine.start(appContext)) {
                            RecorderService.promote(appContext)
                        }
                    } else {
                        shakePermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                    }
                }
                RecorderStatus.RECORDING, RecorderStatus.PAUSED -> {
                    RecorderEngine.stop(appContext)
                    RecorderService.stop(appContext)
                }
            }
        } catch (e: Exception) {
            // Shake stays available for the next gesture.
        }
    }

    // The accelerometer listener exists only while the Settings toggle
    // is on, and only while the app is in the foreground.
    // LifecycleResumeEffect registers on resume and runs the
    // onPauseOrDispose block on pause and on dispose. Registration is
    // guarded: if the sensor stack refuses for any reason, shake is
    // simply unavailable instead of taking the app down.
    LifecycleResumeEffect(shakeEnabled) {
        val sensorManager =
            context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
        val accelerometer = sensorManager?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        if (!shakeEnabled || sensorManager == null || accelerometer == null) {
            onPauseOrDispose { }
        } else {
            val detector = ShakeDetector { onShakeDetected() }
            val registered = try {
                sensorManager.registerListener(
                    detector, accelerometer, SensorManager.SENSOR_DELAY_UI
                )
            } catch (e: Exception) {
                false
            }
            onPauseOrDispose {
                if (registered) {
                    try {
                        sensorManager.unregisterListener(detector)
                    } catch (e: Exception) {
                        // Already unregistered; nothing to do.
                    }
                }
            }
        }
    }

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
                requestPermissionOnStart = requestPermissionOnStart
            )
            Screen.RECORDINGS -> RecordingsScreen(
                prefs = prefs,
                onBack = { screen = Screen.MAIN }
            )
            Screen.SETTINGS -> SettingsScreen(
                prefs = prefs,
                onBack = { backToMain() }
            )
            Screen.HELP -> HelpScreen(onBack = { screen = Screen.MAIN })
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

        // First-launch pop-up for the shake-to-record feature (1.0.1).
        // Shown once, with a single Dismiss button, exactly as Dan
        // specified. It waits until the main UI has composed and no
        // microphone prompt is showing.
        if (shakeIntroArmed && showShakeIntro && micPrompt == null) {
            androidx.compose.material3.AlertDialog(
                onDismissRequest = {
                    prefs.shakeIntroShown = true
                    showShakeIntro = false
                },
                text = {
                    androidx.compose.material3.Text(
                        "Here's a new feature: Shake to record and shake " +
                            "to end. You can find the toggle under Settings."
                    )
                },
                confirmButton = {
                    androidx.compose.material3.TextButton(
                        onClick = {
                            prefs.shakeIntroShown = true
                            showShakeIntro = false
                        }
                    ) { androidx.compose.material3.Text("Dismiss") }
                }
            )
        }

        // The once-per-launch update alert (Install / Details /
        // Dismiss, the release-notes view, and everything that
        // follows), sharing the exact dialogs the Settings check
        // uses. Renders nothing unless the launch check found a
        // newer release.
        UpdateFlowDialogs(launchUpdateFlow)
    }
}
