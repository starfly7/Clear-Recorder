package io.github.starfly7.clearrecorder.data

import android.content.Context
import android.content.SharedPreferences

/**
 * All Clear Recorder settings, stored in one SharedPreferences file.
 * The six settings groups from the design map to sections below.
 */
class Prefs(context: Context) {

    private val sp: SharedPreferences =
        context.getSharedPreferences("clear_recorder_prefs", Context.MODE_PRIVATE)

    // ---- Group 1: Recording ----

    /** One of the format_values from arrays.xml: "mp3", "ogg", "wav". */
    var format: String
        get() = sp.getString(KEY_FORMAT, "mp3") ?: "mp3"
        set(value) = sp.edit().putString(KEY_FORMAT, value).apply()

    /** One of 128, 192, 256, 320. Ignored for WAV. */
    var bitrate: Int
        get() = sp.getInt(KEY_BITRATE, 192)
        set(value) = sp.edit().putInt(KEY_BITRATE, value).apply()

    var stereo: Boolean
        get() = sp.getBoolean(KEY_STEREO, false)
        set(value) = sp.edit().putBoolean(KEY_STEREO, value).apply()

    /** 0 means Automatic (the app uses 44100). */
    var sampleRate: Int
        get() = sp.getInt(KEY_SAMPLE_RATE, 0)
        set(value) = sp.edit().putInt(KEY_SAMPLE_RATE, value).apply()

    val effectiveSampleRate: Int
        get() = if (sampleRate == 0) 44100 else sampleRate

    /**
     * Shake to record: one shake starts recording, another stops it.
     * Off by default; the user turns it on in Settings.
     */
    var shakeToRecord: Boolean
        get() = sp.getBoolean(KEY_SHAKE_TO_RECORD, false)
        set(value) = sp.edit().putBoolean(KEY_SHAKE_TO_RECORD, value).apply()

    /** True once the 1.0.1 "shake to record" first-launch pop-up was dismissed. */
    var shakeIntroShown: Boolean
        get() = sp.getBoolean(KEY_SHAKE_INTRO_SHOWN, false)
        set(value) = sp.edit().putBoolean(KEY_SHAKE_INTRO_SHOWN, value).apply()

    /**
     * Vibrate when recording starts and stops. On by default (as in
     * 1.0.0); users who don't want the buzz can turn it off in
     * Settings, under Other settings. Same key as 1.0.0, so a value
     * stored by an older build carries over.
     */
    var feedback: Boolean
        get() = sp.getBoolean(KEY_FEEDBACK, true)
        set(value) = sp.edit().putBoolean(KEY_FEEDBACK, value).apply()

    /**
     * Play a soft two-note chime when recording starts and stops, for
     * users who prefer sound over vibration. Off by default; entirely
     * independent of [feedback] — both can be on at once. On start the
     * chime plays (and finishes) before the microphone opens, so it is
     * never captured in the recording.
     */
    var tones: Boolean
        get() = sp.getBoolean(KEY_TONES, false)
        set(value) = sp.edit().putBoolean(KEY_TONES, value).apply()

    /**
     * Start recording automatically when the app is freshly launched.
     * Off by default; the user turns it on in Settings, under Other
     * settings. It fires at most once per app launch, only when the
     * microphone permission is already granted, and it goes through
     * the normal engine start path, so vibrate and tones behave
     * exactly as if the user had tapped Record.
     */
    var recordOnLaunch: Boolean
        get() = sp.getBoolean(KEY_RECORD_ON_LAUNCH, false)
        set(value) = sp.edit().putBoolean(KEY_RECORD_ON_LAUNCH, value).apply()

    /**
     * Power button record: pressing the power button three times in
     * quick succession starts recording, three times again stops
     * it, and it works with the phone locked. Off by default; the
     * user turns it on in Settings, under Other settings. While it
     * is on, the lightweight PowerButtonService watches screen
     * on/off events (Android gives apps no direct power-button
     * event) and runs the same start/stop path as the Record
     * button, so vibrate and tones behave identically.
     */
    var powerButtonRecord: Boolean
        get() = sp.getBoolean(KEY_POWER_BUTTON_RECORD, false)
        set(value) = sp.edit().putBoolean(KEY_POWER_BUTTON_RECORD, value).apply()

    // ---- Group 2: Files ----

    /** "datetime", "custom", or "numbered". */
    var namingMode: String
        get() = sp.getString(KEY_NAMING_MODE, "datetime") ?: "datetime"
        set(value) = sp.edit().putString(KEY_NAMING_MODE, value).apply()

    var customPrefix: String
        get() = sp.getString(KEY_CUSTOM_PREFIX, "Recording") ?: "Recording"
        set(value) = sp.edit().putString(KEY_CUSTOM_PREFIX, value).apply()

    var dailySubfolders: Boolean
        get() = sp.getBoolean(KEY_DAILY_SUBFOLDERS, false)
        set(value) = sp.edit().putBoolean(KEY_DAILY_SUBFOLDERS, value).apply()

    var askBeforeDelete: Boolean
        get() = sp.getBoolean(KEY_ASK_BEFORE_DELETE, true)
        set(value) = sp.edit().putBoolean(KEY_ASK_BEFORE_DELETE, value).apply()

    // ---- Group 3: Cloud ----

    /** One of the cloud_values from arrays.xml. */
    var cloudService: String
        get() = sp.getString(KEY_CLOUD_SERVICE, "none") ?: "none"
        set(value) = sp.edit().putString(KEY_CLOUD_SERVICE, value).apply()

    var cloudAutoSend: Boolean
        get() = sp.getBoolean(KEY_CLOUD_AUTO_SEND, false)
        set(value) = sp.edit().putBoolean(KEY_CLOUD_AUTO_SEND, value).apply()

