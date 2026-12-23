/**
 * Vegas desktop: every user-visible text, in Spanish (personal app, no translations).
 * Licensed under GPL-3.0
 */

package dev.alextorres.vegas.desktop.ui

import dev.alextorres.vegas.desktop.playback.SleepState
import kotlin.math.roundToInt

object Strings {
    const val APP_NAME = "Vegas"
    const val HOME = "Inicio"
    const val SEARCH = "Buscar"
    const val LIBRARY = "Biblioteca"
    const val SETTINGS = "Ajustes"
    const val SEARCH_HINT = "Busca canciones, artistas, álbumes…"
    const val SONGS = "Canciones"
    const val ALBUMS = "Álbumes"
    const val ARTISTS = "Artistas"
    const val PLAYLISTS = "Listas"
    const val ALL = "Todo"
    const val PLAY = "Reproducir"
    const val PAUSE = "Pausa"
    const val SHUFFLE = "Aleatorio"
    const val NEXT = "Siguiente"
    const val PREVIOUS = "Anterior"
    const val REPEAT = "Repetir"
    const val QUEUE = "Cola"
    const val VOLUME = "Volumen"
    const val CLOSE_PLAYER = "Cerrar reproductor"
    const val PLAY_NEXT = "Reproducir siguiente"
    const val ADD_TO_QUEUE = "Añadir a la cola"
    const val ADD_TO_PLAYLIST = "Añadir a una lista…"
    const val REMOVE_FROM_PLAYLIST = "Quitar de la lista"
    const val REMOVE_FROM_QUEUE = "Quitar de la cola"
    const val NEW_PLAYLIST = "Nueva lista"
    const val PLAYLIST_NAME = "Nombre de la lista"
    const val RENAME = "Cambiar nombre"
    const val DELETE = "Eliminar"
    const val PIN = "Fijar"
    const val UNPIN = "Dejar de fijar"
    const val CANCEL = "Cancelar"
    const val SAVE = "Guardar"
    const val CREATE = "Crear"
    const val DONE = "Hecho"
    const val ADD = "Añadir"
    const val ALREADY_IN_PLAYLIST = "Ya está en la lista"
    const val ADD_ANYWAY = "Añadir igualmente"
    const val SKIP = "Omitir"
    const val NOTHING_PLAYING = "Nada en reproducción"
    const val EMPTY_LIBRARY = "Aún no tienes listas"
    const val IMPORT_PLAYLISTS = "Importar"
    const val EMPTY_PLAYLIST = "Esta lista está vacía"
    const val NO_RESULTS = "Sin resultados"
    const val LOAD_ERROR = "No se ha podido cargar. Comprueba la conexión."
    const val RETRY = "Reintentar"
    const val GRID = "Cuadrícula"
    const val LIST = "Lista"
    const val PURE_BLACK = "Negro puro"
    const val ICON_COLOR = "Icono de Vegas"
    const val ICON_COLOR_NOTE = "Cambia en la ventana, la barra de tareas y junto al reloj. El acceso directo se queda en coral."
    const val ICON_CORAL = "Coral"
    const val ICON_RED = "Rojo"
    const val ICON_VIOLET = "Violeta"
    const val ICON_BLUE = "Azul"
    const val ICON_TURQUOISE = "Turquesa"
    const val ICON_GREEN = "Verde"
    const val ICON_WHITE = "Blanco"
    const val DYNAMIC_COLOR = "Color según la carátula"
    const val AUDIO_QUALITY = "Calidad de audio"
    const val QUALITY_HIGH = "Alta"
    const val QUALITY_LOW = "Baja"
    const val QUALITY_AUTO = "Automática"
    const val HIDE_EXPLICIT = "Ocultar contenido explícito"
    const val HIDE_VIDEO_SONGS = "Ocultar canciones de vídeo"

    /** YouTube sends search section titles in English; show them like the phone does. */
    fun searchSection(title: String) =
        when (title) {
            com.metrolist.innertube.YouTubeConstants.DEFAULT_TOP_RESULT -> "Mejor resultado"
            com.metrolist.innertube.YouTubeConstants.DEFAULT_OTHER_RESULTS -> "Otros"
            "Songs" -> SONGS
            "Videos" -> "Vídeos"
            "Albums" -> ALBUMS
            "Artists" -> ARTISTS
            "Playlists" -> PLAYLISTS
            "Profiles" -> "Perfiles"
            else -> title
        }

    const val DOWNLOAD = "Descargar"
    const val DOWNLOADED = "Descargada"
    const val DELETE_DOWNLOAD = "Borrar descarga"
    const val REMOVE_DOWNLOAD = "Quitar descarga"
    const val DELETE_FILES_TOO = "Borrar también los archivos"
    const val DELETE_FILES_EXPLAIN = "Solo se borran las canciones que no estén en otra lista descargada. Van a la Papelera."
    const val DOWNLOADS = "Descargas"
    const val DOWNLOAD_FOLDER = "Carpeta"
    const val CHANGE_FOLDER = "Cambiar carpeta"
    const val CHANGE_FOLDER_NOTE = "Lo ya descargado se queda donde está; lo nuevo va a la carpeta nueva."
    const val SCAN_FOLDER = "Buscar descargas en la carpeta"
    const val RETRY_DOWNLOADS = "Reintentar"
    const val QUEUED = "En cola para descargar"

    fun removeDownloadTitle(name: String) = "¿Quitar la descarga de «$name»?"

    fun downloading(done: Int, total: Int) = "Descargando $done de $total"

    fun willRedownload(playlist: String) = "Se volverá a descargar porque está en «$playlist»"

