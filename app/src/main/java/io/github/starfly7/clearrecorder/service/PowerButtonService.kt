package io.github.starfly7.clearrecorder.service

import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.IBinder
import androidx.core.content.ContextCompat
import io.github.starfly7.clearrecorder.MainActivity
import io.github.starfly7.clearrecorder.PowerButtonDetector
import io.github.starfly7.clearrecorder.audio.RecorderEngine
import io.github.starfly7.clearrecorder.audio.RecorderStatus
import io.github.starfly7.clearrecorder.data.Prefs

/**
 * Watches for the power-button triple press behind the "Power
 * button record" toggle in Other settings.
 *
 * Android gives apps no direct power-button event; the standard
 * substitute — the one Amazing MP3 Recorder-class apps use — is
 * to observe ACTION_SCREEN_ON / ACTION_SCREEN_OFF, because every
 * power press toggles the screen exactly once. This service holds
 * that (runtime-only) receiver and feeds the events to
 * [PowerButtonDetector]; three rapid toggles toggle recording
 * through the exact path the Record button and shake use, so file
 * naming, formats, the foreground recording service, vibration,
 * and tones all behave identically. The observation is passive:
 * the service cannot see a press before the system acts on it,
 * and it never blocks, delays, or changes normal power-button
 * behavior — single and double presses are simply not a triple.
 *
 * Why a plain started service, and its honest limits: a runtime
 * receiver only hears events while something in the app is alive
 * to hold it, and this service is the lightest component that can
 * do that without new permissions. It is started while the app is
 * in the foreground — when the user turns the toggle on, and on
 * each app launch while the toggle is on — and runs as a plain
 * background service (START_STICKY, so the system revives it after
 * reclaiming it when it can). It follows that:
 * - After a reboot, the gesture works once the app has been
 *   opened at least once (there is deliberately no boot receiver:
 *   that would need a new permission).
 * - If the user force-stops the app, or the phone's battery
 *   manager kills the app and does not revive it, the gesture
 *   stops working until the app is opened again. Aggressive
 *   battery managers on some manufacturers are stricter than
 *   stock Android here.
 * - Screen toggles not caused by the power button — a
 *   notification waking the screen, double-tap-to-wake, the
 *   proximity sensor during a call — are indistinguishable from
 *   presses, so three of them in quick succession would also
 *   toggle recording. That is inherent to the observe-only
 *   approach every app in this class shares.
 * The service stops itself whenever it finds the toggle off, and
 * Settings stops it directly when the user turns the toggle off.
 */
class PowerButtonService : Service() {

    private var detector: PowerButtonDetector? = null
    private var receiver: BroadcastReceiver? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        detector = PowerButtonDetector { toggleRecording() }
        val screenReceiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                if (!Prefs(context).powerButtonRecord) {
                    // The toggle was turned off without stopping
                    // the service (or a stale start raced it):
                    // stop listening rather than act on a feature
                    // the user has switched off.
                    stopSelf()
                    return
                }
                detector?.onScreenToggled()
            }
        }
        receiver = screenReceiver
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_SCREEN_OFF)
        }
        // These are system broadcasts, which the system delivers
        // regardless of the export flag; NOT_EXPORTED simply keeps
        // other apps from ever spoofing a toggle.
        ContextCompat.registerReceiver(
            this, screenReceiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED
        )
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (!Prefs(this).powerButtonRecord) {
            stopSelf()
            return START_NOT_STICKY
        }
        // STICKY: if the system reclaims the service while the
        // toggle is on, it asks for the service to be recreated
        // (with a null intent) so the gesture comes back.
        return START_STICKY
    }

    override fun onDestroy() {
        receiver?.let {
            try {
                unregisterReceiver(it)
            } catch (e: Exception) {
                // Already unregistered; nothing to do.
            }
        }
        receiver = null
        detector = null
        super.onDestroy()
    }

    /**
     * The triple press toggles recording, exactly like the Record
     * and Stop buttons and like a shake: the engine fires the
     * vibration/tones feedback, and the foreground service is
     * promoted/stopped the same way. Reads the engine's live state
     * directly so the gesture never acts on a stale snapshot. Any
     * failure is swallowed — a bad gesture must never crash the
     * app, and the on-screen buttons keep working regardless.
     */
    private fun toggleRecording() {
        try {
            when (RecorderEngine.state.value.status) {
                RecorderStatus.READY -> {
                    if (RecorderEngine.hasPermission(this)) {
                        if (RecorderEngine.start(this)) {
                            RecorderService.promote(this)
                        }
                    } else {
                        // No microphone permission: a service cannot
                        // ask for one, so open the app to ask —
                        // the same fallback the widget's Start
                        // command uses.
                        val open = Intent(this, MainActivity::class.java).apply {
                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            putExtra(MainActivity.EXTRA_REQUEST_PERMISSION, true)
                        }
                        startActivity(open)
                    }
                }
                RecorderStatus.RECORDING, RecorderStatus.PAUSED -> {
                    RecorderEngine.stop(this)
                    RecorderService.stop(this)
                }
            }
        } catch (e: Exception) {
            // The gesture stays available for the next triple press.
        }
    }

    companion object {
        /**
         * Starts the watcher. Call only while the app is in the
         * foreground (the Settings toggle, app launch): Android
         * does not allow background apps to start services, and a
         * refusal here just means the watcher starts on the next
         * launch instead.
         */
        fun start(context: Context) {
            try {
                context.startService(Intent(context, PowerButtonService::class.java))
            } catch (e: Exception) {
                // Started on the next app launch instead.
            }
        }

        /** Stops the watcher when the toggle is turned off. */
        fun stop(context: Context) {
            try {
                context.stopService(Intent(context, PowerButtonService::class.java))
            } catch (e: Exception) {
                // Not running; nothing to stop.
            }
        }
    }
}
