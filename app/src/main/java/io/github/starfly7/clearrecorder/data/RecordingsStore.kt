package io.github.starfly7.clearrecorder.data

import android.content.Context
import android.media.MediaMetadataRetriever
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** One saved recording on the device. */
data class RecordingItem(
    val file: File,
    val name: String,
    val modifiedAt: Long,
    val durationMs: Long,
    val sizeBytes: Long
)

/**
 * Owns the on-device folders: the recordings folder (what the user keeps)
 * and the pending folder (a finished take that has not been saved yet).
 */
class RecordingsStore(context: Context) {

    private val appContext = context.applicationContext

    fun recordingsDir(): File {
        val base = appContext.getExternalFilesDir(null) ?: appContext.filesDir
        return File(base, "Recordings").apply { mkdirs() }
    }

    private fun pendingDir(): File =
        File(appContext.filesDir, "pending").apply { mkdirs() }

    fun pendingFile(ext: String): File = File(pendingDir(), "take.$ext")

    fun existingPendingFile(prefs: Prefs): File? {
        val ext = prefs.pendingExt ?: return null
        val file = pendingFile(ext)
        return if (file.exists() && file.length() > 0) file else null
    }

    /** Lists saved recordings, newest first, including daily subfolders. */
    fun listRecordings(): List<RecordingItem> {
        val files = recordingsDir().walkTopDown()
            .filter { it.isFile && it.extension.lowercase() in AUDIO_EXTENSIONS }
            .toList()
        return files.map { file ->
            RecordingItem(
                file = file,
                name = file.nameWithoutExtension,
                modifiedAt = file.lastModified(),
                durationMs = readDurationMs(file),
                sizeBytes = file.length()
            )
        }.sortedByDescending { it.modifiedAt }
    }

    fun mostRecent(): RecordingItem? = listRecordings().firstOrNull()

    /**
     * Moves the pending take into the recordings folder using the naming
     * rules from Settings, and returns the saved file.
     */
    fun savePendingTake(prefs: Prefs): File? {
        val pending = existingPendingFile(prefs) ?: return null
        val ext = pending.extension
        val targetDir = if (prefs.dailySubfolders) {
            val day = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
            File(recordingsDir(), day).apply { mkdirs() }
        } else {
            recordingsDir()
        }
        val target = uniqueFile(targetDir, baseName(prefs), ext)
        val moved = pending.renameTo(target)
        val result = if (moved) target else pending.copyTo(target, overwrite = false).also {
            pending.delete()
        }
        prefs.clearPending()
        return result
    }

    fun discardPendingTake(prefs: Prefs) {
        existingPendingFile(prefs)?.delete()
        prefs.clearPending()
    }

    private fun baseName(prefs: Prefs): String {
        val stamp = SimpleDateFormat("yyyy-MM-dd HH-mm-ss", Locale.US).format(Date())
        return when (prefs.namingMode) {
            "custom" -> {
                val prefix = prefs.customPrefix.trim().ifEmpty { "Recording" }
                "$prefix $stamp"
            }
            "numbered" -> {
                val count = listRecordings().count {
                    it.name.startsWith("Recording", ignoreCase = true)
                }
                "Recording %03d".format(count + 1)
            }
            else -> "Recording $stamp"
        }.replace(Regex("[\\\\/:*?\"<>|]"), "-")
    }

    private fun uniqueFile(dir: File, base: String, ext: String): File {
        var candidate = File(dir, "$base.$ext")
        var n = 2
        while (candidate.exists()) {
            candidate = File(dir, "$base ($n).$ext")
            n++
        }
        return candidate
    }

    private fun readDurationMs(file: File): Long {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(file.absolutePath)
            retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                ?.toLongOrNull() ?: 0L
        } catch (e: Exception) {
            0L
        } finally {
            try {
                retriever.release()
            } catch (e: Exception) {
                // Nothing useful to do if release fails.
            }
        }
    }

    companion object {
        private val AUDIO_EXTENSIONS = setOf("wav", "ogg", "m4a", "mp3", "aac")
    }
}
