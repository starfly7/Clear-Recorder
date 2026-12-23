package io.github.starfly7.clearrecorder.audio

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.media.MediaRecorder
import android.os.Build
import android.os.SystemClock
import android.os.VibrationEffect
import android.os.Vibrator
import androidx.core.content.ContextCompat
import io.github.starfly7.clearrecorder.data.Prefs
import io.github.starfly7.clearrecorder.data.RecordingsStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.io.File

enum class RecorderStatus { READY, RECORDING, PAUSED }

data class RecorderState(
    val status: RecorderStatus = RecorderStatus.READY,
    val elapsedMs: Long = 0L,
    /** Input level, 0f (silent) to 1f (loud). */
    val amplitude: Float = 0f,
    /** Honest description of what is being written, e.g. "WAV, 44100 Hz". */
    val formatLabel: String = "",
    val micLabel: String = "Built-in microphone",
    val hasPendingTake: Boolean = false,
    val error: String? = null
)

/**
 * Process-wide recording engine. The main screen, the foreground service,
 * and the home-screen widget all talk to this one object, so a recording
 * started from the widget can be stopped from the app and the other way round.
 *
 * Format honesty:
 * - WAV is genuine uncompressed PCM written by [WavRecorder].
 * - OGG uses the platform OGG container with the Opus codec
 *   (MediaRecorder, API 29+). Android has no platform Vorbis encoder.
 * - MP3 has no encoder anywhere on Android, so the "mp3" choice records
 *   AAC in an M4A container and the file is saved with a .m4a extension.
 *   Nothing is ever saved with an extension that lies about its contents.
 */
object RecorderEngine {

    private val scope = CoroutineScope(Dispatchers.Default)

    private val _state = MutableStateFlow(RecorderState())
    val state: StateFlow<RecorderState> = _state.asStateFlow()

    private var wavRecorder: WavRecorder? = null
    private var mediaRecorder: MediaRecorder? = null
    private var mediaOutput: File? = null

    private var tickerJob: Job? = null
    private var accumulatedMs: Long = 0L
    private var segmentStartMs: Long = 0L

    fun hasPermission(context: Context): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED

