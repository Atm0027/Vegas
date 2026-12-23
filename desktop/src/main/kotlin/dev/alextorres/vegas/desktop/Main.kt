/**
 * Vegas for Windows: wires playback, library, downloads and settings, then opens the window.
 * Licensed under GPL-3.0
 */

package dev.alextorres.vegas.desktop

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerButton
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.onPointerEvent
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Notification
import androidx.compose.ui.window.Tray
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.WindowPlacement
import androidx.compose.ui.window.WindowPosition
import androidx.compose.ui.window.application
import androidx.compose.ui.window.isTraySupported
import androidx.compose.ui.window.rememberTrayState
import androidx.compose.ui.window.rememberWindowState
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.compose.setSingletonImageLoaderFactory
import coil3.network.okhttp.OkHttpNetworkFetcherFactory
import com.metrolist.innertube.YouTube
import com.metrolist.innertube.models.WatchEndpoint
import com.metrolist.innertube.models.YouTubeLocale
import com.metrolist.innertube.models.filterPodcasts
import dev.alextorres.vegas.desktop.control.CONTROL_PORT
import dev.alextorres.vegas.desktop.control.ControlLog
import dev.alextorres.vegas.desktop.control.ControlServerDeps
import dev.alextorres.vegas.desktop.control.ControlToken
import dev.alextorres.vegas.desktop.control.DesktopControl
import dev.alextorres.vegas.desktop.control.YouTubeCatalog
import dev.alextorres.vegas.desktop.control.startControlServer
import dev.alextorres.vegas.desktop.db.Library
import dev.alextorres.vegas.desktop.db.openDatabase
import dev.alextorres.vegas.desktop.lyrics.LyricsRepository
import dev.alextorres.vegas.desktop.lyrics.rememberLyrics
import dev.alextorres.vegas.desktop.offline.DownloadManager
import dev.alextorres.vegas.desktop.offline.OfflineFolder
import dev.alextorres.vegas.desktop.offline.OfflineLibrary
import dev.alextorres.vegas.desktop.offline.SongDownloader
import dev.alextorres.vegas.desktop.playback.AudioEngine
import dev.alextorres.vegas.desktop.playback.PlayerController
import dev.alextorres.vegas.desktop.playback.QueueStore
import dev.alextorres.vegas.desktop.playback.SleepTimer
import dev.alextorres.vegas.desktop.playback.StreamResolver
import dev.alextorres.vegas.desktop.playback.toTrack
import dev.alextorres.vegas.desktop.recents.Recents
import dev.alextorres.vegas.desktop.settings.AudioQualitySetting
import dev.alextorres.vegas.desktop.settings.DesktopSettings
import dev.alextorres.vegas.desktop.settings.WindowBounds
import dev.alextorres.vegas.desktop.sync.SyncService
import dev.alextorres.vegas.desktop.system.LaunchOptions
import dev.alextorres.vegas.desktop.system.MediaKey
import dev.alextorres.vegas.desktop.system.MediaKeys
import dev.alextorres.vegas.desktop.system.SingleInstance
import dev.alextorres.vegas.desktop.system.TitleBar
import dev.alextorres.vegas.desktop.ui.AppShell
import dev.alextorres.vegas.desktop.playback.Track
import dev.alextorres.vegas.desktop.ui.MiniPlayerWindow
import dev.alextorres.vegas.desktop.ui.Navigator
import dev.alextorres.vegas.desktop.ui.PlayerPanel
import dev.alextorres.vegas.desktop.ui.SearchState
import dev.alextorres.vegas.desktop.ui.Shortcut
import dev.alextorres.vegas.desktop.ui.ShortcutKeys
import dev.alextorres.vegas.desktop.ui.Strings
import dev.alextorres.vegas.desktop.ui.dialogs.AddToPlaylistDialog
import dev.alextorres.vegas.desktop.ui.dialogs.EqualizerDialog
import dev.alextorres.vegas.desktop.ui.dialogs.SleepTimerDialog
import dev.alextorres.vegas.desktop.ui.screens.LocalVegas
import dev.alextorres.vegas.desktop.ui.screens.ScreenContent
import dev.alextorres.vegas.desktop.ui.screens.VegasDeps
import dev.alextorres.vegas.desktop.ui.player.BarActions
import dev.alextorres.vegas.desktop.ui.player.MiniPlayer
import dev.alextorres.vegas.desktop.ui.player.PlayerActions
import dev.alextorres.vegas.desktop.ui.player.PlayerTab
import dev.alextorres.vegas.desktop.ui.theme.BackdropColors
import dev.alextorres.vegas.desktop.ui.theme.VegasTheme
import dev.alextorres.vegas.desktop.ui.theme.rememberArtworkColors
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.dropWhile
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.nio.file.Files
import java.nio.file.Path
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import com.metrolist.innertubex.extraction.AudioQuality as InnerTubeXAudioQuality

