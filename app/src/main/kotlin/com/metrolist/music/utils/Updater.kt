/**
 * Metrolist Project (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.metrolist.music.utils

import com.metrolist.music.BuildConfig
import com.metrolist.music.utils.update.DescargaVerificada
import com.metrolist.music.utils.update.ReleasesVegas
import com.metrolist.music.utils.update.VersionPublicada
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Busca la última versión de Vegas publicada en GitHub Releases. */
object Updater {
    var lastCheckTime = -1L
        private set

    private var cachedRelease: VersionPublicada? = null

    private const val CHECK_INTERVAL_MILLIS = 6 * 60 * 60 * 1000L // 6 horas

    /**
     * Devuelve la última versión publicada y si es más nueva que la instalada. Sin [forceRefresh]
     * reutiliza la respuesta anterior durante 6 horas.
     */
    suspend fun checkForUpdate(forceRefresh: Boolean = false): Result<Pair<VersionPublicada?, Boolean>> =
        withContext(Dispatchers.IO) {
            runCatching {
                val reciente = System.currentTimeMillis() - lastCheckTime < CHECK_INTERVAL_MILLIS
                val publicada =
                    if (!forceRefresh && reciente && lastCheckTime > 0) {
                        cachedRelease
                    } else {
                        DescargaVerificada.ultimaVersion().also {
                            cachedRelease = it
                            lastCheckTime = System.currentTimeMillis()
                        }
                    }
                publicada to ReleasesVegas.hayActualizacion(BuildConfig.VERSION_CODE, publicada)
            }
        }

    fun getCachedLatestRelease(): VersionPublicada? = cachedRelease

    /** La versión pendiente de instalar, si la última comprobación encontró una. */
    fun getCachedUpdate(): VersionPublicada? =
        cachedRelease?.takeIf { ReleasesVegas.hayActualizacion(BuildConfig.VERSION_CODE, it) }
}
