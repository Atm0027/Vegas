/**
 * Vegas desktop: the frameless window of the mini player. It stays above other apps, can be dragged
 * by any empty spot and opens where it was left.
 * Licensed under GPL-3.0
 */

package dev.alextorres.vegas.desktop.ui

import androidx.compose.foundation.window.WindowDraggableArea
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.WindowPosition
import androidx.compose.ui.window.rememberWindowState
import dev.alextorres.vegas.desktop.settings.WindowSpot
import dev.alextorres.vegas.desktop.ui.player.MiniPlayerSize
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.drop
import java.awt.GraphicsEnvironment
import java.awt.Rectangle
import java.awt.Toolkit

private const val EDGE = 24

@OptIn(FlowPreview::class)
@Composable
fun MiniPlayerWindow(
    saved: WindowSpot?,
    icon: Painter,
    onMoved: (WindowSpot) -> Unit,
    onKey: (KeyEvent) -> Boolean,
    onClose: () -> Unit,
    content: @Composable () -> Unit,
) {
    val start = remember { miniSpot(saved, workAreas(), MiniPlayerSize.width.value.toInt(), MiniPlayerSize.height.value.toInt()) }
    val state = rememberWindowState(size = MiniPlayerSize, position = WindowPosition(start.x.dp, start.y.dp))
    LaunchedEffect(state) {
        snapshotFlow { state.position }.drop(1).debounce(500).collect { onMoved(WindowSpot(it.x.value.toInt(), it.y.value.toInt())) }
    }
    Window(
        onCloseRequest = onClose,
        state = state,
        title = "Vegas",
        icon = icon,
        undecorated = true,
        transparent = true,
        resizable = false,
        alwaysOnTop = true,
        onPreviewKeyEvent = onKey,
    ) {
        WindowDraggableArea { content() }
    }
}

/** Every screen without its taskbar, the main one first. */
private fun workAreas(): List<Rectangle> {
    val env = GraphicsEnvironment.getLocalGraphicsEnvironment()
    return (listOf(env.defaultScreenDevice) + env.screenDevices).distinct().map { screen ->
        val config = screen.defaultConfiguration
        val insets = Toolkit.getDefaultToolkit().getScreenInsets(config)
        config.bounds.apply {
            x += insets.left
            y += insets.top
            width -= insets.left + insets.right
            height -= insets.top + insets.bottom
        }
    }
}

/** The saved spot if the whole window still fits on a screen there; if not, the main screen's bottom right corner. */
internal fun miniSpot(saved: WindowSpot?, areas: List<Rectangle>, width: Int, height: Int): WindowSpot =
    saved?.takeIf { s -> areas.any { it.contains(Rectangle(s.x, s.y, width, height)) } }
        ?: areas.first().let { WindowSpot(it.x + it.width - width - EDGE, it.y + it.height - height - EDGE) }
