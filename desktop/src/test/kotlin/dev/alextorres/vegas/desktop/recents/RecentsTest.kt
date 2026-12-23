package dev.alextorres.vegas.desktop.recents

import dev.alextorres.vegas.desktop.db.PlaylistSummary
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.nio.file.Files

class RecentsTest {
    @get:Rule val tmp = TemporaryFolder()

    private val day = 24L * 60 * 60 * 1000
    private var now = 1_000 * day
    private val file get() = tmp.root.toPath().resolve("recents.json")

    private fun album(id: String) = PlaySource(SourceKind.ALBUM, id, "Álbum $id")

    private fun playlist(id: String, name: String = id, songs: Int = 3) = PlaylistSummary(id, name, false, 0, songs, null)

    private fun ids(recents: Recents, playlists: List<PlaylistSummary> = emptyList()) = quickAccess(recents.flow.value, playlists, now).map { it.id }

    @Test
    fun mostPlayedComeFirstAndSurviveARestart() {
        val recents = Recents(file) { now }
        recents.played(album("a"))
        repeat(2) { recents.played(album("b")) }
        assertEquals(listOf("b", "a"), ids(recents))
        assertEquals(listOf("b", "a"), ids(Recents(file) { now }))
    }

    @Test
    fun oldFavouritesGiveWay() {
        val recents = Recents(file) { now }
        repeat(3) { recents.played(album("viejo")) }
        now += 60 * day
        recents.played(album("nuevo"))
        assertEquals(listOf("nuevo", "viejo"), ids(recents))
    }

    @Test
    fun ownPlaylistsUseTheirCurrentNameAndDeletedOnesDisappear() {
        val recents = Recents(file) { now }
        recents.played(PlaySource(SourceKind.PLAYLIST, "p1", "Nombre viejo"))
        recents.played(PlaySource(SourceKind.PLAYLIST, "borrada", "Borrada"))
        val tiles = quickAccess(recents.flow.value, listOf(playlist("p1", "Nombre nuevo")), now)
        assertEquals(listOf("Nombre nuevo"), tiles.map { it.title })
    }

    @Test
    fun ownPlaylistsFillTheGapsWithoutRepeatingOrShowingEmptyOnes() {
        val recents = Recents(file) { now }
        recents.played(PlaySource(SourceKind.PLAYLIST, "p2", "p2"))
        val playlists = listOf(playlist("p1"), playlist("p2"), playlist("vacía", songs = 0)) + (3..9).map { playlist("p$it") }
        assertEquals(listOf("p2", "p1", "p3", "p4", "p5", "p6"), ids(recents, playlists))
    }

    @Test
    fun aBrokenFileStartsEmpty() {
        Files.writeString(file, "{no")
        assertTrue(Recents(file).flow.value.isEmpty())
    }
}
