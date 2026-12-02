package com.metrolist.music.utils.update

import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

/** La huella del archivo descargado no coincide con la publicada en `SHA256SUMS.txt`. */
class HuellaIncorrectaException(archivo: String) : IOException("La huella de $archivo no coincide")

/**
 * Descargas de GitHub con `HttpURLConnection` (sin dependencias de Android). Todas las
 * funciones bloquean: llamarlas desde `Dispatchers.IO`.
 */
object DescargaVerificada {
    private const val AGENTE = "Vegas-Actualizador"

    fun leerTexto(url: String): String =
        abrir(url, aceptar = "application/vnd.github+json").useBody { it.readBytes().decodeToString() }

    fun ultimaVersion(): VersionPublicada? = ReleasesVegas.leer(leerTexto(ReleasesVegas.URL_ULTIMA))

    /**
     * Descarga [nombre] de [publicada] en [carpeta], comprueba su SHA-256 con el `SHA256SUMS.txt`
     * de la misma versión y devuelve el archivo. Si la huella no coincide lo borra y lanza
     * [HuellaIncorrectaException]. [progreso] recibe (bytes leídos, total o -1).
     */
    fun descargar(
        publicada: VersionPublicada,
        nombre: String,
        carpeta: File,
        progreso: (Long, Long) -> Unit = { _, _ -> },
    ): File {
        val archivo = publicada.archivo(nombre) ?: throw IOException("La versión no trae $nombre")
        val sumas = publicada.archivo(ReleasesVegas.SUMAS) ?: throw IOException("La versión no trae ${ReleasesVegas.SUMAS}")
        val esperada =
            ReleasesVegas.huellaEsperada(leerTexto(sumas.url), nombre)
                ?: throw IOException("${ReleasesVegas.SUMAS} no incluye $nombre")

        carpeta.mkdirs()
        val destino = File(carpeta, nombre)
        val parcial = File(carpeta, "$nombre.part")
        val sha = MessageDigest.getInstance("SHA-256")
        try {
            abrir(archivo.url).useBody { entrada ->
                val total = archivo.bytes
                var leidos = 0L
                parcial.outputStream().use { salida ->
                    val buffer = ByteArray(64 * 1024)
                    while (true) {
                        val n = entrada.read(buffer)
                        if (n < 0) break
                        salida.write(buffer, 0, n)
                        sha.update(buffer, 0, n)
                        leidos += n
                        progreso(leidos, total)
                    }
                }
            }
            val obtenida = sha.digest().joinToString("") { "%02x".format(it) }
            if (obtenida != esperada) throw HuellaIncorrectaException(nombre)
            destino.delete()
            if (!parcial.renameTo(destino)) throw IOException("No se pudo guardar $nombre")
            return destino
        } catch (e: Throwable) {
            parcial.delete()
            throw e
        }
    }

    private fun abrir(url: String, aceptar: String? = null): HttpURLConnection {
        val conexion = URL(url).openConnection() as HttpURLConnection
        conexion.instanceFollowRedirects = true
        conexion.connectTimeout = 15_000
        conexion.readTimeout = 30_000
        conexion.setRequestProperty("User-Agent", AGENTE)
        aceptar?.let { conexion.setRequestProperty("Accept", it) }
        val codigo = conexion.responseCode
        if (codigo !in 200..299) {
            conexion.disconnect()
            throw IOException("GitHub respondió $codigo")
        }
        return conexion
    }

    private inline fun <T> HttpURLConnection.useBody(bloque: (java.io.InputStream) -> T): T =
        try {
            inputStream.use(bloque)
        } finally {
            disconnect()
        }
}
