package com.metrolist.music.utils.update

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import androidx.core.net.toUri
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import timber.log.Timber
import java.io.File

/** Estado de la descarga e instalación de una versión nueva. */
sealed interface EstadoActualizacion {
    data object Inactivo : EstadoActualizacion

    /** [progreso] entre 0 y 1, o null si no se conoce el tamaño. */
    data class Descargando(val progreso: Float?) : EstadoActualizacion

    /** Android no deja a Vegas instalar apps: se abrió el ajuste para permitirlo. */
    data object FaltaPermiso : EstadoActualizacion

    /** Se abrió el instalador de Android. */
    data object Instalando : EstadoActualizacion

    data class Error(val huellaIncorrecta: Boolean, val detalle: String?) : EstadoActualizacion
}

/**
 * Descarga `Vegas-Android.apk` de la versión publicada, comprueba su SHA-256 y abre el
 * instalador de Android. La descarga sigue aunque se cierre el diálogo que la pidió.
 */
object ActualizacionApk {
    private val alcance = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var trabajo: Job? = null

    private val _estado = MutableStateFlow<EstadoActualizacion>(EstadoActualizacion.Inactivo)
    val estado: StateFlow<EstadoActualizacion> = _estado.asStateFlow()

    fun actualizar(context: Context, publicada: VersionPublicada) {
        if (trabajo?.isActive == true) return
        val app = context.applicationContext
        if (!puedeInstalar(app)) {
            _estado.value = EstadoActualizacion.FaltaPermiso
            abrirPermiso(app)
            return
        }
        _estado.value = EstadoActualizacion.Descargando(null)
        trabajo =
            alcance.launch {
                try {
                    val carpeta = File(app.cacheDir, "actualizacion")
                    carpeta.listFiles()?.forEach { it.delete() }
                    val apk =
                        DescargaVerificada.descargar(publicada, ReleasesVegas.APK, carpeta) { leidos, total ->
                            ensureActive()
                            _estado.value =
                                EstadoActualizacion.Descargando(
                                    if (total > 0) (leidos.toFloat() / total).coerceIn(0f, 1f) else null,
                                )
                        }
                    abrirInstalador(app, apk)
                    _estado.value = EstadoActualizacion.Instalando
                } catch (e: kotlinx.coroutines.CancellationException) {
                    _estado.value = EstadoActualizacion.Inactivo
                    throw e
                } catch (e: Exception) {
                    Timber.w(e, "No se pudo actualizar Vegas")
                    _estado.value = EstadoActualizacion.Error(e is HuellaIncorrectaException, e.message)
                }
            }
    }

    fun cancelar() {
        trabajo?.cancel()
        _estado.value = EstadoActualizacion.Inactivo
    }

    /** Vuelve a [EstadoActualizacion.Inactivo] tras un error o tras abrir el instalador. */
    fun olvidar() {
        if (trabajo?.isActive != true) _estado.value = EstadoActualizacion.Inactivo
    }

    private fun puedeInstalar(context: Context): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.O || context.packageManager.canRequestPackageInstalls()

    private fun abrirPermiso(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val intent =
            Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, "package:${context.packageName}".toUri())
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        try {
            context.startActivity(intent)
        } catch (e: ActivityNotFoundException) {
            Timber.w(e, "Sin pantalla para permitir instalar apps")
        }
    }

    private fun abrirInstalador(context: Context, apk: File) {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.FileProvider", apk)
        val intent =
            Intent(Intent.ACTION_VIEW)
                .setDataAndType(uri, "application/vnd.android.package-archive")
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
    }
}
