package io.github.starfly7.clearrecorder

import android.content.Context
import android.os.Build
import android.util.Log
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * The app's own crash log. Android keeps crash reports in system
 * tombstones that a phone user cannot reach without ADB or root, so
 * when Clear Recorder crashes, this handler first writes the crash to
 * a plain-text file in a place a file manager can open — the
 * app-specific external files folder, next to the Recordings folder:
 *
 *   Android/data/io.github.starfly7.clearrecorder/files/crash-log.txt
 *
 * Only the last three crashes are kept: crash-log.txt is the newest,
 * crash-log-2.txt and crash-log-3.txt are the ones before it. After
 * writing, the crash is handed to the default handler so the normal
 * crash behavior (the system dialog, process death) is unchanged.
 */
object CrashLogger {

    private const val LATEST = "crash-log.txt"
    private const val PREVIOUS = "crash-log-2.txt"
    private const val OLDEST = "crash-log-3.txt"

    fun install(context: Context) {
        val appContext = context.applicationContext
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            try {
                writeCrash(appContext, thread, error)
            } catch (e: Exception) {
                // The logger must never make a crash worse.
            }
            if (previous != null) {
                previous.uncaughtException(thread, error)
            } else {
                android.os.Process.killProcess(android.os.Process.myPid())
                kotlin.system.exitProcess(10)
            }
        }
    }

    private fun writeCrash(context: Context, thread: Thread, error: Throwable) {
        val dir = context.getExternalFilesDir(null) ?: context.filesDir
        // Rotate so only the last three crashes are kept.
        File(dir, OLDEST).delete()
        File(dir, PREVIOUS).renameTo(File(dir, OLDEST))
        File(dir, LATEST).renameTo(File(dir, PREVIOUS))

        val stamp = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date())
        val version = try {
            @Suppress("DEPRECATION")
            val info = context.packageManager.getPackageInfo(context.packageName, 0)
            "${info.versionName} (build ${info.versionCode})"
        } catch (e: Exception) {
            "unknown"
        }
        val text = buildString {
            appendLine("Clear Recorder crash")
            appendLine("Time: $stamp")
            appendLine("App version: $version")
            appendLine(
                "Phone: ${Build.MANUFACTURER} ${Build.MODEL}, " +
                    "Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})"
            )
            appendLine("Thread: ${thread.name}")
            appendLine()
            append(Log.getStackTraceString(error))
        }
        File(dir, LATEST).writeText(text)
    }
}
