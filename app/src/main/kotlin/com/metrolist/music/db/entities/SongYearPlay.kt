/**
 * Metrolist Project (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.metrolist.music.db.entities

/** Tiempo escuchado de una canción en un periodo, con el año de la canción o, si no lo tiene, el de su álbum. */
data class SongYearPlay(
    val songId: String,
    val albumId: String?,
    val year: Int?,
    val playTime: Long,
)
