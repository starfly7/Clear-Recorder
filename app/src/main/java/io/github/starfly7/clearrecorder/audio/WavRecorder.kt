package io.github.starfly7.clearrecorder.audio

import android.content.Context
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import io.github.starfly7.clearrecorder.data.Prefs
import java.io.File
import java.io.FileOutputStream
import java.io.RandomAccessFile
import kotlin.concurrent.thread
import kotlin.math.abs

/**
 * Records genuine uncompressed WAV: raw 16-bit PCM from AudioRecord,
 * streamed after a placeholder 44-byte header that is patched with the
 * real sizes when recording stops.
 */
class WavRecorder(
    private val output: File,
    private val sampleRate: Int,
    private val channels: Int,
    private val preferredDeviceKey: String?
) {

    @Volatile
    var paused: Boolean = false

    /** Latest input level, 0f to 1f, for the level meter. */
    @Volatile
    var amplitude: Float = 0f
        private set

    @Volatile
    private var running = false

    private var audioRecord: AudioRecord? = null
    private var writerThread: Thread? = null

    fun start(context: Context) {
        val channelConfig = if (channels == 2) {
            AudioFormat.CHANNEL_IN_STEREO
        } else {
            AudioFormat.CHANNEL_IN_MONO
        }
        val minBuffer = AudioRecord.getMinBufferSize(
            sampleRate, channelConfig, AudioFormat.ENCODING_PCM_16BIT
        )
        require(minBuffer > 0) { "AudioRecord buffer size unavailable" }
        val bufferSize = maxOf(minBuffer, sampleRate * channels * 2 / 2)

        val record = AudioRecord(
            MediaRecorder.AudioSource.MIC,
            sampleRate,
            channelConfig,
            AudioFormat.ENCODING_PCM_16BIT,
            bufferSize
        )
        check(record.state == AudioRecord.STATE_INITIALIZED) { "Microphone could not be opened" }

        // Route to the remembered microphone when it is connected.
        val prefs = Prefs(context)
        val key = preferredDeviceKey
        if (key != null && prefs.isRemembered(key)) {
            RecorderEngine.findDevice(context, key)?.let { device ->
                try {
                    record.preferredDevice = device
                } catch (e: Exception) {
                    // Fall back to the system default microphone.
                }
            }
        }

        audioRecord = record
        running = true
        record.startRecording()
        writerThread = thread(name = "WavRecorder") { writeLoop(record, bufferSize) }
    }

    private fun writeLoop(record: AudioRecord, bufferSize: Int) {
        val buffer = ShortArray(bufferSize / 2)
        FileOutputStream(output).use { out ->
            // Placeholder header; real sizes are patched in stop().
            out.write(ByteArray(HEADER_SIZE))
            while (running) {
                val read = record.read(buffer, 0, buffer.size)
                if (read <= 0) continue
                var peak = 0
                for (i in 0 until read) {
                    val v = abs(buffer[i].toInt())
                    if (v > peak) peak = v
                }
                amplitude = peak / 32767f
                if (!paused) {
                    val bytes = ByteArray(read * 2)
                    for (i in 0 until read) {
                        val s = buffer[i].toInt()
                        bytes[i * 2] = (s and 0xFF).toByte()
                        bytes[i * 2 + 1] = ((s shr 8) and 0xFF).toByte()
                    }
                    out.write(bytes)
                }
            }
            out.flush()
        }
        writeHeader(output)
    }

    fun stop() {
        running = false
        try {
            writerThread?.join(2000)
        } catch (e: InterruptedException) {
            // Continue with release either way.
        }
        writerThread = null
        try {
            audioRecord?.stop()
        } catch (e: Exception) {
            // Already stopped.
        }
        audioRecord?.release()
        audioRecord = null
        amplitude = 0f
    }

    private fun writeHeader(file: File) {
        val dataSize = file.length() - HEADER_SIZE
        if (dataSize < 0) return
        val byteRate = sampleRate * channels * 2
        val header = ByteArray(HEADER_SIZE)
        fun putString(offset: Int, value: String) {
            value.toByteArray(Charsets.US_ASCII).copyInto(header, offset)
        }
        fun putInt(offset: Int, value: Long) {
            header[offset] = (value and 0xFF).toByte()
            header[offset + 1] = ((value shr 8) and 0xFF).toByte()
            header[offset + 2] = ((value shr 16) and 0xFF).toByte()
            header[offset + 3] = ((value shr 24) and 0xFF).toByte()
        }
        fun putShort(offset: Int, value: Int) {
            header[offset] = (value and 0xFF).toByte()
            header[offset + 1] = ((value shr 8) and 0xFF).toByte()
        }
        putString(0, "RIFF")
        putInt(4, dataSize + 36)
        putString(8, "WAVE")
        putString(12, "fmt ")
        putInt(16, 16)
        putShort(20, 1) // PCM
        putShort(22, channels)
        putInt(24, sampleRate.toLong())
        putInt(28, byteRate.toLong())
        putShort(32, channels * 2)
        putShort(34, 16) // bits per sample
        putString(36, "data")
        putInt(40, dataSize)
        RandomAccessFile(file, "rw").use { raf ->
            raf.seek(0)
            raf.write(header)
        }
    }

    companion object {
        private const val HEADER_SIZE = 44
    }
}
