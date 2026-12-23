/**
 * Vegas desktop: the window's layout — side panel, search bar and page over the artwork's colours, and
 * the player bar below. The full player takes the place of everything above the bar.
 * Licensed under GPL-3.0
 */

package dev.alextorres.vegas.desktop.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.LibraryMusic
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Snackbar
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import dev.alextorres.vegas.desktop.lyrics.LyricsState
import dev.alextorres.vegas.desktop.playback.PlayerUiState
import dev.alextorres.vegas.desktop.playback.SleepState
import dev.alextorres.vegas.desktop.ui.dialogs.TextInputDialog
import dev.alextorres.vegas.desktop.ui.player.BarActions
import dev.alextorres.vegas.desktop.ui.player.FullPlayer
import dev.alextorres.vegas.desktop.ui.player.PlayerActions
import dev.alextorres.vegas.desktop.ui.player.PlayerBar
import dev.alextorres.vegas.desktop.ui.player.PlayerTab
import dev.alextorres.vegas.desktop.ui.screens.LocalVegas
import dev.alextorres.vegas.desktop.ui.theme.Backdrop
import dev.alextorres.vegas.desktop.ui.theme.BackdropColors
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private const val MESSAGE_DURATION_MS = 4_000L

/** Narrower than this the side panel folds by itself. */
private val SIDEBAR_MIN_WINDOW = 1080.dp
private val WIDE_CONTENT = 760.dp

enum class Destination(val label: String, val icon: ImageVector, val selectedIcon: ImageVector) {
    HOME(Strings.HOME, Icons.Outlined.Home, Icons.Rounded.Home),
    SEARCH(Strings.SEARCH, Icons.Outlined.Search, Icons.Rounded.Search),
    LIBRARY(Strings.LIBRARY, Icons.Outlined.LibraryMusic, Icons.Rounded.LibraryMusic),
    SETTINGS(Strings.SETTINGS, Icons.Outlined.Settings, Icons.Rounded.Settings),
}

/** Whether the full player is open and on which tab. */
class PlayerPanel {
    var open by mutableStateOf(false)
    var tab by mutableStateOf(PlayerTab.LYRICS)

    fun toggle(wanted: PlayerTab?) {
        open = !open || (wanted != null && wanted != tab)
        if (wanted != null) tab = wanted
    }
}

@Composable
fun AppShell(
    player: PlayerUiState,
    actions: PlayerActions,
    bar: BarActions,
    panel: PlayerPanel,
    lyrics: LyricsState,
    onRetryLyrics: () -> Unit,
    backdrop: BackdropColors,
    fullScreen: Boolean,
    sleep: SleepState,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val deps = LocalVegas.current
    val prefs by deps.settings.flow.collectAsState()
    val nowPlaying = NowPlaying(player.current?.id, player.isPlaying)
    val playerOpen = panel.open && player.current != null
    Backdrop(backdrop, modifier.fillMaxSize()) {
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val roomy = maxWidth >= SIDEBAR_MIN_WINDOW
            Column(Modifier.fillMaxSize().padding(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(Modifier.weight(1f)) {
                    // The page stays composed under the full player, so it is where it was when that closes.
                    val pageAlpha by animateFloatAsState(if (playerOpen) 0f else 1f)
                    Row(Modifier.fillMaxSize().graphicsLayer { alpha = pageAlpha }) {
                        SidePanel(collapsed = !roomy || prefs.sidebarCollapsed, canToggle = roomy)
                        Column(Modifier.weight(1f).fillMaxHeight()) {
                            val canGoBack by deps.navigator.canGoBack.collectAsState()
                            TopBar(
                                search = deps.search,
                                canGoBack = canGoBack,
                                onBack = { deps.navigator.back() },
                                onSearch = { query ->
                                    deps.search.submit(query)
                                    deps.navigator.open(Screen.Search)
                                },
                                modifier = Modifier.padding(start = 26.dp, end = 26.dp, top = 4.dp, bottom = 10.dp),
                            )
                            BoxWithConstraints(Modifier.weight(1f)) {
                                CompositionLocalProvider(LocalNowPlaying provides nowPlaying, LocalWideContent provides (maxWidth >= WIDE_CONTENT)) {
                                    content()
                                }
                            }
                        }
                    }
                    // Qualified: inside the Column, the plain name means its own variant.
                    androidx.compose.animation.AnimatedVisibility(
                        visible = playerOpen,
                        enter = fadeIn() + slideInVertically { it / 8 },
                        exit = fadeOut() + slideOutVertically { it / 8 },
                    ) {
                        FullPlayer(
                            state = player,
                            actions = actions,
                            tab = panel.tab,
                            onTab = { panel.tab = it },
                            lyrics = lyrics,
                            onRetryLyrics = onRetryLyrics,
                            onClose = { panel.open = false },
                            // Clicks must not reach the hidden page below.
                            modifier = Modifier.pointerInput(Unit) { awaitPointerEventScope { while (true) awaitPointerEvent() } },
                        )
                    }
                }
                PlayerBar(player, actions, bar, prefs.volume, openTab = panel.tab.takeIf { playerOpen }, fullScreen = fullScreen, sleep = sleep)
            }
            player.message?.let { message ->
                LaunchedEffect(message) {
                    delay(MESSAGE_DURATION_MS)
                    deps.controller.dismissMessage()
                }
                Snackbar(
                    action = { TextButton(onClick = deps.controller::dismissMessage) { Text("OK") } },
                    modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 116.dp),
                ) { Text(message) }
            }
        }
    }
}

@Composable
private fun SidePanel(collapsed: Boolean, canToggle: Boolean) {
    val deps = LocalVegas.current
    val scope = rememberCoroutineScope()
    val destination by deps.navigator.destination.collectAsState()
    val screen by deps.navigator.current.collectAsState()
    val playlists by remember { deps.library.playlists() }.collectAsState(emptyList())
    var creating by remember { mutableStateOf(false) }
    Sidebar(
        destination = destination,
        screen = screen,
        playlists = playlists,
        collapsed = collapsed,
        onToggle = if (canToggle) ({ deps.settings.update { it.copy(sidebarCollapsed = !it.sidebarCollapsed) } }) else null,
        onDestination = { d ->
            deps.navigator.select(d)
            if (d == Destination.SEARCH) deps.search.requestFocus()
        },
        onPlaylist = { deps.navigator.open(Screen.LocalPlaylist(it.id)) },
        onNewPlaylist = { creating = true },
    )
    if (creating) {
        TextInputDialog(Strings.NEW_PLAYLIST, "", Strings.CREATE, onDismiss = { creating = false }) { name ->
            creating = false
            scope.launch { deps.navigator.open(Screen.LocalPlaylist(deps.library.createPlaylist(name))) }
        }
    }
}
