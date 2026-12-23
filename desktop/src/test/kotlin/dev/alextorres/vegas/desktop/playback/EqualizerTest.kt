package dev.alextorres.vegas.desktop.playback

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.sin
import kotlin.math.sqrt

class EqualizerTest {
    private val rate = 48_000

    private fun tone(hz: Int, level: Int = 8_000, frames: Int = rate) =
        ShortArray(frames * 2) { (sin(2 * PI * hz * (it / 2) / rate) * level).toInt().toShort() }

    /** Level change in dB, leaving out the first half while the filters settle. */
    private fun change(hz: Int, settings: EqualizerSettings): Double {
        val before = tone(hz)
        val after = before.copyOf()
        EqualizerFilter(rate).process(after, after.size, settings)

        fun level(s: ShortArray) = sqrt(s.drop(s.size / 2).sumOf { it.toDouble() * it } / (s.size / 2))
        return 20 * log10(level(after) / level(before))
    }

    @Test
    fun offLeavesTheAudioUntouched() {
        val audio = tone(440)
        val out = audio.copyOf()
        EqualizerFilter(rate).process(out, out.size, EqualizerSettings(false, EqualizerPreset.ROCK.gains))
        assertArrayEquals(audio, out)
    }

    @Test
    fun flatSoundsTheSame() {
        listOf(60, 440, 5_000).forEach { assertEquals(0.0, change(it, EqualizerSettings(true)), 0.05) }
    }

    @Test
    fun loweringABandLowersOnlyThatPart() {
        val settings = EqualizerSettings(true).withGain(5, -12f)
        assertEquals(-12.0, change(1_000, settings), 0.3)
        assertEquals(0.0, change(62, settings), 0.3)
    }

    @Test
    fun raisingABandKeepsTheBalanceWithoutDistorting() {
        val settings = EqualizerSettings(true).withGain(5, 12f)
        assertEquals(12.0, change(1_000, settings) - change(62, settings), 0.4)
        assertEquals(0.0, change(1_000, settings), 0.3)
    }

    @Test
    fun loudMusicDoesNotClipWithAnyPreset() {
        EqualizerPreset.entries.forEach { preset ->
            EqualizerSettings.BANDS.forEach { hz ->
                val out = tone(hz, level = 32_000)
                EqualizerFilter(rate).process(out, out.size, EqualizerSettings(true, preset.gains))
                assertTrue("$preset $hz", out.drop(out.size / 2).all { abs(it.toInt()) < 32_700 })
            }
        }
    }

    @Test
    fun channelsDoNotMix() {
        val out = tone(1_000).also { for (i in it.indices step 2) it[i] = 0 }
        EqualizerFilter(rate).process(out, out.size, EqualizerSettings(true, EqualizerPreset.POP.gains))
        assertTrue((out.indices step 2).all { out[it].toInt() == 0 })
        assertTrue(out.any { it.toInt() != 0 })
    }

    @Test
    fun presetIsRecognisedUntilASliderMoves() {
        val rock = EqualizerSettings(true, EqualizerPreset.ROCK.gains)
        assertEquals(EqualizerPreset.ROCK, EqualizerPreset.of(rock))
        assertNull(EqualizerPreset.of(rock.withGain(0, -7f)))
        assertEquals(EqualizerPreset.FLAT, EqualizerPreset.of(EqualizerSettings(gains = emptyList())))
    }
}
