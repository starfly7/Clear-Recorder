package io.github.starfly7.clearrecorder

import android.os.SystemClock

/**
 * Triple-press detection for power-button record.
 *
 * Android gives apps no direct power-button event, so the presses
 * are inferred from the screen: each press of the power button
 * toggles the screen exactly once, which the system announces as
 * ACTION_SCREEN_ON or ACTION_SCREEN_OFF. [PowerButtonService]
 * feeds every one of those events here as a "toggle", and three
 * toggles close together count as the triple-press gesture.
 *
 * The counting is observe-only: nothing here can swallow, delay,
 * or change what the power button does. Single and double presses
 * simply never reach [PRESSES_NEEDED] and expire. The gap allowed
 * between presses is [MAX_GAP_MS]; a slower press starts a fresh
 * count instead of completing an old one. After a triple press is
 * reported the count resets, so the three presses that stop a
 * recording are counted from zero, exactly like the three that
 * started it.
 *
 * One platform note: five rapid power presses are Android's
 * emergency SOS gesture on many phones. Three is below that, and
 * because this detector only observes, it cannot interfere with
 * SOS — but a user who keeps pressing past three may still
 * trigger the system's own SOS, which is the phone's behavior,
 * not this app's.
 */
class PowerButtonDetector(private val onTriplePress: () -> Unit) {

    private var pressCount = 0
    private var lastPressMs = 0L

    /** Call once for every ACTION_SCREEN_ON / ACTION_SCREEN_OFF. */
    fun onScreenToggled() {
        val now = SystemClock.elapsedRealtime()
        if (pressCount > 0 && now - lastPressMs > MAX_GAP_MS) {
            // Too slow: the earlier presses were ordinary screen
            // use, not the start of this gesture.
            pressCount = 0
        }
        pressCount++
        lastPressMs = now
        if (pressCount >= PRESSES_NEEDED) {
            pressCount = 0
            onTriplePress()
        }
    }

    companion object {
        /** Power presses that make up the gesture. */
        private const val PRESSES_NEEDED = 3

        /**
         * Longest pause allowed between two presses of one
         * gesture: 1.5 seconds, so a full triple press completes
         * within about three seconds, while ordinary screen use
         * spread over a longer time never adds up to a gesture.
         */
        private const val MAX_GAP_MS = 1500L
    }
}
