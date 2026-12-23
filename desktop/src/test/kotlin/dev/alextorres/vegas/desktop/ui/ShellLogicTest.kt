package dev.alextorres.vegas.desktop.ui

import androidx.compose.ui.input.key.Key
import dev.alextorres.vegas.desktop.playback.Track
import dev.alextorres.vegas.desktop.settings.WindowSpot
import dev.alextorres.vegas.desktop.system.TitleBar
import dev.alextorres.vegas.desktop.ui.player.PlayerTab
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.awt.Rectangle

class ShellLogicTest {
    @Test
    fun shortcutsMatchTheirKeys() {
        assertEquals(Shortcut.PLAY_PAUSE, shortcutFor(Key.Spacebar))
        assertEquals(Shortcut.MUTE, shortcutFor(Key.M))
        assertEquals(Shortcut.SEARCH, shortcutFor(Key.F, ctrl = true))
        assertEquals(Shortcut.FULL_SCREEN, shortcutFor(Key.F11))
        assertEquals(Shortcut.BACK, shortcutFor(Key.DirectionLeft, alt = true))
        assertNull(shortcutFor(Key.F))
        assertNull(shortcutFor(Key.M, ctrl = true))
    }

    @Test
    fun singleKeysAreLeftAloneWhileTyping() {
        assertNull(shortcutFor(Key.Spacebar, typing = true))
        assertNull(shortcutFor(Key.M, typing = true))
        assertNull(shortcutFor(Key.Escape, typing = true))
        assertEquals(Shortcut.SEARCH, shortcutFor(Key.F, ctrl = true, typing = true))
        // AltGr arrives as Ctrl+Alt and writes characters.
        assertNull(shortcutFor(Key.F, ctrl = true, alt = true, typing = true))
    }

    @Test
    fun aBarButtonOpensItsTabSwitchesToItAndCloses() {
        val panel = PlayerPanel()
        panel.toggle(PlayerTab.QUEUE)
        assertTrue(panel.open && panel.tab == PlayerTab.QUEUE)
        panel.toggle(PlayerTab.LYRICS)
        assertTrue(panel.open && panel.tab == PlayerTab.LYRICS)
        panel.toggle(PlayerTab.LYRICS)
        assertFalse(panel.open)
        panel.toggle(null)
        assertTrue(panel.open && panel.tab == PlayerTab.LYRICS)
        panel.toggle(null)
        assertFalse(panel.open)
    }

    @Test
    fun theMiniPlayerReturnsToItsSpotOnlyIfItIsStillOnScreen() {
        val main = Rectangle(0, 0, 1920, 1040)
        val second = Rectangle(1920, 0, 1920, 1080)
        val corner = WindowSpot(1920 - 400 - 24, 1040 - 180 - 24)
        assertEquals(corner, miniSpot(null, listOf(main), 400, 180))
        assertEquals(WindowSpot(2000, 50), miniSpot(WindowSpot(2000, 50), listOf(main, second), 400, 180))
        assertEquals(corner, miniSpot(WindowSpot(2000, 50), listOf(main), 400, 180))
    }

    @Test
    fun filterIgnoresAccentsCaseAndWordOrder() {
        val track = Track("1", "Corazón partío", "Alejandro Sanz", "Más", null, null)
        assertTrue(track.matches("sanz corazon"))
        assertTrue(track.matches("MAS"))
        assertFalse(track.matches("corazon shakira"))
    }

    @Test
    fun greetingFollowsTheHour() {
        assertEquals("Buenos días", Strings.greeting(9))
        assertEquals("Buenas tardes", Strings.greeting(16))
        assertEquals("Buenas noches", Strings.greeting(22))
        assertEquals("Buenas noches", Strings.greeting(3))
    }

    @Test
    fun playlistLength() {
        assertEquals("5 h 12 min", formatLength((5 * 60 + 12) * 60_000L))
        assertEquals("48 min", formatLength(48 * 60_000L))
        assertEquals("1 min", formatLength(5_000))
    }

    @Test
    fun titleBarColourIsInWindowsOrder() {
        assertEquals(0x332211, TitleBar.colorRef(0xFF112233.toInt()))
    }
}