    /** Extension that will really be written for the chosen format. */
    fun extensionFor(format: String): String = when (format) {
        "wav" -> "wav"
        "ogg" -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) "ogg" else "m4a"
        else -> "m4a" // "mp3" -> AAC in M4A; Android has no MP3 encoder.
    }

    fun formatLabel(context: Context): String {
        val prefs = Prefs(context)
        val rate = prefs.effectiveSampleRate
        return when (prefs.format) {
            "wav" -> "WAV (uncompressed), $rate Hz"
            "ogg" -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                "OGG Opus, ${prefs.bitrate} kbps"
            } else {
                "M4A (AAC), ${prefs.bitrate} kbps"
            }
            else -> "M4A (AAC), ${prefs.bitrate} kbps"
        }
    }

    fun refreshPending(context: Context) {
        val store = RecordingsStore(context)
        val prefs = Prefs(context)
        _state.value = _state.value.copy(hasPendingTake = store.existingPendingFile(prefs) != null)
    }

    fun start(context: Context): Boolean {
        if (_state.value.status != RecorderStatus.READY) return false
        if (!hasPermission(context)) {
            _state.value = _state.value.copy(error = "Microphone permission is not granted.")
            return false
        }
        val appContext = context.applicationContext
        val prefs = Prefs(appContext)
        val store = RecordingsStore(appContext)

        // A fresh recording replaces any unsaved take, as the design states.
        store.discardPendingTake(prefs)

        val ext = extensionFor(prefs.format)
        val outFile = store.pendingFile(ext)
        val channels = if (prefs.stereo) 2 else 1
        val micLabel = preferredMicLabel(appContext, prefs)

        try {
            if (prefs.format == "wav") {
                val recorder = WavRecorder(
                    output = outFile,
                    sampleRate = prefs.effectiveSampleRate,
                    channels = channels,
                    preferredDeviceKey = prefs.preferredMicKey
                )
                recorder.start(appContext)
                wavRecorder = recorder
            } else {
                mediaRecorder = buildMediaRecorder(appContext, prefs, outFile, ext, channels)
                mediaOutput = outFile
            }
        } catch (e: Exception) {
            releaseCapture()
            _state.value = _state.value.copy(error = "Could not start recording: ${e.message}")
            return false
        }

        prefs.pendingExt = ext
        prefs.pendingCreatedAt = System.currentTimeMillis()
        accumulatedMs = 0L
        segmentStartMs = SystemClock.elapsedRealtime()
        _state.value = RecorderState(
            status = RecorderStatus.RECORDING,
            formatLabel = formatLabel(appContext),
            micLabel = micLabel,
            hasPendingTake = false
        )
        startTicker(appContext)
        if (prefs.feedback) vibrate(appContext)
        return true
    }

    fun pause(context: Context) {
        if (_state.value.status != RecorderStatus.RECORDING) return
        accumulatedMs += SystemClock.elapsedRealtime() - segmentStartMs
        try {
            wavRecorder?.paused = true
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                mediaRecorder?.pause()
            }
        } catch (e: Exception) {
            // If pause is unsupported we simply keep recording.
            return
        }
        _state.value = _state.value.copy(status = RecorderStatus.PAUSED, amplitude = 0f)
    }

    fun resume(context: Context) {
        if (_state.value.status != RecorderStatus.PAUSED) return
        try {
            wavRecorder?.paused = false
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                mediaRecorder?.resume()
            }
        } catch (e: Exception) {
            return
        }
        segmentStartMs = SystemClock.elapsedRealtime()
        _state.value = _state.value.copy(status = RecorderStatus.RECORDING)
    }

    /** Ends the take. The audio stays as the pending take until Save is tapped. */
    fun stop(context: Context) {
        if (_state.value.status == RecorderStatus.READY) return
        val appContext = context.applicationContext
        if (_state.value.status == RecorderStatus.RECORDING) {
            accumulatedMs += SystemClock.elapsedRealtime() - segmentStartMs
        }
        tickerJob?.cancel()
        tickerJob = null
        try {
            wavRecorder?.stop()
            mediaRecorder?.let {
                try {
                    it.stop()
                } catch (e: Exception) {
                    // A too-short recording can throw here; the file is unusable.
                    mediaOutput?.delete()
                    Prefs(appContext).clearPending()
                }
            }
        } catch (e: Exception) {
            // Fall through and release everything either way.
        }
        releaseCapture()
        val prefs = Prefs(appContext)
        _state.value = RecorderState(
            status = RecorderStatus.READY,
            formatLabel = formatLabel(appContext),
            hasPendingTake = RecordingsStore(appContext).existingPendingFile(prefs) != null
        )
        if (prefs.feedback) vibrate(appContext)
    }

    private fun buildMediaRecorder(
        context: Context,
        prefs: Prefs,
        outFile: File,
        ext: String,
        channels: Int
    ): MediaRecorder {
        val recorder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            MediaRecorder(context)
        } else {
            @Suppress("DEPRECATION")
            MediaRecorder()
        }
        recorder.setAudioSource(MediaRecorder.AudioSource.MIC)
        if (ext == "ogg") {
            recorder.setOutputFormat(MediaRecorder.OutputFormat.OGG)
            recorder.setAudioEncoder(MediaRecorder.AudioEncoder.OPUS)
        } else {
            recorder.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            recorder.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
        }
        recorder.setAudioEncodingBitRate(prefs.bitrate * 1000)
        recorder.setAudioSamplingRate(prefs.effectiveSampleRate)
        recorder.setAudioChannels(channels)
        recorder.setOutputFile(outFile.absolutePath)
        recorder.prepare()
        recorder.start()
        return recorder
    }

    private fun startTicker(context: Context) {
        tickerJob?.cancel()
        tickerJob = scope.launch {
            while (true) {
                val current = _state.value
                if (current.status == RecorderStatus.RECORDING) {
                    val elapsed = accumulatedMs +
                        (SystemClock.elapsedRealtime() - segmentStartMs)
                    val amp = wavRecorder?.amplitude
                        ?: (mediaRecorder?.maxAmplitude?.toFloat()?.div(32767f) ?: 0f)
                    _state.value = current.copy(elapsedMs = elapsed, amplitude = amp)
                }
                delay(120)
            }
        }
    }

    private fun releaseCapture() {
        try {
            mediaRecorder?.reset()
            mediaRecorder?.release()
        } catch (e: Exception) {
            // Already released.
        }
        mediaRecorder = null
        mediaOutput = null
        wavRecorder = null
    }

    private fun preferredMicLabel(context: Context, prefs: Prefs): String {
        val key = prefs.preferredMicKey ?: return "Built-in microphone"
        val name = prefs.rememberedMicNames().firstOrNull { it.first == key }?.second
        return name ?: "Built-in microphone"
    }

    /** Finds the currently connected input device matching a remembered key. */
    fun findDevice(context: Context, key: String): AudioDeviceInfo? {
        val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        return audioManager.getDevices(AudioManager.GET_DEVICES_INPUTS)
            .firstOrNull { deviceKey(it) == key }
    }

    fun deviceKey(device: AudioDeviceInfo): String =
        "${device.type}:${device.productName}"

    fun deviceDisplayName(device: AudioDeviceInfo): String {
        val name = device.productName?.toString()?.trim().orEmpty()
        return if (name.isNotEmpty()) name else when (device.type) {
            AudioDeviceInfo.TYPE_WIRED_HEADSET -> "Wired headset microphone"
            AudioDeviceInfo.TYPE_USB_HEADSET -> "USB headset microphone"
            AudioDeviceInfo.TYPE_USB_DEVICE -> "USB microphone"
            AudioDeviceInfo.TYPE_BLUETOOTH_SCO -> "Bluetooth microphone"
            AudioDeviceInfo.TYPE_BLE_HEADSET -> "Bluetooth microphone"
            else -> "External microphone"
        }
    }

    /** True for microphones that are not the phone's built-in mic. */
    fun isExternalMic(device: AudioDeviceInfo): Boolean =
        device.isSource && device.type in EXTERNAL_MIC_TYPES

    private val EXTERNAL_MIC_TYPES = setOf(
        AudioDeviceInfo.TYPE_WIRED_HEADSET,
        AudioDeviceInfo.TYPE_USB_DEVICE,
        AudioDeviceInfo.TYPE_USB_HEADSET,
        AudioDeviceInfo.TYPE_USB_ACCESSORY,
        AudioDeviceInfo.TYPE_BLUETOOTH_SCO,
        AudioDeviceInfo.TYPE_BLE_HEADSET
    )

    private fun vibrate(context: Context) {
        try {
            val vibrator = context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
                ?: return
            vibrator.vibrate(
                VibrationEffect.createOneShot(60, VibrationEffect.DEFAULT_AMPLITUDE)
            )
        } catch (e: Exception) {
            // Vibration is a nicety, never a blocker.
        }
    }
}
