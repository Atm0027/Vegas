package com.metrolist.music.recognition

import android.content.Intent
import androidx.navigation.NamedNavArgument
import androidx.navigation.NavType
import androidx.navigation.navArgument
import com.metrolist.music.MainActivity

internal const val RECOGNITION_ROUTE = "recognition?autoStart={autoStart}&requestId={requestId}"

internal fun recognitionArguments(): List<NamedNavArgument> =
    listOf(
        navArgument("autoStart") {
            type = NavType.BoolType
            defaultValue = false
        },
        // Distingue un toque nuevo de una pantalla restaurada, que conserva los argumentos.
        navArgument("requestId") {
            type = NavType.LongType
            defaultValue = 0L
        },
    )

/**
 * Recientes y la restauración de la actividad repiten el intent original, y eso volvería a encender
 * el micrófono sin que nadie lo haya pedido.
 */
internal fun Intent.requestsRecognitionStart(activityRestored: Boolean): Boolean =
    getBooleanExtra(MainActivity.EXTRA_AUTO_START_RECOGNITION, false) &&
        !activityRestored &&
        (flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY) == 0