    var cloudWifiOnly: Boolean
        get() = sp.getBoolean(KEY_CLOUD_WIFI_ONLY, true)
        set(value) = sp.edit().putBoolean(KEY_CLOUD_WIFI_ONLY, value).apply()

    var webdavUrl: String
        get() = sp.getString(KEY_WEBDAV_URL, "") ?: ""
        set(value) = sp.edit().putString(KEY_WEBDAV_URL, value).apply()

    var webdavUsername: String
        get() = sp.getString(KEY_WEBDAV_USERNAME, "") ?: ""
        set(value) = sp.edit().putString(KEY_WEBDAV_USERNAME, value).apply()

    // ---- Group 4: Microphone ----

    /**
     * Remembered external microphones. Each entry is "key<TAB>display name",
     * where key is "type:productName" of the audio device.
     */
    var rememberedMics: Set<String>
        get() = sp.getStringSet(KEY_REMEMBERED_MICS, emptySet()) ?: emptySet()
        set(value) = sp.edit().putStringSet(KEY_REMEMBERED_MICS, value).apply()

    /** Key of the remembered microphone to prefer when it is connected. */
    var preferredMicKey: String?
        get() = sp.getString(KEY_PREFERRED_MIC, null)
        set(value) = sp.edit().putString(KEY_PREFERRED_MIC, value).apply()

    fun rememberMic(key: String, displayName: String) {
        rememberedMics = rememberedMics + ("$key\t$displayName")
        preferredMicKey = key
    }

    fun forgetMic(key: String) {
        rememberedMics = rememberedMics.filterNot { it.substringBefore('\t') == key }.toSet()
        if (preferredMicKey == key) preferredMicKey = null
    }

    fun forgetAllMics() {
        rememberedMics = emptySet()
        preferredMicKey = null
    }

    fun isRemembered(key: String): Boolean =
        rememberedMics.any { it.substringBefore('\t') == key }

    /** Returns key to display name for every remembered microphone. */
    fun rememberedMicNames(): List<Pair<String, String>> =
        rememberedMics.map {
            it.substringBefore('\t') to it.substringAfter('\t', it.substringBefore('\t'))
        }.sortedBy { it.second }

    // ---- Group 5: Accessibility & Interface ----

    var announcements: Boolean
        get() = sp.getBoolean(KEY_ANNOUNCEMENTS, true)
        set(value) = sp.edit().putBoolean(KEY_ANNOUNCEMENTS, value).apply()

    var largeButtons: Boolean
        get() = sp.getBoolean(KEY_LARGE_BUTTONS, false)
        set(value) = sp.edit().putBoolean(KEY_LARGE_BUTTONS, value).apply()

    /** "system", "light", or "dark". */
    var themeMode: String
        get() = sp.getString(KEY_THEME_MODE, "system") ?: "system"
        set(value) = sp.edit().putString(KEY_THEME_MODE, value).apply()

    var keepScreenOn: Boolean
        get() = sp.getBoolean(KEY_KEEP_SCREEN_ON, false)
        set(value) = sp.edit().putBoolean(KEY_KEEP_SCREEN_ON, value).apply()

    // ---- Pending (unsaved) take bookkeeping ----

    var pendingExt: String?
        get() = sp.getString(KEY_PENDING_EXT, null)
        set(value) = sp.edit().putString(KEY_PENDING_EXT, value).apply()

    var pendingCreatedAt: Long
        get() = sp.getLong(KEY_PENDING_CREATED, 0L)
        set(value) = sp.edit().putLong(KEY_PENDING_CREATED, value).apply()

    fun clearPending() {
        pendingExt = null
        pendingCreatedAt = 0L
    }

    companion object {
        private const val KEY_FORMAT = "format"
        private const val KEY_BITRATE = "bitrate"
        private const val KEY_STEREO = "stereo"
        private const val KEY_SAMPLE_RATE = "sample_rate"
        private const val KEY_SHAKE_TO_RECORD = "shake_to_record"
        private const val KEY_SHAKE_INTRO_SHOWN = "shake_intro_shown"
        private const val KEY_FEEDBACK = "feedback"
        private const val KEY_TONES = "tones"
        private const val KEY_RECORD_ON_LAUNCH = "record_on_launch"
        private const val KEY_POWER_BUTTON_RECORD = "power_button_record"
        private const val KEY_NAMING_MODE = "naming_mode"
        private const val KEY_CUSTOM_PREFIX = "custom_prefix"
        private const val KEY_DAILY_SUBFOLDERS = "daily_subfolders"
        private const val KEY_ASK_BEFORE_DELETE = "ask_before_delete"
        private const val KEY_CLOUD_SERVICE = "cloud_service"
        private const val KEY_CLOUD_AUTO_SEND = "cloud_auto_send"
        private const val KEY_CLOUD_WIFI_ONLY = "cloud_wifi_only"
        private const val KEY_WEBDAV_URL = "webdav_url"
        private const val KEY_WEBDAV_USERNAME = "webdav_username"
        private const val KEY_REMEMBERED_MICS = "remembered_mics"
        private const val KEY_PREFERRED_MIC = "preferred_mic"
        private const val KEY_ANNOUNCEMENTS = "announcements"
        private const val KEY_LARGE_BUTTONS = "large_buttons"
        private const val KEY_THEME_MODE = "theme_mode"
        private const val KEY_KEEP_SCREEN_ON = "keep_screen_on"
        private const val KEY_PENDING_EXT = "pending_ext"
        private const val KEY_PENDING_CREATED = "pending_created"
    }
}
