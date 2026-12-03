/**
 * Metrolist Project (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.metrolist.music.ui.screens.wrapped

import android.content.Context
import android.net.ConnectivityManager
import android.net.Uri
import androidx.core.net.toUri
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import com.metrolist.music.R
import com.metrolist.music.constants.AudioQuality
import com.metrolist.music.utils.InnerTubeXPlayer
import com.metrolist.music.utils.dataStore
import com.metrolist.music.utils.get
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import timber.log.Timber
import java.util.concurrent.ConcurrentHashMap
import kotlin.coroutines.resume
import kotlin.math.cos
import kotlin.math.sin

/**
 * Música de fondo del Wrapped. Al cambiar de pantalla no corta en seco: la canción nueva
 * empieza en silencio y, cuando ya suena, se cruza con la anterior en un fundido de potencia
 * constante. Las direcciones de las canciones se resuelven por adelantado con [preload].
 */
class WrappedAudioService(
    private val context: Context,
) {
    private val scope = CoroutineScope(Dispatchers.Main + SupervisorJob())
    private val connectivityManager = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager

    /** Lo que suena (o va a sonar) ahora. */
    private var current: ExoPlayer? = null

    /** La canción anterior mientras se apaga. */
    private var fadingOut: ExoPlayer? = null
    private var playbackJob: Job? = null
    private var paused = false

    private val _isMuted = MutableStateFlow(false)
    val isMuted = _isMuted.asStateFlow()

    private val targetVolume get() = if (_isMuted.value) 0f else 1f

    private fun newPlayer(): ExoPlayer =
        ExoPlayer.Builder(context).build().apply {
            addListener(object : Player.Listener {
                override fun onPlayerError(error: androidx.media3.common.PlaybackException) {
                    Timber.tag("WrappedAudioService").e(error, "Player error")
                }
            })
        }

    fun toggleMute() {
        _isMuted.value = !_isMuted.value
        current?.volume = targetVolume
        fadingOut?.volume = 0f
    }

    /** Resuelve por adelantado las canciones del Wrapped para que los cambios no esperen a la red. */
    fun preload(songIds: Collection<String?>) {
        songIds.filterNotNull().distinct().forEach { id ->
            if (!uriCache.containsKey(id)) scope.launch { runCatching { getSongUri(id) } }
        }
    }

    suspend fun prepareTrack(songId: String?) {
        getSongUri(songId)
    }

    fun playTrack(songId: String?) {
        val mediaId = songId ?: FALLBACK_ID
        val playing = current
        if (playing?.currentMediaItem?.mediaId == mediaId) {
            if (!paused && !playing.isPlaying) playing.play()
            return
        }
        playbackJob?.cancel()

        val job = scope.launch(start = kotlinx.coroutines.CoroutineStart.LAZY) {
            // Un cambio rápido de pantalla deja dos reproductores: se apaga el que más suena y el otro se quita.
            val candidates = listOfNotNull(fadingOut, current)
            val keep = candidates.maxByOrNull { if (it.isPlaying) it.volume else -1f }
            candidates.filter { it !== keep }.forEach { it.release() }
            fadingOut = keep
            current = null

            try {
                val uri = getSongUri(songId)
                val next = newPlayer().apply {
                    setMediaItem(MediaItem.Builder().setUri(uri).setMediaId(mediaId).build())
                    volume = 0f
                    prepare()
                    seekTo(if (songId != null) START_POSITION_MS else 0L)
                }
                current = next
                withTimeoutOrNull(READY_TIMEOUT_MS) { next.awaitReady() }
                if (!paused) next.play()
                crossfade(from = fadingOut, to = next)
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                Timber.tag("WrappedAudioService").e(e, "Error during playback preparation")
            } finally {
                // Si otra pantalla tomó el relevo, ella decide qué hacer con lo que suena.
                if (playbackJob === coroutineContext[Job]) {
                    fadingOut?.release()
                    fadingOut = null
                }
            }
        }
        playbackJob = job
        job.start()
    }

    private suspend fun crossfade(from: ExoPlayer?, to: ExoPlayer) {
        val startVolume = from?.volume ?: 0f
        val steps = (CROSSFADE_MS / STEP_MS).toInt()
        for (step in 1..steps) {
            val (outVolume, inVolume) = crossfadeVolumes(step.toFloat() / steps, startVolume, targetVolume)
            from?.volume = outVolume
            to.volume = inVolume
            delay(STEP_MS)
        }
        to.volume = targetVolume
        from?.stop()
    }

    private suspend fun ExoPlayer.awaitReady() {
        if (playbackState == Player.STATE_READY) return
        suspendCancellableCoroutine { cont ->
            val listener = object : Player.Listener {
                override fun onPlaybackStateChanged(playbackState: Int) {
                    if (playbackState == Player.STATE_READY || playbackState == Player.STATE_ENDED) {
                        removeListener(this)
                        if (cont.isActive) cont.resume(Unit)
                    }
                }

                override fun onPlayerError(error: androidx.media3.common.PlaybackException) {
                    removeListener(this)
                    if (cont.isActive) cont.resume(Unit)
                }
            }
            addListener(listener)
            cont.invokeOnCancellation { removeListener(listener) }
        }
    }

    private suspend fun getSongUri(songId: String?): Uri {
        val fallbackUri = "android.resource://${context.packageName}/${R.raw.wrapped_theme}".toUri()
        if (songId == null) {
            Timber.tag("WrappedAudio").i("No song ID provided, using fallback audio.")
            return fallbackUri
        }
        uriCache[songId]?.let { return it }

        return try {
            val audioQuality = context.dataStore.get(com.metrolist.music.constants.AudioQualityKey).let { value ->
                if (value == "VERY_HIGH") AudioQuality.HIGH
                else AudioQuality.entries.find { it.name == value } ?: AudioQuality.AUTO
            }
            val playbackData = withContext(Dispatchers.IO) {
                InnerTubeXPlayer.playerResponseForPlayback(
                    videoId = songId,
                    audioQuality = audioQuality,
                    connectivityManager = connectivityManager,
                ).getOrNull()
            }
            val streamUrl = playbackData?.streamUrl
            if (streamUrl.isNullOrBlank()) {
                Timber.tag("WrappedAudio")
                    .w("Resolved URL for $songId is null or blank. Using fallback.")
                fallbackUri
            } else {
                streamUrl.toUri().also { uriCache[songId] = it }
            }
        } catch (e: Exception) {
            if (e is kotlinx.coroutines.CancellationException) throw e
            Timber.tag("WrappedAudio").e(e, "Failed to resolve URL for $songId. Using fallback.")
            fallbackUri
        }
    }

    fun pause() {
        paused = true
        current?.pause()
        fadingOut?.pause()
    }

    fun resume() {
        paused = false
        current?.play()
        fadingOut?.play()
    }

    fun release() {
        playbackJob?.cancel()
        current?.release()
        fadingOut?.release()
        current = null
        fadingOut = null
        Timber.tag("WrappedAudioService").d("Player released.")
    }

    companion object {
        private const val FALLBACK_ID = "fallback"
        private const val START_POSITION_MS = 30_000L
        private const val READY_TIMEOUT_MS = 8_000L
        const val CROSSFADE_MS = 1_800L
        private const val STEP_MS = 40L

        /** Direcciones ya resueltas, compartidas con la precarga de Inicio. */
        private val uriCache = ConcurrentHashMap<String, Uri>()

        /**
         * Volúmenes (sale, entra) en el punto [progress] (0..1) de un fundido de potencia constante,
         * que evita el bajón de volumen a mitad de un fundido lineal.
         */
        fun crossfadeVolumes(progress: Float, from: Float, target: Float): Pair<Float, Float> {
            val p = progress.coerceIn(0f, 1f) * (Math.PI.toFloat() / 2f)
            return (from * cos(p)) to (target * sin(p))
        }
    }
}
