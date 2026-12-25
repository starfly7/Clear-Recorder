package io.github.starfly7.clearrecorder

import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.SystemClock
import kotlin.math.sqrt

/**
 * Accelerometer shake detection for shake-to-record.
 *
 * A shake counts when the total force on the device passes
 * [SHAKE_THRESHOLD_GRAVITY] (in g). Two guards keep one physical shake
 * from toggling twice:
 * - [SHAKE_SLOP_MS]: samples above the threshold within this window of
 *   the last counted one are ignored, so the several peaks of a single
 *   shake count as one.
 * - [TOGGLE_COOLDOWN_MS]: after a shake is reported, no further shake is
 *   reported for this long, so the tail of the same gesture (or the
 *   vibration feedback the engine fires on start/stop) cannot
 *   immediately undo the toggle.
 */
class ShakeDetector(private val onShake: () -> Unit) : SensorEventListener {

    private var lastPeakMs = 0L
    private var lastToggleMs = 0L

    override fun onSensorChanged(event: SensorEvent) {
        if (event.sensor.type != Sensor.TYPE_ACCELEROMETER) return
        val x = event.values[0] / SensorManager.GRAVITY_EARTH
        val y = event.values[1] / SensorManager.GRAVITY_EARTH
        val z = event.values[2] / SensorManager.GRAVITY_EARTH
        val gForce = sqrt((x * x + y * y + z * z).toDouble()).toFloat()
        if (gForce <= SHAKE_THRESHOLD_GRAVITY) return

        val now = SystemClock.elapsedRealtime()
        if (now - lastPeakMs < SHAKE_SLOP_MS) return
        lastPeakMs = now
        if (now - lastToggleMs < TOGGLE_COOLDOWN_MS) return
        lastToggleMs = now
        onShake()
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {
        // Nothing to do: accuracy changes do not affect shake detection.
    }

    companion object {
        /** Force, in g, that counts as a deliberate shake. */
        private const val SHAKE_THRESHOLD_GRAVITY = 2.7f

        /** Peaks closer together than this belong to the same shake. */
        private const val SHAKE_SLOP_MS = 500L

        /** Minimum time between two reported shakes. */
        private const val TOGGLE_COOLDOWN_MS = 1500L
    }
}
