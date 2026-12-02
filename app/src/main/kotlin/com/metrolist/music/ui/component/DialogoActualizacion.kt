package com.metrolist.music.ui.component

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.metrolist.music.R
import com.metrolist.music.utils.update.ActualizacionApk
import com.metrolist.music.utils.update.EstadoActualizacion
import com.metrolist.music.utils.update.VersionPublicada

/**
 * Diálogo de versión nueva: notas, botón «Actualizar ahora» y el progreso de la descarga.
 * [onLater] se llama al pulsar «Ahora no» o al cerrar el diálogo sin actualizar.
 */
@Composable
fun DialogoActualizacion(
    publicada: VersionPublicada,
    onLater: () -> Unit,
    onClose: () -> Unit = onLater,
) {
    val context = LocalContext.current
    val estado by ActualizacionApk.estado.collectAsState()
    val descargando = estado is EstadoActualizacion.Descargando

    AlertDialog(
        onDismissRequest = { if (!descargando) onClose() },
        title = { Text(stringResource(R.string.update_available_title)) },
        text = {
            Column(
                modifier =
                    Modifier
                        .heightIn(max = 480.dp)
                        .verticalScroll(rememberScrollState()),
            ) {
                Text(
                    text = stringResource(R.string.update_available_message, publicada.version),
                    style = MaterialTheme.typography.bodyMedium,
                )
                EstadoActualizacionTexto(estado)
                Text(
                    text = stringResource(R.string.changelog),
                    style = MaterialTheme.typography.titleSmall,
                    modifier = Modifier.padding(top = 16.dp, bottom = 8.dp),
                )
                Text(
                    text = publicada.notas.ifBlank { stringResource(R.string.changelog_empty) },
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        },
        confirmButton = {
            TextButton(
                enabled = !descargando,
                onClick = { ActualizacionApk.actualizar(context, publicada) },
            ) {
                Text(stringResource(R.string.update_now))
            }
        },
        dismissButton = {
            TextButton(
                onClick = {
                    if (descargando) {
                        ActualizacionApk.cancelar()
                    } else {
                        ActualizacionApk.olvidar()
                        onLater()
                    }
                },
            ) {
                Text(stringResource(if (descargando) android.R.string.cancel else R.string.update_later))
            }
        },
    )
}

/** Progreso o resultado de la actualización, para el diálogo y la pantalla de Ajustes. */
@Composable
fun EstadoActualizacionTexto(estado: EstadoActualizacion) {
    when (estado) {
        EstadoActualizacion.Inactivo -> Unit
        is EstadoActualizacion.Descargando -> {
            Text(
                text = stringResource(R.string.update_downloading),
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(top = 12.dp, bottom = 4.dp),
            )
            val progreso = estado.progreso
            if (progreso != null) {
                LinearProgressIndicator(progress = { progreso }, modifier = Modifier.fillMaxWidth())
            } else {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }
        }
        EstadoActualizacion.FaltaPermiso -> Aviso(stringResource(R.string.update_allow_install), error = false)
        EstadoActualizacion.Instalando -> Aviso(stringResource(R.string.update_installing), error = false)
        is EstadoActualizacion.Error ->
            Aviso(
                if (estado.huellaIncorrecta) {
                    stringResource(R.string.update_checksum_failed)
                } else {
                    stringResource(R.string.update_failed, estado.detalle.orEmpty())
                },
                error = true,
            )
    }
}

@Composable
private fun Aviso(texto: String, error: Boolean) {
    Text(
        text = texto,
        style = MaterialTheme.typography.bodySmall,
        color = if (error) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(top = 12.dp),
    )
}
