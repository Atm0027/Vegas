package com.metrolist.music.utils.update

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull

/** Un archivo adjunto a una versión publicada en GitHub. */
data class ArchivoVersion(
    val nombre: String,
    val url: String,
    val bytes: Long,
)

/** Una versión de Vegas publicada en GitHub Releases (etiqueta `vX.Y.Z-N`). */
data class VersionPublicada(
    val etiqueta: String,
    /** Parte semántica de la etiqueta, p. ej. `0.2.0`. */
    val version: String,
    /** Código de versión (`N` de la etiqueta), el mismo que `versionCode` del APK. */
    val codigo: Int,
    val notas: String,
    val fecha: String,
    val archivos: List<ArchivoVersion>,
) {
    fun archivo(nombre: String): ArchivoVersion? = archivos.firstOrNull { it.nombre == nombre }
}

/** Lectura de las versiones de Vegas publicadas en GitHub. Sin Android: se prueba con JUnit. */
object ReleasesVegas {
    const val URL_ULTIMA = "https://api.github.com/repos/Atm0027/Vegas/releases/latest"
    const val APK = "Vegas-Android.apk"
    const val SUMAS = "SHA256SUMS.txt"

    private val ETIQUETA = Regex("""^v(\d+\.\d+\.\d+)-(\d+)$""")
    private val json = Json { ignoreUnknownKeys = true }

    fun codigoDeEtiqueta(etiqueta: String): Int? =
        ETIQUETA.matchEntire(etiqueta.trim())?.groupValues?.get(2)?.toIntOrNull()

    /**
     * Lee la respuesta de `releases/latest`. Devuelve null si no es una versión de Vegas
     * utilizable: etiqueta con otro formato, borrador o versión previa.
     */
    fun leer(respuesta: String): VersionPublicada? {
        val raiz = json.parseToJsonElement(respuesta).jsonObject
        if (raiz.bool("draft") || raiz.bool("prerelease")) return null
        val etiqueta = raiz.texto("tag_name") ?: return null
        val partes = ETIQUETA.matchEntire(etiqueta.trim()) ?: return null
        val archivos =
            raiz["assets"]?.jsonArray.orEmpty().mapNotNull { elemento ->
                val a = elemento.jsonObject
                val nombre = a.texto("name") ?: return@mapNotNull null
                val url = a.texto("browser_download_url") ?: return@mapNotNull null
                ArchivoVersion(nombre, url, a["size"]?.jsonPrimitive?.longOrNull ?: -1L)
            }
        return VersionPublicada(
            etiqueta = etiqueta.trim(),
            version = partes.groupValues[1],
            codigo = partes.groupValues[2].toInt(),
            notas = raiz.texto("body").orEmpty(),
            fecha = raiz.texto("published_at").orEmpty(),
            archivos = archivos,
        )
    }

    fun hayActualizacion(codigoInstalado: Int, publicada: VersionPublicada?): Boolean =
        publicada != null && publicada.codigo > codigoInstalado && publicada.archivo(APK) != null

    /**
     * Busca la huella de [archivo] en un `SHA256SUMS.txt` (formato de `sha256sum`:
     * `huella  nombre` o `huella *nombre`). Devuelve la huella en minúsculas.
     */
    fun huellaEsperada(sumas: String, archivo: String): String? =
        sumas.lineSequence()
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .mapNotNull { linea ->
                val partes = linea.split(Regex("\\s+"), limit = 2)
                if (partes.size != 2) return@mapNotNull null
                val nombre = partes[1].removePrefix("*").substringAfterLast('/')
                val huella = partes[0].lowercase()
                huella.takeIf { nombre == archivo && it.matches(Regex("[0-9a-f]{64}")) }
            }.firstOrNull()

    private fun JsonObject.texto(clave: String): String? = this[clave]?.jsonPrimitive?.contentOrNull

    private fun JsonObject.bool(clave: String): Boolean = this[clave]?.jsonPrimitive?.booleanOrNull == true
}
