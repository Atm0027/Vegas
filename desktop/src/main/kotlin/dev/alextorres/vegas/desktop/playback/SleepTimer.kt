/**
 * Vegas desktop: pauses the music after a while, with a soft fade, or when the current song ends.
 * Licensed under GPL-3.0
 */

package dev.alextorres.vegas.desktop.playback

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

sealed interface SleepState {
    data object Off : SleepState

    data class Running(val remainingMs: Long) : SleepState

    data object EndOfSong : SleepState
}

class SleepTimer(
    private val scope: CoroutineScope,
    private val pause: () -> Unit,
    /** Multiplies the volume, from 1 (normal) down to 0. */
    private val setFade: (Float) -> Unit,
    private val now: () -> Long = System::currentTimeMillis,
) {
    private val _state = MutableStateFlow<SleepState>(SleepState.Off)
    val state: StateFlow<SleepState> = _state.asStateFlow()
    private var job: Job? = null

    fun start(minutes: Int) {
        cancel()
        val end = now() + minutes * 60_000L
        _state.value = SleepState.Running(end - now())
        job = scope.launch {
            // The clock is read every time, so a PC that slept meanwhile does not stretch the wait.
            while (true) {
                val left = end - now()
                if (left <= 0) break
                _state.value = SleepState.Running(left)
                setFade((left.toFloat() / FADE_MS).coerceAtMost(1f))
                delay(minOf(left, if (left <= FADE_MS) FADE_STEP_MS else TICK_MS))
            }
            _state.value = SleepState.Off
            pause()
            setFade(1f)
        }
    }

    fun stopAtEndOfSong() {
        cancel()
        _state.value = SleepState.EndOfSong
    }

    fun cancel() {
        job?.cancel()
        job = null
        _state.value = SleepState.Off
        setFade(1f)
    }

    /** The player asks when a song ends; true once if it has to stop there. */
    fun consumeEndOfSong(): Boolean = (_state.value == SleepState.EndOfSong).also { if (it) cancel() }

    companion object {
        val OPTIONS = listOf(15, 30, 45, 60, 90)
        const val FADE_MS = 20_000L
        private const val FADE_STEP_MS = 100L
        private const val TICK_MS = 1_000L
    }
}
