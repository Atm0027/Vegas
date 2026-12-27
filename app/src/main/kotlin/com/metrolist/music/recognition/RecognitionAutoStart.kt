package com.metrolist.music.recognition

import android.content.Intent
import android.os.SystemClock
import androidx.navigation.NavController
import com.metrolist.music.MainActivity
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.getAndUpdate

// Sin argumentos: MainActivity es exportada y Navigation acepta rutas externas, así que nada de lo
// que llegue por la ruta o por el intent puede encender el micrófono.
internal const val RECOGNITION_ROUTE = "recognition"

/**
 * Permiso de un solo uso para que la pantalla de reconocimiento empiece a escuchar. Vive solo en la
 * memoria del proceso: otra app no puede crearlo y restaurar la pantalla no lo repite.
 */
internal object RecognitionStartRequest {
    const val VALIDITY_MS = 30_000L

    private val _requestedAt = MutableStateFlow<Long?>(null)
    val requestedAt: StateFlow<Long?> = _requestedAt.asStateFlow()

    fun request(now: Long = SystemClock.elapsedRealtime()) {
        _requestedAt.value = now
    }

    /** Retira la petición y dice si seguía vigente. */
    fun consume(now: Long = SystemClock.elapsedRealtime()): Boolean {
        val requestedAt = _requestedAt.getAndUpdate { null } ?: return false
        return now - requestedAt in 0..VALIDITY_MS
    }
}

/** Abre la pantalla de reconocimiento, sin escuchar: cualquier app puede enviar este intent. */
internal fun openRecognitionFromIntent(
    intent: Intent,
    navController: NavController,
) {
    if (intent.action != MainActivity.ACTION_RECOGNITION) return
    intent.action = null
    navController.navigate(RECOGNITION_ROUTE) {
        launchSingleTop = true
    }
}
