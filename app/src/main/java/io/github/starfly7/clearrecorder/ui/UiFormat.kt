package io.github.starfly7.clearrecorder.ui

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Shared small formatting helpers for the screens. */

fun formatElapsed(ms: Long): String {
    val totalSeconds = ms / 1000
    val hours = totalSeconds / 3600
    val minutes = (totalSeconds % 3600) / 60
    val seconds = totalSeconds % 60
    return if (hours > 0) {
        "%d:%02d:%02d".format(hours, minutes, seconds)
    } else {
        "%02d:%02d".format(minutes, seconds)
    }
}

fun formatDuration(ms: Long): String = formatElapsed(ms)

fun formatDate(timeMs: Long): String =
    SimpleDateFormat("MMM d, yyyy, h:mm a", Locale.US).format(Date(timeMs))

fun formatSize(bytes: Long): String = when {
    bytes < 1024 -> "$bytes B"
    bytes < 1024 * 1024 -> "%.1f KB".format(bytes / 1024.0)
    else -> "%.1f MB".format(bytes / (1024.0 * 1024.0))
}
