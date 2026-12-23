package io.github.starfly7.clearrecorder.audio

import android.media.MediaPlayer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.io.File

data class PlayerState(
    val currentPath: String? = null,
    val isPlaying: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L
)

/** One shared MediaPlayer for Play Last and the recordings list. */
object PlayerController {

    private val scope = CoroutineScope(Dispatchers.Main)

    private val _state = MutableStateFlow(PlayerState())
    val state: StateFlow<PlayerState> = _state.asStateFlow()

    private var player: MediaPlayer? = null
    private var tickerJob: Job? = null

    fun play(file: File) {
        stopInternal(notify = false)
        try {
            val mp = MediaPlayer()
            mp.setDataSource(file.absolutePath)
            mp.setOnCompletionListener { stop() }
            mp.setOnErrorListener { _, _, _ ->
                stop()
                true
            }
            mp.prepare()
            mp.start()
            player = mp
            _state.value = PlayerState(
                currentPath = file.absolutePath,
                isPlaying = true,
                positionMs = 0L,
                durationMs = mp.duration.toLong().coerceAtLeast(0L)
            )
            startTicker()
        } catch (e: Exception) {
            stopInternal(notify = true)
        }
    }

    fun pause() {
        val mp = player ?: return
        if (mp.isPlaying) mp.pause()
        _state.value = _state.value.copy(isPlaying = false, positionMs = safePosition(mp))
    }

    fun resume() {
        val mp = player ?: return
        mp.start()
        _state.value = _state.value.copy(isPlaying = true)
        startTicker()
    }

    fun toggle(file: File) {
        val current = _state.value
        when {
            current.currentPath != file.absolutePath -> play(file)
            current.isPlaying -> pause()
            player != null -> resume()
            else -> play(file)
        }
    }

    fun seekBy(deltaMs: Long) {
        val mp = player ?: return
        val duration = _state.value.durationMs
        val target = (safePosition(mp) + deltaMs).coerceIn(0L, duration)
        mp.seekTo(target.toInt())
        _state.value = _state.value.copy(positionMs = target)
    }

    fun stop() = stopInternal(notify = true)

    private fun stopInternal(notify: Boolean) {
        tickerJob?.cancel()
        tickerJob = null
        try {
            player?.stop()
        } catch (e: Exception) {
            // Already stopped.
        }
        player?.release()
        player = null
        if (notify) _state.value = PlayerState()
    }

    private fun safePosition(mp: MediaPlayer): Long =
        try {
            mp.currentPosition.toLong()
        } catch (e: Exception) {
            0L
        }

    private fun startTicker() {
        tickerJob?.cancel()
        tickerJob = scope.launch {
            while (true) {
                val mp = player ?: break
                if (_state.value.isPlaying) {
                    _state.value = _state.value.copy(positionMs = safePosition(mp))
                }
                delay(250)
            }
        }
    }
}
