package com.metrolist.music.utils.update

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ReleasesVegasTest {
    private val respuesta =
        """
        {
          "tag_name": "v0.2.0-3990",
          "name": "Vegas 0.2.0",
          "draft": false,
          "prerelease": false,
          "body": "Novedades",
          "published_at": "2026-12-02T10:00:00Z",
          "assets": [
            {"name": "SHA256SUMS.txt", "browser_download_url": "https://x/SHA256SUMS.txt", "size": 200},
            {"name": "Vegas-Android.apk", "browser_download_url": "https://x/Vegas-Android.apk", "size": 42},
            {"name": "Vegas-Windows.msi", "browser_download_url": "https://x/Vegas-Windows.msi", "size": 43}
          ]
        }
        """.trimIndent()

    @Test
    fun leeLaVersionPublicada() {
        val v = checkNotNull(ReleasesVegas.leer(respuesta))
        assertEquals("v0.2.0-3990", v.etiqueta)
        assertEquals("0.2.0", v.version)
        assertEquals(3990, v.codigo)
        assertEquals("Novedades", v.notas)
        assertEquals("https://x/Vegas-Android.apk", v.archivo(ReleasesVegas.APK)?.url)
        assertEquals(42L, v.archivo(ReleasesVegas.APK)?.bytes)
    }

    @Test
    fun descartaBorradoresPreviasYEtiquetasAjenas() {
        assertNull(ReleasesVegas.leer(respuesta.replace("\"draft\": false", "\"draft\": true")))
        assertNull(ReleasesVegas.leer(respuesta.replace("\"prerelease\": false", "\"prerelease\": true")))
        assertNull(ReleasesVegas.leer(respuesta.replace("v0.2.0-3990", "v1.2.3")))
    }

    @Test
    fun notasNulasQuedanVacias() {
        assertEquals("", ReleasesVegas.leer(respuesta.replace("\"Novedades\"", "null"))?.notas)
    }

    @Test
    fun comparaPorCodigo() {
        val v = ReleasesVegas.leer(respuesta)
        assertTrue(ReleasesVegas.hayActualizacion(3978, v))
        assertFalse(ReleasesVegas.hayActualizacion(3990, v))
        assertFalse(ReleasesVegas.hayActualizacion(4000, v))
        assertFalse(ReleasesVegas.hayActualizacion(1, null))
        val sinApk = ReleasesVegas.leer(respuesta.replace("Vegas-Android.apk", "otro.apk"))
        assertFalse(ReleasesVegas.hayActualizacion(1, sinApk))
    }

    @Test
    fun codigoDeEtiqueta() {
        assertEquals(3990, ReleasesVegas.codigoDeEtiqueta("v0.2.0-3990"))
        assertNull(ReleasesVegas.codigoDeEtiqueta("v0.2.0"))
    }

    @Test
    fun huellaDeSha256Sums() {
        val a = "a".repeat(64)
        val b = "B".repeat(64)
        val sumas = "$a  Vegas-Android.apk\n$b *dist/Vegas-Windows.msi\nbasura\n"
        assertEquals(a, ReleasesVegas.huellaEsperada(sumas, "Vegas-Android.apk"))
        assertEquals(b.lowercase(), ReleasesVegas.huellaEsperada(sumas, "Vegas-Windows.msi"))
        assertNull(ReleasesVegas.huellaEsperada(sumas, "otro.apk"))
        assertNull(ReleasesVegas.huellaEsperada("corta  Vegas-Android.apk", "Vegas-Android.apk"))
    }
}
