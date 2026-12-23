/**
 * Vegas desktop: which composable draws each screen.
 * Licensed under GPL-3.0
 */

package dev.alextorres.vegas.desktop.ui.screens

import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import dev.alextorres.vegas.desktop.ui.Screen

@Composable
fun ScreenContent(screen: Screen) =
    // The side panel goes from one playlist straight to another: each starts with its own state.
    key(screen) { ScreenBody(screen) }

@Composable
private fun ScreenBody(screen: Screen) {
    when (screen) {
        Screen.Home -> HomeScreen()
        Screen.Search -> SearchScreen()
        is Screen.Album -> AlbumScreen(screen.browseId)
        is Screen.Artist -> ArtistScreen(screen.browseId)
        is Screen.OnlinePlaylist -> OnlinePlaylistScreen(screen.id)
        Screen.Library -> LibraryScreen()
        Screen.Settings -> SettingsScreen()
        is Screen.LocalPlaylist -> LocalPlaylistScreen(screen.id)
        Screen.Import -> ImportScreen()
    }
}
