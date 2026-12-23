package dev.alextorres.vegas.desktop.playback

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SleepTimerTest {
    @Volatile private var now = 0L
    @Volatile private var pauses = 0
    private val fades = java.util.Collections.synchronizedList(mutableListOf<Float>())
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val timer = SleepTimer(scope, pause = { pauses++ }, setFade = { fades += it }, now = { now })

    @After
    fun tearDown() = scope.cancel()

    private fun waitFor(condition: () -> Boolean): Boolean {
        val end = System.currentTimeMillis() + 5_000
        while (System.currentTimeMillis() < end) {
            if (condition()) return true
            Thread.sleep(10)
        }
        return false
    }

    @Test
    fun pausesWhenTheTimeIsUpAndGivesTheVolumeBack() {
        timer.start(15)
        assertEquals(SleepState.Running(900_000), timer.state.value)
        now = 890_000
        assertTrue(waitFor { fades.last() == 0.5f })
        assertEquals(0, pauses)
        now = 900_000
        assertTrue(waitFor { pauses == 1 && fades.last() == 1f })
        assertEquals(SleepState.Off, timer.state.value)
    }

    @Test
    fun cancelledTimerNeverPauses() {
        timer.start(15)
        now = 895_000
        assertTrue(waitFor { fades.last() < 1f })
        timer.cancel()
        now = 1_000_000
        Thread.sleep(1_200)
        assertEquals(0, pauses)
        assertEquals(1f, fades.last())
    }

    @Test
    fun endOfSongStopsOnlyOnce() {
        assertFalse(timer.consumeEndOfSong())
        timer.stopAtEndOfSong()
        assertTrue(timer.consumeEndOfSong())
        assertFalse(timer.consumeEndOfSong())
        assertEquals(SleepState.Off, timer.state.value)
    }
}