/** %APPDATA%\Vegas: database, settings, saved queue, unfinished downloads, crash reports and the control token. */
val dataDir: Path = Path.of(System.getenv("APPDATA") ?: System.getProperty("user.home"), "Vegas")

private fun installCrashLog() {
    val dir = dataDir.resolve("crashes")
    val previous = Thread.getDefaultUncaughtExceptionHandler()
    Thread.setDefaultUncaughtExceptionHandler { thread, error ->
        runCatching {
            Files.createDirectories(dir)
            val name = "crash-" + LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss")) + ".txt"
            Files.writeString(dir.resolve(name), "${thread.name}\n${error.stackTraceToString()}")
            // Keep the last five reports, like CrashLogStore on the phone.
            Files.list(dir).use { files -> files.sorted(Comparator.reverseOrder()).skip(5).forEach(Files::delete) }
        }
        previous?.uncaughtException(thread, error)
    }
}

@OptIn(ExperimentalComposeUiApi::class)
fun main(args: Array<String>) {
    val options = LaunchOptions.parse(args)
    val tokenFile = dataDir.resolve("control.token")
    if (!SingleInstance.acquire(dataDir.resolve("vegas.lock"))) {
        // Already running: a silent launch (JARVIS) has nothing to do; a normal one shows the window.
        if (!options.silent) {
            SingleInstance.showRunning(CONTROL_PORT, runCatching { Files.readString(tokenFile).trim() }.getOrNull())
                ?.let { ControlLog(dataDir.resolve("control.log")).write("No se pudo mostrar la ventana de Vegas: $it") }
        }
        return
    }
    installCrashLog()
    YouTube.locale = YouTubeLocale(gl = "ES", hl = "es")
    val settings = DesktopSettings(dataDir.resolve("settings.json"))
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    val engine = AudioEngine().apply {
        volume = settings.flow.value.volume
        equalizer = settings.flow.value.equalizer
    }
    val resolver = StreamResolver.live {
        when (settings.flow.value.audioQuality) {
            AudioQualitySetting.HIGH -> InnerTubeXAudioQuality.HIGH
            AudioQualitySetting.LOW -> InnerTubeXAudioQuality.LOW
            AudioQualitySetting.AUTO -> InnerTubeXAudioQuality.AUTO
        }
    }
    val database = openDatabase(dataDir.resolve("vegas.db"))
    val library = Library(database)
    val importer = dev.alextorres.vegas.desktop.importer.DesktopImport(library, scope, dataDir)
    val offline = OfflineLibrary(database, scope, folder = {
        settings.flow.value.downloadDir?.let { Path.of(it) } ?: OfflineFolder.defaultDir()
    })
    val controller = PlayerController(
        scope = scope,
        resolver = resolver,
        engine = engine,
        related = { track ->
            YouTube.next(WatchEndpoint(videoId = track.id, playlistId = "RDAMVM${track.id}"))
                .getOrNull()?.items.orEmpty().filterPodcasts().map { it.toTrack() }
        },
        store = QueueStore(dataDir.resolve("queue.json")),
        offline = offline,
    )
    val sleepTimer = SleepTimer(scope, pause = controller::pause, setFade = { engine.fade = it })
    controller.stopAfterSong = sleepTimer::consumeEndOfSong
    val downloader = SongDownloader(StreamResolver.downloadSource(), offline, dataDir.resolve("downloads-tmp"))
    val downloads = DownloadManager(scope, offline, downloader::download)
    scope.launch {
        runCatching { offline.scan() }
        downloads.start()
    }
    scope.launch { controller.state.collect { downloads.setStreaming(it.isPlaying && !it.local) } }
    val lyricsRepository = LyricsRepository.live(dataDir.resolve("lyrics"))
    val recents = Recents(dataDir.resolve("recents.json"))
    val sync = runCatching { SyncService(dataDir, database, library, settings) }.getOrNull()
    // The window may still be hidden (silent start); asking for it bumps this.
    val showRequests = MutableStateFlow(0)
    val controlLog = ControlLog(dataDir.resolve("control.log"))
    val controlServer = runCatching { ControlToken.loadOrCreate(tokenFile) }
        .onFailure { controlLog.write("No se pudo crear control.token: ${it.message}") }
        .getOrNull()
        ?.let { token ->
            val control = DesktopControl(
                controller = controller,
                library = library,
                catalog = YouTubeCatalog({ settings.flow.value.hideExplicit }, { settings.flow.value.hideVideoSongs }),
                volume = { settings.flow.value.volume },
                applyVolume = { v ->
                    engine.volume = v
                    settings.update { it.copy(volume = v) }
                },
                onShow = { showRequests.update { it + 1 } },
                main = Dispatchers.Main,
            )
            startControlServer(ControlServerDeps(control, token, log = controlLog))
        }
    val mediaKeys = MediaKeys { key ->
        when (key) {
            MediaKey.PLAY_PAUSE -> controller.togglePlay()
            MediaKey.NEXT -> controller.next()
            MediaKey.PREVIOUS -> controller.previous()
            MediaKey.STOP -> if (controller.state.value.isPlaying) controller.togglePlay()
        }
    }

    application {
        setSingletonImageLoaderFactory { context ->
            ImageLoader.Builder(context).components { add(OkHttpNetworkFetcherFactory()) }.build()
        }
        val saved = settings.flow.value.windowBounds
        val windowState = rememberWindowState(
            size = saved?.let { DpSize(it.width.dp, it.height.dp) } ?: DpSize(1280.dp, 800.dp),
            position = saved?.let { WindowPosition(it.x.dp, it.y.dp) } ?: WindowPosition.PlatformDefault,
            placement = if (saved?.maximized == true) WindowPlacement.Maximized else WindowPlacement.Floating,
        )
        var windowVisible by remember { mutableStateOf(!options.silent) }
        val showCount by showRequests.collectAsState()
        LaunchedEffect(showCount) { if (showCount > 0) windowVisible = true }
        val show: () -> Unit = { showRequests.update { it + 1 } }
        fun bounds() = WindowBounds(
            windowState.position.x.value.toInt(),
            windowState.position.y.value.toInt(),
            windowState.size.width.value.toInt(),
            windowState.size.height.value.toInt(),
            windowState.placement == WindowPlacement.Maximized,
        )
        // The window as it was before full screen: what to go back to, and what to remember on exit.
        var beforeFullScreen by remember { mutableStateOf<WindowBounds?>(null) }
        val fullScreen = windowState.placement == WindowPlacement.Fullscreen
        val toggleFullScreen: () -> Unit = {
            if (windowState.placement == WindowPlacement.Fullscreen) {
                windowState.placement = if (beforeFullScreen?.maximized == true) WindowPlacement.Maximized else WindowPlacement.Floating
            } else {
                beforeFullScreen = bounds()
                windowState.placement = WindowPlacement.Fullscreen
            }
        }
        val quit: () -> Unit = {
            settings.update { it.copy(windowBounds = beforeFullScreen?.takeIf { fullScreen } ?: bounds()) }
            controller.persist()
            controlServer?.stop(200, 1_000)
            sync?.close()
            mediaKeys.close()
            engine.release()
            exitApplication()
        }
        val prefs by settings.flow.collectAsState()
        val player by controller.state.collectAsState()
        val sleep by sleepTimer.state.collectAsState()
        val trayState = rememberTrayState()
        // Silent start or closed to the tray: Vegas plays and answers JARVIS without a window. With «seguir junto al
        // reloj» the icon is there from the start: a notification sent before the icon exists gets lost.
        if (!windowVisible || (prefs.closeToTray && isTraySupported)) {
            Tray(
                icon = painterResource(prefs.iconColor.smallImage),
                state = trayState,
                tooltip = player.current?.let { "${it.title} · ${it.artists}" } ?: Strings.APP_NAME,
                onAction = show,
                menu = {
                    Item(Strings.OPEN_VEGAS, onClick = show)
                    if (player.current != null) {
                        Item(if (player.isPlaying) Strings.PAUSE else Strings.PLAY, onClick = controller::togglePlay)
                        Item(Strings.NEXT, onClick = controller::next)
                    }
                    Separator()
                    Item(Strings.QUIT, onClick = quit)
                },
            )
        }
        val navigator = remember { Navigator() }
        val panel = remember { PlayerPanel() }
        val search = remember { SearchState() }
        var mini by remember { mutableStateOf(false) }
        var addTarget by remember { mutableStateOf<List<Track>?>(null) }
        var sleepTimerOpen by remember { mutableStateOf(false) }
        var equalizerOpen by remember { mutableStateOf(false) }
        val openEqualizer: () -> Unit = { equalizerOpen = true }
        var trayExplained by remember { mutableStateOf(false) }
        val close: () -> Unit = {
            if (settings.flow.value.closeToTray && isTraySupported) {
                settings.update { it.copy(windowBounds = beforeFullScreen?.takeIf { fullScreen } ?: bounds()) }
                controller.persist()
                mini = false
                windowVisible = false
                if (!trayExplained) {
                    trayExplained = true
                    trayState.sendNotification(Notification(Strings.APP_NAME, Strings.STILL_RUNNING))
                }
            } else {
                quit()
            }
        }
        val deps = remember {
            VegasDeps(
                controller = controller,
                library = library,
                navigator = navigator,
                settings = settings,
                addToPlaylist = { addTarget = it },
                sync = sync,
                offline = offline,
                downloads = downloads,
                importer = importer,
                recents = recents,
                search = search,
                openEqualizer = openEqualizer,
            )
        }
        val actions = remember {
            PlayerActions(
                togglePlay = controller::togglePlay,
                next = controller::next,
                previous = controller::previous,
                seekTo = controller::seekTo,
                setShuffle = controller::setShuffle,
                cycleRepeat = controller::cycleRepeat,
                playAt = controller::playAt,
                removeFromQueue = controller::removeFromQueue,
                moveInQueue = controller::moveInQueue,
            )
        }
        val setVolume: (Float) -> Unit = { v ->
            engine.volume = v
            settings.update { it.copy(volume = v) }
        }
        var volumeBeforeMute by remember { mutableStateOf(1f) }
        val toggleMute: () -> Unit = {
            val volume = settings.flow.value.volume
            if (volume > 0f) {
                volumeBeforeMute = volume
                setVolume(0f)
            } else {
                setVolume(volumeBeforeMute)
            }
        }
        val openMini: () -> Unit = {
            mini = true
            windowState.isMinimized = true
        }
        val bar = BarActions(setVolume, toggleMute, panel::toggle, openMini, toggleFullScreen, openSleepTimer = { sleepTimerOpen = true }, openEqualizer = openEqualizer)
        val art = rememberArtworkColors(player.current?.thumbnailUrl, prefs.dynamicColor, coil3.SingletonImageLoader.get(PlatformContext.INSTANCE))
        val backdrop = if (prefs.pureBlack) BackdropColors.Black else art.backdrop
        val (lyrics, retryLyrics) = rememberLyrics(lyricsRepository, player, wanted = mini || (panel.open && panel.tab == PlayerTab.LYRICS))
        val shortcuts = remember { ShortcutKeys() }

        /** False when the shortcut has nothing to do right now, so the key goes on to the page. */
        fun run(shortcut: Shortcut): Boolean {
            when (shortcut) {
                Shortcut.PLAY_PAUSE -> controller.togglePlay()
                Shortcut.MUTE -> toggleMute()
                Shortcut.FULL_SCREEN -> toggleFullScreen()
                Shortcut.SEARCH -> {
                    panel.open = false
                    search.requestFocus()
                }
                Shortcut.BACK -> if (panel.open) panel.open = false else return navigator.back()
                Shortcut.ESCAPE -> if (panel.open) panel.open = false else if (fullScreen) toggleFullScreen() else return false
            }
            return true
        }

        Window(
            onCloseRequest = close,
            visible = windowVisible,
            title = "Vegas",
            icon = painterResource(prefs.iconColor.smallImage),
            state = windowState,
            // With a dialog open the keys are the dialog's.
            onPreviewKeyEvent = { e -> addTarget == null && !sleepTimerOpen && !equalizerOpen && shortcuts.handle(e, ::run) },
        ) {
            window.minimumSize = java.awt.Dimension(900, 600)
            LaunchedEffect(showCount) {
                if (showCount > 0) {
                    windowState.isMinimized = false
                    window.toFront()
                }
            }
            LaunchedEffect(backdrop.base) { TitleBar.paint(window.windowHandle, backdrop.base.toArgb()) }
            val screen by navigator.current.collectAsState()
            VegasTheme(seed = art.seed, pureBlack = prefs.pureBlack) {
                CompositionLocalProvider(LocalVegas provides deps) {
                    AppShell(
                        player = player,
                        actions = actions,
                        bar = bar,
                        panel = panel,
                        lyrics = lyrics,
                        onRetryLyrics = retryLyrics,
                        backdrop = backdrop,
                        fullScreen = fullScreen,
                        sleep = sleep,
                        modifier = Modifier.onPointerEvent(PointerEventType.Press) { e ->
                            if (e.button == PointerButton.Back) run(Shortcut.BACK)
                        },
                    ) {
                        ScreenContent(screen)
                    }
                    if (sleepTimerOpen) SleepTimerDialog(sleepTimer) { sleepTimerOpen = false }
                    if (equalizerOpen) {
                        EqualizerDialog(
                            settings = prefs.equalizer,
                            onChange = { change ->
                                settings.update { it.copy(equalizer = change(it.equalizer)) }
                                engine.equalizer = settings.flow.value.equalizer
                            },
                            onDismiss = { equalizerOpen = false },
                        )
                    }
                    addTarget?.let { tracks ->
                        AddToPlaylistDialog(tracks, library) { message ->
                            addTarget = null
                            message?.let(controller::notify)
                        }
                    }
                }
            }
        }
        if (mini) {
            // Bringing the main window back by any means puts the mini player away.
            LaunchedEffect(Unit) {
                snapshotFlow { windowState.isMinimized }.dropWhile { !it }.first { !it }
                mini = false
            }
            MiniPlayerWindow(
                saved = prefs.miniPosition,
                icon = painterResource(prefs.iconColor.smallImage),
                onMoved = { spot -> settings.update { it.copy(miniPosition = spot) } },
                onKey = { e -> shortcuts.handle(e) { s -> (s == Shortcut.PLAY_PAUSE || s == Shortcut.MUTE) && run(s) } },
                onClose = { mini = false },
            ) {
                VegasTheme(seed = art.seed, pureBlack = prefs.pureBlack) {
                    MiniPlayer(
                        state = player,
                        actions = actions,
                        lyrics = lyrics,
                        backdrop = backdrop,
                        onRestore = {
                            mini = false
                            windowState.isMinimized = false
                        },
                        onClose = { mini = false },
                    )
                }
            }
        }
    }
}
