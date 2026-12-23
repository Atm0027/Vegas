/**
 * Vegas desktop: keyboard shortcuts of the window. The single-key ones are ignored while typing.
 * Licensed under GPL-3.0
 */

package dev.alextorres.vegas.desktop.ui

import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type

enum class Shortcut { PLAY_PAUSE, MUTE, SEARCH, FULL_SCREEN, BACK, ESCAPE }

fun shortcutFor(key: Key, ctrl: Boolean = false, alt: Boolean = false, shift: Boolean = false, typing: Boolean = false): Shortcut? =
    when {
        alt && !ctrl && key == Key.DirectionLeft -> Shortcut.BACK
        ctrl && !alt && !shift && key == Key.F -> Shortcut.SEARCH
        ctrl || alt || shift -> null
        key == Key.F11 -> Shortcut.FULL_SCREEN
        typing -> null
        key == Key.Spacebar -> Shortcut.PLAY_PAUSE
        key == Key.M -> Shortcut.MUTE
        key == Key.Escape -> Shortcut.ESCAPE
        else -> null
    }

/** Turns the window's key events into shortcuts; holding a key down counts once. */
class ShortcutKeys {
    private var held: Key? = null

    /** [run] says whether the shortcut did something; if not, the key goes on to whatever has the focus. */
    fun handle(e: KeyEvent, run: (Shortcut) -> Boolean): Boolean {
        if (e.type == KeyEventType.KeyUp) return (e.key == held).also { if (it) held = null }
        if (e.type != KeyEventType.KeyDown) return held != null
        if (e.key == held) return true
        val shortcut = shortcutFor(e.key, e.isCtrlPressed, e.isAltPressed, e.isShiftPressed, Typing.active) ?: return false
        return run(shortcut).also { if (it) held = e.key }
    }
}

/** Knows whether some text field has the focus. */
object Typing {
    private var fields = 0
    val active: Boolean get() = fields > 0

    internal fun entered() {
        fields++
    }

    internal fun left() {
        fields--
    }
}

/** Every text field carries this so that writing a space or an «m» is not taken for a shortcut. */
fun Modifier.typingField(onFocus: (Boolean) -> Unit = {}): Modifier =
    composed {
        var focused by remember { mutableStateOf(false) }
        DisposableEffect(Unit) { onDispose { if (focused) Typing.left() } }
        onFocusChanged {
            if (it.isFocused != focused) {
                focused = it.isFocused
                if (focused) Typing.entered() else Typing.left()
                onFocus(focused)
            }
        }
    }