    fun downloadQueued(n: Int) = if (n == 1) "Se descargará 1 canción" else "Se descargarán $n canciones"

    fun scanResult(n: Int) = if (n == 0) "No hay descargas nuevas en la carpeta" else if (n == 1) "1 descarga encontrada" else "$n descargas encontradas"

    fun downloadStats(count: Int, bytes: Long) = "${songCount(count)} · ${"%.1f".format(bytes / 1_048_576.0)} MB"

    fun downloadActivity(active: Int, failed: Int) =
        listOfNotNull(
            active.takeIf { it > 0 }?.let { "Descargando: $it" },
            failed.takeIf { it > 0 }?.let { if (it == 1) "1 no se ha podido descargar" else "$it no se han podido descargar" },
        ).joinToString(" · ")

    const val PHONE_SYNC = "Vegas en el móvil"
    const val PAIR_PHONE = "Vincular un móvil"
    const val UNPAIR = "Desvincular"
    const val PAIR_EXPLAIN = "Vincula el móvil para que tus listas y ajustes se pongan al día solos cuando estéis en el mismo wifi de casa."
    const val PAIR_INSTRUCTIONS = "En el móvil: Ajustes → Vegas para PC → elige este PC y escribe el código."

    fun expiresIn(seconds: Long) = "Caduca en ${seconds / 60}:${"%02d".format(seconds % 60)}"

    fun lastSync(secondsAgo: Long?) =
        when {
            secondsAgo == null -> "Aún sin sincronizar"
            secondsAgo < 60 -> "Sincronizado hace un momento"
            secondsAgo < 3600 -> "Sincronizado hace ${secondsAgo / 60} min"
            else -> "Sincronizado hace ${secondsAgo / 3600} h"
        }

    fun songCount(n: Int) = if (n == 1) "1 canción" else "$n canciones"

    fun deleteConfirm(name: String) = "¿Eliminar la lista «$name»?"

    fun added(n: Int, playlist: String) = if (n == 1) "Añadida a «$playlist»" else "$n canciones añadidas a «$playlist»"

    const val BACK = "Atrás"
    const val YOUR_PLAYLISTS = "Tus listas"
    const val COLLAPSE_SIDEBAR = "Plegar panel"
    const val EXPAND_SIDEBAR = "Desplegar panel"
    const val CLEAR = "Borrar"
    const val SEARCH_SHORTCUT = "Ctrl F"
    const val SEARCH_EMPTY = "Escribe arriba lo que quieras escuchar"
    const val LYRICS = "Letra"
    const val NO_LYRICS = "No hay letra para esta canción"
    const val MINI_PLAYER = "Minirreproductor"
    const val CLOSE_MINI = "Cerrar minirreproductor"
    const val BACK_TO_VEGAS = "Volver a Vegas"
    const val FULL_SCREEN = "Pantalla completa"
    const val EXIT_FULL_SCREEN = "Salir de pantalla completa"
    const val MUTE = "Silenciar"
    const val UNMUTE = "Quitar silencio"
    const val POSITION = "Posición"
    const val OPEN_PLAYER = "Abrir reproductor"
    const val MORE_OPTIONS = "Más opciones"
    const val NOW_PLAYING = "Sonando"
    const val COLUMN_TITLE = "Título"
    const val COLUMN_ALBUM = "Álbum"
    const val COLUMN_TIME = "Tiempo"
    const val FILTER_PLAYLIST = "Buscar en la lista"
    const val PLAYLIST = "Lista"
    const val PINNED_PLAYLIST = "Lista fijada"
    const val ALBUM = "Álbum"
    const val ARTIST = "Artista"
    const val ONLINE_PLAYLIST = "Lista de YouTube Music"

    const val MORE = "Más"
    const val CLOSE = "Cerrar"
    const val OPEN_VEGAS = "Abrir Vegas"
    const val QUIT = "Salir"
    const val CLOSE_TO_TRAY = "Al cerrar la ventana, seguir junto al reloj"
    const val CLOSE_TO_TRAY_NOTE = "La música no se corta. Para salir del todo, clic derecho en el icono de Vegas junto al reloj."
    const val STILL_RUNNING = "Vegas sigue abierto junto al reloj. Para salir, clic derecho en su icono."
    const val EQUALIZER = "Ecualizador"
    const val EQUALIZER_OFF = "Apagado"
    const val EQUALIZER_CUSTOM = "A tu gusto"
    const val SLEEP_TIMER = "Temporizador de apagado"
    const val SLEEP_EXPLAIN = "La música se irá apagando y se pondrá en pausa."
    const val SLEEP_END_OF_SONG = "Al acabar la canción"
    const val SLEEP_CANCEL = "Quitar temporizador"

    fun minutes(n: Int) = "$n min"

    /** Null when the timer is off. */
    fun sleepStatus(state: SleepState): String? =
        when (state) {
            SleepState.Off -> null
            SleepState.EndOfSong -> "Se parará al acabar la canción"
            is SleepState.Running -> if (state.remainingMs <= 60_000) "Se parará en menos de 1 min" else "Se parará en ${(state.remainingMs + 59_999) / 60_000} min"
        }

    fun frequency(hz: Int) = if (hz >= 1_000) "${hz / 1_000} kHz" else "$hz Hz"

    fun decibels(gain: Float) = gain.roundToInt().let { if (it > 0) "+$it" else "$it" }

    fun playItem(name: String) = "Reproducir $name"

    fun greeting(hour: Int) =
        when (hour) {
            in 6..13 -> "Buenos días"
            in 14..20 -> "Buenas tardes"
            else -> "Buenas noches"
        }
}
